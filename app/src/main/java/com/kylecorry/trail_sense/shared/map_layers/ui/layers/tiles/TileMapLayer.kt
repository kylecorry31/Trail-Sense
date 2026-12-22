package com.kylecorry.trail_sense.shared.map_layers.ui.layers.tiles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import androidx.core.graphics.BlendModeCompat
import androidx.core.graphics.setBlendMode
import androidx.core.graphics.withMatrix
import androidx.core.graphics.withSave
import com.kylecorry.andromeda.canvas.ICanvasDrawer
import com.kylecorry.andromeda.core.tryOrLog
import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.luna.concurrency.BackgroundTask
import com.kylecorry.luna.time.CoroutineTimer
import com.kylecorry.sol.math.interpolation.Interpolation
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.trail_sense.main.errors.SafeMode
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.concurrency.CustomDispatchers
import com.kylecorry.trail_sense.shared.logging.Logger
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.DefaultMapLayerDefinitions
import com.kylecorry.trail_sense.shared.map_layers.tiles.ImageTile
import com.kylecorry.trail_sense.shared.map_layers.tiles.Tile
import com.kylecorry.trail_sense.shared.map_layers.tiles.TileLoader
import com.kylecorry.trail_sense.shared.map_layers.tiles.TileMath
import com.kylecorry.trail_sense.shared.map_layers.tiles.TileQueue
import com.kylecorry.trail_sense.shared.map_layers.tiles.TileState
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.IAsyncLayer
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.IMapView
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.IMapViewProjection
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.MapLayerParams
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

