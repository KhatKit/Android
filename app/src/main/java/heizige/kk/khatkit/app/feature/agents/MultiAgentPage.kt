package heizige.kk.khatkit.app.feature.agents

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.LocalKkNavController
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.util.navigateToChatPage
import heizige.kk.khatkit.app.feature.assistant.AssistantViewModel
import heizige.kk.khatkit.app.feature.chat.*
import heizige.kk.khatkit.app.feature.chat.components.ai.ChatInputBar
import heizige.kk.khatkit.uikit.mochi.KkSkeleton
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.*
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.shape.MochiCapsule
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import kotlin.uuid.Uuid

@Composable
internal fun AgentCard(
    agent: Assistant, modelId: Uuid?, choices: List<ChatChoice>, selected: Boolean, answer: Answer, running: Boolean,
    toggle: () -> Unit, choose: (Uuid) -> Unit, copy: () -> Unit, delete: () -> Unit, edit: () -> Unit,
    adopt: (String) -> Unit,
) {
    val nav = LocalNavController.current
    val name = agent.name.ifBlank { stringResource(R.string.assistant_page_default_assistant) }
    var menu by remember { mutableStateOf(false) }
    var expanded by rememberSaveable(answer.conversation?.toString()) { mutableStateOf(false) }
    val model = choices.find { it.model.id == modelId }?.model
    val cs = MochiTheme.colorScheme
    val status = stringResource(when (answer.phase) {
        Phase.Idle -> R.string.agent_idle
        Phase.Thinking -> R.string.agent_thinking
        Phase.Waiting -> R.string.agent_waiting
        Phase.Error -> R.string.agent_error
        Phase.Done -> R.string.agent_complete
        Phase.Stopped -> R.string.agent_stopped
    })
    val color = when (answer.phase) {
        Phase.Waiting, Phase.Error -> cs.error
        Phase.Done, Phase.Thinking -> cs.primary
        else -> cs.onSurfaceVariant
    }
    MochiListSection(animateHeight = false) {
        MochiListRow(
            title = name, subtitle = model?.displayName ?: stringResource(R.string.chat_role_panel_no_model),
            selected = selected, checked = selected, onClick = if (running) null else toggle,
            leading = { MochiLucideIcon("bot") },
            trailing = {
                MochiIconDropdown(
                    expanded = menu, onExpandedChange = { menu = it },
                    items = persistentListOf(MochiItem(stringResource(R.string.copy), enabled = !running),
                        MochiItem(stringResource(R.string.edit), enabled = !running),
                        MochiItem(stringResource(R.string.delete), destructive = true, enabled = !running)),
                    onItemClick = { index ->
                        menu = false
                        if (!running) when (index) { 0 -> copy(); 1 -> edit(); 2 -> delete() }
                    },
                ) { MochiLucideIcon("ellipsis", contentDescription = stringResource(R.string.more_options)) }
            },
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = MochiListDefaults.RowPadding).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModelMenuChip(choices, modelId, enabled = !running, onSelect = choose)
            KkSkeleton(loading = answer.phase == Phase.Thinking) {
                Spacer(Modifier.size(8.dp).background(color, MochiCapsule))
            }
            Text(status, style = MochiTheme.textStyles.footnote, color = color, modifier = Modifier.weight(1f))
        }
        answer.conversation?.let { id ->
            if (answer.text.isNotBlank()) {
                MochiListRow(title = answer.text.lineSequence().first().take(70),
                    leading = { DisclosureArrow(expanded) }, onClick = { expanded = !expanded })
                ExpandAgentContent(expanded) {
                    Column {
                        androidx.compose.foundation.text.selection.SelectionContainer {
                            Text(answer.text, Modifier.padding(MochiListDefaults.RowPadding), style = MochiTheme.textStyles.body)
                        }
                        MochiListRow(stringResource(R.string.agent_adopt), leading = { MochiLucideIcon("check") },
                            onClick = { adopt(answer.text) })
                    }
                }
            }
            MochiListRow(stringResource(R.string.agent_open_chat), chevron = true,
                onClick = { nav.navigate(Screen.Chat(id.toString())) })
        }
    }
}

