package com.gugaart.ui.tv

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gugaart.ui.Today
import com.gugaart.ui.components.ErrorView
import com.gugaart.ui.components.Skeleton
import com.gugaart.ui.components.StateView
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.tv.detail.TvCollection
import com.gugaart.ui.tv.detail.TvMovie
import com.gugaart.ui.tv.detail.TvPersonScreen
import com.gugaart.ui.tv.detail.TvSeriesScreen
import com.gugugaga.app.ui.LocalGraph





internal object TvTitlePeekCache {
    private const val MAX = 128

    private val map = LinkedHashMap<String, Title>()


    fun forget() = map.clear()

    fun putAll(account: String?, items: List<Title>) {
        if (account == null || items.isEmpty()) return
        for (t in items) {
            val k = "$account/${t.id}"
            map.remove(k)
            map[k] = t
            val sid = t.seriesId
            if (sid != null && sid != t.id && "$account/$sid" !in map) {
                map["$account/$sid"] = t.copy(id = sid, kind = Kind.Series, name = t.seriesName ?: t.name, episodeNo = null, seasonNo = null, seriesId = null)
            }
        }
        while (map.size > MAX) map.remove(map.keys.first())
    }

    internal fun clear() = map.clear()

    fun get(account: String?, id: String): Title? {
        if (account == null) return null
        val k = "$account/$id"
        val v = map.remove(k) ?: return null
        map[k] = v
        return v
    }
}







@Composable
fun TvItemScreen(id: String, today: Today) {

    com.gugaart.ui.data.RemoteRef.parse(id)?.let { ref ->
        com.gugaart.ui.data.RemoteBrowseHost(ref) { TvItemScreen(ref.itemId, today) }
        return
    }
    val g = LocalGraph.current
    val session by g.session.session.collectAsState()
    val remote = com.gugaart.ui.data.LocalBrowseServer.current
    val account = if (remote != null) null else session?.let { "${it.serverId}/${it.userId}" }

    val peek = remember(account, id) { if (remote != null) null else TvTitlePeekCache.get(account, id) }
    val item = rememberLoad("tv-item", id) { c -> c.titleOf(c.getItem(id)) }

    val seed = com.gugaart.ui.presswork.LocalIssueLayer.current?.preview?.takeIf { it.id == id }
    val t = item.value ?: peek ?: seed
    when {
        t == null && item.error != null -> TvPage("", "DETAIL", today) { ErrorView(item.error!!, item::retry) }
        t == null -> TvPage("", "DETAIL", today) { if (item.showSkeleton) Skeleton(Modifier.padding(top = 60.dp).width(620.dp).height(120.dp)) }
        t.kind == Kind.Series -> TvSeriesScreen(t.id, today, preview = t)
        t.kind == Kind.Person -> TvPersonScreen(t.id, today)
        t.kind == Kind.Movie || t.kind == Kind.Episode -> TvMovie(t, today)
        t.kind == Kind.BoxSet -> TvCollection(t, today)
        else -> TvPage(t.name, "DETAIL", today) { StateView("state-coming", "摆稿纸", "无法显示", "暂不支持此类型的内容") }
    }
}