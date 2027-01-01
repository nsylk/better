package dev.better.core.pip.engine

import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import dev.better.core.pip.OpenMode
import dev.better.core.pip.SlotConfig
import dev.better.core.pip.SlotDisplay
import dev.better.core.pip.SlotFailure
import dev.better.core.pip.SlotId
import dev.better.core.pip.display.PixelSize
import dev.better.core.pip.display.SlotGeometry
import dev.better.core.pip.display.SlotScreen
import dev.better.core.pip.display.SlotScreenFactory
import dev.better.core.pip.fallback.AppOpener
import dev.better.core.pip.helper.HelperWire.Request
import dev.better.core.pip.helper.HelperWire.Status
import dev.better.core.pip.helper.SlotHelperClient
import dev.better.core.pip.input.TouchFrame
import dev.better.core.shell.ComponentRef
import dev.better.core.shell.ShellCommand
import dev.better.core.shell.ShellCommandExecutor
import dev.better.core.shell.ShellState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Настоящие слоты: у каждого свой виртуальный дисплей, приложения открывает и двигает помощник.
 *
 * Дисплей создаётся при первом появлении поверхности и живёт до конца процесса. Когда лаунчер
 * скрыт или поверхность забрала камера, отключается только картинка, приложение продолжает работать.
 */
