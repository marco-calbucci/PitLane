package it.marcocalbucci.pitlane.ui.rides

import it.marcocalbucci.pitlane.domain.usecase.DeleteFavoriteRouteResult
import it.marcocalbucci.pitlane.domain.usecase.DeleteRideFolderResult
import it.marcocalbucci.pitlane.domain.usecase.DeleteRideResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RideDeleteStateTest {

    private fun failed(error: RideDeleteError) = RideDeleteState.Failed(error)

    // --- Ride folder ---

    @Test
    fun aDeletedFolderIsDone() {
        assertEquals(RideDeleteState.Done, folderDeleteStateOf(DeleteRideFolderResult.Deleted))
    }

    @Test
    fun aFolderWithRidesShowsWhatIsInside() {
        assertEquals(
            RideDeleteState.NotEmpty(savedRides = 3, recording = true),
            folderDeleteStateOf(DeleteRideFolderResult.NotEmpty(savedRides = 3, recording = true)),
        )
        assertEquals(
            RideDeleteState.NotEmpty(savedRides = 1, recording = false),
            folderDeleteStateOf(DeleteRideFolderResult.NotEmpty(savedRides = 1, recording = false)),
        )
    }

    @Test
    fun folderFailuresMapToTheirErrors() {
        assertEquals(failed(RideDeleteError.Gone), folderDeleteStateOf(DeleteRideFolderResult.RideFolderNotFound))
        assertEquals(failed(RideDeleteError.SystemFolder), folderDeleteStateOf(DeleteRideFolderResult.NotAllowed))
        assertEquals(failed(RideDeleteError.Rejected), folderDeleteStateOf(DeleteRideFolderResult.Rejected))
    }

    @Test
    fun anUnexpectedFolderFailureIsRetryable() {
        assertEquals(failed(RideDeleteError.Unexpected), folderDeleteStateOf(null))
    }

    // --- Favorite ---

    @Test
    fun aDeletedFavoriteIsDone() {
        assertEquals(RideDeleteState.Done, favoriteDeleteStateOf(DeleteFavoriteRouteResult.Deleted))
    }

    @Test
    fun favoriteFailuresMapToTheirErrors() {
        assertEquals(
            failed(RideDeleteError.Gone),
            favoriteDeleteStateOf(DeleteFavoriteRouteResult.FavoriteRouteNotFound),
        )
        assertEquals(
            failed(RideDeleteError.InUseByRecording),
            favoriteDeleteStateOf(DeleteFavoriteRouteResult.InUseByRecording),
        )
        assertEquals(failed(RideDeleteError.Rejected), favoriteDeleteStateOf(DeleteFavoriteRouteResult.Rejected))
        assertEquals(failed(RideDeleteError.Unexpected), favoriteDeleteStateOf(null))
    }

    // --- Saved ride ---

    @Test
    fun aDeletedRideIsDoneWhetherOrNotItsReadingStays() {
        assertEquals(RideDeleteState.Done, rideDeleteStateOf(DeleteRideResult.Deleted(odometerReadingKept = true)))
        assertEquals(RideDeleteState.Done, rideDeleteStateOf(DeleteRideResult.Deleted(odometerReadingKept = false)))
    }

    @Test
    fun rideFailuresMapToTheirErrors() {
        assertEquals(failed(RideDeleteError.Gone), rideDeleteStateOf(DeleteRideResult.RideNotFound))
        assertEquals(failed(RideDeleteError.Rejected), rideDeleteStateOf(DeleteRideResult.Rejected))
        assertEquals(failed(RideDeleteError.Unexpected), rideDeleteStateOf(null))
    }

    // --- What the panel offers ---

    @Test
    fun theConfirmationCanBeConfirmed() {
        assertTrue(RideDeleteState.Confirm.canConfirm)
        assertFalse(RideDeleteState.Confirm.closeOnly)
    }

    @Test
    fun whileDeletingOrOnceDoneNothingCanBeConfirmed() {
        assertFalse(RideDeleteState.Deleting.canConfirm)
        assertFalse(RideDeleteState.Done.canConfirm)
        assertFalse(RideDeleteState.Deleting.closeOnly)
        assertFalse(RideDeleteState.Done.closeOnly)
    }

    @Test
    fun aNotEmptyFolderCanOnlyBeClosed() {
        val state = RideDeleteState.NotEmpty(savedRides = 2, recording = false)

        assertFalse(state.canConfirm)
        assertTrue(state.closeOnly)
    }

    @Test
    fun retryableFailuresCanBeConfirmedAgain() {
        listOf(RideDeleteError.Rejected, RideDeleteError.Unexpected).forEach { error ->
            val state = failed(error)

            assertTrue(error.canRetry)
            assertTrue(state.canConfirm)
            assertFalse(state.closeOnly)
        }
    }

    @Test
    fun definitiveFailuresCanOnlyBeClosed() {
        listOf(RideDeleteError.Gone, RideDeleteError.SystemFolder, RideDeleteError.InUseByRecording).forEach { error ->
            val state = failed(error)

            assertFalse(error.canRetry)
            assertFalse(state.canConfirm)
            assertTrue(state.closeOnly)
        }
    }

    // --- Request ---

    @Test
    fun aRideRequestHasNoNameAndNoKeptReadingByDefault() {
        val request = RideDeleteRequest(token = "t1", kind = RideDeleteKind.Ride, targetId = "r1")

        assertEquals("", request.name)
        assertFalse(request.readingKept)
    }

    @Test
    fun aRequestKeepsWhatItWasOpenedWith() {
        val request = RideDeleteRequest(
            token = "t2",
            kind = RideDeleteKind.Favorite,
            targetId = "v1",
            name = "Colline",
        )

        assertEquals(RideDeleteKind.Favorite, request.kind)
        assertEquals("v1", request.targetId)
        assertEquals("Colline", request.name)
    }
}
