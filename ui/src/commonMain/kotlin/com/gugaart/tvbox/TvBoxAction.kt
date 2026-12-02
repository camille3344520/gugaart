package com.gugaart.tvbox

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/*
 * TVBox / CatVod 动作条目协议（vod_tag = "action" 或 vod.action）：
 * 1. 点击动作条目：
 *    - 若 payload 本身是自包含弹窗 JSON（含 type=input/edit/multiInput/multiInputX/menu/select/msgbox/webview/help，
 *      或含 qrcode/imageUrl/input/option 等字段）→ 直接弹窗；若带 initAction 则同时发初始化 / 轮询调用；
 *    - 否则（普通指令串或简短路由 JSON）→ 调爬虫 action(payload)，按返回决定：
 *      - 空 / "{}" → 静默结束（可能爬虫已自己弹原生对话框）；
 *      - 纯文本 / 仅 toast/msg → 屏幕上一行短提示；
 *      - 弹窗 JSON（顶层或包裹在 "action" 字段里）→ 弹自绘对话框；
 *      - 专项动作（__keep__ / __copy__ / __refresh_list__ / __detail__ / __self_search__）→ 执行对应动作。
 * 2. 用户确认 / 选选项 / 轮询 → 拼出 JSON 或动作串交回给 source.action(...)。
 */

enum class TvBoxActionDialogType {
    Input,
    Edit,
    MultiInput,
    Menu,
    Select,
    MsgBox,
    WebView,
    Help,
}

enum class TvBoxActionButtons {
    ConfirmCancel,
    ConfirmOnly,
    CancelOnly,
    ConfirmCancelReset,
}

data class TvBoxActionOption(
    val name: String,
    val action: String,
    val value: String = action,
    val selected: Boolean = false,
)

data class TvBoxActionInputField(
    val id: String,
    val name: String,
    val tip: String? = null,
    val value: String = "",
    val isPassword: Boolean = false,
    val multiLine: Boolean = false,
    val options: List<TvBoxActionOption> = emptyList(),
    val multiSelect: Boolean = false,
    val onlyQuickSelect: Boolean = false,
)

data class TvBoxActionDialogSpec(
    val actionId: String? = null,
    val type: TvBoxActionDialogType = TvBoxActionDialogType.MsgBox,
    val title: String? = null,
    val msg: String? = null,
    val qrcode: String? = null,
    val qrcodeSize: Int? = null,
    val imageUrl: String? = null,
    val isQrcodeImage: Boolean = false,
    val url: String? = null,
    val helpItems: List<Pair<String, String>> = emptyList(),
    val inputs: List<TvBoxActionInputField> = emptyList(),
    val options: List<TvBoxActionOption> = emptyList(),
    val selectedIndex: Int? = null,
    val buttons: TvBoxActionButtons = TvBoxActionButtons.ConfirmCancel,
    val timeoutSec: Int? = null,
    val httpTimeoutSec: Int? = null,
    val keep: Boolean = false,
    val initAction: String? = null,
    val initValue: String? = null,
    val cancelAction: String? = null,
    val cancelValue: String? = null,
    val singleInputId: String = "value",
    val rawJson: JsonObject? = null,
)

sealed interface TvBoxActionSpecial {
    data class Keep(val msg: String?, val reset: Boolean) : TvBoxActionSpecial
    data class Copy(val content: String) : TvBoxActionSpecial
    data object RefreshList : TvBoxActionSpecial
    data class Detail(val siteKey: String?, val ids: String) : TvBoxActionSpecial
    data class SelfSearch(val siteKey: String?, val keyword: String) : TvBoxActionSpecial
}

data class TvBoxActionResult(
    val toast: String? = null,
    val dialog: TvBoxActionDialogSpec? = null,
    val special: TvBoxActionSpecial? = null,
)

sealed interface TvBoxActionEntry {
    data class DirectCall(val payload: String) : TvBoxActionEntry
    data class ShowDialog(val spec: TvBoxActionDialogSpec) : TvBoxActionEntry
}

object TvBoxAction {
    private val DIALOG_TYPES = setOf(
        "input", "edit", "multiinput", "multiinputx",
        "menu", "select", "msgbox", "webview", "browser", "url", "help",
    )

