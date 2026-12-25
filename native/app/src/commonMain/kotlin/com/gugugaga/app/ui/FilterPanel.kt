package com.gugugaga.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import com.gugugaga.app.data.rememberQuery
import com.gugugaga.app.model.FilterGroupId
import com.gugugaga.app.model.ListKey
import com.gugugaga.app.model.PERSON_ROLES
import com.gugugaga.app.model.addPerson
import com.gugugaga.app.model.clearGroup
import com.gugugaga.app.model.cycleFeature
import com.gugugaga.app.model.groupHint
import com.gugugaga.app.model.groupSelectedCount
import com.gugugaga.app.model.groupSummary
import com.gugugaga.app.model.mergeQueries
import com.gugugaga.app.model.panelSelected
import com.gugugaga.app.model.removePerson
import com.gugugaga.app.model.resetConditions
import com.gugugaga.app.model.setIndexNumber
import com.gugugaga.app.model.setList
import com.gugugaga.app.model.setMinScore
import com.gugugaga.app.model.setPersonRole
import com.gugugaga.app.model.toggleInList
import com.gugugaga.app.model.toggleQuality
import com.gugugaga.app.model.toggleStatus
import com.gugugaga.app.model.visibleGroups
import com.gugugaga.app.model.withSelected
import com.gugugaga.core.FilterOption
import com.gugugaga.core.FilterOptions
import com.gugugaga.core.FilterScope
import com.gugugaga.core.LibraryQuery
import com.gugugaga.core.PersonResult
import com.gugugaga.core.availableFilterDefs
import com.gugugaga.core.jsNumberToString
import com.gugugaga.core.queryKey
import com.gugugaga.ds.components.BottomSheet
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.FilterChip
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.Popover
import com.gugugaga.ds.components.Skeleton
import com.gugugaga.ds.components.SkeletonVariant
import com.gugugaga.ds.components.Slider
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.glass.SceneAnchor
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme
import kotlinx.coroutines.delay


private val ALWAYS_GROUPS = listOf(FilterGroupId.Status, FilterGroupId.Year, FilterGroupId.Rating, FilterGroupId.Quality)


private val MORE_GROUPS = listOf(
    FilterGroupId.Score, FilterGroupId.Feature, FilterGroupId.VideoType, FilterGroupId.Studio, FilterGroupId.Person,
    FilterGroupId.SeriesStatus, FilterGroupId.Codec, FilterGroupId.Number,
)


private val PREVIEW = mapOf(FilterGroupId.Genre to 8, FilterGroupId.Year to 6, FilterGroupId.Rating to 8)

private typealias EditFn = ((LibraryQuery) -> LibraryQuery) -> Unit







