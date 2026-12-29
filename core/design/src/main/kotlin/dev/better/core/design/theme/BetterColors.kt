package dev.better.core.design.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Цвета темы. В скобках — ключ в `design/tokens.json`. */
@Immutable
data class BetterColors(
    val isLight: Boolean,
    /** Фон оболочки (`bg`). */
    val background: Color,
    /** Основной текст и иконки (`ink`). */
    val ink: Color,
    /** Второстепенный текст (`mute`). */
    val mute: Color,
    /** Капсулы меню (`menu`). */
    val menu: SurfaceFill,
    val menuBorder: Color,
    /** Боковая страница и состояния слота (`sheet`). */
    val sheet: SurfaceFill,
    val sheetBorder: Color,
    /** Настройки и приложения на всю область (`panel`). */
    val panel: SurfaceFill,
    /** Цвет листа, под которым нет размытого снимка. `null`, если лист и так непрозрачный. */
    val sheetOpaque: Color?,
    /** Плавающие контролы поверх чужого окна. Непрозрачные: живое размытие под ними невозможно. */
    val floating: SurfaceFill,
    /** Непрозрачное меню поверх панели. */
    val popup: Color,
    /** Карточка на странице (`card`). */
    val card: Color,
    /** Кнопка и фон переключателя (`ctl`). */
    val control: Color,
    /** Разделители (`line`). */
    val line: Color,
    /** Акцент: кольцо, полоса заряда, свечение (`acc`). */
    val accent: Color,
    /** Акцент для линий и текста (`acc_ink`). */
    val accentInk: Color,
    /** Главная кнопка: акцент, кроме белого акцента в светлой теме (`cta_light`). */
    val primary: Color,
    val onPrimary: Color,
    /** Включённый переключатель и открытый раздел (`on_fill`, `on_ink`). */
    val selected: Color,
    val onSelected: Color,
    val warn: Color,
    val onWarn: Color,
    val warnInk: Color,
    val danger: Color,
    val ok: Color,
    val okInk: Color,
    /** Подложка кольца и полосы заряда. В светлой Rivian чёрная: на белом лайм не читается. */
    val gaugeTrack: Color,
    /** Обводка значка на кнопке меню. */
    val badgeOutline: Color,
    /** Обводка метки на полосе заряда. */
    val markerOutline: Color,
) {
    /** Непрозрачный лист: состояния слота и страница без размытого снимка под ней. */
    val solidSheet: SurfaceFill get() = sheetOpaque?.let { SurfaceFill(it) } ?: sheet

    /**
     * Те же цвета для устаревших данных: содержимое цветом [mute], а не прозрачностью,
     * иначе теряется контраст.
     */
    fun muted(): BetterColors = copy(ink = mute, ok = mute, selected = mute, accentInk = mute)
}

internal fun rivianDark(accent: Accent) = BetterColors(
    isLight = false,
    background = Color(0xFF08090A),
    ink = Color(0xFFF5F6F7),
    mute = Color(0xFFB9BCC2),
    menu = SurfaceFill(white(0.09f)),
    menuBorder = white(0.13f),
    sheet = SurfaceFill(Color(0xFF111215).copy(alpha = 0.85f)),
    sheetBorder = white(0.12f),
    panel = SurfaceFill(Color(0xFF111215).copy(alpha = 0.90f)),
    sheetOpaque = Color(0xFF151619),
    floating = SurfaceFill(Color(0xFF151619)),
    popup = Color(0xFF24262B),
    card = white(0.07f),
    control = white(0.13f),
    line = white(0.12f),
    accent = accent.fill,
    accentInk = accent.fill,
    primary = accent.fill,
    onPrimary = Accent.OnFill,
    selected = accent.fill,
    onSelected = Accent.OnFill,
    warn = WARN_DARK,
    onWarn = ON_WARN_DARK,
    warnInk = WARN_INK_DARK,
    danger = DANGER_DARK,
    ok = OK_DARK,
    okInk = OK_INK_DARK,
    gaugeTrack = white(0.13f),
    badgeOutline = Color(0xFF1A1D23),
    markerOutline = Color(0xFF15171B),
)

