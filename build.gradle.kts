import com.android.build.api.variant.AndroidComponentsExtension
import com.android.build.gradle.BaseExtension
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

// Общие параметры всех Android-модулей. Модули задают только namespace и зависимости.
val sdkCompile = libs.versions.compileSdk.get().toInt()
val sdkMin = libs.versions.minSdk.get().toInt()

subprojects {
    plugins.withId("org.jetbrains.kotlin.android") {
        extensions.configure<BaseExtension> {
            compileSdkVersion(sdkCompile)
            defaultConfig { minSdk = sdkMin }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
        }
        extensions.configure<KotlinAndroidProjectExtension> {
            compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        }
    }
}

/**
 * Библиотеки, которые едут в машину: `группа:модуль:версия`. По этому списку берут версии тесты всех модулей,
 * поэтому они проверяют то же, что release. Сам release список не меняет, а только сверяется с ним.
 */
val releaseLibraries: RegularFile = layout.projectDirectory.file("gradle/release-libraries.txt")
val releaseVersions: Map<String, String> = providers.fileContents(releaseLibraries).asText.orNull.orEmpty()
    .lineSequence().filter { it.isNotBlank() }.associate { it.substringBeforeLast(':') to it.substringAfterLast(':') }

/**
 * Версию может молча поднять любая зависимость: lifecycle 2.9.4 потребовал ядро Compose 1.9.0, в release остались
 * foundation и анимации 1.8.3, а в тестах всё поднялось до 1.9.0, где ошибки залипшей строки уже нет (D37).
 */
abstract class CheckSameLibraries : DefaultTask() {
    @get:Input
    abstract val resolved: Property<ResolvedComponentResult>

    /** Release обязан совпасть со списком целиком, тесты — в общих библиотеках. */
    @get:Input
    abstract val release: Property<Boolean>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val expected: ConfigurableFileCollection

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun check() {
        val actual = versions(resolved.get())
        report.get().asFile.writeText(actual.map { (module, version) -> "$module:$version\n" }.sorted().joinToString(""))
        val shipped = expected.singleFile.takeIf { it.exists() }?.readLines().orEmpty().filter { it.isNotBlank() }
            .associate { it.substringBeforeLast(':') to it.substringAfterLast(':') }
        val modules = if (release.get()) shipped.keys + actual.keys else shipped.keys.intersect(actual.keys) - EMPTY_STUB
        val differing = modules.filter { shipped[it] != actual[it] }.sorted()
        check(differing.isEmpty()) {
            val advice = if (release.get()) {
                "Библиотеки release изменились. Если так задумано: cp ${report.get().asFile} ${expected.singleFile}"
            } else {
                "Тесты проверяют не те версии, что едут в машину"
            }
            differing.joinToString("\n", "$advice\n") { "  $it: в списке ${shipped[it]}, сейчас ${actual[it]}" }
        }
    }

    private fun versions(root: ResolvedComponentResult): Map<String, String> {
        val seen = mutableSetOf<ResolvedComponentResult>()
        val queue = ArrayDeque(listOf(root))
        while (queue.isNotEmpty()) {
            val next = queue.removeFirst()
            if (seen.add(next)) next.dependencies.filterIsInstance<ResolvedDependencyResult>().mapTo(queue) { it.selected }
        }
        return seen.mapNotNull { it.id as? ModuleComponentIdentifier }.associate { "${it.group}:${it.module}" to it.version }
    }

    private companion object {
        /** Guava в тестах заменяет этот модуль пустым с особым номером версии: кода в нём нет. */
        const val EMPTY_STUB = "com.google.guava:listenablefuture"
    }
}

subprojects {
    plugins.withId("org.jetbrains.kotlin.android") {
        configurations.matching { it.name.endsWith("UnitTestRuntimeClasspath") }.configureEach {
            resolutionStrategy.eachDependency {
                releaseVersions["${requested.group}:${requested.name}"]?.let { version ->
                    useVersion(version)
                    because("та же версия, что в release")
                }
            }
        }

        fun register(name: String, isShipped: Boolean, root: Provider<ResolvedComponentResult>) =
            tasks.register<CheckSameLibraries>(name) {
                group = "verification"
                description = "Сверяет версии библиотек со списком release"
                resolved = root
                release = isShipped
                expected.from(releaseLibraries)
                report = layout.buildDirectory.file("reports/$name.txt")
            }

        // У приложения и библиотек расширение разных типов, общее у них имя.
        (extensions.getByName("androidComponents") as AndroidComponentsExtension<*, *, *>).apply {
            onVariants { variant ->
                val isApp = path == ":app"
                if (variant.name == "release" && isApp) {
                    val check = register("checkReleaseLibraries", true, variant.runtimeConfiguration.incoming.resolutionResult.rootComponent)
                    tasks.withType<Test>().configureEach { dependsOn(check) }
                }
                val tests = variant.nestedComponents.firstOrNull { it.name == "debugUnitTest" } ?: return@onVariants
                val check = register("checkSameLibraries", false, tests.runtimeConfiguration.incoming.resolutionResult.rootComponent)
                tasks.withType<Test>().configureEach { dependsOn(check) }
            }
        }
    }
}
