package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.random.nextFloat
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A cricket closing its wings, where the scraper on one wing rubs along the file on the other and sets the
 * harp of the wing ringing at its natural pitch
 *
 * @param freeHertz the pitch of the harp when the scraper is not pressing on it
 * @param trill the most strokes in a row and the seconds between runs of them, for a cricket which trills
 * instead of chirping
 * @param hasOvertone false for a cricket so far away that the octave above its pitch is too faint to hear
 */
class CricketChirp(
    private val random: Random,
    private val freeHertz: Float = FREE_HERTZ,
    temperatureCelsius: Float = REFERENCE_CELSIUS,
    private val trill: Trill? = null,
    private val hasOvertone: Boolean = true
) {
    class Trill(val mostStrokes: Int, val restSeconds: Float)

    // WHY: A float loses precision quickly, which would let the overtone drift away from the pitch
    private var wingPhase = 0.0
    private val mostStrokes = trill?.mostStrokes ?: STROKES
    private val scrape = FloatArray(mostStrokes)
    private val impact = FloatArray(mostStrokes)
    private val friction = FloatArray(mostStrokes)

    // WHY: Crickets are cold blooded, so their muscles, and with them the whole song, speed up with temperature
    private val tempo = chirpsPerMinute(temperatureCelsius) / chirpsPerMinute(REFERENCE_CELSIUS)
    private var strokes = STROKES
    private var nextChirpSeconds = 0f
    private var stroke = 0
    private var ringing = 0f
    private var decay = 0f
    private var sampleSeconds = 0f
    private var strikeSeconds = 0f
    private var tunedRate = 0

    var seconds = 0f
        private set
    var steadyLevel = 0f
        private set

    init {
        startChirp()
    }

    fun next(sampleRate: Int): Float {
        if (seconds >= nextChirpSeconds) startChirp()
        if (sampleRate != tunedRate) {
            tunedRate = sampleRate
            decay = exp(-1f / (sampleRate * RING_SECONDS))
            sampleSeconds = 1f / sampleRate
        }
        val time = seconds
        seconds += sampleSeconds
        if (stroke >= strokes) return 0f
        val age = time - strikeSeconds
        if (age > RELEASE_SECONDS) {
            stroke++
            strikeSeconds = strikeTime(stroke)
            return 0f
        }
        if (age < -CLOSING_SECONDS) return 0f

        val speed = closingSpeed(age)
        steadyLevel = scrape[stroke] * speed * speed
        val contact = (1f - abs(age) * PER_CONTACT_SECOND).coerceAtLeast(0f)
        ringing = maxOf(ringing * decay, impact[stroke] * contact)
        val load = load(age)
        val phase = wingPhase.toFloat()
        val hertz = if (load > 0f) loadedHertz(freeHertz, load) else freeHertz
        wingPhase += hertz * sampleSeconds
        if (wingPhase >= 1.0) wingPhase -= 1.0
        val fundamental = (steadyLevel + ringing) * SineTable.sine(phase)
        if (!hasOvertone) {
            return fundamental
        }
        return fundamental + (steadyLevel * STEADY_OVERTONE + ringing * RINGING_OVERTONE) * SineTable.sine(2f * phase)
    }

    /**
     * @return how hard the scraper rubs along the file at this time into the chirp, from both its sliding and the
     * moment of each strike
     */
    fun frictionLevel(time: Float): Float {
        var level = RESTING_FRICTION
        for (i in 0 until strokes) {
            val age = time - strikeTime(i)
            val contact = exp(-abs(age) / FRICTION_CONTACT_SECONDS)
            level += friction[i] * (SLIDING_FRICTION * closingSpeed(age) + STRIKE_FRICTION * contact)
        }
        return level
    }

    private fun load(age: Float): Float {
        return (1f - abs(age - PEAK_LOAD_SECONDS) * PER_LOAD_SECOND).coerceAtLeast(0f)
    }

    private fun closingSpeed(age: Float): Float {
        val progress = (age + CLOSING_SECONDS) * PER_CLOSING_SECOND
        return if (progress in 0f..1f) SineTable.bump(progress) else 0f
    }

    // WHY: The wing muscles tire through a chirp, so each stroke comes a little later than the last
    private fun strikeTime(index: Int): Float = index * (STROKE_SECONDS + TIRING_SECONDS_PER_STROKE * index) / tempo

    private fun startChirp() {
        strokes = if (trill == null) STROKES else 2 + random.nextInt(trill.mostStrokes - 1)
        for (i in 0 until strokes) {
            // WHY: The wing muscles take a stroke to reach full strength
            val strength = minOf(1f, i * WARMING_PER_STROKE + FIRST_STROKE_STRENGTH)
            scrape[i] = SCRAPE_LEVEL * strength * random.nextGain(STROKE_SPREAD_DECIBELS)
            val strike = FIRST_STRIKE + (1f - FIRST_STRIKE) * (i + 1f) / strokes
            impact[i] = strike * random.nextGain(STROKE_SPREAD_DECIBELS)
            friction[i] = random.nextGain(FRICTION_SPREAD_DECIBELS)
        }
        stroke = 0
        strikeSeconds = 0f
        seconds = -LEAD_SECONDS
        val chirpSeconds = if (trill == null) {
            60f / chirpsPerMinute(REFERENCE_CELSIUS) / tempo
        } else {
            strikeTime(strokes) + trill.restSeconds
        }
        nextChirpSeconds = chirpSeconds * random.nextFloat(1f - TIMING_SPREAD, 1f + TIMING_SPREAD) - LEAD_SECONDS
    }

    companion object {
        const val FREE_HERTZ = 4050f
        private const val STROKES = 4
        private const val REFERENCE_CELSIUS = 20f
        private const val LOADED_MASS = 0.205f
        private const val LEAD_SECONDS = 0.045f
        private const val CLOSING_SECONDS = 0.027f
        private const val CONTACT_SECONDS = 0.005f
        private const val RING_SECONDS = 0.0027f
        private const val RELEASE_SECONDS = 0.016f
        private const val PER_CONTACT_SECOND = 1f / CONTACT_SECONDS
        private const val PEAK_LOAD_SECONDS = 0.0005f
        private const val PER_LOAD_SECOND = 1f / 0.006f
        private const val STROKE_SECONDS = 0.0438f
        private const val TIRING_SECONDS_PER_STROKE = 0.00155f
        private const val WARMING_PER_STROKE = 0.65f
        private const val FIRST_STROKE_STRENGTH = 0.06f
        private const val SCRAPE_LEVEL = 0.41f
        private const val FIRST_STRIKE = 0.125f
        private const val STEADY_OVERTONE = 0.22f
        private const val RINGING_OVERTONE = 0.04f
        private const val RESTING_FRICTION = 0.012f
        private const val FRICTION_CONTACT_SECONDS = 0.006f
        private const val SLIDING_FRICTION = 0.21f
        private const val STRIKE_FRICTION = 0.8f
        private const val PER_CLOSING_SECOND = 1f / (CLOSING_SECONDS - CONTACT_SECONDS)
        private const val STROKE_SPREAD_DECIBELS = 2f
        private const val FRICTION_SPREAD_DECIBELS = 5f
        private const val TIMING_SPREAD = 0.05f

        /**
         * @param load from 0 (the scraper is free) to 1 (it presses hardest)
         */
        fun loadedHertz(freeHertz: Float, load: Float): Float {
            // WHY: The scraper adds its mass to the harp while pressing on it, which lowers the pitch
            return freeHertz / sqrt(1f + LOADED_MASS * load)
        }

        // WHY: Dolbear's law, where a cricket chirps 4 times a minute faster for every degree Fahrenheit
        private fun chirpsPerMinute(celsius: Float): Float {
            val fahrenheit = celsius * 9f / 5f + 32f
            return 4f * fahrenheit - 160f
        }
    }
}

