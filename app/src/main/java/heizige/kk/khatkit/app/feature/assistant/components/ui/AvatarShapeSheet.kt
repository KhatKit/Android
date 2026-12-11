package heizige.kk.khatkit.app.feature.assistant.components.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.ui.components.ui.RoleAvatar
import heizige.kk.khatkit.app.core.ui.components.ui.normalizeRoleAvatarShape
import heizige.kk.khatkit.app.core.ui.components.ui.roleAvatarShapeLabel
import heizige.kk.khatkit.app.core.ui.components.ui.roleAvatarShapeNames
import heizige.kk.khatkit.uikit.mochi.rememberKkHaptics
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiSelectFrame
import ui.feice.mochi.basic.MochiSelectionCheck
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

@Composable
internal fun AvatarShapeSheet(
    state: MochiSheetState,
    assistant: Assistant,
    defaultIconName: String?,
    onSelect: (String) -> Unit,
) {
    val haptics = rememberKkHaptics()
    val gridState = rememberLazyGridState()
    val selectedShape = normalizeRoleAvatarShape(assistant.avatarShape)
    LaunchedEffect(state.isVisible) {
        if (state.isVisible) {
            gridState.scrollToItem(roleAvatarShapeNames.indexOf(selectedShape))
        }
    }
    MochiSheet(state = state) {
        MochiSheetHeader(
            title = stringResource(R.string.assistant_basic_page_avatar_shape),
            actions = {
                MochiBarIconButton(onClick = { state.hide() }) {
                    MochiIonicon(
                        name = "close",
                        contentDescription = stringResource(R.string.khatkit_close),
                    )
                }
            },
        )
        MochiSheetContent(
            modifier = Modifier.fillMaxSize(),
            scrollable = false,
        ) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(96.dp),
                modifier = Modifier.fillMaxSize().selectableGroup(),
                state = gridState,
                contentPadding = PaddingValues(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                flingBehavior = MochiScrollDefaults.flingBehavior(),
            ) {
                items(roleAvatarShapeNames, key = { it }) { shapeName ->
                    val selected = shapeName == selectedShape
                    val label = stringResource(roleAvatarShapeLabel(shapeName))
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MochiSelectFrame(
                            selected = selected,
                            label = label,
                            onClick = {
                                if (shapeName != assistant.avatarShape) {
                                    haptics.confirm()
                                    onSelect(shapeName)
                                }
                                state.hide()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f),
                        ) {
                            Box(
                                Modifier.fillMaxSize().background(MochiDefaults.groupedContainer()),
                                contentAlignment = Alignment.Center,
                            ) {
                                RoleAvatar(
                                    name = assistant.name,
                                    value = assistant.avatar,
                                    avatarShape = shapeName,
                                    avatarColor = assistant.avatarColor,
                                    defaultIconName = defaultIconName,
                                    modifier = Modifier.size(60.dp).clearAndSetSemantics {},
                                )
                            }
                        }
                        Text(
                            text = label,
                            modifier = Modifier.clearAndSetSemantics {},
                            style = MochiTheme.textStyles.footnote.copy(textAlign = TextAlign.Center),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        MochiSelectionCheck(selected = selected)
                    }
                }
            }
        }
    }
}
