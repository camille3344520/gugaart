package com.gugugaga.app.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gugugaga.app.AppGraph
import com.gugugaga.app.danmaku.DanmakuService
import com.gugugaga.app.nav.Route
import com.gugugaga.app.settings.PerfPref
import com.gugugaga.app.settings.SettingsStore
import com.gugugaga.app.settings.uiSettings
import com.gugugaga.core.DanmakuMatchInput
import com.gugugaga.danmaku.DanmakuCompute
import com.gugugaga.danmaku.DanmakuItem
import com.gugugaga.danmaku.heat.HeatFilter
import com.gugugaga.danmaku.heat.HeatPeak
import com.gugugaga.danmaku.heat.HeatView
import com.gugugaga.danmaku.heat.bucketsForWidth
import com.gugugaga.danmaku.heat.nextPeakAfter as heatNextPeakAfter
import com.gugugaga.danmaku.heat.peakNear as heatPeakNear
import com.gugugaga.danmaku.heat.quantizeBuckets
import com.gugugaga.danmaku.heat.rateAt as heatRateAt
import com.gugugaga.danmaku.match.DanmakuAnime
import com.gugugaga.danmaku.match.DanmakuLoader
import com.gugugaga.danmaku.match.DanmakuPhase
import com.gugugaga.danmaku.match.DanmakuState
import com.gugugaga.danmaku.match.INITIAL_DANMAKU
import com.gugugaga.danmaku.match.MatchCandidate
import com.gugugaga.danmaku.match.badgeOf
import com.gugugaga.danmaku.match.toMatchInput
import com.gugugaga.danmaku.render.BackendPreference
import com.gugugaga.danmaku.render.PlayerClockSample
import com.gugugaga.danmaku.render.prepareComments
import com.gugugaga.danmaku.render.RendererOptions
import com.gugugaga.danmaku.render.Tier
import com.gugugaga.danmaku.settings.DanmakuPrefs
import com.gugugaga.danmaku.settings.DanmakuEffect
import com.gugugaga.danmaku.settings.DanmakuSettings
import com.gugugaga.danmaku.settings.DanmakuWeight
import com.gugugaga.danmaku.settings.PerfTier
import com.gugugaga.danmaku.settings.parseDanmakuPrefsFromBlob
import com.gugugaga.danmaku.ui.DanmakuLayer
import com.gugugaga.danmaku.ui.DanmakuLayerState
import com.gugugaga.danmaku.ui.HeatStrip
import com.gugugaga.danmaku.ui.heatHeight
import com.gugugaga.danmaku.ui.rememberDanmakuHeat
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject










