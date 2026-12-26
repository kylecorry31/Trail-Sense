package com.kylecorry.trail_sense.tools.offline_maps

import android.os.Bundle
import androidx.core.os.bundleOf
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.io.FileSubsystem
import com.kylecorry.trail_sense.shared.map_layers.tiles.TileMath
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.MapLayerParams
import com.kylecorry.trail_sense.shared.views.Toolbar
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.EXTERNAL_SCREEN_WAIT_FOR_TIMEOUT
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.backUntil
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickLeftToolbarButton
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickOk
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickOkIfShown
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickRightToolbarButton
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.delay
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.deleteListItem
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.doesNotHaveText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasTextsInOrder
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.input
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isChecked
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isNotChecked
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isNotVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.longClick
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.not
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.optional
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.scrollUntil
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.string
import com.kylecorry.trail_sense.test_utils.ManualLaunch
import com.kylecorry.trail_sense.test_utils.TestData
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.test_utils.TestUtils.back
import com.kylecorry.trail_sense.test_utils.TestUtils.clickListItemMenu
import com.kylecorry.trail_sense.test_utils.TestUtils.waitFor
import com.kylecorry.trail_sense.test_utils.ToolTestBase
import com.kylecorry.trail_sense.test_utils.views.ListItem
import com.kylecorry.trail_sense.test_utils.views.view
import com.kylecorry.trail_sense.tools.map.ui.MapView
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMapFile
import com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.projections.MapProjectionType
import com.kylecorry.trail_sense.tools.offline_maps.domain.trail_maps.TrailMap
import com.kylecorry.trail_sense.tools.offline_maps.infrastructure.persistence.MapRepo
import com.kylecorry.trail_sense.tools.offline_maps.map_layers.PhotoMapTileSource
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import java.time.Instant
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Test

class ToolOfflineMapsTest : ToolTestBase(Tools.OFFLINE_MAPS, location) {

    @Test
    fun canCreateAMapInAGroup() {
        clickOk()
        hasText(R.id.map_list_title, string(R.string.offline_maps))
        hasText(string(R.string.no_maps))

        click(R.id.add_btn)
        click(string(R.string.group))

        input("Name", "Test Group", index = 1)
        clickOk()
        hasText("Test Group")
        hasText("0 maps")
        click("Test Group")
        hasText(string(R.string.no_maps))

        canCreateMapFromCamera()

        hasTitlesInOrder("Test Map")
        back()
        hasTitlesInOrder("Test Group")
        hasText("1 map")
    }

    @Test
    @ManualLaunch
    fun canRenameSearchAndDeleteAMapGroup() {
        val groupId = openWith {
            val groupId = TestData.addMapGroup("Test Group")
            TestData.addPhotoMap("Blank Map", location, groupId)
            TestData.addPhotoMap("Test Map", location)
            groupId
        }
        hasText("1 map")

        clickListItemMenu("Test Group", string(R.string.rename))
        input("Test Group", "Test Group 2")
        clickOk()
        hasText("Test Group 2")
        hasText("1 map")
        assertEquals("Test Group 2", runBlocking { MapRepo.getInstance(TestUtils.context).getMapGroup(groupId) }?.name)

        // Searching finds the maps inside of groups
        input(R.id.searchbox, "Blank")
        hasTitlesInOrder("Blank Map")
        input(R.id.searchbox, "")
        hasText("Test Group 2")

        // Deleting the group deletes the maps in it
        deleteListItem("Test Group 2")
        waitFor { hasTitlesInOrder("Test Map") }
        assertEquals(1, runBlocking { MapRepo.getInstance(TestUtils.context).getPhotoMaps().size })
    }

    @Test
    @ManualLaunch
    fun canRenameHideMoveAndDeleteAMap() {
        val ids = openWith {
            val mapId = TestData.addPhotoMap("Test Map", location)
            val groupId = TestData.addMapGroup("Test Group")
            mapId to groupId
        }
        val repo = MapRepo.getInstance(TestUtils.context)

        click(ListItem.trailingIconButton)
        waitFor { assertFalse(runBlocking { repo.getPhotoMap(ids.first) }!!.visible) }
        click(ListItem.trailingIconButton)
        waitFor { assertTrue(runBlocking { repo.getPhotoMap(ids.first) }!!.visible) }

        clickListItemMenu("Test Map", string(R.string.rename))
        input("Test Map", "Test Map 2")
        clickOk()
        hasText("Test Map 2")
        assertEquals("Test Map 2", runBlocking { repo.getPhotoMap(ids.first) }!!.name)

        clickListItemMenu("Test Map 2", string(R.string.move_to))
        click("Test Group")
        click(string(R.string.move))
        hasText("1 map")
        doesNotHaveText("Test Map 2")
        assertEquals(ids.second, runBlocking { repo.getPhotoMap(ids.first) }!!.parentId)
        click("Test Group")
        hasTitlesInOrder("Test Map 2")

        deleteListItem("Test Map 2")
        hasText(string(R.string.no_maps))
        assertTrue(runBlocking { repo.getPhotoMaps() }.isEmpty())
    }

