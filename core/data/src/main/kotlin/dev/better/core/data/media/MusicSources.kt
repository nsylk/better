package dev.better.core.data.media

/** Источник музыкального виджета. Имя показывается как есть. */
data class MusicSource(val packageName: String, val name: String)

/** Новый плеер добавляется сюда, экраны при этом не меняются. Порядок в виджете такой же. */
object MusicSources {
    val all: List<MusicSource> = listOf(
        MusicSource("com.google.android.apps.youtube.music", "YouTube Music"),
        MusicSource("ru.yandex.music", "Яндекс Музыка"),
    )

    operator fun contains(packageName: String): Boolean = all.any { it.packageName == packageName }
}
