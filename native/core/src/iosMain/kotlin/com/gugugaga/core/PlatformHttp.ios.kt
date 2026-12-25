package com.gugugaga.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin









actual fun platformHttpClient(): HttpClient = HttpClient(Darwin) {
    engine {
        configureSession {
            timeoutIntervalForRequest = EMBY_IDLE_TIMEOUT_S
        }
    }
}





actual fun platformTmdbHttpClient(): HttpClient = HttpClient(Darwin) {
    engine {
        configureSession {
            timeoutIntervalForRequest = TmdbHosts.REQUEST_TIMEOUT_MS / 1000.0
            timeoutIntervalForResource = TmdbHosts.REQUEST_TIMEOUT_MS / 1000.0
        }
    }
}

private const val EMBY_IDLE_TIMEOUT_S = 60.0
