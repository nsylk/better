plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.better.core.vehicle"
}

dependencies {
    api(project(":core:shell"))

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
