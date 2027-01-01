package com.kylecorry.trail_sense.shared.andromeda_temp

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream

internal fun deflate(data: ByteArray): ByteArray {
    val output = ByteArrayOutputStream()
    val deflater = Deflater(Deflater.BEST_SPEED, true)
    try {
        DeflaterOutputStream(output, deflater).use { it.write(data) }
        return output.toByteArray()
    } finally {
        deflater.end()
    }
}

class RawDeflateTest {

    private val original = ByteArray(10_000) { (it % 7).toByte() }

    @Test
    fun `a complete stream can contain zero bytes`() {
        val compressed = deflate(byteArrayOf())
        assertArrayEquals(byteArrayOf(), RawDeflate.inflate(compressed, 0))
    }

    @Test
    fun `missing compressed input is an incomplete stream`() {
        assertThrows(DataFormatException::class.java) { RawDeflate.inflate(byteArrayOf(), 0) }
    }

    @Test
    fun `inflation fails when the output exceeds the byte limit by one`() {
        val compressed = deflate(original)
        val limit = original.size - 1

        assertThrows(DataFormatException::class.java) { RawDeflate.inflate(compressed, limit) }
    }

    @Test
    fun `a truncated compressed stream is rejected`() {
        val compressed = deflate(original)
        val truncated = compressed.copyOf(compressed.size / 2)
        assertThrows(DataFormatException::class.java) { RawDeflate.inflate(truncated, original.size) }
    }
}
