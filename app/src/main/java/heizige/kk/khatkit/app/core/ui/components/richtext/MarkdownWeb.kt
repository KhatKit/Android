package heizige.kk.khatkit.app.core.ui.components.richtext

import android.content.Context
import android.text.TextUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.context.LocalSettings
import heizige.kk.khatkit.app.core.ui.theme.LocalDarkMode
import heizige.kk.khatkit.app.core.util.base64Encode
import heizige.kk.khatkit.app.core.util.toCssHex
import org.json.JSONObject
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.theme.MochiColorScheme
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTextStyles
import ui.feice.mochi.theme.MochiTheme
import java.util.Locale

/** Capture the root theme while composing; the menu callback builds the document on demand. */
@Composable
internal fun rememberMarkdownPreviewBuilder(): (String) -> String {
    val context = LocalContext.current
    val colors = MochiTheme.colorScheme
    val styles = MochiTheme.textStyles
    val container = MochiDefaults.groupedContainer()
    val background = MochiDefaults.groupedBackground()
    val dark = LocalDarkMode.current
    val scale = LocalDensity.current.fontScale * LocalSettings.current.displaySetting.fontSizeRatio
    return remember(context, colors, styles, container, background, dark, scale) {
        { markdown -> buildMarkdownPreviewHtml(context, markdown, colors, styles, container, background, dark, scale) }
    }
}

/** Web typography and surfaces use the same tokens as the native Markdown renderers. */
internal fun buildMarkdownPreviewHtml(
    context: Context,
    markdown: String,
    colorScheme: MochiColorScheme,
    textStyles: MochiTextStyles,
    container: Color,
    background: Color,
    dark: Boolean,
    fontScale: Float,
): String {
    val template = context.assets.open("html/mark.html").bufferedReader().use { it.readText() }
    val family = when (textStyles.body.fontFamily) {
        FontFamily.Serif -> "serif"
        FontFamily.Monospace -> "monospace"
        else -> "system-ui, sans-serif"
    }
    var html = template
        .replace("{{MARKDOWN_BASE64}}", markdown.base64Encode())
        .replace("{{LANGUAGE}}", Locale.getDefault().toLanguageTag())
        .replace("{{DOCUMENT_TITLE}}", TextUtils.htmlEncode(context.getString(R.string.code_block_preview)))
        .replace("{{BACKGROUND_COLOR}}", background.toCssHex())
        .replace("{{ON_BACKGROUND_COLOR}}", colorScheme.onSurface.toCssHex())
        .replace("{{SURFACE_COLOR}}", container.toCssHex())
        .replace("{{ON_SURFACE_COLOR}}", colorScheme.onSurface.toCssHex())
        .replace("{{SURFACE_VARIANT_COLOR}}", colorScheme.surfaceContainerHigh.toCssHex())
        .replace("{{ON_SURFACE_VARIANT_COLOR}}", colorScheme.onSurfaceVariant.toCssHex())
        .replace("{{PRIMARY_COLOR}}", colorScheme.primary.toCssHex())
        .replace("{{OUTLINE_COLOR}}", colorScheme.outline.toCssHex())
        .replace("{{OUTLINE_VARIANT_COLOR}}", colorScheme.outlineVariant.toCssHex())
        .replace("{{ERROR_COLOR}}", colorScheme.error.toCssHex())
        .replace("{{BODY_FONT_FAMILY}}", family)
        .replace("{{BODY_FONT_SIZE}}", (textStyles.body.fontSize.value * fontScale).toString())
        .replace("{{BODY_LINE_HEIGHT}}", (textStyles.body.lineHeight.value * fontScale).toString())
        .replace("{{CODE_FONT_SIZE}}", (textStyles.bodySmall.fontSize.value * fontScale).toString())
        .replace("{{CARD_CORNER}}", MochiListDefaults.SectionCorner.value.toString())
        .replace("{{COLOR_SCHEME}}", if (dark) "dark" else "light")
        .replace("{{HIGHLIGHT_STYLE}}", if (dark) "atom-one-dark" else "atom-one-light")
        .replace("{{MERMAID_THEME}}", if (dark) "dark" else "default")
        .replace("{{TABLE_LABEL_JSON}}", JSONObject.quote(context.getString(R.string.markdown_table)))
        .replace("{{PREVIEW_ERROR_JSON}}", JSONObject.quote(context.getString(R.string.markdown_preview_error)))
        .replace("{{UNSUPPORTED_WEBVIEW_JSON}}", JSONObject.quote(context.getString(R.string.markdown_preview_webview_unsupported)))
    for (level in 1..6) {
        val style = markdownHeadingStyle(textStyles, level, fontScale)
        html = html
            .replace("{{H${level}_SIZE}}", style.fontSize.value.toString())
            .replace("{{H${level}_LINE_HEIGHT}}", style.lineHeight.value.toString())
    }
    return html
}
