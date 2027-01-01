package dev.better.core.pip.mock

import android.view.MotionEvent
import android.view.Surface
import dev.better.core.pip.OpenMode
import dev.better.core.pip.SlotConfig
import dev.better.core.pip.SlotDisplay
import dev.better.core.pip.SlotFailure
import dev.better.core.pip.SlotId
import dev.better.core.pip.engine.OpenResult
import dev.better.core.pip.engine.SlotEngine
import dev.better.core.pip.engine.SlotLoss
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.emptyFlow

/** Управление заглушкой слотов из настроек и тестов интерфейса. */
interface MockSlotControls {
    /** Приложение «закрылось»: слот проходит Lost → Restoring → Running. */
    fun simulateTaskGone(slot: SlotId)

    /** Все следующие запуски заканчиваются этой причиной. `null` возвращает обычную работу. */
    fun failLaunchesWith(reason: SlotFailure?)
}

internal class MockSlotEngine(private val launchMs: Long = 900) : SlotEngine, MockSlotControls {

    private val _losses = MutableSharedFlow<SlotLoss>(extraBufferCapacity = 8)
    override val losses: Flow<SlotLoss> = _losses.asSharedFlow()

    /** Канала у заглушки нет, сам он не возвращается: отказ держится, пока его не снимут через [failLaunchesWith]. */
    override val channelReady: Flow<Unit> = emptyFlow()
    override val isChannelReady = false

    private var failure: SlotFailure? = null

    override fun simulateTaskGone(slot: SlotId) {
        _losses.tryEmit(SlotLoss(slot, SlotFailure.TASK_GONE))
    }

    override fun failLaunchesWith(reason: SlotFailure?) {
        failure = reason
    }

    override suspend fun open(slot: SlotId, app: ComponentRef, config: SlotConfig): OpenResult {
        delay(launchMs)
        failure?.let { return OpenResult.Failed(it) }
        return if (config.openMode == OpenMode.IN_SLOT) {
            OpenResult.InSlot(display = null)
        } else {
            OpenResult.Elsewhere(config.openMode)
        }
    }

    override suspend fun check(slot: SlotId, app: ComponentRef): SlotFailure? = null

    override suspend fun close(slot: SlotId, app: ComponentRef, force: Boolean) = delay(launchMs / 3)

    override suspend fun vacate(slot: SlotId, app: ComponentRef?) = Unit

    override suspend fun back(slot: SlotId) = Unit

    override suspend fun openInSystem(slot: SlotId, app: ComponentRef): OpenResult =
        OpenResult.Elsewhere(OpenMode.FULLSCREEN)

    override fun applyScale(slot: SlotId, scale: Float): SlotDisplay? = null

    override fun attachSurface(
        slot: SlotId,
        surface: Surface,
        widthPx: Int,
        heightPx: Int,
        densityDpi: Int,
        scale: Float,
    ): SlotDisplay? = null

    override fun detachSurface(slot: SlotId, surface: Surface) = Unit

    override fun dispatchTouch(slot: SlotId, event: MotionEvent): Boolean = true
}
