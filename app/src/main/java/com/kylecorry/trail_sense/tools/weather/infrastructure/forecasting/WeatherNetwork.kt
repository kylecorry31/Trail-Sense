package com.kylecorry.trail_sense.tools.weather.infrastructure.forecasting

import com.kylecorry.sol.math.algebra.Matrix
import com.kylecorry.sol.math.classifiers.NeuralNetwork
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp

/**
 * One of the forecast networks written by Trail-Sense-Earth-Model's generate-weather-model.py, in the file format
 * documented in its scripts/weather/export.py
 */
internal class WeatherNetwork(
    val inputCount: Int,
    private val network: NeuralNetwork,
    private val outputCount: Int,
    private val softmaxGroups: List<List<Int>>,
    private val chances: Map<String, WeatherChance>
) {

    /**
     * @param features the raw inputs in the order the network was trained with
     * @param latitude picks the calibration of chances calibrated by latitude band
     * @param isSkyLogged picks the calibration for a logged sky
     * @return the calibrated chance from 0 to 1 of each output, keyed by name
     */
    fun predict(features: List<Float>, latitude: Double, isSkyLogged: Boolean): Map<String, ModelChance> {
        require(features.size == inputCount) { "Expected $inputCount features but got ${features.size}" }
        val probabilities = activate(network.predict(features))
        return chances.mapValues { (_, chance) ->
            val raw = chance.columns.sumOf { probabilities[it].toDouble() }.toFloat()
            ModelChance(chance.calibrate(raw, latitude, isSkyLogged), chance.thresholds)
        }
    }

    private fun activate(logits: List<Float>): FloatArray {
        val probabilities = FloatArray(outputCount) { 1 / (1 + exp(-logits[it])) }
        softmaxGroups.forEach { group ->
            val largest = maxOf(NONE_LOGIT, group.maxOf { logits[it] })
            val total = exp(NONE_LOGIT - largest) + group.sumOf { exp(logits[it] - largest).toDouble() }.toFloat()
            group.forEach { probabilities[it] = exp(logits[it] - largest) / total }
        }
        return probabilities
    }

    companion object {
        private const val MAGIC = "TSWN"
        private const val VERSION = 1
        private const val KNOTS = 16
        private const val NONE_LOGIT = 0f

        fun read(stream: InputStream): WeatherNetwork {
            val buffer = ByteBuffer.wrap(stream.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
            val magic = String(ByteArray(MAGIC.length) { buffer.get() }, Charsets.US_ASCII)
            require(magic == MAGIC) { "Not a weather network" }
            val version = buffer.int
            require(version == VERSION) { "Unsupported weather network version $version" }

            val inputCount = buffer.int
            val sizes = listOf(inputCount) + buffer.ints(buffer.int)
            val softmaxGroups = List(buffer.int) { buffer.ints(buffer.int) }
            val weights = sizes.zipWithNext { inputs, outputs ->
                NeuralNetwork.LayerWeights(
                    Matrix.create(Array(outputs) { buffer.floats(inputs) }),
                    Matrix.create(Array(outputs) { floatArrayOf(buffer.float) })
                )
            }
            val hidden = sizes.dropLast(1).zipWithNext { inputs, outputs ->
                NeuralNetwork.Layer.relu(inputs, outputs)
            }
            val output = NeuralNetwork.Layer.linear(sizes[sizes.size - 2], sizes.last())
            val chances = List(buffer.int) { readChance(buffer) }.toMap()

            return WeatherNetwork(inputCount, NeuralNetwork(hidden + output, weights), sizes.last(), softmaxGroups, chances)
        }

        private fun readChance(buffer: ByteBuffer): Pair<String, WeatherChance> {
            val name = String(ByteArray(buffer.int) { buffer.get() }, Charsets.UTF_8)
            val columns = buffer.ints(buffer.int)
            val maps = List(buffer.int) { readMap(buffer) }
            val loggedSkyMap = readMap(buffer)
            val levels = buffer.floats(3)
            val thresholds = if (levels.any { it.isNaN() }) {
                null
            } else {
                SensitivityThresholds(levels[0], levels[1], levels[2])
            }
            return name to WeatherChance(columns, maps, loggedSkyMap, thresholds)
        }

        private fun readMap(buffer: ByteBuffer): CalibrationMap {
            return CalibrationMap(buffer.floats(KNOTS), buffer.floats(KNOTS))
        }

        private fun ByteBuffer.ints(count: Int): List<Int> {
            return List(count) { int }
        }

        private fun ByteBuffer.floats(count: Int): FloatArray {
            return FloatArray(count) { float }
        }
    }
}

/**
 * @param thresholds the calibrated chance the forecast needs at each sensitivity, or null when it isn't compared to one
 */
internal data class ModelChance(val chance: Float, val thresholds: SensitivityThresholds?)

/**
 * @param columns the network outputs whose sum is the chance
 * @param maps one calibration for every location, or one for each latitude band split at 23.5, 35 and 55 degrees
 */
internal class WeatherChance(
    val columns: List<Int>,
    private val maps: List<CalibrationMap>,
    private val loggedSkyMap: CalibrationMap,
    val thresholds: SensitivityThresholds?
) {
    fun calibrate(chance: Float, latitude: Double, isSkyLogged: Boolean): Float {
        val map = when {
            isSkyLogged -> loggedSkyMap
            maps.size == 1 -> maps.first()
            else -> maps[LATITUDE_BANDS.count { abs(latitude) >= it }]
        }
        return map.calibrate(chance)
    }

    private companion object {
        val LATITUDE_BANDS = listOf(23.5, 35.0, 55.0)
    }
}
