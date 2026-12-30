package com.gugaart.ui.player

import com.gugaart.ui.data.Art
import com.gugaart.ui.data.artOf
import com.gugaart.ui.tvbox.TvBoxDetails
import com.gugaart.ui.tvbox.TvBoxHistory
import com.gugaart.ui.tvbox.TvBoxHub
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugaart.ui.tvbox.tvboxPicUrl
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient






data class MediaCardText(val title: String, val subtitle: String?, val picture: Boolean, val open: Boolean)


fun mediaCardText(title: String, subtitle: String?, locked: Boolean): MediaCardText =
    if (locked) MediaCardText("正在播放", null, picture = false, open = false) else MediaCardText(title, subtitle, picture = true, open = true)




fun mediaCardLine(item: BaseItemDto?, plain: String?): String? {
    val series = item?.seriesName?.takeIf { it.isNotBlank() } ?: return plain
    val season = item.parentIndexNumber?.let { if (it == 0) "特别篇" else "第 $it 季" }
    val episode = episodeLines(item.indexNumber, item.name.takeIf { it != series }).line
    return listOfNotNull(season, episode.takeIf { it.isNotEmpty() }).joinToString(" · ").ifEmpty { plain }
}


fun mediaCardArt(art: Art): List<String> = listOfNotNull(art.poster, art.still, art.thumb, art.backdrop).distinct()


class CardArtOwner {
    private var item: BaseItemDto? = null
    private var server: String? = null


    fun due(server: String?, snap: PlayerSnapshot): Boolean {

        val now = snap.item?.takeIf { it.id == snap.itemId } ?: return false
        if (now.id == item?.id) {

            if (server != this.server && now === item) return false
            if (server == this.server) {
                item = now
                return false
            }
        }
        item = now
        this.server = server
        return true
    }
}





fun mediaCardPictures(play: PlaySession, snap: PlayerSnapshot, home: EmbyClient?): List<String> {
    TvBoxRef.parse(snap.itemId)?.let { ref ->
        val api = TvBoxHub.config(ref.sub)?.sites?.firstOrNull { it.key == ref.site }?.api
        return listOfNotNull(TvBoxDetails.get(ref)?.pic, TvBoxHistory.of(ref.item)?.pic).mapNotNull { tvboxPicUrl(it, api) }.distinct()
    }
    val item = snap.item ?: return emptyList()
    val client = play.remote?.client ?: home ?: return emptyList()
    return mediaCardArt(client.artOf(item))
}
