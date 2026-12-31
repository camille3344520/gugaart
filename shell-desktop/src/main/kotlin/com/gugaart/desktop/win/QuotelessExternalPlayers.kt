package com.gugaart.desktop.win

import com.gugugaga.app.player.ExternalPlayers





class QuotelessExternalPlayers(private val real: ExternalPlayers) : ExternalPlayers by real {
    override suspend fun open(playerId: String, url: String, title: String?, startMs: Long?, headers: Map<String, String>?) =
        real.open(playerId, url.replace("\"", "%22"), title?.let(::quoteless), startMs, headers)
}


internal fun quoteless(title: String): String = title.replace('"', '\'').filterNot { it.isISOControl() }
