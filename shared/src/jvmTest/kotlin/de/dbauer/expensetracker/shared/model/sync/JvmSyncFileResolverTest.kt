package de.dbauer.expensetracker.shared.model.sync

import de.dbauer.expensetracker.shared.model.backup.MAX_BACKUP_SIZE
import kotlinx.coroutines.test.runTest
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class JvmSyncFileResolverTest {
    private val folder = Files.createTempDirectory("sync-resolver").toFile()

    @AfterTest
    fun tearDown() {
        folder.deleteRecursively()
    }

    private fun resolve(file: File) = JvmSyncFileResolver().resolve(file.absolutePath)

    @Test
    fun aFileThatIsTooLargeIsNotLoaded() =
        runTest {
            val file = File(folder, "video.mp4")
            RandomAccessFile(file, "rw").use { it.setLength(MAX_BACKUP_SIZE + 1L) }
            assertEquals(SyncError.Invalid, assertFailsWith<SyncFileException> { resolve(file).read() }.error)
        }

    @Test
    fun aFileLargerThanTheBufferIsReadCompletely() =
        runTest {
            val content = ByteArray(300_001) { it.toByte() }
            val file = File(folder, "sync.json").apply { writeBytes(content) }
            assertContentEquals(content, resolve(file).read())
        }

    @Test
    fun aSymbolicLinkStaysAndItsTargetIsWritten() =
        runTest {
            val cloud = File(folder, "cloud").apply { mkdir() }
            val target = File(cloud, "sync.json").apply { writeText("old") }
            val link = File(folder, "link.json")
            Files.createSymbolicLink(link.toPath(), target.toPath())

            resolve(link).write("new".encodeToByteArray())
            assertEquals("new", target.readText())
            assertTrue(Files.isSymbolicLink(link.toPath()))
            assertEquals(listOf("sync.json"), cloud.list()?.toList())
        }
}
