package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams

import com.kylecorry.sol.math.interpolation.Interpolation
import com.kylecorry.sol.math.random.nextExponential
import com.kylecorry.sol.math.random.nextFloat
import com.kylecorry.sol.math.random.nextRadiusInRing
import com.kylecorry.sol.science.acoustics.Acoustics
import com.kylecorry.sol.science.meteorology.Meteorology
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Distant thunder, heard as the shock waves from every part of a crooked lightning channel arrive one after
 * another, each from further away and so later and duller than the last
 */
class ThunderAudioStream(seed: Int = 0) : SpectralSampleStream(seed + 1) {

    private val random = Random(seed + 10)
    private val flashes = Array(MAX_FLASHES) { Channel(random) }
    private val bandEnergy = FloatArray(CENTERS.size)
    private val directEnergy = FloatArray(CENTERS.size)
    private val bandAmplitudes = FloatArray(CENTERS.size)
    private var blocksUntilFlash = FIRST_DELAY_BLOCKS

    override fun fillSpectrum(sampleRate: Int) {
        val seconds = HOP / sampleRate.toFloat()
        // WHY: Lightning flashes at random, whether or not the thunder of the last flash is still rolling
        if (--blocksUntilFlash <= 0) {
            flashes.firstOrNull { !it.isRolling }?.strike()
            val gapSeconds = random.nextExponential(AVERAGE_GAP_SECONDS)
            blocksUntilFlash = 1 + (gapSeconds / seconds).toInt()
        }
        val kept = exp(-seconds / ECHO_SECONDS)
        var loudest = 0f
        for (band in CENTERS.indices) {
            bandEnergy[band] *= kept
            loudest = maxOf(loudest, bandEnergy[band])
        }
        directEnergy.fill(0f)
        var isRolling = false
        for (flash in flashes) {
            if (flash.isRolling) {
                flash.addArrivals(seconds, directEnergy)
                isRolling = true
            }
        }
        if (!isRolling && loudest < SILENT_ENERGY) {
            return
        }
        /* WHY: About half of the sound comes straight to the listener, and the rest bounces off the ground, hills
         * and clouds first, so each arrival is a sharp clap followed by a smeared echo */
        val echoesPerBlock = ECHO_SECONDS / seconds
        for (band in CENTERS.indices) {
            val arrived = directEnergy[band]
            bandEnergy[band] += arrived * (1f - DIRECT_SHARE)
            bandAmplitudes[band] = sqrt(bandEnergy[band] + arrived * DIRECT_SHARE * echoesPerBlock)
        }
        addUnevenBands(sampleRate, CENTERS, TOP_HZ) { band, blend ->
            val level = Interpolation.lerp(blend, bandAmplitudes[band], bandAmplitudes[band + 1])
            // WHY: Each band level is its total, which is spread over more bins the wider the band is
            level * VOLUME / sqrt(Interpolation.lerp(blend, WIDTHS[band], WIDTHS[band + 1]))
        }
    }

    /**
     * The path of the lightning, as a chain of straight pieces, each of which is crooked on a smaller scale. The
     * listener is at the origin, and z is up.
     */
    private class Channel(private val random: Random) {
        private val nearMeters = FloatArray(MAX_PIECES)
        private val farMeters = FloatArray(MAX_PIECES)
        private val loudness = FloatArray(MAX_PIECES)
        private val shockPower = FloatArray(CENTERS.size)
        private var pieces = 0
        private var heard = 0
        private var firstRinging = 0
        private var heardMeters = 0f
        private val trunkTip = Vector()
        private val trunkHeading = Vector()
        private val branchTip = Vector()
        private val branchHeading = Vector()

        val isRolling: Boolean
            get() = firstRinging < pieces

        fun strike() {
            setShockPower()
            pieces = 0
            traceChannel()
            heard = 0
            firstRinging = 0
            heardMeters = nearMeters[0]
        }

        private fun setShockPower() {
            // WHY: A stroke which heats the air with more energy per meter makes a wider shock, which is lower
            val energyPerMeter = exp(random.nextFloat(LN_WEAKEST_JOULES_PER_METER, LN_STRONGEST_JOULES_PER_METER))
            val shockHertz = Meteorology.getThunderFrequency(energyPerMeter)
            for (band in CENTERS.indices) {
                shockPower[band] = Acoustics.getNWavePower(CENTERS[band], shockHertz) * KINKED_POWER[band]
            }
        }

