package heizige.kk.khatkit.app.core.ui.theme

import androidx.compose.ui.graphics.toArgb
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

    private fun elements(path: String, tag: String): List<Element> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(resources, path))
        val nodes = document.getElementsByTagName(tag)
        return List(nodes.length) { nodes.item(it) as Element }
    }
}
