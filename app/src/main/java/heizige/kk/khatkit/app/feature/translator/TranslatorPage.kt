package heizige.kk.khatkit.app.feature.translator

import ui.feice.mochi.navigation.MochiScrollEdgeDefaults

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import heizige.kk.khatkit.uikit.mochi.kkAnimateContentSize
import androidx.compose.ui.platform.LocalResources
import heizige.kk.khatkit.app.core.ui.components.ui.SelectTextField
import heizige.kk.khatkit.uikit.mochi.Md3OutlinedTextField
import heizige.kk.khatkit.uikit.mochi.Md3OutlinedTextFieldWithSlots
import heizige.kk.khatkit.uikit.mochi.MochiButton
import android.content.ClipData
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.unit.Dp
import heizige.kk.khatkit.app.core.ui.shell.AdaptiveColumns
import heizige.kk.khatkit.app.core.ui.shell.CenteredContent
import heizige.kk.khatkit.app.core.util.plus
import ui.feice.mochi.theme.MochiDefaults
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import heizige.kk.khatkit.uikit.mochi.MochiMenuRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import heizige.kk.khatkit.uikit.mochi.Toast
import heizige.kk.khatkit.ai.provider.ModelType
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.ai.ModelSelector
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
import heizige.kk.khatkit.app.core.util.getText
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import java.util.Locale
import heizige.kk.khatkit.app.core.ui.icons.utility.contentPaste
import heizige.kk.khatkit.app.core.ui.icons.utility.translate
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiSettingsPageScaffold
import heizige.kk.khatkit.uikit.mochi.MochiHorizontalDivider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import heizige.kk.khatkit.uikit.mochi.MochiMenuPopup
import heizige.kk.khatkit.uikit.mochi.KkFloatingActionButton
import androidx.compose.foundation.layout.navigationBarsPadding
import heizige.kk.khatkit.uikit.mochi.KkProgressIndicator
import heizige.kk.khatkit.uikit.mochi.KkProgressIndicatorType
import ui.feice.mochi.theme.MochiTheme

@Composable
fun TranslatorPage(vm: TranslatorViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val inputText by vm.inputText.collectAsStateWithLifecycle()
    val translatedText by vm.translatedText.collectAsStateWithLifecycle()
    val targetLanguage by vm.targetLanguage.collectAsStateWithLifecycle()
    val translating by vm.translating.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current

    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()

    // 处理错误
    LaunchedEffect(Unit) {
        vm.errorFlow.collect { error ->
            Toast.show(error.message ?: resources.getString(R.string.translator_page_error), isError = true)
        }
    }

    val barScrollState = rememberLazyGridState()
    MochiSettingsPageScaffold(
        contentMaxWidth = Dp.Infinity,
        scrollEdgeProgress = MochiScrollEdgeDefaults.progress(barScrollState),
        title = stringResource(R.string.translator_page_title),
        bottomBar = {
            BottomBar(
                translating = translating,
                onTranslate = {
                    vm.translate()
                },
                onCancelTranslation = {
                    vm.cancelTranslation()
                },
                onLanguageSelected = {
                    vm.updateTargetLanguage(it)
                },
                targetLanguage = targetLanguage
            )
        },
    ) { paddingValues ->
        TranslationPanes(
            state = barScrollState,
            insets = paddingValues,
            input = {
                Md3OutlinedTextFieldWithSlots(
                    value = inputText,
                    onValueChange = { vm.updateInputText(it) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.translator_page_input_placeholder)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        disabledBorderColor = Color.Transparent
                    ),
                    maxLines = 10,
                    textStyle = MochiTheme.textStyles.headlineMedium,
                    shape = MochiTheme.shapes.large
                )

                MochiButton(
                    onClick = {
                        scope.launch {
                            clipboard.getClipEntry()?.clipData?.getText()?.let {
                                vm.updateInputText(it)
                            }
                        }
                    },
                ) {
                    Icon(contentPaste, null)
                    Text(stringResource(R.string.translator_page_paste_text), modifier = Modifier.padding(start = 4.dp))
                }
            },
        ) { sideBySide ->
            MochiBlurCrossfade(translating) { isTranslating ->
                if (isTranslating) {
                    KkProgressIndicator(
                        type = KkProgressIndicatorType.Linear,
                        modifier = Modifier
                            .padding(8.dp)
                            .fillMaxWidth()
                    )
                } else if (!sideBySide) {
                    MochiHorizontalDivider()
                }
            }

            // 翻译结果
            MochiBlurVisibility(visible = translating && translatedText.isBlank()) {
                KkLoadingSkeleton(Modifier.fillMaxWidth().padding(8.dp), rows = 2, avatar = false)
            }
            SelectionContainer {
                Text(
                    text = translatedText.ifEmpty {
                        stringResource(R.string.translator_page_result_placeholder)
                    },
                    style = MochiTheme.textStyles.headlineMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .kkAnimateContentSize()
                        .padding(8.dp)
                )
            }

            MochiBlurVisibility(visible = translatedText.isNotBlank()) {
                MochiButton(
                    onClick = {
                        scope.launch {
                            clipboard.setClipEntry(
                                ClipEntry(
                                    ClipData.newPlainText(
                                        null, translatedText
                                    )
                                )
                            )
                        }
                    },
                ) {
                    Icon(contentPaste, null)
                    Text(stringResource(R.string.translator_page_copy_result), modifier = Modifier.padding(start = 4.dp))
                }
            }
        }
    }
}

