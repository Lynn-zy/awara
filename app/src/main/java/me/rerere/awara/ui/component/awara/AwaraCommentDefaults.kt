package me.rerere.awara.ui.component.awara

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import me.rerere.awara.ui.style.Awara

/**
 * 评论条目、回复展开区与评论骨架屏共享的尺寸、间距与字阶真源，确保骨架替换为真实评论时不跳高。
 */
object AwaraCommentDefaults {
    /** 评论组左右边距（对齐原型 `.cthread` 16dp） */
    val ThreadHorizontalPadding = 16.dp

    /** 评论组顶部内边距 */
    val ThreadTopPadding = 14.dp

    /** 评论组底部内边距 */
    val ThreadBottomPadding = 6.dp

    /** 一级评论头像直径 */
    val TopLevelAvatarSize = 32.dp

    /** 二级回复头像直径 */
    val ReplyAvatarSize = 24.dp

    /** 头像与右侧正文区的水平间距 */
    val AvatarToBodyGap = 10.dp

    /** 头部作者信息行最小高度（与右侧「更多」按钮视觉高度对齐，保证骨架与真实评论不跳高） */
    val HeaderMinHeight = 24.dp

    /** 头部到正文的垂直间距 */
    val BodyTopSpacing = 2.dp

    /** 正文到操作行的垂直间距 */
    val ActionRowTopSpacing = 4.dp

    /** 操作行视觉高度；行内按钮触控区向外扩至 48dp */
    val ActionRowVisualHeight = 32.dp

    /** 回复区左缩进（对齐一级评论正文左边缘：32dp 头像 + 10dp 间距） */
    val ReplyIndent = TopLevelAvatarSize + AvatarToBodyGap

    /** 每条回复顶部的垂直间距 */
    val ReplyTopSpacing = 10.dp

    /** 回复左侧竖线中心相对评论组内容左边缘的偏移（穿过一级评论头像中轴） */
    val ThreadLineOffsetX = TopLevelAvatarSize / 2

    /** 回复左侧竖线宽度 */
    val ThreadLineWidth = 1.5.dp

    /** 评论内嵌图片最大宽度（5:3 对应 200×120dp） */
    val ImageMaxWidth = 200.dp

    /** 评论内嵌图片占位宽高比 */
    const val ImageAspectRatio = 5f / 3f

    /** 评论可点控件最小触控尺寸 */
    val MinTouchTarget = 48.dp

    /** 评论作者名称字阶 */
    val AuthorNameStyle: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = Awara.typography.subhead.copy(fontWeight = FontWeight.SemiBold)

    /** 评论时间等辅助信息字阶 */
    val MetaStyle: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = Awara.typography.footnote

    /** 评论正文字阶（行高 1.5 对齐两版原型 `.cm-text`） */
    val BodyStyle: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = Awara.typography.subhead.copy(lineHeight = 1.5.em)

    /** 底部「回复」「展开回复」操作文字字阶 */
    val ActionStyle: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = Awara.typography.caption.copy(fontWeight = FontWeight.SemiBold)
}

/** 评论作者相对当前作品或账号的关系标记。 */
enum class AwaraCommentAuthorRole {
    /** 普通评论者 */
    None,

    /** 当前视频或主页作者 */
    Author,

    /** 当前登录账号本人 */
    Self,
}

/**
 * 单条评论的纯展示数据模型，解耦具体业务实体以供视频评论、作者主页留言与展示页复用。
 *
 * @property id 评论唯一标识
 * @property authorName 作者显示名称；为空或空白时自动回退本地化占位文案
 * @property authorDeleted 作者账号是否已注销；为 `true` 时显示已注销占位并禁止点击头像和名字
 * @property avatarModel Coil 支持的头像数据，为 `null` 时按名称首字或中性图标占位
 * @property roleBadges 身份与账号状态徽标列表（来自 `rememberUserRoleLabelBadges`）
 * @property authorRole 相对当前作品或登录账号的标记（「作者」或「我」）
 * @property relativeTimeText 已格式化的相对时间文案（如「2 小时前」）
 * @property body 原始 Markdown 评论正文（可含内嵌图片语法与网址）
 * @property canOpenAuthorProfile 是否允许点击头像或名字进入作者主页
 */
@Immutable
data class AwaraCommentItemData(
    val id: String,
    val authorName: String?,
    val authorDeleted: Boolean = false,
    val avatarModel: Any? = null,
    val roleBadges: List<AwaraLabelBadge> = emptyList(),
    val authorRole: AwaraCommentAuthorRole = AwaraCommentAuthorRole.None,
    val relativeTimeText: String = "",
    val body: String = "",
    val canOpenAuthorProfile: Boolean = !authorDeleted,
)

/** 回复展开区末尾的加载与分页状态。 */
sealed interface AwaraCommentRepliesTail {
    /** 无额外尾部内容 */
    data object None : AwaraCommentRepliesTail

    /** 正在加载首批回复或更多回复 */
    data object Loading : AwaraCommentRepliesTail

    /**
     * 回复加载失败，可在原地点击重试且不影响其它评论。
     *
     * @property message 失败说明；为空时使用默认失败文案
     * @property onRetry 点击重试回调
     */
    data class Error(
        val message: String = "",
        val onRetry: () -> Unit,
    ) : AwaraCommentRepliesTail

    /**
     * 还有更多回复未展开。
     *
     * @property remainingCount 可选剩余未加载条数；为 `null` 或非正数时仅显示「查看更多回复」
     * @property onLoadMore 点击加载更多回调
     */
    data class HasMore(
        val remainingCount: Int? = null,
        val onLoadMore: () -> Unit,
    ) : AwaraCommentRepliesTail
}

/**
 * 底部输入栏左侧可选展示的当前用户头像信息。
 *
 * 视频评论与作者留言传入当前账号头像；私信对话传 `null` 不显示头像。
 *
 * @property model Coil 支持的头像数据
 * @property displayName 无图首字占位用的显示名
 */
@Immutable
data class AwaraComposerAvatar(
    val model: Any?,
    val displayName: String?,
)
