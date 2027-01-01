package dev.better.core.pip.engine

import android.view.MotionEvent
import android.view.Surface
import dev.better.core.pip.OpenMode
import dev.better.core.pip.SlotConfig
import dev.better.core.pip.SlotDisplay
import dev.better.core.pip.SlotFailure
import dev.better.core.pip.SlotId
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * То, что отличает настоящие слоты от заглушки: дисплеи, запуск и ввод.
 * Решения о состояниях, повторах и сохранении принимает [DefaultSlotController].
 */
internal interface SlotEngine {

    /** Слоты, которые перестали работать сами, без действия пользователя. */
    val losses: Flow<SlotLoss>

    /** Привилегированный канал появился. Слоты, ждавшие его, можно запускать. */
    val channelReady: Flow<Unit>

    /** Работает ли канал прямо сейчас. Событие [channelReady] могло прийти раньше, чем слот узнал о своём отказе. */
    val isChannelReady: Boolean

    /** Лаунчер закрыт другим приложением. Дополняет жизненный цикл экрана, на Android 11 он об этом молчит. */
    val hostCovered: Flow<Boolean> get() = emptyFlow()

    /** Нарисовалось ли приложение слота. Сообщений может не быть вовсе: тогда это неизвестно. */
    val drawn: Flow<SlotDrawn> get() = emptyFlow()

    /**
     * Открывает приложение и ждёт, пока оно появится. Отмена корутины отменяет запуск:
     * команда, начатая до сна, после пробуждения не исполняется.
     */
    suspend fun open(slot: SlotId, app: ComponentRef, config: SlotConfig): OpenResult

    /** Что случилось с приложением слота, пока лаунчер был скрыт. `null` — всё на месте. */
    suspend fun check(slot: SlotId, app: ComponentRef): SlotFailure?

    /** [force] останавливает приложение целиком: нужно при перезапуске зависшего. */
    suspend fun close(slot: SlotId, app: ComponentRef, force: Boolean)

    /**
     * Слот отдан виджетам: дисплей освобождается целиком. [app] закрывается, если его не взялись
     * держать без окна.
     */
    suspend fun vacate(slot: SlotId, app: ComponentRef?)

    suspend fun back(slot: SlotId)

    suspend fun openInSystem(slot: SlotId, app: ComponentRef): OpenResult

    fun applyScale(slot: SlotId, scale: Float): SlotDisplay?

    fun attachSurface(
        slot: SlotId,
        surface: Surface,
        widthPx: Int,
        heightPx: Int,
        densityDpi: Int,
        scale: Float,
    ): SlotDisplay?

    /** Действует, только если [surface] сейчас подключена. */
    fun detachSurface(slot: SlotId, surface: Surface)

    fun dispatchTouch(slot: SlotId, event: MotionEvent): Boolean
}

internal data class SlotLoss(val slot: SlotId, val reason: SlotFailure)

internal data class SlotDrawn(val slot: SlotId, val isDrawn: Boolean?)

internal sealed interface OpenResult {
    /** @property isDrawn `false` — приложение только что запущено и ещё не нарисовалось, `null` — неизвестно */
    data class InSlot(val display: SlotDisplay?, val isDrawn: Boolean? = null) : OpenResult
    data class Elsewhere(val mode: OpenMode) : OpenResult
    data class Failed(val reason: SlotFailure) : OpenResult
}
