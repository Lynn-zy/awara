package me.rerere.awara.ui.page.image

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.ui.component.awara.DRAG_MOMENTUM_SECONDS
import me.rerere.awara.ui.component.awara.DraggableValue
import me.rerere.awara.ui.component.awara.SheetGrabber
import me.rerere.awara.ui.component.awara.measures
import me.rerere.awara.ui.component.awara.rubberBand
import me.rerere.awara.ui.component.awara.trackVerticalDrag
import me.rerere.awara.ui.component.image.slidesOutForImagePreview
import me.rerere.awara.ui.style.Awara

internal const val IMAGE_INFO_SHEET_TEST_TAG = "image_info_sheet"

/** 收起时，信息下面还露出多少底色 */
private val PEEK_BELOW_HEAD = 10.dp

/** 往上拖过头时抽屉会离开屏幕底边，底色往下多画这么多才不露底 */
private val COLOR_BELOW_SCREEN = 60.dp

/** 伸在抽屉上沿外面的按钮和它的影子最多这么高，看大图时要一起滑出屏幕 */
private val ABOVE_SHEET = 48.dp

/** 往上往下拖过头时的阻力，数值照原型 */
private const val BEYOND_ENDS_ELASTICITY = 0.5f

/** 这一次按下，手指在动什么。先动了谁就一直算谁，松手才重新算。 */
private enum class Grip {
    Nothing,

    /** 按下时抽屉还在动，停在了手指下面，还没有拖 */
    CaughtSheet,
    Sheet,

    /** 带着里面的文字滚。滚到顶也不接着收抽屉，要松手再拖 */
    Text,
}

/** 图片信息抽屉停在哪里、被拖到了哪里。用 [rememberImageInfoSheetState] 创建。 */
@Stable
internal class ImageInfoSheetState(isExpanded: Boolean) : NestedScrollConnection {
    var isExpanded by mutableStateOf(isExpanded)
        private set

    /** 0 是收起，1 是展开，拖过头时会超出一点 */
    val openness = DraggableValue(if (isExpanded) 1f else 0f, visibilityThreshold = 0.001f)

    /** 收起时露出来多高 */
    var collapsedHeight by mutableIntStateOf(0)
        private set

    /** 收起和展开的高度差 */
    private var travel by mutableIntStateOf(1)

    /** 手指把抽屉拖到了离展开多远的地方，还没有算阻力 */
    private var fingerOffset = 0f

    private var grip = Grip.Nothing

    /** 完全收起了，抽屉里往上拉才看得见的部分这时不放到屏幕上：读屏走不进去，也点不到 */
    val hidesBody by derivedStateOf { !this.isExpanded && openness.value <= 0f }

    /** 现在露出来多高 */
    val visibleHeight: Float
        get() = collapsedHeight + openness.value * travel

    /** 离完全展开还差多少像素 */
    val offset: Float
        get() = (1f - openness.value) * travel

    internal fun onMeasured(collapsedHeight: Int, expandedHeight: Int) {
        this.collapsedHeight = collapsedHeight
        travel = (expandedHeight - collapsedHeight).coerceAtLeast(1)
    }

    fun toggle() {
        isExpanded = !isExpanded
    }

    fun collapse() {
        isExpanded = false
    }

    /** 手指按下。抽屉还在动就停在手指下面，不等拖起来：先继续走的话，拖起来时会跳一截。 */
    fun press() {
        grip = Grip.Nothing
        if (openness.isSettling && offset > 0f) {
            startDrag()
            grip = Grip.CaughtSheet
        }
    }

    /** 手指离开。按停以后一直没拖，就接着走完。 */
    fun lift() {
        if (grip == Grip.CaughtSheet) endDrag(null)
    }

    fun startDrag() {
        openness.grab()
        fingerOffset = offset
    }

    fun dragBy(deltaY: Float) {
        grip = Grip.Sheet
        fingerOffset += deltaY
        val beyond =
            when {
                fingerOffset < 0f -> fingerOffset
                fingerOffset > travel -> fingerOffset - travel
                else -> 0f
            }
        val resisted = rubberBand(abs(beyond), travel.toFloat()) * BEYOND_ENDS_ELASTICITY
        val shown = fingerOffset - beyond + if (beyond < 0f) -resisted else resisted
        openness.dragTo(1f - shown / travel)
    }

    /** @param velocityY 松手时的速度，手势中途被取消时为空，回到原来那一头 */
    fun endDrag(velocityY: Float?) {
        if (velocityY != null) {
            isExpanded = offset + velocityY * DRAG_MOMENTUM_SECONDS < travel / 2f
        }
        openness.release(-(velocityY ?: 0f) / travel)
    }

    /** 没完全展开时，手指先带着抽屉走。 */
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || offset <= 0f) return Offset.Zero
        if (!openness.isDragging) startDrag()
        val used = available.y.coerceAtLeast(-offset)
        dragBy(used)
        // 到顶了，剩下的留给里面的文字
        if (offset <= 0f) endDrag(0f)
        return Offset(0f, used)
    }

    /** 里面的文字已经在顶上，还往下拖就收起来。 */
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (consumed.y != 0f && grip != Grip.Sheet) grip = Grip.Text
        if (grip == Grip.Text || available.y <= 0f) return Offset.Zero
        if (!openness.isDragging) startDrag()
        dragBy(available.y)
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (!openness.isDragging) return Velocity.Zero
        endDrag(available.y)
        return available
    }

    companion object {
        val Saver =
            Saver<ImageInfoSheetState, Boolean>(
                save = { it.isExpanded },
                restore = { ImageInfoSheetState(it) },
            )
    }
}

