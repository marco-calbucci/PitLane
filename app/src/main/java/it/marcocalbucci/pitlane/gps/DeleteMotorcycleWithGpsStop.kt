package it.marcocalbucci.pitlane.gps

/**
 * Deletion of a motorcycle from the app (7k). If the ride being recorded belongs to it, the GPS
 * session is stopped first, WITHOUT writing anything; then the domain deletion runs. The ride and its
 * points are discarded by `softDeleteCascade`, so nothing is written twice. If the deletion fails the
 * ride stays in `recording` and the recovery at the next start offers Save or Discard.
 *
 * Pure Kotlin: in the app [stopIfRecordingFor] is `RideRecordingController.stopIfRecordingFor` and
 * [deleteMotorcycle] is `DeleteMotorcycle` of `:domain`.
 */
class DeleteMotorcycleWithGpsStop(
    private val stopIfRecordingFor: suspend (motorcycleId: String) -> Boolean,
    private val deleteMotorcycle: suspend (motorcycleId: String) -> Unit,
) {
    suspend operator fun invoke(id: String) {
        stopIfRecordingFor(id)
        deleteMotorcycle(id)
    }
}
