package com.gugaart.ui.tv







object TvPerfTiming {
    var enabled: Boolean = false


    var postNextFrame: ((onFrameMs: (Long) -> Unit) -> Unit) = {}


    var log: (String) -> Unit = {}

    private var lastKeyMs: Long = 0L
    private var dpadMs: Long = 0L
    private var dpadKey: String = ""

    private var okUpMs: Long = 0L
    private var playerUiReportedId: String? = null

    private var backUpMs: Long = 0L
    private var backFrom: String = ""
    private var backTo: String = ""
    private var backRouteChanged: Boolean = false

    fun onAnyKey(eventTimeMs: Long) {
        if (!enabled) return
        lastKeyMs = eventTimeMs
    }

    fun onDpadDown(eventTimeMs: Long, keyName: String) {
        if (!enabled) return
        dpadMs = eventTimeMs
        dpadKey = keyName
        backUpMs = 0L
    }

    fun onOkUp(eventTimeMs: Long) {
        if (!enabled) return
        okUpMs = eventTimeMs
        playerUiReportedId = null
        backUpMs = 0L
    }

    fun onBackUp(eventTimeMs: Long, fromLabel: String) {
        if (!enabled) return
        okUpMs = 0L
        backUpMs = eventTimeMs
        backFrom = fromLabel
        backTo = ""
        backRouteChanged = false
    }

    fun onFocusGained(focusKey: String) {
        if (!enabled) return
        val dm = dpadMs
        if (dm > 0L) {
            val dk = dpadKey
            dpadMs = 0L
            postNextFrame { frameMs ->
                val delta = (frameMs - dm).coerceAtLeast(0L)
                if (delta < 5_000L) log("[tvperf] dpad key=$dk focus=$focusKey ms=$delta")
            }
        }
        val bm = backUpMs
        if (bm > 0L && backRouteChanged) {
            val from = backFrom
            val to = backTo
            backUpMs = 0L
            backRouteChanged = false
            postNextFrame { frameMs ->
                val delta = (frameMs - bm).coerceAtLeast(0L)
                if (delta < 10_000L) log("[tvperf] back->restore from=$from to=$to focus=$focusKey ms=$delta")
            }
        }
    }

    fun onBackRouteChanged(toLabel: String, immediateFocusKey: String? = null) {
        if (!enabled || backUpMs <= 0L) return
        backTo = toLabel
        backRouteChanged = true
        if (immediateFocusKey != null) {
            val bm = backUpMs
            val from = backFrom
            backUpMs = 0L
            backRouteChanged = false
            postNextFrame { frameMs ->
                val delta = (frameMs - bm).coerceAtLeast(0L)
                if (delta < 10_000L) log("[tvperf] back->restore from=$from to=$toLabel focus=$immediateFocusKey ms=$delta")
            }
        }
    }

    fun onDetailContent(id: String) {
        if (!enabled) return
        val om = okUpMs
        if (om <= 0L) return
        okUpMs = 0L
        postNextFrame { frameMs ->
            val delta = (frameMs - om).coerceAtLeast(0L)
            if (delta < 15_000L) log("[tvperf] ok->detail id=$id ms=$delta")
        }
    }

    fun onPlayerContent(id: String, ready: Boolean) {
        if (!enabled) return
        val om = okUpMs
        if (om <= 0L) return
        if (!ready) {
            if (playerUiReportedId == id) return
            playerUiReportedId = id
            postNextFrame { frameMs ->
                val delta = (frameMs - om).coerceAtLeast(0L)
                if (delta < 15_000L) log("[tvperf] ok->player-ui id=$id ms=$delta")
            }
        } else {
            okUpMs = 0L
            postNextFrame { frameMs ->
                val delta = (frameMs - om).coerceAtLeast(0L)
                if (delta < 15_000L) log("[tvperf] ok->player-ready id=$id ms=$delta")
            }
        }
    }

    private var reactedKeyMs: Long = 0L





    fun onPlayerReaction(kind: String) {
        if (!enabled) return
        val km = lastKeyMs
        if (km <= 0L || km == reactedKeyMs) return
        reactedKeyMs = km
        postNextFrame { frameMs ->
            val delta = (frameMs - km).coerceAtLeast(0L)
            if (delta < 5_000L) log("[tvperf] player-key kind=$kind ms=$delta")
        }
    }

    fun onPanelToggle(opened: Boolean, kind: String) {
        if (!enabled) return
        val km = lastKeyMs
        if (km <= 0L) return
        postNextFrame { frameMs ->
            val delta = (frameMs - km).coerceAtLeast(0L)
            if (delta < 5_000L) log("[tvperf] panel-${if (opened) "open" else "close"} kind=$kind ms=$delta")
        }
    }
}