@Stable
class PlayerDanmaku(
    private val scope: CoroutineScope,
    private val settings: SettingsStore,
    private val prefsStore: PlayerPrefsStore,
    private val service: DanmakuService,

    private val matchInput: suspend (itemId: String) -> DanmakuMatchInput,

    private val mode: UiMode,
    tier: Tier,
    dprCap: Double,





    backend: BackendPreference = BackendPreference.Sprite,
    private val frameClockNow: () -> Double = PlayerTime::now,

    private val openSettings: () -> Unit = {},





    private val localKey: (itemId: String) -> String? = { null },




    private val log: (level: String, message: String) -> Unit = { _, _ -> },

    private val perf: (message: String) -> Unit = {},
) {
    val layer = DanmakuLayerState(RendererOptions(backend = backend, initialTier = tier, dprCap = dprCap, settings = prefsNow().render.forMode(mode)))


    var state by mutableStateOf(INITIAL_DANMAKU)
        private set


    internal var pictureAtMs: Double? = null


    private var startedAtMs: Double = 0.0


    var items by mutableStateOf<List<DanmakuItem>>(emptyList())
        private set


    var heat by mutableStateOf<HeatView?>(null)


    var heatBuckets by mutableIntStateOf(120)


    var playerPrefs by mutableStateOf(prefsStore.value)

    private var loader: DanmakuLoader? = null
    private var gen = 0
    private var itemId: String? = null
    private var startedFor: String? = null

    init {

        scope.launch { settings.state.map { parseDanmakuPrefsFromBlob(it).render.forMode(mode) }.distinctUntilChanged().collect { layer.setSettings(it) } }

        layer.onFirstComment = {
            val now = frameClockNow()
            val pic = pictureAtMs
            scope.launch { perf("danmaku first-comment on screen since-picture=${if (pic == null) "no-picture-yet" else "${(now - pic).toLong()}ms"} since-display-open=${(now - displayOpenedAtMs).toLong()}ms since-load-start=${(now - startedAtMs).toLong()}ms") }
        }
    }

    fun prefsNow(): DanmakuPrefs = parseDanmakuPrefsFromBlob(settings.value)


    val settingsState: kotlinx.coroutines.flow.StateFlow<JsonObject> get() = settings.state




    fun onItem(id: String) {
        if (id == itemId) return
        gen++
        loader?.dispose()
        loader = null
        itemId = id
        startedFor = null
        pictureAtMs = null
        displayOpenedAtMs = frameClockNow()
        if (items.isNotEmpty()) layer.load(emptyList())
        items = emptyList()
        state = INITIAL_DANMAKU
    }


    private var displayOpenedAtMs: Double = 0.0

    fun autoStart(enabled: Boolean, autoMatch: Boolean) {
        if (startedFor == itemId || !enabled || !autoMatch) return
        start(repick = false)
    }


    fun run() {
        start(repick = false)
    }


    fun repick() {
        start(repick = true)
    }

    fun pick(candidate: MatchCandidate) {
        loader?.pick(candidate)
    }

    suspend fun search(keyword: String): List<DanmakuAnime> = loader?.search(keyword) ?: emptyList()

    fun pickManual(anime: DanmakuAnime) {
        loader?.pickManual(anime)
    }


    fun onBadge(openPicker: () -> Unit) {
        if (state.phase == DanmakuPhase.Idle || state.phase == DanmakuPhase.Failed) run() else openPicker()
    }

    private fun start(repick: Boolean) {
        val id = itemId ?: return
        startedFor = id
        val g = gen
        scope.launch {
            var l = loader
            if (l == null) {
                startedAtMs = frameClockNow()
                val m = try {
                    service.matcher(prefsNow().sourcePriority).also { perf("danmaku phases matcher-init=${(frameClockNow() - startedAtMs).toLong()}ms") }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (g == gen) state = INITIAL_DANMAKU.copy(phase = DanmakuPhase.Failed, error = e.message ?: e.toString())
                    return@launch
                }
                if (g != gen) return@launch
                if (m == null) {
                    state = INITIAL_DANMAKU.copy(phase = DanmakuPhase.Unconfigured)
                    return@launch
                }
                l = DanmakuLoader(
                    scope = scope,
                    matcher = m,
                    getInput = { matchInput(id).toMatchInput() },
                    onState = { if (g == gen) state = it },
                    onItems = { list -> if (g == gen) deliver(list, g) },
                    localKey = localKey(id),

                    log = { line -> log("warn", line) },
                    perf = perf,
                )
                loader = l
            }
            if (repick) l.repick() else l.run()
        }
    }


    fun loadItems(list: List<DanmakuItem>) {
        items = list
        layer.load(list)
    }






    private suspend fun deliver(list: List<DanmakuItem>, g: Int) {
        val t0 = frameClockNow()
        val prepared = DanmakuCompute.run(DanmakuCompute.heavy(list.size)) { prepareComments(list) }
        if (g != gen) return
        val t1 = frameClockNow()
        items = list
        layer.load(list, prepared)
        perf("danmaku phases prepare=${(t1 - t0).toLong()}ms${if (DanmakuCompute.heavy(list.size)) "(worker)" else ""} adopt=${(frameClockNow() - t1).toLong()}ms comments=${list.size} load-start-to-ready=${(frameClockNow() - startedAtMs).toLong()}ms")
    }




    fun updateRender(vararg patch: Pair<String, JsonElement>) {
        settings.patch("danmaku", "render" to mergeRender(settings.value, patch.toMap()))
    }

    fun setHeat(patch: (PlayerPrefsData) -> PlayerPrefsData) = prefsStore.set(patch)




    val peaks: List<HeatPeak> get() = if (playerPrefs.heatPeaks) heat?.peaks.orEmpty() else emptyList()

    val query: HeatQuery = object : HeatQuery {
        override val hasPeaks: Boolean get() = peaks.isNotEmpty()


        override val reach: androidx.compose.ui.unit.Dp
            get() = if (heat != null && playerPrefs.heatmap) heatHeight(heatOpenHeight(mode), playerPrefs.heatSize.toDanmaku()) else 0.dp

        override fun peakNear(ms: Double, toleranceMs: Double): HeatPeakHit? =
            peaks.takeIf { it.isNotEmpty() }?.let { heatPeakNear(it, ms, toleranceMs) }?.let { HeatPeakHit(it.timeMs, it.perMinute) }

        override fun rateAt(ms: Double): Int? = heat?.let { heatRateAt(it.model, ms) }
    }

    fun nextPeak(positionMs: Double): Double? = heatNextPeakAfter(peaks, positionMs)?.timeMs

    fun dispose() {
        gen++
        loader?.dispose()
        loader = null
    }


    fun statsLine(): String? = layer.stats()?.let { s ->
        "${s.backend.id} · ${kotlin.math.round(s.fps).toInt()} fps · 屏上 ${s.onScreen} · 档位 ${s.tier.id} · 丢弃 ${s.dropped}"
    }


    val asksChoice: Boolean get() = state.phase == DanmakuPhase.Ambiguous




    fun slots(): PlayerSlots = PlayerSlots(
        danmaku = { host, modifier ->

            SideEffect { layer.clock = { f -> danmakuClockSample(host.clock.value, f, frameClockNow()) } }

            if (host.enabled && items.isNotEmpty()) {

                androidx.compose.runtime.LaunchedEffect(Unit) { perf("danmaku layer composed ${(frameClockNow() - displayOpenedAtMs).toLong()}ms after the item started") }
                if (LocalPlayerPreview.current?.noFrameLoop == true) Box(modifier.testTag("player-danmaku-layer"))
                else DanmakuLayer(layer, modifier.testTag("player-danmaku-layer"))
            }
        },
        heatStrip = { host, modifier -> HeatSlot(host, modifier) },
        danmakuSettings = { close, jump, picker, settings -> DanmakuPanelBody(this@PlayerDanmaku, close, jump, picker, settings) },
        onOpenDanmakuSettings = openSettings,
        nextPeakAfter = ::nextPeak,
        heatQuery = query,
        danmakuPicker = { close -> DanmakuPickerBody(this@PlayerDanmaku, close) },
        danmakuAsksChoice = { asksChoice },
        danmakuStats = ::statsLine,
        applyDanmakuHole = { rect -> layer.setDrawHole(rect) },
        danmakuStatus = { badgeOf(state).text },

        danmakuWarns = { val g = badgeGlyph(state.phase, prefsNow().render.enabled); g == BadgeGlyph.Warn },
    )

    @Composable
    private fun HeatSlot(host: HeatStripHost, modifier: Modifier) {
        val density = LocalDensity.current.density
        val v = heat
        val pp = playerPrefs

        Box(



            modifier.onSizeChanged { s -> if (s.width > 0) heatBuckets = quantizeBuckets(bucketsForWidth(s.width / density.toDouble())) },
            contentAlignment = Alignment.BottomCenter,
        ) {
            if (host.enabled && pp.heatmap && v != null && host.durationMs > 0) {
                val size = pp.heatSize.toDanmaku()

                val rest = heatHeight(heatBaseHeight(mode), size)
                val open = heatHeight(heatOpenHeight(mode), size)



                HeatStrip(
                    v,
                    progress = (host.positionMs.value / host.durationMs).toFloat(),
                    expanded = host.expanded,
                    restHeight = rest,
                    openHeight = open,
                    modifier = Modifier.testTag("player-heat")
                        .semantics {
                            contentDescription = "弹幕热力图：进度条上越亮的区间弹幕越多，共 ${v.model.total} 条、${v.peaks.size} 个高能点"
                        },
                    showPeaks = pp.heatPeaks,
                )
            }
        }
    }
}



