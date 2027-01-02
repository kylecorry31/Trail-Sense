package com.kylecorry.trail_sense.tools.field_guide

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.GPS_WAIT_FOR_TIMEOUT
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.backUntil
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.click
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickLeftToolbarButton
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickOk
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickQuickAction
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.clickRightToolbarButton
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.deleteListItem
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.doesNotHaveText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.hasText
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.input
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isChecked
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isNotChecked
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isNotVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.isVisible
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.scrollToEnd
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.scrollToStart
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.scrollUntil
import com.kylecorry.trail_sense.test_utils.AutomationLibrary.string
import com.kylecorry.trail_sense.test_utils.ManualLaunch
import com.kylecorry.trail_sense.test_utils.TestData
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.test_utils.TestUtils.back
import com.kylecorry.trail_sense.test_utils.TestUtils.backIfPossible
import com.kylecorry.trail_sense.test_utils.TestUtils.clickListItemMenu
import com.kylecorry.trail_sense.test_utils.TestUtils.context
import com.kylecorry.trail_sense.test_utils.TestUtils.pickDate
import com.kylecorry.trail_sense.test_utils.TestUtils.pickTime
import com.kylecorry.trail_sense.test_utils.TestUtils.waitFor
import com.kylecorry.trail_sense.test_utils.ToolTestBase
import com.kylecorry.trail_sense.tools.field_guide.domain.FieldGuidePageTag
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Test

class ToolFieldGuideTest : ToolTestBase(Tools.FIELD_GUIDE) {

    private fun openWithAPage() {
        assumeFalse(isStagingBuild)
        relaunchTool {
            TestData.addFieldGuidePage("A Test", listOf(FieldGuidePageTag.Bird), "Notes")
        }
        clickOk()
    }

    private fun openCategoryWithTestPage() {
        click("Animal")
        hasText("A Test")
    }

    @Test
    @ManualLaunch
    fun convertsBuiltInPagesWithSightingsToUserPages() {
        assumeFalse(isStagingBuild)
        relaunchTool {
            TestData.addFieldGuideSighting(BUILT_IN_SQUIRREL_ID, notes = "Squirrel sighting")
            TestData.addFieldGuideSighting(BUILT_IN_CLAM_ID, notes = "Clam sighting 1")
            TestData.addFieldGuideSighting(BUILT_IN_CLAM_ID, notes = "Clam sighting 2")
        }
        clickOk()

        val pages = TestData.getFieldGuidePages()
        assertEquals(listOf("Clam", "Squirrel"), pages.map { it.name }.sorted())
        assertEquals(listOf(2, 1), pages.sortedBy { it.name }.map { it.sightings.size })
        assertTrue(pages.all { it.id > 0 })
        assertTrue(pages.all { page -> page.images.single().startsWith("field_guide/") })
        assertTrue(pages.all { page -> File(context.filesDir, page.images.single()).exists() })

        input(R.id.search, "Rabbit")
        hasText("No pages")

        input(R.id.search, "Mammal")
        hasText("Squirrel")
        doesNotHaveText("Clam", waitForTime = 0)

        input(R.id.search, "shoreline")
        hasText("Clam")
        doesNotHaveText("Squirrel", waitForTime = 0)
        backIfPossible()

        click("Animal")
        hasText("Clam")
        hasText("Squirrel")
        doesNotHaveText("Rabbit", waitForTime = 0)

        click("Squirrel")
        hasText(R.id.field_guide_page_title, "Squirrel")
        scrollUntil {
            hasText("Grassland")
        }
        click("Sightings (1)")
        hasText("Squirrel sighting")
        back()

        clickRightToolbarButton(R.id.field_guide_page_title)
        hasText(R.id.name, "Squirrel")
    }

