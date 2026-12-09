package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeAttachmentRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeDisassemblyRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeWorkRepository
import it.marcocalbucci.pitlane.domain.fakes.FixedTimeProvider
import it.marcocalbucci.pitlane.domain.fakes.SequentialIdGenerator
import it.marcocalbucci.pitlane.domain.fakes.TEST_NOW
import it.marcocalbucci.pitlane.domain.fakes.testAttachment
import it.marcocalbucci.pitlane.domain.fakes.testSection
import it.marcocalbucci.pitlane.domain.fakes.testStep
import it.marcocalbucci.pitlane.domain.fakes.testWork
import it.marcocalbucci.pitlane.domain.model.Attachment
import it.marcocalbucci.pitlane.domain.model.AttachmentInput
import it.marcocalbucci.pitlane.domain.model.AttachmentKind
import it.marcocalbucci.pitlane.domain.model.AttachmentOwner
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import it.marcocalbucci.pitlane.domain.rules.AttachmentError
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Attachment use cases with in-memory repositories. */
class AttachmentUseCasesTest {
    private val time = FixedTimeProvider()
    private val ids = SequentialIdGenerator()

    // w1 (moto-2, done): section s1 > step p1.
    // Orphans: p-orphan points to a missing section; s-orphan points to a missing work and holds p2.
    private val works = FakeWorkRepository(
        listOf(
            WorkWithAttributes(testWork("w1", "f1", status = WorkStatus.Done, motorcycleId = "moto-2"), emptyList()),
        ),
    )
    private val disassembly = FakeDisassemblyRepository(
        listOf(testSection("s1", "w1", 0), testSection("s-orphan", "missing-work", 0)),
        listOf(testStep("p1", "s1", 0), testStep("p-orphan", "missing-section", 0), testStep("p2", "s-orphan", 0)),
    )

    private val onWork = AttachmentOwner.OfWork("w1")
    private val onStep = AttachmentOwner.OfStep("p1")

    private fun photo(fileName: String = "a1.jpg", mimeType: String = "image/jpeg") =
        AttachmentInput(AttachmentKind.Photo, fileName, mimeType, 1_000L, 2560, 1920)

    private fun add(repo: FakeAttachmentRepository) = AddAttachment(works, disassembly, repo, ids, time)

    private fun positions(repo: FakeAttachmentRepository, owner: AttachmentOwner): List<Pair<String, Int>> =
        repo.all.filter { it.owner == owner }.sortedBy { it.position }.map { it.id to it.position }

    @Test
    fun anAttachmentOfAWorkTakesTheMotorcycleOfTheWork() = runBlocking {
        val repo = FakeAttachmentRepository()

        val result = add(repo)(onWork, photo())

        val expected = Attachment(
            id = "id-1",
            motorcycleId = "moto-2",
            owner = onWork,
            kind = AttachmentKind.Photo,
            fileName = "a1.jpg",
            mimeType = "image/jpeg",
            sizeBytes = 1_000L,
            width = 2560,
            height = 1920,
            durationS = null,
            position = 0,
            createdAt = TEST_NOW,
        )
        assertEquals(AttachmentResult.Saved(expected), result)
        assertEquals(listOf("insert:id-1"), repo.writes)
    }

    @Test
    fun anAttachmentOfAStepTakesTheMotorcycleThroughSectionAndWork() = runBlocking {
        val repo = FakeAttachmentRepository()

        val video = AttachmentInput(AttachmentKind.Video, "v1.mp4", "video/mp4", 5_000_000L, durationS = 30L)
        val saved = (add(repo)(onStep, video) as AttachmentResult.Saved).attachment

        assertEquals("moto-2", saved.motorcycleId)
        assertEquals(onStep, saved.owner)
        assertEquals(30L, saved.durationS)
    }

