package dev.better.core.data.settings

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.IOException

private val JSON = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
}

/** Ошибка чтения файла не роняет лаунчер: он стартует со значениями по умолчанию. */
internal val DataStore<Preferences>.safeData: Flow<Preferences>
    get() = data.catch { error ->
        if (error !is IOException) throw error
        logReset("файл настроек", error)
        emit(emptyPreferences())
    }

internal fun <T> MutablePreferences.put(key: Preferences.Key<String>, serializer: KSerializer<T>, value: T) {
    this[key] = JSON.encodeToString(serializer, value)
}

/** `null`, если раздела ещё нет или он повреждён. */
internal fun <T> Preferences.read(key: Preferences.Key<String>, serializer: KSerializer<T>): T? {
    val raw = this[key] ?: return null
    return runCatching { JSON.decodeFromString(serializer, raw) }
        .onFailure { logReset(key.name, it) }
        .getOrNull()
}

private fun logReset(what: String, error: Throwable) {
    Log.w("BetterSettings", "Сброшено к значениям по умолчанию: $what", error)
}
