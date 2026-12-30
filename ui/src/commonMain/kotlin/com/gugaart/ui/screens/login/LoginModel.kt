package com.gugaart.ui.screens.login

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.ui.data.serverProblem
import com.gugaart.ui.data.upstreamText
import com.gugaart.ui.servers.defaultServerName
import com.gugaart.ui.servers.knowsJellyfin
import com.gugugaga.app.session.SessionManager
import com.gugugaga.app.session.SignInInput
import com.gugugaga.app.session.TestExtras
import com.gugugaga.app.session.describeLoginError
import com.gugugaga.app.session.isUnreachable
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.EmbyException
import com.gugugaga.core.EmbyJson
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.KtorTransport
import com.gugugaga.core.NO_RETRY
import com.gugugaga.core.ServerAddress
import com.gugugaga.core.StoredAccount
import com.gugugaga.core.StoredServer
import com.gugugaga.core.Transport
import com.gugugaga.core.UserDto
import com.gugugaga.core.apiBaseOf
import com.gugugaga.core.identityForServer
import com.gugugaga.core.isSameAddress
import com.gugugaga.core.platformHttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer

@Immutable
data class PublicUser(
    val id: String,
    val name: String,
    val avatarUrl: String?,
)

const val PROBE_PAUSE_MS = 600L


const val SAVED_WAIT_MS = 1_000L




enum class SavedList {

    Waiting,

    Reading,

    Failed,

    None,
    Some,
    ;


    val unknown: Boolean get() = this == Waiting || this == Reading || this == Failed
}

fun savedListOf(servers: List<StoredServer>?, failed: Boolean, late: Boolean): SavedList = when {
    servers != null -> if (servers.isEmpty()) SavedList.None else SavedList.Some
    failed -> SavedList.Failed
    late -> SavedList.Reading
    else -> SavedList.Waiting
}


enum class LoginStep { List, Add, Login }


val SCHEMES = listOf("自动", "http", "https")


fun addressInput(raw: String, scheme: Int): String {
    val t = raw.trim()
    if (t.isEmpty() || scheme == 0 || Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(t)) return t
    return "${SCHEMES[scheme]}://$t"
}


fun foundLine(product: String?, version: String, latencyMs: Long): String =
    listOfNotNull(listOfNotNull(product?.removeSuffix(" Server")?.takeIf { it.isNotBlank() } ?: "Emby", version.takeIf { it.isNotBlank() }?.let(::shortVersion)).joinToString(" "), "延迟 $latencyMs ms").joinToString(" · ")


fun shortVersion(v: String): String {
    val parts = v.split('.').toMutableList()
    while (parts.size > 3 && parts.last() == "0") parts.removeAt(parts.lastIndex)
    return parts.joinToString(".")
}


fun userGlyph(name: String): String = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "？"





internal fun ownAuthorizationProblem(status: Int?, jellyfin: Boolean, version: String?, headers: Map<String, String>?): String? {
    if (status != 400 || !jellyfin || headers.orEmpty().keys.none { it.equals("Authorization", ignoreCase = true) }) return null
    val parts = version.orEmpty().split('.')
    val name = if ((parts[0].toIntOrNull() ?: 0) >= 12) " " + parts[0] else if (parts.size > 1) " " + parts.take(2).joinToString(".") else ""
    return "此服务器设置了自定义 Authorization 请求头，无法登录 Jellyfin$name"
}


data class LoginTarget(
    val name: String,

    val server: String,
    val resolved: ServerAddress?,
    val stored: StoredServer? = null,

    val version: String? = null,
) {
    val accounts: List<StoredAccount> get() = stored?.accounts.orEmpty()
}





