package com.kylecorry.trail_sense.shared.map_layers.ui.layers

import android.content.Context
import android.os.Bundle
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.andromeda.geojson.GeoJsonFeature
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Bearing
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.shared.map_layers.MapLayerLoader
import com.kylecorry.trail_sense.shared.map_layers.MapViewLayerManager
import com.kylecorry.trail_sense.shared.map_layers.getAttribution
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.DefaultMapLayerDefinitions
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.MapLayerPreferenceRepo

interface IMapView {

    val layerManager: MapViewLayerManager

    /**
     * The current projection of the map. The response should be fixed, so it doesn't change on consumers using it.
     */
    val mapProjection: IMapViewProjection

    var isWidget: Boolean

    val isHighDetailMode: Boolean

    var userLocation: Coordinate

    var userLocationAccuracy: Distance?

    var userAzimuth: Bearing

    /**
     * The resolution in meters per pixel
     */
    var resolutionPixels: Float

    val zoom: Float

    /**
     * The resolution in meters per density pixel
     */
    var resolution: Float

    val layerScale: Float

    var mapCenter: Coordinate

    var mapAzimuth: Float

    /**
     * The rotation of the map from azimuth. Ex. the top of the map doesn't point north
     */
    val mapRotation: Float

    val mapBounds: CoordinateBounds

    /**
     * The height in pixels at the top of the view covered by system UI (ex. the status bar), which
     * overlays should stay clear of.
     */
    val topInset: Int
        get() = 0

    fun setOnGeoJsonFeatureClickListener(listener: ((GeoJsonFeature) -> Unit)?)
}

fun IMapView.toPixel(coordinate: Coordinate): PixelCoordinate {
    return mapProjection.toPixels(coordinate)
}

fun IMapView.toPixel(latitude: Double, longitude: Double): PixelCoordinate {
    return mapProjection.toPixels(latitude, longitude)
}

fun IMapView.toCoordinate(pixel: PixelCoordinate): Coordinate {
    return mapProjection.toCoordinate(pixel)
}

fun IMapView.setLayers(layers: List<ILayer>) {
    layerManager.setLayers(layers)
}

fun IMapView.start() {
    layerManager.start()
}

fun IMapView.stop() {
    layerManager.stop()
}

suspend fun IMapView.setLayersWithPreferences(
    mapId: String,
    layerIds: List<String>,
    additionalLayers: List<ILayer> = emptyList(),
    forceReplaceLayers: Boolean = false,
    layerArguments: Map<String, Bundle> = emptyMap()
) {
    val loader = DependencyRegistry.get<MapLayerLoader>()
    val repo = DependencyRegistry.get<MapLayerPreferenceRepo>()
    val currentLayers = layerManager.getLayers()
    val newLayerIds = layerIds + additionalLayers.map { it.layerId }
    val definitions = loader.getDefinitions()
    val layers = if (!forceReplaceLayers && currentLayers.map { it.layerId } == newLayerIds) {
        currentLayers
    } else {
        layerIds.mapNotNull { id ->
            loader.getLayer(id, definitions)
        } + additionalLayers
    }

    val layerPreferences = repo.getLayerPreferencesBundle(mapId, newLayerIds)
    layerPreferences.forEach { (layerId, bundle) ->
        definitions[layerId]?.preferences?.forEach { preference ->
            if (!bundle.containsKey(preference.id)) {
                bundle.putDefault(preference.id, preference.defaultValue)
            }
        }
        layerArguments[layerId]?.let { bundle.putBundle(MapLayerParams.PARAM_ARGUMENTS, it) }
    }

    val layersToPreference = layers.map { layer ->
        layer to layerPreferences[layer.layerId]
    }
    val actualLayers =
        layersToPreference.filter {
            it.second?.containsKey(DefaultMapLayerDefinitions.ENABLED) == false ||
                    it.second?.getBoolean(DefaultMapLayerDefinitions.ENABLED) != false
        }
    actualLayers.forEach {
        it.second?.let { prefs ->
            it.first.setPreferences(prefs)
            it.first.invalidate()
        }
    }

    setLayers(actualLayers.map { it.first })
}

private fun Bundle.putDefault(key: String, value: Any?) {
    when (value) {
        is Boolean -> putBoolean(key, value)
        is Int -> putInt(key, value)
        is Float -> putFloat(key, value)
        is Long -> putLong(key, value)
        is String -> putString(key, value)
    }
}

fun IMapView.getLayerById(layerId: String): ILayer? {
    return layerManager.getLayers().firstOrNull { it.layerId == layerId }
}

suspend fun IMapView.getAttribution(context: Context): CharSequence? {
    val loader = DependencyRegistry.get<MapLayerLoader>()
    return loader.getAttribution(context, layerManager.getLayers().map { it.layerId })
}