    @Test
    @ManualLaunch
    fun canChangeTheResolutionExportAndPrintAMap() {
        openWith { TestData.addPhotoMap("Blank Map", location) }

        clickListItemMenu("Blank Map", string(R.string.change_resolution))
        click("Moderate")
        clickOk()
        waitFor { hasText("Blank Map") }

        clickListItemMenu("Blank Map", string(R.string.export))
        // Pressing back is needed sometimes to close the drive selector
        backUntil(waitForTime = EXTERNAL_SCREEN_WAIT_FOR_TIMEOUT) {
            hasText("blank-map.pdf")
        }
        backUntil {
            isVisible(R.id.map_list_title)
        }

        clickListItemMenu("Blank Map", string(R.string.print))
        hasText("Copies")
        backUntil {
            isVisible(R.id.map_list_title)
        }
    }

    private fun openPhotoMap(): Long {
        val id = openWith { TestData.addPhotoMap("Test Map", location) }
        click("Test Map")
        hasText(R.id.map_title, "Test Map")
        return id
    }

    @Test
    @ManualLaunch
    fun longPressingAPhotoMapShowsTheLocationAndCanCreateABeacon() {
        openPhotoMap()

        longClick(R.id.map)
        val shown = parseCoordinate(textOf(R.id.toolbar_title))
        // The press is at the center of the map, which is centered on the current location
        assertEquals(location.latitude, shown.latitude, 0.0003)
        assertEquals(location.longitude, shown.longitude, 0.0003)
        hasText(Regex("Elevation: -?\\d+(\\.\\d+)?\\s*(ft|m)"))
        // Within a few pixels of the current location
        val expectedFeet = distanceMeters(location, shown) * 3.28084
        val distance = Regex("(\\d+) ft")
            .find(textOf(R.id.location_data_distance))!!.groupValues[1].toInt()
        assertEquals(expectedFeet, distance.toDouble(), 3.0)
        hasText(R.id.location_data_direction, Regex("-?\\d+°\\s+\\w+"))
        hasText(R.id.location_data_elevation_diff, Regex("[+-]?\\d+(\\.\\d+)?\\s*(ft|m)"))
        hasText("Beacon")
        hasText("Navigate")
        hasText("Distance")

        click("Beacon")
        hasText("Create beacon")
        hasText(Regex(".*-?\\d+\\.\\d+°,\\s+-?\\d+\\.\\d+°.*"))
        back()
        click("Leave")
    }

    @Test
    @ManualLaunch
    fun longPressingAPhotoMapCanNavigateAndMeasure() {
        openPhotoMap()

        longClick(R.id.map)
        val shown = parseCoordinate(textOf(R.id.toolbar_title))
        click("Navigate")
        // The destination is named after the map
        hasText("Test Map", index = 1)
        val expectedFeet = distanceMeters(location, shown) * 3.28084
        val stat = textOf(R.id.navigation_primary_stat)
        assertEquals(expectedFeet, Regex("(\\d+) ft").find(stat)!!.groupValues[1].toDouble(), 3.0)
        click(R.id.navigation_cancel)

        longClick(R.id.map)
        click("Distance")
        hasText("Distance")
        hasText("Create path")
        // The measurement starts from the current location
        waitFor {
            assertEquals(expectedFeet, measuredFeet(), 3.0)
        }
        clickRightToolbarButton(R.id.map_distance_title)
    }

    @Test
    @ManualLaunch
    fun photoMapControlsZoomLockAndTrace() {
        openPhotoMap()

        // Zooming out is limited to the whole map, so zoom in first
        val start = resolution()
        click(R.id.zoom_in_btn)
        waitFor { assertEquals(start / 2, resolution(), start * 0.001f) }
        click(R.id.zoom_out_btn)
        waitFor { assertEquals(start, resolution(), start * 0.001f) }
        clickLeftToolbarButton(R.id.map_title)

        isNotChecked(R.id.lock_btn)
        click(R.id.lock_btn)
        isChecked(R.id.lock_btn)
        click(R.id.lock_btn)
        isChecked(R.id.lock_btn)
        click(R.id.lock_btn)
        isNotChecked(R.id.lock_btn)
        clickLeftToolbarButton(R.id.map_title)

        clickRightToolbarButton(R.id.map_title)
        click("Trace")
        clickOk()
        not { isVisible(R.id.zoom_in_btn) }
        not { isVisible(R.id.zoom_out_btn) }
        // Bottom nav does nothing
        click(R.id.bottom_navigation)
        click(R.id.lock_btn)
        isVisible(R.id.zoom_in_btn)
        isVisible(R.id.zoom_out_btn)
    }

