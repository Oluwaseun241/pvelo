package com.pvelo.data.db

import app.cash.sqldelight.db.SqlDriver

expect class DriverFactory {
    fun createDriver(): SqlDriver
}

fun createDatabase(driverFactory: DriverFactory): PveloDatabase =
    PveloDatabase(driverFactory.createDriver())
