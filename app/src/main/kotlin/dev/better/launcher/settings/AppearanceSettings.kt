package dev.better.launcher.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.better.core.data.settings.AccentColor
import dev.better.core.data.settings.AppearanceSettings
import dev.better.core.data.settings.MenuSide
import dev.better.core.data.settings.ShellTheme
import dev.better.core.data.settings.ThemeVariant
import dev.better.core.design.component.PercentSlider
import dev.better.core.design.component.Segmented
import dev.better.core.design.component.Switch
import dev.better.core.design.component.Text
import dev.better.core.design.component.bottomLine
import dev.better.core.design.component.press
import dev.better.core.design.component.pressEffect
import dev.better.core.design.component.rememberInteraction
import dev.better.core.design.component.selectedBorder
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.Accent
import dev.better.core.design.theme.BetterTheme
import dev.better.core.design.theme.BetterThemeTokens
import dev.better.core.design.theme.CssGradient
import dev.better.core.design.theme.ThemeFamily
import dev.better.core.design.theme.ThemeSpec
import dev.better.launcher.R
import dev.better.launcher.ui.percentText

@Composable
fun ColumnScope.AppearanceSection(look: AppearanceSettings, onChange: ((AppearanceSettings) -> AppearanceSettings) -> Unit) {
    val isRivian = look.theme == ShellTheme.RIVIAN
    SettingsBody {
        ThemeCards(look.theme) { theme -> onChange { it.copy(theme = theme) } }
        RowsCard {
            if (isRivian) Palette(look.accent) { accent -> onChange { it.copy(accent = accent) } }
            SettingRow(stringResource(R.string.theme_variant)) {
                Segmented(
                    ThemeVariant.entries,
                    look.variant,
                    { variant -> onChange { it.copy(variant = variant) } },
                    stringResource(R.string.theme_variant),
                    Modifier.width(CONTROL_WIDTH),
                ) {
                    stringResource(
                        when (it) {
                            ThemeVariant.AUTO -> R.string.theme_auto
                            ThemeVariant.DARK -> R.string.theme_dark
                            ThemeVariant.LIGHT -> R.string.theme_light
                        },
                    )
                }
            }
            PairRow(last = !isRivian) {
                Half(stringResource(R.string.menu_side)) {
                    Segmented(
                        MenuSide.entries,
                        look.menuSide,
                        { side -> onChange { it.copy(menuSide = side) } },
                        stringResource(R.string.menu_side),
                        Modifier.width(212.dp),
                    ) { stringResource(if (it == MenuSide.LEFT) R.string.side_left else R.string.side_right) }
                }
                Half(stringResource(R.string.time_format)) {
                    Segmented(
                        listOf(true, false),
                        look.use24HourClock,
                        { use24 -> onChange { it.copy(use24HourClock = use24) } },
                        stringResource(R.string.time_format),
                        Modifier.width(180.dp),
                    ) { stringResource(if (it) R.string.time_24 else R.string.time_12) }
                }
            }
            if (isRivian) RivianEffects(look, onChange)
        }
    }
}

private val CONTROL_WIDTH = 496.dp

@Composable
private fun RivianEffects(look: AppearanceSettings, onChange: ((AppearanceSettings) -> AppearanceSettings) -> Unit) {
    val glow = stringResource(R.string.glow)
    SettingRow(glow) {
        Row(Modifier.width(CONTROL_WIDTH), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            PercentSlider(look.glowPercent, { percent -> onChange { it.copy(glowPercent = percent) } }, glow, Modifier.weight(1f))
            Text(percentText(look.glowPercent), Modifier.width(64.dp), BetterTheme.type.strong, align = TextAlign.End)
        }
    }
    PairRow(last = true) {
        val blur = stringResource(R.string.blur)
        val setBlur = { on: Boolean -> onChange { it.copy(backgroundBlur = on) } }
        Half(blur, Modifier.wholeRowSwitch(look.backgroundBlur, true, setBlur)) {
            Switch(look.backgroundBlur, setBlur, blur)
        }
        val halo = stringResource(R.string.slot_halo)
        val setHalo = { on: Boolean -> onChange { it.copy(slotHalo = on) } }
        Half(halo, Modifier.wholeRowSwitch(look.slotHalo, true, setHalo)) { Switch(look.slotHalo, setHalo, halo) }
    }
}

