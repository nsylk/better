package dev.better.launcher.setup

import dev.better.core.pip.SlotId
import dev.better.core.shell.ShellState
import dev.better.core.shell.ShellState.UnavailableReason

enum class SetupStep { ACCESS, RIGHTS, APPS }

/** Что показывает шаг «Доступ». */
enum class DebugAccess {
    /** Порт отладки проверяется. */
    CHECKING,

    /** Отладка выключена: её включают руками. */
    CLOSED,

    /** На экране машины висит системный запрос. */
    WAITING_KEY,

    /** Владелец отказал. */
    DENIED,
}

/**
 * Мастер первого запуска. Неизменяемое состояние и чистые переходы, как у навигации оболочки.
 *
 * @param isChecking нажали «Проверить», ответа ещё нет
 * @param foundOff проверка закончилась, а отладка всё ещё выключена
 * @param asksKey «Подтвердите отладку» вместо инструкции. Держится, пока запрос показывают ещё раз
 * @param picking слот, для которого выбирается приложение
 * @param picksCar открыт каталог автомобилей
 * @param isReturn открыт из раздела «Доступ»: нужен только первый шаг
 * @param isPostponed машина поехала. До следующего запуска лаунчера мастер не мешает, даже на светофоре
 */
data class SetupState(
    val step: SetupStep = SetupStep.ACCESS,
    val access: DebugAccess = DebugAccess.CHECKING,
    val isChecking: Boolean = false,
    val foundOff: Boolean = false,
    val asksKey: Boolean = false,
    val isConnected: Boolean = false,
    val picking: SlotId? = null,
    val picksCar: Boolean = false,
    val isReturn: Boolean = false,
    val isPostponed: Boolean = false,
) {
    fun isShown(setupDone: Boolean): Boolean = isReturn || (!setupDone && !isPostponed)

    /** Канал заработал — первый шаг пройден, нажимать ничего не нужно. */
    fun onShell(shell: ShellState): SetupState = when (shell) {
        ShellState.Connecting -> copy(access = DebugAccess.CHECKING, isConnected = false)
        ShellState.NeedsAuthorization -> copy(access = DebugAccess.WAITING_KEY, asksKey = true, isConnected = false)
        is ShellState.Unavailable -> {
            val denied = shell.reason == UnavailableReason.AUTHORIZATION_DENIED
            copy(access = if (denied) DebugAccess.DENIED else DebugAccess.CLOSED, asksKey = denied, isConnected = false)
        }

        is ShellState.Ready -> copy(
            step = if (step == SetupStep.ACCESS && !isReturn) SetupStep.RIGHTS else step,
            asksKey = false,
            isConnected = true,
            isReturn = false,
        )
    }

    /** Прежний ответ убирается, поэтому видно каждое нажатие. */
    fun checking() = copy(isChecking = true, foundOff = false)

    fun checked() = copy(isChecking = false, foundOff = access == DebugAccess.CLOSED)

    /** «Позже» пропускает доступ. В мастере, открытом из настроек, — закрывает его. */
    fun later() = if (isReturn) copy(isReturn = false) else copy(step = SetupStep.APPS)

    fun next() = copy(step = SetupStep.APPS)

    fun pick(slot: SlotId?) = copy(picking = slot)

    fun pickCar(open: Boolean) = copy(picksCar = open)

    fun openedFromSettings(shell: ShellState) =
        SetupState(isReturn = true, isPostponed = isPostponed).onShell(shell)

    fun postponed() = copy(isPostponed = true, isReturn = false, picking = null, picksCar = false)

    /** «Назад» штатной панели. С первого шага уходить некуда. */
    fun back() = when {
        picking != null -> copy(picking = null)
        picksCar -> copy(picksCar = false)
        isReturn -> copy(isReturn = false)
        step == SetupStep.APPS -> copy(step = if (isConnected) SetupStep.RIGHTS else SetupStep.ACCESS)
        else -> this
    }
}
