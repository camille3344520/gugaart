package com.gugaart.ui.tvbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.tvbox.TvEpisode
import com.gugaart.tvbox.TvPlayLine
import com.gugaart.tvbox.TvVodDetail
import com.gugaart.tvbox.pan.PanAccount
import com.gugaart.tvbox.pan.PanDrive
import com.gugaart.tvbox.pan.PanDrives
import com.gugaart.tvbox.pan.PanException
import com.gugaart.tvbox.pan.PanFile
import com.gugaart.tvbox.pan.PanKind
import com.gugaart.tvbox.pan.PanLinks
import com.gugaart.tvbox.pan.PanQr
import com.gugaart.tvbox.pan.PanQrState
import com.gugaart.tvbox.pan.PanShareRef
import com.gugaart.tvbox.pan.PanStream
import com.gugaart.ui.Today
import com.gugaart.ui.components.LoadingView
import com.gugaart.ui.components.StateView
import com.gugaart.ui.components.typingTarget
import com.gugaart.ui.data.Rules
import com.gugaart.ui.desktop.DeskChip
import com.gugaart.ui.desktop.DeskPageHead
import com.gugaart.ui.desktop.DesktopKeys
import com.gugaart.ui.desktop.DesktopPage
import com.gugaart.ui.desktop.rsp
import com.gugaart.ui.qr.QrImage
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.KeyValueStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * 网盘（plan-tvbox.md T2 的界面那一半）：夸克 / UC / 阿里云盘 扫码登录 → 「我的网盘」像片库一样一层层点进去，视频直接用我们的播放器放；
 * 贴分享链接也能打开。凭据只进安全存储（Windows 是 DPAPI），界面上、日志里都不出现。
 *
 * 路由：和 TVBox 的片子同一种 id（[TvBoxRef]）——站点写成 `pan:<网盘>`（我的网盘）或 `share:<网盘>:<分享 id>:<提取码>`，
 * 片子 id = 目录 id（根目录 = 空串）；播放 = 这个目录里第几个视频。
 */

internal const val PAN_SITE = "pan:"
internal const val SHARE_SITE = "share:"
internal const val PAN_SUB = "pan"

fun panName(k: PanKind): String = when (k) {
    PanKind.Quark -> "夸克网盘"
    PanKind.UC -> "UC 网盘"
    PanKind.Ali -> "阿里云盘"
}

/** 扫码用哪个手机 App。 */
internal fun panApp(k: PanKind): String = when (k) {
    PanKind.Quark -> "夸克 App"
    PanKind.UC -> "UC 浏览器"
    PanKind.Ali -> "阿里云盘 App"
}

/** 路由里的「站点」→ 哪个网盘、是不是分享。 */
internal data class PanPlace(val kind: PanKind, val share: PanShareRef?) {
    val site: String get() = if (share == null) PAN_SITE + kind.name else "$SHARE_SITE${kind.name}:${share.shareId}:${share.passcode.orEmpty()}"

    companion object {
        fun parse(site: String): PanPlace? = when {
            site.startsWith(PAN_SITE) -> PanKind.entries.firstOrNull { it.name == site.removePrefix(PAN_SITE) }?.let { PanPlace(it, null) }
            site.startsWith(SHARE_SITE) -> {
                val parts = site.removePrefix(SHARE_SITE).split(':')
                val kind = PanKind.entries.firstOrNull { it.name == parts.getOrNull(0) }
                val id = parts.getOrNull(1)
                if (kind == null || id.isNullOrEmpty()) null else PanPlace(kind, PanShareRef(kind, id, parts.getOrNull(2)?.takeIf { it.isNotEmpty() }))
            }
            else -> null
        }
    }
}

/** 登录过的网盘：凭据在安全存储，昵称在本机。 */
object PanAccounts {
    private const val CRED = "gugaart.pan.cred."
    private const val NAME = "gugaart.pan.name."

    private var secure: KeyValueStore? = null
    private var local: LocalStore? = null
    private var scope: CoroutineScope? = null
    private val creds = HashMap<PanKind, String>()
    val names = mutableStateMapOf<PanKind, String>()
    private val drives = HashMap<PanKind, PanDrive>()

    /** 离屏截图：一打开就展开这个网盘的扫码框。应用里永远是 null。 */
    internal var openQrForTest: PanKind? = null

    private const val SAVE_OK = "gugaart.pan.saveok."

    /** 夸克 / UC 的分享要先存进网盘：用户点过一次「存进去再放」就记住（按网盘记，以后不再问）。 */
    val saveAllowed = mutableStateMapOf<PanKind, Boolean>()

