package com.kylecorry.trail_sense.tools.tides.infrastructure.model

import android.content.Context
import android.util.Size
import androidx.core.graphics.alpha
import androidx.core.graphics.blue
import androidx.core.graphics.green
import androidx.core.graphics.red
import com.kylecorry.andromeda.bitmaps.ImagePixelReader
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.andromeda.files.AssetFileSystem
import com.kylecorry.luna.cache.MemoryLRUCache
import com.kylecorry.sol.math.MathExtensions.roundPlaces
import com.kylecorry.sol.math.arithmetic.Arithmetic.wrap
import com.kylecorry.sol.science.oceanography.TidalHarmonic
import com.kylecorry.sol.science.oceanography.TideConstituent
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.andromeda_temp.GeographicImageUtils
import com.kylecorry.trail_sense.shared.data.AssetInputStreamable
import com.kylecorry.trail_sense.shared.data.EncodedDataImageReader
import com.kylecorry.trail_sense.shared.data.GeographicImageSource
import com.kylecorry.trail_sense.shared.data.SingleImageReader

object TideModel {

    private val cache = MemoryLRUCache<PixelCoordinate, List<TidalHarmonic>>(size = 5)
    private val locationToPixelCache = MemoryLRUCache<Coordinate, PixelCoordinate?>(size = 20)

    private val size = Size(1440, 720)
    private val condensedSize = Size(128, 172)
    private const val SEARCH_SIZE = 8
    private const val CONSTITUENTS_PER_IMAGE = 3
    private const val CENTIMETERS_PER_METER = 100f

    private val source = GeographicImageSource(
        EncodedDataImageReader(
            SingleImageReader(size, AssetInputStreamable("tides/tide-indices-1-2.webp")),
            decoder = EncodedDataImageReader.scaledDecoder(1.0, 0.0, false),
            maxChannels = 2
        ),
        precision = 0,
        valuePixelOffset = 0.25f,
        interpolationOrder = 0
    )

    private val imageReader = ImagePixelReader(condensedSize, interpolate = false)

    /**
     * @param maximum the amplitude (cm) of the top level, or for a constituent with a reference, the ratio of its
     * amplitude to the reference's
     * @param reference the constituent whose amplitude and phase this constituent's are relative to
     */
    private class StoredConstituent(
        val constituent: TideConstituent,
        val maximum: Double,
        val levels: Int = 255,
        val reference: TideConstituent? = null
    ) {
        fun amplitude(level: Int): Double {
            val fraction = level.toDouble() / levels
            return fraction * fraction * maximum
        }

        fun phase(level: Int): Double {
            return level.toDouble() / levels * 360 - 180
        }
    }

    private class Phasor(val amplitude: Double, val phase: Double)

    private val storedConstituents = listOf(
        StoredConstituent(TideConstituent.TWO_N2, 4.0, reference = TideConstituent.N2),
        StoredConstituent(TideConstituent.J1, 4.0, reference = TideConstituent.K1),
        StoredConstituent(TideConstituent.K1, 293.3113265854845),
        StoredConstituent(TideConstituent.K2, 4.0, reference = TideConstituent.S2),
        StoredConstituent(TideConstituent.M2, 474.86597380270075),
        StoredConstituent(TideConstituent.M4, 136.47406850713318),
        StoredConstituent(TideConstituent.MF, 26.57222851875556, levels = 63),
        StoredConstituent(TideConstituent.MM, 38.84598464044905, levels = 63),
        StoredConstituent(TideConstituent.N2, 4.0, reference = TideConstituent.M2),
        StoredConstituent(TideConstituent.O1, 163.94115063214653),
        StoredConstituent(TideConstituent.P1, 4.0, reference = TideConstituent.K1),
        StoredConstituent(TideConstituent.Q1, 4.0, reference = TideConstituent.O1),
        StoredConstituent(TideConstituent.S1, 368.84208613373994, levels = 63),
        StoredConstituent(TideConstituent.S2, 321.04079565433807),
        StoredConstituent(TideConstituent.SA, 360.6890664468158, levels = 63),
        StoredConstituent(TideConstituent.SSA, 8.62799275024558, levels = 63),
        StoredConstituent(TideConstituent.T2, 4.0, reference = TideConstituent.S2),
    )

    private val storedByConstituent = storedConstituents.associateBy { it.constituent }

    private data class LargeAmplitude(
        val constituent: TideConstituent,
        val x: Int,
        val y: Int,
        val amplitude: Double
    )

