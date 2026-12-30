package com.gugaart.ui.data

import com.gugugaga.app.platform.FileLocalStore
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.app.platform.MemoryLocalStore
import java.io.File





fun extraPlaceOf(file: File, open: (File) -> Unit = { java.awt.Desktop.getDesktop().open(it) }): ExtraPlace = object : ExtraPlace {
    override fun store(): LocalStore = if (state() == ExtraState.Unreadable) MemoryLocalStore() else FileLocalStore(file)

    override fun state(): ExtraState = extraStateOf(file.exists(), runCatching { file.readText(Charsets.UTF_8) }.getOrNull())

    override fun bytes(): Long? = file.takeIf { it.isFile }?.length()

    override fun clear() {
        file.delete()

        file.parentFile?.delete()
    }

    override val openFolder: () -> Unit = { file.parentFile?.takeIf { it.isDirectory }?.let { runCatching { open(it) } } }
}
