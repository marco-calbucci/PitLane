package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.fakes.FakeMotorcycleRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeRideFolderRepository
import it.marcocalbucci.pitlane.domain.fakes.FakeRideRepository
import it.marcocalbucci.pitlane.domain.fakes.FixedTimeProvider
import it.marcocalbucci.pitlane.domain.fakes.SequentialIdGenerator
import it.marcocalbucci.pitlane.domain.fakes.TEST_NOW
import it.marcocalbucci.pitlane.domain.fakes.testMotorcycle
import it.marcocalbucci.pitlane.domain.fakes.testRecordingRide
import it.marcocalbucci.pitlane.domain.fakes.testRideFolder
import it.marcocalbucci.pitlane.domain.fakes.testSavedRide
import it.marcocalbucci.pitlane.domain.model.RideFolder
import it.marcocalbucci.pitlane.domain.rules.RideFolderError
import it.marcocalbucci.pitlane.domain.rules.RideFolderValidator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CreateRideFolderTest {
    private val time = FixedTimeProvider()
    private val motorcycles = FakeMotorcycleRepository(listOf(testMotorcycle("moto-1")))
    private val folders = FakeRideFolderRepository(listOf(testRideFolder("rf-sys", isSystem = true)))

    private fun create() = CreateRideFolder(motorcycles, folders, SequentialIdGenerator("rf"), time)

    @Test
    fun createsAUserFolderWithTheTrimmedName() = runBlocking {
        val result = create()("moto-1", "  Passi appenninici  ")

        val expected = RideFolder("rf-1", "moto-1", "Passi appenninici", isSystem = false, createdAt = TEST_NOW)
        assertEquals(SaveRideFolderResult.Saved(expected), result)
        assertEquals(expected, folders.find("rf-1"))
        assertEquals(listOf("create:rf-1"), folders.writes)
    }

    @Test
    fun unknownMotorcycleComesBeforeTheName() = runBlocking {
        assertEquals(SaveRideFolderResult.MotorcycleNotFound, create()("moto-x", ""))
        assertEquals(emptyList<String>(), folders.writes)
    }

    @Test
    fun emptyNameIsInvalid() = runBlocking {
        assertEquals(SaveRideFolderResult.Invalid(listOf(RideFolderError.NameEmpty)), create()("moto-1", "   "))
        assertEquals(emptyList<String>(), folders.writes)
    }

    @Test
    fun nameLimitCountsTheTrimmedText() = runBlocking {
        val tooLong = create()("moto-1", "a".repeat(RideFolderValidator.NAME_MAX_LENGTH + 1))
        assertEquals(SaveRideFolderResult.Invalid(listOf(RideFolderError.NameTooLong)), tooLong)

        val ok = create()("moto-1", " " + "a".repeat(RideFolderValidator.NAME_MAX_LENGTH) + " ")
        assertEquals(true, ok is SaveRideFolderResult.Saved)
    }

    @Test
    fun duplicateNamesAreAllowed() = runBlocking {
        val first = create()("moto-1", "Giri")
        val second = create()("moto-1", "Giri")

        assertEquals(true, first is SaveRideFolderResult.Saved)
        assertEquals(true, second is SaveRideFolderResult.Saved)
        assertEquals(3, folders.all.size)
    }

    @Test
    fun rejectedWriteIsReported() = runBlocking {
        folders.rejectWrites = true

        assertEquals(SaveRideFolderResult.Rejected, create()("moto-1", "Giri"))
        assertNull(folders.find("rf-1"))
    }
}

class RenameRideFolderTest {
    private val time = FixedTimeProvider()
    private val folders = FakeRideFolderRepository(
        listOf(
            testRideFolder("rf-sys", name = "Senza cartella", isSystem = true),
            testRideFolder("rf-1", name = "Costa"),
        ),
    )

    private fun rename() = RenameRideFolder(folders, time)

    @Test
    fun renamesWithTheTrimmedName() = runBlocking {
        val result = rename()("rf-1", "  Costiera  ")

        assertEquals(SaveRideFolderResult.Saved(testRideFolder("rf-1", name = "Costiera")), result)
        assertEquals("Costiera", folders.find("rf-1")?.name)
        assertEquals(listOf("rename:rf-1"), folders.writes)
    }

    @Test
    fun theSystemFolderCanBeRenamed() = runBlocking {
        val result = rename()("rf-sys", "Giri vari")

        val saved = result as SaveRideFolderResult.Saved
        assertEquals("Giri vari", saved.folder.name)
        assertEquals(true, saved.folder.isSystem)
        assertEquals("Giri vari", folders.find("rf-sys")?.name)
        assertEquals(listOf("rename:rf-sys"), folders.writes)
    }

