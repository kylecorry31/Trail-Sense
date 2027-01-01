package com.kylecorry.trail_sense.main.persistence

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.core.content.contentValuesOf
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.Worker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.WorkManagerTestInitHelper
import org.json.JSONObject

typealias Row = Map<String, Any?>

data class Column(val name: String, val type: String, val isNullable: Boolean)

class MigrationTestDatabase {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private var appDatabase: AppDatabase? = null

    init {
        // WHY: A migration queues a worker which rewrites the maps in the app's real database
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setWorkerFactory(NoOpWorkerFactory).build()
        )
    }

    fun <T> create(version: Int, addData: SQLiteDatabase.() -> T): T {
        delete()
        val file = context.getDatabasePath(NAME)
        file.parentFile?.mkdirs()
        return SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            SchemaHistory.getStatements(version).forEach(db::execSQL)
            db.version = version
            db.addData()
        }
    }

    fun createCurrent(): SupportSQLiteDatabase {
        delete()
        return migrate().openHelper.writableDatabase
    }

    /**
     * @throws AssertionError if a migration fails or the result isn't what Room expects
     */
    fun migrate(): AppDatabase {
        val database = AppDatabase.buildDatabase(context, NAME)
        appDatabase = database
        try {
            // WHY: Room only migrates and validates the schema once the database is opened
            database.openHelper.writableDatabase
        } catch (e: Exception) {
            throw AssertionError("Migration failed: ${e.message}", e)
        }
        return database
    }

    fun delete() {
        appDatabase?.close()
        appDatabase = null
        context.deleteDatabase(NAME)
    }

    companion object {
        private const val NAME = "migration_test"
    }
}

private object NoOpWorkerFactory : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters
    ): ListenableWorker {
        return NoOpWorker(appContext, workerParameters)
    }
}

private class NoOpWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        return Result.success()
    }
}

private object SchemaHistory {

    private const val FIRST_EXPORTED_VERSION = 67

    fun getStatements(version: Int): List<String> {
        return if (version < FIRST_EXPORTED_VERSION) {
            getReconstructedStatements(version)
        } else {
            getExportedStatements(version)
        }
    }

    private fun getReconstructedStatements(version: Int): List<String> {
        val statements = readAsset("database-schema-history.json")
            .getJSONObject(version.toString())
            .getJSONArray("statements")
        return List(statements.length()) { statements.getString(it) }
    }

    private fun getExportedStatements(version: Int): List<String> {
        val entities = readAsset("${AppDatabase::class.java.name}/$version.json")
            .getJSONObject("database")
            .getJSONArray("entities")
        return List(entities.length()) { entities.getJSONObject(it) }.flatMap { entity ->
            val indices = entity.optJSONArray("indices")
            val statements = listOf(entity.getString("createSql")) +
                List(indices?.length() ?: 0) { indices!!.getJSONObject(it).getString("createSql") }
            statements.map { it.replace("\${TABLE_NAME}", entity.getString("tableName")) }
        }
    }

    private fun readAsset(path: String): JSONObject {
        return InstrumentationRegistry.getInstrumentation().context.assets
            .open(path)
            .bufferedReader()
            .use { JSONObject(it.readText()) }
    }
}

fun SQLiteDatabase.insert(table: String, vararg values: Pair<String, Any?>) {
    val converted = values.map { (column, value) ->
        column to if (value is List<*>) value.map { it as Byte }.toByteArray() else value
    }
    insertOrThrow(table, null, contentValuesOf(*converted.toTypedArray()))
}

fun SQLiteDatabase.getColumnsByTable(): Map<String, List<Column>> {
    return getColumnsByTable { query -> rawQuery(query, null).use(::readRows) }
}

fun SupportSQLiteDatabase.getColumnNamesByTable(): Map<String, List<String>> {
    return getColumnsByTable(::queryRows).mapValues { table -> table.value.map { it.name } }
}

fun SupportSQLiteDatabase.queryRows(query: String): List<Row> {
    return query(query).use(::readRows)
}

private fun getColumnsByTable(query: (String) -> List<Row>): Map<String, List<Column>> {
    val tables = query(
        "SELECT name FROM sqlite_master WHERE type = 'table' " +
            "AND name NOT IN ('android_metadata', 'room_master_table', 'sqlite_sequence')"
    ).map { it["name"] as String }
    return tables.associateWith { table ->
        query("PRAGMA table_info(`$table`)").map {
            Column(it["name"] as String, it["type"] as String, it["notnull"] == 0L)
        }
    }
}

private fun readRows(cursor: Cursor): List<Row> {
    return generateSequence { if (cursor.moveToNext()) cursor else null }.map {
        cursor.columnNames.indices.associate { i ->
            cursor.getColumnName(i) to when (cursor.getType(i)) {
                Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(i)
                Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(i)
                Cursor.FIELD_TYPE_STRING -> cursor.getString(i)
                Cursor.FIELD_TYPE_BLOB -> cursor.getBlob(i).toList()
                else -> null
            }
        }
    }.toList()
}
