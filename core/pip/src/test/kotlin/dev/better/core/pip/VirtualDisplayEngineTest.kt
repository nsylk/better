package dev.better.core.pip

import android.graphics.SurfaceTexture
import android.view.Surface
import dev.better.core.pip.display.PixelSize
import dev.better.core.pip.display.SlotScreen
import dev.better.core.pip.engine.OpenResult
import dev.better.core.pip.engine.SlotLoss
import dev.better.core.pip.engine.VirtualDisplayEngine
import dev.better.core.pip.fallback.AppOpener
import dev.better.core.pip.helper.HelperWire.Message
import dev.better.core.pip.helper.HelperWire.Request
import dev.better.core.pip.helper.HelperWire.Status
import dev.better.core.pip.helper.SlotHelperClient
import dev.better.core.pip.input.TouchFrame
import dev.better.core.shell.ComponentRef
import dev.better.core.shell.ShellBackend
import dev.better.core.shell.ShellCommand
import dev.better.core.shell.ShellCommandExecutor
import dev.better.core.shell.ShellResult
import dev.better.core.shell.ShellState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import dev.better.core.pip.engine.DefaultSlotController
import dev.better.core.pip.engine.SlotDrawn

@OptIn(ExperimentalCoroutinesApi::class)
class VirtualDisplayEngineTest {

    private val maps = ComponentRef("com.maps", "com.maps.Main")
    private val surface = Surface(null as SurfaceTexture?)

    private val shell = object : ShellCommandExecutor {
        val commands = mutableListOf<ShellCommand>()
        override val state = MutableStateFlow<ShellState>(ShellState.Ready(ShellBackend.LOCAL_ADB))
        override suspend fun reconnect() = state.value
        override suspend fun exec(command: ShellCommand): ShellResult {
            commands += command
            return ShellResult.Success()
        }
    }

    private val helper = object : SlotHelperClient {
        val requests = mutableListOf<Request>()
        var answer: (Request) -> Status? = { Status.OK }
        var answerDelayMs = 0L
        override val taskGone = MutableSharedFlow<Message.TaskGone>(extraBufferCapacity = 4)
        override val hostCovered = MutableSharedFlow<Boolean>(extraBufferCapacity = 4)
        override val disconnected = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
        override val drawn = MutableSharedFlow<Message.Drawn>(extraBufferCapacity = 4)
        val watched = mutableListOf<Int>()
        override fun watchDrawn(displayId: Int) {
            watched += displayId
        }
        override suspend fun request(build: (id: Int) -> Request): Status? {
            val request = build(1).also { requests += it }
            delay(answerDelayMs)
            return answer(request)
        }

        override fun key(displayId: Int, keyCode: Int) {
            requests += Request.Key(displayId, keyCode)
        }

        override fun touch(frame: TouchFrame) = Unit
    }

    private class FakeScreen(override val displayId: Int, var size: PixelSize) : SlotScreen {
        var picture: Surface? = null
        var resizes = 0
        override fun resize(size: PixelSize, densityDpi: Int) {
            this.size = size
            resizes++
        }

        override fun setSurface(surface: Surface?) {
            picture = surface
        }

        var isKeptOn = false
        override fun keepOn() {
            isKeptOn = true
        }

        var isReleased = false
        override fun release() {
            isReleased = true
        }
    }

    private val screens = mutableListOf<FakeScreen>()

    private val opener = object : AppOpener {
        var installed: (ComponentRef) -> ComponentRef? = { it }
        val opened = mutableListOf<OpenMode>()
        override fun resolve(app: ComponentRef) = installed(app)
        override suspend fun open(app: ComponentRef, mode: OpenMode): OpenMode {
            opened += mode
            return mode
        }
    }

    private val kept = mutableListOf<ComponentRef>()
    private var keeps = false
    private val playing = mutableSetOf<String>()

    private fun TestScope.engine(scope: CoroutineScope = backgroundScope) = VirtualDisplayEngine(
        scope = scope,
        shell = shell,
        helper = helper,
        screens = { _, size, _, surface ->
            FakeScreen(5 + screens.size, size).also {
                it.picture = surface
                screens += it
            }
        },
        opener = opener,
        keepRunning = { app -> keeps.also { if (it) kept += app } },
        isPlaying = { it.packageName in playing },
        elapsedMs = { testScheduler.currentTime },
    )

