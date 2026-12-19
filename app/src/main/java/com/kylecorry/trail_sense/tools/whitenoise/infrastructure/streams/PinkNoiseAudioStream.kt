package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

class PinkNoiseAudioStream(seed: Int = 0) : SampleStream {
    private val noise = WhiteNoiseSource(seed)
    private var counter = 0
    private val rows = FloatArray(ROWS)
    private var runningSum = 0.0

    override fun next(sampleRate: Int): Float {
        counter++
        var changed = counter and ROW_MASK
        while (changed != 0) {
            val row = changed.countTrailingZeroBits()
            val newValue = noise.next() * ROW_AMPLITUDE
            runningSum += newValue.toDouble() - rows[row]
            rows[row] = newValue
            changed = changed and (changed - 1)
        }
        return (runningSum / ROWS).toFloat()
    }

    private companion object {
        // WHY: Gives uniform noise the loudness of Gaussian noise clipped to -1..1, which is much slower
        const val ROW_AMPLITUDE = 1.244f
        const val ROWS = 16
        const val ROW_MASK = (1 shl ROWS) - 1
    }
}
