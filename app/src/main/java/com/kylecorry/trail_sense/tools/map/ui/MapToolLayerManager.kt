package com.kylecorry.trail_sense.tools.map.ui

import android.graphics.Color
import android.view.View
import androidx.fragment.app.Fragment
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.geojson.GeoJsonFeature
import com.kylecorry.andromeda.geojson.GeoJsonFeatureCollection
import com.kylecorry.sol.science.geography.Geography
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.shared.extensions.point
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.MapLayerPreferenceRepo
import com.kylecorry.trail_sense.shared.map_layers.ui.IMapLayerManager
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.IMapView
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.ConfigurableGeoJsonLayer
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.getLayerById
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.setLayersWithPreferences
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.start
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.stop
import com.kylecorry.trail_sense.shared.sharing.GeoJsonFeatureClickHandler
import com.kylecorry.trail_sense.tools.map.MapToolRegistration
import com.kylecorry.trail_sense.tools.map.map_layers.MyElevationLayer
import com.kylecorry.trail_sense.tools.map.map_layers.ScaleBarLayer
import com.kylecorry.trail_sense.tools.navigation.map_layers.CompassOverlayLayer
import com.kylecorry.trail_sense.tools.offline_maps.ui.photo_maps.MapDistanceLayer
import com.kylecorry.trail_sense.tools.paths.domain.PathEditState
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import com.kylecorry.trail_sense.tools.paths.infrastructure.PathElevationPrefetcher
import java.time.Instant

class MapToolLayerManager : IMapLayerManager {
    private val selectedPointLayer = ConfigurableGeoJsonLayer()
    private val distanceLayer = MapDistanceLayer().apply { isEnabled = false }
    private var onDistanceChangedCallback: ((Distance) -> Unit)? = null
    private var onDistanceEditStateChanged: ((PathEditState) -> Unit)? = null
    private val elevationPrefetcher = PathElevationPrefetcher()
    private val repo = DependencyRegistry.get<MapLayerPreferenceRepo>()

    private var isRunning = false
    private val runningLock = Any()

    init {
        distanceLayer.onPathChanged = { onDistancePathChange(it) }
        distanceLayer.onPathDragged = { updateDistance(it) }
        distanceLayer.onEditStateChanged = { onDistanceEditStateChanged?.invoke(it) }
    }

    override fun resume(view: IMapView, fragment: Fragment, onLayersChanged: () -> Unit) {
        synchronized(runningLock) {
            isRunning = true
        }
        fragment.inBackground {
            view.setLayersWithPreferences(
                MapToolRegistration.MAP_ID,
                repo.getActiveLayerIds(MapToolRegistration.MAP_ID) +
                        listOf(
                            ScaleBarLayer.LAYER_ID,
                            MyElevationLayer.LAYER_ID,
                            CompassOverlayLayer.LAYER_ID,
                        ),
                listOf(
                    selectedPointLayer,
                    distanceLayer
                )
            )

            (view.getLayerById(CompassOverlayLayer.LAYER_ID) as? CompassOverlayLayer)?.paddingTopDp =
                48f

            view.layerManager.setOnGeoJsonFeatureClickListener { feature ->
                GeoJsonFeatureClickHandler.handleFeatureClick(fragment, feature)
            }

            synchronized(runningLock) {
                if (isRunning) {
                    view.start()

                    if (view is View) {
                        view.invalidate()
                    }
                }
            }

            onLayersChanged()
        }
    }

    override fun pause(view: IMapView) {
        synchronized(runningLock) {
            isRunning = false
            view.stop()
            view.layerManager.setOnGeoJsonFeatureClickListener(null)
        }
    }

    fun onBoundsChanged() {
        distanceLayer.invalidate()
    }

    fun setTime(view: IMapView, time: Instant?) {
        view.layerManager.setTime(time)
    }

    fun setSelectedLocation(location: Coordinate?) {
        if (location == null) {
            selectedPointLayer.setData(GeoJsonFeatureCollection(emptyList()))
        } else {
            val point = GeoJsonFeature.point(
                location,
                strokeColor = Color.WHITE,
                color = Color.BLACK
            )
            selectedPointLayer.setData(point)
        }
    }

    private fun onDistancePathChange(points: List<Coordinate>) {
        elevationPrefetcher.update(
            distanceLayer.getPathPoints().filter { it.elevation == null }.map { it.coordinate }
        )
        updateDistance(points)
    }

    private fun updateDistance(points: List<Coordinate>) {
        val distance = Geography.getPathDistance(points)
        onDistanceChangedCallback?.invoke(distance)
    }

    fun setOnDistanceChangedCallback(callback: ((Distance) -> Unit)?) {
        onDistanceChangedCallback = callback
    }

    fun setOnRouteRequested(listener: ((start: Coordinate?, destination: Coordinate) -> Unit)?) {
        distanceLayer.onRouteRequested = listener
    }

    fun addRoute(start: Coordinate?, route: List<Coordinate>) {
        distanceLayer.addRoute(start, route)
    }

    fun stopDistanceMeasurement() {
        distanceLayer.onRouteRequested = null
        distanceLayer.isEnabled = false
        distanceLayer.clear()
    }

    fun undoLastDistanceMeasurement() {
        distanceLayer.undo()
    }

    fun redoDistanceMeasurement() {
        distanceLayer.redo()
    }

    fun getDistanceEditState(): PathEditState {
        return distanceLayer.editState
    }

    fun setOnDistanceEditStateChangedCallback(callback: ((PathEditState) -> Unit)?) {
        onDistanceEditStateChanged = callback
    }

    fun getDistanceMeasurementPoints(): List<Coordinate> {
        return distanceLayer.getPoints()
    }

    fun getEditedPathPoints(): List<PathPoint> {
        return distanceLayer.getPathPoints()
    }

    fun getDistanceMeasurementElevations(): Map<Coordinate, Float> {
        return elevationPrefetcher.getElevations()
    }

    fun startDistanceMeasurement(initialPoints: List<Coordinate>) {
        distanceLayer.isEnabled = true
        distanceLayer.clear()
        initialPoints.forEach { distanceLayer.add(it) }
    }

    fun startPathEdit(points: List<PathPoint>) {
        distanceLayer.isEnabled = true
        distanceLayer.load(points)
    }

    fun isMeasuringDistance(): Boolean {
        return distanceLayer.isEnabled
    }
}
