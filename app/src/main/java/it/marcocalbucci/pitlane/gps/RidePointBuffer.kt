package it.marcocalbucci.pitlane.gps

import it.marcocalbucci.pitlane.domain.model.RidePoint

/**
 * In-memory queue of the points not yet written. It asks for a flush at [maxPoints] points, or when
 * the oldest waiting point is [maxAgeMs] old. Pure code: "now" is passed in (a monotonic clock in
 * milliseconds), and nothing here is thread-safe: [RideRecordingController] serializes the access.
 */
class RidePointBuffer(
    private val maxPoints: Int = MAX_POINTS,
    private val maxAgeMs: Long = MAX_AGE_MS,
) {
    private val points = ArrayList<RidePoint>()
    private var oldestAddedAtMs = 0L

    val size: Int get() = points.size

    fun isEmpty(): Boolean = points.isEmpty()

    fun add(point: RidePoint, nowMs: Long) {
        if (points.isEmpty()) oldestAddedAtMs = nowMs
        points += point
    }

    /** True if the buffer holds [maxPoints] points, or holds at least one that has waited [maxAgeMs]. */
    fun isDue(nowMs: Long): Boolean =
        points.size >= maxPoints || (points.isNotEmpty() && nowMs - oldestAddedAtMs >= maxAgeMs)

    /** Empties the buffer and returns its points in the order they were added. */
    fun drain(): List<RidePoint> {
        val batch = points.toList()
        points.clear()
        return batch
    }

    /**
     * Puts back, before the points added meanwhile, a batch that could not be written. The age of the
     * oldest point is kept as it was, so the buffer stays due and the write is retried at the next chance.
     */
    fun requeue(batch: List<RidePoint>) {
        points.addAll(0, batch)
    }

    companion object {
        const val MAX_POINTS = 10
        const val MAX_AGE_MS = 30_000L
    }
}