    private fun VirtualDisplayEngine.attach(slot: SlotId = SlotId.A, width: Int = 1152, scale: Float = 1f) =
        attachSurface(slot, surface, width, 936, 240, scale)

    private val config = SlotConfig(maps)

    @Test
    fun `app is launched on the display of its slot`() = runTest {
        val engine = engine()
        engine.attach(SlotId.B, width = 576)
        engine.attach(SlotId.A)
        val result = engine.open(SlotId.A, maps, config)
        assertEquals(OpenResult.InSlot(SlotDisplay(6, 1152, 936, 240), isDrawn = false), result)
        assertEquals(Request.Launch(1, 6, "com.maps", "com.maps.Main"), helper.requests.single())
    }

    @Test
    fun `first frame is watched after a launch, a new size and a return`() = runTest {
        val engine = engine()
        val told = mutableListOf<SlotDrawn>()
        engine.drawn.onEach { told += it }.launchIn(backgroundScope)
        runCurrent()
        engine.attach()
        assertTrue("приложения ещё нет, спрашивать не о чем", helper.watched.isEmpty())
        engine.open(SlotId.A, maps, config)
        assertEquals(listOf(5), helper.watched)
        helper.drawn.emit(Message.Drawn(5, false))
        helper.drawn.emit(Message.Drawn(77, true))
        runCurrent()
        assertEquals(listOf(SlotDrawn(SlotId.A, false)), told)

        engine.attach(width = 1152)
        assertEquals("размер прежний", 1, helper.watched.size)
        engine.attach(width = 576)
        assertEquals(2, helper.watched.size)
        assertNull(engine.check(SlotId.A, maps))
        assertEquals(3, helper.watched.size)

        // Приложение закрыто: запоздалый ответ о нём слоту не нужен.
        engine.close(SlotId.A, maps, force = false)
        helper.drawn.emit(Message.Drawn(5, true))
        runCurrent()
        assertEquals(1, told.size)
    }

    @Test
    fun `launch waits for the surface`() = runTest {
        val engine = engine()
        val result = async { engine.open(SlotId.A, maps, config) }
        advanceTimeBy(3_000)
        assertTrue(helper.requests.isEmpty())
        engine.attach()
        assertTrue(result.await() is OpenResult.InSlot)
    }

    @Test
    fun `hidden launcher does not wait forever`() = runTest {
        assertEquals(OpenResult.Failed(SlotFailure.DISPLAY_FAILED), engine().open(SlotId.A, maps, config))
    }

    @Test
    fun `cancelled launch never reaches the helper`() = runTest {
        val engine = engine()
        val job = launch { engine.open(SlotId.A, maps, config) }
        advanceTimeBy(1_000)
        job.cancel()
        engine.attach()
        advanceTimeBy(60_000)
        assertTrue(helper.requests.isEmpty())
    }

    @Test
    fun `failures name the reason`() = runTest {
        val engine = engine()
        engine.attach()

        opener.installed = { null }
        assertEquals(OpenResult.Failed(SlotFailure.APP_NOT_INSTALLED), engine.open(SlotId.A, maps, config))
        opener.installed = { it }

        shell.state.value = ShellState.NeedsAuthorization
        assertEquals(OpenResult.Failed(SlotFailure.SHELL_NEEDS_AUTHORIZATION), engine.open(SlotId.A, maps, config))
        shell.state.value = ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED)
        assertEquals(OpenResult.Failed(SlotFailure.SHELL_UNAVAILABLE), engine.open(SlotId.A, maps, config))
        shell.state.value = ShellState.Ready(ShellBackend.LOCAL_ADB)

