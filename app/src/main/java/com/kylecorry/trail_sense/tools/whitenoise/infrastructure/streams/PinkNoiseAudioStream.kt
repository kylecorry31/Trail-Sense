package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

class PinkNoiseAudioStream(seed: Int = 0) : SampleStream {
    private val noise = WhiteNoiseSource(seed)
    private var counter = 0L
    private val rows = DoubleArray(16)
    private var runningSum = 0.0

    override fun next(sampleRate: Int): Float {
        counter++
        var lastBit = counter
        for (j in rows.indices) {
            if (lastBit and 1L != 0L) {
                val newValue = (noise.next() * ROW_AMPLITUDE).toDouble()
                runningSum += newValue - rows[j]
                rows[j] = newValue
            }
            lastBit = lastBit shr 1
        }
        val pink = runningSum / rows.size.toDouble()
        return pink.toFloat()
    }

    private companion object {
        // WHY: Gives uniform noise the loudness of Gaussian noise clipped to -1..1, which is much slower
        const val ROW_AMPLITUDE = 1.244f
    }
}
