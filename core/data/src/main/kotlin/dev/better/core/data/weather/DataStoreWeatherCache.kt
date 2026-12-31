package dev.better.core.data.weather

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.better.core.data.settings.put
import dev.better.core.data.settings.read
import dev.better.core.data.settings.safeData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal class DataStoreWeatherCache(private val store: DataStore<Preferences>) : WeatherCacheStore {

    override suspend fun load(): WeatherCache? = withContext(Dispatchers.Default) {
        store.safeData.first().read(KEY, WeatherCache.serializer())
    }

    override suspend fun save(cache: WeatherCache) {
        store.edit { withContext(Dispatchers.Default) { it.put(KEY, WeatherCache.serializer(), cache) } }
    }

    private companion object {
        val KEY = stringPreferencesKey("weather_cache")
    }
}
