package dev.better.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.builtins.ListSerializer

/**
 * Каждый раздел настроек лежит под своим ключом из раздела 11 спецификации в виде JSON.
 * Повреждённый раздел возвращается к значениям по умолчанию, остальные сохраняются.
 */
class DataStoreSettingsRepository(
    private val store: DataStore<Preferences>,
    scope: CoroutineScope,
    private val defaults: LauncherSettings = LauncherSettings(),
) : SettingsRepository {

    private val loaded: StateFlow<LauncherSettings?> = store.safeData
        .map { it.toSettings() }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, null)

    override val settings: StateFlow<LauncherSettings> =
        loaded.map { it ?: defaults }.stateIn(scope, SharingStarted.Eagerly, defaults)

    override val isLoaded: StateFlow<Boolean> =
        loaded.map { it != null }.stateIn(scope, SharingStarted.Eagerly, false)

    /** Первое чтение с диска, без ожидания потоков состояния. */
    internal suspend fun first(): LauncherSettings = store.safeData.first().toSettings()

    override suspend fun update(transform: (LauncherSettings) -> LauncherSettings) {
        store.edit { prefs -> prefs.write(transform(prefs.toSettings()).normalized()) }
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
    }
}
