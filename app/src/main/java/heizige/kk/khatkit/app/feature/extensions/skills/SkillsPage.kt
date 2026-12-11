package heizige.kk.khatkit.app.feature.extensions.skills

import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import heizige.kk.khatkit.app.core.ui.components.ui.kkScrollEdgeFade
import heizige.kk.khatkit.app.core.ui.components.ui.InlineCardGroup
import ui.feice.mochi.basic.MochiDropdown
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.rememberMochiSheetState
import heizige.kk.khatkit.uikit.mochi.kkBarButtonColors
import heizige.kk.khatkit.uikit.mochi.Md3OutlinedTextFieldWithSlots
import ui.feice.mochi.basic.MochiSearchBar
import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed as lazyItemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import heizige.kk.khatkit.app.core.ui.components.ui.AppDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import heizige.kk.khatkit.uikit.mochi.MochiMenuRow
import heizige.kk.khatkit.uikit.mochi.MochiMenuPopup
import heizige.kk.khatkit.uikit.mochi.MochiOptionItem
import heizige.kk.khatkit.uikit.mochi.KkActivityIndicator
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet
import heizige.kk.khatkit.uikit.mochi.Toast
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.files.InvalidSkillDir
import heizige.kk.khatkit.app.core.data.files.InvalidSkillReason
import heizige.kk.khatkit.app.core.data.files.SkillMetadata
import heizige.kk.khatkit.app.core.data.files.SkillValidationError
import heizige.kk.khatkit.app.core.data.files.SkillValidationException
import heizige.kk.khatkit.app.core.data.files.SkillValidator
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.ui.components.nav.BackButton
import heizige.kk.khatkit.app.core.ui.components.ui.RikkaConfirmDialog
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.theme.listCardStyle
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import heizige.kk.khatkit.app.core.ui.icons.utility.add
import heizige.kk.khatkit.app.core.ui.icons.utility.delete
import heizige.kk.khatkit.app.core.ui.icons.files.download
import heizige.kk.khatkit.app.core.ui.icons.utility.extension
import heizige.kk.khatkit.app.core.ui.icons.navigation.moreVert
import heizige.kk.khatkit.app.core.ui.icons.files.uploadFile
import heizige.kk.khatkit.app.core.ui.icons.utility.warning
import heizige.kk.khatkit.app.core.ui.shell.MochiSettingsPageScaffold
import ui.feice.mochi.theme.MochiTheme

