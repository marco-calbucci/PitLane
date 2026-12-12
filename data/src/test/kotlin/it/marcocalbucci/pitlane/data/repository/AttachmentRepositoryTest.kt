package it.marcocalbucci.pitlane.data.repository

import it.marcocalbucci.pitlane.data.db.Fx
import it.marcocalbucci.pitlane.data.db.TestDatabase
import it.marcocalbucci.pitlane.domain.model.Attachment
import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import it.marcocalbucci.pitlane.domain.model.AttachmentOwner
import java.time.Instant
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * [SqlDelightAttachmentRepository] on the real schema (JDBC, foreign keys ON). m1 and m2 are live;
 * m1 has the live works w1 and w2, the deleted work wgone, the step st1 of w1 (section s1), a second
 * step st2 of w1, a deleted step stdel and the step stg of the deleted work. Raw fixtures have
 * created_at and updated_at [Fx.TS]; their file name is `<id>.jpg`.
 */
class AttachmentRepositoryTest {
    private val now = Instant.parse("2026-12-10T08:00:00.000Z")
    private val nowText = "2026-12-10T08:00:00.000Z"
    private val tsText = "2026-11-30T10:00:00.000Z"

    private val work1 = AttachmentOwner.OfWork("w1")
    private val work2 = AttachmentOwner.OfWork("w2")
    private val step1 = AttachmentOwner.OfStep("st1")
    private val step2 = AttachmentOwner.OfStep("st2")

    private lateinit var db: TestDatabase
    private lateinit var repo: SqlDelightAttachmentRepository

