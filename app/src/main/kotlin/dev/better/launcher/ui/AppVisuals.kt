package dev.better.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.better.core.data.apps.AppCategory
import dev.better.core.data.apps.InstalledApp
import dev.better.core.data.settings.IconSource
import dev.better.core.data.settings.ShortcutItem
import dev.better.core.design.component.LetterTile
import dev.better.core.design.theme.BetterTheme
import dev.better.core.shell.ComponentRef

/**
 * Приложения по компоненту: слоты знают только компонент, а показать нужно имя и иконку.
 *
 * @param isComplete в [apps] все установленные. Сразу после запуска известны только приложения слотов и плееры:
 * остальные не удалены, о них просто ещё не спрашивали
 */
@Immutable
class AppCatalog(
    private val apps: List<InstalledApp>?,
    private val removedLabel: String = "",
    private val isComplete: Boolean = apps != null,
) {
    private val byComponent = apps.orEmpty().associateBy { it.component }
    private val byPackage = apps.orEmpty().associateBy { it.component.packageName }

    fun find(component: ComponentRef): InstalledApp? =
        byComponent[component] ?: byPackage[component.packageName]

    /** Удалённое приложение остаётся в настройках слота. Имя пакета владельцу ничего не говорит и не показывается. */
    fun label(component: ComponentRef): String =
        find(component)?.label ?: if (isComplete) removedLabel else ""

    /**
     * Ярлыки установленных приложений. Записи остальных хранятся: приложение вернётся — ярлык встанет на место.
     * По неполному списку их не показать: часть пропала бы, и перетаскивание перепутало бы порядок.
     */
    fun installed(shortcuts: List<ShortcutItem>): List<ShortcutItem> =
        if (isComplete) shortcuts.filter { find(it.component) != null } else emptyList()

    fun isPlayer(component: ComponentRef): Boolean = find(component)?.category == AppCategory.MUSIC
}

val LocalAppCatalog = compositionLocalOf { AppCatalog(null) }

/** Какую картинку загрузить. Равные запросы дают одну запись в кеше. */
sealed interface IconRequest {
    /** Версия в ключе: после обновления приложения иконка перечитывается. */
    data class System(val component: ComponentRef, val versionCode: Long) : IconRequest
    data class Pack(val packageName: String, val drawable: String) : IconRequest
    data class File(val path: String) : IconRequest
}

interface IconLoader {
    /** Картинка из памяти, если она там есть: список не мигает буквами при прокрутке. */
    fun cached(request: IconRequest, sizePx: Int): ImageBitmap?

    suspend fun load(request: IconRequest, sizePx: Int): ImageBitmap?

    /** Превью и тесты: вместо иконок плитки с буквами. */
    object None : IconLoader {
        override fun cached(request: IconRequest, sizePx: Int): ImageBitmap? = null
        override suspend fun load(request: IconRequest, sizePx: Int): ImageBitmap? = null
    }
}

val LocalIconLoader = staticCompositionLocalOf<IconLoader> { IconLoader.None }

@Composable
fun rememberIcon(request: IconRequest?, size: Dp): ImageBitmap? {
    val loader = LocalIconLoader.current
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val cached = remember(request, sizePx, loader) { request?.let { loader.cached(it, sizePx) } }
    val loaded by produceState(cached, request, sizePx, loader) {
        value = cached ?: request?.let { loader.load(it, sizePx) }
    }
    return cached ?: loaded
}

/** Системная иконка приложения или плитка с первой буквой, пока иконки нет. */
@Composable
fun AppIcon(component: ComponentRef, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    val catalog = LocalAppCatalog.current
    val request = remember(component, catalog) {
        catalog.find(component)?.let { IconRequest.System(it.component, it.versionCode) }
    }
    IconOrLetter(rememberIcon(request, size), catalog.label(component), component, modifier, size)
}

@Composable
private fun IconOrLetter(icon: ImageBitmap?, label: String, component: ComponentRef, modifier: Modifier, size: Dp) {
    if (icon == null) {
        LetterTile(label.take(1).uppercase(), component.packageName.hashCode(), modifier, size)
    } else {
        Image(
            icon,
            contentDescription = null,
            modifier = modifier.size(size).clip(RoundedCornerShape(size * BetterTheme.radii.tileFraction)),
            contentScale = ContentScale.Fit,
        )
    }
}

/** Доля плитки, которую занимает одноцветный глиф. */
private const val GLYPH_SHARE = 0.52f

/**
 * Иконка ярлыка: системная, своя картинка или из набора. Одноцветная рисуется цветом текста
 * на нейтральной плитке, как иконки самой оболочки.
 */
@Composable
fun ShortcutIcon(shortcut: ShortcutItem, modifier: Modifier = Modifier, size: Dp = 72.dp) {
    val request = shortcut.icon.request()
    if (request == null) {
        AppIcon(shortcut.component, modifier, size)
        return
    }
    val glyphSize = if (shortcut.isMonochromeTint) size * GLYPH_SHARE else size
    val icon = rememberIcon(request, glyphSize)
    when {
        // Набор удалён или файл потерян: лучше системная иконка, чем пустое место.
        icon == null -> AppIcon(shortcut.component, modifier, size)
        shortcut.isMonochromeTint -> Box(
            modifier
                .background(BetterTheme.colors.control, RoundedCornerShape(size * BetterTheme.radii.tileFraction))
                .size(size),
            contentAlignment = Alignment.Center,
        ) {
            Image(icon, null, Modifier.size(glyphSize), colorFilter = ColorFilter.tint(BetterTheme.colors.ink))
        }

        // Рисунок с прозрачным фоном уже имеет свою форму, а фотографии её даёт плитка.
        shortcut.icon is IconSource.LocalFile -> {
            val isOpaque = remember(icon) { icon.isOpaque() }
            val shape = if (isOpaque) RoundedCornerShape(size * BetterTheme.radii.tileFraction) else RectangleShape
            Image(
                icon,
                contentDescription = null,
                modifier = modifier.size(size).clip(shape),
                contentScale = if (isOpaque) ContentScale.Crop else ContentScale.Fit,
            )
        }

        else -> Image(
            icon,
            contentDescription = null,
            modifier = modifier.size(size).clip(RoundedCornerShape(size * BetterTheme.radii.tileFraction)),
            contentScale = ContentScale.Fit,
        )
    }
}

/** Ни одной прозрачной точки. Признак самого файла не годится: PNG с фотографией тоже хранит прозрачность. */
internal fun ImageBitmap.isOpaque(): Boolean {
    val pixels = IntArray(width * height)
    readPixels(pixels)
    return pixels.none { it ushr 24 < OPAQUE_ALPHA }
}

private const val OPAQUE_ALPHA = 250

fun IconSource.request(): IconRequest? = when (this) {
    IconSource.SystemDefault -> null
    is IconSource.LocalFile -> IconRequest.File(path)
    is IconSource.IconPack -> IconRequest.Pack(packPkg, drawableName)
}

@Composable
fun shortcutLabel(shortcut: ShortcutItem): String =
    shortcut.customLabel ?: LocalAppCatalog.current.label(shortcut.component)
