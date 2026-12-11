package com.kylecorry.trail_sense.main

import com.kylecorry.trail_sense.shared.AltitudeCorrection
import com.kylecorry.trail_sense.shared.dem.BuiltInDem
import com.kylecorry.trail_sense.shared.dem.DEM
import com.kylecorry.trail_sense.tools.climate.infrastructure.cloud.HistoricMonthlyCloudRepo
import com.kylecorry.trail_sense.tools.climate.infrastructure.precipitation.HistoricMonthlyPrecipitationRepo
import com.kylecorry.trail_sense.tools.climate.infrastructure.temperatures.HistoricMonthlyTemperatureRangeRepo
import com.kylecorry.trail_sense.tools.climate.infrastructure.wind.HistoricMonthlyWindRepo
import com.kylecorry.trail_sense.tools.map.infrastructure.LandModel
import com.kylecorry.trail_sense.tools.signal_finder.infrastructure.CellTowerModel
import com.kylecorry.trail_sense.tools.tides.infrastructure.model.TideModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object MemoryManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * Frees the caches that would otherwise live as long as the app process. Each is filled again when next needed.
     */
    fun clearCaches() {
        scope.launch {
            DEM.clearCaches()
            BuiltInDem.clearCache()
            AltitudeCorrection.clearCache()
            TideModel.clearCache()
            CellTowerModel.clearCache()
            LandModel.clearCache()
            HistoricMonthlyCloudRepo.clearCache()
            HistoricMonthlyPrecipitationRepo.clearCache()
            HistoricMonthlyTemperatureRangeRepo.clearCache()
            HistoricMonthlyWindRepo.clearCache()
        }
    }
}
