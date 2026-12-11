package com.pvelo.data.db

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.io.File

actual class DriverFactory(private val databasePath: String? = null) {
    actual fun createDriver(): SqlDriver {
        val file = if (databasePath != null) {
            File(databasePath)
        } else {
            File(System.getProperty("user.home"), ".pvelo/pvelo.db")
        }
        file.parentFile?.mkdirs()
        val isNew = !file.exists()
        val driver = JdbcSqliteDriver("jdbc:sqlite:${file.absolutePath}")
        if (isNew) {
            PveloDatabase.Schema.create(driver)
        }
        return driver
    }
}
