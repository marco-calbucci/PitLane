package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.fakes.TEST_TODAY
import it.marcocalbucci.pitlane.domain.fakes.dateDue
import it.marcocalbucci.pitlane.domain.fakes.hoursDue
import it.marcocalbucci.pitlane.domain.fakes.kmDue
import it.marcocalbucci.pitlane.domain.fakes.testReading
import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.IntervalDateUnit
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PeriodicityTest {
    private val today = TEST_TODAY
    private val current = CurrentReadings.from(listOf(testReading("r", today, 12_500_000, hoursS = 3_600_000)))

    @Test
    fun nextDuesStartFromTheClosureValues() {
        val next = PeriodicityRules.afterClosure(
            listOf(kmDue(9_000, intervalKm = 6_000), hoursDue(900, interval = 100)),
            today, 12_500_000, 1_010L * 3_600, usesHours = true,
        )
        assertEquals(listOf(18_500_000L, 1_110L * 3_600), next.dues.map { it.targetAmount })
        assertTrue(next.skippedUnits.isEmpty())
    }

    @Test
    fun thirtyDaysFromTheClosureDate() {
        val next = PeriodicityRules.afterClosure(
            listOf(dateDue(today, interval = 30)), LocalDate.of(2026, 11, 5), 0, null, false,
        )
        assertEquals(LocalDate.of(2026, 12, 5), next.dues.single().targetDate)
    }

    @Test
    fun monthsAndYearsClampToTheEndOfTheMonth() {
        fun after(closed: LocalDate, unit: IntervalDateUnit) = PeriodicityRules.afterClosure(
            listOf(dateDue(today, interval = 1, intervalUnit = unit)), closed, 0, null, false,
        ).dues.single().targetDate

        assertEquals(LocalDate.of(2027, 2, 28), after(LocalDate.of(2027, 1, 31), IntervalDateUnit.Months))
        assertEquals(LocalDate.of(2028, 2, 29), after(LocalDate.of(2028, 1, 31), IntervalDateUnit.Months))
        assertEquals(LocalDate.of(2029, 2, 28), after(LocalDate.of(2028, 2, 29), IntervalDateUnit.Years))
    }

    @Test
    fun hoursWithoutHoursAtClosureAreSkippedAndReported() {
        val dues = listOf(kmDue(1, intervalKm = 10), hoursDue(1, interval = 5))
        val next = PeriodicityRules.afterClosure(dues, today, 1_000, null, true)
        assertEquals(listOf(DueUnit.Km), next.dues.map { it.unit })
        assertEquals(setOf(DueUnit.Hours), next.skippedUnits)
    }

    @Test
    fun onlyHoursWithoutHoursLeavesNoDeadline() {
        val next = PeriodicityRules.afterClosure(listOf(hoursDue(1, interval = 5)), today, 0, 3_600, false)
        assertTrue(next.dues.isEmpty())
        assertEquals(setOf(DueUnit.Hours), next.skippedUnits)
    }

    @Test
    fun notRepeatedRowsAreNeitherCopiedNorSkipped() {
        val next = PeriodicityRules.afterClosure(
            listOf(kmDue(1, intervalKm = 10), dateDue(today)), today, 0, null, false,
        )
        assertEquals(listOf(DueUnit.Km), next.dues.map { it.unit })
        assertTrue(next.skippedUnits.isEmpty())
    }

    @Test
    fun reactivationNowOrAfterTheInterval() {
        val dues = listOf(dateDue(today, interval = 10), kmDue(1, intervalKm = 1_000))
        val now = PeriodicityRules.onReactivation(dues, ReactivationMode.Now, today, current, true)
        assertEquals(today, now.dues[0].targetDate)
        assertEquals(12_500_000L, now.dues[1].targetAmount)

        val later = PeriodicityRules.onReactivation(dues, ReactivationMode.AfterInterval, today, current, true)
        assertEquals(today.plusDays(10), later.dues[0].targetDate)
        assertEquals(13_500_000L, later.dues[1].targetAmount)
    }

    @Test
    fun reactivationSkipsUnitsWithoutAReading() {
        val next = PeriodicityRules.onReactivation(
            listOf(kmDue(1, intervalKm = 1), hoursDue(1, interval = 1)),
            ReactivationMode.Now, today, CurrentReadings.Empty, true,
        )
        assertTrue(next.dues.isEmpty())
        assertEquals(setOf(DueUnit.Km, DueUnit.Hours), next.skippedUnits)
    }

    @Test
    fun firstTargetIsCurrentValuePlusInterval() {
        val km = PeriodicityRules.firstTarget(DueUnit.Km, 1_000_000, null, today, current)
        assertEquals(13_500_000L, km?.targetAmount)
        assertEquals(MaintenanceDefaults.WARNING_KM_M, km?.warning)
        assertNull(PeriodicityRules.firstTarget(DueUnit.Hours, 1, null, today, CurrentReadings.Empty))
    }

    @Test
    fun firstTargetOfADateUsesTheIntervalUnit() {
        val days = PeriodicityRules.firstTarget(DueUnit.Date, 30, IntervalDateUnit.Days, today, CurrentReadings.Empty)
        assertEquals(today.plusDays(30), days?.targetDate)
        assertEquals(IntervalDateUnit.Days, days?.intervalDateUnit)
        val years = PeriodicityRules.firstTarget(DueUnit.Date, 2, IntervalDateUnit.Years, today, CurrentReadings.Empty)
        assertEquals(today.plusYears(2), years?.targetDate)
        assertNull(PeriodicityRules.firstTarget(DueUnit.Date, 30, null, today, CurrentReadings.Empty))
    }

    @Test
    fun firstTargetIsNullForAnIntervalOutsideTheLimits() {
        fun target(unit: DueUnit, amount: Long, dateUnit: IntervalDateUnit? = null) =
            PeriodicityRules.firstTarget(unit, amount, dateUnit, today, current)

        // Zero, negative and over the maximum of every unit: no value, and no exception.
        assertNull(target(DueUnit.Km, 0))
        assertNull(target(DueUnit.Km, -1))
        assertNull(target(DueUnit.Km, ReadingLimits.MAX_KM_M + 1))
        assertNull(target(DueUnit.Hours, 0))
        assertNull(target(DueUnit.Hours, ReadingLimits.MAX_HOURS_S + 1))
        assertNull(target(DueUnit.Date, 0, IntervalDateUnit.Days))
        assertNull(target(DueUnit.Date, MaintenanceValidator.MAX_DAYS + 1, IntervalDateUnit.Days))
        assertNull(target(DueUnit.Date, MaintenanceValidator.MAX_MONTHS + 1, IntervalDateUnit.Months))
        assertNull(target(DueUnit.Date, MaintenanceValidator.MAX_YEARS + 1, IntervalDateUnit.Years))
        // Would throw DateTimeException in java.time if it reached the calculation.
        assertNull(target(DueUnit.Date, Long.MAX_VALUE, IntervalDateUnit.Months))
        assertNull(target(DueUnit.Date, Long.MAX_VALUE, IntervalDateUnit.Years))
        assertNull(target(DueUnit.Date, Long.MAX_VALUE, IntervalDateUnit.Days))
    }

    @Test
    fun firstTargetAcceptsTheMaximumOfEveryUnit() {
        fun target(unit: DueUnit, amount: Long, dateUnit: IntervalDateUnit? = null) =
            PeriodicityRules.firstTarget(unit, amount, dateUnit, today, current)

        assertNotNull(target(DueUnit.Km, ReadingLimits.MAX_KM_M))
        assertNotNull(target(DueUnit.Hours, ReadingLimits.MAX_HOURS_S))
        assertEquals(today.plusDays(36_500), target(DueUnit.Date, 36_500, IntervalDateUnit.Days)?.targetDate)
        assertEquals(today.plusMonths(1_200), target(DueUnit.Date, 1_200, IntervalDateUnit.Months)?.targetDate)
        assertEquals(today.plusYears(100), target(DueUnit.Date, 100, IntervalDateUnit.Years)?.targetDate)
    }
}
