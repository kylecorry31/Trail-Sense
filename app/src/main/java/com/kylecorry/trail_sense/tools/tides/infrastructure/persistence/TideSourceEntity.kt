package com.kylecorry.trail_sense.tools.tides.infrastructure.persistence

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.data.Identifiable
import com.kylecorry.trail_sense.tools.tides.domain.TideEstimator
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import java.time.Duration

@Entity(tableName = "tide_tables")
data class TideSourceEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "_id") override val id: Long,
    @ColumnInfo(name = "name") val name: String?,
    @ColumnInfo(name = "latitude") val latitude: Double?,
    @ColumnInfo(name = "longitude") val longitude: Double?,
    @ColumnInfo(name = "isSemidiurnal") val isSemidiurnal: Boolean,
    @ColumnInfo(name = "isVisible") val isVisible: Boolean,
    @ColumnInfo(name = "estimateType") val estimateType: Long,
    @ColumnInfo(name = "lunitidalInterval") val lunitidalInterval: Duration? = null,
    @ColumnInfo(name = "lunitidalIntervalIsUtc") val lunitidalIntervalIsUtc: Boolean = true
) : Identifiable {

    fun toTideSource(tides: List<Tide>): TideSource {
        val location = if (latitude != null && longitude != null) {
            Coordinate(latitude, longitude)
        } else {
            null
        }
        return TideSource(
            id,
            tides,
            name,
            isVisible,
            estimator = getEstimator(location, tides.isNotEmpty())
        )
    }

    private fun getEstimator(location: Coordinate?, hasTides: Boolean): TideEstimator {
        return when (estimateType) {
            TIDE_MODEL -> TideEstimator.Model(location, isSemidiurnal)
            LUNITIDAL_INTERVAL -> getLunitidalEstimator(location, hasTides)
            else -> TideEstimator.Clock(location, isSemidiurnal)
        }
    }

    private fun getLunitidalEstimator(location: Coordinate?, hasTides: Boolean): TideEstimator {
        // WHY: Older versions saved diurnal lunitidal tides, which were calculated using the tide clock
        if (!isSemidiurnal && hasTides) {
            return TideEstimator.Clock(location, false)
        }
        val interval = lunitidalInterval ?: return TideEstimator.LunitidalAutomatic(location)
        return if (lunitidalIntervalIsUtc || location == null) {
            TideEstimator.LunitidalUtc(interval, location)
        } else {
            TideEstimator.LunitidalLocal(interval, location)
        }
    }

    companion object {
        private const val TIDE_CLOCK = 1L
        private const val LUNITIDAL_INTERVAL = 2L
        private const val TIDE_MODEL = 4L

        fun from(source: TideSource): TideSourceEntity {
            val estimator = source.estimator
            return TideSourceEntity(
                source.id,
                source.name,
                source.location?.latitude,
                source.location?.longitude,
                estimator.isSemidiurnal,
                source.isVisible,
                when (estimator) {
                    is TideEstimator.Model -> TIDE_MODEL
                    is TideEstimator.Clock -> TIDE_CLOCK
                    is TideEstimator.LunitidalAutomatic,
                    is TideEstimator.LunitidalLocal,
                    is TideEstimator.LunitidalUtc -> LUNITIDAL_INTERVAL
                },
                when (estimator) {
                    is TideEstimator.LunitidalLocal -> estimator.interval
                    is TideEstimator.LunitidalUtc -> estimator.interval
                    else -> null
                },
                estimator is TideEstimator.LunitidalUtc
            )
        }
    }

}
