package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Motorcycle
import it.marcocalbucci.pitlane.domain.repository.MaintenanceRepository
import it.marcocalbucci.pitlane.domain.repository.OdometerRepository
import it.marcocalbucci.pitlane.domain.rules.DueOverview
import it.marcocalbucci.pitlane.domain.rules.DueStatus
import it.marcocalbucci.pitlane.domain.rules.MaintenanceListItem
import it.marcocalbucci.pitlane.domain.rules.MaintenanceTitle
import it.marcocalbucci.pitlane.domain.service.TimeProvider
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** "Today" is read when each value is emitted; the flows do not re-emit at midnight. */
class ObserveMaintenances(
    private val maintenances: MaintenanceRepository,
    private val odometer: OdometerRepository,
    private val time: TimeProvider,
) {
    /** Open maintenances sorted by urgency. */
    fun open(motorcycle: Motorcycle): Flow<List<MaintenanceListItem>> =
        combine(
            maintenances.observeOpen(motorcycle.id),
            odometer.observeCurrent(motorcycle.id),
        ) { entries, current ->
            val today = time.today()
            DueStatus.sort(
                entries.map {
                    MaintenanceListItem(it, DueStatus.evaluate(it.dues, current, motorcycle.usesHours, today))
                },
            )
        }

    fun suspended(motorcycleId: String): Flow<List<MaintenanceWithDues>> =
        maintenances.observeSuspended(motorcycleId)
}

/** [overview] is null for a closed maintenance: deadlines count only while it is open. */
data class MaintenanceDetail(
    val entry: MaintenanceWithDues,
    val overview: DueOverview?,
    /**
     * History rows with the same normalized title as the maintenance (the previous cycles of a
     * periodic one, which have other ids), plus the rows with its own id, so that its own row stays
     * visible after a rename. Two different maintenances with the same title share their rows.
     */
    val history: List<HistoryEntry>,
)

class ObserveMaintenanceDetail(
    private val maintenances: MaintenanceRepository,
    private val odometer: OdometerRepository,
    private val time: TimeProvider,
) {
    /** Emits null when the maintenance does not exist (or belongs to another motorcycle). */
    operator fun invoke(motorcycle: Motorcycle, maintenanceId: String): Flow<MaintenanceDetail?> =
        combine(
            maintenances.observeDetail(maintenanceId),
            odometer.observeCurrent(motorcycle.id),
            maintenances.observeHistory(motorcycle.id),
        ) { entry, current, history ->
            if (entry == null || entry.maintenance.motorcycleId != motorcycle.id) {
                null
            } else {
                val title = MaintenanceTitle.normalize(entry.maintenance.title)
                MaintenanceDetail(
                    entry = entry,
                    overview = if (entry.maintenance.status == MaintenanceStatus.Open) {
                        DueStatus.evaluate(entry.dues, current, motorcycle.usesHours, time.today())
                    } else {
                        null
                    },
                    history = history.filter { row ->
                        row.maintenanceId == maintenanceId || MaintenanceTitle.normalize(row.title) == title
                    },
                )
            }
        }
}

/**
 * Null fields do not filter. The period bounds are inclusive. [maintenanceTitle] is compared with
 * the title of the history row after normalization ([MaintenanceTitle.normalize]), so the cycles of
 * a periodic maintenance (different ids, same title) are grouped; a renamed maintenance and two
 * different maintenances with the same title are grouped by their title too.
 */
data class HistoryFilter(
    val maintenanceTitle: String? = null,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
)

class ObserveMaintenanceHistory(private val maintenances: MaintenanceRepository) {
    operator fun invoke(motorcycleId: String, filter: HistoryFilter = HistoryFilter()): Flow<List<HistoryEntry>> =
        maintenances.observeHistory(motorcycleId).map { list ->
            val title = filter.maintenanceTitle?.let { MaintenanceTitle.normalize(it) }
            list.filter { row ->
                (title == null || MaintenanceTitle.normalize(row.title) == title) &&
                    (filter.from == null || !row.closedOn.isBefore(filter.from)) &&
                    (filter.to == null || !row.closedOn.isAfter(filter.to))
            }
        }
}
