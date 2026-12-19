package com.kylecorry.trail_sense.tools.navigation.infrastructure.share

import android.content.Context
import android.content.Intent
import com.kylecorry.andromeda.core.system.Intents
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.domain.BuiltInCoordinateFormat
import com.kylecorry.trail_sense.shared.sharing.MapSiteService

class LocationSharesheet(private val context: Context) : ILocationSender {

    private val mapService = MapSiteService()
    private val prefs by lazy { UserPreferences(context) }
    private val formatService by lazy { FormatService.getInstance(context) }

    override fun send(location: Coordinate, format: BuiltInCoordinateFormat?) {
        val intent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(
                Intent.EXTRA_TEXT,
                getShareString(location, format ?: prefs.coordinateFormat)
            )
            type = "text/plain"
        }
        Intents.openChooser(context, intent, context.getString(R.string.share_action_send))
    }

    private fun getShareString(coordinate: Coordinate, format: BuiltInCoordinateFormat): String {
        val location =
            formatService.formatLocation(coordinate, BuiltInCoordinateFormat.DecimalDegrees)
        val mapUrl = mapService.getUrl(coordinate, prefs.mapSite)

        if (format == BuiltInCoordinateFormat.DecimalDegrees) {
            return "${location}\n\n${
                context.getString(
                    R.string.maps
                )
            }: $mapUrl"
        }

        val coordinateUser = formatService.formatLocation(coordinate, format)
        val coordinateType = formatService.formatCoordinateType(format)
        val mapsLabel = context.getString(R.string.maps)
        return """
            $location

            $coordinateType: $coordinateUser

            $mapsLabel: $mapUrl
        """.trimIndent()
    }

}
