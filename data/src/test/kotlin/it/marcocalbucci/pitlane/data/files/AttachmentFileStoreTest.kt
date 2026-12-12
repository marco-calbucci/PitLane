package it.marcocalbucci.pitlane.data.files

import it.marcocalbucci.pitlane.data.db.Fx
import it.marcocalbucci.pitlane.data.db.TestDatabase
import it.marcocalbucci.pitlane.data.repository.SqlDelightAttachmentRepository
import it.marcocalbucci.pitlane.domain.model.Attachment
import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import it.marcocalbucci.pitlane.domain.model.AttachmentOwner
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.Duration
import java.time.Instant
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** [AttachmentFileStore] on a temporary folder, alone and together with the JDBC repository. */
class AttachmentFileStoreTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val now = Instant.parse("2026-12-10T08:00:00.000Z")
    private val bytes = "contenuto della foto".toByteArray()

    private lateinit var directory: File
    private lateinit var store: AttachmentFileStore

    @Before
    fun setUp() {
        directory = File(temporary.root, "attachments")
        store = AttachmentFileStore(directory, EmptyCoroutineContext)
    }

    private class TrackedStream(content: ByteArray) : ByteArrayInputStream(content) {
        var closed = false

        override fun close() {
            closed = true
            super.close()
        }
    }

    private class FailingStream : InputStream() {
        var closed = false
        private var reads = 0

        override fun read(): Int {
            reads++
            if (reads > 3) throw IOException("disk error")
            return 1
        }

        override fun close() {
            closed = true
        }
    }

    private fun filesOnDisk(): List<String> = directory.list()?.sorted() ?: emptyList()

    @Test
    fun storeWritesTheFileCreatesTheFolderAndRecordsIt() {
        runBlocking {
            var calls = 0
            var presentWhenRecorded = false
            val source = TrackedStream(bytes)

            val stored = store.store("a1.jpg", source) {
                calls++
                presentWhenRecorded = File(directory, "a1.jpg").exists()
                true
            }

            assertTrue(stored)
            assertEquals(1, calls)
            assertTrue("the file must be in place when the metadata is recorded", presentWhenRecorded)
            assertEquals(listOf("a1.jpg"), filesOnDisk())
            assertTrue(bytes.contentEquals(File(directory, "a1.jpg").readBytes()))
            assertTrue(source.closed)
        }
    }

    @Test
    fun aCancellationAfterTheRecordStartsDoesNotLeaveAFileWithoutItsRow() {
        runBlocking {
            var committed = false
            var error: Throwable? = null
            val source = TrackedStream(bytes)

            val job = launch {
                val callerJob = coroutineContext.job
                error = runCatching {
                    store.store("a1.jpg", source) {
                        committed = true
                        callerJob.cancel(CancellationException("annullata"))
                        true
                    }
                }.exceptionOrNull()
            }
            job.join()

            assertTrue(committed)
            assertTrue("expected cancellation", error is CancellationException)
            assertEquals(listOf("a1.jpg"), filesOnDisk())
            assertTrue(source.closed)
        }
    }

    @Test
    fun aRefusedRecordDeletesTheFile() {
        runBlocking {
            val source = TrackedStream(bytes)

            val stored = store.store("a1.jpg", source) { false }

            assertFalse(stored)
            assertEquals(emptyList<String>(), filesOnDisk())
            assertTrue(source.closed)
        }
    }

    @Test
    fun aFailingRecordDeletesTheFileAndRethrows() {
        runBlocking {
            val source = TrackedStream(bytes)

            val error = runCatching { store.store("a1.jpg", source) { throw IllegalStateException("db") } }
                .exceptionOrNull()

            assertTrue(error is IllegalStateException)
            assertEquals(emptyList<String>(), filesOnDisk())
            assertTrue(source.closed)
        }
    }

    @Test
    fun aFailingCopyLeavesNoTemporaryFileAndNeverRecords() {
        runBlocking {
            var calls = 0
            val source = FailingStream()

            val error = runCatching {
                store.store("a1.jpg", source) {
                    calls++
                    true
                }
            }.exceptionOrNull()

            assertTrue(error is IOException)
            assertEquals(0, calls)
            assertEquals(emptyList<String>(), filesOnDisk())
            assertTrue(source.closed)
        }
    }

    @Test
    fun anInvalidFileNameWritesNothingAndNeverRecords() {
        runBlocking {
            var calls = 0
            val invalid = listOf(
                "", "foto", ".jpg", "..", "dir/a.jpg", "dir\\a.jpg", "../a.jpg", " a.jpg", "a.jpg ", "a .jpg",
            )
            for (name in invalid) {
                val source = TrackedStream(bytes)

                val stored = store.store(name, source) {
                    calls++
                    true
                }

                assertFalse("name=$name", stored)
                assertTrue("name=$name", source.closed)
            }
            assertEquals(0, calls)
            assertEquals(emptyList<String>(), filesOnDisk())
            assertFalse(File(temporary.root, "a.jpg").exists())
        }
    }

    @Test
    fun anExistingFileIsNeverOverwritten() {
        runBlocking {
            assertTrue(store.store("a1.jpg", TrackedStream(bytes)) { true })
            var calls = 0
            val source = TrackedStream("altro".toByteArray())

            val stored = store.store("a1.jpg", source) {
                calls++
                true
            }

            assertFalse(stored)
            assertEquals(0, calls)
            assertTrue(source.closed)
            assertTrue(bytes.contentEquals(File(directory, "a1.jpg").readBytes()))
            assertEquals(listOf("a1.jpg"), filesOnDisk())
        }
    }

    @Test
    fun deleteRemovesOnlyAValidExistingFileInsideTheFolder() {
        runBlocking {
            assertTrue(store.store("a1.jpg", TrackedStream(bytes)) { true })
            val outside = File(temporary.root, "outside.jpg").apply { writeText("x") }

            assertFalse(store.delete("../outside.jpg"))
            assertFalse(store.delete("missing.jpg"))
            assertTrue(outside.exists())
            assertTrue(store.delete("a1.jpg"))
            assertFalse(store.delete("a1.jpg"))
            assertEquals(emptyList<String>(), filesOnDisk())
        }
    }

    @Test
    fun deleteIfPresentTellsDeletedAbsentAndFailedApart() {
        runBlocking {
            assertTrue(store.store("a1.jpg", TrackedStream(bytes)) { true })
            // A folder with something inside cannot be deleted, on any operating system.
            File(directory, "locked.jpg").mkdirs()
            File(directory, "locked.jpg/child").writeText("x")
            val outside = File(temporary.root, "outside.jpg").apply { writeText("x") }

            assertEquals(FileDeletion.Deleted, store.deleteIfPresent("a1.jpg"))
            assertEquals(FileDeletion.Absent, store.deleteIfPresent("a1.jpg"))
            assertEquals(FileDeletion.Failed, store.deleteIfPresent("locked.jpg"))
            assertEquals(FileDeletion.Failed, store.deleteIfPresent("../outside.jpg"))
            assertTrue(outside.exists())
            assertEquals(listOf("locked.jpg"), filesOnDisk())
        }
    }

    @Test
    fun deleteOrphansRemovesOnlyUnknownFilesOlderThanADay() {
        runBlocking {
            directory.mkdirs()
            fun file(name: String, age: Duration) {
                val file = File(directory, name).apply { writeText("x") }
                assertTrue(file.setLastModified(now.minus(age).toEpochMilli()))
            }
            file("known.jpg", Duration.ofHours(48))
            file("recent.jpg", Duration.ofHours(23))
            file("limit.jpg", Duration.ofHours(24))
            file("old.jpg", Duration.ofHours(25))
            file("upload-recent.tmp", Duration.ofHours(1))
            file("upload-old.tmp", Duration.ofHours(25))
            val folder = File(directory, "folder").apply { mkdirs() }
            folder.setLastModified(now.minus(Duration.ofHours(48)).toEpochMilli())
            File(folder, "dentro.jpg").apply {
                writeText("x")
                setLastModified(now.minus(Duration.ofHours(48)).toEpochMilli())
            }

            val deleted = store.deleteOrphans(setOf("known.jpg"), now)

            assertEquals(2, deleted)
            assertEquals(
                listOf("folder", "known.jpg", "limit.jpg", "recent.jpg", "upload-recent.tmp"),
                filesOnDisk(),
            )
            assertTrue("files inside subfolders are never orphans", File(folder, "dentro.jpg").exists())
        }
    }

    // ---- together with the repository ---------------------------------------------------------

    private fun withRepository(block: suspend (TestDatabase, SqlDelightAttachmentRepository) -> Unit) {
        val db = TestDatabase.create()
        try {
            db.execAll(Fx.motorcycle(), Fx.folder(), Fx.work())
            runBlocking { block(db, SqlDelightAttachmentRepository(db.db, EmptyCoroutineContext)) }
        } finally {
            db.close()
        }
    }

    private fun attachment(fileName: String, workId: String = "w1") = Attachment(
        id = "id-$fileName",
        motorcycleId = "m1",
        owner = AttachmentOwner.OfWork(workId),
        kind = AttachmentKind.Photo,
        fileName = fileName,
        mimeType = "image/jpeg",
        sizeBytes = bytes.size.toLong(),
        width = null,
        height = null,
        durationS = null,
        position = 0,
        createdAt = now,
    )

    @Test
    fun anAcceptedInsertKeepsTheFileAndTheRow() {
        withRepository { _, repo ->
            val stored = store.store("a1.jpg", TrackedStream(bytes)) { repo.insert(attachment("a1.jpg"), now) }

            assertTrue(stored)
            assertEquals(listOf("a1.jpg"), filesOnDisk())
            assertEquals("a1.jpg", repo.find("id-a1.jpg")?.fileName)
        }
    }

    @Test
    fun aRefusedInsertLeavesNoFileAndNoRow() {
        withRepository { db, repo ->
            val stored = store.store("a1.jpg", TrackedStream(bytes)) { repo.insert(attachment("a1.jpg", "w9"), now) }

            assertFalse(stored)
            assertEquals(emptyList<String>(), filesOnDisk())
            assertEquals(0L, db.scalar("SELECT count(*) FROM attachment"))
        }
    }

    @Test
    fun aFailingInsertLeavesNoFileAndNoNewRow() {
        withRepository { db, repo ->
            db.exec(Fx.attachment(id = "'old'", fileName = "'a1.jpg'"))

            val error = runCatching {
                store.store("a1.jpg", TrackedStream(bytes)) { repo.insert(attachment("a1.jpg"), now) }
            }.exceptionOrNull()

            assertTrue("expected the unique file_name to fail", error != null)
            assertEquals(emptyList<String>(), filesOnDisk())
            assertEquals(1L, db.scalar("SELECT count(*) FROM attachment"))
        }
    }
}
