package me.rerere.awara.ui.page.image

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import me.rerere.awara.R
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.toImageLarge
import me.rerere.awara.ui.component.awara.AwaraBottomSheet
import me.rerere.awara.ui.component.awara.AwaraButton
import me.rerere.awara.ui.component.awara.AwaraButtonSize
import me.rerere.awara.ui.component.awara.AwaraButtonVariant
import me.rerere.awara.ui.component.awara.AwaraCoverBadge
import me.rerere.awara.ui.component.awara.performToggle
import me.rerere.awara.ui.style.Awara

/** 一格最窄这么宽，手机竖着正好三列 */
private val CELL_MIN_WIDTH = 100.dp
private val CELL_GAP = 8.dp
private val MARK_SIZE = 24.dp
private val PICKED_OUTLINE = 3.dp

/** 选了哪几张图保存。用 [rememberImagePickerState] 创建。 */
@Stable
internal class ImagePickerState {
    var isOpen by mutableStateOf(false)
        private set

    /** 选中的是第几张，从 0 数 */
    var picked by mutableStateOf(emptySet<Int>())
        private set

    /** 打开选图，先勾上正在看的第 [current] 张。 */
    fun open(current: Int) {
        picked = setOf(current)
        isOpen = true
    }

    fun close() {
        isOpen = false
    }

    fun toggle(index: Int) {
        picked = if (index in picked) picked - index else picked + index
    }

    /** 全选，已经全选了就全部取消。 */
    fun toggleAll(count: Int) {
        picked = if (picked.size == count) emptySet() else (0 until count).toSet()
    }
}

@Composable
internal fun rememberImagePickerState(): ImagePickerState = remember { ImagePickerState() }

/**
 * 选几张图保存的底部抽屉。
 *
 * @param onSave 按原来的先后给出选中的图，抽屉这时已经关上了
 */
@Composable
internal fun ImagePickerSheet(
    state: ImagePickerState,
    files: List<File>,
    onSave: (List<File>) -> Unit,
) {
    AwaraBottomSheet(
        visible = state.isOpen,
        onDismissRequest = state::close,
        title = stringResource(R.string.image_pick_title),
        headerAction = {
            val isAllPicked = state.picked.size == files.size
            AwaraButton(
                text =
                    stringResource(
                        if (isAllPicked) R.string.image_pick_none else R.string.download_select_all
                    ),
                onClick = { state.toggleAll(files.size) },
                variant = AwaraButtonVariant.Text,
                size = AwaraButtonSize.Small,
            )
        },
        footer = {
            AwaraButton(
                text = stringResource(R.string.image_save_count, state.picked.size),
                onClick = {
                    state.close()
                    onSave(state.picked.sorted().map(files::get))
                },
                modifier = Modifier.weight(1f),
                size = AwaraButtonSize.Large,
                enabled = state.picked.isNotEmpty(),
            )
        },
        scrollable = false,
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(CELL_MIN_WIDTH),
            modifier = Modifier.weight(1f, fill = false),
            contentPadding =
                PaddingValues(
                    start = Awara.spacing.pageEdge,
                    end = Awara.spacing.pageEdge,
                    bottom = 12.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(CELL_GAP),
            verticalArrangement = Arrangement.spacedBy(CELL_GAP),
        ) {
            items(files.size) { index ->
                PickableImage(
                    file = files[index],
                    number = index + 1,
                    isPicked = index in state.picked,
                    onToggle = { state.toggle(index) },
                )
            }
        }
    }
}

@Composable
private fun PickableImage(file: File, number: Int, isPicked: Boolean, onToggle: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val description = stringResource(R.string.image_pick_number, number)
    val shape = RoundedCornerShape(Awara.shapes.medium)
    val accent = Awara.colors.accentFill
    val outline by
        animateColorAsState(
            targetValue = if (isPicked) accent else accent.copy(alpha = 0f),
            animationSpec = Awara.motion.fade.spec(),
            label = "picked_outline",
        )
    Box(
        Modifier.aspectRatio(1f)
            .clip(shape)
            .background(Awara.colors.fillSecondary)
            .toggleable(value = isPicked, role = Role.Checkbox) {
                haptics.performToggle(it)
                onToggle()
            }
            .semantics { contentDescription = description }
    ) {
        AsyncImage(
            model = file.toImageLarge(),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Box(Modifier.fillMaxSize().border(PICKED_OUTLINE, outline, shape))
        AwaraCoverBadge(
            text = "$number",
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
            emphasized = true,
        )
        PickedMark(isPicked, Modifier.align(Alignment.TopEnd).padding(6.dp))
    }
}

/** 图片右上角的勾选圈。底下的图什么颜色都有，没选时用半透明的黑底加白边。 */
@Composable
private fun PickedMark(isPicked: Boolean, modifier: Modifier) {
    val colors = Awara.colors
    val background by
        animateColorAsState(
            targetValue = if (isPicked) colors.accentFill else Color.Black.copy(alpha = 0.32f),
            animationSpec = Awara.motion.fade.spec(),
            label = "picked_mark",
        )
    Box(
        modifier =
            modifier
                .size(MARK_SIZE)
                .clip(CircleShape)
                .background(background)
                .then(
                    if (isPicked) Modifier
                    else Modifier.border(2.dp, Color.White.copy(alpha = 0.9f), CircleShape)
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (isPicked) {
            Image(
                imageVector = Awara.icons.check,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                colorFilter = ColorFilter.tint(colors.onAccent),
            )
        }
    }
}