@Composable
fun FilterPanel(
    open: Boolean,
    onClose: () -> Unit,
    scope: FilterScope,
    query: LibraryQuery,
    onChange: (LibraryQuery) -> Unit,
    baseQuery: LibraryQuery,
    anchor: SceneAnchor,
    hideGroups: List<FilterGroupId> = emptyList(),
    title: String = "筛选",
) {
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    val session = rememberSession() ?: return
    val client = session.client
    val sheet = d.isPhone
    val instant = !sheet

    var draft by remember { mutableStateOf(query) }
    val qk = queryKey(query)

    LaunchedEffect(open, qk, instant) { if (open || instant) draft = query }
    val edit: EditFn = { update ->
        val next = update(draft)
        draft = next
        if (instant) onChange(next)
    }

    val optionsQ = rememberQuery<FilterOptions>(if (open) "filter-options|${session.identity}|${scope.parentId}|${scope.includeItemTypes?.joinToString(",")}" else null, staleMs = 10 * 60_000L) { client.getFilterOptions(scope) }
    val options = optionsQ.data
    val kinds = scope.includeItemTypes
    val visible = remember(kinds, options, hideGroups) { visibleGroups(kinds, options, hideGroups).toSet() }
    val countQuery = remember(baseQuery, scope, kinds, draft) {
        mergeQueries(baseQuery.copy(parentId = scope.parentId ?: baseQuery.parentId, includeItemTypes = kinds?.takeIf { it.isNotEmpty() } ?: baseQuery.includeItemTypes), draft)
    }
    val count = rememberQuery<Int>(if (open) "count|${session.identity}|${queryKey(countQuery)}" else null, staleMs = 30_000L) {
        client.getItems(countQuery.copy(limit = 0), com.gugugaga.core.ItemsRequestOptions(fields = emptyList(), enableImages = false, enableUserData = false)).totalRecordCount
    }
    val selected = panelSelected(draft)
    val countLabel = count.data?.let { "显示 $it 项结果" } ?: "显示结果"
    val done = {
        if (!instant) onChange(draft)
        onClose()
    }
    val body: @Composable () -> Unit = {
        if (optionsQ.error != null && options == null) {
            EmptyBlock("筛选项加载失败", description = "仍可使用不依赖服务器列表的条件（状态、特性、画质、评分）。", action = { GlassButton("重试", optionsQ.refetch, size = ButtonSize.Sm) })
        }
        CompactGroups(draft, edit, scope, options, optionsQ.loading, visible)
    }
    if (sheet) {
        BottomSheet(open, onClose, title, actionLabel = countLabel, onAction = done) {
            Column(Modifier.padding(horizontal = d.space2), verticalArrangement = Arrangement.spacedBy(d.space3)) {
                Text(if (selected > 0) "已选 $selected 项条件" else "同组内为“或”，不同组之间为“且”", color = c.onGlassDim, style = GuguTheme.type.caption)
                body()
            }
        }
    } else {
        Popover(open, anchor, onClose, Modifier.testTag("filter-panel")) {
            Column(Modifier.width(d.r(24f)), verticalArrangement = Arrangement.spacedBy(d.space3)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = d.space2), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space3)) {
                    Text(title, weight = FontWeight.Bold, style = GuguTheme.type.title)
                    if (selected > 0) Text("已选 $selected", color = c.onGlassDim, style = GuguTheme.type.caption)
                    Box(Modifier.weight(1f))
                    if (selected > 0) GlassButton("清除", { edit { resetConditions(it) } }, Modifier.testTag("filter-clear"), size = ButtonSize.Sm)
                }
                body()
                Row(Modifier.fillMaxWidth().padding(horizontal = d.space2), horizontalArrangement = Arrangement.spacedBy(d.space3, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                    GlassButton("重置", { edit { resetConditions(it) } }, enabled = selected > 0)
                    GlassButton(countLabel, done, Modifier.testTag("filter-done"), variant = ButtonVariant.Prominent)
                }
            }
        }
    }
}

private fun titleOf(id: FilterGroupId) = id.title


