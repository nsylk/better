package dev.better.launcher.apps

import android.util.Xml
import dev.better.core.shell.ComponentRef
import dev.better.launcher.apps.icons.AppFilterParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AppFilterParserTest {

    private fun parse(body: String) = AppFilterParser.parse(
        Xml.newPullParser().apply { setInput("<resources>$body</resources>".reader()) },
    )

    @Test
    fun `reads components and drawables`() {
        val filter = parse(
            """
            <iconback img1="back"/>
            <scale factor="0.7"/>
            <item component="ComponentInfo{app.maps/app.maps.Main}" drawable="map"/>
            <item component="ComponentInfo{app.music/.Player}" drawable="music"/>
            <item component="ComponentInfo{app.radio/app.radio.Main}" drawable="music"/>
            """,
        )
        assertEquals("map", filter.byComponent[ComponentRef("app.maps", "app.maps.Main")])
        assertEquals("music", filter.byComponent[ComponentRef("app.music", "app.music.Player")])
        assertEquals(listOf("map", "music"), filter.drawables)
    }

    @Test
    fun `broken entries are skipped`() {
        val filter = parse(
            """
            <item component="ComponentInfo{broken}" drawable="kept_picture"/>
            <item component="ComponentInfo{app.maps/app.maps.Main}"/>
            <item drawable="../../secret"/>
            <item component=":CALENDAR" drawable="calendar"/>
            """,
        )
        assertEquals(emptyMap<ComponentRef, String>(), filter.byComponent)
        assertEquals(listOf("kept_picture", "calendar"), filter.drawables)
    }

    @Test
    fun `first entry wins for a repeated component`() {
        val item = "ComponentInfo{app.maps/app.maps.Main}"
        val filter = parse("""<item component="$item" drawable="a"/><item component="$item" drawable="b"/>""")
        assertEquals("a", filter.byComponent.values.single())
        assertNull(AppFilterParser.component(null))
    }

    @Test
    fun `entries without a picture in the pack are dropped`() {
        val filter = parse(
            """
            <item component="ComponentInfo{app.maps/app.maps.Main}" drawable="map"/>
            <item component="ComponentInfo{app.music/.Player}" drawable="lost"/>
            """,
        ).withExisting { it == "map" }
        assertEquals(listOf("map"), filter.drawables)
        assertNull(filter.match(ComponentRef("app.music", "app.music.Player")))
    }
}
