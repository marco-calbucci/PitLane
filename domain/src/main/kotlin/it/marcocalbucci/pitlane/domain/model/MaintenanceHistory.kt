package it.marcocalbucci.pitlane.domain.model

import java.time.Instant
import java.time.LocalDate

enum class PeriodicityChoice { NotPeriodic, Kept, Suspended }

/** The work linked to a closure, as the history shows it. An archived work is [Alive]. */
sealed interface LinkedWork {
    data object None : LinkedWork

    data class Alive(val workId: String) : LinkedWork

    /** Deleted, or already purged: the row must show "lavoro eliminato". */
    data object Deleted : LinkedWork
}

/**
 * One closure in the history. [workId] and [hadLinkedWork] are set by "Crea lavoro"; the deletion
 * of the work keeps both, and only the purge clears [workId]. [linkedWorkAlive] is read from the
 * join with `work` and is not a column of the history table.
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

    val linkedWork: LinkedWork
        get() = when {
            !hadLinkedWork -> LinkedWork.None
            workId != null && linkedWorkAlive -> LinkedWork.Alive(workId)
            else -> LinkedWork.Deleted
        }

    /** True when the row must show "lavoro eliminato". */
    val workDeleted: Boolean get() = linkedWork == LinkedWork.Deleted

    companion object {
        /** Official order: `closed_on DESC, created_at DESC, id DESC`. */
        val OfficialOrder: Comparator<HistoryEntry> =
            compareByDescending<HistoryEntry> { it.closedOn }
                .thenByDescending { it.createdAt }
                .thenByDescending { it.id }
    }
}
