package com.kylecorry.trail_sense.tools.beacons

import androidx.core.net.toUri
import com.kylecorry.andromeda.core.system.GeoUri
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.beacons.infrastructure.share.BeaconUriEncoder
import com.kylecorry.trail_sense.tools.beacons.ui.form.CreateBeaconData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BeaconGeoUriTest {

    private val camp = Coordinate(45.1, -70.2)

    @Test
    fun readsTheLocationAndName() {
        val links = listOf(
            "geo:0,0?q=45.1,-70.2(Camp)",
            "geo:45.1,-70.2?q=45.1,-70.2(Camp)",
            "geo:45.1,-70.2?label=Camp"
        )
        for (link in links) {
            val form = CreateBeaconData.from(GeoUri.parse(link)!!)
            assertEquals(link, camp, form.coordinate)
            assertEquals(link, "Camp", form.name)

            val beacon = BeaconUriEncoder().decode(link.toUri())
            assertEquals(link, camp, beacon?.coordinate)
            assertEquals(link, "Camp", beacon?.name)
        }
    }

    @Test
    fun aSearchTermHasNoLocation() {
        val link = "geo:0,0?q=Mount+Washington"

        val form = CreateBeaconData.from(GeoUri.parse(link)!!)
        assertNull(form.coordinate)
        assertEquals("Mount Washington", form.name)

        assertNull(BeaconUriEncoder().decode(link.toUri()))
    }
}
