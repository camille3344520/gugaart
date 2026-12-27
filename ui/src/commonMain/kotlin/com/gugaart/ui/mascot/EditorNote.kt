package com.gugaart.ui.mascot

import com.gugaart.ui.presswork.inked
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.ui.data.GugaPrefs
import com.gugaart.ui.res.Res
import com.gugaart.ui.res.pose_g01
import com.gugaart.ui.res.pose_g01b
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaMotion
import com.gugugaga.ds.physics.LocalMotionPrefs
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.delay


val LocalGugaPrefs = staticCompositionLocalOf { GugaPrefs() }


val LocalHour = staticCompositionLocalOf { 21 }


object BylineSpec {
    const val BLINK_MIN_MS = 3_200L
    const val BLINK_MAX_MS = 6_400L
    const val CLOSED_MS = 140L
}






@Composable
fun Byline(size: Dp, modifier: Modifier = Modifier, live: Boolean = true) {
    val colors = Guga.colors
    val reduced = LocalMotionPrefs.current.reducedMotion
    var closed by remember { mutableStateOf(false) }
    if (live && !reduced) {
        LaunchedEffect(Unit) {
            while (true) {
                kotlinx.coroutines.delay(kotlin.random.Random.nextLong(BylineSpec.BLINK_MIN_MS, BylineSpec.BLINK_MAX_MS))
                closed = true
                kotlinx.coroutines.delay(BylineSpec.CLOSED_MS)
                closed = false
            }
        }
    }
    val awake = smallPicture(Res.drawable.pose_g01, size)
    val asleep = if (live && !reduced) smallPicture(Res.drawable.pose_g01b, size) else awake
    Box(modifier.size(size).clip(CircleShape).border(1.dp, colors.ink.copy(alpha = 0.7f), CircleShape).testTag("mascot-byline")) {
        androidx.compose.foundation.Image(
            if (closed) asleep else awake,
            contentDescription = "吉祥物",
            modifier = Modifier.size(size),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        )
    }
}




@Stable
class NoteVoice {
    var spoken: String? by mutableStateOf(null)
        private set
    internal var tick by mutableIntStateOf(0)
        private set

    fun say(line: String?) {
        if (line.isNullOrEmpty()) return
        spoken = line
        tick++
    }

    internal fun rest() {
        spoken = null
    }
}

@Composable
fun rememberNoteVoice(): NoteVoice {
    val voice = remember { NoteVoice() }
    LaunchedEffect(voice.tick) {
        if (voice.spoken != null) {
            delay(GugaMotion.MASCOT_LINE_HOLD_MS.toLong())
            voice.rest()
        }
    }
    return voice
}


@Composable
fun editorNoteShown(line: String?): Boolean {
    val prefs = LocalGugaPrefs.current
    return prefs.showMascot && (!prefs.mascotSpeaks || line != null)
}








@Composable
fun EditorNote(line: String?, modifier: Modifier = Modifier, label: String = "提示", english: String = "NOTES", voice: NoteVoice? = null, photo: Dp = if (Guga.uiMode == UiMode.Tv) 78.dp else 50.dp, live: Boolean = true) {
    val prefs = LocalGugaPrefs.current
    if (!prefs.showMascot) return
    val colors = Guga.colors
    val type = Guga.type
    val text = if (prefs.mascotSpeaks) voice?.spoken ?: line else null
    Row(modifier.fillMaxWidth().testTag("editor-note"), verticalAlignment = Alignment.CenterVertically) {
        Byline(photo, live = live)
        if (text != null) {
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                BasicText("$label · $english", Modifier.inked(), style = Guga.note(type.kicker, colors.spot, letterSpacing = 0.2.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(text, Modifier.padding(top = 5.dp), style = Guga.song(type.lead * 0.96f, color = colors.dim).copy(fontStyle = FontStyle.Italic), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}





@Composable
fun PosePlaceholder(pose: String, modifier: Modifier = Modifier, size: Dp = 96.dp) {
    val prefs = LocalGugaPrefs.current
    if (!prefs.showMascot) return
    val colors = Guga.colors
    Column(modifier.testTag("pose-placeholder"), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                drawCircle(colors.line, radius = this.size.minDimension / 2 - 1.dp.toPx(), center = Offset(this.size.width / 2, this.size.height / 2), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))
            }
            Byline(size * 0.7f, live = false)
        }
        BasicText("轮廓占位 · $pose", Modifier.padding(top = 6.dp), style = Guga.song(Guga.type.fine, color = colors.faint), maxLines = 1)
    }
}
