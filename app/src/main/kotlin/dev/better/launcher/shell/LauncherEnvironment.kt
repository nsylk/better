package dev.better.launcher.shell

import android.content.Intent
import androidx.compose.runtime.staticCompositionLocalOf

/** Действия, которым нужен `Context`. Экран сам ничего не запускает, поэтому рисуется и в тестах. */
interface LauncherEnvironment {

    /** `false`, если открыть нечем. */
    fun open(intent: Intent): Boolean

    /** Превью и тесты: всё «удаётся», но ничего не происходит. */
    object Inert : LauncherEnvironment {
        override fun open(intent: Intent): Boolean = true
    }
}

val LocalLauncherEnvironment = staticCompositionLocalOf<LauncherEnvironment> { LauncherEnvironment.Inert }
