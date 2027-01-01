package com.kylecorry.trail_sense.shared.data

import android.graphics.Bitmap
import android.util.Size
import com.kylecorry.andromeda.bitmaps.FloatBitmap
import com.kylecorry.luna.cache.MemoryLRUCache
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

/** An image where every value is different, which records the regions read from it */
internal class FakeDataImageReader(
    imageWidth: Int,
    imageHeight: Int,
    override val channels: Int = 2,
    private val isReadable: Boolean = true
) : DataImageReader {
    val regions = mutableListOf<PixelRect>()

    // WHY: Android classes are stubs in unit tests, so a size can't be constructed
    private val size = mock<Size>(stubOnly = true) {
        on { width } doReturn imageWidth
        on { height } doReturn imageHeight
    }

    override fun getSize(): Size = size

    override suspend fun getRegion(rect: PixelRect, config: Bitmap.Config): Pair<FloatBitmap, Boolean>? {
        regions.add(rect)
        if (!isReadable) {
            return null
        }
        val bitmap = FloatBitmap(rect.width, rect.height, channels)
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                for (channel in 0 until channels) {
                    bitmap.set(x, y, channel, (rect.top + y) * 1000f + (rect.left + x) * 10f + channel)
                }
            }
        }
        return bitmap to true
    }
}

class BlockCachedDataImageReaderTest {

    private fun cached(reader: DataImageReader): BlockCachedDataImageReader {
        return BlockCachedDataImageReader(reader, "image", MemoryLRUCache(10), Mutex(), 16)
    }

    @Test
    fun `reads each block once`() = runBlocking<Unit> {
        val reader = FakeDataImageReader(40, 50)
        val cached = cached(reader)

        cached.getRegion(PixelRect(2, 2, 5, 5))
        cached.getRegion(PixelRect(8, 8, 12, 12))
        cached.getRegion(PixelRect(10, 10, 20, 12))

        assertEquals(listOf(PixelRect(0, 0, 16, 16), PixelRect(16, 0, 32, 16)), reader.regions)
    }

    @Test
    fun `returns null when the image cannot be read`() = runBlocking<Unit> {
        val cached = cached(FakeDataImageReader(40, 50, isReadable = false))

        assertNull(cached.getRegion(PixelRect(2, 2, 5, 5)))
    }
}
