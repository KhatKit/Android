package heizige.kk.khatkit.app.feature.settings.search

import ui.feice.mochi.theme.MochiTheme
import heizige.kk.khatkit.uikit.mochi.Md3TextField
import heizige.kk.khatkit.uikit.mochi.Md3OutlinedTextField
import heizige.kk.khatkit.uikit.mochi.Md3OutlinedTextFieldWithSlots
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import heizige.kk.khatkit.uikit.mochi.SegmentedItem
import heizige.kk.khatkit.uikit.mochi.KkSingleChoiceSegmentedRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import heizige.kk.khatkit.highlight.LocalCodeHighlighter
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
import heizige.kk.khatkit.app.core.ui.components.richtext.HighlightCodeVisualTransformation
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.theme.CustomColors
import heizige.kk.khatkit.app.core.ui.theme.JetbrainsMono
import heizige.kk.khatkit.app.core.ui.theme.LocalDarkMode
import heizige.kk.khatkit.app.core.util.plus
import heizige.kk.khatkit.search.DoubaoSearchMode
import heizige.kk.khatkit.search.SearchCommonOptions
import heizige.kk.khatkit.search.SearchResult
import heizige.kk.khatkit.search.SearchRepository
import heizige.kk.khatkit.search.SearchOptions
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import kotlin.uuid.Uuid
import heizige.kk.khatkit.app.core.ui.icons.utility.delete
import heizige.kk.khatkit.app.core.ui.icons.media.playArrow
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.MochiFormRow
import ui.feice.mochi.basic.MochiTextField
import heizige.kk.khatkit.app.core.ui.components.ui.mochi.Md3SwitchFormRow
import heizige.kk.khatkit.uikit.mochi.KkMultiChoiceSegmentedRow

@Composable
internal fun TavilyOptions(
    options: SearchOptions.TavilyOptions,
    onUpdateOptions: (SearchOptions.TavilyOptions) -> Unit
) {
    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_api_key))
        }
    ) {
        Md3TextField(
            value = options.apiKey,
            onValueChange = {
                onUpdateOptions(options.copy(apiKey = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }

    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_depth))
        }
    ) {
        val depthOptions = listOf("basic", "advanced")
        KkSingleChoiceSegmentedRow(
            items = depthOptions.map { depth ->
                SegmentedItem(
                    label = stringResource(when (depth) {
                        "basic" -> R.string.setting_search_depth_basic
                        "advanced" -> R.string.setting_search_depth_advanced
                        "deep" -> R.string.setting_search_depth_deep
                        else -> R.string.setting_search_depth_standard
                    }),
                    selected = options.depth == depth,
                    onClick = { onUpdateOptions(options.copy(depth = depth)) },
                )
            },
        )
    }
}

