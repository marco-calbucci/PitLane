package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeFavoriteRouteRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeRideRepository
import it.marcocalbucci.pitlane.domain.fakes.FixedTimeProvider
import it.marcocalbucci.pitlane.domain.fakes.SequentialIdGenerator
import it.marcocalbucci.pitlane.domain.fakes.TEST_NOW
import it.marcocalbucci.pitlane.domain.fakes.testFavorite
import it.marcocalbucci.pitlane.domain.fakes.testRecordingRide
import it.marcocalbucci.pitlane.domain.fakes.testSavedRide
import it.marcocalbucci.pitlane.domain.model.FavoriteRoute
import it.marcocalbucci.pitlane.domain.model.Ride
import it.marcocalbucci.pitlane.domain.model.SavedRide
import it.marcocalbucci.pitlane.domain.rules.FavoriteRouteError
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CreateFavoriteFromRideTest {
    private val time = FixedTimeProvider()

    private suspend fun savedRide(rideId: String = "ride-1") =
        rides.find(rideId) as SavedRide

    private val rides = FakeRideRepository(
        listOf(
            testSavedRide("ride-1"),
            testSavedRide("ride-old", favoriteRouteId = "fav-old"),
            testRecordingRide("ride-rec"),
        ),
    )
    private val favorites = FakeFavoriteRouteRepository(listOf(testFavorite("fav-old")), rides)

    private fun create() = CreateFavoriteFromRide(rides, favorites, SequentialIdGenerator("fav"), time)

    @Test
    fun createsTheFavoriteAndAssignsTheRide() = runBlocking {
        val result = create()("ride-1", "  Giro del lago  ")

        val expected = FavoriteRoute("fav-1", "Giro del lago", TEST_NOW)
        assertEquals(CreateFavoriteFromRideResult.Created(expected, previousFavoriteRouteId = null), result)
        assertEquals(expected, favorites.find("fav-1"))
        assertEquals("fav-1", savedRide("ride-1").favoriteRouteId)
        assertEquals(listOf("create:fav-1"), favorites.writes)
    }

    @Test
    fun replacesTheExistingFavoriteAndReportsIt() = runBlocking {
        val result = create()("ride-old", "Nuovo preferito")

        val created = result as CreateFavoriteFromRideResult.Created
        assertEquals("fav-old", created.previousFavoriteRouteId)
        assertEquals("fav-1", savedRide("ride-old").favoriteRouteId)
        // The previous favorite is not deleted, even if it is left without rides.
        assertNotNull(favorites.find("fav-old"))
        assertEquals(listOf("create:fav-1"), favorites.writes)
    }

    @Test
    fun unknownRide() = runBlocking {
        assertEquals(CreateFavoriteFromRideResult.RideNotFound, create()("ride-x", "Giro"))
        assertEquals(emptyList<String>(), favorites.writes)
    }

    @Test
    fun aRecordingRideCannotBecomeAFavorite() = runBlocking {
        assertEquals(CreateFavoriteFromRideResult.RideNotFound, create()("ride-rec", "Giro"))
        assertEquals(emptyList<String>(), favorites.writes)
    }

    @Test
    fun rideComesBeforeTheName() = runBlocking {
        assertEquals(CreateFavoriteFromRideResult.RideNotFound, create()("ride-x", ""))
    }

    @Test
    fun invalidNameWritesNothing() = runBlocking {
        assertEquals(
            CreateFavoriteFromRideResult.Invalid(listOf(FavoriteRouteError.NameEmpty)),
            create()("ride-1", "  "),
        )
        assertEquals(
            CreateFavoriteFromRideResult.Invalid(listOf(FavoriteRouteError.NameTooLong)),
            create()("ride-1", "a".repeat(81)),
        )
        assertNull(savedRide("ride-1").favoriteRouteId)
        assertEquals(emptyList<String>(), favorites.writes)
    }

    @Test
    fun duplicateNamesAreAllowed() = runBlocking {
        val first = create()("ride-1", "Giro")
        val second = create()("ride-old", "Giro")

        assertEquals(true, first is CreateFavoriteFromRideResult.Created)
        assertEquals(true, second is CreateFavoriteFromRideResult.Created)
    }

    @Test
    fun rejectedWriteIsReported() = runBlocking {
        favorites.rejectWrites = true

        assertEquals(CreateFavoriteFromRideResult.Rejected, create()("ride-old", "Giro"))
        assertEquals("fav-old", savedRide("ride-old").favoriteRouteId)
    }
}

class RenameFavoriteRouteTest {
    private val time = FixedTimeProvider()
    private val favorites = FakeFavoriteRouteRepository(listOf(testFavorite("fav-1", name = "Lago")))

    private fun rename() = RenameFavoriteRoute(favorites, time)

    @Test
    fun renamesWithTheTrimmedName() = runBlocking {
        val result = rename()("fav-1", "  Lago di Garda  ")

        assertEquals(RenameFavoriteRouteResult.Renamed(testFavorite("fav-1", name = "Lago di Garda")), result)
        assertEquals("Lago di Garda", favorites.find("fav-1")?.name)
        assertEquals(listOf("rename:fav-1"), favorites.writes)
    }

    @Test
    fun unchangedNameWritesNothing() = runBlocking {
        val result = rename()("fav-1", " Lago ")

        assertEquals(RenameFavoriteRouteResult.Renamed(testFavorite("fav-1", name = "Lago")), result)
        assertEquals(emptyList<String>(), favorites.writes)
    }

