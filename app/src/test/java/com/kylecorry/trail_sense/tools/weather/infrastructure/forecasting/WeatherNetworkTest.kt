package com.kylecorry.trail_sense.tools.weather.infrastructure.forecasting

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class WeatherNetworkTest {

    private val referenceRows = javaClass.getResourceAsStream("/weather/weather_model_golden.csv")!!
        .bufferedReader().useLines { lines -> lines.filter { it.isNotBlank() }.toList() }

    private val columns = referenceRows.first().split(",")
    private val firstFeature = columns.indexOf("pressure_from_standard")
    private val lastFeature = columns.indexOf("earlier_cumulonimbus")
    private val outputNames = columns.drop(lastFeature + 1)

    private fun loadNetwork(name: String) = testWeatherNetworks.open(name).use { WeatherNetwork.read(it) }

    @Test
    fun `the networks use the same features in the same order as training`() {
        val trainedFeatures = columns.slice(firstFeature..lastFeature)
        assertEquals(trainedFeatures, WeatherModel.FEATURES)

        for (name in NETWORKS) {
            assertEquals(trainedFeatures.size, loadNetwork(name).inputCount, name)
        }
    }

    @Test
    fun `the networks reproduce the calibrated probabilities from training`() {
        val networks = NETWORKS.map(::loadNetwork)
        val examples = referenceRows.drop(1)
        assertTrue(examples.isNotEmpty(), "The reference table has no examples")
        assertTrue(outputNames.isNotEmpty(), "The reference table has no predictions")

        examples.forEachIndexed { index, row ->
            val line = index + 2
            val values = row.split(",").map { it.toFloat() }
            assertEquals(columns.size, values.size, "Column count on line $line")

            val expected = columns.zip(values).toMap()
            val actual = predict(networks, expected)

            assertEquals(outputNames.toSet(), actual.keys, "Forecast outputs on line $line")
            for (name in outputNames) {
                assertEquals(expected.getValue(name), actual.getValue(name), 1e-4f, "$name on line $line")
            }
        }
    }

    private fun predict(networks: List<WeatherNetwork>, row: Map<String, Float>): Map<String, Float> {
        val features = WeatherModel.FEATURES.map { row.getValue(it) }
        val latitude = row.getValue("latitude").toDouble()
        val skyLogged = row.getValue("sky_logged") == 1f
        val probabilities = mutableMapOf<String, Float>()

        for (network in networks) {
            for ((name, prediction) in network.predict(features, latitude, skyLogged)) {
                probabilities[name] = prediction.chance
            }
        }
        return probabilities
    }

    private companion object {
        val NETWORKS = listOf("precipitation", "wind", "cloud", "thunder", "storm")
    }
}

// WHY: Unit tests run in the app module folder and can't open Android assets, so the shipped files are read directly
internal val testWeatherNetworks = WeatherNetworkSource { name -> File("src/main/assets/weather/$name.bin").inputStream() }
