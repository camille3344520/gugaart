package com.gugaart.ui.data

import com.gugugaga.app.platform.LocalStore
import com.gugugaga.app.platform.MemoryLocalStore
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfFile





@OptIn(ExperimentalForeignApi::class)
fun extraPlaceOf(path: String, open: () -> LocalStore): ExtraPlace = object : ExtraPlace {
    private val files = NSFileManager.defaultManager

    override fun store(): LocalStore = if (state() == ExtraState.Unreadable) MemoryLocalStore() else open()

    override fun state(): ExtraState = extraStateOf(files.fileExistsAtPath(path), NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null))

    override fun bytes(): Long? = NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)?.encodeToByteArray()?.size?.toLong()

    override fun clear() {
        files.removeItemAtPath(path, null)
    }
}