    /** 判断点击动作条目时是直接本地弹窗还是先调 `source.action(...)`。 */
    fun parseEntry(payload: String, fallbackTitle: String? = null): TvBoxActionEntry {
        val trimmed = payload.trim()
        if (!trimmed.startsWith("{")) return TvBoxActionEntry.DirectCall(trimmed)
        val obj = parseObjectOrNull(trimmed) ?: return TvBoxActionEntry.DirectCall(trimmed)

        val directAction = (obj["action"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        val nestedAction = obj["action"] as? JsonObject
        val target = nestedAction ?: obj
        if (nestedAction == null && directAction != null && !hasDialogSpecFields(obj)) {
            return TvBoxActionEntry.DirectCall(directAction)
        }
        if (hasDialogSpecFields(target)) {
            return TvBoxActionEntry.ShowDialog(parseDialogSpec(target, proxyBase = null, fallbackTitle = fallbackTitle))
        }
        return TvBoxActionEntry.DirectCall(trimmed)
    }

    /** 解析爬虫 `action(...)` 返回的字符串（可能是空、纯文本、提示 JSON、弹窗 JSON 或专项动作）。 */
    fun parseResult(raw: String?, proxyBase: String? = null, fallbackTitle: String? = null): TvBoxActionResult? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty() || text.equals("null", ignoreCase = true)) return null
        if (!text.startsWith("{")) {
            return TvBoxActionResult(toast = cleanDisplayText(text))
        }
        val root = parseObjectOrNull(text) ?: return TvBoxActionResult(toast = cleanDisplayText(text))
        if (root.isEmpty()) return null

        val topToast = cleanDisplayText(root.str("toast"))
        val actionEl = root["action"]
        val targetObj: JsonObject? = when (actionEl) {
            is JsonObject -> actionEl
            is JsonPrimitive -> actionEl.contentOrNull?.trim()?.takeIf { it.startsWith("{") }?.let(::parseObjectOrNull)
            else -> null
        }

        if (actionEl is JsonPrimitive && targetObj == null) {
            val actStr = actionEl.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
            if (actStr != null && !hasDialogSpecFields(root)) {
                return TvBoxActionResult(toast = topToast ?: actStr)
            }
        }

        val obj = targetObj ?: root
        val actionId = obj.str("actionId")

        // 专项动作（__keep__ / __copy__ / __refresh_list__ / __detail__ / __self_search__）
        when (actionId) {
            "__keep__" -> {
                val msg = cleanDisplayText(obj.str("msg") ?: obj.str("message") ?: obj.str("htmlMsg"))
                val reset = obj.boolVal("reset", default = false)
                return TvBoxActionResult(toast = topToast, special = TvBoxActionSpecial.Keep(msg, reset))
            }
            "__copy__" -> {
                val content = obj.rawStr("content")?.takeIf { it.isNotEmpty() } ?: ""
                return TvBoxActionResult(toast = topToast ?: "已复制", special = TvBoxActionSpecial.Copy(content))
            }
            "__refresh_list__" -> {
                return TvBoxActionResult(toast = topToast, special = TvBoxActionSpecial.RefreshList)
            }
            "__detail__" -> {
                val ids = obj.str("ids") ?: obj.str("id")
                if (ids != null) {
                    return TvBoxActionResult(
                        toast = topToast,
                        special = TvBoxActionSpecial.Detail(obj.str("skey"), ids),
                    )
                }
            }
            "__self_search__" -> {
                val kw = obj.str("tid") ?: obj.str("name")
                    ?: obj.str("folder")?.substringAfter('$')?.substringBefore('$')?.takeIf { it.isNotBlank() }
                if (kw != null) {
                    return TvBoxActionResult(
                        toast = topToast,
                        special = TvBoxActionSpecial.SelfSearch(obj.str("skey"), kw),
                    )
                }
            }
        }

        if (targetObj != null || hasDialogSpecFields(obj)) {
            val spec = parseDialogSpec(obj, proxyBase = proxyBase, fallbackTitle = fallbackTitle)
            return TvBoxActionResult(toast = topToast, dialog = spec)
        }

        val msg = cleanDisplayText(obj.str("msg") ?: obj.str("message") ?: obj.str("desc"))
        val toast = topToast ?: msg
        if (toast != null) return TvBoxActionResult(toast = toast)
        return null
    }

