package com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.features

import android.content.Context
import com.kylecorry.andromeda.canvas.ICanvasDrawer
import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.andromeda.geojson.GeoJsonFeature
import com.kylecorry.sol.math.geometry.Rectangle
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.trail_sense.main.errors.SafeMode
import com.kylecorry.trail_sense.shared.map_layers.MapLayerBackgroundTask
import com.kylecorry.trail_sense.shared.map_layers.MapViewState
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.IMapView
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.IMapViewProjection
import kotlinx.coroutines.CancellationException

abstract class FeatureRenderer : IGeoJsonFeatureRenderer {

    protected var isInvalid = true
    @Volatile
    private var features: List<GeoJsonFeature> = emptyList()
    private var updateListener: (() -> Unit)? = null

    private var backgroundAction: (suspend (context: Context, viewBounds: Rectangle, bounds: CoordinateBounds, mapProjection: IMapViewProjection, features: List<GeoJsonFeature>) -> Unit)? =
        null
    private val taskRunner = MapLayerBackgroundTask()

    @Volatile
    private var viewState: MapViewState? = null

    @Volatile
    private var renderedResolution = 0f

    override fun setFeatures(features: List<GeoJsonFeature>) {
        val filtered = filterFeatures(features)
        if (filtered == this.features) {
            return
        }
        this.features = filtered
        invalidate()
        notifyListeners()
    }

    open fun filterFeatures(features: List<GeoJsonFeature>): List<GeoJsonFeature> {
        return features
    }

    override fun setHasUpdateListener(listener: (() -> Unit)?) {
        updateListener = listener
    }

    protected fun setRunInBackgroundWhenChanged(action: (suspend (context: Context, viewBounds: Rectangle, bounds: CoordinateBounds, mapProjection: IMapViewProjection, features: List<GeoJsonFeature>) -> Unit)?) {
        backgroundAction = action
    }

    abstract fun draw(
        context: Context,
        drawer: ICanvasDrawer,
        map: IMapView,
        features: List<GeoJsonFeature>
    )

    override fun draw(context: Context, drawer: ICanvasDrawer, map: IMapView) {
        if (SafeMode.isEnabled()) {
            return
        }

        draw(context, drawer, map, features)
    }

    override fun onViewChanged(state: MapViewState) {
        viewState = state
        if (features.isNotEmpty()) {
            requestUpdate(state)
        }
    }

    private fun requestUpdate(state: MapViewState) {
        if (backgroundAction == null || SafeMode.isEnabled()) {
            return
        }
        val snapToTiles = state.projection.zoom >= MIN_SNAP_ZOOM
        taskRunner.scheduleUpdate(
            state.context,
            state.viewBounds,
            state.bounds,
            state.projection,
            isInvalid || hasScaleChanged(state.projection, renderedResolution),
            snapToTiles
        ) { context, viewBounds, bounds, projection ->
            isInvalid = false
            renderedResolution = projection.resolutionPixels
            try {
                val renderBounds = if (snapToTiles) getPixelBounds(bounds, projection) else viewBounds
                backgroundAction?.invoke(context, renderBounds, bounds, projection, features)
                updateListener?.invoke()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                e.printStackTrace()
                isInvalid = true
            }
        }
    }

    protected fun hasScaleChanged(projection: IMapViewProjection, previousResolution: Float): Boolean {
        val scaleChange = projection.resolutionPixels / previousResolution
        return scaleChange !in (1 / MAX_SCALE_CHANGE)..MAX_SCALE_CHANGE
    }

    private fun getPixelBounds(bounds: CoordinateBounds, projection: IMapViewProjection): Rectangle {
        val corners = listOf(bounds.northWest, bounds.northEast, bounds.southEast, bounds.southWest)
            .map { projection.toPixels(it) }
        // WHY: Canvas bounds are inverted
        return Rectangle(
            corners.minOf { it.x },
            corners.maxOf { it.y },
            corners.maxOf { it.x },
            corners.minOf { it.y }
        )
    }

    override fun invalidate() {
        isInvalid = true
        viewState?.let { requestUpdate(it) }
    }

    protected fun notifyListeners() {
        updateListener?.invoke()
    }

    override fun onClick(
        drawer: ICanvasDrawer,
        map: IMapView,
        pixel: PixelCoordinate
    ): Boolean {
        return false
    }

    companion object {
        // WHY: Snapped bounds at lower zooms can span more than half the world, which makes the corners wrap around
        private const val MIN_SNAP_ZOOM = 3f
        private const val MAX_SCALE_CHANGE = 1.25f
    }
}
