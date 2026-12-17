package com.pvelo.shared.platform

import com.pvelo.domain.model.OutputLocationMode
import com.pvelo.domain.model.VideoContainer
import com.pvelo.shared.BuildConfig

actual object PlatformFeatures {
    actual val supportsFileDrop: Boolean = false
    actual val compactTouchUi: Boolean = true
    actual val showDemoFiles: Boolean = BuildConfig.DEBUG
    actual val videoContainers: List<VideoContainer> = listOf(VideoContainer.Mp4)
    actual val outputLocationModes: List<OutputLocationMode> = listOf(OutputLocationMode.AppDefault)
}
