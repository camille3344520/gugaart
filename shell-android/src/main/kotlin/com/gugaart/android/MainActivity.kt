package com.gugaart.android

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.StrictMode
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import com.gugaart.ui.GugaartApp
import com.gugaart.ui.player.LocalPlayerPanelDriver
import com.gugaart.ui.screens.home.ExitHint
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.ExitConfirm
import com.gugugaga.app.nav.Route
import com.gugugaga.app.nav.parseRoute
import com.gugugaga.app.platform.AndroidKeystoreStore
import com.gugugaga.app.platform.CommentBlobStore
import com.gugugaga.app.platform.CrashGuard
import com.gugugaga.app.platform.DebugOptions
import com.gugugaga.app.platform.FileBlobCache
import com.gugugaga.app.platform.LocalKeys
import com.gugugaga.app.platform.PlatformDeps
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.readRawBytes
import io.ktor.http.isSuccess
import com.gugugaga.app.platform.PrefsLocalStore
import com.gugugaga.app.platform.installCrashReporting
import com.gugugaga.app.platform.parseMockAccount
import com.gugugaga.app.player.PlayerKeyRouter
import com.gugugaga.app.session.SessionStatus
import com.gugugaga.core.ClientInfo
import com.gugugaga.ds.glass.ControlledGlLayer
import com.gugugaga.ds.glass.GlassBackend
import com.gugugaga.ds.glass.GlassPlatform
import com.gugugaga.ds.theme.UiMode
import com.gugugaga.nativeapp.player.AndroidEngineHost
import com.gugugaga.nativeapp.player.AndroidPlayerPlatform
import com.gugugaga.nativeapp.player.KeyRemap
import com.gugugaga.nativeapp.player.PLAYER_TAG
import com.gugugaga.nativeapp.player.VideoLayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.util.UUID
import androidx.compose.ui.input.key.KeyEvent as ComposeKeyEvent

/*
 * 引擎宿主的接法复制自上游壳（docs/adr/0002-player-wiring-in-repo.md §6，登记在 docs/upstream-sync.md §5.1）：
 *   来源  gugugagaemby/native/androidApp/src/main/kotlin/com/gugugaga/nativeapp/MainActivity.kt
 *   提交  1e19741a（upstream.lock）
 *   照搬的  视图树（FrameLayout = VideoLayer 在下 + ComposeView 在上）、AndroidEngineHost / AndroidPlayerPlatform 的构造、返回键与按键分发、
 *           画中画、onStop 暂停、onDestroy 释放、崩溃守卫、会话状态日志、ControlledGl 玻璃层、StrictMode
 *   改了的  包名；界面根 GuguApp → GugaartApp；首页第二次返回的提示从上游 Toast 换成画报的 ExitHint 小条；系统栏图标固定浅色（只有深色主题）；
 *           存储名 gugaart_*；调试参数只留 route / glass，加 panel / engine（「画面让位」实测）
 *   没搬的  玻璃实验室（lab）、A/B 开关（exomemo / exopreload / scrubdwell…）、应用内更新、TMDB 默认密钥、预置测试服务器、selftest
 * 上游改了来源文件：git -C <上游> diff <lock>..HEAD -- <来源文件>，把同样的改动搬过来。
 */

/**
 * Android 入口（手机 `mobile` / 电视 `tv` 同一个 Activity，flavor 决定 UiMode）。
 *
 * 视图树：一个 FrameLayout = [VideoLayer]（ExoPlayer / libmpv / VLC 的 SurfaceView，在最下面）+ 上面的 Compose 视图。
 * 播放页在画面的位置不画底，视频从那里透上来。
 *
 * 按键：播放器显示时每个键先给它（[PlayerKeyRouter]），再给 Compose。返回：先播放页（收面板），再应用的返回栈；
 * 在首页要 2 秒内按第二次才离开（第一次出「再按一次返回，合上本期」）。
 *
 * 调试参数（只在 debug 包里读，不保存）：
 *   -e route /item/123            一开始落在哪个路由；应用已经开着时再发一次 = 导航过去
 *   -e glass live|gl|plates|solid 强制玻璃后端
 *   -e panel sub|audio|dm|…|none  播放中从外面推开 / 收起面板（「画面让位」实测，docs/player.md §9）
 *   -e engine exoplayer|vlc|mpv|auto  把「设置 › 播放 › 内核」写成这个值（实测用；写的是这个应用自己的设置）
 * debug 包用 `-Pgugaart.mockAccount=http://<主机>:<端口>` 构建时，第一次启动静默登录那台 Mock（夹具账号；release 里没有）。
 */
class MainActivity : ComponentActivity() {
    private var scope: CoroutineScope? = null
    private var appGraph: AppGraph? = null
    private var engineHost: AndroidEngineHost? = null
    private var player: AndroidPlayerPlatform? = null
    private var composeView: ComposeView? = null
    private val tv: Boolean get() = BuildConfig.DEVICE_FLAVOR == "tv"
    private val panelDriver = mutableStateOf<String?>(null)

