package heizige.kk.khatkit.app.core.ui.components.ui

import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.uikit.mochi.KkCard
import heizige.kk.khatkit.uikit.mochi.KkSurface
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.launch
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.util.Emoji
import heizige.kk.khatkit.app.core.util.EmojiCategory
import heizige.kk.khatkit.app.core.util.EmojiData
import heizige.kk.khatkit.app.core.di.rememberAppEntryPoint

@Preview
@Composable
fun EmojiPicker(
    modifier: Modifier = Modifier,
    onEmojiSelected: (Emoji) -> Unit = {},
    showSearch: Boolean = true,
    height: Int = 400
) {
    val emojiData = rememberAppEntryPoint().emojiData()
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryIndex by remember { mutableIntStateOf(0) }
    var showModifierPicker by remember { mutableStateOf(false) }
    var selectedEmojiForModifier by remember { mutableStateOf<Emoji?>(null) }
    var modifierVariants by remember { mutableStateOf<List<Emoji>>(emptyList()) }

    val lazyListState: LazyGridState = rememberLazyGridState()
    val coroutineScope = rememberCoroutineScope()

    emojiData.let { data ->
        Box(modifier = modifier) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height.dp)
                    .background(
                        MaterialTheme.colorScheme.surface,
                        MochiTheme.shapes.medium
                    )
                    .padding(8.dp)
            ) {
                val emojiVariants = remember(selectedCategoryIndex, data) {
                    data.categories[selectedCategoryIndex].getEmojiVariants()
                }
                val filteredEmojiVariants = remember(searchQuery, emojiVariants) {
                    if (searchQuery.isBlank()) {
                        emojiVariants
                    } else {
                        emojiVariants.filter { (_, variants) ->
                            variants.any { emoji ->
                                emoji.name.contains(searchQuery, ignoreCase = true) ||
                                    emoji.emoji.contains(searchQuery)
                            }
                        }
                    }
                }
                val emojiGrid: @Composable (Modifier, PaddingValues) -> Unit = { gridModifier, padding ->
                    EmojiGrid(
                        modifier = gridModifier,
                        contentPadding = PaddingValues(
                            start = 4.dp, end = 4.dp, bottom = 4.dp,
                            top = padding.calculateTopPadding() + 4.dp,
                        ),
                        variants = filteredEmojiVariants,
                        gridState = lazyListState,
                        onEmojiSelected = onEmojiSelected,
                        onRequestModifierPicker = { baseEmoji, variants ->
                            selectedEmojiForModifier = baseEmoji
                            modifierVariants = variants
                            showModifierPicker = true
                        },
                    )
                }
                val categoryRow: @Composable () -> Unit = {
                    EmojiCategoryRow(
                        categories = data.categories,
                        selectedCategoryIndex = selectedCategoryIndex,
                        gridState = lazyListState,
                        onSelect = { selectedCategoryIndex = it },
                    )
                }

                KkSearchBarLayout(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    background = MochiTheme.colorScheme.surface,
                    scrollFraction = ui.feice.mochi.navigation.MochiScrollEdgeDefaults.progress(lazyListState),
                    searchBar = {
                        if (showSearch) {
                            KkSearchBar(
                                query = searchQuery,
                                onQueryChange = { searchQuery = it },
                                placeholder = stringResource(R.string.emoji_picker_search_placeholder),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        categoryRow()
                    },
                ) { padding ->
                    emojiGrid(Modifier.fillMaxSize(), padding)
                }
            }

            // Modifier picker popup
            if (showModifierPicker && selectedEmojiForModifier != null) {
                EmojiModifierPicker(
                    variants = modifierVariants,
                    onEmojiSelected = { emoji ->
                        onEmojiSelected(emoji)
                        showModifierPicker = false
                        selectedEmojiForModifier = null
                    },
                    onDismiss = {
                        showModifierPicker = false
                        selectedEmojiForModifier = null
                    }
                )
            }
        }
    }
}

