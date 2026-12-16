package com.kylecorry.trail_sense.shared.data

import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Size
import com.kylecorry.andromeda.bitmaps.FloatBitmap
import com.kylecorry.luna.cache.MemoryLRUCache
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BlockCachedDataImageReaderTest {

    private class FakeReader(private val size: Size, private val isReadable: Boolean = true) : DataImageReader {
        val regions = mutableListOf<Rect>()
        override val channels = 2

        override fun getSize(): Size {
            return size
        }

        override suspend fun getRegion(rect: Rect, config: Bitmap.Config): Pair<FloatBitmap, Boolean>? {
            regions.add(rect)
            if (!isReadable) {
                return null
            }
            val bitmap = FloatBitmap(rect.width(), rect.height(), channels)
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

    private fun cached(reader: DataImageReader): BlockCachedDataImageReader {
        return BlockCachedDataImageReader(reader, "image", MemoryLRUCache(10), Mutex(), 16)
    }

    @Test
    fun readsTheSameValuesAsTheOriginal() = runBlocking {
        val reader = FakeReader(Size(40, 50))
        val cached = cached(reader)
        val regions = listOf(
            Rect(0, 0, 40, 50),
            Rect(3, 4, 9, 10),
            Rect(16, 16, 32, 32),
            Rect(15, 15, 17, 17),
            Rect(30, 45, 40, 50)
        )

        for (region in regions) {
            val expected = reader.getRegion(region)!!.first
            val actual = cached.getRegion(region)!!.first
            assertEquals(expected.width, actual.width)
            assertEquals(expected.height, actual.height)
            assertArrayEquals(expected.data, actual.data, 0f)
        }
    }

    @Test
    fun readsEachBlockOnce() = runBlocking {
        val reader = FakeReader(Size(40, 50))
        val cached = cached(reader)

        cached.getRegion(Rect(2, 2, 5, 5))
        cached.getRegion(Rect(8, 8, 12, 12))
        cached.getRegion(Rect(10, 10, 20, 12))

        assertEquals(listOf(Rect(0, 0, 16, 16), Rect(16, 0, 32, 16)), reader.regions)
    }

    @Test
    fun returnsNullWhenTheImageCannotBeRead() = runBlocking {
        val cached = cached(FakeReader(Size(40, 50), isReadable = false))

        assertNull(cached.getRegion(Rect(2, 2, 5, 5)))
    }
}
