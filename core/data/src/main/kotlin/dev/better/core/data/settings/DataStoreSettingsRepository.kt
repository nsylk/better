package dev.better.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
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

    /** Номер записи отличает свежее значение от того, что ещё в пути от диска к экрану. */
    private data class Loaded(val revision: Int, val settings: LauncherSettings)

    private val loaded: StateFlow<Loaded?> = store.safeData
        .map { Loaded(it[REVISION] ?: 0, it.toSettings()) }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, null)

    override val settings: StateFlow<LauncherSettings> =
        loaded.map { it?.settings ?: defaults }.stateIn(scope, SharingStarted.Eagerly, defaults)

    override val isLoaded: StateFlow<Boolean> = flow {
        awaitShown(0)
        emit(true)
    }.stateIn(scope, SharingStarted.Eagerly, false)

    /** Ждёт, пока запись с этим номером или новее дойдёт до [settings]. */
    private suspend fun awaitShown(revision: Int) {
        combine(loaded, settings) { now, shown -> now != null && now.revision >= revision && shown == now.settings }
            .first { it }
    }

    /** Первое чтение с диска, без ожидания потоков состояния. */
    internal suspend fun first(): LauncherSettings = store.safeData.first().toSettings()

    override suspend fun update(transform: (LauncherSettings) -> LauncherSettings) {
        val written = store.edit { prefs ->
            val before = prefs.toSettings()
            val after = transform(before).normalized()
            prefs.write(after)
            if (after != before) prefs[REVISION] = (prefs[REVISION] ?: 0) + 1
        }[REVISION] ?: 0
        awaitShown(written)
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
    }
}
