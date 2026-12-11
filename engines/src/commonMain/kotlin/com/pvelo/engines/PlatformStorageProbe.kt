package com.pvelo.engines

import com.pvelo.domain.repository.StorageProbe

class PlatformStorageProbe : StorageProbe {
    override fun availableBytes(path: String): Long? = PlatformCompression.availableBytes(path)

    override fun exists(path: String): Boolean = PlatformCompression.pathExists(path)
}
