package dev.better.core.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Размеры рабочего стола из раздела 2 спецификации. */
@Immutable
data class LayoutConfig(
    val menuWidth: Dp = 72.dp,
    val stockBarHeight: Dp = 64.dp,
    /** Отступ, если штатная верхняя полоса не скрылась. Запасное значение 56 dp. */
    val systemTopReserve: Dp = 0.dp,
    /** Отступ, если штатная нижняя панель перекрывает оболочку. Запасное значение 64 dp. */
    val systemBottomReserve: Dp = 0.dp,
    val gutter: Dp = 12.dp,
    val sidePageWidth: Dp = 384.dp,
)

val LocalLayoutConfig = staticCompositionLocalOf { LayoutConfig() }
