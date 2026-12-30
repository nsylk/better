package dev.better.core.pip

import dev.better.core.pip.helper.HelperWire.Status
import dev.better.core.pip.helper.RootTask
import dev.better.core.pip.helper.SystemTasks
import dev.better.core.pip.helper.TaskKeeper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.lang.reflect.Proxy
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

class TaskKeeperTest {

    /** Исполнитель с ручным временем: тесты не ждут настоящих секунд. */
    private class ManualTime {
        private class Entry(val at: Long, val order: Int, val task: Runnable)

        private val queue = mutableListOf<Entry>()
        private var now = 0L
        private var order = 0

        val executor: ScheduledExecutorService = Proxy.newProxyInstance(
            javaClass.classLoader,
            arrayOf(ScheduledExecutorService::class.java),
        ) { _, method, args ->
            when (method.name) {
                "execute" -> add(0, args[0] as Runnable)
                "schedule" -> add((args[2] as TimeUnit).toMillis(args[1] as Long), args[0] as Runnable)
                else -> error("Не ожидалось: ${method.name}")
            }
            null
        } as ScheduledExecutorService

        private fun add(delay: Long, task: Runnable) {
            queue += Entry(now + delay, order++, task)
        }

        fun advance(ms: Long) {
            val until = now + ms
            while (true) {
                val next = queue.filter { it.at <= until }.minWithOrNull(compareBy({ it.at }, { it.order })) ?: break
                queue -= next
                now = next.at
                next.task.run()
            }
            now = until
        }
    }

    private class FakeTasks : SystemTasks {
        val tasks = mutableListOf<RootTask>()
        var moveFails = false
        private var listener: () -> Unit = {}

        fun put(id: Int, displayId: Int, vararg packages: String, isVisible: Boolean = true) {
            tasks.removeAll { it.id == id }
            tasks += RootTask(id, displayId, packages.toSet(), listOf(id), isVisible = isVisible)
            listener()
        }

        fun drop(id: Int) {
            tasks.removeAll { it.id == id }
            listener()
        }

        override fun list(): List<RootTask> = tasks.toList()

        override fun moveToDisplay(task: RootTask, displayId: Int) {
            if (moveFails) throw IllegalStateException("перенос запрещён")
            tasks.removeAll { it.id == task.id }
            tasks += task.copy(displayId = displayId)
            listener()
        }

        override fun remove(task: RootTask) = drop(task.id)

        override fun observe(onChange: () -> Unit) {
            listener = onChange
        }
    }

    private val time = ManualTime()
    private val tasks = FakeTasks()
    private val started = mutableListOf<String>()
    private val gone = mutableListOf<Pair<Int, String>>()
    private val events = mutableListOf<String>()
    private var onStart: (Int) -> String? = { displayId ->
        tasks.put(10, displayId, "com.maps")
        null
    }
    private val keeper = TaskKeeper(
        tasks = tasks,
        starter = { displayId, component ->
            started += "$displayId $component"
            onStart(displayId)
        },
        executor = time.executor,
        onTaskGone = { displayId, packageName ->
            gone += displayId to packageName
            events += "gone $packageName"
        },
        onHostCovered = { events += if (it) "covered" else "visible" },
    ).also { it.start() }

    private var status: Status? = null

    private fun launch(displayId: Int = 5) = keeper.launch(displayId, "com.maps", "com.maps.Main") { status = it }

    @Test
    fun `new app is started on the slot display`() {
        launch()
        time.advance(300)
        assertNull(status)
        time.advance(700)
        assertEquals(Status.OK, status)
        assertEquals(listOf("5 com.maps/com.maps.Main"), started)
    }

    @Test
    fun `running app is moved instead of started again`() {
        tasks.put(10, 0, "com.maps")
        launch()
        time.advance(1_000)
        assertEquals(Status.OK, status)
        assertEquals(emptyList<String>(), started)
        assertEquals(5, tasks.tasks.single().displayId)
    }

    @Test
    fun `app that opens on the main display is brought back`() {
        onStart = { tasks.put(10, 0, "com.maps"); null }
        launch()
        time.advance(1_500)
        assertEquals(Status.OK, status)
        assertEquals(5, tasks.tasks.single().displayId)
    }

    @Test
    fun `second screen opened later on the main display is brought back too`() {
        launch()
        time.advance(300)
        tasks.drop(10)
        tasks.put(11, 0, "com.maps")
        time.advance(1_500)
        assertEquals(Status.OK, status)
        assertEquals(listOf(5), tasks.tasks.map { it.displayId })
    }

