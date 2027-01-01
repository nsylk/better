package dev.better.core.data

import android.content.Context
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dev.better.core.data.access.AccessItem
import dev.better.core.data.access.AccessRepository
import dev.better.core.data.access.CrashGuard
import dev.better.core.data.access.MockAccessRepository
import dev.better.core.data.access.SystemAccessRepository
import dev.better.core.data.apps.InstalledAppsRepository
import dev.better.core.data.apps.MockAppsRepository
import dev.better.core.data.apps.PackageManagerAppsRepository
import dev.better.core.data.apps.SlotAwareAppsRepository
import dev.better.core.data.connectivity.ConnectivityRepository
import dev.better.core.data.connectivity.MockConnectivityRepository
import dev.better.core.data.connectivity.MockRadios
import dev.better.core.data.connectivity.SystemConnectivityRepository
import dev.better.core.data.location.LocationSource
import dev.better.core.data.media.ArtworkLoader
import dev.better.core.data.media.DefaultMediaRepository
import dev.better.core.data.media.MediaRepository
import dev.better.core.data.media.MockMediaRepository
import dev.better.core.data.media.MusicWidgetKeeper
import dev.better.core.data.media.MusicSources
import dev.better.core.data.media.PlayerSurroundings
import dev.better.core.data.media.PlayingMemory
import dev.better.core.data.media.ServicePermits
import dev.better.core.data.media.SystemPlayerSessions
import dev.better.core.data.media.VisiblePlayersFile
import dev.better.core.data.media.WindowlessPlayer
import dev.better.core.data.settings.DataStoreSettingsRepository
import dev.better.core.data.settings.DataStoreSlotStore
import dev.better.core.data.settings.InMemorySettingsRepository
import dev.better.core.data.settings.InMemorySlotStore
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.SettingsRepository
import dev.better.core.data.settings.ShellMode
import dev.better.core.data.settings.SourceSettings
import dev.better.core.data.settings.readPreferencesNow
import dev.better.core.data.startup.LateBackend
import dev.better.core.data.startup.StartGate
import dev.better.core.data.stations.DefaultStationsRepository
import dev.better.core.data.stations.MockChargerProvider
import dev.better.core.data.stations.StationsRepository
import dev.better.core.data.vehicle.DataStoreDrivingLog
import dev.better.core.data.weather.DataStoreWeatherCache
import dev.better.core.data.weather.MockWeatherRepository
import dev.better.core.data.weather.OpenMeteoWeatherRepository
import dev.better.core.data.weather.WeatherRepository
import dev.better.core.pip.SlotController
import dev.better.core.pip.SlotControllers
import dev.better.core.pip.SlotDefaults
import dev.better.core.pip.SlotState
import dev.better.core.pip.SlotStore
import dev.better.core.pip.SlotsConfig
import dev.better.core.pip.SlotId
import dev.better.core.pip.mock.MockSlotControls
import dev.better.core.shell.ComponentRef
import dev.better.core.shell.ShellCommandExecutor
import dev.better.core.shell.ShellCommandRenderer
import dev.better.core.shell.ShellResult
import dev.better.core.shell.ShellState
import dev.better.core.shell.adb.AdbKeys
import dev.better.core.shell.adb.AdbPortRecovery
import dev.better.core.shell.adb.LocalAdbBackend
import dev.better.core.shell.adb.ManualBoots
import dev.better.core.shell.mock.MockShellBackend
import dev.better.core.vehicle.VehicleDataRepository
import dev.better.core.vehicle.VehicleSource
import dev.better.core.vehicle.dilink5.DiLink5VehicleSource
import dev.better.core.vehicle.mock.MockVehicleSource
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.core.vehicle.source.DefaultVehicleDataRepository
import dev.better.core.vehicle.source.VehicleDataSource
import dev.better.core.vehicle.source.WriteSettings
import java.io.File
import java.time.Clock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.withTimeoutOrNull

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
    val media: MediaRepository

    /** Домашний экран, геопозиция, плеер: раздел настроек «Доступ». */
    val access: AccessRepository

    /** Только для раздела «Доступ»: состояние канала и повторное подключение. */
    val shell: ShellCommandExecutor

    /** Управление заглушками для настроек и тестов. */
    val mock: MockControls

    /**
     * Режим канала (`SourceSettings.shell`) выбирается при старте процесса. `true` означает,
     * что в настройках уже другой: интерфейс предлагает [restart].
     */
    val restartRequired: StateFlow<Boolean>

    /**
     * Окно появилось, пусть ещё пустое: службы начинают собираться в фоне. Повтор безвреден.
     *
     * До [onFirstFrame] готовы только [settings], `slots.config` и `slots.states`. Остальные состояния такие же,
     * как без данных, действия ждут готовности и не теряются.
     */
    fun onWindowShown() = Unit

    /** Каркас экрана нарисован: готовые службы появляются сразу, остальные следом. Повтор безвреден. */
    fun onFirstFrame() = Unit

    /** Всё видимое собрано: можно браться за работу, которая задержала бы экран. Повтор безвреден. */
    fun onScreenBuilt() = Unit

    /** Завершает процесс. Домашний экран система поднимает заново сама. */
    fun restart() = Process.killProcess(Process.myPid())

    companion object {
        /** Запасной срок, если экран так и не сообщил, что собран: его может и не быть. */
        private const val BUILT_AT_LATEST_MS = 120_000L

        /** Нужен только отладочному приёмнику команд. */
        @Volatile
        internal var active: BackendServices? = null
            private set

        /**
         * [scope] живёт столько же, сколько процесс, и работает в главном потоке.
         *
         * Система даёт процессу секунды на ответ, а сразу после включения машины процессор занят всеми сразу.
         * Поэтому до первого кадра здесь только чтение настроек, см. [onFirstFrame].
         */
        fun create(context: Context, scope: CoroutineScope): BackendServices {
            val app = context.applicationContext
            val crashes = CrashGuard.install(app)
            val file = app.preferencesDataStoreFile("better")
            // Короткое чтение до первого кадра: от него зависят тема, раскладка и канал.
            val saved = readPreferencesNow(file)
            val store = PreferenceDataStoreFactory.create { file }
            val gate = StartGate(Dispatchers.Main.immediate)
            val gated = scope + gate
            val settings = DataStoreSettingsRepository(store, gated, defaults = deviceDefaults())
            val slotStore = DataStoreSlotStore(store)
            settings.show(saved)
            val slots = slotStore.parse(saved)
            val clock = Clock.systemDefaultZone()
            val screenBuilt = CompletableDeferred<Unit>()
            return LateBackend(
                scope = scope,
                background = Dispatchers.Default,
                gate = gate,
                settings = settings,
                slots = slots,
                earlyMock = MockControls(null, null, MockChargerProvider(clock), null, null, null, settings),
                screenBuilt = screenBuilt,
                build = { assemble(app, gated, clock, settings, slotStore, slots, store, crashes, screenBuilt) },
            ).also { active = it }
        }

        /** Идёт в фоне, корутины служб ждут ворот в [scope]. */
        private fun assemble(
            app: Context,
            scope: CoroutineScope,
            clock: Clock,
            settings: DataStoreSettingsRepository,
            slotStore: SlotStore,
            savedSlots: SlotsConfig,
            store: DataStore<Preferences>,
            crashes: CrashGuard,
            screenBuilt: Deferred<Unit>,
        ): BackendServices {
            val sources = settings.settings.value.sources
            val mode = sources.shell
            val awaitScreen: suspend () -> Unit = { withTimeoutOrNull(BUILT_AT_LATEST_MS) { screenBuilt.await() } }
            val installedApps = PackageManagerAppsRepository(
                context = app,
                scope = scope,
                io = Dispatchers.IO,
                first = SlotId.entries.mapNotNullTo(mutableSetOf()) { savedSlots[it].app?.packageName } +
                    MusicSources.all.map { it.packageName },
                awaitTurn = { if (!savedSlots.needsAllApps) awaitScreen() },
            )
            return AssembledBackend(
                scope = scope,
                clock = clock,
                settings = settings,
                slotStore = slotStore,
                savedSlots = savedSlots,
                installedApps = installedApps,
                mode = mode,
                real = if (mode == ShellMode.LOCAL_ADB) {
                    val recovery = if (sources.restoreAdbAfterReboot) AdbPortRecovery.create(app) else null
                    realSources(
                        app, scope, slotStore, savedSlots, store, clock, recovery, crashes, settings, installedApps, awaitScreen,
                    )
                } else {
                    null
                },
            )
        }

        /** Первый запуск подбирает приложения сам, а пустой слот предлагает выбрать: без полного списка экран не собрать. */
        private val SlotsConfig.needsAllApps: Boolean
            get() = !seeded || SlotId.entries.any { this[it].app == null && widgetSlot != it }

        /**
         * На машине после установки всё настоящее: выдуманные заряд и двери опаснее прочерков.
         * На эмуляторе по умолчанию Mock, как требует раздел 7.1 спецификации.
         */
        private fun deviceDefaults(): LauncherSettings {
            val isEmulator = Build.HARDWARE == "ranchu" || Build.HARDWARE == "goldfish"
            if (isEmulator) return LauncherSettings()
            return LauncherSettings(
                sources = SourceSettings(vehicle = VehicleSource.DILINK5, shell = ShellMode.LOCAL_ADB),
            )
        }

        private fun realSources(
            app: Context,
            scope: CoroutineScope,
            slotStore: SlotStore,
            savedSlots: SlotsConfig,
            store: DataStore<Preferences>,
            clock: Clock,
            recovery: AdbPortRecovery?,
            crashes: CrashGuard,
            settings: DataStoreSettingsRepository,
            installedApps: InstalledAppsRepository,
            awaitScreen: suspend () -> Unit,
        ): RealSources {
            val shell = LocalAdbBackend(
                scope = scope,
                renderer = ShellCommandRenderer(app.packageName, app.applicationInfo.sourceDir),
                loadKeys = { AdbKeys.loadOrCreate(File(app.filesDir, "adb/key")) },
                recovery = recovery,
                awaitStartOver = awaitScreen,
                boots = ManualBoots.create(app),
            )
            val sessions = SystemPlayerSessions(app, scope, ArtworkLoader(app, Dispatchers.IO))
            lateinit var media: DefaultMediaRepository
            // Слот отдаёт плеер музыке, музыка держит его на дисплее слотов: отсюда поздняя связь.
            val slots = SlotControllers.virtualDisplay(
                context = app,
                scope = scope,
                store = slotStore,
                saved = savedSlots,
                shell = shell,
                keepRunning = { media.adopt(it) },
                isPlaying = { media.isPlaying(it.packageName) },
            )
            val apps = SlotAwareAppsRepository(
                installed = installedApps,
                slots = slots.controller,
                scope = scope,
                showHidden = { media.moveToMain(it) },
                isHidden = { media.isHidden(it) },
            )
            val visiblePlayers = VisiblePlayersFile(File(app.filesDir, "media/needs-screen"))
            media = DefaultMediaRepository(
                scope = scope,
                sessions = sessions,
                windowless = WindowlessPlayer(slots.hidden, sessions, visiblePlayers),
                needsScreen = visiblePlayers,
                memory = PlayingMemory(scope, File(app.filesDir, "media/playing")),
                around = object : PlayerSurroundings {
                    // Плееры читаются первыми: «Музыка» собирается вместе с экраном, а полный список ждёт его конца.
                    override val installed = installedApps.known
                    override val hasWidget =
                        combine(slots.controller.config, settings.settings, MusicWidgetKeeper::hasMusic)
                            .stateIn(scope, SharingStarted.Eagerly, false)
                    override val hasChannel = shell.state.map { state ->
                        when (state) {
                            is ShellState.Ready -> true
                            ShellState.Connecting -> null
                            else -> false
                        }
                    }.stateIn(scope, SharingStarted.Eagerly, null)

                    override fun isInSlot(packageName: String) = slots.controller.states.value.values
                        .any { (it as? SlotState.Running)?.app?.packageName == packageName }

                    private val permits = ServicePermits(
                        exec = { shell.exec(it) is ShellResult.Success },
                        elapsedMs = SystemClock::elapsedRealtime,
                    )

                    override suspend fun allowService(packageName: String) {
                        // До Android 12 такого запрета нет.
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasChannel.value == true) permits.allow(packageName)
                    }

                    override fun openFullScreen(app: ComponentRef) {
                        apps.launch(app)
                    }
                },
                selected = settings.settings.map { it.widgets.player }.distinctUntilChanged(),
                persistSelected = { player ->
                    settings.update { it.copy(widgets = it.widgets.copy(player = player)) }
                },
                elapsedMs = SystemClock::elapsedRealtime,
                log = { Log.i("BetterMedia", it) },
            )
            val keeper = MusicWidgetKeeper(
                shell = shell.state,
                config = slots.controller.config,
                states = slots.controller.states,
                settings = settings.settings,
                installed = installedApps.known,
                media = media,
                wasShownBefore = { MusicWidgetKeeper.hasMusic(slotStore.config.first(), settings.first()) },
            )
            scope.launch { keeper.run() }
            val location = LocationSource(app, scope)
            return RealSources(
                shell = shell,
                media = media,
                access = SystemAccessRepository(app, scope, shell, crashes) { granted ->
                    when (granted) {
                        AccessItem.MEDIA -> sessions.reload()
                        AccessItem.LOCATION -> location.onPermissionGranted()
                        AccessItem.HOME -> Unit
                    }
                },
                vehicle = DiLink5VehicleSource(shell, DataStoreDrivingLog(store), clock),
                weather = OpenMeteoWeatherRepository(
                    scope = scope,
                    position = location.position,
                    store = DataStoreWeatherCache(store),
                    clock = clock,
                    io = Dispatchers.IO,
                ),
                connectivity = SystemConnectivityRepository(app, scope, shell),
                slots = slots.controller,
                apps = apps,
            )
        }

        /** Бэкенд целиком на заглушках, без `Context`: превью и снимки экрана в тестах. */
        fun mock(
            scope: CoroutineScope,
            clock: Clock = Clock.systemDefaultZone(),
            settings: LauncherSettings = LauncherSettings(),
            slots: SlotsConfig = SlotsConfig(),
        ): BackendServices = AssembledBackend(
            scope = scope,
            clock = clock,
            settings = InMemorySettingsRepository(settings),
            slotStore = InMemorySlotStore(slots),
            savedSlots = slots,
            installedApps = MockAppsRepository(),
            mode = ShellMode.MOCK,
            real = null,
        )
    }
}

