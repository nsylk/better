package dev.better.launcher.setup

import dev.better.core.pip.SlotId
import dev.better.core.shell.ShellBackend
import dev.better.core.shell.ShellState
import dev.better.core.shell.ShellState.UnavailableReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupStateTest {

    private val ready = ShellState.Ready(ShellBackend.LOCAL_ADB)
    private val closed = ShellState.Unavailable(UnavailableReason.PORT_CLOSED)
    private val denied = ShellState.Unavailable(UnavailableReason.AUTHORIZATION_DENIED)

    @Test
    fun `clean install goes from instructions to rights without extra taps`() {
        val start = SetupState().onShell(closed)
        assertEquals(DebugAccess.CLOSED, start.access)
        assertFalse(start.asksKey)

        val waiting = start.onShell(ShellState.Connecting).onShell(ShellState.NeedsAuthorization)
        assertTrue(waiting.asksKey)
        assertEquals(DebugAccess.WAITING_KEY, waiting.access)

        assertEquals(SetupStep.RIGHTS, waiting.onShell(ready).step)
    }

    @Test
    fun `every check answers, first opening does not warn`() {
        val opened = SetupState().onShell(closed)
        assertFalse(opened.foundOff)
        val checking = opened.checking().onShell(ShellState.Connecting)
        assertTrue(checking.isChecking)
        val answered = checking.onShell(closed).checked()
        assertTrue(answered.foundOff)
        assertFalse(answered.isChecking)
        // Повторное нажатие убирает прежний ответ.
        assertFalse(answered.checking().foundOff)
        assertFalse(checking.onShell(ready).checked().foundOff)
        assertFalse(checking.onShell(denied).checked().foundOff)
    }

    @Test
    fun `asking again keeps the key screen while the port is checked`() {
        val refused = SetupState().onShell(denied)
        assertTrue(refused.asksKey)
        assertEquals(DebugAccess.DENIED, refused.access)
        val again = refused.onShell(ShellState.Connecting)
        assertTrue(again.asksKey)
        assertEquals(DebugAccess.CHECKING, again.access)
        // Отладку тем временем выключили: снова инструкция.
        assertFalse(again.onShell(closed).asksKey)
    }

    @Test
    fun `lost connection does not throw the owner back from later steps`() {
        val rights = SetupState().onShell(ready)
        assertEquals(SetupStep.RIGHTS, rights.onShell(closed).step)
        assertEquals(SetupStep.APPS, rights.next().onShell(closed).step)
    }

    @Test
    fun `later skips the rights and back returns to access`() {
        val skipped = SetupState().onShell(closed).later()
        assertEquals(SetupStep.APPS, skipped.step)
        assertEquals(SetupStep.ACCESS, skipped.back().step)
        // Канал появился, пока выбирали приложения: назад — к правам.
        assertEquals(SetupStep.RIGHTS, skipped.onShell(ready).back().step)
    }

    @Test
    fun `back closes the app picker first and never leaves the first step`() {
        val picking = SetupState().later().pick(SlotId.A)
        assertEquals(SetupStep.APPS, picking.back().step)
        assertEquals(null, picking.back().picking)
        assertEquals(SetupState(), SetupState().back())
    }

    @Test
    fun `finished setup is shown only on request`() {
        assertTrue(SetupState().isShown(setupDone = false))
        assertFalse(SetupState().isShown(setupDone = true))

        val opened = SetupState(step = SetupStep.APPS).openedFromSettings(closed)
        assertEquals(SetupStep.ACCESS, opened.step)
        assertTrue(opened.isShown(setupDone = true))
        assertFalse(opened.later().isShown(setupDone = true))
        assertFalse(opened.back().isShown(setupDone = true))
        assertFalse(opened.onShell(ready).isShown(setupDone = true))
    }

    @Test
    fun `driving puts the setup off until the next start`() {
        val driving = SetupState().later().pick(SlotId.B).postponed()
        assertFalse(driving.isShown(setupDone = false))
        assertFalse(driving.onShell(ready).isShown(setupDone = false))
        // Из настроек на стоянке мастер всё равно открывается.
        assertTrue(driving.openedFromSettings(closed).isShown(setupDone = false))
    }
}
