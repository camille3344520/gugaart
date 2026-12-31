package com.gugaart.desktop






internal enum class DesktopEdition(

    val dataFolder: String,

    val appName: String,

    val updateAssetKey: String,
) {
    Standard("GugaArt", "gugaart", "windows-msi"),
    TvBox("GugaArtTVBox", "gugaart TVBox", "windows-msi-tvbox");


    val tvbox: Boolean get() = this == TvBox

    companion object {
        fun of(tvbox: Boolean): DesktopEdition = if (tvbox) TvBox else Standard


        val current: DesktopEdition = of(BuildInfo.TVBOX)
    }
}
