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
import com.kylecorry.sol.math.ComplexNumber
import com.kylecorry.sol.math.MathExtensions.roundPlaces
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

    private val storedConstituents = listOf(
        StoredConstituent(TideConstituent.J1, 4.0, reference = TideConstituent.K1),
        StoredConstituent(TideConstituent.K1, 293.3113265854845),
        StoredConstituent(TideConstituent.K2, 4.0, reference = TideConstituent.S2),
        StoredConstituent(TideConstituent.M2, 474.86597380270075),
        StoredConstituent(TideConstituent.M4, 136.47406850713318),
        StoredConstituent(TideConstituent.MF, 20.88603423698092, levels = 63),
        StoredConstituent(TideConstituent.MM, 16.035367287535355, levels = 63),
        StoredConstituent(TideConstituent.N2, 4.0, reference = TideConstituent.M2),
        StoredConstituent(TideConstituent.O1, 163.94115063214653),
        StoredConstituent(TideConstituent.Q1, 4.0, reference = TideConstituent.O1),
        StoredConstituent(TideConstituent.S2, 183.87443592927175),
        StoredConstituent(TideConstituent.SA, 38.72791012552456, levels = 63),
        StoredConstituent(TideConstituent.SSA, 3.399546967295074, levels = 63),
    )

    private val storedByConstituent = storedConstituents.associateBy { it.constituent }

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
        val corrected = TideGaugeCorrections.correct(harmonics, location)
        TideModelResult(source.getLocation(pixel), MinorTideInference.infer(corrected))
    }

    private suspend fun load(
        context: Context,
        pixel: PixelCoordinate
    ): List<TidalHarmonic> = onIO {
        val indices = source.read(pixel)
        val x = indices[0].toInt() - 1
        val y = indices[1].toInt() - 1

        val stored = mutableMapOf<TideConstituent, ComplexNumber>()
        val fileSystem = AssetFileSystem(context)
        storedConstituents.chunked(CONSTITUENTS_PER_IMAGE).forEachIndexed { group, constituents ->
            val first = group * CONSTITUENTS_PER_IMAGE + 1
            val last = first + CONSTITUENTS_PER_IMAGE - 1
            val amplitudePixel = fileSystem.stream("tides/tide-amplitudes-$first-$last.webp")
                .use { imageReader.getPixel(it, x.toFloat(), y.toFloat(), false) } ?: return@forEachIndexed
            val phasePixel = fileSystem.stream("tides/tide-phases-$first-$last.webp")
                .use { imageReader.getPixel(it, x.toFloat(), y.toFloat(), false) } ?: return@forEachIndexed

            constituents.forEachIndexed { j, constituent ->
                val amplitude = constituent.amplitude(getColorIndex(amplitudePixel, j))
                stored[constituent.constituent] = tidePhasor(
                    amplitude.toFloat(),
                    constituent.phase(getColorIndex(phasePixel, j)).toFloat()
                )
            }
        }

        storedConstituents.mapNotNull { constituent ->
            val phasor = resolve(constituent.constituent, stored) ?: return@mapNotNull null
            (phasor * (1 / CENTIMETERS_PER_METER)).toHarmonic(constituent.constituent)
        }
    }

    private fun resolve(constituent: TideConstituent, stored: Map<TideConstituent, ComplexNumber>): ComplexNumber? {
        val phasor = stored[constituent] ?: return null
        val reference = storedByConstituent[constituent]?.reference ?: return phasor
        val referencePhasor = resolve(reference, stored) ?: return null
        return phasor * referencePhasor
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
