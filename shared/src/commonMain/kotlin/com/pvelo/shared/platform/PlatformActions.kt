package com.pvelo.shared.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

expect fun openPath(path: String)

expect fun openContainingFolder(path: String)

@Composable
expect fun Modifier.pveloFileDrop(
    enabled: Boolean = true,
    onFilesDropped: (List<PickedFile>) -> Unit,
): Modifier
