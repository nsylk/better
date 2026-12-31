package dev.better.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer

/**
 * Каждый раздел настроек лежит под своим ключом из раздела 11 спецификации в виде JSON.
 * Повреждённый раздел возвращается к значениям по умолчанию, остальные сохраняются.
 *
 * В том же файле лежат слоты, погода и журнал поездок, их записи настройки не перечитывают.
 */
class DataStoreSettingsRepository(
    private val store: DataStore<Preferences>,
    scope: CoroutineScope,
    private val defaults: LauncherSettings = LauncherSettings(),
    /** Разбор JSON не занимает главный поток: карусель виджетов пишет настройки при каждом сдвиге. */
    private val parsing: CoroutineDispatcher = Dispatchers.Default,
) : SettingsRepository {

    /** Номер последней записи, которая видна в [settings]. Более старая её не заменит. */
    private var shownRevision = -1

    private val _settings = MutableStateFlow(defaults)
    override val settings: StateFlow<LauncherSettings> = _settings.asStateFlow()

    private val _isLoaded = MutableStateFlow(false)
    override val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    init {
        store.safeData
            .distinctUntilChanged { old, new -> SECTIONS.all { old[it] == new[it] } }
            .map { (it[REVISION] ?: 0) to it.toSettings() }
            .flowOn(parsing)
            .onEach { (revision, settings) -> show(revision, settings) }
            .launchIn(scope)
    }

    /** Приходит и с диска, и сразу от записи, что раньше. */
    @Synchronized
    private fun show(revision: Int, settings: LauncherSettings) {
        if (revision < shownRevision) return
        shownRevision = revision
        _settings.value = settings
        _isLoaded.value = true
    }

    /** Первое чтение с диска, без ожидания потоков состояния. */
    internal suspend fun first(): LauncherSettings = store.safeData.first().toSettings()

    /** Прочитанное до первого кадра: дальше за файлом следит сам класс. */
    internal fun show(saved: Preferences) = show(saved[REVISION] ?: 0, saved.toSettings())

    override suspend fun update(transform: (LauncherSettings) -> LauncherSettings) {
        // Закрытый сразу после касания экран не должен терять выбор владельца.
        withContext(NonCancellable) {
            var after = defaults
            val written = store.edit { prefs ->
                val before = withContext(parsing) { prefs.toSettings() }
                // Здесь, а не в разборе: вызвавший вправе менять в преобразовании своё состояние.
                val changed = transform(before)
                withContext(parsing) {
                    after = changed.normalized()
                    prefs.write(after)
                    if (after != before) prefs[REVISION] = (prefs[REVISION] ?: 0) + 1
                }
            }
            show(written[REVISION] ?: 0, after)
        }
    }

    private fun Preferences.toSettings(): LauncherSettings = LauncherSettings(
        appearance = read(APPEARANCE, AppearanceSettings.serializer()) ?: defaults.appearance,
        menu = read(MENU, MenuSettings.serializer()) ?: defaults.menu,
        vehiclePage = read(VEHICLE_PAGE, VehiclePageSettings.serializer()) ?: defaults.vehiclePage,
        widgets = read(WIDGETS, WidgetSettings.serializer()) ?: defaults.widgets,
        vehicle = read(VEHICLE, VehicleSettings.serializer()) ?: defaults.vehicle,
        sources = read(SOURCES, SourceSettings.serializer()) ?: defaults.sources,
        insets = read(INSETS, InsetsSettings.serializer()) ?: defaults.insets,
        shortcuts = read(SHORTCUTS, ListSerializer(ShortcutItem.serializer())) ?: defaults.shortcuts,
        favoriteStations = read(STATIONS, ListSerializer(FavoriteStation.serializer())) ?: defaults.favoriteStations,
        setupDone = this[SETUP_DONE] ?: defaults.setupDone,
    ).normalized()

    private fun MutablePreferences.write(settings: LauncherSettings) {
        put(APPEARANCE, AppearanceSettings.serializer(), settings.appearance)
        put(MENU, MenuSettings.serializer(), settings.menu)
        put(VEHICLE_PAGE, VehiclePageSettings.serializer(), settings.vehiclePage)
        put(WIDGETS, WidgetSettings.serializer(), settings.widgets)
        put(VEHICLE, VehicleSettings.serializer(), settings.vehicle)
        put(SOURCES, SourceSettings.serializer(), settings.sources)
        put(INSETS, InsetsSettings.serializer(), settings.insets)
        put(SHORTCUTS, ListSerializer(ShortcutItem.serializer()), settings.shortcuts)
        put(STATIONS, ListSerializer(FavoriteStation.serializer()), settings.favoriteStations)
        this[SETUP_DONE] = settings.setupDone
    }

    private companion object {
        val APPEARANCE = stringPreferencesKey("theme")
        val INSETS = stringPreferencesKey("layout")
        val MENU = stringPreferencesKey("menu")
        val VEHICLE_PAGE = stringPreferencesKey("vehicle_page")
        val WIDGETS = stringPreferencesKey("widgets")
        val VEHICLE = stringPreferencesKey("vehicle")
        val SOURCES = stringPreferencesKey("sources")
        val SHORTCUTS = stringPreferencesKey("shortcuts")
        val STATIONS = stringPreferencesKey("favorite_stations")
        val SETUP_DONE = booleanPreferencesKey("setup_done")
        val REVISION = intPreferencesKey("revision")
        val SECTIONS = listOf(
            APPEARANCE, INSETS, MENU, VEHICLE_PAGE, WIDGETS, VEHICLE, SOURCES, SHORTCUTS, STATIONS, SETUP_DONE, REVISION,
        )
    }
}