@Composable
private fun CompactGroups(draft: LibraryQuery, edit: EditFn, scope: FilterScope, options: FilterOptions?, loading: Boolean, visible: Set<FilterGroupId>) {
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    var expanded by remember { mutableStateOf(setOf<FilterGroupId>()) }
    Column(Modifier.padding(horizontal = d.space2), verticalArrangement = Arrangement.spacedBy(d.space4)) {
        for (id in ALWAYS_GROUPS.filter { it in visible }) androidx.compose.runtime.key(id) {
            Column(Modifier.testTag("filter-group-${id.id}"), verticalArrangement = Arrangement.spacedBy(d.space2)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space2)) {
                    Text(titleOf(id), weight = FontWeight.Bold)
                    Text(groupHint(id, draft, options), color = c.onGlassDim, style = GuguTheme.type.caption, modifier = Modifier.weight(1f), maxLines = 1)
                    if (groupSelectedCount(draft, id) > 0) GlassButton("清除", { edit { clearGroup(it, id) } }, size = ButtonSize.Sm)
                }
                GroupBody(id, draft, edit, scope, options, loading, PREVIEW[id])
            }
        }
        for (id in MORE_GROUPS.filter { it in visible }) androidx.compose.runtime.key(id) {
            val open = id in expanded
            val press = rememberPressState(PressKind.Button)
            Column(Modifier.testTag("filter-more-${id.id}"), verticalArrangement = Arrangement.spacedBy(d.space2)) {
                Row(
                    Modifier.fillMaxWidth().pressable(press, label = titleOf(id)) { expanded = if (open) expanded - id else expanded + id }.padding(vertical = d.space1),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space2),
                ) {
                    Text(titleOf(id), weight = FontWeight.Bold)
                    Text(groupSummary(id, draft, options, scope.includeItemTypes), Modifier.weight(1f), color = c.onGlassDim, style = GuguTheme.type.caption, maxLines = 1)
                    Icon(if (open) GuguIcon.ChevronDown else GuguIcon.ChevronRight, c.onGlassDim, d.r(1f))
                }
                if (open) {
                    Column(verticalArrangement = Arrangement.spacedBy(d.space2)) {
                        if (groupSelectedCount(draft, id) > 0) GlassButton("清除${titleOf(id)}", { edit { clearGroup(it, id) } }, size = ButtonSize.Sm)
                        GroupBody(id, draft, edit, scope, options, loading, null)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    val d = GuguTheme.dimens
    FlowRow(horizontalArrangement = Arrangement.spacedBy(d.space2), verticalArrangement = Arrangement.spacedBy(d.space2)) { content() }
}

@Composable
private fun GroupBody(id: FilterGroupId, draft: LibraryQuery, edit: EditFn, scope: FilterScope, options: FilterOptions?, loading: Boolean, preview: Int?) {
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    val defs = availableFilterDefs(scope.includeItemTypes)
    when (id) {
        FilterGroupId.Status -> ChipRow { for (def in defs.status) FilterChip(def.label, def.id in (draft.status ?: emptyList()), { edit { toggleStatus(it, def.id) } }, Modifier.testTag("filter-status-${def.id}")) }
        FilterGroupId.Feature -> {
            ChipRow {
                for (def in defs.features) {
                    val v = draft.features?.get(def.id)
                    FilterChip(if (v == false) def.labelNot else def.label, v != null, { edit { cycleFeature(it, def.id) } })
                }
            }
            Text("点击依次切换：必须有 → 必须没有 → 不限", color = c.onGlassFaint, style = GuguTheme.type.caption)
        }
        FilterGroupId.Quality -> ChipRow { for (def in defs.quality.filter { it.id != "4K" || options?.capabilities?.is4K != false }) FilterChip(def.label, def.id in (draft.quality ?: emptyList()), { edit { toggleQuality(it, def.id) } }, Modifier.testTag("filter-quality-${def.id}")) }
        FilterGroupId.VideoType -> ChipRow { for (def in defs.videoTypes) FilterChip(def.label, def.id in (draft.videoTypes ?: emptyList()), { edit { q -> setList(q, ListKey.VideoTypes, toggleInList(q.videoTypes, def.id)) } }) }
        FilterGroupId.Genre -> OptionPicker(options?.genres, loading, options != null && !options.capabilities.genres, draft.genres, preview, 200, { v -> edit { setList(it, ListKey.Genres, v) } }, "filter-genre")
        FilterGroupId.Tag -> {
            OptionPicker(options?.tags, loading, options != null && !options.capabilities.tags, draft.tags, null, 200, { v -> edit { setList(it, ListKey.Tags, v) } }, "filter-tag")
            if (options != null && options.tags.isNotEmpty()) {
                Text("排除标签", weight = FontWeight.SemiBold, color = c.onGlassDim, style = GuguTheme.type.caption)
                OptionPicker(options.tags, false, false, draft.excludeTags, null, 200, { v -> edit { setList(it, ListKey.ExcludeTags, v) } }, "filter-extag")
            }
        }
        FilterGroupId.Year -> OptionPicker(options?.years, loading, options != null && !options.capabilities.years, draft.years, preview, 80, { v -> edit { setList(it, ListKey.Years, v) } }, "filter-year")
        FilterGroupId.Rating -> OptionPicker(options?.officialRatings, loading, options != null && !options.capabilities.officialRatings, draft.officialRatings, preview, 200, { v -> edit { setList(it, ListKey.OfficialRatings, v) } }, "filter-rating")
        FilterGroupId.Studio -> OptionPicker(options?.studios, loading, options != null && !options.capabilities.studios, draft.studioIds, null, 24, { v -> edit { setList(it, ListKey.StudioIds, v) } }, "filter-studio")
        FilterGroupId.Person -> PersonPicker(draft, edit, scope)
        FilterGroupId.Score -> Column(verticalArrangement = Arrangement.spacedBy(d.space3)) {
            ScoreRow("社区评分", draft.minCommunityRating ?: 0.0, 10.0, 0.5, { if (it > 0) "≥ ${com.gugugaga.app.model.jsToFixed(it, 1)}" else "不限" }) { v -> edit { setMinScore(it, false, v) } }
            ScoreRow("影评评分", draft.minCriticRating ?: 0.0, 100.0, 5.0, { if (it > 0) "≥ ${jsNumberToString(it)}" else "不限" }) { v -> edit { setMinScore(it, true, v) } }
        }
        FilterGroupId.SeriesStatus -> ChipRow { for (def in defs.seriesStatus) FilterChip(def.label, def.id in (draft.seriesStatus ?: emptyList()), { edit { q -> setList(q, ListKey.SeriesStatus, toggleInList(q.seriesStatus, def.id)) } }) }
        FilterGroupId.Codec -> Column(verticalArrangement = Arrangement.spacedBy(d.space2)) {
            if (options != null && options.containers.isNotEmpty()) { SubLabel("容器"); OptionPicker(options.containers, false, false, draft.containers, null, 200, { v -> edit { setList(it, ListKey.Containers, v) } }, "filter-container") }
            if (options != null && options.videoCodecs.isNotEmpty()) { SubLabel("视频编码"); OptionPicker(options.videoCodecs, false, false, draft.videoCodecs, null, 200, { v -> edit { setList(it, ListKey.VideoCodecs, v) } }, "filter-vcodec") }
            if (options != null && options.audioCodecs.isNotEmpty()) { SubLabel("音频编码"); OptionPicker(options.audioCodecs, false, false, draft.audioCodecs, null, 200, { v -> edit { setList(it, ListKey.AudioCodecs, v) } }, "filter-acodec") }
            if (options == null || (options.containers.isEmpty() && options.videoCodecs.isEmpty() && options.audioCodecs.isEmpty())) Text("服务器没有提供容器 / 编码列表。", color = c.onGlassFaint, style = GuguTheme.type.caption)
        }
        FilterGroupId.Number -> Column(verticalArrangement = Arrangement.spacedBy(d.space2)) {
            NumberRow("季号", draft.parentIndexNumber, max = 99) { v -> edit { setIndexNumber(it, true, v?.toDouble()) } }
            NumberRow("集号 ≥", draft.minIndexNumber, max = 999) { v -> edit { setIndexNumber(it, false, v?.toDouble()) } }
        }
    }
}

@Composable
private fun SubLabel(text: String) = Text(text, weight = FontWeight.SemiBold, color = GuguTheme.colors.onGlassDim, style = GuguTheme.type.caption)


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <V : Any> OptionPicker(
    options: List<FilterOption<V>>?, loading: Boolean, unsupported: Boolean, selected: List<V>?, preview: Int?, chipLimit: Int, onChange: (List<V>) -> Unit, tag: String,
) {
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    var all by remember { mutableStateOf(false) }
    if (options == null && loading) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(d.space2), verticalArrangement = Arrangement.spacedBy(d.space2)) { repeat(6) { Box(Modifier.width(d.r(4f))) { Skeleton(SkeletonVariant.Text) } } }
        return
    }
    val rows = withSelected((options ?: emptyList()).map { it.value to it.label }, selected)
    if (rows.isEmpty()) {

        Text(if (unsupported) "服务器未提供该项的可选值" else "暂无可选项", color = c.onGlassFaint, style = GuguTheme.type.caption)
        return
    }
    val limited = rows.take(chipLimit)
    val shown = if (preview != null && !all && limited.size > preview) {

        val sel = (selected ?: emptyList()).toSet()
        limited.filterIndexed { i, r -> i < preview || r.first in sel }
    } else limited
    FlowRow(Modifier.testTag(tag), horizontalArrangement = Arrangement.spacedBy(d.space2), verticalArrangement = Arrangement.spacedBy(d.space2)) {
        for ((value, label) in shown) androidx.compose.runtime.key(value) {
            val on = value in (selected ?: emptyList())
            FilterChip(label, on, { onChange(toggleInList(selected, value)) })
        }
        if (preview != null && limited.size > preview) {
            FilterChip(if (all) "收起" else "更多 (${limited.size - shown.size}) ›", false, { all = !all })
        }
    }
}

