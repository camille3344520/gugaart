package com.gugugaga.nativeapp.player

import android.system.Os
import java.io.File









object SubFontsDir {
    fun merge(dir: File, system: File, font: File): String? = try {
        if (!font.isFile) null else {
            dir.mkdirs()
            val want = LinkedHashMap<String, File>()
            system.listFiles()?.forEach { if (it.isFile) want[it.name] = it }
            want["app-" + font.name] = font
            dir.listFiles()?.forEach { f -> if (want[f.name]?.absolutePath != linkTarget(f)) f.delete() }
            for ((name, target) in want) {
                val link = File(dir, name)
                if (linkTarget(link) == null) Os.symlink(target.absolutePath, link.absolutePath)
            }
            dir.absolutePath
        }
    } catch (e: Exception) {
        null
    }


    private fun linkTarget(f: File): String? = runCatching { Os.readlink(f.absolutePath) }.getOrNull()
}
