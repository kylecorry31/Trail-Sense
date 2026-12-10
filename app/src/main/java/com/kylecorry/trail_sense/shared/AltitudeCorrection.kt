package com.kylecorry.trail_sense.shared

import android.util.Size
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.luna.cache.MemoryLRUCache
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.data.AssetInputStreamable
import com.kylecorry.trail_sense.shared.data.EncodedDataImageReader
import com.kylecorry.trail_sense.shared.data.GeographicImageSource
import com.kylecorry.trail_sense.shared.data.SingleImageReader

object AltitudeCorrection : GeoidService {

    private var cache = MemoryLRUCache<PixelCoordinate, Float>(size = 5)

    private const val a = 1.3424748182296753
    private const val b = 106.53070831298828
    private const val file = "geoids.webp"
    private val source = GeographicImageSource(
        EncodedDataImageReader(
            SingleImageReader(Size(540, 270), AssetInputStreamable(file)),
            maxChannels = 1,
            decoder = EncodedDataImageReader.scaledDecoder(a, b)
        ),
        interpolationOrder = 2,
        valuePixelOffset = 0.5f
    )

    override suspend fun getGeoid(location: Coordinate): Float = onIO {
        val pixel = source.getPixel(location)
        cache.getOrPut(pixel) {
            source.read(location).first()
        }
    }

    override fun isSameGeoid(location1: Coordinate, location2: Coordinate): Boolean {
        return source.getPixel(location1) == source.getPixel(location2)
    }

    suspend fun clearCache() {
        cache.clear()
    }
}