@Composable
private fun ScoreRow(label: String, value: Double, max: Double, step: Double, format: (Double) -> String, onCommit: (Double?) -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    var live by remember(value) { mutableStateOf(value) }
    Column(verticalArrangement = Arrangement.spacedBy(d.space1)) {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(label, weight = FontWeight.SemiBold)
            Text(format(live), color = c.onGlassDim, style = GuguTheme.type.caption)
        }
        Slider(
            (live / max).toFloat(), { v -> live = kotlin.math.round(v.toDouble() * max / step) * step },
            onValueChangeEnd = { v -> onCommit((kotlin.math.round(v.toDouble() * max / step) * step).takeIf { it > 0 }) },
            label = label, steps = (step / max).toFloat(),
        )
    }
}

@Composable
private fun NumberRow(label: String, value: Int?, max: Int, onChange: (Int?) -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space3)) {
        Text(label, Modifier.width(d.r(6f)), weight = FontWeight.SemiBold)

        BarPill {
            GlassButton("−", { onChange(if (value == null) null else if (value <= 0) null else value - 1) }, size = ButtonSize.Sm, enabled = value != null)
            Text(value?.toString() ?: "不限", Modifier.width(d.r(4f)), color = c.onGlassDim, align = androidx.compose.ui.text.style.TextAlign.Center)
            GlassButton("+", { onChange(((value ?: -1) + 1).coerceAtMost(max)) }, size = ButtonSize.Sm, enabled = (value ?: -1) < max)
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonPicker(draft: LibraryQuery, edit: EditFn, scope: FilterScope) {
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    val session = rememberSession() ?: return
    var term by remember { mutableStateOf("") }
    var debounced by remember { mutableStateOf("") }
    LaunchedEffect(term) {
        delay(250)
        debounced = term.trim()
    }

    val roles = draft.personTypes
    val results = rememberQuery<List<PersonResult>>(if (debounced.isNotEmpty()) "people|${session.identity}|${scope.parentId}|${roles?.joinToString(",").orEmpty()}|$debounced" else null, staleMs = 60_000L) {
        session.client.searchPeople(debounced, scope, roles, 12)
    }
    val ids = draft.personIds ?: emptyList()
    val names = rememberEntityNames(ids)
    Column(verticalArrangement = Arrangement.spacedBy(d.space2)) {
        AppField(term, { term = it }, "搜索演员 / 导演 / 编剧…", leading = GuguIcon.Search, testTag = "filter-person-search")
        if (ids.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(d.space2), verticalArrangement = Arrangement.spacedBy(d.space2)) {
                for (id in ids) androidx.compose.runtime.key(id) { FilterChip(names[id] ?: "人物 $id", true, { edit { removePerson(it, id) } }) }
            }
        }

        Text("角色", weight = FontWeight.SemiBold, color = c.onGlassDim, style = GuguTheme.type.caption)
        ChipRow {
            for ((role, label) in PERSON_ROLES) androidx.compose.runtime.key(label) {
                FilterChip(label, (draft.personTypes?.firstOrNull() ?: null) == role, { edit { setPersonRole(it, role) } })
            }
        }
        val found = results.data
        if (debounced.isEmpty()) {
            Text("输入姓名搜索；多个人物之间为“或”，要求同时出演请分别筛选。", color = c.onGlassFaint, style = GuguTheme.type.caption)
        } else {
            when {
                found == null && results.loading -> Text("搜索中…", color = c.onGlassFaint, style = GuguTheme.type.caption)
                found.isNullOrEmpty() -> Text(if (results.error != null) "搜索失败，请重试" else "没有找到相关人物", color = c.onGlassFaint, style = GuguTheme.type.caption)
                else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(d.space2), verticalArrangement = Arrangement.spacedBy(d.space2)) {
                    for (p in found) androidx.compose.runtime.key(p.id) { FilterChip(p.name, p.id in ids, { edit { q -> if (p.id in ids) removePerson(q, p.id) else addPerson(q, p.id) } }) }
                }
            }
        }
    }
}


@Composable
fun rememberEntityNames(ids: List<String>): Map<String, String> {
    val session = rememberSession()
    val q = rememberQuery<Map<String, String>>(if (ids.isNotEmpty() && session != null) "entity-names|${session.identity}|${ids.sorted().joinToString(",")}" else null, staleMs = 60 * 60_000L) {
        session!!.client.getItemsByIds(ids, com.gugugaga.core.ItemsRequestOptions(fields = emptyList(), enableImages = false, enableUserData = false)).associate { it.id to it.name }
    }
    return q.data ?: emptyMap()
}
