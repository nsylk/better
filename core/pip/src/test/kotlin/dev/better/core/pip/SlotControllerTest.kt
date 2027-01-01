package dev.better.core.pip

import android.view.MotionEvent
import android.view.Surface
import dev.better.core.pip.engine.DefaultSlotController
import dev.better.core.pip.engine.OpenResult
import dev.better.core.pip.engine.SlotDrawn
import dev.better.core.pip.engine.SlotEngine
import dev.better.core.pip.engine.SlotLoss
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SlotControllerTest {

    private val maps = ComponentRef("com.maps", "com.maps.Main")
    private val music = ComponentRef("com.music", "com.music.Main")
    private val video = ComponentRef("com.video", "com.video.Main")
    private val display = SlotDisplay(3, 1152, 936, 240)

    private class FakeStore(initial: SlotsConfig) : SlotStore {
        override val config = MutableStateFlow(initial)
        override suspend fun update(transform: (SlotsConfig) -> SlotsConfig) = config.update(transform)
    }

    private inner class FakeEngine : SlotEngine {
        val log = mutableListOf<String>()
        val answers = ArrayDeque<suspend () -> OpenResult>()
        var failureOnCheck: SlotFailure? = null
        override val losses = MutableSharedFlow<SlotLoss>(extraBufferCapacity = 4)
        override val drawn = MutableSharedFlow<SlotDrawn>()
        override val channelReady = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
        override var isChannelReady = false
        override val hostCovered = MutableSharedFlow<Boolean>(extraBufferCapacity = 4)

        override suspend fun open(slot: SlotId, app: ComponentRef, config: SlotConfig): OpenResult {
            log += "open $slot ${app.packageName}"
            delay(100)
            return answers.removeFirstOrNull()?.invoke() ?: OpenResult.InSlot(display)
        }

        override suspend fun check(slot: SlotId, app: ComponentRef) = failureOnCheck
        override suspend fun close(slot: SlotId, app: ComponentRef, force: Boolean) {
            log += (if (force) "stop" else "close") + " $slot ${app.packageName}"
        }

        override suspend fun vacate(slot: SlotId, app: ComponentRef?) {
            log += "vacate $slot ${app?.packageName}"
        }

        override suspend fun back(slot: SlotId) {
            log += "back $slot"
        }

        override suspend fun openInSystem(slot: SlotId, app: ComponentRef) =
            OpenResult.Elsewhere(OpenMode.FULLSCREEN)

        override fun applyScale(slot: SlotId, scale: Float): SlotDisplay? = display.copy(widthPx = (1152 / scale).toInt())
        override fun attachSurface(
            slot: SlotId,
            surface: Surface,
            widthPx: Int,
            heightPx: Int,
            densityDpi: Int,
            scale: Float,
        ) = display

        override fun detachSurface(slot: SlotId, surface: Surface) = Unit
        override fun dispatchTouch(slot: SlotId, event: MotionEvent) = true
    }

    private val engine = FakeEngine()
    private val store = FakeStore(
        SlotsConfig(a = SlotConfig(maps), b = SlotConfig(music), seeded = true),
    )

    private fun TestScope.controller() =
        DefaultSlotController(backgroundScope, store, engine, elapsedMs = { testScheduler.currentTime })

    private fun SlotController.state(slot: SlotId) = states.value.getValue(slot)

    @Test
    fun `slots start in order after launch`() = runTest {
        val controller = controller()
        runCurrent()
        assertEquals(SlotState.Starting(maps), controller.state(SlotId.A))
        assertEquals(SlotState.Starting(music), controller.state(SlotId.B))
        assertEquals(listOf("open A com.maps"), engine.log)

        advanceTimeBy(250)
        assertEquals(listOf("open A com.maps", "open B com.music"), engine.log)
        assertEquals(SlotState.Running(maps, display), controller.state(SlotId.A))
        assertEquals(SlotState.Running(music, display), controller.state(SlotId.B))
    }

    @Test
    fun `slots read beforehand are never seen empty`() = runTest {
        val saved = store.config.value.copy(widgetSlot = SlotId.B)
        val controller = DefaultSlotController(backgroundScope, store, engine, saved)
        // Ещё до первого шага корутин: экран читает состояние сразу.
        assertEquals(saved, controller.config.value)
        assertEquals(SlotState.Starting(maps), controller.state(SlotId.A))
        assertEquals(SlotState.Widgets, controller.state(SlotId.B))
        assertEquals(saved.statesBeforeStart(), controller.states.value)

        val seen = mutableListOf<Map<SlotId, SlotState>>()
        controller.states.onEach { seen += it }.launchIn(backgroundScope)
        advanceTimeBy(500)
        assertEquals(SlotState.Running(maps, display), controller.state(SlotId.A))
        assertTrue("$seen", seen.all { it[SlotId.B] == SlotState.Widgets && it[SlotId.A] != SlotState.Empty })
        assertEquals(listOf("open A com.maps"), engine.log)
    }

    @Test
    fun `app that does not live in a slot is not promised to start`() {
        val saved = SlotsConfig(
            a = SlotConfig(maps, openMode = OpenMode.IN_SLOT),
            b = SlotConfig(music),
            lastOpenModes = mapOf(maps.packageName to OpenMode.FULLSCREEN),
            seeded = true,
        )
        assertEquals(
            mapOf(SlotId.A to SlotState.Lost(maps, SlotFailure.NOT_STARTED), SlotId.B to SlotState.Starting(music)),
            saved.statesBeforeStart(),
        )
        assertEquals(setOf<SlotState>(SlotState.Empty), saved.copy(seeded = false).statesBeforeStart().values.toSet())
    }

    @Test
    fun `autostart off leaves the slot waiting`() = runTest {
        store.config.update { it.copy(b = it.b.copy(autostart = false)) }
        val controller = controller()
        advanceTimeBy(500)
        assertEquals(SlotState.Lost(music, SlotFailure.NOT_STARTED), controller.state(SlotId.B))

        controller.retry(SlotId.B)
        advanceTimeBy(150)
        assertEquals(SlotState.Running(music, display), controller.state(SlotId.B))
    }

    /** Закрыть приложение слота и дать контроллеру время на возврат. */
    private suspend fun TestScope.crash(slot: SlotId = SlotId.A) {
        engine.losses.emit(SlotLoss(slot, SlotFailure.TASK_GONE))
        advanceTimeBy(1_000)
    }

    @Test
    fun `app that keeps falling is not started over and over`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        engine.log.clear()
        crash()
        assertEquals(SlotState.Running(maps, display), controller.state(SlotId.A))
        assertEquals(1, engine.log.size)

        advanceTimeBy(20_000)
        crash()
        assertEquals(SlotState.Lost(maps, SlotFailure.TASK_GONE), controller.state(SlotId.A))
        advanceTimeBy(600_000)
        assertEquals("само больше не запускается", 1, engine.log.size)

        // «Повторить» начинает счёт заново.
        controller.retry(SlotId.A)
        advanceTimeBy(500)
        crash()
        assertEquals(SlotState.Running(maps, display), controller.state(SlotId.A))
        assertEquals(3, engine.log.size)
    }

    @Test
    fun `app that lived after the return is returned again`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        engine.log.clear()
        repeat(3) {
            crash()
            assertEquals(SlotState.Running(maps, display), controller.state(SlotId.A))
            advanceTimeBy(DefaultSlotController.STEADY_AFTER_MS)
        }
        assertEquals(3, engine.log.size)
    }

    @Test
    fun `app that never drew is not waited for twice however long it took`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        crash()
        engine.drawn.emit(SlotDrawn(SlotId.A, false))
        advanceTimeBy(10 * DefaultSlotController.STEADY_AFTER_MS)
        crash()
        assertEquals(SlotState.Lost(maps, SlotFailure.TASK_GONE), controller.state(SlotId.A))
    }

    @Test
    fun `slots are counted apart`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        crash(SlotId.A)
        crash(SlotId.B)
        assertEquals(SlotState.Running(maps, display), controller.state(SlotId.A))
        assertEquals(SlotState.Running(music, display), controller.state(SlotId.B))
    }

    @Test
    fun `lost app is restored with one delayed retry and no more`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        engine.log.clear()
        repeat(2) { engine.answers += { OpenResult.Failed(SlotFailure.LAUNCH_FAILED) } }

        engine.losses.emit(SlotLoss(SlotId.A, SlotFailure.TASK_GONE))
        runCurrent()
        assertEquals(SlotState.Restoring(maps), controller.state(SlotId.A))

        advanceTimeBy(60_000)
        assertEquals(listOf("open A com.maps", "open A com.maps"), engine.log)
        assertEquals(SlotState.Lost(maps, SlotFailure.LAUNCH_FAILED), controller.state(SlotId.A))
    }

    @Test
    fun `restore can be switched off`() = runTest {
        store.config.update { it.copy(a = it.a.copy(restoreAfterSleep = false)) }
        val controller = controller()
        advanceTimeBy(500)

        engine.losses.emit(SlotLoss(SlotId.A, SlotFailure.TASK_GONE))
        advanceTimeBy(1_000)
        assertEquals(SlotState.Lost(maps, SlotFailure.TASK_GONE), controller.state(SlotId.A))
    }

    @Test
    fun `task is checked when the launcher becomes visible`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        engine.failureOnCheck = SlotFailure.TASK_GONE
        controller.onHostVisibilityChanged(false)
        controller.onHostVisibilityChanged(true)
        runCurrent()
        assertEquals(SlotState.Restoring(maps), controller.state(SlotId.A))
        assertEquals(SlotState.Restoring(music), controller.state(SlotId.B))
    }

    @Test
    fun `stale launch cannot overwrite a newer choice`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        val slow = CompletableDeferred<OpenResult>()
        engine.answers += { slow.await() }
        controller.restart(SlotId.A)
        advanceTimeBy(150)

        controller.assign(SlotId.A, video)
        advanceTimeBy(150)
        slow.complete(OpenResult.Failed(SlotFailure.LAUNCH_FAILED))
        runCurrent()
        assertEquals(SlotState.Running(video, display), controller.state(SlotId.A))
    }

    @Test
    fun `hung launch ends with a failure`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        engine.answers += { awaitCancellation() }
        controller.restart(SlotId.A)
        advanceTimeBy(DefaultSlotController.OPERATION_TIMEOUT_MS + 100)
        assertEquals(SlotState.Lost(maps, SlotFailure.DISPLAY_FAILED), controller.state(SlotId.A))
    }

    @Test
    fun `picking an app from the other slot exchanges them`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        engine.log.clear()

        controller.assign(SlotId.A, music)
        advanceTimeBy(150)

        assertEquals(SlotState.Running(music, display), controller.state(SlotId.A))
        assertEquals(SlotState.Running(maps, display), controller.state(SlotId.B))
        // Приложения переезжают, а не закрываются.
        assertEquals(setOf("open A com.music", "open B com.maps"), engine.log.toSet())
        assertEquals(music, store.config.value.a.app)
        assertEquals(maps, store.config.value.b.app)
    }

    @Test
    fun `clearing a slot closes the app`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        controller.assign(SlotId.B, null)
        advanceTimeBy(50)
        assertEquals(SlotState.Empty, controller.state(SlotId.B))
        assertEquals("close B com.music", engine.log.last())
        assertNull(store.config.value.b.app)
    }

    @Test
    fun `app that cannot live in a slot is remembered`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        engine.answers += { OpenResult.Elsewhere(OpenMode.DILINK_SPLIT) }
        controller.assign(SlotId.A, video)
        advanceTimeBy(150)
        assertEquals(SlotState.Fallback(video, OpenMode.DILINK_SPLIT), controller.state(SlotId.A))
        assertEquals(OpenMode.DILINK_SPLIT, store.config.value.lastOpenModes["com.video"])

        controller.assign(SlotId.A, maps)
        advanceTimeBy(150)
        assertEquals(OpenMode.IN_SLOT, store.config.value.a.openMode)
        controller.assign(SlotId.A, video)
        advanceTimeBy(150)
        assertEquals(OpenMode.DILINK_SPLIT, store.config.value.a.openMode)
    }

    @Test
    fun `opening in system does not change the remembered mode`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        controller.openInSystem(SlotId.A)
        runCurrent()
        assertEquals(SlotState.Fallback(maps, OpenMode.FULLSCREEN), controller.state(SlotId.A))
        assertEquals(OpenMode.IN_SLOT, store.config.value.lastOpenModes["com.maps"])

        controller.retry(SlotId.A)
        advanceTimeBy(150)
        assertEquals(SlotState.Running(maps, display), controller.state(SlotId.A))
    }

    @Test
    fun `scale is clamped and resizes the display`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        controller.configure(SlotId.A) { it.copy(scale = 9f, app = video) }
        runCurrent()
        assertEquals(SlotConfig.MAX_SCALE, controller.config.value.a.scale)
        assertEquals(maps, controller.config.value.a.app)
        assertEquals(921, (controller.state(SlotId.A) as SlotState.Running).display?.widthPx)
    }

    @Test
    fun `layout changes are saved without touching apps`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        engine.log.clear()
        controller.setRatio(SlotRatio.ONE_ONE)
        controller.swapSides()
        controller.expand(SlotId.B)
        runCurrent()
        assertEquals(SlotLayout(SlotRatio.ONE_ONE, SlotId.A), store.config.value.layout)
        assertEquals(SlotId.B, controller.expanded.value)
        controller.collapse()
        assertNull(controller.expanded.value)
        assertEquals(emptyList<String>(), engine.log)
    }

    @Test
    fun `slots wait for the shell channel and start when it appears`() = runTest {
        repeat(2) { engine.answers += { OpenResult.Failed(SlotFailure.SHELL_NEEDS_AUTHORIZATION) } }
        val controller = controller()
        advanceTimeBy(500)
        assertEquals(SlotState.Lost(maps, SlotFailure.SHELL_NEEDS_AUTHORIZATION), controller.state(SlotId.A))
        engine.log.clear()

        engine.channelReady.emit(Unit)
        advanceTimeBy(500)
        assertEquals(listOf("open A com.maps", "open B com.music"), engine.log)
        assertEquals(SlotState.Running(maps, display), controller.state(SlotId.A))
        assertEquals(SlotState.Running(music, display), controller.state(SlotId.B))
    }

    @Test
    fun `lost channel is not hammered with launches`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        engine.log.clear()
        engine.losses.emit(SlotLoss(SlotId.B, SlotFailure.SHELL_UNAVAILABLE))
        advanceTimeBy(5_000)
        assertEquals(SlotState.Lost(music, SlotFailure.SHELL_UNAVAILABLE), controller.state(SlotId.B))
        assertEquals(emptyList<String>(), engine.log)
    }

    @Test
    fun `restart stops the app completely`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        engine.log.clear()
        controller.restart(SlotId.B)
        advanceTimeBy(500)
        assertEquals(listOf("stop B com.music", "open B com.music"), engine.log)
    }

    @Test
    fun `system back goes to the slot touched last`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        engine.log.clear()
        assertEquals(false, controller.backInLastTouched())

        // Заглушка MotionEvent возвращает действие 0, то есть ACTION_DOWN.
        val touch = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 1f, 1f, 0) ?: return@runTest
        controller.dispatchTouch(SlotId.B, touch)
        assertEquals(SlotId.B, controller.lastTouched.value)
        assertEquals(true, controller.backInLastTouched())
        runCurrent()
        assertEquals(listOf("back B"), engine.log)
    }

    @Test
    fun `app taken full screen is not pulled back until the launcher returns`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        engine.log.clear()
        controller.onHostVisibilityChanged(false)
        engine.losses.emit(SlotLoss(SlotId.A, SlotFailure.TASK_GONE))
        advanceTimeBy(60_000)
        assertEquals(emptyList<String>(), engine.log)
        assertEquals(SlotState.Lost(maps, SlotFailure.TASK_GONE), controller.state(SlotId.A))

        controller.onHostVisibilityChanged(true)
        advanceTimeBy(500)
        assertEquals(listOf("open A com.maps"), engine.log)
        assertEquals(SlotState.Running(maps, display), controller.state(SlotId.A))
    }

    @Test
    fun `app opened in system comes back with the launcher`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        controller.openInSystem(SlotId.B)
        runCurrent()
        controller.onHostVisibilityChanged(false)
        controller.onHostVisibilityChanged(true)
        advanceTimeBy(500)
        assertEquals(SlotState.Running(music, display), controller.state(SlotId.B))
    }

    @Test
    fun `app that escapes the slot does not cover the launcher again`() = runTest {
        engine.answers += { OpenResult.Elsewhere(OpenMode.FULLSCREEN) }
        val first = controller()
        advanceTimeBy(500)
        assertEquals(SlotState.Fallback(maps, OpenMode.FULLSCREEN), first.state(SlotId.A))
        engine.log.clear()
        first.onHostVisibilityChanged(false)
        first.onHostVisibilityChanged(true)
        advanceTimeBy(500)
        assertEquals(emptyList<String>(), engine.log)

        // Следующее включение машины.
        val second = controller()
        advanceTimeBy(500)
        assertEquals(SlotState.Lost(maps, SlotFailure.NOT_STARTED), second.state(SlotId.A))
        assertEquals(listOf("open B com.music"), engine.log)
    }

    @Test
    fun `app comes back when the system never stopped the launcher`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        controller.openInSystem(SlotId.B)
        runCurrent()
        engine.hostCovered.emit(true)
        advanceTimeBy(60_000)
        assertEquals(SlotState.Fallback(music, OpenMode.FULLSCREEN), controller.state(SlotId.B))

        engine.hostCovered.emit(false)
        advanceTimeBy(500)
        assertEquals(SlotState.Running(music, display), controller.state(SlotId.B))
    }

    @Test
    fun `covered launcher does not pull the app back`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        engine.log.clear()
        engine.hostCovered.emit(true)
        engine.losses.emit(SlotLoss(SlotId.A, SlotFailure.TASK_GONE))
        advanceTimeBy(60_000)
        assertEquals(emptyList<String>(), engine.log)

        engine.hostCovered.emit(false)
        advanceTimeBy(500)
        assertEquals(listOf("open A com.maps"), engine.log)
    }

    @Test
    fun `launcher that has started does not wait for the helper`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        controller.openInSystem(SlotId.B)
        runCurrent()
        engine.hostCovered.emit(true)
        runCurrent()
        controller.onHostVisibilityChanged(false)
        controller.onHostVisibilityChanged(true)
        advanceTimeBy(500)
        assertEquals(SlotState.Running(music, display), controller.state(SlotId.B))
    }

    @Test
    fun `slot whose window did not open starts when the channel returns`() = runTest {
        engine.answers += { OpenResult.Failed(SlotFailure.DISPLAY_FAILED) }
        val controller = controller()
        advanceTimeBy(500)
        assertEquals(SlotState.Lost(maps, SlotFailure.DISPLAY_FAILED), controller.state(SlotId.A))
        engine.channelReady.emit(Unit)
        advanceTimeBy(500)
        assertEquals(SlotState.Running(maps, display), controller.state(SlotId.A))
    }

    @Test
    fun `slot goes to widgets and back`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        engine.log.clear()
        controller.showWidgets(SlotId.B)
        runCurrent()
        assertEquals(SlotState.Widgets, controller.state(SlotId.B))
        assertEquals(listOf("vacate B com.music"), engine.log)
        assertEquals(SlotId.B, store.config.value.widgetSlot)
        // Приложение не забыто и не трогает соседний слот.
        assertEquals(music, controller.config.value.b.app)
        assertEquals(SlotState.Running(maps, display), controller.state(SlotId.A))

        controller.showApp(SlotId.B)
        advanceTimeBy(500)
        assertEquals(SlotState.Running(music, display), controller.state(SlotId.B))
        assertNull(store.config.value.widgetSlot)
    }

    @Test
    fun `only one slot shows widgets`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        controller.showWidgets(SlotId.B)
        controller.showWidgets(SlotId.A)
        advanceTimeBy(500)
        assertEquals(SlotState.Widgets, controller.state(SlotId.A))
        assertEquals(SlotState.Running(music, display), controller.state(SlotId.B))
    }

    @Test
    fun `slot with widgets starts as widgets and never launches its app`() = runTest {
        store.config.update { it.copy(widgetSlot = SlotId.B) }
        val controller = controller()
        advanceTimeBy(500)
        assertEquals(SlotState.Widgets, controller.state(SlotId.B))
        controller.retry(SlotId.B)
        controller.restart(SlotId.B)
        controller.openInSystem(SlotId.B)
        controller.configure(SlotId.B) { it.copy(openMode = OpenMode.FULLSCREEN) }
        controller.onHostVisibilityChanged(false)
        controller.onHostVisibilityChanged(true)
        engine.channelReady.emit(Unit)
        advanceTimeBy(60_000)
        assertEquals(SlotState.Widgets, controller.state(SlotId.B))
        assertEquals(listOf("open A com.maps"), engine.log)
    }

    @Test
    fun `assigning an app takes the slot out of widgets`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        controller.showWidgets(SlotId.B)
        controller.assign(SlotId.B, video)
        advanceTimeBy(500)
        assertEquals(SlotState.Running(video, display), controller.state(SlotId.B))
        assertNull(controller.config.value.widgetSlot)

        controller.showWidgets(SlotId.B)
        controller.assign(SlotId.B, video)
        advanceTimeBy(500)
        assertEquals(SlotState.Running(video, display), controller.state(SlotId.B))

        controller.showWidgets(SlotId.B)
        controller.assign(SlotId.B, null)
        advanceTimeBy(500)
        assertEquals(SlotState.Empty, controller.state(SlotId.B))
        assertNull(controller.config.value.widgetSlot)
    }

    @Test
    fun `app remembered by the widget slot can be opened in the other one`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        controller.showWidgets(SlotId.B)
        runCurrent()
        engine.log.clear()
        controller.assign(SlotId.A, music)
        advanceTimeBy(500)
        assertEquals(SlotState.Running(music, display), controller.state(SlotId.A))
        assertEquals(SlotState.Widgets, controller.state(SlotId.B))
        // Карты закрыты, но слот с виджетами их запомнил.
        assertEquals(listOf("close A com.maps", "open A com.music"), engine.log)
        assertEquals(maps, controller.config.value.b.app)
    }

    @Test
    fun `quick change of mind leaves the app running`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        controller.showWidgets(SlotId.B)
        controller.showApp(SlotId.B)
        advanceTimeBy(500)
        assertEquals(SlotState.Running(music, display), controller.state(SlotId.B))
    }

    @Test
    fun `back does nothing after a touch on widgets`() = runTest {
        val controller = controller()
        advanceTimeBy(500)
        val touch = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 1f, 1f, 0) ?: return@runTest
        controller.showWidgets(SlotId.B)
        runCurrent()
        controller.dispatchTouch(SlotId.A, touch)
        assertEquals(true, controller.backInLastTouched())
        controller.onWidgetsTouched()
        assertEquals(false, controller.backInLastTouched())
        controller.dispatchTouch(SlotId.A, touch)
        assertEquals(true, controller.backInLastTouched())
    }

    @Test
    fun `slot with widgets never covers the whole screen`() = runTest {
        val controller = controller()
        controller.expand(SlotId.B)
        controller.showWidgets(SlotId.B)
        assertNull(controller.expanded.value)
        controller.expand(SlotId.B)
        assertNull(controller.expanded.value)
        // Соседний раскрывается и остаётся раскрытым.
        controller.expand(SlotId.A)
        assertEquals(SlotId.A, controller.expanded.value)
    }

    /** D44: канал вернулся, пока слот дожидался отказа, решённого до этого. Второго события о канале не будет. */
    @Test
    fun `channel that came back during a failing launch is not missed`() = runTest {
        repeat(2) {
            engine.answers += {
                // Отказ уже решён, но слот о нём ещё не знает: канал успевает вернуться раньше.
                engine.isChannelReady = true
                engine.channelReady.emit(Unit)
                delay(10)
                OpenResult.Failed(SlotFailure.SHELL_UNAVAILABLE)
            }
        }
        val controller = controller()
        advanceTimeBy(5_000)
        assertEquals(SlotState.Running(maps, display), controller.state(SlotId.A))
        assertEquals(SlotState.Running(music, display), controller.state(SlotId.B))
    }
}
