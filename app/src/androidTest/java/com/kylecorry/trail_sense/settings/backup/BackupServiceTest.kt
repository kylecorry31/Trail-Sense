package com.kylecorry.trail_sense.settings.backup

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.kylecorry.andromeda.core.system.AppData
import com.kylecorry.andromeda.files.ZipLimitExceededException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.random.Random

class BackupServiceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val file = File(context.cacheDir, "truncated_backup.zip")
    private val largeFile = File(context.filesDir, "overlapping_backup_test.bin")
    private val backups = listOf("first", "second").map { File(context.cacheDir, "${it}_backup.zip") }

    @After
    fun tearDown() {
        file.delete()
        largeFile.delete()
        backups.forEach { it.delete() }
    }

    @Test
    fun restoreTruncatedBackupThrowsInvalidBackup() {
        ZipOutputStream(file.outputStream()).use {
            it.putNextEntry(ZipEntry("files/app-version-1.txt"))
            it.putNextEntry(ZipEntry("shared_prefs/${context.packageName}_preferences.xml"))
            it.write("<map />".toByteArray())
            it.putNextEntry(ZipEntry("files/a.txt"))
            it.write("a".toByteArray())
            it.closeEntry()
            it.putNextEntry(ZipEntry("files/b.bin"))
            it.write(Random(0).nextBytes(200_000))
            it.closeEntry()
        }
        RandomAccessFile(file, "rw").use { it.setLength(it.length() / 2) }

        val service = BackupService(context)
        assertThrows(BackupService.InvalidBackupException::class.java) {
            runBlocking { service.restore(Uri.fromFile(file)) }
        }
    }

    @Test
    fun restoreFileThatIsNotABackupThrowsInvalidBackup() {
        val service = BackupService(context)
        file.writeText("not a zip")
        assertThrows(BackupService.InvalidBackupException::class.java) {
            runBlocking { service.restore(Uri.fromFile(file)) }
        }

        ZipOutputStream(file.outputStream()).use {
            it.putNextEntry(ZipEntry("photos/a.txt"))
        }
        assertThrows(BackupService.InvalidBackupException::class.java) {
            runBlocking { service.restore(Uri.fromFile(file)) }
        }
    }

    @Test
    fun restoreBackupFromNewerVersionThrowsNewerBackup() {
        ZipOutputStream(file.outputStream()).use {
            it.putNextEntry(ZipEntry("files/app-version-999999.txt"))
            it.putNextEntry(ZipEntry("shared_prefs/${context.packageName}_preferences.xml"))
            it.write("<map />".toByteArray())
        }

        assertThrows(BackupService.NewerBackupException::class.java) {
            runBlocking { BackupService(context).restore(Uri.fromFile(file)) }
        }
    }

    @Test
    fun extractionFailureKeepsPreferencesAndFiles() {
        val preferences = AppData.getSharedPrefsDirectory(context).apply { mkdirs() }
        val marker = File.createTempFile("restore", ".xml", preferences)
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("files/app-version-1.txt"))
                zip.putNextEntry(ZipEntry("shared_prefs/${context.packageName}_preferences.xml"))
                zip.write("<map />".toByteArray())
                zip.putNextEntry(ZipEntry("files/${largeFile.name}"))
                zip.write(1)
                zip.putNextEntry(ZipEntry("files/${largeFile.name}/child"))
                zip.write(2)
            }
            assertThrows(BackupService.InvalidBackupException::class.java) {
                runBlocking { BackupService(context).restore(Uri.fromFile(file)) }
            }
            assertTrue(marker.exists())
            assertFalse(largeFile.exists())
        } finally {
            marker.delete()
        }
    }

    @Test
    fun rejectsOversizedBackupBeforeChangingAppData() {
        val preferences = AppData.getSharedPrefsDirectory(context)
        preferences.mkdirs()
        val marker = File.createTempFile("restore", ".xml", preferences)
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("files/app-version-1.txt"))
                zip.putNextEntry(ZipEntry("shared_prefs/${context.packageName}_preferences.xml"))
                zip.write("<map />".toByteArray())
                zip.putNextEntry(ZipEntry("files/${largeFile.name}"))
                zip.write(ByteArray(100_000))
            }
            val service = BackupService(context, availableBytes = { 10_000L })
            val error = assertThrows(BackupService.InvalidBackupException::class.java) {
                runBlocking { service.restore(Uri.fromFile(file)) }
            }

            assertTrue(error.cause is ZipLimitExceededException)
            assertTrue(marker.exists())
            assertFalse(largeFile.exists())
        } finally {
            marker.delete()
        }
    }

    @Test
    fun restoresFilesAndMetadataBeyondTheFirstThousandEntries() = runBlocking {
        val directory = File(context.filesDir, "large-backup-test")
        try {
            ZipOutputStream(file.outputStream().buffered()).use { zip ->
                repeat(1001) {
                    zip.putNextEntry(ZipEntry("files/${directory.name}/$it"))
                    zip.write(it.toString().toByteArray())
                }
                zip.putNextEntry(ZipEntry("files/app-version-1.txt"))
                zip.putNextEntry(ZipEntry("shared_prefs/${context.packageName}_preferences.xml"))
                zip.write("<map />".toByteArray())
            }

            BackupService(context).restore(Uri.fromFile(file))

            assertTrue(File(directory, "1000").readText() == "1000")
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun restoresBackupCreatedByTheApp() = runBlocking {
        val service = BackupService(context)
        largeFile.writeText("backed up")
        assertTrue(service.backup(Uri.fromFile(file)))
        largeFile.writeText("changed")

        service.restore(Uri.fromFile(file))

        assertTrue(largeFile.readText() == "backed up")
        assertFalse(context.filesDir.parentFile!!.listFiles().orEmpty().any {
            it.name.startsWith("app-version-")
        })
    }

    @Test
    fun overlappingBackupsBothSucceed() = runBlocking {
        val block = Random(0).nextBytes(1_000_000)
        largeFile.outputStream().use { stream -> repeat(50) { stream.write(block) } }
        val (firstBackup, secondBackup) = backups

        withTimeout(60_000) {
            val first = async { BackupService(context).backup(Uri.fromFile(firstBackup)) }
            while (firstBackup.length() == 0L) {
                delay(10)
            }
            assertFalse(first.isCompleted)
            val second = async { BackupService(context).backup(Uri.fromFile(secondBackup)) }

            assertTrue(first.await())
            assertTrue(second.await())
        }

        backups.forEach { backup ->
            ZipFile(backup).use { zip ->
                val names = zip.entries().asSequence().map { it.name }.toList()
                assertTrue(names.any { it.startsWith("app-version-") })
                assertTrue("files/${largeFile.name}" in names)
            }
        }
    }
}