@Composable
internal fun ExaOptions(
    options: SearchOptions.ExaOptions,
    onUpdateOptions: (SearchOptions.ExaOptions) -> Unit
) {
    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_api_key))
        }
    ) {
        Md3TextField(
            value = options.apiKey,
            onValueChange = {
                onUpdateOptions(options.copy(apiKey = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }
}

@Composable
internal fun ZhipuOptions(
    options: SearchOptions.ZhipuOptions,
    onUpdateOptions: (SearchOptions.ZhipuOptions) -> Unit
) {
    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_api_key))
        }
    ) {
        Md3TextField(
            value = options.apiKey,
            onValueChange = {
                onUpdateOptions(options.copy(apiKey = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }
}

@Composable
internal fun SearchApiKey(value: String, optional: Boolean = false, onChange: (String) -> Unit) {
    val label = if (optional) R.string.search_detail_api_key_optional else R.string.search_detail_api_key
    MochiFormRow(label = { Text(stringResource(label)) }) {
        MochiTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            secure = true,
        )
    }
}

@Composable
internal fun KimiOptions(options: SearchOptions.KimiOptions, onUpdate: (SearchOptions.KimiOptions) -> Unit) {
    SearchApiKey(options.apiKey) { onUpdate(options.copy(apiKey = it)) }
    MochiFormRow(label = { Text(stringResource(R.string.setting_provider_page_api_base_url)) }) {
        MochiTextField(
            value = options.baseUrl,
            onValueChange = { onUpdate(options.copy(baseUrl = it)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = heizige.kk.khatkit.search.KimiSearchRepository.DEFAULT_BASE_URL,
        )
    }
}

@Composable
internal fun DeepSeekOptions(
    options: SearchOptions.DeepSeekOptions,
    onUpdateOptions: (SearchOptions.DeepSeekOptions) -> Unit
) {
    MochiFormRow(label = { Text(stringResource(R.string.search_detail_api_key)) }) {
        Md3TextField(
            value = options.apiKey,
            onValueChange = { onUpdateOptions(options.copy(apiKey = it)) },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large,
        )
    }
}

@Composable
internal fun DoubaoOptions(
    options: SearchOptions.DoubaoOptions,
    onUpdateOptions: (SearchOptions.DoubaoOptions) -> Unit
) {
    MochiFormRow(label = { Text(stringResource(R.string.search_detail_api_key)) }) {
        Md3TextField(
            value = options.apiKey,
            onValueChange = { onUpdateOptions(options.copy(apiKey = it)) },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }

    MochiFormRow(label = { Text(stringResource(R.string.setting_search_mode)) }) {
        val modes = DoubaoSearchMode.entries
        KkSingleChoiceSegmentedRow(
            items = modes.map { mode ->
                SegmentedItem(
                    label = stringResource(when (mode) {
                        DoubaoSearchMode.GLOBAL -> R.string.setting_search_mode_global
                        DoubaoSearchMode.CUSTOM -> R.string.setting_search_mode_custom
                    }),
                    selected = options.mode == mode,
                    onClick = { onUpdateOptions(options.copy(mode = mode)) },
                )
            },
        )
    }
}

@Composable
internal fun SearXNGOptions(
    options: SearchOptions.SearXNGOptions,
    onUpdateOptions: (SearchOptions.SearXNGOptions) -> Unit
) {
    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_api_url))
        }
    ) {
        Md3TextField(
            value = options.url,
            onValueChange = {
                onUpdateOptions(options.copy(url = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }

    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_engines))
        }
    ) {
        Md3TextField(
            value = options.engines,
            onValueChange = {
                onUpdateOptions(options.copy(engines = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }

    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_language))
        }
    ) {
        Md3TextField(
            value = options.language,
            onValueChange = {
                onUpdateOptions(options.copy(language = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }

    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_username))
        }
    ) {
        Md3TextField(
            value = options.username,
            onValueChange = {
                onUpdateOptions(options.copy(username = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }

    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_password))
        }
    ) {
        Md3TextField(
            value = options.password,
            onValueChange = {
                onUpdateOptions(options.copy(password = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }
}

@Composable
internal fun SearchLinkUpOptions(
    options: SearchOptions.LinkUpOptions,
    onUpdateOptions: (SearchOptions.LinkUpOptions) -> Unit
) {
    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_api_key))
        }
    ) {
        Md3TextField(
            value = options.apiKey,
            onValueChange = {
                onUpdateOptions(options.copy(apiKey = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }

    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_depth))
        }
    ) {
        val depthOptions = listOf("standard", "deep")
        KkSingleChoiceSegmentedRow(
            items = depthOptions.map { depth ->
                SegmentedItem(
                    label = stringResource(when (depth) {
                        "basic" -> R.string.setting_search_depth_basic
                        "advanced" -> R.string.setting_search_depth_advanced
                        "deep" -> R.string.setting_search_depth_deep
                        else -> R.string.setting_search_depth_standard
                    }),
                    selected = options.depth == depth,
                    onClick = { onUpdateOptions(options.copy(depth = depth)) },
                )
            },
        )
    }
}

@Composable
internal fun BraveOptions(
    options: SearchOptions.BraveOptions,
    onUpdateOptions: (SearchOptions.BraveOptions) -> Unit
) {
    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_api_key))
        }
    ) {
        Md3TextField(
            value = options.apiKey,
            onValueChange = {
                onUpdateOptions(options.copy(apiKey = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }
}

@Composable
internal fun SerperOptions(
    options: SearchOptions.SerperOptions,
    onUpdateOptions: (SearchOptions.SerperOptions) -> Unit
) {
    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_api_key))
        }
    ) {
        Md3TextField(
            value = options.apiKey,
            onValueChange = {
                onUpdateOptions(options.copy(apiKey = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }
}

@Composable
internal fun MetasoOptions(
    options: SearchOptions.MetasoOptions,
    onUpdateOptions: (SearchOptions.MetasoOptions) -> Unit
) {
    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_api_key))
        }
    ) {
        Md3TextField(
            value = options.apiKey,
            onValueChange = {
                onUpdateOptions(options.copy(apiKey = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }
}

@Composable
internal fun OllamaOptions(
    options: SearchOptions.OllamaOptions,
    onUpdateOptions: (SearchOptions.OllamaOptions) -> Unit
) {
    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_api_key))
        }
    ) {
        Md3TextField(
            value = options.apiKey,
            onValueChange = {
                onUpdateOptions(options.copy(apiKey = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }
}

@Composable
internal fun PerplexityOptions(
    options: SearchOptions.PerplexityOptions,
    onUpdateOptions: (SearchOptions.PerplexityOptions) -> Unit
) {
    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_api_key))
        }
    ) {
        Md3TextField(
            value = options.apiKey,
            onValueChange = {
                onUpdateOptions(options.copy(apiKey = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }

    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_max_tokens))
        }
    ) {
        Md3TextField(
            value = options.maxTokens?.takeIf { it > 0 }?.toString() ?: "",
            onValueChange = { value ->
                onUpdateOptions(options.copy(maxTokens = value.toIntOrNull()))
            },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = MochiTheme.shapes.large
        )
    }

    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_max_tokens_per_page))
        }
    ) {
        Md3TextField(
            value = options.maxTokensPerPage?.takeIf { it > 0 }?.toString() ?: "",
            onValueChange = { value ->
                onUpdateOptions(options.copy(maxTokensPerPage = value.toIntOrNull()))
            },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = MochiTheme.shapes.large
        )
    }
}

