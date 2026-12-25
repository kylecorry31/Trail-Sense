package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.science.oceanography.TidalHarmonic
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.science.oceanography.TideConstituent
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.stream.Stream

internal class TidePredictorTest {

    @Test
    fun getKnownHeightTimes() {
        val source = TideSource(
            0, listOf(
                Tide.high(time(10, 1, 0), 3f),
                Tide.low(time(10, 7, 0), 1f),
                Tide.high(time(10, 13, 0)),
                Tide.low(time(10, 19, 0), 1f),
                Tide.high(time(12, 1, 0), 3f)
            )
        )

        val times = TidePredictor(source).getKnownHeightTimes()

        fun isKnown(time: ZonedDateTime) = times.any { time.toInstant() in it }
        assertEquals(true, isKnown(time(10, 1, 0)))
        assertEquals(true, isKnown(time(10, 4, 0)))
        assertEquals(false, isKnown(time(10, 0, 0)))
        assertEquals(false, isKnown(time(10, 10, 0)))
        assertEquals(false, isKnown(time(10, 13, 0)))
        assertEquals(true, isKnown(time(10, 19, 0)))
        assertEquals(false, isKnown(time(11, 10, 0)))
    }

    @Test
    fun getTides() {
        val source = TideSource(
            0, listOf(
                Tide.high(time(10, 1, 42), 3.25f),
                Tide.high(time(10, 14, 0), 2.71f),
                Tide.low(time(10, 19, 27), 0.39f),
                Tide.high(time(11, 14, 56), 2.54f),
                Tide.low(time(11, 20, 20), 0.4f),
            )
        )

        val predictor = TidePredictor(source)

        val tides9 = predictor.getTides(LocalDate.of(2022, 1, 9))
        val tides10 = predictor.getTides(LocalDate.of(2022, 1, 10))
        val tides11 = predictor.getTides(LocalDate.of(2022, 1, 11))
        val tides12 = predictor.getTides(LocalDate.of(2022, 1, 12))

        check(
            tides9,
            listOf(
                Tide.high(time(9, 0, 48), 3.39f),
                Tide.low(time(9, 6, 48), 0.53f),
                Tide.high(time(9, 13, 7), 3.25f),
                Tide.low(time(9, 18, 33), 0.39f),
            ),
            listOf(false, false, false, false)
        )

        check(
            tides10,
            listOf(
                Tide.high(time(10, 1, 42), 3.25f),
                Tide.low(time(10, 8, 23), 0.4f),
                Tide.high(time(10, 14, 0), 2.71f),
                Tide.low(time(10, 19, 27), 0.39f),
            ),
            listOf(true, false, true, true)
        )

        check(
            tides11,
            listOf(
                Tide.high(time(11, 2, 37), 2.54f),
                Tide.low(time(11, 9, 25), 0.39f),
                Tide.high(time(11, 14, 56), 2.54f),
                Tide.low(time(11, 20, 20), 0.4f),
            ),
            listOf(false, false, true, true)
        )

        check(
            tides12,
            listOf(
                Tide.high(time(12, 3, 37), 3.07f),
                Tide.low(time(12, 10, 11), 0.56f),
                Tide.high(time(12, 15, 56), 3.25f),
                Tide.low(time(12, 21, 11), 0.36f),
            ),
            listOf(false, false, false, false)
        )
    }

    @Test
    fun getTidesReturnsTheEnteredTimesExactly() {
        val entered = listOf(
            Tide(time(10, 7, 34), true, null),
            Tide(time(10, 13, 47), false, 0.4f),
            Tide(time(10, 19, 58), true, 3.1f),
        )
        val predictor = TidePredictor(TideSource(0, entered))

        val tides = predictor.getTides(LocalDate.of(2022, 1, 10))

        entered.forEach { enteredTide ->
            val tide = tides.single { it.isHigh == enteredTide.isHigh && it.time == enteredTide.time }
            assertNotNull(tide.height)
            enteredTide.height?.let { assertEquals(it, tide.height!!, 0.0001f) }
        }
    }

    @ParameterizedTest
    @MethodSource("predictionSources")
    fun getDailyTideDataHasPredictions(source: TideSource, harmonics: List<TidalHarmonic>, expected: Boolean) {
        val data = TidePredictor(source, harmonics).getDailyTideData(LocalDate.of(2022, 1, 10))

        assertEquals(expected, data.hasPredictions)
    }

