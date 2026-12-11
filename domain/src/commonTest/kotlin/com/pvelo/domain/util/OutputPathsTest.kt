package com.pvelo.domain.util

import com.pvelo.domain.model.CompressibleFile
import com.pvelo.domain.model.FileCategory
import com.pvelo.domain.model.OutputLocationMode
import kotlin.test.Test
import kotlin.test.assertEquals

class OutputPathsTest {
    private val file = CompressibleFile(
        id = "1",
        displayName = "a.jpg",
        path = "/home/user/photos/a.jpg",
        sizeBytes = 100,
        category = FileCategory.Image,
        mimeType = null,
    )

    @Test
    fun resolvesAppDefaultAndCustom() {
        assertEquals(
            "/app/out",
            OutputPaths.resolveDirectory(file, OutputLocationMode.AppDefault, "/app/out", null),
        )
        assertEquals(
            "/custom",
            OutputPaths.resolveDirectory(file, OutputLocationMode.Custom, "/app/out", "/custom"),
        )
        assertEquals(
            "/app/out",
            OutputPaths.resolveDirectory(file, OutputLocationMode.Custom, "/app/out", "  "),
        )
    }

    @Test
    fun resolvesSameFolderFromParent() {
        assertEquals(
            "/home/user/photos",
            OutputPaths.resolveDirectory(file, OutputLocationMode.SameFolder, "/app/out", null),
        )
    }

    @Test
    fun parentDirectoryHandlesWindowsStyle() {
        assertEquals(
            "C:\\Users\\me\\docs",
            OutputPaths.parentDirectory("C:\\Users\\me\\docs\\file.pdf"),
        )
    }
}