@Stable
class LoginModel(
    private val session: SessionManager,
    private val scope: CoroutineScope,
    private val transport: Transport? = null,
    private val lanDiscovery: LanDiscovery? = null,
) {
    var step: LoginStep by mutableStateOf(LoginStep.List)
        private set


    var servers: List<StoredServer>? by mutableStateOf(null)
        private set


    var loadFailed: Boolean by mutableStateOf(false)
        private set


    val latency = mutableStateMapOf<String, Long>()


    var entering: String? by mutableStateOf(null)
        private set


    var address: String by mutableStateOf("")
    var scheme: Int by mutableStateOf(0)
    var probing: Boolean by mutableStateOf(false)
        private set
    var found: LoginTarget? by mutableStateOf(null)
        private set
    var foundInfo: String? by mutableStateOf(null)
        private set
    var addError: String? by mutableStateOf(null)
        private set

    var discovered: List<DiscoveredServer> by mutableStateOf(emptyList())
        private set
    var target: LoginTarget? by mutableStateOf(null)
        private set
    var publicUsers: List<PublicUser> by mutableStateOf(emptyList())
        private set
    var username: String by mutableStateOf("")
    var password: String by mutableStateOf("")
    var busy: Boolean by mutableStateOf(false)
        private set
    var error: String? by mutableStateOf(null)
        private set


    var badPassword: Boolean by mutableStateOf(false)
        private set





    var done: Int by mutableStateOf(0)
        private set

    private var job: Job? = null
    private var discoveryJob: Job? = null
    private var publicUsersJob: Job? = null
    private val fallbackTransport: Transport by lazy { transport ?: KtorTransport(platformHttpClient()) }


    fun load() {
        scope.launch {
            val list = try {
                session.saved().servers
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                loadFailed = servers == null
                return@launch
            }
            loadFailed = false
            servers = list
            for (s in list) {
                if (latency.containsKey(s.id)) continue
                launch {
                    latency[s.id] = try {
                        session.testServer(apiBaseOf(s.address), TestExtras(s.userAgent, s.headers)).latencyMs
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        -1L
                    }
                }
            }
        }
    }

    fun openList() {
        cancel()
        stopDiscovery()
        stopPublicUsers()
        step = LoginStep.List
        error = null
    }

    fun openAdd() {
        cancel()
        stopPublicUsers()
        step = LoginStep.Add
        addError = null

        username = ""
        password = ""
        error = null
        badPassword = false
        startDiscovery()
    }

    private fun stopDiscovery() {
        discoveryJob?.cancel()
        discoveryJob = null
    }


    private fun startDiscovery() {
        stopDiscovery()
        discovered = emptyList()
        val d = resolveLanDiscovery(lanDiscovery) ?: return
        discoveryJob = scope.launch {
            try {
                d.discover().collect { srv ->
                    if (discovered.none { it.address == srv.address || (it.id == srv.id && srv.id != srv.address) }) {
                        discovered = discovered + srv
                        if (srv.version.isBlank()) {
                            launch {
                                try {
                                    val r = session.testServer(srv.address)
                                    val v = r.info.version.takeIf { it.isNotBlank() }?.let(::shortVersion).orEmpty()
                                    val n = r.info.serverName.ifBlank { srv.name }
                                    discovered = discovered.map { if (it.address == srv.address) it.copy(name = n, version = v) else it }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                }
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }


    fun pickDiscovered(s: DiscoveredServer) {
        scheme = 0
        editAddress(s.address)
        connectThenNext()
    }

    fun editAddress(v: String) {

        if (probing) cancel()
        address = v
        found = null
        foundInfo = null
        addError = null
        nextWhenFound = false
    }


    private var nextWhenFound = false





    suspend fun probeWhenIdle() {
        if (found != null || probing || addressInput(address, scheme).isEmpty()) return
        delay(PROBE_PAUSE_MS)
        connect()
    }


    fun connectThenNext() {
        if (found != null) return next()
        if (addressInput(address, scheme).isEmpty()) return
        nextWhenFound = true
        connect()
    }


    fun connect() {
        val input = addressInput(address, scheme)
        if (input.isEmpty() || probing) return
        cancel()
        probing = true
        addError = null
        var mine: Job? = null
        mine = scope.launch {
            try {
                val r = session.testServer(input)
                val known = session.saved().servers.firstOrNull { isSameAddress(it.address, r.address) }
                found = LoginTarget(r.info.serverName.ifBlank { defaultServerName(r.info.productName) }, apiBaseOf(r.address), r.address, known, r.info.version)
                foundInfo = foundLine(r.info.productName, r.info.version, r.latencyMs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                addError = serverProblem(e)
                nextWhenFound = false
            } finally {

                if (job === mine) probing = false
            }
            if (nextWhenFound && found != null) {
                nextWhenFound = false
                next()
            }
        }
        job = mine
    }


    fun next() {
        val t = found ?: return
        openLogin(t)
    }

    private fun stopPublicUsers() {
        publicUsersJob?.cancel()
        publicUsersJob = null
        publicUsers = emptyList()
    }

    private fun loadPublicUsers(t: LoginTarget) {
        stopPublicUsers()
        val addr = t.resolved ?: t.server.trim().trimEnd('/').takeIf { it.isNotEmpty() }?.let { ServerAddress(it) } ?: return
        val id = identityForServer(session.identity, t.stored?.userAgent, t.stored?.headers)
        val client = EmbyClient(
            transport = transport ?: fallbackTransport,
            address = addr,
            identity = id,
            session = null,
            timeoutMs = 4000,
            retry = NO_RETRY,
        )
        publicUsersJob = scope.launch {
            try {
                val el = client.getJson("/Users/Public")
                val list = EmbyJson.decodeFromJsonElement(ListSerializer(UserDto.serializer()), el)
                publicUsers = list
                    .filter { it.name.isNotBlank() }
                    .map { u ->
                        val tag = u.primaryImageTag?.takeIf { it.isNotBlank() }
                        val url = if (tag != null) client.userImage(u.id, tag, ImageUrlOptions(maxWidth = 160)) else null
                        PublicUser(id = u.id, name = u.name, avatarUrl = url)
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }


    fun pickPublicUser(u: PublicUser) {
        username = u.name
        password = ""
        error = null
        badPassword = false
    }


    fun openLogin(t: LoginTarget, user: String? = null, note: String? = null) {
        cancel()
        stopDiscovery()
        target = t
        username = user ?: t.accounts.maxByOrNull { it.lastLoginAt }?.userName.orEmpty()
        password = ""
        error = note
        badPassword = false
        step = LoginStep.Login
        loadPublicUsers(t)
    }

    fun targetOf(s: StoredServer) = LoginTarget(s.remark?.takeIf { it.isNotBlank() } ?: s.name, apiBaseOf(s.address), s.address, s)





    fun enter(s: StoredServer) {
        if (entering != null) return
        val only = s.accounts.singleOrNull()
        if (only == null) {
            openLogin(targetOf(s))
            return
        }
        switchTo(s, only)
    }


    fun switchTo(s: StoredServer, a: StoredAccount) {
        if (busy || entering != null) return
        cancel()
        entering = s.id
        if (step == LoginStep.Login) {
            busy = true
            username = a.userName
            error = null
            badPassword = false
        }
        job = scope.launch {
            try {
                session.switchAccount(s.id, a.userId)


                done++
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is EmbyException && e.kind == EmbyException.Kind.Unauthorized) {
                    openLogin(targetOf(s), a.userName, "「${a.userName}」的登录已失效")
                } else if (isUnreachable(e)) {
                    latency[s.id] = -1L
                    if (step == LoginStep.Login) error = serverProblem(e)
                } else {
                    openLogin(targetOf(s), a.userName, serverProblem(e))
                }
            }
            entering = null
            busy = false
        }
    }


    fun signIn() {
        val t = target ?: return
        if (busy || username.isBlank()) return
        cancel()
        startSignIn(t)
    }







    fun submitForm(urls: List<String>) {
        if (busy || probing) return
        if (username.isBlank()) {
            error = com.gugugaga.core.MSG_USER_REQUIRED
            badPassword = false
            return
        }
        val ready = if (step == LoginStep.Login) target else found
        if (ready != null) {
            cancel()
            target = ready
            startSignIn(ready)
            return
        }
        if (urls.isEmpty()) return
        cancel()
        probing = true
        addError = null
        error = null
        badPassword = false
        job = scope.launch {
            var last: Exception? = null
            for (u in urls) {
                try {
                    val r = session.testServer(u)
                    val known = session.saved().servers.firstOrNull { isSameAddress(it.address, r.address) }
                    val t = LoginTarget(r.info.serverName.ifBlank { defaultServerName(r.info.productName) }, apiBaseOf(r.address), r.address, known, r.info.version)
                    found = t
                    foundInfo = foundLine(r.info.productName, r.info.version, r.latencyMs)
                    target = t
                    probing = false
                    startSignIn(t)
                    return@launch
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    last = e
                }
            }
            addError = last?.let(::serverProblem)
            probing = false
        }
    }

    private fun startSignIn(t: LoginTarget) {
        busy = true
        error = null
        badPassword = false
        val name = username.trim()
        val secret = password
        job = scope.launch {
            try {
                session.signIn(SignInInput(server = t.server, username = name, password = secret, userAgent = t.stored?.userAgent, headers = t.stored?.headers, resolved = t.resolved))
                password = ""
                done++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                badPassword = e is EmbyException && e.kind == EmbyException.Kind.Unauthorized
                error = ownAuthorizationProblem((e as? EmbyException)?.status, transport.knowsJellyfin(t.server), t.version, t.stored?.headers) ?: upstreamText(describeLoginError(e))
            } finally {
                busy = false
            }
        }
    }


    fun forget(s: StoredServer) {
        scope.launch {
            try {
                session.forgetServer(s.id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
            latency.remove(s.id)
            load()
        }
    }

    private fun cancel() {
        job?.cancel()
        job = null
        probing = false
        busy = false
        entering = null
    }
}
