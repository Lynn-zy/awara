package me.rerere.awara.ui.page.video

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.rememberPageBack
import me.rerere.awara.ui.component.player.Player
import me.rerere.awara.ui.component.player.PlayerBackIconButton
import me.rerere.awara.ui.component.player.PlayerFullscreenIconButton
import me.rerere.awara.ui.component.player.PlayerScaffold
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.ui.component.player.rememberPlayerState
import me.rerere.awara.ui.hooks.ForceSystemBarColor
import me.rerere.awara.ui.hooks.isCompactWidth
import me.rerere.awara.ui.page.video.VideoVM.VideoDetailsState
import me.rerere.awara.ui.page.video.layout.VideoPageLocalLayout
import me.rerere.awara.ui.page.video.layout.VideoPagePhoneLayout
import me.rerere.awara.ui.page.video.layout.VideoPageTabletLayout
import me.rerere.awara.ui.page.video.layout.isPortrait
import me.rerere.awara.ui.page.video.layout.rememberVideoPageState
import me.rerere.awara.ui.page.video.layout.resolveEffectiveVideoSize
import me.rerere.awara.ui.page.video.pager.isRemovedOnline
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.collectAsState
import me.rerere.awara.ui.stores.hasAccount
import org.koin.androidx.compose.koinViewModel

@Composable
fun VideoPage(vm: VideoVM = koinViewModel()) {
    ForceSystemBarColor(appearanceLight = false)

    val playerState = rememberPlayerState(refreshPlaybackSource = vm::refreshPlaybackSource)
    val router = LocalRouterProvider.current
    val details = vm.state.details
    val videoSize =
        resolveEffectiveVideoSize(playerState.videoSize, details.displayVideo, vm.initialSize)
    val fullscreenController = rememberVideoFullscreenController(playerState, videoSize)
    val back =
        rememberPageBack(
            leave = { router.popBackStack() },
            exitFullscreen =
                if (fullscreenController.fullscreen) fullscreenController::exit else null,
        )
    val page = rememberVideoPageState()
    LaunchedEffect(page, videoSize.isPortrait) {
        // 后来才知道是竖屏时，内容可能已经往下滚过了，播放器变高会把它推下去
        if (videoSize.isPortrait) page.collapseUnlessAtStart()
    }

    val account = LocalUserStore.current.collectAsState()
    LaunchedEffect(account.hasAccount, account.user != null) {
        vm.syncLogin(account.hasAccount, isLoggedIn = account.user != null)
    }

    VideoPlayerSideEffects(
        videoId = vm.id,
        details = details,
        playerState = playerState,
    )
    VideoEventMessages(vm.events, isPlaylistSheetOpen = { vm.isPlaylistSheetOpen })

    PlayerScaffold(
        fullscreen = fullscreenController.fullscreen,
        player = { VideoPlayer(vm, playerState, fullscreenController, back) },
    ) { player ->
        AwaraPage {
            val removed = details.removedOnline
            val isWide = !isCompactWidth()
            when {
                removed != null -> {
                    val (item, status) = removed
                    VideoPageLocalLayout(vm, item, status, page, videoSize, isWide, player)
                }
                isWide -> VideoPageTabletLayout(vm, page, videoSize, player)
                else -> VideoPagePhoneLayout(vm, page, videoSize, player)
            }
        }
    }
}

/** 站上已经删除、本地文件还在时，返回文件和站上的情况。 */
private val VideoDetailsState.removedOnline
    get() =
        (this as? VideoDetailsState.Local)?.let { local ->
            val fallback = local.metadata as? VideoDetailsState.Local.Metadata.OfflineFallback
            fallback?.status?.takeIf { it.isRemovedOnline }?.let { local.item to it }
        }

@Composable
private fun VideoPlayer(
    vm: VideoVM,
    playerState: PlayerState,
    fullscreenController: VideoFullscreenController,
    onBack: () -> Unit,
) {
    val fullscreen = fullscreenController.fullscreen
    val cover = playerCoverOf(vm.state.details)
    Box(Modifier.fillMaxSize()) {
        Player(
            state = playerState,
            fullscreen = fullscreen,
            modifier =
                Modifier.fillMaxSize()
                    .then(if (cover != null) Modifier.clearAndSetSemantics {} else Modifier),
            navigationIcon = { PlayerBackIconButton(onClick = onBack) },
            onRotateScreen = fullscreenController::rotate,
            actions = {
                VideoPlayerQualityAction(
                    videoId = vm.id,
                    details = vm.state.details,
                    playerState = playerState,
                    onRequestOnlineUrls = { vm.requestOnlineUrls() },
                    onSelectLocalPlayback = vm::selectLocalPlayback,
                    onSelectOnlinePlayback = vm::selectOnlinePlayback,
                )
            },
            controllerTrail = {
                PlayerFullscreenIconButton(
                    fullscreen = fullscreen,
                    onClick = {
                        if (fullscreen) fullscreenController.exit() else fullscreenController.enter()
                    },
                )
            },
        )
        if (cover != null) {
            VideoPlayerCover(cover, onBack, onRetrySource = { vm.requestOnlineUrls() })
        }
    }
}
