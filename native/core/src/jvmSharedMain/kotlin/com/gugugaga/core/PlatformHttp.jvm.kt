package com.gugugaga.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.util.concurrent.TimeUnit









actual fun platformHttpClient(): HttpClient = HttpClient(OkHttp) {
    engine {
        config {
            proxySelector(SystemProxySelector.install())
            connectTimeout(15, TimeUnit.SECONDS)
            readTimeout(0, TimeUnit.MILLISECONDS)
            writeTimeout(0, TimeUnit.MILLISECONDS)
            callTimeout(0, TimeUnit.MILLISECONDS)
        }
    }
}






actual fun platformTmdbHttpClient(): HttpClient = HttpClient(OkHttp) {
    engine {
        config {
            proxySelector(SystemProxySelector.install())
            connectTimeout(TmdbHosts.CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            readTimeout(TmdbHosts.REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            writeTimeout(TmdbHosts.REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            callTimeout(TmdbHosts.REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        }
    }
}