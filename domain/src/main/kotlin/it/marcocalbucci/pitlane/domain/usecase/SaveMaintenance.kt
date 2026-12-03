package it.marcocalbucci.pitlane.domain.usecase

import it.marcocalbucci.pitlane.domain.model.DueUnit
import it.marcocalbucci.pitlane.domain.model.Maintenance
import it.marcocalbucci.pitlane.domain.model.MaintenanceInput
import it.marcocalbucci.pitlane.domain.model.MaintenanceStatus
import it.marcocalbucci.pitlane.domain.model.MaintenanceWithDues
import it.marcocalbucci.pitlane.domain.model.Periodicity
import it.marcocalbucci.pitlane.domain.model.toInput
import it.marcocalbucci.pitlane.domain.repository.MaintenanceRepository
import it.marcocalbucci.pitlane.domain.repository.MotorcycleRepository
import it.marcocalbucci.pitlane.domain.rules.MaintenanceError
import it.marcocalbucci.pitlane.domain.rules.MaintenanceValidator
import it.marcocalbucci.pitlane.domain.rules.Validation
import it.marcocalbucci.pitlane.domain.service.IdGenerator
import it.marcocalbucci.pitlane.domain.service.TimeProvider

sealed interface SaveMaintenanceResult {
    data class Saved(val entry: MaintenanceWithDues) : SaveMaintenanceResult

    data class Invalid(val errors: List<MaintenanceError>) : SaveMaintenanceResult

    data object MotorcycleNotFound : SaveMaintenanceResult

    data object MaintenanceNotFound : SaveMaintenanceResult

    /** Only open maintenances can be edited. */
    data object NotEditable : SaveMaintenanceResult
}

class CreateMaintenance(
    private val motorcycles: MotorcycleRepository,
    private val maintenances: MaintenanceRepository,
    private val ids: IdGenerator,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(motorcycleId: String, input: MaintenanceInput): SaveMaintenanceResult {
        val motorcycle = motorcycles.find(motorcycleId) ?: return SaveMaintenanceResult.MotorcycleNotFound
        val valid = when (val result = MaintenanceValidator.validate(input, motorcycle.usesHours)) {
            is Validation.Invalid -> return SaveMaintenanceResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        val now = time.now()
        val id = ids.newId()
        val entry = MaintenanceWithDues(
            maintenance = Maintenance(
                id = id,
                motorcycleId = motorcycleId,
                title = valid.title,
                notes = valid.notes,
                status = MaintenanceStatus.Open,
                periodicity = if (valid.periodic) Periodicity.Active else Periodicity.None,
                askKeepPeriodicity = valid.askKeepPeriodicity,
                createdAt = now,
            ),
            dues = valid.dues.map { it.toDue(ids.newId(), id) },
        )
        maintenances.create(entry, now)
        return SaveMaintenanceResult.Saved(entry)
    }
}

class UpdateMaintenance(
    private val motorcycles: MotorcycleRepository,
    private val maintenances: MaintenanceRepository,
    private val ids: IdGenerator,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(maintenanceId: String, input: MaintenanceInput): SaveMaintenanceResult {
        val old = maintenances.find(maintenanceId) ?: return SaveMaintenanceResult.MaintenanceNotFound
        if (old.maintenance.status != MaintenanceStatus.Open) return SaveMaintenanceResult.NotEditable
        val motorcycle = motorcycles.find(old.maintenance.motorcycleId)
            ?: return SaveMaintenanceResult.MotorcycleNotFound
        // Hours rows are invisible when hours are off: editing must not delete them.
        val hidden = if (motorcycle.usesHours) {
            emptyList()
        } else {
            old.dues.filter { it.unit == DueUnit.Hours }.map { it.toInput() }
        }
        val valid = when (val result = MaintenanceValidator.validate(input, motorcycle.usesHours, hidden)) {
            is Validation.Invalid -> return SaveMaintenanceResult.Invalid(result.errors)
            is Validation.Valid -> result.value
        }
        val entry = MaintenanceWithDues(
            maintenance = old.maintenance.copy(
                title = valid.title,
                notes = valid.notes,
                periodicity = if (valid.periodic) Periodicity.Active else Periodicity.None,
                askKeepPeriodicity = valid.askKeepPeriodicity,
            ),
            dues = valid.dues.map { due ->
                val id = old.dues.firstOrNull { it.unit == due.unit }?.id ?: ids.newId()
                due.toDue(id, maintenanceId)
            },
        )
        maintenances.update(entry, time.now())
        return SaveMaintenanceResult.Saved(entry)
    }
}
