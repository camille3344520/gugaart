package com.gugaart.ui.tvbox






private val HAS = Regex(
    """(?i)中字|中文字幕|双语|内嵌|内封|简[体中日英繁]|繁[体中日英]|(?<![a-z])CH[ST](?![a-z])|ASSx\d|字幕[组社組]|喵萌|桜都|北宇治|千夏|悠哈|极影|拨雪寻春|""" +
        """Nekomoe|Sakurato|KitaujiSub|Airota|UHA-WINGS|SweetSub|Skymoon|Lilith-Raws|NC-Raws|\[ANi]""",
)
private val NOT = Regex("""(?i)生肉|无字幕|無字幕|无中字|SubsPlease|Erai-raws|Ohys-Raws|Leopard-Raws|Dynamis One|\[(?:ASW|EMBER|Judas|DKB)]|(?<![a-z-])RAWS?(?![a-z])""")


internal fun tvboxChineseSubs(vararg names: String?): Boolean? {
    val s = names.filterNotNull().joinToString(" ")
    return when {
        NOT.containsMatchIn(s) && !Regex("内封|内嵌|中字").containsMatchIn(s) -> false
        HAS.containsMatchIn(s) -> true
        else -> null
    }
}


internal suspend fun tvboxSubbedElsewhere(itemId: String): Boolean {
    val ref = TvBoxRef.parse(itemId) ?: return false
    val now = TvBoxPlaying.of(itemId) ?: return false
    val n = now.episodeNo ?: return false
    val list = TvBoxWorks.buildAsync(TvBoxWorks.cached(ref.item), null)
    return list.episode(n)?.candidates.orEmpty().any { c ->
        !(c.line == now.line && c.source.routeId == now.source.item.routeId) && tvboxChineseSubs(c.flag, c.name) == true
    }
}