@Composable
private fun WarmDanmakuFont(font: com.gugugaga.danmaku.settings.DanmakuFont) {
    com.gugugaga.danmaku.ui.rememberDanmakuFontFamily(font)
}




internal fun heatBaseHeight(mode: UiMode): androidx.compose.ui.unit.Dp = when (mode) {
    UiMode.Phone -> 28.dp
    UiMode.Desktop -> 32.dp
    UiMode.Tv -> 36.dp
}


internal fun heatOpenHeight(mode: UiMode): androidx.compose.ui.unit.Dp = when (mode) {
    UiMode.Phone -> 40.dp
    UiMode.Desktop -> 48.dp
    UiMode.Tv -> 48.dp
}

internal fun HeatSize.toDanmaku(): com.gugugaga.danmaku.settings.HeatSize = when (this) {
    HeatSize.Sm -> com.gugugaga.danmaku.settings.HeatSize.Small
    HeatSize.Md -> com.gugugaga.danmaku.settings.HeatSize.Medium
    HeatSize.Lg -> com.gugugaga.danmaku.settings.HeatSize.Large
}






internal fun danmakuClockSample(c: PlayerClock, frameMs: Double, playerNow: Double): PlayerClockSample =
    PlayerClockSample(c.positionMs, c.rate, c.paused, c.buffering, sampledAt = frameMs - (playerNow - c.sampledAt), durationMs = c.durationMs)


