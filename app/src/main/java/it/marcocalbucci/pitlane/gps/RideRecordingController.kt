package it.marcocalbucci.pitlane.gps

import it.marcocalbucci.pitlane.domain.model.RecordingRide
import it.marcocalbucci.pitlane.domain.model.RidePoint
import it.marcocalbucci.pitlane.domain.usecase.AppendRidePointsResult
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Where the points are written: in the app it is `AppendRidePoints` of `:domain`. */
fun interface RidePointWriter {
    suspend fun append(rideId: String, points: List<RidePoint>): AppendRidePointsResult
}

/** Starts and stops the foreground GPS service. Kept as a port so the controller stays pure JVM code. */
interface GpsServiceLauncher {
    /** False if the service could not be started (no location permission, start not allowed). */
    fun start(): Boolean

    /** Stops the service and, with it, the location updates. Safe to call when it is not running. */
    fun stop()
}

enum class BeginResult {
    Started,

    /** A ride is already being recorded here: nothing changed. */
    AlreadyRecording,

    /** The service could not be started: no ride is being recorded here. */
    CannotStart,
}

sealed interface StopRecordingResult {
    /** Nothing was being recorded: nothing was stopped and nothing was written. */
    data object NotRecording : StopRecordingResult

    /** The service is stopped and every waiting point is written ([flushedPoints] may be 0). */
    data class Stopped(val flushedPoints: Int) : StopRecordingResult

    /**
     * The service is stopped and the recording is closed here, but [lostPoints] waiting points could
     * not be written (the write failed, or the ride is no longer recording). The caller finishes
     * with the points that are stored.
     */
    data class FlushFailed(val lostPoints: Int) : StopRecordingResult
}

/**
 * The one place that knows which ride is being recorded by the GPS service. Every state change goes
 * through one [Mutex], so samples, the periodic flush and the stop calls never interleave.
 *
 * Only this controller writes points while recording; `:domain` and `:data` are not touched by the
 * service. The points reach `AppendRidePoints` in batches of 10 or after 30 seconds ([RidePointBuffer]).
 *
 * [elapsedRealtimeMs] is a monotonic clock in milliseconds (in the app `SystemClock.elapsedRealtime`).
 */
class RideRecordingController(
    private val writer: RidePointWriter,
    private val launcher: GpsServiceLauncher,
    private val elapsedRealtimeMs: () -> Long,
) {
    private val mutex = Mutex()
    private var session: RideRecordingSession? = null

    /** True from [begin] until the recording is stopped. Read by the service when it starts. */
    @Volatile
    var isRecording: Boolean = false
        private set

    /**
     * Starts following [ride] (already inserted as `recording`) and starts the service. [firstSeq] is
     * for a ride that already has points.
     */
    suspend fun begin(ride: RecordingRide, firstSeq: Int = 0): BeginResult = mutex.withLock {
        if (session != null) return@withLock BeginResult.AlreadyRecording
        session = RideRecordingSession(ride, firstSeq = firstSeq)
        isRecording = true
        val started = try {
            launcher.start()
        } catch (error: Exception) {
            clearLocked()
            throw error
        }
        if (!started) {
            clearLocked()
            return@withLock BeginResult.CannotStart
        }
        BeginResult.Started
    }

    /** One fix from the service. Ignored if nothing is being recorded. */
    suspend fun onLocation(sample: GpsSample) {
        mutex.withLock {
            val current = session ?: return@withLock
            val now = elapsedRealtimeMs()
            if (!current.accept(sample, now)) return@withLock
            flushIfDueLocked(current, now)
        }
    }

    /** Periodic call from the service: writes the waiting points if they have waited long enough. */
    suspend fun flushIfDue() {
        mutex.withLock {
            val current = session ?: return@withLock
            flushIfDueLocked(current, elapsedRealtimeMs())
        }
    }

    /**
     * Ends the recording before the ride is saved. In this order: the service is stopped (no more
     * fixes), the waiting points are written and awaited, the state is cleared. Only then may the
     * caller call `FinishRideRecording`. Calling it again does nothing ([StopRecordingResult.NotRecording]).
     */
    suspend fun stopAndFlush(): StopRecordingResult = mutex.withLock {
        val current = session ?: return@withLock StopRecordingResult.NotRecording
        launcher.stop()
        val batch = current.takeBatch()
        val flushed = if (batch.isEmpty()) {
            true
        } else {
            try {
                when (writer.append(current.rideId, batch)) {
                    is AppendRidePointsResult.Appended, AppendRidePointsResult.NothingToAppend -> true
                    AppendRidePointsResult.NotRecording, AppendRidePointsResult.InvalidSequence -> false
                }
            } catch (error: CancellationException) {
                clearLocked()
                throw error
            } catch (error: Exception) {
                false
            }
        }
        clearLocked()
        if (flushed) StopRecordingResult.Stopped(batch.size) else StopRecordingResult.FlushFailed(batch.size)
    }

    /**
     * Hook for the deletion of a motorcycle: if the ride being recorded belongs to it, stops the
     * service and forgets the session WITHOUT writing anything. The ride and its points are discarded
     * physically by the cascade of the motorcycle (`softDeleteCascade`), so a write here would only
     * fight with it. Call it before the deletion. True if a recording was stopped.
     */
    suspend fun stopIfRecordingFor(motorcycleId: String): Boolean = mutex.withLock {
        val current = session ?: return@withLock false
        if (current.motorcycleId != motorcycleId) return@withLock false
        launcher.stop()
        clearLocked()
        true
    }

    private suspend fun flushIfDueLocked(current: RideRecordingSession, nowMs: Long) {
        if (!current.isFlushDue(nowMs)) return
        val batch = current.takeBatch()
        if (batch.isEmpty()) return
        val result = try {
            writer.append(current.rideId, batch)
        } catch (error: CancellationException) {
            current.requeue(batch)
            throw error
        } catch (error: Exception) {
            current.requeue(batch)
            return
        }
        when (result) {
            is AppendRidePointsResult.Appended, AppendRidePointsResult.NothingToAppend -> Unit
            // The ride is gone (deleted, or saved elsewhere): there is nothing left to record.
            AppendRidePointsResult.NotRecording -> {
                launcher.stop()
                clearLocked()
            }
            // The batch can never be written: it is dropped, the recording goes on.
            AppendRidePointsResult.InvalidSequence -> Unit
        }
    }

    private fun clearLocked() {
        session = null
        isRecording = false
    }
}
