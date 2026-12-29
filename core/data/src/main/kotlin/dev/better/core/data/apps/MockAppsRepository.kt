package dev.better.core.data.apps

import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Список с макета «Выбор приложения». Имена классов условные, запустить эти приложения нельзя. */
class MockAppsRepository : InstalledAppsRepository {

    override val apps: StateFlow<List<InstalledApp>?> = MutableStateFlow(SAMPLE)

    override fun launch(component: ComponentRef): Boolean = false

    companion object {
        private fun app(pkg: String, label: String, category: AppCategory) =
            InstalledApp(ComponentRef(pkg, "$pkg.MainActivity"), label, category, versionCode = 1)

        val SAMPLE = listOf(
            app("ru.dublgis.dgismobile", "2ГИС", AppCategory.MAPS),
            app("org.telegram.messenger", "Telegram", AppCategory.SOCIAL),
            app("com.google.android.youtube", "YouTube", AppCategory.VIDEO),
            app("com.google.android.apps.youtube.music", "YouTube Music", AppCategory.MUSIC),
            app("com.android.chrome", "Браузер", AppCategory.INTERNET),
            app("com.byd.camera", "Камера", AppCategory.SYSTEM),
            app("ru.yandex.music", "Яндекс Музыка", AppCategory.MUSIC),
            app("ru.yandex.yandexnavi", "Яндекс Навигатор", AppCategory.MAPS),
        )
    }
}
