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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.gugaart.ui.tv.TvBack
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.detail.TvActionButton
import com.gugaart.ui.tv.detail.TvBlockFocus
import com.gugaart.ui.tv.detail.TvDir
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusSpec
import com.gugaart.ui.tv.detail.TvGroup
import com.gugaart.ui.tv.detail.TvGroups
import com.gugaart.ui.tv.detail.enterWhenReady
import com.gugaart.ui.tv.phone.PhoneAsk
import com.gugaart.ui.tv.phone.PhoneField
import com.gugaart.ui.tv.phone.TvPhoneAsk
import com.gugaart.ui.tv.phone.TvPhoneSpec
import com.gugugaga.ds.focus.FocusRegistry











object TvSettingsEdit {
    const val FIELD = "edit-field"
    const val ACTIONS = "edit-actions"
    const val SAVE = "edit-save"
    const val CLEAR = "edit-clear"
    const val REVEAL = "edit-reveal"
    const val PHONE = "edit-phone"


    var typing: Boolean = false
        internal set


    var input: ((String) -> Unit)? = null
        internal set


    fun keyboardOf(edit: TvText): KeyboardType = if (edit.words) KeyboardType.Text else if (edit.hint.startsWith("http")) KeyboardType.Uri else KeyboardType.Ascii

    internal const val PHONE_VALUE = "value"


    internal fun phoneAsk(edit: TvText, save: String = "保存", lead: String = phoneLead(edit.label)): PhoneAsk = PhoneAsk(
        edit.label,
        listOf(PhoneField(PHONE_VALUE, edit.label, edit.hint.takeUnless { "留空" in it }.orEmpty(), if (keyboardOf(edit) == KeyboardType.Uri) PhoneField.URL else PhoneField.TEXT, secret = edit.secret)),
        "发送到电视",
        lead = lead,
        again = true,
        sent = "已发送到电视，请在电视上选择「$save」",
    )


    private fun phoneLead(label: String): String {
        val what = label.removePrefix("添加")
        return "扫码后输入" + (if (what.firstOrNull()?.let { it.code < 0x80 } == true) " " else "") + what
    }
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

    save: String = "保存",
    lead: String? = null,
) {
    val colors = Guga.colors
    val mask = edit.secret && !reveal
    var phone by remember(edit.id) { mutableStateOf(false) }
    TvBack(phone) { phone = false }
    LaunchedEffect(typing) {
        TvSettingsEdit.typing = typing

        if (typing) phone = false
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
                        style = if (edit.words) Guga.song(38.sp) else Guga.numeral(46.sp),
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
        val actions = listOfNotNull(TvSettingsEdit.SAVE, TvSettingsEdit.REVEAL.takeIf { edit.secret }, TvSettingsEdit.CLEAR, TvSettingsEdit.PHONE)
        TvGroup(TvSettingsEdit.ACTIONS, actions, horizontal = true, default = TvSettingsEdit.SAVE)
        Row(horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
            for (id in actions) {
                val label = when (id) {
                    TvSettingsEdit.SAVE -> save
                    TvSettingsEdit.REVEAL -> if (reveal) "隐藏" else "显示"
                    TvSettingsEdit.PHONE -> "手机输入"
                    else -> "清空"
                }
                TvActionButton(
                    id,
                    label,
                    {
                        when (id) {
                            TvSettingsEdit.SAVE -> onSave()
                            TvSettingsEdit.REVEAL -> onReveal()
                            TvSettingsEdit.PHONE -> phone = !phone
                            else -> onDraft("")
                        }
                    },
                    Modifier.width(200.dp),
                    primary = id == TvSettingsEdit.SAVE,
                )
            }
        }
        if (phone) {
            val ask = remember(edit.id) { if (lead == null) TvSettingsEdit.phoneAsk(edit, save) else TvSettingsEdit.phoneAsk(edit, save, lead) }
            TvPhoneAsk(ask, Modifier.padding(top = TvPhoneSpec.TOP)) { sent ->
                onDraft(sent.getValue(TvSettingsEdit.PHONE_VALUE))
                focus.request(TvSettingsEdit.SAVE)
                null
            }
        }
    }
}
