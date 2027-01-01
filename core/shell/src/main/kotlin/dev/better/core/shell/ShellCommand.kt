package dev.better.core.shell

/**
 * Единственный способ обратиться к привилегированному каналу. Сырых строк нет:
 * каждая команда типизирована, а её аргументы проверяются при создании.
 */
sealed interface ShellCommand {

    data class SetWifi(val enabled: Boolean) : ShellCommand

    data class SetBluetooth(val enabled: Boolean) : ShellCommand

    /** Выдача разрешения самому лаунчеру. Чужие пакеты не поддерживаются намеренно. */
    data class GrantPermission(val permission: String) : ShellCommand {
        init {
            require(PERMISSION.matches(permission)) { "Недопустимое разрешение: $permission" }
        }
    }

    /** Доступ лаунчера к уведомлениям, без него не виден плеер. Экрана настроек для этого в DiLink нет. */
    data class AllowNotificationListener(val listener: ComponentRef) : ShellCommand

    /** Назначить домашний экран. Прежний остаётся установленным, вернуть его можно той же командой. */
    data class SetHomeActivity(val activity: ComponentRef) : ShellCommand

    /** Запуск приложения на виртуальном дисплее слота. Дисплей 0 запрещён: для него есть обычный Intent. */
    data class StartOnDisplay(val component: ComponentRef, val displayId: Int) : ShellCommand {
        init {
            requireVirtualDisplay(displayId)
        }
    }

    /** Нажатие клавиши на дисплее слота, например «назад» (`KeyEvent.KEYCODE_BACK`). */
    data class SendKey(val displayId: Int, val keyCode: Int) : ShellCommand {
        init {
            requireVirtualDisplay(displayId)
            require(keyCode in 1..MAX_KEY_CODE) { "Недопустимый код клавиши: $keyCode" }
        }
    }

    /** Полная остановка приложения перед перезапуском слота. */
    data class ForceStop(val packageName: String) : ShellCommand {
        init {
            require(PackageNames.isValid(packageName)) { "Недопустимое имя пакета: $packageName" }
        }
    }

    /**
     * На [SECONDS] секунд разрешает приложению поднять фоновую службу. Android 12 отказывает в этом плееру,
     * экран которого накрыт другим. Ничего не сохраняет, разрешение истекает само.
     */
    data class AllowBackgroundService(val packageName: String) : ShellCommand {
        init {
            require(PackageNames.isValid(packageName)) { "Недопустимое имя пакета: $packageName" }
        }

        companion object {
            const val SECONDS = 60
        }
    }

    /**
     * Запуск помощника из APK через `app_process`. Разрешены только классы better,
     * аргументы ограничены безопасным набором символов.
     */
    data class StartHelper(val mainClass: String, val args: List<String> = emptyList()) : ShellCommand {
        init {
            require(HELPER_CLASS.matches(mainClass)) { "Недопустимый класс помощника: $mainClass" }
            args.forEach { require(HELPER_ARG.matches(it)) { "Недопустимый аргумент помощника: $it" } }
        }
    }

    /** Разрешил ли владелец навсегда беспроводную отладку в этой сети Wi-Fi. Только чтение: успех — «да». */
    data object CheckNetworkAllowed : ShellCommand

    /** Штатное деление экрана DiLink 5.0, фолбэк из раздела 5.7 спецификации. */
    data object ToggleNativeSplit : ShellCommand

    companion object {
        private const val MAX_DISPLAY_ID = 9_999
        private const val MAX_KEY_CODE = 1_000
        private val PERMISSION = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")
        private val HELPER_CLASS = Regex("dev\\.better\\.[A-Za-z0-9_.$]+")
        private val HELPER_ARG = Regex("[A-Za-z0-9_./:=,-]{1,512}")

        private fun requireVirtualDisplay(displayId: Int) {
            require(displayId in 1..MAX_DISPLAY_ID) { "Недопустимый дисплей слота: $displayId" }
        }
    }
}
