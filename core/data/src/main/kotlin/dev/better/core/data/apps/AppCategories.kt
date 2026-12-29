package dev.better.core.data.apps

import android.content.pm.ApplicationInfo

/** Тип приложения для фильтра. Известные пакеты точнее системной категории: многие её не указывают. */
internal object AppCategories {

    private val KNOWN: Map<String, AppCategory> = buildMap {
        listOf(
            "ru.dublgis.dgismobile", "ru.yandex.yandexnavi", "ru.yandex.yandexmaps",
            "com.google.android.apps.maps", "com.waze",
        ).forEach { put(it, AppCategory.MAPS) }
        listOf(
            "com.google.android.apps.youtube.music", "ru.yandex.music", "com.spotify.music", "com.apple.android.music",
        ).forEach { put(it, AppCategory.MUSIC) }
        listOf("com.google.android.youtube", "com.netflix.mediaclient", "org.videolan.vlc")
            .forEach { put(it, AppCategory.VIDEO) }
        listOf("org.telegram.messenger", "com.whatsapp", "com.viber.voip").forEach { put(it, AppCategory.SOCIAL) }
        listOf("com.android.chrome", "com.yandex.browser", "org.mozilla.firefox")
            .forEach { put(it, AppCategory.INTERNET) }
    }

    fun of(packageName: String, systemCategory: Int, isSystem: Boolean): AppCategory =
        KNOWN[packageName] ?: when (systemCategory) {
            ApplicationInfo.CATEGORY_MAPS -> AppCategory.MAPS
            ApplicationInfo.CATEGORY_AUDIO -> AppCategory.MUSIC
            ApplicationInfo.CATEGORY_VIDEO -> AppCategory.VIDEO
            ApplicationInfo.CATEGORY_SOCIAL -> AppCategory.SOCIAL
            else -> if (isSystem) AppCategory.SYSTEM else AppCategory.OTHER
        }
}
