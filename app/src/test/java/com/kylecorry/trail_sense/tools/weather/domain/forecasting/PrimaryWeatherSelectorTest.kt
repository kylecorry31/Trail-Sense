package com.kylecorry.trail_sense.tools.weather.domain.forecasting

import com.kylecorry.trail_sense.tools.weather.domain.ForecastCondition
import com.kylecorry.trail_sense.tools.weather.domain.RelativeArrivalTime
import com.kylecorry.trail_sense.tools.weather.domain.RelativeArrivalTime.Distant
import com.kylecorry.trail_sense.tools.weather.domain.RelativeArrivalTime.Later
import com.kylecorry.trail_sense.tools.weather.domain.RelativeArrivalTime.Soon
import com.kylecorry.trail_sense.tools.weather.domain.WeatherCondition
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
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
        assertEquals(primary, selector.getWeather(conditions))
        assertEquals(secondary, selector.getSecondaryOrSky(conditions)?.condition)
    }

    @Test
    fun theSecondaryEventLeavesOutTheSky() {
        val conditions = listOf(sky(WeatherCondition.Overcast, 0.5f), event(WeatherCondition.Rain, 0.3f, Soon))

        assertEquals(null, PrimaryWeatherSelector().getSecondaryEvent(conditions))
    }

    @Test
    fun theOtherConditionsAreLikeliestFirstWithoutThePrimaryOrSky() {
        val overcast = sky(WeatherCondition.Overcast, 0.67f)
        val wind = event(WeatherCondition.Wind, 0.27f, Later)
        val snow = event(WeatherCondition.Snow, 0.18f, Later)
        val conditions = listOf(overcast, event(WeatherCondition.Precipitation, 0.38f, Later), wind, snow)

        assertEquals(listOf(wind, snow), PrimaryWeatherSelector().getOtherConditions(conditions))
    }

    @Test
    fun theOtherConditionsIncludeAStorm() {
        val rain = event(WeatherCondition.Rain, 0.6f, Soon)
        val storm = event(WeatherCondition.Storm, 0.15f, Soon)
        val conditions = listOf(sky(WeatherCondition.Overcast, 0.5f), rain, storm)

        assertEquals(listOf(storm), PrimaryWeatherSelector().getOtherConditions(conditions))
    }

    @Test
    fun anEventInBothWindowsIsPrimaryInTheFirstAndOtherInTheSecond() {
        val soonRain = event(WeatherCondition.Rain, 0.6f, Soon)
        val laterRain = event(WeatherCondition.Rain, 0.7f, Later)
        val conditions = listOf(sky(WeatherCondition.Overcast, 0.5f), laterRain, soonRain)
        val selector = PrimaryWeatherSelector()

        assertEquals(soonRain, selector.getPrimary(conditions))
        assertEquals(listOf(laterRain), selector.getOtherConditions(conditions))
    }

    @Test
    fun theOtherConditionsIncludeTheLaterSky() {
        val rain = event(WeatherCondition.Rain, 0.6f, Soon)
        val distantSky = sky(WeatherCondition.Clear, 0.5f, Distant)
        val distantRain = event(WeatherCondition.Rain, 0.3f, Distant)
        val conditions = listOf(sky(WeatherCondition.Overcast, 0.5f), distantSky, rain, distantRain)

        assertEquals(listOf(distantSky, distantRain), PrimaryWeatherSelector().getOtherConditions(conditions))
    }

    companion object {
        private fun sky(
            condition: WeatherCondition,
            probability: Float,
            arrival: RelativeArrivalTime = Soon
        ): ForecastCondition {
            return ForecastCondition(condition, probability, arrival)
        }

        private fun event(
            condition: WeatherCondition,
            probability: Float,
            arrival: RelativeArrivalTime
        ): ForecastCondition {
            return ForecastCondition(condition, probability, arrival)
        }

        @JvmStatic
        fun provideConditions(): Stream<Arguments> {
            val overcast = sky(WeatherCondition.Overcast, 0.45f)
            return Stream.of(
                Arguments.of(emptyList<ForecastCondition>(), null, null),
                Arguments.of(listOf(overcast), WeatherCondition.Overcast, null),
                Arguments.of(
                    listOf(overcast, event(WeatherCondition.Rain, 0.4f, Soon)),
                    WeatherCondition.Rain,
                    WeatherCondition.Overcast
                ),
                Arguments.of(
                    listOf(overcast, event(WeatherCondition.Rain, 0.6f, Soon)),
                    WeatherCondition.Rain,
                    null
                ),
                Arguments.of(
                    listOf(
                        overcast,
                        event(WeatherCondition.Storm, 0.15f, Soon),
                        event(WeatherCondition.Rain, 0.59f, Soon),
                        event(WeatherCondition.Wind, 0.7f, Soon)
                    ),
                    WeatherCondition.Rain,
                    WeatherCondition.Wind
                ),
                Arguments.of(
                    listOf(overcast, event(WeatherCondition.Storm, 0.3f, Soon)),
                    WeatherCondition.Overcast,
                    null
                ),
                Arguments.of(
                    listOf(
                        overcast,
                        event(WeatherCondition.Wind, 0.9f, Soon),
                        event(WeatherCondition.Rain, 0.35f, Soon)
                    ),
                    WeatherCondition.Rain,
                    WeatherCondition.Wind
                ),
                Arguments.of(
                    listOf(
                        overcast,
                        event(WeatherCondition.Rain, 0.5f, Soon),
                        event(WeatherCondition.Thunderstorm, 0.15f, Soon)
                    ),
                    WeatherCondition.Thunderstorm,
                    WeatherCondition.Overcast
                ),
                Arguments.of(
                    listOf(sky(WeatherCondition.Clear, 0.7f), event(WeatherCondition.Wind, 0.4f, Soon)),
                    WeatherCondition.Wind,
                    WeatherCondition.Clear
                ),
                Arguments.of(
                    listOf(
                        sky(WeatherCondition.Clear, 0.7f),
                        event(WeatherCondition.Wind, 0.6f, Later),
                        event(WeatherCondition.Rain, 0.4f, Later)
                    ),
                    WeatherCondition.Clear,
                    WeatherCondition.Rain
                ),
                Arguments.of(
                    listOf(
                        overcast,
                        event(WeatherCondition.Rain, 0.6f, Soon),
                        event(WeatherCondition.Rain, 0.7f, Later),
                        event(WeatherCondition.Thunderstorm, 0.2f, Later)
                    ),
                    WeatherCondition.Rain,
                    WeatherCondition.Thunderstorm
                ),
                Arguments.of(
                    listOf(
                        overcast,
                        event(WeatherCondition.Snow, 0.4f, Soon),
                        event(WeatherCondition.Wind, 0.3f, Soon),
                        event(WeatherCondition.Thunderstorm, 0.2f, Later)
                    ),
                    WeatherCondition.Snow,
                    WeatherCondition.Wind
                ),
                Arguments.of(
                    listOf(
                        overcast,
                        event(WeatherCondition.Precipitation, 0.6f, Soon),
                        event(WeatherCondition.Snow, 0.6f, Soon)
                    ),
                    WeatherCondition.Snow,
                    null
                ),
                Arguments.of(
                    listOf(event(WeatherCondition.Rain, 0.2f, Later)),
                    WeatherCondition.Rain,
                    null
                ),
                Arguments.of(
                    listOf(sky(WeatherCondition.Clear, 0.6f, Distant), event(WeatherCondition.Rain, 0.3f, Distant)),
                    WeatherCondition.Rain,
                    WeatherCondition.Clear
                ),
                Arguments.of(
                    listOf(
                        sky(WeatherCondition.Clear, 0.7f),
                        sky(WeatherCondition.Overcast, 0.6f, Distant),
                        event(WeatherCondition.Rain, 0.4f, Distant)
                    ),
                    WeatherCondition.Clear,
                    WeatherCondition.Rain
                ),
                Arguments.of(
                    listOf(
                        sky(WeatherCondition.Clear, 0.7f),
                        event(WeatherCondition.Rain, 0.4f, Distant),
                        event(WeatherCondition.Wind, 0.4f, Later)
                    ),
                    WeatherCondition.Clear,
                    WeatherCondition.Wind
                )
            )
        }
    }
}
