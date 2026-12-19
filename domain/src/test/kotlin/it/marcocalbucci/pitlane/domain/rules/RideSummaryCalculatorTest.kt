package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.RidePoint
import it.marcocalbucci.pitlane.domain.model.RideSummary
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RideSummaryCalculatorTest {
    // 0.001 degree of latitude is about 111.195 m with the radius used by the calculator.
    private val stepDeg = 0.001
    private val speedOfStep10s = 11.1195

    private fun p(
        seq: Int,
        tMs: Long,
        lat: Double = 44.0,
        lon: Double = 12.0,
        alt: Double? = null,
        speed: Double? = null,
        acc: Double? = null,
    ) = RidePoint(seq, tMs, lat, lon, alt, speed, acc)

    /** [count] points going north, one every [stepMs], [stepDeg] of latitude apart. */
    private fun line(count: Int, stepMs: Long): List<RidePoint> =
        (0 until count).map { p(it, it * stepMs, lat = 44.0 + it * stepDeg) }

    /** Points on the same spot, one per second, with the given altitudes. */
    private fun altitudes(vararg values: Double?): List<RidePoint> =
        values.mapIndexed { i, a -> p(i, i * 1000L, alt = a) }

    private fun calc(points: List<RidePoint>) = RideSummaryCalculator.calculate(points)

    // --- Base cases ---

    @Test
    fun emptyListGivesAllZeros() {
        assertEquals(RideSummary(0, 0, 0, 0, 0, 0.0), calc(emptyList()))
    }

    @Test
    fun singlePointWithoutSpeedGivesOnlyTheCount() {
        assertEquals(RideSummary(0, 0, 0, 0, 1, 0.0), calc(listOf(p(0, 0))))
    }

    @Test
    fun singlePointKeepsItsOwnSpeed() {
        val s = calc(listOf(p(0, 0, speed = 5.0)))
        assertEquals(1, s.pointCount)
        assertEquals(0L, s.totalS)
        assertEquals(5.0, s.maxSpeedMps, 0.0)
    }

    @Test
    fun pointsWithTheSameTimeAreIgnored() {
        val s = calc(listOf(p(0, 1000, lat = 44.0), p(1, 1000, lat = 44.0 + stepDeg)))
        assertEquals(RideSummary(0, 0, 0, 0, 2, 0.0), s)
    }

    @Test
    fun identicalPositionsAtDifferentTimesGiveNoDistanceAndNoMovement() {
        val s = calc(listOf(p(0, 0), p(1, 10_000)))
        assertEquals(0L, s.distanceM)
        assertEquals(10L, s.totalS)
        assertEquals(0L, s.movingS)
        assertEquals(0.0, s.maxSpeedMps, 0.0)
    }

    @Test
    fun straightLineGivesDistanceTimeAndDerivedSpeed() {
        val s = calc(line(10, 10_000))
        assertEquals(1001L, s.distanceM)
        assertEquals(90L, s.totalS)
        assertEquals(90L, s.movingS)
        assertEquals(10, s.pointCount)
        assertEquals(speedOfStep10s, s.maxSpeedMps, 0.01)
    }

    @Test
    fun totalSecondsAreTruncated() {
        assertEquals(1L, calc(listOf(p(0, 0), p(1, 1999))).totalS)
        assertEquals(0L, calc(listOf(p(0, 0), p(1, 999))).totalS)
    }

    @Test
    fun unorderedInputGivesTheSameResultAsOrderedInput() {
        val ordered = line(10, 10_000)
        assertEquals(calc(ordered), calc(ordered.shuffled(Random(1))))
    }

    @Test
    fun timeGoingBackwardsIsSkipped() {
        val s = calc(listOf(p(0, 10_000), p(1, 0, lat = 44.0 + stepDeg)))
        assertEquals(RideSummary(0, 0, 0, 0, 2, 0.0), s)
    }

    @Test
    fun gpsJumpIsExcludedFromDistanceMovementAndSpeed() {
        val s = calc(
            listOf(
                p(0, 0, lat = 44.0),
                p(1, 1000, lat = 44.1),
                p(2, 11_000, lat = 44.1 + stepDeg),
            ),
        )
        assertEquals(111L, s.distanceM)
        assertEquals(11L, s.totalS)
        assertEquals(10L, s.movingS)
        assertEquals(speedOfStep10s, s.maxSpeedMps, 0.01)
    }

    @Test
    fun stationarySegmentsAddNeitherDistanceNorMovingTime() {
        val s = calc(
            listOf(
                p(0, 0, lat = 44.0),
                p(1, 10_000, lat = 44.001),
                p(2, 310_000, lat = 44.00101),
                p(3, 320_000, lat = 44.002),
            ),
        )
        assertEquals(221L, s.distanceM)
        assertEquals(320L, s.totalS)
        assertEquals(20L, s.movingS)
    }

    @Test
    fun filteredDistanceIsLowerThanTheRawSumOfConsecutiveSegments() {
        // Two real moving segments with GPS jitter (about 1.1 m back and forth) in between.
        val points = listOf(
            p(0, 0, lat = 44.0),
            p(1, 10_000, lat = 44.001),
            p(2, 20_000, lat = 44.00101),
            p(3, 30_000, lat = 44.001),
            p(4, 40_000, lat = 44.002),
        )
        val raw = rawSumM(points)
        val s = calc(points)
        assertEquals(225L, Math.round(raw))
        assertEquals(222L, s.distanceM)
        assertTrue(s.distanceM < raw)
        assertEquals(40L, s.totalS)
        assertEquals(20L, s.movingS)
    }

    /** Plain Haversine sum over consecutive points, with no filter at all (reference for the test above). */
    private fun rawSumM(points: List<RidePoint>): Double {
        val r = 6_371_008.8
        return points.zipWithNext().sumOf { (a, b) ->
            val dPhi = Math.toRadians(b.lat - a.lat)
            val dLambda = Math.toRadians(b.lon - a.lon)
            val h = Math.sin(dPhi / 2) * Math.sin(dPhi / 2) +
                Math.cos(Math.toRadians(a.lat)) * Math.cos(Math.toRadians(b.lat)) *
                Math.sin(dLambda / 2) * Math.sin(dLambda / 2)
            2 * r * Math.asin(Math.sqrt(h))
        }
    }

    // --- Accuracy ---

    @Test
    fun zeroAndLimitAccuracyAreAccepted() {
        assertEquals(1001L, calc(line(10, 10_000).map { it.copy(accuracyM = 0.0) }).distanceM)
        assertEquals(1001L, calc(line(10, 10_000).map { it.copy(accuracyM = 25.0) }).distanceM)
    }

    @Test
    fun inaccuratePointIsDiscardedButStillCountedAndTimed() {
        val points = line(10, 10_000).map {
            if (it.seq == 5) it.copy(lon = 12.01, accuracyM = 25.1) else it
        }
        val s = calc(points)
        assertEquals(1001L, s.distanceM)
        assertEquals(90L, s.totalS)
        assertEquals(90L, s.movingS)
        assertEquals(10, s.pointCount)
        assertEquals(speedOfStep10s, s.maxSpeedMps, 0.01)
    }

    @Test
    fun allPointsInaccurateGiveOnlyCountAndTotalTime() {
        val s = calc(line(10, 10_000).map { it.copy(accuracyM = 100.0, altitudeM = it.seq * 10.0, speedMps = 30.0) })
        assertEquals(RideSummary(0, 90, 0, 0, 10, 0.0), s)
    }

    // --- Elevation ---

    @Test
    fun climbInBigStepsIsSummed() {
        assertEquals(10L, calc(altitudes(100.0, 105.0, 110.0)).elevationGainM)
    }

    @Test
    fun residualRiseUnderTheThresholdIsNotCounted() {
        val s = calc(altitudes(100.0, 101.0, 102.0, 103.0, 104.0, 105.0, 106.0, 107.0, 108.0, 109.0, 110.0))
        assertEquals(9L, s.elevationGainM)
    }

    @Test
    fun descentOnlyGivesZero() {
        assertEquals(0L, calc(altitudes(110.0, 105.0, 100.0)).elevationGainM)
    }

    @Test
    fun noiseUnderTheThresholdGivesZero() {
        assertEquals(0L, calc(altitudes(100.0, 101.0, 99.0, 100.5, 99.5, 101.0, 100.0)).elevationGainM)
    }

    @Test
    fun twoClimbsWithADescentAreBothCounted() {
        assertEquals(10L, calc(altitudes(100.0, 105.0, 100.0, 105.0)).elevationGainM)
    }

    @Test
    fun nullAltitudesAreSkipped() {
        assertEquals(5L, calc(altitudes(100.0, null, 105.0)).elevationGainM)
    }

    @Test
    fun riseIsMeasuredFromTheLowestPointReached() {
        assertEquals(3L, calc(altitudes(100.0, 98.0, 101.0)).elevationGainM)
    }

    @Test
    fun oneAltitudeOrNoneGivesZero() {
        assertEquals(0L, calc(altitudes(100.0)).elevationGainM)
        assertEquals(0L, calc(altitudes(null, null)).elevationGainM)
    }

    @Test
    fun altitudeSpikeOnAnInaccuratePointIsIgnored() {
        val points = listOf(
            p(0, 0, alt = 100.0),
            p(1, 1000, alt = 150.0, acc = 50.0),
            p(2, 2000, alt = 101.0),
        )
        assertEquals(0L, calc(points).elevationGainM)
    }

    // --- Maximum speed ---

    @Test
    fun reportedSpeedIsPreferredToTheDerivedOne() {
        val s = calc(listOf(p(0, 0, speed = 3.0), p(1, 10_000, lat = 44.0 + stepDeg, speed = 20.0)))
        assertEquals(20.0, s.maxSpeedMps, 0.0)
    }

    @Test
    fun derivedSpeedIsUsedWhenNoSpeedIsReported() {
        assertEquals(speedOfStep10s, calc(line(2, 10_000)).maxSpeedMps, 0.01)
    }

    @Test
    fun reportedSpeedAboveTheCapIsDiscardedWithoutFallback() {
        val s = calc(listOf(p(0, 0, speed = 4.0), p(1, 10_000, lat = 44.0 + stepDeg, speed = 150.0)))
        assertEquals(4.0, s.maxSpeedMps, 0.0)
    }

    @Test
    fun speedOnAnInaccuratePointIsIgnored() {
        val s = calc(listOf(p(0, 0, speed = 5.0), p(1, 1000, speed = 40.0, acc = 30.0)))
        assertEquals(5.0, s.maxSpeedMps, 0.0)
    }

    @Test
    fun maxSpeedIsZeroWhenThePointsDoNotMove() {
        assertEquals(0.0, calc(listOf(p(0, 0), p(1, 5000), p(2, 10_000))).maxSpeedMps, 0.0)
    }

    // --- Invariants ---

    @Test
    fun randomRidesAlwaysRespectTheSummaryInvariants() {
        val random = Random(42)
        repeat(200) {
            val count = random.nextInt(0, 60)
            val points = (0 until count).map { seq ->
                p(
                    seq = seq,
                    tMs = random.nextLong(0, 600_000),
                    lat = 44.0 + random.nextDouble(-0.05, 0.05),
                    lon = 12.0 + random.nextDouble(-0.05, 0.05),
                    alt = if (random.nextBoolean()) random.nextDouble(-50.0, 500.0) else null,
                    speed = if (random.nextBoolean()) random.nextDouble(0.0, 150.0) else null,
                    acc = if (random.nextBoolean()) random.nextDouble(0.0, 60.0) else null,
                )
            }
            val s = calc(points)
            assertEquals(count, s.pointCount)
            assertTrue(s.movingS in 0..s.totalS)
            assertTrue(s.distanceM >= 0 && s.elevationGainM >= 0)
            assertTrue(s.maxSpeedMps.isFinite() && s.maxSpeedMps >= 0.0)
        }
    }
}
