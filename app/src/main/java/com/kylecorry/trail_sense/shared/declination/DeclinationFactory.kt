package com.kylecorry.trail_sense.shared.declination

import com.kylecorry.andromeda.sense.location.IGPS
import com.kylecorry.trail_sense.settings.infrastructure.IDeclinationPreferences
import com.kylecorry.trail_sense.shared.UserPreferences

class DeclinationFactory {

    fun getDeclinationStrategy(
        prefs: IDeclinationPreferences,
        gps: IGPS? = null
    ): IDeclinationStrategy {
        return if (gps == null || !prefs.useAutoDeclination) {
            OverrideDeclinationStrategy(prefs)
        } else {
            GPSDeclinationStrategy(gps)
        }
    }

    /**
     * @return the declination to subtract from a true north bearing, which is 0 when the user's north reference is true north
     */
    fun getDeclinationForNorthReference(prefs: UserPreferences, gps: IGPS): Float {
        return if (prefs.compass.useTrueNorth) 0f else getDeclinationStrategy(prefs, gps).getDeclination()
    }
}
