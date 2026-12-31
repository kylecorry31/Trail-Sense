package com.kylecorry.trail_sense.shared.data

import com.kylecorry.lynx.edgeInt
import com.kylecorry.lynx.forRandom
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
        val left = edgeInt(0 until width)
        val top = edgeInt(0 until height)
        return PixelRect(left, top, edgeInt(left + 1..width), edgeInt(top + 1..height))
    }

    private fun Random.case(): Case {
        val width = edgeInt(1..40)
        val height = edgeInt(1..40)
        return Case(
            width,
            height,
            channels = edgeInt(1..4),
            blockSize = edgeInt(1..16),
            cachedBlocks = edgeInt(1..8),
            regions = List(edgeInt(1..6)) { region(width, height) }
        )
    }

    @Test
    fun `reading through the cache gives the same values as reading the image directly`() {
        forRandom(300) { case() }.holds { case ->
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
