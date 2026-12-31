package com.gugaart.android

import androidx.compose.ui.geometry.Offset
import androidx.activity.BackEventCompat
import com.gugaart.ui.presswork.IssueBack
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
import android.view.animation.LinearInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import com.gugaart.ui.GugaartApp
import com.gugaart.ui.player.LocalPlayerPanelDriver
import com.gugaart.ui.player.pipByHand
import com.gugaart.ui.player.uiFadeMoves
import com.gugaart.ui.screens.home.ExitHint
import com.gugaart.ui.theme.LocalPhoneHost
import com.gugaart.ui.theme.PhoneHost
import com.gugaart.ui.theme.PressSpec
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





























class MainActivity : ComponentActivity() {
    private var scope: CoroutineScope? = null
    private var appGraph: AppGraph? = null
    private var engineHost: AndroidEngineHost? = null
    private var player: AndroidPlayerPlatform? = null
    private var composeView: ComposeView? = null


    private var pip: PipControls? = null
    private var keys: MediaKeys? = null
    private var shortcuts: Shortcuts? = null
    private val tv: Boolean get() = BuildConfig.DEVICE_FLAVOR == "tv"
    private val panelDriver = mutableStateOf<String?>(null)


    private var fontPick: kotlinx.coroutines.CompletableDeferred<android.net.Uri?>? = null
    private val fontPicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        fontPick?.complete(uri)
        fontPick = null
    }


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


    private val fontImport by lazy {
        val dir = java.io.File(filesDir, "fonts")
        com.gugaart.ui.data.FontImportHost(
            pick = { if (tv) null else {
                val wait = kotlinx.coroutines.CompletableDeferred<android.net.Uri?>()
                fontPick?.complete(null)
                fontPick = wait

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

            canPick = !tv,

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

            StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectNetwork().penaltyLog().build())
        }
        GlassPlatform.init(this)

        com.gugaart.ui.player.PersonMasking.segmenter = MlKitPersonSegmenter
        val isTestBuild = BuildConfig.DEBUG || BuildConfig.MOCK_ACCOUNT.isNotEmpty()
        if (tv && isTestBuild) {
            com.gugaart.ui.tv.TvPerfTiming.enabled = true
            com.gugaart.ui.tv.TvPerfTiming.postNextFrame = { cb ->
                android.view.Choreographer.getInstance().postFrameCallback { nanos -> cb(nanos / 1_000_000L) }
            }
            com.gugaart.ui.tv.TvPerfTiming.log = { msg -> Log.i(TAG, msg) }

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

        window.decorView.setBackgroundColor(android.graphics.Color.BLACK)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
        val root = ComposeRoot(this).apply { setBackgroundColor(android.graphics.Color.BLACK) }
        val layer = VideoLayer(this)
        layer.install(root)
        SubtitleStacker(layer).install()

        if (tv && Build.VERSION.SDK_INT < 33) PanelCadence(layer).install()

        val host = AndroidEngineHost(this, layer, passthrough = { appGraph?.deps?.let { com.gugaart.ui.data.audioPassthroughOf(it.local, it.platformLabel) } ?: true }).also { engineHost = it }
        val platform = AndroidPlayerPlatform(this, host, tv).also { player = it }

        val deps = androidDeps(override, platform)
        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scope = it }
        val graph = AppGraph(deps, appScope, route)
        appGraph = graph

        com.gugaart.tvbox.TvBoxFeature.enabled = BuildConfig.TVBOX_ENABLED
        if (BuildConfig.TVBOX_ENABLED) {
            if (com.gugaart.tvbox.TvBoxSpiders.host == null) com.gugaart.tvbox.TvBoxSpiders.host = com.gugaart.tvbox.spider.AndroidSpiderHost(applicationContext)
            com.gugaart.tvbox.TvBoxSpiders.bind(deps.local)

            com.gugaart.ui.tvbox.startTvBox(graph)
        }
        if (tv) com.gugugaga.nativeapp.player.ExoNet.spare.enabled = false

        graph.log.sink = { level, message -> Log.i(PLAYER_TAG, "[$level] $message") }
        Log.i(TAG, "flavor=${BuildConfig.DEVICE_FLAVOR} api=${Build.VERSION.SDK_INT} mode=${deps.uiMode} secure=${deps.secureMode()} mock=${deps.debug.mockAccount != null} route=${route::class.simpleName}")
        installAndroidCrashGuard(graph)
        if (BuildConfig.AUDIT) startAudit(intent, graph)

        com.gugaart.ui.screens.home.HomeFirstContent.sink = {
            runCatching { reportFullyDrawn() }
            Log.i(TAG, "home content +${android.os.SystemClock.uptimeMillis() - android.os.Process.getStartUptimeMillis()} ms since process start")
        }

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

        if (savedInstanceState == null) com.gugaart.ui.servers.ServerImport.openLink(intent?.dataString)


        if (!tv) appScope.launch(Dispatchers.Main) {
            androidx.compose.runtime.snapshotFlow { com.gugaart.ui.lock.PrivateGate.open || com.gugaart.ui.lock.PrivateGate.lingering }.collect { on ->
                if (on) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            }
        }

        if (tv) com.gugaart.ui.player.FrameRateMatch.host = { fps, minHz -> runOnUiThread { applyFrameRate(fps, minHz) } }
        if (tv) {

            val watchNext = WatchNextHost(applicationContext)
            com.gugaart.ui.tv.TvWatchNext.host = { entries -> watchNext.sync(entries) }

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
        } else {
            if (pipAvailable && Build.VERSION.SDK_INT >= 31) pip = PipControls(this, host, graph).also { it.start(appScope) }

            keys = MediaKeys(applicationContext, graph).also { it.start(appScope) }
            shortcuts = Shortcuts(applicationContext, graph, appScope).also {
                it.start()

                if (savedInstanceState == null) it.open(intent)
            }
            PlaybackService.graph = graph
        }


        val exitConfirm = ExitConfirm(clock = { android.os.SystemClock.uptimeMillis() })
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {


            private var from = Offset.Zero

            override fun handleOnBackStarted(backEvent: BackEventCompat) {
                if (tv) return
                from = Offset(backEvent.touchX, backEvent.touchY)
                IssueBack.start()
            }

            override fun handleOnBackProgressed(backEvent: BackEventCompat) = IssueBack.drag(backEvent.progress, Offset(backEvent.touchX, backEvent.touchY) - from)

            override fun handleOnBackCancelled() = IssueBack.cancel()

            override fun handleOnBackPressed() {
                if (IssueBack.commit { graph.nav.handleBack() }) { exitConfirm.reset(); return }
                if (PlayerKeyRouter.dispatch(ComposeKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)))) { exitConfirm.reset(); return }
                if (graph.nav.handleBack()) { exitConfirm.reset(); return }
                if (!exitConfirm.onRootBack()) {
                    ExitHint.show()
                    return
                }
                ExitHint.hide()
                com.gugaart.ui.player.forgetPlaybackLimits()
                if (!moveTaskToBack(true)) finish()
            }
        })


        val phoneHost = pip?.let { PhoneHost(onPictureRect = it::pictureAt) } ?: PhoneHost()
        val compose = ComposeView(this).apply {
            setContent {

                LaunchedEffect(Unit) {
                    val c = WindowCompat.getInsetsController(window, window.decorView)
                    c.isAppearanceLightStatusBars = false
                    c.isAppearanceLightNavigationBars = false
                }
                CompositionLocalProvider(
                    LocalPlayerPanelDriver provides panelDriver.takeIf { BuildConfig.DEBUG },


                    com.gugaart.ui.data.LocalFontImport provides fontImport,
                    com.gugaart.ui.lock.LocalBiometric provides biometric.takeIf { !tv },

                    com.gugaart.ui.backup.LocalBackupFiles provides backupFiles.takeIf { !tv },

                    com.gugaart.ui.player.LocalPlaySessionSink provides (if (tv) null else { s: com.gugaart.ui.player.PlaySession ->
                        PlaybackService.play = s
                        pip?.playing(s)
                        keys?.playing(s)
                        shortcuts?.playing(s)
                    }),
                    LocalPhoneHost provides phoneHost,
                ) {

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

            androidx.compose.runtime.snapshotFlow { com.gugaart.ui.lock.AppLock.shown || com.gugaart.ui.lock.AppLock.task != null }.first { !it }
            kotlinx.coroutines.withContext(Dispatchers.Main) { graph.nav.navigate(Route.Play(itemId)) }
        }
    }


    private var modeBeforePlay: Int? = null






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

            if (id == null && modeBeforePlay != null) applyFrameRate(null)
            return
        }
        if (modeBeforePlay == null) modeBeforePlay = attrs.preferredDisplayModeId
        attrs.preferredDisplayModeId = id
        window.attributes = attrs
        Log.i(TAG, "[fps] source=$fps min=$minHz switch ${cur.modeId}@${cur.refreshRate} -> $id modes=[$list]")
    }


    private fun installAndroidCrashGuard(graph: AppGraph) {
        installCrashReporting(graph)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        val main = Looper.getMainLooper().thread
        Thread.setDefaultUncaughtExceptionHandler { thread, t ->
            val reported = CrashGuard.report(t)
            if (!reported || thread === main) previous?.uncaughtException(thread, t)
        }
    }


    private fun applyDebugExtras(intent: Intent, graph: AppGraph, first: Boolean) {
        if (!BuildConfig.DEBUG) return
        intent.getStringExtra("engine")?.let { graph.settings.patch("playback", "engine" to JsonPrimitive(it)) }
        if (intent.hasExtra("panel")) panelDriver.value = intent.getStringExtra("panel")?.takeIf { it != "none" }
        if (!first) intent.getStringExtra("route")?.takeIf { it.isNotEmpty() }?.let { graph.nav.navigate(parseRoute(it)) }

        intent.getStringExtra("gugaart.spiderTest")?.takeIf { it.isNotEmpty() }?.let { path ->
            com.gugaart.tvbox.spider.SpiderSelfTest.run(applicationContext, graph.scope, path, intent.getStringExtra("gugaart.spiderSites"), intent.getStringExtra("gugaart.spiderKeyword"))
        }
    }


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
        com.gugaart.ui.servers.ServerImport.openLink(intent.dataString)
        appGraph?.let {
            applyDebugExtras(intent, it, first = false)
            if (BuildConfig.AUDIT) startAudit(intent, it)


            com.gugaart.ui.lock.AppLock.onShown()
            if (tv) openWatchNext(intent, it)
            shortcuts?.open(intent)
        }
    }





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

        val p = player ?: return
        if (hasFocus && p.playerShowing && !tv) p.immersive(true)
    }



    private val pipAvailable: Boolean
        get() = !tv && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)





    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (pip?.autoEnter == true) return
        if (appGraph?.let { com.gugaart.ui.data.pipAutoOf(it.deps.local) } == false) return
        val p = player ?: return
        val h = engineHost ?: return
        if (!pipAvailable || !p.playerShowing) return
        val c = PlaybackService.play?.controller ?: return

        if (com.gugaart.ui.player.PrivatePlay.covers(c.value)) return
        val covered = com.gugaart.ui.lock.AppLock.let { it.shown || it.task != null }
        if (!pipByHand(h.isPlayingVideo, c.value, c.clock.value, com.gugaart.ui.player.AudioOnly.on, com.gugaart.ui.cast.Cast.active != null, covered)) return
        if (!p.enterPictureInPicture()) Log.w(TAG, "enterPictureInPictureMode refused")
    }


    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        composeView?.visibility = if (isInPictureInPictureMode) View.INVISIBLE else View.VISIBLE
        uiNow()
        player?.onPictureInPictureChanged(isInPictureInPictureMode)

        if (!isInPictureInPictureMode && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            leftApp()
            keys?.shown(false)
        }
    }





    @android.annotation.TargetApi(29)
    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        super.onTopResumedActivityChanged(isTopResumedActivity)
        if (isInPictureInPictureMode) return
        fadeUi(isTopResumedActivity || pip?.autoEnter != true || isInMultiWindowMode)
    }

    private val uiBack = Runnable { if (!isInPictureInPictureMode) fadeUi(true) }


    private var uiLeaving = false

    private fun fadeUi(shown: Boolean) {
        val v = composeView ?: return
        v.removeCallbacks(uiBack)
        if (!shown) v.postDelayed(uiBack, UI_BACK_MS)
        val moves = uiFadeMoves(shown, v.alpha, uiLeaving)
        uiLeaving = !shown
        if (!moves) return

        v.animate().alpha(if (shown) 1f else 0f).setDuration((if (shown) PressSpec.OSD_IN_MS else PressSpec.OSD_OUT_MS).toLong()).setInterpolator(LinearInterpolator()).start()
    }


    private fun uiNow() {
        val v = composeView ?: return
        v.removeCallbacks(uiBack)
        v.animate().cancel()
        v.alpha = 1f
        uiLeaving = false
    }


    private fun leftApp() {
        engineHost?.pauseAllForBackground()
        if (appGraph?.nav?.route is Route.Play) PlaybackService.play?.left()
    }

    override fun onResume() {
        super.onResume()

        appGraph?.update?.onAppResumed()

        appGraph?.let { com.gugaart.ui.update.UpdateStall.check(it) }
    }

    override fun onStart() {
        super.onStart()

        com.gugaart.ui.lock.AppLock.onShown()
        PlaybackService.play?.back()
        keys?.shown(true)

        com.gugaart.ui.tv.phone.PhoneSites.onShown()
    }

    override fun onStop() {
        super.onStop()

        if (!isInPictureInPictureMode) {
            leftApp()
            uiNow()
        }

        keys?.shown(isInPictureInPictureMode)

        com.gugaart.ui.lock.AppLock.onHidden()
        shortcuts?.left()
        shortcuts?.update()

        com.gugaart.ui.tv.phone.PhoneSites.onHidden()
    }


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
                                .setNegativeButton("使用密码", mainExecutor) { _, _ -> done(false) }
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
        if (PlaybackService.graph === appGraph) PlaybackService.graph = null
        pip?.stop()
        keys?.stop()
        engineHost?.releaseAll()
        scope?.cancel()
        super.onDestroy()
    }


    private fun systemReducedMotion(): Boolean = runCatching {
        android.provider.Settings.Global.getFloat(contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f ||
            !android.animation.ValueAnimator.areAnimatorsEnabled()
    }.getOrDefault(false)

    private fun androidDeps(glassOverride: GlassBackend?, player: AndroidPlayerPlatform): PlatformDeps {

        val ram = android.app.ActivityManager.MemoryInfo().also { getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(it) }.totalMem
        com.gugaart.ui.player.PlaybackCache.maxMiB = com.gugaart.ui.player.androidPlaybackCacheMax(Runtime.getRuntime().maxMemory() shr 20, ram shr 20)

        val local = PrefsLocalStore(this, "gugaart_local")
        val secure = AndroidKeystoreStore(this, "gugaart_secure")

        val secureForApp = com.gugaart.ui.danmaku.withDanmakuRelay(secure, local, null)

        com.gugaart.ui.trakt.TraktService.install(BuildConfig.TRAKT_CLIENT_ID, BuildConfig.TRAKT_CLIENT_SECRET)

        if (!tv) {
            val dl = (com.gugaart.ui.download.Downloads.host as? AndroidDownloadHost) ?: AndroidDownloadHost(applicationContext).also { com.gugaart.ui.download.Downloads.host = it }
            dl.activity = java.lang.ref.WeakReference(this)
        }

        if (!tv) com.gugaart.ui.cast.Cast.host = com.gugaart.ui.cast.DlnaCastHost {
            val wifi = applicationContext.getSystemService(android.content.Context.WIFI_SERVICE) as android.net.wifi.WifiManager
            val lock = wifi.createMulticastLock("gugaart-dlna").apply {
                setReferenceCounted(false)
                acquire()
            }
            AutoCloseable { runCatching { lock.release() } }
        }

        com.gugaart.ui.screens.login.JvmLanDiscoveryLock.acquire = {
            val wifi = applicationContext.getSystemService(android.content.Context.WIFI_SERVICE) as android.net.wifi.WifiManager
            val lock = wifi.createMulticastLock("gugaart-emby-discovery").apply {
                setReferenceCounted(false)
                acquire()
            }
            AutoCloseable { runCatching { lock.release() } }
        }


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

        com.gugaart.ui.player.NetTraffic.rxBytes = {
            android.net.TrafficStats.getUidRxBytes(android.os.Process.myUid()).takeIf { it != android.net.TrafficStats.UNSUPPORTED.toLong() }
        }
        val deviceId = local.get(LocalKeys.DEVICE_ID) ?: "gugaart-${UUID.randomUUID()}".also { local.set(LocalKeys.DEVICE_ID, it) }

        com.gugaart.ui.search.SearchIndexStore.disk = FileBlobCache(File(cacheDir, "search-index"), maxEntries = com.gugaart.ui.search.SearchIndexStore.DISK_MAX_ENTRIES, maxBytes = com.gugaart.ui.search.SearchIndexStore.DISK_MAX_BYTES)

        com.gugaart.ui.screens.home.HomeStore.disk = FileBlobCache(File(cacheDir, "home"), maxEntries = com.gugaart.ui.screens.home.HomeStore.DISK_MAX_ENTRIES, maxBytes = com.gugaart.ui.screens.home.HomeStore.DISK_MAX_BYTES)

        com.gugaart.ui.data.DevMockServers.urls = com.gugaart.ui.data.DevMockServers.fromMockAccountJson(BuildConfig.MOCK_ACCOUNT)

        com.gugaart.ui.data.ExtraStore.install(com.gugaart.ui.data.extraPlaceOf(this, "gugaart_extras"))
        return PlatformDeps(
            uiMode = if (tv) UiMode.Tv else UiMode.Phone,
            identity = ClientInfo(device = Build.MODEL ?: "Android", deviceId = deviceId, version = BuildConfig.VERSION_NAME),
            local = local,
            secure = secureForApp,
            secureMode = { secure.mode },
            appVersion = BuildConfig.VERSION_NAME,
            platformLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${if (tv) "TV" else "手机"}",

            debug = DebugOptions(mockAccount = parseMockAccount(BuildConfig.MOCK_ACCOUNT)),

            transport = com.gugaart.ui.servers.serverTransport(),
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

            fetchImageBytes = if (!BuildConfig.TVBOX_ENABLED) null else { url ->
                if (url.startsWith("data:image/", true)) {
                    val b64 = url.substringAfter("base64,", "")
                    if (b64.isEmpty()) null else runCatching { android.util.Base64.decode(b64, android.util.Base64.DEFAULT) }.getOrNull()
                } else {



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
            productName = "gugaart",

            updateHost = if (BuildConfig.DEBUG) null else com.gugaart.ui.update.GithubUpdate.wrap(
                com.gugugaga.app.update.AndroidUpdateHost(this, tv),
                com.gugaart.ui.update.GithubUpdate.androidAssetKey(tv, BuildConfig.TVBOX_ENABLED),
            ),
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


        const val UI_BACK_MS = 1_500L


        val picClient by lazy { com.gugugaga.core.platformTmdbHttpClient() }
    }
}
