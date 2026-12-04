package it.marcocalbucci.pitlane.domain.fakes

import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.HistoryEntry
import it.marcocalbucci.pitlane.domain.model.IntervalDateUnit
import it.marcocalbucci.pitlane.domain.model.Maintenance
import it.marcocalbucci.pitlane.domain.model.MaintenanceDue
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.repository.ClosurePlan
import it.marcocalbucci.pitlane.domain.repository.MaintenanceRepository
import it.marcocalbucci.pitlane.domain.repository.ReactivationPlan
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

fun dateDue(
    target: LocalDate,
    warning: Long = 30,
    interval: Long? = null,
    intervalUnit: IntervalDateUnit? = if (interval != null) IntervalDateUnit.Days else null,
    id: String = "due-date",
): MaintenanceDue = MaintenanceDue(id, "m-1", DueUnit.Date, target, null, warning, interval, intervalUnit)

fun kmDue(targetKm: Long, warningKm: Long = 500, intervalKm: Long? = null, id: String = "due-km"): MaintenanceDue =
    MaintenanceDue(
        id, "m-1", DueUnit.Km, null, targetKm * 1_000, warningKm * 1_000, intervalKm?.times(1_000), null,
    )

fun hoursDue(target: Long, warning: Long = 5, interval: Long? = null, id: String = "due-hours"): MaintenanceDue =
    MaintenanceDue(
        id, "m-1", DueUnit.Hours, null, target * 3_600, warning * 3_600, interval?.times(3_600), null,
    )

fun testMaintenance(
    vararg dues: MaintenanceDue,
    id: String = "m-1",
    title: String = "Candela",
    status: MaintenanceStatus = MaintenanceStatus.Open,
    periodicity: Periodicity = Periodicity.None,
    askKeep: Boolean = true,
    motorcycleId: String = "moto-1",
    notes: String? = null,
): MaintenanceWithDues = MaintenanceWithDues(
    Maintenance(id, motorcycleId, title, notes, status, periodicity, askKeep, TEST_NOW),
    dues.map { it.copy(maintenanceId = id) },
)

class FakeMaintenanceRepository(
    private val odometer: FakeOdometerRepository,
    initial: List<MaintenanceWithDues> = emptyList(),
) : MaintenanceRepository {
    private val entries = MutableStateFlow(initial)
    private val historyState = MutableStateFlow(emptyList<HistoryEntry>())

    val all: List<MaintenanceWithDues> get() = entries.value
    val history: List<HistoryEntry> get() = historyState.value

    /** When true, [applyClosure] and [applyReactivation] refuse the plan and write nothing. */
    var rejectPlans: Boolean = false

    fun byId(id: String): MaintenanceWithDues? = entries.value.firstOrNull { it.id == id }

    fun addHistory(entry: HistoryEntry) {
        historyState.value = historyState.value + entry
    }

    override fun observeOpen(motorcycleId: String): Flow<List<MaintenanceWithDues>> =
        entries.map { list ->
            list.filter {
                it.maintenance.motorcycleId == motorcycleId && it.maintenance.status == MaintenanceStatus.Open
            }
        }

    override fun observeSuspended(motorcycleId: String): Flow<List<MaintenanceWithDues>> =
        entries.map { list ->
            list.filter {
                it.maintenance.motorcycleId == motorcycleId && it.maintenance.periodicity == Periodicity.Suspended
            }
        }

    override fun observeDetail(id: String): Flow<MaintenanceWithDues?> =
        entries.map { list -> list.firstOrNull { it.id == id } }

    override fun observeHistory(motorcycleId: String): Flow<List<HistoryEntry>> =
        historyState.map { list ->
            list.filter { it.motorcycleId == motorcycleId }.sortedWith(HistoryEntry.OfficialOrder)
        }

    override suspend fun find(id: String): MaintenanceWithDues? = byId(id)

    override suspend fun create(entry: MaintenanceWithDues, now: Instant) {
        entries.value = entries.value + entry
    }

    override suspend fun update(entry: MaintenanceWithDues, now: Instant) {
        // Contract of the port: nothing is written if the maintenance is not open any more.
        if (byId(entry.id)?.maintenance?.status != MaintenanceStatus.Open) return
        entries.value = entries.value.map { if (it.id == entry.id) entry else it }
    }

    override suspend fun softDelete(id: String, now: Instant) {
        entries.value = entries.value.filterNot { it.id == id }
        historyState.value = historyState.value.filterNot { it.maintenanceId == id }
    }

    override suspend fun clearPeriodicity(id: String, now: Instant) {
        entries.value = entries.value.map {
            if (it.id == id) it.copy(maintenance = it.maintenance.copy(periodicity = Periodicity.None)) else it
        }
    }

    override suspend fun countOpenWithHoursDue(motorcycleId: String): Int =
        entries.value.count { entry ->
            entry.maintenance.motorcycleId == motorcycleId &&
                entry.maintenance.status == MaintenanceStatus.Open &&
                entry.dues.any { it.unit == DueUnit.Hours }
        }

    override suspend fun applyClosure(plan: ClosurePlan): Boolean {
        if (rejectPlans) return false
        val old = byId(plan.maintenanceId) ?: return false
        if (old.maintenance.status != MaintenanceStatus.Open) return false
        val closed = old.copy(
            maintenance = old.maintenance.copy(
                status = MaintenanceStatus.Closed,
                periodicity = plan.closedPeriodicity,
            ),
        )
        entries.value = entries.value.map { if (it.id == closed.id) closed else it } + listOfNotNull(plan.renewal)
        addHistory(plan.history)
        plan.reading?.let { odometer.insert(it) }
        return true
    }

    override suspend fun applyReactivation(plan: ReactivationPlan): Boolean {
        if (rejectPlans) return false
        val old = byId(plan.suspendedId) ?: return false
        if (old.maintenance.periodicity != Periodicity.Suspended) return false
        clearPeriodicity(old.id, plan.now)
        entries.value = entries.value + plan.reactivated
        return true
    }
}
