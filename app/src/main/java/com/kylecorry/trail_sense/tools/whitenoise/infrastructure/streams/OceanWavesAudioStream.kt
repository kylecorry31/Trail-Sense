package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.random.nextFloat
import com.kylecorry.sol.science.acoustics.Acoustics
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Waves breaking on a beach, where the air they trap makes bubbles which ring at a pitch set by their size
 */
class OceanWavesAudioStream(seed: Int = 0) : StereoSampleStream() {

    private val random = Random(seed)
    private val sharedNoise = WhiteNoiseSource(seed + 1)
    private val leftSurf = Surf(seed + 2)
    private val rightSurf = Surf(seed + 3)
    private val breakers = VoicePool(Array(MAX_BREAKERS) { Breaker() })
    private val swell = Sea(random, SWELL_SECONDS, SWELL_HEIGHT)
    private val windSea = Sea(random, WIND_SEA_SECONDS, WIND_SEA_HEIGHT)
    private val distantBeach = DistantBeach(arrayOf(swell, windSea), Random(seed + 4))
    private val clock = ControlClock()
    private val leftLayers = Layers()
    private val rightLayers = Layers()

    override fun nextFrame(sampleRate: Int) {
        clock.onStep(sampleRate, ::update)
        val shared = sharedNoise.next()
        left = leftSurf.next(shared, leftLayers, sampleRate) * VOLUME
        right = rightSurf.next(shared, rightLayers, sampleRate) * VOLUME
    }

    private fun update(seconds: Float) {
        if (swell.advance(seconds)) breakWave(swell)
        if (windSea.advance(seconds)) breakWave(windSea)

        leftLayers.clear()
        rightLayers.clear()
        breakers.forEachActive {
            it.advance(seconds)
            leftLayers.add(it, it.pan.leftPower)
            rightLayers.add(it, it.pan.rightPower)
        }
        distantBeach.advance(seconds, leftLayers, rightLayers)
        leftLayers.update()
        rightLayers.update()
    }

    private fun breakWave(sea: Sea) {
        breakers.startIdle { it.start(sea.waveHeight, sea.wavePeriodSeconds, random.nextFloat(0.25f, 0.75f)) }
    }

    /**
     * The rest of the beach to each side, split into stretches about as long as a wave crest, whose waves break out
     * of step with those in front of the listener and with each other. The two sides mirror each other, so each
     * distance along the beach is heard the same from either side.
     */
    private class DistantBeach(private val seas: Array<Sea>, random: Random) {
        private val distances = ceil((BEACH_HALF_LENGTH_METERS - SHORE_METERS) / CREST_METERS).toInt()
        private val nearEarPower = FloatArray(distances)
        private val farEarPower = FloatArray(distances)
        private val largeHeard = FloatArray(distances)
        private val mediumHeard = FloatArray(distances)
        private val smallHeard = FloatArray(distances)
        private val foam = FloatArray(2 * distances)
        private val age = FloatArray(2 * distances * seas.size)
        private val periodSeconds = FloatArray(2 * distances * seas.size)
        private val peak = FloatArray(2 * distances * seas.size)

        init {
            val pan = Pan(0.5f)
            // WHY: The breakers heard one by one are those within 45 degrees of straight ahead
            val nearBreakers = 2f * Acoustics.getLineSourceLoudness(0f, SHORE_METERS, SHORE_METERS)
            for (distance in 0 until distances) {
                val start = SHORE_METERS + distance * CREST_METERS
                val end = minOf(start + CREST_METERS, BEACH_HALF_LENGTH_METERS)
                val loudness = Acoustics.getLineSourceLoudness(start, end, SHORE_METERS)
                val share = loudness / nearBreakers
                val middle = (start + end) / 2f
                pan.moveToward(middle, SHORE_METERS)
                nearEarPower[distance] = pan.rightPower
                farEarPower[distance] = pan.leftPower
                val extraMeters = hypot(middle, SHORE_METERS) - SHORE_METERS
                largeHeard[distance] = share * throughAir(LARGE_BUBBLE_MILLIMETERS, extraMeters)
                mediumHeard[distance] = share * throughAir(MEDIUM_BUBBLE_MILLIMETERS, extraMeters)
                smallHeard[distance] = share * throughAir(SPRAY_MILLIMETERS, extraMeters)
            }
            for (wave in age.indices) {
                val sea = seas[wave % seas.size]
                periodSeconds[wave] = sea.nextPeriodSeconds()
                age[wave] = random.nextFloat() * periodSeconds[wave]
                peak[wave] = breakingPeak(sea.nextHeight())
            }
        }

        fun advance(seconds: Float, left: Layers, right: Layers) {
            for (stretch in foam.indices) {
                val breaking = breaking(stretch, seconds)
                foam[stretch] += (breaking - foam[stretch] / FOAM_SECONDS) * seconds
                val distance = stretch / 2
                val isLeft = stretch % 2 == 0
                val large = breaking * largeHeard[distance]
                val medium = breaking * mediumHeard[distance]
                val small = foam[stretch] * smallHeard[distance]
                val leftPower = if (isLeft) nearEarPower[distance] else farEarPower[distance]
                val rightPower = if (isLeft) farEarPower[distance] else nearEarPower[distance]
                left.add(large * leftPower, medium * leftPower, small * leftPower)
                right.add(large * rightPower, medium * rightPower, small * rightPower)
            }
        }

