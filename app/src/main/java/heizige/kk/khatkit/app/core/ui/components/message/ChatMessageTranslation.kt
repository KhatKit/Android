package heizige.kk.khatkit.app.core.ui.components.message

import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.richtext.MarkdownBlock
import java.util.Locale
import heizige.kk.khatkit.app.core.ui.icons.navigation.close
import heizige.kk.khatkit.app.core.ui.icons.utility.translate
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetState
import heizige.kk.khatkit.uikit.mochi.KkSheetHeader
import heizige.kk.khatkit.uikit.mochi.KkSheetScaffold
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.icons.MochiLucideIcon

@Composable
fun LanguageSelectionDialog(
    sheetState: MochiSheetState,
    onLanguageSelected: (Locale) -> Unit,
    onClearTranslation: () -> Unit = {},
    onDismissRequest: () -> Unit,
) {
    // 支持的语言列表
    val languages = remember {
        listOf(
            Locale.SIMPLIFIED_CHINESE,
            Locale.ENGLISH,
            Locale.TRADITIONAL_CHINESE,
            Locale.JAPANESE,
            Locale.KOREAN,
            Locale.FRENCH,
            Locale.GERMAN,
            Locale("es", "ES"),
            Locale.ITALIAN,
        )
    }

    // 语言名称映射函数，原有的 locale.displayName 方法无法获取 emoji
    @Composable
    fun getLanguageDisplayName(locale: Locale): String {
        return when (locale) {
            Locale.SIMPLIFIED_CHINESE -> stringResource(R.string.language_simplified_chinese)
            Locale.ENGLISH -> stringResource(R.string.language_english)
            Locale.TRADITIONAL_CHINESE -> stringResource(R.string.language_traditional_chinese)
            Locale.JAPANESE -> stringResource(R.string.language_japanese)
            Locale.KOREAN -> stringResource(R.string.language_korean)
            Locale.FRENCH -> stringResource(R.string.language_french)
            Locale.GERMAN -> stringResource(R.string.language_german)
            Locale.ITALIAN -> stringResource(R.string.language_italian)
            Locale("es", "ES") -> stringResource(R.string.language_spanish)
            // LocalConfiguration 是可观察的：语言切换后会重组（Locale.getDefault() 不会）
            else -> locale.getDisplayLanguage(LocalConfiguration.current.locales[0])
        }
    }

    // U7b-6：直连 MochiSheet（state 由调用方持有）。
    MochiSheet(state = sheetState, onDismiss = onDismissRequest) {
        KkSheetScaffold(
            header = { KkSheetHeader(title = stringResource(R.string.translation_language_selection_title)) },
            onDismiss = { sheetState.hide() },
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            MochiListSection {
                languages.forEach { language ->
                    MochiListRow(
                        title = getLanguageDisplayName(language),
                        leading = { Icon(translate, contentDescription = null) },
                        onClick = {
                            onLanguageSelected(language)
                            sheetState.hide()
                        },
                    )
                }
            }
            MochiListSection {
                MochiListRow(
                    title = stringResource(R.string.translation_clear),
                    leading = { Icon(close, contentDescription = null) },
                    onClick = {
                        onClearTranslation()
                        sheetState.hide()
                    },
                )
            }
        }
    }
}

@Composable
fun CollapsibleTranslationText(
    content: String,
    onClickCitation: (String) -> Unit
) {
    if (content.isNotBlank()) {
        val translation: @Composable () -> Unit = {
            var expanded by rememberSaveable { mutableStateOf(true) }
            ChatMessageDisclosure(
                title = stringResource(R.string.translation_text),
                expanded = expanded,
                onExpandedChange = { expanded = it },
                leading = { MochiLucideIcon("languages") },
            ) {
                if (content == stringResource(R.string.translating)) {
                    KkLoadingSkeleton(Modifier.fillMaxWidth(), rows = 2, avatar = false, card = false)
                } else {
                    MarkdownBlock(content = content, onClickCitation = onClickCitation)
                }
            }
        }
        if (LocalAssistantCard.current) translation() else ChatMessageItemCard(content = translation)
    }
}
