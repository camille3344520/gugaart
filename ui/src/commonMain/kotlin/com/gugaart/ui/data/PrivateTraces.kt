package com.gugaart.ui.data

import com.gugaart.ui.download.Downloads
import com.gugaart.ui.launch.ContinueNote
import com.gugaart.ui.screens.home.CoverDeck
import com.gugaart.ui.screens.home.HomeStore
import com.gugaart.ui.screens.me.RankBoard
import com.gugaart.ui.screens.search.OtherSearchMemo
import com.gugaart.ui.search.SearchIndexStore
import com.gugaart.ui.trakt.TraktService
import com.gugaart.ui.tv.TvTitlePeekCache
import com.gugaart.ui.tv.TvWatchNext





internal object PrivateTraces {
    fun drop() {
        LoadCache.clear()
        CoverDeck.forget()
        HomeStore.forget()
        RankBoard.forgetFacts()
        OtherSearchMemo.clear()
        TvTitlePeekCache.forget()
        SearchIndexStore.forget()
        TraktService.forgetTitles()
        ContinueNote.forget()
        TvWatchNext.forget()
        Downloads.privacyChanged()
    }
}
