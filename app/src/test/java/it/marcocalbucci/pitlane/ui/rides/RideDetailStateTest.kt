package it.marcocalbucci.pitlane.ui.rides

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RideDetailStateTest {

    private val system = testFolder("f-sys", "Senza cartella", isSystem = true)
    private val alpine = testFolder("f-alp", "Alpi")
    private val folders = listOf(system, alpine)

    private val colline = testFavorite("v1", "Colline")
    private val lago = testFavorite("v2", "Giro del lago")
    private val favorites = listOf(colline, lago)

    private fun content(state: RideDetailUiState): RideDetailUiState.Content {
        assertTrue("expected Content but was $state", state is RideDetailUiState.Content)
        return state as RideDetailUiState.Content
    }

    @Test
    fun anUnknownRideIsNotFound() {
        val state = RideDetailLogic.build(
            rideId = "r-gone",
            rides = listOf(testRide("r1"), testRide("r2")),
            folders = folders,
            favorites = favorites,
        )

        assertEquals(RideDetailUiState.NotFound, state)
    }

    @Test
    fun noRidesAtAllIsNotFound() {
        val state = RideDetailLogic.build("r1", rides = emptyList(), folders = folders, favorites = favorites)

        assertEquals(RideDetailUiState.NotFound, state)
    }

    @Test
    fun theRideIsPickedById() {
        val wanted = testRide("r2", rideFolderId = "f-alp", favoriteRouteId = "v1")

        val shown = content(
            RideDetailLogic.build(
                rideId = "r2",
                rides = listOf(testRide("r1"), wanted, testRide("r3")),
                folders = folders,
                favorites = favorites,
            ),
        )

        assertSame(wanted, shown.ride)
    }

    @Test
    fun theFolderAndFavoriteNamesAreResolved() {
        val shown = content(
            RideDetailLogic.build(
                rideId = "r1",
                rides = listOf(testRide("r1", rideFolderId = "f-alp", favoriteRouteId = "v2")),
                folders = folders,
                favorites = favorites,
            ),
        )

        assertEquals("Alpi", shown.folderName)
        assertEquals("Giro del lago", shown.favoriteName)
    }

    @Test
    fun aRideWithoutFavoriteHasNoFavoriteName() {
        val shown = content(
            RideDetailLogic.build(
                rideId = "r1",
                rides = listOf(testRide("r1", favoriteRouteId = null)),
                folders = folders,
                favorites = favorites,
            ),
        )

        assertNull(shown.favoriteName)
    }

    @Test
    fun aFavoriteThatNoLongerExistsHasNoFavoriteName() {
        val shown = content(
            RideDetailLogic.build(
                rideId = "r1",
                rides = listOf(testRide("r1", favoriteRouteId = "v-gone")),
                folders = folders,
                favorites = favorites,
            ),
        )

        assertNull(shown.favoriteName)
    }

    @Test
    fun aFolderThatIsNotLiveHasAnEmptyName() {
        val shown = content(
            RideDetailLogic.build(
                rideId = "r1",
                rides = listOf(testRide("r1", rideFolderId = "f-gone")),
                folders = folders,
                favorites = favorites,
            ),
        )

        assertEquals("", shown.folderName)
    }

    @Test
    fun theListsForTheChoicePanelsAreHandedOverUntouched() {
        val shown = content(
            RideDetailLogic.build(
                rideId = "r1",
                rides = listOf(testRide("r1")),
                folders = folders,
                favorites = favorites,
            ),
        )

        assertEquals(folders, shown.folders)
        assertEquals(favorites, shown.favorites)
    }

    @Test
    fun theNotesAndTheKeptReadingTravelWithTheRide() {
        val shown = content(
            RideDetailLogic.build(
                rideId = "r1",
                rides = listOf(testRide("r1", odometerReadingId = "reading-1", notes = "Strada chiusa")),
                folders = folders,
                favorites = favorites,
            ),
        )

        assertEquals("Strada chiusa", shown.ride.notes)
        assertEquals("reading-1", shown.ride.odometerReadingId)
    }

    @Test
    fun aDeletedRideBecomesNotFoundOnTheNextBuild() {
        val before = RideDetailLogic.build("r1", listOf(testRide("r1")), folders, favorites)
        val after = RideDetailLogic.build("r1", emptyList(), folders, favorites)

        assertTrue(before is RideDetailUiState.Content)
        assertEquals(RideDetailUiState.NotFound, after)
    }
}
