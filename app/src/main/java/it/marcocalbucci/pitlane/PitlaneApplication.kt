package it.marcocalbucci.pitlane

import android.app.Application
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PitlaneApplication : Application() {

    lateinit var container: AppContainer
        private set

    /**
     * For the work that must outlive the screens (imports of attachments, purge of the trash).
     * Never cancelled.
     */
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val startupPurge = StartupPurge(
        purge = { container.purgeTrash() },
        logWarning = { message -> Log.w(PURGE_TAG, message) },
        logError = { message, error -> Log.w(PURGE_TAG, message, error) },
    )

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this, applicationScope)
        applicationScope.launch { startupPurge.run() }
    }

    private companion object {
        const val PURGE_TAG = "StartupPurge"
    }
}
