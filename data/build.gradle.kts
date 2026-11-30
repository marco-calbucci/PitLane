// Android library: database, backup, files. SQLDelight arrives in Step 3.
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "it.marcocalbucci.it.marcocalbucci.pitlane.data"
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

dependencies {
    implementation(project(":domain"))
}
