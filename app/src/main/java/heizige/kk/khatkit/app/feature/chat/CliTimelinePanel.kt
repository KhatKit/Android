package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.model.MessageNode
import heizige.kk.khatkit.app.feature.orca.data.*
import heizige.kk.khatkit.app.feature.orca.helper.CliChatSession
import kotlinx.serialization.json.*
import ui.feice.mochi.basic.*
import ui.feice.mochi.list.*
import ui.feice.mochi.theme.MochiTheme

@Composable
internal fun CliTimelinePanel(nodes: List<MessageNode>) {
    val turns = nodes.asReversed().mapNotNull { node ->
        val data = node.currentMessage.parts.firstOrNull()?.metadata ?: return@mapNotNull null
        key(node.id) { remember(data) { node.timeline()?.let { node to it } } }
    }
    if (turns.isEmpty()) return
    val sheet = rememberMochiSheetState()
    val title = stringResource(R.string.agent_cli_timeline)
    val plan = stringResource(R.string.chat_coding_plan)
    val current = turns.first().second
    val step = current.plan.firstOrNull { it.string("status") == "inProgress" }
    var expanded by remember { mutableStateOf<String?>(null) }
    MochiChipGroup(modifier = Modifier.fillMaxWidth()) {
        MochiChip(label = step?.string("step") ?: current.failure ?: title,
            selected = false, onClick = { sheet.show() })
    }
    CliChoiceSheet(sheet, title) {
        for ((node, turn) in turns) {
            val turnKey = node.id.toString()
            item(key = turnKey) {
                MochiListSection {
                    MochiListRow(title = node.currentMessage.toText().take(160).ifBlank { title },
                        subtitle = turn.failure, value = turn.status)
                }
            }
            if (turn.plan.isNotEmpty()) mochiListSection(key = "$turnKey-plan", header = plan) {
                rows(turn.plan.indices.toList(), key = { "$turnKey-step-$it" }) { i ->
                    val entry = turn.plan[i]
                    MochiListRow(title = entry.string("step").orEmpty(), value = entry.string("status"))
                }
            }
            for (event in turn.events) {
                val eventKey = "$turnKey-${event.id}"
                item(key = eventKey) {
                    MochiListSection {
                        MochiListRow(title = event.detail.string("command") ?: event.detail.string("tool") ?: event.kind,
                            subtitle = listOfNotNull(event.id, event.detail.string("status")).joinToString(" · "),
                            value = event.elapsed?.let { "$it ms" }, chevron = true,
                            onClick = { expanded = if (expanded == eventKey) null else eventKey })
                    }
                }
                if (expanded == eventKey) {
                    val detail = JsonObject(event.detail - "changes")
                    val content = Json { prettyPrint = true }.encodeToString(detail) + "\n" + event.progress
                    items((content.length + 4095) / 4096) { i ->
                        CliDetail(content.substring(i * 4096, minOf(content.length, (i + 1) * 4096)))
                    }
                }
                event.files.forEachIndexed { i, file ->
                    val fileKey = "$eventKey-file-$i"
                    item(key = fileKey) {
                        MochiListSection {
                            MochiListRow(title = file.path, value = "+${file.added} −${file.removed}", chevron = true,
                                onClick = { expanded = if (expanded == fileKey) null else fileKey })
                        }
                    }
                    if (expanded == fileKey) {
                        val lines = file.diff.lines()
                        items(lines.size) { CliDetail(lines[it]) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CliQuestion(session: CliChatSession, request: JsonObject, selected: () -> Boolean) {
    val sheet = rememberMochiSheetState()
    val questions = request.getValue("questions").jsonArray.map { it.jsonObject }
    val responses = remember(request) { mutableStateMapOf<String, List<String>>() }
    val title = stringResource(R.string.chat_coding_waiting_user)
    LaunchedEffect(request) { if (selected()) sheet.show() }
    MochiListSection {
        MochiListRow(title = title, subtitle = questions.first().string("question"), chevron = true,
            onClick = { sheet.show() })
    }
    CliChoiceSheet(sheet, title) {
        for ((index, question) in questions.withIndex()) {
            val id = question.getValue("id").jsonPrimitive.content
            val options = (question["options"] as? JsonArray).orEmpty()
            item(key = index) {
                MochiListSection(header = question.string("question")) {
                    val chosen = responses[id].orEmpty()
                    options.forEach { entry ->
                        val label = entry.jsonObject.string("label") ?: return@forEach
                        MochiListRow(title = label, subtitle = entry.jsonObject.string("description"),
                            selected = label in chosen, checked = label in chosen, onClick = {
                                responses[id] = when {
                                    label in chosen -> chosen - label
                                    question.string("multiSelect") == "false" -> listOf(label)
                                    else -> chosen + label
                                }
                            })
                    }
                }
                if (options.isEmpty() || question.string("isOther") == "true") {
                    var input by remember(request, id) { mutableStateOf("") }
                    MochiTextField(value = input, onValueChange = { text ->
                        input = text.take(4000)
                        responses[id] = listOf(input).filter { it.isNotBlank() }
                    }, modifier = Modifier.fillMaxWidth(), placeholder = question.string("header").orEmpty())
                }
            }
        }
        item {
            MochiListSection {
                MochiListRow(title = stringResource(R.string.send),
                    enabled = questions.all { !responses[it.string("id")].isNullOrEmpty() },
                    onClick = {
                        if (selected()) session.answer(request, buildJsonObject {
                            responses.forEach { (id, values) ->
                                putJsonObject(id) { put("answers", JsonArray(values.map(::JsonPrimitive))) }
                            }
                        })
                    })
            }
        }
    }
}

@Composable
private fun CliDetail(value: String) {
    SelectionContainer {
        Text(value, modifier = Modifier.padding(horizontal = ui.feice.mochi.theme.MochiDefaults.PageHorizontalPadding),
            style = MochiTheme.textStyles.footnote.copy(fontFamily = FontFamily.Monospace),
            color = MochiTheme.colorScheme.onSurface)
    }
}
