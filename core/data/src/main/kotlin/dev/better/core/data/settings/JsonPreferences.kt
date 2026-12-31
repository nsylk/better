package dev.better.core.data.settings

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.PreferencesSerializer
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import okio.buffer
import okio.source

private val JSON = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
}

/**
 * Одно чтение при старте процесса, когда записей ещё нет, прямо в вызвавшем потоке. Ошибка — значения по умолчанию.
 *
 * Через DataStore главный поток ждал бы фоновых, а у них приоритет ниже: сразу после включения машины
 * чтение нескольких килобайт занимало секунды.
 */
internal fun readPreferencesNow(file: File): Preferences = try {
    if (file.exists()) runBlocking { file.source().buffer().use { PreferencesSerializer.readFrom(it) } } else emptyPreferences()
} catch (error: IOException) {
    logReset("файл настроек", error)
    emptyPreferences()
}

/**
 * Содержимое файла и все его перемены. Ошибка чтения не роняет лаунчер: он стартует со значениями по умолчанию.
 *
 * DataStore 1.1.7 теряет значение, если подписаться во время записи: номер версии уже новый, а файл ещё старый,
 * и настоящее новое значение отбрасывается как виденное. Поэтому первое чтение перепроверяется в очереди записей,
 * где та запись уже закончена. Новые перемены до конца проверки ждут, порядок не нарушается.
 */
internal val DataStore<Preferences>.safeData: Flow<Preferences>
    get() = flow {
        var isFirst = true
        data.collect { value ->
            emit(value)
            if (isFirst) {
                isFirst = false
                val settled = updateData { it }
                if (settled != value) emit(settled)
            }
        }
    }.catch { error ->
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