    @Test
    fun unknownFavoriteComesBeforeTheName() = runBlocking {
        assertEquals(RenameFavoriteRouteResult.FavoriteRouteNotFound, rename()("fav-x", ""))
        assertEquals(emptyList<String>(), favorites.writes)
    }

    @Test
    fun invalidNameWritesNothing() = runBlocking {
        assertEquals(
            RenameFavoriteRouteResult.Invalid(listOf(FavoriteRouteError.NameEmpty)),
            rename()("fav-1", ""),
        )
        assertEquals(
            RenameFavoriteRouteResult.Invalid(listOf(FavoriteRouteError.NameTooLong)),
            rename()("fav-1", "a".repeat(81)),
        )
        assertEquals("Lago", favorites.find("fav-1")?.name)
        assertEquals(emptyList<String>(), favorites.writes)
    }

    @Test
    fun rejectedWriteIsReported() = runBlocking {
        favorites.rejectWrites = true

        assertEquals(RenameFavoriteRouteResult.Rejected, rename()("fav-1", "Garda"))
        assertEquals("Lago", favorites.find("fav-1")?.name)
    }
}

class DeleteFavoriteRouteTest {
    private val time = FixedTimeProvider()

    private fun rides(vararg initial: Ride) =
        FakeRideRepository(initial.toList())

    @Test
    fun deletesTheFavoriteAndDetachesItsSavedRides() = runBlocking {
        val rides = rides(
            testSavedRide("ride-1", favoriteRouteId = "fav-1"),
            testSavedRide("ride-2", favoriteRouteId = "fav-2"),
        )
        val favorites = FakeFavoriteRouteRepository(listOf(testFavorite("fav-1"), testFavorite("fav-2")), rides)

        val result = DeleteFavoriteRoute(favorites, rides, time)("fav-1")

        assertEquals(DeleteFavoriteRouteResult.Deleted, result)
        assertNull(favorites.find("fav-1"))
        assertNotNull(favorites.find("fav-2"))
        assertNull((rides.find("ride-1") as SavedRide).favoriteRouteId)
        assertEquals("fav-2", (rides.find("ride-2") as SavedRide).favoriteRouteId)
        assertEquals(listOf("delete:fav-1"), favorites.writes)
    }

    @Test
    fun unknownFavorite() = runBlocking {
        val rides = rides()
        val favorites = FakeFavoriteRouteRepository(listOf(testFavorite("fav-1")), rides)

        assertEquals(DeleteFavoriteRouteResult.FavoriteRouteNotFound, DeleteFavoriteRoute(favorites, rides, time)("fav-x"))
        assertEquals(emptyList<String>(), favorites.writes)
    }

    @Test
    fun isBlockedWhileTheRecordingRideUsesIt() = runBlocking {
        val rides = rides(
            testRecordingRide("ride-rec", favoriteRouteId = "fav-1"),
            testSavedRide("ride-1", favoriteRouteId = "fav-1"),
        )
        val favorites = FakeFavoriteRouteRepository(listOf(testFavorite("fav-1")), rides)

        val result = DeleteFavoriteRoute(favorites, rides, time)("fav-1")

        assertEquals(DeleteFavoriteRouteResult.InUseByRecording, result)
        assertNotNull(favorites.find("fav-1"))
        assertEquals("fav-1", (rides.find("ride-1") as SavedRide).favoriteRouteId)
        assertEquals(emptyList<String>(), favorites.writes)
    }

    @Test
    fun aRecordingRideWithAnotherFavoriteOrNoneDoesNotBlock() = runBlocking {
        val withOther = rides(testRecordingRide("ride-rec", favoriteRouteId = "fav-2"))
        val favoritesA = FakeFavoriteRouteRepository(listOf(testFavorite("fav-1"), testFavorite("fav-2")), withOther)
        assertEquals(DeleteFavoriteRouteResult.Deleted, DeleteFavoriteRoute(favoritesA, withOther, time)("fav-1"))

        val withNone = rides(testRecordingRide("ride-rec"))
        val favoritesB = FakeFavoriteRouteRepository(listOf(testFavorite("fav-1")), withNone)
        assertEquals(DeleteFavoriteRouteResult.Deleted, DeleteFavoriteRoute(favoritesB, withNone, time)("fav-1"))
    }

    @Test
    fun anUnknownFavoriteIsReportedBeforeTheRecordingCheck() = runBlocking {
        val rides = rides(testRecordingRide("ride-rec", favoriteRouteId = "fav-x"))
        val favorites = FakeFavoriteRouteRepository(emptyList(), rides)

        assertEquals(DeleteFavoriteRouteResult.FavoriteRouteNotFound, DeleteFavoriteRoute(favorites, rides, time)("fav-x"))
    }

    @Test
    fun rejectedWriteIsReported() = runBlocking {
        val rides = rides(testSavedRide("ride-1", favoriteRouteId = "fav-1"))
        val favorites = FakeFavoriteRouteRepository(listOf(testFavorite("fav-1")), rides)
        favorites.rejectWrites = true

        assertEquals(DeleteFavoriteRouteResult.Rejected, DeleteFavoriteRoute(favorites, rides, time)("fav-1"))
        assertNotNull(favorites.find("fav-1"))
        assertEquals("fav-1", (rides.find("ride-1") as SavedRide).favoriteRouteId)
    }
}
