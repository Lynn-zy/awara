package me.rerere.awara.ui.page.image

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import me.rerere.awara.R
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.toImageOriginal
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraDropdownMenu
import me.rerere.awara.ui.component.awara.AwaraEmptyState
import me.rerere.awara.ui.component.awara.AwaraErrorState
import me.rerere.awara.ui.component.awara.AwaraLoadingIndicator
import me.rerere.awara.ui.component.awara.AwaraMediaIconButton
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraSnackbarHost
import me.rerere.awara.ui.component.awara.AwaraSnackbarState
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.FingerSpeed
import me.rerere.awara.ui.component.awara.measures
import me.rerere.awara.ui.component.awara.rememberAwaraSnackbarState
import me.rerere.awara.ui.component.awara.rememberPageBack
import me.rerere.awara.ui.component.image.OnBlackBackdrop
import me.rerere.awara.ui.component.image.rememberImageSaver
import me.rerere.awara.ui.hooks.ForceSystemBarColor
import me.rerere.awara.ui.page.image.ImageVM.ImageContent
import me.rerere.awara.ui.page.image.ImageVM.ImageEvent
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.collectAsState
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.util.shareLink
import me.rerere.awara.util.writeToClipboard
import org.koin.androidx.compose.koinViewModel

/** 展开的信息抽屉最多占屏幕的这么高 */
private const val SHEET_MAX_FRACTION = 0.64f

/** 屏幕矮（手机横过来）时放宽，简介能多看几行，又不挡住顶上的按钮 */
private const val SHEET_MAX_FRACTION_WHEN_SHORT = 0.78f

private val SHORT_SCREEN_HEIGHT = 480.dp

/** 屏幕比这更宽时，信息抽屉不再占满一整行，让图片露出来 */
private val WIDE_SCREEN_WIDTH = 600.dp
private val SHEET_WIDTH_WHEN_WIDE = 400.dp

@Composable
fun ImagePage(vm: ImageVM = koinViewModel()) {
    val account = LocalUserStore.current.collectAsState()
    LaunchedEffect(account.user != null) { vm.syncLogin(isLoggedIn = account.user != null) }
    ForceSystemBarColor(appearanceLight = false)
    val leave = LocalRouterProvider.current.let { router -> { router.popBackStack(); Unit } }
    OnBlackBackdrop {
        val image = vm.state.shownImage
        if (image != null) ImageDetail(vm, image, leave) else ImageNotReady(vm, leave)
    }
}

/** 图片加载出来以后：整屏的图，上面是按钮，下面是信息抽屉。 */
@Composable
private fun ImageDetail(vm: ImageVM, image: Image, onLeave: () -> Unit) {
    val snackbar = rememberAwaraSnackbarState()
    val saver = rememberImageSaver(snackbar)
    val context = LocalContext.current
    val copied = stringResource(R.string.copied_to_clipboard)
    val pager = rememberPagerState { image.files.size }
    val sheet = rememberImageInfoSheetState()
    var showsControls by rememberSaveable { mutableStateOf(true) }
    val back =
        rememberPageBack(
            leave = onLeave,
            closeOverlay = if (sheet.isExpanded) sheet::collapse else null,
        )
    ReactionFailures(vm.events, snackbar)

    val sheetShown =
        animateFloatAsState(if (showsControls) 1f else 0f, Awara.motion.sheet.spec(0.001f))
    val barAlpha =
        animateFloatAsState(if (showsControls) 1f else 0f, Awara.motion.fade.spec(0.001f))
    val showsTopBar by remember { derivedStateOf { showsControls || barAlpha.value > 0f } }
    val showsSheet by remember { derivedStateOf { showsControls || sheetShown.value > 0f } }
    val sheetHeight = with(LocalDensity.current) { sheet.collapsedHeight.toDp() }
    BlackPage(
        snackbarHost = {
            AwaraSnackbarHost(
                snackbar,
                // 提示条自己会避开手势条，抽屉的高度里也算了一份
                extraBottomPadding =
                    if (showsControls) (sheetHeight - bottomInset()).coerceAtLeast(0.dp) else 0.dp,
            )
        }
    ) {
        ImageViewer(
            files = image.files,
            title = image.title,
            pager = pager,
            onTap = {
                showsControls = !showsControls
                sheet.collapse()
            },
            modifier = Modifier.fillMaxSize(),
        )
        if (showsTopBar) {
            TopBar(onBack = back, modifier = Modifier.graphicsLayer { alpha = barAlpha.value }) {
                PageNumber(pager.currentPage + 1, image.files.size, Modifier.weight(1f))
                val link = "https://www.iwara.tv/image/${vm.id}"
                val file = image.files.getOrNull(pager.currentPage)
                AwaraMediaIconButton(
                    icon = Awara.icons.share,
                    contentDescription = stringResource(R.string.video_action_share),
                    onClick = { context.shareLink(link) },
                )
                MoreMenu(
                    onSave = { file?.let { saver.save(it.toImageOriginal()) } },
                    canSave = file != null && !saver.isSaving,
                    onCopyLink = {
                        context.writeToClipboard("image_url", link)
                        snackbar.show(copied)
                    },
                )
            }
        }
        if (showsSheet) {
            InfoSheet(
                state = sheet,
                shown = sheetShown::value,
                head = { titleLines -> ImageInfoHead(vm, image, titleLines) },
                body = { bottomInset -> ImageInfoBody(image, bottomInset) },
            )
        }
    }
}