    /** 导入弹幕字体：系统文件选择器（SAF，`OpenDocument`）。结果回到 [fontPick] 里等着的那个协程。 */
    private var fontPick: kotlinx.coroutines.CompletableDeferred<android.net.Uri?>? = null
    private val fontPicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        fontPick?.complete(uri)
        fontPick = null
    }

    /** 配置备份：系统文件选择器（SAF）存一份（CreateDocument）/ 选一份（OpenDocument）。电视上多半没有这个界面 → 起不来就当取消。 */
    private var backupSave: kotlinx.coroutines.CompletableDeferred<android.net.Uri?>? = null
    private val backupSaver = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")) { uri ->
        backupSave?.complete(uri)
        backupSave = null
    }
    private var backupOpen: kotlinx.coroutines.CompletableDeferred<android.net.Uri?>? = null
    private val backupOpener = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        backupOpen?.complete(uri)
        backupOpen = null
    }

    /** 1.6 B5：电视搜索的语音——系统的识别界面（RecognizerIntent）；结果回到 [voiceWait] 里等着的那个协程。 */
    private var voiceWait: kotlinx.coroutines.CompletableDeferred<String?>? = null
    private val voiceLauncher = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        val text = if (r.resultCode == RESULT_OK) r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() else null
        Log.i(TAG, "[voice] result=${r.resultCode} heard=${text != null}")
        voiceWait?.complete(text)
        voiceWait = null
    }

    private fun voiceIntent() = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
        .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
        .putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 1)

    /** 这台设备有没有接语音识别的界面（没有 = 搜索页不显示「语音」）。 */
    private fun voiceAvailable(): Boolean = runCatching { packageManager.queryIntentActivities(voiceIntent(), 0).isNotEmpty() }.getOrDefault(false)

    private val backupFiles by lazy {
        com.gugaart.ui.backup.BackupFileHost(
            save = { name, text ->
                val wait = kotlinx.coroutines.CompletableDeferred<android.net.Uri?>()
                backupSave?.complete(null)
                backupSave = wait
                val launched = runCatching { backupSaver.launch(name) }.isSuccess
                val uri = if (launched) wait.await() else null
                if (uri == null) false else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null }.getOrDefault(false)
                }
            },
            open = {
                val wait = kotlinx.coroutines.CompletableDeferred<android.net.Uri?>()
                backupOpen?.complete(null)
                backupOpen = wait
                val launched = runCatching { backupOpener.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }.isSuccess
                val uri = if (launched) wait.await() else null
                if (uri == null) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { contentResolver.openInputStream(uri)?.use { s -> s.readBytes().takeIf { it.size <= 4 * 1024 * 1024 }?.toString(Charsets.UTF_8) ?: "" } }.getOrNull()
                }
            },
        )
    }

    /** 平台那一半：选文件（只读这一次，不要持久的读权限）→ 字节；字体复制进应用自己的 `files/fonts/`。 */
    private val fontImport by lazy {
        val dir = java.io.File(filesDir, "fonts")
        com.gugaart.ui.data.FontImportHost(
            pick = { if (tv) null else {
                val wait = kotlinx.coroutines.CompletableDeferred<android.net.Uri?>()
                fontPick?.complete(null)
                fontPick = wait
                // 字体文件的 MIME 各家文件管理器给得不一样：都列出来，校验在界面那一半按文件头做
                fontPicker.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf", "application/vnd.ms-opentype", "application/octet-stream"))
                val uri = wait.await()
                if (uri == null) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val name = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    } ?: "font.ttf"
                    val max = com.gugaart.ui.data.ImportedFontStore.MAX_BYTES
                    val bytes = contentResolver.openInputStream(uri)?.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            // 超过上限就不再往内存里读（界面那一半会报「太大了」）
                            if (total > max + 1) break
                            out.write(buf, 0, n)
                        }
                        out.toByteArray()
                    } ?: ByteArray(0)
                    if (bytes.size > max) com.gugaart.ui.data.PickedFont(name, ByteArray(0), tooLarge = true) else com.gugaart.ui.data.PickedFont(name, bytes)
                }
            } },
            write = { name, bytes ->
                dir.mkdirs()
                java.io.File(dir, name).also { it.writeBytes(bytes) }.absolutePath
            },
            delete = { path -> java.io.File(path).takeIf { it.parentFile == dir }?.delete() },
            exists = { path -> java.io.File(path).isFile },
            // 电视没有文件选择器（SAF）：选不了字体，但写文件的能力给——画质面板的着色器增强要把链写成缓存文件
            canPick = !tv,
            // 2.2：选本地字幕文件（srt / ass / zip）；和选字体共用一个 OpenDocument（两件事不会同时发生）
            pickSubtitle = if (tv) null else ({
                val wait = kotlinx.coroutines.CompletableDeferred<android.net.Uri?>()
                fontPick?.complete(null)
                fontPick = wait
                fontPicker.launch(arrayOf("application/x-subrip", "text/plain", "text/x-ssa", "application/zip", "application/octet-stream", "*/*"))
                val uri = wait.await()
                if (uri == null) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val name = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    } ?: "subtitle.srt"
                    val max = com.gugaart.ui.subtitle.LocalSubtitleFile.MAX_BYTES
                    val bytes = contentResolver.openInputStream(uri)?.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > max + 1) break
                            out.write(buf, 0, n)
                        }
                        out.toByteArray()
                    } ?: ByteArray(0)
                    if (bytes.size > max) com.gugaart.ui.data.PickedFont(name, ByteArray(0), tooLarge = true) else com.gugaart.ui.data.PickedFont(name, bytes)
                }
            }),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (BuildConfig.DEBUG) {
            // 界面线程不许碰网络：debug 包把每一次这样的调用连同堆栈打进日志
            StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectNetwork().penaltyLog().build())
        }
        GlassPlatform.init(this)
        // 弹幕避开人物（2.2）：ML Kit 人像分割（手机、电视都给；默认关，电视先测性能）
        com.gugaart.ui.player.PersonMasking.segmenter = MlKitPersonSegmenter
        val isTestBuild = BuildConfig.DEBUG || BuildConfig.MOCK_ACCOUNT.isNotEmpty()
        if (tv && isTestBuild) {
            com.gugaart.ui.tv.TvPerfTiming.enabled = true
            com.gugaart.ui.tv.TvPerfTiming.postNextFrame = { cb ->
                android.view.Choreographer.getInstance().postFrameCallback { nanos -> cb(nanos / 1_000_000L) }
            }
            com.gugaart.ui.tv.TvPerfTiming.log = { msg -> Log.i(TAG, msg) }
            // 翻封面的性能探针（批次 tvflip）：--es flip3d off / bleed off|static|lowres|nograd / xfade off / clip off / border off / dim off / posters off / glow off / gov off / cardlayer on
            Log.i(TAG, "[tvflip] " + com.gugaart.ui.tv.TvFlipProbe.apply { intent.getStringExtra(it) })
        }
        enableEdgeToEdge()
        val override = if (!isTestBuild) null else when (intent.getStringExtra("glass")) {
            "live" -> GlassBackend.Live
            "gl" -> GlassBackend.ControlledGl
            "plates" -> GlassBackend.Plates
            "solid" -> GlassBackend.Solid
            else -> null
        }
        val route = intent.getStringExtra("route")?.takeIf { isTestBuild }?.let(::parseRoute) ?: Route.Home
        // 视频层在 Compose 视图下面
        window.decorView.setBackgroundColor(android.graphics.Color.BLACK)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
        val root = FrameLayout(this).apply { setBackgroundColor(android.graphics.Color.BLACK) }
        val layer = VideoLayer(this)
        layer.install(root)
        // 1.6 C2「音频直通」：每次开播时读设置（ExoPlayer 的音频输出、mpv 的 audio-spdif、VLC 的 S/PDIF）
        val host = AndroidEngineHost(this, layer, passthrough = { appGraph?.deps?.let { com.gugaart.ui.data.audioPassthroughOf(it.local, it.platformLabel) } ?: true }).also { engineHost = it }
        val platform = AndroidPlayerPlatform(this, host, tv).also { player = it }

        val deps = androidDeps(override, platform)
        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scope = it }
        val graph = AppGraph(deps, appScope, route)
        appGraph = graph
        // TVBox（只在 tvbox 版开，批次 ED）：普通版不装爬虫宿主、不读本机 TVBox 存储
        com.gugaart.tvbox.TvBoxFeature.enabled = BuildConfig.TVBOX_ENABLED
        if (BuildConfig.TVBOX_ENABLED) {
            if (com.gugaart.tvbox.TvBoxSpiders.host == null) com.gugaart.tvbox.TvBoxSpiders.host = com.gugaart.tvbox.spider.AndroidSpiderHost(applicationContext)
            com.gugaart.tvbox.TvBoxSpiders.bind(deps.local)
        }
        if (tv) com.gugugaga.nativeapp.player.ExoNet.spare.enabled = false
        // 运行日志的每一行也进 logcat（标签 GuguPlayer；行里的地址和令牌上游已经打过码）
        graph.log.sink = { level, message -> Log.i(PLAYER_TAG, "[$level] $message") }
        Log.i(TAG, "flavor=${BuildConfig.DEVICE_FLAVOR} api=${Build.VERSION.SDK_INT} mode=${deps.uiMode} secure=${deps.secureMode()} mock=${deps.debug.mockAccount != null} route=${route::class.simpleName}")
        installAndroidCrashGuard(graph)
        if (BuildConfig.AUDIT) startAudit(intent, graph)
        // 冷启动「打开到首页出内容」：系统日志 ActivityTaskManager「Fully drawn … +N ms」（Android 的 TTFD），自己再记一行从进程起来算的毫秒
        com.gugaart.ui.screens.home.HomeFirstContent.sink = {
            runCatching { reportFullyDrawn() }
            Log.i(TAG, "home content +${android.os.SystemClock.uptimeMillis() - android.os.Process.getStartUptimeMillis()} ms since process start")
        }
        // 会话状态一行一条（不带账号和令牌）：设备上的脚本等 `session=SignedIn` 再继续
        appScope.launch {
            var last: SessionStatus? = null
            graph.session.status.collect { st ->
                if (st != last) {
                    last = st
                    Log.i(TAG, "session=${st.name}")
                }
            }
        }
        applyDebugExtras(intent, graph, first = true)
        // 1.6 B1：匹配片源帧率（只在电视上）——界面说要合哪个帧率，这里挑显示模式写进窗口；null = 写回进播放器之前的值
        if (tv) com.gugaart.ui.player.FrameRateMatch.host = { fps, minHz -> runOnUiThread { applyFrameRate(fps, minHz) } }
        if (tv) {
            // 1.6 B4：系统首页的「继续观看」（Watch Next）；没有 TvProvider 的电视上 host 自己什么都不做
            val watchNext = WatchNextHost(applicationContext)
            com.gugaart.ui.tv.TvWatchNext.host = { entries -> watchNext.sync(entries) }
            // 1.6 B5：有语音识别才给 host（搜索页据此显示「语音」）
            val voice = voiceAvailable()
            Log.i(TAG, "[voice] available=$voice")
            com.gugaart.ui.tv.TvVoice.host = if (!voice) null else ({
                val wait = kotlinx.coroutines.CompletableDeferred<String?>()
                voiceWait?.complete(null)
                voiceWait = wait
                val launched = runCatching { voiceLauncher.launch(voiceIntent()) }.isSuccess
                if (launched) wait.await() else null
            })
            openWatchNext(intent, graph)
        }

        // 返回（按键 / 手势 / 预测式返回）：先播放页，再应用的返回栈；在首页要 2 秒内第二次才离开
        val exitConfirm = ExitConfirm(clock = { android.os.SystemClock.uptimeMillis() })
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (PlayerKeyRouter.dispatch(ComposeKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)))) { exitConfirm.reset(); return }
                if (graph.nav.handleBack()) { exitConfirm.reset(); return }
                if (!exitConfirm.onRootBack()) {
                    ExitHint.show()
                    return
                }
                ExitHint.hide()
                if (!moveTaskToBack(true)) finish()
            }
        })

        val compose = ComposeView(this).apply {
            setContent {
                // 只有深色主题：系统栏的图标一直是浅色
                LaunchedEffect(Unit) {
                    val c = WindowCompat.getInsetsController(window, window.decorView)
                    c.isAppearanceLightStatusBars = false
                    c.isAppearanceLightNavigationBars = false
                }
                CompositionLocalProvider(
                    LocalPlayerPanelDriver provides panelDriver.takeIf { BuildConfig.DEBUG },
                    // 导入弹幕字体：手机 = 系统文件选择器（SAF）；电视没有选择器 → canPick=false（界面上写明）。
                    // host 本身三端都给：着色器增强只要写文件的能力（write/exists），电视也要画得出那个入口。
                    com.gugaart.ui.data.LocalFontImport provides fontImport,
                    com.gugaart.ui.lock.LocalBiometric provides biometric.takeIf { !tv },
                    // 配置备份的本地文件：手机 = 系统文件选择器；电视多半没有 → 不给（电视用 WebDAV）
                    com.gugaart.ui.backup.LocalBackupFiles provides backupFiles.takeIf { !tv },
                    // 只听声音（2.2，手机）：播放器页的控制器交给后台播放服务（通知栏 / 锁屏的媒体卡片用）
                    com.gugaart.ui.player.LocalPlaySessionSink provides (if (tv) null else { s: com.gugaart.ui.player.PlaySession -> PlaybackService.controller = s.controller }),
                ) {
                    // 只听声音开着：起前台服务，离开应用 / 锁屏接着放；关了（或离开播放器）就停
                    if (!tv) {
                        val audioOnly = com.gugaart.ui.player.AudioOnly.on
                        LaunchedEffect(audioOnly) {
                            if (audioOnly) PlaybackService.start(this@MainActivity) else PlaybackService.stop(this@MainActivity)
                        }
                    }
                    GugaartApp(graph)
                }
            }
        }
        composeView = compose
        root.addView(compose, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)
    }

    /**
     * 1.6 B4：从系统首页的「继续观看」点进来（intent 带 [WatchNextHost.EXTRA] = `服务器 id|用户 id|条目 id`）：等会话恢复好，
     * 是同一台服务器同一个用户就直接开播；不是（换过账号）就只是打开应用。
     */
    private fun openWatchNext(intent: Intent?, graph: AppGraph) {
        val parsed = com.gugaart.ui.tv.TvWatchNext.parseKey(intent?.getStringExtra(WatchNextHost.EXTRA)) ?: return
        intent?.removeExtra(WatchNextHost.EXTRA)
        val (account, itemId) = parsed
        scope?.launch {
            val st = kotlinx.coroutines.withTimeoutOrNull(15_000) { graph.session.status.first { it != SessionStatus.Restoring } }
            val s = graph.session.session.value
            val mine = st == SessionStatus.SignedIn && s != null && "${s.serverId}|${s.userId}" == account
            Log.i(TAG, "[watchnext] open item=$itemId same-account=$mine")
            if (!mine) return@launch
            // 应用锁盖着：解开以后再开播（不在锁屏下面先放出声音，2.2 审查）
            androidx.compose.runtime.snapshotFlow { com.gugaart.ui.lock.AppLock.shown || com.gugaart.ui.lock.AppLock.task != null }.first { !it }
            kotlinx.coroutines.withContext(Dispatchers.Main) { graph.nav.navigate(Route.Play(itemId)) }
        }
    }

    /** 进播放器之前窗口的 preferredDisplayModeId（null = 现在没切着）。 */
    private var modeBeforePlay: Int? = null

    /**
     * 1.6 B1：按片源帧率切显示模式（`preferredDisplayModeId`，API 23+；电视 minSdk 28）。[fps] = null：切回进播放器之前的模式。
     * 只在同分辨率的模式里挑（`pickDisplayMode`）；电视只报一个模式 / 没有合拍的 = 不切。每一次都打一行日志（`[fps]`），真机验收看它和 `dumpsys display`。
     * [minHz]：低于它的模式不挑（弹幕开着 = `DANMAKU_MIN_HZ`）。
     */
    private fun applyFrameRate(fps: Double?, minHz: Float = 0f) {
        val attrs = window.attributes
        if (fps == null) {
            val before = modeBeforePlay ?: run {
                Log.i(TAG, "[fps] leave: nothing to restore")
                return
            }
            modeBeforePlay = null
            attrs.preferredDisplayModeId = before
            window.attributes = attrs
            Log.i(TAG, "[fps] restore mode=$before")
            return
        }
        @Suppress("DEPRECATION")
        val display = (if (Build.VERSION.SDK_INT >= 30) this.display else null) ?: windowManager.defaultDisplay
        val cur = display.mode
        val modes = display.supportedModes.map { com.gugaart.ui.player.DisplayModeInfo(it.modeId, it.physicalWidth, it.physicalHeight, it.refreshRate) }
        val current = com.gugaart.ui.player.DisplayModeInfo(cur.modeId, cur.physicalWidth, cur.physicalHeight, cur.refreshRate)
        val id = com.gugaart.ui.player.pickDisplayMode(modes, current, fps, minHz)
        val list = modes.joinToString(" ") { "${it.id}:${it.width}x${it.height}@${it.refreshRate}" }
        if (id == null || (id == cur.modeId && modeBeforePlay == null)) {
            Log.i(TAG, "[fps] source=$fps min=$minHz keep mode=${cur.modeId}@${cur.refreshRate} modes=[$list]")
            // 上一集切过、这一集没有合拍的模式：回到原来的
            if (id == null && modeBeforePlay != null) applyFrameRate(null)
            return
        }
        if (modeBeforePlay == null) modeBeforePlay = attrs.preferredDisplayModeId
        attrs.preferredDisplayModeId = id
        window.attributes = attrs
        Log.i(TAG, "[fps] source=$fps min=$minHz switch ${cur.modeId}@${cur.refreshRate} -> $id modes=[$list]")
    }

    /** 没人接住的异常：写进运行日志；主线程上的仍然交还给系统（吞掉会留下一个死掉的窗口）。 */
    private fun installAndroidCrashGuard(graph: AppGraph) {
        installCrashReporting(graph)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        val main = Looper.getMainLooper().thread
        Thread.setDefaultUncaughtExceptionHandler { thread, t ->
            val reported = CrashGuard.report(t)
            if (!reported || thread === main) previous?.uncaughtException(thread, t)
        }
    }

    /** 调试参数（只在 debug 包里）。[first]：冷启动时路由已经交给 AppGraph 了，不再导航一次。 */
    private fun applyDebugExtras(intent: Intent, graph: AppGraph, first: Boolean) {
        if (!BuildConfig.DEBUG) return
        intent.getStringExtra("engine")?.let { graph.settings.patch("playback", "engine" to JsonPrimitive(it)) }
        if (intent.hasExtra("panel")) panelDriver.value = intent.getStringExtra("panel")?.takeIf { it != "none" }
        if (!first) intent.getStringExtra("route")?.takeIf { it.isNotEmpty() }?.let { graph.nav.navigate(parseRoute(it)) }
        // TVBox jar 爬虫自测（docs/tvbox-spider.md §7）：--es gugaart.spiderTest <订阅文件> [--es gugaart.spiderSites k1,k2] [--es gugaart.spiderKeyword 词]
        intent.getStringExtra("gugaart.spiderTest")?.takeIf { it.isNotEmpty() }?.let { path ->
            com.gugaart.tvbox.spider.SpiderSelfTest.run(applicationContext, graph.scope, path, intent.getStringExtra("gugaart.spiderSites"), intent.getStringExtra("gugaart.spiderKeyword"))
        }
    }

    /** 播放器显示时每个键先给它；返回是返回回调的事。遥控器 / 耳机上 Compose 不认识的键先换成播放器的媒体键。 */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        com.gugaart.ui.tv.TvPerfTiming.onAnyKey(event.eventTime)
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) {
                val dir = when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> "UP"
                    KeyEvent.KEYCODE_DPAD_DOWN -> "DOWN"
                    KeyEvent.KEYCODE_DPAD_LEFT -> "LEFT"
                    KeyEvent.KEYCODE_DPAD_RIGHT -> "RIGHT"
                    else -> null
                }
                if (dir != null) com.gugaart.ui.tv.TvPerfTiming.onDpadDown(event.eventTime, dir)
            }
            KeyEvent.ACTION_UP -> when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE ->
                    com.gugaart.ui.tv.TvPerfTiming.onOkUp(event.eventTime)
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE ->
                    com.gugaart.ui.tv.TvPerfTiming.onBackUp(event.eventTime, appGraph?.nav?.route?.toString() ?: "?")
            }
        }
        if (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_ESCAPE) {
            if (event.action == KeyEvent.ACTION_DOWN) return true
            if (event.action == KeyEvent.ACTION_UP) {
                onBackPressedDispatcher.onBackPressed()
                return true
            }
        }
        if (player?.playerShowing == true) {
            val code = KeyRemap.normalize(event.keyCode)
            val routed = if (code == event.keyCode) event else KeyEvent(event.downTime, event.eventTime, event.action, code, event.repeatCount, event.metaState)
            if (PlayerKeyRouter.dispatch(ComposeKeyEvent(routed))) return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        appGraph?.let {
            applyDebugExtras(intent, it, first = false)
            if (BuildConfig.AUDIT) startAudit(intent, it)
            if (tv) {
                // 安卓 9：停着的界面收到新 intent 时 onNewIntent 先于 onStart——先把「离开够久就上锁」算掉，
                // 不然 openWatchNext 读到的是还没上的锁（修正审查）。onShown 只认第一次，onStart 再调没影响
                com.gugaart.ui.lock.AppLock.onShown()
                openWatchNext(intent, it)
            }
        }
    }

    /**
     * 调试构建（-Pgugaart.audit=true）：`am start ... --es gugaart.audit "头文字D|围棋少年"` = 用这台设备已经登录的会话，
     * 把这几部剧每一集的字幕搜索和弹幕匹配跑一遍，结果进 logcat（标签 GugaAudit）。只读，见 MatchAudit。
     */
    private fun startAudit(intent: Intent?, graph: AppGraph) {
        val names = intent?.getStringExtra("gugaart.audit")?.split('|')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: return
        intent.removeExtra("gugaart.audit")
        val s = scope ?: return
        s.launch {
            var waited = 0
            while (graph.session.session.value == null && waited < 90_000) {
                kotlinx.coroutines.delay(500)
                waited += 500
            }
            runCatching { com.gugaart.ui.debug.MatchAudit.run(graph, names) { line -> Log.i("GugaAudit", line) } }
                .onFailure { Log.w("GugaAudit", "AUDIT failed ${it::class.simpleName}: ${it.message}") }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // 对话框 / 分屏 / 通知栏之后系统栏会回来：播放器显示着就再藏一次
        val p = player ?: return
        if (hasFocus && p.playerShowing && !tv) p.immersive(true)
    }

    // ---------------------------------------------------------------- 画中画（手机）

    private val pipAvailable: Boolean
        get() = !tv && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    /** 正在播放时回桌面 / 进最近任务：进画中画接着放。 */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val p = player ?: return
        val h = engineHost ?: return
        if (!pipAvailable || !p.playerShowing || !h.isPlayingVideo) return
        if (!p.enterPictureInPicture()) Log.w(TAG, "enterPictureInPictureMode refused")
    }

    /** 画中画里只有画面：Compose 界面先藏起来，窗口回来再显示。 */
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        composeView?.visibility = if (isInPictureInPictureMode) View.INVISIBLE else View.VISIBLE
        player?.onPictureInPictureChanged(isInPictureInPictureMode)
    }

    override fun onResume() {
        super.onResume()
        // 应用内更新：从系统的「安装未知应用」设置页回来，接着装等着的那个更新（和上游壳一样）
        appGraph?.update?.onAppResumed()
        // 安装确认被放到后台（或下完时应用在后台、确认没弹出来）：回来时把卡住的「正在安装……」报掉，号外变成「再试一次」
        appGraph?.let { com.gugaart.ui.update.UpdateStall.check(it) }
    }

    override fun onStart() {
        super.onStart()
        // 应用锁（2.2）：离开够久了回来要输密码
        com.gugaart.ui.lock.AppLock.onShown()
    }

    override fun onStop() {
        super.onStop()
        // 离开应用（不是进画中画）：暂停，已经加载的都留着
        if (!isInPictureInPictureMode) engineHost?.pauseAllForBackground()
        // 应用锁：画中画里收到 onStop = 小窗被关掉 / 熄屏，也算离开（以前跳过了，关掉小窗再打开不上锁，2.2 审查）
        com.gugaart.ui.lock.AppLock.onHidden()
    }

    /** 应用锁的指纹 / 面容（2.2，手机）：系统的 BiometricPrompt（不用 androidx.biometric）。电视没有；安卓 11 以下不给。 */
    @get:android.annotation.SuppressLint("NewApi")
    private val biometric by lazy {
        com.gugaart.ui.lock.BiometricHost(
            label = "指纹 / 面容",
            available = {
                !tv && android.os.Build.VERSION.SDK_INT >= 30 && runCatching {
                    val bm = getSystemService(android.hardware.biometrics.BiometricManager::class.java)
                    bm != null && bm.canAuthenticate(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK) == android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS
                }.getOrDefault(false)
            },
            authenticate = { reason ->
                if (android.os.Build.VERSION.SDK_INT < 30) false else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    kotlinx.coroutines.suspendCancellableCoroutine { cont ->
                        val cancel = android.os.CancellationSignal()
                        cont.invokeOnCancellation { cancel.cancel() }
                        val done = { ok: Boolean -> if (cont.isActive) cont.resumeWith(Result.success(ok)) }
                        runCatching {
                            android.hardware.biometrics.BiometricPrompt.Builder(this@MainActivity)
                                .setTitle(reason)
                                .setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK)
                                .setNegativeButton("用密码", mainExecutor) { _, _ -> done(false) }
                                .build()
                                .authenticate(cancel, mainExecutor, object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                                    override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) = done(true)
                                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) = done(false)
                                })
                        }.onFailure { done(false) }
                    }
                }
            },
        )
    }

    override fun onDestroy() {
        if (!isChangingConfigurations) PlaybackService.stop(this)
        engineHost?.releaseAll()
        scope?.cancel()
        super.onDestroy()
    }

    /** 系统关了动画（动画时长缩放 = 0）；读不到 = false。 */
    private fun systemReducedMotion(): Boolean = runCatching {
        android.provider.Settings.Global.getFloat(contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f ||
            !android.animation.ValueAnimator.areAnimatorsEnabled()
    }.getOrDefault(false)

    private fun androidDeps(glassOverride: GlassBackend?, player: AndroidPlayerPlatform): PlatformDeps {
        // 存储名和上游原生版不同（"gugaart_*"）：两个应用本来就是两个沙箱，这里只是说明不共用
        val local = PrefsLocalStore(this, "gugaart_local")
        val secure = AndroidKeystoreStore(this, "gugaart_secure")
        // 多个弹幕服务器：清单 + 本机回环上的中转（两台以上时上游读到的主弹幕地址是中转；ui/.../danmaku/）。正式包没有默认弹幕地址
        val secureForApp = com.gugaart.ui.danmaku.withDanmakuRelay(secure, local, null)
        // Trakt：编进包里的应用（.env；没配 = 设置里写「这一版不能连 Trakt」）
        com.gugaart.ui.trakt.TraktService.install(BuildConfig.TRAKT_CLIENT_ID, BuildConfig.TRAKT_CLIENT_SECRET)
        // 离线下载（1.6 批次 E）：只在手机上（电视不设 = 没有下载入口）。整个进程一份，Activity 重建时只换它记着的 Activity
        if (!tv) {
            val dl = (com.gugaart.ui.download.Downloads.host as? AndroidDownloadHost) ?: AndroidDownloadHost(applicationContext).also { com.gugaart.ui.download.Downloads.host = it }
            dl.activity = java.lang.ref.WeakReference(this)
        }
        // DLNA 投屏：手机能投到电视（电视自己是被投的一方，不装）
        if (!tv) com.gugaart.ui.cast.Cast.host = com.gugaart.ui.cast.DlnaCastHost {
            val wifi = applicationContext.getSystemService(android.content.Context.WIFI_SERVICE) as android.net.wifi.WifiManager
            val lock = wifi.createMulticastLock("gugaart-dlna").apply {
                setReferenceCounted(false)
                acquire()
            }
            AutoCloseable { runCatching { lock.release() } }
        }
        // 局域网发现 Emby（手机、电视都要；拿 Wi-Fi 组播锁避免部分设备收不到 UDP 广播回包）
        com.gugaart.ui.screens.login.JvmLanDiscoveryLock.acquire = {
            val wifi = applicationContext.getSystemService(android.content.Context.WIFI_SERVICE) as android.net.wifi.WifiManager
            val lock = wifi.createMulticastLock("gugaart-emby-discovery").apply {
                setReferenceCounted(false)
                acquire()
            }
            AutoCloseable { runCatching { lock.release() } }
        }
        // 播放器里开播的提示（徽章下面那一行；徽章本身哪里都不变灰，decisions.md D-mac-6）要知道这台设备的屏幕能显示什么：HDR 类型（Display）+ 有没有杜比视界解码器（MediaCodecList）
        // MediaCodecList(ALL_CODECS) 跨进程枚举解码器较耗时，放到后台线程探测（只在开播 FormatFlash 时才读，不阻塞冷启动主线程）
        @Suppress("DEPRECATION")
        val hdrTypes = runCatching { windowManager.defaultDisplay.hdrCapabilities?.supportedHdrTypes?.toSet().orEmpty() }.getOrDefault(emptySet())
        val appScopeForCaps = scope
        if (appScopeForCaps != null) {
            appScopeForCaps.launch(Dispatchers.Default) {
                com.gugaart.ui.player.DeviceAv.caps = runCatching {
                    val dvDecoder = android.media.MediaCodecList(android.media.MediaCodecList.ALL_CODECS).codecInfos
                        .any { info -> !info.isEncoder && info.supportedTypes.any { it.equals("video/dolby-vision", ignoreCase = true) } }
                    com.gugaart.ui.player.AvCaps(
                        hdr10 = android.view.Display.HdrCapabilities.HDR_TYPE_HDR10 in hdrTypes,
                        hdr10Plus = android.view.Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS in hdrTypes,
                        hlg = android.view.Display.HdrCapabilities.HDR_TYPE_HLG in hdrTypes,
                        dolbyVision = android.view.Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION in hdrTypes && dvDecoder,
                    )
                }.getOrNull()
            }
        }
        // 播放器里的网速：本应用一共收了多少字节（ExoPlayer / VLC / mpv 都在本进程里）；系统不给（UNSUPPORTED）就退回内核自己的估计
        com.gugaart.ui.player.NetTraffic.rxBytes = {
            android.net.TrafficStats.getUidRxBytes(android.os.Process.myUid()).takeIf { it != android.net.TrafficStats.UNSUPPORTED.toLong() }
        }
        val deviceId = local.get(LocalKeys.DEVICE_ID) ?: "gugaart-${UUID.randomUUID()}".also { local.set(LocalKeys.DEVICE_ID, it) }
        // 片库搜索的本地索引（1.4.1，docs/search.md §1）：按「服务器 + 用户」一份，文件名是键的 SHA-256，里面没有令牌
        com.gugaart.ui.search.SearchIndexStore.disk = FileBlobCache(File(cacheDir, "search-index"), maxEntries = com.gugaart.ui.search.SearchIndexStore.DISK_MAX_ENTRIES, maxBytes = com.gugaart.ui.search.SearchIndexStore.DISK_MAX_BYTES)
        // 1.5.0 跨服务器验收（debug 包 -Pgugaart.mockServers）：几台 Mock 预先存成几台服务器；release 的 MOCK_ACCOUNT 是空串 = 什么都不做
        com.gugaart.ui.data.DevMockServers.urls = com.gugaart.ui.data.DevMockServers.fromMockAccountJson(BuildConfig.MOCK_ACCOUNT)
        return PlatformDeps(
            uiMode = if (tv) UiMode.Tv else UiMode.Phone,
            identity = ClientInfo(device = Build.MODEL ?: "Android", deviceId = deviceId, version = BuildConfig.VERSION_NAME),
            local = local,
            secure = secureForApp,
            secureMode = { secure.mode },
            appVersion = BuildConfig.VERSION_NAME,
            platformLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${if (tv) "TV" else "手机"}",
            // release 里是空串（构建脚本只给 debug 这个字段写值）
            debug = DebugOptions(mockAccount = parseMockAccount(BuildConfig.MOCK_ACCOUNT)),
            glassBackendOverride = glassOverride,
            glLayer = { host, mod, onFailure -> ControlledGlLayer(host, mod) { msg -> onFailure(msg) } },
            copyText = { text ->
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("diagnostics", text))
            },
            player = player,
            blobCache = FileBlobCache(File(cacheDir, "tmdb-logos")),
            imageCache = FileBlobCache(
                File(cacheDir, "images"),
                maxEntries = com.gugugaga.app.data.ImageDiskCache.MAX_ENTRIES,
                maxBytes = com.gugugaga.app.data.ImageDiskCache.MAX_BYTES,
            ),
            // LPD：TVBox 海报——data: 直接解码；登记过头的图按站点要的头（UA/Referer/Cookie）抓；其余退回默认抓取
            fetchImageBytes = if (!BuildConfig.TVBOX_ENABLED) null else { url ->
                if (url.startsWith("data:image/", true)) {
                    val b64 = url.substringAfter("base64,", "")
                    if (b64.isEmpty()) null else runCatching { android.util.Base64.decode(b64, android.util.Base64.DEFAULT) }.getOrNull()
                } else {
                    // 登记过的头 + 图床默认头（豆瓣图要 Referer）。带超时的客户端（默认那套读超时是无限，给 Emby 长请求用的；
                    // 电视连不顺的图床会一直挂着，把图片加载的几个并发位占满，整面墙一张都出不来）。抓不到就抛出去：
                    // 不退回默认抓取（没这些头肯定不行，还是无超时的）。
                    val headers = com.gugaart.ui.tvbox.TvBoxPicHeaders.of(url)
                    if (headers == null) {
                        null
                    } else {
                        val r = picClient.get(url) {
                            header("Accept", "image/*,*/*;q=0.5")
                            headers.forEach { (k, v) -> header(k, v) }
                        }
                        if (!r.status.isSuccess()) throw java.io.IOException("封面 HTTP ${r.status.value}")
                        r.readRawBytes()
                    }
                }
            },
            danmakuComments = CommentBlobStore(
                FileBlobCache(File(cacheDir, "danmaku-comments"), maxEntries = Int.MAX_VALUE, maxBytes = com.gugugaga.danmaku.match.COMMENT_CACHE_MAX_BYTES),
            ),
            reducedMotion = { systemReducedMotion() },
            productName = "咕咕嘎嘎",
            // 应用内更新走 GitHub（com.gugaart.ui.update.GithubUpdate）：只在正式包里开；debug 包的包名不同（.debug），装正式包会变成另一个应用
            updateHost = if (BuildConfig.DEBUG) null else com.gugaart.ui.update.GithubUpdate.wrap(com.gugugaga.app.update.AndroidUpdateHost(this, tv)),
            updateConfig = if (BuildConfig.DEBUG) com.gugugaga.app.update.UpdateConfig(versionName = BuildConfig.VERSION_NAME, versionCode = BuildConfig.VERSION_CODE)
            else com.gugaart.ui.update.GithubUpdate.config(
                BuildConfig.VERSION_NAME,
                BuildConfig.VERSION_CODE,
                com.gugaart.ui.update.GithubUpdate.androidAssetKey(tv, BuildConfig.TVBOX_ENABLED),
            ),
            updateTransport = if (BuildConfig.DEBUG) null else com.gugaart.ui.update.UpdateCheckTransport(com.gugugaga.core.KtorTransport(com.gugugaga.core.platformHttpClient())),
            meteredNetwork = {
                runCatching { (getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager).isActiveNetworkMetered }.getOrDefault(false)
            },
        )
    }

    private companion object {
        const val TAG = "GugaArt"

        /** TVBox 封面要带头的那些图用（整个进程一个；连 6 秒、整次 15 秒，同 TMDB 那套）。 */
        val picClient by lazy { com.gugugaga.core.platformTmdbHttpClient() }
    }
}
