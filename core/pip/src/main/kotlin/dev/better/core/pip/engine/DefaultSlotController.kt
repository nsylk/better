package dev.better.core.pip.engine

import android.view.MotionEvent
import android.view.Surface
import dev.better.core.pip.OpenMode
import dev.better.core.pip.SlotConfig
import dev.better.core.pip.SlotController
import dev.better.core.pip.SlotFailure
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotRatio
import dev.better.core.pip.SlotState
import dev.better.core.pip.SlotStore
import dev.better.core.pip.SlotsConfig
import dev.better.core.pip.appOrNull
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Общая логика слотов для настоящего движка и заглушки.
 *
 * Все изменения идут в [scope] с одним потоком (главным). На слот приходится одна активная операция:
 * новая отменяет предыдущую, поэтому устаревшая команда не может изменить состояние.
 */
internal class DefaultSlotController(
    private val scope: CoroutineScope,
    private val store: SlotStore,
    private val engine: SlotEngine,
) : SlotController {

    private val _states = MutableStateFlow(SlotId.entries.associateWith { SlotState.Empty as SlotState })
    override val states: StateFlow<Map<SlotId, SlotState>> = _states.asStateFlow()

    private val _config = MutableStateFlow(SlotsConfig())
    override val config: StateFlow<SlotsConfig> = _config.asStateFlow()

    private val _expanded = MutableStateFlow<SlotId?>(null)
    override val expanded: StateFlow<SlotId?> = _expanded.asStateFlow()

    private val operations = mutableMapOf<SlotId, Job>()

    init {
        engine.taskGone.onEach { slot -> onTaskGone(slot) }.launchIn(scope)
        scope.launch {
            _config.value = store.config.first { it.seeded }
            // Пользователь мог назначить приложение, пока читались настройки: такой слот не трогаем.
            val pending = SlotId.entries.filter { operations[it] == null && _config.value[it].app != null }
            pending.forEach { slot ->
                val saved = _config.value[slot]
                dispatch(slot, SlotEvent.Assigned(saved.app!!, saved.autostart))
            }
            // Порядок из раздела 5.5: сначала слот A, затем B.
            pending.filter { _config.value[it].autostart }.forEach { slot ->
                val app = _config.value[slot].app
                if (app != null && operations[slot] == null) launchOperation(slot) { open(slot, app) }.join()
            }
        }
    }

    override fun setRatio(ratio: SlotRatio) = updateConfig { it.copy(layout = it.layout.copy(ratio = ratio)) }

    override fun swapSides() = updateConfig { it.copy(layout = it.layout.swapped()) }

    override fun expand(slot: SlotId) {
        _expanded.value = slot
    }

    override fun collapse() {
        _expanded.value = null
    }

    override fun assign(slot: SlotId, app: ComponentRef?) {
        val previous = _config.value[slot].app
        if (previous == app) {
            if (app != null && states.value[slot] !is SlotState.Running) retry(slot)
            return
        }
        val other = slot.other
        val exchange = app != null && _config.value[other].app?.packageName == app.packageName
        updateConfig { current ->
            val updated = current.with(slot, current[slot].copy(app = app, openMode = rememberedMode(current, app)))
            if (!exchange) return@updateConfig updated
            updated.with(other, updated[other].copy(app = previous, openMode = rememberedMode(current, previous)))
        }
        if (exchange) {
            start(slot, app, closing = null)
            start(other, previous, closing = null)
        } else {
            start(slot, app, closing = previous)
        }
    }

    override fun configure(slot: SlotId, transform: (SlotConfig) -> SlotConfig) {
        val before = _config.value[slot]
        val after = transform(before).let {
            it.copy(app = before.app, scale = it.scale.coerceIn(SlotConfig.MIN_SCALE, SlotConfig.MAX_SCALE))
        }
        if (after == before) return
        updateConfig { it.with(slot, after) }
        if (after.scale != before.scale) {
            engine.applyScale(slot, after.scale)?.let { dispatch(slot, SlotEvent.Opened(it)) }
        }
        if (after.openMode != before.openMode && after.app != null) retry(slot)
    }

    override fun restart(slot: SlotId) {
        val app = _config.value[slot].app ?: return
        dispatch(slot, SlotEvent.Launch(app))
        launchOperation(slot) {
            engine.close(slot, app)
            open(slot, app)
        }
    }

    override fun retry(slot: SlotId) {
        val app = _config.value[slot].app ?: return
        dispatch(slot, SlotEvent.Launch(app))
        launchOperation(slot) { open(slot, app) }
    }

    override fun back(slot: SlotId) {
        if (states.value[slot] is SlotState.Running) scope.launch { engine.back(slot) }
    }

    override fun openInSystem(slot: SlotId) {
        val app = _config.value[slot].app ?: return
        // Разовое действие, поэтому запомненный способ открытия не меняется.
        launchOperation(slot) {
            dispatch(
                slot,
                when (val result = engine.openInSystem(slot, app)) {
                    is OpenResult.InSlot -> SlotEvent.Opened(result.display)
                    is OpenResult.Elsewhere -> SlotEvent.OpenedElsewhere(result.mode)
                    is OpenResult.Failed -> SlotEvent.Failed(result.reason)
                },
            )
        }
    }

    override fun onHostVisibilityChanged(visible: Boolean) {
        if (!visible) return
        SlotId.entries.forEach { slot ->
            val state = states.value[slot] as? SlotState.Running ?: return@forEach
            scope.launch { if (!engine.isAlive(slot, state.app)) onTaskGone(slot) }
        }
    }

    override fun attachSurface(slot: SlotId, surface: Surface, widthPx: Int, heightPx: Int, densityDpi: Int) {
        val display = engine.attachSurface(slot, surface, widthPx, heightPx, densityDpi) ?: return
        if (states.value[slot] is SlotState.Running) dispatch(slot, SlotEvent.Opened(display))
    }

    override fun detachSurface(slot: SlotId) = engine.detachSurface(slot)

    override fun dispatchTouch(slot: SlotId, event: MotionEvent): Boolean =
        states.value[slot] is SlotState.Running && engine.dispatchTouch(slot, event)

    private fun start(slot: SlotId, app: ComponentRef?, closing: ComponentRef?) {
        dispatch(slot, if (app == null) SlotEvent.Cleared else SlotEvent.Launch(app))
        launchOperation(slot) {
            closing?.let { engine.close(slot, it) }
            app?.let { open(slot, it) }
        }
    }

    private suspend fun open(slot: SlotId, app: ComponentRef) = apply(slot, engine.open(slot, app, _config.value[slot]))

    private fun apply(slot: SlotId, result: OpenResult) {
        when (result) {
            is OpenResult.InSlot -> {
                dispatch(slot, SlotEvent.Opened(result.display))
                remember(slot, OpenMode.IN_SLOT)
            }
            is OpenResult.Elsewhere -> {
                dispatch(slot, SlotEvent.OpenedElsewhere(result.mode))
                remember(slot, result.mode)
            }
            is OpenResult.Failed -> dispatch(slot, SlotEvent.Failed(result.reason))
        }
    }

    /** Приложение пропало: одна попытка сразу и одна повторная через [RETRY_DELAY_MS]. Постоянного надзора нет. */
    private fun onTaskGone(slot: SlotId) {
        val before = states.value[slot]
        dispatch(slot, SlotEvent.TaskGone)
        val lost = states.value[slot] as? SlotState.Lost ?: return
        if (before !is SlotState.Running || !_config.value[slot].restoreAfterSleep) return
        dispatch(slot, SlotEvent.Restore)
        launchOperation(slot) {
            val slotConfig = _config.value[slot]
            val first = engine.open(slot, lost.app, slotConfig)
            if (first !is OpenResult.Failed) return@launchOperation apply(slot, first)
            delay(RETRY_DELAY_MS)
            apply(slot, engine.open(slot, lost.app, slotConfig))
        }
    }

    private fun launchOperation(slot: SlotId, block: suspend () -> Unit): Job {
        operations[slot]?.cancel()
        return scope.launch {
            // Движок обязан ответить сам. Это защита от зависшего канала: слот не остаётся в ожидании навсегда.
            withTimeoutOrNull(OPERATION_TIMEOUT_MS) { block() }
                ?: dispatch(slot, SlotEvent.Failed(SlotFailure.LAUNCH_FAILED))
        }.also { operations[slot] = it }
    }

    private fun dispatch(slot: SlotId, event: SlotEvent) {
        _states.update { all -> all + (slot to SlotStateMachine.reduce(all.getValue(slot), event)) }
    }

    private fun remember(slot: SlotId, mode: OpenMode) {
        val pkg = states.value[slot]?.appOrNull?.packageName ?: return
        if (_config.value.lastOpenModes[pkg] == mode) return
        updateConfig { it.copy(lastOpenModes = it.lastOpenModes + (pkg to mode)) }
    }

    /** Способ открытия принадлежит приложению, а не слоту: приложение, которое не живёт в окне, помнит это. */
    private fun rememberedMode(config: SlotsConfig, app: ComponentRef?): OpenMode =
        app?.let { config.lastOpenModes[it.packageName] } ?: OpenMode.IN_SLOT

    private fun updateConfig(transform: (SlotsConfig) -> SlotsConfig) {
        _config.update(transform)
        scope.launch { store.update(transform) }
    }

    companion object {
        const val RETRY_DELAY_MS = 350L
        const val OPERATION_TIMEOUT_MS = 20_000L
    }
}