/** 还在加载、没加载出来，或者已经删除。返回一直能点。 */
@Composable
private fun ImageNotReady(vm: ImageVM, onLeave: () -> Unit) {
    val centered = Modifier.fillMaxSize().padding(horizontal = 40.dp)
    BlackPage {
        when (val content = vm.state.content) {
            ImageContent.Loading -> {
                AwaraLoadingIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    prominent = false,
                    color = Color.White,
                )
                InfoSheet(
                    state = rememberImageInfoSheetState(),
                    shown = { 1f },
                    head = { ImageInfoHeadSkeleton() },
                    body = null,
                )
            }
            is ImageContent.Failed ->
                AwaraErrorState(
                    reason = content.reason.asString(),
                    onRetry = vm::load,
                    modifier = centered,
                    scrollable = false,
                )
            ImageContent.Deleted ->
                AwaraEmptyState(
                    message = stringResource(R.string.image_deleted),
                    modifier = centered,
                    icon = Awara.icons.imageBroken,
                    scrollable = false,
                )
            is ImageContent.Loaded -> Unit
        }
        TopBar(onBack = onLeave)
    }
}

@Composable
private fun BlackPage(
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val finger = remember { FingerSpeed() }
    AwaraPage(snackbarHost = snackbarHost) {
        Box(Modifier.fillMaxSize().background(Color.Black).measures(finger), content = content)
    }
}

@Composable
private fun TopBar(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                    )
                )
                .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraMediaIconButton(
            icon = Awara.icons.back,
            contentDescription = stringResource(R.string.navigate_back),
            onClick = onBack,
        )
        trailing()
    }
}

/** 「2 / 5」，只有一张时空着。 */
@Composable
private fun PageNumber(number: Int, count: Int, modifier: Modifier) {
    val style =
        Awara.typography.headline.copy(
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum",
            textAlign = TextAlign.Center,
            shadow = Shadow(Color.Black.copy(alpha = 0.55f), blurRadius = 8f),
        )
    if (count > 1) AwaraText("$number / $count", modifier, style, Color.White, maxLines = 1)
    else Spacer(modifier)
}

@Composable
private fun MoreMenu(canSave: Boolean, onSave: () -> Unit, onCopyLink: () -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    val save = stringResource(R.string.image_save)
    val copyLink = stringResource(R.string.image_copy_page_link)
    val icons = Awara.icons
    Box {
        AwaraMediaIconButton(
            icon = icons.more,
            contentDescription = stringResource(R.string.download_more_actions),
            onClick = { isOpen = true },
        )
        AwaraDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            item(save, onSave, icon = icons.download, enabled = canSave)
            item(copyLink, onCopyLink, icon = icons.link)
        }
    }
}

/** 系统手势条的高度。 */
@Composable
private fun bottomInset(): Dp =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** 按屏幕的大小摆好信息抽屉：竖屏占满一整行，横屏和平板靠右下角，不挡住整张图。 */
@Composable
private fun InfoSheet(
    state: ImageInfoSheetState,
    shown: () -> Float,
    head: @Composable (titleLines: Int) -> Unit,
    body: (@Composable (bottomInset: Dp) -> Unit)?,
) {
    val bottomInset = bottomInset()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val isShort = maxHeight < SHORT_SCREEN_HEIGHT
        val width =
            if (maxWidth < WIDE_SCREEN_WIDTH) Modifier.fillMaxWidth()
            else
                Modifier.windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                    )
                    .padding(end = Awara.spacing.pageEdge)
                    .width(SHEET_WIDTH_WHEN_WIDE)
        val fraction = if (isShort) SHEET_MAX_FRACTION_WHEN_SHORT else SHEET_MAX_FRACTION
        ImageInfoSheet(
            state = state,
            shown = shown,
            bottomInset = bottomInset,
            modifier = width.align(Alignment.BottomEnd).heightIn(max = maxHeight * fraction),
            head = { head(if (isShort) 1 else 2) },
            body = body?.let { { it(bottomInset) } },
        )
    }
}

/** 喜欢、关注没办成时说明原因，界面这时已经变回去了。 */
@Composable
private fun ReactionFailures(events: Flow<ImageEvent>, snackbar: AwaraSnackbarState) {
    val context = LocalContext.current
    val icon = Awara.icons.warning
    LaunchedEffect(events, snackbar) {
        events.collect { event ->
            val (text, reason) =
                when (event) {
                    is ImageEvent.LikeFailed ->
                        (if (event.liked) R.string.video_like_failed
                        else R.string.video_unlike_failed) to event.reason
                    is ImageEvent.FollowFailed ->
                        (if (event.following) R.string.video_follow_failed
                        else R.string.video_unfollow_failed) to event.reason
                }
            snackbar.show(context.getString(text, reason.asString(context)), icon = icon)
        }
    }
}
