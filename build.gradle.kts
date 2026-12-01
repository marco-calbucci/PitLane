// Top-level build file: plugins declared once, applied in the modules.
// SQLDelight is applied only in :data to avoid root classpath conflicts with AGP 9.5.3.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
