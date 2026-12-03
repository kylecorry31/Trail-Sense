package com.kylecorry.trail_sense.tools.weather.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

internal class ForecastLikelihoodTest {

    @ParameterizedTest
    @CsvSource(
        "0.0, SlightChance",
        "0.1, SlightChance",
        "0.249, SlightChance",
        "0.25, Chance",
        "0.549, Chance",
        "0.55, Likely",
        "0.799, Likely",
        "0.8, Expected",
        "1.0, Expected"
    )
    fun bandsTheProbability(probability: Float, expected: ForecastLikelihood) {
        assertEquals(expected, ForecastLikelihood.fromProbability(probability))
    }

    @Test
    fun anEventHasTheLikelihoodOfItsProbability() {
        assertEquals(ForecastLikelihood.Chance, ForecastCondition(WeatherCondition.Rain, 0.4f, RelativeArrivalTime.Soon).likelihood)
    }

    @Test
    fun theSkyHasNoLikelihood() {
        assertNull(ForecastCondition(WeatherCondition.Overcast, 0.4f, RelativeArrivalTime.Soon).likelihood)
        assertNull(ForecastCondition(WeatherCondition.Clear, 0.9f, RelativeArrivalTime.Soon).likelihood)
    }

    @Test
    fun aConditionWithoutAProbabilityHasNoLikelihood() {
        assertNull(ForecastCondition(WeatherCondition.Storm, null, RelativeArrivalTime.Soon).likelihood)
    }
}