@Composable
internal fun FirecrawlOptions(
    options: SearchOptions.FirecrawlOptions,
    onUpdateOptions: (SearchOptions.FirecrawlOptions) -> Unit
) {
    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_api_key))
        }
    ) {
        Md3TextField(
            value = options.apiKey,
            onValueChange = {
                onUpdateOptions(options.copy(apiKey = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }
}

@Composable
internal fun JinaOptions(
    options: SearchOptions.JinaOptions,
    onUpdateOptions: (SearchOptions.JinaOptions) -> Unit
) {
    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_api_key))
        }
    ) {
        Md3TextField(
            value = options.apiKey,
            onValueChange = {
                onUpdateOptions(options.copy(apiKey = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }

    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_search_url))
        }
    ) {
        Md3TextField(
            value = options.searchUrl,
            onValueChange = {
                onUpdateOptions(options.copy(searchUrl = it.trim()))
            },
            modifier = Modifier.fillMaxWidth(),
            placeholder = stringResource(R.string.setting_search_jina_search_example),
            shape = MochiTheme.shapes.large
        )
    }

    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_scrape_url))
        }
    ) {
        Md3TextField(
            value = options.scrapeUrl,
            onValueChange = {
                onUpdateOptions(options.copy(scrapeUrl = it.trim()))
            },
            modifier = Modifier.fillMaxWidth(),
            placeholder = stringResource(R.string.setting_search_jina_reader_example),
            shape = MochiTheme.shapes.large
        )
    }
}

@Composable
internal fun BochaOptions(
    options: SearchOptions.BochaOptions,
    onUpdateOptions: (SearchOptions.BochaOptions) -> Unit
) {
    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_api_key))
        }
    ) {
        Md3TextField(
            value = options.apiKey,
            onValueChange = {
                onUpdateOptions(options.copy(apiKey = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }

    Md3SwitchFormRow(
        checked = options.summary,
        onCheckedChange = { checked ->
            onUpdateOptions(options.copy(summary = checked))
        },
        label = {
            Text(stringResource(R.string.search_detail_summary))
        },
        description = {
            Text(stringResource(R.string.search_detail_summary_desc))
        },
    )
}

@Composable
internal fun KhatKitOptions(
    options: SearchOptions.KhatKitOptions,
    onUpdateOptions: (SearchOptions.KhatKitOptions) -> Unit
) {
    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_api_key))
        }
    ) {
        Md3TextField(
            value = options.apiKey,
            onValueChange = {
                onUpdateOptions(options.copy(apiKey = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }

    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_depth))
        }
    ) {
        val depthOptions = listOf("standard", "deep")
        KkSingleChoiceSegmentedRow(
            items = depthOptions.map { depth ->
                SegmentedItem(
                    label = stringResource(when (depth) {
                        "basic" -> R.string.setting_search_depth_basic
                        "advanced" -> R.string.setting_search_depth_advanced
                        "deep" -> R.string.setting_search_depth_deep
                        else -> R.string.setting_search_depth_standard
                    }),
                    selected = options.depth == depth,
                    onClick = { onUpdateOptions(options.copy(depth = depth)) },
                )
            },
        )
    }
}

