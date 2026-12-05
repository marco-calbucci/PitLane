package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.rules.MaintenanceError
import it.marcocalbucci.pitlane.domain.rules.MaintenanceErrorCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MaintenanceFormErrorsTest {

    private val errors = listOf(
        MaintenanceError(MaintenanceErrorCode.TitleEmpty),
        MaintenanceError(MaintenanceErrorCode.MissingTarget, DueUnit.Date),
        MaintenanceError(MaintenanceErrorCode.TargetOutOfRange, DueUnit.Km),
        MaintenanceError(MaintenanceErrorCode.WarningNegative, DueUnit.Km),
        MaintenanceError(MaintenanceErrorCode.IntervalTooHigh, DueUnit.Hours),
        MaintenanceError(MaintenanceErrorCode.DuplicateUnit, DueUnit.Km),
        MaintenanceError(MaintenanceErrorCode.NoInterval),
        MaintenanceError(MaintenanceErrorCode.NoDue),
    )

    @Test
    fun errorsOfTheWholeFormHaveNoUnit() {
        assertEquals(MaintenanceErrorCode.TitleEmpty, MaintenanceFormErrors.find(errors, FormField.Title))
        assertEquals(MaintenanceErrorCode.NoInterval, MaintenanceFormErrors.find(errors, FormField.Periodic))
        assertEquals(MaintenanceErrorCode.NoDue, MaintenanceFormErrors.find(errors, FormField.Dues))
    }

    @Test
    fun theSameCodeOnTwoUnitsIsNotMerged() {
        val both = listOf(
            MaintenanceError(MaintenanceErrorCode.MissingTarget, DueUnit.Date),
            MaintenanceError(MaintenanceErrorCode.MissingTarget, DueUnit.Km),
        )
        assertEquals(MaintenanceErrorCode.MissingTarget, MaintenanceFormErrors.find(both, FormField.Target, DueUnit.Date))
        assertEquals(MaintenanceErrorCode.MissingTarget, MaintenanceFormErrors.find(both, FormField.Target, DueUnit.Km))
        assertNull(MaintenanceFormErrors.find(both, FormField.Target, DueUnit.Hours))
    }

    @Test
    fun eachCodeLandsOnItsOwnFieldOfItsUnit() {
        assertEquals(MaintenanceErrorCode.TargetOutOfRange, MaintenanceFormErrors.find(errors, FormField.Target, DueUnit.Km))
        assertEquals(MaintenanceErrorCode.WarningNegative, MaintenanceFormErrors.find(errors, FormField.Warning, DueUnit.Km))
        assertEquals(MaintenanceErrorCode.IntervalTooHigh, MaintenanceFormErrors.find(errors, FormField.Interval, DueUnit.Hours))
        assertEquals(MaintenanceErrorCode.DuplicateUnit, MaintenanceFormErrors.find(errors, FormField.Unit, DueUnit.Km))
        assertNull(MaintenanceFormErrors.find(errors, FormField.Warning, DueUnit.Date))
    }

    @Test
    fun everyDomainCodeHasAField() {
        MaintenanceErrorCode.entries.forEach { code ->
            MaintenanceFormErrors.fieldOf(MaintenanceError(code)) // exhaustive `when`: no exception
        }
    }
}
