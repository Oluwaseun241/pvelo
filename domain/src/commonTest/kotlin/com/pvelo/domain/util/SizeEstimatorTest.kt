package com.pvelo.domain.util

import com.pvelo.domain.model.CompressibleFile
import com.pvelo.domain.model.CompressionPreset
import com.pvelo.domain.model.FileCategory
import kotlin.test.Test
import kotlin.test.assertTrue

class SizeEstimatorTest {
    @Test
    fun estimatesSmallerThanOriginalForMediumImage() {
        val file = CompressibleFile(
            id = "1",
            displayName = "a.jpg",
            path = "/a.jpg",
            sizeBytes = 10_000_000L,
            category = FileCategory.Image,
        )
        val estimate = SizeEstimator.estimateBatch(listOf(file), CompressionPreset.Medium)
        assertTrue(estimate.estimatedBytes < estimate.originalBytes)
        assertTrue(estimate.estimatedBytes > 0L)
    }

    @Test
    fun customTargetCapsEstimate() {
        val file = CompressibleFile(
            id = "1",
            displayName = "a.mp4",
            path = "/a.mp4",
            sizeBytes = 50L * 1024L * 1024L,
            category = FileCategory.Video,
        )
        val target = 5L * 1024L * 1024L
        val estimate = SizeEstimator.estimateBatch(
            files = listOf(file),
            preset = CompressionPreset.Custom,
            targetSizeBytes = target,
        )
        assertTrue(estimate.estimatedBytes <= target)
    }
}
