package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.mapsforge

import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.map_layers.tiles.TileMath
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMapService
import com.kylecorry.trail_sense.tools.offline_maps.domain.trail_maps.TrailRouter
import org.mapsforge.core.model.Tag
import org.mapsforge.core.model.Tile
import org.mapsforge.map.datastore.MapDataStore
import org.mapsforge.map.datastore.MultiMapDataStore
import org.mapsforge.map.datastore.Way

class TrailMapPathSnapper {

    /**
     * @param start the point to route from, or null to only snap the destination to the nearest path
     * @param tolerance how close to a path a point must be to snap to it, in meters
     * @return the points after the start, which is only the destination if there is no route
     */
    suspend fun snap(start: Coordinate?, destination: Coordinate, tolerance: Double): List<Coordinate> = onIO {
        val tiles = getTiles(listOfNotNull(start, destination))
        if (tiles.size > MAX_TILES) return@onIO listOf(destination)
        val (roads, trails) = readWalkableWays(tiles).partition { isRoad(it.tags) }
        val router = TrailRouter(getLines(trails), getLines(roads))
        if (start == null) {
            listOf(router.snap(destination, tolerance))
        } else {
            router.route(start, destination, tolerance)
        }
    }

    private suspend fun readWalkableWays(tiles: List<Tile>): List<Way> {
        val maps = MultiMapDataStore(MultiMapDataStore.DataPolicy.DEDUPLICATE)
        try {
            getAppService<OfflineMapService>().getRenderableTrailMaps(null)
                .mapNotNull { MapsforgeAdapter.open(it.mapFile.path) }
                .forEachIndexed { i, map -> maps.addMapDataStore(map, i == 0, i == 0) }
            return tiles.flatMap { readWalkableWays(maps, it) }
        } finally {
            maps.close()
        }
    }

    private fun readWalkableWays(maps: MapDataStore, tile: Tile): List<Way> {
        if (!maps.supportsTile(tile)) return emptyList()
        return maps.readMapData(tile)?.ways.orEmpty().filter { isWalkable(it.tags) }
    }

    private fun getLines(ways: List<Way>): List<List<Coordinate>> {
        return ways.flatMap { way -> way.latLongs.map { line -> line.map { Coordinate(it.latitude, it.longitude) } } }
    }

    private fun getTiles(points: List<Coordinate>): List<Tile> {
        val bounds = TileMath.snapToTiles(CoordinateBounds.from(points), ZOOM, growBy = 1)
        return TileMath.getTiles(bounds, ZOOM).map { Tile(it.x, it.y, it.z.toByte(), TILE_SIZE) }
    }

    companion object {
        private const val ZOOM = 14
        private const val MAX_TILES = 81
        private const val TILE_SIZE = 256

        private val TRAILS = setOf(
            "path", "footway", "track", "bridleway", "steps", "cycleway", "byway", "pedestrian"
        )
        private val ROADS = setOf(
            "living_street", "residential", "service", "unclassified", "road",
            "tertiary", "tertiary_link", "secondary", "secondary_link", "primary", "primary_link"
        )
        private val ALLOWED_FOOT_ACCESS = setOf("yes", "designated", "permissive", "official")
        private val RESTRICTED_ACCESS = setOf("no", "private", "customers", "permit", "restricted")

        internal fun isRoad(tags: List<Tag>): Boolean {
            return tags.none { it.key == "highway" && it.value in TRAILS }
        }

        internal fun isWalkable(tags: List<Tag>): Boolean {
            val values = tags.associate { it.key to it.value }
            val highway = values["highway"]
            // WHY: OpenAndroMaps prefixes its access values, for example foot=ft_yes and access=acc_no.
            val foot = values["foot"]?.removePrefix("ft_")
            val access = values["access"]?.removePrefix("acc_")
            return when {
                highway == null || values["area"] == "yes" -> false
                highway == "service" -> (foot ?: access) != "no"
                foot != null -> foot in ALLOWED_FOOT_ACCESS
                else -> (highway in TRAILS || highway in ROADS) && access !in RESTRICTED_ACCESS
            }
        }
    }
}
