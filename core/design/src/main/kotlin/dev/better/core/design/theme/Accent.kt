package dev.better.core.design.theme

import androidx.compose.ui.graphics.Color

/**
 * Палитра акцентов темы Rivian. Имена совпадают с `AccentColor` в настройках.
 *
 * [inkOnLight] — тот же цвет, затемнённый до контраста 4.5:1 для линий и текста в светлой теме.
 */
enum class Accent(val fill: Color, val inkOnLight: Color) {
    LIME(Color(0xFFC8F560), Color(0xFF445E06)),
    MINT(Color(0xFF5FE3C0), Color(0xFF11614C)),
    ICE(Color(0xFF7CD4FF), Color(0xFF035A85)),
    BLUE(Color(0xFF6C9DFF), Color(0xFF0549D1)),
    VIOLET(Color(0xFFA08BFF), Color(0xFF4922F9)),
    LAVENDER(Color(0xFFC6B2FF), Color(0xFF5319F9)),
    PINK(Color(0xFFFF7EB6), Color(0xFFAB044D)),
    CORAL(Color(0xFFFF8568), Color(0xFFA52304)),
    AMBER(Color(0xFFFFB52E), Color(0xFF764E03)),
    WHITE(Color(0xFFF4F5F6), Color(0xFF3C4148)),
    ;

    companion object {
        /** Текст на акценте всегда тёмный. */
        val OnFill = Color(0xFF12150A)
    }
}
