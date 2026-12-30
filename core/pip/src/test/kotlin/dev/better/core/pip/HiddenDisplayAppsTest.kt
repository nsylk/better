package dev.better.core.pip

import dev.better.core.pip.display.HiddenDisplay
import dev.better.core.pip.engine.HiddenDisplayApps
import dev.better.core.pip.fallback.AppOpener
import dev.better.core.pip.helper.HelperWire.Message
import dev.better.core.pip.helper.HelperWire.Request
import dev.better.core.pip.helper.HelperWire.Status
import dev.better.core.pip.helper.SlotHelperClient
import dev.better.core.pip.input.TouchFrame
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HiddenDisplayAppsTest {

    private val music = ComponentRef("com.music", "com.music.Main")
    private val log = mutableListOf<String>()
    private var answer: Status? = Status.OK
    private var created = 0

    private val helper = object : SlotHelperClient {
        override val taskGone: Flow<Message.TaskGone> = emptyFlow()
        override val hostCovered: Flow<Boolean> = emptyFlow()
        override val disconnected: Flow<Unit> = emptyFlow()
        override suspend fun request(build: (id: Int) -> Request): Status? {
            log += when (val request = build(1)) {
                is Request.Launch -> "launch ${request.packageName} on ${request.displayId}"
                is Request.MoveToMain -> "main ${request.packageName} from ${request.displayId}"
                else -> error("Не ожидалось: $request")
            }
            return answer
        }

        override fun key(displayId: Int, keyCode: Int) = Unit
        override fun touch(frame: TouchFrame) = Unit
    }

    private val opener = object : AppOpener {
        override fun resolve(app: ComponentRef) = app.takeIf { it.packageName != "com.removed" }
        override suspend fun open(app: ComponentRef, mode: OpenMode) = mode
    }

    private val apps = HiddenDisplayApps(helper, opener) {
        created++
        object : HiddenDisplay {
            override val displayId = 40 + created
            override fun setOn(isOn: Boolean) {
                log += if (isOn) "on" else "off"
            }

            override fun release() {
                log += "release"
            }
        }
    }

    @Test
    fun `display is on before the app starts`() = runTest {
        assertTrue(apps.open(music))
        assertEquals(listOf("on", "launch com.music on 41"), log)
        apps.setVisible(false)
        assertTrue(apps.open(music))
        assertEquals(1, created)
    }

    @Test
    fun `failures are told to the caller`() = runTest {
        assertFalse(apps.open(ComponentRef("com.removed", "Main")))
        assertEquals(0, created)
        answer = null
        assertFalse(apps.open(music))
    }

    @Test
    fun `released display is created again`() = runTest {
        assertFalse(apps.moveToMain("com.music"))
        apps.open(music)
        assertTrue(apps.moveToMain("com.music"))
        assertEquals("main com.music from 41", log.last())
        apps.release()
        apps.open(music)
        assertEquals("launch com.music on 42", log.last())
    }
}
