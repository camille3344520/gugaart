package com.gugaart.desktop.mac

import com.gugaart.desktop.mac.accept.Objc














internal enum class AppMenuLocale { Simplified, Traditional }


internal fun appMenuLocale(preferredLanguage: String?): AppMenuLocale? {
    val lang = preferredLanguage?.trim()?.lowercase() ?: return null
    if (!lang.startsWith("zh")) return null
    val traditional = "hant" in lang || lang.endsWith("-tw") || lang.endsWith("-hk") || lang.endsWith("-mo")
    return if (traditional) AppMenuLocale.Traditional else AppMenuLocale.Simplified
}





internal fun localizedAppMenuTitle(title: String, loc: AppMenuLocale): String? {
    val t = title.trim()
    val s = loc == AppMenuLocale.Simplified
    return when {
        t.startsWith("About ") -> (if (s) "关于 " else "關於 ") + t.removePrefix("About ")
        t == "About" -> if (s) "关于" else "關於"
        t.startsWith("Preferences") -> if (s) "设置…" else "設定…"
        t.startsWith("Settings") -> if (s) "设置…" else "設定…"
        t == "Services" -> if (s) "服务" else "服務"

        t == "Hide Others" -> if (s) "隐藏其他" else "隱藏其他"
        t.startsWith("Hide ") -> (if (s) "隐藏 " else "隱藏 ") + t.removePrefix("Hide ")
        t == "Hide" -> if (s) "隐藏" else "隱藏"
        t == "Show All" -> if (s) "全部显示" else "全部顯示"
        t.startsWith("Quit ") -> (if (s) "退出 " else "結束 ") + t.removePrefix("Quit ")
        t == "Quit" -> if (s) "退出" else "結束"
        else -> null
    }
}






internal fun localizeSystemAppMenu() {
    runCatching {
        Objc.onMain {
            val lang = Objc.string(Objc.array(Objc.msg(Objc.cls("NSLocale"), "preferredLanguages")).firstOrNull())
            val loc = appMenuLocale(lang) ?: return@onMain
            val app = Objc.msg(Objc.cls("NSApplication"), "sharedApplication") ?: return@onMain
            val main = Objc.msg(app, "mainMenu") ?: return@onMain
            val appItem = Objc.array(Objc.msg(main, "itemArray")).firstOrNull() ?: return@onMain
            val sub = Objc.msg(appItem, "submenu") ?: return@onMain
            for (item in Objc.array(Objc.msg(sub, "itemArray"))) {
                val title = Objc.string(Objc.msg(item, "title")) ?: continue
                val zh = localizedAppMenuTitle(title, loc) ?: continue

                val ns = Objc.msg(Objc.cls("NSString"), "stringWithUTF8String:", zh.toByteArray(Charsets.UTF_8) + 0.toByte()) ?: continue
                Objc.send(item, "setTitle:", ns)
            }
        }
    }
}