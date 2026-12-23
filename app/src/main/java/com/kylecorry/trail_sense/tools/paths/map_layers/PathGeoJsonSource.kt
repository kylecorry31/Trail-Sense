package com.kylecorry.trail_sense.tools.paths.map_layers

import android.content.Context
import android.os.Bundle
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.geojson.GeoJsonFeature
import com.kylecorry.andromeda.geojson.GeoJsonFeatureCollection
import com.kylecorry.andromeda.geojson.GeoJsonObject
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.trail_sense.shared.DistanceUtils.toRelativeDistance
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.Units
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.extensions.lineString
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.sources.GeoJsonSource
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.paths.infrastructure.PathLoader
import com.kylecorry.trail_sense.tools.paths.infrastructure.persistence.PathService
import com.kylecorry.trail_sense.tools.paths.ui.PathBackgroundColor
import com.kylecorry.trail_sense.tools.paths.ui.PathNameFactory
import kotlinx.coroutines.flow.first
import java.time.Duration

class PathGeoJsonSource : GeoJsonSource {
    private val pathService = DependencyRegistry.get<PathService>()
    private val pathLoader = PathLoader(pathService)
    private var paths = emptyList<Path>()
    private var pathsById = emptyMap<Long, Path>()
    private var lastChangeKey = 0
    private var loaded = false

    override suspend fun load(
        context: Context,
        bounds: CoordinateBounds,
        zoom: Int,
        params: Bundle
    ): GeoJsonObject {
        if (pathService.changeKey != lastChangeKey) {
            lastChangeKey = pathService.changeKey
            reload()
        }

        if (paths.isEmpty()) {
            paths = pathService.getPaths().first().filter { it.style.visible }
            pathsById = paths.associateBy { it.id }
        }

        pathLoader.update(paths, bounds, bounds, !loaded)
        loaded = true

        val points = pathLoader.getPointsWithBacktrack(context)
        val nameFactory = PathNameFactory(context)

        return GeoJsonFeatureCollection(points.mapNotNull { (id, waypoints) ->
            val path = pathsById[id] ?: return@mapNotNull null
            GeoJsonFeature.lineString(
                waypoints.map { it.coordinate },
                path.id,
                nameFactory.getName(path),
                path.style.line,
                path.style.color,
                description = getDescription(context, path),
                isClickable = true,
                layerId = SOURCE_ID,
                additionalProperties = mapOf(PROPERTY_PATH_ID to path.id)
            )
        })
    }

    private fun getDescription(context: Context, path: Path): String {
        val formatter = FormatService.getInstance(context)
        val distance = path.metadata.distance
            .convertTo(UserPreferences(context).baseDistanceUnits)
            .toRelativeDistance()
        val duration = path.metadata.getDuration()?.takeIf { it > Duration.ofMinutes(1) }
        return formatter.join(
            formatter.formatDistance(distance, Units.getDecimalPlaces(distance.units), false),
            duration?.let { formatter.formatDuration(it) },
            separator = FormatService.Separator.Dot
        )
    }

    private fun reload() {
        loaded = false
        paths = emptyList()
        pathsById = emptyMap()
    }

    companion object {
        const val SOURCE_ID = "path"
        const val PROPERTY_PATH_ID = "pathId"
        val DEFAULT_BACKGROUND_COLOR = PathBackgroundColor.None
    }
}
