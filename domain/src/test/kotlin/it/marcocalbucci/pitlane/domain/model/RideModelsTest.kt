package it.marcocalbucci.pitlane.domain.model

import it.marcocalbucci.pitlane.domain.fakes.TEST_NOW
import it.marcocalbucci.pitlane.domain.fakes.TEST_TODAY
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class RideModelsTest {
    private fun assertRejects(block: () -> Unit) {
        try {
            block()
        } catch (expected: IllegalArgumentException) {
            return
        }
        fail("expected IllegalArgumentException")
    }

    private fun point(
        seq: Int = 0,
        tMs: Long = 0,
        lat: Double = 44.06,
        lon: Double = 12.57,
        altitudeM: Double? = null,
        speedMps: Double? = null,
        accuracyM: Double? = null,
    ) = RidePoint(seq, tMs, lat, lon, altitudeM, speedMps, accuracyM)

    private fun summary(
        distanceM: Long = 10_000,
        totalS: Long = 1_000,
        movingS: Long = 900,
        elevationGainM: Long = 50,
        pointCount: Int = 300,
        maxSpeedMps: Double = 30.0,
    ) = RideSummary(distanceM, totalS, movingS, elevationGainM, pointCount, maxSpeedMps)

    private fun savedRide(
        endedAt: java.time.Instant = TEST_NOW.plusSeconds(1_000),
        updateOdometer: Boolean = true,
        odometerReadingId: String? = null,
        notes: String? = null,
    ) = SavedRide(
        id = "r-1",
        motorcycleId = "moto-1",
        rideFolderId = "rf-1",
        favoriteRouteId = null,
        startedAt = TEST_NOW,
        rideDate = TEST_TODAY,
        updateOdometer = updateOdometer,
        createdAt = TEST_NOW,
        endedAt = endedAt,
        summary = summary(),
        odometerReadingId = odometerReadingId,
        notes = notes,
    )

    private fun reading(source: ReadingSource = ReadingSource.Gps, hoursS: Long? = null) = OdometerReading(
        id = "o-1",
        motorcycleId = "moto-1",
        readingDate = TEST_TODAY,
        kmM = 1_000_000,
        hoursS = hoursS,
        notes = null,
        source = source,
        createdAt = TEST_NOW,
    )

    // RidePoint

    @Test
    fun aPointAcceptsValidValuesAndTheBoundaries() {
        point()
        point(seq = 0, tMs = 0, lat = 90.0, lon = 180.0, altitudeM = -20.0, speedMps = 0.0, accuracyM = 0.0)
        point(lat = -90.0, lon = -180.0, altitudeM = 1_200.5, speedMps = 33.3, accuracyM = 4.0)
    }

    @Test
    fun aPointRejectsNegativeSeqAndTime() {
        assertRejects { point(seq = -1) }
        assertRejects { point(tMs = -1) }
    }

    @Test
    fun aPointRejectsLatitudeAndLongitudeOutOfRange() {
        assertRejects { point(lat = 90.0001) }
        assertRejects { point(lat = -90.0001) }
        assertRejects { point(lon = 180.0001) }
        assertRejects { point(lon = -180.0001) }
    }

    @Test
    fun aPointRejectsNaNAndInfinities() {
        assertRejects { point(lat = Double.NaN) }
        assertRejects { point(lat = Double.POSITIVE_INFINITY) }
        assertRejects { point(lon = Double.NaN) }
        assertRejects { point(lon = Double.NEGATIVE_INFINITY) }
        assertRejects { point(altitudeM = Double.NaN) }
        assertRejects { point(altitudeM = Double.POSITIVE_INFINITY) }
        assertRejects { point(speedMps = Double.NaN) }
        assertRejects { point(speedMps = Double.POSITIVE_INFINITY) }
        assertRejects { point(accuracyM = Double.NaN) }
        assertRejects { point(accuracyM = Double.POSITIVE_INFINITY) }
    }

    @Test
    fun aPointRejectsNegativeSpeedAndAccuracy() {
        assertRejects { point(speedMps = -0.1) }
        assertRejects { point(accuracyM = -0.1) }
    }

    // RideSummary

    @Test
    fun aSummaryAcceptsZerosAndMovingEqualToTotal() {
        summary(distanceM = 0, totalS = 0, movingS = 0, elevationGainM = 0, pointCount = 0, maxSpeedMps = 0.0)
        summary(totalS = 500, movingS = 500)
    }

    @Test
    fun aSummaryRejectsNegativeValues() {
        assertRejects { summary(distanceM = -1) }
        assertRejects { summary(totalS = -1, movingS = -1) }
        assertRejects { summary(movingS = -1) }
        assertRejects { summary(elevationGainM = -1) }
        assertRejects { summary(pointCount = -1) }
        assertRejects { summary(maxSpeedMps = -0.1) }
    }

    @Test
    fun aSummaryRejectsMovingTimeGreaterThanTotalTime() {
        assertRejects { summary(totalS = 100, movingS = 101) }
    }

    @Test
    fun aSummaryRejectsNaNAndInfiniteMaxSpeed() {
        assertRejects { summary(maxSpeedMps = Double.NaN) }
        assertRejects { summary(maxSpeedMps = Double.POSITIVE_INFINITY) }
    }

    // SavedRide and RecordingRide

    @Test
    fun aSavedRideAcceptsEndEqualOrAfterStart() {
        savedRide(endedAt = TEST_NOW)
        savedRide(endedAt = TEST_NOW.plusSeconds(3_600))
    }

    @Test
    fun aSavedRideRejectsEndBeforeStart() {
        assertRejects { savedRide(endedAt = TEST_NOW.minusMillis(1)) }
    }

    @Test
    fun aSavedRideWithAReadingNeedsUpdateOdometer() {
        savedRide(updateOdometer = true, odometerReadingId = "o-1")
        savedRide(updateOdometer = true, odometerReadingId = null)
        savedRide(updateOdometer = false, odometerReadingId = null)
        assertRejects { savedRide(updateOdometer = false, odometerReadingId = "o-1") }
    }

    @Test
    fun aSavedRideKeepsItsNotes() {
        assertEquals("Giro con Luca", savedRide(notes = "Giro con Luca").notes)
    }

    @Test
    fun aRecordingRideCarriesNoSummary() {
        val ride: Ride = RecordingRide(
            id = "r-2",
            motorcycleId = "moto-1",
            rideFolderId = "rf-1",
            favoriteRouteId = "fav-1",
            startedAt = TEST_NOW,
            rideDate = TEST_TODAY,
            updateOdometer = true,
            createdAt = TEST_NOW,
        )
        assertEquals(true, ride is RecordingRide)
        assertEquals("fav-1", ride.favoriteRouteId)
    }

    // RideFolder

    @Test
    fun aRideFolderRejectsABlankName() {
        RideFolder("rf-1", "moto-1", "Colline", isSystem = false, createdAt = TEST_NOW)
        assertRejects { RideFolder("rf-1", "moto-1", "", isSystem = false, createdAt = TEST_NOW) }
        assertRejects { RideFolder("rf-1", "moto-1", "   ", isSystem = true, createdAt = TEST_NOW) }
    }

    @Test
    fun rideFoldersAreOrderedSystemFirstThenNameThenId() {
        val system = RideFolder("z", "moto-1", "Senza cartella", isSystem = true, createdAt = TEST_NOW)
        val b = RideFolder("2", "moto-1", "borgo", isSystem = false, createdAt = TEST_NOW)
        val a = RideFolder("3", "moto-1", "Alpi", isSystem = false, createdAt = TEST_NOW)
        val b2 = RideFolder("1", "moto-1", "Borgo", isSystem = false, createdAt = TEST_NOW)
        assertEquals(listOf(system, a, b2, b), listOf(b, a, system, b2).sortedWith(RideFolder.Order))
    }

    // FavoriteRoute

    @Test
    fun aFavoriteRouteRejectsABlankName() {
        FavoriteRoute("fav-1", "Lungomare", TEST_NOW)
        assertRejects { FavoriteRoute("fav-1", "  ", TEST_NOW) }
    }

    // RideOdometerOutcome

    @Test
    fun aReadingOutcomeAcceptsAGpsReadingWithoutHours() {
        val outcome = RideOdometerOutcome.Reading(reading())
        assertEquals(ReadingSource.Gps, outcome.reading.source)
    }

    @Test
    fun aReadingOutcomeRejectsManualReadingsAndHours() {
        assertRejects { RideOdometerOutcome.Reading(reading(source = ReadingSource.Manual)) }
        assertRejects { RideOdometerOutcome.Reading(reading(hoursS = 3_600)) }
    }

    @Test
    fun offIsASingleOutcome() {
        assertEquals(RideOdometerOutcome.Off, RideOdometerOutcome.Off)
    }
}
