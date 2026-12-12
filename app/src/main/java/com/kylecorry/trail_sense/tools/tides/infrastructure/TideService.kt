package com.kylecorry.trail_sense.tools.tides.infrastructure

import android.content.Context
import com.kylecorry.luna.cache.MemoryCachedValue
import com.kylecorry.luna.cache.MemoryLRUCache
import com.kylecorry.sol.science.oceanography.TidalHarmonic
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.sensors.LocationSubsystem
import com.kylecorry.trail_sense.tools.tides.domain.TideEstimator
import com.kylecorry.trail_sense.tools.tides.domain.TideLocationKey
import com.kylecorry.trail_sense.tools.tides.domain.TidePredictor
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import com.kylecorry.trail_sense.tools.tides.infrastructure.model.TideModel
import java.time.Duration

class TideService(private val context: Context) {

    private val locationSubsystem by lazy { LocationSubsystem.getInstance(context) }

    private val locationKeyCache = MemoryCachedValue<Coordinate>(duration = Duration.ofSeconds(10))
    private val cache = MemoryLRUCache<Pair<TideSource, Coordinate?>, TidePredictor>(100)

    suspend fun getPredictor(source: TideSource): TidePredictor {
        // WHY: Automatic nearby tides use the current location because it is not stored in the source
        val key = source to if (source.isAutomaticNearbyTide) {
            locationKeyCache.getOrPut { TideLocationKey.of(locationSubsystem.location) }
        } else {
            null
        }
        return cache.getOrPut(key) {
            TidePredictor(source, getHarmonics(source))
        }
    }

    private suspend fun getHarmonics(source: TideSource): List<TidalHarmonic> {
        val estimator = source.estimator as? TideEstimator.Model ?: return emptyList()
        val location = estimator.location ?: locationSubsystem.location
        return TideModel.getHarmonics(location)?.harmonics ?: emptyList()
    }
}