    @Test
    @ManualLaunch
    fun mapMenuCanCalibrateRenameAndChangeProjection() {
        val id = openPhotoMap()

        clickRightToolbarButton(R.id.map_title)
        click("Calibrate")
        clickOkIfShown()
        hasText("Point 1 of 2")
        waitFor {
            // The click can land before the page settles, so repeat it until the next step shows
            try {
                hasText("Finish calibration", waitForTime = 1)
            } catch (e: Throwable) {
                click("Next", waitForTime = 1)
                throw e
            }
        }
        click("Finish calibration")
        isVisible(R.id.map)

        clickRightToolbarButton(R.id.map_title)
        click("User Guide")
        hasText("Offline Maps")
        back()
        isVisible(R.id.map)

        clickRightToolbarButton(R.id.map_title)
        click("Rename")
        input("Test Map", "Test Map 2")
        clickOk()
        hasText(R.id.map_title, "Test Map 2")

        clickRightToolbarButton(R.id.map_title)
        click("Change projection")
        click("Equidistant")
        clickOk()

        val repo = MapRepo.getInstance(TestUtils.context)
        waitFor {
            val map = runBlocking { repo.getPhotoMap(id) }!!
            assertEquals("Test Map 2", map.name)
            assertEquals(MapProjectionType.CylindricalEquidistant, map.georeference.projectionType)
        }
    }

    @Test
    @ManualLaunch
    fun mapMenuCanMeasureCreateAPathAndShowLayers() {
        openPhotoMap()

        clickRightToolbarButton(R.id.map_title)
        click("Measure")
        hasText("Distance")
        // No points have been added yet
        hasText(R.id.map_distance_title, "0 ft")
        hasText("Create path")
        clickRightToolbarButton(R.id.map_distance_title)

        clickRightToolbarButton(R.id.map_title)
        click("Create path")
        hasText("Distance")
        hasText(R.id.map_distance_title, "0 ft")
        hasText("Create path")
        clickRightToolbarButton(R.id.map_distance_title)

        clickRightToolbarButton(R.id.map_title)
        click("Layers")
        scrollUntil { hasText("Location") }
        scrollUntil { hasText("Beacons") }
        scrollUntil { hasText("Paths") }
        scrollUntil { hasText("Tides") }
        scrollUntil { hasText("Navigation") }
        scrollUntil { hasText("Photo maps") }
        clickRightToolbarButton(R.id.title)
    }

    @Test
    @ManualLaunch
    fun measurementSurvivesClosingLayers() {
        openPhotoMap()

        clickRightToolbarButton(R.id.map_title)
        click("Measure")
        hasText(R.id.map_distance_title, "0 ft")

        click(R.id.map, xPercent = 0.3f, yPercent = 0.4f)
        // WHY: A second tap inside the double tap window zooms the map instead of adding a point
        delay(600)
        click(R.id.map, xPercent = 0.7f, yPercent = 0.4f)
        waitFor { assertTrue(measuredFeet() > 0) }
        val measured = measuredFeet()

        clickRightToolbarButton(R.id.map_title)
        click("Layers")
        clickRightToolbarButton(R.id.title)
        isVisible(R.id.map)

        // WHY: The layers are restarted in the background after the sheet closes
        delay(1000)
        assertEquals(measured, measuredFeet(), 0.01)
        click(R.id.map, xPercent = 0.5f, yPercent = 0.7f)
        waitFor { assertTrue(measuredFeet() > measured) }
        clickRightToolbarButton(R.id.map_distance_title)
    }

    @Test
    @ManualLaunch
    fun mapMenuCanExportPrintAndDeleteAMap() {
        openPhotoMap()

        clickRightToolbarButton(R.id.map_title)
        click("Export")
        // Pressing back is needed sometimes to close the drive selector
        backUntil(waitForTime = EXTERNAL_SCREEN_WAIT_FOR_TIMEOUT) {
            hasText("test-map.pdf")
        }
        backUntil {
            isVisible(R.id.map)
        }

        clickRightToolbarButton(R.id.map_title)
        click("Print")
        hasText("Copies")
        backUntil {
            isVisible(R.id.map)
        }

        clickRightToolbarButton(R.id.map_title)
        click(string(R.string.delete))
        clickOk()

        isVisible(R.id.map_list_title)
        hasText(string(R.string.no_maps))
        assertTrue(runBlocking { MapRepo.getInstance(TestUtils.context).getPhotoMaps() }.isEmpty())
    }

