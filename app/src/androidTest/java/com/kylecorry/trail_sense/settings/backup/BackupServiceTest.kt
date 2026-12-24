package com.kylecorry.trail_sense.settings.backup

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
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
        // Without an app version file, a zip that somehow passes listing fails as a newer backup and never restores
        ZipOutputStream(file.outputStream()).use {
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
