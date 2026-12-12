package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeFolderRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeMotorcycleRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeWorkRepository
import it.marcocalbucci.pitlane.domain.fakes.FixedTimeProvider
import it.marcocalbucci.pitlane.domain.fakes.SequentialIdGenerator
import it.marcocalbucci.pitlane.domain.fakes.TEST_NOW
import it.marcocalbucci.pitlane.domain.fakes.testFolder
import it.marcocalbucci.pitlane.domain.fakes.testMotorcycle
import it.marcocalbucci.pitlane.domain.fakes.testWork
import it.marcocalbucci.pitlane.domain.model.WorkWithAttributes
import it.marcocalbucci.pitlane.domain.rules.DestinationError
import it.marcocalbucci.pitlane.domain.rules.FolderError
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** CreateFolder, RenameFolder, MoveFolder, DeleteFolder and ObserveFolderTree, with in-memory repositories. */
class FolderUseCasesTest {
    private val time = FixedTimeProvider()

    private val motorcycles = FakeMotorcycleRepository(
        listOf(testMotorcycle("moto-1"), testMotorcycle("moto-2")),
    )

    // moto-1: sys (system) > sub | a > a1        moto-2: other
    private val sys = testFolder("sys", name = "Manutenzioni", isSystem = true)
    private val sub = testFolder("sub", parentId = "sys", name = "Tagliandi")
    private val a = testFolder("a", name = "Telaio")
    private val a1 = testFolder("a1", parentId = "a", name = "Forcella")
    private val other = testFolder("other", motorcycleId = "moto-2", name = "Altra moto")

    private fun repo() = FakeFolderRepository(listOf(sys, sub, a, a1, other))

    private fun create(repo: FakeFolderRepository) =
        CreateFolder(motorcycles, repo, SequentialIdGenerator("folder"), time)

    private fun rename(repo: FakeFolderRepository) = RenameFolder(repo, time)

    private fun move(repo: FakeFolderRepository) = MoveFolder(repo, time)

    private fun delete(repo: FakeFolderRepository, works: FakeWorkRepository = FakeWorkRepository()) =
        DeleteFolder(repo, works, time)

    // --- CreateFolder ---

    @Test
    fun createsAFolderInTheRootWithTrimmedNameAndGeneratedId() = runBlocking {
        val repo = repo()

        val result = create(repo)("moto-1", null, "  Motore ")

        val folder = (result as SaveFolderResult.Saved).folder
        assertEquals("folder-1", folder.id)
        assertEquals("moto-1", folder.motorcycleId)
        assertNull(folder.parentId)
        assertEquals("Motore", folder.name)
        assertEquals(false, folder.isSystem)
        assertEquals(TEST_NOW, folder.createdAt)
        assertEquals(listOf("create:folder-1"), repo.writes)
        assertTrue(folder in repo.all)
    }

    @Test
    fun createsAFolderInsideAnotherFolder() = runBlocking {
        val repo = repo()

        val result = create(repo)("moto-1", "a", "Telaio posteriore")

        assertEquals("a", (result as SaveFolderResult.Saved).folder.parentId)
    }

    @Test
    fun createsAFolderInsideASubfolderOfTheSystemFolder() = runBlocking {
        val repo = repo()

        val result = create(repo)("moto-1", "sub", "Anno 2026")

        assertEquals("sub", (result as SaveFolderResult.Saved).folder.parentId)
    }

    @Test
    fun duplicateNamesAreAllowed() = runBlocking {
        val repo = repo()

        val result = create(repo)("moto-1", null, "Telaio")

        assertTrue(result is SaveFolderResult.Saved)
        assertEquals(2, repo.all.count { it.name == "Telaio" })
    }

