package com.gugaart.ui.tvbox

import com.gugaart.ui.lock.listedSubs
import com.gugaart.ui.screens.settings.rememberGugaStore
import com.gugaart.ui.data.Privacy
import com.gugaart.ui.lock.PrivateCopy
import com.gugaart.ui.lock.PrivateSource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.data.Rules
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvBack
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.TvLineField
import com.gugaart.ui.tv.TvManageRow
import com.gugaart.ui.tv.detail.LocalTvGroups
import com.gugaart.ui.tv.detail.TvSecHead
import com.gugaart.ui.tv.detail.TvDetailSpec
import com.gugaart.ui.tv.detail.tvMember
import com.gugaart.ui.tv.phone.PhoneAsk
import com.gugaart.ui.tv.phone.PhoneField
import com.gugaart.ui.tv.phone.TvPhoneAsk
import com.gugaart.ui.tv.phone.TvPhoneSpec
import com.gugaart.ui.tv.system.TvEditText
import com.gugaart.ui.wide.LocalWideNav
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.LocalFocusZone
import com.gugugaga.ds.focus.fullFocusKey
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import kotlinx.coroutines.delay




const val TVBOX_ADD_KEY = "tvbox-add"


const val TVBOX_PHONE_KEY = "tvbox-phone"

private const val MNG = "tvbox-mng-"
private const val NAME_KEY = MNG + "name"
private const val CANCEL_KEY = MNG + "cancel"

private fun subKey(i: Int) = "tvbox-sub-$i"


private object TvBoxTvSubsSpec {
    val ROW = 84.dp
    val ROW_BIG = 136.dp
    val PAD = 20.dp
    val PAD_BIG = 30.dp

    val PLUS = 22.dp
    val PLUS_AIR = 22.dp


    val FIELD_PAD = 10.dp
    val FIELD_AIR = 4.dp
    val FIELD_H = 44.dp
    val LABEL = 19.sp
    val URL = 30.sp


    val BLOCK_IN = 40.dp
    val BLOCK_TOP = 10.dp
    val BLOCK_BOTTOM = 14.dp
    val BLOCK_LINE = 3.dp
    val BLOCK_PAD = 22.dp
    val TITLE = 26.sp
    val NOTE = 22.sp
    val NOTE_LINE = 34.sp
    val NOTE_AIR = 14.dp

    val TEXT_IN = 18.dp


    val PHONE_BOTTOM = 14.dp
}


@Stable
class TvBoxTvSubsState {
    val manage = TvBoxSubManage()


    internal var returnTo: String? by mutableStateOf(null)


    var onOpen: () -> Unit = {}


    internal var phone: Boolean by mutableStateOf(false)
        private set

    val open: Boolean get() = manage.id != null || phone

    internal fun manage(id: String) {
        onOpen()
        returnTo = null
        phone = false
        manage.open(id)
    }

    internal fun askPhone() {
        onOpen()
        returnTo = null
        manage.close()
        phone = true
    }


    fun close() {
        val at = TvBoxHub.subs.listedSubs().indexOfFirst { it.id == manage.id }
        returnTo = if (at >= 0) subKey(at) else null
        phone = false
        manage.close()
    }


    fun reset() {
        returnTo = null
        phone = false
        manage.close()
    }
}


internal fun tvboxManageKeys(sub: TvBoxSub, m: TvBoxSubManage): List<String> = when (m.step) {
    TvBoxManageStep.Menu -> listOfNotNull(MNG + "rename", MNG + "reload", if (sub.pick != null) MNG + "depot" else null, MNG + "private", MNG + "remove")
    TvBoxManageStep.Rename -> listOf(NAME_KEY, MNG + "save", CANCEL_KEY)
    TvBoxManageStep.Depot -> m.depots.orEmpty().indices.map { MNG + "depot-$it" } + CANCEL_KEY
    TvBoxManageStep.Remove -> listOf(CANCEL_KEY, MNG + "remove-ok")
}


internal fun tvboxManageStart(sub: TvBoxSub, m: TvBoxSubManage): String {
    val keys = tvboxManageKeys(sub, m)
    if (m.step != TvBoxManageStep.Depot) return keys.first()
    val at = m.depots?.indexOfFirst { it.url == sub.pick } ?: -1
    return keys[at.coerceAtLeast(0)]
}


internal fun tvboxFocusAfterRemoval(index: Int, left: Int): String = if (left <= 0) TVBOX_ADD_KEY else subKey(index.coerceIn(0, left - 1))


