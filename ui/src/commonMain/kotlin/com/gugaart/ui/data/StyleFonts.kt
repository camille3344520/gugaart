package com.gugaart.ui.data

import com.gugaart.ui.subtitle.KtorSubtitleNet
import com.gugaart.ui.subtitle.NetBytes
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.danmaku.settings.DanmakuFont
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.ExperimentalResourceApi











sealed interface StyleFontFile {

    val fileName: String


    class Danmaku(val res: String, override val fileName: String) : StyleFontFile


    class Guga(val res: String, override val fileName: String) : StyleFontFile


    class Download(val urls: List<String>, val size: Long, val sha256: String, override val fileName: String) : StyleFontFile
}


private const val ZCOOL_COMMIT = "a606d6f3181c62b792c8c1463d309c6a8abb8a12"
private const val ZCOOL_PATH = "ofl/zcoolkuaile/ZCOOLKuaiLe-Regular.ttf"

enum class StyleFont(
    val id: String,
    val label: String,

    val family: String?,

    val danmaku: DanmakuFont?,
    val files: List<StyleFontFile>,
) {
    System("system", "系统字体", null, DanmakuFont.System, emptyList()),
    NotoSansSC(
        "notoSansSC", "思源黑体", "Noto Sans SC Medium", DanmakuFont.NotoSansSC,
        listOf(StyleFontFile.Danmaku("font/danmaku_noto_sans_sc_medium.ttf", "style-noto-sans-sc-medium.ttf")),
    ),
    NotoSerifSC(
        "notoSerifSC", "思源宋体", "Noto Serif SC ExtraLight", null,

        listOf(
            StyleFontFile.Guga("files/fonts/NotoSerifSC-400-subset.ttf", "style-noto-serif-sc-400.ttf"),
            StyleFontFile.Guga("files/fonts/NotoSerifSC-600-subset.ttf", "style-noto-serif-sc-600.ttf"),
        ),
    ),
    LxgwWenKai(
        "lxgwWenKai", "霞鹜文楷", "LXGW WenKai Medium", DanmakuFont.LxgwWenKai,
        listOf(StyleFontFile.Danmaku("font/danmaku_lxgw_wenkai.ttf", "style-lxgw-wenkai.ttf")),
    ),
    SmileySans(
        "smileySans", "得意黑", "Smiley Sans Oblique", DanmakuFont.SmileySans,
        listOf(StyleFontFile.Danmaku("font/danmaku_smiley_sans.ttf", "style-smiley-sans.ttf")),
    ),
    ZcoolKuaiLe(
        "zcoolKuaiLe", "站酷快乐体", "ZCOOL KuaiLe", null,
        listOf(
            StyleFontFile.Download(
                listOf(
                    "https://raw.githubusercontent.com/google/fonts/$ZCOOL_COMMIT/$ZCOOL_PATH",
                    "https://cdn.jsdelivr.net/gh/google/fonts@$ZCOOL_COMMIT/$ZCOOL_PATH",
                ),
                size = 1_514_968,
                sha256 = "812a6fc1fe54b6d73a419245c32dfeba8aa33104d5be90d1cf6af082007cb71d",
                fileName = "style-zcool-kuaile.ttf",
            ),
        ),
    );


    val downloadBytes: Long get() = files.sumOf { (it as? StyleFontFile.Download)?.size ?: 0L }

    companion object {
        fun of(id: String?): StyleFont? = entries.firstOrNull { it.id == id }


        fun of(font: DanmakuFont): StyleFont = entries.first { it.danmaku == font }
    }
}


sealed interface FontFileState {
    data object Absent : FontFileState
    data object Busy : FontFileState

    data class Ready(val paths: List<String>) : FontFileState
    data class Failed(val reason: String) : FontFileState
}


fun megabytes(bytes: Long): String {
    val tenths = (bytes * 10 + 524_288) / 1_048_576
    return "${tenths / 10}.${tenths % 10} MB"
}


fun fontNote(font: StyleFont, state: FontFileState?): String? = when {
    font == StyleFont.System -> null
    font.downloadBytes == 0L -> null
    state is FontFileState.Ready -> "已下载"
    state is FontFileState.Busy -> "下载中…"
    state is FontFileState.Failed -> "下载失败，点击重试"
    else -> "用到时下载 ${megabytes(font.downloadBytes)}"
}


fun parentDir(path: String): String = path.substring(0, maxOf(path.lastIndexOf('/'), path.lastIndexOf('\\')).coerceAtLeast(0))





