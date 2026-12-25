package com.gugaart.ios

import com.gugaart.ui.backup.BackupFileHost
import com.gugaart.ui.data.FontImportHost
import com.gugaart.ui.data.ImportedFontStore
import com.gugaart.ui.data.PickedFont
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSBundle
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeFont
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.UniformTypeIdentifiers.UTTypeJSON
import platform.darwin.NSObject
import kotlin.coroutines.resume







internal fun exportFileName(suggested: String): String {
    val base = suggested.trim().replace('/', '-').replace(':', '-').ifEmpty { "gugaart-backup" }
    return if (base.endsWith(".json", ignoreCase = true)) base else "$base.json"
}


internal fun fontsDir(): String = "${appSupportDir()}/fonts".also { NSFileManager.defaultManager.createDirectoryAtPath(it, true, null, null) }





internal fun subFontsDir(): String {
    val dir = "${appSupportDir()}/sub-fonts"
    NSFileManager.defaultManager.createDirectoryAtPath(dir, true, null, null)
    val dest = "$dir/NotoSansSC-Regular-subset.ttf"
    if (!NSFileManager.defaultManager.fileExistsAtPath(dest)) {
        val src = "${NSBundle.mainBundle.bundlePath}/compose-resources/composeResources/com.gugaart.ui.res/files/fonts/NotoSansSC-Regular-subset.ttf"
        readBytes(src)?.let { writeBytes(dest, it) }
    }
    return dir
}


internal fun isInside(dir: String, path: String): Boolean {
    val d = dir.trimEnd('/') + "/"
    return path.startsWith(d) && !path.removePrefix(d).contains('/') && path.length > d.length
}

private fun topController(): UIViewController? {
    @Suppress("DEPRECATION")
    var vc = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (vc?.presentedViewController != null) vc = vc.presentedViewController
    return vc
}


private suspend fun present(make: () -> UIViewController): List<NSURL>? = withContext(Dispatchers.Main) {
    suspendCancellableCoroutine { cont ->
        val picker = make() as UIDocumentPickerViewController
        val delegate = PickerDelegate { urls -> if (cont.isActive) cont.resume(urls) }
        picker.delegate = delegate
        holder = delegate
        val top = topController()
        if (top == null) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        top.presentViewController(picker, animated = true, completion = null)
        cont.invokeOnCancellation { picker.dismissViewControllerAnimated(true, null) }
    }
}


private var holder: PickerDelegate? = null

private class PickerDelegate(private val done: (List<NSURL>?) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        holder = null
        done(didPickDocumentsAtURLs.filterIsInstance<NSURL>())
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        holder = null
        done(null)
    }
}

private fun sizeOf(path: String): Long =
    (NSFileManager.defaultManager.attributesOfItemAtPath(path, null)?.get(NSFileSize) as? NSNumber)?.longLongValue ?: 0L


internal fun iosBackupFileHost(): BackupFileHost = BackupFileHost(
    save = { name, text ->
        val path = NSTemporaryDirectory().trimEnd('/') + "/" + exportFileName(name)
        if (!writeBytes(path, text.encodeToByteArray())) {
            false
        } else {
            val picked = present { UIDocumentPickerViewController(forExportingURLs = listOf(NSURL.fileURLWithPath(path)), asCopy = true) }
            NSFileManager.defaultManager.removeItemAtPath(path, null)
            picked != null
        }
    },
    open = {
        val url = present { UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeJSON), asCopy = true) }?.firstOrNull()
        val path = url?.path
        if (path == null) {
            null
        } else {

            val text = if (sizeOf(path) > 4L * 1024 * 1024) "" else readBytes(path)?.decodeToString().orEmpty()
            NSFileManager.defaultManager.removeItemAtPath(path, null)
            text
        }
    },
)


internal fun iosFontImportHost(): FontImportHost {
    val dir = fontsDir()
    return FontImportHost(
        pick = {
            val url = present { UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeFont), asCopy = true) }?.firstOrNull()
            val path = url?.path
            if (path == null) {
                null
            } else {
                val name = url.lastPathComponent ?: "font.ttf"
                val picked = if (sizeOf(path) > ImportedFontStore.MAX_BYTES) PickedFont(name, ByteArray(0), tooLarge = true) else PickedFont(name, readBytes(path) ?: ByteArray(0))
                NSFileManager.defaultManager.removeItemAtPath(path, null)
                picked
            }
        },
        write = { name, bytes ->
            val path = "$dir/${name.replace('/', '-')}"
            writeBytes(path, bytes)
            path
        },
        delete = { path -> if (isInside(dir, path)) NSFileManager.defaultManager.removeItemAtPath(path, null) },
        exists = { path -> NSFileManager.defaultManager.fileExistsAtPath(path) },

        pickSubtitle = {
            val url = present { UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem), asCopy = true) }?.firstOrNull()
            val path = url?.path
            if (path == null) {
                null
            } else {
                val name = url.lastPathComponent ?: "subtitle.srt"
                val picked = if (sizeOf(path) > com.gugaart.ui.subtitle.LocalSubtitleFile.MAX_BYTES) PickedFont(name, ByteArray(0), tooLarge = true) else PickedFont(name, readBytes(path) ?: ByteArray(0))
                NSFileManager.defaultManager.removeItemAtPath(path, null)
                picked
            }
        },
    )
}
