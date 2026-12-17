package com.kylecorry.trail_sense.shared.io

import android.graphics.Color
import android.graphics.Rect
import androidx.core.graphics.createBitmap
import com.kylecorry.trail_sense.shared.canvas.tiles.BitmapRegionDecoderFactory
import com.kylecorry.trail_sense.test_utils.TestUtils.context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class FileSubsystemTest {

    private val path = "file_subsystem_test/image.webp"
    private val files = FileSubsystem.getInstance(context)

    @After
    fun tearDown() {
        files.delete(path)
    }

    @Test
    fun canReplaceAnImageWhileItIsBeingDecoded() = runBlocking {
        saveImage(1000, Color.RED)
        val decoder = checkNotNull(BitmapRegionDecoderFactory.create(context, files.uri(path)))

        saveImage(10, Color.BLUE)

        val original = checkNotNull(decoder.decodeRegion(Rect(900, 900, 1000, 1000), null))
        assertEquals(Color.RED, original.getPixel(50, 50))
        val replaced = checkNotNull(files.bitmap(path))
        assertEquals(10, replaced.width)
        assertEquals(Color.BLUE, replaced.getPixel(5, 5))
        decoder.recycle()
    }

    @Test
    fun canSaveAnImageWhileTempFilesAreCleared() = runBlocking {
        val clearing = launch(Dispatchers.IO) {
            while (isActive) {
                files.clearTemp()
            }
        }

        try {
            repeat(20) {
                saveImage(1000 + it, Color.RED)
                assertEquals(1000 + it, files.bitmap(path)?.width)
            }
        } finally {
            clearing.cancelAndJoin()
        }
    }

    private suspend fun saveImage(size: Int, color: Int) {
        val bitmap = createBitmap(size, size)
        bitmap.eraseColor(color)
        files.save(path, bitmap, 100, true)
    }
}
