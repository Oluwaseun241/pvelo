package com.pvelo.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toPainter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.pvelo.shared.App
import com.pvelo.shared.platform.PlatformContext
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

fun main() = application {
    val icon = remember {
        loadWindowIcon()?.toPainter()
    }
    Window(
        onCloseRequest = ::exitApplication,
        title = "Pvelo",
        state = rememberWindowState(width = 980.dp, height = 720.dp),
        icon = icon,
    ) {
        App(platformContext = PlatformContext())
    }
}

private fun loadWindowIcon(): BufferedImage? {
    val classpath = Thread.currentThread().contextClassLoader
        .getResourceAsStream("pvelo-icon.png")
        ?.use { ImageIO.read(it) }
    if (classpath != null) return classpath

    val candidates = listOf(
        "icons/pvelo.png",
        "desktopApp/icons/pvelo.png",
        "branding/pvelo-logo.png",
    )
    for (path in candidates) {
        val file = java.io.File(path)
        if (file.isFile) {
            return runCatching { ImageIO.read(file) }.getOrNull()
        }
    }
    return null
}
