package com.kylecorry.trail_sense.shared.data

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.everySample
import com.kylecorry.luna.cache.MemoryLRUCache
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * Reading parts of an elevation image through a cache of square blocks.
 * Generated: image sizes, block sizes, caches too small to hold every block, and a series of regions
 * read one after another.
 */
class BlockCachedDataImageReaderPropertyTest {

    private data class Case(
        val width: Int,
        val height: Int,
        val channels: Int,
        val blockSize: Int,
        val cachedBlocks: Int,
        val regions: List<PixelRect>
    )

    /** A region inside the image, at least one pixel wide and tall */
    private fun Random.region(width: Int, height: Int): PixelRect {
        val left = edgeCaseInt(0 until width)
        val top = edgeCaseInt(0 until height)
        return PixelRect(left, top, edgeCaseInt(left + 1..width), edgeCaseInt(top + 1..height))
    }

    private fun Random.case(): Case {
        val width = edgeCaseInt(1..40)
        val height = edgeCaseInt(1..40)
        return Case(
            width,
            height,
            channels = edgeCaseInt(1..4),
            blockSize = edgeCaseInt(1..16),
            cachedBlocks = edgeCaseInt(1..8),
            regions = List(edgeCaseInt(1..6)) { region(width, height) }
        )
    }

    @Test
    fun `reading through the cache gives the same values as reading the image directly`() {
        checkThat(everySample { case() }).satisfies { case ->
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
