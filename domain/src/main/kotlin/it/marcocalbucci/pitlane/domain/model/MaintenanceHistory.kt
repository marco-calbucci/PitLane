package it.marcocalbucci.pitlane.domain.model

import java.time.Instant
import java.time.LocalDate

enum class PeriodicityChoice { NotPeriodic, Kept, Suspended }

/**
 * One closure in the history. [workId] and [hadLinkedWork] stay at their defaults until works exist.
 * [linkedWorkAlive] is read from the join with `work` and is not a column of the history table.
 */
data class HistoryEntry(
    val id: String,
    val motorcycleId: String,
    val maintenanceId: String,
    val title: String,
    val closedOn: LocalDate,
    val kmM: Long,
    val hoursS: Long?,
    val periodicityChoice: PeriodicityChoice,
    val createdAt: Instant,
    val workId: String? = null,
    val hadLinkedWork: Boolean = false,
    val linkedWorkAlive: Boolean = false,
) {
    init {
        require(kmM >= 0)
        require(hoursS == null || hoursS >= 0)
        require(workId == null || hadLinkedWork)
    }

    /** True when the row must show "lavoro eliminato". */
    val workDeleted: Boolean get() = hadLinkedWork && (workId == null || !linkedWorkAlive)

    companion object {
        /** Official order: `closed_on DESC, created_at DESC, id DESC`. */
        val OfficialOrder: Comparator<HistoryEntry> =
            compareByDescending<HistoryEntry> { it.closedOn }
                .thenByDescending { it.createdAt }
                .thenByDescending { it.id }
    }
}
