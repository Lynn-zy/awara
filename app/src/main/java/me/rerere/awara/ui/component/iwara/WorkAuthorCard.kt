package me.rerere.awara.ui.component.iwara

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import me.rerere.awara.R
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.resolveUserDisplayName
import me.rerere.awara.data.entity.toAvatarUrl
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraAuthorCard
import me.rerere.awara.ui.component.awara.AwaraFollowState
import me.rerere.awara.ui.component.awara.AwaraItemTone
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.style.Awara

/**
 * 视频和图片详情里的作者：头像、名字、粉丝数和作品数，点进主页，右边是关注按钮。
 *
 * 账号注销了，或者站上没有给出作者时，只说明一句。
 *
 * @param isFollowing 界面上是不是已经关注
 * @param followers 粉丝数，没拿到时为空
 * @param works 作品数，没拿到时为空
 * @param isStatsLoading 两个数字还没到
 * @param isOnSheet 放在抽屉里，见 [AwaraAuthorCard]
 */
@Composable
internal fun WorkAuthorCard(
    author: User?,
    isFollowing: Boolean,
    followers: Int?,
    works: Int?,
    isStatsLoading: Boolean,
    onFollowClick: () -> Unit,
    modifier: Modifier = Modifier,
    isOnSheet: Boolean = false,
) {
    if (author == null || author.deletedAt != null) {
        UnavailableAuthor(author, modifier)
        return
    }
    val router = LocalRouterProvider.current
    AwaraAuthorCard(
        name = resolveUserDisplayName(author) ?: stringResource(R.string.download_unknown_author),
        avatarModel = author.avatar?.toAvatarUrl(),
        modifier = modifier,
        badges = rememberUserRoleLabelBadges(author),
        followerCount = followers,
        worksCount = works,
        isStatsLoading = isStatsLoading,
        followState =
            when {
                !canChangeFollowing(author, isFollowing) -> null
                isFollowing -> AwaraFollowState.Following
                else -> AwaraFollowState.NotFollowing
            },
        onFollowClick = reactionClick(isFollowing, onFollowClick),
        onClick = author.profileIdentifier?.let { { router.navigate("user/$it") } },
        isOnSheet = isOnSheet,
    )
}

@Composable
private fun UnavailableAuthor(author: User?, modifier: Modifier) {
    val name = resolveUserDisplayName(author)
    val unavailable = stringResource(R.string.video_author_unavailable)
    val icon = Awara.icons.userOff
    AwaraListGroup(modifier) {
        item(
            title = name ?: unavailable,
            subtitle = if (name == null) null else unavailable,
            leadingIcon = icon,
            leadingTone = AwaraItemTone.Neutral,
        )
    }
}
