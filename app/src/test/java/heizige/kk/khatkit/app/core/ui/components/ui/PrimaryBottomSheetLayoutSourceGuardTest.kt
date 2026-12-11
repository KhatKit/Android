package heizige.kk.khatkit.app.core.ui.components.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** JVM guards for the shared sheet's layout contract; visual and gesture checks still need a device. */
class PrimaryBottomSheetLayoutSourceGuardTest {
    private val source =
        File("src/main/java/heizige/kk/khatkit/app/core/ui/components/ui/PrimaryBottomSheet.kt")
            .readText()
            .replace(Regex("""(?s)/\*.*?\*/|//[^\n]*"""), "")
    private val shell = source.substringAfter("private fun PrimarySheetShell(")
    private val sharedSource =
        File("../khatkit-ui/src/main/java/heizige/kk/khatkit/uikit/mochi/MochiSheets.kt")
            .readText()
            .replace(Regex("""(?s)/\*.*?\*/|//[^\n]*"""), "")
    private val scaffold = sharedSource.substringAfter("fun KkSheetScaffold(")
    private val libraryPatch = File("../.github/scripts/patch-mochi.py").readText()

    @Test
    fun managedBodyDelegatesReadingToolbarAndScrollToLibrary() {
        val managedBody = scaffold.substringAfter("if (scrollable) {").substringBefore("} else {")
        assertTrue("The library owns toolbar overlap, edge blur and scrolling", managedBody.contains("MochiSheetScaffold("))
        assertTrue(managedBody.contains("header = header"))
        assertTrue(managedBody.contains("content = content"))
        assertTrue("Keep a finite sheet viewport", shell.contains("Modifier.weight(1f, fill = false)"))
        assertTrue(shell.contains("scrollable = scrollable"))
        assertTrue("Dismiss through the sheet exit animation", shell.contains("content { if (dismissible) state.hide() }"))
        assertFalse("Library content owns its own spacing", managedBody.contains(".padding("))
        assertFalse("Do not duplicate the library scroller", scaffold.contains(".verticalScroll("))
        assertTrue(
            "Sheet lists must not inherit the page's lazy item spacing",
            scaffold.contains("LocalMochiListItemSpacing provides 0.dp"),
        )
    }

    @Test
    fun selfScrolledBodyIsBoundedWithoutAnOuterScrollContainer() {
        val selfScrolledBody = scaffold.substringAfter("if (edgeToEdgeBody) {").substringAfter("} else {")
        assertTrue("Use the same library geometry as managed content", selfScrolledBody.contains("MochiSheetContent("))
        assertTrue(selfScrolledBody.contains("scrollable = false"))
        assertTrue("Keep a finite remaining viewport for lazy lists", selfScrolledBody.contains("Modifier.weight(1f, fill = false)"))
        assertTrue(selfScrolledBody.contains("content = content"))
        assertFalse("Do not add fixed spacing outside the library", selfScrolledBody.contains(".padding("))
        assertFalse("Do not measure an inner lazy list with infinite height", scaffold.contains(".verticalScroll("))
    }

    @Test
    fun edgeToEdgeFormsKeepTheirOwnSpacingAndBoundedScrollViewport() {
        val form = scaffold.substringAfter("if (edgeToEdgeBody) {").substringBefore("} else {")
        assertTrue(form.contains("Modifier.fillMaxWidth().weight(1f)"))
        assertTrue(form.contains("content = content"))
        assertTrue(shell.contains("edgeToEdgeBody = floatingHeader"))
        assertFalse(form.contains("MochiSheetContent("))
        assertFalse(form.contains(".padding("))
        assertFalse(form.contains(".verticalScroll("))
    }

    @Test
    fun libraryNonScrollingContentSubtractsInsetsAndKeepsOriginalScrollingOverload() {
        // Executable script tests also verify zero writes on missing/duplicate anchors.
        assertTrue(libraryPatch.contains("count = source.count(old)"))
        assertTrue(libraryPatch.contains("if not old or count != 1:"))
        assertTrue(libraryPatch.contains("scrollable = true,"))
        assertTrue(libraryPatch.contains(".then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)"))
        assertTrue(libraryPatch.contains("val horizontal = sheetStableHorizontalInset(metrics, corner)"))
        assertTrue(libraryPatch.contains("val vertical = sheetStableTopInset(metrics, corner)"))
        assertTrue(libraryPatch.contains("check(c.hasBoundedHeight)"))
        assertTrue(
            "The upstream viewport now includes the navigation safe area",
            libraryPatch.contains("val navBottom = metrics?.navBottomInsetPx?.invoke() ?: 0"),
        )
        assertTrue(libraryPatch.contains("minHeight = (c.minHeight - vertical * 2 - navBottom).coerceAtLeast(0)"))
        assertTrue(libraryPatch.contains("maxHeight = (c.maxHeight - vertical * 2 - navBottom).coerceAtLeast(0)"))
        assertTrue(libraryPatch.contains("(p.height + vertical * 2 + navBottom).coerceIn(c.minHeight, c.maxHeight)"))
    }

    @Test
    fun keyboardAndNavigationSafeAreaHaveOneOwner() {
        listOf("imePadding(", "navigationBarsPadding(", "windowInsetsPadding(", "safeDrawingPadding(").forEach {
            assertFalse("MochiSheet already owns the IME and system insets: $it", (shell + scaffold).contains(it))
        }
        assertFalse("The shell must use the full library viewport", shell.contains("fillMaxHeight("))
        assertFalse(shell.contains("heightIn("))
        assertTrue(
            "The library must consume its handled bottom IME without adding padding",
            libraryPatch.contains(".consumeWindowInsets(WindowInsets.ime.only(WindowInsetsSides.Bottom))"),
        )
    }

    @Test
    fun selfScrolledHeaderPrecedesBodyAndManagedHeaderUsesLibraryScaffold() {
        val bounded = scaffold.substringAfter("} else {")
        val header = bounded.indexOf("header()")
        val body = bounded.indexOf("if (edgeToEdgeBody) {")
        assertTrue(header >= 0 && header < body)
        assertTrue(shell.contains("KkSheetHeader("))
        assertTrue(sharedSource.contains("MochiSheetHeader("))
        assertTrue(sharedSource.contains("navId = \"sheet.leading\""))
        assertTrue(sharedSource.contains("navId = \"sheet.trailing\""))
        assertFalse("Let the library own header measurement", (shell + scaffold).contains("onSizeChanged"))
        assertFalse((shell + scaffold).contains("headerHeight"))
        assertFalse("Floating forms must honor the same scrollable flag", shell.contains("return@MochiSheet"))
    }

    @Test
    fun bothEntryPointsKeepStateNavigationAndDismissContracts() {
        assertEquals(2, Regex("""fun PrimaryBottomSheet\s*\(""").findAll(source).count())
        assertEquals(2, Regex("""scrollable: Boolean = true""").findAll(source).count())
        assertEquals(2, Regex("""floatingHeader: Boolean = false""").findAll(source).count())
        assertTrue(source.contains("if (visible) sheetState.show() else sheetState.hide()"))
        assertTrue(source.contains("visible = null"))
        assertTrue(shell.contains("navigator = navigator"))
        assertTrue(shell.contains("if (dismissible && currentVisible != false) currentOnDismiss()"))
    }
}