internal fun rivianLight(accent: Accent): BetterColors {
    val ink = Color(0xFF14161A)
    return BetterColors(
        isLight = true,
        background = Color(0xFFE6E7E1),
        ink = ink,
        mute = Color(0xFF4A4E55),
        menu = SurfaceFill(white(0.74f)),
        menuBorder = white(0.92f),
        sheet = SurfaceFill(Color(0xFFF6F7F2).copy(alpha = 0.90f)),
        sheetBorder = white(0.90f),
        panel = SurfaceFill(Color(0xFFF6F7F2).copy(alpha = 0.92f)),
        sheetOpaque = Color(0xFFF3F4EF),
        floating = SurfaceFill(Color(0xFFF3F4EF)),
        popup = Color.White,
        card = ink.copy(alpha = 0.055f),
        control = ink.copy(alpha = 0.085f),
        line = ink.copy(alpha = 0.13f),
        accent = accent.fill,
        accentInk = accent.inkOnLight,
        primary = if (accent == Accent.WHITE) ink else accent.fill,
        onPrimary = if (accent == Accent.WHITE) Color.White else Accent.OnFill,
        selected = ink,
        onSelected = accent.fill,
        warn = WARN_LIGHT,
        onWarn = Color.White,
        warnInk = WARN_INK_LIGHT,
        danger = DANGER_LIGHT,
        ok = OK_LIGHT,
        okInk = OK_INK_LIGHT,
        gaugeTrack = ink,
        badgeOutline = Color.White,
        markerOutline = Color(0xFFF1F2ED),
    )
}

internal val HyperDark = BetterColors(
    isLight = false,
    background = Color(0xFF05070B),
    ink = Color.White,
    mute = Color(0xFFA9B4C8),
    menu = SurfaceFill(Color(0xFF242C3E), Color(0xFF151A26)),
    menuBorder = white(0.08f),
    sheet = SurfaceFill(Color(0xFF262F43), Color(0xFF131824)),
    sheetBorder = white(0.08f),
    panel = SurfaceFill(Color(0xFF222A3C), Color(0xFF11151F)),
    sheetOpaque = null,
    floating = SurfaceFill(Color(0xFF242C3E), Color(0xFF151A26)),
    popup = Color(0xFF2A344B),
    card = Color(0xFF96B2E6).copy(alpha = 0.10f),
    control = Color(0xFFA0B9EB).copy(alpha = 0.16f),
    line = Color(0xFFAAC3F0).copy(alpha = 0.14f),
    accent = Color(0xFF2E70EB),
    accentInk = Color(0xFF85B1FF),
    primary = Color(0xFF2E70EB),
    onPrimary = Color.White,
    selected = Color(0xFF2E70EB),
    onSelected = Color.White,
    warn = WARN_DARK,
    onWarn = ON_WARN_DARK,
    warnInk = WARN_INK_DARK,
    danger = DANGER_DARK,
    ok = OK_DARK,
    okInk = OK_INK_DARK,
    gaugeTrack = Color(0xFFA0B9EB).copy(alpha = 0.16f),
    badgeOutline = Color(0xFF1A1D23),
    markerOutline = Color(0xFF15171B),
)

internal val HyperLight = BetterColors(
    isLight = true,
    background = Color(0xFFE3E9F2),
    ink = Color(0xFF10141D),
    mute = Color(0xFF4B5568),
    menu = SurfaceFill(Color.White, Color(0xFFF0F4FA)),
    menuBorder = white(0.90f),
    sheet = SurfaceFill(Color.White, Color(0xFFEEF3FA)),
    sheetBorder = white(0.90f),
    panel = SurfaceFill(Color(0xFFFDFEFF), Color(0xFFEDF2F9)),
    sheetOpaque = null,
    floating = SurfaceFill(Color.White, Color(0xFFF0F4FA)),
    popup = Color.White,
    card = Color(0xFF264882).copy(alpha = 0.065f),
    control = Color(0xFF264882).copy(alpha = 0.11f),
    line = Color(0xFF1C325A).copy(alpha = 0.13f),
    accent = Color(0xFF2566E0),
    accentInk = Color(0xFF1D55C4),
    primary = Color(0xFF2566E0),
    onPrimary = Color.White,
    selected = Color(0xFF2566E0),
    onSelected = Color.White,
    warn = WARN_LIGHT,
    onWarn = Color.White,
    warnInk = WARN_INK_LIGHT,
    danger = DANGER_LIGHT,
    ok = OK_LIGHT,
    okInk = OK_INK_LIGHT,
    gaugeTrack = Color(0xFF264882).copy(alpha = 0.11f),
    badgeOutline = Color.White,
    markerOutline = Color(0xFFF1F2ED),
)

private fun white(alpha: Float) = Color.White.copy(alpha = alpha)

// Общие для обеих тем цвета состояний. Свойства, а не поля: палитры выше создаются раньше.
private val WARN_DARK get() = Color(0xFFFFB52E)
private val ON_WARN_DARK get() = Color(0xFF1A1204)
private val WARN_INK_DARK get() = Color(0xFFFFC45C)
private val DANGER_DARK get() = Color(0xFFFF9486)
private val OK_DARK get() = Color(0xFF43D18A)
private val OK_INK_DARK get() = Color(0xFF5CDB9B)
private val WARN_LIGHT get() = Color(0xFFC25A00)
private val WARN_INK_LIGHT get() = Color(0xFF7F4400)
private val DANGER_LIGHT get() = Color(0xFF9F1E17)
private val OK_LIGHT get() = Color(0xFF1B8A52)
private val OK_INK_LIGHT get() = Color(0xFF0F5C35)
