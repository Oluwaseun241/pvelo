package com.pvelo.domain.detection

import com.pvelo.domain.model.FileCategory

interface FileTypeDetector {
    fun detect(fileName: String, mimeType: String? = null): FileCategory
}