    @Test
    fun canCreateAPage() {
        clickOk()

        // Creating a page from a category preselects its classification
        click("Animal")
        click(R.id.add_btn)
        input(R.id.name, "A Test")
        click(R.id.tag_classifications)
        click("Bird")
        clickOk()
        hasText(R.id.tag_classifications, "Animal, Bird")
        scrollUntil { input(R.id.notes, "Notes") }
        scrollToEnd(R.id.scroll_view)

        click(R.id.tag_locations)
        click("North America")
        clickOk()
        hasText(R.id.tag_locations, "North America")

        click(R.id.tag_habitats)
        click("Forest")
        clickOk()
        hasText(R.id.tag_habitats, "Forest")

        click(R.id.tag_human_interactions)
        click("Edible")
        click("Inedible")
        clickOk()
        hasText(R.id.tag_human_interactions, "Edible, Inedible")

        click(R.id.tag_activity_patterns)
        click("Diurnal (day)")
        clickOk()
        hasText(R.id.tag_activity_patterns, "Diurnal (day)")

        scrollToStart(R.id.scroll_view)
        click("Take photo")
        click(R.id.capture_button)

        isVisible(R.id.photo_upload_image)

        clickRightToolbarButton(R.id.create_field_guide_page_title)

        hasText("A Test")
        click("A Test")

        hasText(R.id.field_guide_page_title, "A Test")
        hasText("Notes")

        for (tag in listOf("Bird", "Diurnal (day)")) {
            scrollUntil {
                hasText(tag)
            }
        }
    }

    @Test
    @ManualLaunch
    fun canEditAndDeleteAPage() {
        openWithAPage()
        openCategoryWithTestPage()

        clickListItemMenu("Edit")
        hasText(R.id.name, "A Test")
        input(R.id.name, "A Test 2")
        clickRightToolbarButton(R.id.create_field_guide_page_title)

        hasText("A Test 2")

        click("A Test 2")
        clickRightToolbarButton(R.id.field_guide_page_title)
        hasText(R.id.name, "A Test 2")
        input(R.id.name, "A Test 3")
        clickRightToolbarButton(R.id.create_field_guide_page_title)

        hasText(R.id.field_guide_page_title, "A Test 3")

        back()

        deleteListItem()
        doesNotHaveText("A Test 3")
    }

    @Test
    @ManualLaunch
    fun canManageMultipleImages() {
        openWithAPage()
        openCategoryWithTestPage()

        clickListItemMenu("Edit")

        // The first slot is used to add an image
        takePhoto()
        scrollUntil(R.id.scroll_view) { hasText(R.id.photo_position, "Image 1/1") }

        // The slot after the last image is used to add another one
        click(R.id.next_photo_button)
        scrollToStart(R.id.scroll_view)
        takePhoto()
        hasText(R.id.photo_position, "Image 2/2")

        // The arrows page through the images
        click(R.id.previous_photo_button)
        hasText(R.id.photo_position, "Image 1/2")
        click(R.id.next_photo_button)
        hasText(R.id.photo_position, "Image 2/2")

        // Setting an image as the default moves it to the first slot
        click(R.id.photo_upload_menu_button)
        click("Set as default")
        hasText(R.id.photo_position, "Image 1/2")

        clickRightToolbarButton(R.id.create_field_guide_page_title)

        // The page displays all the images
        click("A Test")
        hasText(R.id.photo_position, "Image 1/2")
        click(R.id.next_photo_button)
        hasText(R.id.photo_position, "Image 2/2")
        back()

        // An image can be deleted
        clickListItemMenu("Edit")
        scrollUntil(R.id.scroll_view) { hasText(R.id.photo_position, "Image 1/2") }
        click(R.id.photo_upload_menu_button)
        click("Delete")
        clickOk()
        hasText(R.id.photo_position, "Image 1/1")

        clickRightToolbarButton(R.id.create_field_guide_page_title)
    }

