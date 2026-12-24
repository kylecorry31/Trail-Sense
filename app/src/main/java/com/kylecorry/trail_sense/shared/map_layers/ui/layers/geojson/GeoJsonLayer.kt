package com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson

import android.content.Context
import android.os.Bundle
import com.kylecorry.andromeda.canvas.ICanvasDrawer
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.luna.concurrency.BackgroundTask
import com.kylecorry.andromeda.geojson.GeoJsonFeature
import com.kylecorry.andromeda.geojson.GeoJsonFeatureCollection
import com.kylecorry.luna.time.CoroutineTimer
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.extensions.isClickable
import com.kylecorry.trail_sense.shared.map_layers.MapLayerBackgroundTask
import com.kylecorry.trail_sense.shared.map_layers.MapViewState
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.DefaultMapLayerDefinitions
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.IAsyncLayer
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.IMapView
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.MapLayerParams
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.sources.GeoJsonSource
import com.kylecorry.trail_sense.shared.withId
import com.kylecorry.trail_sense.tools.map.MapToolRegistration
import com.kylecorry.trail_sense.tools.paths.ui.PathBackgroundColor
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException

typealias OnGeoJsonFeatureClickListener = (GeoJsonFeature) -> Unit

open class GeoJsonLayer<T : GeoJsonSource>(
    protected val source: T,
    override val layerId: String,
    private val minZoomLevel: Int? = null,
    private val taskRunner: MapLayerBackgroundTask = MapLayerBackgroundTask(),
    override val isTimeDependent: Boolean = false,
    private val refreshInterval: Duration? = null,
    private val refreshBroadcasts: List<String> = emptyList(),
    lineSimplificationToleranceDp: Float? = null
) : IAsyncLayer {
    val renderer = GeoJsonRenderer()
    @Volatile private var isStopped = false
    private var isInvalid = true

    @Volatile
    private var viewState: MapViewState? = null
    private var updateListener: (() -> Unit)? = null
    private val sourceCleanupTask = BackgroundTask {
        source.cleanup()
    }
    private var onFeatureClick: OnGeoJsonFeatureClickListener? = null
    protected var layerPreferences: Bundle = Bundle()
    private var featureId: String? = null
    private var isWidget = false
    private val refreshTimer = refreshInterval?.let { CoroutineTimer { refresh() } }

    private var _timeOverride: Instant? = null
    private var _renderTime: Instant = Instant.now()
    override var isLoaded: Boolean = false

    override fun setTime(time: Instant?) {
        _timeOverride = time
        refresh()
    }

    protected fun refresh() {
        _renderTime = _timeOverride ?: Instant.now()
        isLoaded = false
        reload()
    }

    private fun reload() {
        isInvalid = true
        viewState?.let { requestUpdate(it) }
    }

    override fun setFeatureFilter(id: String?) {
        featureId = id
        refresh()
    }

    private fun onRefreshBroadcastReceived(data: Bundle): Boolean {
        refresh()
        return true
    }

    init {
        val prefs = DependencyRegistry.get<UserPreferences>()
        renderer.configureLineStringRenderer(
            shouldRenderWithDrawLines = prefs.paths.useFastPathRendering,
            simplificationToleranceDp = lineSimplificationToleranceDp
        )
        renderer.setOnClickListener(this::onClick)
        taskRunner.addTask { context, viewBounds, bounds, projection ->
            isInvalid = false
            val zoomLevel = projection.zoom.roundToInt()
            try {
                isLoaded = false
                if (minZoomLevel != null) {
                    if (zoomLevel < minZoomLevel) {
                        isLoaded = true
                        renderer.setGeoJsonObject(GeoJsonFeatureCollection(emptyList()))
                        return@addTask
                    }
                }

                val params = Bundle().apply {
                    putLong(MapLayerParams.PARAM_TIME, _renderTime.toEpochMilli())
                    putBoolean(MapLayerParams.PARAM_IS_WIDGET, isWidget)
                }
                params.putBundle(MapLayerParams.PARAM_PREFERENCES, layerPreferences)
                featureId?.let { params.putString(MapLayerParams.PARAM_FEATURE_ID, it) }
                val obj =
                    source.load(context, bounds, zoomLevel, params) ?: GeoJsonFeatureCollection(
                        emptyList()
                    )
                if (isStopped) return@addTask
                renderer.setGeoJsonObject(obj)
                isLoaded = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                e.printStackTrace()
                isInvalid = true
            }
        }
    }

    override fun setHasUpdateListener(listener: (() -> Unit)?) {
        updateListener = listener
        renderer.setHasUpdateListener(listener)
    }

    override fun setPreferences(preferences: Bundle) {
        layerPreferences = Bundle(preferences)
        percentOpacity = preferences.getInt(
            DefaultMapLayerDefinitions.OPACITY,
            DefaultMapLayerDefinitions.DEFAULT_OPACITY
        ) / 100f
        if (preferences.containsKey(DefaultMapLayerDefinitions.BACKGROUND_COLOR)) {
            val backgroundColorId =
                preferences.getString(DefaultMapLayerDefinitions.BACKGROUND_COLOR)?.toLongOrNull()
            renderer.configureLineStringRenderer(
                backgroundColor = PathBackgroundColor.entries.withId(backgroundColorId ?: 0)
                    ?: PathBackgroundColor.None,
                backgroundMatchesLineStyle = preferences.getBoolean(
                    DefaultMapLayerDefinitions.BACKGROUND_MATCHES_LINE_STYLE,
                    DefaultMapLayerDefinitions.DEFAULT_BACKGROUND_MATCHES_LINE_STYLE
                )
            )
        }
        if (preferences.containsKey(DefaultMapLayerDefinitions.SHOW_LABELS)) {
            renderer.configureLineStringRenderer(
                shouldRenderLabels = preferences.getBoolean(
                    DefaultMapLayerDefinitions.SHOW_LABELS,
                    true
                )
            )
        }
    }

    override fun draw(
        context: Context,
        drawer: ICanvasDrawer,
        map: IMapView
    ) {
        if (isStopped) return
        isWidget = map.isWidget
        renderer.draw(context, drawer, map)
    }

    override fun onViewChanged(state: MapViewState) {
        viewState = state
        renderer.onViewChanged(state)
        requestUpdate(state)
    }

    private fun requestUpdate(state: MapViewState) {
        if (isStopped) return
        taskRunner.scheduleUpdate(
            state.context,
            state.viewBounds,
            state.bounds,
            state.projection,
            isInvalid
        )
    }

    override fun drawOverlay(
        context: Context,
        drawer: ICanvasDrawer,
        map: IMapView
    ) {
    }

    override fun invalidate() {
        renderer.invalidate()
        reload()
    }

    override fun onClick(
        drawer: ICanvasDrawer,
        map: IMapView,
        pixel: PixelCoordinate
    ): Boolean {
        return renderer.onClick(drawer, map, pixel)
    }

    fun setOnFeatureClickListener(listener: OnGeoJsonFeatureClickListener?) {
        onFeatureClick = listener
    }

    open fun onClick(feature: GeoJsonFeature): Boolean {
        if (onFeatureClick == null || !feature.isClickable()) {
            return false
        }
        onFeatureClick?.invoke(feature)
        return true
    }

    override fun start() {
        isStopped = false
        invalidate()
        Tools.subscribe(
            MapToolRegistration.BROADCAST_GEOJSON_FEATURE_SELECTION_CHANGED,
            this::onSelectionBroadcast
        )
        refreshBroadcasts.forEach {
            Tools.subscribe(it, this::onRefreshBroadcastReceived)
        }
        refreshInterval?.let { refreshTimer?.interval(it, it) }
    }

    override fun stop() {
        isStopped = true
        Tools.unsubscribe(
            MapToolRegistration.BROADCAST_GEOJSON_FEATURE_SELECTION_CHANGED,
            this::onSelectionBroadcast
        )
        refreshBroadcasts.forEach {
            Tools.unsubscribe(it, this::onRefreshBroadcastReceived)
        }
        refreshTimer?.stop()
        taskRunner.stop()
        renderer.clear()
        sourceCleanupTask.start()
        isInvalid = true
        isLoaded = false
    }

    private fun onSelectionBroadcast(bundle: Bundle) {
        val broadcastLayerId =
            bundle.getString(MapToolRegistration.BROADCAST_PARAM_GEOJSON_LAYER_ID)
        if (broadcastLayerId == layerId) {
            val featureId = bundle.getString(MapToolRegistration.BROADCAST_PARAM_GEOJSON_FEATURE_ID)
            renderer.setSelectedFeature(featureId)
        }
    }

    protected fun notifyListeners() {
        updateListener?.invoke()
    }

    override var percentOpacity: Float = 1f
}
