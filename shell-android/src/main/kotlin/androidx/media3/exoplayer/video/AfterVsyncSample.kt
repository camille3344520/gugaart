package androidx.media3.exoplayer.video

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import java.lang.reflect.Field


private val SAMPLED: Field by lazy {
    Class.forName(VideoFrameReleaseHelper::class.java.name + "\$VSyncSampler").getDeclaredField("sampledVsyncTimeNs").apply { isAccessible = true }
}





@OptIn(UnstableApi::class)
internal fun VideoFrameReleaseHelper.afterVsyncSample(then: (tickNs: Long) -> Unit) {
    val sampled = SAMPLED
    setVSyncSamplerListener { then(sampled.getLong(it)) }
}
