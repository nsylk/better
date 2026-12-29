package dev.better.launcher.shell

/** Короткое сообщение у меню. Появляется, только если действие не удалось или его можно вернуть. */
data class ShellToast(val id: Long, val message: Message, val onAction: () -> Unit) {

    sealed interface Message {
        data class RadioFailed(val radio: Radio, val enabling: Boolean) : Message
        data class CommandFailed(val command: dev.better.core.vehicle.command.VehicleCommandId) : Message
        data object ShortcutRemoved : Message
        data object StationRemoved : Message
    }

    enum class Radio { WIFI, BLUETOOTH }

    /** Удаление можно вернуть, неудачную команду — повторить. */
    val isUndo: Boolean get() = message is Message.ShortcutRemoved || message is Message.StationRemoved
}
