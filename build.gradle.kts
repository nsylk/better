import com.android.build.gradle.BaseExtension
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
