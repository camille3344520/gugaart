package com.gugaart.ui.tv.system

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.detail.TvActionButton
import com.gugaart.ui.tv.detail.TvBlockFocus
import com.gugaart.ui.tv.detail.TvDir
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusSpec
import com.gugaart.ui.tv.detail.TvGroup
import com.gugaart.ui.tv.detail.TvGroups
import com.gugaart.ui.tv.detail.enterWhenReady
import com.gugugaga.ds.focus.FocusRegistry









object TvSettingsEdit {
    const val FIELD = "edit-field"
    const val ACTIONS = "edit-actions"
    const val SAVE = "edit-save"
    const val CLEAR = "edit-clear"
    const val REVEAL = "edit-reveal"


    var typing: Boolean = false
        internal set


    var input: ((String) -> Unit)? = null
        internal set


    fun keyboardOf(edit: TvText): KeyboardType = if (edit.words) KeyboardType.Text else if (edit.hint.startsWith("http")) KeyboardType.Uri else KeyboardType.Ascii
}

@Composable
internal fun TvSettingsEditPane(
    title: String,
    edit: TvText,
    draft: String,
    onDraft: (String) -> Unit,
    typing: Boolean,
    onTyping: (Boolean) -> Unit,
    reveal: Boolean,
    onReveal: () -> Unit,
    onSave: () -> Unit,
    groups: TvGroups,
    focus: FocusRegistry,
) {
    val colors = Guga.colors
    val mask = edit.secret && !reveal
    LaunchedEffect(typing) {
        TvSettingsEdit.typing = typing
        if (!typing) {

            groups.forget(TvSettingsEdit.ACTIONS)
            groups.enterWhenReady(TvSettingsEdit.ACTIONS, focus)
        }
    }
    DisposableEffect(onDraft) {
        TvSettingsEdit.input = onDraft
        onDispose { TvSettingsEdit.input = null }
    }
    Column(Modifier.fillMaxSize().padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 44.dp).testTag("tv-settings-edit")) {
        BasicText(title, Modifier.padding(bottom = 22.dp), style = Guga.song(38.sp, FontWeight.Black), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(edit.english.ifEmpty { edit.label }, Modifier.padding(bottom = 10.dp), style = Guga.song(22.sp, color = colors.spot), maxLines = 1)
        TvGroup(TvSettingsEdit.FIELD, listOf(TvSettingsEdit.FIELD), horizontal = true, default = TvSettingsEdit.FIELD)
        TvBlockFocus(
            TvSettingsEdit.FIELD,
            { onTyping(true) },
            Modifier.fillMaxWidth().then(if (typing) Modifier.background(colors.paper).border(3.dp, colors.spot) else Modifier),
            label = edit.label,
            kind = TvFocusKind.Row,
        ) { focused ->
            Box(Modifier.fillMaxWidth().height(96.dp).padding(horizontal = 24.dp), contentAlignment = Alignment.CenterStart) {
                if (typing) {
                    TvEditText(
                        draft, onDraft, mask, TvSettingsEdit.keyboardOf(edit), ImeAction.Done,
                        onIme = onSave,
                        onLeave = { dir -> if (dir == TvDir.Down || dir == TvDir.Up) onTyping(false) },
                        words = edit.words,
                    )
                } else {
                    val shown = if (mask) "•".repeat(draft.length) else draft
                    BasicText(
                        shown.ifEmpty { edit.hint },
                        style = (if (focused) colors.onInk else if (shown.isEmpty()) colors.faint else colors.ink).let { if (edit.words) Guga.song(36.sp, color = it) else Guga.numeral(40.sp, it) },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        edit.note?.let { BasicText(it, Modifier.padding(top = 14.dp), style = Guga.song(24.sp, color = colors.dim), maxLines = 2, overflow = TextOverflow.Ellipsis) }
        Spacer(Modifier.height(36.dp))
        val actions = listOfNotNull(TvSettingsEdit.SAVE, TvSettingsEdit.REVEAL.takeIf { edit.secret }, TvSettingsEdit.CLEAR)
        TvGroup(TvSettingsEdit.ACTIONS, actions, horizontal = true, default = TvSettingsEdit.SAVE)
        Row(horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
            for (id in actions) {
                val label = when (id) {
                    TvSettingsEdit.SAVE -> "保存"
                    TvSettingsEdit.REVEAL -> if (reveal) "隐藏" else "显示"
                    else -> "清空"
                }
                TvActionButton(
                    id,
                    label,
                    {
                        when (id) {
                            TvSettingsEdit.SAVE -> onSave()
                            TvSettingsEdit.REVEAL -> onReveal()
                            else -> onDraft("")
                        }
                    },
                    Modifier.width(200.dp),
                    primary = id == TvSettingsEdit.SAVE,
                )
            }
        }
    }
}