    fun parseDialogSpec(
        obj: JsonObject,
        proxyBase: String? = null,
        fallbackTitle: String? = null,
    ): TvBoxActionDialogSpec {
        val actionId = obj.str("actionId")
        val rawType = obj.str("type")?.lowercase()
        val qrcode = obj.str("qrcode") ?: obj.str("qr") ?: obj.str("qrCode")
        val rawImg = obj.str("imageUrl") ?: obj.str("image")
        val imageUrl = rewriteProxy(rawImg, proxyBase)
        val isQrImage = obj.boolVal("isQrcode", default = false)
        val url = obj.str("url")
        val title = cleanDisplayText(obj.str("title")) ?: cleanDisplayText(fallbackTitle)

        val rawHtml = obj.str("htmlMsg")
        val rawMsg = obj.str("msg") ?: obj.str("message") ?: obj.str("desc") ?: obj.str("text")
        val msg = cleanDisplayText(rawMsg ?: rawHtml?.let(::stripSimpleHtml))

        val inputsArr = (obj["input"] as? JsonArray) ?: (obj["inputs"] as? JsonArray)
        val optionsArr = (obj["option"] as? JsonArray) ?: (obj["options"] as? JsonArray)
        val helpObj = obj["data"] as? JsonObject

        val type = when (rawType) {
            "input" -> TvBoxActionDialogType.Input
            "edit", "textarea" -> TvBoxActionDialogType.Edit
            "multiinput", "multiinputx" -> TvBoxActionDialogType.MultiInput
            "menu" -> TvBoxActionDialogType.Menu
            "select" -> TvBoxActionDialogType.Select
            "msgbox" -> TvBoxActionDialogType.MsgBox
            "webview", "browser", "url" -> TvBoxActionDialogType.WebView
            "help" -> TvBoxActionDialogType.Help
            else -> when {
                helpObj != null -> TvBoxActionDialogType.Help
                inputsArr != null && inputsArr.isNotEmpty() -> TvBoxActionDialogType.MultiInput
                optionsArr != null && optionsArr.isNotEmpty() -> TvBoxActionDialogType.Menu
                url != null -> TvBoxActionDialogType.WebView
                qrcode != null || obj.str("tip") != null || obj.str("hint") != null -> TvBoxActionDialogType.Input
                else -> TvBoxActionDialogType.MsgBox
            }
        }

        val singleInputId = obj.str("id") ?: obj.str("name") ?: "value"
        val singleTip = cleanDisplayText(obj.str("tip") ?: obj.str("hint"))
        val singleValue = obj.rawStr("value").orEmpty()
        val singleSelectData = parseSelectData(obj.str("selectData"))

        val parsedInputs = when (type) {
            TvBoxActionDialogType.MultiInput -> {
                if (inputsArr != null && inputsArr.isNotEmpty()) {
                    parseInputFields(inputsArr)
                } else if (optionsArr != null && optionsArr.isNotEmpty()) {
                    parseInputFields(optionsArr)
                } else emptyList()
            }
            TvBoxActionDialogType.Input, TvBoxActionDialogType.Edit -> {
                // 如果只给了 qrcode / imageUrl 且没有 tip 和 value，视为纯扫码 / 看图框，不画多余输入框
                val hasQrOrImg = qrcode != null || imageUrl != null
                val wantsInput = singleTip != null || singleValue.isNotEmpty() || singleSelectData.isNotEmpty() || !hasQrOrImg
                if (wantsInput) {
                    listOf(
                        TvBoxActionInputField(
                            id = singleInputId,
                            name = title.orEmpty(),
                            tip = singleTip,
                            value = singleValue,
                            isPassword = obj.intVal("inputType") == 129 || obj.str("inputType") == "password",
                            multiLine = type == TvBoxActionDialogType.Edit,
                            options = singleSelectData,
                        ),
                    )
                } else emptyList()
            }
            else -> emptyList()
        }

        val parsedOptions = if (type == TvBoxActionDialogType.Menu || type == TvBoxActionDialogType.Select) {
            parseOptions(optionsArr)
        } else emptyList()

        val helpItems = if (type == TvBoxActionDialogType.Help && helpObj != null) {
            helpObj.entries.mapNotNull { (k, v) ->
                val text = (v as? JsonPrimitive)?.contentOrNull?.let(::stripSimpleHtml)?.let(::cleanDisplayText)
                    ?: return@mapNotNull null
                k.trim() to text
            }
        } else emptyList()

        val initAction = obj.str("initAction")
        val initValue = obj.rawStr("initValue")?.takeIf { it.isNotEmpty() }
        val cancelAction = obj.str("cancelAction")
        val cancelValue = obj.rawStr("cancelValue")?.takeIf { it.isNotEmpty() }

        val rawButtonEl = obj["button"]
        val buttonInt = when (rawButtonEl) {
            is JsonPrimitive -> when {
                rawButtonEl.booleanOrNull == false -> 0
                rawButtonEl.booleanOrNull == true -> 2
                else -> rawButtonEl.intOrNull ?: rawButtonEl.contentOrNull?.trim()?.toIntOrNull()
            }
            else -> null
        }

        val hasInputs = parsedInputs.isNotEmpty()
        val hasMultiSelect = type == TvBoxActionDialogType.Select
        val buttons = when (buttonInt) {
            0 -> if (hasInputs || hasMultiSelect) TvBoxActionButtons.ConfirmCancel else TvBoxActionButtons.ConfirmOnly
            1 -> if (initAction != null && !hasInputs && !hasMultiSelect) TvBoxActionButtons.CancelOnly
                 else if (hasInputs || hasMultiSelect) TvBoxActionButtons.ConfirmCancel
                 else TvBoxActionButtons.ConfirmOnly
            2 -> if (type == TvBoxActionDialogType.Menu) TvBoxActionButtons.CancelOnly else TvBoxActionButtons.ConfirmCancel
            3, 4 -> if (hasInputs) TvBoxActionButtons.ConfirmCancelReset else TvBoxActionButtons.ConfirmCancel
            else -> when (type) {
                TvBoxActionDialogType.Menu -> TvBoxActionButtons.CancelOnly
                TvBoxActionDialogType.MsgBox, TvBoxActionDialogType.Help, TvBoxActionDialogType.WebView ->
                    if (cancelAction != null) TvBoxActionButtons.ConfirmCancel else TvBoxActionButtons.ConfirmOnly
                else -> if (initAction != null && qrcode != null && !hasInputs) TvBoxActionButtons.CancelOnly
                        else TvBoxActionButtons.ConfirmCancel
            }
        }

        val qrcodeSize = obj.intVal("qrcodeSize")
        val timeoutSec = obj.intVal("timeout")?.takeIf { it > 0 }
        val httpTimeoutSec = obj.intVal("httpTimeout")?.takeIf { it > 0 }
        val selectedIndex = obj.intVal("selectedIndex")?.takeIf { it in parsedOptions.indices }

        return TvBoxActionDialogSpec(
            actionId = actionId,
            type = type,
            title = title,
            msg = msg,
            qrcode = qrcode,
            qrcodeSize = qrcodeSize,
            imageUrl = imageUrl,
            isQrcodeImage = isQrImage,
            url = url,
            helpItems = helpItems,
            inputs = parsedInputs,
            options = parsedOptions,
            selectedIndex = selectedIndex,
            buttons = buttons,
            timeoutSec = timeoutSec,
            httpTimeoutSec = httpTimeoutSec,
            keep = obj.boolVal("keep", default = false),
            initAction = initAction,
            initValue = initValue,
            cancelAction = cancelAction,
            cancelValue = cancelValue,
            singleInputId = singleInputId,
            rawJson = obj,
        )
    }