internal fun tvboxSubKeys(subs: List<TvBoxSub>, state: TvBoxTvSubsState): List<String> = buildList {
    for ((i, s) in subs.listedSubs().withIndex()) {
        add(subKey(i))
        if (s.id == state.manage.id) addAll(tvboxManageKeys(s, state.manage))
    }
    add(TVBOX_ADD_KEY)
    add(TVBOX_PHONE_KEY)
}


internal val TVBOX_PHONE_ASK = PhoneAsk(
    "添加订阅",
    listOf(PhoneField(PHONE_URL, "订阅地址", "https://…", PhoneField.URL), PhoneField(PHONE_NAME, "名称（可选）", required = false)),
    "添加到电视",
    lead = "扫码后输入订阅地址",
)
private const val PHONE_URL = "url"
private const val PHONE_NAME = "name"


internal fun tvboxUrlProblem(url: String): String? =
    if (url.startsWith("http://", true) || url.startsWith("https://", true)) null else "地址需以 http:// 或 https:// 开头"






@Composable
fun TvBoxTvSubs(state: TvBoxTvSubsState, editing: String?, onEdit: (String?) -> Unit, big: Boolean = false, onEnter: () -> Unit) {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val g = LocalGraph.current
    val wide = LocalWideNav.current
    val colors = Guga.colors
    val zone = LocalFocusZone.current
    val session by g.session.session.collectAsState()
    remember(g) { TvBoxHub.bind(g) }
    val manage = state.manage
    val adding = editing == TVBOX_ADD_KEY
    var url by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }

    fun add(u: String, name: String?): String? {
        tvboxUrlProblem(u)?.let { return it }
        val sub = TvBoxHub.add(u, name)
        url = ""
        problem = null
        state.reset()
        onEdit(null)
        enterTvBox(sub.id, g.nav, wide)
        onEnter()
        return null
    }
    fun submit() {
        problem = add(url.trim(), null)
    }

    DisposableEffect(state) { onDispose { state.reset() } }
    suspend fun focus(key: String) {
        repeat(30) {
            if (g.focus.request(fullFocusKey(zone, key))) return
            delay(16)
        }
    }
    val mine = editing != null && (editing == TVBOX_ADD_KEY || editing.startsWith(MNG))
    TvBack(state.open || mine) { if (mine) onEdit(null) else state.close() }

    LaunchedEffect(manage.id, manage.step) {
        val to = manage.sub?.let { tvboxManageStart(it, manage) } ?: state.returnTo ?: return@LaunchedEffect
        state.returnTo = null
        focus(to)
    }

    var typed by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(editing) {
        val from = typed
        typed = editing.takeIf { mine }
        if (editing == null && from != null) focus(from)
    }
    Column(Modifier.fillMaxWidth().testTag("tvbox-tv-subs")) {
        val none = TvBoxHub.subs.isEmpty()
        if (!none) TvSecHead("TVBox 订阅", "TVBOX", Modifier.padding(bottom = TvDetailSpec.SIDE_HEAD_AIR), small = true)
        for ((i, s) in TvBoxHub.subs.listedSubs().withIndex()) {
            val using = s.id == TvBoxHub.activeId
            TvLineRow(
                subKey(i), Rules.episodeNo(i + 1), s.name, tvboxSubNote(s), spotNote = using,
                onLongClick = { if (manage.id == s.id) state.close() else state.manage(s.id) },
            ) {

                val stuck = using && TvBoxHub.states[s.id] == TvBoxState.Loading
                state.reset()
                enterTvBox(s.id, g.nav, wide)
                if (stuck) TvBoxHub.load(s.id, force = true)
                onEnter()
            }
            if (manage.id == s.id) TvBoxManageBlock(s, state, editing, onEdit, emby = session != null) {
                val left = TvBoxHub.subs.listedSubs().size - 1
                state.reset()
                state.returnTo = tvboxFocusAfterRemoval(i, left)
                removeTvBox(s.id, g.nav, wide)

                if (using && session == null) onEnter()
            }
        }
        val groups = LocalTvGroups.current

        val large = big && none
        val addLabel = if (large) "TVBox 订阅" else "添加 TVBox 订阅"
        TvFocusable(onClick = { state.reset(); onEdit(if (adding) null else TVBOX_ADD_KEY) }, modifier = Modifier.fillMaxWidth().then(Modifier.tvMember(groups, TVBOX_ADD_KEY)).then(if (adding) Modifier.background(colors.paper).border(3.dp, colors.spot) else Modifier), key = TVBOX_ADD_KEY, label = addLabel) { focused ->
            Box(Modifier.fillMaxWidth().heightIn(min = if (large) TvBoxTvSubsSpec.ROW_BIG else TvBoxTvSubsSpec.ROW).padding(horizontal = if (large) TvBoxTvSubsSpec.PAD_BIG else TvBoxTvSubsSpec.PAD), contentAlignment = Alignment.CenterStart) {
                if (adding) Column(Modifier.fillMaxWidth().padding(vertical = TvBoxTvSubsSpec.FIELD_PAD).testTag("tvbox-add-editing")) {
                    BasicText("订阅地址", style = Guga.song(TvBoxTvSubsSpec.LABEL, color = colors.spot), maxLines = 1)
                    Box(Modifier.padding(top = TvBoxTvSubsSpec.FIELD_AIR).fillMaxWidth().height(TvBoxTvSubsSpec.FIELD_H), contentAlignment = Alignment.CenterStart) {
                        if (url.isEmpty()) BasicText("https://…", style = Guga.numeral(TvBoxTvSubsSpec.URL, colors.faint), maxLines = 1)
                        TvEditText(url, { url = it; problem = null }, false, KeyboardType.Uri, ImeAction.Done, { submit() }, Guga.numeral(TvBoxTvSubsSpec.URL)) { onEdit(null) }
                    }
                } else {
                    val ink = if (focused) colors.onInk else colors.ink
                    if (large) BasicText(addLabel, style = Guga.song(54.sp, FontWeight.Black, ink, letterSpacing = 0.06.em), maxLines = 1)
                    else AddLine(GuguIcon.Plus, addLabel, ink)
                }
            }
        }
        problem?.let { BasicText(it, Modifier.padding(start = 20.dp, top = 8.dp), style = Guga.song(22.sp, color = colors.seal)) }
        TvFocusable(
            onClick = {
                if (state.phone) state.close() else {
                    onEdit(null)
                    state.askPhone()
                }
            },
            modifier = Modifier.fillMaxWidth().tvMember(groups, TVBOX_PHONE_KEY).testTag("tvbox-phone-add"), key = TVBOX_PHONE_KEY, label = "手机扫码添加订阅",
        ) { focused ->
            Box(Modifier.fillMaxWidth().heightIn(min = TvBoxTvSubsSpec.ROW).padding(horizontal = if (large) TvBoxTvSubsSpec.PAD_BIG else TvBoxTvSubsSpec.PAD), contentAlignment = Alignment.CenterStart) {
                AddLine(GuguIcon.MonitorSmartphone, "手机扫码添加订阅", if (focused) colors.onInk else colors.ink)
            }
        }

        if (state.phone) TvPhoneAsk(TVBOX_PHONE_ASK, Modifier.fillMaxWidth().padding(start = if (large) TvBoxTvSubsSpec.PAD_BIG else 0.dp, top = TvPhoneSpec.TOP, bottom = TvBoxTvSubsSpec.PHONE_BOTTOM)) { sent ->
            add(sent.getValue(PHONE_URL), sent[PHONE_NAME])
        }
    }
}


