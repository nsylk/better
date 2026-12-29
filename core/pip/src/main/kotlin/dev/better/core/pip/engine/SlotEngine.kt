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

/**
 * То, что отличает настоящие слоты от заглушки: дисплеи, запуск и ввод.
 * Решения о состояниях, повторах и сохранении принимает [DefaultSlotController].
 */
internal interface SlotEngine {

    /** Слоты, у которых приложение исчезло с дисплея. */
    val taskGone: Flow<SlotId>

    /**
     * Открывает приложение и ждёт, пока оно появится. Отмена корутины отменяет запуск:
     * команда, начатая до сна, после пробуждения не исполняется.
     */
    suspend fun open(slot: SlotId, app: ComponentRef, config: SlotConfig): OpenResult

    /** `true`, если приложение всё ещё на дисплее слота. */
    suspend fun isAlive(slot: SlotId, app: ComponentRef): Boolean

    suspend fun close(slot: SlotId, app: ComponentRef)

    suspend fun back(slot: SlotId)

    suspend fun openInSystem(slot: SlotId, app: ComponentRef): OpenResult

    fun applyScale(slot: SlotId, scale: Float): SlotDisplay?

    fun attachSurface(slot: SlotId, surface: Surface, widthPx: Int, heightPx: Int, densityDpi: Int): SlotDisplay?

    fun detachSurface(slot: SlotId)

    fun dispatchTouch(slot: SlotId, event: MotionEvent): Boolean
}

internal sealed interface OpenResult {
    data class InSlot(val display: SlotDisplay?) : OpenResult
    data class Elsewhere(val mode: OpenMode) : OpenResult
    data class Failed(val reason: SlotFailure) : OpenResult
}
