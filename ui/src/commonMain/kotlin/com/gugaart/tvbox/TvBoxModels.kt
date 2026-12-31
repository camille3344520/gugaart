package com.gugaart.tvbox

data class TvBoxConfig(
    val sourceUrl: String,
    val spider: String?,
    val wallpaper: String?,
    val notice: String?,
    val sites: List<TvBoxSite>,
    val parses: List<TvBoxParse>,
    val lives: List<TvBoxLiveSource>,
    val headers: List<TvBoxHeaderRule>,
    val flags: List<String>,
)

data class TvBoxSite(
    val key: String,
    val name: String,
    val type: Int,
    val api: String,
    val ext: String?,
    val jar: String?,
    val searchable: Boolean,
    val quickSearch: Boolean,
    val filterable: Boolean,
    val playerType: Int?,
    val timeoutSec: Int?,
    val header: Map<String, String>,
    val categories: List<String>?,
) {
    val kind: TvBoxSiteKind
        get() = when (type) {
            0 -> TvBoxSiteKind.CmsXml
            1 -> TvBoxSiteKind.CmsJson
            4 -> TvBoxSiteKind.Remote
            3 -> {
                val path = api.substringBefore('?').substringBefore('#').trim()
                val baseApi = path.removeSuffix("Guard")
                when {
                    PAN_SEARCH_API_PREFIXES.any { baseApi.startsWith(it) } -> TvBoxSiteKind.PanSearch
                    baseApi in MY_DRIVE_APIS -> TvBoxSiteKind.MyDrive
                    api.startsWith("csp_") -> TvBoxSiteKind.SpiderJar
                    path.endsWith(".js", ignoreCase = true) -> TvBoxSiteKind.SpiderJs
                    path.endsWith(".py", ignoreCase = true) -> TvBoxSiteKind.SpiderPy
                    else -> TvBoxSiteKind.Unknown
                }
            }
            else -> TvBoxSiteKind.Unknown
        }
}

private val PAN_SEARCH_API_PREFIXES = setOf(
    "csp_S_zps",
)

private val MY_DRIVE_APIS = setOf(
    "csp_MyDrive",
)

enum class TvBoxSiteKind {
    CmsXml,
    CmsJson,
    Remote,
    PanSearch,
    MyDrive,
    SpiderJar,
    SpiderJs,
    SpiderPy,
    Unknown,
}

fun TvBoxSite.runsOnDesktop(): Boolean =
    kind == TvBoxSiteKind.CmsXml ||
        kind == TvBoxSiteKind.CmsJson ||
        kind == TvBoxSiteKind.Remote ||
        kind == TvBoxSiteKind.PanSearch ||
        kind == TvBoxSiteKind.MyDrive

data class TvBoxParse(
    val name: String,
    val type: Int,
    val url: String,
    val flags: List<String>,
    val header: Map<String, String>,
)

data class TvBoxLiveSource(
    val name: String,
    val type: Int,
    val url: String,
    val epg: String?,
    val ua: String?,

    val channels: List<TvLiveGroup>? = null,

    val direct: Boolean = false,
)

data class TvBoxHeaderRule(
    val host: String,
    val header: Map<String, String>,
)
