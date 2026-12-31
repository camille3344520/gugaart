package com.gugaart.ui.screens

import com.gugaart.ui.presswork.topMelt
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.ui.chrome.PhoneTabBarSpec
import com.gugaart.ui.chrome.tabBarSunk
import com.gugaart.ui.components.BoxButton
import com.gugaart.ui.data.Title
import com.gugaart.ui.servers.isJellyfin
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaMotion
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.ds.icons.GuguIcon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch









@Stable
class PageChrome(shared: PageChrome? = null) {
    private var ink by mutableStateOf<Color?>(null)


    var inked: Boolean by mutableStateOf(false)
        private set


    var spot: Color?
        get() = ink
        set(value) {
            if (value == ink) return
            inked = ink != null
            ink = value
        }


    var tabBarSunk: Boolean by mutableStateOf(false)
        private set
    private var anchor = 0f

    fun reportScroll(scroll: Float, max: Float, returnPx: Float) {
        val (sunk, a) = tabBarSunk(tabBarSunk, anchor, scroll, max, returnPx)
        tabBarSunk = sunk
        anchor = a
    }

    fun resetScroll() {
        tabBarSunk = false
        anchor = 0f
    }


    var scrollTopTick: Int by mutableStateOf(0)
        private set

    fun requestScrollTop() {
        scrollTopTick++
    }


    val favorites: androidx.compose.runtime.snapshots.SnapshotStateMap<String, Boolean> = shared?.favorites ?: mutableStateMapOf()
    val played: androidx.compose.runtime.snapshots.SnapshotStateMap<String, Boolean> = shared?.played ?: mutableStateMapOf()

    val resumeHidden: androidx.compose.runtime.snapshots.SnapshotStateMap<String, Boolean> = shared?.resumeHidden ?: mutableStateMapOf()

    fun isFavorite(t: Title): Boolean = favorites[t.id] ?: t.favorite
    fun isFavorite(id: String, fallback: Boolean): Boolean = favorites[id] ?: fallback
    fun isPlayed(id: String, fallback: Boolean): Boolean = played[id] ?: fallback
}

val LocalChrome = staticCompositionLocalOf { PageChrome() }


@Composable
fun ReportScroll(scroll: ScrollState) {
    val chrome = LocalChrome.current
    val returnPx = with(LocalDensity.current) { PhoneTabBarSpec.RETURN_DP.toPx() }

    LaunchedEffect(scroll, chrome, returnPx) {
        androidx.compose.runtime.snapshotFlow { scroll.value to scroll.maxValue }.collect { (v, max) -> chrome.reportScroll(v.toFloat(), max.toFloat(), returnPx) }
    }
    ScrollsToTop { scroll.animateScrollTo(0) }
}






@Composable
fun ScrollsToTop(toTop: suspend () -> Unit) {
    val chrome = LocalChrome.current
    val shown = com.gugaart.ui.idle.LocalPageShown.current
    val since = androidx.compose.runtime.remember { chrome.scrollTopTick }
    val tick = chrome.scrollTopTick
    LaunchedEffect(tick) { if (tick != since && shown) toTop() }
}





fun AppGraph.toggleFavorite(chrome: PageChrome, id: String, now: Boolean, onDone: (Boolean) -> Unit = {}) {
    val next = !now
    chrome.favorites[id] = next

    val client = com.gugaart.ui.data.RemoteBrowse.contentClient(this) ?: return
    scope.launch {
        try {
            client.setFavorite(id, next)
            onDone(next)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            chrome.favorites[id] = now
        }
    }
}


internal object PlayedMarks {
    var count by mutableIntStateOf(0)
        private set

    suspend fun wrote() {

        com.gugaart.ui.data.ItemFetch.forget()
        count++
    }
}


@Composable
internal fun CatchUpWhenMarked(load: com.gugaart.ui.data.Load<*>) {
    val count = PlayedMarks.count
    val last = remember { intArrayOf(count) }
    LaunchedEffect(count) {
        if (count != last[0]) load.retry()
        last[0] = count
    }
}

fun AppGraph.togglePlayed(chrome: PageChrome, id: String, now: Boolean, onDone: (Boolean) -> Unit = {}) {
    val next = !now
    chrome.played[id] = next
    val client = com.gugaart.ui.data.RemoteBrowse.contentClient(this) ?: return
    scope.launch {
        try {
            client.setPlayed(id, next)
            PlayedMarks.wrote()
            onDone(next)

            com.gugaart.ui.trakt.TraktService.markFromEmby(client, id, next)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            chrome.played[id] = now
        }
    }
}