    @Test
    fun canOpenTheMapFilePicker() {
        assumeFalse(isStagingBuild)

        clickOkIfShown()

        click(R.id.add_btn)
        click(string(R.string.map_file))

        // The file picker is opened
        isNotVisible(R.id.add_btn)

        backUntil { isVisible(R.id.map_list_title) }
    }

    @Test
    @ManualLaunch
    fun canSearchOfflineMaps() {
        openWith {
            seedOfflineMap("Second Map")
            seedOfflineMap("Test Map")
            TestData.addMapGroup("Test Group")
        }

        input(R.id.searchbox, "Second")
        hasTitlesInOrder("Second Map")
        input(R.id.searchbox, "Test")
        doesNotHaveText("Second Map")
        hasText("Test Map")
        input(R.id.searchbox, "")
        hasText("Second Map")
        hasText("Test Map")
        hasText("Test Group")
        hasText(R.id.map_list_title, string(R.string.offline_maps))
    }

    @Test
    @ManualLaunch
    fun canToggleViewAndExportAnOfflineMap() {
        val id = openWith { seedOfflineMap("Test Map") }
        val repo = MapRepo.getInstance(TestUtils.context)

        click(ListItem.trailingIconButton)
        waitFor { assertFalse(runBlocking { repo.getTrailMap(id) }!!.visible) }
        click(ListItem.trailingIconButton)
        waitFor { assertTrue(runBlocking { repo.getTrailMap(id) }!!.visible) }

        click("Test Map")
        hasText("Test Map")
        click(R.id.zoom_in_btn)
        click(R.id.zoom_out_btn)
        back()

        clickListItemMenu("Test Map", string(R.string.export))
        backUntil(waitForTime = EXTERNAL_SCREEN_WAIT_FOR_TIMEOUT) {
            hasText("test-map.map")
        }
        backUntil {
            isVisible(R.id.map_list_title)
        }

        click("Test Map")
        waitFor {
            isVisible(R.id.zoom_in_btn)
        }
        clickRightToolbarButton(R.id.title)
        click(string(R.string.export))
        backUntil(waitForTime = EXTERNAL_SCREEN_WAIT_FOR_TIMEOUT) {
            hasText("test-map.map")
        }
        backUntil {
            isVisible(R.id.map)
        }
        back()
    }

    @Test
    @ManualLaunch
    fun canRenameEditTheAttributionAndMoveAnOfflineMap() {
        val ids = openWith {
            val mapId = seedOfflineMap("Test Map")
            mapId to TestData.addMapGroup("Test Group")
        }
        val repo = MapRepo.getInstance(TestUtils.context)

        clickListItemMenu("Test Map", string(R.string.rename))
        input("Test Map", "Test Map 2")
        clickOk()
        hasText("Test Map 2")
        assertEquals("Test Map 2", runBlocking { repo.getTrailMap(ids.first) }!!.name)

        clickListItemMenu("Test Map 2", string(R.string.attribution))
        input(string(R.string.attribution), "Test Attribution", isHint = true)
        clickOk()
        waitFor {
            assertEquals("Test Attribution", runBlocking { repo.getTrailMap(ids.first) }!!.attribution)
        }

        clickListItemMenu("Test Map 2", string(R.string.move_to))
        click("Test Group")
        click(string(R.string.move))
        hasText("1 map")
        doesNotHaveText("Test Map 2")
        assertEquals(ids.second, runBlocking { repo.getTrailMap(ids.first) }!!.parentId)
        click("Test Group")
        hasTitlesInOrder("Test Map 2")
    }

    @Test
    @ManualLaunch
    fun canRenameAndDeleteAnOfflineMapGroupAndMap() {
        openWith {
            val groupId = TestData.addMapGroup("Test Group")
            seedOfflineMap("Test Map", groupId)
            seedOfflineMap("Second Map")
        }

        clickListItemMenu("Test Group", string(R.string.rename))
        input("Test Group", "Test Group 2")
        clickOk()
        hasText("Test Group 2")
        hasText("1 map")

        // Deleting the group deletes the maps in it
        deleteListItem("Test Group 2")
        doesNotHaveText("Test Group 2")
        waitFor { hasTitlesInOrder("Second Map") }

        deleteListItem("Second Map")
        hasText(string(R.string.no_maps))
    }

