package dev.better.core.vehicle

import dev.better.core.vehicle.command.CommandAvailability
import dev.better.core.vehicle.command.CommandResult
import dev.better.core.vehicle.command.VehicleCommand
import dev.better.core.vehicle.command.VehicleCommandId
import dev.better.core.vehicle.model.VehicleState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/**
 * Единственный источник данных о машине для интерфейса.
 *
 * Машина читается, только пока на [state] есть подписчик, то есть пока лаунчер виден.
 */
interface VehicleDataRepository {
    val state: StateFlow<VehicleState>

    /** Откуда идут данные. Интерфейс показывает бейдж, если это [VehicleSource.MOCK]. */
    val source: StateFlow<VehicleSource>

    /** Плитки вкладки «Действия» показываются только для [CommandAvailability.ALLOWED]. */
    val commandAvailability: StateFlow<Map<VehicleCommandId, CommandAvailability>>

    suspend fun setSource(source: VehicleSource)

    /**
     * Отправляет команду и ждёт подтверждения от машины до 2,5 с. Пока функция не вернулась,
     * элемент показывает ожидание. Новое состояние берётся только из [state].
     */
    suspend fun send(command: VehicleCommand): CommandResult

    /** Проверка команд владельцем, раздел настроек «Машина и данные». */
    val commandChecks: StateFlow<Map<VehicleCommandId, CommandCheck>>

    /**
     * Пробная отправка одной команды, даже если она ещё не проверена. Только на P и при включённой записи.
     * Результат сам по себе ничего не разрешает: владелец смотрит на машину и вызывает [recordCheck].
     */
    suspend fun tryCommand(command: VehicleCommand): CommandResult

    /**
     * Ответ владельца на пробную отправку. Только [CommandCheck.WORKED] открывает команду для [send].
     * Проверка на Mock не сохраняется: она ничего не говорит о настоящей машине.
     */
    suspend fun recordCheck(id: VehicleCommandId, result: CommandCheck)
}

@Serializable
enum class CommandCheck { NOT_TESTED, WORKED, FAILED }

@Serializable
enum class VehicleSource { MOCK, DILINK5 }
