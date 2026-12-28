package com.kylecorry.trail_sense.tools.astronomy.ui

import android.content.Context
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.core.graphics.drawable.toDrawable
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.pickers.material.AndromedaDayViewDecorator
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.andromeda_temp.IconRowDrawable
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyService
import com.kylecorry.trail_sense.tools.astronomy.domain.Eclipse
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

class AstronomyDayViewDecorator(
    private val location: Coordinate,
    private val scope: CoroutineScope
) : AndromedaDayViewDecorator() {

    private val astronomy = AstronomyService()
    private var phaseImageMapper: MoonPhaseImageMapper? = null
    private var solarEclipseImageMapper: SolarEclipseImageMapper? = null
    private var lunarEclipseImageMapper: LunarEclipseImageMapper? = null

    // WHY: The image classes reuse their paints, so only one day can be drawn at a time
    private val dispatcher = Dispatchers.Default.limitedParallelism(1)
    private val icons = LruCache<LocalDate, Deferred<List<Drawable>>>(MAX_CACHED_DAYS)

    override fun getBottomDrawable(
        context: Context,
        date: LocalDate,
        isSelected: Boolean
    ): Drawable {
        val dayIcons = icons[date] ?: scope.async(dispatcher) { getIcons(context, date) }.also { icons.put(date, it) }
        val size = Resources.dp(context, SIZE_DP).toInt()
        val gap = size / 4
        // WHY: The calendar reuses its views, which stops a drawable that is shared between them from redrawing
        val row = IconRowDrawable(size, gap).apply { setBounds(0, 0, MAX_ICONS * (size + gap) - gap, size) }
        scope.launch(Dispatchers.Main.immediate) { row.icons = dayIcons.await() }
        return row
    }

    private fun getIcons(context: Context, date: LocalDate): List<Drawable> {
        val size = Resources.dp(context, SIZE_DP).toInt()
        val phase = astronomy.getMoonPhase(date)
        val moonTilt = astronomy.getMoonTilt(
            location,
            date.atTime(12, 0).atZone(ZoneId.systemDefault()),
            useNearestTransit = true
        )
        val meteorShower = astronomy.getMeteorShower(location, date)
        val lunarEclipse = astronomy.getLunarEclipse(location, date)
        val solarEclipse = astronomy.getSolarEclipse(location, date)
        return listOfNotNull(
            getPhaseImageMapper(context).getPhaseImage(phase.phaseAngle, size, size, moonTilt)
                .toDrawable(context.resources),
            meteorShower?.let {
                createIndicatorDrawable(context, R.drawable.ic_meteor, size, Resources.androidTextColorSecondary(context))
            },
            lunarEclipse?.let { getLunarEclipseDrawable(context, it, size) },
            solarEclipse?.let { getSolarEclipseDrawable(context, it, size) }
        )
    }

    private fun getSolarEclipseDrawable(
        context: Context,
        eclipse: Eclipse,
        size: Int
    ): Drawable {
        // WHY: Near the horizon, refraction moves the sun and moon closer together but the picture does not flatten them
        val sun = astronomy.getSunPosition(location, eclipse.peak, withRefraction = false)
        val moon = astronomy.getMoonPosition(location, eclipse.peak, withRefraction = false)
        return getSolarEclipseImageMapper(context).getEclipseImage(
            sun,
            moon,
            eclipse.isTotal,
            size,
            size
        ).toDrawable(context.resources)
    }

    private fun getLunarEclipseDrawable(
        context: Context,
        eclipse: Eclipse,
        size: Int
    ): Drawable {
        val moon = astronomy.getMoonPosition(location, eclipse.peak)
        return getLunarEclipseImageMapper(context).getEclipseImage(
            moon,
            astronomy.getLunarEclipseShadow(location, eclipse.peak),
            size,
            size,
            astronomy.getMoonTilt(location, eclipse.peak)
        ).toDrawable(context.resources)
    }

    private fun getPhaseImageMapper(context: Context): MoonPhaseImageMapper {
        return phaseImageMapper ?: MoonPhaseImageMapper(context.applicationContext).also {
            phaseImageMapper = it
        }
    }

    private fun getSolarEclipseImageMapper(context: Context): SolarEclipseImageMapper {
        return solarEclipseImageMapper
            ?: SolarEclipseImageMapper(context.applicationContext).also {
                solarEclipseImageMapper = it
            }
    }

    private fun getLunarEclipseImageMapper(context: Context): LunarEclipseImageMapper {
        return lunarEclipseImageMapper
            ?: LunarEclipseImageMapper(context.applicationContext).also {
                lunarEclipseImageMapper = it
            }
    }

    private companion object {
        const val SIZE_DP = 12f
        const val MAX_ICONS = 3
        const val MAX_CACHED_DAYS = 200
    }
}
