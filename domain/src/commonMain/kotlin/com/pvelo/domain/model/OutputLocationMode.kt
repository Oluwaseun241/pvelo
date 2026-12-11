package com.pvelo.domain.model

enum class OutputLocationMode {
    /** App-managed output folder (e.g. ~/Pvelo/output). */
    AppDefault,

    /** Write next to each source file. */
    SameFolder,

    /** User-provided directory. */
    Custom,
}

enum class ThemeMode {
    Light,
    Dark,
    System,
}
