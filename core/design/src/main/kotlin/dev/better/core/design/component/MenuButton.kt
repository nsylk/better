package dev.better.core.design.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.better.core.design.effect.softShadow
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterTheme

enum class MenuBadge {
    /** Зелёная точка: есть свободная станция. */
    AVAILABLE,

    /** Восклицательный знак: машина требует внимания. */
    WARNING,
}

/**
 * Кнопка меню: видимая часть 56 × 56 dp, зона нажатия шире. Зону задаёт [modifier],
 * кнопка рисуется в её центре.
 */
@Composable
fun MenuButton(
    icon: BetterIcon,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Поля зоны вокруг капсулы: к краю экрана и к слоту. */
    zone: PaddingValues = PaddingValues(),
    /** Включено: тумблер сети. */
    active: Boolean = false,
    /** Открыта страница этого раздела. */
    opened: Boolean = false,
    /** Выключено или данных нет: иконка приглушена, кнопка остаётся живой. */
    dimmed: Boolean = false,
    pending: Boolean = false,
    badge: MenuBadge? = null,
    enabled: Boolean = true,
) {
    val colors = BetterTheme.colors
    val shape = RoundedCornerShape(BetterTheme.radii.button)
    val interaction = rememberInteraction()
    val glow = if (active && !colors.isLight) (0.47f * BetterTheme.effects.glow).coerceAtMost(1f) else 0f
    Box(
        modifier.press(interaction, onClick, enabled).semantics { contentDescription = label }.padding(zone),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .softShadow(shape, 20.dp, colors.accent.copy(alpha = glow))
                    .pressEffect(interaction, shape)
                    .background(if (active) colors.selected else colors.control, shape)
                    .then(if (opened) Modifier.border(3.dp, colors.selected, shape) else Modifier)
                    .size(56.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    size = 28.dp,
                    tint = when {
                        active -> colors.onSelected
                        dimmed -> colors.mute
                        else -> colors.ink
                    },
                )
                if (pending) Spinner(size = 56.dp, strokeWidth = 3.dp)
            }
            when (badge) {
                MenuBadge.AVAILABLE -> Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-2).dp, y = 2.dp)
                        .background(colors.badgeOutline, CircleShape)
                        .size(18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(12.dp).background(colors.ok, CircleShape))
                }

                MenuBadge.WARNING -> Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 5.dp, y = (-5).dp)
                        .background(colors.badgeOutline, CircleShape)
                        .size(28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(22.dp).background(colors.warn, CircleShape), Alignment.Center) {
                        Text(
                            "!",
                            style = BetterTheme.type.caption.copy(
                                fontSize = 16.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = colors.onWarn,
                        )
                    }
                }

                null -> Unit
            }
        }
    }
}
