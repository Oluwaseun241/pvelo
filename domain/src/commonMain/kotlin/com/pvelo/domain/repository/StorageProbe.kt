package com.pvelo.domain.repository

interface StorageProbe {
    fun availableBytes(path: String): Long?
    fun exists(path: String): Boolean
}
