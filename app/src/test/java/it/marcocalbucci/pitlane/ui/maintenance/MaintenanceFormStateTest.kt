package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.Maintenance
import it.marcocalbucci.pitlane.domain.model.MaintenanceDue
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.rules.MaintenanceError
import it.marcocalbucci.pitlane.domain.rules.MaintenanceErrorCode
import it.marcocalbucci.pitlane.domain.usecase.SaveMaintenanceResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MaintenanceFormStateTest {

    private fun entry(status: MaintenanceStatus) = MaintenanceWithDues(
        Maintenance(
            id = "m",
            motorcycleId = "moto",
            title = "Olio",
            notes = null,
            status = status,
            periodicity = Periodicity.None,
            askKeepPeriodicity = true,
            createdAt = Instant.parse("2026-12-05T10:00:00.000Z"),
        ),
        listOf(MaintenanceDue("k", "m", DueUnit.Km, null, 1_000_000L, 500_000L, null, null)),
    )

    private val saving = MaintenanceFormState(title = "Olio", busy = true)

    @Test
    fun savedAndInvalidResults() {
        assertTrue(saving.afterSave(SaveMaintenanceResult.Saved(entry(MaintenanceStatus.Open))).saved)

        val errors = listOf(MaintenanceError(MaintenanceErrorCode.TitleEmpty))
        val invalid = saving.afterSave(SaveMaintenanceResult.Invalid(errors))
        assertEquals(errors, invalid.errors)
        assertTrue(invalid.canSave)
    }

    @Test
    fun notEditableAndNotFoundBlockTheFormAndAreNotAGenericFailure() {
        val notEditable = saving.afterSave(SaveMaintenanceResult.NotEditable)
        val notFound = saving.afterSave(SaveMaintenanceResult.MaintenanceNotFound)

        assertEquals(MaintenanceFormBlock.NotEditable, notEditable.blocked)
        assertEquals(MaintenanceFormBlock.NotFound, notFound.blocked)
        listOf(notEditable, notFound).forEach {
            assertFalse(it.failed)
            assertFalse(it.busy)
            assertFalse(it.canSave)
        }
    }

    @Test
    fun aMissingMotorcycleIsAGenericFailure() {
        val state = saving.afterSave(SaveMaintenanceResult.MotorcycleNotFound)

        assertTrue(state.failed)
        assertEquals(null, state.blocked)
    }

    @Test
    fun theEditFormStartsFromTheMaintenanceOrFromABlock() {
        val open = MaintenanceFormState.forEdit(entry(MaintenanceStatus.Open))
        assertEquals("Olio", open.title)
        assertTrue(open.canSave)

        assertEquals(
            MaintenanceFormBlock.NotEditable,
            MaintenanceFormState.forEdit(entry(MaintenanceStatus.Closed)).blocked,
        )
        assertEquals(MaintenanceFormBlock.NotFound, MaintenanceFormState.forEdit(null).blocked)
    }

    @Test
    fun nothingCanBeSavedWhileLoading() {
        assertFalse(MaintenanceFormState(loading = true).canSave)
    }
}
