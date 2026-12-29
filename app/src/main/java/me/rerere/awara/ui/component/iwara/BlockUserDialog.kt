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
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.user.BlockUserResult
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.ui.component.awara.AwaraAlertDialog
import me.rerere.awara.ui.component.awara.AwaraDialogAction
import me.rerere.awara.ui.component.awara.AwaraDialogActionRole
import org.koin.compose.koinInject

/**
 * 拉黑或解除拉黑之前问一句，确认后执行。拉黑先在本机生效，关注过的再去取消关注。
 *
 * @param user 要拉黑的人，已经在黑名单里时是解除。为空时关上
 * @param onNotice 做完以后的提示
 */
@Composable
internal fun BlockUserDialog(
    user: User?,
    onDismiss: () -> Unit,
    onNotice: (String) -> Unit,
    blocklist: UserBlocklist = koinInject(),
    userRepo: UserRepo = koinInject(),
) {
    // 关上的动画里还要显示原来的内容
    var shown by remember { mutableStateOf(user) }
    if (user != null) shown = user
    val target = shown ?: return
    val unblocks = remember(target.id, user != null) { blocklist.isBlocked(target.id) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val confirm: () -> Unit = {
        onDismiss()
        scope.launch {
            val result =
                try {
                    if (unblocks) {
                        blocklist.unblock(target.id)
                        R.string.blocklist_unblocked
                    } else {
                        when (blocklist.blockAndUnfollow(target) { userRepo.unfollowUser(it) }) {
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
        visible = user != null,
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
