package dev.better.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.better.core.data.settings.AccentColor
import dev.better.core.data.settings.CarSettings
import dev.better.core.data.settings.DataStoreSettingsRepository
import dev.better.core.data.settings.DataStoreSlotStore
import dev.better.core.data.settings.IconSource
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.MenuItem
import dev.better.core.data.settings.MenuSettings
import dev.better.core.data.settings.PressureUnit
import dev.better.core.data.settings.ShellMode
import dev.better.core.data.settings.ShellTheme
import dev.better.core.data.settings.ShortcutItem
import dev.better.core.data.settings.SlotWidget
import dev.better.core.data.settings.SourceSettings
import dev.better.core.data.settings.ThemeVariant
import dev.better.core.data.settings.Toggleable
import dev.better.core.data.settings.VehiclePageSettings
import dev.better.core.data.settings.VehicleTab
import dev.better.core.data.settings.WidgetMode
import dev.better.core.data.settings.WidgetSettings
import dev.better.core.pip.SlotConfig
import dev.better.core.pip.SlotLayout
import dev.better.core.pip.SlotRatio
import dev.better.core.pip.SlotsConfig
import dev.better.core.shell.ComponentRef
import dev.better.core.vehicle.VehicleSource
import dev.better.core.vehicle.car.CarField
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val scope = TestScope(UnconfinedTestDispatcher())

    private val parsing = UnconfinedTestDispatcher(scope.testScheduler)

    private val store: DataStore<Preferences> by lazy {
        PreferenceDataStoreFactory.create(scope = scope.backgroundScope) {
            File(folder.root, "test.preferences_pb")
        }
    }

    private suspend fun repository(): DataStoreSettingsRepository =
        DataStoreSettingsRepository(store, scope.backgroundScope, parsing = parsing).also { it.isLoaded.first { loaded -> loaded } }

    @Test
    fun `defaults match the spec`() = scope.runTest {
        val settings = repository().settings.value
        assertEquals(LauncherSettings(), settings)
        assertEquals(ShellTheme.RIVIAN, settings.appearance.theme)
        assertEquals(ThemeVariant.AUTO, settings.appearance.variant)
        assertEquals(AccentColor.LIME, settings.appearance.accent)
        assertEquals(20, settings.vehicle.chargeThresholdPercent)
        assertFalse(settings.vehicle.writesEnabled)
        assertFalse(settings.setupDone)
        assertEquals(listOf(VehicleTab.SUMMARY, VehicleTab.TRIP), settings.vehiclePage.enabledTabs)
    }

    @Test
    fun `changes survive a restart`() = scope.runTest {
        val shortcut = ShortcutItem(
            id = "1",
            component = ComponentRef("com.maps", "com.maps.Main"),
            customLabel = "Карты",
            icon = IconSource.IconPack("com.pack", "maps"),
        )
        repository().update {
            it.copy(
                appearance = it.appearance.copy(theme = ShellTheme.HYPEROS, accent = AccentColor.CORAL),
                shortcuts = listOf(shortcut),
                setupDone = true,
            )
        }
        val reopened = repository().settings.first { it.shortcuts.isNotEmpty() }
        assertEquals(ShellTheme.HYPEROS, reopened.appearance.theme)
        assertEquals(AccentColor.CORAL, reopened.appearance.accent)
        assertEquals(listOf(shortcut), reopened.shortcuts)
        assertTrue(reopened.setupDone)
    }

    @Test
    fun `broken section does not affect the others`() = scope.runTest {
        repository().update {
            it.copy(
                appearance = it.appearance.copy(accent = AccentColor.PINK),
                vehicle = it.vehicle.copy(chargeThresholdPercent = 35),
            )
        }
        store.edit { it[stringPreferencesKey("theme")] = "{not json" }

        val settings = repository().settings.first { it.vehicle.chargeThresholdPercent == 35 }
        assertEquals(AccentColor.LIME, settings.appearance.accent)
    }

    @Test
    fun `unknown enum value falls back to its default`() = scope.runTest {
        store.edit { it[stringPreferencesKey("theme")] = """{"accent":"CHARTREUSE","glowPercent":10}""" }
        val settings = repository().settings.first { it.appearance.glowPercent == 10 }
        assertEquals(AccentColor.LIME, settings.appearance.accent)
    }

    @Test
    fun `menu keeps the order and gains new items`() = scope.runTest {
        val repository = repository()
        repository.update {
            it.copy(
                menu = MenuSettings(
                    items = listOf(
                        Toggleable(MenuItem.STATIONS, true),
                        Toggleable(MenuItem.CLOCK, false),
                        Toggleable(MenuItem.STATIONS, false),
                    ),
                ),
            )
        }
        val items = repository.settings.first { it.menu.items.first().item == MenuItem.STATIONS }.menu.items
        assertEquals(MenuItem.entries.toSet(), items.map { it.item }.toSet())
        assertEquals(MenuItem.entries.size, items.size)
        // Часы выключить нельзя.
        assertEquals(Toggleable(MenuItem.CLOCK, true), items[1])
        assertTrue(items.first().enabled)
    }

    @Test
    fun `vehicle page never loses all tabs and numbers stay in range`() = scope.runTest {
        val repository = repository()
        repository.update {
            it.copy(
                vehiclePage = VehiclePageSettings(VehicleTab.entries.map { tab -> Toggleable(tab, false) }),
                vehicle = it.vehicle.copy(
                    chargeThresholdPercent = 99,
                    car = CarSettings(edits = mapOf(CarField.CAPACITY to Float.NaN, CarField.HOME_CHARGE to 11f)),
                ),
                appearance = it.appearance.copy(glowPercent = 300),
            )
        }
        val settings = repository.settings.first { it.appearance.glowPercent == 100 }
        assertEquals(listOf(VehicleTab.SUMMARY), settings.vehiclePage.enabledTabs)
        assertEquals(50, settings.vehicle.chargeThresholdPercent)
        assertEquals(mapOf(CarField.HOME_CHARGE to 11f), settings.vehicle.car.edits)
    }

    @Test
    fun `slots are stored separately from settings`() = scope.runTest {
        val slots = DataStoreSlotStore(store, parsing)
        val saved = SlotsConfig(
            layout = SlotLayout(SlotRatio.ONE_ONE),
            a = SlotConfig(ComponentRef("com.maps", "com.maps.Main"), scale = 1.1f),
            seeded = true,
        )
        slots.update { saved }
        repository().update { it.copy(appearance = it.appearance.copy(accent = AccentColor.ICE)) }
        assertEquals(saved, DataStoreSlotStore(store, parsing).config.first())
    }

    @Test
    fun `device defaults apply until the owner chooses`() = scope.runTest {
        val real = SourceSettings(vehicle = VehicleSource.DILINK5, shell = ShellMode.LOCAL_ADB)
        val repository = DataStoreSettingsRepository(store, scope.backgroundScope, LauncherSettings(sources = real), parsing)
        repository.isLoaded.first { it }
        assertEquals(real, repository.settings.value.sources)

        repository.update { it.copy(sources = it.sources.copy(vehicle = VehicleSource.MOCK)) }
        assertEquals(VehicleSource.MOCK, repository.settings.first { it.sources != real }.sources.vehicle)
        // Повторное открытие с теми же значениями по умолчанию выбор не сбрасывает.
        val reopened = DataStoreSettingsRepository(store, scope.backgroundScope, LauncherSettings(sources = real), parsing)
        reopened.isLoaded.first { it }
        assertEquals(VehicleSource.MOCK, reopened.settings.value.sources.vehicle)
    }

    @Test
    fun `car and its edits survive a restart exactly`() = scope.runTest {
        val car = CarSettings().edit(CarField.CAPACITY, 71.85f, PressureUnit.BAR)!!
            .edit(CarField.LOW_PRESSURE, 26f, PressureUnit.PSI)!!
        repository().update { it.copy(vehicle = it.vehicle.copy(car = car)) }
        val reopened = repository().settings.first { it.vehicle.car.hasEdits }.vehicle.car
        assertEquals(car, reopened)
        assertEquals(71.85f, reopened.specs!!.capacityKwh, 0f)
        assertEquals(605f, reopened.specs!!.ratedRangeKm, 0f)
    }

    @Test
    fun `car missing from the catalog is replaced together with its edits`() = scope.runTest {
        store.edit {
            it[stringPreferencesKey("vehicle")] =
                """{"chargeThresholdPercent":35,"car":{"trimId":"gone","edits":{"CAPACITY":50.0}}}"""
        }
        val vehicle = repository().settings.first { it.vehicle.chargeThresholdPercent == 35 }.vehicle
        assertEquals(CarSettings(), vehicle.car)
    }

    @Test
    fun `widgets keep their order and always show something`() = scope.runTest {
        assertEquals(SlotWidget.entries, WidgetSettings().enabledItems)
        val repository = repository()
        repository.update {
            it.copy(
                widgets = WidgetSettings(
                    items = listOf(Toggleable(SlotWidget.WEATHER, true), Toggleable(SlotWidget.MUSIC, false)),
                    mode = WidgetMode.SINGLE,
                    current = SlotWidget.MUSIC,
                    player = "ru.yandex.music",
                ),
            )
        }
        val widgets = repository.settings.first { it.widgets.mode == WidgetMode.SINGLE }.widgets
        assertEquals(SlotWidget.WEATHER, widgets.enabledItems.first())
        assertFalse(SlotWidget.MUSIC in widgets.enabledItems)
        // Закрепить можно и тот, что выключен в карусели.
        assertEquals(SlotWidget.MUSIC, widgets.current)
        assertEquals(listOf(SlotWidget.MUSIC), widgets.reachable)
        assertEquals("ru.yandex.music", widgets.player)

        // В карусели выключенного нет: виден первый включённый.
        repository.update { it.copy(widgets = it.widgets.copy(mode = WidgetMode.CAROUSEL)) }
        assertEquals(SlotWidget.WEATHER, repository.settings.first { it.widgets.mode == WidgetMode.CAROUSEL }.widgets.current)

        repository.update { it.copy(widgets = it.widgets.copy(items = it.widgets.items.map { item -> item.copy(enabled = false) })) }
        val last = repository.settings.first { it.widgets.enabledItems.size == 1 }.widgets
        assertEquals(listOf(SlotWidget.WEATHER), last.enabledItems)
    }

    @Test
    fun `finished update is already visible`() = runBlocking {
        // Настоящие потоки: на тестовом планировщике всё и так происходит по порядку.
        val io = CoroutineScope(Dispatchers.Default + SupervisorJob())
        try {
            val file = File(folder.root, "real.preferences_pb")
            val repository = DataStoreSettingsRepository(PreferenceDataStoreFactory.create(scope = io) { file }, io)
            withTimeout(20_000) {
                repeat(200) { step ->
                    val percent = 5 + step % 45
                    repository.update { it.copy(vehicle = it.vehicle.copy(chargeThresholdPercent = percent)) }
                    assertEquals(percent, repository.settings.value.vehicle.chargeThresholdPercent)
                }
                // Запись без перемен тоже заканчивается.
                repository.update { it }
            }
        } finally {
            io.cancel()
        }
    }

    /** Настоящие потоки: главный один, разбор идёт в других. */
    private fun onRealThreads(block: suspend (DataStoreSettingsRepository, DataStore<Preferences>, CoroutineScope) -> Unit) {
        val main = Executors.newSingleThreadExecutor { Thread(it, "main-like") }.asCoroutineDispatcher()
        val screen = CoroutineScope(main + SupervisorJob())
        val io = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val file = File(folder.root, "threads.preferences_pb")
            val real = PreferenceDataStoreFactory.create(scope = io) { file }
            runBlocking { withTimeout(20_000) { block(DataStoreSettingsRepository(real, screen), real, screen) } }
        } finally {
            screen.cancel()
            io.cancel()
            main.close()
        }
    }

    @Test
    fun `quick changes are saved in the order they were made`() = onRealThreads { repository, _, screen ->
        repeat(20) {
            (5..50).map { percent ->
                screen.launch {
                    repository.update { it.copy(vehicle = it.vehicle.copy(chargeThresholdPercent = percent)) }
                }
            }.joinAll()
            assertEquals(50, repository.settings.value.vehicle.chargeThresholdPercent)
        }
    }

    @Test
    fun `change is applied where it was asked for, parsing is not`() = onRealThreads { repository, _, screen ->
        val threads = mutableSetOf<String>()
        screen.launch {
            repository.update {
                threads += Thread.currentThread().name.substringBefore(" @")
                it.copy(setupDone = true)
            }
        }.join()
        assertEquals(setOf("main-like"), threads)
    }

    @Test
    fun `choice survives a screen that was closed at once`() = onRealThreads { repository, _, screen ->
        repository.isLoaded.first { it }
        repeat(20) { step ->
            val page = CoroutineScope(screen.coroutineContext + Job(screen.coroutineContext[Job]))
            val hasAsked = CompletableDeferred<Unit>()
            page.launch {
                hasAsked.complete(Unit)
                repository.update { it.copy(vehicle = it.vehicle.copy(chargeThresholdPercent = 10 + step)) }
            }
            hasAsked.await()
            screen.launch { page.cancel() }.join()
            repository.settings.first { it.vehicle.chargeThresholdPercent == 10 + step }
        }
    }

    @Test
    fun `other writers of the file do not touch the settings`() = onRealThreads { repository, real, screen ->
        repository.update { it.copy(setupDone = true) }
        val before = repository.settings.value
        val seen = mutableListOf<LauncherSettings>()
        val watching = screen.launch { repository.settings.collect { seen += it } }
        repeat(50) { step -> real.edit { it[stringPreferencesKey("weather_cache")] = "$step" } }
        repository.update { it }
        watching.cancelAndJoin()
        assertEquals(listOf(before), seen)
    }
}