/**
 * The rasp of the scraper rubbing along the file, heard through the wing which it presses on
 */
class ChirpHiss(private val chirp: CricketChirp, seed: Int) : SpectralSampleStream(seed, BLOCK_SIZE) {
    private val amplitudes = FloatArray(SHAPE.size)

    override fun fillSpectrum(sampleRate: Int) {
        val friction = chirp.frictionLevel(chirp.seconds + hop / sampleRate.toFloat())
        for (i in amplitudes.indices) {
            amplitudes[i] = SHAPE[i] * friction
        }
        addBands(sampleRate, amplitudes, LOWEST_HERTZ, BAND_HERTZ, 0.064f)
    }

    private companion object {
        const val BLOCK_SIZE = 256
        const val LOWEST_HERTZ = 2930f
        const val BAND_HERTZ = 172f
        const val BANDS = 11

        // WHY: Rubbing happens while the scraper presses on the wing, so the wing rings at about its half loaded pitch
        private val WING_HERTZ = CricketChirp.loadedHertz(CricketChirp.FREE_HERTZ, 0.5f)

        // WHY: The scraper pressing on the wing damps it, so it rings over a wider range than when struck
        private const val PRESSED_QUALITY = 4f

        // WHY: The same total power as the rasp heard in the recording
        private const val POWER = 1.787f

        val SHAPE = FloatArray(BANDS) {
            val ratio = (LOWEST_HERTZ + it * BAND_HERTZ) / WING_HERTZ
            val reactance = PRESSED_QUALITY * (ratio - 1f / ratio)
            1f / sqrt(1f + reactance * reactance)
        }.also { it.scaleToPower(POWER) }
    }
}
