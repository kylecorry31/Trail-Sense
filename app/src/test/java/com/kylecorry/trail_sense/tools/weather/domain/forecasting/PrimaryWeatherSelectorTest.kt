package com.kylecorry.trail_sense.tools.weather.domain.forecasting

import com.kylecorry.sol.science.meteorology.WeatherCondition
import com.kylecorry.trail_sense.tools.weather.domain.ForecastCondition
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.util.stream.Stream

internal class PrimaryWeatherSelectorTest {

    @ParameterizedTest
    @MethodSource("provideConditions")
    fun selectsTheMostImportantLikelyCondition(
        conditions: List<ForecastCondition>,
        expected: WeatherCondition?
    ) {
        assertEquals(expected, PrimaryWeatherSelector().getWeather(conditions))
    }

    @Test
    fun aSlightChanceOfSnowUnderAnOvercastSkyIsSecondary() {
        val conditions = listOf(
            ForecastCondition(WeatherCondition.Overcast, 0.67f),
            ForecastCondition(WeatherCondition.Precipitation, 0.38f, relativeProbability = 1.34f),
            ForecastCondition(WeatherCondition.Snow, 0.18f, relativeProbability = 0.65f)
        )
        val selector = PrimaryWeatherSelector()

        assertEquals(WeatherCondition.Overcast, selector.getWeather(conditions))
        assertEquals(WeatherCondition.Snow, selector.getSecondary(conditions)?.condition)
    }

    @Test
    fun thereIsNoSecondaryWhenAnEventIsPrimary() {
        val conditions = listOf(
            ForecastCondition(WeatherCondition.Overcast, 0.5f),
            ForecastCondition(WeatherCondition.Rain, 0.6f, relativeProbability = 2f),
            ForecastCondition(WeatherCondition.Wind, 0.2f, relativeProbability = 1.2f)
        )

        assertNull(PrimaryWeatherSelector().getSecondary(conditions))
    }

    companion object {
        private fun sky(condition: WeatherCondition, probability: Float): ForecastCondition {
            return ForecastCondition(condition, probability)
        }

        private fun event(condition: WeatherCondition, probability: Float, relativeProbability: Float): ForecastCondition {
            return ForecastCondition(condition, probability, relativeProbability = relativeProbability)
        }

        @JvmStatic
        fun provideConditions(): Stream<Arguments> {
            return Stream.of(
                Arguments.of(emptyList<ForecastCondition>(), null),
                Arguments.of(listOf(sky(WeatherCondition.Overcast, 0.6f)), WeatherCondition.Overcast),
                Arguments.of(
                    listOf(sky(WeatherCondition.Overcast, 0.9f), event(WeatherCondition.Thunderstorm, 0.15f, 1f)),
                    WeatherCondition.Thunderstorm
                ),
                Arguments.of(
                    listOf(sky(WeatherCondition.Overcast, 0.9f), event(WeatherCondition.Storm, 0.1f, 1f)),
                    WeatherCondition.Storm
                ),
                Arguments.of(
                    listOf(sky(WeatherCondition.Overcast, 0.6f), event(WeatherCondition.Rain, 0.45f, 1.6f)),
                    WeatherCondition.Rain
                ),
                Arguments.of(
                    listOf(sky(WeatherCondition.Clear, 0.8f), event(WeatherCondition.Rain, 0.3f, 1.1f)),
                    WeatherCondition.Clear
                ),
                Arguments.of(
                    listOf(sky(WeatherCondition.Overcast, 0.3f), event(WeatherCondition.Rain, 0.2f, 1.1f)),
                    WeatherCondition.Overcast
                ),
                Arguments.of(listOf(event(WeatherCondition.Rain, 0.2f, 1.1f)), WeatherCondition.Rain),
                Arguments.of(
                    listOf(
                        sky(WeatherCondition.Overcast, 0.3f),
                        event(WeatherCondition.Precipitation, 0.4f, 1.4f),
                        event(WeatherCondition.Wind, 0.3f, 2f)
                    ),
                    WeatherCondition.Wind
                ),
                Arguments.of(
                    listOf(
                        sky(WeatherCondition.Overcast, 0.3f),
                        event(WeatherCondition.Precipitation, 0.6f, 2f),
                        event(WeatherCondition.Snow, 0.5f, 1.7f)
                    ),
                    WeatherCondition.Snow
                )
            )
        }
    }
}
