package dev.better.core.pip

import dev.better.core.pip.helper.DrawnWatcher
import dev.better.core.pip.helper.DumpedScreens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** D19: слот ждёт первый кадр приложения, сколько бы он ни шёл. */
class DrawnWatcherTest {

    private val time = ManualTime()
    private var answer: Boolean? = false
    private val asked = mutableListOf<Int>()
    private val told = mutableListOf<Pair<Int, Boolean>>()
    private val watcher = DrawnWatcher({ asked += it; answer }, time.executor) { display, isDrawn -> told += display to isDrawn }

    @Test
    fun `slow app is asked about ever more rarely and told once`() {
        watcher.watch(5)
        time.advance(0)
        assertEquals(listOf(5 to false), told)
        time.advance(9_999)
        assertEquals("раз в секунду", 10, asked.size)
        time.advance(50_000)
        assertTrue("реже после десяти секунд: ${asked.size}", asked.size in 29..32)
        val before = asked.size
        time.advance(600_000)
        assertEquals("совсем редко после минуты", 60, asked.size - before)
        assertEquals(listOf(5 to false), told)

        answer = true
        time.advance(10_000)
        assertEquals(listOf(5 to false, 5 to true), told)
        val done = asked.size
        time.advance(600_000)
        assertEquals("после ответа вопросов больше нет", done, asked.size)
    }

    @Test
    fun `answer about the previous size is not taken for the new one`() {
        answer = true
        watcher.watch(5)
        time.advance(2_000)
        // Система пересоздала экран приложения под новый размер.
        answer = false
        time.advance(3_000)
        answer = true
        time.advance(1_000)
        assertEquals(listOf(5 to true, 5 to false, 5 to true), told)
        val done = asked.size
        time.advance(60_000)
        assertEquals(done, asked.size)
    }

    @Test
    fun `app that is simply there stops the questions in seconds`() {
        answer = true
        watcher.watch(5)
        time.advance(60_000)
        assertEquals(listOf(5 to true), told)
        assertEquals(DrawnWatcher.SETTLE_MS / 1_000 + 1, asked.size.toLong())
    }

    @Test
    fun `silent system is left alone`() {
        answer = null
        watcher.watch(5)
        time.advance(60_000)
        assertTrue(told.isEmpty())
        assertEquals(DrawnWatcher.SILENCES, asked.size)
    }

    @Test
    fun `new watch replaces the previous one of the same display only`() {
        watcher.watch(5)
        watcher.watch(5)
        watcher.watch(6)
        time.advance(3_500)
        // Первое наблюдение за пятым дисплеем успело спросить один раз.
        assertEquals(5, asked.count { it == 5 })
        assertEquals(4, asked.count { it == 6 })
        assertEquals(listOf(5 to false, 5 to false, 6 to false), told)
    }

    // Отчёт настоящей системы, Android 12, лишние строки убраны.
    private val report = """
        ACTIVITY MANAGER ACTIVITIES (dumpsys activity activities)
        Display #0 (activities from top to bottom):
          * Task{148c312 #1 type=home ?? U=0 visible=true visibleRequested=true mode=fullscreen translucent=false sz=1}
              topResumedActivity=ActivityRecord{d81339e u0 dev.better.launcher/.MainActivity t10398}
              * Hist  #0: ActivityRecord{d81339e u0 dev.better.launcher/.MainActivity t10398}
                mVisibleRequested=true mVisible=true mClientVisible=true reportedDrawn=true reportedVisible=true
        Display #2 (activities from top to bottom):

          * Task{d31e02 #10402 type=standard A=10085:com.android.deskclock U=0 visible=true mode=fullscreen sz=1}
            topResumedActivity=ActivityRecord{bc4ef7 u0 com.android.deskclock/.DeskClock t10402}
            * Hist  #1: ActivityRecord{bc4ef7 u0 com.android.deskclock/.DeskClock t10402}
              packageName=com.android.deskclock processName=com.android.deskclock
              mVisibleRequested=true mVisible=true mClientVisible=true reportedDrawn=false reportedVisible=false
            * Hist  #0: ActivityRecord{aaaaaa u0 com.android.deskclock/.Below t10402}
              mVisibleRequested=false mVisible=false mClientVisible=false reportedDrawn=true reportedVisible=false
        Display #23 (activities from top to bottom):
            * Hist  #0: ActivityRecord{919a9bd u0 ru.yandex.music/dev.better.qa.player.MainActivity t10403}
              packageName=ru.yandex.music processName=ru.yandex.music
            * Hist  #0: ActivityRecord{919a9be u0 ru.yandex.music/dev.better.qa.player.Second t10403}
              reportedDrawn=true reportedVisible=false
        Display #24 (activities from top to bottom):

          ResumedActivity: ActivityRecord{d81339e u0 dev.better.launcher/.MainActivity t10398}
    """.trimIndent().lines()

    private fun drawn(displayId: Int) = DumpedScreens.topDrawn(report.asSequence(), displayId)

    @Test
    fun `top screen of the display is found in the report`() {
        assertEquals(true, drawn(0))
        assertEquals("верхний экран, а не тот, что под ним", false, drawn(2))
        assertNull("поля нет в прошивке", drawn(23))
        assertNull("дисплей пуст", drawn(24))
        assertNull("дисплея нет", drawn(3))
        assertNull(DumpedScreens.topDrawn(emptySequence(), 0))
    }

    @Test
    fun `report is read only as far as needed`() {
        var read = 0
        DumpedScreens.topDrawn(report.asSequence().onEach { read++ }, 2)
        assertTrue("прочитано $read", read < report.size - 8)
    }
}