    fun parseSelectData(raw: String?): List<TvBoxActionOption> {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return emptyList()
        // 特殊选择器 [folder]/[file]/[calendar]/[image] 暂不作为选项展开
        if (text.equals("[folder]", true) || text.equals("[file]", true) ||
            text.equals("[calendar]", true) || text.equals("[image]", true)
        ) {
            return emptyList()
        }
        // 形如 "[请选择字母]a,b,c" → 去掉前导 "[...]" 提示
        val body = if (text.startsWith("[")) {
            val end = text.indexOf(']')
            if (end > 0 && end + 1 < text.length) text.substring(end + 1) else return emptyList()
        } else text

        return body.split(',').mapNotNull { token ->
            val t = token.trim()
            if (t.isEmpty()) return@mapNotNull null
            val sep = t.indexOf(":=")
            if (sep >= 0) {
                val name = t.substring(0, sep).trim().ifEmpty { t.substring(sep + 2).trim() }
                val value = t.substring(sep + 2).trim()
                TvBoxActionOption(name = name, action = value, value = value)
            } else {
                TvBoxActionOption(name = t, action = t, value = t)
            }
        }
    }

    /** 拼装用户点「确定」/「重置」时交回给爬虫 `action(...)` 的参数串。 */
    fun buildSubmitPayload(
        spec: TvBoxActionDialogSpec,
        values: Map<String, String>,
        selectedOptions: List<TvBoxActionOption> = emptyList(),
        reset: Boolean = false,
    ): String {
        val actionId = spec.actionId?.takeIf { it.isNotBlank() }
        if (spec.type == TvBoxActionDialogType.Select) {
            val joined = selectedOptions.joinToString(",") { it.value.ifEmpty { it.action } }
            return buildJsonObject {
                actionId?.let { put("actionId", it) }
                if (reset) put("reset", true)
                put("value", joined)
                put("selected", buildJsonArray {
                    for (opt in selectedOptions) {
                        add(buildJsonObject {
                            put("name", opt.name)
                            put("action", opt.action)
                            put("value", opt.value)
                        })
                    }
                })
            }.toString()
        }

        if (actionId == null && spec.rawJson != null && spec.inputs.size == 1) {
            val only = spec.inputs.first()
            val v = values[only.id] ?: only.value
            return buildJsonObject {
                for ((k, el) in spec.rawJson) {
                    if (k != only.id && k != "value") put(k, el)
                }
                put(only.id, v)
                if (only.id != "value") put("value", v)
            }.toString()
        }

        return buildJsonObject {
            actionId?.let { put("actionId", it) }
            if (reset) put("reset", true)
            if (spec.inputs.size == 1) {
                val only = spec.inputs.first()
                val v = values[only.id] ?: only.value
                put(only.id, v)
                if (only.id != "value") put("value", v)
            } else if (spec.inputs.isNotEmpty()) {
                for (f in spec.inputs) {
                    put(f.id, values[f.id] ?: f.value)
                }
            } else {
                val v = values[spec.singleInputId] ?: ""
                if (v.isNotEmpty()) {
                    put(spec.singleInputId, v)
                    if (spec.singleInputId != "value") put("value", v)
                }
            }
        }.toString()
    }

