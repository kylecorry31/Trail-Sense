package com.kylecorry.trail_sense.tools.signal_finder.infrastructure

import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.shared.ApproximateCoordinate
import com.kylecorry.trail_sense.shared.data.AssetGeoPointFile

object CellTowerModel {

    // WHY: Towers are snapped to a grid of this size, so they can't be more accurate than this resolution
    private const val ACCURACY_RESOLUTION = 0.01

    // WHY: Accounts for errors in the dataset
    private const val ACCURACY_SCALE = 2f

    private val towers = AssetGeoPointFile("cell_towers/cell_towers.tsgeo", "cell_towers")

    fun getAccuracy(towerLocation: Coordinate): Distance {
        return Distance.meters(
            ACCURACY_SCALE * towerLocation.distanceTo(
                Coordinate(
                    towerLocation.latitude,
                    towerLocation.longitude + ACCURACY_RESOLUTION / 2
                )
            )
        )
    }

    suspend fun getTowers(
        bounds: CoordinateBounds,
        count: Int? = null
    ): List<ApproximateCoordinate> = onIO {
        val file = towers.get() ?: return@onIO emptyList()

        var closest = emptyList<ApproximateCoordinate>()
        val east = if (bounds.east < 0 && bounds.west > 0) bounds.east + 360 else bounds.east
        for (cell in file.getCells(bounds.south, bounds.north, bounds.west, east)) {
            val cellTowers = mutableListOf<ApproximateCoordinate>()
            for (i in 0 until cell.size) {
                val location = Coordinate(cell.latitudes[i], cell.longitudes[i])
                if (bounds.contains(location)) {
                    cellTowers.add(ApproximateCoordinate(location.latitude, location.longitude, getAccuracy(location)))
                }
            }
            closest = closestTo(bounds, closest + closestTo(bounds, cellTowers, count), count)
        }
        closest
    }

    suspend fun clearCache() {
        towers.clearCache()
    }

    private fun closestTo(
        bounds: CoordinateBounds,
        towers: List<ApproximateCoordinate>,
        count: Int? = null
    ): List<ApproximateCoordinate> {
        return towers
            .sortedBy { it.coordinate.distanceTo(bounds.center) }
            .take(count ?: Int.MAX_VALUE)
    }

}
