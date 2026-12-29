package dev.better.core.design.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.better.core.design.component.LocalContentColor
import dev.better.core.design.icon.IconSet

enum class ThemeFamily { RIVIAN, HYPEROS }

/** Что выбрано в разделе «Оформление». Акцент, свечение, размытие и ореол действуют только в Rivian. */
@Immutable
data class ThemeSpec(
    val family: ThemeFamily = ThemeFamily.RIVIAN,
    val isLight: Boolean = false,
    val accent: Accent = Accent.LIME,
    val glowPercent: Int = DEFAULT_GLOW_PERCENT,
    val blur: Boolean = true,
    val slotHalo: Boolean = true,
) {
    companion object {
        const val DEFAULT_GLOW_PERCENT = 60
    }
}

/** Тема целиком. Собирается из [ThemeSpec] чистой функцией, поэтому проверяется тестами без экрана. */
@Immutable
class BetterThemeTokens(
    val spec: ThemeSpec,
    val colors: BetterColors,
    val radii: BetterRadii,
    val effects: BetterEffects,
    val icons: IconSet,
    val type: BetterTypography = BetterTypography(),
) {
    fun with(colors: BetterColors) = BetterThemeTokens(spec, colors, radii, effects, icons, type)

    companion object {
        fun of(spec: ThemeSpec): BetterThemeTokens = when (spec.family) {
            ThemeFamily.RIVIAN -> BetterThemeTokens(
                spec = spec,
                colors = if (spec.isLight) rivianLight(spec.accent) else rivianDark(spec.accent),
                radii = RivianRadii,
                effects = BetterEffects(
                    shadow = if (spec.isLight) {
                        ShadowSpec(20.dp, 48.dp, Color(0xFF14161A).copy(alpha = 0.18f))
                    } else {
                        ShadowSpec(24.dp, 60.dp, Color.Black.copy(alpha = 0.50f))
                    },
                    sheetBlur = if (spec.blur) 36.dp else 0.dp,
                    glow = spec.glowPercent.coerceIn(0, 100) / ThemeSpec.DEFAULT_GLOW_PERCENT.toFloat(),
                    slotHalo = spec.slotHalo,
                ),
                icons = IconSet.Rivian,
            )

            ThemeFamily.HYPEROS -> BetterThemeTokens(
                spec = spec,
                colors = if (spec.isLight) HyperLight else HyperDark,
                radii = HyperRadii,
                effects = BetterEffects(
                    shadow = if (spec.isLight) {
                        ShadowSpec(20.dp, 48.dp, Color(0xFF1E325A).copy(alpha = 0.20f))
                    } else {
                        ShadowSpec(24.dp, 60.dp, Color.Black.copy(alpha = 0.55f))
                    },
                    sheetBlur = 0.dp,
                    glow = 0f,
                    slotHalo = false,
                ),
                icons = IconSet.Hyper,
            )
        }
    }
}

private val LocalThemeTokens = staticCompositionLocalOf { BetterThemeTokens.of(ThemeSpec()) }

object BetterTheme {
    val tokens: BetterThemeTokens
        @Composable @ReadOnlyComposable get() = LocalThemeTokens.current
    val colors: BetterColors
        @Composable @ReadOnlyComposable get() = LocalThemeTokens.current.colors
    val type: BetterTypography
        @Composable @ReadOnlyComposable get() = LocalThemeTokens.current.type
    val radii: BetterRadii
        @Composable @ReadOnlyComposable get() = LocalThemeTokens.current.radii
    val effects: BetterEffects
        @Composable @ReadOnlyComposable get() = LocalThemeTokens.current.effects
    val icons: IconSet
        @Composable @ReadOnlyComposable get() = LocalThemeTokens.current.icons
    val family: ThemeFamily
        @Composable @ReadOnlyComposable get() = LocalThemeTokens.current.spec.family
}

@Composable
fun BetterTheme(spec: ThemeSpec, content: @Composable () -> Unit) {
    val tokens = remember(spec) { BetterThemeTokens.of(spec) }
    ProvideTokens(tokens, content)
}

/** Содержимое, посчитанное по устаревшим данным: тот же экран приглушёнными цветами. */
@Composable
fun MutedWhen(stale: Boolean, content: @Composable () -> Unit) {
    val tokens = BetterTheme.tokens
    ProvideTokens(if (stale) remember(tokens) { tokens.with(tokens.colors.muted()) } else tokens, content)
}

@Composable
private fun ProvideTokens(tokens: BetterThemeTokens, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalThemeTokens provides tokens,
        LocalContentColor provides tokens.colors.ink,
        content = content,
    )
}
