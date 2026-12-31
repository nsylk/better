package dev.better.core.vehicle.dilink5

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.Clock
import java.time.Duration
import java.time.Instant

internal data class Sample(val value: Double, val at: Instant)

/** Последние показания и сигналы, которых у этой машины нет. */
internal data class Snapshot(val samples: Map<Signal, Sample>, val absent: Set<Signal>)

internal sealed interface PollResult {
    data class Data(val snapshot: Snapshot) : PollResult
    data class Failed(val reason: Reason) : PollResult

    enum class Reason { NO_CHANNEL, NO_SERVICE }
}

/**
 * Читает сигналы пакетами в трёх темпах. Молчащий сигнал не стирает прошлое значение:
 * оно стареет, и репозиторий отмечает это сам.
 */
internal class SignalPoller(private val link: CarLink, private val clock: Clock) {

    private class Track(val variants: List<ResolvedAddress>) {
        var active = 0
        var failures = 0
        var isAbsent = variants.isEmpty()
        val current: ResolvedAddress get() = variants[active]
    }

    fun results(): Flow<PollResult> = flow {
        while (true) {
            when (val catalog = link.lookup(AddressBook.symbols)) {
                CarLink.Catalog.NoChannel -> emit(PollResult.Failed(PollResult.Reason.NO_CHANNEL))
                CarLink.Catalog.Missing -> poll(AddressBook.resolve(null)) { emit(it) }
                is CarLink.Catalog.Found -> poll(AddressBook.resolve(catalog.fids)) { emit(it) }
            }
            delay(RECONNECT_MS)
        }
    }

    /** Возвращается, когда канал пропал дольше чем на [GRACE]. */
    private suspend fun poll(addresses: Map<Signal, List<ResolvedAddress>>, emit: suspend (PollResult) -> Unit) {
        val tracks = addresses.mapValues { (_, variants) -> Track(variants) }
        val samples = mutableMapOf<Signal, Sample>()
        val due = Tier.entries.associateWithTo(mutableMapOf()) { Instant.MIN }
        var lastAnswer = clock.instant()

        while (true) {
            val now = clock.instant()
            val tiers = Tier.entries.filter { due.getValue(it) <= now }.toSet()
            tiers.forEach { due[it] = now.plusMillis(it.periodMs) }
            // Отсутствующие сигналы проверяются редко: функция могла появиться после пробуждения блока.
            val batch = tracks.filter { (signal, track) ->
                track.variants.isNotEmpty() && (if (track.isAbsent) Tier.SLOW else signal.tier) in tiers
            }.keys.toList()

            when (val reply = if (batch.isEmpty()) null else link.read(batch.map { tracks.getValue(it).current.address })) {
                null -> Unit
                CarLink.Reply.NoService -> {
                    if (samples.isEmpty()) return emit(PollResult.Failed(PollResult.Reason.NO_SERVICE))
                    // Служба перезапускается. Для экрана это та же молчащая машина: значения стареют, но не пропадают.
                    lastAnswer = now
                    emit(PollResult.Data(Snapshot(samples.toMap(), absent(tracks))))
                }
                CarLink.Reply.NoChannel -> if (Duration.between(lastAnswer, now) >= GRACE) {
                    return emit(PollResult.Failed(PollResult.Reason.NO_CHANNEL))
                }
                is CarLink.Reply.Words -> {
                    lastAnswer = now
                    batch.forEachIndexed { index, signal ->
                        accept(signal, tracks.getValue(signal), reply.words.getOrNull(index), samples, now)
                    }
                    emit(PollResult.Data(Snapshot(samples.toMap(), absent(tracks))))
                }
            }
            delay(Tier.FAST.periodMs)
        }
    }

    private fun absent(tracks: Map<Signal, Track>): Set<Signal> = tracks.filterValues { it.isAbsent }.keys.toSet()

    private fun accept(
        signal: Signal,
        track: Track,
        word: Int?,
        samples: MutableMap<Signal, Sample>,
        now: Instant,
    ) {
        val value = word?.let(track.current::decode)
        if (value != null) {
            track.failures = 0
            track.isAbsent = false
            samples[signal] = Sample(value, now)
            return
        }
        track.failures++
        if (track.failures % SWITCH_AFTER == 0 && track.variants.size > 1) {
            track.active = (track.active + 1) % track.variants.size
        }
        // Пока машина спит, молчат и исправные блоки. Вывод «сигнала нет» делается только на включённой.
        val isAwake = samples[Signal.POWER_STATE]?.value == POWER_READY
        if (isAwake && track.failures >= ABSENT_AFTER * track.variants.size && signal !in samples) track.isAbsent = true
    }

    companion object {
        const val RECONNECT_MS = 5_000L
        val GRACE: Duration = Duration.ofSeconds(10)
        const val SWITCH_AFTER = 3
        const val ABSENT_AFTER = 6
        private const val POWER_READY = 2.0
    }
}
