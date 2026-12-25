package com.gugugaga.desktop.vlc

import java.io.File




data class VlcLocation(val dir: File) {
    val dll: File get() = File(dir, "libvlc.dll")
    val plugins: File get() = File(dir, "plugins")
}







fun locateVlc(userPath: String? = null): VlcLocation? {
    if (!userPath.isNullOrBlank()) {
        val f = File(userPath)
        val d = if (f.isFile) f.parentFile else f
        if (isValidVlcDir(d)) return VlcLocation(d)
    }
    System.getProperty("gugu.vlc")?.takeIf { it.isNotBlank() }?.let {
        val d = File(it)
        if (isValidVlcDir(d)) return VlcLocation(d)
    }
    System.getenv("GUGU_VLC_DIR")?.takeIf { it.isNotBlank() }?.let {
        val d = File(it)
        if (isValidVlcDir(d)) return VlcLocation(d)
    }
    System.getenv("VLC_HOME")?.takeIf { it.isNotBlank() }?.let {
        val d = File(it)
        if (isValidVlcDir(d)) return VlcLocation(d)
    }

    val roots = runCatching {
        File.listRoots()?.mapNotNull { it.path.trimEnd('\\', '/') }?.filter { it.isNotBlank() }
    }.getOrNull()?.ifEmpty { null } ?: listOf("C:", "D:", "E:", "F:", "G:")

    val subdirs = listOf(
        "Program Files\\VideoLAN\\VLC",
        "Program Files (x86)\\VideoLAN\\VLC",
        "VideoLAN\\VLC",
        "VLC",
    )
    for (r in roots) {
        for (sub in subdirs) {
            val d = File(r, sub)
            if (isValidVlcDir(d)) return VlcLocation(d)
        }
    }
    return null
}

internal fun isValidVlcDir(d: File?): Boolean =
    d != null && d.isDirectory && File(d, "libvlc.dll").isFile && File(d, "plugins").isDirectory
