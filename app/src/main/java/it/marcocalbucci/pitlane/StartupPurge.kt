package it.marcocalbucci.pitlane

import it.marcocalbucci.pitlane.data.purge.PurgeResult
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Purge of the trash at app start: it runs at most once per instance, and [PitlaneApplication]
 * keeps one instance per process. A failure is only logged, so the next start tries again;
 * cancellation is always rethrown.
 */
class StartupPurge(
    private val purge: suspend () -> PurgeResult,
    private val logWarning: (String) -> Unit,
    private val logError: (String, Exception) -> Unit,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) {
    private val started = AtomicBoolean(false)

    suspend fun run() {
        if (!started.compareAndSet(false, true)) return
        withContext(ioContext) {
            try {
                val retained = purge().retainedFiles
                if (retained.isNotEmpty()) {
                    logWarning("Trash purge kept ${retained.size} file(s): ${retained.joinToString()}")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logError("Trash purge failed, it will be retried at the next start", e)
            }
        }
    }
}
