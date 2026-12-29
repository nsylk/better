plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "dev.better.core.cluster"
}

dependencies {
    api(project(":core:pip"))
    api(project(":core:vehicle"))
}
