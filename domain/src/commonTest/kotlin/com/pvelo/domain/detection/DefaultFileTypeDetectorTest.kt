package com.pvelo.domain.detection

import com.pvelo.domain.model.FileCategory
import kotlin.test.Test
import kotlin.test.assertEquals

class DefaultFileTypeDetectorTest {
    private val detector = DefaultFileTypeDetector()

    @Test
    fun detectsImagesByExtensionAndMime() {
        assertEquals(FileCategory.Image, detector.detect("photo.HEIC", null))
        assertEquals(FileCategory.Image, detector.detect("scan.tiff", null))
        assertEquals(FileCategory.Image, detector.detect("x.bin", "image/webp"))
    }

    @Test
    fun detectsPdfVideoOfficeArchive() {
        assertEquals(FileCategory.Pdf, detector.detect("doc.pdf", null))
        assertEquals(FileCategory.Pdf, detector.detect("x", "application/pdf"))
        assertEquals(FileCategory.Video, detector.detect("clip.mov", null))
        assertEquals(FileCategory.Office, detector.detect("sheet.xlsx", null))
        assertEquals(FileCategory.Archive, detector.detect("bundle.zip", null))
    }

    @Test
    fun marksUnknownAsUnsupported() {
        assertEquals(FileCategory.Unsupported, detector.detect("notes.txt", null))
        assertEquals(FileCategory.Unsupported, detector.detect("data.bin", "application/octet-stream"))
    }
}
