import java.util.Properties
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

/** Ключ владельца. Файл лежит вне репозитория, см. `docs/BUILD.md`, раздел 3. */
val ownerKey = providers.fileContents(rootProject.layout.projectDirectory.file("keystore.properties")).asText.orNull
    ?.let { text -> Properties().apply { load(text.reader()) } }

android {
    namespace = "dev.better.launcher"

    defaultConfig {
        applicationId = "dev.better.launcher"
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        ownerKey?.let { key ->
            fun required(name: String) =
                requireNotNull(key.getProperty(name)) { "В keystore.properties нет строки $name" }
            create("owner") {
                storeFile = rootProject.file(required("storeFile"))
                storePassword = required("storePassword")
                keyAlias = required("keyAlias")
                keyPassword = required("keyPassword")
            }
        }
    }

    buildTypes {
        // Сборка для машины: Compose без отладочного режима заметно быстрее, отладочных команд в ней нет.
        release {
            // Сжатие выключено в первой версии: помощники запускаются по имени класса и вызывают скрытые методы.
            isMinifyEnabled = false
            // Без своего ключа подпись отладочная: такая сборка ставится поверх app-debug.apk.
            signingConfig = signingConfigs.findByName("owner") ?: signingConfigs.getByName("debug")
        }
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

/**
 * Тесты и снимки должны проверять те же библиотеки, что едут в машину. Версию может молча поднять любая
 * зависимость: lifecycle 2.9.4 потребовал ядро Compose 1.9.0, в release остались foundation и анимации 1.8.3,
 * а в тестах всё поднялось до 1.9.0, где ошибки залипшей строки уже нет (D37).
 */
abstract class CheckSameLibraries : DefaultTask() {
    @get:Input
    abstract val release: Property<ResolvedComponentResult>

    @get:Input
    abstract val tests: Property<ResolvedComponentResult>

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun check() {
        val shipped = versions(release.get())
        val tested = versions(tests.get())
        val differing = shipped.keys.intersect(tested.keys).filter { shipped[it] != tested[it] }.sorted()
        check(differing.isEmpty()) {
            differing.joinToString("\n", "В release и в тестах разные версии, поднимите их в gradle/libs.versions.toml:\n") {
                "  $it: release ${shipped[it]}, тесты ${tested[it]}"
            }
        }
        report.get().asFile.writeText("Совпадают ${shipped.keys.intersect(tested.keys).size} библиотек\n")
    }

    private companion object {
        /** Guava в тестах заменяет этот модуль пустым с особым номером версии: кода в нём нет. */
        const val EMPTY_STUB = "listenablefuture"
    }

    private fun versions(root: ResolvedComponentResult): Map<String, String> {
        val seen = mutableSetOf<ResolvedComponentResult>()
        val queue = ArrayDeque(listOf(root))
        while (queue.isNotEmpty()) {
            val next = queue.removeFirst()
            if (seen.add(next)) next.dependencies.filterIsInstance<ResolvedDependencyResult>().mapTo(queue) { it.selected }
        }
        return seen.mapNotNull { it.id as? ModuleComponentIdentifier }.filter { it.module != EMPTY_STUB }.associate { "${it.group}:${it.module}" to it.version }
    }
}

val checkSameLibraries = tasks.register<CheckSameLibraries>("checkSameLibraries") {
    description = "Сверяет версии библиотек в release и в тестах"
    group = "verification"
    report = layout.buildDirectory.file("reports/same-libraries.txt")
}

androidComponents {
    onVariants { variant ->
        if (variant.name == "release") checkSameLibraries.configure {
            release = variant.runtimeConfiguration.incoming.resolutionResult.rootComponent
        }
        if (variant.name == "debug") checkSameLibraries.configure {
            tests = checkNotNull(variant.unitTest).runtimeConfiguration.incoming.resolutionResult.rootComponent
        }
    }
}

tasks.withType<Test>().configureEach { dependsOn(checkSameLibraries) }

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
