package it.marcocalbucci.pitlane

import android.app.Application

class PitlaneApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
