package com.kylecorry.trail_sense.tools.packs.infrastructure

import android.net.Uri
import com.kylecorry.luna.result.Result
import com.kylecorry.trail_sense.shared.io.UriPicker
import com.kylecorry.trail_sense.shared.io.UriPickerError
import com.kylecorry.trail_sense.shared.io.UriService
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.mockito.kotlin.mock
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.OutputStream

class LighterPackIOServiceTest {

    @ParameterizedTest
    @ValueSource(strings = ["\n", "\r\n"])
    fun `import skips blank rows`(lineEnding: String) = runBlocking<Unit> {
        val items = import(lineEnding, "", HEADER, "Tent,1", "", ",", " , ", "Stove,2", "", "")

        assertEquals(listOf("Tent", "Stove"), items?.map { it.name })
        assertEquals(listOf(1.0, 2.0), items?.map { it.desiredAmount })
    }

    @ParameterizedTest
    @ValueSource(strings = ["\n", "\r\n"])
    fun `import keeps rows without a name`(lineEnding: String) = runBlocking<Unit> {
        val items = import(lineEnding, HEADER, "Tent,1", ",3")

        assertEquals(listOf("Tent", ""), items?.map { it.name })
        assertEquals(listOf(1.0, 3.0), items?.map { it.desiredAmount })
    }

    @ParameterizedTest
    @ValueSource(strings = ["\n", "\r\n"])
    fun `import returns null when all rows are blank`(lineEnding: String) = runBlocking<Unit> {
        assertNull(import(lineEnding, "", ",", ""))
    }

    private suspend fun import(lineEnding: String, vararg rows: String) =
        LighterPackIOService(
            FakeUriPicker(mock()),
            FakeUriService(rows.joinToString(lineEnding))
        ).import()

    private class FakeUriPicker(private val uri: Uri) : UriPicker {
        override suspend fun open(
            types: List<String>,
            requirePersistentAccess: Boolean
        ): Result<Uri, UriPickerError> = Result.Ok(uri)

        override suspend fun create(filename: String, type: String): Uri = uri
    }

    private class FakeUriService(private val text: String) : UriService {
        override suspend fun write(uri: Uri, data: String): Boolean = false

        override suspend fun outputStream(uri: Uri): OutputStream? = null

        override suspend fun read(uri: Uri): String = text

        override suspend fun inputStream(uri: Uri): InputStream =
            ByteArrayInputStream(text.toByteArray())
    }

    companion object {
        private const val HEADER = "Item Name,qty"
    }
}
