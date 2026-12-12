package heizige.kk.khatkit.app.core.ui.theme

import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.DisplaySetting
import heizige.kk.khatkit.app.core.data.datastore.MochiAppearance
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import ui.feice.mochi.ios.iosColorScheme
import ui.feice.mochi.nothing.nothingColorScheme
import ui.feice.mochi.theme.DefaultKeyColor
import ui.feice.mochi.theme.PaletteStyle
import ui.feice.mochi.theme.darkColorScheme
import ui.feice.mochi.theme.lightColorScheme

/** 平台启动资源和 Compose 使用不同渲染器，校验它们之间的外观、明暗与配色契约。 */
class StartupThemeResourcesTest {
    private val resources = sequenceOf(File("src/main/res"), File("app/src/main/res"))
        .first { it.isDirectory }

    @Test
    fun `legacy monochrome choice selects Nothing for the next cold start`() {
        val restored = Json.decodeFromString<DisplaySetting>("""{"mochiNothingPalette":true}""")
        assertEquals(
            R.style.Theme_KhatKit_Splash_Nothing,
            systemSplashTheme(restored.resolvedMochiAppearance, ColorMode.SYSTEM),
        )
        assertNotEquals(
            systemSplashTheme(MochiAppearance.MOCHI, ColorMode.SYSTEM),
            systemSplashTheme(restored.resolvedMochiAppearance, ColorMode.SYSTEM),
        )
    }

    @Test
    fun `system following and fixed modes have separate stable starting themes`() {
        assertEquals(
            9,
            MochiAppearance.entries.flatMap { appearance ->
                ColorMode.entries.map { mode -> systemSplashTheme(appearance, mode) }
            }.toSet().size,
        )
        val styles = elements("values/splash_themes.xml", "style").associateBy { it.getAttribute("name") }
        listOf("Mochi", "Ios", "Nothing").forEach { family ->
            val base = "Theme.KhatKit.Splash.$family"
            assertEquals("Theme.KhatKit", styles.getValue(base).getAttribute("parent"))
            listOf("Light", "Dark").forEach { mode ->
                val style = styles.getValue("$base.$mode")
                assertEquals(base, style.getAttribute("parent"))
                val items = style.getElementsByTagName("item")
                for (i in 0 until items.length) {
                    val item = items.item(i) as Element
                    when (item.getAttribute("name")) {
                        "android:colorBackground", "android:colorAccent" ->
                            assertEquals(true, item.textContent.endsWith("_${mode.lowercase()}"))
                        "android:windowLightStatusBar", "android:windowLightNavigationBar" ->
                            assertEquals((mode == "Light").toString(), item.textContent)
                    }
                }
            }
        }
    }

    @Test
    fun `fixed appearance starting colors equal the actual Mochi tokens in both modes`() {
        val exported = elements("values/splash_colors.xml", "color").associate {
            it.getAttribute("name") to it.textContent
        }
        listOf(false, true).forEach { dark ->
            val mode = if (dark) "dark" else "light"
            mapOf("ios" to iosColorScheme(dark), "nothing" to nothingColorScheme(dark)).forEach { (name, colors) ->
                mapOf("background" to colors.background, "foreground" to colors.primary).forEach { (role, color) ->
                    assertEquals(
                        "$name $mode $role",
                        color.toArgb().toUInt().toString(16),
                        exported.getValue("splash_${name}_${role}_$mode").removePrefix("#").lowercase(),
                    )
                }
            }
        }
    }

    @Test
    fun `preset seeds and every algorithm resolve to their actual Mochi starting colors`() {
        val seeds = listOf(DefaultKeyColor) + PresetThemes.map { it.standardLight.primary }
        seeds.forEach { seed ->
            PaletteStyle.entries.forEach { style ->
                val expected = SystemSplashPalette(lightColorScheme(seed, style), darkColorScheme(seed, style))
                ColorMode.entries.forEach { mode ->
                    val theme = systemSplashTheme(MochiAppearance.MOCHI, mode, style, expected)
                    val exported = exportedMochiSplashPalettes.first { it.themes.forMode(mode) == theme }
                    assertEquals(style, exported.style)
                    assertEquals("$seed $style $mode", expected, exported.colors)
                }
            }
        }
    }

    @Test
    fun `neutral black no longer selects the default green splash`() {
        val seed = PresetThemes.first { it.id == "black" }.standardLight.primary
        val palette = SystemSplashPalette(
            lightColorScheme(seed, PaletteStyle.Neutral),
            darkColorScheme(seed, PaletteStyle.Neutral),
        )
        ColorMode.entries.forEach { mode ->
            assertNotEquals(
                systemSplashTheme(MochiAppearance.MOCHI, mode),
                systemSplashTheme(MochiAppearance.MOCHI, mode, PaletteStyle.Neutral, palette),
            )
        }
    }

    @Test
    fun `arbitrary seeds keep the selected algorithm and choose its closest exported palette`() {
        PaletteStyle.entries.forEach { style ->
            val seed = Color(0xFFA155CB)
            val palette = SystemSplashPalette(lightColorScheme(seed, style), darkColorScheme(seed, style))
            val theme = systemSplashTheme(MochiAppearance.MOCHI, ColorMode.SYSTEM, style, palette)
            val exported = exportedMochiSplashPalettes.first { it.themes.system == theme }
            assertEquals(style, exported.style)
            assertEquals(
                exportedMochiSplashPalettes.filter { it.style == style }.minOf { it.colors.distanceTo(palette) },
                exported.colors.distanceTo(palette),
            )
        }
    }

    @Test
    fun `exported resources keep exact tokens fixed modes and night aliases`() {
        val day = elements("values/splash_palettes.xml", "color").associate { it.getAttribute("name") to it.textContent }
        val night = elements("values-night/splash_palettes.xml", "color").associate { it.getAttribute("name") to it.textContent }
        val styles = elements("values/splash_palettes.xml", "style")
        val themes = exportedMochiSplashPalettes.iterator()
        styles.chunked(3).forEach { family ->
            val palette = themes.next().colors
            val (system, light, dark) = family.map(::items)
            listOf(
                "android:colorBackground" to (palette.lightBackground to palette.darkBackground),
                "android:colorAccent" to (palette.lightForeground to palette.darkForeground),
            ).forEach { (role, colors) ->
                val alias = system.getValue(role).removePrefix("@color/")
                val lightName = "${alias}_light"
                val darkName = "${alias}_dark"
                assertEquals("@color/$lightName", day.getValue(alias))
                assertEquals("@color/$darkName", night.getValue(alias))
                assertEquals("@color/$lightName", light.getValue(role))
                assertEquals("@color/$darkName", dark.getValue(role))
                assertEquals(colors.first.toUInt().toString(16), day.getValue(lightName).removePrefix("#").lowercase())
                assertEquals(colors.second.toUInt().toString(16), day.getValue(darkName).removePrefix("#").lowercase())
            }
            listOf("android:windowLightStatusBar", "android:windowLightNavigationBar").forEach { role ->
                assertEquals("true", light.getValue(role))
                assertEquals("false", dark.getValue(role))
            }
        }
        assertEquals(false, themes.hasNext())
    }

    private fun items(style: Element): Map<String, String> {
        val nodes = style.getElementsByTagName("item")
        return List(nodes.length) { nodes.item(it) as Element }.associate {
            it.getAttribute("name") to it.textContent
        }
    }

    private fun elements(path: String, tag: String): List<Element> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(resources, path))
        val nodes = document.getElementsByTagName(tag)
        return List(nodes.length) { nodes.item(it) as Element }
    }
}