    @Test
    fun getPhase() {
        val source = TideSource(
            0, listOf(
                Tide.low(time(10, 8, 0), 0f),
                Tide.high(time(10, 14, 0), 1f)
            )
        )
        val predictor = TidePredictor(source)

        assertEquals(180f, predictor.getPhase(time(10, 8, 0))!!, 5f)
        assertEquals(270f, predictor.getPhase(time(10, 11, 0))!!, 5f)
        assertEquals(359f, predictor.getPhase(time(10, 13, 58))!!, 5f)
        assertEquals(0f, predictor.getPhase(time(10, 14, 0))!!, 5f)
        assertEquals(90f, predictor.getPhase(time(10, 17, 0))!!, 5f)
    }

    @Test
    fun getPhaseBetweenMidnightAndFirstTideUsesPreviousDaysTide() {
        val source = TideSource(
            0, listOf(
                Tide.high(time(10, 14, 0), 2.71f),
                Tide.low(time(10, 19, 27), 0.39f),
                Tide.high(time(11, 14, 56), 2.54f),
            )
        )

        val phase = TidePredictor(source).getPhase(time(11, 0, 30))

        assertNotNull(phase)
    }

    @Suppress("UNCHECKED_CAST")
    @Test
    fun testRealWorldAccuracyHighLow() {
        val testData = provideTides()
        for (data in testData) {
            val references = data[0] as List<Tide>
            val dates = data[1] as List<LocalDate>
            val expected = data[2] as List<Tide>
            val isSemidiurnal = data[3] as Boolean
            val source = TideSource(
                0,
                references.map { toMeters(it) },
                estimator = TideEstimator.Clock(isSemidiurnal = isSemidiurnal)
            )
            val predictor = TidePredictor(source)
            val actual = mutableListOf<Tide>()
            for (date in dates) {
                actual.addAll(
                    predictor.getTides(
                        date,
                        references.firstOrNull()?.time?.zone ?: ZoneId.systemDefault()
                    )
                )
            }
            check(actual, expected.map { toMeters(it) }, expected.map { false })
        }
    }

