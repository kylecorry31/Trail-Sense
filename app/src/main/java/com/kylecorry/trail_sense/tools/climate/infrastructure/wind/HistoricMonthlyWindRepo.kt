package com.kylecorry.trail_sense.tools.climate.infrastructure.wind

import android.util.Size
import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.luna.cache.MemoryLRUCache
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.climate.infrastructure.HarmonicClimateModel
import java.time.Month

internal object HistoricMonthlyWindRepo {

    private val cache = MemoryLRUCache<PixelCoordinate, Map<Month, Vector2>>(size = 5)

    private val size = Size(576, 361)
    private const val verticalResolutionDegrees = 0.5

    private val east = HarmonicClimateModel(
        "wind",
        "U10M",
        size,
        verticalResolutionDegrees,
        doubleArrayOf(8.830189767383372, 18.74504592296077, 48.599807004030495, 57.911395997141945, 66.09320043531076),
        doubleArrayOf(15.535046239609201, 7.836635940304376, 3.157491025389493, 1.9667355765899026, 1.7164484138049347),
        doubleArrayOf(-3.94351507445179, -0.7449910372784564, 22.61010043867285, -0.3152435951155389, -19.611798456180136)
    )

    private val north = HarmonicClimateModel(
        "wind",
        "V10M",
        size,
        verticalResolutionDegrees,
        doubleArrayOf(10.046955945074934, 17.37363007061447, 39.43779631554618, 64.3080452801269, 85.82256353549502),
        doubleArrayOf(9.671290333402812, 9.459526693563976, 3.6291559227411705, 1.8100459575653072, 1.2609715734211973),
        doubleArrayOf(0.8024507259526522, -1.6114732658468338, -4.848274705685561, 2.037540403441758, 4.918679120734652)
    )

    /**
     * @return the mean 10 m wind of each month in m/s, with x to the east and y to the north
     */
    suspend fun getMonthlyWind(location: Coordinate): Map<Month, Vector2> = onIO {
        cache.getOrPut(east.getPixel(location)) {
            val eastValues = east.getMonthlyValues(location)
            val northValues = north.getMonthlyValues(location)
            Month.entries.associateWith { Vector2(eastValues[it.ordinal], northValues[it.ordinal]) }
        }
    }

    suspend fun clearCache() {
        cache.clear()
    }
}
