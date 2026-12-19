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
    private var allTilesLoaded = false
    private var visibleTiles: List<Tile>? = null
    private var visibleImages = emptyList<ImageTile>()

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
        visibleTiles = null
        visibleImages = emptyList()
        tileCache.clear()
    }

    fun invalidateCache() {
        visibleTiles = null
        visibleImages = emptyList()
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
    ): List<ImageTile> {
        val inputs = ParamInputs(time, preferences, featureId, isWidget, isHighDetailMode)
        if (visibleTiles == tiles && inputs == lastParamInputs) {
            if (!allTilesLoaded) {
                allTilesLoaded = true
                for (image in visibleImages) {
                    if (image.state != TileState.Loaded && image.state != TileState.Empty) {
                        allTilesLoaded = false
                        tileQueue.enqueue(image)
                    }
                }
            }
            return visibleImages
        }

        val screenCacheSize = (tiles.size * 2).coerceAtLeast(1)
        val cacheSize = if (useLargeTileCache) {
            maxOf(LARGE_LAYER_CACHE_SIZE, screenCacheSize)
        } else {
            screenCacheSize
        }
        // WHY: A pan can insert new tiles before touching still-visible tiles in the LRU.
        val batchCapacity = maxOf(cacheSize, visibleImages.size + tiles.size)
        if (tileCache.maxSize() != batchCapacity) {
            tileCache.resize(batchCapacity)
        }

        val params = getParams(inputs)
        val imageTiles = tileCache.getOrPut(tiles) { tile, key ->
            ImageTile(
                key = key,
                tile = tile,
                shouldFadeIn = !isWidget,
                owner = owner,
                loadFunction = null
            )
        }
        if (batchCapacity > cacheSize) {
            tileCache.resize(cacheSize)
        }
        allTilesLoaded = true
        imageTiles.forEach { imageTile ->
            if (imageTile.state != TileState.Loaded && imageTile.state != TileState.Empty) {
                allTilesLoaded = false
                imageTile.setLoader {
                    loadTile(source, context, imageTile.tile, params)
                }
                tileQueue.enqueue(imageTile)
            }
        }
        visibleImages = imageTiles
        visibleTiles = tiles
        return imageTiles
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
        val fitsTile = existing.width <= tile.size.width && existing.height <= tile.size.height
        if (fitsTile && !hasAlpha && sourceSelector.compactOpaqueTiles) {
            val result = Bitmap.createBitmap(
                existing.width + 2 * padding,
                existing.height + 2 * padding,
                Bitmap.Config.RGB_565
            )
            existing.use {
                val interior = Rect(padding, padding, padding + width, padding + height)
                Canvas(result).drawBitmap(this, null, interior, neighborPaint)
            }
            return result
        }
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

        val borders = BorderPainter()
        tile.withImage { image ->
            neighborOffsets.forEach { (dx, dy) ->
                val neighbor = tileCache.peek(tile.tile.getNeighbor(dx, dy))
                neighbor?.withImage { other ->
                    if (image != null) {
                        borders.draw(image, other, dx, dy)
                    }
                    if (other != null) {
                        borders.draw(other, image, -dx, -dy)
                    }
                }
                if (neighbor == null && image != null && !image.hasAlpha()) {
                    borders.draw(image, null, dx, dy)
                }
            }
        }
    }

    private inner class BorderPainter {
        private val canvas = Canvas()
        private val src = Rect()
        private val dst = Rect()

        fun draw(target: Bitmap, neighbor: Bitmap?, dx: Int, dy: Int) {
            val source = neighbor ?: target
            val p = padding
            dst.set(
                if (dx < 0) 0 else if (dx > 0) target.width - p else p,
                if (dy < 0) 0 else if (dy > 0) target.height - p else p,
                if (dx < 0) p else if (dx > 0) target.width else target.width - p,
                if (dy < 0) p else if (dy > 0) target.height else target.height - p
            )
            canvas.setBitmap(target)
            if (neighbor == null && target.hasAlpha()) {
                canvas.save()
                canvas.clipRect(dst)
                canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                canvas.restore()
                return
            }

            val edge = if (neighbor == null) 1 else p
            val sx = if (neighbor == null) -dx else dx
            val sy = if (neighbor == null) -dy else dy
            src.set(
                if (sx < 0) source.width - p - edge else p,
                if (sy < 0) source.height - p - edge else p,
                if (sx > 0) p + edge else source.width - p,
                if (sy > 0) p + edge else source.height - p
            )
            canvas.drawBitmap(source, src, dst, neighborPaint)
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
