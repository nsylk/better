package dev.better.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.better.core.data.apps.AppCategory
import dev.better.core.data.apps.InstalledApp
import dev.better.core.design.component.LetterTile
import dev.better.core.design.theme.BetterTheme
import dev.better.core.shell.ComponentRef

/** Приложения по компоненту: слоты знают только компонент, а показать нужно имя и иконку. */
@Immutable
class AppCatalog(apps: List<InstalledApp>) {
    private val byComponent = apps.associateBy { it.component }
    private val byPackage = apps.associateBy { it.component.packageName }

    fun find(component: ComponentRef): InstalledApp? =
        byComponent[component] ?: byPackage[component.packageName]

    /** Удалённое приложение остаётся в настройках слота: вместо имени показывается пакет. */
    fun label(component: ComponentRef): String = find(component)?.label ?: component.packageName

    fun isPlayer(component: ComponentRef): Boolean = find(component)?.category == AppCategory.MUSIC
}

val LocalAppCatalog = staticCompositionLocalOf { AppCatalog(emptyList()) }

/** Загрузка системных иконок. Вызывается вне главного потока. */
fun interface AppIconLoader {
    suspend fun load(app: InstalledApp, sizePx: Int): ImageBitmap?

    companion object {
        /** Превью и тесты: вместо иконок плитки с буквами. */
        val None = AppIconLoader { _, _ -> null }
    }
}

val LocalAppIconLoader = staticCompositionLocalOf { AppIconLoader.None }

/** Системная иконка приложения или плитка с первой буквой, пока иконки нет. */
@Composable
fun AppIcon(component: ComponentRef, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    val catalog = LocalAppCatalog.current
    val loader = LocalAppIconLoader.current
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val app = catalog.find(component)
    val icon by produceState<ImageBitmap?>(null, app, sizePx, loader) {
        value = app?.let { loader.load(it, sizePx) }
    }
    when (val bitmap = icon) {
        null -> LetterTile(
            letter = catalog.label(component).take(1).uppercase(),
            tone = component.packageName.hashCode(),
            modifier = modifier,
            size = size,
        )

        else -> Image(
            bitmap,
            contentDescription = null,
            modifier = modifier.size(size).clip(RoundedCornerShape(size * BetterTheme.radii.tileFraction)),
            contentScale = ContentScale.Fit,
        )
    }
}
