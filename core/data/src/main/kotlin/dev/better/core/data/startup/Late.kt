package dev.better.core.data.startup

import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/** То, что появится позже. [act] и [complete] вызываются из главного потока. */
internal class Late<T : Any> {

    private val ready = MutableStateFlow<T?>(null)
    private val pending = mutableListOf<(T) -> Unit>()

    /** `null`, пока не готово. */
    val now: T? get() = ready.value

    suspend fun await(): T = ready.value ?: ready.filterNotNull().first()

    /** Сразу, если уже готово, иначе по порядку в момент готовности. */
    fun act(action: (T) -> Unit) {
        val value = now
        if (value != null) action(value) else pending += action
    }

    fun complete(value: T) {
        check(now == null) { "Службы уже запущены" }
        ready.value = value
        pending.forEach { it(value) }
        pending.clear()
    }

    /** До готовности [before], потом настоящее состояние. Подписка и [StateFlow.value] переходят на него сами. */
    fun <S> state(before: S, of: (T) -> StateFlow<S>): StateFlow<S> = LateState(ready, before, of)
}

/** Своей корутины нет: лишняя подписка держала бы машину и сеть включёнными, пока экран скрыт. */
@OptIn(ExperimentalForInheritanceCoroutinesApi::class)
private class LateState<T : Any, S>(
    private val ready: StateFlow<T?>,
    private val before: S,
    private val of: (T) -> StateFlow<S>,
) : StateFlow<S> {

    override val value: S get() = ready.value.let { if (it == null) before else of(it).value }

    override val replayCache: List<S> get() = listOf(value)

    override suspend fun collect(collector: FlowCollector<S>): Nothing {
        val known = ready.value
        if (known != null) of(known).collect(collector)
        collector.emit(before)
        var isFirst = true
        of(ready.filterNotNull().first()).collect { value ->
            // StateFlow не повторяет одинаковых значений, переход тоже не должен.
            val isRepeat = isFirst && value == before
            isFirst = false
            if (!isRepeat) collector.emit(value)
        }
    }
}