@Composable
private fun AgentDialogs(
    creating: Boolean, deleting: Assistant?, confirming: Boolean, notice: String, onDismiss: () -> Unit,
    create: (String) -> Unit, remove: (Assistant) -> Unit, run: () -> Unit,
) {
    var name by rememberSaveable(creating) { mutableStateOf("") }
    val cancel = MochiDialogAction(stringResource(R.string.cancel), role = MochiDialogActionRole.Cancel)
    MochiDialog(
        visible = creating, onDismissRequest = onDismiss, title = stringResource(R.string.agent_new),
        actions = persistentListOf(cancel, MochiDialogAction(stringResource(R.string.confirm), role = MochiDialogActionRole.Primary, enabled = name.isNotBlank()) {
            create(name.trim())
        }),
    ) {
        MochiTextField(value = name, onValueChange = { name = it }, placeholder = stringResource(R.string.agent_name))
    }
    MochiDialog(
        visible = deleting != null, onDismissRequest = onDismiss, title = stringResource(R.string.confirm_delete),
        message = stringResource(R.string.assistant_page_delete_dialog_text),
        actions = persistentListOf(cancel, MochiDialogAction(stringResource(R.string.delete),
            role = MochiDialogActionRole.Destructive, holdToConfirm = true) { deleting?.let(remove) }),
    )
    MochiDialog(
        visible = confirming, onDismissRequest = onDismiss, title = stringResource(R.string.agent_agenda),
        message = notice, actions = persistentListOf(cancel, MochiDialogAction(stringResource(R.string.agent_run), role = MochiDialogActionRole.Primary, onClick = run)),
    )
}

