package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.DueInput
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.Maintenance
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.rules.NextDues
import it.marcocalbucci.pitlane.domain.rules.ReactivationMode
import it.marcocalbucci.pitlane.domain.usecase.ReactivationCheckResult
import it.marcocalbucci.pitlane.domain.usecase.ReactivationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ReactivationStateTest {

    private val entry = MaintenanceWithDues(
        Maintenance(
            id = "m",
            motorcycleId = "moto",
            title = "Olio",
            notes = null,
            status = MaintenanceStatus.Closed,
            periodicity = Periodicity.Suspended,
            askKeepPeriodicity = true,
            createdAt = Instant.parse("2026-12-08T10:00:00.000Z"),
        ),
        emptyList(),
    )

    private fun ready(targetM: Long, skipped: Set<DueUnit> = emptySet()) = ReactivationCheckResult.Ready(
        entry,
        NextDues(
            listOf(DueInput(DueUnit.Km, targetAmount = targetM, warning = 500_000L, intervalAmount = 3_000_000L)),
            skipped,
        ),
    )

    private fun both(now: ReactivationCheckResult, after: ReactivationCheckResult) =
        mapOf(ReactivationMode.Now to now, ReactivationMode.AfterInterval to after)

    @Test
    fun bothChoicesHaveTheirOwnPreview() {
        val state = ReactivationState().withChecks(both(ready(10_000_000L), ready(13_000_000L)))
        assertFalse(state.loading)
        assertNull(state.notComputable)
        assertEquals(listOf(ReactivationMode.Now, ReactivationMode.AfterInterval), state.options.map { it.mode })
        assertEquals(listOf(10_000_000L, 13_000_000L), state.options.map { it.dues.single().targetAmount })
    }

    @Test
    fun skippedUnitsAreReportedOnce() {
        val skipped = setOf(DueUnit.Hours)
        val state = ReactivationState().withChecks(both(ready(1L, skipped), ready(2L, skipped)))
        assertEquals(skipped, state.skippedUnits)
    }

    @Test
    fun whenNothingIsComputableThereIsNoChoice() {
        val none = ReactivationCheckResult.NoComputableDue(setOf(DueUnit.Km))
        val state = ReactivationState().withChecks(both(none, none))
        assertTrue(state.options.isEmpty())
        assertEquals(setOf(DueUnit.Km), state.notComputable)
    }

    @Test
    fun aMaintenanceNoLongerSuspendedBlocksThePanel() {
        val state = ReactivationState().withChecks(
            both(ReactivationCheckResult.NotSuspended, ReactivationCheckResult.NotSuspended),
        )
        assertEquals(ReactivationBlock.NotSuspended, state.blocked)
        assertTrue(state.options.isEmpty())
    }

    @Test
    fun aSuccessfulReactivationKeepsTheOptionsAndIsDone() {
        val loaded = ReactivationState().withChecks(both(ready(1L), ready(2L))).copy(busy = true)
        val state = loaded.withResult(ReactivationResult.Reactivated(entry, emptySet()))
        assertTrue(state.done)
        assertFalse(state.busy)
        assertEquals(2, state.options.size)
    }

    @Test
    fun aRejectedReactivationExplainsWhy() {
        val loaded = ReactivationState().withChecks(both(ready(1L), ready(2L)))
        val state = loaded.withResult(
            ReactivationResult.Rejected(ReactivationCheckResult.MaintenanceNotFound),
        )
        assertEquals(ReactivationBlock.NotFound, state.blocked)
        assertFalse(state.done)
    }

    @Test
    fun aMissingMotorcycleBlocksThePanel() {
        val state = ReactivationState().withChecks(
            both(ReactivationCheckResult.MotorcycleNotFound, ReactivationCheckResult.MotorcycleNotFound),
        )
        assertEquals(ReactivationBlock.NotFound, state.blocked)
        assertFalse(state.loading)
        assertTrue(state.options.isEmpty())
    }

    @Test
    fun withoutRepetitionsTheSkippedSetIsEmpty() {
        val none = ReactivationCheckResult.NoComputableDue(emptySet())
        val state = ReactivationState().withChecks(both(none, none))
        assertTrue(state.options.isEmpty())
        assertEquals(emptySet<DueUnit>(), state.notComputable)
    }

    @Test
    fun aRejectionWithNothingComputableRemovesTheChoices() {
        val loaded = ReactivationState().withChecks(both(ready(1L), ready(2L))).copy(busy = true)
        val state = loaded.withResult(
            ReactivationResult.Rejected(ReactivationCheckResult.NoComputableDue(setOf(DueUnit.Km))),
        )
        assertTrue(state.options.isEmpty())
        assertEquals(setOf(DueUnit.Km), state.notComputable)
        assertFalse(state.busy)
        assertFalse(state.done)
    }

    @Test
    fun aRejectionBecauseNoLongerSuspendedBlocksThePanel() {
        val loaded = ReactivationState().withChecks(both(ready(1L), ready(2L))).copy(busy = true)
        val state = loaded.withResult(ReactivationResult.Rejected(ReactivationCheckResult.NotSuspended))
        assertEquals(ReactivationBlock.NotSuspended, state.blocked)
        assertTrue(state.options.isEmpty())
        assertFalse(state.busy)
        assertFalse(state.done)
    }

    @Test
    fun aRejectionWithAReadyCheckIsAGenericFailure() {
        val loaded = ReactivationState().withChecks(both(ready(1L), ready(2L))).copy(busy = true)
        val state = loaded.withResult(ReactivationResult.Rejected(ready(1L)))
        assertTrue(state.failed)
        assertEquals(2, state.options.size)
        assertNull(state.blocked)
        assertFalse(state.busy)
        assertFalse(state.done)
    }
}
