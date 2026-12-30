package dev.better.launcher.shell

import android.content.Context
import androidx.core.content.edit
import dev.better.core.vehicle.model.DayNight

/**
 * Последнее известное значение дня и ночи. При обрыве связи с машиной тема держится на нём:
 * иначе ночью тёмный экран вдруг становился бы белым.
 */
interface DayNightMemory {
    /** `null`, пока машина не сообщила ни разу. */
    var last: DayNight?

    class InMemory(override var last: DayNight? = null) : DayNightMemory
}

/** Читается до первого кадра, поэтому лежит отдельно от остальных настроек и без задержки. */
class StoredDayNightMemory(context: Context) : DayNightMemory {
    private val store = context.getSharedPreferences("day-night", Context.MODE_PRIVATE)

    override var last: DayNight?
        get() = store.getString(KEY, null)?.let { name -> DayNight.entries.firstOrNull { it.name == name } }
        set(value) = store.edit { putString(KEY, value?.name) }

    private companion object {
        const val KEY = "last"
    }
}