    @Test
    fun unchangedNameWritesNothing() = runBlocking {
        val result = rename()("rf-1", " Costa ")

        assertEquals(SaveRideFolderResult.Saved(testRideFolder("rf-1", name = "Costa")), result)
        assertEquals(emptyList<String>(), folders.writes)
    }

    @Test
    fun unknownFolderComesBeforeTheName() = runBlocking {
        assertEquals(SaveRideFolderResult.RideFolderNotFound, rename()("rf-x", ""))
        assertEquals(emptyList<String>(), folders.writes)
    }

    @Test
    fun invalidNameWritesNothing() = runBlocking {
        assertEquals(SaveRideFolderResult.Invalid(listOf(RideFolderError.NameEmpty)), rename()("rf-1", " "))
        assertEquals(
            SaveRideFolderResult.Invalid(listOf(RideFolderError.NameTooLong)),
            rename()("rf-1", "a".repeat(81)),
        )
        assertEquals("Costa", folders.find("rf-1")?.name)
        assertEquals(emptyList<String>(), folders.writes)
    }

    @Test
    fun rejectedWriteIsReported() = runBlocking {
        folders.rejectWrites = true

        assertEquals(SaveRideFolderResult.Rejected, rename()("rf-1", "Costiera"))
        assertEquals("Costa", folders.find("rf-1")?.name)
    }
}

class DeleteRideFolderTest {
    private val time = FixedTimeProvider()
    private val folders = FakeRideFolderRepository(
        listOf(
            testRideFolder("rf-sys", isSystem = true),
            testRideFolder("rf-1"),
            testRideFolder("rf-2"),
        ),
    )

    private fun delete(rides: FakeRideRepository = FakeRideRepository()) = DeleteRideFolder(folders, rides, time)

    @Test
    fun deletesAnEmptyFolder() = runBlocking {
        assertEquals(DeleteRideFolderResult.Deleted, delete()("rf-1"))

        assertNull(folders.find("rf-1"))
        assertEquals(listOf("delete:rf-1"), folders.writes)
    }

    @Test
    fun ridesOfOtherFoldersDoNotBlock() = runBlocking {
        val rides = FakeRideRepository(listOf(testSavedRide("ride-1", rideFolderId = "rf-2")))

        assertEquals(DeleteRideFolderResult.Deleted, delete(rides)("rf-1"))
        assertNotNull(folders.find("rf-2"))
    }

    @Test
    fun unknownFolder() = runBlocking {
        assertEquals(DeleteRideFolderResult.RideFolderNotFound, delete()("rf-x"))
        assertEquals(emptyList<String>(), folders.writes)
    }

    @Test
    fun theSystemFolderIsNeverDeleted() = runBlocking {
        assertEquals(DeleteRideFolderResult.NotAllowed, delete()("rf-sys"))
        assertNotNull(folders.find("rf-sys"))
        assertEquals(emptyList<String>(), folders.writes)
    }

    @Test
    fun theSystemFolderIsNotAllowedEvenWhenItHoldsRides() = runBlocking {
        val rides = FakeRideRepository(listOf(testSavedRide("ride-1", rideFolderId = "rf-sys")))

        assertEquals(DeleteRideFolderResult.NotAllowed, delete(rides)("rf-sys"))
    }

    @Test
    fun savedRidesBlockAndAreCounted() = runBlocking {
        val rides = FakeRideRepository(
            listOf(
                testSavedRide("ride-1", rideFolderId = "rf-1"),
                testSavedRide("ride-2", rideFolderId = "rf-1"),
                testSavedRide("ride-3", rideFolderId = "rf-2"),
            ),
        )

        assertEquals(DeleteRideFolderResult.NotEmpty(savedRides = 2, recording = false), delete(rides)("rf-1"))
        assertNotNull(folders.find("rf-1"))
        assertEquals(emptyList<String>(), folders.writes)
    }

    @Test
    fun theRecordingRideBlocksToo() = runBlocking {
        val rides = FakeRideRepository(listOf(testRecordingRide("ride-1", rideFolderId = "rf-1")))

        assertEquals(DeleteRideFolderResult.NotEmpty(savedRides = 0, recording = true), delete(rides)("rf-1"))
        assertEquals(emptyList<String>(), folders.writes)
    }

    @Test
    fun savedAndRecordingRidesAreBothReported() = runBlocking {
        val rides = FakeRideRepository(
            listOf(
                testSavedRide("ride-1", rideFolderId = "rf-1"),
                testRecordingRide("ride-2", rideFolderId = "rf-1"),
            ),
        )

        assertEquals(DeleteRideFolderResult.NotEmpty(savedRides = 1, recording = true), delete(rides)("rf-1"))
    }

    @Test
    fun rejectedWriteIsReported() = runBlocking {
        folders.rejectWrites = true

        assertEquals(DeleteRideFolderResult.Rejected, delete()("rf-1"))
        assertNotNull(folders.find("rf-1"))
    }
}
