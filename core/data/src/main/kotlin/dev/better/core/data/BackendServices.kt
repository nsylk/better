package dev.better.core.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import dev.better.core.data.apps.InstalledAppsRepository
import dev.better.core.data.apps.MockAppsRepository
import dev.better.core.data.apps.PackageManagerAppsRepository
import dev.better.core.data.connectivity.ConnectivityRepository
import dev.better.core.data.connectivity.MockConnectivityRepository
import dev.better.core.data.connectivity.MockRadios
import dev.better.core.data.settings.DataStoreSettingsRepository
import dev.better.core.data.settings.DataStoreSlotStore
import dev.better.core.data.settings.InMemorySettingsRepository
import dev.better.core.data.settings.InMemorySlotStore
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.SettingsRepository
import dev.better.core.data.stations.DefaultStationsRepository
import dev.better.core.data.stations.MockChargerProvider
import dev.better.core.data.stations.StationsRepository
import dev.better.core.data.weather.MockWeatherRepository
import dev.better.core.data.weather.WeatherRepository
import dev.better.core.pip.SlotController
import dev.better.core.pip.SlotControllers
import dev.better.core.pip.SlotDefaults
import dev.better.core.pip.SlotStore
import dev.better.core.pip.mock.MockSlotControls
import dev.better.core.shell.ShellCommandExecutor
import dev.better.core.shell.mock.MockShellBackend
import dev.better.core.vehicle.VehicleDataRepository
import dev.better.core.vehicle.VehicleSource
import dev.better.core.vehicle.command.WritePolicy
import dev.better.core.vehicle.mock.MockVehicleSource
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.core.vehicle.source.DefaultVehicleDataRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Clock

/**
 * Всё, что интерфейс получает от бэкенда. Один экземпляр на процесс, хранится в `Application`.
 *
 * Реальные источники подключаются внутри этого файла, вызывающий код при этом не меняется.
 */
interface BackendServices {
    val settings: SettingsRepository
    val vehicle: VehicleDataRepository
    val slots: SlotController
    val connectivity: ConnectivityRepository
    val stations: StationsRepository
    val weather: WeatherRepository
    val apps: InstalledAppsRepository

    /** Только для раздела «Доступ»: состояние канала и повторное подключение. */
    val shell: ShellCommandExecutor

    /** Управление заглушками. `null`, если заглушек нет. */
    val mock: MockControls?

    companion object {
        /** [scope] живёт столько же, сколько процесс, и работает в главном потоке. */
        fun create(context: Context, scope: CoroutineScope): BackendServices {
            val app = context.applicationContext
            val store = PreferenceDataStoreFactory.create { app.preferencesDataStoreFile("better") }
            return AssembledBackend(
                scope = scope,
                clock = Clock.systemDefaultZone(),
                settings = DataStoreSettingsRepository(store, scope),
                slotStore = DataStoreSlotStore(store),
                apps = PackageManagerAppsRepository(app, scope, Dispatchers.IO),
            )
        }

        /** Бэкенд целиком на заглушках, без `Context`: превью и снимки экрана в тестах. */
        fun mock(
            scope: CoroutineScope,
            clock: Clock = Clock.systemDefaultZone(),
            settings: LauncherSettings = LauncherSettings(),
        ): BackendServices = AssembledBackend(
            scope = scope,
            clock = clock,
            settings = InMemorySettingsRepository(settings),
            slotStore = InMemorySlotStore(),
            apps = MockAppsRepository(),
        )
    }
}

class MockControls internal constructor(
    val shell: MockShellBackend,
    val slots: MockSlotControls,
    val chargers: MockChargerProvider,
    val weather: MockWeatherRepository,
    private val settings: SettingsRepository,
) {
    /** Сценарий хранится в настройках, поэтому переживает перезапуск. */
    suspend fun setScenario(scenario: VehicleScenario) =
        settings.update { it.copy(sources = it.sources.copy(mockScenario = scenario)) }
}

private class AssembledBackend(
    scope: CoroutineScope,
    clock: Clock,
    override val settings: SettingsRepository,
    slotStore: SlotStore,
    override val apps: InstalledAppsRepository,
) : BackendServices {

    private val radios = MockRadios()
    private val mockShell = MockShellBackend(onExecuted = radios::onCommand)
    override val shell: ShellCommandExecutor = mockShell
    override val connectivity: ConnectivityRepository = MockConnectivityRepository(mockShell, radios)

    override val vehicle: VehicleDataRepository = DefaultVehicleDataRepository(
        scope = scope,
        selectedSource = settings.settings.map { it.sources.vehicle },
        persistSource = { source ->
            settings.update { it.copy(sources = it.sources.copy(vehicle = source)) }
        },
        // Источник DILINK5 появится в B3. До этого его выбор показывает «нет доступа».
        sources = mapOf(
            VehicleSource.MOCK to MockVehicleSource(settings.settings.map { it.sources.mockScenario }, clock),
        ),
        clock = clock,
        writePolicy = settings.settings.map { WritePolicy(it.vehicle.writesEnabled, it.vehicle.verifiedCommands) },
    )

    private val mockSlots = SlotControllers.mock(scope, slotStore)
    override val slots: SlotController = mockSlots.controller

    private val mockChargers = MockChargerProvider(clock)
    override val stations: StationsRepository = DefaultStationsRepository(
        scope = scope,
        providers = listOf(mockChargers),
        favorites = settings.settings.map { it.favoriteStations },
        position = flowOf(MockChargerProvider.ORIGIN),
        clock = clock,
    )

    private val mockWeather = MockWeatherRepository(clock)
    override val weather: WeatherRepository = mockWeather

    override val mock: MockControls = MockControls(mockShell, mockSlots.controls, mockChargers, mockWeather, settings)

    init {
        // Контроллер слотов ждёт этого шага: до него неизвестно, что ставить по умолчанию.
        scope.launch {
            val installed = apps.apps.filterNotNull().first().map { it.component }
            slotStore.update { SlotDefaults.seed(it, installed).copy(seeded = true) }
        }
    }
}
