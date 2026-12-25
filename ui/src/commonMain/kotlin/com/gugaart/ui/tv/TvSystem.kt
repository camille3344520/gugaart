package com.gugaart.ui.tv

import androidx.compose.runtime.Composable
import com.gugaart.ui.Today


@Composable
fun TvMeScreen(today: Today, tab: String?) {
    com.gugaart.ui.tv.system.TvMe(today, tab)
}


@Composable
fun TvSettingsScreen(section: String?, today: Today) {
    com.gugaart.ui.tv.system.TvSettings(section, today)
}


@Composable
fun TvLoginScreen(today: Today) {
    com.gugaart.ui.tv.system.TvLogin(today)
}


@Composable
fun TvUpdateExtra() {
    com.gugaart.ui.tv.system.TvUpdateSlip()
}
