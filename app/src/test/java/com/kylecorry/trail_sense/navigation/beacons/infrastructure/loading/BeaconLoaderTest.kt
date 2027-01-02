package com.kylecorry.trail_sense.tools.beacons.infrastructure.loading

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.grouping.lists.GroupedList
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconSummary
import com.kylecorry.trail_sense.tools.beacons.domain.IBeacon
import com.kylecorry.trail_sense.tools.beacons.infrastructure.IBeaconPreferences
import com.kylecorry.trail_sense.tools.beacons.domain.Beacon
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconGroup
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconOwner
import com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence.IBeaconService
import com.kylecorry.trail_sense.tools.beacons.infrastructure.sort.BeaconSortMethod
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

internal class BeaconLoaderTest {

    private lateinit var loader: BeaconLoader
    private lateinit var service: IBeaconService
    private lateinit var prefs: IBeaconPreferences

    @BeforeEach
    fun setup() {
        service = mock()
        prefs = mock()
        loader = BeaconLoader(service, prefs)
    }

    @Test
    fun `loads beacons`() = runBlocking {
        val expected = listOf(
            Beacon(1, "Test", Coordinate.zero),
            BeaconGroup(1, "Test")
        )

        whenever(service.getBeaconList(1))
            .thenReturn(beaconList(expected))

        val beacons = loader.load(null, 1)

        assertEquals(expected, beacons)
    }

    @Test
    fun `loads cell signal`() = runBlocking {
        val expected = listOf(
            Beacon(1, "Test", Coordinate.zero),
            BeaconGroup(1, "Test")
        )

        val signal = Beacon(2, "Signal", Coordinate.zero)

        whenever(service.getBeaconList(null))
            .thenReturn(beaconList(expected))

        whenever(service.getTemporaryBeacon(BeaconOwner.CellSignal))
            .thenReturn(signal)

        whenever(prefs.showLastSignalBeacon)
            .thenReturn(true)

        val beacons = loader.load(null, null)

        assertEquals(expected + signal, beacons)
    }

    @Test
    fun `does not load cell signal when filtered by group`() = runBlocking {
        val expected = listOf(
            Beacon(1, "Test", Coordinate.zero),
            BeaconGroup(1, "Test")
        )

        val signal = Beacon(2, "Signal", Coordinate.zero)

        whenever(service.getBeaconList(1))
            .thenReturn(beaconList(expected))

        whenever(service.getTemporaryBeacon(BeaconOwner.CellSignal))
            .thenReturn(signal)

        whenever(prefs.showLastSignalBeacon)
            .thenReturn(true)

        val beacons = loader.load(null, 1)

        assertEquals(expected, beacons)
    }

    @Test
    fun `does not load cell signal when preference off`() = runBlocking {
        val expected = listOf(
            Beacon(1, "Test", Coordinate.zero),
            BeaconGroup(1, "Test")
        )

        val signal = Beacon(2, "Signal", Coordinate.zero)

        whenever(service.getBeaconList(null))
            .thenReturn(beaconList(expected))

        whenever(service.getTemporaryBeacon(BeaconOwner.CellSignal))
            .thenReturn(signal)

        whenever(prefs.showLastSignalBeacon)
            .thenReturn(false)

        val beacons = loader.load(null, null)

        assertEquals(expected, beacons)
    }

    @Test
    fun `searches beacons`() = runBlocking {
        val expected = listOf(
            Beacon(1, "Test", Coordinate.zero),
            BeaconGroup(1, "Test")
        )

        whenever(service.search("Test", 1))
            .thenReturn(expected)

        val beacons = loader.load("Test", 1)

        assertEquals(expected, beacons)
    }

    @ParameterizedTest
    @CsvSource(
        "Closest, 10 4 11",
        "MostRecent, 4 10 11"
    )
    fun `sorts groups by their contents`(sort: BeaconSortMethod, expected: String) = runBlocking {
        val items = listOf(BeaconGroup(11, "C"), Beacon(4, "A", Coordinate(2.0, 0.0)), BeaconGroup(10, "B"))
        val summaries = mapOf(
            10L to listOf(
                BeaconSummary(2, Coordinate(3.0, 0.0)),
                BeaconSummary(3, Coordinate(1.0, 0.0))
            )
        )
        whenever(service.getBeaconList(5)).thenReturn(beaconList(items, summaries))
        loader = BeaconLoader(service, prefs, { sort }, { Coordinate.zero })

        assertEquals(expected, loader.load(null, 5).joinToString(" ") { it.id.toString() })
    }

    private fun beaconList(items: List<IBeacon>, summaries: Map<Long, List<BeaconSummary>> = emptyMap()) =
        GroupedList(items, summaries) { BeaconSummary.from(it as Beacon) }

}
