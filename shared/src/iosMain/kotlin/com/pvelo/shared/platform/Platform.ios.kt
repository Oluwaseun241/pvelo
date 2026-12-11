package com.pvelo.shared.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.pvelo.data.db.DriverFactory
import platform.Foundation.NSTemporaryDirectory

actual class PlatformContext

actual fun defaultOutputDirectory(platformContext: PlatformContext): String =
    NSTemporaryDirectory() + "pvelo/output"

actual fun createDriverFactory(platformContext: PlatformContext): DriverFactory = DriverFactory()

@Composable
actual fun rememberFilePickerLauncher(
    onFilesPicked: (List<PickedFile>) -> Unit,
    onBusyChanged: (Boolean) -> Unit,
): FilePickerLauncher {
    val latestCallback = rememberUpdatedState(onFilesPicked)
    val latestBusy = rememberUpdatedState(onBusyChanged)
    return remember {
        object : FilePickerLauncher {
            override fun launch() {
                latestBusy.value(true)
                val coordinator = IosDocumentPickerCoordinator { files ->
                    latestBusy.value(false)
                    latestCallback.value(files)
                    IosDocumentPickerHolder.active.value = null
                }
                IosDocumentPickerHolder.active.value = coordinator
                coordinator.present()
            }

            override fun addDemoFiles() {
                latestCallback.value(
                    listOf(
                        PickedFile("vacation.jpg", "/demo/vacation.jpg", 4_200_000),
                        PickedFile("report.pdf", "/demo/report.pdf", 2_800_000),
                        PickedFile("archive.zip", "/demo/archive.zip", 12_000_000),
                    ),
                )
            }
        }
    }
}
