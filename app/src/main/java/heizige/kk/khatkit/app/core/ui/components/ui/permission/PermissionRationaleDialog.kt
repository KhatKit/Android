package heizige.kk.khatkit.app.core.ui.components.ui.permission

import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.icons.MochiIonicon
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole

/**
 * 权限请求说明对话框
 */
@Composable
internal fun PermissionRationaleDialog(
    permissions: List<PermissionInfo>,
    permanentlyDeniedPermissions: List<PermissionInfo>,
    onProceed: () -> Unit,
    onCancel: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasPermanentlyDenied = permanentlyDeniedPermissions.isNotEmpty()
    // DG1：material3 AlertDialog → MochiDialog（标题走 title，权限列表作为内容并限高滚动）
    MochiDialog(
        visible = true,
        onDismissRequest = onCancel,
        modifier = modifier,
        title = stringResource(R.string.permission_diaog_title),
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.cancel),
                role = MochiDialogActionRole.Cancel,
            ),
            MochiDialogAction(
                label = stringResource(
                    if (hasPermanentlyDenied) R.string.permission_go_to_settings else R.string.confirm
                ),
                role = MochiDialogActionRole.Primary,
                onClick = onProceed,
            ),
        ),
        dismissOnOutsideTap = true,
        icon = { MochiIonicon("shield-checkmark", size = 44.dp, tint = MochiTheme.colorScheme.primary) },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = if (hasPermanentlyDenied) {
                    stringResource(R.string.permission_desc_goto_setting)
                } else {
                    stringResource(R.string.permission_desc_require_permission)
                },
                style = MochiTheme.textStyles.body,
                color = MochiTheme.colorScheme.onSurfaceVariant,
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                flingBehavior = MochiScrollDefaults.flingBehavior(),
            ) {
                items(permissions, key = { it.permission }) { permissionInfo ->
                    PermissionItem(
                        permissionInfo = permissionInfo,
                        isPermanentlyDenied = permanentlyDeniedPermissions.contains(permissionInfo),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

/**
 * 单个权限项组件
 */
@Composable
private fun PermissionItem(
    permissionInfo: PermissionInfo,
    modifier: Modifier = Modifier,
    isPermanentlyDenied: Boolean = false,
) {
    val scheme = MochiTheme.colorScheme
    // 弹窗本身已采样窗口。列表项保持透底，让整张弹窗共用同一层玻璃。
    Box(
        modifier = modifier.fillMaxWidth()
            .background(scheme.onSurface.copy(alpha = 0.06f), MochiRoundedRectangle(18.dp)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    ProvideTextStyle(MochiTheme.textStyles.titleMedium) {
                        permissionInfo.displayName()
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (permissionInfo.required) {
                        PermissionBadge(
                            text = stringResource(R.string.permission_required),
                            color = scheme.primary,
                        )
                    }
                    if (isPermanentlyDenied) {
                        PermissionBadge(
                            text = stringResource(R.string.permission_permanently_denied),
                            color = scheme.error,
                        )
                    }
                }
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalContentColor provides scheme.onSurfaceVariant) {
                ProvideTextStyle(MochiTheme.textStyles.bodySmall) { permissionInfo.usage() }
            }
        }
    }
}

@Composable
private fun PermissionBadge(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text = text,
        style = MochiTheme.textStyles.labelSmall,
        color = color,
        modifier = Modifier
            .background(color.copy(alpha = 0.12f), MochiTheme.shapes.full)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}
