package heizige.kk.khatkit.app.feature.assistant.detail

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.app.LocalPageRoute
import heizige.kk.khatkit.app.R
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.provider.DocumentsContract
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.repository.RoleMemoryConflict
import heizige.kk.khatkit.app.core.data.repository.RoleMemoryDocument
import heizige.kk.khatkit.app.core.data.repository.RoleMemoryRepository
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.uikit.mochi.Toast
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import androidx.compose.runtime.DisposableEffect
import heizige.kk.khatkit.app.PageBackInterceptor
import ui.feice.mochi.basic.MochiBarGroup
import ui.feice.mochi.basic.MochiBarGroupItem
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiDialogTextField
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.MochiTextFieldDefaults
import ui.feice.mochi.basic.Text as MochiText
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListPickerRow
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiTheme

@Composable
internal fun RoleMemoryPanel(
    vm: AssistantDetailViewModel,
    assistant: Assistant,
) {
    val context = LocalContext.current
    val resources = context.resources
    val scope = rememberCoroutineScope()
    var files by remember(assistant.id) { mutableStateOf(listOf("MEMORY.md")) }
    var document by remember(assistant.id) { mutableStateOf<RoleMemoryDocument?>(null) }
    var draft by remember(assistant.id) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var conflict by remember { mutableStateOf<RoleMemoryDocument?>(null) }
    var newTopic by remember { mutableStateOf<String?>(null) }
    var pendingOpen by remember { mutableStateOf<String?>(null) }
    var confirmExit by remember { mutableStateOf(false) }
    val navigator = LocalNavController.current
    val dirty = document != null && draft != document?.content
    // U7a-6：改用 PageBackInterceptor 登记（有未保存改动/正忙时先收返回），不再挂页面级 BackHandler。
    // 登记时带上所在页：只拦本页的返回，压在下面的页里还开着的浮层不会吞掉栈顶页的返回
    val memoryBackTokenRoute = LocalPageRoute.current
    val memoryBackToken = remember { Any() }
    DisposableEffect(dirty, busy) {
        if (dirty || busy) {
            PageBackInterceptor.push(memoryBackToken, memoryBackTokenRoute) {
                if (!busy) confirmExit = true
                true
            }
        } else {
            PageBackInterceptor.pop(memoryBackToken)
        }
        onDispose { PageBackInterceptor.pop(memoryBackToken) }
    }

    suspend fun open(path: String) {
        try {
            document = vm.readRoleMemory(path)
            draft = document!!.content
        } catch (e: Exception) {
            Toast.show(resources.getString(R.string.role_memory_read_failed, e.message))
        }
    }
    fun save(overwrite: Boolean = false) {
        val current = document ?: return
        busy = true
        scope.launch {
            try {
                val saved = vm.saveRoleMemory(current.path, draft, current.version, overwrite)
                document = saved
                draft = saved.content
                files = vm.roleMemoryFiles()
                conflict = null
                Toast.show(resources.getString(R.string.role_memory_saved))
            } catch (e: RoleMemoryConflict) {
                conflict = e.current
            } catch (e: Exception) {
                Toast.show(resources.getString(R.string.role_memory_save_failed, e.message))
            } finally {
                busy = false
            }
        }
    }

    fun transferMemory(uri: android.net.Uri?, importing: Boolean) {
        if (uri == null || busy || dirty) return
        busy = true
        scope.launch {
            try {
                if (importing) {
                    val count = vm.importRoleMemory(context.contentResolver, uri)
                    files = vm.roleMemoryFiles()
                    open(document?.path ?: "MEMORY.md")
                    Toast.show(resources.getQuantityString(R.plurals.role_memory_imported, count, count))
                } else {
                    vm.exportRoleMemory(context.contentResolver, uri)
                    Toast.show(resources.getString(R.string.role_memory_exported))
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.show(resources.getString(if (importing) R.string.role_memory_import_failed else R.string.role_memory_export_failed))
            } finally {
                busy = false
            }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        transferMemory(it, importing = false)
    }
    val importArchive = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        transferMemory(it, importing = true)
    }

    LaunchedEffect(assistant.id) {
        files = vm.roleMemoryFiles()
        open("MEMORY.md")
    }

    MochiLazyCompactTitleScaffold(
        title = stringResource(R.string.role_memory_page_title),
        navigationIcon = {
            MochiBackButton(onClick = {
                if (!busy) {
                    if (dirty) confirmExit = true else navigator.popBackStack()
                }
            })
        },
        actions = {
            MochiBarGroup(navId = "actions") {
                MochiBarGroupItem(
                    onClick = { newTopic = "" },
                    enabled = !busy,
                    navId = "memory.new-topic",
                    contentKey = "add",
                ) {
                    MochiIonicon("add", contentDescription = stringResource(R.string.role_memory_new_topic))
                }
                MochiBarGroupItem(
                    onClick = {
                        val uri = DocumentsContract.buildDocumentUri(
                            context.packageName + ".memory.documents",
                            assistant.id.toString(),
                        )
                        val intent = Intent(Intent.ACTION_VIEW)
                            .setDataAndType(uri, DocumentsContract.Document.MIME_TYPE_DIR)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        try {
                            context.startActivity(intent)
                        } catch (_: android.content.ActivityNotFoundException) {
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                                        .putExtra(DocumentsContract.EXTRA_INITIAL_URI, uri),
                                )
                            } catch (_: android.content.ActivityNotFoundException) {
                                Toast.show(resources.getString(R.string.role_memory_open_folder_failed))
                            }
                        }
                    },
                    enabled = !busy,
                    navId = "memory.open-folder",
                    contentKey = "folder",
                ) {
                    MochiIonicon("folder-open", contentDescription = stringResource(R.string.role_memory_open_folder))
                }
            }
        },
        modifier = Modifier.imePadding(),
    ) {
        val current = document
        val options = (files + listOfNotNull(current?.path)).distinct().toImmutableList()
        item(key = "switches") {
            MochiListSection {
                MochiListRow(
                    title = stringResource(R.string.role_memory_section_title),
                    onClick = {
                        vm.update(assistant.copy(enableMemory = !assistant.enableMemory, useGlobalMemory = false))
                    },
                    trailing = {
                        MochiSwitch(
                            checked = assistant.enableMemory,
                            onCheckedChange = {
                                vm.update(assistant.copy(enableMemory = it, useGlobalMemory = false))
                            },
                        )
                    },
                )
                MochiListRow(
                    title = stringResource(R.string.role_memory_auto_organize),
                    onClick = { vm.update(assistant.copy(autoExtractMemory = !assistant.autoExtractMemory)) },
                    trailing = {
                        MochiSwitch(
                            checked = assistant.autoExtractMemory,
                            onCheckedChange = { vm.update(assistant.copy(autoExtractMemory = it)) },
                        )
                    },
                )
            }
        }
        item(key = "transfer") {
            MochiListSection(footer = stringResource(R.string.role_memory_transfer_hint)) {
                MochiListRow(
                    title = stringResource(R.string.role_memory_export),
                    enabled = !busy && !dirty && current != null,
                    onClick = { export.launch("memory.json") },
                )
                MochiListRow(
                    title = stringResource(R.string.role_memory_import),
                    enabled = !busy && !dirty && current != null,
                    onClick = { importArchive.launch(arrayOf("application/json", "text/plain")) },
                )
            }
        }
        item(key = "file") {
            MochiListSection {
                MochiListPickerRow(
                    title = stringResource(R.string.role_memory_files),
                    options = options,
                    selectedIndex = options.indexOf(current?.path ?: "MEMORY.md"),
                    onSelect = { index ->
                        val path = options[index]
                        if (dirty) pendingOpen = path else scope.launch { open(path) }
                    },
                    leading = { MemoryEntryIcon("folder-open") },
                    enabled = !busy,
                )
                MochiListRow(
                    title = stringResource(R.string.role_memory_reload),
                    leading = { MemoryEntryIcon("refresh") },
                    enabled = !busy,
                    onClick = {
                        val path = document?.path ?: "MEMORY.md"
                        if (dirty) pendingOpen = path
                        else scope.launch {
                            files = vm.roleMemoryFiles()
                            open(path)
                        }
                    },
                )
                MochiListRow(
                    title = stringResource(R.string.role_memory_save),
                    leading = { MemoryEntryIcon("save-outline") },
                    enabled = !busy && dirty,
                    onClick = { save() },
                )
            }
        }
        if (current != null) {
            if (current.path == "MEMORY.md") {
                item(key = "budget") {
                    val loaded = minOf(draft.length, RoleMemoryRepository.CURATED_BUDGET)
                    MochiListCard {
                        Column(
                            Modifier.padding(MochiListDefaults.RowPadding),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(Modifier.fillMaxWidth()) {
                                MochiText(
                                    stringResource(R.string.role_memory_budget),
                                    style = MochiTheme.textStyles.body,
                                    color = MochiTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f).alignByBaseline(),
                                )
                                MochiText(
                                    stringResource(
                                        R.string.role_memory_budget_chars,
                                        loaded,
                                        RoleMemoryRepository.CURATED_BUDGET,
                                    ),
                                    style = MochiTheme.textStyles.subhead,
                                    color = MochiTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.alignByBaseline(),
                                )
                            }
                            MochiProgressBar(loaded.toFloat() / RoleMemoryRepository.CURATED_BUDGET)
                        }
                    }
                }
            }
            item(key = "editor") {
                val label = when {
                    current.path == "MEMORY.md" -> stringResource(R.string.role_memory_curated)
                    current.path.startsWith("daily/") -> stringResource(R.string.role_memory_daily_log)
                    else -> stringResource(R.string.role_memory_topic)
                }
                MochiListSection(
                    header = label,
                    footer = if (busy) {
                        stringResource(R.string.role_memory_saving)
                    } else if (dirty) {
                        stringResource(R.string.role_memory_unsaved)
                    } else {
                        stringResource(R.string.role_memory_chars, current.content.length)
                    },
                ) {
                    MochiTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = EditorMinHeight)
                            .padding(vertical = 6.dp),
                        placeholder = label,
                        enabled = !busy,
                        singleLine = false,
                        maxLines = 22,
                        clearButton = false,
                        textStyle = MochiTheme.textStyles.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        colors = MochiTextFieldDefaults.colors(container = Color.Transparent),
                    )
                }
            }
        }
    }
    if (confirmExit) {
        MochiDialog(
            visible = true,
            onDismissRequest = { confirmExit = false },
            title = stringResource(R.string.role_memory_discard_changes),
            actions = listOf(
                MochiDialogAction(
                    label = stringResource(R.string.role_memory_discard_and_back),
                    role = MochiDialogActionRole.Destructive,
                    onClick = { navigator.popBackStack() },
                ),
                MochiDialogAction(
                    label = stringResource(R.string.role_memory_keep_editing),
                    role = MochiDialogActionRole.Cancel,
                ),
            ).toImmutableList(),
        )
    }
    pendingOpen?.let { target ->
        MochiDialog(
            visible = true,
            onDismissRequest = { pendingOpen = null },
            title = stringResource(R.string.role_memory_discard_changes),
            actions = listOf(
                MochiDialogAction(
                    label = stringResource(R.string.role_memory_discard_and_open),
                    role = MochiDialogActionRole.Destructive,
                    onClick = {
                        scope.launch { open(target) }
                        pendingOpen = null
                    },
                ),
                MochiDialogAction(
                    label = stringResource(R.string.cancel),
                    role = MochiDialogActionRole.Cancel,
                ),
            ).toImmutableList(),
        )
    }
    conflict?.let { latest ->
        MochiDialog(
            visible = true,
            onDismissRequest = { if (!busy) conflict = null },
            dismissOnBack = !busy,
            title = stringResource(R.string.role_memory_file_changed),
            actions = listOf(
                MochiDialogAction(
                    label = stringResource(R.string.role_memory_reload),
                    role = MochiDialogActionRole.Primary,
                    enabled = !busy,
                    onClick = {
                        document = latest
                        draft = latest.content
                        conflict = null
                    },
                ),
                MochiDialogAction(
                    label = stringResource(R.string.role_memory_overwrite_disk),
                    enabled = !busy,
                    onClick = { save(overwrite = true) },
                ),
            ).toImmutableList(),
            content = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                ) {
                    MochiText(
                        stringResource(R.string.role_memory_disk_version),
                        style = MochiTheme.textStyles.titleMedium,
                    )
                    MochiText(
                        latest.content,
                        style = MochiTheme.textStyles.bodyMedium,
                    )
                }
            },
        )
    }
    newTopic?.let { name ->
        MochiDialog(
            visible = true,
            onDismissRequest = { newTopic = null },
            title = stringResource(R.string.role_memory_new_topic),
            actions = listOf(
                MochiDialogAction(
                    label = stringResource(R.string.role_memory_create),
                    role = MochiDialogActionRole.Primary,
                    enabled = Regex("[A-Za-z0-9_-]{1,80}").matches(name),
                    onClick = {
                        val path = "topics/$name.md"
                        newTopic = null
                        if (document?.content != draft) {
                            pendingOpen = path
                        } else {
                            scope.launch { open(path) }
                        }
                    },
                ),
                MochiDialogAction(
                    label = stringResource(R.string.cancel),
                    role = MochiDialogActionRole.Cancel,
                ),
            ).toImmutableList(),
            content = {
                MochiDialogTextField(value = name, onValueChange = { newTopic = it },
                    placeholder = stringResource(R.string.role_memory_filename), autoFocus = false)
            },
        )
    }
}

/** 编辑框最小高度：约 12 行等宽正文（原 minLines = 12） */
private val EditorMinHeight = 240.dp

@Composable
private fun MemoryEntryIcon(icon: String) {
    MochiIonicon(
        name = icon,
        tint = MochiTheme.colorScheme.primary,
        contentDescription = null,
    )
}
