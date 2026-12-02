package it.marcocalbucci.pitlane.data.repository

import it.marcocalbucci.pitlane.data.db.Fx
import it.marcocalbucci.pitlane.data.db.TestDatabase
import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import java.time.Instant
import java.time.LocalDate
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** JDBC in-memory tests of [SqlDelightOdometerRepository] against the real schema. */
class OdometerRepositoryTest {
    private lateinit var t: TestDatabase
    private lateinit var repo: SqlDelightOdometerRepository

    @Before
    fun setUp() {
        t = TestDatabase.create()
        t.execAll(Fx.motorcycle(), Fx.motorcycle(id = "'m2'"))
        repo = SqlDelightOdometerRepository(t.db, EmptyCoroutineContext)
    }

    @After
    fun tearDown() {
        t.close()
    }

    private fun reading(
        id: String,
        date: String,
        kmM: Long,
        hoursS: Long? = null,
        createdAt: String = "2026-12-01T10:00:00Z",
        motorcycleId: String = "m1",
        source: ReadingSource = ReadingSource.Manual,
        notes: String? = null,
    ) = OdometerReading(
        id = id,
        motorcycleId = motorcycleId,
        readingDate = LocalDate.parse(date),
        kmM = kmM,
        hoursS = hoursS,
        notes = notes,
        source = source,
        createdAt = Instant.parse(createdAt),
    )

    private suspend fun liveIds(motorcycleId: String = "m1"): List<String> =
        repo.history(motorcycleId).map { it.id }

    @Test
    fun insertWritesTheReadingAndHistoryReadsItBack() = runBlocking {
        val r = reading(
            "r1",
            "2026-12-01",
            kmM = 12_345_678L, // not a whole km: the model does not limit GPS readings
            hoursS = 4_320L,
            createdAt = "2026-12-01T10:00:00.123Z",
            notes = "Tagliando",
        )

        repo.insert(r)

        assertEquals(listOf(r), repo.history("m1"))
        assertEquals("2026-12-01", t.scalarText("SELECT reading_date FROM odometer_reading WHERE id = 'r1'"))
        assertEquals("manual", t.scalarText("SELECT source FROM odometer_reading WHERE id = 'r1'"))
        assertEquals("2026-12-01T10:00:00.123Z", t.scalarText("SELECT created_at FROM odometer_reading WHERE id = 'r1'"))
        assertEquals("2026-12-01T10:00:00.123Z", t.scalarText("SELECT updated_at FROM odometer_reading WHERE id = 'r1'"))
        assertNull(t.scalarText("SELECT deleted_at FROM odometer_reading WHERE id = 'r1'"))
    }

    @Test
    fun gpsSourceRoundTrips() = runBlocking {
        val r = reading("g1", "2026-12-01", kmM = 5_000_500L, source = ReadingSource.Gps)
        repo.insert(r)
        assertEquals("gps", t.scalarText("SELECT source FROM odometer_reading WHERE id = 'g1'"))
        assertEquals(ReadingSource.Gps, repo.history("m1").single().source)
    }

    @Test
    fun historyIsInTheOfficialOrder() = runBlocking {
        repo.insert(reading("a", "2026-11-20", 1_000_000L))
        repo.insert(reading("b", "2026-12-01", 2_000_000L, createdAt = "2026-12-01T08:00:00Z"))
        repo.insert(reading("c", "2026-12-01", 2_100_000L, createdAt = "2026-12-01T09:00:00Z"))
        repo.insert(reading("d", "2026-12-01", 2_200_000L, createdAt = "2026-12-01T09:00:00Z"))

        // date DESC, created_at DESC, id DESC
        assertEquals(listOf("d", "c", "b", "a"), liveIds())
        assertEquals(listOf("d", "c", "b", "a"), repo.observeHistory("m1").first().map { it.id })
    }

    @Test
    fun historyIgnoresDeletedReadingsAndOtherMotorcycles() = runBlocking {
        repo.insert(reading("live", "2026-12-01", 1_000_000L))
        repo.insert(reading("gone", "2026-11-01", 900_000L))
        repo.insert(reading("other", "2026-12-01", 5L, motorcycleId = "m2"))
        t.exec("UPDATE odometer_reading SET deleted_at = '2026-12-02T08:00:00.000Z' WHERE id = 'gone'")

        assertEquals(listOf("live"), liveIds("m1"))
        assertEquals(listOf("other"), liveIds("m2"))
    }

    @Test
    fun insertForAMissingMotorcycleIsRejectedByTheForeignKey() = runBlocking {
        val failed = runCatching { repo.insert(reading("x", "2026-12-01", 1L, motorcycleId = "missing")) }.isFailure
        assertTrue(failed)
        assertEquals(0L, t.scalar("SELECT count(*) FROM odometer_reading"))
    }

