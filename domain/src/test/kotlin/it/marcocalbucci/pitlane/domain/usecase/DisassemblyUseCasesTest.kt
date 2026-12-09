package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeAttachmentRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeDisassemblyRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeWorkRepository
import it.marcocalbucci.pitlane.domain.fakes.FixedTimeProvider
import it.marcocalbucci.pitlane.domain.fakes.SequentialIdGenerator
import it.marcocalbucci.pitlane.domain.fakes.testAttachment
import it.marcocalbucci.pitlane.domain.fakes.testSection
import it.marcocalbucci.pitlane.domain.fakes.testStep
import it.marcocalbucci.pitlane.domain.fakes.testWork
import it.marcocalbucci.pitlane.domain.model.AttachmentOwner
import it.marcocalbucci.pitlane.domain.model.DisassemblySection
import it.marcocalbucci.pitlane.domain.model.DisassemblyStep
import it.marcocalbucci.pitlane.domain.model.StepInput
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import it.marcocalbucci.pitlane.domain.rules.DisassemblyError
import it.marcocalbucci.pitlane.domain.rules.MoveDirection
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Disassembly use cases (sections and steps) with in-memory repositories. */
class DisassemblyUseCasesTest {
    private val time = FixedTimeProvider()
    private val ids = SequentialIdGenerator()
    private val works = FakeWorkRepository(
        listOf(
            WorkWithAttributes(testWork("w-done", "f1", status = WorkStatus.Done), emptyList()),
            WorkWithAttributes(testWork("w-todo", "f1", status = WorkStatus.Todo), emptyList()),
        ),
    )

    private fun repo(
        sections: List<DisassemblySection> = emptyList(),
        steps: List<DisassemblyStep> = emptyList(),
        attachments: FakeAttachmentRepository? = null,
    ) = FakeDisassemblyRepository(sections, steps, attachments)

    private fun sectionPositions(repo: FakeDisassemblyRepository, workId: String): List<Pair<String, Int>> =
        repo.allSections.filter { it.workId == workId }.sortedBy { it.position }.map { it.id to it.position }

    private fun stepPositions(repo: FakeDisassemblyRepository, sectionId: String): List<Pair<String, Int>> =
        repo.allSteps.filter { it.sectionId == sectionId }.sortedBy { it.position }.map { it.id to it.position }

    // --- Sections ---

    @Test
    fun addSectionTrimsTheTitleAndAppendsAtTheEnd() = runBlocking {
        val repo = repo()

        val first = AddSection(works, repo, ids, time)("w-todo", "  Carena ")
        val second = AddSection(works, repo, ids, time)("w-todo", "Motore")

        assertEquals(DisassemblyResult.SectionSaved(DisassemblySection("id-1", "w-todo", "Carena", 0)), first)
        assertEquals(DisassemblyResult.SectionSaved(DisassemblySection("id-2", "w-todo", "Motore", 1)), second)
        assertEquals(listOf("insertSection:id-1", "insertSection:id-2"), repo.writes)
    }

