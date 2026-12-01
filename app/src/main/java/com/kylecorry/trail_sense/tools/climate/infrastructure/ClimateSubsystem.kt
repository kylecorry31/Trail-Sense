package com.kylecorry.trail_sense.tools.climate.infrastructure

import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Reading
import com.kylecorry.sol.units.Temperature
import com.kylecorry.trail_sense.tools.climate.infrastructure.cloud.HistoricMonthlyCloudRepo
import com.kylecorry.trail_sense.tools.climate.infrastructure.temperatures.HistoricTemperatureRepo
import com.kylecorry.trail_sense.tools.climate.infrastructure.temperatures.ITemperatureRepo
import com.kylecorry.trail_sense.tools.climate.infrastructure.wind.HistoricMonthlyWindRepo
import java.time.LocalDate
import java.time.ZonedDateTime

class ClimateSubsystem private constructor() : ITemperatureRepo {

    private val temperatureRepo = HistoricTemperatureRepo()
    private val eastWindInterpolator = MonthlyValueInterpolator()
    private val northWindInterpolator = MonthlyValueInterpolator()
    private val cloudInterpolator = MonthlyValueInterpolator()

    override suspend fun getYearlyTemperatures(
        year: Int,
        location: Coordinate
    ): List<Pair<LocalDate, Range<Temperature>>> {
        return temperatureRepo.getYearlyTemperatures(year, location)
    }

    override suspend fun getTemperatures(
        location: Coordinate,
        start: ZonedDateTime,
        end: ZonedDateTime
    ): List<Reading<Temperature>> {
        return temperatureRepo.getTemperatures(location, start, end)
    }

    override suspend fun getTemperature(location: Coordinate, time: ZonedDateTime): Temperature {
        return temperatureRepo.getTemperature(location, time)
    }

    override suspend fun getDailyTemperatureRange(
        location: Coordinate,
        date: LocalDate
    ): Range<Temperature> {
        return temperatureRepo.getDailyTemperatureRange(location, date)
    }

    /**
     * @return the mean 10 m wind of the day in m/s, with x to the east and y to the north
     */
    suspend fun getPrevailingWind(location: Coordinate, date: LocalDate): Vector2 {
        val monthly = HistoricMonthlyWindRepo.getMonthlyWind(location)
        return Vector2(
            eastWindInterpolator.interpolate(date, monthly.mapValues { it.value.x }),
            northWindInterpolator.interpolate(date, monthly.mapValues { it.value.y })
        )
    }

    /**
     * @return the mean fraction of the sky covered by cloud (0 to 1) of the day
     */
    suspend fun getCloudCover(location: Coordinate, date: LocalDate): Float {
        return cloudInterpolator.interpolate(date, HistoricMonthlyCloudRepo.getMonthlyCloudCover(location))
            .coerceIn(0f, 1f)
    }

    companion object {
        private var instance: ClimateSubsystem? = null

        @Synchronized
        fun getInstance(): ClimateSubsystem {
            if (instance == null) {
                instance = ClimateSubsystem()
            }
            return instance!!
        }
    }


}
