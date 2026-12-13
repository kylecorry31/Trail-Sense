package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

class MixedSampleStream(layers: List<Pair<SampleStream, Float>>) : SampleStream {

    private val streams = layers.map { it.first }.toTypedArray()
    private val gains = layers.map { Smoother(GAIN_SMOOTHING, it.second) }.toTypedArray()
    private val targetGains = layers.map { it.second }.toFloatArray()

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
            val gain = gains[i].next(targetGains[i])
            val sample = stream.next(sampleRate) * gain
            left += sample
            right += if (stream.channelCount == 2) stream.next(sampleRate) * gain else sample
        }

        if (channelCount == 2) {
            isRight = true
            rightSample = softLimit(right, KNEE)
        }
        // WHY: Sounds that are loud at the same moment would otherwise clip harshly
        return softLimit(left, KNEE)
    }

    companion object {
        private const val KNEE = 0.8f
        private const val GAIN_SMOOTHING = 0.001f
    }
}