    fun allowSave(k: PanKind) {
        saveAllowed[k] = true
        local?.set(SAVE_OK + k.name, "1")
    }

    fun saveOk(k: PanKind): Boolean = saveAllowed[k] == true

    fun bind(g: AppGraph) {
        if (secure != null) return
        secure = g.deps.secure
        local = g.deps.local
        scope = g.scope
        for (k in PanKind.entries) g.deps.local.get(NAME + k.name)?.let { names[k] = it }
        for (k in PanKind.entries) if (g.deps.local.get(SAVE_OK + k.name) == "1") saveAllowed[k] = true
        g.scope.launch {
            for (k in PanKind.entries) runCatching { g.deps.secure.get(CRED + k.name) }.getOrNull()?.let { creds[k] = it }
        }
    }

    fun signedIn(k: PanKind): Boolean = names.containsKey(k)

    suspend fun credentials(k: PanKind): String = creds[k] ?: secure?.get(CRED + k.name)?.also { creds[k] = it } ?: ""

    fun drive(k: PanKind): PanDrive = drives.getOrPut(k) {
        PanDrives.of(k, listener = { kind, _, new ->
            creds[kind] = new
            scope?.launch { runCatching { secure?.set(CRED + kind.name, new) } }
        })
    }

    suspend fun signIn(a: PanAccount) {
        creds[a.kind] = a.credentials
        names[a.kind] = a.nickname.ifBlank { panName(a.kind) }
        secure?.set(CRED + a.kind.name, a.credentials)
        local?.set(NAME + a.kind.name, names[a.kind]!!)
    }

    /** 登录失效（网盘说的）：只去掉「已登录」，下次要用时弹扫码。 */
    fun forget(k: PanKind) {
        names.remove(k)
        local?.remove(NAME + k.name)
    }

    fun signOut(k: PanKind) {
        creds.remove(k)
        names.remove(k)
        local?.remove(NAME + k.name)
        scope?.launch { runCatching { secure?.remove(CRED + k.name) } }
    }
}

/** 点开过的目录（整目录取完，最多 20 页）；播放器的「选集」就是这个目录里的视频。 */
object PanFolders {
    private val files = HashMap<String, List<PanFile>>()
    /** 目录 id → 名字（点进去的时候记下，页头用）。 */
    val titles = HashMap<String, String>()

    private fun key(site: String, folder: String) = "$site|$folder"

    fun cached(site: String, folder: String): List<PanFile>? = files[key(site, folder)]

    internal suspend fun load(place: PanPlace, folder: String): List<PanFile> {
        cached(place.site, folder)?.let { return it }
        val drive = PanAccounts.drive(place.kind)
        val cred = PanAccounts.credentials(place.kind)
        val out = ArrayList<PanFile>()
        var cursor: String? = null
        var pages = 0
        do {
            val page = if (place.share == null) drive.list(cred, folder.ifEmpty { null }, cursor) else drive.shareList(cred, place.share, folder.ifEmpty { null }, cursor)
            out.addAll(page.files)
            cursor = page.nextCursor
            pages++
        } while (cursor != null && pages < 20)
        files[key(place.site, folder)] = out
        return out
    }

    fun videos(site: String, folder: String): List<PanFile> = cached(site, folder).orEmpty().filter { it.isVideo }

    /** 播放器要的：这个目录 = 一部「片」，视频 = 选集。 */
    fun detailOf(ref: TvBoxRef): TvVodDetail? {
        val vids = videos(ref.site, ref.vod)
        if (vids.isEmpty()) return null
        val place = PanPlace.parse(ref.site) ?: return null
        val title = titles[ref.site + "|" + ref.vod] ?: panName(place.kind)
        return TvVodDetail(
            siteKey = ref.site, id = ref.vod, name = title, pic = null, typeName = "网盘", year = null, area = null, actor = null,
            director = null, content = null, remarks = null,
            lines = listOf(TvPlayLine(panName(place.kind), vids.map { TvEpisode(it.name, it.id) })),
        )
    }

