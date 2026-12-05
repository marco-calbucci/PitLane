package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.DueUnit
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

    private fun evaluation(unit: DueUnit, distance: Long?, state: DueState): DueEvaluation {
        val due = MaintenanceDue(
            id = "due",
            maintenanceId = "maintenance",
            unit = unit,
            targetDate = if (unit == DueUnit.Date) LocalDate.of(2027, 1, 1) else null,
            targetAmount = if (unit == DueUnit.Date) null else 1L,
            warning = 1L,
            intervalAmount = null,
            intervalDateUnit = null,
        )
        return DueEvaluation(due, state, distance)
    }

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
}
