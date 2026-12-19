package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

class MixedSampleStream(
    private val streams: Array<SampleStream>,
    initialGains: List<Float>
) : SampleStream {

    init {
        require(streams.isNotEmpty() && streams.size == initialGains.size)
    }

    private val gains = Array(streams.size) { Smoother(GAIN_SMOOTHING, initialGains[it]) }

    @Volatile
    private var targetGains = initialGains.toFloatArray()

    override val channelCount = streams.maxOf { it.channelCount }

    private val block = if (streams.size > 1) FloatArray(BLOCK_FRAMES * channelCount) else null
    private var position = 0
    private var isRight = false
    private var rightSample = 0f

    /**
     * Changes take effect at the next block boundary and fade in to avoid clicks.
     *
     * @param newGains one gain per layer, in the order the layers were given
     */
    fun setGains(newGains: List<Float>) {
        require(newGains.size == streams.size)
        targetGains = newGains.toFloatArray()
    }

    override fun next(sampleRate: Int): Float {
        val samples = block ?: return nextSingle(streams[0], sampleRate)
        if (position == 0) mix(samples, sampleRate)
        val sample = samples[position++]
        if (position == samples.size) position = 0
        return softLimit(sample, KNEE)
    }

    private fun nextSingle(stream: SampleStream, sampleRate: Int): Float {
        if (isRight) {
            isRight = false
            return rightSample
        }
        val gain = gains[0].next(targetGains[0])
        if (gain == 0f) {
            isRight = channelCount == 2
            rightSample = 0f
            return 0f
        }
        val sample = stream.next(sampleRate) * gain
        if (channelCount == 2) {
            rightSample = softLimit(stream.next(sampleRate) * gain, KNEE)
            isRight = true
        }
        return softLimit(sample, KNEE)
    }

    // WHY: Running each sound for a short block keeps its filters and oscillator state in cache
    private fun mix(samples: FloatArray, sampleRate: Int) {
        samples.fill(0f)
        val targets = targetGains
        for (i in streams.indices) {
            val stream = streams[i]
            val smoother = gains[i]
            val target = targets[i]
            if (target == 0f && smoother.value == 0f) continue
            if (target == smoother.value && stream is StereoSampleStream) {
                stream.addTo(samples, sampleRate, target)
            } else {
                mixLayer(samples, sampleRate, stream, smoother, target)
            }
        }
    }

    private fun mixLayer(
        samples: FloatArray,
        sampleRate: Int,
        stream: SampleStream,
        smoother: Smoother,
        target: Float
    ) {
        val stereo = stream.channelCount == 2
        var index = 0
        while (index < samples.size) {
            val gain = smoother.next(target)
            val left = stream.next(sampleRate) * gain
            samples[index++] += left
            if (channelCount == 2) {
                samples[index++] += if (stereo) stream.next(sampleRate) * gain else left
            }
        }
    }

    companion object {
        private const val BLOCK_FRAMES = 64
        private const val KNEE = 0.8f
        private const val GAIN_SMOOTHING = 0.001f
    }
}
