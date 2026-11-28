package com.kylecorry.trail_sense.tools.weather.ui.dialogs

import android.content.Context
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.views.list.ListItem
import com.kylecorry.andromeda.views.list.ListItemData
import com.kylecorry.andromeda.views.list.ResourceListIcon
import com.kylecorry.sol.science.meteorology.WeatherCondition
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.commands.Command
import com.kylecorry.trail_sense.tools.weather.domain.ForecastCondition

class ShowForecastConditionsCommand(
    private val context: Context,
    private val conditions: List<ForecastCondition>
) : Command {

    private val formatter = FormatService.getInstance(context)

    override fun execute() {
        CustomUiUtils.showList(
            context,
            context.getString(R.string.weather),
            getDisplayedConditions().mapIndexed { index, forecast -> toListItem(index, forecast) }
        )
    }

    private fun toListItem(index: Int, forecast: ForecastCondition): ListItem {
        return ListItem(
            index.toLong(),
            formatter.formatWeather(forecast.condition),
            formatter.formatLikelihoodAndArrival(forecast.likelihood, forecast.arrival)
                .replaceFirstChar { it.uppercase() }
                .ifEmpty { null },
            data = listOfNotNull(getProbabilityData(forecast)),
            icon = ResourceListIcon(formatter.getWeatherImage(forecast.condition))
        )
    }

    private fun getProbabilityData(forecast: ForecastCondition): ListItemData? {
        val probability = forecast.probability ?: return null
        return ListItemData(
            formatter.formatPercentage(probability * 100, 0),
            ResourceListIcon(R.drawable.ic_help, Resources.androidTextColorSecondary(context))
        )
    }

    private fun getDisplayedConditions(): List<ForecastCondition> {
        val hasPrecipitationType = conditions.any { it.condition in PRECIPITATION_TYPES }
        return conditions.filterNot { hasPrecipitationType && it.condition == WeatherCondition.Precipitation }
    }

    companion object {
        private val PRECIPITATION_TYPES = setOf(WeatherCondition.Rain, WeatherCondition.Snow)
    }
}
