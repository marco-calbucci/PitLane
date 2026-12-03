package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.fakes.TEST_TODAY
import it.marcocalbucci.pitlane.domain.fakes.dateDue
import it.marcocalbucci.pitlane.domain.fakes.hoursDue
import it.marcocalbucci.pitlane.domain.fakes.kmDue
import it.marcocalbucci.pitlane.domain.fakes.testMaintenance
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class StaleRelevanceTest {
    private val both = StaleFlags(km = true, hours = true)

    @Test
    fun noMaintenanceMeansNoWarning() {
        assertEquals(StaleFlags.None, StaleRelevance.restrict(both, emptyList(), true))
    }

    @Test
    fun dateOnlyMaintenanceUsesNoCounter() {
        val list = listOf(testMaintenance(dateDue(TEST_TODAY)))
        assertEquals(StaleFlags.None, StaleRelevance.restrict(both, list, true))
    }

    @Test
    fun onlyTheUsedQuantitiesRemain() {
        val km = listOf(testMaintenance(kmDue(1)))
        assertEquals(StaleFlags(km = true, hours = false), StaleRelevance.restrict(both, km, true))
        val hours = listOf(testMaintenance(hoursDue(1)))
        assertEquals(StaleFlags(km = false, hours = true), StaleRelevance.restrict(both, hours, true))
    }

    @Test
    fun hoursAreIgnoredWhenTheMotorcycleDoesNotUseThem() {
        val list = listOf(testMaintenance(hoursDue(1)))
        assertEquals(StaleFlags.None, StaleRelevance.restrict(both, list, false))
    }

    @Test
    fun closedMaintenancesDoNotCount() {
        val list = listOf(testMaintenance(kmDue(1), status = MaintenanceStatus.Closed))
        assertEquals(StaleFlags.None, StaleRelevance.restrict(both, list, true))
    }

    @Test
    fun aFreshValueIsNeverFlagged() {
        val list = listOf(testMaintenance(kmDue(1), hoursDue(1)))
        assertEquals(StaleFlags.None, StaleRelevance.restrict(StaleFlags.None, list, true))
    }
}
