package it.marcocalbucci.pitlane.data.repository

import it.marcocalbucci.pitlane.data.db.Fx
import it.marcocalbucci.pitlane.data.db.TestDatabase
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.model.RideOdometerOutcome
import it.marcocalbucci.pitlane.domain.model.RidePoint
import it.marcocalbucci.pitlane.domain.model.RideSummary
import it.marcocalbucci.pitlane.domain.model.SavedRide
import java.time.Instant
import java.time.LocalDate
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RideRepositoryTest {
    private lateinit var t: TestDatabase
    private lateinit var repo: SqlDelightRideRepository

    private val start = Instant.parse("2026-12-01T10:00:00Z")
    private val end = Instant.parse("2026-12-01T10:30:00Z")
    private val now = Instant.parse("2026-12-01T11:00:00.500Z")
    private val date = LocalDate.parse("2026-12-01")

    @Before
    fun setUp() {
        t = TestDatabase.create()
        t.seedBase()
        repo = SqlDelightRideRepository(t.db, EmptyCoroutineContext)
    }

    @After
    fun tearDown() {
        t.close()
    }

    private fun recording(
        id: String = "r1",
        motorcycleId: String = "m1",
        folderId: String = "rf1",
        favoriteId: String? = null,
        updateOdometer: Boolean = false,
    ) = RecordingRide(id, motorcycleId, folderId, favoriteId, start, date, updateOdometer, start)

    private fun point(seq: Int) = RidePoint(seq, seq * 3_000L, 44.0 + seq * 0.0003, 12.0, null, null, 5.0)

    private val summary = RideSummary(distanceM = 1_000, totalS = 60, movingS = 50, elevationGainM = 3, pointCount = 2, maxSpeedMps = 10.0)

    private fun reading(id: String = "o-gps", motorcycleId: String = "m1") = OdometerReading(
        id = id,
        motorcycleId = motorcycleId,
        readingDate = date,
        kmM = 2_000,
        hoursS = null,
        notes = null,
        source = ReadingSource.Gps,
        createdAt = Instant.parse("2020-01-01T00:00:00Z"),
    )

    private fun count(sql: String): Long = t.scalar(sql) ?: -1L

    private fun startAndAddPoints(updateOdometer: Boolean = false) = runBlocking {
        assertTrue(repo.startRecording(recording(updateOdometer = updateOdometer), now))
        assertTrue(repo.appendPoints("r1", listOf(point(0), point(1))))
    }

    private fun secondMotorcycle() {
        t.execAll(Fx.motorcycle(id = "'m2'"), Fx.rideFolder(id = "'rf2'", motorcycleId = "'m2'"))
    }

    // ---- recording ------------------------------------------------------------------------

    @Test
    fun startRecordingWritesARecordingRowWithoutSummary() {
        runBlocking {
            assertTrue(repo.startRecording(recording(updateOdometer = true), now))

            val found = repo.findRecording()
            assertEquals("r1", found?.id)
            assertEquals(true, found?.updateOdometer)
            assertEquals(date, found?.rideDate)
            assertEquals("recording", t.scalarText("SELECT status FROM ride WHERE id = 'r1'"))
            assertEquals(1L, count("SELECT count(*) FROM ride WHERE distance_m IS NULL AND ended_at IS NULL"))
            assertEquals("2026-12-01T10:00:00.000Z", t.scalarText("SELECT created_at FROM ride WHERE id = 'r1'"))
            assertEquals("2026-12-01T11:00:00.500Z", t.scalarText("SELECT updated_at FROM ride WHERE id = 'r1'"))
        }
    }

    @Test
    fun startRecordingIsRefusedWhileAnotherRideIsRecording() {
        runBlocking {
            assertTrue(repo.startRecording(recording(id = "r1"), now))
            assertFalse(repo.startRecording(recording(id = "r2"), now))
            assertEquals(1L, count("SELECT count(*) FROM ride"))
        }
    }

    @Test
    fun startRecordingIsRefusedWhenMotorcycleFolderOrFavoriteAreNotLive() {
        runBlocking {
            secondMotorcycle()
            t.exec(Fx.favorite())

            assertFalse("unknown motorcycle", repo.startRecording(recording(motorcycleId = "nope"), now))
            assertFalse("folder of another motorcycle", repo.startRecording(recording(folderId = "rf2"), now))
            assertFalse("unknown favorite", repo.startRecording(recording(favoriteId = "nope"), now))
            t.exec("UPDATE favorite_route SET deleted_at = ${Fx.TS} WHERE id = 'fav1'")
            assertFalse("deleted favorite", repo.startRecording(recording(favoriteId = "fav1"), now))
            t.exec("UPDATE ride_folder SET deleted_at = ${Fx.TS} WHERE id = 'rf1'")
            assertFalse("deleted folder", repo.startRecording(recording(), now))
            t.exec("UPDATE motorcycle SET deleted_at = ${Fx.TS} WHERE id = 'm2'")
            assertFalse("deleted motorcycle", repo.startRecording(recording(motorcycleId = "m2", folderId = "rf2"), now))

            assertEquals(0L, count("SELECT count(*) FROM ride"))
        }
    }

    @Test
    fun appendedPointsAreReadBackInSeqOrder() {
        runBlocking {
            startAndAddPoints()
            assertTrue(repo.appendPoints("r1", listOf(point(2))))

            assertEquals(listOf(0, 1, 2), repo.listPoints("r1").map { it.seq })
            assertEquals(3, repo.countPoints("r1"))
            assertEquals(2, repo.lastPoint("r1")?.seq)
            assertNull(repo.lastPoint("nope"))
        }
    }

    @Test
    fun appendPointsRefusesARideThatIsNotRecording() {
        runBlocking {
            t.exec(Fx.ride(id = "'saved'"))
            assertFalse(repo.appendPoints("saved", listOf(point(0))))
            assertFalse(repo.appendPoints("missing", listOf(point(0))))
            assertEquals(0L, count("SELECT count(*) FROM ride_point"))
        }
    }

    @Test
    fun aBatchWithADuplicateSeqIsRolledBackEntirely() {
        runBlocking {
            startAndAddPoints()

            val failed = runCatching { repo.appendPoints("r1", listOf(point(2), point(1))) }.isFailure

            assertTrue(failed)
            assertEquals(2, repo.countPoints("r1"))
        }
    }

    @Test
    fun discardRecordingRemovesThePointsThenTheRide() {
        runBlocking {
            startAndAddPoints()

            assertTrue(repo.discardRecording("r1"))

            assertEquals(0L, count("SELECT count(*) FROM ride"))
            assertEquals(0L, count("SELECT count(*) FROM ride_point"))
            assertFalse(repo.discardRecording("r1"))
        }
    }

    @Test
    fun discardRecordingRefusesASavedRide() {
        runBlocking {
            t.exec(Fx.ride(id = "'saved'"))
            assertFalse(repo.discardRecording("saved"))
            assertEquals(1L, count("SELECT count(*) FROM ride"))
        }
    }

    // ---- finishRecording ------------------------------------------------------------------

    @Test
    fun finishWithOffSavesTheRideWithoutAReading() {
        runBlocking {
            startAndAddPoints(updateOdometer = true)

            assertTrue(repo.finishRecording("r1", end, summary, RideOdometerOutcome.Off, now))

            val saved = repo.find("r1") as SavedRide
            assertEquals(end, saved.endedAt)
            assertEquals(summary, saved.summary)
            assertNull(saved.odometerReadingId)
            assertEquals(0L, count("SELECT count(*) FROM odometer_reading"))
            assertNull(repo.findRecording())
        }
    }

    @Test
    fun finishWithAReadingWritesRideReadingAndLinkTogether() {
        runBlocking {
            startAndAddPoints(updateOdometer = true)

            assertTrue(repo.finishRecording("r1", end, summary, RideOdometerOutcome.Reading(reading()), now))

            val saved = repo.find("r1") as SavedRide
            assertEquals("o-gps", saved.odometerReadingId)
            assertEquals("gps", t.scalarText("SELECT source FROM odometer_reading WHERE id = 'o-gps'"))
            assertEquals(2_000L, t.scalar("SELECT km_m FROM odometer_reading WHERE id = 'o-gps'"))
            assertNull(t.scalar("SELECT hours_s FROM odometer_reading WHERE id = 'o-gps'"))
            // The creation time is the one of the save, not the one carried by the reading.
            assertEquals("2026-12-01T11:00:00.500Z", t.scalarText("SELECT created_at FROM odometer_reading WHERE id = 'o-gps'"))
            assertEquals("2026-12-01T11:00:00.500Z", t.scalarText("SELECT updated_at FROM ride WHERE id = 'r1'"))
        }
    }

    @Test
    fun finishIsRefusedAndWritesNothingWhenTheChecksFail() {
        runBlocking {
            secondMotorcycle()
            assertTrue(repo.startRecording(recording(updateOdometer = true), now))
            assertFalse("no points", repo.finishRecording("r1", end, summary, RideOdometerOutcome.Off, now))
            assertTrue(repo.appendPoints("r1", listOf(point(0))))
            assertFalse("ended before start", repo.finishRecording("r1", start.minusSeconds(1), summary, RideOdometerOutcome.Off, now))
            assertFalse(
                "reading of another motorcycle",
                repo.finishRecording("r1", end, summary, RideOdometerOutcome.Reading(reading(motorcycleId = "m2")), now),
            )
            assertFalse("unknown ride", repo.finishRecording("nope", end, summary, RideOdometerOutcome.Off, now))

            assertEquals("recording", t.scalarText("SELECT status FROM ride WHERE id = 'r1'"))
            assertEquals(0L, count("SELECT count(*) FROM odometer_reading"))
        }
    }

    @Test
    fun finishWithAReadingIsRefusedWhenTheRideDoesNotUpdateTheOdometer() {
        runBlocking {
            startAndAddPoints(updateOdometer = false)

            assertFalse(repo.finishRecording("r1", end, summary, RideOdometerOutcome.Reading(reading()), now))

            assertEquals("recording", t.scalarText("SELECT status FROM ride WHERE id = 'r1'"))
            assertEquals(0L, count("SELECT count(*) FROM odometer_reading"))
        }
    }

    @Test
    fun aSavedRideCannotBeFinishedAgain() {
        runBlocking {
            startAndAddPoints()
            assertTrue(repo.finishRecording("r1", end, summary, RideOdometerOutcome.Off, now))
            assertFalse(repo.finishRecording("r1", end, summary, RideOdometerOutcome.Off, now))
        }
    }

    @Test
    fun finishIsAtomicWhenTheReadingInsertFails() {
        runBlocking {
            startAndAddPoints(updateOdometer = true)
            t.exec(Fx.odometer(id = "'o-gps'"))

            val failed = runCatching {
                repo.finishRecording("r1", end, summary, RideOdometerOutcome.Reading(reading()), now)
            }.isFailure

            assertTrue(failed)
            assertEquals("recording", t.scalarText("SELECT status FROM ride WHERE id = 'r1'"))
            assertEquals(1L, count("SELECT count(*) FROM odometer_reading"))
        }
    }

    // ---- reads ----------------------------------------------------------------------------

    private fun seedSavedRides() {
        t.execAll(
            Fx.favorite(),
            Fx.ride(id = "'r-old'", startedAt = "'2026-11-30T08:00:00.000Z'", favoriteRouteId = "'fav1'"),
            Fx.ride(id = "'r-new'", startedAt = "'2026-11-30T09:00:00.000Z'", favoriteRouteId = "'fav1'"),
            Fx.ride(id = "'r-gone'", startedAt = "'2026-11-30T10:00:00.000Z'", deletedAt = Fx.TS),
        )
    }

    @Test
    fun listsAreNewestFirstAndSkipDeletedAndRecordingRides() {
        runBlocking {
            seedSavedRides()
            assertTrue(repo.startRecording(recording(id = "r-live"), now))

            assertEquals(listOf("r-new", "r-old"), repo.observeSaved("m1").first().map { it.id })
            assertEquals(listOf("r-new", "r-old"), repo.observeSavedByFolder("rf1").first().map { it.id })
            assertEquals(listOf("r-new", "r-old"), repo.observeSavedByFavorite("fav1").first().map { it.id })
            assertEquals(emptyList<String>(), repo.observeSaved("m-other").first().map { it.id })
        }
    }

    @Test
    fun findHidesDeletedRidesAndShowsTheRecordingOne() {
        runBlocking {
            seedSavedRides()
            assertTrue(repo.startRecording(recording(id = "r-live"), now))

            assertNull(repo.find("r-gone"))
            assertNull(repo.find("nope"))
            assertTrue(repo.find("r-old") is SavedRide)
            assertTrue(repo.find("r-live") is RecordingRide)
            assertEquals("r-live", repo.findRecording()?.id)
        }
    }

    @Test
    fun theReferenceRideIsTheFirstLiveSavedOneOfTheFavorite() {
        runBlocking {
            seedSavedRides()

            assertEquals("r-old", repo.findReferenceRide("fav1")?.id)
            t.exec("UPDATE ride SET deleted_at = ${Fx.TS} WHERE id = 'r-old'")
            assertEquals("r-new", repo.findReferenceRide("fav1")?.id)
            assertNull(repo.findReferenceRide("nope"))
        }
    }

    // ---- changes to a saved ride ----------------------------------------------------------

    @Test
    fun notesFolderAndFavoriteOfASavedRideCanBeChanged() {
        runBlocking {
            t.execAll(Fx.ride(), Fx.rideFolder(id = "'rf2'", name = "'Pista'"), Fx.favorite())

            assertTrue(repo.updateNotes("r1", "bel giro", now))
            assertTrue(repo.moveToFolder("r1", "rf2", now))
            assertTrue(repo.setFavorite("r1", "fav1", now))
            val saved = repo.find("r1") as SavedRide
            assertEquals("bel giro", saved.notes)
            assertEquals("rf2", saved.rideFolderId)
            assertEquals("fav1", saved.favoriteRouteId)

            assertTrue(repo.updateNotes("r1", null, now))
            assertTrue(repo.setFavorite("r1", null, now))
            val cleared = repo.find("r1") as SavedRide
            assertNull(cleared.notes)
            assertNull(cleared.favoriteRouteId)
            assertEquals("2026-12-01T11:00:00.500Z", t.scalarText("SELECT updated_at FROM ride WHERE id = 'r1'"))
        }
    }

    @Test
    fun changesAreRefusedWhenTargetsAreNotValid() {
        runBlocking {
            secondMotorcycle()
            t.execAll(Fx.ride(), Fx.favorite())
            t.exec("UPDATE favorite_route SET deleted_at = ${Fx.TS} WHERE id = 'fav1'")

            assertFalse("folder of another motorcycle", repo.moveToFolder("r1", "rf2", now))
            assertFalse("unknown folder", repo.moveToFolder("r1", "nope", now))
            assertFalse("deleted favorite", repo.setFavorite("r1", "fav1", now))
            assertFalse("unknown favorite", repo.setFavorite("r1", "nope", now))
            assertEquals("rf1", (repo.find("r1") as SavedRide).rideFolderId)
        }
    }

    @Test
    fun changesAreRefusedForRecordingMissingOrDeletedRides() {
        runBlocking {
            t.exec(Fx.ride(id = "'gone'", deletedAt = Fx.TS))
            assertTrue(repo.startRecording(recording(id = "live"), now))

            for (id in listOf("live", "gone", "nope")) {
                assertFalse(repo.updateNotes(id, "x", now))
                assertFalse(repo.moveToFolder(id, "rf1", now))
                assertFalse(repo.setFavorite(id, null, now))
                assertFalse(repo.softDelete(id, now))
            }
            assertEquals("recording", t.scalarText("SELECT status FROM ride WHERE id = 'live'"))
        }
    }

    @Test
    fun softDeleteKeepsThePointsAndTheOdometerReading() {
        runBlocking {
            startAndAddPoints(updateOdometer = true)
            assertTrue(repo.finishRecording("r1", end, summary, RideOdometerOutcome.Reading(reading()), now))

            assertTrue(repo.softDelete("r1", now.plusSeconds(60)))

            assertNull(repo.find("r1"))
            assertEquals("2026-12-01T11:01:00.500Z", t.scalarText("SELECT deleted_at FROM ride WHERE id = 'r1'"))
            assertEquals(2L, count("SELECT count(*) FROM ride_point"))
            assertEquals(1L, count("SELECT count(*) FROM odometer_reading WHERE id = 'o-gps' AND deleted_at IS NULL"))
            assertFalse(repo.softDelete("r1", now))
        }
    }
}
