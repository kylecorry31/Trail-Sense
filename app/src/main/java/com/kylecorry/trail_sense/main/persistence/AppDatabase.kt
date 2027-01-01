package com.kylecorry.trail_sense.main.persistence

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.plugins.infrastructure.persistence.PluginDao
import com.kylecorry.trail_sense.plugins.infrastructure.persistence.PluginEntity
import com.kylecorry.trail_sense.plugins.infrastructure.persistence.PluginRegistrationDao
import com.kylecorry.trail_sense.plugins.infrastructure.persistence.PluginRegistrationEntity
import com.kylecorry.trail_sense.shared.automations.AutomationDao
import com.kylecorry.trail_sense.shared.automations.AutomationEntity
import com.kylecorry.trail_sense.shared.dem.DigitalElevationModelDao
import com.kylecorry.trail_sense.shared.dem.DigitalElevationModelEntity
import com.kylecorry.trail_sense.shared.logging.Logger
import com.kylecorry.trail_sense.shared.map_layers.tiles.infrastructure.persistance.CachedTileDao
import com.kylecorry.trail_sense.shared.map_layers.tiles.infrastructure.persistance.CachedTileEntity
import com.kylecorry.trail_sense.tools.battery.domain.BatteryReadingEntity
import com.kylecorry.trail_sense.tools.battery.infrastructure.persistence.BatteryDao
import com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence.BeaconDao
import com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence.BeaconEntity
import com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence.BeaconGroupDao
import com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence.BeaconGroupEntity
import com.kylecorry.trail_sense.tools.clouds.infrastructure.persistence.CloudReadingDao
import com.kylecorry.trail_sense.tools.clouds.infrastructure.persistence.CloudReadingEntity
import com.kylecorry.trail_sense.tools.field_guide.infrastructure.FieldGuidePageDao
import com.kylecorry.trail_sense.tools.field_guide.infrastructure.FieldGuidePageEntity
import com.kylecorry.trail_sense.tools.field_guide.infrastructure.FieldGuideSightingDao
import com.kylecorry.trail_sense.tools.field_guide.infrastructure.FieldGuideSightingEntity
import com.kylecorry.trail_sense.tools.lightning.infrastructure.persistence.LightningStrikeDao
import com.kylecorry.trail_sense.tools.lightning.infrastructure.persistence.LightningStrikeEntity
import com.kylecorry.trail_sense.tools.navigation.infrastructure.persistence.NavigationBearingDao
import com.kylecorry.trail_sense.tools.navigation.infrastructure.persistence.NavigationBearingEntity
import com.kylecorry.trail_sense.tools.notes.domain.Note
import com.kylecorry.trail_sense.tools.notes.infrastructure.NoteDao
import com.kylecorry.trail_sense.tools.offline_maps.infrastructure.photo_maps.persistence.PhotoMapEntity
import com.kylecorry.trail_sense.tools.offline_maps.infrastructure.groups.MapGroupDao
import com.kylecorry.trail_sense.tools.offline_maps.infrastructure.groups.MapGroupEntity
import com.kylecorry.trail_sense.tools.offline_maps.infrastructure.photo_maps.persistence.PhotoMapDao
import com.kylecorry.trail_sense.tools.offline_maps.infrastructure.photo_maps.commands.RebaseMapCalibrationWorker
import com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.persistence.TrailMapDao
import com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.persistence.TrailMapEntity
import com.kylecorry.trail_sense.tools.packs.infrastructure.PackDao
import com.kylecorry.trail_sense.tools.packs.infrastructure.PackEntity
import com.kylecorry.trail_sense.tools.packs.infrastructure.PackItemDao
import com.kylecorry.trail_sense.tools.packs.infrastructure.PackItemEntity
import com.kylecorry.trail_sense.tools.paths.domain.WaypointEntity
import com.kylecorry.trail_sense.tools.paths.infrastructure.persistence.PathDao
import com.kylecorry.trail_sense.tools.paths.infrastructure.persistence.PathEntity
import com.kylecorry.trail_sense.tools.paths.infrastructure.persistence.PathGroupDao
import com.kylecorry.trail_sense.tools.paths.infrastructure.persistence.PathGroupEntity
import com.kylecorry.trail_sense.tools.paths.infrastructure.persistence.WaypointDao
import com.kylecorry.trail_sense.tools.pedometer.infrastructure.persistence.StepCountBucketEntity
import com.kylecorry.trail_sense.tools.pedometer.infrastructure.persistence.StepTrackerDao
import com.kylecorry.trail_sense.tools.pedometer.infrastructure.persistence.StepTrackingPeriodEntity
import com.kylecorry.trail_sense.tools.tides.infrastructure.persistence.TideSourceDao
import com.kylecorry.trail_sense.tools.tides.infrastructure.persistence.TideSourceEntity
import com.kylecorry.trail_sense.tools.tides.infrastructure.persistence.TideSourceRowEntity
import com.kylecorry.trail_sense.tools.weather.infrastructure.persistence.PressureReadingDao
import com.kylecorry.trail_sense.tools.weather.infrastructure.persistence.PressureReadingEntity
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.persistence.SleepSoundMixDao
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.persistence.SleepSoundMixEntity
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.persistence.SleepSoundMixSoundEntity