@Composable
internal fun MultiAgentPage() {
    val owner = LocalActivity.current as ComponentActivity
    val vm: AgentBoardViewModel = hiltViewModel(viewModelStoreOwner = owner)
    val drawer: ChatDrawerViewModel = hiltViewModel(viewModelStoreOwner = owner)
    val editor: AssistantViewModel = hiltViewModel()
    val nav = LocalNavController.current
    val stack = LocalKkNavController.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val answers by vm.answers.collectAsStateWithLifecycle()
    val running by vm.running.collectAsStateWithLifecycle()
    val models = remember(settings.providers) { chatChoices(settings.providers) }
    var selected by vm.selection
    var mode by vm.mode
    var creating by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Assistant?>(null) }
    var confirming by remember { mutableStateOf(false) }
    val targets = settings.assistants.filter { it.id in selected }
    val ready = targets.isNotEmpty() && (mode != Collaboration.Debate || targets.size > 1) &&
        targets.all { agent -> models.any { it.model.id == (agent.chatModelId ?: settings.chatModelId) } } &&
        vm.input.textContent.text.isNotBlank()
    val handoff = stringResource(R.string.agent_prompt_previous)
    val review = stringResource(R.string.agent_prompt_review)
    val notice = stringResource(when (mode) {
        Collaboration.Parallel -> R.string.agent_page_task_notice
        Collaboration.Serial -> R.string.agent_sequence_notice
        Collaboration.Debate -> R.string.agent_debate_notice
    })
    fun run() {
        if (!running && ready) vm.run(mode, targets.map { it.id }, handoff, review)
    }
    fun submit() {
        if (running) vm.stop()
        else if (mode == Collaboration.Parallel) run()
        else if (ready) confirming = true
    }
    fun adopt(text: String) {
        val index = stack?.backStack?.indexOfLast { it is Screen.Chat && it.cli == null } ?: -1
        val origin = stack?.backStack?.getOrNull(index) as? Screen.Chat
        if (origin != null) {
            drawer.adoptedAnswer.value = origin.id to text
            stack.popTo(index)
        } else navigateToChatPage(nav, initText = text)
    }
    val back = stringResource(R.string.chat_role_panel_title)
    Column(Modifier.fillMaxSize().background(MochiDefaults.groupedBackground()).imePadding()) {
        MochiLazyCompactTitleScaffold(
            title = stringResource(R.string.multi_agent), modifier = Modifier.weight(1f),
            navigationIcon = {
                MochiBarIconButton(onClick = { nav.popBackStack() }, navId = "back", contentKey = "chat",
                    modifier = Modifier.semantics { contentDescription = back }) {
                    WorkflowGlyph(stack?.current == Screen.MultiAgent)
                }
            },
            actions = {
                MochiBarGroup(navId = "actions") {
                    MochiBarGroupItem(onClick = { creating = true }, enabled = !running, navId = "add", contentKey = "plus") {
                        MochiLucideIcon("plus", contentDescription = stringResource(R.string.agent_new))
                    }
                    MochiBarGroupItem(onClick = ::submit, enabled = ready || running,
                        navId = "execute", contentKey = running) {
                        MochiLucideIcon(if (running) "square" else "play",
                            contentDescription = stringResource(if (running) R.string.stop else R.string.agent_run))
                    }
                }
            },
        ) {
            item("mode") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MochiSegmentedControl(
                        selectedIndex = mode.ordinal, onSelect = { if (!running) mode = Collaboration.entries[it] },
                        items = persistentListOf(stringResource(R.string.agent_parallel),
                            stringResource(R.string.agent_sequential), stringResource(R.string.agent_debate)),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(notice, style = MochiTheme.textStyles.footnote, color = MochiTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (settings.assistants.isEmpty() && !settings.init) item("empty") {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(MochiDefaults.SectionSpacing)) {
                    MochiLucideIcon("workflow", size = 72.dp, tint = MochiTheme.colorScheme.primary)
                    MochiButton(onClick = { creating = true }) { Text(stringResource(R.string.agent_first)) }
                }
            }
            items(settings.assistants, key = { it.id.toString() }) { agent ->
                val id = agent.id
                AgentCard(agent, agent.chatModelId ?: settings.chatModelId, models, id in selected,
                    answers[agent.id] ?: Answer(Phase.Idle), running,
                    toggle = { selected = if (id in selected) selected - id else selected + id },
                    choose = { model -> vm.updateAgents(setOf(agent.id)) { it.copy(chatModelId = model) } },
                    copy = { editor.copyAssistant(agent) }, delete = { deleting = agent },
                    edit = { nav.navigate(Screen.AssistantDetail(id.toString())) }, adopt = ::adopt)
            }
            item("external") {
                MochiListSection {
                    MochiListRow(stringResource(R.string.agent_page_external_cli), chevron = true,
                        leading = { MochiLucideIcon("terminal") },
                        onClick = { nav.navigate(Screen.CliWorkspace("")) })
                    MochiListRow(stringResource(R.string.agent_history_title), chevron = true,
                        onClick = { nav.navigate(Screen.CliHistory()) })
                }
            }
        }
        Text(stringResource(R.string.agent_target_count, targets.size), Modifier.padding(horizontal = MochiListDefaults.RowPadding),
            style = MochiTheme.textStyles.footnote, color = MochiTheme.colorScheme.onSurfaceVariant)
        ComposerChipRow { AgentOptionChips(targets, settings, models, !running, vm::updateAgents) }
        ChatInputBar(vm.input, canSend = ready && !running, placeholder = stringResource(R.string.agent_page_task_hint),
            onSend = { if (!running) submit() }, enabled = !running)
    }
    AgentDialogs(creating, deleting, confirming, notice, onDismiss = {
        creating = false; deleting = null; confirming = false
    }, create = { name ->
        val agent = Assistant(name = name, localTools = emptyList())
        editor.addAssistant(agent)
        selected = selected + agent.id
    }, remove = { agent ->
        selected = selected - agent.id
        editor.removeAssistant(agent)
    }, run = ::run)
}
