package com.kylecorry.trail_sense.tools.weather.ui.fields

import android.content.Context
import com.kylecorry.sol.science.meteorology.clouds.CloudGenus
import com.kylecorry.sol.units.Reading
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.tools.clouds.infrastructure.CloudDetailsService
import com.kylecorry.trail_sense.tools.clouds.ui.CloudDetailsModal
import java.time.Duration
import java.time.Instant

class CloudWeatherField(private val cloud: Reading<CloudGenus?>?) : WeatherField {
    override fun getStat(context: Context): WeatherStat? {
        cloud ?: return null
        val formatter = FormatService.getInstance(context)
        val age = maxOf(Duration.between(cloud.time, Instant.now()), Duration.ofMinutes(1))
        return WeatherStat(
            context.getString(R.string.clouds),
            CloudDetailsService(context).getCloudName(cloud.value),
            context.getString(R.string.seen_time_ago, formatter.formatDuration(age, short = true))
        ) {
            CloudDetailsModal(context).show(cloud.value)
        }
    }
}
