package com.pvelo.domain.util

import com.pvelo.domain.model.CompressibleFile
import com.pvelo.domain.model.FileCategory
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MergeEligibilityTest {
    @Test
    fun canMergePdfAndImages() {
        val files = listOf(
            file("a.pdf", FileCategory.Pdf),
            file("b.jpg", FileCategory.Image),
        )
        assertTrue(MergeEligibility.canMerge(files))
        assertNull(MergeEligibility.unavailableReason(files))
    }

    @Test
    fun officeBlocksMergeWithClearReason() {
        val files = listOf(
            file("a.pdf", FileCategory.Pdf),
            file("notes.docx", FileCategory.Office),
        )
        assertFalse(MergeEligibility.canMerge(files))
        val reason = MergeEligibility.unavailableReason(files)
        assertNotNull(reason)
        assertTrue(reason.contains("Office", ignoreCase = true))
        assertTrue(reason.contains("PDF", ignoreCase = true) || reason.contains("image", ignoreCase = true))
    }

    @Test
    fun singleFileNeedsMore() {
        val files = listOf(file("a.pdf", FileCategory.Pdf))
        assertFalse(MergeEligibility.canMerge(files))
        assertNotNull(MergeEligibility.unavailableReason(files))
    }

    private fun file(name: String, category: FileCategory) = CompressibleFile(
        id = name,
        displayName = name,
        path = "/tmp/$name",
        sizeBytes = 1_000,
        category = category,
        mimeType = null,
    )
}
