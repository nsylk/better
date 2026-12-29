package dev.better.launcher.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.PathParser
import dev.better.core.data.apps.AppCategory
import dev.better.core.data.apps.InstalledApp
import dev.better.core.data.settings.IconSource
import dev.better.core.data.settings.ShortcutItem
import dev.better.core.design.component.Text
import dev.better.core.design.theme.BetterTheme
import dev.better.core.pip.OpenMode
import dev.better.core.shell.ComponentRef
import dev.better.launcher.apps.icons.AppFilter
import dev.better.launcher.apps.icons.IconPackInfo
import dev.better.launcher.apps.icons.IconPacks
import dev.better.launcher.ui.IconLoader
import dev.better.launcher.ui.IconRequest
import dev.better.launcher.widget.AndroidWidgets
import dev.better.launcher.widget.WidgetChoice
import java.io.File

/** Приложения с артборда «Приложения». Пакеты условные, кроме тех, что попадают в слоты. */
object CanvasApps {
    private class Row(val pkg: String, val label: String, val category: AppCategory, val mode: OpenMode)

    private val rows = listOf(
        Row("ru.dublgis.dgismobile", "2ГИС", AppCategory.MAPS, OpenMode.IN_SLOT),
        Row("ru.yandex.yandexnavi", "Навигатор", AppCategory.MAPS, OpenMode.IN_SLOT),
        Row("com.google.android.apps.youtube.music", "YouTube Music", AppCategory.MUSIC, OpenMode.IN_SLOT),
        Row("ru.yandex.music", "Яндекс Музыка", AppCategory.MUSIC, OpenMode.IN_SLOT),
        Row("org.telegram.messenger", "Telegram", AppCategory.SOCIAL, OpenMode.DILINK_SPLIT),
        Row("canvas.vk", "ВКонтакте", AppCategory.SOCIAL, OpenMode.IN_SLOT),
        Row("canvas.kinopoisk", "Кинопоиск", AppCategory.VIDEO, OpenMode.FULLSCREEN),
        Row("com.google.android.youtube", "YouTube", AppCategory.VIDEO, OpenMode.FULLSCREEN),
        Row("canvas.weather", "Погода", AppCategory.OTHER, OpenMode.IN_SLOT),
        Row("canvas.camera", "Камера", AppCategory.SYSTEM, OpenMode.FULLSCREEN),
        Row("canvas.radio", "Радио", AppCategory.MUSIC, OpenMode.FULLSCREEN),
        Row("canvas.phone", "Телефон", AppCategory.SYSTEM, OpenMode.FULLSCREEN),
        Row("canvas.browser", "Браузер", AppCategory.INTERNET, OpenMode.IN_SLOT),
        Row("canvas.files", "Файлы", AppCategory.SYSTEM, OpenMode.IN_SLOT),
        Row("canvas.settings", "Настройки", AppCategory.SYSTEM, OpenMode.FULLSCREEN),
        Row("canvas.notes", "Заметки", AppCategory.OTHER, OpenMode.IN_SLOT),
        Row("canvas.calendar", "Календарь", AppCategory.OTHER, OpenMode.IN_SLOT),
        Row("canvas.podcasts", "Подкасты", AppCategory.MUSIC, OpenMode.IN_SLOT),
        Row("canvas.books", "Книги", AppCategory.OTHER, OpenMode.IN_SLOT),
        Row("canvas.recorder", "Диктофон", AppCategory.OTHER, OpenMode.IN_SLOT),
        Row("canvas.rutube", "Рутуб", AppCategory.VIDEO, OpenMode.FULLSCREEN),
    )

    private fun component(pkg: String) = ComponentRef(pkg, "$pkg.MainActivity")

    val all = rows.map { InstalledApp(component(it.pkg), it.label, it.category, versionCode = 1) }
    val openModes = rows.associate { it.pkg to it.mode }

    private fun glyph(id: String, pkg: String, label: String, icon: String) =
        ShortcutItem(id, component(pkg), label, IconSource.IconPack(GlyphIcons.PACK, icon), isMonochromeTint = true)

    val shortcuts = listOf(
        glyph("maps", "ru.dublgis.dgismobile", "Карты", "map"),
        glyph("nav", "ru.yandex.yandexnavi", "Навигатор", "route"),
        glyph("phone", "canvas.phone", "Телефон", "phone"),
        glyph("music", "com.google.android.apps.youtube.music", "Музыка", "music"),
        glyph("camera", "canvas.camera", "Камера", "camera"),
        ShortcutItem("2gis", component("ru.dublgis.dgismobile")),
    )
}

/** Набор иконок из файлов дизайнера: настоящих наборов в контейнере нет. */
object GlyphIcons : IconLoader, IconPacks {
    const val PACK = "canvas.pack1"

    private val names = listOf(
        "music", "play", "widget", "data", "bell", "home", "map", "route", "place", "phone", "camera", "image",
        "cloud", "sun", "moon", "bolt", "station", "battery", "car", "key", "search", "palette", "clock", "trip",
        "wifi", "bluetooth", "icon-pack", "terminal",
    )

    override suspend fun installed() = (1..3).map { IconPackInfo("canvas.pack$it", "Набор $it") }

    override suspend fun filter(packageName: String) = AppFilter(
        byComponent = CanvasApps.shortcuts.mapNotNull { item ->
            (item.icon as? IconSource.IconPack)?.let { item.component to it.drawableName }
        }.toMap(),
        drawables = names,
    )

    override fun cached(request: IconRequest, sizePx: Int): ImageBitmap? {
        val name = (request as? IconRequest.Pack)?.drawable ?: return null
        val svg = File(Screens.root, "design/icons/rivian/$name.svg").readText()
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap).apply { scale(sizePx / 24f, sizePx / 24f) }
        Regex("<path [^>]*/>").findAll(svg).forEach { tag ->
            val width = Regex("stroke-width=\"([\\d.]+)\"").find(tag.value)?.groupValues?.get(1)?.toFloat()
            val path = PathParser().parsePathString(Regex(" d=\"([^\"]*)\"").find(tag.value)!!.groupValues[1])
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                style = if (width == null) Paint.Style.FILL else Paint.Style.STROKE
                strokeWidth = width ?: 0f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            canvas.drawPath(path.toPath().asAndroidPath(), paint)
        }
        return bitmap.asImageBitmap()
    }

    override suspend fun load(request: IconRequest, sizePx: Int): ImageBitmap? = cached(request, sizePx)
}

/** Место под виджет, как на артборде `Apps-Widget`. Настоящий виджет на JVM не рисуется. */
object PlaceholderWidgets : AndroidWidgets {
    override fun choices(): List<WidgetChoice> = emptyList()
    override fun label(widgetId: Int): String = "Виджет Android"
    override fun allocate(): Int = 1
    override fun release(widgetId: Int) = Unit
    override fun bind(widgetId: Int, provider: ComponentRef): Boolean = true
    override fun bindRequest(widgetId: Int, provider: ComponentRef): Intent = Intent()
    override fun configureRequest(widgetId: Int): Intent? = null

    @Composable
    override fun Content(widgetId: Int, modifier: Modifier) {
        Box(
            modifier.background(BetterTheme.colors.card, RoundedCornerShape(BetterTheme.radii.card)),
            Alignment.Center,
        ) { Text("Виджет Android", color = BetterTheme.colors.mute) }
    }
}
