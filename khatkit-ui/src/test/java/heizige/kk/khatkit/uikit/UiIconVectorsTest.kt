package heizige.kk.khatkit.uikit

import heizige.kk.khatkit.ui.UiIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class UiIconVectorsTest {
    @Test fun everyValidatedIconNameHasAVector() {
        assertEquals(UiIcons.names, UiIconVectors.names)
    }

    @Test fun everyCardAndHostIconExistsInThePinnedMochiCatalog() {
        val missing = (UiIconVectors.mochiNames.values + UiIconVectors.hostNames.values).toSet() - catalog
        assertTrue("Unknown Mochi card icons: $missing", missing.isEmpty())
    }

    @Test fun everySharedAndMediaIconExistsInThePinnedMochiCatalog() {
        val names = Regex("remember(?:KkIcon|MochiLucideIcon)\\(\"([^\"]+)\"")
        val missing = productionSources().flatMap { file ->
            names.findAll(file.readText()).map { match -> match.groupValues[1] to file.relativeTo(root) }
        }.filter { (name, _) -> name !in catalog }.toList()
        assertTrue("Unknown Mochi UI icons: $missing", missing.isEmpty())
    }

    @Test fun productionUiDoesNotReintroduceTheRemovedIconSets() {
        val forbidden = listOf("androidx.compose.material.icons.", "ImageVector.Builder", "materialIcon(")
        val violations = productionSources().filter { file ->
            val text = file.readText()
            forbidden.any { it in text }
        }.map { it.relativeTo(root) }.toList()
        assertTrue("UI icons must come from Mochi: $violations", violations.isEmpty())
    }

    private val root = sequenceOf(File("."), File(".."))
        .first { File(it, "gradle/libs.versions.toml").isFile }

    private val catalog: Set<String> by lazy {
        val versions = File(root, "gradle/libs.versions.toml").readText()
        val version = Regex("(?m)^mochi\\s*=\\s*\"([^\"]+)\"").find(versions)!!.groupValues[1]
        val repository = System.getProperty("maven.repo.local")?.let(::File)
            ?: File(System.getProperty("user.home"), ".m2/repository")
        // Mochi 0.8.8 publishes KMP metadata at the root and Android assets in the platform AAR.
        val artifact = File(repository, "io/github/feice11/mochi-icons-android/$version/mochi-icons-android-$version.aar")
        check(artifact.isFile) { "Publish the pinned Mochi dependency with .github/scripts/build-mochi.sh first" }
        ZipFile(artifact).use { zip ->
            zip.getInputStream(zip.getEntry("assets/mochi-icons/lucide-index.txt")).bufferedReader().use { reader ->
                reader.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }
                    .map { it.substringBefore('\t') }.toSet()
            }
        }
    }

    private fun productionSources(): Sequence<File> =
        sequenceOf("app", "khatkit-ui", "mediapicker").flatMap { module ->
            File(root, "$module/src/main/java").walkTopDown().filter { it.extension == "kt" }
        }
}
