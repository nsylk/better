plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "dev.better.core.design"
    buildFeatures { compose = true }
    testOptions.unitTests.all {
        it.systemProperty("better.root", rootProject.projectDir.absolutePath)
        it.inputs.dir(rootProject.file("design/icons"))
        it.inputs.file(rootProject.file("design/tokens.json"))
    }
}

dependencies {
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.foundation)
    api(libs.androidx.compose.material3)
    api(libs.androidx.compose.ui.tooling.preview)
    debugApi(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.serialization.json)
}
