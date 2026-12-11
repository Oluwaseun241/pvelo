package com.pvelo.domain.util

import com.pvelo.domain.model.CompressibleFile
import com.pvelo.domain.model.FileCategory
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CompressionLimitsTest {
    @Test
    fun acceptsFilesUnderLimits() {
        val file = sample(FileCategory.Image, 10L * 1024L * 1024L)
        assertNull(CompressionLimits.validateInput(file))
    }

    @Test
    fun rejectsOversizedImages() {
        val file = sample(FileCategory.Image, CompressionLimits.IMAGE_MAX_BYTES + 1)
        assertNotNull(CompressionLimits.validateInput(file))
    }

    @Test
    fun rejectsTightDiskSpace() {
        val message = CompressionLimits.validateDiskSpace(
            inputSizeBytes = 200L * 1024L * 1024L,
            availableBytes = 10L * 1024L * 1024L,
        )
        assertNotNull(message)
    }

    @Test
    fun skipsDiskCheckWhenUnknown() {
        assertNull(CompressionLimits.validateDiskSpace(inputSizeBytes = 1_000_000L, availableBytes = null))
    }

    private fun sample(category: FileCategory, size: Long) = CompressibleFile(
        id = "1",
        displayName = "sample",
        path = "/tmp/sample",
        sizeBytes = size,
        category = category,
        mimeType = null,
    )
}
