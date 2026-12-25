package com.gugaart.ui.screens.login

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.gugaart.ui.Today
import com.gugaart.ui.desktop.DesktopMasthead
import com.gugaart.ui.screens.home.HomeLoading
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvMasthead
import com.gugaart.ui.tv.TvSpec
import com.gugugaga.app.session.SessionStatus
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.delay


const val SESSION_WAIT_MS = 5_000L






@Composable
fun rememberSessionPending(): Boolean {
    val session = LocalGraph.current.session
    val status by session.status.collectAsState()

    val pending = status == SessionStatus.Restoring || (status == SessionStatus.SignedIn && session.session.value != null)
    var waited by remember(session) { mutableStateOf(false) }
    LaunchedEffect(session, pending) {
        if (pending) {
            delay(SESSION_WAIT_MS)
            waited = true
        }
    }
    return pending && !waited
}





@Composable
fun ColdStartPage(today: Today) {
    Box(Modifier.fillMaxSize().background(Guga.colors.paper).testTag("cold-start")) {
        when (Guga.uiMode) {
            UiMode.Phone -> HomeLoading(today.volume, today.date, quiet = true)

            UiMode.Desktop -> DesktopMasthead(today)
            UiMode.Tv -> TvMasthead(today, Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = TvSpec.TOP))
        }
    }
}