    private val largeAmplitudes = listOf(
        LargeAmplitude(TideConstituent.S1, 60, 29, 1598.0),
        LargeAmplitude(TideConstituent.S1, 61, 29, 1828.0),
        LargeAmplitude(TideConstituent.S1, 62, 29, 867.0),
        LargeAmplitude(TideConstituent.S1, 64, 29, 619.0),
        LargeAmplitude(TideConstituent.S1, 65, 29, 1150.0),
        LargeAmplitude(TideConstituent.S1, 66, 29, 1612.0),
        LargeAmplitude(TideConstituent.S1, 41, 95, 3480.0),
        LargeAmplitude(TideConstituent.S1, 42, 95, 1946.0),
        LargeAmplitude(TideConstituent.S1, 43, 95, 1329.0),
        LargeAmplitude(TideConstituent.S1, 46, 95, 508.0),
        LargeAmplitude(TideConstituent.S1, 53, 95, 3233.0),
        LargeAmplitude(TideConstituent.S1, 54, 95, 4575.0),
        LargeAmplitude(TideConstituent.S1, 57, 95, 2436.0),
        LargeAmplitude(TideConstituent.S1, 58, 95, 883.0),
        LargeAmplitude(TideConstituent.S2, 60, 29, 3101.0),
        LargeAmplitude(TideConstituent.S2, 61, 29, 3030.0),
        LargeAmplitude(TideConstituent.S2, 62, 29, 1238.0),
        LargeAmplitude(TideConstituent.S2, 64, 29, 1650.0),
        LargeAmplitude(TideConstituent.S2, 65, 29, 2097.0),
        LargeAmplitude(TideConstituent.S2, 66, 29, 2851.0),
        LargeAmplitude(TideConstituent.S2, 41, 95, 2911.0),
        LargeAmplitude(TideConstituent.S2, 42, 95, 2112.0),
        LargeAmplitude(TideConstituent.S2, 43, 95, 2626.0),
        LargeAmplitude(TideConstituent.S2, 46, 95, 516.0),
        LargeAmplitude(TideConstituent.S2, 53, 95, 2636.0),
        LargeAmplitude(TideConstituent.S2, 54, 95, 2509.0),
        LargeAmplitude(TideConstituent.S2, 55, 95, 1184.0),
        LargeAmplitude(TideConstituent.S2, 57, 95, 1681.0),
        LargeAmplitude(TideConstituent.S2, 58, 95, 559.0),
        LargeAmplitude(TideConstituent.SA, 60, 29, 1361.0),
        LargeAmplitude(TideConstituent.SA, 61, 29, 1069.0),
        LargeAmplitude(TideConstituent.SA, 64, 29, 996.0),
        LargeAmplitude(TideConstituent.SA, 65, 29, 843.0),
        LargeAmplitude(TideConstituent.SA, 66, 29, 1106.0),
    )

    suspend fun getHarmonics(
        context: Context,
        location: Coordinate
    ): TideModelResult? = onIO {
        val pixel = locationToPixelCache.getOrPut(
            Coordinate(
                location.latitude.roundPlaces(1),
                location.longitude.roundPlaces(1)
            )
        ) {
            GeographicImageUtils.getNearestPixelOfAsset(
                source,
                context,
                location,
                "tides/tide-indices-1-2.webp",
                SEARCH_SIZE,
                hasValue = { it.red > 0 || it.green > 0 },
                hasMappedValue = { it[0] > 0f || it[1] > 0f }
            )
        } ?: return@onIO null

        val harmonics = cache.getOrPut(pixel) { load(context, pixel) }
        TideModelResult(source.getLocation(pixel), TideGaugeCorrections.correct(harmonics, location))
    }

    private suspend fun load(
        context: Context,
        pixel: PixelCoordinate
    ): List<TidalHarmonic> = onIO {
        val indices = source.read(pixel)
        val x = indices[0].toInt() - 1
        val y = indices[1].toInt() - 1

        val stored = mutableMapOf<TideConstituent, Phasor>()
        val fileSystem = AssetFileSystem(context)
        storedConstituents.chunked(CONSTITUENTS_PER_IMAGE).forEachIndexed { group, constituents ->
            val first = group * CONSTITUENTS_PER_IMAGE + 1
            val last = first + CONSTITUENTS_PER_IMAGE - 1
            val amplitudePixel = fileSystem.stream("tides/tide-amplitudes-$first-$last.webp")
                .use { imageReader.getPixel(it, x.toFloat(), y.toFloat(), false) } ?: return@forEachIndexed
            val phasePixel = fileSystem.stream("tides/tide-phases-$first-$last.webp")
                .use { imageReader.getPixel(it, x.toFloat(), y.toFloat(), false) } ?: return@forEachIndexed

            constituents.forEachIndexed { j, constituent ->
                val largeAmplitude = largeAmplitudes.firstOrNull {
                    it.constituent == constituent.constituent && it.x == x && it.y == y
                }?.amplitude
                stored[constituent.constituent] = Phasor(
                    largeAmplitude ?: constituent.amplitude(getColorIndex(amplitudePixel, j)),
                    constituent.phase(getColorIndex(phasePixel, j))
                )
            }
        }

        storedConstituents.mapNotNull { constituent ->
            val phasor = resolve(constituent.constituent, stored) ?: return@mapNotNull null
            TidalHarmonic(
                constituent.constituent,
                (phasor.amplitude / CENTIMETERS_PER_METER).toFloat(),
                wrap(phasor.phase, 0.0, 360.0).toFloat()
            )
        }
    }

    private fun resolve(constituent: TideConstituent, stored: Map<TideConstituent, Phasor>): Phasor? {
        val phasor = stored[constituent] ?: return null
        val reference = storedByConstituent[constituent]?.reference ?: return phasor
        val referencePhasor = resolve(reference, stored) ?: return null
        return Phasor(phasor.amplitude * referencePhasor.amplitude, phasor.phase + referencePhasor.phase)
    }

    private fun getColorIndex(color: Int, index: Int): Int {
        return when (index) {
            0 -> color.red
            1 -> color.green
            2 -> color.blue
            3 -> color.alpha
            else -> 0
        }
    }

}
