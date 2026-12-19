package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeFavoriteRouteRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeRideFolderRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeRideRepository
import it.marcocalbucci.pitlane.domain.fakes.FixedTimeProvider
import it.marcocalbucci.pitlane.domain.fakes.testFavorite
import it.marcocalbucci.pitlane.domain.fakes.testRecordingRide
import it.marcocalbucci.pitlane.domain.fakes.testRideFolder
import it.marcocalbucci.pitlane.domain.fakes.testSavedRide
import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.model.SavedRide
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateRideNotesTest {
    private val time = FixedTimeProvider()
    private val rides = FakeRideRepository(
        listOf(
            testSavedRide("ride-1"),
            testSavedRide("ride-2").copy(notes = "Strada chiusa a Sogliano"),
            testRecordingRide("ride-rec"),
        ),
    )

    private fun update() = UpdateRideNotes(rides, time)

    private suspend fun notesOf(id: String) = (rides.find(id) as SavedRide).notes

    @Test
    fun storesTheTrimmedNotesKeepingInnerLineBreaks() = runBlocking {
        val result = update()("ride-1", "  Prima riga\nSeconda riga  ")

        assertEquals("Prima riga\nSeconda riga", (result as ChangeSavedRideResult.Saved).ride.notes)
        assertEquals("Prima riga\nSeconda riga", notesOf("ride-1"))
        assertEquals(listOf("notes:ride-1"), rides.writes)
    }

    @Test
    fun blankNotesClearThem() = runBlocking {
        val result = update()("ride-2", "   \n ")

        assertNull((result as ChangeSavedRideResult.Saved).ride.notes)
        assertNull(notesOf("ride-2"))
        assertEquals(listOf("notes:ride-2"), rides.writes)
    }

    @Test
    fun nullNotesClearThem() = runBlocking {
        update()("ride-2", null)

        assertNull(notesOf("ride-2"))
    }

    @Test
    fun unchangedNotesWriteNothing() = runBlocking {
        val result = update()("ride-2", "  Strada chiusa a Sogliano ")

        assertEquals(true, result is ChangeSavedRideResult.Saved)
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun blankNotesOnARideWithoutNotesWriteNothing() = runBlocking {
        update()("ride-1", " ")

        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun unknownOrRecordingRideIsNotFound() = runBlocking {
        assertEquals(ChangeSavedRideResult.RideNotFound, update()("ride-x", "x"))
        assertEquals(ChangeSavedRideResult.RideNotFound, update()("ride-rec", "x"))
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun rejectedWriteIsReported() = runBlocking {
        rides.rejectWrites = true

        assertEquals(ChangeSavedRideResult.Rejected, update()("ride-1", "x"))
        assertNull(notesOf("ride-1"))
    }
}

class MoveRideToFolderTest {
    private val time = FixedTimeProvider()
    private val rides = FakeRideRepository(
        listOf(
            testSavedRide("ride-1", rideFolderId = "rf-sys"),
            testRecordingRide("ride-rec"),
        ),
    )
    private val folders = FakeRideFolderRepository(
        listOf(
            testRideFolder("rf-sys", isSystem = true),
            testRideFolder("rf-1"),
            testRideFolder("rf-other", motorcycleId = "moto-2"),
        ),
    )

    private fun move() = MoveRideToFolder(rides, folders, time)

    private suspend fun folderOf(id: String) = (rides.find(id) as SavedRide).rideFolderId

    @Test
    fun movesTheRide() = runBlocking {
        val result = move()("ride-1", "rf-1")

        assertEquals("rf-1", (result as ChangeSavedRideResult.Saved).ride.rideFolderId)
        assertEquals("rf-1", folderOf("ride-1"))
        assertEquals(listOf("move:ride-1"), rides.writes)
    }

    @Test
    fun canMoveBackToTheSystemFolder() = runBlocking {
        move()("ride-1", "rf-1")

        assertEquals(true, move()("ride-1", "rf-sys") is ChangeSavedRideResult.Saved)
        assertEquals("rf-sys", folderOf("ride-1"))
    }

    @Test
    fun aFolderOfAnotherMotorcycleIsNotFound() = runBlocking {
        assertEquals(ChangeSavedRideResult.RideFolderNotFound, move()("ride-1", "rf-other"))
        assertEquals("rf-sys", folderOf("ride-1"))
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun aMissingFolderIsNotFound() = runBlocking {
        assertEquals(ChangeSavedRideResult.RideFolderNotFound, move()("ride-1", "rf-x"))
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun theSameFolderWritesNothing() = runBlocking {
        val result = move()("ride-1", "rf-sys")

        assertEquals(true, result is ChangeSavedRideResult.Saved)
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun unknownOrRecordingRideComesBeforeTheFolder() = runBlocking {
        assertEquals(ChangeSavedRideResult.RideNotFound, move()("ride-x", "rf-x"))
        assertEquals(ChangeSavedRideResult.RideNotFound, move()("ride-rec", "rf-1"))
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun rejectedWriteIsReported() = runBlocking {
        rides.rejectWrites = true

        assertEquals(ChangeSavedRideResult.Rejected, move()("ride-1", "rf-1"))
        assertEquals("rf-sys", folderOf("ride-1"))
    }
}

class SetRideFavoriteTest {
    private val time = FixedTimeProvider()
    private val rides = FakeRideRepository(
        listOf(
            testSavedRide("ride-1"),
            testSavedRide("ride-2", favoriteRouteId = "fav-1"),
            testRecordingRide("ride-rec"),
        ),
    )
    private val favorites = FakeFavoriteRouteRepository(listOf(testFavorite("fav-1"), testFavorite("fav-2")), rides)

    private fun set() = SetRideFavorite(rides, favorites, time)

    private suspend fun favoriteOf(id: String) = (rides.find(id) as SavedRide).favoriteRouteId

    @Test
    fun assignsTheFavorite() = runBlocking {
        val result = set()("ride-1", "fav-1")

        assertEquals("fav-1", (result as ChangeSavedRideResult.Saved).ride.favoriteRouteId)
        assertEquals("fav-1", favoriteOf("ride-1"))
        assertEquals(listOf("favorite:ride-1"), rides.writes)
    }

    @Test
    fun replacesTheFavoriteTheRideHad() = runBlocking {
        set()("ride-2", "fav-2")

        assertEquals("fav-2", favoriteOf("ride-2"))
    }

    @Test
    fun nullClearsTheFavorite() = runBlocking {
        val result = set()("ride-2", null)

        assertNull((result as ChangeSavedRideResult.Saved).ride.favoriteRouteId)
        assertNull(favoriteOf("ride-2"))
        assertEquals(listOf("favorite:ride-2"), rides.writes)
    }

    @Test
    fun anUnknownFavoriteIsNotFound() = runBlocking {
        assertEquals(ChangeSavedRideResult.FavoriteRouteNotFound, set()("ride-1", "fav-x"))
        assertNull(favoriteOf("ride-1"))
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun theSameValueWritesNothing() = runBlocking {
        assertEquals(true, set()("ride-2", "fav-1") is ChangeSavedRideResult.Saved)
        assertEquals(true, set()("ride-1", null) is ChangeSavedRideResult.Saved)
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun unknownOrRecordingRideComesBeforeTheFavorite() = runBlocking {
        assertEquals(ChangeSavedRideResult.RideNotFound, set()("ride-x", "fav-x"))
        assertEquals(ChangeSavedRideResult.RideNotFound, set()("ride-rec", "fav-1"))
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun rejectedWriteIsReported() = runBlocking {
        rides.rejectWrites = true

        assertEquals(ChangeSavedRideResult.Rejected, set()("ride-1", "fav-1"))
        assertNull(favoriteOf("ride-1"))
    }
}

class DeleteRideTest {
    private val time = FixedTimeProvider()
    private val withReading = testSavedRide("ride-reading", updateOdometer = true)
        .copy(odometerReadingId = "reading-1")
    private val rides = FakeRideRepository(
        listOf(
            testSavedRide("ride-1"),
            withReading,
            testRecordingRide("ride-rec"),
        ),
    )

    private fun delete() = DeleteRide(rides, time)

    @Test
    fun deletesARideWithoutReading() = runBlocking {
        assertEquals(DeleteRideResult.Deleted(odometerReadingKept = false), delete()("ride-1"))

        assertNull(rides.find("ride-1"))
        assertEquals(listOf("delete:ride-1"), rides.writes)
    }

    @Test
    fun reportsThatTheOdometerReadingStays() = runBlocking {
        assertEquals(DeleteRideResult.Deleted(odometerReadingKept = true), delete()("ride-reading"))

        assertNull(rides.find("ride-reading"))
    }

    @Test
    fun unknownRide() = runBlocking {
        assertEquals(DeleteRideResult.RideNotFound, delete()("ride-x"))
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun aRecordingRideIsNotDeletedHere() = runBlocking {
        assertEquals(DeleteRideResult.RideNotFound, delete()("ride-rec"))

        assertEquals(true, rides.find("ride-rec") is RecordingRide)
        assertEquals(emptyList<String>(), rides.writes)
    }

    @Test
    fun rejectedWriteIsReported() = runBlocking {
        rides.rejectWrites = true

        assertEquals(DeleteRideResult.Rejected, delete()("ride-1"))
        assertEquals(true, rides.find("ride-1") is SavedRide)
    }
}
