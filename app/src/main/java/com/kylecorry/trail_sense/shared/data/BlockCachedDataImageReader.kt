package com.kylecorry.trail_sense.shared.data

import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Size
import com.kylecorry.andromeda.bitmaps.FloatBitmap
import com.kylecorry.luna.cache.Cache
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Reads an image in square blocks which are kept in a cache, so nearby regions don't decode the image again.
 * @param id identifies the image within the cache, which can be shared by several images
 * @param decodeLock held while decoding a block, to limit how many images are decoded at the same time
 */
class BlockCachedDataImageReader(
    private val reader: DataImageReader,
    private val id: String,
    private val cache: Cache<BlockKey, Block>,
    private val decodeLock: Mutex,
    private val blockSize: Int = 256
) : DataImageReader {

    data class BlockKey(val id: String, val x: Int, val y: Int)

    class Block(val values: FloatBitmap?, val hasData: Boolean)

    override val channels = reader.channels

    override fun getSize(): Size {
        return reader.getSize()
    }

    override suspend fun getRegion(rect: Rect, config: Bitmap.Config): Pair<FloatBitmap, Boolean>? {
        var output: FloatBitmap? = null
        var hasData = false
        for (blockY in rect.top / blockSize..(rect.bottom - 1) / blockSize) {
            for (blockX in rect.left / blockSize..(rect.right - 1) / blockSize) {
                val block = getBlock(blockX, blockY, config)
                val values = block.values ?: return null
                val region = output ?: FloatBitmap(rect.width(), rect.height(), values.channels).also { output = it }
                copyBlock(values, blockX * blockSize - rect.left, blockY * blockSize - rect.top, region)
                hasData = hasData || block.hasData
            }
        }
        return output?.let { it to hasData }
    }

    private suspend fun getBlock(x: Int, y: Int, config: Bitmap.Config): Block {
        return cache.getOrPut(BlockKey(id, x, y)) {
            val size = getSize()
            val bounds = Rect(
                x * blockSize,
                y * blockSize,
                minOf((x + 1) * blockSize, size.width),
                minOf((y + 1) * blockSize, size.height)
            )
            val region = decodeLock.withLock { reader.getRegion(bounds, config) }
            Block(region?.first, region?.second ?: false)
        }
    }

    private fun copyBlock(block: FloatBitmap, left: Int, top: Int, output: FloatBitmap) {
        val startX = maxOf(left, 0)
        val endX = minOf(left + block.width, output.width)
        for (y in maxOf(top, 0) until minOf(top + block.height, output.height)) {
            val start = ((y - top) * block.width + startX - left) * block.channels
            block.data.copyInto(
                output.data,
                (y * output.width + startX) * output.channels,
                start,
                start + (endX - startX) * block.channels
            )
        }
    }
}
