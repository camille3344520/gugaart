package com.gugugaga.app.player

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import com.gugugaga.ds.theme.UiMode


sealed interface PlayerKeyCommand {
    data object PlayPause : PlayerKeyCommand

    data class Seek(val dir: Int, val big: Boolean? = null) : PlayerKeyCommand
    data class Volume(val delta: Double) : PlayerKeyCommand
    data object Mute : PlayerKeyCommand
    data object Fullscreen : PlayerKeyCommand
    data object Danmaku : PlayerKeyCommand
    data object Debug : PlayerKeyCommand
    data class Rate(val dir: Int) : PlayerKeyCommand
    data object Next : PlayerKeyCommand
    data object Prev : PlayerKeyCommand
    data object NextPeak : PlayerKeyCommand
    data class ShowControls(val focus: Boolean) : PlayerKeyCommand
    data object Episodes : PlayerKeyCommand
    data object Skip : PlayerKeyCommand
    data object Stop : PlayerKeyCommand
    data class Fraction(val f: Double) : PlayerKeyCommand
    data object Subtitles : PlayerKeyCommand

    data object Bump : PlayerKeyCommand
    data object Favorite : PlayerKeyCommand
}


data class KeyEventLike(val key: String? = null, val keyCode: Int? = null, val shiftKey: Boolean = false, val repeat: Boolean = false)

enum class KeyTarget(val id: String) { Button("button"), Slider("slider"), Other("other") }

data class KeyState(
    val uiMode: UiMode,
    val controlsVisible: Boolean,
    val skipVisible: Boolean,

    val target: KeyTarget = KeyTarget.Other,
)


object PlayerKeys {

    private val LEGACY_MEDIA = mapOf(85 to "MediaPlayPause", 126 to "MediaPlay", 127 to "MediaPause", 86 to "MediaStop", 87 to "MediaTrackNext", 88 to "MediaTrackPrevious", 89 to "MediaRewind", 90 to "MediaFastForward")
    private val LEGACY_DPAD = mapOf(19 to "ArrowUp", 20 to "ArrowDown", 21 to "ArrowLeft", 22 to "ArrowRight", 23 to "Enter", 66 to "Enter")

    fun normalizeKey(e: KeyEventLike): String {
        val k = e.key
        if (!k.isNullOrEmpty() && k != "Unidentified") return if (k == "Spacebar") " " else k
        val code = e.keyCode ?: return ""
        return LEGACY_MEDIA[code] ?: LEGACY_DPAD[code] ?: ""
    }

    private val DIGIT = Regex("^[0-9]$")







    fun resolveKey(e: KeyEventLike, st: KeyState): PlayerKeyCommand? {
        val key = normalizeKey(e)
        if (key.isEmpty()) return null
        when (key) {
            "MediaPlayPause", "MediaPlay", "MediaPause" -> return PlayerKeyCommand.PlayPause
            "MediaStop" -> return PlayerKeyCommand.Stop
            "MediaTrackNext" -> return PlayerKeyCommand.Next
            "MediaTrackPrevious" -> return PlayerKeyCommand.Prev
            "MediaFastForward" -> return PlayerKeyCommand.Seek(1, true)
            "MediaRewind" -> return PlayerKeyCommand.Seek(-1, true)
        }
        if (st.uiMode == UiMode.Tv) {
            if (st.controlsVisible) {

                if (st.target == KeyTarget.Slider && (key == "Enter" || key == " " || key == "Select")) return PlayerKeyCommand.PlayPause
                return PlayerKeyCommand.Bump
            }
            return when (key) {

                "Enter", " ", "Select" -> if (st.target == KeyTarget.Button) null else if (st.skipVisible) PlayerKeyCommand.Skip else PlayerKeyCommand.PlayPause
                "ArrowLeft" -> PlayerKeyCommand.Seek(-1)
                "ArrowRight" -> PlayerKeyCommand.Seek(1)
                "ArrowUp" -> PlayerKeyCommand.ShowControls(true)
                "ArrowDown" -> PlayerKeyCommand.Episodes
                else -> null
            }
        }
        val onSlider = st.target == KeyTarget.Slider
        return when (key) {
            " " -> if (st.target == KeyTarget.Button || onSlider) null else PlayerKeyCommand.PlayPause
            "k", "K" -> PlayerKeyCommand.PlayPause
            "ArrowLeft" -> if (onSlider) null else PlayerKeyCommand.Seek(-1, e.shiftKey)
            "ArrowRight" -> if (onSlider) null else PlayerKeyCommand.Seek(1, e.shiftKey)
            "j", "J" -> PlayerKeyCommand.Seek(-1, true)
            "l", "L" -> PlayerKeyCommand.Seek(1, true)
            "ArrowUp" -> if (onSlider) null else PlayerKeyCommand.Volume(0.05)
            "ArrowDown" -> if (onSlider) null else PlayerKeyCommand.Volume(-0.05)
            "f", "F" -> PlayerKeyCommand.Fullscreen
            "m", "M" -> PlayerKeyCommand.Mute
            "d", "D" -> PlayerKeyCommand.Danmaku
            "i", "I" -> PlayerKeyCommand.Debug
            "c", "C" -> PlayerKeyCommand.Subtitles
            "[" -> PlayerKeyCommand.Rate(-1)
            "]" -> PlayerKeyCommand.Rate(1)
            "n" -> PlayerKeyCommand.NextPeak
            "N" -> if (e.shiftKey) PlayerKeyCommand.Next else null
            "P" -> if (e.shiftKey) PlayerKeyCommand.Prev else null
            "Home" -> if (onSlider) null else PlayerKeyCommand.Fraction(0.0)
            else -> if (DIGIT.matches(key)) PlayerKeyCommand.Fraction(key.toInt() / 10.0) else null
        }
    }


