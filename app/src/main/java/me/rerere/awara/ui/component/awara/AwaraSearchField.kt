package me.rerere.awara.ui.component.awara

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.style.AwaraStyle

private val SEARCH_FIELD_HEIGHT = 48.dp

/**
 * 搜索框：放大镜、占位提示，有内容时带清除按钮。
 *
 * 用来找东西的输入用它；要填写的字段用 [AwaraTextField]，那边有悬浮标签和报错说明，这里没有。
 * Material 3 画成全圆角的胶囊，Apple 画成小圆角的灰底框。
 *
 * @param placeholder 没有输入时提示能搜什么
 * @param onSearch 按下键盘上的搜索键
 */
@Composable
fun AwaraSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Awara.colors
    val isMaterial = Awara.style == AwaraStyle.Material3
    val hasInput = value.isNotEmpty()
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.staysInViewWhileFocused().fillMaxWidth(),
        textStyle = Awara.typography.body.copy(color = colors.label),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        singleLine = true,
        cursorBrush = SolidColor(colors.accent),
        decorationBox = { input ->
            Row(
                modifier =
                    Modifier.height(SEARCH_FIELD_HEIGHT)
                        .background(
                            // 和抽屉、页面的底色至少差两档，边界才看得清
                            if (isMaterial) colors.fill else colors.fillTertiary,
                            if (isMaterial) CircleShape
                            else RoundedCornerShape(Awara.shapes.medium),
                        )
                        .padding(
                            start = if (isMaterial) 14.dp else 12.dp,
                            end = if (hasInput) 0.dp else 14.dp,
                        ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Awara.icons.search,
                    contentDescription = null,
                    modifier = Modifier.size(if (isMaterial) 20.dp else 18.dp),
                    tint = colors.labelSecondary,
                )
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (!hasInput) {
                        AwaraText(
                            text = placeholder,
                            style = Awara.typography.body,
                            color =
                                if (isMaterial) colors.labelSecondary else colors.labelTertiary,
                            maxLines = 1,
                        )
                    }
                    input()
                }
                if (hasInput) ClearInputButton { onValueChange("") }
            }
        },
    )
}