internal fun mergeRender(settings: JsonObject, patch: Map<String, JsonElement>): JsonObject {
    val cur = ((settings["danmaku"] as? JsonObject)?.get("render") as? JsonObject) ?: JsonObject(emptyMap())
    return JsonObject(LinkedHashMap(cur).also { it.putAll(patch) })
}












internal fun DanmakuSettings.forMode(mode: UiMode): DanmakuSettings = if (mode != UiMode.Tv) this else copy(
    opacity = 1.0,
    effect = DanmakuEffect.Outline,
    outlineWidthDp = 1.0,
    weight = DanmakuWeight.Medium,
    perfTier = PerfTier.Mid,
    fpsCap = 0,
    maxOnScreen = 0,
)


internal fun danmakuTier(perf: PerfPref, mode: UiMode): Tier = when (perf) {
    PerfPref.Low -> Tier.Low
    PerfPref.Mid -> Tier.Mid
    PerfPref.High -> Tier.High
    PerfPref.Auto -> if (mode == UiMode.Desktop) Tier.High else Tier.Mid
}






@Composable
internal fun rememberPlayerDanmaku(
    g: AppGraph,
    controller: PlayController,
    scope: CoroutineScope,
    prefsStore: PlayerPrefsStore,
    matchInput: suspend (itemId: String) -> DanmakuMatchInput,
): PlayerDanmaku {
    val mode = GuguTheme.dimens.mode
    val d = remember(controller) {
        PlayerDanmaku(
            scope, g.settings, prefsStore, g.danmaku, matchInput, mode,
            tier = danmakuTier(g.settings.value.uiSettings.perf, mode),


            dprCap = if (mode == UiMode.Tv) 1.0 else 3.0,

            openSettings = { g.nav.navigate(Route.Settings("danmaku")) },

            localKey = { id -> com.gugugaga.danmaku.match.embyLocalKey(g.session.session.value?.serverId.orEmpty(), id).takeIf { it.isNotEmpty() } },

            log = { level, message -> g.log.add(level, message) },
            perf = { message -> g.log.add("perf", message) },
        )
    }
    DisposableEffect(d) { onDispose { d.dispose() } }
    val settings by g.settings.state.collectAsState()
    val prefs = remember(settings) { parseDanmakuPrefsFromBlob(settings) }



    if (mode == UiMode.Tv) WarmDanmakuFont(prefs.render.font)
    val pp by prefsStore.state.collectAsState()
    SideEffect { d.playerPrefs = pp }


    val itemId by remember(controller) { controller.snapshot.map { it.itemId }.distinctUntilChanged() }.collectAsState(controller.value.itemId)
    LaunchedEffect(d, itemId) { d.onItem(itemId) }




    LaunchedEffect(d, itemId, prefs.render.enabled, prefs.autoMatch) { d.autoStart(prefs.render.enabled, prefs.autoMatch) }

    LaunchedEffect(d, itemId) {
        controller.snapshot.map { it.framedItemId }.first { it == itemId }
        d.pictureAtMs = PlayerTime.now()
    }


    val engine by controller.engineFlow.collectAsState()
    LaunchedEffect(engine) {
        engine?.events?.collect { e -> if (e is PlayerEvent.Seeked && !controller.isHolding) d.layer.seeked(e.positionMs) }
    }


    val clockDuration by remember(controller) { controller.clock.map { it.durationMs }.distinctUntilChanged() }.collectAsState(controller.clock.value.durationMs)
    val duration = clockDuration.takeIf { it > 0 } ?: controller.value.resolved?.durationMs?.toDouble() ?: 0.0
    val render = prefs.render
    val heat = rememberDanmakuHeat(
        items = d.items,
        active = render.enabled && pp.heatmap,
        filter = HeatFilter(render.modes, render.blockWords),
        offsetMs = render.offsetMs,
        durationMs = duration,
        buckets = d.heatBuckets,
    )
    SideEffect { d.heat = heat }
    return d
}
