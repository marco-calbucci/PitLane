package it.marcocalbucci.pitlane

import android.content.Context

/**
 * Manual dependency wiring (stack-v1.md): one instance, created by [PitlaneApplication].
 * Database, repositories and use cases are added here from Step 3 on.
 */
class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    /** App version read from the package: it is written only in app/build.gradle.kts. */
    @Suppress("DEPRECATION")
    val appVersionName: String =
        appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName.orEmpty()
}
