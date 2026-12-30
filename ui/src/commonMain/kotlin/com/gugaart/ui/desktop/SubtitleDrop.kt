package com.gugaart.ui.desktop

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.gugaart.ui.data.PickedFont
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.stillOn
import com.gugaart.ui.subtitle.LocalSubtitleFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch






class DroppedFile(val name: String, val read: suspend () -> PickedFont)


interface FileDropTarget {

    val open: Boolean


    fun over(names: List<String>)


    fun gone()


    fun drop(files: List<DroppedFile>): Boolean
}


val LocalFileDrop = staticCompositionLocalOf<((FileDropTarget) -> Modifier)?> { null }

internal const val DROP_HERE = "松开以加载字幕"
internal const val DROP_LOADING = "正在加载字幕"
internal const val DROP_KINDS = "仅支持 srt / ass / ssa / zip"


internal fun isSubtitleName(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in setOf("srt", "ass", "ssa", "zip")


internal fun dropLine(names: List<String>): String? = when {
    names.isEmpty() -> null
    names.any(::isSubtitleName) -> DROP_HERE
    else -> DROP_KINDS
}


private const val DROP_LOADING_MS = 300L


@Stable
internal class SubtitleDrop(private val play: PlaySession, private val scope: CoroutineScope, private val ready: () -> Boolean) : FileDropTarget {
    private var over by mutableStateOf<String?>(null)
    private var reading: Job? = null

    private var wait by mutableStateOf<String?>(null)
    private var turn = 0


    val line: String? get() = (over ?: wait).takeIf { open }

    override val open: Boolean get() = ready()

    override fun over(names: List<String>) {
        over = dropLine(names)
    }

    override fun gone() {
        over = null
    }

    override fun drop(files: List<DroppedFile>): Boolean {
        gone()
        if (!open || files.isEmpty()) return false
        val file = files.firstOrNull { isSubtitleName(it.name) }
        if (file == null) {
            play.flash(DROP_KINDS)
            return false
        }
        val item = play.controller.value.itemId
        reading?.cancel()
        val mine = ++turn

        wait = DROP_HERE

        reading = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val slow = launch {
                delay(DROP_LOADING_MS)
                if (turn == mine) wait = DROP_LOADING
            }
            val said = try {
                val picked = file.read()

                if (!play.controller.stillOn(item)) return@launch
                LocalSubtitleFile.load(play, picked)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                "无法读取此文件"
            } finally {
                slow.cancel()
                if (turn == mine) wait = null
            }
            if (play.controller.stillOn(item)) play.flash(said)
        }
        return true
    }
}
