package dev.better.core.vehicle.model

import java.time.Duration
import java.time.Instant

/**
 * Показание машины вместе с временем получения.
 *
 * [Value.at] меняется при каждом чтении, даже если само значение прежнее. Для отрисовки
 * сравнивайте [Value.value] и [Value.isStale], иначе экран будет перерисовываться раз в секунду.
 */
sealed interface Reading<out T> {

    data class Value<out T>(
        val value: T,
        val at: Instant,
        /** Выставляет репозиторий, когда показание старше допустимого. Интерфейсу часы не нужны. */
        val isStale: Boolean = false,
    ) : Reading<T>

    data class Unavailable(val reason: Reason) : Reading<Nothing>

    enum class Reason {
        /** Первое чтение ещё не завершилось. */
        LOADING,

        /** Машина ответила служебным значением «нет данных». */
        NO_DATA,

        /** Нет привилегированного канала или разрешения. Действие: раздел «Доступ» в настройках. */
        NO_ACCESS,

        /** На этой прошивке или комплектации показания нет. Блок скрывается. */
        NOT_SUPPORTED,
    }
}

/** Значение независимо от свежести. */
fun <T> Reading<T>.valueOrNull(): T? = (this as? Reading.Value<T>)?.value

/** Значение, только если оно свежее. Нужен там, где по показанию принимается решение или пишется команда. */
fun <T> Reading<T>.freshOrNull(): T? = (this as? Reading.Value<T>)?.takeUnless { it.isStale }?.value

internal fun <T> Reading<T>.markedStale(now: Instant, maxAge: Duration): Reading<T> = when (this) {
    is Reading.Unavailable -> this
    is Reading.Value -> {
        val stale = Duration.between(at, now) > maxAge
        if (stale == isStale) this else copy(isStale = stale)
    }
}
