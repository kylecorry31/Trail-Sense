package com.kylecorry.trail_sense.main.persistence

object MigrationRules {

    val removedTables = setOf("tides", "tide_constituents", "offline_map_file_groups")

    private val nonNullDefaultsOfAddedColumns: Map<String, Row> = mapOf(
        "battery" to mapOf("capacity" to 0.0),
        "beacons" to mapOf("temporary" to 0L, "color" to 1L),
        "dem" to mapOf("has_water_mask" to 0L),
        "field_guide_sightings" to mapOf("show_on_map" to 1L),
        "items" to mapOf("packId" to 0L, "desiredAmount" to 0.0, "isOptional" to 0L),
        "maps" to mapOf(
            "warped" to 1L,
            "rotated" to 1L,
            "projection" to 1L,
            "rotation" to 0L,
            "visible" to 1L
        ),
        "paths" to mapOf("owner" to 1L),
        "pressures" to mapOf("humidity" to 0.0, "latitude" to 0.0, "longitude" to 0.0),
        "step_count_buckets" to mapOf("active_time" to 0L),
        "tide_tables" to mapOf(
            "isSemidiurnal" to 1L,
            "isVisible" to 1L,
            "estimateType" to 1L,
            "lunitidalIntervalIsUtc" to 1L
        ),
        "waypoints" to mapOf("pathId" to 0L)
    )

    fun expectedRows(
        table: String,
        columns: List<String>,
        oldRows: List<Row>,
        fromVersion: Int
    ): List<Row> {
        // WHY: Version 28 recreated clouds, because a cover percentage can't be converted to a genus
        if (table == "clouds" && fromVersion < 28) {
            return emptyList()
        }
        val emptyRow = columns.associateWith<String, Any?> { null } +
            nonNullDefaultsOfAddedColumns[table].orEmpty()
        return oldRows.map { transform(table, emptyRow + it, fromVersion) }
    }

    private fun transform(table: String, row: Row, fromVersion: Int): Row {
        return when {
            table == "beacons" && fromVersion < 13 ->
                row + ("owner" to if (row["temporary"] == 1L) 1L else 0L)

            table == "maps" && fromVersion < 33 ->
                row + ("rotation" to row["rotation"] as Long * 10)

            table == "offline_map_files" && fromVersion < 55 ->
                row + ("parent" to null)

            table == "step_count_buckets" && fromVersion < 59 -> estimateActiveTime(row)

            table == "field_guide_sightings" && fromVersion < 66 ->
                row + ("updated_on" to (row["time"] ?: 0L))

            else -> row
        }
    }

    private fun estimateActiveTime(row: Row): Row {
        val steps = row["steps"] as Long
        if (steps == 0L || row["active_time"] != 0L) {
            return row
        }
        return row + ("active_time" to 2000 * steps)
    }
}