    /** 拼装用户在 `menu` 中点选一项时交回给爬虫的参数串。 */
    fun buildOptionPayload(spec: TvBoxActionDialogSpec, option: TvBoxActionOption): String {
        val optAction = option.action.trim()
        if (optAction.isNotEmpty() && (optAction.startsWith("{") || spec.actionId.isNullOrBlank())) {
            return optAction
        }
        if (!spec.actionId.isNullOrBlank()) {
            return buildJsonObject {
                put("actionId", spec.actionId)
                put("value", option.value.ifEmpty { optAction })
                if (optAction.isNotEmpty()) put("action", optAction)
            }.toString()
        }
        return optAction.ifEmpty { option.name }
    }

    fun buildInitPayload(spec: TvBoxActionDialogSpec): String? {
        val act = spec.initAction?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (act.startsWith("{")) return act
        val v = spec.initValue?.trim()?.takeIf { it.isNotEmpty() } ?: return act
        return buildJsonObject {
            put("actionId", act)
            put("value", v)
        }.toString()
    }

    fun buildCancelPayload(spec: TvBoxActionDialogSpec): String? {
        val act = spec.cancelAction?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (act.startsWith("{")) return act
        val v = spec.cancelValue?.trim()?.takeIf { it.isNotEmpty() } ?: return act
        return buildJsonObject {
            put("actionId", act)
            put("value", v)
        }.toString()
    }

