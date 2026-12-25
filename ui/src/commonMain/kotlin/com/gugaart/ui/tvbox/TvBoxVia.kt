package com.gugaart.ui.tvbox

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.gugaart.tvbox.SpiderPan
import com.gugaart.tvbox.TvBoxSite
import com.gugaart.tvbox.TvBoxSiteKind
import com.gugaart.ui.theme.Guga






internal const val VIA_DIRECT = "秒播"
internal const val VIA_JS = "JS 秒播"
internal const val VIA_DRIVE = "网盘"

private val ALI = Regex("""阿里|(?i:aliyun|alipan|aliyundrive)""")

private val PLAIN_MEDIA = Regex("""^https?://[^?#]+\.(m3u8|mp4|flv|mkv)([?#].*)?$""", RegexOption.IGNORE_CASE)
private val DRIVE_WORDS = Regex("""网盘|云盘|转存|原画|臻彩|真彩|分享""")





internal fun tvboxVia(pan: SpiderPan?, flag: String, url: String?, kind: TvBoxSiteKind?, driveSite: Boolean): String = when {
    pan != null -> tvboxPanShort(pan)
    ALI.containsMatchIn(flag) || url != null && ALI.containsMatchIn(url) -> "阿里"
    (driveSite || DRIVE_WORDS.containsMatchIn(flag)) && (url == null || !PLAIN_MEDIA.matches(url)) -> VIA_DRIVE
    kind == TvBoxSiteKind.SpiderJs -> VIA_JS
    else -> VIA_DIRECT
}





internal fun tvboxSiteVia(site: TvBoxSite, group: String?, named: Boolean = false): String? = when {
    group?.uppercase() == "4K" && site.kind != TvBoxSiteKind.MyDrive -> if (named) VIA_DRIVE else "$VIA_DRIVE 4K"
    named -> null
    group != null && group.uppercase() in SITE_GROUPS -> group
    tvboxSearchRole(site) == TvBoxSearchRole.Netdisk || site.kind == TvBoxSiteKind.MyDrive -> VIA_DRIVE.takeUnless { "盘" in site.name }
    site.kind == TvBoxSiteKind.SpiderJs -> "JS"
    else -> null
}

private val SITE_GROUPS = setOf("秒播", "4K", "1080P", "网盘", "盘搜", "磁力", "采集")


internal fun tvboxNameBesideVia(name: String, vias: List<String>): String {
    val via = vias.singleOrNull()?.takeIf { it != VIA_DIRECT && it != VIA_JS && it != VIA_DRIVE } ?: return name
    val rest = name.replace(via + "网盘", "").replace(via + "云盘", "").replace(via, "").trim().trimStart('·', '-', '_', '｜', '|', ' ')
    return if (rest != "分享" && rest.any { it.isLetter() }) rest else name
}


@Composable
internal fun ViaTags(vias: List<String>, ink: Color, direct: Color, size: TextUnit, height: Dp, modifier: Modifier = Modifier, max: Int = 3) {
    if (vias.isEmpty()) return
    Row(modifier.testTag("line-via"), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (v in vias.take(max)) {
            val c = if (v == VIA_DIRECT || v == VIA_JS) direct else ink
            Box(Modifier.height(height).border(1.dp, c.copy(alpha = c.alpha * 0.7f)).padding(horizontal = height * 0.25f), contentAlignment = Alignment.Center) {
                BasicText(v, style = Guga.song(size, FontWeight.Bold, c), maxLines = 1, softWrap = false)
            }
        }
    }
}
