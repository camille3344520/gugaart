package com.gugaart.ui.tv







object TvFlipProbe {

    var flip3d: Boolean = true


    var bleed: String = "on"


    var xfade: Boolean = true


    var clip: Boolean = true


    var border: Boolean = true


    var dim: Boolean = true


    var posters: Boolean = true


    var glow: Boolean = true


    var governor: Boolean = true


    var cardLayer: Boolean = false


    var odometer: Boolean = true


    var odoLayer: Boolean = false


    var prefetch: Boolean = true


    var bleedCache: Boolean = true


    var govGlass: Boolean = false


    var autoFlip: Boolean = true


    var wallSemantics: Boolean = true


    fun apply(get: (String) -> String?): String {
        fun off(name: String) = get(name)?.lowercase() == "off"
        flip3d = !off("flip3d")
        bleed = get("bleed")?.lowercase() ?: "on"
        xfade = !off("xfade")
        clip = !off("clip")
        border = !off("border")
        dim = !off("dim")
        posters = !off("posters")
        glow = !off("glow")
        governor = !off("gov")
        cardLayer = get("cardlayer")?.lowercase() == "on"
        odometer = !off("odo")
        odoLayer = get("odolayer")?.lowercase() == "on"
        prefetch = !off("prefetch")
        bleedCache = !off("bleedcache")
        autoFlip = !off("autoflip")
        wallSemantics = !off("wallsem")
        govGlass = get("govglass")?.lowercase() == "on"
        return "wallsem=$wallSemantics govglass=$govGlass autoflip=$autoFlip bleedcache=$bleedCache odolayer=$odoLayer prefetch=$prefetch odo=$odometer flip3d=$flip3d bleed=$bleed xfade=$xfade clip=$clip border=$border dim=$dim posters=$posters glow=$glow gov=$governor cardlayer=$cardLayer"
    }
}