    fun resolve(e: KeyEventLike, st: KeyState): PlayerKeyCommand? {
        val base = resolveKey(e, st)
        if (base != null) return base
        if (st.uiMode != UiMode.Tv && (e.key == "v" || e.key == "V")) return PlayerKeyCommand.Favorite
        return null
    }

    private val LETTERS: Map<Key, Char> = listOf(
        Key.A, Key.B, Key.C, Key.D, Key.E, Key.F, Key.G, Key.H, Key.I, Key.J, Key.K, Key.L, Key.M,
        Key.N, Key.O, Key.P, Key.Q, Key.R, Key.S, Key.T, Key.U, Key.V, Key.W, Key.X, Key.Y, Key.Z,
    ).mapIndexed { i, k -> k to ('a' + i) }.toMap()

    private val DIGITS: Map<Key, String> = mapOf(
        Key.Zero to "0", Key.One to "1", Key.Two to "2", Key.Three to "3", Key.Four to "4", Key.Five to "5", Key.Six to "6", Key.Seven to "7", Key.Eight to "8", Key.Nine to "9",
        Key.NumPad0 to "0", Key.NumPad1 to "1", Key.NumPad2 to "2", Key.NumPad3 to "3", Key.NumPad4 to "4", Key.NumPad5 to "5", Key.NumPad6 to "6", Key.NumPad7 to "7", Key.NumPad8 to "8", Key.NumPad9 to "9",
    )


    fun domKey(k: Key, shift: Boolean): String? {
        LETTERS[k]?.let { return if (shift) it.uppercase() else it.toString() }
        DIGITS[k]?.let { return it }
        return when (k) {
            Key.Spacebar -> " "
            Key.DirectionLeft -> "ArrowLeft"
            Key.DirectionRight -> "ArrowRight"
            Key.DirectionUp -> "ArrowUp"
            Key.DirectionDown -> "ArrowDown"
            Key.Enter, Key.NumPadEnter, Key.DirectionCenter -> "Enter"
            Key.MoveHome -> "Home"
            Key.MoveEnd -> "End"
            Key.LeftBracket -> "["
            Key.RightBracket -> "]"
            Key.MediaPlayPause -> "MediaPlayPause"
            Key.MediaPlay -> "MediaPlay"
            Key.MediaPause -> "MediaPause"
            Key.MediaStop -> "MediaStop"
            Key.MediaNext -> "MediaTrackNext"
            Key.MediaPrevious -> "MediaTrackPrevious"
            Key.MediaFastForward -> "MediaFastForward"
            Key.MediaRewind -> "MediaRewind"
            else -> null
        }
    }

    fun eventLike(e: KeyEvent): KeyEventLike? = domKey(e.key, e.isShiftPressed)?.let { KeyEventLike(it, shiftKey = e.isShiftPressed) }
}







object PlayerKeyRouter {
    private var handler: ((KeyEvent) -> Boolean)? = null

    fun attach(h: (KeyEvent) -> Boolean): () -> Unit {
        handler = h
        return { if (handler === h) handler = null }
    }


    fun dispatch(e: KeyEvent): Boolean = handler?.invoke(e) ?: false
}
