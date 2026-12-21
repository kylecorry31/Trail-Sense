package com.kylecorry.trail_sense.shared.views

import android.content.Context
import android.util.AttributeSet
import androidx.core.view.isVisible

class PhotoCarouselView(context: Context, attrs: AttributeSet? = null) :
    BasePhotoCarouselView(context, attrs) {

    fun setPhotos(photos: List<String>) {
        photoPaths = photos
        isVisible = photos.isNotEmpty()
        pager.adapter = PhotoPagerAdapter(photos)
        updateControls()
    }
}
