package com.gugaart.ui.screens.login

import com.gugaart.ui.servers.QUICK_POLL_MS
import com.gugaart.ui.servers.QuickConnectClient
import com.gugaart.ui.servers.QuickWait
import com.gugaart.ui.servers.awaitQuickApproval
import com.gugaart.ui.servers.enterWithQuickLogin
import com.gugugaga.core.StoredLine
import com.gugugaga.core.addressFromBaseUrl
import com.gugaart.ui.servers.nextLineName
import com.gugaart.ui.servers.mergedLines
import com.gugaart.ui.servers.lineKey
import com.gugaart.ui.servers.NO_SERVER_IN_TEXT
import com.gugaart.ui.servers.ServerDraft
import com.gugaart.ui.servers.draftSummary
import com.gugaart.ui.servers.probeLine
import com.gugugaga.core.lineFromBaseUrl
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



    var quickAvailable: Boolean by mutableStateOf(false)
        private set


    var quickCode: String? by mutableStateOf(null)
        private set
    private var quickJob: Job? = null
    private var quickCheck: Job? = null


    internal var quickPollMs: Long = QUICK_POLL_MS

    private val quickTarget: LoginTarget? get() = if (step == LoginStep.Login) target else found

    private fun quickClient(t: LoginTarget) = QuickConnectClient(
        fallbackTransport,
        identityForServer(session.identity, t.stored?.userAgent, t.stored?.headers),
        t.resolved ?: ServerAddress(t.server),
    )

    private fun checkQuick(t: LoginTarget) {
        quickCheck?.cancel()
        quickAvailable = false
        if (!transport.knowsJellyfin(t.server)) return
        quickCheck = scope.launch { quickAvailable = quickClient(t).enabled() }
    }


    fun startQuick() {
        val t = quickTarget ?: return
        if (busy || quickJob?.isActive == true) return
        error = null
        badPassword = false
        quickJob = scope.launch {
            try {
                val client = quickClient(t)
                val code = client.initiate()
                if (code == null) {
                    error = "快速连接暂时不可用"
                    return@launch
                }
                quickCode = code.code
                when (awaitQuickApproval(quickPollMs) { client.approved(code.secret) }) {
                    QuickWait.Approved -> {
                        quickCode = null
                        busy = true
                        enterWithQuickLogin(session, t.resolved ?: ServerAddress(t.server), t.name, client.authenticate(code.secret))
                        password = ""
                        done++
                    }
                    QuickWait.Gone -> error = "代码已失效，请重新获取"
                    QuickWait.TimedOut -> error = "等待超时，请重新获取代码"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = serverProblem(e)
            }

            quickCode = null
            busy = false
        }
    }

    fun stopQuick() {
        quickJob?.cancel()
        quickJob = null
        quickCode = null
    }



    var importNote: String? by mutableStateOf(null)
        private set


    private var imported: ServerDraft? = null


    fun applyDraft(draft: ServerDraft?) {
        if (draft == null) {
            importNote = NO_SERVER_IN_TEXT
            return
        }
        openAdd()
        imported = draft
        scheme = 0
        editAddress(draft.addresses.first())
        username = draft.user.orEmpty()
        password = draft.password.orEmpty()
        importNote = draftSummary(draft)
    }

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
        imported = null
        importNote = null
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
        imported = null
        importNote = null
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
                found?.let(::checkQuick)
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

        val fill = imported?.takeIf { user == null && t == found }
        username = user ?: fill?.user ?: t.accounts.maxByOrNull { it.lastLoginAt }?.userName.orEmpty()
        password = fill?.password.orEmpty()
        error = note
        badPassword = false
        step = LoginStep.Login
        loadPublicUsers(t)
        checkQuick(t)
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
        val extras = imported?.addresses?.drop(1).orEmpty()
        job = scope.launch {
            try {
                val before = session.saved().servers
                val saved = t.stored?.let { session.lines.load(it.id) }.orEmpty()
                val backups = (if (extras.isEmpty()) saved else linesForSignIn(t, saved, extras)).takeIf { it.isNotEmpty() }
                session.signIn(SignInInput(server = t.server, username = name, password = secret, userAgent = t.stored?.userAgent, headers = t.stored?.headers, lines = backups, resolved = t.resolved))
                keepFormerAddress(session, before)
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





    private suspend fun linesForSignIn(t: LoginTarget, saved: List<StoredLine>, extras: List<String>): List<StoredLine> {
        val mainId = t.stored?.serverId?.takeIf { it.isNotBlank() } ?: probeLine(session, t.server)?.info?.id?.takeIf { it.isNotBlank() } ?: return saved
        val found = ArrayList<StoredLine>()
        for (extra in extras) {
            val url = addressPlan(extra)?.urls.orEmpty()
            val probe = url.firstNotNullOfOrNull { probeLine(session, it) } ?: continue
            if (probe.info.id != mainId) continue
            lineFromBaseUrl(probe.address.baseUrl, nextLineName(saved + found))?.let { found += it }
        }
        val main = addressFromBaseUrl(t.resolved?.baseUrl ?: t.server)
        return mergedLines(main, saved, found)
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
        stopQuick()
        job?.cancel()
        job = null
        probing = false
        busy = false
        entering = null
    }
}




internal suspend fun keepFormerAddress(session: SessionManager, before: List<StoredServer>) {
    val id = session.session.value?.serverId ?: return
    val old = before.firstOrNull { it.id == id } ?: return
    val now = session.store.getServer(id) ?: return
    if (lineKey(old.address.baseUrl) == lineKey(now.address.baseUrl)) return
    val have = session.lines.load(id)
    val former = StoredLine(addressFromBaseUrl(old.address.baseUrl), nextLineName(have))
    session.lines.save(id, mergedLines(addressFromBaseUrl(now.address.baseUrl), listOf(former), have))
}