        private fun breaking(stretch: Int, seconds: Float): Float {
            var breaking = 0f
            for (sea in seas.indices) {
                val wave = stretch * seas.size + sea
                age[wave] += seconds
                if (age[wave] >= periodSeconds[wave]) {
                    age[wave] -= periodSeconds[wave]
                    periodSeconds[wave] = seas[sea].nextPeriodSeconds()
                    peak[wave] = breakingPeak(seas[sea].nextHeight())
                }
                breaking += peak[wave] * breakingShare(age[wave], periodSeconds[wave])
            }
            return breaking
        }

        private fun throughAir(bubbleMillimeters: Float, meters: Float): Float {
            val hertz = Acoustics.getBubbleResonantFrequency(bubbleMillimeters)
            return Acoustics.getAirTransmission(hertz, meters, SEA_CELSIUS, SEA_HUMIDITY_PERCENT)
        }
    }

    /**
     * Waves of one kind arriving at the beach, such as a long swell from a far storm or short waves from the
     * local wind
     *
     * @param periodSeconds the usual time between waves
     * @param height the usual height of the waves, where a breaking power of 1 is as loud as the shipped big waves
     */
    private class Sea(private val random: Random, private val periodSeconds: Float, private val height: Float) {
        private val offsetsHertz = FloatArray(COMPONENTS) {
            BANDWIDTH / periodSeconds * (it - (COMPONENTS - 1) / 2f) / COMPONENTS
        }
        private val phases = FloatArray(COMPONENTS) { random.nextFloat() * 2f * PI.toFloat() }
        // WHY: After several hours a float can no longer advance by one control step, freezing the wave groups
        private var time = random.nextFloat() * 1000.0
        private val untilWave = Countdown(random.nextFloat() * periodSeconds)

        /**
         * The height of the last wave to break
         */
        var waveHeight = 0f
            private set

        /**
         * The period of the last wave to break
         */
        var wavePeriodSeconds = 0f
            private set

        /**
         * @return true when a wave breaks during this step
         */
        fun advance(seconds: Float): Boolean {
            time += seconds
            if (!untilWave.advance(seconds)) {
                return false
            }
            wavePeriodSeconds = nextPeriodSeconds()
            untilWave.restart(wavePeriodSeconds)
            waveHeight = nextHeight()
            return true
        }

        fun nextPeriodSeconds(): Float {
            return periodSeconds * random.nextFloat(0.9f, 1.1f)
        }

        /**
         * @return the height of a wave breaking now, anywhere along the beach
         */
        fun nextHeight(): Float {
            return height * groupHeight()
        }

        /* WHY: Waves of nearly the same period drift in and out of step, so the heights rise and fall in groups.
         * The waves' envelope is the size of the sum of their slowly turning offsets. */
        private fun groupHeight(): Float {
            var real = 0.0
            var imaginary = 0.0
            for (i in 0 until COMPONENTS) {
                val angle = 2 * PI * offsetsHertz[i] * time + phases[i]
                real += cos(angle)
                imaginary += sin(angle)
            }
            return sqrt((real * real + imaginary * imaginary) / COMPONENTS).toFloat()
        }

        private companion object {
            const val COMPONENTS = 6

            // WHY: A swell holds periods within about 15% of each other, so groups last several waves
            const val BANDWIDTH = 0.15f
        }
    }

    /**
     * A wave which is breaking, from the moment its crest curls over until its foam has burst
     */
    private class Breaker : Voice() {
        val pan = Pan(0.5f)

        /**
         * The power the breaking takes from the wave, which goes into the air bubbles it traps
         */
        var breaking = 0f
            private set

        /**
         * How much foam is left on the water
         */
        var foam = 0f
            private set

        private var age = 0f
        private var peak = 0f
        private var periodSeconds = 0f

        fun start(height: Float, periodSeconds: Float, panPosition: Float) {
            isActive = true
            pan.moveTo(panPosition)
            age = 0f
            foam = 0f
            peak = breakingPeak(height)
            this.periodSeconds = periodSeconds
        }

        fun advance(seconds: Float) {
            age += seconds
            breaking = peak * breakingShare(age, periodSeconds)
            foam += (breaking - foam / FOAM_SECONDS) * seconds
            if (age > (CURL_SHARE + RUN_SHARE) * periodSeconds && foam < peak * 0.001f) {
                isActive = false
            }
        }
    }

    /**
     * The power of the bubbles heard in one ear
     */
    private class Layers {
        var large = 0f
            private set
        var medium = 0f
            private set
        var small = 0f
            private set
        private var largeTarget = 0f
        private var mediumTarget = 0f
        private var smallTarget = 0f

        fun clear() {
            largeTarget = 0f
            mediumTarget = 0f
            smallTarget = 0f
        }