        private fun traceChannel() {
            // WHY: Flashes are spread evenly over the ground around the listener, so there are more of them further away
            val groundMeters = random.nextRadiusInRing(NEAREST_METERS, FARTHEST_METERS)
            val sideAngle = random.nextFloat() * 2f * PI.toFloat()
            // WHY: Most flashes never reach the ground and run sideways through the cloud, which rumbles without a crack
            if (random.nextFloat() < IN_CLOUD_SHARE) {
                val height = random.nextFloat(IN_CLOUD_LOWEST_METERS, IN_CLOUD_HIGHEST_METERS)
                trunkTip.set(groundMeters, 0f, height)
                trunkHeading.set(cos(sideAngle), sin(sideAngle), 0f)
                walk(
                    trunkTip,
                    trunkHeading,
                    power = 1f,
                    sideAngle = sideAngle,
                    cloudMeters = height,
                    spreadMeters = random.nextFloat(IN_CLOUD_SHORTEST_SPREAD_METERS, IN_CLOUD_LONGEST_SPREAD_METERS),
                    canBranch = false
                )
            } else {
                trunkTip.set(groundMeters, 0f, 0f)
                trunkHeading.set(0f, 0f, 1f)
                walk(
                    trunkTip,
                    trunkHeading,
                    power = 1f,
                    sideAngle = sideAngle,
                    cloudMeters = random.nextFloat(CHARGE_LOWEST_METERS, CHARGE_HIGHEST_METERS),
                    spreadMeters = random.nextFloat(GROUND_SHORTEST_SPREAD_METERS, GROUND_LONGEST_SPREAD_METERS),
                    canBranch = true
                )
            }
        }

        private class Vector(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
            fun set(x: Float, y: Float, z: Float) {
                this.x = x
                this.y = y
                this.z = z
            }

            fun length(): Float = sqrt(x * x + y * y + z * z)

            fun normalize() {
                val length = length()
                x /= length
                y /= length
                z /= length
            }
        }

        /**
         * Grows the channel from its tip until it has run the spread through the cloud, or for a branch, until it
         * fizzles. The tip and heading are moved along with it.
         */
        @Suppress("LongParameterList")
        private fun walk(
            at: Vector,
            heading: Vector,
            power: Float,
            sideAngle: Float,
            cloudMeters: Float,
            spreadMeters: Float,
            canBranch: Boolean
        ) {
            var spread = 0f
            while (pieces < MAX_PIECES && spread < spreadMeters) {
                val isInCloud = at.z >= cloudMeters
                turn(heading, isInCloud, canBranch, sideAngle)
                // WHY: The channel holds its course for tens to hundreds of meters between larger turns
                val pieceMeters = exp(random.nextFloat(LN_SHORTEST, LN_LONGEST))
                val from = at.length()
                at.x += heading.x * pieceMeters
                at.y += heading.y * pieceMeters
                at.z = maxOf(0f, at.z + heading.z * pieceMeters)
                val to = at.length()
                spread += if (isInCloud || !canBranch) pieceMeters else 0f
                addPiece(from, to, pieceMeters, power)
                if (canBranch && !isInCloud && random.nextFloat() < BRANCH_CHANCE) {
                    // WHY: A branch carries a share of the current, and fizzles out after a few hundred meters
                    branchTip.set(at.x, at.y, at.z)
                    branchHeading.set(
                        heading.x + random.nextFloat(-1f, 1f),
                        heading.y + random.nextFloat(-1f, 1f),
                        heading.z
                    )
                    walk(
                        branchTip, branchHeading, power * random.nextFloat(0.05f, 0.3f), sideAngle, Float.MAX_VALUE,
                        random.nextExponential(BRANCH_METERS), canBranch = false
                    )
                }
            }
        }

        private fun turn(heading: Vector, isInCloud: Boolean, isLeader: Boolean, sideAngle: Float) {
            heading.x += TORTUOSITY * (random.nextFloat() * 2f - 1f)
            heading.y += TORTUOSITY * (random.nextFloat() * 2f - 1f)
            heading.z += TORTUOSITY * (random.nextFloat() * 2f - 1f)
            if (isInCloud) {
                heading.x += CLOUD_PULL * cos(sideAngle)
                heading.y += CLOUD_PULL * sin(sideAngle)
                heading.z *= 0.5f
            } else if (isLeader) {
                heading.z += GROUND_PULL
            }
            heading.normalize()
        }

        private fun addPiece(from: Float, to: Float, length: Float, power: Float) {
            val near = minOf(from, to)
            val middle = (from + to) / 2f
            var i = pieces
            while (i > 0 && nearMeters[i - 1] > near) {
                nearMeters[i] = nearMeters[i - 1]
                farMeters[i] = farMeters[i - 1]
                loudness[i] = loudness[i - 1]
                i--
            }
            nearMeters[i] = near
            // WHY: Even a piece exactly side on must spread its energy over a nonzero arrival interval
            farMeters[i] = maxOf(from, to, near + 1f)
            loudness[i] = power * length / (middle * middle)
            pieces++
        }

