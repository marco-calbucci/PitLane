package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.IntervalDateUnit
import it.marcocalbucci.pitlane.domain.rules.MaintenanceErrorCode
import it.marcocalbucci.pitlane.domain.rules.MaintenanceValidator
import it.marcocalbucci.pitlane.domain.rules.Validation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MaintenanceFormMapperTest {

    private fun validate(state: MaintenanceFormState, usesHours: Boolean = true): List<MaintenanceErrorCode> =
        when (val result = MaintenanceValidator.validate(MaintenanceFormMapper.toInput(state, usesHours), usesHours)) {
            is Validation.Invalid -> result.errors.map { it.code }
            is Validation.Valid -> emptyList()
        }

    @Test
    fun kmAreConvertedToMetersAndHoursToSeconds() {
        val state = MaintenanceFormState(
            title = "Olio",
            km = DueFieldState(enabled = true, target = "12430", warning = "500"),
            hours = DueFieldState(enabled = true, target = "214,5", warning = "5"),
        )
        val dues = MaintenanceFormMapper.toInput(state, usesHours = true).dues.associateBy { it.unit }

        assertEquals(12_430_000L, dues.getValue(DueUnit.Km).targetAmount)
        assertEquals(500_000L, dues.getValue(DueUnit.Km).warning)
        assertEquals(772_200L, dues.getValue(DueUnit.Hours).targetAmount) // 214,5 h x 3600 s
        assertEquals(18_000L, dues.getValue(DueUnit.Hours).warning)
    }

    @Test
    fun intervalsAreDroppedWhenNotPeriodic() {
        val state = MaintenanceFormState(
            title = "Olio",
            periodic = false,
            km = DueFieldState(enabled = true, target = "12430", warning = "500", interval = "1000"),
        )
        assertNull(MaintenanceFormMapper.toInput(state, usesHours = false).dues.single().intervalAmount)
    }

    @Test
    fun periodicIntervalsAreKeptWithTheDateUnit() {
        val state = MaintenanceFormState(
            title = "Revisione",
            periodic = true,
            km = DueFieldState(enabled = false),
            date = DueFieldState(enabled = true, target = "01-06-2027", warning = "30", interval = "6"),
            dateIntervalUnit = IntervalDateUnit.Months,
        )
        val due = MaintenanceFormMapper.toInput(state, usesHours = false).dues.single()

        assertEquals(LocalDate.of(2027, 6, 1), due.targetDate)
        assertEquals(6L, due.intervalAmount)
        assertEquals(IntervalDateUnit.Months, due.intervalDateUnit)
        assertTrue(validate(state, usesHours = false).isEmpty())
    }

    @Test
    fun hoursAreIgnoredWhenTheMotorcycleDoesNotUseThem() {
        val state = MaintenanceFormState(
            title = "Catena",
            km = DueFieldState(enabled = true, target = "5000", warning = "500"),
            hours = DueFieldState(enabled = true, target = "10", warning = "5"),
        )
        val units = MaintenanceFormMapper.toInput(state, usesHours = false).dues.map { it.unit }
        assertEquals(listOf(DueUnit.Km), units)
    }

    @Test
    fun blankTitleIsRejectedByTheDomain() {
        val state = MaintenanceFormState(
            title = "   ",
            km = DueFieldState(enabled = true, target = "100", warning = "500"),
        )
        assertTrue(validate(state, usesHours = false).contains(MaintenanceErrorCode.TitleEmpty))
    }

    @Test
    fun impossibleDateIsRejectedByTheDomain() {
        val state = MaintenanceFormState(
            title = "Filtro",
            date = DueFieldState(enabled = true, target = "31-02-2027", warning = "30"),
            km = DueFieldState(enabled = false),
        )
        assertTrue(validate(state, usesHours = false).contains(MaintenanceErrorCode.TargetOutOfRange))
    }

    @Test
    fun periodicWithoutIntervalIsRejectedByTheDomain() {
        val state = MaintenanceFormState(
            title = "Olio",
            periodic = true,
            km = DueFieldState(enabled = true, target = "12430", warning = "500"),
        )
        assertTrue(validate(state, usesHours = false).contains(MaintenanceErrorCode.NoInterval))
    }
}
