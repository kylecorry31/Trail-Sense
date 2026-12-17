package com.kylecorry.trail_sense.shared.map_layers.tiles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.os.Bundle
import com.kylecorry.andromeda.bitmaps.BitmapUtils.use
import com.kylecorry.andromeda.bitmaps.operations.Pad
import com.kylecorry.andromeda.bitmaps.operations.Resize
import com.kylecorry.andromeda.bitmaps.operations.applyOperations
import com.kylecorry.andromeda.core.tryOrLog
import com.kylecorry.andromeda.core.tryOrNothing
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.logging.Logger
import com.kylecorry.trail_sense.shared.map_layers.tiles.infrastructure.persistance.PersistentTileCache
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.MapLayerParams
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.tiles.TileSource
import java.time.Instant

class TileLoader(
    private val source: TileSource,
    private val tileQueue: TileQueue,
    private val padding: Int = 0,
    private val tag: String? = null,
    private val key: String? = null,
    private val updateListener: () -> Unit = {}
) {

    private val owner = tag ?: ""
    private val debugLogs = false
    private val useLargeTileCache = getAppService<UserPreferences>().useLargeTileCache
    private var lastParamInputs: ParamInputs? = null
    private var lastParams = Bundle()

    val tileCache = LayerTileCache(owner, 1)

    private val persistentCache =
        if (key != null) getAppService<PersistentTileCache>() else null
    private val neighborPaint = Paint().apply {
        isFilterBitmap = false
        isAntiAlias = false
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC)
    }
    private val neighborOffsets = listOf(
        -1 to -1,
        0 to -1,
        1 to -1,
        -1 to 0,
        1 to 0,
        -1 to 1,
        0 to 1,
        1 to 1
    )

    init {
        tileQueue.setChangeListener { imageTile ->
            tileCache.onLoadComplete(imageTile)
            tryOrLog {
                populateBorderAndNeighbors(imageTile)
            }
            if (debugLogs) {
                val formatter = getAppService<FormatService>()
                getAppService<Logger>().debug(
                    "TileCache",
                    "Layer cache ($owner): ${formatter.formatFileSize(tileCache.sizeBytes())}, " +
                            "shared cache: ${formatter.formatFileSize(tileCache.sharedSizeBytes())}",
                    writeToFile = false
                )
            }
            updateListener()
        }
    }

    fun clearCache() {
        tileCache.clear()
    }

    fun invalidateCache() {
        tileCache.invalidate()
    }

    fun loadTiles(
        tiles: List<Tile>,
        time: Instant,
        preferences: Bundle = Bundle(),
        featureId: String? = null,
        isWidget: Boolean = false,
        isHighDetailMode: Boolean = false,
        context: Context
    ) {
        val screenCacheSize = (tiles.size * 2).coerceAtLeast(1)
        val cacheSize = if (useLargeTileCache) {
            maxOf(LARGE_LAYER_CACHE_SIZE, screenCacheSize)
        } else {
            screenCacheSize
        }
        if (tileCache.maxSize() != cacheSize) {
            tileCache.resize(cacheSize)
        }

        val params = getParams(ParamInputs(time, preferences, featureId, isWidget, isHighDetailMode))
        val imageTiles = tileCache.getOrPut(tiles) { tile, key ->
            ImageTile(
                key = key,
                tile = tile,
                shouldFadeIn = !isWidget,
                owner = owner,
                loadFunction = {
                    loadTile(source, context, tile, params)
                }
            )
        }
        imageTiles.forEach { imageTile ->
            // WHY: The loader captures the params, so it is replaced every cycle to use the latest ones
            imageTile.setLoader {
                loadTile(source, context, imageTile.tile, params)
            }
        }

        imageTiles.forEach { tileQueue.enqueue(it) }
    }

    private fun getParams(inputs: ParamInputs): Bundle {
        if (inputs == lastParamInputs) {
            return lastParams
        }
        val params = Bundle().apply {
            putLong(MapLayerParams.PARAM_TIME, inputs.time.toEpochMilli())
            putBoolean(MapLayerParams.PARAM_IS_WIDGET, inputs.isWidget)
            putBoolean(MapLayerParams.PARAM_HIGH_DETAIL_MODE, inputs.isHighDetailMode)
            putBundle(MapLayerParams.PARAM_PREFERENCES, Bundle(inputs.preferences))
        }
        inputs.featureId?.let { params.putString(MapLayerParams.PARAM_FEATURE_ID, it) }
        lastParamInputs = inputs
        lastParams = params
        return params
    }

    private suspend fun loadTile(
        sourceSelector: TileSource,
        context: Context,
        tile: Tile,
        params: Bundle
    ): Bitmap? {
        val cacheKey = key
        val existing = if (cacheKey != null && persistentCache != null) {
            try {
                persistentCache.getOrPut(cacheKey, tile) {
                    sourceSelector.loadTile(context, tile, params)
                        ?: throw NoSuchElementException()
                }
            } catch (_: NoSuchElementException) {
                null
            }
        } else {
            sourceSelector.loadTile(context, tile, params)
        }
        existing ?: return null
        val hasAlpha = existing.hasAlpha()
        return existing.applyOperations(
            Resize(
                tile.size,
                exact = false
            ),
            Pad(
                padding,
                if (hasAlpha) Color.TRANSPARENT else Color.WHITE
            )
        ).apply {
            setHasAlpha(hasAlpha)
        }
    }

    private fun populateBorderAndNeighbors(tile: ImageTile) {
        if (padding <= 0) {
            return
        }

        populateBorder(tile.tile)

        neighborOffsets.forEach { (dx, dy) ->
            val neighborTile = tile.tile.getNeighbor(dx, dy)
            populateBorder(neighborTile)
        }
    }

    private fun populateBorder(tile: Tile) {
        if (padding <= 0) {
            return
        }
        tileCache.peek(tile)?.withImage { bitmap ->
            bitmap ?: return@withImage
            tryOrNothing {
                // WHY: Modifies the bitmap under a read lock since a write lock would block the UI until the bitmap loads
                fillNeighborPixels(tile, bitmap)
            }
        }
    }

    private fun fillNeighborPixels(tile: Tile, originalBitmap: Bitmap) {
        val borderSize = padding
        if (borderSize <= 0) {
            return
        }

        val fallback =
            if (originalBitmap.hasAlpha()) null else originalBitmap
        val canvas = Canvas(originalBitmap)
        val w = originalBitmap.width
        val h = originalBitmap.height

        val topTile = tile.getNeighbor(0, -1)
        drawNeighbor(
            canvas,
            topTile,
            borderSize,
            0,
            w,
            borderSize,
            borderSize,
            h - borderSize * 2,
            fallback,
            Rect(borderSize, borderSize, w - borderSize, borderSize + 1)
        )

        val bottomTile = tile.getNeighbor(0, 1)
        drawNeighbor(
            canvas,
            bottomTile,
            borderSize,
            h - borderSize,
            w,
            borderSize,
            borderSize,
            borderSize,
            fallback,
            Rect(borderSize, h - borderSize - 1, w - borderSize, h - borderSize)
        )

        val leftTile = tile.getNeighbor(-1, 0)
        drawNeighbor(
            canvas,
            leftTile,
            0,
            borderSize,
            borderSize,
            h,
            w - borderSize * 2,
            borderSize,
            fallback,
            Rect(borderSize, borderSize, borderSize + 1, h - borderSize)
        )

        val rightTile = tile.getNeighbor(1, 0)
        drawNeighbor(
            canvas,
            rightTile,
            w - borderSize,
            borderSize,
            borderSize,
            h,
            borderSize,
            borderSize,
            fallback,
            Rect(w - borderSize - 1, borderSize, w - borderSize, h - borderSize)
        )

        val topLeftTile = tile.getNeighbor(-1, -1)
        drawNeighbor(
            canvas,
            topLeftTile,
            0,
            0,
            borderSize,
            borderSize,
            w - borderSize * 2,
            h - borderSize * 2,
            fallback,
            Rect(borderSize, borderSize, borderSize + 1, borderSize + 1)
        )

        val topRightTile = tile.getNeighbor(1, -1)
        drawNeighbor(
            canvas,
            topRightTile,
            w - borderSize,
            0,
            borderSize,
            borderSize,
            borderSize,
            h - borderSize * 2,
            fallback,
            Rect(w - borderSize - 1, borderSize, w - borderSize, borderSize + 1)
        )

        val bottomLeftTile = tile.getNeighbor(-1, 1)
        drawNeighbor(
            canvas,
            bottomLeftTile,
            0,
            h - borderSize,
            borderSize,
            borderSize,
            w - borderSize * 2,
            borderSize,
            fallback,
            Rect(borderSize, h - borderSize - 1, borderSize + 1, h - borderSize)
        )

        val bottomRightTile = tile.getNeighbor(1, 1)
        drawNeighbor(
            canvas,
            bottomRightTile,
            w - borderSize,
            h - borderSize,
            borderSize,
            borderSize,
            borderSize,
            borderSize,
            fallback,
            Rect(w - borderSize - 1, h - borderSize - 1, w - borderSize, h - borderSize)
        )
    }

    private fun drawNeighbor(
        canvas: Canvas,
        neighborTile: Tile,
        destX: Int,
        destY: Int,
        destWidth: Int,
        destHeight: Int,
        srcXStart: Int,
        srcYStart: Int,
        fallbackBitmap: Bitmap? = null,
        fallbackSrcRect: Rect? = null
    ) {
        tryOrNothing {
            tileCache.peek(neighborTile)?.withImage { neighborBitmap ->
                if (neighborBitmap == null) {
                    if (fallbackBitmap != null && fallbackSrcRect != null) {
                        val destRect = Rect(
                            destX,
                            destY,
                            destX + destWidth,
                            destY + destHeight
                        )
                        Bitmap.createBitmap(
                            fallbackBitmap,
                            fallbackSrcRect.left,
                            fallbackSrcRect.top,
                            fallbackSrcRect.width(),
                            fallbackSrcRect.height()
                        ).use {
                            canvas.drawBitmap(this, null, destRect, neighborPaint)
                        }
                    }
                    return@withImage
                }
                val srcRect = Rect(
                    srcXStart,
                    srcYStart,
                    srcXStart + destWidth,
                    srcYStart + destHeight
                )

                val destRect = Rect(
                    destX,
                    destY,
                    destX + destWidth,
                    destY + destHeight
                )

                canvas.drawBitmap(
                    neighborBitmap,
                    srcRect,
                    destRect,
                    neighborPaint
                )
            }
        }
    }

    companion object {
        private const val LARGE_LAYER_CACHE_SIZE = 256

    }


    private data class ParamInputs(
        val time: Instant,
        val preferences: Bundle,
        val featureId: String?,
        val isWidget: Boolean,
        val isHighDetailMode: Boolean
    )
}
