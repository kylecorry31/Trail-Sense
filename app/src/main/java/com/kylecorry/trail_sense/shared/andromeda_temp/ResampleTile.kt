package com.kylecorry.trail_sense.shared.andromeda_temp

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.util.Size
import androidx.core.graphics.createBitmap
import com.kylecorry.andromeda.bitmaps.BitmapUtils.resizeExact
import com.kylecorry.andromeda.bitmaps.BitmapUtils.use
import com.kylecorry.andromeda.bitmaps.operations.BitmapOperation
import com.kylecorry.sol.math.trigonometry.Trigonometry
import com.kylecorry.sol.science.geology.CoordinateBounds
import kotlin.math.ceil

class ResampleTile(
    private val imageBounds: CoordinateBounds,
    private val tileBounds: CoordinateBounds,
    private val tileSize: Size
) : BitmapOperation {

    override fun execute(bitmap: Bitmap): Bitmap {
        val tilePixelsPerDegreeX = tileSize.width / tileBounds.widthDegrees()
        val tilePixelsPerDegreeY = tileSize.height / tileBounds.heightDegrees()
        val imageWidth = imageBounds.widthDegrees() * tilePixelsPerDegreeX
        val imageHeight = imageBounds.heightDegrees() * tilePixelsPerDegreeY
        val offsetX = Trigonometry.normalizeAngle(tileBounds.west - imageBounds.west) * tilePixelsPerDegreeX
        val offsetY = (imageBounds.north - tileBounds.north) * tilePixelsPerDegreeY

        // WHY: Resizing only supports whole sizes, so a whole multiple is used to keep the pixels in the right place
        val enlargedWidth = bitmap.width * ceil(imageWidth / bitmap.width).toInt()
        val enlargedHeight = bitmap.height * ceil(imageHeight / bitmap.height).toInt()

        val matrix = Matrix().apply {
            setScale((imageWidth / enlargedWidth).toFloat(), (imageHeight / enlargedHeight).toFloat())
            postTranslate(-offsetX.toFloat(), -offsetY.toFloat())
        }

        val tile = createBitmap(tileSize.width, tileSize.height)
        bitmap.resizeExact(enlargedWidth, enlargedHeight).use {
            Canvas(tile).drawBitmap(this, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return tile
    }
}
