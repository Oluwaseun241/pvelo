package com.pvelo.engines

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile

@OptIn(ExperimentalForeignApi::class)
actual object StubPlatformIO {
    actual fun ensureDirectory(path: String): Boolean {
        val fm = NSFileManager.defaultManager
        return if (fm.fileExistsAtPath(path)) {
            true
        } else {
            fm.createDirectoryAtPath(
                path = path,
                withIntermediateDirectories = true,
                attributes = null,
                error = null,
            )
        }
    }

    actual fun writePlaceholderOutput(outputPath: String, content: String): Boolean {
        val parent = outputPath.substringBeforeLast('/', missingDelimiterValue = "")
        if (parent.isNotEmpty()) {
            ensureDirectory(parent)
        }
        @Suppress("CAST_NEVER_SUCCEEDS")
        val nsContent = content as NSString
        return nsContent.writeToFile(
            path = outputPath,
            atomically = true,
            encoding = NSUTF8StringEncoding,
            error = null,
        )
    }

    actual fun currentTimeMillis(): Long =
        (NSDate().timeIntervalSince1970 * 1000.0).toLong()
}
