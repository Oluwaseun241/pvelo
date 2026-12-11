package com.pvelo.engines

import java.io.File

actual object StubPlatformIO {
    actual fun ensureDirectory(path: String): Boolean =
        File(path).let { it.exists() || it.mkdirs() }

    actual fun writePlaceholderOutput(outputPath: String, content: String): Boolean =
        runCatching {
            File(outputPath).apply {
                parentFile?.mkdirs()
                writeText(content)
            }
            true
        }.getOrDefault(false)

    actual fun currentTimeMillis(): Long = System.currentTimeMillis()
}
