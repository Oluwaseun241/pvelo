package com.pvelo.shared.platform

import com.pvelo.data.db.DriverFactory

expect fun createDriverFactory(platformContext: PlatformContext): DriverFactory
