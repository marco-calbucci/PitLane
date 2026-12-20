package it.marcocalbucci.pitlane.ui.rides

import it.marcocalbucci.pitlane.domain.rules.FavoriteRouteError
import it.marcocalbucci.pitlane.domain.rules.FavoriteRouteValidator
import it.marcocalbucci.pitlane.domain.rules.RideFolderError
import it.marcocalbucci.pitlane.domain.rules.RideFolderValidator
import it.marcocalbucci.pitlane.domain.usecase.CreateFavoriteFromRideResult
import it.marcocalbucci.pitlane.domain.usecase.RenameFavoriteRouteResult
import it.marcocalbucci.pitlane.domain.usecase.SaveRideFolderResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RideNameFormTest {

    private val folderKinds = listOf(RideNameKind.NewFolder, RideNameKind.RenameFolder)
    private val favoriteKinds = listOf(RideNameKind.NewFavorite, RideNameKind.RenameFavorite)
    private val allKinds = folderKinds + favoriteKinds

    // --- Limits ---

    @Test
    fun maxLengthComesFromTheDomainValidators() {
        folderKinds.forEach { assertEquals(RideFolderValidator.NAME_MAX_LENGTH, it.maxLength()) }
        favoriteKinds.forEach { assertEquals(FavoriteRouteValidator.NAME_MAX_LENGTH, it.maxLength()) }
    }

    // --- Validation before writing ---

    @Test
    fun anEmptyOrBlankNameIsRejectedForEveryKind() {
        allKinds.forEach { kind ->
            assertEquals(RideNameError.Empty, validateRideName(kind, ""))
            assertEquals(RideNameError.Empty, validateRideName(kind, "   \t"))
        }
    }

    @Test
    fun aNormalNameIsAccepted() {
        allKinds.forEach { kind -> assertNull(validateRideName(kind, "Salita al Carpegna")) }
    }

    @Test
    fun theLimitCountsTheTrimmedName() {
        allKinds.forEach { kind ->
            val atLimit = "a".repeat(kind.maxLength())
            assertNull(validateRideName(kind, atLimit))
            assertNull(validateRideName(kind, "  $atLimit  "))
            assertEquals(RideNameError.TooLong, validateRideName(kind, atLimit + "a"))
        }
    }

    // --- Mapping of the answers of the use cases ---

    @Test
    fun aSavedFolderHasNoError() {
        assertNull(folderSaveError(SaveRideFolderResult.Saved(testFolder("f1", "Salite"))))
    }

    @Test
    fun aFolderWithAnInvalidNameMapsTheReason() {
        assertEquals(
            RideNameError.TooLong,
            folderSaveError(SaveRideFolderResult.Invalid(listOf(RideFolderError.NameTooLong))),
        )
        assertEquals(
            RideNameError.Empty,
            folderSaveError(SaveRideFolderResult.Invalid(listOf(RideFolderError.NameEmpty))),
        )
    }

    @Test
    fun folderFailuresMapToTheirErrors() {
        assertEquals(RideNameError.MotorcycleGone, folderSaveError(SaveRideFolderResult.MotorcycleNotFound))
        assertEquals(RideNameError.TargetGone, folderSaveError(SaveRideFolderResult.RideFolderNotFound))
        assertEquals(RideNameError.Rejected, folderSaveError(SaveRideFolderResult.Rejected))
    }

    @Test
    fun aRenamedFavoriteHasNoError() {
        assertNull(renameFavoriteError(RenameFavoriteRouteResult.Renamed(testFavorite("v1", "Colline"))))
    }

    @Test
    fun favoriteRenameFailuresMapToTheirErrors() {
        assertEquals(
            RideNameError.TooLong,
            renameFavoriteError(RenameFavoriteRouteResult.Invalid(listOf(FavoriteRouteError.NameTooLong))),
        )
        assertEquals(
            RideNameError.Empty,
            renameFavoriteError(RenameFavoriteRouteResult.Invalid(listOf(FavoriteRouteError.NameEmpty))),
        )
        assertEquals(RideNameError.TargetGone, renameFavoriteError(RenameFavoriteRouteResult.FavoriteRouteNotFound))
        assertEquals(RideNameError.Rejected, renameFavoriteError(RenameFavoriteRouteResult.Rejected))
    }

    @Test
    fun aCreatedFavoriteHasNoError() {
        val created = CreateFavoriteFromRideResult.Created(
            favorite = testFavorite("v1", "Colline"),
            previousFavoriteRouteId = null,
        )

        assertNull(createFavoriteError(created))
    }

    @Test
    fun favoriteCreationFailuresMapToTheirErrors() {
        assertEquals(
            RideNameError.TooLong,
            createFavoriteError(CreateFavoriteFromRideResult.Invalid(listOf(FavoriteRouteError.NameTooLong))),
        )
        assertEquals(
            RideNameError.Empty,
            createFavoriteError(CreateFavoriteFromRideResult.Invalid(listOf(FavoriteRouteError.NameEmpty))),
        )
        assertEquals(RideNameError.TargetGone, createFavoriteError(CreateFavoriteFromRideResult.RideNotFound))
        assertEquals(RideNameError.Rejected, createFavoriteError(CreateFavoriteFromRideResult.Rejected))
    }

    // --- Errors ---

    @Test
    fun onlyAGoneMotorcycleOrTargetBlocksTheForm() {
        assertTrue(RideNameError.MotorcycleGone.blocking)
        assertTrue(RideNameError.TargetGone.blocking)
        assertFalse(RideNameError.Empty.blocking)
        assertFalse(RideNameError.TooLong.blocking)
        assertFalse(RideNameError.Rejected.blocking)
        assertFalse(RideNameError.Unexpected.blocking)
    }

    // --- State of the panel ---

    @Test
    fun aNewPanelStartsWithTheInitialNameAndCanSave() {
        val state = RideNameState(name = "Salite")

        assertEquals("Salite", state.name)
        assertNull(state.error)
        assertTrue(state.canSave)
    }

    @Test
    fun typingClearsAnErrorThatANewNameCanSolve() {
        val typed = RideNameState(name = "", error = RideNameError.Empty).withName("S")

        assertEquals("S", typed.name)
        assertNull(typed.error)
    }

    @Test
    fun typingKeepsABlockingError() {
        val typed = RideNameState(name = "Salite", error = RideNameError.TargetGone).withName("Salite 2")

        assertEquals(RideNameError.TargetGone, typed.error)
        assertFalse(typed.canSave)
    }

    @Test
    fun savingShowsProgressAndBlocksASecondSave() {
        val state = RideNameState(name = "Salite", error = RideNameError.Rejected).started()

        assertTrue(state.saving)
        assertNull(state.error)
        assertFalse(state.canSave)
    }

    @Test
    fun aSavedNameIsDone() {
        val state = RideNameState(name = "Salite").started().finished(null)

        assertTrue(state.done)
        assertFalse(state.saving)
        assertNull(state.error)
        assertFalse(state.canSave)
    }

    @Test
    fun aFailedSaveKeepsTheNameAndCanBeRetried() {
        val state = RideNameState(name = "Salite").started().finished(RideNameError.Rejected)

        assertFalse(state.done)
        assertFalse(state.saving)
        assertEquals("Salite", state.name)
        assertEquals(RideNameError.Rejected, state.error)
        assertTrue(state.canSave)
    }

    @Test
    fun aBlockingFailureCannotBeRetried() {
        val state = RideNameState(name = "Salite").started().finished(RideNameError.MotorcycleGone)

        assertFalse(state.canSave)
    }

    // --- Request ---

    @Test
    fun aRequestKeepsWhatItWasOpenedWith() {
        val request = RideNameRequest(
            token = "t1",
            kind = RideNameKind.RenameFavorite,
            targetId = "v1",
            initialName = "Colline",
        )

        assertEquals(RideNameKind.RenameFavorite, request.kind)
        assertEquals("v1", request.targetId)
        assertEquals("Colline", request.initialName)
    }
}