    @Test
    @ManualLaunch
    fun photoMapTilesCanHideAMap() {
        val hiddenId = openWith {
            val id = TestData.addPhotoMap("Hidden Map", location)
            TestData.addPhotoMap("Other Map", otherLocation)
            id
        }

        assertTrue(hasPhotoMapTile(location))
        assertFalse(hasPhotoMapTile(location, hiddenId))
        assertTrue(hasPhotoMapTile(otherLocation, hiddenId))
    }

    private fun hasPhotoMapTile(location: Coordinate, hiddenMapId: Long? = null): Boolean {
        val tile = TileMath.getTiles(CoordinateBounds.from(listOf(location)), 14).first()
        val arguments = Bundle().apply {
            hiddenMapId?.let { putLong(PhotoMapTileSource.ARGUMENT_HIDDEN_MAP_ID, it) }
        }
        val preferences = bundleOf(MapLayerParams.PARAM_ARGUMENTS to arguments)
        val params = bundleOf(MapLayerParams.PARAM_PREFERENCES to preferences)
        return runBlocking {
            val source = PhotoMapTileSource()
            val bitmap = source.loadTile(TestUtils.context, tile, params)
            source.cleanup()
            bitmap != null
        }
    }

    private fun <T> openWith(seed: () -> T): T {
        assumeFalse(isStagingBuild)
        var seeded: T? = null
        relaunchTool { seeded = seed() }
        clickOkIfShown()
        @Suppress("UNCHECKED_CAST")
        return seeded as T
    }

    private fun hasTitlesInOrder(vararg titles: String) {
        hasTextsInOrder(ListItem.title, titles.toList())
    }

    private fun seedOfflineMap(name: String, groupId: Long? = null) = runBlocking {
        val files = getAppService<FileSubsystem>()
        files.getDirectory("offline_maps", true)
        val filename = name.lowercase().replace(" ", "-")
        val path = "offline_maps/$filename.map"
        files.get(path, true).writeBytes(ByteArray(0))

        MapRepo.getInstance(TestUtils.context).add(
            TrailMap(
                0,
                name,
                listOf(OfflineMapFile(path, 0, TrailMap.FILE_ROLE_MAPSFORGE_MAP)),
                Instant.now(),
                CoordinateBounds(1.0, 1.0, -1.0, -1.0),
                null,
                parentId = groupId,
                visible = true
            )
        )
    }

    private fun canCreateMapFromCamera() {
        click(R.id.add_btn)
        click("Camera")
        click(R.id.capture_button)
        input(string(R.string.name), "Test Map", index = 1)
        clickOk()

        optional {
            click("Preview")
            click("Edit")
        }

        click("Next")
        clickOkIfShown()

        hasText("Test Map")
        hasText("Rotation: 0°")

        input("Location", "42, -72")
        click("Next")

        click(R.id.calibration_map, xPercent = 0.7f, yPercent = 0.3f)
        input("Location", "42.1, -72.1")
        click(string(R.string.preview))
        click("Finish calibration")

        hasText("Test Map")
        back()
    }

    private fun resolution(): Float {
        var resolution = 0f
        scenario.onActivity { resolution = it.findViewById<MapView>(R.id.map).resolutionPixels }
        return resolution
    }

    private fun measuredFeet(): Double {
        var text = ""
        scenario.onActivity {
            text = it.findViewById<Toolbar>(R.id.map_distance_title).subtitle.text.toString()
        }
        val (value, unit) = Regex("([\\d,.]+) (ft|mi)").find(text)!!.destructured
        val amount = value.replace(",", "").toDouble()
        return amount * if (unit == "mi") 5280.0 else 1.0
    }

    private fun textOf(id: Int): String {
        return waitFor {
            TestUtils.getMatchingChild(view(id).uiObject) { it.text != null }!!.text
        }
    }

    private fun parseCoordinate(text: String): Coordinate {
        val (latitude, longitude) = Regex("(-?\\d+\\.\\d+)°,\\s+(-?\\d+\\.\\d+)°")
            .find(text)!!.destructured
        return Coordinate(latitude.toDouble(), longitude.toDouble())
    }

    private fun distanceMeters(from: Coordinate, to: Coordinate): Double {
        val radius = 6371008.8
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(to.longitude - from.longitude)
        val a = sin(dLat / 2) * sin(dLat / 2) + cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * radius * atan2(sqrt(a), sqrt(1 - a))
    }

    companion object {
        private val location = Coordinate(42.03, -71.97)
        private val otherLocation = Coordinate(43.03, -71.97)
    }
}