@Composable
fun SkillsPage() {
    val navController = LocalNavController.current
    val vm = hiltViewModel<SkillsViewModel>()
    val skills by vm.skills.collectAsStateWithLifecycle()
    val invalidSkillDirs by vm.invalidSkillDirs.collectAsStateWithLifecycle()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val skillsPageImportSuccess = stringResource(R.string.skills_page_import_success)
    val skillsPageImportFailed = stringResource(R.string.skills_page_import_failed)
    val skillsPageSaveFailed = stringResource(R.string.skills_page_save_failed)
    val importSheet = rememberMochiSheetState()
    var form by rememberSaveable { mutableStateOf<SkillImportSource?>(null) }
    var formVisible by rememberSaveable { mutableStateOf(false) }
    var formSession by rememberSaveable { mutableIntStateOf(0) }
    var deleteTarget by remember { mutableStateOf<SkillMetadata?>(null) }
    var invalidDeleteTarget by remember { mutableStateOf<InvalidSkillDir?>(null) }
    val fileImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        vm.importSkillFromFile(uri) { success, message ->
            if (success) {
                Toast.show(String.format(skillsPageImportSuccess, message))
            } else {
                Toast.show(String.format(skillsPageImportFailed, message))
            }
        }
    }

    val visibleSkills = skills.filter {
        searchQuery.isBlank() || it.name.contains(searchQuery, true) || it.description.contains(searchQuery, true)
    }
    val visibleInvalidSkillDirs = remember(invalidSkillDirs, searchQuery) {
        invalidSkillDirs.filter { searchQuery.isBlank() || it.dirName.contains(searchQuery, true) }
    }
    // 技能列表：折叠态挂在页面里，展开态搬进搜索框的全屏槽，所以抽成 lambda 复用。
    val skillsList: @Composable (Modifier) -> Unit = { listModifier ->
        // 与助手/提供商列表同款分组：整列看着是一张卡片，圆角按 index/count 逐项算
        // （首项只圆上边、末项只圆下边、中间项直角），项间距取全局列表卡片样式。
        // 不能换成 CardGroup —— 那会把所有项收进一个 Column，就没了「每项一个 lazy item」
        // 和稳定 key。横向留白一律由调用点给（折叠态走 listPadding，展开态自己补 16dp）；
        // LazyColumn 自己不再给 contentPadding，否则会和 listPadding 叠成 32dp。
        val cards = listCardStyle()
        LazyColumn(
            // 搜索栏 / 筛选条是固定的，交界渐隐加在它下面的列表上（这一页骨架级的关了）
            modifier = listModifier,
            verticalArrangement = Arrangement.spacedBy(cards.gap),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
        ) {
            if (visibleSkills.isEmpty()) {
                item { SkillsEmptyState() }
            } else {
                lazyItemsIndexed(visibleSkills, key = { _, skill -> skill.skillDir.absolutePath }) { index, skill ->
                    SkillCard(
                        skill = skill,
                        shape = cards.indexedShape(index, visibleSkills.size),
                        onClick = { navController.navigate(Screen.SkillDetail(skill.name)) },
                        onDelete = { deleteTarget = skill },
                    )
                }
            }

            // 空目录、缺少 SKILL.md 等无法识别的目录不会出现在技能列表里，单独列出供清理
            if (visibleInvalidSkillDirs.isNotEmpty()) {
                item(key = "invalid_skill_dirs_title") {
                    Text(
                        text = stringResource(R.string.skills_page_invalid_dirs_title),
                        style = MochiTheme.textStyles.footnote,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = cards.gap, bottom = 4.dp),
                    )
                }
                lazyItemsIndexed(
                    visibleInvalidSkillDirs,
                    key = { _, dir -> "invalid_dir_${dir.dirName}" },
                ) { index, dir ->
                    InvalidSkillDirCard(
                        dir = dir,
                        shape = cards.indexedShape(index, visibleInvalidSkillDirs.size),
                        onDelete = { invalidDeleteTarget = dir },
                    )
                }
            }
        }
    }

    MochiSettingsPageScaffold(
        scrollUnderTopBar = false,
        // 正文里有固定的搜索栏 / 工具条 / 全屏视图，骨架级的交界渐隐会糊到它们
        edgeFade = false,
        title = stringResource(R.string.skills_page_title),
        scrollBehavior = scrollBehavior,
        actions = {
            MochiBarIconButton(onClick = importSheet::show, navId = "skills.add", colors = kkBarButtonColors()) {
                Icon(add, contentDescription = stringResource(R.string.skills_page_add_title))
            }
        },
    ) { innerPadding ->
        // Scaffold 的 innerPadding 挂在**整列**上（助手列表 / 提供商列表 / 搜索页同款），
        // 不再塞进列表自己的 padding：以前搜索框留在 y=0 被顶栏压住，列表却整体下移了
        // 一个顶栏高度，于是「搜索框下方到首项」空出一大块（顶栏高 + 16dp）。
        // 现在只留设计留白：top=8dp，与 ProviderList 的 vertical=8dp 同一口径。
        val listPadding = Modifier.padding(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            // 底部 16 + 72 是滚动末端留白，保持原值。
            bottom = 16.dp + 72.dp,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            MochiSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = stringResource(R.string.skills_page_search_placeholder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            skillsList(
                Modifier
                    .fillMaxSize()
                    .then(listPadding),
            )
        }
    }

    SkillImportSheet(importSheet) { source ->
        when (source) {
            SkillImportSource.File -> fileImportLauncher.launch(
                arrayOf("text/*", "application/zip", "application/x-zip-compressed", "application/octet-stream")
            )
            SkillImportSource.Manual, SkillImportSource.GitHub -> {
                formSession++
                form = source
                formVisible = true
            }
        }
    }

    // Keep the outgoing form/draft for Mochi's exit. Even the same source gets a fresh session on reopen.
    key(formSession) {
        val session = formSession
        when (form) {
            SkillImportSource.Manual -> AddSkillDialog(
                visible = formVisible, onDismiss = { formVisible = false },
                onConfirm = { name, content, done ->
                    vm.saveSkill(name, content) { success ->
                        done()
                        if (success && formSession == session) formVisible = false
                        if (!success) Toast.show(skillsPageSaveFailed)
                    }
                },
            )
            SkillImportSource.GitHub -> ImportSkillDialog(
                visible = formVisible, onDismiss = { formVisible = false },
                onConfirm = { url, done ->
                    vm.importSkillFromGitHub(url) { success, message ->
                        done()
                        if (success && formSession == session) formVisible = false
                        Toast.show(String.format(if (success) skillsPageImportSuccess else skillsPageImportFailed, message))
                    }
                },
            )
            else -> Unit
        }
    }

    RikkaConfirmDialog(
        show = deleteTarget != null,
        title = stringResource(R.string.skills_page_delete_title),
        confirmText = stringResource(R.string.delete),
        dismissText = stringResource(R.string.cancel),
        onConfirm = {
            deleteTarget?.let { vm.deleteSkill(it) }
            deleteTarget = null
        },
        onDismiss = { deleteTarget = null },
    ) {
        Text(stringResource(R.string.skills_page_delete_message, deleteTarget?.name ?: ""))
    }

    // 异常目录（空目录 / 缺 SKILL.md 等）的删除：删的是整个目录
    RikkaConfirmDialog(
        show = invalidDeleteTarget != null,
        title = stringResource(R.string.skills_page_delete_dir_title),
        confirmText = stringResource(R.string.delete),
        dismissText = stringResource(R.string.cancel),
        onConfirm = {
            invalidDeleteTarget?.let { vm.deleteInvalidSkillDir(it.dirName) }
            invalidDeleteTarget = null
        },
        onDismiss = { invalidDeleteTarget = null },
    ) {
        Text(stringResource(R.string.skills_page_delete_dir_message, invalidDeleteTarget?.dirName.orEmpty()))
    }
}

