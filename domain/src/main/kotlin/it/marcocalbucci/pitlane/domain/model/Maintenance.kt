package it.marcocalbucci.pitlane.domain.model

import java.time.Instant
import java.time.LocalDate

/** The declaration order is also the tie-break order between rows of the same maintenance. */
enum class DueUnit { Date, Km, Hours }

enum class IntervalDateUnit { Days, Months, Years }

enum class MaintenanceStatus { Open, Closed }

enum class Periodicity { None, Active, Suspended }

/** A live (not deleted) maintenance. The `require`s mirror the CHECKs of the schema. */
data class Maintenance(
    val id: String,
    val motorcycleId: String,
    val title: String,
    val notes: String?,
    val status: MaintenanceStatus,
    val periodicity: Periodicity,
    val askKeepPeriodicity: Boolean,
    val createdAt: Instant,
) {
    init {
        require(title.isNotBlank()) { "title is blank" }
        require(periodicity != Periodicity.Active || status == MaintenanceStatus.Open)
        require(periodicity != Periodicity.Suspended || status == MaintenanceStatus.Closed)
    }
}

/**
 * One deadline row. [targetDate] is used only by [DueUnit.Date]; [targetAmount] is in meters (km)
 * or seconds (hours). [warning] is in days, meters or seconds. A null [intervalAmount] means that
 * this unit is not repeated. The `require`s mirror the CHECKs of the schema.
 */
data class MaintenanceDue(
    val id: String,
    val maintenanceId: String,
    val unit: DueUnit,
    val targetDate: LocalDate?,
    val targetAmount: Long?,
    val warning: Long,
    val intervalAmount: Long?,
    val intervalDateUnit: IntervalDateUnit?,
) {
    init {
        if (unit == DueUnit.Date) {
            require(targetDate != null && targetAmount == null)
        } else {
            require(targetDate == null && targetAmount != null)
        }
        require(warning >= 0)
        require(intervalAmount == null || intervalAmount > 0)
        require((intervalDateUnit != null) == (unit == DueUnit.Date && intervalAmount != null))
    }
}

data class MaintenanceWithDues(
    val maintenance: Maintenance,
    val dues: List<MaintenanceDue>,
) {
    val id: String get() = maintenance.id
}

/** A deadline as entered (or computed) before it gets an id. Not validated. */
data class DueInput(
    val unit: DueUnit,
    val targetDate: LocalDate? = null,
    val targetAmount: Long? = null,
    val warning: Long,
    val intervalAmount: Long? = null,
    val intervalDateUnit: IntervalDateUnit? = null,
) {
    /** Call only on validated or computed input. */
    fun toDue(id: String, maintenanceId: String): MaintenanceDue = MaintenanceDue(
        id = id,
        maintenanceId = maintenanceId,
        unit = unit,
        targetDate = targetDate,
        targetAmount = targetAmount,
        warning = warning,
        intervalAmount = intervalAmount,
        intervalDateUnit = intervalDateUnit,
    )
}

fun MaintenanceDue.toInput(): DueInput = DueInput(
    unit = unit,
    targetDate = targetDate,
    targetAmount = targetAmount,
    warning = warning,
    intervalAmount = intervalAmount,
    intervalDateUnit = intervalDateUnit,
)

/** Data of the create / edit form. */
data class MaintenanceInput(
    val title: String,
    val notes: String? = null,
    val periodic: Boolean,
    val askKeepPeriodicity: Boolean = true,
    val dues: List<DueInput>,
)
