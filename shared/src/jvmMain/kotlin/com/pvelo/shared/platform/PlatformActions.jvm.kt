package com.pvelo.shared.platform

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import java.awt.Desktop
import java.io.File
import java.net.URI

actual fun openPath(path: String) {
    val file = File(path)
    if (!file.exists()) return
    runCatching {
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().open(file)
        }
    }
}

actual fun openContainingFolder(path: String) {
    val file = File(path)
    val target = when {
        file.isDirectory -> file
        file.parentFile != null -> file.parentFile
        else -> file
    }
    if (target != null && target.exists()) {
        runCatching {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(target)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
actual fun Modifier.pveloFileDrop(
    enabled: Boolean,
    onFilesDropped: (List<PickedFile>) -> Unit,
): Modifier {
    val latest by rememberUpdatedState(onFilesDropped)
    if (!enabled) return this

    val target = remember {
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean {
                val data = event.dragData()
                if (data !is DragData.FilesList) return false
                val picked = data.readFiles().mapNotNull { uriString ->
                    val file = runCatching {
                        if (uriString.startsWith("file:")) {
                            File(URI(uriString))
                        } else {
                            File(uriString)
                        }
                    }.getOrNull() ?: return@mapNotNull null
                    if (!file.isFile) return@mapNotNull null
                    PickedFile(
                        displayName = file.name,
                        path = file.absolutePath,
                        sizeBytes = file.length(),
                    )
                }
                if (picked.isEmpty()) return false
                latest(picked)
                return true
            }
        }
    }

    return this.dragAndDropTarget(
        shouldStartDragAndDrop = { true },
        target = target,
    )
}
