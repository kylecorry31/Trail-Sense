package com.kylecorry.trail_sense.tools.weather.domain.forecasting

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.time.Instant
import java.util.stream.Stream

internal class ForecastPeriodTest {

    @ParameterizedTest
    @MethodSource("providePrimaryConditions")
    fun `shows the condition people need to know about first`(
        conditions: List<ForecastCondition>,
        precipitationChance: Float,
        expected: WeatherCondition?
    ) {
        val period = period(conditions, rain(precipitationChance))

        assertEquals(expected, period.primaryCondition?.condition)
    }

    @Test
    fun `details have the sky then the events by chance`() {
        val period = period(listOf(cloudy, wind(0.2f), rain(0.4f), thunder(0.3f)), rain(0.4f))

        assertEquals(listOf(cloudy, rain(0.4f), thunder(0.3f), wind(0.2f)), period.details)
    }

    @Test
    fun `details have a precipitation chance which is too low to be predicted`() {
        val snow = ForecastCondition(WeatherCondition.Snow, 0.1f)

        val period = period(listOf(cloudy, wind(0.3f)), snow)

        assertEquals(listOf(cloudy, wind(0.3f), snow), period.details)
    }

    companion object {
        private val cloudy = ForecastCondition(WeatherCondition.Cloudy, 0.45f)

        private fun rain(probability: Float) = ForecastCondition(WeatherCondition.Rain, probability)
        private fun snow(probability: Float) = ForecastCondition(WeatherCondition.Snow, probability)
        private fun wind(probability: Float) = ForecastCondition(WeatherCondition.Wind, probability)
        private fun thunder(probability: Float) = ForecastCondition(WeatherCondition.Thunder, probability)

        private fun period(conditions: List<ForecastCondition>, precipitation: ForecastCondition) =
            ForecastPeriod(Instant.EPOCH, Instant.EPOCH, conditions, precipitation)

        @JvmStatic
        fun providePrimaryConditions(): Stream<Arguments> = Stream.of(
            Arguments.of(emptyList<ForecastCondition>(), 0.1f, null),
            Arguments.of(listOf(cloudy), 0.25f, WeatherCondition.Cloudy),
            Arguments.of(listOf(cloudy, rain(0.28f)), 0.28f, WeatherCondition.Rain),
            Arguments.of(listOf(cloudy, snow(0.4f)), 0.4f, WeatherCondition.Snow),
            Arguments.of(listOf(cloudy, rain(0.6f), thunder(0.29f)), 0.6f, WeatherCondition.Rain),
            Arguments.of(listOf(cloudy, rain(0.6f), thunder(0.3f)), 0.6f, WeatherCondition.Thunder),
            Arguments.of(listOf(cloudy, thunder(0.12f)), 0.2f, WeatherCondition.Thunder),
            Arguments.of(listOf(cloudy, thunder(0.08f)), 0.2f, WeatherCondition.Cloudy),
            Arguments.of(listOf(cloudy, wind(0.49f)), 0.1f, WeatherCondition.Cloudy),
            Arguments.of(listOf(cloudy, wind(0.5f)), 0.1f, WeatherCondition.Wind),
            Arguments.of(listOf(cloudy, wind(0.7f), rain(0.3f)), 0.3f, WeatherCondition.Rain)
        )
    }
}