internal class VirtualDisplayEngine(
    scope: CoroutineScope,
    private val shell: ShellCommandExecutor,
    private val helper: SlotHelperClient,
    private val screens: SlotScreenFactory,
    private val opener: AppOpener,
    /** Берётся держать приложение без окна. `false` — приложение закрывается. */
    private val keepRunning: suspend (ComponentRef) -> Boolean = { false },
    /** Приложение играет: часть плееров замолкает, когда их экран погашен. */
    private val isPlaying: (ComponentRef) -> Boolean = { false },
    private val elapsedMs: () -> Long = { System.nanoTime() / 1_000_000 },
) : SlotEngine {

    private class Host(val screen: SlotScreen, val view: PixelSize, val size: PixelSize, val densityDpi: Int) {
        val display = SlotDisplay(screen.displayId, size.width, size.height, densityDpi)
    }

    private val hosts = MutableStateFlow<Map<SlotId, Host>>(emptyMap())

    /** Что сейчас открыто в слотах. Нужно, чтобы вернуть наблюдение после перезапуска помощника. */
    private val opened = mutableMapOf<SlotId, ComponentRef>()

    /** Поверхность, которую сейчас показывает слот. */
    private val pictures = mutableMapOf<SlotId, Surface>()

    private val _losses = MutableSharedFlow<SlotLoss>(extraBufferCapacity = 16)
    override val losses: Flow<SlotLoss> = _losses.asSharedFlow()

    override val channelReady: Flow<Unit> =
        shell.state.map { it is ShellState.Ready }.distinctUntilChanged().filter { it }.map { }

    override val isChannelReady: Boolean get() = shell.state.value is ShellState.Ready

    override val hostCovered: Flow<Boolean> = helper.hostCovered

    override val drawn: Flow<SlotDrawn> = helper.drawn.mapNotNull { message ->
        hosts.value.entries.firstOrNull { it.value.screen.displayId == message.displayId }?.key
            ?.takeIf { it in opened }?.let { SlotDrawn(it, message.isDrawn) }
    }

    init {
        helper.taskGone.onEach { gone ->
            val slot = hosts.value.entries.firstOrNull { it.value.screen.displayId == gone.displayId }?.key
            if (slot != null && opened[slot]?.packageName == gone.packageName) lose(slot, SlotFailure.TASK_GONE)
        }.launchIn(scope)
        helper.disconnected.onEach { recoverHelper() }.launchIn(scope)
    }

    override suspend fun open(slot: SlotId, app: ComponentRef, config: SlotConfig): OpenResult {
        opened.remove(slot)
        val target = opener.resolve(app) ?: return OpenResult.Failed(SlotFailure.APP_NOT_INSTALLED)
        if (config.openMode != OpenMode.IN_SLOT) return openElsewhere(target, config.openMode)
        channelFailure()?.let { return OpenResult.Failed(it) }
        val host = awaitHost(slot) ?: return OpenResult.Failed(SlotFailure.DISPLAY_FAILED)

        val status = ask { id ->
            Request.Launch(id, host.screen.displayId, target.packageName, target.className)
        }
        return when (status) {
            Status.OK -> {
                opened[slot] = target
                helper.watchDrawn(host.screen.displayId)
                // Первого ответа системы на занятом старте ждать до полуминуты, а слот должен знать сразу.
                OpenResult.InSlot(hosts.value[slot]?.display ?: host.display, isDrawn = false)
            }
            // Приложение уже на весь экран и в слот не идёт: это его постоянное свойство, контроллер запомнит.
            Status.STAYED_ON_MAIN -> OpenResult.Elsewhere(OpenMode.FULLSCREEN)
            Status.NOT_FOUND, Status.REJECTED -> OpenResult.Failed(SlotFailure.LAUNCH_FAILED)
            // Сбой помощника, а не приложения: слот предложит повтор.
            Status.ERROR -> OpenResult.Failed(SlotFailure.DISPLAY_FAILED)
            null -> OpenResult.Failed(channelFailure() ?: SlotFailure.DISPLAY_FAILED)
        }
    }

    override suspend fun check(slot: SlotId, app: ComponentRef): SlotFailure? {
        val displayId = hosts.value[slot]?.screen?.displayId ?: return SlotFailure.DISPLAY_FAILED
        return when (ask { id -> Request.HasTask(id, displayId, app.packageName) }) {
            Status.OK -> {
                // Помощник мог быть перезапущен, а экран приложения создан заново, пока лаунчер был скрыт.
                helper.watchDrawn(displayId)
                null
            }
            Status.ERROR -> SlotFailure.DISPLAY_FAILED
            null -> channelFailure() ?: SlotFailure.DISPLAY_FAILED
            else -> SlotFailure.TASK_GONE
        }
    }

    override suspend fun close(slot: SlotId, app: ComponentRef, force: Boolean) {
        opened.remove(slot)
        val displayId = hosts.value[slot]?.screen?.displayId
        if (displayId != null) helper.request { id -> Request.Close(id, displayId, app.packageName) }
        if (force) shell.exec(ShellCommand.ForceStop(app.packageName))
    }

    override suspend fun vacate(slot: SlotId, app: ComponentRef?) {
        opened.remove(slot)
        val host = hosts.value[slot]
        // Плеер уходит на скрытый дисплей до того, как этот исчезнет: иначе система закрыла бы его экран.
        if (app != null && !keepRunning(app) && host != null) {
            helper.request { id -> Request.Close(id, host.screen.displayId, app.packageName) }
        }
        pictures.remove(slot)
        hosts.update { it - slot }
        host?.screen?.release()
    }

    override suspend fun back(slot: SlotId) {
        hosts.value[slot]?.let { helper.key(it.screen.displayId, KeyEvent.KEYCODE_BACK) }
    }

    override suspend fun openInSystem(slot: SlotId, app: ComponentRef): OpenResult {
        opened.remove(slot)
        val displayId = hosts.value[slot]?.screen?.displayId
        // Перенос сохраняет открытый экран приложения. Если не вышло, приложение запускается заново.
        val moved = displayId != null &&
            helper.request { id -> Request.MoveToMain(id, displayId, app.packageName) } == Status.OK
        if (moved) return OpenResult.Elsewhere(OpenMode.FULLSCREEN)
        val target = opener.resolve(app) ?: return OpenResult.Failed(SlotFailure.APP_NOT_INSTALLED)
        return openElsewhere(target, OpenMode.FULLSCREEN)
    }

    override fun applyScale(slot: SlotId, scale: Float): SlotDisplay? {
        val host = hosts.value[slot] ?: return null
        return resize(slot, host, host.view, host.densityDpi, scale)
    }

    override fun attachSurface(
        slot: SlotId,
        surface: Surface,
        widthPx: Int,
        heightPx: Int,
        densityDpi: Int,
        scale: Float,
    ): SlotDisplay? {
        val view = PixelSize(widthPx, heightPx)
        val existing = hosts.value[slot]
        pictures[slot] = surface
        if (existing != null) {
            val display = resize(slot, existing, view, densityDpi, scale)
            existing.screen.setSurface(surface)
            return display
        }
        val size = SlotGeometry.displaySize(widthPx, heightPx, scale)
        val screen = screens.create("better-slot-${slot.name}", size, densityDpi, surface) ?: return null
        val host = Host(screen, view, size, densityDpi)
        hosts.update { it + (slot to host) }
        return host.display
    }

    override fun detachSurface(slot: SlotId, surface: Surface) {
        if (pictures[slot] !== surface) return
        pictures.remove(slot)
        val screen = hosts.value[slot]?.screen ?: return
        if (opened[slot]?.let(isPlaying) == true) screen.keepOn() else screen.setSurface(null)
    }

    override fun dispatchTouch(slot: SlotId, event: MotionEvent): Boolean {
        val host = hosts.value[slot] ?: return false
        TouchFrame.from(event, host.screen.displayId, host.view, host.size)?.let(helper::touch)
        return true
    }

    private fun resize(slot: SlotId, host: Host, view: PixelSize, densityDpi: Int, scale: Float): SlotDisplay {
        val size = SlotGeometry.displaySize(view.width, view.height, scale)
        if (size != host.size || densityDpi != host.densityDpi) {
            host.screen.resize(size, densityDpi)
            if (slot in opened) helper.watchDrawn(host.screen.displayId)
        }
        val updated = Host(host.screen, view, size, densityDpi)
        hosts.update { it + (slot to updated) }
        return updated.display
    }

    /**
     * Помощник гибнет вместе с каналом, а канал часто возвращается сразу: перезапуск adbd занимает секунды.
     * Поэтому вопрос, который оборвался сразу, повторяется один раз, когда канал готов.
     * После долгого молчания повтора нет: слот сообщает о сбое, решает пользователь.
     */
    private suspend fun ask(build: (id: Int) -> Request): Status? {
        val started = elapsedMs()
        helper.request(build)?.let { return it }
        val isBroken = elapsedMs() - started < QUICK_FAILURE_MS
        return if (isBroken && channelFailure() == null) helper.request(build) else null
    }

    private suspend fun openElsewhere(app: ComponentRef, mode: OpenMode): OpenResult =
        opener.open(app, mode)?.let { OpenResult.Elsewhere(it) } ?: OpenResult.Failed(SlotFailure.LAUNCH_FAILED)

    private suspend fun awaitHost(slot: SlotId): Host? =
        withTimeoutOrNull(SURFACE_WAIT_MS) { hosts.mapNotNull { it[slot] }.first() }

    /** Ждёт, пока канал подключается. `null` означает, что он готов. */
    private suspend fun channelFailure(): SlotFailure? {
        val state = withTimeoutOrNull(CHANNEL_WAIT_MS) { shell.state.first { it != ShellState.Connecting } }
        return when (state) {
            is ShellState.Ready -> null
            ShellState.NeedsAuthorization -> SlotFailure.SHELL_NEEDS_AUTHORIZATION
            else -> SlotFailure.SHELL_UNAVAILABLE
        }
    }

    /** Без помощника картинка остаётся, но касания не доходят. Одна попытка поднять его, затем слот честно сообщает о потере. */
    private suspend fun recoverHelper() {
        if (opened.isEmpty()) return
        delay(HELPER_RESTART_DELAY_MS)
        opened.toMap().forEach { (slot, app) -> check(slot, app)?.let { lose(slot, it) } }
    }

    private fun lose(slot: SlotId, reason: SlotFailure) {
        opened.remove(slot)
        _losses.tryEmit(SlotLoss(slot, reason))
    }

    companion object {
        const val SURFACE_WAIT_MS = 10_000L
        const val CHANNEL_WAIT_MS = 8_000L
        const val HELPER_RESTART_DELAY_MS = 350L
        const val QUICK_FAILURE_MS = 15_000L
    }
}
