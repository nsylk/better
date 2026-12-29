plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.better.core.pip"

    // Surface и Log в тестах JVM нужны только как заглушки.
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    api(project(":core:shell"))

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
