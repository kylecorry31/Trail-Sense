package com.kylecorry.trail_sense.tools.weather.domain.forecasting

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import java.time.Instant
import java.util.stream.Stream

internal class PrimaryWeatherSelectorTest {

    @ParameterizedTest
    @MethodSource("provideConditions")
    fun selectsThePrimaryAndSecondaryLikeTheNationalWeatherService(
        conditions: List<ForecastCondition>,
        primary: WeatherCondition?,
        secondary: WeatherCondition?
    ) {
        val selector = PrimaryWeatherSelector()
        assertEquals(primary, selector.getPrimary(conditions)?.condition)
        assertEquals(secondary, selector.getSecondary(conditions)?.condition)
    }

    @Test
    fun aPeriodShowsItsPrimaryAndSecondary() {
        val rain = condition(WeatherCondition.Rain, 0.4f)
        val overcast = condition(WeatherCondition.Overcast, 0.45f)

        val period = ForecastPeriod(Instant.EPOCH, Instant.EPOCH, listOf(overcast, rain))

        assertEquals(rain, period.primaryCondition)
        assertEquals(overcast, period.secondaryCondition)
    }

    companion object {
        private fun condition(condition: WeatherCondition, probability: Float): ForecastCondition {
            return ForecastCondition(condition, probability)
        }

        @JvmStatic
        fun provideConditions(): Stream<Arguments> {
            val overcast = condition(WeatherCondition.Overcast, 0.45f)
            val clear = condition(WeatherCondition.Clear, 0.7f)
            return Stream.of(
                Arguments.of(emptyList<ForecastCondition>(), null, null),
                Arguments.of(listOf(overcast), WeatherCondition.Overcast, null),
                Arguments.of(
                    listOf(overcast, condition(WeatherCondition.Rain, 0.4f)),
                    WeatherCondition.Rain,
                    WeatherCondition.Overcast
                ),
                Arguments.of(
                    listOf(overcast, condition(WeatherCondition.Rain, 0.6f)),
                    WeatherCondition.Rain,
                    null
                ),
                Arguments.of(
                    listOf(
                        overcast,
                        condition(WeatherCondition.Rain, 0.59f),
                        condition(WeatherCondition.Wind, 0.7f)
                    ),
                    WeatherCondition.Rain,
                    WeatherCondition.Wind
                ),
                Arguments.of(
                    listOf(
                        overcast,
                        condition(WeatherCondition.Wind, 0.9f),
                        condition(WeatherCondition.Rain, 0.35f)
                    ),
                    WeatherCondition.Rain,
                    WeatherCondition.Wind
                ),
                Arguments.of(
                    listOf(
                        overcast,
                        condition(WeatherCondition.Rain, 0.5f),
                        condition(WeatherCondition.Thunder, 0.15f)
                    ),
                    WeatherCondition.Thunder,
                    WeatherCondition.Overcast
                ),
                Arguments.of(
                    listOf(
                        overcast,
                        condition(WeatherCondition.Rain, 0.9f),
                        condition(WeatherCondition.Thunder, 0.8f)
                    ),
                    WeatherCondition.Thunder,
                    null
                ),
                Arguments.of(
                    listOf(clear, condition(WeatherCondition.Wind, 0.4f)),
                    WeatherCondition.Wind,
                    WeatherCondition.Clear
                ),
                Arguments.of(
                    listOf(
                        overcast,
                        condition(WeatherCondition.Snow, 0.4f),
                        condition(WeatherCondition.Wind, 0.3f)
                    ),
                    WeatherCondition.Snow,
                    WeatherCondition.Wind
                ),
                Arguments.of(
                    listOf(condition(WeatherCondition.Rain, 0.2f)),
                    WeatherCondition.Rain,
                    null
                ),
                Arguments.of(
                    listOf(condition(WeatherCondition.Wind, 0.6f), condition(WeatherCondition.Rain, 0.4f)),
                    WeatherCondition.Rain,
                    WeatherCondition.Wind
                ),
                Arguments.of(
                    listOf(clear, condition(WeatherCondition.Rain, 0.3f)),
                    WeatherCondition.Rain,
                    WeatherCondition.Clear
                )
            )
        }
    }
}
