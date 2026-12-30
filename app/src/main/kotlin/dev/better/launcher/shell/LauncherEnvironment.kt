package dev.better.launcher.shell

import android.content.Intent
import androidx.compose.runtime.staticCompositionLocalOf
import dev.better.launcher.apps.icons.ImageSource

/** Действия, которым нужен `Context`. Экран сам ничего не запускает, поэтому рисуется и в тестах. */
interface LauncherEnvironment {

    /** `false`, если открыть нечем. */
    fun open(intent: Intent): Boolean

    /** Чем выбрать свою картинку. `null`, если нечем. Проверяется заново при каждом обращении. */
    val imageSource: ImageSource?

    /** Превью и тесты: всё «удаётся», но ничего не происходит. */
    object Inert : LauncherEnvironment {
        override fun open(intent: Intent): Boolean = true
        override val imageSource = ImageSource.DOCUMENTS
    }
}

val LocalLauncherEnvironment = staticCompositionLocalOf<LauncherEnvironment> { LauncherEnvironment.Inert }