@Composable
internal fun TinyfishOptions(
    options: SearchOptions.TinyfishOptions,
    onUpdateOptions: (SearchOptions.TinyfishOptions) -> Unit
) {
    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_api_key))
        }
    ) {
        Md3TextField(
            value = options.apiKey,
            onValueChange = {
                onUpdateOptions(options.copy(apiKey = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }
}

@Composable
internal fun GrokOptions(
    options: SearchOptions.GrokOptions,
    onUpdateOptions: (SearchOptions.GrokOptions) -> Unit
) {
    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_api_key))
        }
    ) {
        Md3TextField(
            value = options.apiKey,
            onValueChange = {
                onUpdateOptions(options.copy(apiKey = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }

    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_model))
        }
    ) {
        Md3TextField(
            value = options.model,
            onValueChange = {
                onUpdateOptions(options.copy(model = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }

    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_custom_url))
        }
    ) {
        Md3TextField(
            value = options.customUrl,
            onValueChange = {
                onUpdateOptions(options.copy(customUrl = it))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }

    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_system_prompt))
        }
    ) {
        Md3TextField(
            value = options.systemPrompt,
            onValueChange = {
                onUpdateOptions(options.copy(systemPrompt = it))
            },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
            shape = MochiTheme.shapes.large
        )
    }
}

@Composable
internal fun CustomJsOptions(
    options: SearchOptions.CustomJsOptions,
    onUpdateOptions: (SearchOptions.CustomJsOptions) -> Unit
) {
    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_name))
        }
    ) {
        Md3TextField(
            value = options.name,
            onValueChange = {
                onUpdateOptions(options.copy(name = it))
            },
            modifier = Modifier.fillMaxWidth(),
            placeholder = stringResource(R.string.search_detail_custom_search_placeholder),
            shape = MochiTheme.shapes.large
        )
    }

    val highlighter = LocalCodeHighlighter.current
    val darkMode = LocalDarkMode.current

    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_search_script))
        }
    ) {
        Md3OutlinedTextField(
            value = options.searchScript,
            onValueChange = {
                onUpdateOptions(options.copy(searchScript = it))
            },
            modifier = Modifier.fillMaxWidth(),
            minLines = 8,
            maxLines = 20,
            visualTransformation = HighlightCodeVisualTransformation(
                language = "javascript",
                highlighter = highlighter,
                darkMode = darkMode
            ),
            textStyle = MaterialTheme.typography.bodyMedium.merge(fontFamily = JetbrainsMono),
            shape = MochiTheme.shapes.large
        )
    }

    MochiFormRow(
        label = {
            Text(stringResource(R.string.search_detail_scrape_script))
        },
        description = {
            Text(stringResource(R.string.search_detail_scrape_script_desc))
        }
    ) {
        Md3OutlinedTextFieldWithSlots(
            value = options.scrapeScript,
            onValueChange = {
                onUpdateOptions(options.copy(scrapeScript = it))
            },
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
            maxLines = 20,
            placeholder = {
                Text(
                    text = SearchOptions.CustomJsOptions.DEFAULT_SCRAPE_SCRIPT.trimIndent(),
                    style = MaterialTheme.typography.bodyMedium.merge(fontFamily = JetbrainsMono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                )
            },
            visualTransformation = HighlightCodeVisualTransformation(
                language = "javascript",
                highlighter = highlighter,
                darkMode = darkMode
            ),
            textStyle = MaterialTheme.typography.bodyMedium.merge(fontFamily = JetbrainsMono),
            shape = MochiTheme.shapes.large
        )
    }
}