    companion object {
        @JvmStatic
        fun predictionSources(): List<Arguments> {
            val model = TideSource(0, emptyList(), estimator = TideEstimator.Model(Coordinate(1.0, 2.0)))
            val harmonics = listOf(TidalHarmonic(TideConstituent.M2, 1f, 0f))
            val table = listOf(Tide.high(time(10, 1, 42), 3.25f))
            return listOf(
                Arguments.of(model, emptyList<TidalHarmonic>(), false),
                Arguments.of(model, harmonics, true),
                Arguments.of(model.copy(tides = table), emptyList<TidalHarmonic>(), true)
            )
        }

        @JvmStatic
        fun provideTides(): Stream<List<Any>> {

            val maineJune1 = listOf(
                tide(2022, 6, 1, 0, 28, true, 11.24f),
                tide(2022, 6, 1, 6, 57, false, 0.26f),
                tide(2022, 6, 1, 13, 6, true, 10.02f),
                tide(2022, 6, 1, 19, 2, false, 1.74f),
            )

            val maineJune2 = listOf(
                tide(2022, 6, 2, 1, 6, true, 11.05f),
                tide(2022, 6, 2, 7, 35, false, 0.47f),
                tide(2022, 6, 2, 13, 44, true, 9.85f),
                tide(2022, 6, 2, 19, 40, false, 1.93f),
            )

            val maineJune3 = listOf(
                tide(2022, 6, 3, 1, 45, true, 10.84f),
                tide(2022, 6, 3, 8, 14, false, 0.69f),
                tide(2022, 6, 3, 14, 24, true, 9.7f),
                tide(2022, 6, 3, 20, 20, false, 2.08f),
            )

            val maineJune4 = listOf(
                tide(2022, 6, 4, 2, 25, true, 10.62f),
                tide(2022, 6, 4, 8, 54, false, 0.87f),
                tide(2022, 6, 4, 15, 5, true, 9.59f),
                tide(2022, 6, 4, 21, 3, false, 2.18f),
            )

            val maineAug1 = listOf(
                tide(2022, 8, 1, 1, 33, true, 11.12f),
                tide(2022, 8, 1, 7, 54, false, 0.36f),
                tide(2022, 8, 1, 14, 3, true, 10.48f),
                tide(2022, 8, 1, 20, 6, false, 1.24f),
            )

            val maineAug2 = listOf(
                tide(2022, 8, 2, 2, 11, true, 10.99f),
                tide(2022, 8, 2, 8, 30, false, 0.42f),
                tide(2022, 8, 2, 14, 40, true, 10.66f),
                tide(2022, 8, 2, 20, 48, false, 1.12f),
            )

            val maineAug3 = listOf(
                tide(2022, 8, 3, 2, 53, true, 10.79f),
                tide(2022, 8, 3, 9, 9, false, 0.52f),
                tide(2022, 8, 3, 15, 21, true, 10.84f),
                tide(2022, 8, 3, 21, 33, false, 0.99f),
            )

            val maineDec31Low = tide(2022, 12, 31, 23, 56, false, 0.69f)

            val maineJan1 = listOf(
                tide(2023, 1, 1, 6, 14, true, 10.95f),
                tide(2023, 1, 1, 12, 39, false, 0.43f),
                tide(2023, 1, 1, 18, 48, true, 9.934f),
            )

            val maineJan2 = listOf(
                tide(2023, 1, 2, 0, 54, false, 0.95f),
                tide(2023, 1, 2, 7, 9, true, 11f),
                tide(2023, 1, 2, 13, 37, false, 0.27f),
                tide(2023, 1, 2, 19, 47, true, 9.83f),
            )

            val maineJune = maineJune1 + maineJune2 + maineJune3 + maineJune4
            val maineAug = maineAug1 + maineAug2 + maineAug3
            val maineJan = maineJan1 + maineJan2


            val laJune1 = listOf(
                tide(2022, 6, 1, 10, 54, true, 1.34f),
                tide(2022, 6, 1, 22, 59, false, 0.13f),
            )

            val laJune2 = listOf(
                tide(2022, 6, 2, 11, 37, true, 1.32f),
                tide(2022, 6, 2, 23, 41, false, 0.16f),
            )

            val laJune3 = listOf(
                tide(2022, 6, 3, 12, 54, true, 1.28f),
            )

            val laJune4 = listOf(
                tide(2022, 6, 4, 0, 22, false, 0.2f),
                tide(2022, 6, 4, 13, 10, true, 1.24f),
            )

            val laAug1 = listOf(
                tide(2022, 8, 1, 12, 26, true, 0.75f),
                tide(2022, 8, 1, 23, 16, false, 0.23f),
            )

            val laAug2 = listOf(
                tide(2022, 8, 2, 12, 28, true, 0.62f),
                tide(2022, 8, 2, 21, 36, false, 0.34f),
            )

            val laAug3 = listOf(
                tide(2022, 8, 3, 6, 19, true, 0.52f),
                tide(2022, 8, 3, 19, 48, false, 0.39f),
            )

            val laJan1 = listOf(
                tide(2023, 1, 1, 5, 32, false, -0.28f),
                tide(2023, 1, 1, 18, 58, true, 0.6f),
            )

            val laJan2 = listOf(
                tide(2023, 1, 2, 6, 8, false, -0.41f),
                tide(2023, 1, 2, 19, 16, true, 0.7f),
            )

            val laJune = laJune1 + laJune2 + laJune3 + laJune4
            val laAug = laAug1 + laAug2 + laAug3
            val laJan = laJan1 + laJan2


            // Reference, date, expected
            return Stream.of(
                // ME
                listOf(
                    maineJune1,
                    dates(2022, 6, 1, 1),
                    maineJune1,
                    true
                ),
                listOf(
                    maineJune1 + maineJune2,
                    dates(2022, 6, 1, 2),
                    maineJune1 + maineJune2,
                    true
                ),
                listOf(
                    maineJune1.take(3) + maineJune2 + maineJune4,
                    dates(2022, 6, 1, 4),
                    maineJune,
                    true
                ),
                listOf(
                    maineJune1 + maineJune2,
                    dates(2022, 6, 1, 4),
                    maineJune,
                    true
                ),
                listOf(
                    maineJune1 + maineJune2,
                    dates(2022, 8, 1, 1),
                    maineAug1,
                    true
                ),
                listOf(
                    maineJune1 + maineJune2 + maineAug + maineJan,
                    dates(2022, 6, 1, 2) + dates(2022, 8, 1, 3) + dates(2023, 1, 1, 2),
                    maineJune1 + maineJune2 + maineAug + maineDec31Low + maineJan,
                    true
                ),
                listOf(
                    maineJune1.take(1),
                    dates(2022, 6, 1, 3),
                    (maineJune1 + maineJune2 + maineJune3).map { it.copy(height = if (it.isHigh) it.height else 8.24f) },
                    true
                ),

                // LA
                listOf(
                    laJune1,
                    dates(2022, 6, 1, 1),
                    laJune1,
                    false
                ),
                listOf(
                    laJune1 + laJune2,
                    dates(2022, 6, 1, 2),
                    laJune1 + laJune2,
                    false
                ),
                listOf(
                    laJune1.take(1) + laJune2 + laJune4,
                    dates(2022, 6, 1, 4),
                    laJune,
                    false
                ),
                listOf(
                    laJune1 + laJune2,
                    dates(2022, 6, 1, 4),
                    laJune,
                    false
                ),
                listOf(
                    laJune1 + laJune2,
                    dates(2022, 8, 1, 1),
                    laAug1.take(1),
                    false
                ), // Near end of day, so it is predicting it will be in the morning instead of evening
                listOf(
                    laJune1 + laJune2,
                    dates(2022, 8, 2, 1),
                    laAug1.takeLast(1) + laAug2.take(1),
                    false
                ), // Near end of day, so it is predicting it will be in the morning instead of evening
                listOf(
                    laJune1 + laJune2 + laAug + laJan,
                    dates(2022, 6, 1, 2) + dates(2022, 8, 2, 2) + dates(2023, 1, 1, 1),
                    laJune1 + laJune2 + laAug2 + laAug3 + laJan1,
                    false
                ), // Tweaked to handle late night / early morning tides
                listOf(
                    laJune1.take(1),
                    dates(2022, 6, 1, 3),
                    (laJune1 + laJune2 + laJune3).map { it.copy(height = if (it.isHigh) it.height else -1.66f) },
                    false
                ),
            )
        }

        private fun toMeters(tide: Tide): Tide {
            return tide.copy(
                height = if (tide.height == null) null else Distance.feet(tide.height!!)
                    .meters().value
            )
        }

        private fun dates(
            startYear: Int,
            startMonth: Int,
            startDay: Int,
            days: Int
        ): List<LocalDate> {
            val dates = mutableListOf<LocalDate>()
            val start = date(startYear, startMonth, startDay)
            dates.add(start)
            while (dates.size < days) {
                dates.add(start.plusDays(dates.size.toLong()))
            }
            return dates
        }

        private fun date(year: Int, month: Int, day: Int): LocalDate {
            return LocalDate.of(year, month, day)
        }

        private fun time(day: Int, hour: Int, minute: Int): ZonedDateTime {
            return ZonedDateTime.of(
                LocalDate.of(2022, 1, day),
                LocalTime.of(hour, minute, 0),
                ZoneId.systemDefault()
            )
        }

        private fun tide(
            year: Int,
            month: Int,
            day: Int,
            hour: Int,
            minute: Int,
            high: Boolean,
            height: Float? = null,
            zone: String = "America/New_York"
        ): Tide {
            val time = ZonedDateTime.of(
                LocalDate.of(year, month, day),
                LocalTime.of(hour, minute, 0),
                ZoneId.of(zone)
            )

            return Tide(time, high, height)
        }

        private fun check(
            actual: List<Tide>,
            expected: List<Tide>,
            exact: List<Boolean>
        ) {
            assertEquals(expected.size, actual.size)
            actual.zip(expected.zip(exact)).forEach {
                check(it.first, it.second.first, it.second.second)
            }
        }

        private fun check(
            actual: Tide,
            expected: Tide,
            exact: Boolean = false
        ) {
            assertEquals(expected.isHigh, actual.isHigh)
            assertEquals(
                expected.height!!,
                actual.height!!,
                if (exact) 0.0001f else 1.5f
            )
            val delta = Duration.between(actual.time, expected.time).seconds / 60f
            assertEquals(0f, delta, if (exact) 1f else 90f)
        }
    }

}
