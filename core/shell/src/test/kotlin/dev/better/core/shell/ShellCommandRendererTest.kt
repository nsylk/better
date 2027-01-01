package dev.better.core.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ShellCommandRendererTest {

    private val renderer = ShellCommandRenderer(
        ownPackage = "dev.better.launcher",
        apkPath = "/data/app/~~aB3_-x==/dev.better.launcher-Zk1==/base.apk",
    )

    private val music = ComponentRef("com.google.android.youtube", "com.google.android.youtube.HomeActivity")

    @Test
    fun `wifi and bluetooth have a fallback command`() {
        assertEquals(
            listOf("svc wifi enable", "cmd wifi set-wifi-enabled enabled"),
            renderer.render(ShellCommand.SetWifi(true)),
        )
        assertEquals(
            listOf("svc bluetooth disable", "cmd bluetooth_manager disable"),
            renderer.render(ShellCommand.SetBluetooth(false)),
        )
    }

    @Test
    fun `app starts on the slot display with launcher flags`() {
        assertEquals(
            listOf(
                "am start --display 7 -f 0x10210000 -n " +
                    "'com.google.android.youtube/com.google.android.youtube.HomeActivity'",
            ),
            renderer.render(ShellCommand.StartOnDisplay(music, displayId = 7)),
        )
    }

    @Test
    fun `nested class names stay inside quotes`() {
        val nested = ComponentRef("com.example.app", "com.example.app.Main\$Alias")
        val line = renderer.render(ShellCommand.StartOnDisplay(nested, 2)).single()
        assertEquals("am start --display 2 -f 0x10210000 -n 'com.example.app/com.example.app.Main\$Alias'", line)
    }

    @Test
    fun `helper runs from the launcher apk`() {
        assertEquals(
            listOf(
                "CLASSPATH='/data/app/~~aB3_-x==/dev.better.launcher-Zk1==/base.apk' " +
                    "app_process /system/bin 'dev.better.core.pip.helper.InputDaemon' 41001 abc",
            ),
            renderer.render(
                ShellCommand.StartHelper("dev.better.core.pip.helper.InputDaemon", listOf("41001", "abc")),
            ),
        )
    }

    @Test
    fun `background service is allowed for a minute only`() {
        assertEquals(
            listOf("cmd deviceidle tempwhitelist -d 60000 com.google.android.apps.youtube.music"),
            renderer.render(ShellCommand.AllowBackgroundService("com.google.android.apps.youtube.music")),
        )
    }

    @Test
    fun `injection attempts are rejected before rendering`() {
        assertThrows(IllegalArgumentException::class.java) { ComponentRef("com.a;reboot", "com.a.Main") }
        assertThrows(IllegalArgumentException::class.java) { ComponentRef("com.example", "a.B' && reboot '") }
        assertThrows(IllegalArgumentException::class.java) { ShellCommand.GrantPermission("a.b c.d") }
        assertThrows(IllegalArgumentException::class.java) { ShellCommand.ForceStop("com.example | sh") }
        assertThrows(IllegalArgumentException::class.java) { ShellCommand.AllowBackgroundService("com.example; sh") }
        assertThrows(IllegalArgumentException::class.java) { ShellCommand.StartHelper("com.evil.Main") }
        assertThrows(IllegalArgumentException::class.java) {
            ShellCommand.StartHelper("dev.better.Helper", listOf("\$(reboot)"))
        }
    }

    @Test
    fun `main display is not a slot`() {
        assertThrows(IllegalArgumentException::class.java) { ShellCommand.StartOnDisplay(music, displayId = 0) }
        assertThrows(IllegalArgumentException::class.java) { ShellCommand.SendKey(displayId = 0, keyCode = 4) }
    }

    @Test
    fun `component is parsed from short and full notation`() {
        assertEquals(ComponentRef("com.a.b", "com.a.b.Main"), ComponentRef.parse("com.a.b/.Main"))
        assertEquals(ComponentRef("com.a.b", "org.c.Main"), ComponentRef.parse("com.a.b/org.c.Main"))
        assertNull(ComponentRef.parse("com.a.b"))
        assertNull(ComponentRef.parse("com.a.b/"))
        assertNull(ComponentRef.parse("com.a.b/Main; reboot"))
    }

    /** Отчёт содержит ключи отладки: наружу выходит только «да» или «нет». */
    @Test
    fun `report about allowed networks is not printed`() {
        val line = renderer.render(ShellCommand.CheckNetworkAllowed).single()
        assertEquals("dumpsys adb | tr '\\000' '\\n' | grep -aqiF \"\$b\"", line.substringAfterLast("&& "))
    }
}
