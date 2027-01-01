package com.kylecorry.trail_sense.shared.andromeda_temp

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

class ByteRangeReaderTest {

    @TempDir
    lateinit var directory: File

    private val bytes = ByteArray(100) { it.toByte() }

    private fun file(): File {
        return File(directory, "data.bin").also { it.writeBytes(bytes) }
    }

    @Test
    fun `reads ranges of a file`() = runBlocking {
        ByteRangeReader.fromFile(file()).use { reader ->
            assertArrayEquals(bytes.copyOfRange(10, 15), reader.read(10, 5))
            assertArrayEquals(bytes.copyOfRange(0, 100), reader.read(0, 100))
            assertArrayEquals(ByteArray(0), reader.read(100, 0))
        }
    }

    @Test
    fun `throws past the end of a file`() {
        ByteRangeReader.fromFile(file()).use { reader ->
            assertThrows(EOFException::class.java) { runBlocking { reader.read(98, 5) } }
            assertThrows(EOFException::class.java) { runBlocking { reader.read(-1, 5) } }
        }
    }

    @Test
    fun `reads ranges of bytes`() {
        val reader = ByteRangeReader.fromBytes(bytes)
        assertArrayEquals(bytes.copyOfRange(90, 100), runBlocking { reader.read(90, 10) })
        assertThrows(EOFException::class.java) { runBlocking { reader.read(95, 10) } }
    }

    @Test
    fun `reads a file that starts part way through the channel`() {
        // Like an asset inside an APK, where the file is a piece of a larger one
        val reader = ChannelByteRangeReader {
            val file = RandomAccessFile(file(), "r")
            ChannelByteRangeReader.OpenChannel(file.channel, 20, 30, file)
        }
        reader.use {
            assertArrayEquals(bytes.copyOfRange(25, 30), runBlocking { it.read(5, 5) })
            assertThrows(EOFException::class.java) { runBlocking { it.read(28, 5) } }
        }
    }

    @Test
    fun `keeps the channel open until closed`() = runBlocking {
        var opens = 0
        var closes = 0
        var lastFile: RandomAccessFile? = null
        val reader = ChannelByteRangeReader {
            opens++
            val file = RandomAccessFile(file(), "r")
            lastFile = file
            ChannelByteRangeReader.OpenChannel(file.channel, 0, file.length(), Closeable {
                closes++
                file.close()
            })
        }

        reader.read(0, 5)
        reader.read(5, 5)
        assertEquals(1, opens)

        // Reading past the end does not close the channel
        assertThrows(EOFException::class.java) { runBlocking { reader.read(99, 5) } }
        reader.read(0, 5)
        assertEquals(1, opens)

        // A failed read of the channel opens it again next time
        lastFile?.close()
        assertThrows(IOException::class.java) { runBlocking { reader.read(0, 5) } }
        reader.read(0, 5)
        assertEquals(2, opens)

        reader.close()
        assertEquals(2, closes)
    }

    @Test
    fun `does not reopen after closing`() = runBlocking {
        var opens = 0
        val reader = ChannelByteRangeReader {
            opens++
            val file = RandomAccessFile(file(), "r")
            ChannelByteRangeReader.OpenChannel(file.channel, 0, file.length(), file)
        }

        reader.read(0, 5)
        reader.close()

        assertThrows(IOException::class.java) { runBlocking { reader.read(0, 5) } }
        assertEquals(1, opens)
    }
}