    /** 播放：取这一个文件的流（原画优先）。 */
    suspend fun streams(ref: TvBoxRef, episode: Int): List<PanStream> {
        val place = PanPlace.parse(ref.site) ?: throw fail("不是网盘里的文件")
        val file = videos(ref.site, ref.vod).getOrNull(episode) ?: throw fail("目录还没打开，回网盘页再点一次")
        val drive = PanAccounts.drive(place.kind)
        val cred = PanAccounts.credentials(place.kind)
        return try {
            when {
                place.share == null -> drive.streams(cred, file)
                drive.shareStreamsWithoutSave -> drive.shareStreams(cred, place.share, file)
                PanAccounts.saveOk(place.kind) -> drive.saveAndPlay(cred, place.share, file)
                else -> throw fail("夸克 / UC 的分享要先转存")
            }
        } catch (e: PanException) {
            // 登录失效：本机记的昵称去掉，下次点播放会弹扫码
            if (e.reason == PanException.Reason.Auth) PanAccounts.forget(place.kind)
            throw fail(panProblem(e))
        }
    }
}

internal fun panProblem(e: PanException): String = when (e.reason) {
    PanException.Reason.Auth -> "网盘登录已失效，重新扫码"
    PanException.Reason.Passcode -> "提取码不对"
    PanException.Reason.ShareGone -> "这个分享已经失效了"
    PanException.Reason.NeedsSave -> "要先转存到网盘"
    PanException.Reason.RateLimited -> "网盘说太频繁了，过一会儿再试"
    PanException.Reason.Network -> "连不上网盘"
    PanException.Reason.Api -> "网盘出错了：" + (e.message ?: "").take(40)
}

/* ------------------------------------------------------------------ 播放前弹出来的扫码框 */

/** 要用某个网盘但没登录：弹一个扫码框，扫完接着做 [then]（播放 / 打开分享）。登录着就直接做。 */
object PanLoginPrompt {
    var kind: PanKind? by mutableStateOf(null)
        private set
    private var then: (() -> Unit)? = null

    fun ask(k: PanKind, then: () -> Unit) {
        if (PanAccounts.signedIn(k)) {
            then()
            return
        }
        this.then = then
        kind = k
    }

    fun cancel() {
        kind = null
        then = null
    }

    internal fun done() {
        val t = then
        kind = null
        then = null
        t?.invoke()
    }
}

/** 扫码框本身：盖在页面上（电脑的页面层最上面，DesktopShell 里挂）。点纸外 / Esc = 取消。 */
@Composable
fun PanLoginHost() {
    val k = PanLoginPrompt.kind ?: return
    val colors = Guga.colors
    val g = LocalGraph.current
    remember(g) { PanAccounts.bind(g) }
    androidx.compose.runtime.DisposableEffect(k) {
        val prev = DesktopKeys.onEscape
        DesktopKeys.onEscape = {
            PanLoginPrompt.cancel()
            true
        }
        onDispose { DesktopKeys.onEscape = prev }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .pointerInput(Unit) { detectTapGestures { PanLoginPrompt.cancel() } }
            .testTag("tvbox-pan-login"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .background(colors.paper)
                .border(1.dp, colors.ink.copy(alpha = 0.7f))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(Guga.rem(3.2f)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText("登录${panName(k)}再放", style = Guga.song(rsp(2.4f), FontWeight.Black, letterSpacing = 0.06.em), maxLines = 1)
                Spacer(Modifier.width(Guga.rem(4f)))
                DeskChip("取消", { PanLoginPrompt.cancel() }, tag = "tvbox-pan-login-cancel")
            }
            Spacer(Modifier.height(Guga.rem(2.4f)))
            QrLogin(k) { PanLoginPrompt.done() }
        }
    }
}

/** 片子的某一集其实是网盘分享链接（采集站 / 远程站给的）：先确保登录，再打开分享——只有一个视频就直接放，多个就进目录挑。 */
fun openPanShare(g: AppGraph, share: PanShareRef, scope: CoroutineScope) {
    PanLoginPrompt.ask(share.kind) {
        val place = PanPlace(share.kind, share)
        val root = TvBoxRef(PAN_SUB, place.site, "")
        scope.launch {
            val files = runCatching { PanFolders.load(place, "") }.getOrNull()
            val vids = files.orEmpty().filter { it.isVideo }
            val single = vids.size == 1 && files.orEmpty().none { it.isFolder }
            val needsSave = !PanAccounts.drive(share.kind).shareStreamsWithoutSave && !PanAccounts.saveOk(share.kind)
            if (single && !needsSave) g.nav.navigate(Route.Play(root.play(0, 0).routeId))
            else g.nav.navigate(Route.Item(root.routeId))
        }
    }
}

/* ------------------------------------------------------------------ 站点页下面那一块 */

