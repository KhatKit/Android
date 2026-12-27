package heizige.kk.khatkit.app.feature.extensions

import androidx.compose.runtime.CompositionLocalProvider
import ui.feice.mochi.navigation.LocalMochiBottomBarInset
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold

import androidx.compose.foundation.lazy.rememberLazyListState
import ui.feice.mochi.navigation.MochiScrollEdgeDefaults

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.uikit.mochi.KkGroupedColumn
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.basic.MochiDropdown
import ui.feice.mochi.basic.MochiItem
import heizige.kk.khatkit.uikit.mochi.Md3OutlinedTextFieldWithSlots
import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed as lazyItemsIndexed
import heizige.kk.khatkit.app.core.ui.components.ui.AppDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import heizige.kk.khatkit.uikit.mochi.MochiMenuRow
import heizige.kk.khatkit.uikit.mochi.MochiMenuPopup
import heizige.kk.khatkit.uikit.mochi.MochiOptionItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.model.QuickMessage
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
import heizige.kk.khatkit.app.core.ui.components.ui.RikkaConfirmDialog
import heizige.kk.khatkit.app.core.ui.theme.listCardStyle
import heizige.kk.khatkit.app.core.util.plus
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import heizige.kk.khatkit.app.core.ui.icons.utility.add
import heizige.kk.khatkit.app.core.ui.icons.automation.bolt
import heizige.kk.khatkit.app.core.ui.icons.utility.delete
import heizige.kk.khatkit.app.core.ui.icons.utility.edit
import heizige.kk.khatkit.app.core.ui.icons.navigation.moreVert
import heizige.kk.khatkit.app.core.ui.components.ui.MochiFab
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import heizige.kk.khatkit.app.core.ui.components.ui.MochiFabDefaults
import heizige.kk.khatkit.app.core.ui.shell.MochiSettingsPageScaffold
import ui.feice.mochi.theme.MochiTheme

@Composable
fun QuickMessagesPage(vm: QuickMessagesViewModel = hiltViewModel()) {
    val settings = vm.settings.collectAsStateWithLifecycle().value
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<QuickMessage?>(null) }
    var deleteTarget by remember { mutableStateOf<QuickMessage?>(null) }

    val listState = rememberLazyListState()
    val cards = listCardStyle()
    val fabInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + MochiFabDefaults.stackHeight()
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalMochiBottomBarInset provides fabInset) {
            MochiLazyCompactTitleScaffold(
                title = stringResource(R.string.assistant_page_quick_messages),
                listState = listState,
                navigationIcon = { BackButton() },
                contentSpacing = cards.gap,
            ) {
                if (settings.quickMessages.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = bolt,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MochiTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(R.string.quick_messages_page_empty_title),
                                style = MochiTheme.textStyles.body,
                                color = MochiTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(R.string.quick_messages_page_empty_hint),
                                style = MochiTheme.textStyles.body,
                                color = MochiTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                lazyItemsIndexed(settings.quickMessages, key = { _, quickMessage -> quickMessage.id }) { index, quickMessage ->
                    KkGroupedColumn(
                        shape = cards.indexedShape(index, settings.quickMessages.size),
                        containerColor = MochiListDefaults.colors().container,
                        topDivider = index > 0 && cards.gap == 0.dp,
                    ) {
                        QuickMessageItem(
                            quickMessage = quickMessage,
                            shape = cards.indexedShape(index, settings.quickMessages.size),
                            onEdit = { editTarget = quickMessage },
                            onDelete = { deleteTarget = quickMessage },
                        )
                    }
                }
            }
        }
        MochiFab(
            icon = add,
            contentDescription = stringResource(R.string.quick_messages_page_add_title),
            onClick = { showAddDialog = true },
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp),
        )
    }

    if (showAddDialog) {
        EditQuickMessageDialog(
            title = stringResource(R.string.quick_messages_page_add_title),
            initialQuickMessage = null,
            onDismiss = { showAddDialog = false },
            onConfirm = { title, content ->
                vm.addQuickMessage(title, content)
                showAddDialog = false
            },
        )
    }

    editTarget?.let { quickMessage ->
        EditQuickMessageDialog(
            title = stringResource(R.string.quick_messages_page_edit_title),
            initialQuickMessage = quickMessage,
            onDismiss = { editTarget = null },
            onConfirm = { title, content ->
                vm.updateQuickMessage(
                    quickMessage.copy(
                        title = title,
                        content = content,
                    )
                )
                editTarget = null
            },
        )
    }

    RikkaConfirmDialog(
        show = deleteTarget != null,
        title = stringResource(R.string.quick_messages_page_delete_title),
        confirmText = stringResource(R.string.delete),
        dismissText = stringResource(R.string.cancel),
        onConfirm = {
            deleteTarget?.let { vm.deleteQuickMessage(it.id) }
            deleteTarget = null
        },
        onDismiss = { deleteTarget = null },
    ) {
        Text(stringResource(R.string.quick_messages_page_delete_message, deleteTarget?.title ?: ""))
    }
}

