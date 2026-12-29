package dev.better.core.pip.fallback

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import dev.better.core.pip.OpenMode
import dev.better.core.shell.ComponentRef
import dev.better.core.shell.ShellCommand
import dev.better.core.shell.ShellCommandExecutor
import dev.better.core.shell.toComponentName
import dev.better.core.shell.toComponentRef
import kotlinx.coroutines.delay

/** Открытие приложений вне слота, раздел 5.7 спецификации. */
internal interface AppOpener {
    /**
     * Компонент, который действительно можно запустить. После обновления приложения
     * сохранённое имя экрана могло смениться. `null` — приложение удалено.
     */
    fun resolve(app: ComponentRef): ComponentRef?

    /** Возвращает способ, которым приложение открылось на самом деле, или `null`. */
    suspend fun open(app: ComponentRef, mode: OpenMode): OpenMode?
}

internal class FallbackLauncher(
    private val context: Context,
    private val shell: ShellCommandExecutor,
) : AppOpener {

    override fun resolve(app: ComponentRef): ComponentRef? {
        val packages = context.packageManager
        try {
            packages.getActivityInfo(app.toComponentName(), 0)
            return app
        } catch (_: PackageManager.NameNotFoundException) {
            return packages.getLaunchIntentForPackage(app.packageName)?.component?.toComponentRef()
        }
    }

    override suspend fun open(app: ComponentRef, mode: OpenMode): OpenMode? = when (mode) {
        OpenMode.DILINK_SPLIT -> nativeSplit(app) ?: open(app, OpenMode.ANDROID_SPLIT)
        OpenMode.ANDROID_SPLIT -> systemSplit(app) ?: open(app, OpenMode.FULLSCREEN)
        OpenMode.FULLSCREEN, OpenMode.IN_SLOT -> OpenMode.FULLSCREEN.takeIf { start(app, options = null) }
    }

    /**
     * Приложение открывается на весь экран, затем DiLink делит экран сам. Вторую половину предлагает
     * выбрать система. Выполнил ли DiLink команду, узнать нельзя: на машине не проверено.
     */
    private suspend fun nativeSplit(app: ComponentRef): OpenMode? {
        if (!start(app, options = null)) return null
        delay(SPLIT_DELAY_MS)
        return OpenMode.DILINK_SPLIT.takeIf { shell.exec(ShellCommand.ToggleNativeSplit).isSuccess }
    }

    /** Режим 3 существует до Android 12 включительно. Дальше деление этим способом не включается. */
    @SuppressLint("BlockedPrivateApi", "SoonBlockedPrivateApi")
    private fun systemSplit(app: ComponentRef): OpenMode? {
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.S) return null
        val options = try {
            ActivityOptions.makeBasic().also {
                ActivityOptions::class.java.getMethod("setLaunchWindowingMode", Int::class.javaPrimitiveType)
                    .invoke(it, WINDOWING_MODE_SPLIT_PRIMARY)
            }
        } catch (error: ReflectiveOperationException) {
            Log.w(TAG, "Системное деление недоступно", error)
            return null
        }
        return OpenMode.ANDROID_SPLIT.takeIf { start(app, options) }
    }

    private fun start(app: ComponentRef, options: ActivityOptions?): Boolean {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(app.toComponentName())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return try {
            context.startActivity(intent, options?.toBundle())
            true
        } catch (error: ActivityNotFoundException) {
            Log.w(TAG, "Приложение не найдено: $app", error)
            false
        } catch (error: SecurityException) {
            Log.w(TAG, "Запуск запрещён: $app", error)
            false
        }
    }

    private companion object {
        const val TAG = "BetterSlots"
        const val WINDOWING_MODE_SPLIT_PRIMARY = 3
        const val SPLIT_DELAY_MS = 900L
    }
}
