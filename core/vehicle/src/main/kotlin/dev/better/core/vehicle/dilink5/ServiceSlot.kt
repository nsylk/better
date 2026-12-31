package dev.better.core.vehicle.dilink5

/**
 * Системная служба, которая может появиться позже помощника или перезапуститься. Лаунчер — домашний экран
 * и стартует рано, поэтому найденная один раз служба ничего не гарантирует. Пока она жива, повторного поиска нет.
 */
internal class ServiceSlot<T : Any>(private val find: () -> T?, private val isUsable: (T) -> Boolean) {
    private var service: T? = null

    fun current(): T? = service?.takeIf(isUsable) ?: find().also { service = it }
}
