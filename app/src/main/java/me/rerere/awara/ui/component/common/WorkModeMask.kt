package me.rerere.awara.ui.component.common

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * 全局「工作模式」状态，由根部主题 [me.rerere.awara.ui.theme.AwaraTheme] 单点订阅偏好并注入，
 * 避免列表卡片在滚动重组时反复注册底层偏好监听；独立预览或测试环境未注入时默认关闭。
 */
val LocalWorkMode = compositionLocalOf { false }

private val WORK_MODE_COVER_BLUR_RADIUS = 8.dp

internal const val WORK_MODE_COVER_CONTENT_TEST_TAG = "work_mode_cover_content"
internal const val WORK_MODE_LEGACY_SCRIM_TEST_TAG = "work_mode_legacy_scrim"

internal enum class WorkModeCoverEffect {
    NONE,
    BLUR,
    LEGACY_SCRIM,
}

/**
 * 根据工作模式开关与运行环境的 Android API 版本解析静态封面遮罩策略。
 *
 * @param enabled 当前是否开启工作模式
 * @param sdkInt 当前系统 API 版本，默认取 [Build.VERSION.SDK_INT]
 * @return 应应用的渲染策略
 */
internal fun resolveWorkModeCoverEffect(
    enabled: Boolean,
    sdkInt: Int = Build.VERSION.SDK_INT,
): WorkModeCoverEffect =
    when {
        !enabled -> WorkModeCoverEffect.NONE
        sdkInt >= Build.VERSION_CODES.S -> WorkModeCoverEffect.BLUR
        else -> WorkModeCoverEffect.LEGACY_SCRIM
    }

/**
 * 统一的工作模式静态封面遮罩容器，供全项目视频封面、播单封面与用户头图复用。
 *
 * - 工作模式开启且运行于 Android 12（API 31）及以上时，对内部画面施加 `8dp` 模糊；
 * - 工作模式开启且运行于 Android 11 及以下时，因 Compose `Modifier.blur` 无效，叠加高遮蔽蒙层兜底；
 * - 工作模式关闭时保持原始绘制表现。
 *
 * 约定：仅包裹纯图片/封面内容；时长、点赞数、私密标签等浮层徽标应置于本容器外部，保持清晰可读。
 *
 * @param modifier 作用于外层容器的修饰符（尺寸、宽高比、圆角裁剪等）
 * @param enabled 是否启用工作模式遮罩，默认读取 [LocalWorkMode]
 * @param content 需要受工作模式保护的封面内容
 */
@Composable
fun WorkModeCoverBox(
    modifier: Modifier = Modifier,
    enabled: Boolean = LocalWorkMode.current,
    content: @Composable BoxScope.() -> Unit,
) {
    val effect = resolveWorkModeCoverEffect(enabled = enabled)
    Box(modifier = modifier, propagateMinConstraints = true) {
        Box(
            modifier =
                Modifier.testTag(WORK_MODE_COVER_CONTENT_TEST_TAG)
                    .then(
                        if (effect == WorkModeCoverEffect.BLUR) {
                            Modifier.blur(WORK_MODE_COVER_BLUR_RADIUS)
                        } else {
                            Modifier
                        }
                    ),
            propagateMinConstraints = true,
            content = content,
        )
        if (effect == WorkModeCoverEffect.LEGACY_SCRIM) {
            Box(
                modifier =
                    Modifier.matchParentSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .testTag(WORK_MODE_LEGACY_SCRIM_TEST_TAG),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.VisibilityOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