        /**
         * Adds the energy arriving during this block to each band
         */
        fun addArrivals(seconds: Float, energy: FloatArray) {
            val from = heardMeters
            heardMeters += seconds * Acoustics.SPEED_OF_SOUND_METERS_PER_SECOND
            while (heard < pieces && nearMeters[heard] < heardMeters) {
                heard++
            }
            for (i in firstRinging until heard) {
                // WHY: A piece side on to the listener is heard all at once as a clap, and one pointing away as a long roll
                val near = nearMeters[i]
                val far = farMeters[i]
                val arriving = minOf(far, heardMeters) - maxOf(near, from)
                if (arriving <= 0f) {
                    continue
                }
                val share = arriving / (far - near)
                val middle = (near + far) / 2f
                for (band in CENTERS.indices) {
                    val absorbed = exp(-ABSORPTION_NEPERS_PER_METER[band] * middle)
                    energy[band] += shockPower[band] * loudness[i] * share * absorbed
                }
            }
            while (firstRinging < heard && farMeters[firstRinging] <= heardMeters) {
                firstRinging++
            }
        }

        private companion object {
            // WHY: The storm is nearby, about the size of one storm cell, so its nearer flashes are close enough to crack
            const val NEAREST_METERS = 1000f
            val LN_WEAKEST_JOULES_PER_METER = ln(1e5f)
            val LN_STRONGEST_JOULES_PER_METER = ln(5e6f)
            const val FARTHEST_METERS = 6000f
            const val MAX_PIECES = 240
            val LN_SHORTEST = ln(30f)
            val LN_LONGEST = ln(300f)
            const val TORTUOSITY = 0.5f
            const val GROUND_PULL = 0.25f
            const val CLOUD_PULL = 0.25f
            const val IN_CLOUD_SHARE = 0.5f
            const val IN_CLOUD_LOWEST_METERS = 5000f
            const val IN_CLOUD_HIGHEST_METERS = 8000f
            const val IN_CLOUD_SHORTEST_SPREAD_METERS = 8000f
            const val IN_CLOUD_LONGEST_SPREAD_METERS = 20000f

            // WHY: A flash to the ground climbs straight up to the charge in the cloud, then spreads sideways through it
            const val CHARGE_LOWEST_METERS = 2500f
            const val CHARGE_HIGHEST_METERS = 4500f
            const val GROUND_SHORTEST_SPREAD_METERS = 4000f
            const val GROUND_LONGEST_SPREAD_METERS = 14000f
            const val BRANCH_CHANCE = 0.28f
            const val BRANCH_METERS = 400f

            /* WHY: Within each piece the channel kinks every 2 to 40 m. Each straight bit beams its sound sideways
             * like a line source, so averaged over every length and direction the pieces send out less of the
             * frequencies whose wavelengths are shorter than the bits */
            val KINKED_POWER = FloatArray(CENTERS.size) { band ->
                val lengths = 24
                val directions = 48
                var power = 0f
                var meters = 0f
                for (l in 0 until lengths) {
                    val length = exp(ln(2f) + (ln(40f) - ln(2f)) * (l + 0.5f) / lengths)
                    meters += length
                    for (d in 0 until directions) {
                        val facing = (d + 0.5f) / directions
                        val sideways = PI.toFloat() * CENTERS[band] * length * facing /
                                Acoustics.SPEED_OF_SOUND_METERS_PER_SECOND
                        val spread = sin(sideways) / sideways
                        power += length * length * spread * spread / directions
                    }
                }
                power / meters
            }
        }
    }

    companion object {
        private const val VOLUME = 880f
        private const val TOP_HZ = 6200f

        // WHY: Sound bounces off the ground, hills and clouds and is scattered by the wind, so each arrival is smeared out
        private const val ECHO_SECONDS = 0.6f
        private const val DIRECT_SHARE = 0.5f
        private const val SILENT_ENERGY = 1e-16f
        private const val FIRST_DELAY_BLOCKS = 43
        private const val MAX_FLASHES = 2

        // WHY: Lightning strikes at random, about two or three times a minute in an active storm
        private const val AVERAGE_GAP_SECONDS = 20f

        private val CENTERS = FloatArray(17) {
            if (it < 5) 54f + 21.5f * it else 183f * 1.342f.pow(it - 5)
        }
        private val WIDTHS = FloatArray(CENTERS.size) {
            if (it < 5) 1f else CENTERS[it] * 0.0138f
        }
        private val ABSORPTION_NEPERS_PER_METER = FloatArray(CENTERS.size) {
            Acoustics.getAtmosphericAbsorption(CENTERS[it], celsius = 20f, humidityPercent = 70f) * ln(10f) / 10f
        }
    }
}
