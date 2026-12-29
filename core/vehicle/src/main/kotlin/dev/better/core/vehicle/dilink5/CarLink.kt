package dev.better.core.vehicle.dilink5

/** Связь с `autoservice` машины. Настоящая идёт через помощника, в тестах — запись или заглушка. */
internal interface CarLink {

    /** Адреса имён в прошивке этой машины. [Catalog.Missing] — классов SDK нет. */
    suspend fun lookup(symbols: List<String>): Catalog

    /** Ответы в порядке запросов. */
    suspend fun read(addresses: List<SignalAddress>): Reply

    suspend fun write(action: WriteAction, value: Int): WriteAnswer

    sealed interface Catalog {
        data class Found(val fids: Map<String, Int>) : Catalog
        data object Missing : Catalog
        data object NoChannel : Catalog
    }

    sealed interface Reply {
        /** `null` на месте сигнала — вызов не удался. */
        data class Words(val words: List<Int?>) : Reply

        /** Привилегированного канала нет. */
        data object NoChannel : Reply

        /** Канал есть, но службы `autoservice` в системе нет: это не машина BYD. */
        data object NoService : Reply
    }
}

internal enum class WriteAnswer {
    ACCEPTED,

    /** Такого адреса в прошивке этой машины нет. */
    NO_ADDRESS,

    /** Машина отклонила запись. */
    REFUSED,
    NO_CHANNEL,
}
