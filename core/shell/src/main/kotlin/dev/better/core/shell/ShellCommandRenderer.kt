package dev.better.core.shell

/**
 * Перевод типизированной команды в командную строку. Чистая функция без обращения к системе.
 *
 * Возвращает варианты по порядку: основной и запасные. Следующий пробуется, если предыдущий завершился ошибкой.
 */
class ShellCommandRenderer(
    private val ownPackage: String,
    private val apkPath: String,
) {
    init {
        require(PackageNames.isValid(ownPackage)) { "Недопустимое имя пакета: $ownPackage" }
        require(APK_PATH.matches(apkPath)) { "Недопустимый путь к APK: $apkPath" }
    }

    fun render(command: ShellCommand): List<String> = when (command) {
        is ShellCommand.SetWifi -> listOf(
            "svc wifi ${if (command.enabled) "enable" else "disable"}",
            "cmd wifi set-wifi-enabled ${if (command.enabled) "enabled" else "disabled"}",
        )

        is ShellCommand.SetBluetooth -> {
            val action = if (command.enabled) "enable" else "disable"
            listOf("svc bluetooth $action", "cmd bluetooth_manager $action")
        }

        is ShellCommand.GrantPermission -> listOf("pm grant $ownPackage ${command.permission}")

        is ShellCommand.AllowNotificationListener ->
            listOf("cmd notification allow_listener ${quote(command.listener.flatten())}")

        is ShellCommand.SetHomeActivity ->
            listOf("cmd package set-home-activity ${quote(command.activity.flatten())}")

        is ShellCommand.StartOnDisplay -> listOf(
            "am start --display ${command.displayId} -f $LAUNCH_FLAGS -n ${quote(command.component.flatten())}",
        )

        is ShellCommand.SendKey -> listOf("input -d ${command.displayId} keyevent ${command.keyCode}")

        is ShellCommand.ForceStop -> listOf("am force-stop ${command.packageName}")

        is ShellCommand.AllowBackgroundService ->
            listOf("cmd deviceidle tempwhitelist -d ${ShellCommand.AllowBackgroundService.SECONDS}000 ${command.packageName}")

        is ShellCommand.StartHelper -> listOf(
            (
                listOf("CLASSPATH=${quote(apkPath)}", "app_process", "/system/bin", quote(command.mainClass)) +
                    command.args
                ).joinToString(" "),
        )

        // Адрес точки доступа есть среди сетей, которые система помнит как разрешённые. Сам отчёт наружу не выходит.
        // Android 12 пишет их в двоичном виде, grep обрывает поиск на нулевом байте.
        ShellCommand.CheckNetworkAllowed -> listOf(
            "b=\$(cmd wifi status | grep -oE 'BSSID: [0-9a-fA-F:]{17}' | head -n 1 | cut -c 8-); " +
                "[ -n \"\$b\" ] && dumpsys adb | tr '\\000' '\\n' | grep -aqiF \"\$b\"",
        )

        ShellCommand.ToggleNativeSplit -> listOf("am broadcast -a byd.intent.action.toggleSplitScreen")
    }

    /** Кавычки нужны из-за `$` во вложенных классах. Апостроф исключён проверкой при создании команды. */
    private fun quote(value: String): String = "'$value'"

    companion object {
        /** NEW_TASK | RESET_TASK_IF_NEEDED | NO_ANIMATION. MULTIPLE_TASK не ставится: копии задач не нужны. */
        const val LAUNCH_FLAGS = "0x10210000"
        private val APK_PATH = Regex("/[A-Za-z0-9_./=~+-]+\\.apk")
    }
}
