package com.pvelo.engines

/**
 * Tracks long-running native processes (e.g. ffmpeg) so Cancel can destroy them.
 */
object ActiveProcessRegistry {
    private val lock = Any()
    private val processes = mutableMapOf<String, AutoCloseable>()

    fun register(jobId: String, handle: AutoCloseable) {
        synchronized(lock) {
            processes.put(jobId, handle)?.closeQuietly()
        }
    }

    fun unregister(jobId: String) {
        synchronized(lock) {
            processes.remove(jobId)
        }
    }

    fun cancel(jobId: String) {
        synchronized(lock) {
            processes.remove(jobId)?.closeQuietly()
        }
    }

    private fun AutoCloseable.closeQuietly() {
        runCatching { close() }
    }
}
