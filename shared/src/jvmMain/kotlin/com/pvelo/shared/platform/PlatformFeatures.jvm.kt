package com.pvelo.shared.platform

import com.pvelo.domain.model.OutputLocationMode
import com.pvelo.domain.model.VideoContainer

actual object PlatformFeatures {
    actual val supportsFileDrop: Boolean = true
    actual val compactTouchUi: Boolean = false
    // Opt-in for packaged builds: -Dpvelo.showDemo=true or PVELO_DEMO=1
    actual val showDemoFiles: Boolean =
        System.getProperty("pvelo.showDemo")?.equals("true", ignoreCase = true) == true ||
            System.getenv("PVELO_DEMO") == "1"
    actual val videoContainers: List<VideoContainer> = VideoContainer.entries
    actual val outputLocationModes: List<OutputLocationMode> = OutputLocationMode.entries
}
