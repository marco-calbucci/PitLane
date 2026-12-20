package it.marcocalbucci.pitlane.ui.rides

import it.marcocalbucci.pitlane.domain.usecase.ChangeSavedRideResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RideChangeTest {

    // --- Mapping of the answer of the use cases ---

    @Test
    fun aSavedChangeHasNoError() {
        assertNull(changeErrorOf(ChangeSavedRideResult.Saved(testRide("r1"))))
    }

    @Test
    fun aMissingRideIsGone() {
        assertEquals(RideChangeError.RideGone, changeErrorOf(ChangeSavedRideResult.RideNotFound))
    }

    @Test
    fun aMissingFolderOrFavoriteIsATargetGone() {
        assertEquals(RideChangeError.TargetGone, changeErrorOf(ChangeSavedRideResult.RideFolderNotFound))
        assertEquals(RideChangeError.TargetGone, changeErrorOf(ChangeSavedRideResult.FavoriteRouteNotFound))
    }

    @Test
    fun aRejectedWriteIsRejected() {
        assertEquals(RideChangeError.Rejected, changeErrorOf(ChangeSavedRideResult.Rejected))
    }

    @Test
    fun onlyAGoneRideBlocksTheChange() {
        assertTrue(RideChangeError.RideGone.blocking)
        assertFalse(RideChangeError.TargetGone.blocking)
        assertFalse(RideChangeError.Rejected.blocking)
        assertFalse(RideChangeError.Unexpected.blocking)
    }

    // --- Notes ---

    @Test
    fun unchangedNotesCannotBeSaved() {
        assertFalse(RideNotesState(initial = "Strada chiusa").canSave)
        assertFalse(RideNotesState(initial = "").canSave)
    }

    @Test
    fun notesThatDifferOnlyByWhitespaceCannotBeSaved() {
        assertFalse(RideNotesState(initial = "Strada chiusa", text = "  Strada chiusa \n").canSave)
        assertFalse(RideNotesState(initial = "", text = "   ").canSave)
    }

    @Test
    fun changedNotesCanBeSaved() {
        assertTrue(RideNotesState(initial = "Strada chiusa", text = "Strada chiusa a monte").canSave)
        assertTrue(RideNotesState(initial = "", text = "Bel giro").canSave)
    }

    @Test
    fun clearingTheNotesCanBeSaved() {
        assertTrue(RideNotesState(initial = "Bel giro", text = "").canSave)
        assertTrue(RideNotesState(initial = "Bel giro", text = "   ").canSave)
    }

    @Test
    fun typingClearsAnErrorThatANewTextCanSolve() {
        val failed = RideNotesState(initial = "a", text = "b", error = RideChangeError.Rejected)

        val typed = failed.withText("bc")

        assertEquals("bc", typed.text)
        assertNull(typed.error)
    }

    @Test
    fun typingKeepsABlockingError() {
        val failed = RideNotesState(initial = "a", text = "b", error = RideChangeError.RideGone)

        val typed = failed.withText("bc")

        assertEquals(RideChangeError.RideGone, typed.error)
        assertFalse(typed.canSave)
    }

    @Test
    fun startingASaveShowsProgressAndClearsTheError() {
        val state = RideNotesState(initial = "a", text = "b", error = RideChangeError.Rejected).started()

        assertTrue(state.saving)
        assertNull(state.error)
        assertFalse(state.canSave)
    }

    @Test
    fun aWrittenNoteIsDone() {
        val state = RideNotesState(initial = "a", text = "b").started().finished(null)

        assertTrue(state.done)
        assertFalse(state.saving)
        assertNull(state.error)
        assertFalse(state.canSave)
    }

    @Test
    fun aFailedNoteCanBeRetriedUnlessBlocking() {
        val retry = RideNotesState(initial = "a", text = "b").started().finished(RideChangeError.Unexpected)
        val blocked = RideNotesState(initial = "a", text = "b").started().finished(RideChangeError.RideGone)

        assertFalse(retry.done)
        assertFalse(retry.saving)
        assertEquals(RideChangeError.Unexpected, retry.error)
        assertTrue(retry.canSave)
        assertFalse(blocked.canSave)
    }

    // --- Folder choice ---

    @Test
    fun folderOptionsAreSystemFirstThenByNameWithTheCurrentOneMarked() {
        val folders = listOf(
            testFolder("f-zeta", "Zeta"),
            testFolder("f-sys", "Senza cartella", isSystem = true),
            testFolder("f-alp", "alpi"),
        )

        val options = rideFolderOptions(folders, currentFolderId = "f-alp")

        assertEquals(listOf("f-sys", "f-alp", "f-zeta"), options.map { it.id })
        assertEquals(listOf("Senza cartella", "alpi", "Zeta"), options.map { it.label })
        assertEquals(listOf(false, true, false), options.map { it.selected })
    }

    @Test
    fun folderOptionsMarkNothingWhenTheCurrentFolderIsUnknown() {
        val options = rideFolderOptions(listOf(testFolder("f-sys", "Senza cartella", isSystem = true)), "f-gone")

        assertEquals(listOf(false), options.map { it.selected })
    }

    // --- Favorite choice ---

    @Test
    fun favoriteOptionsStartWithNoneThenByNameIgnoringCase() {
        val favorites = listOf(testFavorite("v2", "giro del lago"), testFavorite("v1", "Colline"))

        val options = rideFavoriteOptions(favorites, currentFavoriteId = "v2", noneLabel = "Nessun preferito")

        assertEquals(listOf(null, "v1", "v2"), options.map { it.id })
        assertEquals(listOf("Nessun preferito", "Colline", "giro del lago"), options.map { it.label })
        assertEquals(listOf(false, false, true), options.map { it.selected })
    }

    @Test
    fun noneIsMarkedWhenTheRideHasNoFavorite() {
        val options = rideFavoriteOptions(
            favorites = listOf(testFavorite("v1", "Colline")),
            currentFavoriteId = null,
            noneLabel = "Nessun preferito",
        )

        assertEquals(listOf(true, false), options.map { it.selected })
    }

    @Test
    fun favoriteOptionsAreJustNoneWithoutFavorites() {
        val options = rideFavoriteOptions(emptyList(), currentFavoriteId = null, noneLabel = "Nessun preferito")

        assertEquals(1, options.size)
        assertNull(options.single().id)
    }

    @Test
    fun equalFavoriteNamesAreOrderedById() {
        val favorites = listOf(testFavorite("v9", "Colline"), testFavorite("v3", "colline"))

        val options = rideFavoriteOptions(favorites, currentFavoriteId = null, noneLabel = "-")

        assertEquals(listOf(null, "v3", "v9"), options.map { it.id })
    }

    // --- State of the choice panel ---

    @Test
    fun aNewChoicePanelAcceptsAChoice() {
        assertTrue(RideChoiceState().canChoose)
    }

    @Test
    fun whileSavingNoOtherChoiceIsAccepted() {
        val state = RideChoiceState().started()

        assertTrue(state.saving)
        assertFalse(state.canChoose)
    }

    @Test
    fun aWrittenChoiceIsDone() {
        val state = RideChoiceState().started().finished(null)

        assertTrue(state.done)
        assertFalse(state.saving)
        assertFalse(state.canChoose)
    }

    @Test
    fun aGoneTargetLeavesTheChoiceOpenForAnotherOne() {
        val state = RideChoiceState().started().finished(RideChangeError.TargetGone)

        assertFalse(state.done)
        assertEquals(RideChangeError.TargetGone, state.error)
        assertTrue(state.canChoose)
    }

    @Test
    fun aGoneRideBlocksTheChoice() {
        val state = RideChoiceState().started().finished(RideChangeError.RideGone)

        assertFalse(state.canChoose)
    }

    @Test
    fun aNewAttemptClearsThePreviousError() {
        val state = RideChoiceState(error = RideChangeError.Rejected).started()

        assertNull(state.error)
        assertTrue(state.saving)
    }
}
