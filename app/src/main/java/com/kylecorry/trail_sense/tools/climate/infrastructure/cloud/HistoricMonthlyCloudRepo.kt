package com.kylecorry.trail_sense.tools.climate.infrastructure.cloud

import android.util.Size
import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.luna.cache.MemoryLRUCache
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.climate.infrastructure.HarmonicClimateModel
import java.time.Month

internal object HistoricMonthlyCloudRepo {

    private val cache = MemoryLRUCache<PixelCoordinate, Map<Month, Float>>(size = 5)

    private val model = HarmonicClimateModel(
        "cloud",
        "CLDTOT",
        Size(576, 361),
        0.5,
        doubleArrayOf(340.5708362776878, 341.592301264454, 783.5478620429648, 975.8995904463354, 1035.704631629948, 2187.601526203568, 1592.7111745638492, 3708.5634627049953, 2575.863117820501),
        doubleArrayOf(0.4531046741092858, 0.3757764902945782, 0.1703694616703181, 0.12255112578471508, 0.10969617122918376, 0.061316153655449526, 0.10171879455447191, 0.028889521956443745, 0.050348615393731894),
        doubleArrayOf(0.5878329714815819, -0.08218876419341098, -0.3594857441676613, 0.07514767448333201, 0.6584441778661111)
    )

    /**
     * @return the mean fraction of the sky covered by cloud (0 to 1) of each month
     */
    suspend fun getMonthlyCloudCover(location: Coordinate): Map<Month, Float> = onIO {
        cache.getOrPut(model.getPixel(location)) {
            val values = model.getMonthlyValues(location)
            Month.entries.associateWith { values[it.ordinal].coerceIn(0f, 1f) }
        }
    }

    suspend fun clearCache() {
        cache.clear()
    }
}
