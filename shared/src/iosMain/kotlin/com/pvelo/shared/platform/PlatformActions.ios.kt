package com.pvelo.shared.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import platform.Foundation.NSURL
import platform.UIKit.UIApplication

actual fun openPath(path: String) {
    val url = NSURL.fileURLWithPath(path)
    val app = UIApplication.sharedApplication
    if (app.canOpenURL(url)) {
        app.openURL(url)
    }
}

actual fun openContainingFolder(path: String) {
    openPath(path)
}

@Composable
actual fun Modifier.pveloFileDrop(
    enabled: Boolean,
    onFilesDropped: (List<PickedFile>) -> Unit,
): Modifier = this