@Suppress("LocalVariableName")
@Database(
    entities = [
        PackItemEntity::class,
        Note::class,
        WaypointEntity::class,
        PressureReadingEntity::class,
        BeaconEntity::class,
        BeaconGroupEntity::class,
        PhotoMapEntity::class,
        BatteryReadingEntity::class,
        PackEntity::class,
        CloudReadingEntity::class,
        PathEntity::class,
        TideSourceEntity::class,
        TideSourceRowEntity::class,
        PathGroupEntity::class,
        LightningStrikeEntity::class,
        MapGroupEntity::class,
        FieldGuidePageEntity::class,
        FieldGuideSightingEntity::class,
        DigitalElevationModelEntity::class,
        NavigationBearingEntity::class,
        CachedTileEntity::class,
        PluginEntity::class,
        PluginRegistrationEntity::class,
        TrailMapEntity::class,
        StepTrackingPeriodEntity::class,
        StepCountBucketEntity::class,
        SleepSoundMixEntity::class,
        SleepSoundMixSoundEntity::class,
        AutomationEntity::class
    ],
    version = 67,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun automationDao(): AutomationDao
    abstract fun packItemDao(): PackItemDao
    abstract fun packDao(): PackDao
    abstract fun waypointDao(): WaypointDao
    abstract fun tideSourceDao(): TideSourceDao
    abstract fun pressureDao(): PressureReadingDao
    abstract fun beaconDao(): BeaconDao
    abstract fun beaconGroupDao(): BeaconGroupDao
    abstract fun noteDao(): NoteDao
    abstract fun photoMapDao(): PhotoMapDao
    abstract fun mapGroupDao(): MapGroupDao
    abstract fun batteryDao(): BatteryDao
    abstract fun cloudDao(): CloudReadingDao
    abstract fun pathDao(): PathDao
    abstract fun pathGroupDao(): PathGroupDao
    abstract fun lightningDao(): LightningStrikeDao
    abstract fun fieldGuidePageDao(): FieldGuidePageDao
    abstract fun fieldGuideSightingDao(): FieldGuideSightingDao
    abstract fun digitalElevationModelDao(): DigitalElevationModelDao
    abstract fun bearingDao(): NavigationBearingDao
    abstract fun cachedTileDao(): CachedTileDao
    abstract fun pluginDao(): PluginDao
    abstract fun pluginRegistrationDao(): PluginRegistrationDao
    abstract fun trailMapDao(): TrailMapDao
    abstract fun stepTrackerDao(): StepTrackerDao
    abstract fun sleepSoundMixDao(): SleepSoundMixDao

    companion object {
        private const val TAG = "AppDatabase"
        private const val DATABASE_NAME = "trail_sense"

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return synchronized(this) {
                instance ?: buildDatabase(context).also { instance = it }
            }
        }

        fun close() {
            synchronized(this) {
                instance?.close()
                instance = null
            }
        }

        fun createCheckpoint(context: Context) {
            getInstance(context).query(SimpleSQLiteQuery("pragma wal_checkpoint(full)"))
        }

        private fun withLogging(vararg migrations: Migration): Array<Migration> {
            return migrations.map { migration ->
                object : Migration(migration.startVersion, migration.endVersion) {
                    override fun migrate(db: SupportSQLiteDatabase) {
                        getAppService<Logger>().info(TAG, "Migrating database from version $startVersion to $endVersion")
                        migration.migrate(db)
                    }
                }
            }.toTypedArray()
        }

        @VisibleForTesting
        internal fun buildDatabase(context: Context, name: String = DATABASE_NAME): AppDatabase {

            val MIGRATION_1_2 = object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `notes` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT, `contents` TEXT, `created` INTEGER NOT NULL)")
                }
            }

            val MIGRATION_2_3 = object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `waypoints` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `altitude` REAL, `createdOn` INTEGER NOT NULL)")
                }
            }

            val MIGRATION_3_4 = object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `pressures` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `pressure` REAL NOT NULL, `altitude` REAL NOT NULL, `altitude_accuracy` REAL, `temperature` REAL NOT NULL, `time` INTEGER NOT NULL)")
                }
            }

            val MIGRATION_4_5 = object : Migration(4, 5) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `beacons` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `visible` INTEGER NOT NULL DEFAULT 1, `comment` TEXT DEFAULT NULL, `beacon_group_id` INTEGER DEFAULT NULL, `elevation` REAL DEFAULT NULL)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `beacon_groups` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)")
                }
            }

            val MIGRATION_5_6 = object : Migration(5, 6) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `beacons` ADD COLUMN `temporary` INTEGER NOT NULL DEFAULT 0")
                }
            }

            val MIGRATION_6_7 = object : Migration(6, 7) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `waypoints` ADD COLUMN `cellType` INTEGER DEFAULT NULL")
                    db.execSQL("ALTER TABLE `waypoints` ADD COLUMN `cellQuality` INTEGER DEFAULT NULL")
                }
            }

            val MIGRATION_7_8 = object : Migration(7, 8) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `tides` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `reference_high` INTEGER NOT NULL, `name` TEXT DEFAULT NULL, `latitude` REAL DEFAULT NULL, `longitude` REAL DEFAULT NULL)")
                }
            }

            val MIGRATION_8_9 = object : Migration(8, 9) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `pressures` ADD COLUMN `humidity` REAL NOT NULL DEFAULT 0")
                }
            }

            val MIGRATION_9_10 = object : Migration(9, 10) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `maps` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `filename` TEXT NOT NULL, `latitude1` REAL DEFAULT NULL, `longitude1` REAL DEFAULT NULL, `percentX1` REAL DEFAULT NULL, `percentY1` REAL DEFAULT NULL, `latitude2` REAL DEFAULT NULL, `longitude2` REAL DEFAULT NULL, `percentX2` REAL DEFAULT NULL, `percentY2` REAL DEFAULT NULL)")
                }
            }

            val MIGRATION_10_11 = object : Migration(10, 11) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `battery` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `percent` REAL NOT NULL, `isCharging` INTEGER NOT NULL, `time` INTEGER NOT NULL)")
                }
            }

            val MIGRATION_11_12 = object : Migration(11, 12) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `battery` ADD COLUMN `capacity` REAL NOT NULL DEFAULT 0")
                }
            }

            val MIGRATION_12_13 = object : Migration(12, 13) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `beacons` ADD COLUMN `color` INTEGER NOT NULL DEFAULT 1")
                    db.execSQL("ALTER TABLE `beacons` ADD COLUMN `owner` INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("UPDATE `beacons` SET `owner` = 1 WHERE `temporary` = 1")
                }
            }

            val MIGRATION_13_14 = object : Migration(13, 14) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `maps` ADD COLUMN `warped` INTEGER NOT NULL DEFAULT 1")
                    db.execSQL("ALTER TABLE `maps` ADD COLUMN `rotated` INTEGER NOT NULL DEFAULT 1")
                }
            }

            val MIGRATION_14_15 = object : Migration(14, 15) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `items` ADD COLUMN `desiredAmount` REAL NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE `items` ADD COLUMN `weight` REAL DEFAULT NULL")
                    db.execSQL("ALTER TABLE `items` ADD COLUMN `weightUnits` INTEGER DEFAULT NULL")
                    db.execSQL("ALTER TABLE `items` ADD COLUMN `packId` INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `packs` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)")
                }
            }

            val MIGRATION_15_16 = object : Migration(15, 16) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `waypoints` ADD COLUMN `pathId` INTEGER NOT NULL DEFAULT 0")
                }
            }

            val MIGRATION_16_17 = object : Migration(16, 17) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `clouds` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `time` INTEGER NOT NULL, `cover` REAL NOT NULL)")
                }
            }

            val MIGRATION_17_18 = object : Migration(17, 18) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `paths` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT, `lineStyle` INTEGER NOT NULL, `pointStyle` INTEGER NOT NULL, `color` INTEGER NOT NULL, `visible` INTEGER NOT NULL, `temporary` INTEGER NOT NULL, `distance` REAL NOT NULL, `numWaypoints` INTEGER NOT NULL, `startTime` INTEGER, `endTime` INTEGER, `north` REAL NOT NULL, `east` REAL NOT NULL, `south` REAL NOT NULL, `west` REAL NOT NULL)")
                }
            }

            val MIGRATION_18_19 = object : Migration(18, 19) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `maps` ADD COLUMN `projection` INTEGER NOT NULL DEFAULT 1")
                    db.execSQL("ALTER TABLE `maps` ADD COLUMN `rotation` INTEGER NOT NULL DEFAULT 0")
                }
            }

            val MIGRATION_19_20 = object : Migration(19, 20) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `tides` ADD COLUMN `mtl` REAL DEFAULT NULL")
                    db.execSQL("ALTER TABLE `tides` ADD COLUMN `mllw` REAL DEFAULT NULL")
                    db.execSQL("ALTER TABLE `tides` ADD COLUMN `mn` REAL DEFAULT NULL")
                }
            }

            val MIGRATION_20_21 = object : Migration(20, 21) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `tides` ADD COLUMN `diurnal` INTEGER NOT NULL DEFAULT 0")
                }
            }

            val MIGRATION_21_22 = object : Migration(21, 22) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `tide_tables` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT, `latitude` REAL, `longitude` REAL)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `tide_table_rows` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `table_id` INTEGER NOT NULL, `time` INTEGER NOT NULL, `high` INTEGER NOT NULL, `height` REAL)")
                }
            }

            val MIGRATION_22_23 = object : Migration(22, 23) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `beacon_groups` ADD COLUMN `parent` INTEGER DEFAULT NULL")
                }
            }

            val MIGRATION_23_24 = object : Migration(23, 24) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `path_groups` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `parent` INTEGER DEFAULT NULL)")
                    db.execSQL("ALTER TABLE `paths` ADD COLUMN `parentId` INTEGER DEFAULT NULL")
                }
            }

            val MIGRATION_24_25 = object : Migration(24, 25) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("DROP TABLE tides")
                    db.execSQL("ALTER TABLE `tide_tables` ADD COLUMN `isSemidiurnal` INTEGER NOT NULL DEFAULT 1")
                    db.execSQL("ALTER TABLE `tide_tables` ADD COLUMN `isVisible` INTEGER NOT NULL DEFAULT 1")
                }
            }

            val MIGRATION_25_26 = object : Migration(25, 26) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `beacons` ADD COLUMN `icon` INTEGER DEFAULT NULL")
                }
            }

            val MIGRATION_26_27 = object : Migration(26, 27) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `clouds` ADD COLUMN `genus` INTEGER NOT NULL DEFAULT 1")
                }
            }

            val MIGRATION_27_28 = object : Migration(27, 28) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("DROP TABLE `clouds`")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `clouds` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `time` INTEGER NOT NULL, `genus` INTEGER DEFAULT NULL)")
                }
            }

            val MIGRATION_28_29 = object : Migration(28, 29) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `pressures` ADD COLUMN `latitude` REAL NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE `pressures` ADD COLUMN `longitude` REAL NOT NULL DEFAULT 0")
                }
            }

            val MIGRATION_29_30 = object : Migration(29, 30) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `lightning` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `time` INTEGER NOT NULL, `distance` REAL NOT NULL)")
                }
            }

            val MIGRATION_30_31 = object : Migration(30, 31) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `map_groups` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `parent` INTEGER DEFAULT NULL)")
                    db.execSQL("ALTER TABLE `maps` ADD COLUMN `parent` INTEGER DEFAULT NULL")
                }
            }

            val MIGRATION_31_32 = object : Migration(31, 32) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    val request =
                        OneTimeWorkRequestBuilder<RebaseMapCalibrationWorker>().build()
                    WorkManager.getInstance(context).enqueue(request)
                }
            }

            val MIGRATION_32_33 = object : Migration(32, 33) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    // WHY: The column type can't be changed, so rotation is stored multiplied by 10 for one decimal place
                    db.execSQL("UPDATE `maps` SET `rotation` = `rotation` * 10")
                }
            }

            val MIGRATION_33_34 = object : Migration(33, 34) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `tide_tables` ADD COLUMN `estimateType` INTEGER NOT NULL DEFAULT 1")
                }
            }

            val MIGRATION_34_35 = object : Migration(34, 35) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `tide_constituents` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `table_id` INTEGER NOT NULL, `constituent_id` INTEGER NOT NULL, `amplitude` REAL NOT NULL, `phase` REAL NOT NULL)")
                }
            }

            val MIGRATION_35_36 = object : Migration(35, 36) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `tide_tables` ADD COLUMN `lunitidalInterval` INTEGER DEFAULT NULL")
                }
            }

            val MIGRATION_36_37 = object : Migration(36, 37) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `tide_tables` ADD COLUMN `lunitidalIntervalIsUtc` INTEGER NOT NULL DEFAULT 1")
                }
            }

            val MIGRATION_37_38 = object : Migration(37, 38) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `maps` ADD COLUMN `pdfWidth` INTEGER DEFAULT NULL")
                    db.execSQL("ALTER TABLE `maps` ADD COLUMN `pdfHeight` INTEGER DEFAULT NULL")
                }
            }

            val MIGRATION_38_39 = object : Migration(38, 39) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `field_guide_pages` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `images` TEXT NOT NULL, `tags` TEXT NOT NULL, `notes` TEXT DEFAULT NULL)")
                }
            }

            val MIGRATION_39_40 = object : Migration(39, 40) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `field_guide_pages` ADD COLUMN `import_id` INTEGER DEFAULT NULL")
                }
            }

            val MIGRATION_40_41 = object : Migration(40, 41) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `field_guide_sightings` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `field_guide_page_id` INTEGER NOT NULL, `time` INTEGER DEFAULT NULL, `latitude` REAL DEFAULT NULL, `longitude` REAL DEFAULT NULL, `altitude` REAL DEFAULT NULL, `harvested` INTEGER DEFAULT NULL, `notes` TEXT DEFAULT NULL)")
                }
            }

            val MIGRATION_41_42 = object : Migration(41, 42) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `maps` ADD COLUMN `visible` INTEGER NOT NULL DEFAULT 1")
                }
            }

            val MIGRATION_42_43 = object : Migration(42, 43) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `dem` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `resolution` INTEGER NOT NULL, `compression_method` TEXT NOT NULL, `version` TEXT NOT NULL, `filename` TEXT NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, `a` REAL NOT NULL, `b` REAL NOT NULL, `north` REAL NOT NULL, `south` REAL NOT NULL, `east` REAL NOT NULL, `west` REAL NOT NULL)")
                }
            }

            val MIGRATION_43_44 = object : Migration(43, 44) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `navigation_bearings` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bearing` REAL NOT NULL, `start_latitude` REAL DEFAULT NULL, `start_longitude` REAL DEFAULT NULL, `start_time` INTEGER DEFAULT NULL, `is_active` INTEGER NOT NULL)")
                }
            }

            val MIGRATION_44_45 = object : Migration(44, 45) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_waypoints_pathId ON waypoints(pathId)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_beacons_beacon_group_id ON beacons(beacon_group_id)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_items_packId ON items(packId)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_maps_parent ON maps(parent)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_paths_parentId ON paths(parentId)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_field_guide_sightings_field_guide_page_id ON field_guide_sightings(field_guide_page_id)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_tide_table_rows_table_id ON tide_table_rows(table_id)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_pressures_time ON pressures(time)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_battery_time ON battery(time)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_clouds_time ON clouds(time)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_beacons_temporary_owner ON beacons(temporary, owner)")
                }
            }

            val MIGRATION_45_46 = object : Migration(45, 46) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `field_guide_sightings` ADD COLUMN `show_on_map` INTEGER NOT NULL DEFAULT 1")
                }
            }

            val MIGRATION_46_47 = object : Migration(46, 47) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `cached_tiles` (
                            `_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `key` TEXT NOT NULL,
                            `x` INTEGER NOT NULL,
                            `y` INTEGER NOT NULL,
                            `z` INTEGER NOT NULL,
                            `filename` TEXT NOT NULL,
                            `created_on` INTEGER NOT NULL,
                            `last_used_on` INTEGER NOT NULL,
                            `size_bytes` INTEGER NOT NULL,
                            `has_alpha` INTEGER NOT NULL
                        )
                    """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_cached_tiles_key_x_y_z ON cached_tiles(`key`, x, y, z)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS index_cached_tiles_last_used_on ON cached_tiles(last_used_on)")
                }
            }

            val MIGRATION_47_48 = object : Migration(47, 48) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `items` ADD COLUMN `isOptional` INTEGER NOT NULL DEFAULT 0")
                }
            }

            val MIGRATION_48_49 = object : Migration(48, 49) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `dem` ADD COLUMN `has_water_mask` INTEGER NOT NULL DEFAULT 0")
                }
            }

            val MIGRATION_49_50 = object : Migration(49, 50) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `plugins` (`package_id` TEXT NOT NULL, `signature` TEXT NOT NULL, PRIMARY KEY(`package_id`))")
                }
            }

            val MIGRATION_50_51 = object : Migration(50, 51) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `plugin_registrations` (`package_id` TEXT NOT NULL, `version_code` INTEGER NOT NULL, `payload` BLOB NOT NULL, PRIMARY KEY(`package_id`))")
                }
            }

            val MIGRATION_51_52 = object : Migration(51, 52) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `offline_map_files` (
                            `_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `name` TEXT NOT NULL,
                            `type` INTEGER NOT NULL,
                            `path` TEXT NOT NULL,
                            `size_bytes` INTEGER NOT NULL,
                            `created_on` INTEGER NOT NULL,
                            `north` REAL DEFAULT NULL,
                            `east` REAL DEFAULT NULL,
                            `south` REAL DEFAULT NULL,
                            `west` REAL DEFAULT NULL,
                            `visible` INTEGER NOT NULL
                        )
                    """.trimIndent()
                    )
                }
            }

            val MIGRATION_52_53 = object : Migration(52, 53) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `offline_map_files` ADD COLUMN `parent` INTEGER DEFAULT NULL")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_offline_map_files_parent` ON `offline_map_files` (`parent`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `offline_map_file_groups` (
                            `_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `name` TEXT NOT NULL,
                            `parent` INTEGER DEFAULT NULL
                        )
                    """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_offline_map_file_groups_parent` ON `offline_map_file_groups` (`parent`)")
                }
            }

            val MIGRATION_53_54 = object : Migration(53, 54) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `offline_map_files` ADD COLUMN `attribution` TEXT DEFAULT NULL")
                }
            }

            val MIGRATION_54_55 = object : Migration(54, 55) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("DROP table `offline_map_file_groups`")
                    db.execSQL("UPDATE `offline_map_files` SET `parent` = NULL")
                }
            }

            val MIGRATION_55_56 = object : Migration(55, 56) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `maps` ADD COLUMN `created_on` INTEGER DEFAULT NULL")
                }
            }

            val MIGRATION_56_57 = object : Migration(56, 57) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `step_tracking_periods` (
                            `_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `start_time` INTEGER NOT NULL,
                            `end_time` INTEGER DEFAULT NULL
                        )
                    """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_step_tracking_periods_end_time` ON `step_tracking_periods` (`end_time`)")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `step_count_buckets` (
                            `_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `period_id` INTEGER NOT NULL,
                            `start_time` INTEGER NOT NULL,
                            `end_time` INTEGER NOT NULL,
                            `steps` INTEGER NOT NULL
                        )
                    """.trimIndent()
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_step_count_buckets_period_id` ON `step_count_buckets` (`period_id`)")
                }
            }

            val MIGRATION_57_58 = object : Migration(57, 58) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `step_count_buckets` ADD COLUMN `active_time` INTEGER NOT NULL DEFAULT 0")
                }
            }

            val MIGRATION_58_59 = object : Migration(58, 59) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "UPDATE `step_count_buckets` SET `active_time` = 2000 * `steps` " +
                            "WHERE `steps` > 0 AND `active_time` = 0"
                    )
                }
            }

            val MIGRATION_59_60 = object : Migration(59, 60) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `field_guide_pages` ADD COLUMN `scientific_name` TEXT DEFAULT NULL")
                }
            }

            val MIGRATION_60_61 = object : Migration(60, 61) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `battery` ADD COLUMN `uptime` INTEGER DEFAULT NULL")
                    db.execSQL("ALTER TABLE `battery` ADD COLUMN `elapsed_realtime` INTEGER DEFAULT NULL")
                }
            }

            val MIGRATION_61_62 = object : Migration(61, 62) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("DROP TABLE IF EXISTS `tide_constituents`")
                }
            }

            val MIGRATION_62_63 = object : Migration(62, 63) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `sleep_sound_mixes` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `sleep_sound_mix_sounds` (`_id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `mix_id` INTEGER NOT NULL, `sound_id` INTEGER NOT NULL, `volume` REAL NOT NULL)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_sleep_sound_mix_sounds_mix_id` ON `sleep_sound_mix_sounds` (`mix_id`)")
                }
            }

            val MIGRATION_63_64 = object : Migration(63, 64) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS automations (broadcast TEXT NOT NULL, action TEXT NOT NULL, PRIMARY KEY(broadcast, action))")
                    db.execSQL("ALTER TABLE paths ADD COLUMN owner INTEGER NOT NULL DEFAULT 1")
                }
            }

            val MIGRATION_64_65 = object : Migration(64, 65) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `beacons` ADD COLUMN `images` TEXT DEFAULT NULL")
                }
            }

            val MIGRATION_65_66 = object : Migration(65, 66) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `field_guide_sightings` ADD COLUMN `updated_on` INTEGER NOT NULL DEFAULT 0")
                    // WHY: Users can enter a sighting time in the future, which would keep the sighting the most recent
                    db.execSQL(
                        "UPDATE `field_guide_sightings` SET `updated_on` = MIN(`time`, ?) WHERE `time` IS NOT NULL",
                        arrayOf<Any>(System.currentTimeMillis())
                    )
                }
            }

            val MIGRATION_66_67 = object : Migration(66, 67) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE `maps` ADD COLUMN `image_width` INTEGER DEFAULT NULL")
                    db.execSQL("ALTER TABLE `maps` ADD COLUMN `image_height` INTEGER DEFAULT NULL")
                }
            }

            return Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(*withLogging(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                    MIGRATION_10_11,
                    MIGRATION_11_12,
                    MIGRATION_12_13,
                    MIGRATION_13_14,
                    MIGRATION_14_15,
                    MIGRATION_15_16,
                    MIGRATION_16_17,
                    MIGRATION_17_18,
                    MIGRATION_18_19,
                    MIGRATION_19_20,
                    MIGRATION_20_21,
                    MIGRATION_21_22,
                    MIGRATION_22_23,
                    MIGRATION_23_24,
                    MIGRATION_24_25,
                    MIGRATION_25_26,
                    MIGRATION_26_27,
                    MIGRATION_27_28,
                    MIGRATION_28_29,
                    MIGRATION_29_30,
                    MIGRATION_30_31,
                    MIGRATION_31_32,
                    MIGRATION_32_33,
                    MIGRATION_33_34,
                    MIGRATION_34_35,
                    MIGRATION_35_36,
                    MIGRATION_36_37,
                    MIGRATION_37_38,
                    MIGRATION_38_39,
                    MIGRATION_39_40,
                    MIGRATION_40_41,
                    MIGRATION_41_42,
                    MIGRATION_42_43,
                    MIGRATION_43_44,
                    MIGRATION_44_45,
                    MIGRATION_45_46,
                    MIGRATION_46_47,
                    MIGRATION_47_48,
                    MIGRATION_48_49,
                    MIGRATION_49_50,
                    MIGRATION_50_51,
                    MIGRATION_51_52,
                    MIGRATION_52_53,
                    MIGRATION_53_54,
                    MIGRATION_54_55,
                    MIGRATION_55_56,
                    MIGRATION_56_57,
                    MIGRATION_57_58,
                    MIGRATION_58_59,
                    MIGRATION_59_60,
                    MIGRATION_60_61,
                    MIGRATION_61_62,
                    MIGRATION_62_63,
                    MIGRATION_63_64,
                    MIGRATION_64_65,
                    MIGRATION_65_66,
                    MIGRATION_66_67
                ))
                .build()
        }
    }
}
