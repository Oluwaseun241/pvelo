package com.pvelo.engines

/**
 * Platform hooks for writing stub compression outputs.
 * Real native codecs (image, qpdf, zip) will replace these in later milestones.
 */
expect object StubPlatformIO {
    fun ensureDirectory(path: String): Boolean
    fun writePlaceholderOutput(outputPath: String, content: String): Boolean
    fun currentTimeMillis(): Long
}