    @Before
    fun setUp() {
        db = TestDatabase.create()
        repo = SqlDelightAttachmentRepository(db.db, EmptyCoroutineContext)
        db.execAll(
            Fx.motorcycle(),
            Fx.motorcycle(id = "'m2'"),
            Fx.folder(),
            Fx.work(),
            Fx.work(id = "'w2'", title = "'Forcella'"),
            Fx.work(id = "'wgone'", title = "'Freni'"),
            "UPDATE work SET deleted_at = ${Fx.TS} WHERE id = 'wgone'",
            Fx.section(),
            Fx.section(id = "'sg'", workId = "'wgone'", title = "'Orfana'"),
            Fx.step(),
            Fx.step(id = "'st2'", title = "'Smontare ruota'", position = "1"),
            Fx.step(id = "'stdel'", title = "'Cancellato'", position = "2"),
            Fx.step(id = "'stg'", sectionId = "'sg'", title = "'Orfano'"),
            "UPDATE disassembly_step SET deleted_at = ${Fx.TS} WHERE id = 'stdel'",
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Suppress("LongParameterList")
    private fun attachment(
        id: String,
        owner: AttachmentOwner = work1,
        motorcycleId: String = "m1",
        fileName: String = "$id.jpg",
        kind: AttachmentKind = AttachmentKind.Photo,
        durationS: Long? = null,
        position: Int = 0,
    ) = Attachment(
        id = id,
        motorcycleId = motorcycleId,
        owner = owner,
        kind = kind,
        fileName = fileName,
        mimeType = if (kind == AttachmentKind.Photo) "image/jpeg" else "video/mp4",
        sizeBytes = 1_000L,
        width = 100,
        height = 80,
        durationS = durationS,
        position = position,
        createdAt = now,
    )

    private fun seedWork(vararg ids: String) {
        ids.forEachIndexed { index, id ->
            db.exec(Fx.attachment(id = "'$id'", fileName = "'$id.jpg'", position = "$index"))
        }
    }

    private fun seedStep(stepId: String, vararg ids: String) {
        ids.forEachIndexed { index, id ->
            db.exec(
                Fx.attachment(
                    id = "'$id'",
                    workId = "NULL",
                    stepId = "'$stepId'",
                    fileName = "'$id.jpg'",
                    position = "$index",
                ),
            )
        }
    }

    private suspend fun order(owner: AttachmentOwner) = repo.listByOwner(owner).map { it.id to it.position }

    private fun updatedAt(id: String) = db.scalarText("SELECT updated_at FROM attachment WHERE id = '$id'")

    private fun deletedAt(id: String) = db.scalarText("SELECT deleted_at FROM attachment WHERE id = '$id'")

    private fun rows() = db.scalar("SELECT count(*) FROM attachment")

    @Test
    fun insertGoesAtTheEndOfTheOwnerWhateverPositionIsGiven() {
        runBlocking {
            assertTrue(repo.insert(attachment("a1", position = 8), now))
            assertTrue(repo.insert(attachment("a2", position = 0), now))
            assertTrue(repo.insert(attachment("a3", owner = work2, position = 5), now))
            assertTrue(repo.insert(attachment("a4", owner = step1, position = 3), now))

            assertEquals(listOf("a1" to 0, "a2" to 1), order(work1))
            assertEquals(listOf("a3" to 0), order(work2))
            assertEquals(listOf("a4" to 0), order(step1))
            assertEquals(nowText, updatedAt("a1"))
            assertNull(deletedAt("a1"))
        }
    }

    @Test
    fun anAttachmentOfAWorkAndOneOfAStepKeepTheirOwnerAndAllTheirFields() {
        runBlocking {
            val video = attachment("v1", owner = step1, kind = AttachmentKind.Video, durationS = 42L)
            val photo = attachment("p1").copy(width = null, height = null, sizeBytes = 0L)
            assertTrue(repo.insert(video, now))
            assertTrue(repo.insert(photo, now))

            assertEquals(video, repo.find("v1"))
            assertEquals(photo, repo.find("p1"))
            assertEquals(listOf("p1"), repo.listByOwner(work1).map { it.id })
            assertEquals(listOf("v1"), repo.listByOwner(step1).map { it.id })
        }
    }

    @Test
    fun insertIsRefusedWhenTheOwnerIsNotLiveAndWritesNothing() {
        runBlocking {
            assertFalse(repo.insert(attachment("a1", owner = AttachmentOwner.OfWork("w9")), now))
            assertFalse(repo.insert(attachment("a2", owner = AttachmentOwner.OfWork("wgone")), now))
            assertFalse(repo.insert(attachment("a3", owner = AttachmentOwner.OfStep("missing")), now))
            assertFalse(repo.insert(attachment("a4", owner = AttachmentOwner.OfStep("stdel")), now))
            assertFalse(repo.insert(attachment("a5", owner = AttachmentOwner.OfStep("stg")), now))
            assertEquals(0L, rows())
        }
    }

    @Test
    fun insertIsRefusedWhenTheMotorcycleIsNotTheOneOfTheOwner() {
        runBlocking {
            assertFalse(repo.insert(attachment("a1", motorcycleId = "m2"), now))
            assertFalse(repo.insert(attachment("a2", owner = step1, motorcycleId = "m2"), now))
            assertFalse(repo.insert(attachment("a3", motorcycleId = "m9"), now))
            assertEquals(0L, rows())
        }
    }

    @Test
    fun aFileNameAlreadyUsedFailsAndWritesNothingEvenIfTheOtherAttachmentIsDeleted() {
        runBlocking {
            assertTrue(repo.insert(attachment("a1", fileName = "same.jpg"), now))
            assertTrue(runCatching { repo.insert(attachment("a2", fileName = "same.jpg"), now) }.isFailure)

            assertTrue(repo.softDelete("a1", now))
            assertTrue(runCatching { repo.insert(attachment("a3", fileName = "same.jpg"), now) }.isFailure)

            assertEquals(1L, rows())
            assertEquals(emptyList<Pair<String, Int>>(), order(work1))
        }
    }

    @Test
    fun findAndListReturnOnlyLiveAttachments() {
        runBlocking {
            seedWork("a1", "a2")
            assertTrue(repo.softDelete("a1", now))

            assertNull(repo.find("a1"))
            assertNull(repo.find("missing"))
            assertEquals("a2", repo.find("a2")?.id)
            assertEquals(listOf("a2"), repo.listByOwner(work1).map { it.id })
        }
    }

    @Test
    fun softDeleteCompactsTheOwnerAndTouchesOnlyTheMovedRows() {
        runBlocking {
            seedWork("a1", "a2", "a3", "a4")
            seedStep("st1", "b1", "b2")

            assertTrue(repo.softDelete("a2", now))

            assertEquals(listOf("a1" to 0, "a3" to 1, "a4" to 2), order(work1))
            assertEquals(nowText, deletedAt("a2"))
            assertEquals(nowText, updatedAt("a2"))
            assertEquals(tsText, updatedAt("a1"))
            assertEquals(nowText, updatedAt("a3"))
            assertEquals(nowText, updatedAt("a4"))
            assertEquals(listOf("b1" to 0, "b2" to 1), order(step1))
            assertEquals(tsText, updatedAt("b1"))
        }
    }

    @Test
    fun softDeleteOfAStepAttachmentCompactsOnlyThatStep() {
        runBlocking {
            seedStep("st1", "b1", "b2", "b3")
            seedStep("st2", "c1", "c2")

            assertTrue(repo.softDelete("b1", now))

            assertEquals(listOf("b2" to 0, "b3" to 1), order(step1))
            assertEquals(listOf("c1" to 0, "c2" to 1), order(step2))
            assertEquals(tsText, updatedAt("c1"))
            assertEquals(nowText, updatedAt("b2"))
        }
    }

    @Test
    fun deletingTheLastAttachmentMovesNothingAndARepeatedDeletionIsRefused() {
        runBlocking {
            seedWork("a1", "a2")

            assertTrue(repo.softDelete("a2", now))
            assertFalse(repo.softDelete("a2", now))
            assertFalse(repo.softDelete("missing", now))

            assertEquals(listOf("a1" to 0), order(work1))
            assertEquals(tsText, updatedAt("a1"))
        }
    }

    @Test
    fun theAttachmentCanBeInsertedAgainAtTheEndAfterADeletion() {
        runBlocking {
            seedWork("a1", "a2")
            assertTrue(repo.softDelete("a1", now))

            assertTrue(repo.insert(attachment("a9"), now))

            assertEquals(listOf("a2" to 0, "a9" to 1), order(work1))
        }
    }

    @Test
    fun observeByOwnerEmitsAgainAfterAWrite() {
        runBlocking {
            val started = CompletableDeferred<Unit>()
            val collected = async {
                repo.observeByOwner(step1).onEach { started.complete(Unit) }.take(2).toList()
            }
            withTimeout(5_000) { started.await() }

            repo.insert(attachment("a1", owner = step1), now)

            val lists = withTimeout(5_000) { collected.await() }
            assertEquals(listOf(0, 1), lists.map { it.size })
        }
    }
}
