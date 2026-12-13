package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.interpolation.Interpolation

/**
 * How the bands of a sound move, measured from a recording of it
 *
 * @param loudness the amplitude of each band at evenly spaced positions from its quietest to its loudest
 * @param sharedMix how strongly each band follows each of the shared movements
 */
class BandTexture(
    val hertz: FloatArray,
    val damping: FloatArray,
    val loudness: Array<FloatArray>,
    val sharedWeights: Array<FloatArray>,
    val sharedScales: FloatArray,
    val sharedMix: Array<FloatArray>,
    val ownWeights: Array<FloatArray>,
    val ownScales: FloatArray
)

/**
 * Bands of noise which each grow and fade at random, the way they do in a recording
 */
abstract class BandTextureStream(private val texture: BandTexture, seed: Int) : SampleStream {
    private val noise = WhiteNoiseSource(seed)
    private val movement = Movement(texture, WhiteNoiseSource(seed + 1))
    private val bands = Array(texture.hertz.size) {
        Band(texture.hertz[it], texture.damping[it], texture.loudness[it])
    }
    private var samplesUntilStep = 0
    private var tunedSampleRate = 0

    override fun next(sampleRate: Int): Float {
        if (sampleRate != tunedSampleRate) {
            bands.forEach { it.tune(sampleRate) }
            tunedSampleRate = sampleRate
        }
        if (samplesUntilStep == 0) {
            moveBands()
        }
        samplesUntilStep--

        val input = noise.next()
        var sum = 0f
        for (band in bands) {
            sum += band.next(input)
        }
        return sum
    }

    private fun moveBands() {
        movement.step()
        for (i in bands.indices) {
            bands[i].rampTo(movement.positions[i], STEP_SAMPLES)
        }
        samplesUntilStep = STEP_SAMPLES
    }

    /**
     * Wanders each band's position on its loudness table, where bands of nearby pitch tend to move together
     */
    private class Movement(private val texture: BandTexture, noise: WhiteNoiseSource) {
        private val shared = Array(texture.sharedWeights.size) {
            Autoregression(noise, texture.sharedWeights[it], texture.sharedScales[it])
        }
        private val own = Array(texture.ownWeights.size) {
            Autoregression(noise, texture.ownWeights[it], texture.ownScales[it])
        }
        private val sharedValues = FloatArray(shared.size)

        val positions = FloatArray(own.size)

        init {
            repeat(SETTLE_STEPS) { step() }
        }

        fun step() {
            for (i in shared.indices) {
                sharedValues[i] = shared[i].next()
            }
            for (band in own.indices) {
                var position = own[band].next()
                for (i in shared.indices) {
                    position += texture.sharedMix[band][i] * sharedValues[i]
                }
                positions[band] = position
            }
        }
    }

    private class Band(private val hertz: Float, damping: Float, private val loudness: FloatArray) {
        private val filters = Array(FILTER_PASSES) { ResonantFilter(damping) }
        private var level = 0f
        private var change = 0f

        fun tune(sampleRate: Int) {
            filters.forEach { it.tune(hertz, sampleRate) }
        }

        /**
         * @param position from -TABLE_REACH (the quietest) to TABLE_REACH (the loudest)
         */
        fun rampTo(position: Float, samples: Int) {
            val last = loudness.lastIndex.toFloat()
            val index = Interpolation.map(position, -TABLE_REACH, TABLE_REACH, 0f, last).coerceIn(0f, last)
            val below = index.toInt().coerceAtMost(loudness.lastIndex - 1)
            val target = Interpolation.lerp(index - below, loudness[below], loudness[below + 1])
            change = (target - level) / samples
        }

        fun next(input: Float): Float {
            level += change
            var sample = input * level
            for (filter in filters) {
                sample = filter.next(sample)
            }
            return sample
        }
    }

    private companion object {
        const val STEP_SAMPLES = 25
        const val SETTLE_STEPS = 500
        const val FILTER_PASSES = 3
        const val TABLE_REACH = 3f
    }
}