    /** 去掉首尾空白，保留原始内容（含站点自带的 emoji / 符号，不增删标点）。 */
    fun cleanDisplayText(raw: String?): String? = raw?.trim()?.takeIf { it.isNotEmpty() }

    private fun hasDialogSpecFields(obj: JsonObject): Boolean {
        val t = obj.str("type")?.lowercase()
        if (t != null && t in DIALOG_TYPES) return true
        if (obj.str("qrcode") != null || obj.str("qr") != null || obj.str("qrCode") != null) return true
        if (obj.str("imageUrl") != null || obj.str("image") != null) return true
        if (obj["input"] is JsonArray || obj["inputs"] is JsonArray) return true
        if (obj["option"] is JsonArray || obj["options"] is JsonArray) return true
        if (obj["data"] is JsonObject) return true
        if (obj.str("htmlMsg") != null) return true
        if (obj.str("title") != null && (obj.str("msg") != null || obj.str("message") != null || obj.str("desc") != null || obj.str("text") != null || obj.str("tip") != null)) return true
        return false
    }

    private fun parseInputFields(arr: JsonArray): List<TvBoxActionInputField> =
        arr.mapIndexedNotNull { idx, el ->
            val o = el as? JsonObject ?: return@mapIndexedNotNull null
            val id = o.str("id") ?: o.str("name") ?: "value_$idx"
            val name = cleanDisplayText(o.str("name") ?: o.str("label")) ?: id
            val tip = cleanDisplayText(o.str("tip") ?: o.str("hint") ?: o.str("helperText"))
            val value = o.rawStr("value").orEmpty()
            val inputTypeInt = o.intVal("inputType")
            val inputTypeStr = o.str("type")?.lowercase()
            val isPassword = inputTypeInt == 129 || inputTypeInt == 1 || inputTypeStr == "password"
            val multiLine = (o.intVal("multiLine") ?: 1) > 1 || inputTypeStr == "textarea"
            val opts = parseSelectData(o.str("selectData")).ifEmpty {
                parseOptions(o["options"] as? JsonArray)
            }
            TvBoxActionInputField(
                id = id,
                name = name,
                tip = tip,
                value = value,
                isPassword = isPassword,
                multiLine = multiLine,
                options = opts,
                multiSelect = o.boolVal("multiSelect", default = false) || inputTypeStr == "multiselect",
                onlyQuickSelect = o.boolVal("onlyQuickSelect", default = false),
            )
        }

    private fun parseOptions(arr: JsonArray?): List<TvBoxActionOption> {
        if (arr == null) return emptyList()
        return arr.mapIndexedNotNull { idx, el ->
            when (el) {
                is JsonObject -> {
                    val name = cleanDisplayText(el.str("name") ?: el.str("label"))
                        ?: el.str("action")
                        ?: el.str("value")
                        ?: "选项 ${idx + 1}"
                    val action = el.rawStr("action")?.trim().orEmpty()
                    val value = el.rawStr("value")?.trim()?.takeIf { it.isNotEmpty() } ?: action
                    val selected = el.boolVal("selected", default = false)
                    TvBoxActionOption(name = name, action = action, value = value, selected = selected)
                }
                is JsonPrimitive -> {
                    val s = el.contentOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapIndexedNotNull null
                    val dollar = s.indexOf('$')
                    if (dollar >= 0) {
                        val name = s.substring(0, dollar).trim().ifEmpty { s.substring(dollar + 1).trim() }
                        val act = s.substring(dollar + 1).trim()
                        TvBoxActionOption(name = name, action = act, value = act)
                    } else {
                        TvBoxActionOption(name = s, action = s, value = s)
                    }
                }
                else -> null
            }
        }
    }

    private fun parseObjectOrNull(text: String): JsonObject? {
        val cleaned = stripJsonCommentsAndTrailingCommas(text).trim().removePrefix("\uFEFF").trim()
        if (!cleaned.startsWith("{")) return null
        return runCatching { tvBoxJson.parseToJsonElement(cleaned) as? JsonObject }.getOrNull()
    }

    private fun stripSimpleHtml(html: String): String =
        html
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|div|h[1-6]|li|blockquote)>"), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
}