@Composable
fun TvBoxPanSection() {
    val colors = Guga.colors
    val dimens = Guga.dimens
    val g = LocalGraph.current
    androidx.compose.runtime.remember(g) { PanAccounts.bind(g) }
    var qrFor by remember { mutableStateOf(PanAccounts.openQrForTest) }
    Column(Modifier.padding(horizontal = dimens.margin).testTag("tvbox-pan")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText("网盘", style = Guga.song(rsp(2.4f), FontWeight.Black, letterSpacing = 0.1.em))
            BasicText("CLOUD", Modifier.padding(start = Guga.rem(2f)), style = Guga.numeral(rsp(1.1f), colors.spot, letterSpacing = 0.24.em))
        }
        Box(Modifier.padding(top = Guga.rem(1.2f)).fillMaxWidth().height(1.dp).background(colors.ink))
        for ((i, k) in PanKind.entries.withIndex()) {
            val signed = PanAccounts.signedIn(k)
            Row(Modifier.fillMaxWidth().padding(vertical = Guga.rem(1.5f)).testTag("tvbox-pan-row"), verticalAlignment = Alignment.CenterVertically) {
                BasicText(Rules.episodeNo(i + 1), Modifier.width(Guga.rem(6f)), style = Guga.numeral(rsp(2f), colors.faint), maxLines = 1)
                Column(Modifier.weight(1f)) {
                    BasicText(panName(k), style = Guga.song(rsp(2f), FontWeight.Black, letterSpacing = 0.06.em), maxLines = 1)
                    BasicText(if (signed) "已登录 · ${PanAccounts.names[k]}" else "没登录", Modifier.padding(top = Guga.rem(0.3f)), style = Guga.note(rsp(1.2f), if (signed) colors.spot else colors.faint), maxLines = 1)
                }
                if (signed) {
                    DeskChip("打开", { g.nav.navigate(Route.Item(TvBoxRef(PAN_SUB, PanPlace(k, null).site, "").routeId)) }, solid = true, tag = "tvbox-pan-open")
                    Spacer(Modifier.width(Guga.rem(1f)))
                    DeskChip("退出", { PanAccounts.signOut(k) }, tag = "tvbox-pan-signout")
                } else {
                    DeskChip(if (qrFor == k) "收起" else "扫码登录", { qrFor = if (qrFor == k) null else k }, solid = qrFor != k, tag = "tvbox-pan-qr")
                }
            }
            if (qrFor == k) QrPanel(k, onDone = { qrFor = null })
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
        }
        ShareLinkRow()
    }
}

/** 扫码那一块：二维码 + 一句状态；每 2 秒问一次，过期了自动换一张。 */
@Composable
private fun QrPanel(k: PanKind, onDone: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = Guga.rem(6f), bottom = Guga.rem(2f)).testTag("tvbox-pan-qr-panel"), verticalAlignment = Alignment.CenterVertically) {
        QrLogin(k, onDone)
    }
}

/** 二维码 + 一句状态；每 2 秒问一次，过期了自动换一张；登录好了叫 [onSignedIn]。站点页和「播放前弹出来」那个框共用。 */
@Composable
private fun QrLogin(k: PanKind, onSignedIn: () -> Unit) {
    val colors = Guga.colors
    val st = rememberQrLogin(k, onSignedIn)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(Guga.rem(27f)).background(Color.White).border(1.dp, colors.ink.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) {
            val q = st.qr
            if (q != null && st.problem == null) QrImage(q.content, Modifier.size(Guga.rem(26f)))
            else if (st.problem == null) BasicText("正在取二维码", style = Guga.note(rsp(1.2f), Color(0xFF555555)))
        }
        Column(Modifier.padding(start = Guga.rem(3f)).weight(1f)) {
            BasicText(st.line(k), style = Guga.song(rsp(1.8f), FontWeight.Black), maxLines = 2)
            BasicText("登录信息只存在这台电脑上。", Modifier.padding(top = Guga.rem(1f)), style = Guga.note(rsp(1.2f), colors.faint), maxLines = 1)
            if (st.canRetry) {
                Spacer(Modifier.height(Guga.rem(1.4f)))
                DeskChip("换一张", { st.retry() }, tag = "tvbox-pan-qr-retry")
            }
        }
    }
}

