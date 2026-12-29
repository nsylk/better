package dev.better.core.data.apps

import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.flow.StateFlow

/** Приложения, которые можно открыть: список «Все приложения» и выбор приложения для слота. */
interface InstalledAppsRepository {

    /** По алфавиту. `null`, пока список читается. Обновляется при установке и удалении. */
    val apps: StateFlow<List<InstalledApp>?>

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
