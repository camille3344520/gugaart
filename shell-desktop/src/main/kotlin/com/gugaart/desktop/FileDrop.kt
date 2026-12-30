package com.gugaart.desktop

import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.awtTransferable
import com.gugaart.ui.data.PickedFont
import com.gugaart.ui.desktop.DroppedFile
import com.gugaart.ui.desktop.FileDropTarget
import com.gugaart.ui.subtitle.LocalSubtitleFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTargetDropEvent
import java.io.File
import java.nio.file.Files


@OptIn(ExperimentalComposeUiApi::class)
internal fun fileDrop(target: FileDropTarget): Modifier = Modifier.dragAndDropTarget(
    shouldStartDragAndDrop = { e -> target.open && runCatching { e.awtTransferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor) }.getOrDefault(false) },
    target = object : DragAndDropTarget {
        override fun onEntered(event: DragAndDropEvent) = target.over(filesIn(event.awtTransferable).map { it.name })
        override fun onExited(event: DragAndDropEvent) = target.gone()
        override fun onEnded(event: DragAndDropEvent) = target.gone()
        override fun onDrop(event: DragAndDropEvent): Boolean {
            (event.nativeEvent as? DropTargetDropEvent)?.let(::keepSource)
            return target.drop(filesIn(event.awtTransferable).map { f -> DroppedFile(f.name) { readSubtitle(f) } })
        }
    },
)




internal fun keepSource(e: DropTargetDropEvent) = e.acceptDrop(DnDConstants.ACTION_COPY)


internal fun filesIn(t: Transferable): List<File> =
    runCatching { (t.getTransferData(DataFlavor.javaFileListFlavor) as? List<*>)?.filterIsInstance<File>() }.getOrNull().orEmpty()





internal suspend fun readSubtitle(file: File): PickedFont {
    if (file.length() > LocalSubtitleFile.MAX_BYTES) return PickedFont(file.name, ByteArray(0), tooLarge = true)
    return Files.newInputStream(file.toPath()).use { s -> withContext(Dispatchers.IO) { PickedFont(file.name, s.readBytes()) } }
}
