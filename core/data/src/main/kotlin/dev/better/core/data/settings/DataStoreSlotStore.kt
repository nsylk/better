package dev.better.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.better.core.pip.SlotStore
import dev.better.core.pip.SlotsConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Настройки слотов. Пишет только контроллер слотов, поэтому ключ отделён от остальных настроек. */
class DataStoreSlotStore(private val store: DataStore<Preferences>) : SlotStore {

    override val config: Flow<SlotsConfig> = store.safeData.map { it.slots() }.distinctUntilChanged()

    override suspend fun update(transform: (SlotsConfig) -> SlotsConfig) {
        store.edit { it.put(SLOTS, SlotsConfig.serializer(), transform(it.slots())) }
    }

    private fun Preferences.slots(): SlotsConfig = read(SLOTS, SlotsConfig.serializer()) ?: SlotsConfig()

    private companion object {
        val SLOTS = stringPreferencesKey("slots")
    }
}
