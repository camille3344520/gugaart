package com.gugaart.ui.desktop

import androidx.compose.runtime.Composable
import com.gugaart.ui.Today
import com.gugaart.ui.components.LoadingView
import com.gugaart.ui.components.StateView
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.data.getItemShared
import com.gugaart.ui.desktop.detail.DesktopMovie
import com.gugaart.ui.desktop.detail.DesktopPerson
import com.gugaart.ui.desktop.detail.DesktopSeries
import com.gugaart.ui.desktop.detail.DesktopSet
import com.gugaart.ui.presswork.LocalIssueLayer
import com.gugaart.ui.desktop.detail.DetailMessage





@Composable
fun DesktopItemScreen(id: String, today: Today) {

    com.gugaart.ui.tvbox.TvBoxRef.parse(id)?.let { ref ->
        com.gugaart.ui.tvbox.TvBoxDesktopDetail(ref, today)
        return
    }

    com.gugaart.ui.data.RemoteRef.parse(id)?.let { ref ->
        com.gugaart.ui.data.RemoteBrowseHost(ref) { DesktopItemScreen(ref.itemId, today) }
        return
    }
    val item =rememberLoad("item", id) { c -> c.titleOf(c.getItemShared(id)) }

    val seed = LocalIssueLayer.current?.preview?.takeIf { it.id == id && it.kind == Kind.Movie && item.error == null }
    val t = item.value ?: seed
    when {
        t == null && item.error != null -> DesktopErrorPage(item.error!!, item::retry)
        t == null -> DetailMessage { if (item.showSkeleton) LoadingView() }
        t.kind == Kind.Series -> DesktopSeries(t.id, today)

        t.kind == Kind.Episode -> t.seriesId?.let { DesktopSeries(it, today, selected = t) } ?: DesktopMovie(t, today)
        t.kind == Kind.Movie -> DesktopMovie(t, today, ready = item.value != null)
        t.kind == Kind.Person -> DesktopPerson(t.id, today)
        t.kind == Kind.BoxSet -> DesktopSet(t, today)
        else -> DesktopPage { StateView("state-coming", "摆稿纸", "这一场还在筹备", "这一种条目敬请期待。") }
    }
}
