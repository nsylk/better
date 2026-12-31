package dev.better.core.data.startup

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Delay
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlin.coroutines.CoroutineContext

/**
 * Главный поток, который до [open] только копит работу.
 *
 * Службы создаются в фоне и в конструкторе сразу запускают свои корутины. Без ворот корутина могла бы
 * пойти в главном потоке раньше, чем конструктор заполнит поля.
 */
@OptIn(InternalCoroutinesApi::class)
internal class StartGate private constructor(
    private val target: CoroutineDispatcher,
    /** Задержки считает тот же поток. Без этого `delay` завёл бы отдельный. */
    delays: Delay,
) : CoroutineDispatcher(), Delay by delays {

    constructor(target: CoroutineDispatcher) : this(target, target as Delay)

    private var waiting: MutableList<Pair<CoroutineContext, Runnable>>? = mutableListOf()

    override fun isDispatchNeeded(context: CoroutineContext): Boolean =
        synchronized(this) { waiting != null } || target.isDispatchNeeded(context)

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        synchronized(this) {
            waiting?.let {
                it += context to block
                return
            }
        }
        target.dispatch(context, block)
    }

    /** Накопленное уходит в главный поток по порядку, отдельными делами: между ними он успевает ответить системе. */
    fun open() {
        // Под замком: новое дело не должно обогнать накопленные.
        synchronized(this) {
            waiting?.forEach { (context, block) -> target.dispatch(context, block) }
            waiting = null
        }
    }
}