@Composable
private fun AddLine(icon: GuguIcon, text: String, ink: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TvBoxTvSubsSpec.PLUS_AIR)) {
        Icon(icon, ink, TvBoxTvSubsSpec.PLUS)
        BasicText(text, style = Guga.song(26.sp, FontWeight.Bold, ink), maxLines = 1)
    }
}


@Composable
private fun TvBoxManageBlock(sub: TvBoxSub, state: TvBoxTvSubsState, editing: String?, onEdit: (String?) -> Unit, emby: Boolean, onRemove: () -> Unit) {
    val m = state.manage
    val close = { state.close() }
    @Composable
    fun row(key: String, icon: GuguIcon?, text: String, danger: Boolean = false, note: String? = null, failed: Boolean = false, onClick: () -> Unit) =
        TvManageRow(key, icon, text, danger = danger, note = note, failed = failed, onLongClick = close, onClick = onClick)
    m.ReadDepots()
    TvBoxPushed("tvbox-manage", Modifier.fillMaxWidth().padding(start = TvBoxTvSubsSpec.BLOCK_IN)) {
        when (m.step) {
            TvBoxManageStep.Menu -> {
                row(MNG + "rename", GuguIcon.Pencil, TvBoxManageCopy.RENAME) { m.go(TvBoxManageStep.Rename) }
                row(MNG + "reload", GuguIcon.RefreshCw, TvBoxManageCopy.RELOAD) {
                    TvBoxHub.load(sub.id, force = true)
                    state.close()
                }

                if (sub.pick != null) {
                    val note = m.depotNote()
                    row(MNG + "depot", GuguIcon.Layers, TvBoxManageCopy.DEPOT, note = note, failed = m.depotFailed(note)) { m.askDepots() }
                }
                val prefs by rememberGugaStore().prefs.collectAsState()
                row(MNG + "private", GuguIcon.Lock, if (Privacy.privateSub(sub.id)) PrivateCopy.SHOW else PrivateCopy.HIDE) {
                    close()
                    PrivateSource.toggle(Privacy.privateSub(sub.id), prefs.appLock) { Privacy.setSub(sub.id, it) }
                }
                row(MNG + "remove", GuguIcon.Trash, TvBoxManageCopy.REMOVE, danger = true) { m.go(TvBoxManageStep.Remove) }
            }
            TvBoxManageStep.Rename -> {
                fun save() {
                    TvBoxHub.rename(sub.id, m.draft)
                    state.close()
                }
                TvLineField(NAME_KEY, TvBoxManageCopy.NAME, m.draft, sub.name, editing == NAME_KEY, { onEdit(NAME_KEY) }, { m.draft = it }, onLeave = { onEdit(null) }, onLongClick = close) {
                    onEdit(null)
                    save()
                }
                row(MNG + "save", GuguIcon.Check, "保存") { save() }
                row(CANCEL_KEY, GuguIcon.X, "取消") { state.close() }
            }
            TvBoxManageStep.Depot -> {
                val list = m.depots.orEmpty()
                val names = remember(list) { TvBoxNames(list.map { it.name }) }
                list.forEachIndexed { i, e ->
                    row(MNG + "depot-$i", if (e.url == sub.pick) GuguIcon.Check else null, names.label(e.name)) {
                        if (e.url != sub.pick) TvBoxHub.pickDepot(sub.id, e.url)
                        state.close()
                    }
                }
                row(CANCEL_KEY, GuguIcon.X, "取消") { state.close() }
            }
            TvBoxManageStep.Remove -> {
                TvBoxPushedAsk(TvBoxManageCopy.removeTitle(sub.name), TvBoxManageCopy.removeNotes(using = sub.id == TvBoxHub.activeId, emby = emby))
                row(CANCEL_KEY, GuguIcon.X, "取消") { state.close() }
                row(MNG + "remove-ok", GuguIcon.Trash, TvBoxManageCopy.REMOVE_OK, danger = true, onClick = onRemove)
            }
        }
    }
}


