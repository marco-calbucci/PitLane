// Android library: database (SQLDelight), backup, files.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.sqldelight)
}

android {
    namespace = "it.marcocalbucci.pitlane.data"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

sqldelight {
    databases {
        create("PitlaneDatabase") {
            packageName.set("it.marcocalbucci.pitlane.data.db")
            // Schema snapshots (1.db, 2.db, ...) used to verify hand-written migrations.
            schemaOutputDirectory.set(file("src/main/sqldelight/databases"))
            verifyMigrations.set(true)
        }
    }
}

dependencies {
    implementation(project(":domain"))
    implementation(libs.sqldelight.android.driver)
    implementation(libs.sqldelight.coroutines.extensions)
    implementation(libs.kotlinx.coroutines.core)
    // Backup data.json and manifest.json, built as a JSON tree (no compiler plugin).
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.exifinterface)

    // JVM/JDBC tests only: no androidTest dependencies in :data.
    testImplementation(libs.junit)
    testImplementation(libs.sqldelight.sqlite.driver)
}