    @Test
    fun addSectionRefusesInvalidTitlesAndMissingWorks() = runBlocking {
        val repo = repo()
        val addSection = AddSection(works, repo, ids, time)

        assertEquals(DisassemblyResult.Invalid(listOf(DisassemblyError.TitleEmpty)), addSection("w-todo", " "))
        assertEquals(
            DisassemblyResult.Invalid(listOf(DisassemblyError.TitleTooLong)),
            addSection("w-todo", "x".repeat(81)),
        )
        assertEquals(DisassemblyResult.WorkNotFound, addSection("missing", "Carena"))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun renameSectionTrimsAndTheSameTitleWritesNothing() = runBlocking {
        val repo = repo(sections = listOf(testSection("s1", "w-todo", 0, title = "Carena")))
        val rename = RenameSection(repo, time)

        assertEquals(DisassemblyResult.SectionSaved(repo.findSection("s1")!!), rename("s1", " Carena "))
        assertTrue(repo.writes.isEmpty())

        assertEquals(
            DisassemblyResult.SectionSaved(testSection("s1", "w-todo", 0, title = "Carena e codone")),
            rename("s1", " Carena e codone "),
        )
        assertEquals("Carena e codone", repo.findSection("s1")?.title)
        assertEquals(DisassemblyResult.Invalid(listOf(DisassemblyError.TitleEmpty)), rename("s1", ""))
        assertEquals(DisassemblyResult.SectionNotFound, rename("missing", "Carena"))
        assertEquals(listOf("renameSection:s1"), repo.writes)
    }

    @Test
    fun sectionsMoveWithinTheirWorkAndNotPastTheEdges() = runBlocking {
        val repo = repo(
            sections = listOf(
                testSection("s1", "w-todo", 0),
                testSection("s2", "w-todo", 1),
                testSection("x1", "w-done", 0),
            ),
        )
        val moveSection = MoveSection(repo, time)

        assertEquals(DisassemblyResult.Changed, moveSection("s1", MoveDirection.Up))
        assertTrue(repo.writes.isEmpty())

        assertEquals(DisassemblyResult.Changed, moveSection("s2", MoveDirection.Up))
        assertEquals(listOf("s2" to 0, "s1" to 1), sectionPositions(repo, "w-todo"))
        assertEquals(listOf("x1" to 0), sectionPositions(repo, "w-done"))
        assertEquals(listOf("reorderSections:w-todo"), repo.writes)
        assertEquals(DisassemblyResult.SectionNotFound, moveSection("missing", MoveDirection.Down))
    }

    // --- Steps ---

    @Test
    fun addStepNormalizesAndAppendsWithinItsSection() = runBlocking {
        val repo = repo(sections = listOf(testSection("s1", "w-todo", 0), testSection("s2", "w-todo", 1)))
        val addStep = AddStep(repo, ids, time)

        val first = addStep("s1", StepInput("  Togli le viti ", "   "))
        val second = addStep("s1", StepInput("Sfila la carena", " 4 viti da 8 "))
        val other = addStep("s2", StepInput("Scollega la batteria"))

        assertEquals(DisassemblyResult.StepSaved(DisassemblyStep("id-1", "s1", "Togli le viti", null, 0)), first)
        assertEquals(
            DisassemblyResult.StepSaved(DisassemblyStep("id-2", "s1", "Sfila la carena", "4 viti da 8", 1)),
            second,
        )
        assertEquals(DisassemblyResult.StepSaved(DisassemblyStep("id-3", "s2", "Scollega la batteria", null, 0)), other)
    }

    @Test
    fun addStepRefusesInvalidTitlesAndMissingSections() = runBlocking {
        val repo = repo(sections = listOf(testSection("s1", "w-todo", 0)))
        val addStep = AddStep(repo, ids, time)

        assertEquals(DisassemblyResult.Invalid(listOf(DisassemblyError.TitleEmpty)), addStep("s1", StepInput(" ")))
        assertEquals(
            DisassemblyResult.Invalid(listOf(DisassemblyError.TitleTooLong)),
            addStep("s1", StepInput("x".repeat(81))),
        )
        assertEquals(DisassemblyResult.SectionNotFound, addStep("missing", StepInput("Passo")))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun updateStepWritesOnlyRealChanges() = runBlocking {
        val step = testStep("p1", "s1", 0, title = "Togli le viti", notes = "4 viti")
        val repo = repo(sections = listOf(testSection("s1", "w-todo", 0)), steps = listOf(step))
        val updateStep = UpdateStep(repo, time)

        assertEquals(DisassemblyResult.StepSaved(step), updateStep("p1", StepInput(" Togli le viti ", " 4 viti ")))
        assertTrue(repo.writes.isEmpty())

        assertEquals(
            DisassemblyResult.StepSaved(step.copy(notes = null)),
            updateStep("p1", StepInput("Togli le viti", "  ")),
        )
        assertEquals(null, repo.findStep("p1")?.notes)
        assertEquals(DisassemblyResult.Invalid(listOf(DisassemblyError.TitleEmpty)), updateStep("p1", StepInput("")))
        assertEquals(DisassemblyResult.StepNotFound, updateStep("missing", StepInput("Passo")))
        assertEquals(listOf("updateStep:p1"), repo.writes)
    }

    @Test
    fun stepsMoveOnlyWithinTheirSection() = runBlocking {
        val repo = repo(
            sections = listOf(testSection("s1", "w-todo", 0), testSection("s2", "w-todo", 1)),
            steps = listOf(
                testStep("p1", "s1", 0),
                testStep("p2", "s1", 1),
                testStep("q1", "s2", 0),
                testStep("q2", "s2", 1),
            ),
        )
        val moveStep = MoveStep(repo, time)

        assertEquals(DisassemblyResult.Changed, moveStep("p2", MoveDirection.Up))
        assertEquals(listOf("p2" to 0, "p1" to 1), stepPositions(repo, "s1"))
        assertEquals(listOf("q1" to 0, "q2" to 1), stepPositions(repo, "s2"))

        assertEquals(DisassemblyResult.Changed, moveStep("q2", MoveDirection.Down))
        assertEquals(listOf("reorderSteps:s1"), repo.writes)
        assertEquals(DisassemblyResult.StepNotFound, moveStep("missing", MoveDirection.Up))
    }

    // --- Deletion cascade ---

    @Test
    fun deletingASectionRemovesItsStepsAndTheirAttachmentsAndCompactsTheSections() = runBlocking {
        val attachments = FakeAttachmentRepository(
            listOf(
                testAttachment("att-p1", AttachmentOwner.OfStep("p1"), 0),
                testAttachment("att-p2", AttachmentOwner.OfStep("p2"), 0),
                testAttachment("att-p3", AttachmentOwner.OfStep("p3"), 0),
                testAttachment("att-work", AttachmentOwner.OfWork("w-todo"), 0),
            ),
        )
        val repo = repo(
            sections = listOf(
                testSection("s1", "w-todo", 0),
                testSection("s2", "w-todo", 1),
                testSection("s3", "w-todo", 2),
            ),
            steps = listOf(testStep("p1", "s2", 0), testStep("p2", "s2", 1), testStep("p3", "s1", 0)),
            attachments = attachments,
        )

        assertEquals(DisassemblyResult.Changed, DeleteSection(repo, time)("s2"))

        assertEquals(listOf("s1" to 0, "s3" to 1), sectionPositions(repo, "w-todo"))
        assertEquals(listOf("p3"), repo.allSteps.map { it.id })
        assertEquals(setOf("att-p3", "att-work"), attachments.all.map { it.id }.toSet())
        assertEquals(listOf("deleteSection:s2"), repo.writes)
        assertEquals(DisassemblyResult.SectionNotFound, DeleteSection(repo, time)("s2"))
    }

    @Test
    fun deletingAStepRemovesOnlyItsAttachmentsAndCompactsTheSteps() = runBlocking {
        val attachments = FakeAttachmentRepository(
            listOf(
                testAttachment("att-p1", AttachmentOwner.OfStep("p1"), 0),
                testAttachment("att-p2", AttachmentOwner.OfStep("p2"), 0),
                testAttachment("att-work", AttachmentOwner.OfWork("w-todo"), 0),
            ),
        )
        val repo = repo(
            sections = listOf(testSection("s1", "w-todo", 0)),
            steps = listOf(testStep("p1", "s1", 0), testStep("p2", "s1", 1), testStep("p3", "s1", 2)),
            attachments = attachments,
        )

        assertEquals(DisassemblyResult.Changed, DeleteStep(repo, time)("p1"))

        assertEquals(listOf("p2" to 0, "p3" to 1), stepPositions(repo, "s1"))
        assertEquals(setOf("att-p2", "att-work"), attachments.all.map { it.id }.toSet())
        assertEquals(DisassemblyResult.StepNotFound, DeleteStep(repo, time)("p1"))
    }

    // --- Done work, rejected writes, observe ---

    @Test
    fun onADoneWorkEveryOperationWorksAndTheStatusStaysDone() = runBlocking {
        val repo = repo()

        val section = (AddSection(works, repo, ids, time)("w-done", "Carena") as DisassemblyResult.SectionSaved).section
        val other = (AddSection(works, repo, ids, time)("w-done", "Motore") as DisassemblyResult.SectionSaved).section
        val step = (AddStep(repo, ids, time)(section.id, StepInput("Togli le viti")) as DisassemblyResult.StepSaved).step
        val next = (AddStep(repo, ids, time)(section.id, StepInput("Sfila")) as DisassemblyResult.StepSaved).step

        assertTrue(RenameSection(repo, time)(section.id, "Carena laterale") is DisassemblyResult.SectionSaved)
        assertTrue(UpdateStep(repo, time)(step.id, StepInput("Togli le 4 viti")) is DisassemblyResult.StepSaved)
        assertEquals(DisassemblyResult.Changed, MoveStep(repo, time)(next.id, MoveDirection.Up))
        assertEquals(DisassemblyResult.Changed, MoveSection(repo, time)(other.id, MoveDirection.Up))
        assertEquals(DisassemblyResult.Changed, DeleteStep(repo, time)(step.id))
        assertEquals(DisassemblyResult.Changed, DeleteSection(repo, time)(other.id))

        assertEquals(listOf(section.id to 0), sectionPositions(repo, "w-done"))
        assertEquals(listOf(next.id to 0), stepPositions(repo, section.id))
        assertEquals(WorkStatus.Done, works.find("w-done")?.work?.status)
        assertTrue(works.writes.isEmpty())
    }

    @Test
    fun everyWriteRefusedByTheRepositoryIsRejected() = runBlocking {
        val repo = repo(
            sections = listOf(testSection("s1", "w-todo", 0), testSection("s2", "w-todo", 1)),
            steps = listOf(testStep("p1", "s1", 0), testStep("p2", "s1", 1)),
        )
        repo.rejectWrites = true

        assertEquals(DisassemblyResult.Rejected, AddSection(works, repo, ids, time)("w-todo", "Nuova"))
        assertEquals(DisassemblyResult.Rejected, RenameSection(repo, time)("s1", "Altro"))
        assertEquals(DisassemblyResult.Rejected, MoveSection(repo, time)("s2", MoveDirection.Up))
        assertEquals(DisassemblyResult.Rejected, DeleteSection(repo, time)("s2"))
        assertEquals(DisassemblyResult.Rejected, AddStep(repo, ids, time)("s1", StepInput("Nuovo")))
        assertEquals(DisassemblyResult.Rejected, UpdateStep(repo, time)("p1", StepInput("Altro")))
        assertEquals(DisassemblyResult.Rejected, MoveStep(repo, time)("p2", MoveDirection.Up))
        assertEquals(DisassemblyResult.Rejected, DeleteStep(repo, time)("p1"))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun theDisassemblyIsObservedWithSectionsAndStepsByPosition() = runBlocking {
        val repo = repo(
            sections = listOf(testSection("s2", "w-todo", 1), testSection("s1", "w-todo", 0)),
            steps = listOf(testStep("p2", "s1", 1), testStep("p1", "s1", 0), testStep("q1", "s2", 0)),
        )

        val disassembly = ObserveDisassembly(repo)("w-todo").first()

        assertEquals(listOf("s1", "s2"), disassembly.map { it.section.id })
        assertEquals(listOf("p1", "p2"), disassembly[0].steps.map { it.id })
        assertEquals(listOf("q1"), disassembly[1].steps.map { it.id })
    }
}
