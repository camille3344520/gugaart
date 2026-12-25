package com.gugugaga.app.platform

import com.gugugaga.app.settings.ThemePref
import com.gugugaga.app.ui.effectiveTheme
import com.gugugaga.ds.theme.ThemeName













fun darkSystemBarIcons(immersivePage: Boolean, pref: ThemePref, systemDark: Boolean): Boolean =
    effectiveTheme(pref, systemDark, immersivePage) == ThemeName.Light
