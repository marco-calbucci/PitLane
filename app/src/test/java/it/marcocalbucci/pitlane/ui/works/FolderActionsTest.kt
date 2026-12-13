package it.marcocalbucci.pitlane.ui.works

import it.marcocalbucci.pitlane.domain.model.Folder
import it.marcocalbucci.pitlane.domain.rules.DestinationError
import it.marcocalbucci.pitlane.domain.rules.FolderError
import it.marcocalbucci.pitlane.domain.usecase.DeleteFolderResult
import it.marcocalbucci.pitlane.domain.usecase.SaveFolderResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class FolderActionsTest {

    private fun folder(id: String, parentId: String? = null, isSystem: Boolean = false) = Folder(
        id = id,
        motorcycleId = "moto",
        parentId = parentId,
        name = id,
        isSystem = isSystem,
        createdAt = Instant.parse("2026-12-13T10:00:00.000Z"),
    )

    private fun deletion(parentId: String? = "parent") = FolderDeletion(
        token = "token",
        motorcycleId = "moto",
        folderId = "folder",
        parentId = parentId,
        name = "Motore",
    )

    // 1. Where a folder can be created.
    @Test
    fun aFolderIsCreatedEverywhereButInTheSystemRoot() {
        assertTrue(canCreateIn(null))
        assertTrue(canCreateIn(folder("a")))
        assertTrue(canCreateIn(folder("sub", parentId = "system")))
        assertFalse(canCreateIn(folder("system", isSystem = true)))
    }

    // 2. No action on the system folder.
    @Test
    fun theSystemFolderCannotBeRenamedOrDeleted() {
        assertFalse(canModify(folder("system", isSystem = true)))
        assertTrue(canModify(folder("a")))
        assertTrue(canModify(folder("sub", parentId = "system")))
    }

    // 3. Every outcome gives the right state.
    @Test
    fun everySaveResultHasItsError() {
        val expected = listOf(
            SaveFolderResult.Saved(folder("a")) to null,
            SaveFolderResult.Invalid(listOf(FolderError.NameEmpty)) to FolderNameError.Empty,
            SaveFolderResult.Invalid(listOf(FolderError.NameTooLong)) to FolderNameError.TooLong,
            SaveFolderResult.InvalidParent(DestinationError.SystemFolder) to FolderNameError.InvalidParent,
            SaveFolderResult.MotorcycleNotFound to FolderNameError.MotorcycleGone,
            SaveFolderResult.FolderNotFound to FolderNameError.FolderGone,
            SaveFolderResult.NotAllowed to FolderNameError.SystemFolder,
            SaveFolderResult.Rejected to FolderNameError.Rejected,
        )

        expected.forEach { (result, error) -> assertEquals(error, saveErrorOf(result)) }
    }

    @Test
    fun aSaveClosesThePanelOnlyWhenWritten() {
        val saving = FolderNameState(name = "Motore").started()
        assertFalse(saving.canSave)

        val saved = saving.finished(SaveFolderResult.Saved(folder("a")))
        assertTrue(saved.done)
        assertFalse(saved.canSave)

        val rejected = saving.finished(SaveFolderResult.Rejected)
        assertFalse(rejected.done)
        assertTrue(rejected.canSave)

        assertEquals(FolderNameError.Unexpected, saving.finished(null).error)
    }

    @Test
    fun aNewNameClearsOnlyTheErrorsItCanSolve() {
        val empty = FolderNameState(name = "", error = FolderNameError.Empty).withName("Motore")
        assertNull(empty.error)
        assertTrue(empty.canSave)

        val gone = FolderNameState(name = "", error = FolderNameError.FolderGone).withName("Motore")
        assertEquals(FolderNameError.FolderGone, gone.error)
        assertFalse(gone.canSave)
    }

    @Test
    fun everyDeleteResultHasItsState() {
        val expected = listOf(
            DeleteFolderResult.Deleted to FolderDeleteState.Done,
            DeleteFolderResult.NotEmpty(2, 3) to FolderDeleteState.NotEmpty(2, 3),
            DeleteFolderResult.FolderNotFound to FolderDeleteState.Failed(FolderDeleteError.FolderGone),
            DeleteFolderResult.NotAllowed to FolderDeleteState.Failed(FolderDeleteError.SystemFolder),
            DeleteFolderResult.Rejected to FolderDeleteState.Failed(FolderDeleteError.Rejected),
            null to FolderDeleteState.Failed(FolderDeleteError.Unexpected),
        )

        expected.forEach { (result, state) -> assertEquals(state, deleteStateOf(result)) }
    }

    @Test
    fun theDeletionIsConfirmedOnlyWhileItCanStillSucceed() {
        assertTrue(FolderDeleteState.Confirm.canConfirm)
        assertTrue(FolderDeleteState.Failed(FolderDeleteError.Rejected).canConfirm)
        assertTrue(FolderDeleteState.Failed(FolderDeleteError.Unexpected).canConfirm)
        assertFalse(FolderDeleteState.Deleting.canConfirm)
        assertFalse(FolderDeleteState.Done.canConfirm)
        assertFalse(FolderDeleteState.NotEmpty(0, 1).canConfirm)
        assertFalse(FolderDeleteState.Failed(FolderDeleteError.FolderGone).canConfirm)
        assertFalse(FolderDeleteState.Failed(FolderDeleteError.SystemFolder).canConfirm)
    }

    // 4. Deleting the current folder goes to the parent; deleting another one stays.
    @Test
    fun deletingTheCurrentFolderGoesToItsParent() {
        assertEquals("parent", folderAfterDelete("moto", "folder", deletion()))
        assertNull(folderAfterDelete("moto", "folder", deletion(parentId = null)))
    }

    @Test
    fun deletingAnotherFolderStaysWhereItIs() {
        assertEquals("parent", folderAfterDelete("moto", "parent", deletion()))
        assertNull(folderAfterDelete("moto", null, deletion()))
    }

    @Test
    fun aFolderGoneBeforeTheResultFallsBackToTheSameParent() {
        assertEquals("parent", fallbackFolderId("folder", deletion()))
        assertNull(fallbackFolderId("folder", deletion(parentId = null)))
        assertNull(fallbackFolderId("other", deletion()))
        assertNull(fallbackFolderId("folder", null))
    }

    // 5. A change of motorcycle or folder in the meantime does not move the navigation.
    @Test
    fun aChangeInTheMeantimeDoesNotMoveTheNavigation() {
        assertEquals("elsewhere", folderAfterDelete("moto", "elsewhere", deletion()))
        assertEquals("folder", folderAfterDelete("other", "folder", deletion()))
        assertNull(folderAfterDelete("other", null, deletion()))
    }
}
