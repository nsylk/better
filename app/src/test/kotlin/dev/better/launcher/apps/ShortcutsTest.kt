package dev.better.launcher.apps

import dev.better.core.data.settings.IconSource
import dev.better.core.data.settings.InMemorySettingsRepository
import dev.better.core.data.settings.ShortcutItem
import dev.better.core.shell.ComponentRef
import dev.better.launcher.apps.ShortcutList.added
import dev.better.launcher.apps.ShortcutList.moved
import dev.better.launcher.apps.ShortcutList.restored
import dev.better.launcher.apps.ShortcutList.withIcon
import dev.better.launcher.apps.ShortcutList.withLabel
import dev.better.launcher.apps.icons.AppFilter
import dev.better.launcher.apps.icons.IconFiles
import dev.better.launcher.apps.icons.ordered
import dev.better.launcher.screens.CanvasApps
import dev.better.launcher.ui.AppCatalog
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ShortcutsTest {

    private val maps = ComponentRef("app.maps", "app.maps.Main")
    private val music = ComponentRef("app.music", "app.music.Main")
    private val radio = ComponentRef("app.radio", "app.radio.Main")

    private fun list(vararg apps: ComponentRef) = apps.fold(emptyList<ShortcutItem>()) { list, app -> list.added(app) }

    @Test
    fun `the same app is added once, another screen of it gets its own id`() {
        val once = list(maps, maps)
        assertEquals(1, once.size)
        val twice = once.added(ComponentRef("app.maps", "app.maps.Other"))
        assertEquals(2, twice.map { it.id }.toSet().size)
    }

    /** Сразу после запуска прочитаны только приложения слотов и плееры. Остальных ещё не искали, а не удалили. */
    @Test
    fun `app missing from an incomplete list is not called removed`() {
        val all = CanvasApps.all.take(3)
        val shortcuts = list(*all.map { it.component }.toTypedArray())
        val catalog = AppCatalog(all.take(1), "Приложение удалено", isComplete = false)
        assertEquals(all[0].label, catalog.label(all[0].component))
        assertEquals("", catalog.label(all[1].component))
        // Часть ярлыков хуже, чем ни одного: перетаскивание перепутало бы порядок.
        assertEquals(emptyList<ShortcutItem>(), catalog.installed(shortcuts))
    }

    @Test
    fun `apps with a shortcut are not offered again`() {
        val apps = CanvasApps.all
        val taken = apps[1].component
        assertEquals(apps - apps[1], apps.withoutShortcuts(list(taken)))
    }

    @Test
    fun `shortcut of a removed app is hidden and comes back to its place`() {
        val all = CanvasApps.all.take(3)
        val shortcuts = list(*all.map { it.component }.toTypedArray())
        assertEquals(shortcuts, AppCatalog(all).installed(shortcuts))
        assertEquals(listOf(shortcuts[0], shortcuts[2]), AppCatalog(all - all[1]).installed(shortcuts))
        // Список приложений ещё читается: пустое место лучше имени пакета.
        assertEquals(emptyList<ShortcutItem>(), AppCatalog(null).installed(shortcuts))
        assertEquals("", AppCatalog(null, "Приложение удалено").label(all[1].component))
        assertEquals("Приложение удалено", AppCatalog(all - all[1], "Приложение удалено").label(all[1].component))
    }

    @Test
    fun `move keeps every shortcut`() {
        val all = list(maps, music, radio)
        val moved = all.moved(all[0].id, all[2].id)
        assertEquals(listOf(music, radio, maps), moved.map { it.component })
        assertEquals(moved, moved.moved("lost", all[0].id))
    }

    @Test
    fun `undo returns the shortcut to its place`() {
        val all = list(maps, music, radio)
        val removed = all - all[1]
        assertEquals(all, removed.restored(all[1], 1))
        assertEquals(all, all.restored(all[1], 1))
        assertEquals(all[1], removed.take(1).restored(all[1], 9).last())
    }

    @Test
    fun `blank name returns the original one`() {
        val item = list(maps).single()
        assertEquals("Дорога", item.withLabel("  Дорога ").customLabel)
        assertNull(item.withLabel("   ").customLabel)
        assertEquals(ShortcutList.MAX_LABEL, item.withLabel("а".repeat(90)).customLabel?.length)
    }

    @Test
    fun `reset icon also turns monochrome off`() {
        val glyph = list(maps).single().withIcon(IconSource.IconPack("pack", "map")).copy(isMonochromeTint = true)
        assertTrue(glyph.withIcon(IconSource.LocalFile("icons/a.png")).isMonochromeTint)
        assertFalse(glyph.withIcon(IconSource.SystemDefault).isMonochromeTint)
    }

    @Test
    fun `remove offers undo that restores the order`() = runTest {
        val settings = InMemorySettingsRepository()
        settings.update { it.copy(shortcuts = list(maps, music, radio)) }
        var undo: (() -> Unit)? = null
        val editor = ShortcutsEditor(settings, backgroundScope) { undo = it }

        editor.remove(settings.settings.value.shortcuts[1].id)
        runCurrent()
        assertEquals(listOf(maps, radio), settings.settings.value.shortcuts.map { it.component })

        undo!!()
        runCurrent()
        assertEquals(listOf(maps, music, radio), settings.settings.value.shortcuts.map { it.component })
    }

    // --- Набор иконок ---

    private val filter = AppFilter(mapOf(music to "tune", maps to "globe"), listOf("globe", "tune", "phone_dark"))

    @Test
    fun `matching icon goes first`() {
        assertEquals(listOf("tune", "globe", "phone_dark"), filter.ordered(music, ""))
        assertEquals(listOf("globe", "tune", "phone_dark"), filter.ordered(radio, ""))
    }

    @Test
    fun `another launch screen of the same package still matches`() {
        assertEquals("tune", filter.match(ComponentRef("app.music", "app.music.Splash")))
    }

    @Test
    fun `search treats spaces as underscores`() {
        assertEquals(listOf("phone_dark"), filter.ordered(music, "Phone dark"))
        assertTrue(filter.ordered(music, "нет").isEmpty())
    }

    @Test
    fun `file name cannot leave the icons folder`() {
        assertEquals("______etc_passwd", IconFiles.safeName("../../etc/passwd"))
    }
}
