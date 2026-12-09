package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.PeriodicityChoice
import org.junit.Assert.assertEquals
import org.junit.Test

class ReopeningRulesTest {
    private fun after(choice: PeriodicityChoice, current: Periodicity) =
        ReopeningRules.periodicityAfter(choice, current)

    @Test
    fun aNotPeriodicClosureReopensWithoutPeriodicity() {
        assertEquals(Periodicity.None, after(PeriodicityChoice.NotPeriodic, Periodicity.None))
    }

    @Test
    fun aKeptClosureReopensWithoutPeriodicity() {
        assertEquals(Periodicity.None, after(PeriodicityChoice.Kept, Periodicity.None))
    }

    @Test
    fun aSuspendedClosureBecomesActiveAgain() {
        assertEquals(Periodicity.Active, after(PeriodicityChoice.Suspended, Periodicity.Suspended))
    }

    @Test
    fun aSuspensionAlreadyRemovedOrReactivatedStaysNone() {
        assertEquals(Periodicity.None, after(PeriodicityChoice.Suspended, Periodicity.None))
    }
}
