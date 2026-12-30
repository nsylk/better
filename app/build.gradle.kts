plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "dev.better.launcher"

    defaultConfig {
        applicationId = "dev.better.launcher"
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        // Сборка для машины: Compose без отладочного режима заметно быстрее, отладочных команд в ней нет.
        // Ключ отладочный, поэтому она ставится поверх app-debug.apk, а настройки сохраняются.
        release { signingConfig = signingConfigs.getByName("debug") }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions.unitTests {
        isIncludeAndroidResources = true
        all { test ->
            // Снимки экранов: ./gradlew :app:testDebugUnitTest -Pscreens. Без флага тесты снимков пропускаются.
            val screens = providers.gradleProperty("screens")
            test.inputs.property("screens", screens.orElse("off"))
            screens.orNull?.let { filter ->
                test.systemProperty("better.screens", filter.ifEmpty { "all" })
                test.systemProperty("better.screens.dir", rootProject.file("docs/screens").absolutePath)
            }
            test.systemProperty("roborazzi.test.record", "true")
            test.systemProperty("robolectric.graphicsMode", "NATIVE")
            test.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            test.systemProperty("better.root", rootProject.projectDir.absolutePath)
            test.maxHeapSize = "2g"
            test.maxParallelForks = 2
        }
    }

    lint {
        // targetSdk 33 задан спецификацией: приложение ставится через ADB, а не через магазин.
        disable += "ExpiredTargetSdkVersion"
        disable += "OldTargetApi"
    }
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":core:shell"))
    implementation(project(":core:vehicle"))
    implementation(project(":core:pip"))
    implementation(project(":core:cluster"))
    implementation(project(":core:data"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(libs.coil.core)
    implementation(libs.coil.svg)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