        helper.answer = { Status.NOT_FOUND }
        assertEquals(OpenResult.Failed(SlotFailure.LAUNCH_FAILED), engine.open(SlotId.A, maps, config))
        helper.answer = { null }
        assertEquals(OpenResult.Failed(SlotFailure.DISPLAY_FAILED), engine.open(SlotId.A, maps, config))
        helper.answer = { Status.ERROR }
        assertEquals(OpenResult.Failed(SlotFailure.DISPLAY_FAILED), engine.open(SlotId.A, maps, config))
        helper.answer = { Status.STAYED_ON_MAIN }
        assertEquals(OpenResult.Elsewhere(OpenMode.FULLSCREEN), engine.open(SlotId.A, maps, config))
    }

    @Test
    fun `chosen fallback works without the shell channel`() = runTest {
        shell.state.value = ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED)
        val result = engine().open(SlotId.A, maps, config.copy(openMode = OpenMode.FULLSCREEN))
        assertEquals(OpenResult.Elsewhere(OpenMode.FULLSCREEN), result)
        assertEquals(listOf(OpenMode.FULLSCREEN), opener.opened)
    }

    @Test
    fun `surface comes and goes without recreating the display`() = runTest {
        val engine = engine()
        engine.attach()
        engine.detachSurface(SlotId.A, Surface(null as SurfaceTexture?))
        assertEquals(surface, screens.single().picture)
        engine.detachSurface(SlotId.A, surface)
        assertNull(screens.single().picture)

        engine.attach()
        assertEquals(surface, screens.single().picture)
        assertEquals(0, screens.single().resizes)

        // Раскрытие на весь экран меняет размер того же дисплея.
        assertEquals(1728, engine.attach(width = 1728)?.widthPx)
        assertEquals(PixelSize(1728, 936), screens.single().size)
        assertEquals(1, screens.size)
    }

    @Test
    fun `scale resizes the display`() = runTest {
        val engine = engine()
        engine.attach()
        assertEquals(SlotDisplay(5, 1536, 1248, 240), engine.applyScale(SlotId.A, 0.75f))
        assertNull(engine.applyScale(SlotId.B, 0.75f))
    }

    @Test
    fun `task loss is matched to the slot and app`() = runTest(UnconfinedTestDispatcher()) {
        val engine = engine()
        val losses = mutableListOf<SlotLoss>()
        engine.losses.onEach { losses += it }.launchIn(backgroundScope)
        engine.attach()
        engine.open(SlotId.A, maps, config)

        helper.taskGone.emit(Message.TaskGone(5, "com.other"))
        helper.taskGone.emit(Message.TaskGone(77, "com.maps"))
        assertTrue(losses.isEmpty())
        helper.taskGone.emit(Message.TaskGone(5, "com.maps"))
        assertEquals(listOf(SlotLoss(SlotId.A, SlotFailure.TASK_GONE)), losses)
    }

    @Test
    fun `helper crash is survived when it can be restarted`() = runTest(UnconfinedTestDispatcher()) {
        val engine = engine()
        val losses = mutableListOf<SlotLoss>()
        engine.losses.onEach { losses += it }.launchIn(backgroundScope)
        engine.attach()
        engine.open(SlotId.A, maps, config)

        helper.disconnected.emit(Unit)
        advanceTimeBy(1_000)
        assertEquals(Request.HasTask(1, 5, "com.maps"), helper.requests.last())
        assertTrue(losses.isEmpty())

        helper.answer = { null }
        shell.state.value = ShellState.Unavailable(ShellState.UnavailableReason.CONNECTION_LOST)
        helper.disconnected.emit(Unit)
        advanceTimeBy(1_000)
        assertEquals(listOf(SlotLoss(SlotId.A, SlotFailure.SHELL_UNAVAILABLE)), losses)
    }

    @Test
    fun `restart stops the process and back goes to the slot`() = runTest {
        val engine = engine()
        engine.attach()
        engine.open(SlotId.A, maps, config)
        engine.close(SlotId.A, maps, force = true)
        assertEquals(listOf<ShellCommand>(ShellCommand.ForceStop("com.maps")), shell.commands)
        engine.back(SlotId.A)
        runCurrent()
        assertEquals(Request.Key(5, 4), helper.requests.last())
    }

    @Test
    fun `opening in system keeps the task when it can`() = runTest {
        val engine = engine()
        engine.attach()
        assertEquals(OpenResult.Elsewhere(OpenMode.FULLSCREEN), engine.openInSystem(SlotId.A, maps))
        assertTrue(opener.opened.isEmpty())

        helper.answer = { Status.NOT_FOUND }
        engine.openInSystem(SlotId.A, maps)
        assertEquals(listOf(OpenMode.FULLSCREEN), opener.opened)
    }

    @Test
    fun `app that survived a channel break stays in its slot`() = runTest(UnconfinedTestDispatcher()) {
        val engine = engine()
        val losses = mutableListOf<SlotLoss>()
        engine.losses.onEach { losses += it }.launchIn(backgroundScope)
        engine.attach()
        engine.open(SlotId.A, maps, config)

        // Перезапуск adbd: первый вопрос обрывается вместе с каналом.
        shell.state.value = ShellState.Connecting
        helper.answer = { if (shell.state.value is ShellState.Ready) Status.OK else null }
        helper.disconnected.emit(Unit)
        advanceTimeBy(3_000)
        shell.state.value = ShellState.Ready(ShellBackend.LOCAL_ADB)
        advanceTimeBy(10_000)
        assertTrue(losses.isEmpty())
    }

    @Test
    fun `silent helper is not the fault of the app`() = runTest(UnconfinedTestDispatcher()) {
        val engine = engine()
        val losses = mutableListOf<SlotLoss>()
        engine.losses.onEach { losses += it }.launchIn(backgroundScope)
        engine.attach()
        engine.open(SlotId.A, maps, config)
        helper.answer = { null }
        helper.disconnected.emit(Unit)
        advanceTimeBy(1_000)
        assertEquals(listOf(SlotLoss(SlotId.A, SlotFailure.DISPLAY_FAILED)), losses)
    }

    @Test
    fun `long silence is not waited out twice`() = runTest {
        val engine = engine()
        engine.attach()
        helper.answer = { null }
        helper.answerDelayMs = 45_000
        assertEquals(OpenResult.Failed(SlotFailure.DISPLAY_FAILED), engine.open(SlotId.A, maps, config))
        assertEquals(1, helper.requests.size)

        helper.answerDelayMs = 100
        assertEquals(OpenResult.Failed(SlotFailure.DISPLAY_FAILED), engine.open(SlotId.A, maps, config))
        assertEquals(3, helper.requests.size)
    }

    @Test
    fun `vacated slot closes its app and frees the display`() = runTest {
        val engine = engine()
        engine.attach()
        engine.open(SlotId.A, maps, config)
        engine.vacate(SlotId.A, maps)
        assertEquals(Request.Close(1, 5, "com.maps"), helper.requests.last())
        assertTrue(screens.single().isReleased)

        // Возврат приложения создаёт новый дисплей.
        engine.attach()
        assertEquals(2, screens.size)
        engine.open(SlotId.A, maps, config)
        assertEquals(Request.Launch(1, 6, "com.maps", "com.maps.Main"), helper.requests.last())
    }

    @Test
    fun `player that keeps running is moved before the display is gone`() = runTest {
        keeps = true
        val engine = engine()
        engine.attach()
        engine.open(SlotId.A, maps, config)
        helper.requests.clear()
        engine.vacate(SlotId.A, maps)
        assertEquals(listOf(maps), kept)
        assertTrue(helper.requests.isEmpty())
        assertTrue(screens.single().isReleased)
    }

    @Test
    fun `empty slot can be vacated too`() = runTest {
        val engine = engine()
        engine.vacate(SlotId.A, null)
        assertTrue(helper.requests.isEmpty())
    }

    @Test
    fun `playing app does not notice that its slot is hidden`() = runTest {
        val engine = engine()
        engine.attach()
        engine.open(SlotId.A, maps, config)
        playing += "com.maps"
        engine.detachSurface(SlotId.A, surface)
        assertTrue(screens.single().isKeptOn)
        assertEquals(surface, screens.single().picture)

        engine.attach()
        playing.clear()
        engine.detachSurface(SlotId.A, surface)
        assertNull(screens.single().picture)
    }

    /** D44: слот ждёт канал 8 с. Канал, который вернулся в тот же миг, не должен пройти мимо слота. */
    @Test
    fun `slot starts whenever the channel comes back`() = runTest {
        val stuck = (7_998L..8_002L).flatMap { at ->
            listOf(true, false).mapNotNull { isFirst ->
                shell.state.value = ShellState.Connecting
                val job = Job()
                val scope = CoroutineScope(backgroundScope.coroutineContext + job)
                val channel = suspend {
                    delay(at)
                    shell.state.value = ShellState.Ready(ShellBackend.LOCAL_ADB)
                }
                if (isFirst) scope.launch { channel() }
                val saved = SlotsConfig(a = config, seeded = true)
                val store = object : SlotStore {
                    override val config = MutableStateFlow(saved)
                    override suspend fun update(transform: (SlotsConfig) -> SlotsConfig) = Unit
                }
                val controller = DefaultSlotController(scope, store, engine(scope), saved)
                controller.attachSurface(SlotId.A, surface, 1152, 936, 240)
                if (!isFirst) scope.launch { channel() }
                advanceTimeBy(60_000)
                val state = controller.states.value.getValue(SlotId.A)
                job.cancel()
                "$at $isFirst $state".takeIf { state !is SlotState.Running }
            }
        }
        assertEquals(emptyList<String>(), stuck)
    }
}
