package com.pvelo.shared.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.Foundation.NSDate
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerMode
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.concurrent.AtomicReference

/**
 * Presents UIDocumentPicker (import/copy) and copies selected files into a temp folder.
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosDocumentPickerCoordinator(
    private val onFilesPicked: (List<PickedFile>) -> Unit,
) : NSObject(), UIDocumentPickerDelegateProtocol {
    private var activePicker: UIDocumentPickerViewController? = null

    fun present() {
        dispatch_async(dispatch_get_main_queue()) {
            val picker = UIDocumentPickerViewController(
                documentTypes = compressibleUtis,
                inMode = UIDocumentPickerMode.UIDocumentPickerModeImport,
            )
            picker.delegate = this
            picker.allowsMultipleSelection = true
            activePicker = picker
            val host = topViewController()
            if (host == null) {
                activePicker = null
                return@dispatch_async
            }
            host.presentViewController(picker, animated = true, completion = null)
        }
    }

    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) {
        val urls = didPickDocumentsAtURLs.mapNotNull { it as? NSURL }
        val picked = urls.mapNotNull { url -> copyToCache(url) }
        activePicker = null
        controller.dismissViewControllerAnimated(true, completion = null)
        if (picked.isNotEmpty()) {
            onFilesPicked(picked)
        }
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        activePicker = null
        controller.dismissViewControllerAnimated(true, completion = null)
    }

    private fun copyToCache(url: NSURL): PickedFile? {
        val name = url.lastPathComponent ?: "file"
        val dir = NSTemporaryDirectory() + "pvelo-imports/"
        NSFileManager.defaultManager.createDirectoryAtPath(
            path = dir,
            withIntermediateDirectories = true,
            attributes = null,
            error = null,
        )
        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val destPath = "$dir${NSDate().timeIntervalSince1970}_$safe"
        val dest = NSURL.fileURLWithPath(destPath)

        // Start security-scoped access when needed (Files app).
        val accessed = url.startAccessingSecurityScopedResource()
        return try {
            memScoped {
                val error = alloc<ObjCObjectVar<NSError?>>()
                val ok = NSFileManager.defaultManager.copyItemAtURL(url, toURL = dest, error = error.ptr)
                if (!ok) return null
            }
            val attrs = NSFileManager.defaultManager.attributesOfItemAtPath(destPath, null)
            val size = (attrs?.get(platform.Foundation.NSFileSize) as? NSNumber)?.longValue ?: 0L
            PickedFile(
                displayName = name,
                path = destPath,
                sizeBytes = size,
                mimeType = null,
            )
        } finally {
            if (accessed) url.stopAccessingSecurityScopedResource()
        }
    }

    private fun topViewController(): UIViewController? {
        val app = UIApplication.sharedApplication
        val root = app.keyWindow?.rootViewController
            ?: app.windows.mapNotNull { it as? UIWindow }.firstOrNull()?.rootViewController
        return root?.let { findTop(it) }
    }

    private fun findTop(controller: UIViewController): UIViewController {
        val presented = controller.presentedViewController
        return if (presented != null) findTop(presented) else controller
    }

    private companion object {
        val compressibleUtis = listOf(
            "public.image",
            "public.movie",
            "public.audiovisual-content",
            "com.adobe.pdf",
            "public.zip-archive",
            "public.tar-archive",
            "public.gzip",
            "org.openxmlformats.wordprocessingml.document",
            "org.openxmlformats.presentationml.presentation",
            "org.openxmlformats.spreadsheetml.sheet",
            "public.item",
        )
    }
}

/** Keep a strong ref so the delegate is not collected while the sheet is open. */
internal object IosDocumentPickerHolder {
    val active: AtomicReference<IosDocumentPickerCoordinator?> = AtomicReference(null)
}
