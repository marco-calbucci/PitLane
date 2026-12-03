package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.fakes.TEST_TODAY
import it.marcocalbucci.pitlane.domain.model.DueInput
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.IntervalDateUnit
import it.marcocalbucci.pitlane.domain.model.MaintenanceInput
import it.marcocalbucci.pitlane.domain.rules.MaintenanceErrorCode as Code
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MaintenanceValidatorTest {
    private val km = DueInput(DueUnit.Km, targetAmount = 1_000_000, warning = 500_000)
    private val hours = DueInput(DueUnit.Hours, targetAmount = 36_000, warning = 18_000)
    private val date = DueInput(DueUnit.Date, targetDate = TEST_TODAY, warning = 30)

    private fun input(vararg dues: DueInput, title: String = "Candela", periodic: Boolean = false) =
        MaintenanceInput(title = title, periodic = periodic, dues = dues.toList())

    private fun codes(input: MaintenanceInput, usesHours: Boolean = true): List<Code> =
        when (val result = MaintenanceValidator.validate(input, usesHours)) {
            is Validation.Valid -> emptyList()
            is Validation.Invalid -> result.errors.map { it.code }
        }

    private fun valid(input: MaintenanceInput): MaintenanceInput =
        (MaintenanceValidator.validate(input, true) as Validation.Valid).value

    @Test
    fun textIsNormalized() {
        val result = valid(input(km, title = "  Olio ").copy(notes = "   "))
        assertEquals("Olio", result.title)
        assertNull(result.notes)
    }

    @Test
    fun titleIsMandatoryAndAtMost80Characters() {
        assertEquals(listOf(Code.TitleEmpty), codes(input(km, title = "  ")))
        assertEquals(emptyList<Code>(), codes(input(km, title = "a".repeat(80))))
        assertEquals(listOf(Code.TitleTooLong), codes(input(km, title = "a".repeat(81))))
    }

    @Test
    fun atLeastOneDueAndOnePerUnit() {
        assertEquals(listOf(Code.NoDue), codes(input()))
        assertEquals(listOf(Code.DuplicateUnit), codes(input(km, km)))
    }

    @Test
    fun hoursOnlyIfTheMotorcycleUsesThem() {
        assertEquals(listOf(Code.HoursNotAllowed), codes(input(hours), usesHours = false))
        assertEquals(emptyList<Code>(), codes(input(hours)))
    }

    @Test
    fun targetsMustMatchTheUnit() {
        assertEquals(listOf(Code.MissingTarget), codes(input(km.copy(targetAmount = null))))
        assertEquals(listOf(Code.MissingTarget), codes(input(date.copy(targetDate = null))))
        assertEquals(listOf(Code.UnexpectedTarget), codes(input(km.copy(targetDate = TEST_TODAY))))
        assertEquals(listOf(Code.UnexpectedTarget), codes(input(date.copy(targetAmount = 1))))
    }

    @Test
    fun limitsFollowTheReadingLimits() {
        assertEquals(emptyList<Code>(), codes(input(km.copy(targetAmount = ReadingLimits.MAX_KM_M))))
        assertEquals(listOf(Code.TargetOutOfRange), codes(input(km.copy(targetAmount = ReadingLimits.MAX_KM_M + 1))))
        assertEquals(listOf(Code.TargetOutOfRange), codes(input(hours.copy(targetAmount = -1))))
    }

    @Test
    fun warningCanBeZeroButNotNegative() {
        assertEquals(emptyList<Code>(), codes(input(km.copy(warning = 0))))
        assertEquals(listOf(Code.WarningNegative), codes(input(km.copy(warning = -1))))
    }

    @Test
    fun pastDeadlinesAreAllowed() {
        assertEquals(emptyList<Code>(), codes(input(date.copy(targetDate = TEST_TODAY.minusYears(1)))))
    }

    @Test
    fun periodicNeedsAtLeastOnePositiveInterval() {
        assertEquals(listOf(Code.NoInterval), codes(input(km, periodic = true)))
        assertEquals(listOf(Code.IntervalNotPositive), codes(input(km.copy(intervalAmount = 0), periodic = true)))
        assertEquals(emptyList<Code>(), codes(input(km.copy(intervalAmount = 1), date, periodic = true)))
    }

    @Test
    fun dateIntervalNeedsItsUnit() {
        assertEquals(
            listOf(Code.MissingIntervalDateUnit),
            codes(input(date.copy(intervalAmount = 1), periodic = true)),
        )
        assertEquals(
            listOf(Code.IntervalTooHigh),
            codes(input(date.copy(intervalAmount = 101, intervalDateUnit = IntervalDateUnit.Years), periodic = true)),
        )
    }

    @Test
    fun intervalsAreDroppedWhenNotPeriodic() {
        val result = valid(input(date.copy(intervalAmount = 1, intervalDateUnit = IntervalDateUnit.Months)))
        assertNull(result.dues.single().intervalAmount)
        assertNull(result.dues.single().intervalDateUnit)
    }

    @Test
    fun hiddenHoursRowsAreKeptAndCountAsDeadlines() {
        val result = MaintenanceValidator.validate(input(), usesHours = false, hiddenDues = listOf(hours))
        assertEquals(listOf(hours), (result as Validation.Valid).value.dues)
    }
}