    @Test
    fun aMissingOwnerIsReportedWithoutWriting() = runBlocking {
        val repo = FakeAttachmentRepository()

        assertEquals(AttachmentResult.OwnerNotFound, add(repo)(AttachmentOwner.OfWork("missing"), photo()))
        assertEquals(AttachmentResult.OwnerNotFound, add(repo)(AttachmentOwner.OfStep("missing"), photo()))
        assertEquals(AttachmentResult.OwnerNotFound, add(repo)(AttachmentOwner.OfStep("p-orphan"), photo()))
        assertEquals(AttachmentResult.OwnerNotFound, add(repo)(AttachmentOwner.OfStep("p2"), photo()))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun positionsAreCountedPerOwner() = runBlocking {
        val repo = FakeAttachmentRepository()

        add(repo)(onWork, photo("w-a.jpg"))
        add(repo)(onWork, photo("w-b.jpg"))
        add(repo)(onStep, photo("s-a.jpg"))

        assertEquals(listOf("id-1" to 0, "id-2" to 1), positions(repo, onWork))
        assertEquals(listOf("id-3" to 0), positions(repo, onStep))
    }

    @Test
    fun attachmentsWorkOnADoneWorkWithoutTouchingItsStatus() = runBlocking {
        val repo = FakeAttachmentRepository()

        val saved = (add(repo)(onWork, photo()) as AttachmentResult.Saved).attachment
        assertEquals(AttachmentResult.Deleted, DeleteAttachment(repo, time)(saved.id))

        assertEquals(WorkStatus.Done, works.find("w1")?.work?.status)
        assertTrue(works.writes.isEmpty())
    }

    @Test
    fun invalidMetadataIsRefusedWithoutWriting() = runBlocking {
        val repo = FakeAttachmentRepository()

        assertEquals(
            AttachmentResult.Invalid(listOf(AttachmentError.FileNameInvalid)),
            add(repo)(onWork, photo(fileName = "..")),
        )
        assertEquals(
            AttachmentResult.Invalid(listOf(AttachmentError.MimeMismatch)),
            add(repo)(onWork, photo(mimeType = "video/mp4")),
        )
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun theMimeTypeIsStoredNormalized() = runBlocking {
        val repo = FakeAttachmentRepository()

        val saved = (add(repo)(onWork, photo(mimeType = " IMAGE/JPEG ")) as AttachmentResult.Saved).attachment

        assertEquals("image/jpeg", saved.mimeType)
    }

    @Test
    fun deleteCompactsThePositionsOfTheOwnerOnly() = runBlocking {
        val repo = FakeAttachmentRepository(
            listOf(
                testAttachment("a", onWork, 0),
                testAttachment("b", onWork, 1),
                testAttachment("c", onWork, 2),
                testAttachment("s", onStep, 0),
            ),
        )

        assertEquals(AttachmentResult.Deleted, DeleteAttachment(repo, time)("b"))

        assertEquals(listOf("a" to 0, "c" to 1), positions(repo, onWork))
        assertEquals(listOf("s" to 0), positions(repo, onStep))
        assertEquals(AttachmentResult.AttachmentNotFound, DeleteAttachment(repo, time)("b"))
        assertEquals(listOf("delete:b"), repo.writes)
    }

    @Test
    fun everyWriteRefusedByTheRepositoryIsRejected() = runBlocking {
        val repo = FakeAttachmentRepository(listOf(testAttachment("a", onWork, 0)))
        repo.rejectWrites = true

        assertEquals(AttachmentResult.Rejected, add(repo)(onWork, photo()))
        assertEquals(AttachmentResult.Rejected, DeleteAttachment(repo, time)("a"))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun addIsRejectedWhenTheOwnerDisappearsMeanwhile() = runBlocking {
        val repo = FakeAttachmentRepository(isOwnerLive = { false })

        assertEquals(AttachmentResult.Rejected, add(repo)(onStep, photo()))
        assertTrue(repo.all.isEmpty())
    }

    @Test
    fun theAttachmentsOfAnOwnerAreObservedByPosition() = runBlocking {
        val repo = FakeAttachmentRepository(
            listOf(
                testAttachment("b", onWork, 1),
                testAttachment("a", onWork, 0),
                testAttachment("s", onStep, 0),
            ),
        )

        val attachments = ObserveAttachments(repo)(onWork).first()

        assertEquals(listOf("a", "b"), attachments.map { it.id })
    }
}
