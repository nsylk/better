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
import dev.better.core.pip.statesBeforeStart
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
    /** Прочитанное до создания. С ним слоты с первого мгновения те же, что были на экране, а не пустые. */
    saved: SlotsConfig? = null,
    private val elapsedMs: () -> Long = { System.nanoTime() / 1_000_000 },
) : SlotController {

    /** Первый запуск: приложения по умолчанию ещё не подставлены, их нужно дождаться. */
    private val isSeeded = saved?.seeded == true

    private val _states = MutableStateFlow((saved ?: SlotsConfig()).statesBeforeStart())
    override val states: StateFlow<Map<SlotId, SlotState>> = _states.asStateFlow()

    private val _config = MutableStateFlow(saved ?: SlotsConfig())
    override val config: StateFlow<SlotsConfig> = _config.asStateFlow()

    private val _expanded = MutableStateFlow<SlotId?>(null)
    override val expanded: StateFlow<SlotId?> = _expanded.asStateFlow()

    private val _lastTouched = MutableStateFlow<SlotId?>(null)
    override val lastTouched: StateFlow<SlotId?> = _lastTouched.asStateFlow()

    private val operations = mutableMapOf<SlotId, Job>()

    /** Когда приложение вернулось в слот само, без владельца. */
    private val restoredAt = mutableMapOf<SlotId, Long>()

    private var isHostStarted = true
    private var isHostCovered = false
    private val isHostVisible get() = isHostStarted && !isHostCovered

    /** Слоты, чьё приложение отдано на весь экран на время, по кнопке «Открыть в системе». */
    private val lent = mutableSetOf<SlotId>()

    init {
        engine.losses.onEach { onLost(it.slot, it.reason) }.launchIn(scope)
        engine.drawn.onEach { dispatch(it.slot, SlotEvent.Drawn(it.isDrawn)) }.launchIn(scope)
        engine.channelReady.onEach { retryWaiting { it in WAITING_FOR_CHANNEL } }.launchIn(scope)
        engine.hostCovered.onEach { covered -> changeHost { isHostCovered = covered } }.launchIn(scope)
        scope.launch {
            if (!isSeeded) _config.value = store.config.first { it.seeded }
            // Пользователь мог назначить приложение, пока читались настройки: такой слот не трогаем.
            _config.value.widgetSlot?.let { dispatch(it, SlotEvent.WidgetsShown) }
            val pending = SlotId.entries.filter { operations[it] == null && _config.value[it].app != null && !hasWidgets(it) }
            pending.forEach { slot ->
                dispatch(slot, SlotEvent.Assigned(_config.value[slot].app!!, _config.value.startsByItself(slot)))
            }
            // Порядок из раздела 5.5: сначала слот A, затем B.
            openInOrder(pending.filter { _config.value.startsByItself(it) }) { operations[it] == null }
        }
    }

    override fun setRatio(ratio: SlotRatio) = updateConfig { it.copy(layout = it.layout.copy(ratio = ratio)) }

    override fun swapSides() = updateConfig { it.copy(layout = it.layout.swapped()) }

    override fun expand(slot: SlotId) {
        if (!hasWidgets(slot)) _expanded.value = slot
    }

    override fun collapse() {
        _expanded.value = null
    }

    private fun hasWidgets(slot: SlotId): Boolean = _config.value.widgetSlot == slot

    override fun showWidgets(slot: SlotId) {
        val previous = _config.value.widgetSlot
        if (previous == slot) return
        val app = _config.value[slot].app
        if (_expanded.value == slot) collapse()
        updateConfig { it.copy(widgetSlot = slot) }
        dispatch(slot, SlotEvent.WidgetsShown)
        launchOperation(slot) { engine.vacate(slot, app) }
        previous?.let(::bringBack)
    }

    override fun showApp(slot: SlotId) {
        if (!hasWidgets(slot)) return
        updateConfig { it.copy(widgetSlot = null) }
        bringBack(slot)
    }

    private fun bringBack(slot: SlotId) =
        if (_config.value[slot].app == null) dispatch(slot, SlotEvent.Cleared) else retry(slot)

    override fun assign(slot: SlotId, app: ComponentRef?) {
        val previous = _config.value[slot].app
        if (hasWidgets(slot)) {
            if (previous == app && app != null) return showApp(slot)
            updateConfig { it.copy(widgetSlot = null) }
        }
        if (previous == app) {
            if (app == null) dispatch(slot, SlotEvent.Cleared)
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
        // Приложение помнил слот с виджетами: окна у него нет, меняться нечем.
        if (exchange && !hasWidgets(other)) {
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
        val app = appInWindow(slot) ?: return
        dispatch(slot, SlotEvent.Launch(app))
        launchOperation(slot) {
            engine.close(slot, app, force = true)
            open(slot, app)
        }
    }

    /** Приложение слота, если слот не занят виджетами. */
    private fun appInWindow(slot: SlotId): ComponentRef? = _config.value[slot].app.takeUnless { hasWidgets(slot) }

    override fun retry(slot: SlotId) {
        val app = appInWindow(slot) ?: return
        dispatch(slot, SlotEvent.Launch(app))
        launchOperation(slot) { open(slot, app) }
    }

    override fun back(slot: SlotId) {
        if (states.value[slot] is SlotState.Running) scope.launch { engine.back(slot) }
    }

    override fun onWidgetsTouched() {
        _lastTouched.value = _config.value.widgetSlot ?: return
    }

    override fun backInLastTouched(): Boolean {
        val slot = _lastTouched.value?.takeIf { states.value[it] is SlotState.Running } ?: return false
        back(slot)
        return true
    }

    override fun openInSystem(slot: SlotId) {
        val app = appInWindow(slot) ?: return
        // Разовое действие, поэтому запомненный способ открытия не меняется.
        launchOperation(slot) {
            when (val result = engine.openInSystem(slot, app)) {
                is OpenResult.InSlot -> dispatch(slot, SlotEvent.Opened(result.display, result.isDrawn))
                is OpenResult.Failed -> dispatch(slot, SlotEvent.Failed(result.reason))
                is OpenResult.Elsewhere -> {
                    lent += slot
                    dispatch(slot, SlotEvent.OpenedElsewhere(result.mode))
                }
            }
        }
    }

    override fun onHostVisibilityChanged(visible: Boolean) = changeHost {
        isHostStarted = visible
        // Экран открылся: это новее последнего сообщения помощника, ждать следующего незачем.
        if (visible) isHostCovered = false
    }

    private inline fun changeHost(change: () -> Unit) {
        val wasVisible = isHostVisible
        change()
        if (isHostVisible && !wasVisible) onHostReturned()
    }

    private fun onHostReturned() {
        SlotId.entries.forEach { slot ->
            when (val state = states.value[slot]) {
                is SlotState.Running -> scope.launch {
                    val failure = engine.check(slot, state.app) ?: return@launch
                    // Пока шла проверка, пользователь мог открыть в слоте другое приложение.
                    if (states.value[slot] == state) onLost(slot, failure)
                }
                is SlotState.Fallback -> if (slot in lent) retry(slot)
                is SlotState.Lost ->
                    if (state.reason == SlotFailure.TASK_GONE && _config.value[slot].restoreAfterSleep) retry(slot)
                else -> Unit
            }
        }
    }

    override fun attachSurface(slot: SlotId, surface: Surface, widthPx: Int, heightPx: Int, densityDpi: Int) {
        // Экран убирает поверхность чуть позже, чем слот отдан виджетам: дисплей от неё не должен ожить.
        if (hasWidgets(slot)) return
        val scale = _config.value[slot].scale
        val display = engine.attachSurface(slot, surface, widthPx, heightPx, densityDpi, scale) ?: return
        if (states.value[slot] is SlotState.Running) dispatch(slot, SlotEvent.Opened(display))
        // Приложение ждало поверхность дольше срока: лаунчер запустился скрытым.
        retryWaiting { it == SlotFailure.DISPLAY_FAILED }
    }

    override fun detachSurface(slot: SlotId, surface: Surface) = engine.detachSurface(slot, surface)

    override fun dispatchTouch(slot: SlotId, event: MotionEvent): Boolean {
        if (states.value[slot] !is SlotState.Running) return false
        if (event.actionMasked == MotionEvent.ACTION_DOWN) _lastTouched.value = slot
        return engine.dispatchTouch(slot, event)
    }

    private fun start(slot: SlotId, app: ComponentRef?, closing: ComponentRef?) {
        dispatch(slot, if (app == null) SlotEvent.Cleared else SlotEvent.Launch(app))
        launchOperation(slot) {
            closing?.let { engine.close(slot, it, force = false) }
            app?.let { open(slot, it) }
        }
    }

    private suspend fun open(slot: SlotId, app: ComponentRef) = apply(slot, engine.open(slot, app, _config.value[slot]))

    private fun apply(slot: SlotId, result: OpenResult) {
        when (result) {
            is OpenResult.InSlot -> {
                dispatch(slot, SlotEvent.Opened(result.display, result.isDrawn))
                remember(slot, OpenMode.IN_SLOT)
            }
            is OpenResult.Elsewhere -> {
                dispatch(slot, SlotEvent.OpenedElsewhere(result.mode))
                remember(slot, result.mode)
            }
            is OpenResult.Failed -> dispatch(slot, SlotEvent.Failed(result.reason))
        }
    }

    /**
     * Приложение пропало: одна попытка сразу и одна повторная через [RETRY_DELAY_MS]. Постоянного надзора нет:
     * пропало снова вскоре после возврата — дальше решает владелец, иначе падающее приложение запускалось бы без конца.
     * Если пропал канал, запускать нечем: слот ждёт [SlotEngine.channelReady].
     */
    private fun onLost(slot: SlotId, reason: SlotFailure) {
        val running = states.value[slot] as? SlotState.Running ?: return
        val app = running.app
        dispatch(slot, if (reason == SlotFailure.TASK_GONE) SlotEvent.TaskGone else SlotEvent.Failed(reason))
        if (reason != SlotFailure.TASK_GONE || !_config.value[slot].restoreAfterSleep || !isHostVisible) return
        val livedMs = restoredAt.remove(slot)?.let { elapsedMs() - it }
        if (livedMs != null && (livedMs < STEADY_AFTER_MS || running.isDrawn == false)) return
        dispatch(slot, SlotEvent.Restore)
        launchOperation(slot) {
            val slotConfig = _config.value[slot]
            var result = engine.open(slot, app, slotConfig)
            if (result is OpenResult.Failed) {
                delay(RETRY_DELAY_MS)
                result = engine.open(slot, app, slotConfig)
            }
            apply(slot, result)
            // Отсчёт с открытия, а не с начала попытки: сам запуск бывает долгим.
            if (result is OpenResult.InSlot) restoredAt[slot] = elapsedMs()
        }
    }

    /** Запускает слоты, остановленные по одной из причин [reason]: то, чего они ждали, появилось. */
    private fun retryWaiting(reason: (SlotFailure) -> Boolean) {
        val waiting = SlotId.entries.filter { slot ->
            (states.value[slot] as? SlotState.Lost)?.let { reason(it.reason) } == true
        }
        waiting.forEach { slot -> _config.value[slot].app?.let { dispatch(slot, SlotEvent.Launch(it)) } }
        scope.launch { openInOrder(waiting) { states.value[it] is SlotState.Starting } }
    }

    /** Слоты по очереди: одновременный холодный запуск двух приложений на ГУ заметно медленнее. */
    private suspend fun openInOrder(slots: List<SlotId>, stillNeeded: (SlotId) -> Boolean) = slots.forEach { slot ->
        val app = _config.value[slot].app
        if (app != null && stillNeeded(slot)) launchOperation(slot) { open(slot, app) }.join()
    }

    private fun launchOperation(slot: SlotId, block: suspend () -> Unit): Job {
        operations[slot]?.cancel()
        lent -= slot
        restoredAt -= slot
        return scope.launch {
            // Движок обязан ответить сам. Это защита от зависшего канала: слот не остаётся в ожидании навсегда.
            withTimeoutOrNull(OPERATION_TIMEOUT_MS) { block() }
                ?: dispatch(slot, SlotEvent.Failed(SlotFailure.DISPLAY_FAILED))
        }.also { operations[slot] = it }
    }

    private fun dispatch(slot: SlotId, event: SlotEvent) {
        val hasNoApp = event == SlotEvent.Cleared || event == SlotEvent.WidgetsShown
        if (hasNoApp && _lastTouched.value == slot) _lastTouched.value = null
        _states.update { all -> all + (slot to SlotStateMachine.reduce(all.getValue(slot), event)) }
        if (event is SlotEvent.Failed && event.reason in CHANNEL_CLOSED) recheckChannel()
    }

    /**
     * Отказ из-за канала решается раньше, чем доходит до слота. Канал мог за это время вернуться, и [SlotEngine.channelReady]
     * застало слот ещё запускающимся. Второго события не будет, поэтому после отказа канал проверяется сам.
     */
    private fun recheckChannel() {
        scope.launch {
            delay(RETRY_DELAY_MS)
            if (engine.isChannelReady) retryWaiting { it in CHANNEL_CLOSED }
        }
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

        /** Прожило после возврата дольше — следующая пропажа считается первой. */
        const val STEADY_AFTER_MS = 60_000L
        const val OPERATION_TIMEOUT_MS = 90_000L
        private val CHANNEL_CLOSED = setOf(SlotFailure.SHELL_UNAVAILABLE, SlotFailure.SHELL_NEEDS_AUTHORIZATION)
        private val WAITING_FOR_CHANNEL = CHANNEL_CLOSED + SlotFailure.DISPLAY_FAILED
    }
}