@Composable
internal fun TranslationPanes(
    state: LazyGridState,
    insets: PaddingValues,
    input: @Composable () -> Unit,
    result: @Composable (Boolean) -> Unit,
) {
    AdaptiveColumns { sideBySide ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (sideBySide) 2 else 1),
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = insets + PaddingValues(MochiDefaults.PageHorizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(MochiDefaults.SectionSpacing),
            verticalArrangement = Arrangement.spacedBy(MochiDefaults.PageHorizontalPadding),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            item("source") { Column { input() } }
            item("translation") {
                Column(verticalArrangement = Arrangement.spacedBy(MochiDefaults.PageHorizontalPadding)) {
                    result(sideBySide)
                }
            }
        }
    }
}

private val Locales by lazy {
    listOf(
        Locale.SIMPLIFIED_CHINESE,
        Locale.ENGLISH,
        Locale.TRADITIONAL_CHINESE,
        Locale.JAPANESE,
        Locale.KOREAN,
        Locale.FRENCH,
        Locale.GERMAN,
        Locale.ITALIAN,
        Locale("es", "ES")
    )
}

@Composable
private fun LanguageSelector(
    targetLanguage: Locale,
    onLanguageSelected: (Locale) -> Unit
) {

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


    Box(
        modifier = Modifier.padding(horizontal = 4.dp)
    ) {
        // U3d：语言下拉改用 SelectTextField（内部即 MochiContextMenu），与其余下拉同一套菜单。
        SelectTextField(
            value = getLanguageDisplayName(targetLanguage),
            options = Locales,
            onOptionSelected = onLanguageSelected,
            modifier = Modifier.fillMaxWidth(),
            readOnly = true,
            optionToString = { getLanguageDisplayName(it) },
        )

    }
}


/** 语言显示名，与 [LanguageSelector] 内部逻辑一致。 */
@Composable
private fun getLanguageDisplayName(locale: Locale): String {
    return when (locale) {
        Locale.SIMPLIFIED_CHINESE -> stringResource(R.string.language_simplified_chinese)
        Locale.ENGLISH -> stringResource(R.string.language_english)
        Locale.TRADITIONAL_CHINESE -> stringResource(R.string.language_traditional_chinese)
        Locale.JAPANESE -> stringResource(R.string.language_japanese)
        else -> locale.displayLanguage
    }
}

@Composable
private fun BottomBar(
    targetLanguage: Locale,
    onLanguageSelected: (Locale) -> Unit,
    translating: Boolean,
    onTranslate: () -> Unit,
    onCancelTranslation: () -> Unit
) {
    CenteredContent {
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
                .padding(horizontal = MochiDefaults.PageHorizontalPadding, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.weight(1f)) {
                LanguageSelector(targetLanguage, onLanguageSelected)
            }
            KkFloatingActionButton(
                onClick = {
                    if (translating) {
                        onCancelTranslation()
                    } else {
                        onTranslate()
                    }
                },
            ) {
                MochiBlurCrossfade(translating, contentAlignment = Alignment.Center) { isTranslating ->
                    if (isTranslating) {
                        MochiBlurText(
                            text = stringResource(R.string.translator_page_cancel),
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            Icon(
                                translate,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            MochiBlurText(
                                text = stringResource(R.string.translator_page_translate),
                                modifier = Modifier.padding(start = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