@Composable
internal fun rememberImageInfoSheetState(): ImageInfoSheetState =
    rememberSaveable(saver = ImageInfoSheetState.Saver) { ImageInfoSheetState(isExpanded = false) }

/**
 * 画在页面里、贴着底边的信息抽屉。收起时只露出 [head]，往上拉露出 [body]，后面的图片照常能翻。
 *
 * 内容不够高时展开也不留空白，太高时 [body] 在抽屉里滚。拖动时中途能抓住反向。
 * 里面的文字跟着抽屉一起走，自己量不准手指的速度，页面要在不动的那一层挂 [measures]。
 *
 * @param bottomInset 系统手势条的高度
 * @param body 往上拉才看得见的部分，为空时拉不开，例如还在加载
 * @param edgeAction 一半嵌在抽屉右上沿的按钮，跟着抽屉走，按住它也能拖抽屉
 */
@Composable
internal fun ImageInfoSheet(
    state: ImageInfoSheetState,
    bottomInset: Dp,
    modifier: Modifier = Modifier,
    head: @Composable () -> Unit,
    body: (@Composable () -> Unit)?,
    edgeAction: (@Composable () -> Unit)? = null,
) {
    val aboveSheet = with(LocalDensity.current) { ABOVE_SHEET.toPx() }
    Box(
        modifier
            .graphicsLayer { translationY = state.offset }
            .slidesOutForImagePreview { state.visibleHeight + aboveSheet }
    ) {
        SheetSurface(state, bottomInset, head, body)
        if (edgeAction != null) {
            // 按钮有一半在抽屉外面，那一半抽屉收不到手势，所以自己也接着拖
            Box(
                Modifier.align(Alignment.TopEnd)
                    .padding(end = Awara.spacing.pageEdge)
                    .centeredOnTopEdge()
                    .dragsSheet(state)
            ) {
                edgeAction()
            }
        }
    }
}

/** 竖着的中线对齐上面放它的位置，一半露在外面。 */
private fun Modifier.centeredOnTopEdge() = layout { measurable, constraints ->
    val content = measurable.measure(constraints)
    layout(content.width, content.height) { content.place(0, -content.height / 2) }
}

@Composable
private fun SheetSurface(
    state: ImageInfoSheetState,
    bottomInset: Dp,
    head: @Composable () -> Unit,
    body: (@Composable () -> Unit)?,
) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    state.openness.SettleEffect(
        spec = Awara.motion.sheet.spec(0.001f),
        // 收好以后把里面的文字滚回开头，下次拉上来从头看
        onSettled = { if (!state.isExpanded) scope.launch { scroll.scrollTo(0) } },
    ) {
        if (state.isExpanded) 1f else 0f
    }
    val gestures =
        if (body == null) Modifier else Modifier.nestedScroll(state).dragsSheet(state)
    val color = Awara.colors.bar
    val corner = Awara.shapes.sheet
    Layout(
        contents =
            listOf(
                {
                    Column(Modifier.fillMaxWidth()) {
                        if (body == null) SheetGrabber() else Grabber(state)
                        head()
                    }
                },
                {
                    Box(
                        Modifier.fillMaxWidth()
                            .graphicsLayer { alpha = state.openness.value.coerceIn(0f, 1f) }
                            .verticalScroll(scroll)
                    ) {
                        body?.invoke()
                    }
                },
            ),
        modifier =
            Modifier.testTag(IMAGE_INFO_SHEET_TEST_TAG)
                .drawBehind {
                    drawRoundRect(
                        color = color,
                        size = Size(size.width, size.height + COLOR_BELOW_SCREEN.toPx()),
                        cornerRadius = CornerRadius(corner.toPx()),
                    )
                }
                .then(gestures),
    ) { (heads, bodies), constraints ->
        val width = constraints.maxWidth
        val fullWidth = Constraints(minWidth = width, maxWidth = width)
        val top = heads.single().measure(fullWidth)
        val peek = (PEEK_BELOW_HEAD + bottomInset).roundToPx()
        val room = (constraints.maxHeight - top.height).coerceAtLeast(peek)
        val rest = bodies.single().measure(fullWidth.copy(minHeight = peek, maxHeight = room))
        state.onMeasured(
            collapsedHeight = top.height + peek,
            expandedHeight = top.height + rest.height,
        )
        layout(width, top.height + rest.height) {
            top.place(0, 0)
            if (!state.hidesBody) rest.place(0, top.height)
        }
    }
}

/** 按住抽屉拖动。 */
private fun Modifier.dragsSheet(state: ImageInfoSheetState) =
    pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            state.press()
            try {
                trackVerticalDrag(
                    down = down,
                    renderedTranslationY = state::offset,
                    onStart = state::startDrag,
                    onDrag = state::dragBy,
                    onEnd = state::endDrag,
                )
                // 没拖起来，或者手指带着里面的文字在滚，也等到离开屏幕
                while (currentEvent.changes.any { it.pressed }) awaitPointerEvent()
            } finally {
                state.lift()
            }
        }
    }

/** 顶上的拖动条，点一下也能展开和收起。 */
@Composable
private fun Grabber(state: ImageInfoSheetState) {
    val name = stringResource(R.string.image_info)
    val current =
        stringResource(
            if (state.isExpanded) R.string.text_expand_state_expanded
            else R.string.text_expand_state_collapsed
        )
    SheetGrabber(
        Modifier.clickable(
                interactionSource = null,
                indication = null,
                onClickLabel =
                    stringResource(
                        if (state.isExpanded) R.string.text_collapse else R.string.text_expand
                    ),
                role = Role.Button,
                onClick = state::toggle,
            )
            .semantics {
                contentDescription = name
                stateDescription = current
            }
    )
}
