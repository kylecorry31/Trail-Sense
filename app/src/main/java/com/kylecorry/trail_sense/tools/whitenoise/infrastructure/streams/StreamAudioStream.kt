package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.interpolation.Interpolation

/**
 * Running water, made of bands of noise which each grow and fade the way they do in a recording of a
 * stream
 */
class StreamAudioStream(seed: Int = 0) : SampleStream {
    private val noise = WhiteNoiseSource(seed)
    private val movement = Movement(WhiteNoiseSource(seed + 1))
    private val bands = Array(HERTZ.size) { Band(HERTZ[it], DAMPING[it], LOUDNESS[it]) }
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
    private class Movement(noise: WhiteNoiseSource) {
        private val shared = Array(SHARED_WEIGHTS.size) {
            Autoregression(noise, SHARED_WEIGHTS[it], SHARED_SCALES[it])
        }
        private val own = Array(OWN_WEIGHTS.size) {
            Autoregression(noise, OWN_WEIGHTS[it], OWN_SCALES[it])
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
                    position += SHARED_MIX[band][i] * sharedValues[i]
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

        // WHY: The numbers below were all fitted to a National Park Service recording of a stream
        val HERTZ = floatArrayOf(
            151.78f, 211.72f, 281.1f, 361.4f, 454.35f, 561.94f, 686.47f, 830.61f,
            997.44f, 1190.6f, 1414.1f, 1672.8f, 1972.3f, 2318.9f, 2720.1f, 3184.5f,
            3722f, 4344.2f, 5064.3f, 5897.9f, 6862.7f, 7979.4f, 9272f, 10768f
        )

        val DAMPING = floatArrayOf(
            0.47367f, 0.39305f, 0.34266f, 0.3085f, 0.28403f, 0.26581f, 0.25186f, 0.24093f,
            0.23223f, 0.2252f, 0.21946f, 0.21473f, 0.21081f, 0.20753f, 0.20478f, 0.20247f,
            0.20051f, 0.19884f, 0.19743f, 0.19622f, 0.19519f, 0.19431f, 0.19356f, 0.19291f
        )

        val LOUDNESS = arrayOf(
            floatArrayOf(
                3.5041e-05f, 0.00023885f, 0.0028984f, 0.030334f, 0.089228f, 0.18006f, 0.22392f, 0.24022f,
                0.24091f, 0.24142f, 0.2417f, 0.39878f, 0.68981f
            ),
            floatArrayOf(
                0.0022787f, 0.019058f, 0.096193f, 0.26439f, 0.28981f, 0.29115f, 0.29341f, 0.29564f,
                0.29819f, 0.29844f, 0.29856f, 0.58858f, 1.1932f
            ),
            floatArrayOf(
                0.057116f, 0.061169f, 0.089472f, 0.17553f, 0.33428f, 0.42228f, 0.46331f, 0.47831f,
                0.49761f, 0.50829f, 0.51963f, 0.53051f, 0.53985f
            ),
            floatArrayOf(
                0.061988f, 0.063993f, 0.093105f, 0.2235f, 0.34327f, 0.42007f, 0.56975f, 0.72086f,
                0.86169f, 1.0621f, 1.796f, 2.2668f, 2.3609f
            ),
            floatArrayOf(
                0.21317f, 0.21599f, 0.22017f, 0.23628f, 0.29101f, 0.48743f, 0.6453f, 1.0435f,
                1.0901f, 1.6745f, 2.0549f, 2.1213f, 2.1979f
            ),
            floatArrayOf(
                0.090535f, 0.092435f, 0.13142f, 0.24463f, 0.24527f, 0.24891f, 0.25248f, 0.25413f,
                0.26794f, 0.64415f, 1.6949f, 2.3597f, 2.4992f
            ),
            floatArrayOf(
                0.014254f, 0.01449f, 0.033334f, 0.1324f, 0.16221f, 0.17805f, 0.37033f, 0.40326f,
                0.67343f, 0.82882f, 1.2566f, 1.5046f, 1.5477f
            ),
            floatArrayOf(
                0.25299f, 0.25542f, 0.26079f, 0.26887f, 0.28663f, 0.29377f, 0.37896f, 0.51189f,
                1.0444f, 1.2589f, 1.3143f, 1.3398f, 1.371f
            ),
            floatArrayOf(
                0.02166f, 0.061556f, 0.16494f, 0.33579f, 0.38133f, 0.43332f, 0.44382f, 0.58492f,
                1.055f, 1.1723f, 1.8178f, 2.2316f, 2.2847f
            ),
            floatArrayOf(
                0.053306f, 0.071035f, 0.12066f, 0.22567f, 0.30357f, 0.3555f, 0.43922f, 0.51434f,
                0.71046f, 0.8034f, 1.7069f, 2.2899f, 2.3141f
            ),
            floatArrayOf(
                0.042238f, 0.042892f, 0.053161f, 0.10954f, 0.23146f, 0.32071f, 0.39699f, 0.45258f,
                0.47766f, 0.4988f, 0.51912f, 1.6348f, 4.6736f
            ),
            floatArrayOf(
                0.15046f, 0.15511f, 0.17089f, 0.19922f, 0.20004f, 0.22497f, 0.36744f, 0.43654f,
                0.46494f, 0.61554f, 0.68701f, 0.77819f, 0.90647f
            ),
            floatArrayOf(
                0.14332f, 0.14775f, 0.15528f, 0.16474f, 0.19663f, 0.21554f, 0.26705f, 0.3524f,
                0.36389f, 0.36912f, 0.37237f, 0.92764f, 2.2594f
            ),
            floatArrayOf(
                0.082147f, 0.083212f, 0.085563f, 0.10144f, 0.15804f, 0.199f, 0.22826f, 0.27235f,
                0.28444f, 0.29637f, 0.30546f, 1.0091f, 2.9783f
            ),
            floatArrayOf(
                0.10475f, 0.1073f, 0.11146f, 0.11754f, 0.15125f, 0.16824f, 0.17413f, 0.21471f,
                0.24815f, 0.32191f, 0.55242f, 0.67215f, 0.6855f
            ),
            floatArrayOf(
                0.042947f, 0.043129f, 0.048518f, 0.069237f, 0.10356f, 0.12635f, 0.17846f, 0.21556f,
                0.24248f, 0.24599f, 0.2471f, 0.62072f, 1.5236f
            ),
            floatArrayOf(
                0.10462f, 0.10537f, 0.10868f, 0.11495f, 0.11788f, 0.11914f, 0.12339f, 0.13642f,
                0.1761f, 0.23179f, 0.40129f, 0.71558f, 1.0687f
            ),
            floatArrayOf(
                0.050645f, 0.052533f, 0.054559f, 0.058537f, 0.070437f, 0.089497f, 0.089932f, 0.10714f,
                0.147f, 0.17889f, 0.3467f, 0.67623f, 1.0705f
            ),
            floatArrayOf(
                0.034663f, 0.034701f, 0.035949f, 0.044739f, 0.06137f, 0.068887f, 0.080957f, 0.10327f,
                0.11525f, 0.11829f, 0.12298f, 0.45549f, 1.4418f
            ),
            floatArrayOf(
                0.0076282f, 0.015276f, 0.025044f, 0.029355f, 0.038402f, 0.051602f, 0.06322f, 0.082762f,
                0.086534f, 0.087807f, 0.089603f, 0.33192f, 1.0547f
            ),
            floatArrayOf(
                3.0793e-05f, 0.0049563f, 0.024441f, 0.024917f, 0.02962f, 0.03966f, 0.043813f, 0.053978f,
                0.077399f, 0.07997f, 0.082018f, 0.30883f, 0.98942f
            ),
            floatArrayOf(
                1.8684e-05f, 0.0029985f, 0.01564f, 0.018799f, 0.022658f, 0.030221f, 0.037311f, 0.040358f,
                0.042303f, 0.044888f, 0.04901f, 0.053375f, 0.056957f
            ),
            floatArrayOf(
                0.0020111f, 0.0072776f, 0.015355f, 0.015486f, 0.015606f, 0.017124f, 0.01996f, 0.024883f,
                0.028202f, 0.059873f, 0.078711f, 0.16414f, 0.33985f
            ),
            floatArrayOf(
                2.4543e-05f, 3.2009e-05f, 5.9513e-05f, 0.00014776f, 0.00024267f, 0.00036397f, 0.00040177f, 0.00041809f,
                0.00043188f, 0.00043351f, 0.0004377f, 0.006866f, 0.041865f
            )
        )

        val SHARED_WEIGHTS = arrayOf(
            floatArrayOf(
                0.93539f, -0.25743f, 0.16474f, 0.0068951f
            ),
            floatArrayOf(
                0.95153f, -0.2303f, 0.15559f, -0.0059407f
            ),
            floatArrayOf(
                0.96092f, -0.16151f, 0.15699f, -0.045272f
            ),
            floatArrayOf(
                0.7498f, -0.14583f, 0.14809f, -0.0059633f
            )
        )

        val SHARED_SCALES = floatArrayOf(
            0.54053f, 0.50045f, 0.41469f, 0.69023f
        )

        val SHARED_MIX = arrayOf(
            floatArrayOf(
                0.2868f, 0.065502f, -0.19907f, -0.05519f
            ),
            floatArrayOf(
                0.20573f, 0.20989f, 0.032182f, 0.012885f
            ),
            floatArrayOf(
                0.085168f, 0.35479f, 0.42234f, -0.029822f
            ),
            floatArrayOf(
                0.10455f, 0.33832f, 0.50111f, 0.082566f
            ),
            floatArrayOf(
                0.2652f, 0.40405f, 0.47462f, 0.086827f
            ),
            floatArrayOf(
                0.27563f, 0.4242f, 0.35185f, 0.066473f
            ),
            floatArrayOf(
                -0.069349f, 0.20096f, 0.31283f, 0.044342f
            ),
            floatArrayOf(
                -0.33434f, -0.060468f, 0.39001f, 0.19197f
            ),
            floatArrayOf(
                -0.45761f, -0.18087f, 0.41271f, 0.23814f
            ),
            floatArrayOf(
                -0.3517f, -0.16906f, 0.41109f, 0.25009f
            ),
            floatArrayOf(
                -0.11543f, -0.33116f, 0.25013f, 0.28795f
            ),
            floatArrayOf(
                0.052478f, -0.38401f, 0.21527f, 0.25059f
            ),
            floatArrayOf(
                0.14779f, -0.33311f, 0.22018f, 0.24992f
            ),
            floatArrayOf(
                0.32219f, -0.30777f, 0.11912f, 0.24282f
            ),
            floatArrayOf(
                0.35754f, -0.28522f, 0.14262f, 0.29725f
            ),
            floatArrayOf(
                0.35027f, -0.20896f, 0.015842f, 0.33661f
            ),
            floatArrayOf(
                0.32343f, -0.12555f, 0.005968f, 0.38267f
            ),
            floatArrayOf(
                0.23884f, -0.0021753f, -0.066521f, 0.44671f
            ),
            floatArrayOf(
                0.14404f, 0.068144f, -0.14548f, 0.44618f
            ),
            floatArrayOf(
                0.045652f, 0.17801f, -0.23471f, 0.50304f
            ),
            floatArrayOf(
                -0.12884f, 0.1592f, -0.23813f, 0.55188f
            ),
            floatArrayOf(
                -0.18126f, 0.23839f, -0.23446f, 0.54884f
            ),
            floatArrayOf(
                -0.23396f, 0.25161f, -0.21134f, 0.52394f
            ),
            floatArrayOf(
                -0.24656f, 0.19824f, -0.15379f, 0.46182f
            )
        )

        val OWN_WEIGHTS = arrayOf(
            floatArrayOf(
                1.3378f, -0.37099f, 0.11236f, -0.11463f
            ),
            floatArrayOf(
                1.5162f, -0.51754f, 0.10163f, -0.13341f
            ),
            floatArrayOf(
                1.5805f, -0.67064f, 0.15989f, -0.11109f
            ),
            floatArrayOf(
                1.7032f, -0.87897f, 0.19242f, -0.060514f
            ),
            floatArrayOf(
                1.5322f, -0.66495f, 0.19047f, -0.10664f
            ),
            floatArrayOf(
                1.6272f, -0.85624f, 0.24464f, -0.07946f
            ),
            floatArrayOf(
                1.6465f, -0.87238f, 0.20662f, -0.034921f
            ),
            floatArrayOf(
                1.457f, -0.64603f, 0.15008f, -0.042193f
            ),
            floatArrayOf(
                1.3728f, -0.60857f, 0.15929f, -0.045093f
            ),
            floatArrayOf(
                1.463f, -0.75466f, 0.19003f, -0.015597f
            ),
            floatArrayOf(
                1.4808f, -0.88123f, 0.3065f, -0.048804f
            ),
            floatArrayOf(
                1.3006f, -0.72685f, 0.2707f, -0.038234f
            ),
            floatArrayOf(
                1.2256f, -0.6946f, 0.25857f, -0.047956f
            ),
            floatArrayOf(
                1.0907f, -0.57946f, 0.23577f, -0.042569f
            ),
            floatArrayOf(
                0.9634f, -0.51716f, 0.263f, -0.076669f
            ),
            floatArrayOf(
                0.91255f, -0.46887f, 0.27748f, -0.070763f
            ),
            floatArrayOf(
                0.75943f, -0.35206f, 0.21277f, -0.05244f
            ),
            floatArrayOf(
                0.60467f, -0.22189f, 0.19692f, -0.06988f
            ),
            floatArrayOf(
                0.50742f, -0.16484f, 0.14146f, -0.034805f
            ),
            floatArrayOf(
                0.40481f, -0.11947f, 0.12176f, -0.040521f
            ),
            floatArrayOf(
                0.32592f, -0.094857f, 0.10982f, -0.031096f
            ),
            floatArrayOf(
                0.28737f, -0.055038f, 0.09213f, -0.019626f
            ),
            floatArrayOf(
                0.26418f, -0.0085861f, 0.08296f, -0.017281f
            ),
            floatArrayOf(
                0.30478f, -0.06847f, 0.11143f, -0.011131f
            )
        )

        val OWN_SCALES = floatArrayOf(
            0.1779f, 0.13309f, 0.13515f, 0.13177f, 0.14424f, 0.17489f, 0.19797f, 0.24031f,
            0.26589f, 0.27765f, 0.33147f, 0.4177f, 0.47382f, 0.52163f, 0.56437f, 0.5933f,
            0.66493f, 0.72119f, 0.76678f, 0.74811f, 0.73186f, 0.71256f, 0.72055f, 0.77427f
        )
    }
}
