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

    @Test
    fun daysAreAbsoluteWholeNumbers() {
        assertEquals("3", MaintenanceFormat.amount(evaluation(DueUnit.Date, -3, DueState.Overdue), italian))
        assertEquals("15", MaintenanceFormat.amount(evaluation(DueUnit.Date, 15, DueState.DueSoon), italian))
    }

    @Test
    fun kmAreWholeKilometersWithGrouping() {
        assertEquals("120", MaintenanceFormat.amount(evaluation(DueUnit.Km, -120_000, DueState.Overdue), italian))
        assertEquals("1.200", MaintenanceFormat.amount(evaluation(DueUnit.Km, 1_200_000, DueState.OnTime), italian))
    }

    @Test
    fun hoursHaveOneDecimalDigit() {
        assertEquals("1,5", MaintenanceFormat.amount(evaluation(DueUnit.Hours, -5_400, DueState.Overdue), italian))
        assertEquals("5,0", MaintenanceFormat.amount(evaluation(DueUnit.Hours, 18_000, DueState.DueSoon), italian))
    }

    @Test
    fun notComputableHasNoAmount() {
        assertNull(MaintenanceFormat.amount(evaluation(DueUnit.Km, null, DueState.NotComputable), italian))
    }
}
