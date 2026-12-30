package com.gugaart.ui.tvbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.tvbox.DepotEntry
import com.gugaart.ui.wide.WideNav
import com.gugaart.ui.wide.WideTab
import com.gugugaga.app.nav.NavController
import com.gugugaga.app.nav.Route







enum class TvBoxManageStep { Menu, Rename, Depot, Remove }


@Stable
class TvBoxSubManage {
    var id: String? by mutableStateOf(null)
        private set

    var step: TvBoxManageStep by mutableStateOf(TvBoxManageStep.Menu)
        private set


    var draft: String by mutableStateOf("")


    var depots: List<DepotEntry>? by mutableStateOf(null)
        private set


    var reading: Boolean by mutableStateOf(false)
        private set


    var depotProblem: String? by mutableStateOf(null)
        private set


    internal var asked: Int by mutableIntStateOf(0)
        private set

    val sub: TvBoxSub? get() = id?.let { want -> TvBoxHub.subs.firstOrNull { it.id == want } }

    fun open(id: String) {
        this.id = id
        go(TvBoxManageStep.Menu)
        draft = ""
        depotProblem = null
    }

    fun close() {
        id = null
        go(TvBoxManageStep.Menu)
    }


    fun go(to: TvBoxManageStep) {
        if (to == TvBoxManageStep.Rename) draft = sub?.name.orEmpty()
        reading = false
        depots = null
        step = to
    }


    fun askDepots() {
        if (reading) return
        reading = true
        asked++
    }


    internal suspend fun readDepots() {
        val want = id
        val turn = asked
        if (want == null || !reading) return
        val got = TvBoxHub.depots(want)
        if (id != want || asked != turn || !reading) return
        reading = false
        depotProblem = if (got == null) TvBoxManageCopy.DEPOT_FAILED else if (got.isEmpty()) TvBoxManageCopy.DEPOT_NONE else null
        if (!got.isNullOrEmpty()) {
            depots = got
            step = TvBoxManageStep.Depot
        }
    }


    @Composable
    internal fun ReadDepots() = LaunchedEffect(asked) { readDepots() }


    @Composable
    internal fun depotNote(): String? = if (rememberLate(reading, LATE_MS)) TvBoxManageCopy.DEPOT_WAIT else depotProblem


    internal fun depotFailed(note: String?): Boolean = note != null && note != TvBoxManageCopy.DEPOT_WAIT

    private companion object {
        const val LATE_MS = 150L
    }
}

object TvBoxManageCopy {
    const val RENAME = "重命名"
    const val NAME = "名称"
    const val RELOAD = "刷新订阅"
    const val DEPOT = "更换仓库"
    const val REMOVE = "移除订阅"
    const val REMOVE_OK = "移除"
    const val DEPOT_WAIT = "正在加载仓库列表"
    const val DEPOT_FAILED = "仓库列表加载失败"
    const val DEPOT_NONE = "此订阅没有可选的仓库"

    fun removeTitle(name: String): String = "移除「$name」？"


    fun removeNotes(using: Boolean, emby: Boolean): List<String> = listOfNotNull(
        when {
            !using -> null
            emby -> "移除后切换到媒体服务器"
            else -> "移除后返回登录页"
        },
        "来自此订阅的观看记录和收藏将无法播放",
    )
}


internal fun tvboxSubNote(s: TvBoxSub): String = when {
    TvBoxHub.refreshing(s.id) -> "正在刷新"
    s.id == TvBoxHub.activeId -> "使用中"
    else -> stateNote(s.id)
}


fun removeTvBox(id: String, nav: NavController, wide: WideNav) {
    val using = TvBoxHub.activeId == id
    TvBoxHub.remove(id)
    if (!using) return
    wide.tab = WideTab.Home
    nav.reset(Route.Home)
}
