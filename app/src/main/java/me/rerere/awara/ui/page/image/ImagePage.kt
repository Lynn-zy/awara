package me.rerere.awara.ui.page.image

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import me.rerere.awara.R
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.toImageOriginal
import me.rerere.awara.ui.LocalRouterProvider
import me.rerere.awara.ui.component.awara.AwaraDropdownMenu
import me.rerere.awara.ui.component.awara.AwaraEmptyState
import me.rerere.awara.ui.component.awara.AwaraErrorState
import me.rerere.awara.ui.component.awara.AwaraFloatingLikeButton
import me.rerere.awara.ui.component.awara.AwaraFloatingLikeButtonDefaults
import me.rerere.awara.ui.component.awara.AwaraIconButton
import me.rerere.awara.ui.component.awara.AwaraLoadingIndicator
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraSnackbarHost
import me.rerere.awara.ui.component.awara.AwaraSnackbarState
import me.rerere.awara.ui.component.awara.FingerSpeed
import me.rerere.awara.ui.component.awara.measures
import me.rerere.awara.ui.component.awara.rememberAwaraSnackbarState
import me.rerere.awara.ui.component.awara.rememberPageBack
import me.rerere.awara.ui.component.image.LocalImagePreview
import me.rerere.awara.ui.component.image.PageNumber
import me.rerere.awara.ui.component.image.rememberImageSaver
import me.rerere.awara.ui.component.iwara.LikersFailure
import me.rerere.awara.ui.component.iwara.WorkLikersSheet
import me.rerere.awara.ui.component.iwara.reactionClick
import me.rerere.awara.ui.page.image.ImageVM.ImageContent
import me.rerere.awara.ui.page.image.ImageVM.ImageEvent
import me.rerere.awara.ui.stores.LocalUserStore
import me.rerere.awara.ui.stores.collectAsState
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.util.shareLink
import org.koin.androidx.compose.koinViewModel

/** 展开的信息抽屉最多占屏幕的这么高 */
private const val SHEET_MAX_FRACTION = 0.64f

/** 屏幕比这矮（手机横过来）时，抽屉能一直拉到顶栏下面，简介多看几行 */
private val SHORT_SCREEN_HEIGHT = 480.dp

/** 屏幕比这更宽时，信息抽屉不再占满一整行，让图片露出来 */
private val WIDE_SCREEN_WIDTH = 600.dp
private val SHEET_WIDTH_WHEN_WIDE = 400.dp

/** 顶栏的高度，图片从它下面开始放 */
private val TOP_BAR_HEIGHT = 52.dp

/** 喜欢按钮有这么高伸在抽屉上面，提示条和顶栏都要让开它 */
private val LIKE_BUTTON_OVERHANG = AwaraFloatingLikeButtonDefaults.Size / 2

@Composable
fun ImagePage(vm: ImageVM = koinViewModel()) {
    val account = LocalUserStore.current.collectAsState()
    LaunchedEffect(account.user != null) { vm.syncLogin(isLoggedIn = account.user != null) }
    val leave = LocalRouterProvider.current.let { router -> { router.popBackStack(); Unit } }
    val image = vm.state.shownImage
    if (image != null) ImageDetail(vm, image, leave) else ImageNotReady(vm, leave)
}

/** 图片加载出来以后：中间是图片，上面是按钮，下面是信息抽屉。 */
@Composable
private fun ImageDetail(vm: ImageVM, image: Image, onLeave: () -> Unit) {
    val snackbar = rememberAwaraSnackbarState()
    val saver = rememberImageSaver(snackbar)
    val context = LocalContext.current
    val picker = rememberImagePickerState()
    var showsLikers by remember { mutableStateOf(false) }
    val pager = rememberPagerState { image.files.size }
    val sheet = rememberImageInfoSheetState()
    val back =
        rememberPageBack(
            leave = onLeave,
            closeOverlay = if (sheet.isExpanded) sheet::collapse else null,
        )
    ReactionFailures(vm.events, snackbar)

    val sheetHeight = with(LocalDensity.current) { sheet.collapsedHeight.toDp() }
    MeasuredPage(
        snackbarHost = {
            AwaraSnackbarHost(
                snackbar,
                // 提示条自己会避开手势条，抽屉的高度里也算了一份
                extraBottomPadding =
                    (sheetHeight + LIKE_BUTTON_OVERHANG - bottomInset()).coerceAtLeast(0.dp),
            )
        }
    ) {
        // 抽屉有多高要先量一次，图片才知道放在哪里
        if (sheet.collapsedHeight > 0) {
            ImageCarousel(image.files, image.title, pager, Modifier.besideSheet(sheetHeight))
        }
        TopBar(onBack = back) {
            PageNumber(pager.currentPage + 1, image.files.size, Modifier.weight(1f))
            SaveButton(
                count = image.files.size,
                enabled = image.files.isNotEmpty() && !saver.isSaving,
                onSaveCurrent = { saver.save(image.files[pager.currentPage].toImageOriginal()) },
                onSaveAll = { saver.save(image.files.map { it.toImageOriginal() }) },
                onPick = { picker.open(pager.currentPage) },
            )
            AwaraIconButton(
                icon = Awara.icons.share,
                contentDescription = stringResource(R.string.video_action_share),
                onClick = { context.shareLink("https://www.iwara.tv/image/${vm.id}") },
            )
        }
        InfoSheet(
            state = sheet,
            head = { titleLines ->
                ImageInfoHead(vm, image, titleLines, onLikesClick = { showsLikers = true })
            },
            body = { bottomInset -> ImageInfoBody(image, bottomInset) },
            edgeAction = {
                AwaraFloatingLikeButton(
                    liked = image.liked,
                    onClick = reactionClick(image.liked, vm::likeOrUnlike),
                )
            },
        )
        ImagePickerSheet(
            state = picker,
            files = image.files,
            onSave = { picked -> saver.save(picked.map { it.toImageOriginal() }) },
        )
        WorkLikersSheet(
            visible = showsLikers,
            likers = vm.likers,
            title = stringResource(R.string.image_liked_users_title),
            emptyMessage = stringResource(R.string.image_liked_users_empty),
            fallbackTotal = image.numLikes,
            authorFollowFailures = remember(vm) { vm.events.followFailures() },
            pageSnackbar = snackbar,
            onDismissRequest = { showsLikers = false },
        )
    }
}

