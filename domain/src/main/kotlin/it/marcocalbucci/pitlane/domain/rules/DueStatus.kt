package it.marcocalbucci.pitlane.domain.rules

import it.marcocalbucci.pitlane.domain.model.CurrentReadings
import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.MaintenanceDue
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The declaration order is the urgency band order. */
enum class DueState { Overdue, DueSoon, OnTime, NotComputable }

/** [distance] is in days, meters or seconds; negative = overdue; null = not computable. */
data class DueEvaluation(
    val due: MaintenanceDue,
    val state: DueState,
    val distance: Long?,
) {
    /**
     * Distance divided by the warning of the row. With a warning of 0 the default warning of the
     * unit is used, so that days, meters and seconds stay comparable.
     */
    val urgency: Double?
        get() = distance?.let {
            val denominator = due.warning.takeIf { w -> w > 0 } ?: MaintenanceDefaults.warningFor(due.unit)
            it.toDouble() / denominator.toDouble()
        }
}

/** [dues] from the most to the least urgent. */
data class DueOverview(val dues: List<DueEvaluation>) {
    /** The row that decides the overall state ("the first reached wins"). */
    val leading: DueEvaluation? get() = dues.firstOrNull()
    val state: DueState get() = leading?.state ?: DueState.NotComputable
}

data class MaintenanceListItem(
    val entry: MaintenanceWithDues,
    val overview: DueOverview,
)

object DueStatus {
    private val rowOrder: Comparator<DueEvaluation> =
        compareBy<DueEvaluation> { it.state }
            .thenBy { it.urgency ?: Double.MAX_VALUE }
            .thenBy { it.due.unit }

    private val listOrder: Comparator<MaintenanceListItem> =
        compareBy<MaintenanceListItem> { it.overview.state }
            .thenBy { it.overview.leading?.urgency ?: Double.MAX_VALUE }
            .thenBy { MaintenanceTitle.normalize(it.entry.maintenance.title) }
            .thenBy { it.entry.id }

    fun evaluateDue(
        due: MaintenanceDue,
        current: CurrentReadings,
        usesHours: Boolean,
        today: LocalDate,
    ): DueEvaluation {
        val distance: Long? = when (due.unit) {
            DueUnit.Date -> due.targetDate?.let { ChronoUnit.DAYS.between(today, it) }
            DueUnit.Km -> difference(due.targetAmount, current.km?.kmM)
            DueUnit.Hours -> if (usesHours) difference(due.targetAmount, current.hours?.hoursS) else null
        }
        val state = when {
            distance == null -> DueState.NotComputable
            distance < 0 -> DueState.Overdue
            distance <= due.warning -> DueState.DueSoon
            else -> DueState.OnTime
        }
        return DueEvaluation(due, state, distance)
    }

    fun evaluate(
        dues: List<MaintenanceDue>,
        current: CurrentReadings,
        usesHours: Boolean,
        today: LocalDate,
    ): DueOverview =
        DueOverview(dues.map { evaluateDue(it, current, usesHours, today) }.sortedWith(rowOrder))

    /** Band, then relative urgency, then normalized title, then id. */
    fun sort(items: List<MaintenanceListItem>): List<MaintenanceListItem> = items.sortedWith(listOrder)

    private fun difference(target: Long?, value: Long?): Long? =
        if (target == null || value == null) null else target - value
}