    @Test
    @ManualLaunch
    fun canAddAnImageAfterTheActivityIsRecreated() {
        openWithAPage()
        openCategoryWithTestPage()
        clickListItemMenu("Edit")
        openCamera()

        TestUtils.recreateCurrentActivity()

        click(R.id.capture_button)
        scrollUntil(R.id.scroll_view) { hasText(R.id.photo_position, "Image 1/1") }
    }

    private fun takePhoto() {
        openCamera()
        click(R.id.capture_button)
    }

    private fun openCamera() {
        scrollUntil(R.id.scroll_view) { click("Take photo") }
        waitFor {
            // The click can land before the list settles, so repeat it until the camera is open
            try {
                isVisible(R.id.capture_button, waitForTime = 1)
            } catch (e: Throwable) {
                click("Take photo", waitForTime = 1)
                throw e
            }
        }
    }

    @Test
    @ManualLaunch
    fun canRecordSightingWithQuickAction() {
        openWithAPage()

        TestUtils.openQuickActions()
        clickQuickAction(Tools.QUICK_ACTION_RECORD_SIGHTING)
        input(R.id.search, "A Test")
        click("A Test", exact = true, index = 1)

        hasText("Created", waitForTime = GPS_WAIT_FOR_TIMEOUT)
        click("View")
        input("Notes", "Quick action sighting")
        clickRightToolbarButton(R.id.title)

        // The quick action deep link returns to the sightings list after saving.
        hasText("Quick action sighting")
        back()
        hasText("Sightings (1)")
        back()
    }

    @Test
    @ManualLaunch
    fun quickActionShowsRecentSightings() {
        assumeFalse(isStagingBuild)
        relaunchTool {
            TestData.addFieldGuideSighting(TestData.addFieldGuidePage("Ant", listOf(FieldGuidePageTag.Insect)))
            TestData.addFieldGuidePage("Bee", listOf(FieldGuidePageTag.Insect))
        }
        clickOk()

        TestUtils.openQuickActions()
        clickQuickAction(Tools.QUICK_ACTION_RECORD_SIGHTING)
        hasText("Recent sightings")
        hasText("Ant")
        doesNotHaveText("Bee", waitForTime = 0)

        input(R.id.search, "Bee")
        doesNotHaveText("Recent sightings")
        doesNotHaveText("Ant", waitForTime = 0)
        input(R.id.search, "")
        hasText("Recent sightings")

        click("Ant")
        hasText("Created", waitForTime = GPS_WAIT_FOR_TIMEOUT)
    }

    @Test
    @ManualLaunch
    fun canLogAndEditSightings() {
        assumeFalse(isStagingBuild)
        relaunchTool {
            TestData.addFieldGuidePage("Ant", listOf(FieldGuidePageTag.Insect))
        }
        clickOk()

        click("Animal")
        click("Ant")
        hasText("Sightings (0)")
        isNotVisible(R.id.sightings_chart)
        click("Sightings (0)")
        hasText("No sightings")
        hasText(R.id.toolbar_subtitle, "Ant", exact = true)
        click(R.id.create_btn)
        hasText(R.id.toolbar_subtitle, "Ant", exact = true)
        click(R.id.time)
        pickDate(2025, 1, 1)
        pickTime(6, 0, true)
        hasText("January 1, 2025 6:00 AM")
        input(R.id.location, "42, 72")
        input(R.id.elevation, "100")
        click("Harvested")
        click("Show on map")
        input("Notes", "Test")
        clickRightToolbarButton(R.id.title)

        hasText("Sightings")
        hasText("January 1, 2025 6:00 AM")
        hasText("Test")

        click("January 1, 2025 6:00 AM")
        hasText("January 1, 2025 6:00 AM")
        hasText("42.000000°,  72.000000°")
        hasText("100")
        isChecked("Harvested")
        isNotChecked("Show on map")
        click("Show on map")
        input("Test", "Test 2")
        clickRightToolbarButton(R.id.title)

        hasText("Test 2")

        clickListItemMenu("Edit")
        hasText("January 1, 2025 6:00 AM")
        hasText("42.000000°,  72.000000°")
        hasText("100")
        isChecked("Harvested")
        isChecked("Show on map")
        input("Test 2", "Test 3")
        clickRightToolbarButton(R.id.title)

        hasText("Test 3")

        backUntil {
            isVisible(R.id.sightings_chart)
        }
        click("Sightings (1)")
    }

