package com.kylecorry.trail_sense.tools.astronomy.ui

import android.graphics.drawable.Drawable
import android.view.ContextThemeWrapper
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.andromeda_temp.IconRowDrawable
import com.kylecorry.trail_sense.test_utils.TestUtils
import java.time.LocalDate
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Test

class AstronomyDayViewDecoratorTest {

    private val context = ContextThemeWrapper(TestUtils.context, R.style.AppTheme)
    private val originalTimeZone = TimeZone.getDefault()

    @After
    fun restoreTimeZone() {
        TimeZone.setDefault(originalTimeZone)
    }

    @Test
    fun showsAnIconForEachEventOnTheDay() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))

        assertEquals(1, getIcons(LocalDate.of(2026, 8, 5)).size)
        assertEquals("moon, meteor shower, and solar eclipse", 3, getIcons(LocalDate.of(2026, 8, 12)).size)
        assertEquals("moon and lunar eclipse", 2, getIcons(LocalDate.of(2026, 8, 28)).size)
    }

    @Test
    fun reusesTheIconsForADayInADifferentDrawable() = runBlocking(Dispatchers.Main) {
        val drawables = coroutineScope {
            val decorator = AstronomyDayViewDecorator(LOCATION, this)
            List(2) { decorator.getBottomDrawable(context, LocalDate.of(2026, 8, 12), false) as IconRowDrawable }
        }

        assertNotSame(drawables[0], drawables[1])
        assertEquals(drawables[0].icons, drawables[1].icons)
    }

    private fun getIcons(date: LocalDate): List<Drawable> = runBlocking(Dispatchers.Main) {
        val drawable = coroutineScope {
            AstronomyDayViewDecorator(LOCATION, this).getBottomDrawable(context, date, false) as IconRowDrawable
        }
        drawable.icons
    }

    private companion object {
        val LOCATION = Coordinate(42.0, -72.0)
    }
}