/**
 * 表情分类栏。折叠态与搜索展开态共用一份实现，只有宿主容器不同。
 */
@Composable
private fun EmojiCategoryRow(
    categories: List<EmojiCategory>,
    selectedCategoryIndex: Int,
    gridState: LazyGridState,
    onSelect: (Int) -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()
    val categoryState = rememberLazyListState()
    LazyRow(
        state = categoryState,
        modifier = Modifier
            .fillMaxWidth()
            // U8：分类横向滚动两侧淡出，和 Mochi 示例的滚动边缘一致。
            .mochiScrollFadeMask(categoryState, extent = 12.dp, vertical = false)
            .padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        items(categories.size) { index ->
            val category = categories[index]
            val isSelected = selectedCategoryIndex == index

            KkCard(
                modifier = Modifier
                    .clickable {
                        onSelect(index)
                        coroutineScope.launch { gridState.animateScrollToItem(0) }
                    }
                    .clip(MochiTheme.shapes.largeIncreased),
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                )
            ) {
                Text(
                    text = when (category.name) {
                        "Smileys & Emotion" -> "\uD83D\uDE03"
                        "People & Body" -> "\uD83D\uDC64"
                        "Component" -> "\uD83E\uDDF4"
                        "Animals & Nature" -> "\uD83C\uDC3B"
                        "Food & Drink" -> "\uD83C\uDF5B"
                        "Travel & Places" -> "\uD83C\uDF04"
                        "Activities" -> "\uD83C\uDFA3"
                        "Objects" -> "\uD83D\uDCBB"
                        "Symbols" -> "\uD83C\uDF00"
                        "Flags" -> "\uD83D\uDEA9"
                        else -> category.name
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

/**
 * 表情网格。折叠态与搜索展开态共用一份实现，只有 [modifier] 不同。
 */
@Composable
private fun EmojiGrid(
    variants: Map<Emoji, List<Emoji>>,
    gridState: LazyGridState,
    onEmojiSelected: (Emoji) -> Unit,
    onRequestModifierPicker: (Emoji, List<Emoji>) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(4.dp),
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 40.dp),
        state = gridState,
        modifier = modifier,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        items(variants.toList(), key = { it.first.emoji }) { (baseEmoji, emojiGroup) ->
            EmojiItem(
                emoji = baseEmoji,
                hasVariants = emojiGroup.size > 1,
                onClick = { onEmojiSelected(baseEmoji) },
                onLongClick = if (emojiGroup.size > 1) {
                    { onRequestModifierPicker(baseEmoji, emojiGroup) }
                } else null
            )
        }
    }
}

@Composable
private fun EmojiItem(
    emoji: Emoji,
    hasVariants: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .clip(MochiTheme.shapes.small)
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(
                    alpha = if (hasVariants) 0.5f else 0.3f
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = emoji.emoji,
            fontSize = MochiTheme.textStyles.titleLarge.fontSize,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun EmojiModifierPicker(
    variants: List<Emoji>,
    onEmojiSelected: (Emoji) -> Unit,
    onDismiss: () -> Unit
) {
    Popup(
        onDismissRequest = onDismiss,
        properties = PopupProperties(
            focusable = true,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        KkSurface(
            modifier = Modifier
                .wrapContentSize()
                .padding(16.dp),
            shape = MochiTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.emoji_picker_select_skin_tone),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                val horizontalListState = rememberLazyListState()
                LazyRow(
                    modifier = Modifier.mochiScrollFadeMask(horizontalListState, vertical = false),
                    state = horizontalListState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    flingBehavior = MochiScrollDefaults.flingBehavior(),
                ) {
                    items(variants) { variant ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clickable { onEmojiSelected(variant) }
                                .clip(MochiTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = variant.emoji,
                                fontSize = MochiTheme.textStyles.headlineSmall.fontSize,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}
