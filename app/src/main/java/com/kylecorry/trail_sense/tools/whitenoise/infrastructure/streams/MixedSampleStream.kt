package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.tanh

class MixedSampleStream(layers: List<Pair<SampleStream, Float>>) : SampleStream {

    private val streams = layers.map { it.first }.toTypedArray()
    private val gains = layers.map { it.second }.toFloatArray()
    private val targetGains = gains.copyOf()

    override val channelCount = streams.maxOf { it.channelCount }

    private var isRight = false
    private var rightSample = 0f

    /**
     * @param newGains one gain per layer, in the order the layers were given
     */
    fun setGains(newGains: List<Float>) {
        newGains.forEachIndexed { index, gain -> targetGains[index] = gain }
    }

    override fun next(sampleRate: Int): Float {
        if (isRight) {
            isRight = false
            return rightSample
        }

        var left = 0f
        var right = 0f
        for (i in streams.indices) {
            val stream = streams[i]
            // WHY: Jumping straight to a new volume makes an audible click
            gains[i] += (targetGains[i] - gains[i]) * GAIN_SMOOTHING
            val sample = stream.next(sampleRate) * gains[i]
            left += sample
            right += if (stream.channelCount == 2) stream.next(sampleRate) * gains[i] else sample
        }

        if (channelCount == 2) {
            isRight = true
            rightSample = limit(right)
        }
        return limit(left)
    }

    private fun limit(sample: Float): Float {
        val level = abs(sample)
        if (level <= KNEE) {
            return sample
        }
        // WHY: Sounds that are loud at the same moment would otherwise clip harshly
        return sign(sample) * (KNEE + (1f - KNEE) * tanh((level - KNEE) / (1f - KNEE)))
    }

    companion object {
        private const val KNEE = 0.8f
        private const val GAIN_SMOOTHING = 0.001f
    }
}
