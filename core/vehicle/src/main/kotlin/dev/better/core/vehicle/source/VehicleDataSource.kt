package dev.better.core.vehicle.source

import dev.better.core.vehicle.command.VehicleCommand
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.VehicleState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Поставщик данных: Mock, запись поездки или реальная машина. */
interface VehicleDataSource {

    /** Холодный поток: чтение идёт, пока он собирается. */
    val readings: Flow<VehicleState>

    /** Отправка без ожидания результата. Правила записи к этому моменту уже проверены. */
    suspend fun write(command: VehicleCommand): WriteResult
}

sealed interface WriteResult {
    data object Sent : WriteResult
    data class Failed(val message: String) : WriteResult
}

/** Источник, которого ещё нет или который недоступен. Интерфейс показывает «нет доступа». */
class UnavailableVehicleSource(private val reason: Reading.Reason) : VehicleDataSource {
    override val readings: Flow<VehicleState> = flowOf(VehicleState.unavailable(reason))

    override suspend fun write(command: VehicleCommand): WriteResult =
        WriteResult.Failed("Источник данных машины недоступен")
}
