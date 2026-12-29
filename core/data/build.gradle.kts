plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.better.core.data"

    // android.util.Log в тестах JVM не нужен.
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    api(project(":core:shell"))
    api(project(":core:vehicle"))
    api(project(":core:pip"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.datastore.preferences)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