open class TileMapLayer<T : TileSource>(
    protected val source: T,
    override val layerId: String,
    private var minZoomLevel: Int? = null,
    private val shouldMultiply: Boolean = false,
    override val isTimeDependent: Boolean = false,
    private val refreshInterval: Duration? = null,
    private val refreshBroadcasts: List<String> = emptyList(),
    private val cacheKeys: List<String>? = null
) : IAsyncLayer {
    private val runtimeId = UUID.randomUUID().toString()
    private var _timeOverride: Instant? = null
    private var _renderTime: Instant = Instant.now()
    @Volatile
    override var isLoaded: Boolean = false

    override fun setTime(time: Instant?) {
        _timeOverride = time
        refresh()
    }

    private var loader: TileLoader? = null
    private val queue = TileQueue()
    private val layerPaint = Paint()
    private val tilePaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = true
    }
    private var layerAlpha = 255
    private var tileAlpha = 255
    private val fadeLayerPaint = Paint()
    var multiplyAlpha: Int = 255
        set(value) {
            field = value
            layerPaint.alpha = value
        }
    private var updateListener: (() -> Unit)? = null
    private var zoomOffset: Int = 0
    private val renderMatrix = Matrix()
    private val srcPoints = FloatArray(8)
    private val dstPoints = FloatArray(8)
    private val srcRect = Rect()
    private val destRect = RectF()
    private var settledImages: List<ImageTile>? = null
    private val clipPath = Path()
    protected var layerPreferences: Bundle = Bundle()
    private var featureId: String? = null
    private var wasOverTileLimit = false
    private val visibleTiles = VisibleTileCache(MAX_TILES)
    private var lastDesiredTiles: List<Tile>? = null
    private var renderedProjection: IMapViewProjection? = null
    private val projectedTiles = mutableMapOf<Tile, Array<PixelCoordinate>>()
    private var hasFadingTiles = false
    private var hasOverlappingTiles = false

    private var loadJob: Job? = null
    private val refreshTimer = refreshInterval?.let { CoroutineTimer { refresh() } }

    private val sourceCleanupTask = BackgroundTask {
        source.cleanup()
    }

    private fun onRefreshBroadcastReceived(data: Bundle) {
        refresh()
    }

    fun setZoomOffset(offset: Int) {
        zoomOffset = offset
    }

    fun setMinZoomLevel(level: Int) {
        minZoomLevel = level
    }

    private val blendMode = if (shouldMultiply && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        BlendModeCompat.MULTIPLY
    } else {
        BlendModeCompat.SRC_OVER
    }

    init {
        layerPaint.setBlendMode(blendMode)
    }

    fun getCacheKey(): String? {
        if (cacheKeys == null || layerPreferences.containsKey(MapLayerParams.PARAM_ARGUMENTS)) {
            return null
        }

        val keys = mutableListOf(layerId)
        for (key in cacheKeys) {
            @Suppress("DEPRECATION")
            val preference = layerPreferences.get(key)?.toString() ?: "null"
            keys.add(preference)
        }
        featureId?.let { keys.add(it) }
        return keys.joinToString("-")
    }

    override fun setFeatureFilter(id: String?) {
        featureId = id
        refresh()
    }

    override fun draw(context: Context, drawer: ICanvasDrawer, map: IMapView) {
        if (SafeMode.isEnabled()) {
            isLoaded = true
            return
        }

        renderTiles(context, drawer.canvas, map)
    }

    override fun drawOverlay(context: Context, drawer: ICanvasDrawer, map: IMapView) {
    }

    override fun invalidate() {
    }

    protected fun notifyListeners() {
        updateListener?.invoke()
    }

    override fun onClick(drawer: ICanvasDrawer, map: IMapView, pixel: PixelCoordinate): Boolean {
        return false
    }

    private fun renderTiles(context: Context, canvas: Canvas, map: IMapView) {
        val bounds = map.mapBounds
        val projection = map.mapProjection
        val desiredTiles = visibleTiles.get(bounds, projection.zoom.roundToInt(), zoomOffset)
        if (projection !== renderedProjection || projectedTiles.size > MAX_TILES * 2) {
            projectedTiles.clear()
            renderedProjection = projection
        }
        hasFadingTiles = false
        if (desiredTiles !== lastDesiredTiles) {
            queue.setDesiredTiles(desiredTiles)
            queue.setMapProjection(projection)
            lastDesiredTiles = desiredTiles
        }
        val isBelowMinZoom = (desiredTiles.firstOrNull()?.z ?: 0) < (minZoomLevel ?: 0)
        if (isBelowMinZoom) {
            isLoaded = true
            return
        }
        val images = requestTiles(context, map, desiredTiles)
        if (settledImages !== images) {
            settledImages = images?.takeIf { batch -> batch.all { isReadyToRender(it) } }
        }
        if (images != null && settledImages === images) {
            // WHY: Settled tiles don't overlap, so they can blend directly without a full screen offscreen buffer
            tileAlpha = if (shouldMultiply) multiplyAlpha else layerAlpha
            tilePaint.alpha = tileAlpha
            tilePaint.setBlendMode(blendMode)
            images.forEach { drawImage(it, canvas, projection) }
            return
        }

        tilePaint.setBlendMode(BlendModeCompat.SRC_OVER)
        if (shouldMultiply) {
            val checkpoint = canvas.saveLayer(null, layerPaint)
            try {
                renderUnsettledTiles(desiredTiles, canvas, projection)
            } finally {
                canvas.restoreToCount(checkpoint)
            }
        } else {
            renderUnsettledTiles(desiredTiles, canvas, projection)
        }
    }

    private fun renderUnsettledTiles(desiredTiles: List<Tile>, canvas: Canvas, projection: IMapViewProjection) {
        val tilesToRender = getTilesToRender(desiredTiles)
        val groupOpacity = layerAlpha != 255 && hasOverlappingTiles
        tileAlpha = if (groupOpacity) 255 else layerAlpha
        if (groupOpacity) {
            fadeLayerPaint.alpha = layerAlpha
            canvas.saveLayer(null, fadeLayerPaint)
        }
        tilesToRender.forEach { renderTile ->
            drawImage(renderTile.imageTile, canvas, projection, renderTile.clipTo)
        }
        if (groupOpacity) {
            canvas.restore()
        }
        if (hasFadingTiles) {
            notifyListeners()
        }
    }

    private fun requestTiles(context: Context, map: IMapView, desiredTiles: List<Tile>): List<ImageTile>? {
        val images = if (desiredTiles.size <= MAX_TILES) {
            loader?.loadTiles(
                desiredTiles,
                _renderTime,
                layerPreferences,
                featureId,
                map.isWidget,
                isHighDetailMode = map.isHighDetailMode,
                context = context
            )
        } else null

        if (images !== settledImages || !isLoaded) {
            isLoaded = queue.isEmpty()
            queue.requestLoad()
        }

        // WHY: This runs every frame, so only log when the limit is first exceeded
        val isOverTileLimit = desiredTiles.size > MAX_TILES
        if (isOverTileLimit && !wasOverTileLimit) {
            getAppService<Logger>().debug(
                TAG,
                "Too many tiles to load for $layerId: ${desiredTiles.size} > $MAX_TILES (z${desiredTiles.firstOrNull()?.z})"
            )
        }
        wasOverTileLimit = isOverTileLimit
        return images
    }

    private fun isReadyToRender(image: ImageTile): Boolean {
        return (image.state == TileState.Loaded || image.state == TileState.Empty) && !image.isFadingIn()
    }

    private fun drawImage(
        image: ImageTile,
        canvas: Canvas,
        projection: IMapViewProjection,
        clipTo: Tile? = null
    ) {
        image.withImage { bitmap ->
            bitmap ?: return@withImage
            tryOrLog {
                if (clipTo == null) {
                    renderTile(image, canvas, projection, bitmap)
                } else {
                    renderTileClipped(image, canvas, projection, bitmap, clipTo)
                }
            }
        }
    }

    private fun getTilesToRender(desiredTiles: List<Tile>): List<RenderTile> {
        val toRender = mutableSetOf<RenderTile>()
        hasOverlappingTiles = false
        desiredTiles.forEach { desired ->
            val imageTiles = getTilesToRender(desired)
            hasOverlappingTiles = hasOverlappingTiles || imageTiles.size > 1
            imageTiles.forEach { imageTile ->
                if (imageTile.tile.z < desired.z) {
                    toRender.add(RenderTile(imageTile, desired))
                } else {
                    toRender.add(RenderTile(imageTile))
                }
            }
        }
        return toRender.sortedBy { it.imageTile.tile.z }
    }

    private fun getTilesToRender(desiredTile: Tile): List<ImageTile> {
        val tiles = mutableListOf<ImageTile>()
        val self = loader?.tileCache?.get(desiredTile)
        if (isTileAvailable(self)) {
            tiles.add(self!!)
            if (!self.isFadingIn()) {
                return tiles
            }
        }

        val children = findChildren(desiredTile)
        tiles.addAll(children)
        if (children.size >= 4) {
            return tiles
        }

        val parent = findParent(desiredTile)
        if (parent != null) {
            tiles.add(parent)
        }

        return tiles
    }

    private fun findChildren(tile: Tile): List<ImageTile> {
        return tile.getChildren()
            .mapNotNull { loader?.tileCache?.peek(it) }
            .filter { isTileAvailable(it) }
    }

    private fun findParent(tile: Tile): ImageTile? {
        var parent = tile.getParent()
        while (parent != null) {
            val parentImageTile = loader?.tileCache?.peek(parent)
            if (isTileAvailable(parentImageTile)) {
                return parentImageTile
            }
            parent = parent.getParent()
        }
        return null
    }

    private fun isTileAvailable(tile: ImageTile?): Boolean {
        return tile?.state == TileState.Loaded ||
                tile?.state == TileState.Empty ||
                tile?.state == TileState.Stale ||
                (tile?.state == TileState.Loading && tile.hasImage())
    }

    private fun isTooSmall(
        topLeft: PixelCoordinate,
        topRight: PixelCoordinate,
        bottomLeft: PixelCoordinate,
        bottomRight: PixelCoordinate
    ): Boolean {
        val minSize = 10f
        val width = max(topRight.x, bottomRight.x) - min(topLeft.x, bottomLeft.x)
        val height = max(bottomLeft.y, bottomRight.y) - min(topLeft.y, topRight.y)
        return width < minSize || height < minSize
    }

    private fun isFarOffScreen(
        topLeft: PixelCoordinate,
        topRight: PixelCoordinate,
        bottomLeft: PixelCoordinate,
        bottomRight: PixelCoordinate,
        canvasWidth: Int,
        canvasHeight: Int
    ): Boolean {
        val buffer = canvasHeight.coerceAtLeast(canvasWidth) * 2
        val minX = minOf(topLeft.x, bottomLeft.x)
        val maxX = maxOf(topRight.x, bottomRight.x)
        val minY = minOf(topLeft.y, topRight.y)
        val maxY = maxOf(bottomLeft.y, bottomRight.y)

        return maxX < -buffer ||
                minX > canvasWidth + buffer ||
                maxY < -buffer ||
                minY > canvasHeight + buffer
    }

    private fun renderTile(
        imageTile: ImageTile,
        canvas: Canvas,
        projection: IMapViewProjection,
        bitmap: Bitmap
    ) {
        val tile = imageTile.tile
        val corners = getProjectedCorners(tile, projection)
        val topLeftPixel = corners[0]
        val topRightPixel = corners[1]
        val bottomRightPixel = corners[2]
        val bottomLeftPixel = corners[3]

        if (isTooSmall(topLeftPixel, topRightPixel, bottomLeftPixel, bottomRightPixel)) {
            return
        }

        if (isFarOffScreen(
                topLeftPixel,
                topRightPixel,
                bottomLeftPixel,
                bottomRightPixel,
                canvas.width,
                canvas.height
            )
        ) {
            return
        }

        val borderPixels = TILE_BORDER_PIXELS
        val actualWidth = bitmap.width - 2 * borderPixels
        val actualHeight = bitmap.height - 2 * borderPixels

        srcRect.set(borderPixels, borderPixels, bitmap.width - borderPixels, bitmap.height - borderPixels)
        if (settledImages == null) {
            val fadeAlpha = imageTile.getAlpha()
            tilePaint.alpha = fadeAlpha * tileAlpha / 255
            if (fadeAlpha != 255) {
                hasFadingTiles = true
            }
        }

        val horizontal = topLeftPixel.y == topRightPixel.y && bottomLeftPixel.y == bottomRightPixel.y
        val vertical = topLeftPixel.x == bottomLeftPixel.x && topRightPixel.x == bottomRightPixel.x
        if (horizontal && vertical) {
            destRect.set(topLeftPixel.x, topLeftPixel.y, bottomRightPixel.x, bottomRightPixel.y)
            canvas.drawBitmap(bitmap, srcRect, destRect, tilePaint)
            return
        }

        // WHY: The bitmap has border pixels around the rendered region, so they are cropped off
        srcPoints[0] = 0f
        srcPoints[1] = 0f
        srcPoints[2] = actualWidth.toFloat()
        srcPoints[3] = 0f
        srcPoints[4] = 0f
        srcPoints[5] = actualHeight.toFloat()
        srcPoints[6] = actualWidth.toFloat()
        srcPoints[7] = actualHeight.toFloat()

        dstPoints[0] = topLeftPixel.x
        dstPoints[1] = topLeftPixel.y
        dstPoints[2] = topRightPixel.x
        dstPoints[3] = topRightPixel.y
        dstPoints[4] = bottomLeftPixel.x
        dstPoints[5] = bottomLeftPixel.y
        dstPoints[6] = bottomRightPixel.x
        dstPoints[7] = bottomRightPixel.y

        renderMatrix.reset()
        renderMatrix.setPolyToPoly(srcPoints, 0, dstPoints, 0, 4)

        canvas.withMatrix(renderMatrix) {
            destRect.set(0f, 0f, actualWidth.toFloat(), actualHeight.toFloat())
            drawBitmap(bitmap, srcRect, destRect, tilePaint)
        }
    }

    private fun renderTileClipped(
        imageTile: ImageTile,
        canvas: Canvas,
        projection: IMapViewProjection,
        bitmap: Bitmap,
        clipTile: Tile
    ) {
        val corners = getProjectedCorners(clipTile, projection)
        val clipTopLeft = corners[0]
        val clipTopRight = corners[1]
        val clipBottomRight = corners[2]
        val clipBottomLeft = corners[3]

        canvas.withSave {
            clipPath.rewind()
            clipPath.moveTo(clipTopLeft.x, clipTopLeft.y)
            clipPath.lineTo(clipTopRight.x, clipTopRight.y)
            clipPath.lineTo(clipBottomRight.x, clipBottomRight.y)
            clipPath.lineTo(clipBottomLeft.x, clipBottomLeft.y)
            clipPath.close()
            clipPath(clipPath)
            renderTile(imageTile, this, projection, bitmap)
        }
    }

    private fun getProjectedCorners(
        tile: Tile,
        projection: IMapViewProjection
    ): Array<PixelCoordinate> = projectedTiles.getOrPut(tile) {
        val bounds = tile.getBounds()
        arrayOf(
            projection.toPixels(bounds.northWest),
            projection.toPixels(bounds.northEast),
            projection.toPixels(bounds.southEast),
            projection.toPixels(bounds.southWest)
        )
    }

    override fun setHasUpdateListener(listener: (() -> Unit)?) {
        updateListener = listener
    }

    private fun startLoading() {
        loadJob = CoroutineScope(tileLoadDispatcher).launch {
            while (isActive) {
                queue.awaitWork()
                isLoaded = false
                queue.load(maxConcurrentLoads)
                isLoaded = queue.isEmpty()
            }
        }
    }

    override fun start() {
        loadJob?.cancel()
        isLoaded = false
        refreshTime()
        lastDesiredTiles = null
        loader = TileLoader(
            source,
            queue,
            TILE_BORDER_PIXELS,
            tag = "$layerId-$runtimeId",
            key = getCacheKey()
        ) {
            notifyListeners()
        }
        startLoading()
        refreshBroadcasts.forEach {
            Tools.subscribe(it, this::onRefreshBroadcastReceived)
        }
        refreshInterval?.let { refreshTimer?.interval(it, it) }
    }

    override fun stop() {
        loadJob?.cancel()
        refreshBroadcasts.forEach {
            Tools.unsubscribe(it, this::onRefreshBroadcastReceived)
        }
        refreshTimer?.stop()
        loader?.clearCache()
        loader = null
        settledImages = null
        projectedTiles.clear()
        renderedProjection = null
        queue.clear()
        sourceCleanupTask.start()
    }

    fun refresh() {
        refreshTime()
        source.invalidate()
        loadJob?.cancel()
        queue.clear()
        loader?.invalidateCache()
        isLoaded = false
        if (loader != null) startLoading()
        invalidate()
        notifyListeners()
    }

    fun improveResolution(
        bounds: CoordinateBounds,
        zoom: Int,
        minimumTileCount: Int
    ) {
        var tileCount: Int
        var zoomOffset = -1
        do {
            zoomOffset++
            tileCount = TileMath.getTiles(bounds, zoom + zoomOffset).size
        } while (tileCount < minimumTileCount && zoomOffset < 10)

        setZoomOffset(zoomOffset)
        notifyListeners()
    }

    private fun refreshTime() {
        _renderTime = _timeOverride ?: Instant.now()
    }

    override fun setPreferences(preferences: Bundle) {
        layerPreferences = Bundle(preferences)
        if (shouldMultiply) {
            multiplyAlpha = Interpolation.map(
                preferences.getInt(
                    DefaultMapLayerDefinitions.OPACITY,
                    DefaultMapLayerDefinitions.DEFAULT_OPACITY
                ) / 100f,
                0f,
                1f,
                0f,
                255f,
                shouldClamp = true
            ).toInt()
        } else {
            layerAlpha = Interpolation.map(
                preferences.getInt(
                    DefaultMapLayerDefinitions.OPACITY,
                    DefaultMapLayerDefinitions.DEFAULT_OPACITY
                ) / 100f,
                0f,
                1f,
                0f,
                255f,
                shouldClamp = true
            ).toInt()
        }
    }

    override var percentOpacity: Float = 1f

    private data class RenderTile(
        val imageTile: ImageTile,
        val clipTo: Tile? = null
    )

    companion object {
        const val MAX_TILES = 150
        private const val TAG = "TileMapLayer"
        private const val TILE_BORDER_PIXELS = 2
        private val maxConcurrentLoads = minOf(4, Runtime.getRuntime().availableProcessors())
        private val tileLoadDispatcher = CustomDispatchers.newFixedThreadDispatcher(
            threads = maxConcurrentLoads,
            name = "TileMapLayer"
        )
    }
}
