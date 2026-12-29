package dev.better.core.pip

import dev.better.core.shell.ComponentRef

/** Приложения, которые попадают в слоты при первом запуске, если установлены. */
object SlotDefaults {
    private val MAPS = listOf("ru.dublgis.dgismobile", "ru.yandex.yandexnavi", "ru.yandex.yandexmaps", "com.waze")
    private val MUSIC = listOf(
        "com.google.android.apps.youtube.music",
        "ru.yandex.music",
        "com.spotify.music",
    )

    /** Заполняет пустые слоты один раз. Слот, который пользователь очистил сам, не трогается. */
    fun seed(config: SlotsConfig, installed: List<ComponentRef>): SlotsConfig {
        if (config.seeded || installed.isEmpty()) return config
        fun pick(packages: List<String>) =
            packages.firstNotNullOfOrNull { pkg -> installed.firstOrNull { it.packageName == pkg } }
        return config.copy(
            a = config.a.copy(app = config.a.app ?: pick(MAPS)),
            b = config.b.copy(app = config.b.app ?: pick(MUSIC)),
            seeded = true,
        )
    }
}