/** 扫码登录的状态（电脑、电视共用）：取码 → 每 2 秒问一次 → 过期自动换一张 → 登录好了存起来、叫 [onSignedIn]。 */
internal class QrLoginState {
    var qr: PanQr? by mutableStateOf(null)
    var state: PanQrState by mutableStateOf(PanQrState.Waiting)
    var problem: String? by mutableStateOf(null)
    var round: Int by mutableIntStateOf(0)
    val canRetry: Boolean get() = problem != null || state is PanQrState.Failed
    fun retry() { round++ }
    fun line(k: PanKind): String = problem ?: when (val s = state) {
        PanQrState.Waiting -> "用「${panApp(k)}」扫一扫"
        PanQrState.Scanned -> "扫到了，在手机上点确认"
        PanQrState.Expired -> "二维码过期了，正在换一张"
        is PanQrState.Failed -> s.message
        is PanQrState.Confirmed -> "登录好了"
    }
}

@Composable
internal fun rememberQrLogin(k: PanKind, onSignedIn: () -> Unit): QrLoginState {
    val st = remember(k) { QrLoginState() }
    val done = androidx.compose.runtime.rememberUpdatedState(onSignedIn)
    LaunchedEffect(k, st.round) {
        st.problem = null
        st.state = PanQrState.Waiting
        val drive = PanAccounts.drive(k)
        val q = try {
            drive.qrStart()
        } catch (e: CancellationException) {
            throw e
        } catch (e: PanException) {
            st.problem = panProblem(e)
            return@LaunchedEffect
        } catch (_: Exception) {
            st.problem = "二维码没取到"
            return@LaunchedEffect
        }
        st.qr = q
        while (true) {
            delay(2_000)
            val s = try {
                drive.qrPoll(q)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
            st.state = s
            when (s) {
                is PanQrState.Confirmed -> {
                    PanAccounts.signIn(s.account)
                    // 主理人 12-01：「扫码登录完了也没有提示」——登好了马上说一句
                    TvBoxActionState.showToast("${panName(k)}登好了")
                    done.value()
                    return@LaunchedEffect
                }
                PanQrState.Expired -> {
                    st.round++
                    return@LaunchedEffect
                }
                is PanQrState.Failed -> return@LaunchedEffect
                else -> {}
            }
        }
    }
    return st
}

/** 贴一条分享链接（可以连着提取码一起贴）。 */
@Composable
private fun ShareLinkRow() {
    val colors = Guga.colors
    val g = LocalGraph.current
    var text by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    fun open() {
        val ref = PanLinks.parse(text)
        if (ref == null) {
            problem = "不是夸克 / UC / 阿里云盘的分享链接"
            return
        }
        problem = null
        text = ""
        g.nav.navigate(Route.Item(TvBoxRef(PAN_SUB, PanPlace(ref.kind, ref).site, "").routeId))
    }
    Column(Modifier.padding(top = Guga.rem(2.4f))) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
            Box(Modifier.weight(1f).border(1.dp, colors.ink.copy(alpha = 0.5f)).padding(horizontal = Guga.rem(1.2f), vertical = Guga.rem(1f)), contentAlignment = Alignment.CenterStart) {
                if (text.isEmpty()) BasicText("贴分享链接（带提取码也行）", style = Guga.song(rsp(1.4f), color = colors.faint), maxLines = 1)
                BasicTextField(
                    text,
                    { text = it; problem = null },
                    Modifier
                        .fillMaxWidth()
                        .onFocusChanged { DesktopKeys.typing = it.isFocused }
                        .typingTarget()
                        .onPreviewKeyEvent { e ->
                            if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) {
                                open()
                                true
                            } else false
                        }
                        .testTag("tvbox-share-field"),
                    textStyle = Guga.song(rsp(1.4f)),
                    singleLine = true,
                    cursorBrush = SolidColor(colors.spot),
                )
            }
            DeskChip("打开", { open() }, solid = true, tag = "tvbox-share-open")
        }
        problem?.let { BasicText(it, Modifier.padding(top = Guga.rem(0.8f)), style = Guga.note(rsp(1.2f), colors.seal)) }
    }
}

/* ------------------------------------------------------------------ 目录页 */

