package com.gugugaga.ds.focus

import androidx.compose.ui.input.key.Key






enum class RemoteKey {
    Up, Down, Left, Right,


    Ok,


    Back,


    Menu,
    PlayPause, Play, Pause, Stop, FastForward, Rewind, Next, Previous,
    Digit0, Digit1, Digit2, Digit3, Digit4, Digit5, Digit6, Digit7, Digit8, Digit9,
    ;

    val isDirection: Boolean get() = this == Up || this == Down || this == Left || this == Right


    val digit: Int? get() = if (ordinal >= Digit0.ordinal) ordinal - Digit0.ordinal else null
}






fun remoteKeyOf(key: Key, editing: Boolean = false): RemoteKey? = when (key) {
    Key.DirectionUp -> RemoteKey.Up
    Key.DirectionDown -> RemoteKey.Down
    Key.DirectionLeft -> RemoteKey.Left
    Key.DirectionRight -> RemoteKey.Right
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.ButtonA -> RemoteKey.Ok
    Key.Spacebar -> if (editing) null else RemoteKey.Ok
    Key.Back, Key.Escape, Key.ButtonB -> RemoteKey.Back
    Key.Backspace -> if (editing) null else RemoteKey.Back
    Key.Menu -> RemoteKey.Menu
    Key.MediaPlayPause -> RemoteKey.PlayPause
    Key.MediaPlay -> RemoteKey.Play
    Key.MediaPause -> RemoteKey.Pause
    Key.MediaStop -> RemoteKey.Stop
    Key.MediaFastForward -> RemoteKey.FastForward
    Key.MediaRewind -> RemoteKey.Rewind
    Key.MediaNext -> RemoteKey.Next
    Key.MediaPrevious -> RemoteKey.Previous
    else -> DIGIT_KEYS[key]
}

private val DIGIT_KEYS: Map<Key, RemoteKey> = mapOf(
    Key.Zero to RemoteKey.Digit0, Key.One to RemoteKey.Digit1, Key.Two to RemoteKey.Digit2, Key.Three to RemoteKey.Digit3,
    Key.Four to RemoteKey.Digit4, Key.Five to RemoteKey.Digit5, Key.Six to RemoteKey.Digit6, Key.Seven to RemoteKey.Digit7,
    Key.Eight to RemoteKey.Digit8, Key.Nine to RemoteKey.Digit9,
    Key.NumPad0 to RemoteKey.Digit0, Key.NumPad1 to RemoteKey.Digit1, Key.NumPad2 to RemoteKey.Digit2, Key.NumPad3 to RemoteKey.Digit3,
    Key.NumPad4 to RemoteKey.Digit4, Key.NumPad5 to RemoteKey.Digit5, Key.NumPad6 to RemoteKey.Digit6, Key.NumPad7 to RemoteKey.Digit7,
    Key.NumPad8 to RemoteKey.Digit8, Key.NumPad9 to RemoteKey.Digit9,
)






val ANDROID_REMOTE_KEYCODES: Map<Int, RemoteKey> = mapOf(
    19 to RemoteKey.Up,
    20 to RemoteKey.Down,
    21 to RemoteKey.Left,
    22 to RemoteKey.Right,
    23 to RemoteKey.Ok,
    66 to RemoteKey.Ok,
    160 to RemoteKey.Ok,
    96 to RemoteKey.Ok,
    4 to RemoteKey.Back,
    111 to RemoteKey.Back,
    97 to RemoteKey.Back,
    82 to RemoteKey.Menu,
    85 to RemoteKey.PlayPause,
    126 to RemoteKey.Play,
    127 to RemoteKey.Pause,
    86 to RemoteKey.Stop,
    90 to RemoteKey.FastForward,
    89 to RemoteKey.Rewind,
    87 to RemoteKey.Next,
    88 to RemoteKey.Previous,
) + (0..9).associate { (7 + it) to RemoteKey.entries[RemoteKey.Digit0.ordinal + it] } +
    (0..9).associate { (144 + it) to RemoteKey.entries[RemoteKey.Digit0.ordinal + it] }


fun remoteKeyOfAndroidCode(code: Int, editing: Boolean = false): RemoteKey? = when (code) {
    62 -> if (editing) null else RemoteKey.Ok
    67 -> if (editing) null else RemoteKey.Back
    else -> ANDROID_REMOTE_KEYCODES[code]
}
