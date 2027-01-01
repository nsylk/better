package dev.better.core.data.apps

import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.flow.StateFlow

/** Приложения, которые можно открыть: список «Все приложения» и выбор приложения для слота. */
interface InstalledAppsRepository {

    /**
     * По алфавиту. `null`, пока список читается. Обновляется при установке и удалении.
     *
     * При запуске читается последним: имена всех приложений отняли бы время у первого экрана.
     */
    val apps: StateFlow<List<InstalledApp>?>

    /**
     * Приложения, о которых уже известно: сразу после запуска только те, что в слотах, и плееры, потом все.
     * Кого здесь нет, может ещё найтись в [apps]. `null` — не прочитаны и они.
     */
    val known: StateFlow<List<InstalledApp>?> get() = apps

    /** Запуск на весь экран. `false`, если приложение не открылось. */
    fun launch(component: ComponentRef): Boolean
}

data class InstalledApp(
    val component: ComponentRef,
    val label: String,
    val category: AppCategory,
    /** Версия нужна как часть ключа кеша иконок. */
    val versionCode: Long,
)

enum class AppCategory { MAPS, MUSIC, VIDEO, SOCIAL, INTERNET, SYSTEM, OTHER }
