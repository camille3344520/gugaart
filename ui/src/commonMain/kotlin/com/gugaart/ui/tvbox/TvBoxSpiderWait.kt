package com.gugaart.ui.tvbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.gugaart.tvbox.TvBoxSpiders
import com.gugaart.ui.player.PlaySession
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot
import kotlinx.coroutines.flow.Flow

const val SPIDER_WAIT_TITLE = "等待扫码登录"
const val SPIDER_WAIT_SUBTITLE = "在电视上扫码登录后会自动重试"








@Stable
class TvBoxSpiderWaitState {
    var sawDialog by mutableStateOf(false)
        private set
    var autoRetried by mutableStateOf(false)
        private set

    fun update(isTvBox: Boolean, phase: PlayPhase, dialogOpen: Boolean): Boolean {
        if (!isTvBox) {
            sawDialog = false
            autoRetried = false
            return false
        }
        if (phase == PlayPhase.Ready) {
            sawDialog = false
            autoRetried = false
            return false
        }
        if (dialogOpen && phase == PlayPhase.Error) {
            sawDialog = true
            return false
        }
        if (sawDialog && !dialogOpen && phase == PlayPhase.Error && !autoRetried) {
            sawDialog = false
            autoRetried = true
            return true
        }
        return false
    }

    fun isWaiting(isTvBox: Boolean, phase: PlayPhase, dialogOpen: Boolean): Boolean =
        isTvBox && phase == PlayPhase.Error && dialogOpen

    fun resetForManualRetry() {
        sawDialog = false
        autoRetried = false
    }
}

class TvBoxSpiderWaitHandle(
    val waiting: Boolean,
    private val state: TvBoxSpiderWaitState,
) {
    fun onManualRetry() = state.resetForManualRetry()
}

@Composable
fun rememberTvBoxSpiderWait(
    play: PlaySession,
    snap: PlayerSnapshot,
    dialogFlow: Flow<Boolean> = TvBoxSpiders.dialogOpen,
): TvBoxSpiderWaitHandle {
    val isTvBox = TvBoxRef.isTvBox(snap.itemId)
    val dialogOpen by dialogFlow.collectAsState(initial = TvBoxSpiders.isDialogOpen)
    val state = remember(play) { TvBoxSpiderWaitState() }
    LaunchedEffect(isTvBox, snap.phase, dialogOpen) {
        if (state.update(isTvBox, snap.phase, dialogOpen)) {
            play.retry()
        }
    }
    val waiting = state.isWaiting(isTvBox, snap.phase, dialogOpen)
    return remember(waiting, state) { TvBoxSpiderWaitHandle(waiting, state) }
}
