package dev.better.core.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.IconSet
import dev.better.core.design.theme.Accent
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterThemeTokens
import dev.better.core.design.theme.BetterTypography
import dev.better.core.design.theme.SurfaceFill
import dev.better.core.design.theme.ThemeFamily
import dev.better.core.design.theme.ThemeSpec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** Сверяет код с файлами дизайнера: если токены или иконки обновились, тест укажет на расхождение. */
class TokensTest {

    private val root = File(System.getProperty("better.root") ?: "../..")
    private val tokens = Json.parseToJsonElement(File(root, "design/tokens.json").readText()).jsonObject

    private val specs = mapOf(
        "RD" to ThemeSpec(ThemeFamily.RIVIAN, isLight = false),
        "RL" to ThemeSpec(ThemeFamily.RIVIAN, isLight = true),
        "HD" to ThemeSpec(ThemeFamily.HYPEROS, isLight = false),
        "HL" to ThemeSpec(ThemeFamily.HYPEROS, isLight = true),
    )

    @Test
    fun `theme colors and radii match tokens json`() {
        specs.forEach { (key, spec) ->
            val source = tokens.getValue("themes").jsonObject.getValue(key).jsonObject
            val theme = BetterThemeTokens.of(spec)
            val c = theme.colors
            mapOf(
                "bg" to c.background, "ink" to c.ink, "mute" to c.mute, "menu_border" to c.menuBorder,
                "sheet_border" to c.sheetBorder, "card" to c.card, "ctl" to c.control, "line" to c.line,
                "acc" to c.accent, "on_acc" to c.onPrimary, "acc_ink" to c.accentInk, "on_fill" to c.selected,
                "on_ink" to c.onSelected, "warn" to c.warn, "warn_ink" to c.warnInk, "danger" to c.danger,
                "ok" to c.ok, "ok_ink" to c.okInk,
            ).forEach { (name, color) -> assertColor("$key.$name", source.text(name), color) }
            mapOf("menu" to c.menu, "sheet" to c.sheet, "panel" to c.panel)
                .forEach { (name, fill) -> assertFill("$key.$name", source.text(name), fill) }

            val radii = source.getValue("r").jsonObject.mapValues { it.value.jsonPrimitive.float }
            assertEquals(radii["menu"], theme.radii.menu.value)
            assertEquals(radii["btn"], theme.radii.button.value)
            assertEquals(radii["sheet"], theme.radii.sheet.value)
            assertEquals(radii["slot"], theme.radii.slot.value)
            assertEquals(radii["card"], theme.radii.card.value)
            assertEquals(source.getValue("blur").jsonPrimitive.float, theme.effects.sheetBlur.value)
        }
    }

    @Test
    fun `accents match tokens json`() {
        val source = tokens.getValue("accents").jsonArray.map { it.jsonObject }
        assertEquals(source.map { it.text("id") }, Accent.entries.map { it.name.lowercase() })
        source.zip(Accent.entries).forEach { (json, accent) ->
            assertColor(accent.name, json.text("fill"), accent.fill)
            assertColor(accent.name, json.text("ink_light"), accent.inkOnLight)
            val light = BetterThemeTokens.of(ThemeSpec(isLight = true, accent = accent)).colors
            assertColor("${accent.name} cta", json.text("cta_light"), light.primary)
            assertColor("${accent.name} on cta", json.text("on_cta_light"), light.onPrimary)
        }
    }

    @Test
    fun `accent does not change HyperOS`() {
        val lime = BetterThemeTokens.of(ThemeSpec(ThemeFamily.HYPEROS)).colors
        val pink = BetterThemeTokens.of(ThemeSpec(ThemeFamily.HYPEROS, accent = Accent.PINK)).colors
        assertEquals(lime, pink)
    }

    @Test
    fun `type scale matches tokens json`() {
        val type = BetterTypography()
        val source = tokens.getValue("type_sp").jsonObject
        val styles: Map<String, TextStyle> = mapOf(
            "display" to type.display, "hero" to type.hero, "value" to type.value, "num" to type.number,
            "title" to type.title, "action" to type.action, "clock" to type.clock, "strong" to type.strong,
            "body" to type.body, "caption" to type.caption,
        )
        assertEquals(source.keys, styles.keys)
        styles.forEach { (name, style) ->
            val (size, line, weight) = source.getValue(name).jsonArray.map { it.jsonPrimitive.int }
            assertEquals(name, size, style.fontSize.value.toInt())
            assertEquals(name, line, style.lineHeight.value.toInt())
            assertEquals(name, weight, style.fontWeight?.weight)
        }
    }

    @Test
    fun `motion matches tokens json`() {
        val source = tokens.getValue("motion").jsonObject
        fun ms(name: String) = source.getValue(name).jsonPrimitive.int
        assertEquals(ms("press"), BetterMotion.PRESS)
        assertEquals(ms("state"), BetterMotion.STATE)
        assertEquals(ms("page"), BetterMotion.PAGE)
        assertEquals(ms("panel"), BetterMotion.PANEL)
        assertEquals(ms("slot_resize"), BetterMotion.SLOT_RESIZE)
        assertEquals(ms("controls_hide_after").toLong(), BetterMotion.CONTROLS_HIDE_AFTER)
        assertEquals(ms("page_auto_close").toLong(), BetterMotion.PAGE_AUTO_CLOSE)
    }

    @Test
    fun `icon sets are generated from the current design files`() {
        listOf("rivian" to IconSet.Rivian, "hyper" to IconSet.Hyper).forEach { (folder, set) ->
            val files = File(root, "design/icons/$folder").listFiles().orEmpty().associateBy { it.nameWithoutExtension }
            assertEquals("Запустите core/design/tools/generate_icons.py", files.keys, BetterIcon.entries.map { it.fileName }.toSet())
            BetterIcon.entries.forEach { icon ->
                val paths = Regex(" d=\"([^\"]*)\"").findAll(files.getValue(icon.fileName).readText()).count()
                assertEquals("$folder/${icon.fileName}", paths, set[icon].root.size)
            }
        }
    }

    private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content

    private fun assertFill(name: String, css: String, fill: SurfaceFill) {
        val stops = Regex("#[0-9A-Fa-f]{6}").findAll(css).map { it.value }.toList()
        if (css.startsWith("linear-gradient")) {
            assertColor("$name start", stops[0], fill.start)
            assertColor("$name end", stops[1], fill.end)
        } else {
            assertColor(name, css, fill.start)
        }
    }

    private fun assertColor(name: String, css: String, actual: Color) {
        val expected = if (css.startsWith("rgba")) {
            val (r, g, b, a) = css.removePrefix("rgba(").removeSuffix(")").split(",").map { it.trim().toFloat() }
            Color(r / 255, g / 255, b / 255, a)
        } else {
            Color(0xFF000000 or css.removePrefix("#").toLong(16))
        }
        val closeAlpha = abs(expected.alpha - actual.alpha) < 0.004f
        assertTrue("$name: ожидался $css, в коде ${Integer.toHexString(actual.toArgb())}",
            expected.copy(alpha = 1f).toArgb() == actual.copy(alpha = 1f).toArgb() && closeAlpha)
    }
}