/** Настоящие источники вместо заглушек. Включаются вместе с привилегированным каналом. */
private class RealSources(
    val shell: ShellCommandExecutor,
    val connectivity: ConnectivityRepository,
    val slots: SlotController,
    val media: MediaRepository,
    val apps: InstalledAppsRepository,
    val access: AccessRepository,
    val weather: WeatherRepository,
    val vehicle: VehicleDataSource,
)

class MockControls internal constructor(
    /** `null`, когда работает настоящий канал. */
    val shell: MockShellBackend?,
    /** `null`, когда работают настоящие слоты. */
    val slots: MockSlotControls?,
    val chargers: MockChargerProvider,
    /** `null`, когда работает настоящая погода. */
    val weather: MockWeatherRepository?,
    /** `null`, когда работает настоящий плеер. */
    val media: MockMediaRepository?,
    /** `null`, когда права настоящие. */
    val access: MockAccessRepository?,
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
    /** Уже прочитанные слоты, чтобы экран не увидел пустые. */
    savedSlots: SlotsConfig? = null,
    installedApps: InstalledAppsRepository,
    mode: ShellMode,
    real: RealSources?,
) : BackendServices {

    private val radios = MockRadios()
    private val mockShell = if (real == null) MockShellBackend(onExecuted = radios::onCommand) else null
    override val shell: ShellCommandExecutor = real?.shell ?: mockShell!!
    override val connectivity: ConnectivityRepository =
        real?.connectivity ?: MockConnectivityRepository(shell, radios)

    override val vehicle: VehicleDataRepository = DefaultVehicleDataRepository(
        scope = scope,
        selectedSource = settings.settings.map { it.sources.vehicle },
        persistSource = { source ->
            settings.update { it.copy(sources = it.sources.copy(vehicle = source)) }
        },
        // Без настоящего канала источник DILINK5 показывает «нет доступа».
        sources = buildMap {
            put(VehicleSource.MOCK, MockVehicleSource(settings.settings.map { it.sources.mockScenario }, clock))
            real?.let { put(VehicleSource.DILINK5, it.vehicle) }
        },
        clock = clock,
        initialSource = settings.settings.value.sources.vehicle,
        writeSettings = settings.settings.map { WriteSettings(it.vehicle.writesEnabled, it.vehicle.commandChecks) },
        persistCheck = { id, result ->
            settings.update {
                it.copy(vehicle = it.vehicle.copy(commandChecks = it.vehicle.commandChecks + (id to result)))
            }
        },
    )

    private val mockSlots = if (real == null) SlotControllers.mock(scope, slotStore, savedSlots) else null
    override val slots: SlotController = real?.slots ?: mockSlots!!.controller

    override val apps: InstalledAppsRepository =
        real?.apps ?: SlotAwareAppsRepository(installedApps, slots, scope)

    private val mockChargers = MockChargerProvider(clock)
    override val stations: StationsRepository = DefaultStationsRepository(
        scope = scope,
        providers = listOf(mockChargers),
        favorites = settings.settings.map { it.favoriteStations },
        updateFavorites = { change -> settings.update { it.copy(favoriteStations = change(it.favoriteStations)) } },
        position = flowOf(MockChargerProvider.ORIGIN),
        clock = clock,
    )

    private val mockWeather = if (real == null) MockWeatherRepository(clock) else null
    override val weather: WeatherRepository = real?.weather ?: mockWeather!!

    private val mockMedia = if (real == null) MockMediaRepository() else null
    override val media: MediaRepository = real?.media ?: mockMedia!!
    private val mockAccess = if (real == null) MockAccessRepository() else null
    override val access: AccessRepository = real?.access ?: mockAccess!!

    override val mock: MockControls =
        MockControls(mockShell, mockSlots?.controls, mockChargers, mockWeather, mockMedia, mockAccess, settings)

    override val restartRequired: StateFlow<Boolean> =
        settings.settings.map { it.sources.shell != mode }.stateIn(scope, SharingStarted.Eagerly, false)

    init {
        // Контроллер слотов ждёт этого шага: до него неизвестно, что ставить по умолчанию.
        scope.launch {
            val installed = installedApps.apps.filterNotNull().first().map { it.component }
            slotStore.update { SlotDefaults.seed(it, installed).copy(seeded = true) }
        }
    }
}
