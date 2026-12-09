package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeChecklistRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeWorkRepository
import it.marcocalbucci.pitlane.domain.fakes.FixedTimeProvider
import it.marcocalbucci.pitlane.domain.fakes.SequentialIdGenerator
import it.marcocalbucci.pitlane.domain.fakes.TEST_NOW
import it.marcocalbucci.pitlane.domain.fakes.testChecklistItem
import it.marcocalbucci.pitlane.domain.fakes.testWork
import it.marcocalbucci.pitlane.domain.model.ChecklistItem
import it.marcocalbucci.pitlane.domain.model.WorkStatus
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import it.marcocalbucci.pitlane.domain.rules.ChecklistError
import it.marcocalbucci.pitlane.domain.rules.MoveDirection
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checklist use cases with in-memory repositories. */
class ChecklistUseCasesTest {
    private val time = FixedTimeProvider()
    private val ids = SequentialIdGenerator()
    private val works = FakeWorkRepository(
        listOf(
            WorkWithAttributes(testWork("w-done", "f1", status = WorkStatus.Done), emptyList()),
            WorkWithAttributes(testWork("w-todo", "f1", status = WorkStatus.Todo), emptyList()),
            WorkWithAttributes(testWork("w-arch", "f1", archivedAt = TEST_NOW), emptyList()),
        ),
    )

    private fun add(repo: FakeChecklistRepository) = AddChecklistItem(works, repo, ids, time)
    private fun update(repo: FakeChecklistRepository) = UpdateChecklistItem(repo, time)
    private fun setDone(repo: FakeChecklistRepository) = SetChecklistItemDone(repo, time)
    private fun delete(repo: FakeChecklistRepository) = DeleteChecklistItem(repo, time)
    private fun move(repo: FakeChecklistRepository) = MoveChecklistItem(repo, time)

    private fun positions(repo: FakeChecklistRepository, workId: String): List<Pair<String, Int>> =
        repo.all.filter { it.workId == workId }.sortedBy { it.position }.map { it.id to it.position }

    // --- Add ---

    @Test
    fun addTrimsTheTextAndAppendsUncheckedAtTheEnd() = runBlocking {
        val repo = FakeChecklistRepository()

        val first = add(repo)("w-todo", "  Smonta carena ")
        val second = add(repo)("w-todo", "Scarica olio")

        assertEquals(ChecklistResult.Saved(ChecklistItem("id-1", "w-todo", "Smonta carena", false, 0)), first)
        assertEquals(ChecklistResult.Saved(ChecklistItem("id-2", "w-todo", "Scarica olio", false, 1)), second)
        assertEquals(listOf("insert:id-1", "insert:id-2"), repo.writes)
    }

