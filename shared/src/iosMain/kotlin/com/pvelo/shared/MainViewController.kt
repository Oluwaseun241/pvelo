package com.pvelo.shared

import androidx.compose.ui.window.ComposeUIViewController
import com.pvelo.shared.platform.PlatformContext
import platform.UIKit.UIViewController

@Suppress("unused", "FunctionName")
fun MainViewController(): UIViewController =
    ComposeUIViewController {
        App(platformContext = PlatformContext())
    }
