package com.kylecorry.trail_sense.shared.io

import com.kylecorry.andromeda.core.tryOrDefault
import com.kylecorry.andromeda.gpx.GPXData
import com.kylecorry.andromeda.gpx.GPXParser
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.luna.result.getOrNull

class GpxIOService(private val uriPicker: UriPicker, private val uriService: UriService) :
    IOService<GPXData> {
    override suspend fun export(data: GPXData, filename: String): Boolean = onIO {
        val uri = uriPicker.create(filename, "application/gpx+xml") ?: return@onIO false
        val stream = uriService.outputStream(uri) ?: return@onIO false
        tryOrDefault(false) {
            // WHY: A long path can run out of memory if the whole file is created before it is written
            stream.use { GPXParser.toGPX(data, "Trail Sense", it) }
            true
        }
    }

    override suspend fun import(): GPXData? = onIO {
        val uri = uriPicker.open(listOf("*/*")).getOrNull() ?: return@onIO null
        val stream = uriService.inputStream(uri) ?: return@onIO null
        GPXParser.parse(stream)
    }

}