@Composable
private fun QuickMessageItem(
    quickMessage: QuickMessage,
    shape: Shape,
    modifier: Modifier = Modifier,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    MochiOptionItem(
        // 整行原本就不可点（编辑/删除都走右侧「更多」菜单），所以传 null：
        // 两种风格下都是纯信息行，没有按压回弹。底色走组件默认，不再自己上 cardColors。
        onClick = null,
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        leadingContent = {
            Icon(
                imageVector = bolt,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MochiTheme.colorScheme.primary,
            )
        },
        titleContent = {
            Text(
                text = quickMessage.title.ifBlank { stringResource(R.string.quick_messages_page_untitled) },
                style = MochiTheme.textStyles.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Text(
                text = quickMessage.content.ifBlank { stringResource(R.string.quick_messages_page_empty_content) },
                style = MochiTheme.textStyles.body,
                color = MochiTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingContent = {
            Box {
                MochiDropdown(
                    expanded = menuExpanded,
                    onExpandedChange = { menuExpanded = it },
                    items = kotlinx.collections.immutable.persistentListOf(
                        MochiItem(
                            label = stringResource(R.string.edit),
                            icon = { color -> Icon(edit, contentDescription = null, tint = color) },
                        ),
                        MochiItem(
                            label = stringResource(R.string.delete),
                            destructive = true,
                            icon = { color -> Icon(delete, contentDescription = null, tint = color) },
                        ),
                    ),
                    onItemClick = { index ->
                        menuExpanded = false
                        when (index) {
                            0 -> onEdit()
                            1 -> onDelete()
                        }
                    },
                    onClick = { menuExpanded = !menuExpanded },
                    buttonContent = {
                        Icon(
                            imageVector = moreVert,
                            contentDescription = stringResource(R.string.skills_page_more_actions),
                        )
                    },
                )
            }
        },
    )
}

@Composable
private fun EditQuickMessageDialog(
    title: String,
    initialQuickMessage: QuickMessage?,
    onDismiss: () -> Unit,
    onConfirm: (title: String, content: String) -> Unit,
) {
    var quickMessageTitle by rememberSaveable(initialQuickMessage?.id) {
        mutableStateOf(initialQuickMessage?.title ?: "")
    }
    var quickMessageContent by rememberSaveable(initialQuickMessage?.id) {
        mutableStateOf(initialQuickMessage?.content ?: "")
    }

    AppDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Md3OutlinedTextFieldWithSlots(
                    value = quickMessageTitle,
                    onValueChange = { quickMessageTitle = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.assistant_page_quick_message_title)) },
                    singleLine = true,
                    shape = MochiTheme.shapes.large
                )
                Md3OutlinedTextFieldWithSlots(
                    value = quickMessageContent,
                    onValueChange = { quickMessageContent = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.assistant_page_quick_message_content)) },
                    minLines = 4,
                    maxLines = 8,
                    shape = MochiTheme.shapes.large
                )
            }
        },
        confirmButton = {
            MochiTextButton(
                onClick = { onConfirm(quickMessageTitle.trim(), quickMessageContent.trim()) },
                enabled = quickMessageTitle.isNotBlank() && quickMessageContent.isNotBlank(),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.assistant_page_save))
            }
        },
        dismissButton = {
            MochiTextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
