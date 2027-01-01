package com.kylecorry.trail_sense.shared.data

import com.kylecorry.luna.cache.MemoryLRUCache
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.jupiter.api.Test

/**
 * Reading parts of an elevation image through a cache of square blocks.
 * Generated: image sizes, block sizes, caches too small to hold every block, and a series of regions
 * read one after another.
 */
class BlockCachedDataImageReaderPropertyTest {

    private data class ImageRead(
        val width: Int,
        val height: Int,
        val channels: Int,
        val blockSize: Int,
        val cachedBlocks: Int,
        val regions: List<PixelRect>
    )

    /** A region inside the image, at least one pixel wide and tall */
    private fun anyRegion(width: Int, height: Int) = anyValue {
        val left = anyInt(0, width - 1).value
        val top = anyInt(0, height - 1).value
        PixelRect(left, top, anyInt(left + 1, width).value, anyInt(top + 1, height).value)
    }

    private fun anyImageRead() = anyValue {
        val width = anyInt(1, 40).value
        val height = anyInt(1, 40).value
        ImageRead(
            width,
            height,
            channels = anyInt(1, 4).value,
            blockSize = anyInt(1, 16).value,
            cachedBlocks = anyInt(1, 8).value,
            regions = anyList(anyRegion(width, height), 1..6).value
        )
    }

    @Test
    fun `reading through the cache gives the same values as reading the image directly`() {
        checkThat(anyImageRead()).satisfies { case ->
            val image = FakeDataImageReader(case.width, case.height, case.channels)
            val cached = BlockCachedDataImageReader(
                image,
                "image",
                MemoryLRUCache(case.cachedBlocks),
                Mutex(),
                case.blockSize
            )

            runBlocking {
                case.regions.all { region ->
                    val expected = image.getRegion(region)!!.first
                    val actual = cached.getRegion(region)!!.first
                    actual.width == expected.width &&
                            actual.height == expected.height &&
                            actual.data.contentEquals(expected.data)
                }
            }
        }
    }
}
