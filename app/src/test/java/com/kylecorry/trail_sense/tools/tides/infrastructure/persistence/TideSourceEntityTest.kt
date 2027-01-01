package com.kylecorry.trail_sense.tools.tides.infrastructure.persistence

import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.tides.domain.TideEstimator
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.time.Duration
import java.time.ZonedDateTime

internal class TideSourceEntityTest {

    @ParameterizedTest
    @MethodSource("rows")
    fun `restores a tide source from its stored fields`(entity: TideSourceEntity, tides: List<Tide>, expected: TideEstimator) {
        assertEquals(expected, entity.toTideSource(tides).estimator)
    }

    @ParameterizedTest
    @MethodSource("sources")
    fun `a tide source survives a database round trip`(estimator: TideEstimator) {
        val source = TideSource(1, tides, "Name", isVisible = false, estimator = estimator)

        assertEquals(source, TideSourceEntity.from(source).toTideSource(tides))
    }

    companion object {
        private const val CLOCK = 1L
        private const val LUNITIDAL = 2L
        private const val MODEL = 4L
        private val interval = Duration.ofHours(3)
        private val location = Coordinate(1.0, 2.0)
        private val tides = listOf(Tide(ZonedDateTime.parse("2024-06-20T02:14:00Z"), true, 1f))
        private val noTides = emptyList<Tide>()

        private fun row(
            type: Long,
            isSemidiurnal: Boolean = true,
            interval: Duration? = null,
            isUtc: Boolean = false,
            hasLocation: Boolean = true
        ): TideSourceEntity {
            return TideSourceEntity(
                1,
                null,
                location.latitude.takeIf { hasLocation },
                location.longitude.takeIf { hasLocation },
                isSemidiurnal,
                true,
                type,
                interval,
                isUtc
            )
        }

        @JvmStatic
        fun rows() = listOf(
            Arguments.of(row(MODEL), noTides, TideEstimator.Model(location)),
            Arguments.of(row(MODEL, hasLocation = false), noTides, TideEstimator.Model()),
            Arguments.of(row(CLOCK, isSemidiurnal = false), tides, TideEstimator.Clock(location, false)),
            Arguments.of(row(100), tides, TideEstimator.Clock(location)),
            Arguments.of(row(LUNITIDAL, isUtc = true), tides, TideEstimator.LunitidalAutomatic(location)),
            Arguments.of(
                row(LUNITIDAL, interval = interval),
                noTides,
                TideEstimator.LunitidalLocal(interval, location)
            ),
            Arguments.of(
                row(LUNITIDAL, interval = interval, isUtc = true),
                noTides,
                TideEstimator.LunitidalUtc(interval, location)
            ),
            Arguments.of(
                row(LUNITIDAL, interval = interval, hasLocation = false),
                noTides,
                TideEstimator.LunitidalUtc(interval)
            ),
            // Diurnal lunitidal from older versions
            Arguments.of(
                row(LUNITIDAL, isSemidiurnal = false, interval = interval),
                tides,
                TideEstimator.Clock(location, false)
            ),
            Arguments.of(
                row(LUNITIDAL, isSemidiurnal = false, interval = interval),
                noTides,
                TideEstimator.LunitidalLocal(interval, location)
            )
        )

        @JvmStatic
        fun sources() = listOf(
            TideEstimator.Model(location, isSemidiurnal = false),
            TideEstimator.Model(),
            TideEstimator.Clock(location, isSemidiurnal = false),
            TideEstimator.LunitidalAutomatic(location),
            TideEstimator.LunitidalLocal(interval, location),
            TideEstimator.LunitidalUtc(interval)
        )
    }
}
