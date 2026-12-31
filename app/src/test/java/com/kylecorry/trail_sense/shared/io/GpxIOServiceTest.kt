package com.kylecorry.trail_sense.shared.io

import android.net.Uri
import com.kylecorry.andromeda.gpx.GPXData
import com.kylecorry.andromeda.gpx.GPXWaypoint
import com.kylecorry.luna.result.Result
import com.kylecorry.sol.units.Coordinate
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class GpxIOServiceTest {

    private val uri = mock<Uri>()
    private val data = GPXData(
        listOf(GPXWaypoint(Coordinate(42.5, -72.25), elevation = 100f)),
        emptyList(),
        emptyList()
    )

    @Test
    fun exportWritesToTheFileStream() = runBlocking<Unit> {
        var isClosed = false
        val stream = object : ByteArrayOutputStream() {
            override fun close() {
                isClosed = true
            }
        }

        assertTrue(export(stream))

        val gpx = stream.toString()
        assertTrue(gpx.contains("creator=\"Trail Sense\""))
        assertTrue(gpx.contains("<wpt lat=\"42.5\" lon=\"-72.25\"><ele>100.0</ele></wpt>"))
        assertTrue(gpx.endsWith("</gpx>"))
        assertTrue(isClosed)
    }

    @Test
    fun exportFailsWhenTheFileCannotBeOpened() = runBlocking<Unit> {
        assertFalse(export(null))
    }

    @Test
    fun exportFailsWhenTheFileCannotBeWritten() = runBlocking<Unit> {
        val stream = object : OutputStream() {
            override fun write(b: Int) {
                throw IOException("No space left on device")
            }
        }

        assertFalse(export(stream))
    }

    @Test
    fun exportFailsWhenNoFileIsChosen() = runBlocking<Unit> {
        val service = GpxIOService(FakeUriPicker(null), FakeUriService(ByteArrayOutputStream()))

        assertFalse(service.export(data, "paths.gpx"))
    }

    private suspend fun export(stream: OutputStream?): Boolean {
        return GpxIOService(FakeUriPicker(uri), FakeUriService(stream)).export(data, "paths.gpx")
    }

    private class FakeUriPicker(private val uri: Uri?) : UriPicker {
        override suspend fun open(
            types: List<String>,
            requirePersistentAccess: Boolean
        ): Result<Uri, UriPickerError> = Result.Err(UriPickerError.Cancelled)

        override suspend fun create(filename: String, type: String): Uri? = uri
    }

    private class FakeUriService(private val stream: OutputStream?) : UriService {
        override suspend fun write(uri: Uri, data: String): Boolean {
            error("The file should be streamed")
        }

        override suspend fun outputStream(uri: Uri): OutputStream? = stream

        override suspend fun read(uri: Uri): String? = null

        override suspend fun inputStream(uri: Uri): InputStream? = null
    }
}
