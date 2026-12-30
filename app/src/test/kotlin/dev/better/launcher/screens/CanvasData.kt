package dev.better.launcher.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.PathParser
import dev.better.core.data.apps.AppCategory
import dev.better.core.data.apps.InstalledApp
import dev.better.core.data.settings.IconSource
import dev.better.core.data.settings.ShortcutItem
import dev.better.core.pip.OpenMode
import dev.better.core.shell.ComponentRef
import dev.better.launcher.apps.icons.AppFilter
import dev.better.launcher.apps.icons.IconPackInfo
import dev.better.launcher.apps.icons.IconPacks
import dev.better.launcher.ui.IconLoader
import dev.better.launcher.ui.IconRequest
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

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

/** Обложка с артбордов: два цветных пятна поверх косого градиента. */
object CanvasCover {
    const val SIZE = 600

    val bitmap: Bitmap by lazy {
        val size = SIZE.toFloat()
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        fun fill(shader: Shader) = canvas.drawRect(0f, 0f, size, size, Paint().apply { this.shader = shader })
        val angle = Math.toRadians(150.0)
        val dx = sin(angle).toFloat()
        val dy = -cos(angle).toFloat()
        val half = (abs(size * dx) + abs(size * dy)) / 2
        val center = size / 2
        fill(
            LinearGradient(
                center - dx * half, center - dy * half, center + dx * half, center + dy * half,
                intArrayOf(0xFF3A1C4A.toInt(), 0xFFA03358.toInt(), 0xFF14203F.toInt()),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            ),
        )
        spot(0.78f, 0.70f, 1.0481f, intArrayOf(0xFF5B7BFF.toInt(), 0x005B7BFF), floatArrayOf(0f, 0.46f), ::fill)
        spot(
            0.28f, 0.24f, 1.0469f,
            intArrayOf(0xFFFFD9A0.toInt(), 0xFFFF8A5C.toInt(), 0x00FF8A5C),
            floatArrayOf(0f, 0.18f, 0.42f),
            ::fill,
        )
        out
    }

    private fun spot(x: Float, y: Float, radius: Float, colors: IntArray, stops: FloatArray, fill: (Shader) -> Unit) =
        fill(RadialGradient(x * SIZE, y * SIZE, radius * SIZE, colors, stops, Shader.TileMode.CLAMP))
}