    @Test
    fun addRefusesInvalidTextWithoutWriting() = runBlocking {
        val repo = FakeChecklistRepository()

        assertEquals(ChecklistResult.Invalid(listOf(ChecklistError.TextEmpty)), add(repo)("w-todo", "   "))
        assertEquals(ChecklistResult.Invalid(listOf(ChecklistError.TextTooLong)), add(repo)("w-todo", "x".repeat(201)))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun addToAMissingWorkReportsIt() = runBlocking {
        val repo = FakeChecklistRepository()

        assertEquals(ChecklistResult.WorkNotFound, add(repo)("missing", "Voce"))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun addToAnArchivedWorkIsAllowed() = runBlocking {
        val repo = FakeChecklistRepository()

        assertTrue(add(repo)("w-arch", "Voce") is ChecklistResult.Saved)
    }

    // --- Done work and status ---

    @Test
    fun onADoneWorkEveryOperationWorksAndTheStatusStaysDone() = runBlocking {
        val repo = FakeChecklistRepository()
        val a = (add(repo)("w-done", "Smonta carena") as ChecklistResult.Saved).item
        val b = (add(repo)("w-done", "Scarica olio") as ChecklistResult.Saved).item

        assertTrue(update(repo)(a.id, "Smonta carena e codone") is ChecklistResult.Saved)
        assertEquals(ChecklistResult.Changed, setDone(repo)(a.id, true))
        assertEquals(ChecklistResult.Changed, move(repo)(b.id, MoveDirection.Up))
        assertEquals(ChecklistResult.Changed, delete(repo)(a.id))

        assertEquals(listOf(b.id to 0), positions(repo, "w-done"))
        assertEquals(WorkStatus.Done, works.find("w-done")?.work?.status)
        assertTrue(works.writes.isEmpty())
    }

    @Test
    fun checkingEveryItemNeverChangesTheStatusOfTheWork() = runBlocking {
        val repo = FakeChecklistRepository(
            listOf(testChecklistItem("a", "w-todo", 0), testChecklistItem("b", "w-todo", 1)),
        )

        setDone(repo)("a", true)
        setDone(repo)("b", true)

        assertTrue(repo.all.all { it.isDone })
        assertEquals(WorkStatus.Todo, works.find("w-todo")?.work?.status)
        assertTrue(works.writes.isEmpty())
    }

    // --- Update and check ---

    @Test
    fun updateTrimsAndWritesTheNewText() = runBlocking {
        val repo = FakeChecklistRepository(listOf(testChecklistItem("a", "w-todo", 0, text = "Vecchio")))

        assertEquals(
            ChecklistResult.Saved(testChecklistItem("a", "w-todo", 0, text = "Nuovo")),
            update(repo)("a", " Nuovo "),
        )
        assertEquals("Nuovo", repo.find("a")?.text)
        assertEquals(ChecklistResult.Invalid(listOf(ChecklistError.TextEmpty)), update(repo)("a", " "))
        assertEquals(listOf("text:a"), repo.writes)
    }

    @Test
    fun theSameTextOrTheSameCheckWritesNothing() = runBlocking {
        val item = testChecklistItem("a", "w-todo", 0, text = "Smonta carena", isDone = true)
        val repo = FakeChecklistRepository(listOf(item))

        assertEquals(ChecklistResult.Saved(item), update(repo)("a", "  Smonta carena "))
        assertEquals(ChecklistResult.Changed, setDone(repo)("a", true))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun anItemCanBeUnchecked() = runBlocking {
        val repo = FakeChecklistRepository(listOf(testChecklistItem("a", "w-todo", 0, isDone = true)))

        assertEquals(ChecklistResult.Changed, setDone(repo)("a", false))
        assertEquals(false, repo.find("a")?.isDone)
        assertEquals(listOf("done:a"), repo.writes)
    }

    // --- Move ---

    @Test
    fun movesAtTheEdgesWriteNothing() = runBlocking {
        val repo = FakeChecklistRepository(
            listOf(testChecklistItem("a", "w-todo", 0), testChecklistItem("b", "w-todo", 1)),
        )

        assertEquals(ChecklistResult.Changed, move(repo)("a", MoveDirection.Up))
        assertEquals(ChecklistResult.Changed, move(repo)("b", MoveDirection.Down))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun aMoveSwapsTheNeighboursAndCloseGapsInThePositions() = runBlocking {
        val repo = FakeChecklistRepository(
            listOf(
                testChecklistItem("a", "w-todo", 0),
                testChecklistItem("b", "w-todo", 2),
                testChecklistItem("c", "w-todo", 5),
            ),
        )

        assertEquals(ChecklistResult.Changed, move(repo)("c", MoveDirection.Up))
        assertEquals(listOf("a" to 0, "c" to 1, "b" to 2), positions(repo, "w-todo"))

        assertEquals(ChecklistResult.Changed, move(repo)("a", MoveDirection.Down))
        assertEquals(listOf("c" to 0, "a" to 1, "b" to 2), positions(repo, "w-todo"))
        assertEquals(listOf("reorder:w-todo", "reorder:w-todo"), repo.writes)
    }

    @Test
    fun aMoveTouchesOnlyTheChecklistOfItsWork() = runBlocking {
        val repo = FakeChecklistRepository(
            listOf(
                testChecklistItem("a", "w-todo", 0),
                testChecklistItem("b", "w-todo", 1),
                testChecklistItem("x", "w-done", 0),
                testChecklistItem("y", "w-done", 1),
            ),
        )

        move(repo)("b", MoveDirection.Up)

        assertEquals(listOf("b" to 0, "a" to 1), positions(repo, "w-todo"))
        assertEquals(listOf("x" to 0, "y" to 1), positions(repo, "w-done"))
    }

    // --- Delete ---

    @Test
    fun deleteCompactsTheRemainingPositions() = runBlocking {
        val repo = FakeChecklistRepository(
            listOf(
                testChecklistItem("a", "w-todo", 0),
                testChecklistItem("b", "w-todo", 1),
                testChecklistItem("c", "w-todo", 2),
            ),
        )

        assertEquals(ChecklistResult.Changed, delete(repo)("b"))
        assertEquals(listOf("a" to 0, "c" to 1), positions(repo, "w-todo"))
        assertEquals(listOf("delete:b"), repo.writes)
    }

    // --- Missing items and rejected writes ---

    @Test
    fun aMissingItemIsReportedByEveryOperation() = runBlocking {
        val repo = FakeChecklistRepository()

        assertEquals(ChecklistResult.ItemNotFound, update(repo)("missing", "Voce"))
        assertEquals(ChecklistResult.ItemNotFound, setDone(repo)("missing", true))
        assertEquals(ChecklistResult.ItemNotFound, delete(repo)("missing"))
        assertEquals(ChecklistResult.ItemNotFound, move(repo)("missing", MoveDirection.Up))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun everyWriteRefusedByTheRepositoryIsRejected() = runBlocking {
        val repo = FakeChecklistRepository(
            listOf(testChecklistItem("a", "w-todo", 0), testChecklistItem("b", "w-todo", 1)),
        )
        repo.rejectWrites = true

        assertEquals(ChecklistResult.Rejected, add(repo)("w-todo", "Nuova"))
        assertEquals(ChecklistResult.Rejected, update(repo)("a", "Altro"))
        assertEquals(ChecklistResult.Rejected, setDone(repo)("a", true))
        assertEquals(ChecklistResult.Rejected, move(repo)("b", MoveDirection.Up))
        assertEquals(ChecklistResult.Rejected, delete(repo)("a"))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun addIsRejectedWhenTheWorkDisappearsMeanwhile() = runBlocking {
        val repo = FakeChecklistRepository(isWorkLive = { false })

        assertEquals(ChecklistResult.Rejected, add(repo)("w-todo", "Voce"))
        assertTrue(repo.all.isEmpty())
    }

    // --- Observe ---

    @Test
    fun theChecklistIsObservedByPosition() = runBlocking {
        val repo = FakeChecklistRepository(
            listOf(
                testChecklistItem("b", "w-todo", 1),
                testChecklistItem("a", "w-todo", 0),
                testChecklistItem("x", "w-done", 0),
            ),
        )

        val items = ObserveChecklist(repo)("w-todo").first()

        assertEquals(listOf("a", "b"), items.map { it.id })
    }
}