@Composable
fun TvBoxPanFolder(ref: TvBoxRef, today: Today) {
    val colors = Guga.colors
    val dimens = Guga.dimens
    val g = LocalGraph.current
    remember(g) { PanAccounts.bind(g) }
    val place = PanPlace.parse(ref.site)
    if (place == null) {
        DesktopPage { StateView("tvbox-pan-bad", "摊手", "这个网盘地址认不出来", null) }
        return
    }
    var files by remember(ref.site, ref.vod) { mutableStateOf(PanFolders.cached(ref.site, ref.vod)) }
    var error by remember(ref.site, ref.vod) { mutableStateOf<String?>(null) }
    var attempt by remember(ref.site, ref.vod) { mutableIntStateOf(0) }
    var confirm by remember(ref.site, ref.vod) { mutableStateOf<Int?>(null) }
    LaunchedEffect(ref.site, ref.vod, attempt) {
        if (files != null) return@LaunchedEffect
        error = null
        files = try {
            PanFolders.load(place, ref.vod)
        } catch (e: CancellationException) {
            throw e
        } catch (e: PanException) {
            error = panProblem(e)
            null
        } catch (e: Exception) {
            error = "目录没打开"
            null
        }
    }
    val title = PanFolders.titles[ref.site + "|" + ref.vod] ?: if (place.share != null) "分享" else panName(place.kind)
    fun play(index: Int) {
        g.nav.navigate(Route.Play(ref.play(0, index).routeId, startMs = TvBoxHistory.positionMs(ref.play(0, index))))
    }
    DesktopPage(Modifier.testTag("tvbox-pan-folder")) {
        val list = files
        DeskPageHead(title, if (place.share != null) "SHARE · ${panName(place.kind)}" else "CLOUD · ${panName(place.kind)}", count = list?.size?.toString(), unit = if (list != null) "项" else null)
        when {
            list == null && error != null -> StateView("tvbox-pan-error", "摊手", "目录没打开", error, action = "再试一次", onAction = { attempt++ })
            list == null -> LoadingView(seed = today.day)
            list.isEmpty() -> StateView("tvbox-pan-empty", "摊手", "这个目录是空的", null)
            else -> Column(Modifier.padding(horizontal = dimens.margin)) {
                val vids = list.filter { it.isVideo }
                for ((i, f) in list.withIndex()) {
                    val vi = vids.indexOf(f)
                    val note = when {
                        f.isFolder -> "目录"
                        f.isVideo -> f.size?.let(::sizeText) ?: "视频"
                        else -> f.size?.let(::sizeText)
                    }
                    TvRow(Rules.episodeNo(i + 1), f.name, note, dim = !f.isFolder && !f.isVideo, onClick = when {
                        f.isFolder -> ({
                            PanFolders.titles[ref.site + "|" + f.id] = f.name
                            g.nav.navigate(Route.Item(TvBoxRef(PAN_SUB, ref.site, f.id).routeId))
                        })
                        f.isVideo -> ({
                            PanFolders.titles[ref.site + "|" + ref.vod] = title
                            // 没登录这个网盘：先弹扫码，扫完接着放（主理人 11-30：「播放什么盘的时候支持弹出扫码再播放」）
                            PanLoginPrompt.ask(place.kind) {
                                val needsSave = place.share != null && !PanAccounts.drive(place.kind).shareStreamsWithoutSave && !PanAccounts.saveOk(place.kind)
                                if (needsSave) confirm = vi else play(vi)
                            }
                        })
                        else -> null
                    })
                    if (confirm != null && confirm == vi && f.isVideo) SaveConfirm(
                        signedIn = PanAccounts.signedIn(place.kind),
                        onYes = {
                            PanAccounts.allowSave(place.kind)
                            confirm = null
                            play(vi)
                        },
                        onNo = { confirm = null },
                    )
                }
            }
        }
    }
}

/** 夸克 / UC 的分享：放之前先说清楚要存进网盘。 */
@Composable
private fun SaveConfirm(signedIn: Boolean, onYes: () -> Unit, onNo: () -> Unit) {
    val colors = Guga.colors
    Column(Modifier.fillMaxWidth().padding(start = Guga.rem(6f), top = Guga.rem(0.6f), bottom = Guga.rem(1.6f)).testTag("tvbox-pan-save-confirm")) {
        BasicText(
            if (signedIn) "要先转存到网盘根目录的「gugaart-temp」，放下一部时清掉上一部。"
            else "要先扫码登录这个网盘",
            style = Guga.song(rsp(1.35f), color = colors.ink, lineHeight = rsp(2.1f)),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Row(Modifier.padding(top = Guga.rem(1f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
            if (signedIn) DeskChip("转存并播放", onYes, solid = true, tag = "tvbox-pan-save-yes")
            DeskChip("取消", onNo, tag = "tvbox-pan-save-no")
        }
    }
}

internal fun sizeText(b: Long): String = when {
    b >= 1L shl 30 -> ((b * 10 / (1L shl 30)) / 10.0).toString() + " GB"
    b >= 1L shl 20 -> (b / (1L shl 20)).toString() + " MB"
    else -> (b / 1024).coerceAtLeast(1).toString() + " KB"
}
