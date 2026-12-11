package com.pvelo.engines

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import platform.zlib.Z_BEST_COMPRESSION
import platform.zlib.Z_DEFAULT_COMPRESSION
import platform.zlib.Z_DEFAULT_STRATEGY
import platform.zlib.Z_DEFLATED
import platform.zlib.Z_FINISH
import platform.zlib.Z_NO_FLUSH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.deflate
import platform.zlib.deflateEnd
import platform.zlib.deflateInit2
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2
import platform.zlib.z_stream
import kotlin.math.min

/**
 * Minimal ZIP read/write for iOS (no java.util.zip on Kotlin/Native).
 */
@OptIn(ExperimentalForeignApi::class)
internal object IosZipSupport {
    data class Entry(
        val name: String,
        val data: ByteArray,
        val isDirectory: Boolean,
    )

    fun readEntries(bytes: ByteArray): List<Entry> {
        if (bytes.size < 30) return emptyList()
        val entries = mutableListOf<Entry>()
        var offset = 0
        while (offset + 30 <= bytes.size) {
            val sig = u32(bytes, offset)
            if (sig != 0x04034b50L) break
            val method = u16(bytes, offset + 8)
            val compSize = u32(bytes, offset + 18).toInt()
            val uncompSize = u32(bytes, offset + 22).toInt()
            val nameLen = u16(bytes, offset + 26)
            val extraLen = u16(bytes, offset + 28)
            val nameStart = offset + 30
            val nameEnd = nameStart + nameLen
            if (nameEnd + extraLen + compSize > bytes.size) break
            val name = bytes.decodeToString(nameStart, nameEnd)
            val dataStart = nameEnd + extraLen
            val dataEnd = dataStart + compSize
            val raw = bytes.copyOfRange(dataStart, dataEnd)
            val data = when (method) {
                0 -> raw
                8 -> runCatching { inflateRaw(raw, uncompSize) }.getOrDefault(raw)
                else -> raw
            }
            entries += Entry(name = name, data = data, isDirectory = name.endsWith('/'))
            offset = dataEnd
        }
        return entries
    }

    fun writeEntries(entries: List<Entry>, level: Int): ByteArray {
        val locals = ArrayList<ByteArray>()
        val central = ArrayList<ByteArray>()
        var offset = 0
        for (entry in entries) {
            val nameBytes = entry.name.encodeToByteArray()
            val uncompressed = if (entry.isDirectory) ByteArray(0) else entry.data
            val compressed = if (entry.isDirectory || uncompressed.isEmpty()) {
                ByteArray(0)
            } else {
                runCatching { deflateRaw(uncompressed, level) }.getOrDefault(uncompressed)
            }
            val method = if (entry.isDirectory || compressed.contentEquals(uncompressed)) 0 else 8
            val stored = if (method == 0) uncompressed else compressed
            val crc = crc32(uncompressed)

            val local = ByteArray(30 + nameBytes.size + stored.size)
            putU32(local, 0, 0x04034b50L)
            putU16(local, 4, 20)
            putU16(local, 6, 0)
            putU16(local, 8, method)
            putU16(local, 10, 0)
            putU16(local, 12, 0)
            putU32(local, 14, crc)
            putU32(local, 18, stored.size.toLong())
            putU32(local, 22, uncompressed.size.toLong())
            putU16(local, 26, nameBytes.size)
            putU16(local, 28, 0)
            nameBytes.copyInto(local, 30)
            stored.copyInto(local, 30 + nameBytes.size)
            locals += local

            val cen = ByteArray(46 + nameBytes.size)
            putU32(cen, 0, 0x02014b50L)
            putU16(cen, 4, 20)
            putU16(cen, 6, 20)
            putU16(cen, 8, 0)
            putU16(cen, 10, method)
            putU16(cen, 12, 0)
            putU16(cen, 14, 0)
            putU32(cen, 16, crc)
            putU32(cen, 20, stored.size.toLong())
            putU32(cen, 24, uncompressed.size.toLong())
            putU16(cen, 28, nameBytes.size)
            putU16(cen, 30, 0)
            putU16(cen, 32, 0)
            putU16(cen, 34, 0)
            putU16(cen, 36, 0)
            putU32(cen, 38, 0)
            putU32(cen, 42, offset.toLong())
            nameBytes.copyInto(cen, 46)
            central += cen
            offset += local.size
        }

        val centralSize = central.sumOf { it.size }
        val end = ByteArray(22)
        putU32(end, 0, 0x06054b50L)
        putU16(end, 8, entries.size)
        putU16(end, 10, entries.size)
        putU32(end, 12, centralSize.toLong())
        putU32(end, 16, offset.toLong())
        putU16(end, 20, 0)

        val out = ByteArray(offset + centralSize + end.size)
        var pos = 0
        for (chunk in locals) {
            chunk.copyInto(out, pos)
            pos += chunk.size
        }
        for (chunk in central) {
            chunk.copyInto(out, pos)
            pos += chunk.size
        }
        end.copyInto(out, pos)
        return out
    }

