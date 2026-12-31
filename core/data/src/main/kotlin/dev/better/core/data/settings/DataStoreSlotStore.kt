package dev.better.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.better.core.pip.SlotStore
import dev.better.core.pip.SlotsConfig
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Настройки слотов. Пишет только контроллер слотов, поэтому ключ отделён от остальных настроек. */
class DataStoreSlotStore(
    private val store: DataStore<Preferences>,
    private val parsing: CoroutineDispatcher = Dispatchers.Default,
) : SlotStore {

    override val config: Flow<SlotsConfig> = store.safeData
        .distinctUntilChangedBy { it[SLOTS] }
        .map { it.slots() }
        .distinctUntilChanged()
        .flowOn(parsing)

    override suspend fun update(transform: (SlotsConfig) -> SlotsConfig) {
        store.edit { prefs ->
            val changed = transform(withContext(parsing) { prefs.slots() })
            withContext(parsing) { prefs.put(SLOTS, SlotsConfig.serializer(), changed) }
        }
    }

    internal fun parse(saved: Preferences): SlotsConfig = saved.slots()

    private fun Preferences.slots(): SlotsConfig = read(SLOTS, SlotsConfig.serializer()) ?: SlotsConfig()

    private companion object {
        val SLOTS = stringPreferencesKey("slots")
    }
}