    @Test
    fun currentIsEmptyWithoutReadings() = runBlocking {
        assertEquals(CurrentReadings.Empty, repo.observeCurrent("m1").first())
    }

    @Test
    fun currentKmAndHoursEachComeFromTheirOwnLatestReading() = runBlocking {
        repo.insert(reading("h-old", "2026-11-10", 1_000_000L, hoursS = 36_000L))
        repo.insert(reading("h-new", "2026-11-20", 1_200_000L, hoursS = 43_200L))
        repo.insert(reading("km-only", "2026-12-01", 1_500_000L))

        val current = repo.observeCurrent("m1").first()

        assertEquals("km-only", current.km?.id)
        assertEquals("h-new", current.hours?.id)
        assertEquals(43_200L, current.hours?.hoursS)
    }

    @Test
    fun aBackDatedReadingWithFewerKmDoesNotBecomeCurrent() = runBlocking {
        repo.insert(reading("today", "2026-12-01", 5_000_000L))
        repo.insert(reading("yesterday", "2026-11-30", 4_800_000L, createdAt = "2026-12-01T11:00:00Z"))

        assertEquals("today", repo.observeCurrent("m1").first().km?.id)
    }

    @Test
    fun currentEmitsAgainWhenAReadingIsInserted() = runBlocking {
        val emissions = async(Dispatchers.Unconfined) { repo.observeCurrent("m1").take(2).toList() }

        repo.insert(reading("r1", "2026-12-01", 5_000_000L))

        val list = withTimeout(5_000) { emissions.await() }
        assertEquals(CurrentReadings.Empty, list[0])
        assertEquals("r1", list[1].km?.id)
    }

    @Test
    fun overwriteDateReplacesEveryReadingOfThatDateOfAnySource() = runBlocking {
        repo.insert(reading("manual", "2026-12-01", 5_000_000L))
        repo.insert(reading("gps", "2026-12-01", 5_010_000L, source = ReadingSource.Gps))
        repo.insert(reading("other-day", "2026-11-25", 4_900_000L))
        repo.insert(reading("other-moto", "2026-12-01", 100L, motorcycleId = "m2"))

        repo.overwriteDate(reading("new", "2026-12-01", 5_200_000L, createdAt = "2026-12-02T08:00:00.250Z"))

        assertEquals(listOf("new", "other-day"), liveIds("m1"))
        assertEquals(listOf("other-moto"), liveIds("m2"))
        // The replaced readings are logically deleted with the time of the operation, not removed.
        assertEquals("2026-12-02T08:00:00.250Z", t.scalarText("SELECT deleted_at FROM odometer_reading WHERE id = 'manual'"))
        assertEquals("2026-12-02T08:00:00.250Z", t.scalarText("SELECT deleted_at FROM odometer_reading WHERE id = 'gps'"))
        assertEquals("2026-12-02T08:00:00.250Z", t.scalarText("SELECT updated_at FROM odometer_reading WHERE id = 'manual'"))
        assertEquals(5L, t.scalar("SELECT count(*) FROM odometer_reading"))
    }

    @Test
    fun overwriteDateWithNothingOnThatDateJustInserts() = runBlocking {
        repo.insert(reading("a", "2026-11-25", 4_900_000L))

        repo.overwriteDate(reading("new", "2026-12-01", 5_200_000L))

        assertEquals(listOf("new", "a"), liveIds())
    }

    @Test
    fun overwriteDateIsAtomicWhenTheNewReadingIsRejected() = runBlocking {
        repo.insert(reading("old", "2026-12-01", 5_000_000L))

        // Negative km violates a CHECK on the insert: the logical deletion must roll back too.
        val failed = runCatching {
            repo.overwriteDate(reading("bad", "2026-12-01", kmM = -1L, createdAt = "2026-12-02T08:00:00Z"))
        }.isFailure

        assertTrue(failed)
        assertEquals(listOf("old"), liveIds())
        assertNull(t.scalarText("SELECT deleted_at FROM odometer_reading WHERE id = 'old'"))
    }

    @Test
    fun afterAnOverwriteTheNewReadingIsTheCurrentOne() = runBlocking {
        repo.insert(reading("old", "2026-12-01", 5_000_000L))

        repo.overwriteDate(reading("new", "2026-12-01", 4_000_000L, createdAt = "2026-12-02T08:00:00Z"))

        val current = repo.observeCurrent("m1").first()
        assertEquals("new", current.km?.id)
        assertEquals(4_000_000L, current.km?.kmM)
    }
}
