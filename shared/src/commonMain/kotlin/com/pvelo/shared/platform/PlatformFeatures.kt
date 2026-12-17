package com.pvelo.shared.platform

import com.pvelo.domain.model.OutputLocationMode
import com.pvelo.domain.model.VideoContainer

/**
 * Platform UX capabilities so shared screens can hide desktop-only affordances.
 */
expect object PlatformFeatures {
    /** True when drag-and-drop file import is wired up. */
    val supportsFileDrop: Boolean

    /** True for phone/tablet-first touch layouts (compact chrome, larger targets). */
    val compactTouchUi: Boolean

    /** Demo-file entry for local smoke tests; hidden in release packages. */
    val showDemoFiles: Boolean

    val videoContainers: List<VideoContainer>

    val outputLocationModes: List<OutputLocationMode>
}