/** 技能列表为空时的占位（图标 + 标题 + 提示），折叠态与展开态共用。 */
@Composable
private fun SkillsEmptyState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = extension,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MochiTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.skills_page_empty_title),
            style = MochiTheme.textStyles.body,
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.skills_page_empty_hint),
            style = MochiTheme.textStyles.body,
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SkillCard(
    skill: SkillMetadata,
    shape: Shape,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    // 与助手/提供商列表同一套口径：底色、内边距、按压反馈全交给 MochiOptionItem，
    // 行内容只走插槽（leading 图标 / 标题 / 摘要 / 尾部徽标或更多菜单）。
    MochiOptionItem(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        leadingContent = {
            Icon(
                imageVector = extension,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MochiTheme.colorScheme.primary,
            )
        },
        titleContent = {
            Text(
                text = skill.name,
                style = MochiTheme.textStyles.titleMedium,
            )
        },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = skill.description,
                    style = MochiTheme.textStyles.body,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
                if (!skill.compatibility.isNullOrBlank()) {
                    Text(
                        text = skill.compatibility,
                        style = MochiTheme.textStyles.labelSmall,
                        color = MochiTheme.colorScheme.tertiary,
                    )
                }
            }
        },
        trailingContent = {
            if (skill.builtin) {
                Text(
                    text = stringResource(R.string.skills_page_builtin_badge),
                    style = MochiTheme.textStyles.labelSmall,
                    color = MochiTheme.colorScheme.secondary,
                )
            } else {
                // 内置技能只读，不提供删除
                Box {
                    MochiDropdown(
                        expanded = menuExpanded,
                        onExpandedChange = { menuExpanded = it },
                        items = kotlinx.collections.immutable.persistentListOf(
                            MochiItem(
                                label = stringResource(R.string.delete),
                                destructive = true,
                                icon = { color -> Icon(delete, contentDescription = null, tint = color) },
                            ),
                        ),
                        onItemClick = {
                            menuExpanded = false
                            onDelete()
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
            }
        },
    )
}

@Composable
private fun invalidSkillReasonText(reason: InvalidSkillReason): String = stringResource(
    when (reason) {
        InvalidSkillReason.MissingSkillMd -> R.string.skills_page_invalid_reason_missing_skill_md
        InvalidSkillReason.MissingName -> R.string.skills_page_invalid_reason_missing_name
        InvalidSkillReason.MissingDescription -> R.string.skills_page_invalid_reason_missing_description
        InvalidSkillReason.ReadFailed -> R.string.skills_page_invalid_reason_read_failed
    }
)

// 页面和 SkillsViewModel 的导入提示共用
@get:StringRes
internal val SkillValidationError.messageRes: Int
    get() = when (this) {
        SkillValidationError.MissingName -> R.string.skills_page_name_error
        SkillValidationError.NameHasSurroundingWhitespace -> R.string.skills_page_name_whitespace_error
        SkillValidationError.NameTooLong -> R.string.skills_page_name_too_long_error
        SkillValidationError.NameStartsWithDot -> R.string.skills_page_name_dot_error
        SkillValidationError.NameHasInvalidChars -> R.string.skills_page_name_invalid_chars_error
        SkillValidationError.MissingDescription -> R.string.skills_page_description_error
    }

internal val SkillValidationError.formatArgs: Array<Any>
    get() = if (this == SkillValidationError.NameTooLong) {
        arrayOf(SkillValidator.MAX_NAME_LENGTH)
    } else {
        emptyArray()
    }

/** 无法识别为技能的目录（空目录 / 缺 SKILL.md 等）一行：显示目录名与原因，行尾可删。 */
@Composable
private fun InvalidSkillDirCard(
    dir: InvalidSkillDir,
    shape: Shape,
    onDelete: () -> Unit,
) {
    MochiOptionItem(
        onClick = onDelete,
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        leadingContent = {
            Icon(
                imageVector = warning,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MochiTheme.colorScheme.error,
            )
        },
        titleContent = {
            Text(
                text = dir.dirName,
                style = MochiTheme.textStyles.titleMedium,
                maxLines = 1,
            )
        },
        supportingContent = {
            Text(
                text = invalidSkillReasonText(dir.reason),
                style = MochiTheme.textStyles.body,
                color = MochiTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
        },
        trailingContent = {
            Icon(
                imageVector = delete,
                contentDescription = stringResource(R.string.delete),
                modifier = Modifier.size(20.dp),
                tint = MochiTheme.colorScheme.error,
            )
        },
    )
}

private enum class SkillImportSource { Manual, File, GitHub }

@Composable
private fun SkillImportSheet(
    state: MochiSheetState,
    onSelected: (SkillImportSource) -> Unit,
) {
    var pending by remember { mutableStateOf<SkillImportSource?>(null) }
    fun choose(source: SkillImportSource) {
        if (!state.isVisible || pending != null) return
        pending = source
        state.hide()
    }
    PrimaryBottomSheet(
        state = state,
        title = stringResource(R.string.skills_page_add_title),
        imageVector = extension,
        // Native dismissal runs after the exit. Back/outside leaves pending empty.
        onDismiss = {
            val selected = pending
            pending = null
            if (selected != null) onSelected(selected)
        },
    ) {
        // 弹窗里这三个入口同属一组「选项行」：项间距与逐项圆角走全局列表卡片样式
        // （首项只圆上边、末项只圆下边），与页面里的技能卡片同一套口径。
        val cards = listCardStyle()
        val count = 3
        InlineCardGroup(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
        ) {
            SkillImportSheetItem(
                shape = cards.indexedShape(0, count),
                icon = { Icon(add, contentDescription = null) },
                text = stringResource(R.string.skills_page_add_manually),
                onClick = { choose(SkillImportSource.Manual) },
            )
            SkillImportSheetItem(
                shape = cards.indexedShape(1, count),
                icon = { Icon(uploadFile, contentDescription = null) },
                text = stringResource(R.string.skills_page_import_from_file),
                onClick = { choose(SkillImportSource.File) },
            )
            SkillImportSheetItem(
                shape = cards.indexedShape(2, count),
                icon = { Icon(download, contentDescription = null) },
                text = stringResource(R.string.skills_page_import_from_github),
                onClick = { choose(SkillImportSource.GitHub) },
            )
        }
    }
}

@Composable
private fun SkillImportSheetItem(
    shape: Shape,
    icon: @Composable () -> Unit,
    text: String,
    onClick: () -> Unit,
) {
    // 与技能卡片同款：底色、内边距、按压反馈都交给 MochiOptionItem，行内容只走插槽；
    // 圆角由调用点按 index/count 算好传进来（本组件不猜自己在组里的位置）。
    MochiOptionItem(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        leadingContent = icon,
        titleContent = { Text(text) },
    )
}

@Composable
private fun AddSkillDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, content: String, done: () -> Unit) -> Unit,
) {
    var content by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    // 目录名直接取 name，所以这里用 SkillValidator 校验它能不能原样当目录名
    val validation = remember(content) { SkillValidator.validate(content) }
    val name = validation.getOrNull()
    val validationError = (validation.exceptionOrNull() as? SkillValidationException)?.error
    val nameError = content.isNotBlank() && name == null

    AppDialog(
        visible = visible,
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(R.string.skills_page_add_title)) },
        text = {
            Md3OutlinedTextFieldWithSlots(
                value = content,
                enabled = !saving,
                onValueChange = { content = it },
                label = { Text(stringResource(R.string.skills_page_skill_content_label)) },
                placeholder = {
                    Text(
                        "---\nname: my-skill\ndescription: \"...\"\n---\n\n" +
                            stringResource(R.string.skills_page_skill_body_placeholder),
                        fontFamily = FontFamily.Monospace,
                    )
                },
                supportingText = {
                    if (nameError) Text(
                        validationError?.let { stringResource(it.messageRes, *it.formatArgs) }
                            ?: stringResource(R.string.skills_page_name_error),
                        color = MochiTheme.colorScheme.error
                    )
                    else if (name != null) Text(stringResource(R.string.skills_page_skill_name, name))
                    else Text(stringResource(R.string.skills_page_paste_hint))
                },
                isError = nameError,
                minLines = 8,
                maxLines = 14,
                textStyle = MochiTheme.textStyles.body.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth(),
                shape = MochiTheme.shapes.large
            )
        },
        confirmButton = {
            MochiTextButton(
                onClick = { if (name != null && !saving) { saving = true; onConfirm(name, content) { saving = false } } },
                enabled = visible && name != null && !saving,
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.skills_page_save))
            }
        },
        dismissButton = {
            MochiTextButton(onClick = onDismiss, enabled = !saving, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun ImportSkillDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (repoUrl: String, done: () -> Unit) -> Unit,
) {
    var url by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    AppDialog(
        visible = visible,
        onDismissRequest = { if (!loading) onDismiss() },
        title = { Text(stringResource(R.string.skills_page_import_from_github)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.skills_page_import_description),
                    style = MochiTheme.textStyles.body,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
                Md3OutlinedTextFieldWithSlots(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.skills_page_repo_url_label)) },
                    placeholder = { Text("https://github.com/owner/repo", fontFamily = FontFamily.Monospace) },
                    supportingText = { Text(stringResource(R.string.skills_page_repo_url_hint)) },
                    singleLine = true,
                    enabled = !loading,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                    shape = MochiTheme.shapes.large
                )
                if (loading) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        KkActivityIndicator(size = 16.dp)
                        Text(
                            stringResource(R.string.skills_page_downloading),
                            style = MochiTheme.textStyles.body
                        )
                    }
                    KkLoadingSkeleton(rows = 2, avatar = false, card = false)
                }
            }
        },
        confirmButton = {
            MochiTextButton(
                onClick = {
                    if (!loading) {
                        loading = true
                        onConfirm(url) { loading = false }
                    }
                },
                enabled = visible && url.isNotBlank() && !loading,
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.skills_page_import_confirm))
            }
        },
        dismissButton = {
            MochiTextButton(onClick = onDismiss, enabled = !loading, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.cancel)) }
        },
    )
}