@Composable
private fun Palette(selected: AccentColor, onSelect: (AccentColor) -> Unit) {
    val colors = BetterTheme.colors
    val names = stringArrayResource(R.array.accent_names)
    Row(
        Modifier.fillMaxWidth().height(80.dp).bottomLine(colors.line),
        Arrangement.SpaceBetween,
        Alignment.CenterVertically,
    ) {
        AccentColor.entries.forEach { accent ->
            val isSelected = accent == selected
            val interaction = rememberInteraction()
            Box(
                Modifier
                    .press(interaction, { onSelect(accent) }, role = Role.RadioButton)
                    .semantics {
                        this.selected = isSelected
                        contentDescription = names[accent.ordinal]
                    }
                    .pressEffect(interaction, CircleShape)
                    .then(if (isSelected) Modifier.border(3.dp, colors.ink, CircleShape) else Modifier)
                    .size(56.dp),
                Alignment.Center,
            ) {
                Box(
                    Modifier
                        .background(Accent.valueOf(accent.name).fill, CircleShape)
                        // Белый кружок без контура теряется в светлой теме.
                        .then(if (accent == AccentColor.WHITE) Modifier.border(1.dp, colors.line, CircleShape) else Modifier)
                        .size(40.dp),
                )
            }
        }
    }
}

/** Выбор темы. [large] — размер для мастера первого запуска. */
@Composable
fun ThemeCards(selected: ShellTheme, large: Boolean = false, onSelect: (ShellTheme) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        ThemeCard(ThemeFamily.RIVIAN, R.string.theme_rivian, selected == ShellTheme.RIVIAN, large) {
            onSelect(ShellTheme.RIVIAN)
        }
        ThemeCard(ThemeFamily.HYPEROS, R.string.theme_hyperos, selected == ShellTheme.HYPEROS, large) {
            onSelect(ShellTheme.HYPEROS)
        }
    }
}

@Composable
private fun RowScope.ThemeCard(
    family: ThemeFamily,
    name: Int,
    isSelected: Boolean,
    large: Boolean,
    onClick: () -> Unit,
) {
    val colors = BetterTheme.colors
    val radius = BetterTheme.radii.card
    val shape = RoundedCornerShape(radius)
    val interaction = rememberInteraction()
    Column(
        Modifier
            .weight(1f)
            .press(interaction, onClick, role = Role.RadioButton)
            .semantics { selected = isSelected }
            .pressEffect(interaction, shape)
            .background(colors.card, shape)
            .selectedBorder(isSelected, radius)
            .padding(if (large) 14.dp else 12.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        ThemeMiniature(family, colors.isLight, height = if (large) 124.dp else 92.dp)
        Row(
            Modifier.fillMaxWidth().height(if (large) 28.dp else 32.dp).padding(horizontal = 4.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically,
        ) {
            Text(stringResource(name), style = BetterTheme.type.strong)
            if (isSelected && large) {
                Icon(BetterIcon.CHECK, size = 26.dp)
            } else if (isSelected) {
                Box(Modifier.background(colors.selected, CircleShape).size(32.dp), Alignment.Center) {
                    Icon(BetterIcon.CHECK, size = 22.dp, tint = colors.onSelected)
                }
            }
        }
    }
}

/** Уменьшенный рабочий стол в своей палитре: не зависит от текущей темы. */
@Composable
private fun ThemeMiniature(family: ThemeFamily, isLight: Boolean, height: Dp) {
    val theme = BetterThemeTokens.of(ThemeSpec(family, isLight)).colors
    val isRivian = family == ThemeFamily.RIVIAN
    val pill = RoundedCornerShape(if (isRivian) 9.dp else 6.dp)
    val window = RoundedCornerShape(if (isRivian) 12.dp else 14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(16.dp))
            .background(theme.background)
            .drawBehind {
                if (!isRivian) return@drawBehind
                val center = Offset(25.dp.toPx(), 35.dp.toPx())
                val radius = 80.dp.toPx()
                val glow = listOf(theme.accent.copy(alpha = 0.42f), theme.accent.copy(alpha = 0.2f), Color.Transparent)
                drawCircle(Brush.radialGradient(glow, center, radius), radius, center)
            }
            .padding(8.dp),
        Arrangement.spacedBy(6.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.background(theme.menu.brush, pill).size(18.dp, 34.dp))
            repeat(2) { Box(Modifier.requiredSize(18.dp).background(theme.selected, pill)) }
        }
        Box(Modifier.width(74.dp).fillMaxHeight().background(PLAYER, window))
        Box(Modifier.weight(1f).fillMaxHeight().background(MAP, window))
    }
}

private val PLAYER = CssGradient(160.0, 0f to Color(0xFF3B1030), 0.55f to Color(0xFFB0338A), 1f to Color(0xFFD7C21C))
private val MAP = Color(0xFF232C40)
