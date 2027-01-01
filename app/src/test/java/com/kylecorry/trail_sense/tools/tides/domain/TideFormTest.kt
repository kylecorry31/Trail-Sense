package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.DistanceUnits
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.MethodSource
import java.time.Duration
import java.time.ZonedDateTime

internal class TideFormTest {

    @ParameterizedTest
    @MethodSource("missingFields")
    fun `identifies missing tide fields`(form: TideForm, expected: List<TideFormField>) {
        assertEquals(expected, form.getMissingFields())
    }

    @ParameterizedTest
    @MethodSource("savedSources")
    fun `creates a tide source from the form`(form: TideForm, expected: TideEstimator) {
        val source = form.toTideSource(1, isVisible = false, isModelSemidiurnal = false)

        assertEquals(expected, source.estimator)
    }

    @ParameterizedTest
    @MethodSource("estimatedTimes")
    fun `estimates the time of a missing tide`(form: TideForm, minutesAfter: Long?) {
        assertEquals(
            minutesAfter?.let { time.plusMinutes(it) },
            form.estimateTime(form.entries.last(), isModelSemidiurnal = true)
        )
    }

    @ParameterizedTest
    @CsvSource("true, 373", "false, 745")
    fun `estimate time uses the tide models frequency`(isModelSemidiurnal: Boolean, minutesAfter: Long) {
        val form = model.copy(entries = listOf(high, untimed.copy(isHigh = false)))

        val estimate = form.estimateTime(form.entries.last(), isModelSemidiurnal)

        assertEquals(time.plusMinutes(minutesAfter), estimate)
    }

    @Test
    fun `to tide source skips entries without a time`() {
        val form = TideForm(entries = listOf(high, untimed, low))

        val source = form.toTideSource(1, isVisible = true, isModelSemidiurnal = true)

        assertEquals(listOf(Tide(time, true, null), Tide(time, false, null)), source.tides)
    }

    @ParameterizedTest
    @MethodSource("loadedSources")
    fun `fills the form from a tide source`(estimator: TideEstimator, method: TideMethod, intervalSource: LunitidalIntervalSource) {
        val source = TideSource(1, listOf(Tide(time, true, 1f)), estimator = estimator)

        val form = TideForm.from(source, DistanceUnits.Meters)

        assertEquals(method, form.method)
        assertEquals(intervalSource, form.intervalSource)
    }

    companion object {
        private val time = ZonedDateTime.parse("2024-06-20T02:14:00Z")
        private val high = TideFormEntry(true, time, null)
        private val low = TideFormEntry(false, time, null)
        private val untimed = TideFormEntry(true, null, null)
        private val interval = Duration.ofHours(3)
        private val location = Coordinate(1.0, 2.0)

        private val model = TideForm(TideMethod.TideModel)
        private val clock = TideForm(TideMethod.TideClock)
        private val automatic = TideForm(TideMethod.LunitidalInterval, LunitidalIntervalSource.Automatic)
        private val local = TideForm(TideMethod.LunitidalInterval, LunitidalIntervalSource.Local)
        private val utc = TideForm(TideMethod.LunitidalInterval, LunitidalIntervalSource.Utc)

        @JvmStatic
        fun missingFields() = listOf(
            Arguments.of(model, listOf(TideFormField.Location)),
            Arguments.of(model.copy(location = location), emptyList<TideFormField>()),
            Arguments.of(clock, listOf(TideFormField.TideTimes)),
            Arguments.of(clock.copy(entries = listOf(untimed)), listOf(TideFormField.TideTimes)),
            Arguments.of(clock.copy(entries = listOf(low)), emptyList<TideFormField>()),
            Arguments.of(automatic.copy(entries = listOf(low)), listOf(TideFormField.TideTimes)),
            Arguments.of(automatic.copy(entries = listOf(high)), emptyList<TideFormField>()),
            Arguments.of(local, listOf(TideFormField.Interval, TideFormField.Location)),
            Arguments.of(local.copy(interval = interval, location = location), emptyList<TideFormField>()),
            Arguments.of(utc, listOf(TideFormField.Interval)),
            Arguments.of(utc.copy(interval = interval.negated()), emptyList<TideFormField>())
        )

        @JvmStatic
        fun estimatedTimes() = listOf(
            Arguments.of(clock.copy(entries = listOf(untimed)), null),
            Arguments.of(clock.copy(entries = listOf(untimed, untimed.copy(isHigh = false))), null),
            Arguments.of(clock.copy(entries = listOf(high, untimed.copy(isHigh = false))), 373L),
            Arguments.of(clock.copy(entries = listOf(high, untimed.copy())), 745L),
            Arguments.of(clock.copy(isSemidiurnal = false, entries = listOf(high, untimed.copy(isHigh = false))), 745L),
            Arguments.of(
                automatic.copy(isSemidiurnal = false, entries = listOf(high, untimed.copy(isHigh = false))),
                373L
            ),
            Arguments.of(clock.copy(entries = listOf(high, untimed.copy(), untimed.copy(isHigh = false))), 373L)
        )

        @JvmStatic
        fun savedSources() = listOf(
            Arguments.of(
                model.copy(interval = interval, location = location),
                TideEstimator.Model(location, isSemidiurnal = false)
            ),
            Arguments.of(clock.copy(interval = interval), TideEstimator.Clock()),
            Arguments.of(clock.copy(isSemidiurnal = false), TideEstimator.Clock(isSemidiurnal = false)),
            Arguments.of(
                automatic.copy(interval = interval, isSemidiurnal = false),
                TideEstimator.LunitidalAutomatic()
            ),
            Arguments.of(
                local.copy(interval = interval, location = location),
                TideEstimator.LunitidalLocal(interval, location)
            ),
            Arguments.of(utc.copy(interval = interval), TideEstimator.LunitidalUtc(interval))
        )

        @JvmStatic
        fun loadedSources() = listOf(
            Arguments.of(TideEstimator.Model(), TideMethod.TideModel, LunitidalIntervalSource.Automatic),
            Arguments.of(TideEstimator.Clock(), TideMethod.TideClock, LunitidalIntervalSource.Automatic),
            Arguments.of(
                TideEstimator.LunitidalAutomatic(),
                TideMethod.LunitidalInterval,
                LunitidalIntervalSource.Automatic
            ),
            Arguments.of(
                TideEstimator.LunitidalLocal(interval, location),
                TideMethod.LunitidalInterval,
                LunitidalIntervalSource.Local
            ),
            Arguments.of(
                TideEstimator.LunitidalUtc(interval),
                TideMethod.LunitidalInterval,
                LunitidalIntervalSource.Utc
            )
        )
    }
}