class StyleFontStore(
    private val local: LocalStore,
    private val host: FontImportHost?,
    private val fetch: suspend (String) -> NetBytes = { url -> fontNet.getBytes(url, emptyMap(), 60_000) },
    private val readResource: suspend (StyleFontFile) -> ByteArray? = ::readBundledFont,
) {
    private val lock = Mutex()
    private val _states = MutableStateFlow(initial())
    val states: StateFlow<Map<StyleFont, FontFileState>> = _states


    val available: Boolean get() = host != null

    private fun stored(): Map<String, String> = (GugaPrefs.parseObject(local.get(KEY)) ?: JsonObject(emptyMap()))
        .mapNotNull { (k, v) -> (v as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { k to it } }.toMap()

    private fun initial(): Map<StyleFont, FontFileState> {
        val known = stored()
        return StyleFont.entries.associateWith { f ->
            val paths = f.files.map { known[it.fileName] }
            if (f.files.isNotEmpty() && host != null && paths.all { it != null && host.exists(it) }) FontFileState.Ready(paths.map { it!! }) else FontFileState.Absent
        }
    }

    fun stateOf(font: StyleFont): FontFileState = _states.value[font] ?: FontFileState.Absent

    private fun mark(font: StyleFont, s: FontFileState) {
        _states.value = _states.value + (font to s)
    }




    suspend fun ensure(font: StyleFont): List<String>? {
        val h = host ?: return null
        if (font.files.isEmpty()) return null
        (stateOf(font) as? FontFileState.Ready)?.let { r -> if (r.paths.all { h.exists(it) }) return r.paths }
        return lock.withLock {
            (stateOf(font) as? FontFileState.Ready)?.let { r -> if (r.paths.all { h.exists(it) }) return@withLock r.paths }
            mark(font, FontFileState.Busy)
            try {
                val known = stored().toMutableMap()
                val paths = ArrayList<String>()
                for (file in font.files) {
                    val have = known[file.fileName]?.takeIf { h.exists(it) }
                    if (have != null) {
                        paths += have
                        continue
                    }
                    when (val r = place(h, file)) {
                        is Fail -> {
                            mark(font, FontFileState.Failed(r.reason))
                            return@withLock null
                        }
                        is Placed -> {
                            known[file.fileName] = r.path
                            paths += r.path
                        }
                    }
                }
                local.set(KEY, buildJsonObject { known.forEach { (k, v) -> put(k, v) } }.toString())
                mark(font, FontFileState.Ready(paths))
                paths
            } catch (e: CancellationException) {

                if (stateOf(font) is FontFileState.Busy) mark(font, FontFileState.Absent)
                throw e
            }
        }
    }

    private sealed interface Outcome
    private class Placed(val path: String) : Outcome
    private class Fail(val reason: String) : Outcome


    private suspend fun place(h: FontImportHost, file: StyleFontFile): Outcome = withContext(Dispatchers.Default) {
        val bytes = when (file) {
            is StyleFontFile.Download -> when (val d = download(file)) {
                is ByteArray -> d
                else -> return@withContext Fail(d as String)
            }
            else -> readResource(file) ?: return@withContext Fail("内置字体读取失败")
        }
        try {
            Placed(h.write(file.fileName, bytes))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Fail("保存失败")
        }
    }


    internal suspend fun placeFile(file: StyleFontFile): String? = (host?.let { place(it, file) } as? Placed)?.path


    private suspend fun download(file: StyleFontFile.Download): Any {
        var reason = "下载失败"
        for (url in file.urls) {
            val got = try {
                fetch(url)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            when {
                got == null || got.status != 200 -> reason = "下载失败"
                got.bytes.size.toLong() != file.size || Sha256.hex(got.bytes) != file.sha256 -> reason = "文件校验失败"
                else -> return got.bytes
            }
        }
        return reason
    }

    companion object {
        const val KEY = "gugaart.styleFonts.v1"
    }
}


private val fontNet by lazy { KtorSubtitleNet() }


@OptIn(ExperimentalResourceApi::class)
suspend fun readBundledFont(file: StyleFontFile): ByteArray? = try {
    when (file) {
        is StyleFontFile.Danmaku -> com.gugugaga.danmaku.res.Res.readBytes(file.res)
        is StyleFontFile.Guga -> com.gugaart.ui.res.Res.readBytes(file.res)
        is StyleFontFile.Download -> null
    }
} catch (e: CancellationException) {
    throw e
} catch (_: Throwable) {
    null
}


object StyleFonts {
    private var cached: Triple<LocalStore, FontImportHost?, StyleFontStore>? = null

    fun of(local: LocalStore, host: FontImportHost?): StyleFontStore {
        cached?.let { (l, h, s) -> if (l === local && h === host) return s }
        return StyleFontStore(local, host).also { cached = Triple(local, host, it) }
    }
}
