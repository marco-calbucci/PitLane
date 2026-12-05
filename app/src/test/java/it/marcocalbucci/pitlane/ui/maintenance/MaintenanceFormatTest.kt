package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.IntervalDateUnit
import it.marcocalbucci.pitlane.domain.model.MaintenanceDue
import it.marcocalbucci.pitlane.domain.rules.DueEvaluation
import it.marcocalbucci.pitlane.domain.rules.DueState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class MaintenanceFormatTest {

    private val italian = Locale.ITALY

    private fun due(
        unit: DueUnit,
        targetAmount: Long? = null,
        warning: Long = 1L,
        interval: Long? = null,
        dateUnit: IntervalDateUnit? = null,
    ) = MaintenanceDue(
        id = "due",
        maintenanceId = "maintenance",
        unit = unit,
        targetDate = if (unit == DueUnit.Date) LocalDate.of(2027, 6, 5) else null,
        targetAmount = if (unit == DueUnit.Date) null else (targetAmount ?: 1L),
        warning = warning,
        intervalAmount = interval,
        intervalDateUnit = dateUnit,
    )

    private fun evaluation(unit: DueUnit, distance: Long?, state: DueState) =
        DueEvaluation(due(unit), state, distance)

    private fun km(distance: Long, locale: Locale = italian) =
        MaintenanceFormat.amount(evaluation(DueUnit.Km, distance, DueState.OnTime), locale)

    private fun hours(distance: Long, locale: Locale = italian) =
        MaintenanceFormat.amount(evaluation(DueUnit.Hours, distance, DueState.OnTime), locale)

    @Test
    fun daysAreAbsoluteWholeNumbers() {
        assertEquals("3", MaintenanceFormat.amount(evaluation(DueUnit.Date, -3, DueState.Overdue), italian))
        assertEquals("15", MaintenanceFormat.amount(evaluation(DueUnit.Date, 15, DueState.DueSoon), italian))
        assertEquals("0", MaintenanceFormat.amount(evaluation(DueUnit.Date, 0, DueState.DueSoon), italian))
    }

    @Test
    fun kmAreWholeKilometersWithGrouping() {
        assertEquals("120", MaintenanceFormat.amount(evaluation(DueUnit.Km, -120_000, DueState.Overdue), italian))
        assertEquals("1.200", km(1_200_000))
    }

    @Test
    fun kmAreRoundedHalfUpLikeTheCounters() {
        assertEquals("0", km(499))
        assertEquals("1", km(500))
        assertEquals("1", km(-1_499))
        assertEquals("2", km(1_500))
    }

    @Test
    fun hoursHaveAtMostOneDecimalDigit() {
        assertEquals("1,5", MaintenanceFormat.amount(evaluation(DueUnit.Hours, -5_400, DueState.Overdue), italian))
        assertEquals("5", hours(18_000))
        assertEquals("0", hours(144))
        assertEquals("0,1", hours(180))
    }

    @Test
    fun separatorsFollowTheLocale() {
        assertEquals("1,200", km(1_200_000, Locale.US))
        assertEquals("1.5", hours(5_400, Locale.US))
    }

    @Test
    fun notComputableHasNoAmount() {
        assertNull(MaintenanceFormat.amount(evaluation(DueUnit.Km, null, DueState.NotComputable), italian))
    }

    @Test
    fun targetIsADateWholeKmOrHours() {
        assertEquals("05-06-2027", MaintenanceFormat.target(due(DueUnit.Date), italian))
        assertEquals("13.430", MaintenanceFormat.target(due(DueUnit.Km, targetAmount = 13_430_000), italian))
        assertEquals("264,5", MaintenanceFormat.target(due(DueUnit.Hours, targetAmount = 952_200), italian))
        assertEquals("250", MaintenanceFormat.target(due(DueUnit.Hours, targetAmount = 900_000), italian))
    }

    @Test
    fun warningIsInTheUnitOfTheDeadline() {
        assertEquals("30", MaintenanceFormat.warning(due(DueUnit.Date, warning = 30), italian))
        assertEquals("500", MaintenanceFormat.warning(due(DueUnit.Km, warning = 500_000), italian))
        assertEquals("5", MaintenanceFormat.warning(due(DueUnit.Hours, warning = 18_000), italian))
        assertEquals("0", MaintenanceFormat.warning(due(DueUnit.Date, warning = 0), italian))
    }

    @Test
    fun intervalIsNullWhenTheUnitIsNotRepeated() {
        assertNull(MaintenanceFormat.interval(due(DueUnit.Km), italian))
        assertNull(MaintenanceFormat.interval(due(DueUnit.Date), italian))
    }

    @Test
    fun intervalIsInTheUnitOfTheDeadline() {
        assertEquals(
            "6",
            MaintenanceFormat.interval(due(DueUnit.Date, interval = 6, dateUnit = IntervalDateUnit.Months), italian),
        )
        assertEquals("1.000", MaintenanceFormat.interval(due(DueUnit.Km, interval = 1_000_000), italian))
        assertEquals("1,200", MaintenanceFormat.interval(due(DueUnit.Km, interval = 1_200_000), Locale.US))
        assertEquals("50", MaintenanceFormat.interval(due(DueUnit.Hours, interval = 180_000), italian))
    }
}
