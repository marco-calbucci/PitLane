package it.marcocalbucci.pitlane.data.db

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RideTest {
    private lateinit var t: TestDatabase

    @Before
    fun setUp() {
        t = TestDatabase.create()
        t.seedBase()
    }

    @After
    fun tearDown() {
        t.close()
    }

    @Test
    fun savedRideWithFullSummaryIsAccepted() {
        t.exec(Fx.ride(id = "'r1'"))
        assertEquals(1L, t.db.rideQueries.countSaved().executeAsOne())
    }

    @Test
    fun savedRideNeedsEveryNotNullSummaryField() {
        t.fails("CHECK", Fx.ride(maxSpeedMps = "NULL"))
        t.fails("CHECK", Fx.ride(endedAt = "NULL"))
        t.fails("CHECK", Fx.ride(distanceM = "NULL"))
        t.fails("CHECK", Fx.ride(totalS = "NULL"))
        t.fails("CHECK", Fx.ride(movingS = "NULL"))
        t.fails("CHECK", Fx.ride(elevationGainM = "NULL"))
        t.fails("CHECK", Fx.ride(pointCount = "NULL"))
    }

    @Test
    fun recordingRideHasNoSummary() {
        t.exec(Fx.recordingRide(id = "'r1'"))
        t.fails("CHECK", Fx.ride(id = "'r2'", status = "'recording'"))
        t.fails("CHECK", Fx.recordingRide(id = "'r2'", distanceM = "50000"))
    }

    @Test
    fun recordingRideCannotBeSoftDeleted() {
        t.fails("CHECK", Fx.recordingRide(id = "'r1'", deletedAt = Fx.TS))
        t.exec(Fx.ride(id = "'r2'", deletedAt = Fx.TS))
    }

    @Test
    fun enumAndRangeRules() {
        t.fails("CHECK", Fx.ride(status = "'paused'"))
        t.fails("CHECK", Fx.ride(distanceM = "-1"))
        t.fails("CHECK", Fx.ride(maxSpeedMps = "-0.5"))
        t.fails("CHECK", Fx.ride(pointCount = "-1"))
        // moving time cannot exceed total time
        t.fails("CHECK", Fx.ride(totalS = "3000", movingS = "3001"))
        t.exec(Fx.ride(id = "'r1'", totalS = "3000", movingS = "3000"))
        // end cannot precede start
        t.fails("CHECK", Fx.ride(id = "'r2'", startedAt = Fx.TS_LATER, endedAt = Fx.TS))
    }

    @Test
    fun odometerLinkRequiresUpdateOdometer() {
        t.exec(Fx.odometer(id = "'o1'", source = "'gps'"))
        t.fails("CHECK", Fx.ride(updateOdometer = "0", odometerReadingId = "'o1'"))
        t.exec(Fx.ride(id = "'r1'", updateOdometer = "1", odometerReadingId = "'o1'"))
        t.exec(Fx.ride(id = "'r2'", updateOdometer = "0", odometerReadingId = "NULL"))
    }

    @Test
    fun markSavedTurnsRecordingIntoSaved() {
        t.exec(Fx.recordingRide(id = "'r1'"))
        val q = t.db.rideQueries
        assertEquals(1, q.selectRecording().executeAsList().size)
        assertEquals(0L, q.countSaved().executeAsOne())

        q.markSaved("2026-11-30T11:00:00.000Z", 50000, 3600, 3000, 120, 10, 33.5, "2026-11-30T11:00:00.000Z", "r1")

        assertEquals(0, q.selectRecording().executeAsList().size)
        assertEquals(1L, q.countSaved().executeAsOne())
        assertEquals(1, q.selectSavedByMotorcycle("m1").executeAsList().size)
    }

    @Test
    fun markSavedWithoutMaxSpeedIsRejected() {
        t.exec(Fx.recordingRide(id = "'r1'"))
        val failed = runCatching {
            t.db.rideQueries.markSaved("2026-11-30T11:00:00.000Z", 50000, 3600, 3000, 120, 10, null, "2026-11-30T11:00:00.000Z", "r1")
        }.isFailure
        assertTrue(failed)
        assertEquals(1, t.db.rideQueries.selectRecording().executeAsList().size)
    }

    @Test
    fun softDeleteTouchesOnlySavedRides() {
        t.exec(Fx.recordingRide(id = "'r1'"))
        t.exec(Fx.ride(id = "'r2'", startedAt = Fx.TS, endedAt = Fx.TS_LATER))
        val q = t.db.rideQueries
        q.softDelete("2026-12-01T09:00:00.000Z", "r1")
        q.softDelete("2026-12-01T09:00:00.000Z", "r2")
        assertEquals(1, q.selectRecording().executeAsList().size)
        assertEquals(0L, q.countSaved().executeAsOne())
        assertEquals(2L, q.countAll().executeAsOne())
    }

    @Test
    fun clearFavoriteDetachesAllItsRides() {
        t.exec(Fx.favorite())
        t.exec(Fx.ride(id = "'r1'", favoriteRouteId = "'fav1'"))
        t.exec(Fx.ride(id = "'r2'", favoriteRouteId = "'fav1'"))
        val q = t.db.rideQueries
        assertEquals(1, q.selectReferenceRide("fav1").executeAsList().size)
        q.clearFavorite("2026-12-01T09:00:00.000Z", "fav1")
        assertEquals(0, q.selectReferenceRide("fav1").executeAsList().size)
        assertEquals(2L, q.countSaved().executeAsOne())
    }

    // ---- ride_point -----------------------------------------------------------------------

    @Test
    fun ridePointRangeRules() {
        t.exec(Fx.recordingRide(id = "'r1'"))
        t.fails("CHECK", Fx.ridePoint(lat = "90.5"))
        t.fails("CHECK", Fx.ridePoint(lat = "-91"))
        t.fails("CHECK", Fx.ridePoint(lon = "180.1"))
        t.fails("CHECK", Fx.ridePoint(lon = "-181"))
        t.fails("CHECK", Fx.ridePoint(seq = "-1"))
        t.fails("CHECK", Fx.ridePoint(tMs = "-1"))
        t.fails("CHECK", Fx.ridePoint(speedMps = "-1"))
        t.fails("CHECK", Fx.ridePoint(accuracyM = "-1"))
        t.exec(Fx.ridePoint(lat = "90", lon = "-180"))
    }

    @Test
    fun ridePointPrimaryKeyIsRideAndSeq() {
        t.exec(Fx.recordingRide(id = "'r1'"))
        t.exec(Fx.ridePoint(seq = "0"))
        t.fails("constraint failed", Fx.ridePoint(seq = "0"))
        t.exec(Fx.ridePoint(seq = "1"))
    }

    @Test
    fun ridePointsAreReturnedInSeqOrderAndCanBeDeleted() {
        t.exec(Fx.recordingRide(id = "'r1'"))
        t.execAll(
            Fx.ridePoint(seq = "2", tMs = "6000"),
            Fx.ridePoint(seq = "0", tMs = "0"),
            Fx.ridePoint(seq = "1", tMs = "3000"),
        )
        val q = t.db.ridePointQueries
        assertEquals(listOf(0L, 1L, 2L), q.selectSeqs("r1").executeAsList())
        assertEquals(3L, q.countByRide("r1").executeAsOne())

        q.deleteByRide("r1")
        assertEquals(0L, q.countByRide("r1").executeAsOne())
    }
}
