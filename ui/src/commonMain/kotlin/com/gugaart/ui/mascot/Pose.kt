package com.gugaart.ui.mascot

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.gugaart.ui.res.Res
import com.gugaart.ui.res.pose_g01
import com.gugaart.ui.res.pose_g01b
import com.gugaart.ui.res.pose_g04
import com.gugaart.ui.res.pose_g07
import com.gugaart.ui.res.pose_g08
import com.gugaart.ui.res.pose_g09
import com.gugaart.ui.res.pose_g10
import com.gugaart.ui.res.pose_g11
import com.gugaart.ui.res.pose_g13
import com.gugaart.ui.res.pose_g15
import com.gugaart.ui.res.pose_g15b
import com.gugaart.ui.res.pose_g17
import com.gugaart.ui.res.pose_g19
import com.gugaart.ui.res.pose_g21
import org.jetbrains.compose.resources.DrawableResource









object Poses {

    private val table: Map<String, DrawableResource> = mapOf(
        "G01" to Res.drawable.pose_g01,
        "G01B" to Res.drawable.pose_g01b,
        "G03" to Res.drawable.pose_g01,
        "G04" to Res.drawable.pose_g04,
        "G07" to Res.drawable.pose_g07,
        "G08" to Res.drawable.pose_g08,
        "G09" to Res.drawable.pose_g09,
        "G10" to Res.drawable.pose_g10,
        "G11" to Res.drawable.pose_g11,
        "G13" to Res.drawable.pose_g13,
        "G15" to Res.drawable.pose_g15,
        "G15B" to Res.drawable.pose_g15b,
        "G17" to Res.drawable.pose_g17,
        "G19" to Res.drawable.pose_g19,
        "G21" to Res.drawable.pose_g21,
    )

    fun of(code: String): DrawableResource? = table[code.uppercase()]

    val generated: Set<String> get() = table.keys





    fun spoken(pose: String): String = when (pose) {
        "摇印刷机" -> "正在刷新"
        "摆稿纸" -> "正在加载"
        "看印花稿纸" -> "播放失败"
        "捧白纸" -> "暂无内容"
        "举笔" -> "搜索"
        "号外" -> "新版本"
        "拔掉的电源插头" -> "网络断开"
        "鼓掌" -> "播放完毕"
        "递钥匙" -> "登录"
        "拿钥匙歪头" -> "密码错误"
        "摊手", "打盹" -> ""
        else -> pose
    }


    fun description(pose: String): String = listOf("吉祥物", spoken(pose)).filter { it.isNotEmpty() }.joinToString(" · ")


    fun codeOf(pose: String): String? = when (pose) {
        "摇印刷机" -> "G04"
        "摆稿纸" -> "G07"
        "摊手" -> "G08"
        "举笔" -> "G09"
        "捧白纸" -> "G10"
        "打盹" -> "G11"
        "鼓掌" -> "G13"
        "递钥匙" -> "G15"
        "拿钥匙歪头" -> "G15B"
        "号外" -> "G17"
        "拔掉的电源插头" -> "G19"
        "看印花稿纸" -> "G21"
        else -> null
    }
}




@Composable
fun MascotPose(code: String, size: Dp, modifier: Modifier = Modifier, label: String = "") {
    if (!LocalGugaPrefs.current.showMascot) return
    val res = Poses.of(code)
    if (res == null) {
        PosePlaceholder(label.ifEmpty { code }, modifier, size)
        return
    }
    Image(
        smallPicture(res, size),
        contentDescription = null,
        modifier = modifier.size(size).testTag("mascot-pose-$code").semantics { if (label.isNotEmpty()) contentDescription = Poses.description(label) },
        contentScale = ContentScale.Fit,
    )
}


@Composable
fun MascotPoseNamed(pose: String, size: Dp, modifier: Modifier = Modifier) {
    val code = Poses.codeOf(pose)
    if (code != null) MascotPose(code, size, modifier, pose) else PosePlaceholder(pose, modifier, size)
}
