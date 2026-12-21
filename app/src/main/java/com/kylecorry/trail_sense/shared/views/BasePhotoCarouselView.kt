package com.kylecorry.trail_sense.shared.views

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.withStyledAttributes
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.viewpager2.widget.ViewPager2
import com.kylecorry.trail_sense.R

abstract class BasePhotoCarouselView(context: Context, attrs: AttributeSet?) :
    ConstraintLayout(context, attrs) {

    protected val pager: ViewPager2
    private val previousButton: View
    private val nextButton: View
    private val positionText: TextView

    protected var photoPaths: List<String> = emptyList()

    init {
        inflate(context, R.layout.view_photo_carousel, this)
        pager = findViewById(R.id.photo_pager)
        previousButton = findViewById(R.id.previous_photo_button)
        nextButton = findViewById(R.id.next_photo_button)
        positionText = findViewById(R.id.photo_position)

        context.withStyledAttributes(attrs, R.styleable.BasePhotoCarouselView) {
            val height = getDimensionPixelSize(R.styleable.BasePhotoCarouselView_photoHeight, 0)
            if (height > 0) {
                pager.updateLayoutParams { this.height = height }
            }
        }

        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updateControls()
            }
        })
        previousButton.setOnClickListener {
            pager.setCurrentItem(pager.currentItem - 1, true)
        }
        nextButton.setOnClickListener {
            pager.setCurrentItem(pager.currentItem + 1, true)
        }
    }

    protected fun updateControls() {
        val position = pager.currentItem
        val pageCount = pager.adapter?.itemCount ?: 0
        val hasMultiplePages = pageCount > 1
        previousButton.isVisible = hasMultiplePages
        nextButton.isVisible = hasMultiplePages
        previousButton.isEnabled = position > 0
        nextButton.isEnabled = position < pageCount - 1
        positionText.isVisible = hasMultiplePages && position < photoPaths.size
        positionText.text = context.getString(R.string.image_index, position + 1, photoPaths.size)
    }
}