        /**
         * The plunging crest traps large pockets of air, which the turbulence then breaks into smaller ones, while
         * the smallest bubbles fizz in the foam left behind
         *
         * @param largePower the breaking power heard, which goes into the large bubbles
         * @param foamPower the foam heard, which holds the smallest bubbles
         */
        fun add(largePower: Float, mediumPower: Float, foamPower: Float) {
            largeTarget += largePower
            mediumTarget += mediumPower
            smallTarget += foamPower * FOAM
        }

        fun add(breaker: Breaker, earPower: Float) {
            add(breaker.breaking * earPower, breaker.breaking * earPower, breaker.foam * earPower)
        }

        // WHY: Waves break over about half a second, so levels set every control step change too little to click
        fun update() {
            large = sqrt(largeTarget) * BODY
            medium = sqrt(mediumTarget) * WASH
            small = sqrt(smallTarget)
        }

        private companion object {
            const val BODY = 0.92f
            const val WASH = 0.44f
            const val FOAM = 0.003f
        }
    }

    /**
     * The sound of the bubbles in the water, each of which rings at a pitch set by its size
     */
    private class Surf(seed: Int) {
        private val noise = WhiteNoiseSource(seed)
        private var tunedSampleRate = 0
        private var largeStep = 0f
        private var mediumStep = 0f
        private var sprayStep = 0f
        private var rumbleStep = 0f
        private var large1 = 0f
        private var large2 = 0f
        private var medium1 = 0f
        private var medium2 = 0f
        private var spray = 0f
        private var rumble = 0f

        // WHY: The filters are written out, as calling a filter object per stage on every sample costs too much
        fun next(shared: Float, layers: Layers, sampleRate: Int): Float {
            if (sampleRate != tunedSampleRate) {
                tune(sampleRate)
            }
            // WHY: Both ears hear partly the same surf
            val white = EARS.mix(shared, noise.next())
            large1 += largeStep * (white - large1)
            large2 += largeStep * (large1 - large2)
            medium1 += mediumStep * (white - medium1)
            medium2 += mediumStep * (medium1 - medium2)
            // WHY: What a medium bubble rings above its pitch is left to the smaller bubbles
            spray += sprayStep * (white - medium1 - spray)
            val surf = large2 * layers.large + medium2 * layers.medium + spray * layers.small
            rumble += rumbleStep * (surf - rumble)
            return surf - rumble
        }

        private fun tune(sampleRate: Int) {
            largeStep = onePoleStep(Acoustics.getBubbleResonantFrequency(LARGE_BUBBLE_MILLIMETERS), sampleRate)
            mediumStep = onePoleStep(Acoustics.getBubbleResonantFrequency(MEDIUM_BUBBLE_MILLIMETERS), sampleRate)
            sprayStep = onePoleStep(Acoustics.getBubbleResonantFrequency(SPRAY_MILLIMETERS), sampleRate)
            rumbleStep = onePoleStep(RUMBLE_HERTZ, sampleRate)
            tunedSampleRate = sampleRate
        }

        private companion object {
            val EARS = PowerBlend(sharedPower = 0.6f)
            const val RUMBLE_HERTZ = 32f
        }
    }

    companion object {
        private const val LARGE_BUBBLE_MILLIMETERS = 7f
        private const val MEDIUM_BUBBLE_MILLIMETERS = 2f
        private const val SPRAY_MILLIMETERS = 0.3f
        private const val CURL_SHARE = 0.12f
        private const val RUN_SHARE = 0.4f

        // WHY: Foam bubbles burst after a second or two
        private const val FOAM_SECONDS = 1.5f

        // WHY: Someone sitting on the sand is about 30 m from where the waves break
        private const val SHORE_METERS = 30f
        private const val BEACH_HALF_LENGTH_METERS = 400f

        // WHY: A wave crest in the surf holds together for a few wavelengths, about 80 m, so stretches further apart break out of step
        private const val CREST_METERS = 80f
        private const val SEA_CELSIUS = 15f
        private const val SEA_HUMIDITY_PERCENT = 80f
        private const val MAX_BREAKERS = 8
        private const val SWELL_SECONDS = 9f
        private const val SWELL_HEIGHT = 1.6f
        private const val WIND_SEA_SECONDS = 4.5f
        private const val WIND_SEA_HEIGHT = 0.64f
        private const val VOLUME = 1.05f

        // WHY: A wave carries energy in proportion to its height squared, and breaking spends it over one period
        private fun breakingPeak(height: Float): Float {
            return height * height
        }

        /**
         * @return the share of its peak power a wave is breaking with at this age: it curls over, then the broken
         * wave keeps losing height as it runs up the shallowing beach
         */
        private fun breakingShare(age: Float, periodSeconds: Float): Float {
            val curlSeconds = CURL_SHARE * periodSeconds
            val runSeconds = RUN_SHARE * periodSeconds
            return when {
                age < curlSeconds -> {
                    val progress = age / curlSeconds
                    progress * progress * (3f - 2f * progress)
                }

                age < curlSeconds + runSeconds -> 1f - (age - curlSeconds) / runSeconds
                else -> 0f
            }
        }
    }
}