    @Test
    @ManualLaunch
    fun canUseAndDeleteASighting() {
        assumeFalse(isStagingBuild)
        relaunchTool {
            TestData.addFieldGuideSighting(
                TestData.addFieldGuidePage("Ant", listOf(FieldGuidePageTag.Insect)),
                time = LocalDateTime.of(2025, 1, 1, 6, 0).atZone(ZoneId.systemDefault()).toInstant(),
                location = Coordinate(42.0, 72.0),
                altitudeMeters = 30.48f,
                harvested = true,
                notes = "Test",
                showOnMap = false
            )
        }
        clickOk()

        click("Animal")
        click("Ant")
        click("Sightings (1)")

        clickListItemMenu("Navigate")
        hasText(Regex("\\s*\\d+°\\s+[NSEW]+"))
        hasText("Ant")
        back()

        clickListItemMenu("Create beacon")
        hasText("Ant")
        hasText("42.000000°,  72.000000°")
        hasText("100")
        back()
        click("Leave")

        backUntil {
            click("Sightings (1)")
        }

        deleteListItem()

        hasText("No sightings")

        click(R.id.create_btn)
        input("Notes", "Delete from edit page")
        clickRightToolbarButton(R.id.title)
        hasText("Delete from edit page")

        click("Delete from edit page")
        clickLeftToolbarButton(R.id.title)
        click("Delete")
        clickOk()

        hasText("No sightings")
        back()
        hasText("Sightings (0)")
    }

    @Test
    @ManualLaunch
    fun canMoveASighting() {
        assumeFalse(isStagingBuild)
        val time = LocalDateTime.of(2025, 1, 1, 6, 0).atZone(ZoneId.systemDefault()).toInstant()
        var sightingId = 0L
        relaunchTool {
            val antId = TestData.addFieldGuidePage("Ant", listOf(FieldGuidePageTag.Insect))
            TestData.addFieldGuidePage("Bee", listOf(FieldGuidePageTag.Insect))
            sightingId = TestData.addFieldGuideSighting(
                antId,
                time = time,
                location = Coordinate(42.0, 72.0),
                altitudeMeters = 30.48f,
                harvested = true,
                notes = "Move me",
                showOnMap = false
            )
            TestData.addFieldGuideSighting(antId, notes = "Keep me")
        }
        clickOk()

        click("Animal")
        click("Ant")
        click("Sightings (2)")

        clickListItemMenu("January 1, 2025 6:00 AM", string(R.string.move_to))
        hasText("Recent sightings")
        hasText(string(R.string.move_to))
        doesNotHaveText("Record sighting", waitForTime = 0)
        input(R.id.search, "Bee")
        click("Bee", exact = true, index = 1)

        doesNotHaveText("Move me")
        hasText("Keep me")
        back()
        hasText("Sightings (1)")

        val pages = TestData.getFieldGuidePages().associateBy { it.name }
        assertEquals(listOf("Keep me"), pages.getValue("Ant").sightings.map { it.notes })
        val moved = pages.getValue("Bee").sightings.single()
        assertEquals(sightingId, moved.id)
        assertEquals(time, moved.time)
        assertEquals(Coordinate(42.0, 72.0), moved.location)
        assertEquals(30.48f, moved.altitude)
        assertEquals(true, moved.harvested)
        assertEquals("Move me", moved.notes)
        assertEquals(false, moved.showOnMap)
    }

    companion object {
        private const val BUILT_IN_SQUIRREL_ID = -1L
        private const val BUILT_IN_CLAM_ID = -7L
    }
}
