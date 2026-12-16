package it.marcocalbucci.pitlane

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class PitlaneApplication : Application() {

    lateinit var container: AppContainer
        private set

    /** For the work that must outlive the screens (imports of attachments). Never cancelled. */
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this, applicationScope)
    }
}
