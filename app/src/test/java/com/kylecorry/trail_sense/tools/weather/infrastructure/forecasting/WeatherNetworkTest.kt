package com.kylecorry.trail_sense.tools.weather.infrastructure.forecasting

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File

class WeatherNetworkTest {

    @Test
    fun theNetworksMatchTheCalibratedChancesFromTraining() {
        val lines = javaClass.getResourceAsStream("/weather/weather_model_golden.csv")!!
            .bufferedReader().use { it.readLines() }.filter { it.isNotBlank() }
        val header = lines.first().split(",")
        val networks = NETWORKS.map { name -> testWeatherNetworks.open(name).use { WeatherNetwork.read(it) } }

        lines.drop(1).forEach { line ->
            val values = header.zip(line.split(",").map { it.toFloat() }).toMap()
            val features = WeatherModel.FEATURES.map { values.getValue(it) }
            val latitude = values.getValue("latitude").toDouble()
            val isSkyLogged = values.getValue("sky_logged") == 1f
            val chances = networks.flatMap { it.predict(features, latitude, isSkyLogged).entries }
                .associate { it.key to it.value.chance }
            header.drop(header.indexOf(WeatherModel.FEATURES.last()) + 1).forEach { name ->
                assertEquals(values.getValue(name), chances.getValue(name), 1e-4f, "$name at $latitude")
            }
        }
    }

    @Test
    fun theFeaturesAreInTheTrainedOrder() {
        val header = javaClass.getResourceAsStream("/weather/weather_model_golden.csv")!!
            .bufferedReader().use { it.readLine() }.split(",")
        val trained = header.subList(header.indexOf("pressure_from_standard"), header.indexOf("earlier_cumulonimbus") + 1)
        assertEquals(trained, WeatherModel.FEATURES)
        NETWORKS.forEach { name ->
            assertEquals(trained.size, testWeatherNetworks.open(name).use { WeatherNetwork.read(it) }.inputCount, name)
        }
    }

    private companion object {
        val NETWORKS = listOf("precipitation", "wind", "cloud", "thunder", "storm")
    }
}

// WHY: Unit tests run in the app module folder and can't open Android assets, so the shipped files are read directly
internal val testWeatherNetworks = WeatherNetworkSource { name -> File("src/main/assets/weather/$name.bin").inputStream() }
