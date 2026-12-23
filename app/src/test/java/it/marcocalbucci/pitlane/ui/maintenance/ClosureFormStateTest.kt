package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.DueInput
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.Maintenance
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.OdometerReading
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.ReadingInput
import it.marcocalbucci.pitlane.domain.model.ReadingSource
import it.marcocalbucci.pitlane.domain.rules.NextDues
import it.marcocalbucci.pitlane.domain.rules.ReadingError
import it.marcocalbucci.pitlane.domain.usecase.CloseMaintenanceResult
import it.marcocalbucci.pitlane.domain.usecase.ClosureCheckResult
import it.marcocalbucci.pitlane.domain.usecase.ClosureInput
import it.marcocalbucci.pitlane.domain.usecase.ClosurePreview
import it.marcocalbucci.pitlane.ui.counters.ReadingFormError
import it.marcocalbucci.pitlane.ui.counters.ReadingFormState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ClosureFormStateTest {

    private val now = Instant.parse("2026-12-08T10:00:00.000Z")
    private val today = LocalDate.of(2026, 12, 8)

    private fun blank() = ClosureFormState(ReadingFormState(today = today))

    private fun reading(kmM: Long, hoursS: Long?) = OdometerReading(
        id = "r",
        motorcycleId = "moto",
        readingDate = today.minusDays(3),
        kmM = kmM,
        hoursS = hoursS,
        notes = null,
        source = ReadingSource.Manual,
        createdAt = now,
    )

    private fun current(kmM: Long, hoursS: Long?): CurrentReadings = CurrentReadings.from(listOf(reading(kmM, hoursS)))

    private val kmDue = DueInput(DueUnit.Km, targetAmount = 15_000_000L, warning = 500_000L, intervalAmount = 3_000_000L)

    private fun preview(next: NextDues?, ask: Boolean = true) = ClosurePreview(
        entry = MaintenanceWithDues(
            Maintenance(
                id = "m",
                motorcycleId = "moto",
                title = "Olio",
                notes = null,
                status = MaintenanceStatus.Open,
                periodicity = if (next == null) Periodicity.None else Periodicity.Active,
                askKeepPeriodicity = ask,
                createdAt = now,
            ),
            emptyList(),
        ),
        values = ReadingInput(today, 12_000_000L),
        next = next,
        counterProposal = null,
        usesHours = true,
    )

    @Test
    fun theDateIsTodayAndTheFieldsComeFromTheCurrentReadings() {
        val state = blank().prefilled(current(12_430_000L, 214L * 3_600L + 1_800L), usesHours = true)
        assertEquals(today, state.form.date)
        assertEquals("12430", state.form.km)
        assertEquals("214,5", state.form.hours)
        assertFalse(state.loading)
    }

    @Test
    fun wholeHoursHaveNoDecimal() {
        assertEquals("214", blank().prefilled(current(1_000L, 214L * 3_600L), usesHours = true).form.hours)
    }

    @Test
    fun withoutReadingsTheFieldsStayEmpty() {
        val state = blank().prefilled(CurrentReadings.Empty, usesHours = true)
        assertEquals("", state.form.km)
        assertEquals("", state.form.hours)
        assertFalse(state.loading)
    }

    @Test
    fun withoutHoursTheHoursAreNeitherPrefilledNorRead() {
        val state = blank().prefilled(current(12_000_000L, 3_600L), usesHours = false)
        assertEquals("", state.form.hours)
        assertEquals(
            ClosureParse.Valid(ClosureInput(today, 12_000_000L, null)),
            state.withHours("5").parse(usesHours = false),
        )
    }

    @Test
    fun theInputFollowsTheRulesOfAReading() {
        val state = blank().withKm("12430,7").withHours("12.5")
        assertEquals("12430", state.form.km)
        assertEquals("12,5", state.form.hours)
        assertEquals(
            ClosureParse.Valid(ClosureInput(today, 12_430_000L, 45_000L)),
            state.parse(usesHours = true),
        )
    }

    @Test
    fun kmAreMandatory() {
        assertEquals(
            ClosureParse.Invalid(setOf(ReadingFormError.KmEmpty)),
            blank().parse(usesHours = true),
        )
    }

    @Test
    fun aNonPeriodicMaintenanceOnlyCloses() {
        assertEquals(ClosureCase.NotPeriodic, closureCaseOf(preview(next = null)))
    }

    @Test
    fun aPeriodicThatAsksOffersBothChoices() {
        assertEquals(ClosureCase.Ask, closureCaseOf(preview(NextDues(listOf(kmDue), emptySet()))))
    }

    @Test
    fun anAutomaticPeriodicOnlyCloses() {
        assertEquals(ClosureCase.Automatic, closureCaseOf(preview(NextDues(listOf(kmDue), emptySet()), ask = false)))
    }

    @Test
    fun withoutANextDeadlineOnlySuspensionIsLeft() {
        val next = NextDues(emptyList(), setOf(DueUnit.Hours))
        assertEquals(ClosureCase.NoNextDue, closureCaseOf(preview(next, ask = true)))
        assertEquals(ClosureCase.NoNextDue, closureCaseOf(preview(next, ask = false)))
    }

    @Test
    fun aLostHoursRepetitionIsReported() {
        val ready = ClosureCheckResult.Ready(preview(NextDues(listOf(kmDue), setOf(DueUnit.Hours))))
        assertTrue(blank().withCheck(ready).losesHoursRepetition)
        assertFalse(blank().losesHoursRepetition)
    }

    @Test
    fun theCounterSwitchIsOffAndIsResetGoingBack() {
        val onSummary = blank().withKm("12000").withCheck(ClosureCheckResult.Ready(preview(next = null)))
        assertFalse(onSummary.updateCounter)
        val back = onSummary.withUpdateCounter(true).backToForm()
        assertNull(back.preview)
        assertFalse(back.updateCounter)
        assertEquals("12000", back.form.km)
    }

    @Test
    fun domainErrorsGoBackToTheFields() {
        val state = blank().withCheck(ClosureCheckResult.Invalid(listOf(ReadingError.DateInFuture)))
        assertNull(state.preview)
        assertEquals(setOf(ReadingFormError.DateInFuture), state.form.errors)
    }

    @Test
    fun aMaintenanceNoLongerOpenBlocksThePanel() {
        val state = blank().withCloseResult(CloseMaintenanceResult.Rejected(ClosureCheckResult.NotOpen))
        assertEquals(ClosureBlock.NotOpen, state.blocked)
        assertFalse(state.closed)
    }
}