fun AppGraph.hideFromResume(chrome: PageChrome, id: String) {
    if (!canHideFromResume()) {
        com.gugaart.ui.components.AppTip.show(HIDE_UNSUPPORTED)
        return
    }
    chrome.resumeHidden[id] = true
    val client = com.gugaart.ui.data.RemoteBrowse.contentClient(this) ?: return
    scope.launch {
        try {

            for (each in listOf(id) + com.gugaart.ui.screens.home.ResumeTwins.of(id)) {
                client.hideFromResume(each, true)
                com.gugaart.ui.screens.home.HomeStore.drop(client, each, resumeOnly = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            chrome.resumeHidden.remove(id)
            val unsupported = (e as? com.gugugaga.core.EmbyException)?.status == 404
            com.gugaart.ui.components.AppTip.show(if (unsupported) HIDE_UNSUPPORTED else "移除失败 · 请稍后重试")
        }
    }
}

private const val HIDE_UNSUPPORTED = "移除失败 · 服务器不支持此操作"


fun AppGraph.canHideFromResume(): Boolean = com.gugaart.ui.data.RemoteBrowse.contentClient(this)?.isJellyfin != true


fun com.gugaart.ui.screens.home.HomeData.withoutHidden(hidden: Map<String, Boolean>): com.gugaart.ui.screens.home.HomeData {
    if (hidden.isEmpty() || resume.none { hidden[it.id] == true }) return this
    val kept = resume.filter { hidden[it.id] != true }
    return copy(resume = kept, resumeTotal = (resumeTotal - (resume.size - kept.size)).coerceAtLeast(kept.size))
}


fun AppGraph.open(id: String) = nav.navigate(Route.Item(com.gugaart.ui.data.RemoteBrowse.wrap(nav, id)))


fun AppGraph.play(id: String, startMs: Long? = null) = playback.play(Route.Play(com.gugaart.ui.data.RemoteBrowse.wrap(nav, id), startMs = startMs))





@Composable
fun scrolledPast(scroll: androidx.compose.foundation.ScrollState, px: Float): Boolean {
    val past = androidx.compose.runtime.remember(scroll, px) { androidx.compose.runtime.derivedStateOf { scroll.value > px } }
    return past.value
}


@Composable
fun StatusBand(solid: Boolean, modifier: Modifier = Modifier) {
    val a = animateFloatAsState(if (solid) 1f else 0f, tween(GugaMotion.BAND_SOLID_MS), label = "band")
    Box(modifier.fillMaxWidth().height(Guga.dimens.statusBar).topMelt(Guga.dimens.statusBar, { a.value }))
}





@Composable
fun BackRow(title: String, solid: Boolean, onBack: () -> Unit, modifier: Modifier = Modifier, favorite: Boolean? = null, onFavorite: (() -> Unit)? = null, onMore: (() -> Unit)? = null) {
    val band = animateFloatAsState(if (solid) 1f else 0f, tween(GugaMotion.BAND_SOLID_MS), label = "backrow")
    Box(modifier.fillMaxWidth().topMelt(Guga.dimens.statusBar + BACK_ROW, { band.value }).testTag(if (solid) "back-row-solid" else "back-row")) {
        Row(Modifier.padding(top = Guga.dimens.statusBar).fillMaxWidth().height(BACK_ROW).padding(horizontal = Guga.dimens.margin - 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BoxButton(GuguIcon.ChevronLeft, "返回", onBack, onImage = !solid)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                BasicText(
                    title,
                    Modifier.graphicsLayer { alpha = band.value },
                    style = Guga.song(Guga.type.row, FontWeight.Black, letterSpacing = 0.2.em),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onFavorite != null) BoxButton(GuguIcon.Heart, if (favorite == true) "取消收藏" else "收藏", onFavorite, onImage = !solid, selected = favorite == true)
            if (onMore != null) BoxButton(GuguIcon.Ellipsis, "更多", onMore, onImage = !solid)
        }
    }
}


private val BACK_ROW = 50.dp





data class ScreenPreset(

    val homeIssue: Int = 0,

    val scroll: Int = 0,

    val wallPanel: String? = null,
    val wallLibrary: String? = null,
    val wallGenres: Set<String> = emptySet(),
    val wallDecades: Set<String> = emptySet(),

    val season: Int? = null,
    val episodePage: Int = 0,
    val volumesOpen: Boolean = false,

    val textTitles: Boolean = false,

    val query: String? = null,

    val playerControls: Boolean = true,

    val playerPin: Boolean = false,
    val playerPanel: String? = null,

    val playerLocked: Boolean = false,
    val playerBuffer: Boolean = false,

    val state: String? = null,

    val wideTab: String? = null,

    val focus: String? = null,
)

val LocalPreset = staticCompositionLocalOf { ScreenPreset() }
