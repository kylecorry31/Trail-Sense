package com.kylecorry.trail_sense.tools.climate.infrastructure

import android.util.Size
import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.luna.concurrency.Parallel
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.data.AssetInputStreamable
import com.kylecorry.trail_sense.shared.data.EncodedDataImageReader
import com.kylecorry.trail_sense.shared.data.GeographicImageSource
import com.kylecorry.trail_sense.shared.data.SingleImageReader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * @param a the stretch of each image (value = pixel / a - b)
 * @param b the offset of each image (value = pixel / a - b)
 * @param latitudeTrend the polynomial of sin(latitude) removed from the mean, lowest power first
 */
internal class HarmonicClimateModel(
    folder: String,
    name: String,
    size: Size,
    verticalResolutionDegrees: Double,
    a: DoubleArray,
    b: DoubleArray,
    private val latitudeTrend: DoubleArray
) {

    // WHY: Each quantity is stored as the mean then the cosine and sine of each annual harmonic, with a polynomial of sin(latitude) subtracted from the mean
    private val harmonics = (a.size - 1) / 2

    private val sources = a.indices.map { i ->
        GeographicImageSource(
            EncodedDataImageReader(
                SingleImageReader(size, AssetInputStreamable("$folder/$name-$i.webp")),
                decoder = EncodedDataImageReader.scaledDecoder(a[i], b[i]),
                maxChannels = 1
            ),
            verticalResolutionDegrees = verticalResolutionDegrees
        )
    }

    fun getPixel(location: Coordinate): PixelCoordinate {
        return sources.first().getPixel(location)
    }

    /**
     * @return the value of each month, January first
     */
    suspend fun getMonthlyValues(location: Coordinate): FloatArray = onIO {
        val coefficients = Parallel.map(sources) { it.read(location)[0].toDouble() }.toDoubleArray()

        val sinLatitude = sin(Math.toRadians(location.latitude))
        var trend = 0.0
        for (i in latitudeTrend.indices.reversed()) {
            trend = trend * sinLatitude + latitudeTrend[i]
        }
        coefficients[0] += trend

        FloatArray(12) { month ->
            val angle = 2 * PI * month / 12
            var value = coefficients[0]
            for (h in 1..harmonics) {
                value += coefficients[2 * h - 1] * cos(h * angle) + coefficients[2 * h] * sin(h * angle)
            }
            value.toFloat()
        }
    }
}
