package com.gugaart.ui.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import kotlinx.coroutines.CancellationException









object ItemManage {

    val deleted = mutableStateMapOf<String, Boolean>()


    private val adminBy = mutableStateMapOf<String, Boolean>()

    fun isDeleted(id: String): Boolean = deleted.containsKey(id)


    @Composable
    fun canManage(): Boolean {
        val g = LocalGraph.current
        val s by g.session.session.collectAsState()
        val session = s ?: return false
        val key = "${session.serverId}/${session.userId}"
        LaunchedEffect(key) {
            if (!adminBy.containsKey(key)) {
                adminBy[key] = try {
                    session.client.getCurrentUser().policy?.isAdministrator != false
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    true
                }
            }
        }
        return adminBy[key] == true
    }


    suspend fun refresh(g: AppGraph, id: String): String = run(g, "已请求刷新元数据") { refreshItem(id) }


    suspend fun scan(g: AppGraph, id: String): String = run(g, "已请求扫描文件") { scanItem(id) }


    suspend fun delete(g: AppGraph, t: Title): String? {
        val client = com.gugaart.ui.data.RemoteBrowse.contentClient(g) ?: return "未登录"
        return try {
            client.deleteItem(t.id)
            deleted[t.id] = true
            g.queries.clear()
            LoadCache.clearAfterDelete()
            com.gugaart.ui.screens.home.HomeStore.drop(client, t.id)
            if ((g.nav.route as? Route.Item)?.id?.let { RemoteRef.plain(it) } == t.id) g.nav.pop()
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "删除失败：" + serverProblem(e)
        }
    }

    private suspend fun run(g: AppGraph, ok: String, call: suspend com.gugugaga.core.EmbyClient.() -> Unit): String {
        val client = com.gugaart.ui.data.RemoteBrowse.contentClient(g) ?: return "未登录"
        return try {
            client.call()
            ok
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "失败：" + serverProblem(e)
        }
    }
}
