package dev.better.core.data.vehicle

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.better.core.data.settings.put
import dev.better.core.data.settings.read
import dev.better.core.data.settings.safeData
import dev.better.core.vehicle.dilink5.DrivingLog
import dev.better.core.vehicle.dilink5.DrivingLogStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Суточные итоги на диске. Хранятся только на ГУ и никуда не отправляются. */
internal class DataStoreDrivingLog(private val store: DataStore<Preferences>) : DrivingLogStore {

    override suspend fun load(): DrivingLog = withContext(Dispatchers.Default) {
        store.safeData.first().read(KEY, DrivingLog.serializer()) ?: DrivingLog()
    }

    override suspend fun save(log: DrivingLog) {
        store.edit { withContext(Dispatchers.Default) { it.put(KEY, DrivingLog.serializer(), log) } }
    }

    private companion object {
        val KEY = stringPreferencesKey("driving_log")
    }
}
