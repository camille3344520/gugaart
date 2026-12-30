package com.gugaart.ui.data

import android.content.Context
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.app.platform.MemoryLocalStore
import com.gugugaga.app.platform.PrefsLocalStore
import java.io.File





fun extraPlaceOf(context: Context, name: String): ExtraPlace = object : ExtraPlace {
    private val file = File(context.applicationInfo.dataDir, "shared_prefs/$name.xml")


    private val backup = File(file.path + ".bak")

    override fun store(): LocalStore = if (state() == ExtraState.Unreadable) MemoryLocalStore() else PrefsLocalStore(context, name)

    override fun state(): ExtraState {
        if (backup.exists()) return ExtraState.Readable
        if (!file.exists()) return ExtraState.Missing
        val end = runCatching { file.readText(Charsets.UTF_8).trimEnd() }.getOrNull() ?: return ExtraState.Unreadable
        return if (end.endsWith("</map>") || end.endsWith("<map />")) ExtraState.Readable else ExtraState.Unreadable
    }

    override fun bytes(): Long? = file.takeIf { it.isFile }?.length()





    override fun clear() {
        val app = context.applicationContext
        app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        app.deleteSharedPreferences(name)
    }
}
