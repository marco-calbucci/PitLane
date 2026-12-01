package it.marcocalbucci.pitlane.data.db

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class OdometerOrderingTest {
    private lateinit var t: TestDatabase

    private val t10 = "2026-11-30T10:00:00.000Z"
    private val t11 = "2026-11-30T11:00:00.000Z"
    private val t12 = "2026-11-30T12:00:00.000Z"
    private val now = "2026-12-01T09:00:00.000Z"

    @Before
    fun setUp() {
        t = TestDatabase.create()
        t.exec(Fx.motorcycle())
    }

    @After
    fun tearDown() {
        t.close()
    }

    private fun insert(id: String, date: String, km: Long, hours: Long?, createdAt: String) {
        t.db.odometerReadingQueries.insert(id, "m1", date, km, hours, null, "manual", createdAt, createdAt, null)
    }

    private fun currentKm(): Long? = t.db.odometerReadingQueries.selectCurrentKm("m1").executeAsOneOrNull()

    private fun currentHours(): Long? = t.db.odometerReadingQueries.selectCurrentHours("m1").executeAsOneOrNull()

    @Test
    fun noReadingsMeansNoCurrentValue() {
        assertNull(currentKm())
        assertNull(currentHours())
    }

    @Test
    fun latestDateWinsEvenWithLowerKm() {
        insert("o1", "2026-10-01", 5000, null, t10)
        insert("o2", "2026-11-01", 900, null, t10)
        assertEquals(900L, currentKm())
    }

    @Test
    fun sameDateIsOrderedByCreatedAt() {
        insert("o1", "2026-11-01", 1000, null, t10)
        insert("o2", "2026-11-01", 900, null, t11)
        assertEquals(900L, currentKm())
        insert("o3", "2026-11-01", 950, null, t12)
        assertEquals(950L, currentKm())
    }

    @Test
    fun sameDateAndCreatedAtFallBackToIdDescending() {
        insert("o1", "2026-11-01", 1000, null, t10)
        insert("o3", "2026-11-01", 3000, null, t10)
        insert("o2", "2026-11-01", 2000, null, t10)
        assertEquals(3000L, currentKm())
    }

    @Test
    fun updatedAtDoesNotAffectOrder() {
        insert("o1", "2026-11-01", 1000, null, t10)
        insert("o2", "2026-11-01", 900, null, t11)
        t.exec("UPDATE odometer_reading SET updated_at = '2026-12-31T23:59:59.999Z' WHERE id = 'o1'")
        assertEquals(900L, currentKm())
    }

    @Test
    fun deletedReadingsAreIgnored() {
        insert("o1", "2026-10-01", 1000, null, t10)
        insert("o2", "2026-11-01", 2000, null, t10)
        t.db.odometerReadingQueries.softDelete(now, "o2")
        assertEquals(1000L, currentKm())
        t.db.odometerReadingQueries.softDelete(now, "o1")
        assertNull(currentKm())
    }

    @Test
    fun currentHoursIsTheLatestReadingThatHasHours() {
        insert("o1", "2026-10-01", 1000, 36000, t10)
        insert("o2", "2026-11-01", 2000, null, t10)
        assertEquals(2000L, currentKm())
        assertEquals(36000L, currentHours())

        insert("o3", "2026-11-15", 2500, 40000, t10)
        assertEquals(40000L, currentHours())
    }

    @Test
    fun readingsOfOtherMotorcyclesDoNotMix() {
        t.exec(Fx.motorcycle(id = "'m2'"))
        insert("o1", "2026-11-01", 1000, null, t10)
        t.exec(Fx.odometer(id = "'o9'", motorcycleId = "'m2'", readingDate = "'2026-11-20'", kmM = "7777"))
        assertEquals(1000L, currentKm())
        assertEquals(7777L, t.db.odometerReadingQueries.selectCurrentKm("m2").executeAsOneOrNull())
    }

    @Test
    fun selectByDateAndByMotorcycleListLiveReadings() {
        insert("o1", "2026-11-01", 1000, null, t10)
        insert("o2", "2026-11-01", 1100, null, t11)
        insert("o3", "2026-11-02", 1200, null, t10)
        val q = t.db.odometerReadingQueries
        assertEquals(2, q.selectByDate("m1", "2026-11-01").executeAsList().size)
        assertEquals(3, q.selectByMotorcycle("m1").executeAsList().size)
        q.softDeleteByMotorcycle(now, "m1")
        assertEquals(0, q.selectByMotorcycle("m1").executeAsList().size)
        assertEquals(3L, q.countAll().executeAsOne())
    }
}