@Composable
internal fun TvBoxPushed(tag: String, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val spot = Guga.colors.spot
    Column(
        modifier
            .padding(top = TvBoxTvSubsSpec.BLOCK_TOP, bottom = TvBoxTvSubsSpec.BLOCK_BOTTOM)
            .drawBehind { drawRect(spot, size = Size(TvBoxTvSubsSpec.BLOCK_LINE.toPx(), size.height)) }
            .padding(start = TvBoxTvSubsSpec.BLOCK_PAD)
            .testTag(tag),
        content = content,
    )
}


@Composable
internal fun TvBoxPushedAsk(title: String, notes: List<String>) {
    BasicText(title, Modifier.padding(start = TvBoxTvSubsSpec.TEXT_IN, top = TvBoxTvSubsSpec.FIELD_AIR), style = Guga.song(TvBoxTvSubsSpec.TITLE, FontWeight.Black), maxLines = 2, overflow = TextOverflow.Ellipsis)
    for ((i, n) in notes.withIndex()) TvBoxPushedNote(n, last = i == notes.lastIndex)
}


@Composable
private fun TvBoxPushedNote(text: String, last: Boolean) {
    BasicText(text, Modifier.padding(start = TvBoxTvSubsSpec.TEXT_IN, top = TvBoxTvSubsSpec.FIELD_AIR, bottom = if (last) TvBoxTvSubsSpec.NOTE_AIR else 0.dp), style = Guga.song(TvBoxTvSubsSpec.NOTE, color = Guga.colors.dim, lineHeight = TvBoxTvSubsSpec.NOTE_LINE), maxLines = 2)
}
