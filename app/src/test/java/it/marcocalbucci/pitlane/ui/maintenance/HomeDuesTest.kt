package it.marcocalbucci.pitlane.ui.maintenance

import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.Maintenance
import it.marcocalbucci.pitlane.domain.model.MaintenanceDue
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.rules.DueEvaluation
import it.marcocalbucci.pitlane.domain.rules.DueOverview
import it.marcocalbucci.pitlane.domain.rules.DueState
import it.marcocalbucci.pitlane.domain.rules.MaintenanceListItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class HomeDuesTest {

    private fun item(id: String, state: DueState): MaintenanceListItem {
        val maintenance = Maintenance(
            id = id,
            motorcycleId = "moto",
            title = "Voce $id",
            notes = null,
            status = MaintenanceStatus.Open,
            periodicity = Periodicity.None,
            askKeepPeriodicity = true,
            createdAt = Instant.parse("2026-12-05T10:00:00.000Z"),
        )
        val due = MaintenanceDue(
            id = "due-$id",
            maintenanceId = id,
            unit = DueUnit.Km,
            targetDate = null,
            targetAmount = 1L,
            warning = 1L,
            intervalAmount = null,
            intervalDateUnit = null,
        )
        val distance = if (state == DueState.NotComputable) null else 0L
        return MaintenanceListItem(
            entry = MaintenanceWithDues(maintenance, listOf(due)),
            overview = DueOverview(listOf(DueEvaluation(due, state, distance))),
        )
    }

    private fun ids(items: List<MaintenanceListItem>) = items.map { it.entry.id }

    @Test
    fun itemsAreGroupedByState() {
        val dues = HomeDues.from(
            listOf(
                item("a", DueState.Overdue),
                item("b", DueState.DueSoon),
                item("c", DueState.OnTime),
                item("d", DueState.NotComputable),
            ),
        )
        assertEquals(listOf("a"), ids(dues.overdue))
        assertEquals(listOf("b"), ids(dues.dueSoon))
        assertEquals(listOf("c", "d"), ids(dues.upcoming))
    }

    @Test
    fun overdueAndDueSoonAreNeverLimited() {
        val items = (1..5).map { item("o$it", DueState.Overdue) } + (1..4).map { item("s$it", DueState.DueSoon) }
        val dues = HomeDues.from(items)
        assertEquals(5, dues.overdue.size)
        assertEquals(4, dues.dueSoon.size)
    }

    @Test
    fun upcomingAreLimitedToThreeKeepingTheOrder() {
        val dues = HomeDues.from((1..5).map { item("t$it", DueState.OnTime) })
        assertEquals(listOf("t1", "t2", "t3"), ids(dues.upcoming))
    }

    @Test
    fun notComputableComeAfterTheOnesOnTime() {
        val dues = HomeDues.from(
            listOf(item("n", DueState.NotComputable), item("t1", DueState.OnTime), item("t2", DueState.OnTime)),
        )
        assertEquals(listOf("t1", "t2", "n"), ids(dues.upcoming))
    }

    @Test
    fun notComputableAreLeftOutWhenThereAreManyOnTime() {
        val dues = HomeDues.from(
            (1..3).map { item("t$it", DueState.OnTime) } + item("n", DueState.NotComputable),
        )
        assertEquals(listOf("t1", "t2", "t3"), ids(dues.upcoming))
    }

    @Test
    fun allClearHoldsWithoutOverdueAndDueSoon() {
        assertTrue(HomeDues.from(emptyList()).allClear)
        assertTrue(HomeDues.from(listOf(item("t", DueState.OnTime), item("n", DueState.NotComputable))).allClear)
    }

    @Test
    fun upcomingStayVisibleWhenAllIsClear() {
        val dues = HomeDues.from(listOf(item("t", DueState.OnTime)))
        assertTrue(dues.allClear)
        assertEquals(listOf("t"), ids(dues.upcoming))
    }

    @Test
    fun allClearIsFalseWithOneOverdueOrOneDueSoon() {
        assertFalse(HomeDues.from(listOf(item("a", DueState.Overdue))).allClear)
        assertFalse(HomeDues.from(listOf(item("b", DueState.DueSoon))).allClear)
    }
}