/** 图片占顶栏以下、收起的抽屉以上；屏幕宽、抽屉靠右时，占抽屉左边。 */
@Composable
private fun Modifier.besideSheet(sheetHeight: Dp): Modifier {
    val window = LocalWindowInfo.current.containerSize
    val isWide = with(LocalDensity.current) { window.width.toDp() } >= WIDE_SCREEN_WIDTH
    val insets = WindowInsets.safeDrawing
    return fillMaxSize()
        .windowInsetsPadding(insets.only(WindowInsetsSides.Top))
        .padding(top = TOP_BAR_HEIGHT)
        .then(
            if (isWide) {
                Modifier.windowInsetsPadding(
                        insets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                    )
                    .padding(end = SHEET_WIDTH_WHEN_WIDE + Awara.spacing.pageEdge)
            } else {
                Modifier.padding(bottom = sheetHeight)
            }
        )
}

/** 还在加载、没加载出来，或者已经删除。返回一直能点。 */
@Composable
private fun ImageNotReady(vm: ImageVM, onLeave: () -> Unit) {
    val centered = Modifier.fillMaxSize().padding(horizontal = 40.dp)
    MeasuredPage {
        when (val content = vm.state.content) {
            ImageContent.Loading -> {
                AwaraLoadingIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    prominent = false,
                )
                InfoSheet(
                    state = rememberImageInfoSheetState(),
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

/** 抽屉里的文字跟着抽屉一起动，量不准手指的速度，由不动的这一层来量。 */
@Composable
private fun MeasuredPage(
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val finger = remember { FingerSpeed() }
    AwaraPage(snackbarHost = snackbarHost) {
        Box(Modifier.fillMaxSize().measures(finger), content = content)
    }
}

/** 看大图时跟着淡出，那时有自己的一排按钮。 */
@Composable
private fun TopBar(onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    val preview = LocalImagePreview.current
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .graphicsLayer { alpha = 1f - preview.openness }
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                    )
                )
                .height(TOP_BAR_HEIGHT)
                .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AwaraIconButton(
            icon = Awara.icons.back,
            contentDescription = stringResource(R.string.navigate_back),
            onClick = onBack,
        )
        trailing()
    }
}

/** 保存图片。只有一张时直接存，有好几张时先问存哪些。 */
@Composable
private fun SaveButton(
    count: Int,
    enabled: Boolean,
    onSaveCurrent: () -> Unit,
    onSaveAll: () -> Unit,
    onPick: () -> Unit,
) {
    var isAsking by remember { mutableStateOf(false) }
    val current = stringResource(R.string.image_save_current)
    val all = stringResource(R.string.image_save_all, count)
    val some = stringResource(R.string.image_save_some)
    val icons = Awara.icons
    Box {
        AwaraIconButton(
            icon = icons.download,
            contentDescription = stringResource(R.string.image_save),
            onClick = { if (count == 1) onSaveCurrent() else isAsking = true },
            enabled = enabled,
        )
        AwaraDropdownMenu(expanded = isAsking, onDismissRequest = { isAsking = false }) {
            item(current, onSaveCurrent, icon = icons.image)
            item(all, onSaveAll, icon = icons.images)
            item(some, onPick, icon = icons.checkCircle)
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
    head: @Composable (titleLines: Int) -> Unit,
    body: (@Composable (bottomInset: Dp) -> Unit)?,
    edgeAction: (@Composable () -> Unit)? = null,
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
        val statusBar = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
        val sheetMaxHeight =
            if (isShort) maxHeight - statusBar - TOP_BAR_HEIGHT - LIKE_BUTTON_OVERHANG
            else maxHeight * SHEET_MAX_FRACTION
        ImageInfoSheet(
            state = state,
            bottomInset = bottomInset,
            modifier = width.align(Alignment.BottomEnd).heightIn(max = sheetMaxHeight),
            head = { head(if (isShort) 1 else 2) },
            body = body?.let { { it(bottomInset) } },
            edgeAction = edgeAction,
        )
    }
}

private fun Flow<ImageEvent>.followFailures(): Flow<LikersFailure.Follow> =
    filterIsInstance<ImageEvent.FollowFailed>().map { LikersFailure.Follow(it.following, it.reason) }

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
