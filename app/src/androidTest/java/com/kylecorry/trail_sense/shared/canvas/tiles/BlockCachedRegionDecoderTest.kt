package com.kylecorry.trail_sense.shared.canvas.tiles

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.util.Size
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class BlockCachedRegionDecoderTest {

    private val size = Size(100, 70)

    private class FakeDecoder(private val isReadable: Boolean = true) : RegionDecoder {
        val regions = CopyOnWriteArrayList<Rect>()
        val bitmaps = CopyOnWriteArrayList<Bitmap>()

        override suspend fun decodeRegionSuspend(sRect: Rect, sampleSize: Int): Bitmap? {
            regions.add(sRect)
            if (!isReadable) {
                return null
            }
            val bitmap = createBitmap(sRect.width() / sampleSize, sRect.height() / sampleSize)
            for (y in 0 until bitmap.height) {
                for (x in 0 until bitmap.width) {
                    bitmap.setPixel(x, y, Color.rgb(sRect.left + x * sampleSize, sRect.top + y * sampleSize, 0))
                }
            }
            bitmaps.add(bitmap)
            return bitmap
        }

        override suspend fun recycleSuspend() = Unit
    }

    private fun cached(decoder: RegionDecoder, maxBytes: Int = 1_000_000): BlockCachedRegionDecoder {
        return BlockCachedRegionDecoder(decoder, size, BitmapBlockCache(maxBytes), 16)
    }

    @Test
    fun decodesTheSamePixelsAsTheOriginal() = runBlocking {
        val cached = cached(FakeDecoder())
        val regions = listOf(
            Rect(0, 0, 100, 70),
            Rect(4, 8, 12, 12),
            Rect(16, 16, 32, 32),
            Rect(12, 12, 20, 20),
            Rect(88, 60, 100, 70)
        )

        for (region in regions) {
            for (sampleSize in listOf(1, 2, 4)) {
                val expected = checkNotNull(FakeDecoder().decodeRegionSuspend(region, sampleSize))
                val actual = checkNotNull(cached.decodeRegionSuspend(region, sampleSize))
                assertTrue("$region at $sampleSize", expected.sameAs(actual))
            }
        }
    }

    @Test
    fun decodesEachBlockOnceWhenLoadedInParallel() = runBlocking {
        val decoder = FakeDecoder()
        val cached = cached(decoder)

        (0 until 20).map {
            async(Dispatchers.Default) { cached.decodeRegionSuspend(Rect(it, 2, it + 8, 10), 1) }
        }.awaitAll()

        assertEquals(setOf(Rect(0, 0, 16, 16), Rect(16, 0, 32, 16)), decoder.regions.toSet())
        assertEquals(2, decoder.regions.size)
    }

    @Test
    fun recyclesTheOldestBlocksWhenFull() = runBlocking {
        val decoder = FakeDecoder()
        val cached = cached(decoder, maxBytes = 16 * 16 * 4 * 2)

        cached.decodeRegionSuspend(Rect(0, 0, 8, 8), 1)
        cached.decodeRegionSuspend(Rect(16, 0, 24, 8), 1)
        cached.decodeRegionSuspend(Rect(0, 0, 8, 8), 1)
        cached.decodeRegionSuspend(Rect(32, 0, 40, 8), 1)

        assertEquals(listOf(false, true, false), decoder.bitmaps.map { it.isRecycled })
    }

    @Test
    fun recyclesItsBlocks() = runBlocking {
        val decoder = FakeDecoder()
        val cached = cached(decoder)

        cached.decodeRegionSuspend(Rect(0, 0, 32, 32), 1)
        cached.recycleSuspend()

        assertEquals(4, decoder.bitmaps.size)
        assertTrue(decoder.bitmaps.all { it.isRecycled })
    }

    @Test
    fun returnsNullWhenTheImageCannotBeDecoded() = runBlocking {
        assertNull(cached(FakeDecoder(isReadable = false)).decodeRegionSuspend(Rect(0, 0, 8, 8), 1))
    }
}
