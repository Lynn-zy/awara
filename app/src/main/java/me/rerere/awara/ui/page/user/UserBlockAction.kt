package me.rerere.awara.ui.page.user

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import me.rerere.awara.R

/**
 * 作者资料卡昵称旁的紧凑「已拉黑」药丸标签，提示当前用户处于本机黑名单并支持点击解除。
 *
 * @param loading 拉黑或取关操作是否正在执行
 * @param onClick 点击标签打开解除拉黑确认弹窗回调
 */
@Composable
internal fun UserBlockedPill(
    loading: Boolean,
    onClick: () -> Unit,
) {
    val actionLabel = stringResource(R.string.user_unblock)
    val statusLabel = stringResource(R.string.user_blocked)
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier =
            Modifier.height(24.dp)
                .clip(CircleShape)
                .clickable(enabled = !loading, role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) {
                    contentDescription = actionLabel
                    stateDescription = statusLabel
                    selected = true
                },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    strokeWidth = 1.5.dp,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Block,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
        }
    }
}

/**
 * 拉黑用户二次确认弹窗。
 *
 * @param displayName 展示在确认文案中的目标用户名称
 * @param onConfirm 确认执行拉黑与取关回调
 * @param onDismiss 关闭或取消弹窗回调
 * @param enabled 确认按钮是否可交互
 */
@Composable
internal fun BlockUserConfirmation(
    displayName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    enabled: Boolean = true,
) {
    UserBlockConfirmationDialog(
        titleResId = R.string.user_block,
        message = stringResource(R.string.blocklist_confirm, displayName),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        enabled = enabled,
    )
}

/**
 * 主页与黑名单页共用的解除拉黑确认弹窗；关闭、返回与取消均不执行名单写入。
 *
 * @param displayName 展示在确认文案中的目标用户名称
 * @param onConfirm 确认解除拉黑回调
 * @param onDismiss 关闭或取消弹窗回调
 * @param enabled 确认按钮是否可交互
 */
@Composable
internal fun UnblockUserConfirmation(
    displayName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    enabled: Boolean = true,
) {
    UserBlockConfirmationDialog(
        titleResId = R.string.user_unblock,
        message = stringResource(R.string.blocklist_unblock_confirm, displayName),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        enabled = enabled,
    )
}

@Composable
private fun UserBlockConfirmationDialog(
    @StringRes titleResId: Int,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    enabled: Boolean,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleResId)) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = enabled) {
                Text(stringResource(titleResId))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
