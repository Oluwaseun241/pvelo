package com.pvelo.domain.detection

import com.pvelo.domain.model.FileCategory

class DefaultFileTypeDetector : FileTypeDetector {
    override fun detect(fileName: String, mimeType: String?): FileCategory {
        val extension = fileName.substringAfterLast('.', missingDelimiterValue = "")
            .lowercase()

        return when {
            mimeType?.startsWith("image/") == true -> FileCategory.Image
            mimeType?.startsWith("video/") == true -> FileCategory.Video
            mimeType == "application/pdf" -> FileCategory.Pdf
            mimeType in officeMimeTypes -> FileCategory.Office
            mimeType in archiveMimeTypes -> FileCategory.Archive
            extension in imageExtensions -> FileCategory.Image
            extension in videoExtensions -> FileCategory.Video
            extension in pdfExtensions -> FileCategory.Pdf
            extension in officeExtensions -> FileCategory.Office
            extension in archiveExtensions -> FileCategory.Archive
            else -> FileCategory.Unsupported
        }
    }

    private companion object {
        val imageExtensions = setOf(
            "jpg", "jpeg", "png", "webp", "avif", "gif", "bmp",
            "heic", "heif", "tif", "tiff",
        )
        val videoExtensions = setOf("mp4", "mov", "mkv", "webm", "m4v", "avi")
        val pdfExtensions = setOf("pdf")
        val officeExtensions = setOf("docx", "pptx", "xlsx")
        val archiveExtensions = setOf("zip", "tar", "gz", "tgz", "7z", "rar")
        val archiveMimeTypes = setOf(
            "application/zip",
            "application/x-zip-compressed",
            "application/x-tar",
            "application/gzip",
            "application/x-7z-compressed",
        )
        val officeMimeTypes = setOf(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        )
    }
}
