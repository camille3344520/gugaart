package com.gugaart.ui.data

import androidx.compose.runtime.currentCompositeKeyHash
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.EmbyException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first









@Stable
class Load<T> internal constructor() {
    var value: T? by mutableStateOf(null)
        internal set
    var refreshing: Boolean by mutableStateOf(true)
        internal set


    var error: String? by mutableStateOf(null)
        internal set


    internal var astray: Boolean by mutableStateOf(false)


    val failed: String? get() = error.takeIf { value == null || astray }
    var showSkeleton: Boolean by mutableStateOf(false)
        internal set
    internal var generation by mutableIntStateOf(0)


    internal var run = 0





    var complete: Boolean by mutableStateOf(false)
        internal set


    val cutShort: Boolean get() = value != null && !complete && !refreshing && error != null


    internal var account: String? by mutableStateOf(null)


    internal var owner: String? by mutableStateOf(null)



    var valueKeys: List<Any?>? = null
        internal set


    val pending: Boolean get() = value == null && error == null


    fun retry() {
        generation++
    }
}








internal object LoadCache {
    private const val MAX = 48

    private class Entry(val value: Any?, val survivesDelete: Boolean)

    private val map = LinkedHashMap<List<Any?>, Entry>()

    fun get(key: List<Any?>): Any? {
        val e = map.remove(key) ?: return null
        map[key] = e
        return e.value
    }


    fun put(key: List<Any?>, value: Any?, survivesDelete: Boolean = false) {
        map.remove(key)
        map[key] = Entry(value, survivesDelete)
        while (map.size > MAX) map.remove(map.keys.first())
    }


    fun clearAfterDelete() {
        map.values.removeAll { !it.survivesDelete }
    }

    fun clear() = map.clear()
}


private class LoadPart(val value: Any?)


@Suppress("UNCHECKED_CAST")
private fun <T> Load<T>.seed(cached: Any?, keys: List<Any?>) {
    val v = (if (cached is LoadPart) cached.value else cached) as T?
    complete = v != null && cached !is LoadPart
    value = v
    valueKeys = if (v != null) keys else null
}


private fun <T> Load<T>.fail(message: String, keys: List<Any?>, other: ((List<Any?>, List<Any?>) -> Boolean)?) {
    astray = value != null && other?.invoke(valueKeys.orEmpty(), keys) == true
    error = message
}





val LocalPageVisit = androidx.compose.runtime.compositionLocalOf { 0 }


private val RETRY_AFTER_SEC = listOf(5, 15, 30)


const val SKELETON_DELAY_MS = 150L


fun friendlyError(e: Throwable): String {

    if (e is EmbyException) {
        when (e.kind) {
            EmbyException.Kind.Unauthorized -> return "登录已失效"
            EmbyException.Kind.Timeout -> return "服务器无响应"
            else -> Unit
        }
    }
    if (e is PrivateUnreadable) return PRIVATE_UNREADABLE
    val name = e::class.simpleName.orEmpty()
    val msg = e.message.orEmpty()
    return when {
        msg.contains("401") || msg.contains("Unauthorized", ignoreCase = true) -> "登录已失效"
        name.contains("Timeout", ignoreCase = true) || msg.contains("timeout", ignoreCase = true) -> "服务器无响应"
        msg.contains("Network", ignoreCase = true) -> "网络断开"
        else -> "无法连接服务器"
    }
}


enum class ErrorKind { Offline, Server, Auth, Private }





fun unreachableTitle(server: String?): String = "无法连接" + (server?.trim()?.takeIf { it.isNotEmpty() }?.let { "「$it」" } ?: "服务器")


fun errorKindOf(message: String): ErrorKind = when {
    message == PRIVATE_UNREADABLE -> ErrorKind.Private
    message.contains("登录已失效") -> ErrorKind.Auth
    message.contains("网络") -> ErrorKind.Offline
    else -> ErrorKind.Server
}









@Composable
fun <T> rememberLoad(vararg keys: Any?, survivesDelete: Boolean = false, loader: suspend (EmbyClient) -> T): Load<T> =
    rememberLoadSteps(*keys, survivesDelete = survivesDelete) { c, _ -> loader(c) }




















