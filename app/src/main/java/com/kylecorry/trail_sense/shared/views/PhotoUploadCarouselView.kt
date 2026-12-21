package com.kylecorry.trail_sense.shared.views

import android.content.Context
import android.util.AttributeSet
import androidx.core.content.withStyledAttributes
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.views.list.ListMenuItem
import com.kylecorry.trail_sense.R

class PhotoUploadCarouselView(context: Context, attrs: AttributeSet? = null) :
    BasePhotoCarouselView(context, attrs) {

    private val adapter: PhotoUploadPagerAdapter
    private var pendingPosition = 0
    private var onPhotosChangedListener: ((photos: List<String>) -> Unit)? = null

    init {
        var folder = "photos"
        context.withStyledAttributes(attrs, R.styleable.PhotoUploadCarouselView) {
            folder = getString(R.styleable.PhotoUploadCarouselView_photoFolder) ?: folder
        }
        adapter = PhotoUploadPagerAdapter(folder, { changePhotos(photoPaths + it) }, this::getMenuItems)
        pager.adapter = adapter
        updateControls()
    }

    fun setPhotos(photos: List<String>) {
        photoPaths = photos
        adapter.setPhotos(photos)
        pager.setCurrentItem(pendingPosition, false)
        updateControls()
    }

    /**
     * @param listener called when the user changes the photos. The view keeps showing the old
     * photos until [setPhotos] is called.
     */
    fun setOnPhotosChangedListener(listener: (photos: List<String>) -> Unit) {
        onPhotosChangedListener = listener
    }

    private fun changePhotos(newPhotos: List<String>) {
        pendingPosition = when {
            newPhotos.size > photoPaths.size -> newPhotos.lastIndex
            newPhotos.size < photoPaths.size -> pager.currentItem.coerceAtMost(
                maxOf(newPhotos.lastIndex, 0)
            )

            else -> 0
        }
        onPhotosChangedListener?.invoke(newPhotos)
    }

    private fun getMenuItems(position: Int): List<ListMenuItem> {
        return listOfNotNull(
            if (position > 0) {
                ListMenuItem(context.getString(R.string.set_as_default_photo)) {
                    val newPhotos = photoPaths.toMutableList()
                    newPhotos.add(0, newPhotos.removeAt(position))
                    changePhotos(newPhotos)
                }
            } else {
                null
            },
            ListMenuItem(context.getString(R.string.delete)) {
                Alerts.dialog(
                    context,
                    context.getString(R.string.delete_image_prompt)
                ) { cancelled ->
                    if (!cancelled) {
                        changePhotos(photoPaths.filterIndexed { index, _ -> index != position })
                    }
                }
            }
        )
    }
}
