package heizige.kk.khatkit.app.feature.assistant.detail

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.ai.tavern.CharacterCardCodec
import heizige.kk.khatkit.app.core.data.ai.tavern.PngCharacterCard
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.ui.components.ui.KhatKitShareSheet
import heizige.kk.khatkit.app.core.ui.components.ui.RoleAvatar
import heizige.kk.khatkit.uikit.mochi.Toast
import java.io.File
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ui.feice.mochi.basic.MochiShareAction
import ui.feice.mochi.basic.MochiSharePreview
import ui.feice.mochi.icons.MochiLucideIcon

/**
 * Kept mounted by the detail page/importer so file work survives the share sheet closing.
 * Both saving and Android sharing use the original Tavern codec and PNG metadata format.
 */
@Composable
internal fun AssistantShareSheet(
    assistant: Assistant,
    visible: Boolean,
    onDismissRequest: () -> Unit,
) {
    val cardJson = assistant.tavernCardJson?.takeIf(String::isNotBlank) ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exportFailed = stringResource(R.string.assistant_importer_export_failed)
    val exportName = remember(assistant.name) {
        assistant.name.ifBlank { "character" }.replace(Regex("""[\\/:*?"<>|]"""), "_")
    }
    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val text = CharacterCardCodec.export(cardJson, assistant.name)
                    context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
                        ?: error(exportFailed)
                }
            }.onFailure { Toast.show(it.message ?: exportFailed, isError = true) }
        }
    }
    val exportPngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png"),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = PngCharacterCard.embed(CharacterCardCodec.export(cardJson, assistant.name))
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: error(exportFailed)
                }
            }.onFailure { Toast.show(it.message ?: exportFailed, isError = true) }
        }
    }

    KhatKitShareSheet(
        visible = visible,
        onDismissRequest = onDismissRequest,
        preview = MochiSharePreview(
            title = assistant.name.ifBlank {
                stringResource(R.string.assistant_page_default_assistant)
            },
            subtitle = stringResource(R.string.share_sheet_character_card),
            thumbnail = {
                RoleAvatar(
                    name = assistant.name,
                    value = assistant.avatar,
                    avatarShape = assistant.avatarShape,
                    avatarColor = assistant.avatarColor,
                )
            },
        ),
        actions = persistentListOf(
            MochiShareAction(
                id = "character.share-json",
                label = stringResource(R.string.share_sheet_share_json),
                icon = { tint -> MochiLucideIcon("file-braces", tint = tint) },
                onClick = {
                    scope.launch {
                        runCatching {
                            shareCharacterCard(context, cardJson, assistant.name, exportName, png = false)
                        }.onFailure { Toast.show(it.message ?: exportFailed, isError = true) }
                    }
                },
            ),
            MochiShareAction(
                id = "character.share-png",
                label = stringResource(R.string.share_sheet_share_png),
                icon = { tint -> MochiLucideIcon("image", tint = tint) },
                onClick = {
                    scope.launch {
                        runCatching {
                            shareCharacterCard(context, cardJson, assistant.name, exportName, png = true)
                        }.onFailure { Toast.show(it.message ?: exportFailed, isError = true) }
                    }
                },
            ),
            MochiShareAction(
                id = "character.save-json",
                label = stringResource(R.string.assistant_importer_export_tavern_json),
                group = 1,
                icon = { tint -> MochiLucideIcon("download", tint = tint) },
                onClick = { exportJsonLauncher.launch("$exportName.json") },
            ),
            MochiShareAction(
                id = "character.save-png",
                label = stringResource(R.string.assistant_importer_export_tavern_png),
                group = 1,
                icon = { tint -> MochiLucideIcon("download", tint = tint) },
                onClick = { exportPngLauncher.launch("$exportName.png") },
            ),
        ),
    )
}

private suspend fun shareCharacterCard(
    context: Context,
    cardJson: String,
    name: String,
    exportName: String,
    png: Boolean,
) {
    val uri = withContext(Dispatchers.IO) {
        val json = CharacterCardCodec.export(cardJson, name)
        val bytes = if (png) PngCharacterCard.embed(json) else json.toByteArray()
        val directory = File(context.cacheDir, "character-share").apply { mkdirs() }
        val file = File(directory, "$exportName.${if (png) "png" else "json"}")
        file.writeBytes(bytes)
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = if (png) "image/png" else "application/json"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, null))
}
