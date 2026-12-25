package com.gugaart.desktop.mac





fun dockMenuEntries(resumeTitles: List<String>): List<String> =
    resumeTitles.take(3).map { "继续观看 · $it" } + listOf("搜索…", "付印新刊")


data class DockEntry(val label: String, val enabled: Boolean = true)





fun dockMenuItems(resumeTitles: List<String>, reprintReady: Boolean): List<DockEntry> =
    resumeTitles.take(3).map { DockEntry("继续观看 · $it") } +
        listOf(DockEntry("搜索…"), DockEntry("付印新刊", enabled = reprintReady))


fun resumeTitlesOf(items: List<com.gugugaga.core.BaseItemDto>): List<String> =
    items.map { it.name.ifBlank { it.seriesName.orEmpty() } }


fun notificationCommand(title: String, body: String): List<String> =
    listOf("osascript", "-e", "display notification \"$body\" with title \"$title\"")