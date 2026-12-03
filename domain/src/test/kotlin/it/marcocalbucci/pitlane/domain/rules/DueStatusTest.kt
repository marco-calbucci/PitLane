package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.fakes.TEST_TODAY
import it.marcocalbucci.pitlane.domain.fakes.dateDue
import it.marcocalbucci.pitlane.domain.fakes.hoursDue
import it.marcocalbucci.pitlane.domain.fakes.kmDue
import it.marcocalbucci.pitlane.domain.fakes.testMaintenance
import it.marcocalbucci.pitlane.domain.fakes.testReading
import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.MaintenanceDue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DueStatusTest {
    private val today = TEST_TODAY

    private fun current(km: Long, hours: Long? = null) =
        CurrentReadings.from(listOf(testReading("r", today, km * 1_000, hoursS = hours?.times(3_600))))

    private fun state(due: MaintenanceDue, current: CurrentReadings = current(1_000), usesHours: Boolean = true) =
        DueStatus.evaluateDue(due, current, usesHours, today).state

    @Test
    fun warningBoundsAreInclusive() {
        assertEquals(DueState.Overdue, state(kmDue(999)))
        assertEquals(DueState.DueSoon, state(kmDue(1_000)))
        assertEquals(DueState.DueSoon, state(kmDue(1_500)))
        assertEquals(DueState.OnTime, state(kmDue(1_501)))
    }

    @Test
    fun dateDistanceIsInDays() {
        val evaluation = DueStatus.evaluateDue(dateDue(today.plusDays(31)), CurrentReadings.Empty, false, today)
        assertEquals(31L, evaluation.distance)
        assertEquals(DueState.OnTime, evaluation.state)
        assertEquals(DueState.DueSoon, state(dateDue(today)))
        assertEquals(DueState.Overdue, state(dateDue(today.minusDays(1))))
    }

    @Test
    fun zeroWarningIsDueSoonOnlyAtDistanceZero() {
        assertEquals(DueState.DueSoon, state(kmDue(1_000, warningKm = 0)))
        assertEquals(DueState.OnTime, state(kmDue(1_001, warningKm = 0)))
    }

    @Test
    fun notComputableWithoutReadingOrWithoutHours() {
        assertEquals(DueState.NotComputable, state(kmDue(10), CurrentReadings.Empty))
        assertEquals(DueState.NotComputable, state(hoursDue(10), current(1_000)))
        assertEquals(DueState.NotComputable, state(hoursDue(10), current(1_000, 5), usesHours = false))
        assertNull(DueStatus.evaluateDue(kmDue(10), CurrentReadings.Empty, true, today).urgency)
    }

    @Test
    fun hoursExampleFromTheDomainRules() {
        val evaluation = DueStatus.evaluateDue(hoursDue(1_300, warning = 100), current(0, 1_210), true, today)
        assertEquals(90L * 3_600, evaluation.distance)
        assertEquals(DueState.DueSoon, evaluation.state)
    }

    @Test
    fun theFirstDeadlineReachedWins() {
        val overview = DueStatus.evaluate(listOf(hoursDue(1_300), kmDue(5_000)), current(5_100, 1_210), true, today)
        assertEquals(DueState.Overdue, overview.state)
        assertEquals(DueUnit.Km, overview.leading?.due?.unit)
    }

    @Test
    fun notComputableRowDoesNotDecide() {
        val overview = DueStatus.evaluate(listOf(hoursDue(10), kmDue(9_000)), current(1_000), true, today)
        assertEquals(DueState.OnTime, overview.state)
        assertEquals(DueState.NotComputable, overview.dues.last().state)
    }

    @Test
    fun zeroWarningUsesTheDefaultWarningAsDenominator() {
        val km = DueStatus.evaluateDue(kmDue(750, warningKm = 0), current(1_000), true, today)
        assertEquals(-0.5, km.urgency!!, 1e-9)
        val date = DueStatus.evaluateDue(dateDue(today.minusDays(30), warning = 0), current(0), true, today)
        assertEquals(-1.0, date.urgency!!, 1e-9)
        val hours = DueStatus.evaluateDue(hoursDue(90, warning = 0), current(0, 100), true, today)
        assertEquals(-2.0, hours.urgency!!, 1e-9)
    }

    @Test
    fun listIsSortedByBandThenUrgencyThenTitleThenId() {
        val current = current(1_000)
        fun item(id: String, title: String, due: MaintenanceDue) = MaintenanceListItem(
            testMaintenance(due, id = id, title = title),
            DueStatus.evaluate(listOf(due), current, false, today),
        )
        val items = listOf(
            item("none", "A", hoursDue(10)),
            item("ontime", "A", kmDue(5_000)),
            item("soon", "A", kmDue(1_100)),
            item("over-small", "A", kmDue(900)),
            item("over-big", "Z", dateDue(today.minusDays(60))),
            item("tie-2", " beta ", kmDue(900)),
            item("tie-1", "Beta", kmDue(900)),
        )

        assertEquals(
            listOf("over-big", "over-small", "tie-1", "tie-2", "soon", "ontime", "none"),
            DueStatus.sort(items).map { it.entry.id },
        )
    }

    @Test
    fun noDuesIsNotComputable() {
        assertEquals(DueState.NotComputable, DueStatus.evaluate(emptyList(), current(1), true, today).state)
    }

    @Test
    fun titleNormalizationTrimsAndIgnoresCase() {
        assertEquals("candela", MaintenanceTitle.normalize("  CaNdEla "))
        assertEquals(MaintenanceTitle.normalize("Olio"), MaintenanceTitle.normalize(" olio\t"))
    }
}
