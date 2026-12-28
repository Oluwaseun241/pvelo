package com.pvelo.shared.platform

import com.pvelo.domain.model.OutputLocationMode
import com.pvelo.domain.model.VideoContainer

actual object PlatformFeatures {
    actual val supportsFileDrop: Boolean = true
    actual val compactTouchUi: Boolean = false
    actual val videoContainers: List<VideoContainer> = VideoContainer.entries
    actual val outputLocationModes: List<OutputLocationMode> = OutputLocationMode.entries
}