    private fun deflateRaw(input: ByteArray, level: Int): ByteArray = memScoped {
        val stream = alloc<z_stream>()
        val zLevel = when {
            level <= 0 -> Z_DEFAULT_COMPRESSION
            level >= 9 -> Z_BEST_COMPRESSION
            else -> level
        }
        val init = deflateInit2(stream.ptr, zLevel, Z_DEFLATED, -15, 8, Z_DEFAULT_STRATEGY)
        require(init == Z_OK) { "deflateInit2 failed: $init" }
        try {
            val out = ByteArray((input.size + input.size / 10 + 64).coerceAtLeast(64))
            input.usePinned { inPinned ->
                out.usePinned { outPinned ->
                    stream.next_in = inPinned.addressOf(0)
                    stream.avail_in = input.size.toUInt()
                    stream.next_out = outPinned.addressOf(0)
                    stream.avail_out = out.size.toUInt()
                    val code = deflate(stream.ptr, Z_FINISH)
                    require(code == Z_STREAM_END || code == Z_OK) { "deflate failed: $code" }
                    out.copyOf(out.size - stream.avail_out.toInt())
                }
            }
        } finally {
            deflateEnd(stream.ptr)
        }
    }

    private fun inflateRaw(input: ByteArray, expectedSize: Int): ByteArray = memScoped {
        val stream = alloc<z_stream>()
        val init = inflateInit2(stream.ptr, -15)
        require(init == Z_OK) { "inflateInit2 failed: $init" }
        try {
            var out = ByteArray(expectedSize.coerceAtLeast(input.size * 2).coerceAtLeast(64))
            var written = 0
            input.usePinned { inPinned ->
                stream.next_in = inPinned.addressOf(0)
                stream.avail_in = input.size.toUInt()
                while (true) {
                    if (written >= out.size) {
                        out = out.copyOf(out.size * 2)
                    }
                    val space = out.size - written
                    var done = false
                    out.usePinned { outPinned ->
                        stream.next_out = outPinned.addressOf(written)
                        stream.avail_out = space.toUInt()
                        val code = inflate(stream.ptr, Z_NO_FLUSH)
                        written = out.size - stream.avail_out.toInt()
                        when (code) {
                            Z_STREAM_END -> done = true
                            Z_OK -> Unit
                            else -> error("inflate failed: $code")
                        }
                    }
                    if (done) break
                    if (stream.avail_in.toInt() == 0 && stream.avail_out.toInt() > 0) break
                }
            }
            out.copyOf(min(written, out.size))
        } finally {
            inflateEnd(stream.ptr)
        }
    }

    private fun crc32(data: ByteArray): Long {
        var crc = 0xFFFFFFFFuL
        for (b in data) {
            crc = crc xor (b.toUByte().toULong())
            repeat(8) {
                crc = if ((crc and 1uL) != 0uL) (crc shr 1) xor 0xEDB88320uL else crc shr 1
            }
        }
        return (crc xor 0xFFFFFFFFuL).toLong() and 0xFFFFFFFFL
    }

    private fun u16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xff) or ((bytes[offset + 1].toInt() and 0xff) shl 8)

    private fun u32(bytes: ByteArray, offset: Int): Long =
        (u16(bytes, offset).toLong() and 0xffff) or
            ((u16(bytes, offset + 2).toLong() and 0xffff) shl 16)

    private fun putU16(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value and 0xff).toByte()
        bytes[offset + 1] = ((value shr 8) and 0xff).toByte()
    }

    private fun putU32(bytes: ByteArray, offset: Int, value: Long) {
        putU16(bytes, offset, (value and 0xffff).toInt())
        putU16(bytes, offset + 2, ((value shr 16) and 0xffff).toInt())
    }
}
