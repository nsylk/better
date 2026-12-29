package dev.better.core.vehicle.dilink5

/**
 * Машина из записи: сырые слова `autoservice`, как их отдаёт настоящий блок.
 * Проходит весь путь: адреса, декодеры, сборка состояния.
 *
 * Формат строк: `@<секунда>` начинает кадр, дальше `ИМЯ_СИГНАЛА слово` или `ИМЯ_СИГНАЛА 12.5f`.
 * Значения накапливаются: в кадре пишется только то, что изменилось. `-` — вызов не удался.
 */
internal class ReplayCarLink(
    recording: String,
    private val catalog: Map<String, Int>? = null,
    private val nowSeconds: () -> Long,
) : CarLink {

    private val frames: List<Pair<Long, Map<Signal, Int?>>>
    val written = mutableListOf<Pair<WriteAction, Int>>()
    var writeAnswer: (WriteAction, Int) -> WriteAnswer = { _, _ -> WriteAnswer.ACCEPTED }
    var isConnected = true
    var hasService = true

    private val byAddress: Map<SignalAddress, Signal> = buildMap {
        AddressBook.resolve(catalog).forEach { (signal, variants) -> variants.forEach { put(it.address, signal) } }
    }

    init {
        val result = mutableListOf<Pair<Long, Map<Signal, Int?>>>()
        var time = 0L
        var values = mapOf<Signal, Int?>()
        recording.lineSequence().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.forEach { line ->
            if (line.startsWith("@")) {
                if (values.isNotEmpty()) result += time to values
                time = line.drop(1).toLong()
            } else {
                val (name, word) = line.split(Regex("\\s+"))
                val raw = when {
                    word == "-" -> null
                    word.endsWith("f") -> word.dropLast(1).toFloat().toRawBits()
                    else -> word.toInt()
                }
                values = values + (Signal.valueOf(name) to raw)
            }
        }
        result += time to values
        frames = result
    }

    override suspend fun lookup(symbols: List<String>): CarLink.Catalog = when {
        !isConnected -> CarLink.Catalog.NoChannel
        catalog == null -> CarLink.Catalog.Missing
        else -> CarLink.Catalog.Found(catalog.filterKeys { it in symbols })
    }

    override suspend fun read(addresses: List<SignalAddress>): CarLink.Reply {
        if (!isConnected) return CarLink.Reply.NoChannel
        if (!hasService) return CarLink.Reply.NoService
        val frame = frames.last { it.first <= nowSeconds() }.second
        // Сигнал, которого нет в записи, отвечает «нет связи с блоком», как настоящая машина.
        return CarLink.Reply.Words(
            addresses.map { address -> byAddress[address].let { if (it in frame) frame[it] else Decode.LINK_ERROR } },
        )
    }

    override suspend fun write(action: WriteAction, value: Int): WriteAnswer {
        val answer = writeAnswer(action, value)
        if (answer == WriteAnswer.ACCEPTED) written += action to value
        return answer
    }
}
