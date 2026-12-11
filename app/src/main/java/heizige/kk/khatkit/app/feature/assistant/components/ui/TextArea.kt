package heizige.kk.khatkit.app.feature.assistant.components.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import heizige.kk.khatkit.uikit.mochi.Toast
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.util.toDp
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.MochiTextFieldDefaults
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme
import heizige.kk.khatkit.uikit.mochi.KkSheetHeader
import heizige.kk.khatkit.uikit.mochi.KkSheetScaffold

/**
 * A multi-line text input component with a header and file import functionality.
 *
 * @param state The TextFieldState to manage the text input
 * @param modifier Modifier for the component
 * @param label The header label text
 * @param placeholder Placeholder text for the input field
 * @param minLines Minimum number of lines to display
 * @param maxLines Maximum number of lines to display
 * @param enabled Whether the text field is enabled
 * @param readOnly Whether the text field is read-only
 * @param supportedFileTypes Array of MIME types to filter in file picker (default: text files)
 * @param enableFullscreen Whether to enable fullscreen editing mode
 * @param onImportError Callback when file import fails (optional)
 */
@Composable
fun TextArea(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    label: String = "",
    placeholder: String = "",
    minLines: Int = 5,
    maxLines: Int = 10,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    supportedFileTypes: Array<String> = arrayOf("text/*", "application/json"),
    enableFullscreen: Boolean = true,
    onImportError: ((String) -> Unit)? = null
) {
    val context = LocalContext.current

    val textAreaImportSuccess = stringResource(R.string.text_area_import_success)
    val textAreaImportFailed = stringResource(R.string.text_area_import_failed)
    val scope = rememberCoroutineScope()
    val editable = enabled && !readOnly

    var isFullScreen by remember { mutableStateOf(false) }
    val minimumHeight = maxOf(
        MochiTextFieldDefaults.Height,
        MochiTheme.textStyles.body.lineHeight.toDp() * minLines + 16.dp,
    )

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.takeIf { editable }?.let {
            scope.launch {
                try {
                    val content = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()
                            ?.use { reader -> reader.readText() }
                            ?: error("Failed to read file")
                    }
                    state.setTextAndPlaceCursorAtEnd(content)
                    Toast.show(textAreaImportSuccess, isError = false)
                } catch (e: Exception) {
                    e.printStackTrace()
                    val errorMessage = e.message ?: textAreaImportFailed
                    onImportError?.invoke(errorMessage) ?: Toast.show(
                        message = errorMessage,
                        isError = true
                    )
                }
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Mochi controls keep the label, file import and full-screen editor in one
        // coherent row while preserving the original TextFieldState contract.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (label.isNotEmpty()) {
                Text(
                    text = label,
                    style = MochiTheme.textStyles.body,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                if (enableFullscreen) {
                    MochiIconButton(
                        onClick = { isFullScreen = true },
                        enabled = editable,
                        style = MochiButtonStyle.Text,
                        size = MochiTextFieldDefaults.Height,
                    ) {
                        MochiIonicon(
                            "expand",
                            size = 20.dp,
                            contentDescription = stringResource(R.string.text_area_fullscreen_edit),
                        )
                    }
                }
                MochiIconButton(
                    onClick = { filePickerLauncher.launch(supportedFileTypes) },
                    enabled = editable,
                    style = MochiButtonStyle.Text,
                    size = MochiTextFieldDefaults.Height,
                ) {
                    MochiIonicon(
                        "document-attach",
                        size = 20.dp,
                        contentDescription = stringResource(R.string.text_area_import_from_file),
                    )
                }
            }
        }

        MochiTextField(
            value = state.text.toString(),
            onValueChange = { if (editable) state.setTextAndPlaceCursorAtEnd(it) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minimumHeight),
            placeholder = placeholder,
            singleLine = false,
            maxLines = maxLines,
            enabled = editable,
            clearButton = false,
        )
    }

    // Keep the sheet composed while it settles; MochiSheet owns the show/hide animation.
    FullScreenTextEditor(
        visible = isFullScreen && editable,
        editable = editable,
        state = state,
        label = label,
        placeholder = placeholder,
        onDismiss = { isFullScreen = false },
    )
}

@Composable
private fun FullScreenTextEditor(
    visible: Boolean,
    editable: Boolean,
    state: TextFieldState,
    label: String,
    placeholder: String,
    onDismiss: () -> Unit,
) {
    var editingText by remember(state) { mutableStateOf(state.text.toString()) }

    val sheet = rememberMochiSheetState(detents = listOf(MochiSheetDetent.Large))
    LaunchedEffect(visible, state) {
        if (visible) {
            editingText = state.text.toString()
            sheet.show()
        } else {
            sheet.hide()
        }
    }
    MochiSheet(state = sheet, onDismiss = onDismiss) {
        KkSheetScaffold(
            header = {
                KkSheetHeader(
                    title = label.ifBlank { stringResource(R.string.text_area_fullscreen_edit) },
                    navigationIcon = {
                        MochiBarButton(text = stringResource(R.string.cancel), onClick = { sheet.hide() }, navId = "sheet.leading")
                    },
                    actions = {
                        MochiBarButton(
                            text = stringResource(R.string.text_area_save),
                            enabled = editable,
                            navId = "sheet.trailing",
                            onClick = {
                                state.setTextAndPlaceCursorAtEnd(editingText)
                                sheet.hide()
                            },
                        )
                    },
                )
            },
            onDismiss = { sheet.hide() },
        ) {
            MochiTextField(
                value = editingText,
                onValueChange = { editingText = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = placeholder.ifBlank { label.ifBlank { stringResource(R.string.text_area_fullscreen_edit) } },
                singleLine = false,
                maxLines = 30,
                clearButton = false,
            )
        }
    }
}
