package com.gugugaga.app.player

import com.gugugaga.core.KtorTransport
import com.gugugaga.core.OnlineMarkerFetcher
import com.gugugaga.core.OnlineMarkerQuery
import com.gugugaga.core.OnlineSegments
import com.gugugaga.core.platformTmdbHttpClient





object OnlineMarkersSource {
    private val fetcher = OnlineMarkerFetcher(lazy { KtorTransport(platformTmdbHttpClient()) })

    suspend fun fetch(q: OnlineMarkerQuery, runtimeMs: Long): OnlineSegments = fetcher.fetch(q, runtimeMs)
}