    @Test
    fun createDirectlyInTheSystemFolderIsRefused() = runBlocking {
        val repo = repo()

        val result = create(repo)("moto-1", "sys", "Extra")

        assertEquals(SaveFolderResult.InvalidParent(DestinationError.SystemFolder), result)
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun createWithAMissingParentOrOneOfAnotherMotorcycleIsRefused() = runBlocking {
        val repo = repo()

        assertEquals(
            SaveFolderResult.InvalidParent(DestinationError.NotFound),
            create(repo)("moto-1", "missing", "Extra"),
        )
        assertEquals(
            SaveFolderResult.InvalidParent(DestinationError.OtherMotorcycle),
            create(repo)("moto-1", "other", "Extra"),
        )
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun createRejectsInvalidNamesWithoutWriting() = runBlocking {
        val repo = repo()

        assertEquals(
            SaveFolderResult.Invalid(listOf(FolderError.NameEmpty)),
            create(repo)("moto-1", null, "   "),
        )
        assertEquals(
            SaveFolderResult.Invalid(listOf(FolderError.NameTooLong)),
            create(repo)("moto-1", null, "x".repeat(81)),
        )
        assertTrue(create(repo)("moto-1", null, "x".repeat(80)) is SaveFolderResult.Saved)
        assertEquals(1, repo.writes.size)
    }

    @Test
    fun createOnAMissingMotorcycleReportsIt() = runBlocking {
        val repo = repo()

        assertEquals(SaveFolderResult.MotorcycleNotFound, create(repo)("missing", null, "Motore"))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun createReportsARejectedWrite() = runBlocking {
        val repo = repo()
        repo.rejectWrites = true

        assertEquals(SaveFolderResult.Rejected, create(repo)("moto-1", null, "Motore"))
        assertEquals(5, repo.all.size)
    }

    // --- RenameFolder ---

    @Test
    fun renameStoresTheTrimmedName() = runBlocking {
        val repo = repo()

        val result = rename(repo)("a", "  Ciclistica ")

        assertEquals(SaveFolderResult.Saved(a.copy(name = "Ciclistica")), result)
        assertEquals("Ciclistica", repo.find("a")?.name)
        assertEquals(listOf("rename:a"), repo.writes)
    }

    @Test
    fun renameWithTheSameNameWritesNothing() = runBlocking {
        val repo = repo()

        val result = rename(repo)("a", " Telaio ")

        assertEquals(SaveFolderResult.Saved(a), result)
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun theSystemFolderCannotBeRenamed() = runBlocking {
        val repo = repo()

        assertEquals(SaveFolderResult.NotAllowed, rename(repo)("sys", "Altro"))
        assertEquals("Manutenzioni", repo.find("sys")?.name)
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun renameRejectsInvalidNamesAndMissingFolders() = runBlocking {
        val repo = repo()

        assertEquals(SaveFolderResult.Invalid(listOf(FolderError.NameEmpty)), rename(repo)("a", " "))
        assertEquals(SaveFolderResult.Invalid(listOf(FolderError.NameTooLong)), rename(repo)("a", "x".repeat(81)))
        assertEquals(SaveFolderResult.FolderNotFound, rename(repo)("missing", "Altro"))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun renameReportsARejectedWrite() = runBlocking {
        val repo = repo()
        repo.rejectWrites = true

        assertEquals(SaveFolderResult.Rejected, rename(repo)("a", "Ciclistica"))
        assertEquals("Telaio", repo.find("a")?.name)
    }

    // --- MoveFolder ---

    @Test
    fun moveUnderAnotherFolder() = runBlocking {
        val repo = repo()

        assertEquals(MoveFolderResult.Moved, move(repo)("a1", "sub"))
        assertEquals("sub", repo.find("a1")?.parentId)
        assertEquals(listOf("move:a1"), repo.writes)
    }

    @Test
    fun moveToTheRootIsAllowedForFolders() = runBlocking {
        val repo = repo()

        assertEquals(MoveFolderResult.Moved, move(repo)("a1", null))
        assertNull(repo.find("a1")?.parentId)
    }

    @Test
    fun moveToTheCurrentParentWritesNothing() = runBlocking {
        val repo = repo()

        assertEquals(MoveFolderResult.Moved, move(repo)("a1", "a"))
        assertEquals(MoveFolderResult.Moved, move(repo)("a", null))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun aSubfolderOfTheSystemFolderCanBeMovedOut() = runBlocking {
        val repo = repo()

        assertEquals(MoveFolderResult.Moved, move(repo)("sub", "a"))
        assertEquals("a", repo.find("sub")?.parentId)
        assertEquals(MoveFolderResult.Moved, move(repo)("sub", null))
        assertNull(repo.find("sub")?.parentId)
        assertEquals(listOf("move:sub", "move:sub"), repo.writes)
    }

    @Test
    fun theSystemFolderCannotBeMoved() = runBlocking {
        val repo = repo()

        assertEquals(MoveFolderResult.NotAllowed, move(repo)("sys", "a"))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun noFolderCanBeMovedDirectlyIntoTheSystemFolder() = runBlocking {
        val repo = repo()

        assertEquals(
            MoveFolderResult.InvalidDestination(DestinationError.SystemFolder),
            move(repo)("a", "sys"),
        )
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun moveWithAMissingDestinationOrOneOfAnotherMotorcycleIsRefused() = runBlocking {
        val repo = repo()

        assertEquals(
            MoveFolderResult.InvalidDestination(DestinationError.NotFound),
            move(repo)("a", "missing"),
        )
        assertEquals(
            MoveFolderResult.InvalidDestination(DestinationError.OtherMotorcycle),
            move(repo)("a", "other"),
        )
        assertEquals(MoveFolderResult.FolderNotFound, move(repo)("missing", "a"))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun moveInsideItselfOrADescendantIsACycle() = runBlocking {
        val repo = repo()

        assertEquals(MoveFolderResult.InvalidDestination(DestinationError.Cycle), move(repo)("a", "a"))
        assertEquals(MoveFolderResult.InvalidDestination(DestinationError.Cycle), move(repo)("a", "a1"))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun moveReportsARejectedWrite() = runBlocking {
        val repo = repo()
        repo.rejectWrites = true

        assertEquals(MoveFolderResult.Rejected, move(repo)("a1", null))
        assertEquals("a", repo.find("a1")?.parentId)
    }

    // --- ObserveFolderTree ---

    @Test
    fun theTreeHoldsEveryFolderOfTheMotorcycleOnly() = runBlocking {
        val tree = ObserveFolderTree(repo())("moto-1").first()

        assertEquals(listOf("sys", "a"), tree.children(null).map { it.id })
        assertEquals(listOf("sub"), tree.children("sys").map { it.id })
        assertEquals(listOf("a", "a1"), tree.path("a1").map { it.id })
        assertNull(tree.find("other"))
    }

    @Test
    fun theTreeFollowsTheChanges() = runBlocking {
        val repo = repo()
        val trees = ObserveFolderTree(repo)("moto-1")

        move(repo)("a1", null)

        assertEquals(listOf("a1"), trees.first().path("a1").map { it.id })
    }

    // --- DeleteFolder ---

    @Test
    fun anEmptyFolderIsDeleted() = runBlocking {
        val repo = repo()

        assertEquals(DeleteFolderResult.Deleted, delete(repo)("a1"))
        assertNull(repo.find("a1"))
        assertEquals(listOf("delete:a1"), repo.writes)
    }

    @Test
    fun theSystemFolderCannotBeDeleted() = runBlocking {
        val repo = repo()

        assertEquals(DeleteFolderResult.NotAllowed, delete(repo)("sys"))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun aFolderWithSubfoldersIsNotDeleted() = runBlocking {
        val repo = repo()

        assertEquals(DeleteFolderResult.NotEmpty(subfolders = 1, works = 0), delete(repo)("a"))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun aFolderWithLiveWorksIsNotDeletedArchivedOnesIncluded() = runBlocking {
        val repo = repo()
        val works = FakeWorkRepository(
            listOf(
                WorkWithAttributes(testWork("w1", "a1"), emptyList()),
                WorkWithAttributes(
                    testWork("w2", "a1", archivedAt = Instant.parse("2026-11-20T08:00:00Z")),
                    emptyList(),
                ),
            ),
        )

        assertEquals(DeleteFolderResult.NotEmpty(subfolders = 0, works = 2), delete(repo, works)("a1"))
        assertEquals(DeleteFolderResult.NotEmpty(subfolders = 1, works = 0), delete(repo, works)("a"))
        assertTrue(repo.writes.isEmpty())
    }

    @Test
    fun deleteReportsAMissingFolderAndARejectedWrite() = runBlocking {
        val repo = repo()

        assertEquals(DeleteFolderResult.FolderNotFound, delete(repo)("missing"))

        repo.rejectWrites = true
        assertEquals(DeleteFolderResult.Rejected, delete(repo)("a1"))
        assertEquals(5, repo.all.size)
    }
}