    @Test
    fun `app that refuses to move is reported`() {
        onStart = { tasks.put(10, 0, "com.maps"); null }
        tasks.moveFails = true
        launch()
        time.advance(TaskKeeper.LAUNCH_LIMIT_MS + 500)
        assertEquals(Status.STAYED_ON_MAIN, status)
    }

    @Test
    fun `app that never appears and rejected start differ`() {
        onStart = { null }
        launch()
        time.advance(TaskKeeper.LAUNCH_LIMIT_MS + 500)
        assertEquals(Status.NOT_FOUND, status)

        onStart = { "Error type 3" }
        launch()
        time.advance(100)
        assertEquals(Status.REJECTED, status)
    }

    @Test
    fun `disappeared task is reported once`() {
        launch()
        time.advance(1_000)
        tasks.drop(10)
        time.advance(2_000)
        tasks.put(99, 0, "com.other")
        time.advance(2_000)
        assertEquals(listOf(5 to "com.maps"), gone)
    }

    @Test
    fun `short gap and system dialog are not a loss`() {
        launch()
        time.advance(1_000)
        tasks.drop(10)
        time.advance(200)
        tasks.put(12, 5, "com.maps", "com.android.permissioncontroller")
        time.advance(2_000)
        assertEquals(emptyList<Pair<Int, String>>(), gone)
    }

    @Test
    fun `closing and moving out are not a loss`() {
        launch()
        time.advance(1_000)
        keeper.moveToMain(5, "com.maps") { status = it }
        time.advance(2_000)
        assertEquals(Status.OK, status)
        assertEquals(0, tasks.tasks.single().displayId)

        launch()
        time.advance(1_000)
        keeper.close(5, "com.maps") { status = it }
        time.advance(2_000)
        assertEquals(Status.OK, status)
        assertEquals(emptyList<RootTask>(), tasks.tasks)
        assertEquals(emptyList<Pair<Int, String>>(), gone)
    }

    @Test
    fun `check resumes watching after a helper restart`() {
        tasks.put(10, 5, "com.maps")
        keeper.hasTask(5, "com.maps") { status = it }
        time.advance(100)
        assertEquals(Status.OK, status)
        tasks.drop(10)
        time.advance(1_000)
        assertEquals(listOf(5 to "com.maps"), gone)

        keeper.hasTask(5, "com.maps") { status = it }
        time.advance(100)
        assertEquals(Status.NOT_FOUND, status)
    }

    /** Найдено на эмуляторе Android 12: после `am force-stop` лаунчера слот оставался чёрным. */
    @Test
    fun `empty leftover task is not mistaken for the app`() {
        tasks.tasks += RootTask(15, 4, setOf("com.maps"), listOf(15), hasScreens = false)
        launch()
        time.advance(1_000)
        assertEquals(Status.OK, status)
        assertEquals(listOf("5 com.maps/com.maps.Main"), started)

        tasks.drop(10)
        tasks.tasks += RootTask(16, 5, setOf("com.maps"), listOf(16), hasScreens = false)
        time.advance(1_000)
        assertEquals(listOf(5 to "com.maps"), gone)
    }

    @Test
    fun `launcher hidden behind another app is reported on change only`() {
        tasks.put(1, 0, "dev.better.launcher")
        keeper.watchHost("dev.better.launcher")
        time.advance(0)
        assertEquals(listOf("visible"), events)

        tasks.put(1, 0, "dev.better.launcher", isVisible = false)
        tasks.put(2, 0, "com.maps")
        time.advance(1_000)
        tasks.put(3, 7, "com.music")
        time.advance(1_000)
        assertEquals(listOf("visible", "covered"), events)

        tasks.put(1, 0, "dev.better.launcher")
        time.advance(1_000)
        assertEquals(listOf("visible", "covered", "visible"), events)
    }

    @Test
    fun `app taken over the launcher is lost after the launcher is known to be hidden`() {
        tasks.put(1, 0, "dev.better.launcher")
        keeper.watchHost("dev.better.launcher")
        tasks.put(2, 5, "com.maps")
        keeper.hasTask(5, "com.maps") {}
        time.advance(1_000)
        events.clear()

        tasks.put(1, 0, "dev.better.launcher", isVisible = false)
        tasks.put(2, 0, "com.maps")
        time.advance(1_000)
        assertEquals(listOf("covered", "gone com.maps"), events)
    }
}
