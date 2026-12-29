package me.rerere.awara.ui.component.iwara

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.resolveUserDisplayName
import me.rerere.awara.data.user.BlockUserResult
import me.rerere.awara.data.user.UserBlocker
import me.rerere.awara.ui.component.awara.AwaraAlertDialog
import me.rerere.awara.ui.component.awara.AwaraDialogAction
import me.rerere.awara.ui.component.awara.AwaraDialogActionRole
import org.koin.compose.koinInject

/** 要拉黑 [user]，[unblocks] 时是解除拉黑。 */
internal data class BlockRequest(val user: User, val unblocks: Boolean)

/**
 * 拉黑或解除拉黑之前问一句，确认后执行。
 *
 * @param request 为空时关上
 * @param onConfirm 点了确认，还没开始做
 * @param onNotice 做完以后的提示
 */
@Composable
internal fun BlockUserDialog(
    request: BlockRequest?,
    onDismiss: () -> Unit,
    onConfirm: (BlockRequest) -> Unit,
    onNotice: (String) -> Unit,
    blocker: UserBlocker = koinInject(),
) {
    // 关上的动画里还要显示原来的内容
    var shown by remember { mutableStateOf(request) }
    if (request != null) shown = request
    val current = shown ?: return
    val (target, unblocks) = current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val confirm: () -> Unit = {
        onDismiss()
        onConfirm(current)
        scope.launch {
            val result =
                try {
                    if (unblocks) {
                        blocker.blocklist.unblock(target.id)
                        R.string.blocklist_unblocked
                    } else {
                        when (blocker.block(target)) {
                            BlockUserResult.Blocked -> R.string.blocklist_blocked
                            is BlockUserResult.UnfollowFailed -> R.string.blocklist_unfollow_failed
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    R.string.blocklist_save_failed
                }
            onNotice(context.getString(result))
        }
    }
    val name = resolveUserDisplayName(target) ?: stringResource(R.string.user_unknown)
    AwaraAlertDialog(
        visible = request != null,
        onDismissRequest = onDismiss,
        title = stringResource(if (unblocks) R.string.user_unblock else R.string.user_block),
        message =
            stringResource(
                if (unblocks) R.string.blocklist_unblock_confirm else R.string.blocklist_confirm,
                name,
            ),
        actions =
            listOf(
                AwaraDialogAction(
                    stringResource(R.string.cancel),
                    onClick = onDismiss,
                    role = AwaraDialogActionRole.Cancel,
                    preferred = !unblocks,
                ),
                AwaraDialogAction(
                    stringResource(if (unblocks) R.string.user_unblock else R.string.user_block),
                    onClick = confirm,
                    role =
                        if (unblocks) AwaraDialogActionRole.Default
                        else AwaraDialogActionRole.Destructive,
                    preferred = unblocks,
                ),
            ),
    )
}