@Composable
fun <T> rememberLoadSteps(
    vararg keys: Any?,
    behind: ((part: T, shown: T) -> Boolean)? = null,
    freshen: ((part: T, shown: T) -> T)? = null,
    survivesDelete: Boolean = false,
    stale: ((T) -> Boolean)? = null,
    other: ((was: List<Any?>, now: List<Any?>) -> Boolean)? = null,
    loader: suspend (EmbyClient, emit: (T) -> Unit) -> T,
): Load<T> {
    val graph = LocalGraph.current
    val session by graph.session.session.collectAsState()

    val remote = LocalBrowseServer.current
    val client = if (remote != null) remote.client else session?.client
    val owner = if (remote != null) "remote:${remote.serverId}" else session?.let { "${it.serverId}/${it.userId}" }

    val stamp = Privacy.stamp()
    val account = owner?.plus(stamp)
    val site = currentCompositeKeyHash
    val keyList = keys.toList()
    val offMain = com.gugaart.ui.idle.LocalIdleClock.current != null
    val visit = LocalPageVisit.current

    val load = remember {
        Load<T>().also { l ->
            l.seed(LoadCache.get(listOf(account, site) + keyList), keyList)
            if (l.value != null) l.account = account
            l.owner = owner
        }
    }
    LaunchedEffect(client, load.generation, remote?.failed, visit, stamp, *keys) {
        if (client == null) {

            if (remote?.failed == true) {
                load.fail(unreachableTitle(remote.name), keyList, other)
                load.refreshing = false
            }
            return@LaunchedEffect
        }
        if (accountSwitched(load.account, account)) {


            @Suppress("UNCHECKED_CAST")
            val kept = if (load.owner == owner && Privacy.light) withoutPrivate(load.value) { t -> Privacy.hides(client, RemoteRef.plain(t.id), t.seriesId?.let(RemoteRef::plain)) == true } as T? else null

            if (kept != null) load.value = kept else load.seed(LoadCache.get(listOf(account, site) + keyList), keyList)
            load.error = null
        }
        load.account = account
        load.owner = owner
        if (load.valueKeys != keyList) {

            load.complete = false

            if (other != null) LoadCache.get(listOf(account, site) + keyList)?.let { load.seed(it, keyList) }
        }

        if (other?.invoke(load.valueKeys.orEmpty(), keyList) != true) load.astray = false
        load.refreshing = true
        val run = ++load.run

        var left: Any? = null
        val emit: (T) -> Unit = { step ->
            val shown = load.value
            if (behind != null && shown != null && load.valueKeys == keyList && behind(step, shown)) {

                val now = freshen?.invoke(step, shown)
                if (now != null && now !== shown && load.run == run) {
                    load.value = now
                    left = if (load.complete) now else LoadPart(now)
                }
            } else if (load.run == run) {
                load.complete = false
                load.valueKeys = keyList
                load.value = step
                load.error = null
                load.showSkeleton = false
                if (behind != null) left = LoadPart(step)
            }
        }
        try {
            val v = if (offMain) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { loader(client, emit) } else loader(client, emit)
            load.valueKeys = keyList
            load.value = v
            load.complete = true
            load.error = null
            left = null
            LoadCache.put(listOf(account, site) + keyList, v, survivesDelete)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            load.fail(friendlyError(e), keyList, other)

            if (remote == null && com.gugugaga.app.session.isUnreachable(e)) graph.session.reportUnreachable()
        } finally {
            left?.let { LoadCache.put(listOf(account, site) + keyList, it, survivesDelete) }
            if (load.run == run) {
                load.refreshing = false
                load.showSkeleton = false
            }
        }
    }

    val stuck by remember(load) { derivedStateOf { load.value.let { it == null || load.astray || stale?.invoke(it) == true } && load.error?.let { errorKindOf(it) != ErrorKind.Auth } == true } }
    LaunchedEffect(client, stuck, *keys) {
        if (stuck && client != null) for (s in RETRY_AFTER_SEC) {
            delay(s * 1000L)
            snapshotFlow { load.refreshing }.first { !it }
            load.retry()
        }
    }
    OnAppReturn(awayMs = 0L) { if (stuck) load.retry() }
    LaunchedEffect(client, load.generation, *keys) {
        if (load.value == null) {
            delay(SKELETON_DELAY_MS)
            if (load.value == null && load.error == null) load.showSkeleton = true
        }
    }
    return load
}


fun accountSwitched(previous: String?, now: String?): Boolean = previous != null && now != null && previous != now
