package com.gugugaga.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.ToastTone
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.theme.GuguTheme







@Composable
fun PageCrashPage(onRetry: () -> Unit, onBack: () -> Unit) {
    val d = GuguTheme.dimens
    Page(Modifier.testTag("page-crash")) {
        Box(Modifier.fillMaxWidth().padding(vertical = d.space8), contentAlignment = Alignment.Center) {
            EmptyBlock(
                "出错了",
                Modifier.fillMaxWidth(),
                description = "这个页面没能显示出来。可以重试一次，或返回上一页。",
                icon = GuguIcon.TriangleAlert,
                testTag = "page-crash-block",
                action = {
                    GlassButton("重试", onRetry, icon = GuguIcon.RefreshCw, modifier = Modifier.testTag("page-crash-retry"))
                    GlassButton("返回", onBack, variant = ButtonVariant.Secondary, size = ButtonSize.Md, modifier = Modifier.testTag("page-crash-back"))
                },
            )
        }
    }
}










@Stable
class PageGuardState internal constructor(private val report: (Throwable) -> Unit) {
    var failure by mutableStateOf<Throwable?>(null)
        private set

    fun fail(t: Throwable) {
        if (failure == null) {
            report(t)
            failure = t
        }
    }


    fun guard(block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            fail(t)
        }
    }


    suspend fun load(block: suspend () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            fail(t)
        }
    }

    internal fun clear() {
        failure = null
    }
}


val LocalPageGuard = compositionLocalOf { PageGuardState { } }






@Composable
fun PageCrashGuard(pageKey: Any, content: @Composable () -> Unit) {
    val g = LocalGraph.current
    var attempt by remember(pageKey) { mutableIntStateOf(0) }
    val state = remember(pageKey) {
        PageGuardState { t ->

            g.log.error("页面出错（${"$pageKey".take(40)}）：${t::class.simpleName}: ${t.message.orEmpty()}".take(300))
            g.toasts.show("出错了", "这个页面没能显示，可以重试或返回上一页", ToastTone.Danger)
        }
    }
    if (state.failure != null) {
        PageCrashPage(
            onRetry = { state.clear(); attempt++ },
            onBack = { state.clear(); attempt++; g.nav.backOrHome() },
        )
        return
    }
    key(attempt) {
        CompositionLocalProvider(LocalPageGuard provides state) { content() }
    }
}