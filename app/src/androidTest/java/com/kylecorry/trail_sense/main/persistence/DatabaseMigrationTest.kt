package com.kylecorry.trail_sense.main.persistence

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kylecorry.sol.units.WeightUnits
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconIcon
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconOwner
import com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.projections.MapProjectionType
import com.kylecorry.trail_sense.tools.packs.domain.ItemCategory
import com.kylecorry.trail_sense.tools.paths.domain.LineStyle
import com.kylecorry.trail_sense.tools.paths.domain.PathOwner
import com.kylecorry.trail_sense.tools.paths.domain.PathPointColoringStyle
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    private val database = MigrationTestDatabase()

    @After
    fun tearDown() {
        database.delete()
    }

    @Test
    fun everyVersionMigratesToTheCurrentSchemaWithoutLosingData() {
        val current = database.createCurrent()
        val currentVersion = current.version
        val currentColumns = current.getColumnNamesByTable()

        for (version in 1..currentVersion) {
            val oldRows = database.create(version) { insertSampleRows() }

            val migrated = database.migrate().openHelper.writableDatabase

            assertEquals(
                "Tables after migrating from $version",
                currentColumns.keys,
                migrated.getColumnNamesByTable().keys
            )
            val lostTables = oldRows.keys - currentColumns.keys - MigrationRules.removedTables
            assertEquals("Tables lost from $version", emptySet<String>(), lostTables)
            for ((table, columns) in currentColumns) {
                assertEquals(
                    "Rows of $table after migrating from $version",
                    MigrationRules.expectedRows(table, columns, oldRows[table].orEmpty(), version),
                    migrated.queryRows("SELECT * FROM `$table` ORDER BY rowid")
                )
            }
        }
    }

    @Test
    fun beaconsCreatedForPathsKeepTheirOwner() {
        database.create(12) {
            insertBeacon(id = 1, temporary = false)
            insertBeacon(id = 2, temporary = true)
        }

        val owners = migratedColumn("beacons", "owner")

        assertEquals(listOf(0L, 1L), owners)
    }

    @Test
    fun photoMapRotationKeepsItsAngle() {
        database.create(32) {
            insert(
                "maps",
                "name" to "Map",
                "filename" to "maps/1.webp",
                "warped" to true,
                "rotated" to true,
                "projection" to 1,
                "rotation" to 270
            )
        }

        val rotations = migratedColumn("maps", "rotation")

        assertEquals(listOf(2700L), rotations)
    }

    @Test
    fun activeTimeIsOnlyEstimatedForStepsWithoutOne() {
        database.create(58) {
            insertStepBucket(id = 1, steps = 100, activeTime = 0)
            insertStepBucket(id = 2, steps = 100, activeTime = 5000)
            insertStepBucket(id = 3, steps = 0, activeTime = 0)
        }

        val activeTimes = migratedColumn("step_count_buckets", "active_time")

        assertEquals(listOf(200000L, 5000L, 0L), activeTimes)
    }

    @Test
    fun sightingUpdateTimeComesFromItsTimeButIsNeverInTheFuture() {
        val future = Instant.parse("2100-01-01T00:00:00Z").toEpochMilli()
        database.create(65) {
            insertSighting(id = 1, time = 1000)
            insertSighting(id = 2, time = future)
            insertSighting(id = 3, time = null)
        }
        val beforeMigration = System.currentTimeMillis()

        val (past, clamped, unknown) = migratedColumn("field_guide_sightings", "updated_on")

        assertEquals(1000L, past)
        assertTrue(clamped as Long in beforeMigration..System.currentTimeMillis())
        assertEquals(0L, unknown)
    }

    @Test
    fun pathsFromTheStartingVersionAreReadable() = runBlocking {
        database.create(STARTING_VERSION) {
            insert("path_groups", "_id" to 2, "name" to "Trips")
            insert(
                "paths",
                "_id" to 1,
                "name" to "Ridge",
                "lineStyle" to 3,
                "pointStyle" to 3,
                "color" to 4,
                "visible" to true,
                "temporary" to false,
                "distance" to 10.0,
                "numWaypoints" to 1,
                "north" to 45.5,
                "east" to -122.25,
                "south" to 45.5,
                "west" to -122.25,
                "parentId" to 2
            )
            insert(
                "waypoints",
                "latitude" to 45.5,
                "longitude" to -122.25,
                "altitude" to 100.5,
                "createdOn" to 1000,
                "pathId" to 1
            )
        }

        val migrated = database.migrate()

        val path = migrated.pathDao().get(1)!!
        assertEquals("Ridge", path.name)
        assertEquals(LineStyle.Arrow, path.lineStyle)
        assertEquals(PathPointColoringStyle.Altitude, path.pointStyle)
        assertEquals(AppColor.Blue, path.color)
        assertEquals(PathOwner.User, path.owner)
        assertEquals(2L, path.parentId)
        val waypoint = migrated.waypointDao().getAllInPathSync(1).single()
        assertEquals(45.5, waypoint.latitude, 0.0)
        assertEquals(-122.25, waypoint.longitude, 0.0)
        assertEquals(100.5f, waypoint.altitude)
    }

    @Test
    fun beaconsFromTheStartingVersionAreReadable() = runBlocking {
        database.create(STARTING_VERSION) {
            insert(
                "beacons",
                "_id" to 1,
                "name" to "Camp",
                "latitude" to 45.0,
                "longitude" to -122.0,
                "visible" to true,
                "comment" to "By the creek",
                "temporary" to false,
                "owner" to 0,
                "color" to 3,
                "icon" to 25
            )
        }

        val beacon = database.migrate().beaconDao().get(1)!!

        assertEquals("Camp", beacon.name)
        assertEquals("By the creek", beacon.comment)
        assertEquals(BeaconOwner.User, beacon.owner)
        assertEquals(AppColor.Green, beacon.color)
        assertEquals(BeaconIcon.View, beacon.icon)
        assertEquals(emptyList<String>(), beacon.imagePaths)
    }

    @Test
    fun notesFromTheStartingVersionAreReadable() = runBlocking {
        database.create(STARTING_VERSION) {
            insert("notes", "_id" to 1, "title" to "Todo", "contents" to "Pack water", "created" to 0)
        }

        val note = database.migrate().noteDao().get(1)!!

        assertEquals("Todo", note.title)
        assertEquals("Pack water", note.contents)
    }

    @Test
    fun packingListsFromTheStartingVersionAreReadable() = runBlocking {
        database.create(STARTING_VERSION) {
            insert("packs", "_id" to 1, "name" to "Weekend")
            insert(
                "items",
                "name" to "Stove",
                "packId" to 1,
                "category" to 4,
                "amount" to 1.0,
                "desiredAmount" to 1.0,
                "weight" to 90.0,
                "weightUnits" to WeightUnits.Grams.id,
                "isOptional" to false
            )
        }

        val migrated = database.migrate()

        assertEquals("Weekend", migrated.packDao().get(1)!!.name)
        val item = migrated.packItemDao().getFromPackAsync(1).single()
        assertEquals("Stove", item.name)
        assertEquals(ItemCategory.Fire, item.category)
        assertEquals(WeightUnits.Grams, item.weightUnits)
    }

    @Test
    fun tidesFromTheStartingVersionAreReadable() = runBlocking {
        database.create(STARTING_VERSION) {
            insert(
                "tide_tables",
                "_id" to 1,
                "name" to "Harbor",
                "isSemidiurnal" to true,
                "isVisible" to true,
                "estimateType" to 1,
                "lunitidalIntervalIsUtc" to true
            )
            insert("tide_table_rows", "table_id" to 1, "time" to 5000, "high" to true, "height" to 2.5)
        }

        val migrated = database.migrate()

        assertEquals("Harbor", migrated.tideSourceDao().getTideSource(1)!!.name)
        val tide = migrated.tideSourceDao().getTideSourceRows(1).single()
        assertEquals(Instant.ofEpochMilli(5000), tide.time)
        assertEquals(2.5f, tide.heightMeters)
    }

    @Test
    fun fieldGuideEntriesFromTheStartingVersionAreReadable() = runBlocking {
        database.create(STARTING_VERSION) {
            insert("field_guide_pages", "_id" to 1, "name" to "Chanterelle", "images" to "", "tags" to "")
            insert(
                "field_guide_sightings",
                "field_guide_page_id" to 1,
                "time" to 3000,
                "notes" to "Under the oak",
                "show_on_map" to true
            )
        }

        val migrated = database.migrate()

        assertEquals("Chanterelle", migrated.fieldGuidePageDao().getPage(1)!!.name)
        val sighting = migrated.fieldGuideSightingDao().getSightingsForPage(1).single()
        assertEquals("Under the oak", sighting.notes)
        assertEquals(Instant.ofEpochMilli(3000), sighting.updatedOn)
    }

    @Test
    fun mapsFromTheStartingVersionAreReadable() = runBlocking {
        database.create(STARTING_VERSION) {
            insert(
                "maps",
                "_id" to 1,
                "name" to "Park",
                "filename" to "maps/1.webp",
                "warped" to true,
                "rotated" to true,
                "projection" to 2,
                "rotation" to 905,
                "visible" to true
            )
            insert(
                "offline_map_files",
                "_id" to 1,
                "name" to "Region",
                "type" to 1,
                "path" to "trail_maps/1.map",
                "size_bytes" to 2048,
                "created_on" to 0,
                "visible" to true
            )
        }

        val migrated = database.migrate()

        val photoMap = migrated.photoMapDao().get(1)!!
        assertEquals("maps/1.webp", photoMap.filename)
        assertEquals(MapProjectionType.CylindricalEquidistant, photoMap.projection)
        assertEquals(905, photoMap.rotation)
        val offlineMap = migrated.trailMapDao().get(1)!!
        assertEquals("trail_maps/1.map", offlineMap.path)
        assertEquals(2048L, offlineMap.sizeBytes)
    }

    private fun SQLiteDatabase.insertSampleRows(): Map<String, List<Row>> {
        return getColumnsByTable().mapValues { (table, columns) ->
            val filled = sampleRow(table, columns, id = 5)
            val sparse = sampleRow(table, columns, id = 9, leaveNullableEmpty = true)
            listOf(filled, sparse).onEach { insert(table, *it.toList().toTypedArray()) }
        }
    }

    private fun sampleRow(
        table: String,
        columns: List<Column>,
        id: Long,
        leaveNullableEmpty: Boolean = false
    ): Row {
        return columns.withIndex().associate { (index, column) ->
            column.name to when {
                column.name == "_id" -> id
                leaveNullableEmpty && column.isNullable -> null
                column.type == "INTEGER" -> id * 100 + index
                column.type == "REAL" -> id * 100 + index + 0.5
                column.type == "BLOB" -> listOf(id.toByte(), index.toByte())
                else -> "$table.${column.name}.$id"
            }
        }
    }

    private fun SQLiteDatabase.insertBeacon(id: Int, temporary: Boolean) {
        insert(
            "beacons",
            "_id" to id,
            "name" to "Beacon",
            "latitude" to 1.0,
            "longitude" to 2.0,
            "visible" to true,
            "temporary" to temporary
        )
    }

    private fun SQLiteDatabase.insertStepBucket(id: Int, steps: Int, activeTime: Int) {
        insert(
            "step_count_buckets",
            "_id" to id,
            "period_id" to 1,
            "start_time" to 0,
            "end_time" to 1,
            "steps" to steps,
            "active_time" to activeTime
        )
    }

    private fun SQLiteDatabase.insertSighting(id: Int, time: Long?) {
        insert(
            "field_guide_sightings",
            "_id" to id,
            "field_guide_page_id" to 1,
            "time" to time,
            "show_on_map" to true
        )
    }

    private fun migratedColumn(table: String, column: String): List<Any?> {
        return database.migrate().openHelper.writableDatabase
            .queryRows("SELECT `$column` FROM `$table` ORDER BY _id")
            .map { it[column] }
    }

    companion object {
        private const val STARTING_VERSION = 61
    }
}
