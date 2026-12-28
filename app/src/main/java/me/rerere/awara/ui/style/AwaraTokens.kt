package me.rerere.awara.ui.style

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp

/**
 * 颜色角色，按用途命名。
 *
 * @property background 页面底色
 * @property backgroundPlain 通栏列表页的底色，不用分组卡片的页面使用
 * @property card 分组和卡片
 * @property cardNested 卡片里再套一层的底色
 * @property elevated 弹窗、菜单、抽屉等浮层
 * @property floating 悬在页面上的小块控件：菜单、页码条
 * @property lifted 拖动排序时抬起的行
 * @property bar 悬在内容上方的栏
 * @property label 正文和标题
 * @property labelSecondary 说明、时间等次要文字，分组名，以及可点的小图标
 * @property labelTertiary 禁用状态、占位文字和纯装饰
 * @property labelQuaternary 最弱的装饰
 * @property separator 分隔线
 * @property outline 控件的描边：输入框、没勾选的圈、开关关闭时的边
 * @property fill 控件底色，从 [fill] 到 [fillQuaternary] 依次变弱
 * @property pressed 整行按下时叠加的颜色
 * @property accent 强调色文字和图标
 * @property accentMuted 比 [accent] 弱一档的强调色：底栏选中项的文字
 * @property accentSoft 浅强调底：选中项、浅色按钮
 * @property onAccentSoft [accentSoft] 上的文字和图标
 * @property accentContainer 比 [accentSoft] 醒目的强调底：加载指示、进行中的按钮、日期区间；不表示选中
 * @property onAccentContainer [accentContainer] 上的文字和图标
 * @property accentFill 实心强调底：主按钮、勾选圈
 * @property onAccent [accentFill] 上的文字和图标
 * @property mediaAccent 视频画面上的强调色：播放进度；底下总是深色画面，不能用 [accent] 代替
 * @property danger 危险操作和错误文字
 * @property dangerSoft 浅红底：已删库等标签；下面四种颜色的浅底用法相同
 * @property onDangerSoft [dangerSoft] 上的文字和图标，其余 `on…Soft` 同理
 * @property dangerFill 实心红底：角标、左滑删除
 * @property onDanger [dangerFill] 上的文字和图标
 * @property warning 等待、重试等提醒
 * @property success 已完成、已下载
 * @property highlight 第二强调色：匹配标签等需要和 [accent] 区分的内容
 * @property like 喜欢和最爱
 * @property roleAdminSoft 管理员身份徽标浅底（固定语义色，不随壁纸色板偏移）
 * @property onRoleAdminSoft [roleAdminSoft] 上的文字
 * @property roleModeratorSoft 高级版主、版主与社区助理身份徽标浅底（固定语义色）
 * @property onRoleModeratorSoft [roleModeratorSoft] 上的文字
 * @property rolePremiumSoft 会员身份徽标浅底（固定语义色）
 * @property onRolePremiumSoft [rolePremiumSoft] 上的文字
 * @property teal 设置分组图标等需要更多颜色时使用
 * @property neutral 中性灰图标底
 * @property snackbar 提示条的底色
 * @property onSnackbar [snackbar] 上的文字
 * @property snackbarAccent [snackbar] 上的图标和操作按钮
 * @property scrim 浮层后面的遮罩
 */
@Immutable
data class AwaraColors(
    val background: Color,
    val backgroundPlain: Color,
    val card: Color,
    val cardNested: Color,
    val elevated: Color,
    val floating: Color,
    val lifted: Color,
    val bar: Color,
    val label: Color,
    val labelSecondary: Color,
    val labelTertiary: Color,
    val labelQuaternary: Color,
    val separator: Color,
    val outline: Color,
    val fill: Color,
    val fillSecondary: Color,
    val fillTertiary: Color,
    val fillQuaternary: Color,
    val pressed: Color,
    val accent: Color,
    val accentMuted: Color,
    val accentSoft: Color,
    val onAccentSoft: Color,
    val accentContainer: Color,
    val onAccentContainer: Color,
    val accentFill: Color,
    val onAccent: Color,
    val mediaAccent: Color,
    val danger: Color,
    val dangerSoft: Color,
    val onDangerSoft: Color,
    val dangerFill: Color,
    val onDanger: Color,
    val warning: Color,
    val warningSoft: Color,
    val onWarningSoft: Color,
    val success: Color,
    val successSoft: Color,
    val onSuccessSoft: Color,
    val highlight: Color,
    val highlightSoft: Color,
    val onHighlightSoft: Color,
    val like: Color,
    val likeSoft: Color,
    val onLikeSoft: Color,
    val roleAdminSoft: Color,
    val onRoleAdminSoft: Color,
    val roleModeratorSoft: Color,
    val onRoleModeratorSoft: Color,
    val rolePremiumSoft: Color,
    val onRolePremiumSoft: Color,
    val teal: Color,
    val neutral: Color,
    val snackbar: Color,
    val onSnackbar: Color,
    val snackbarAccent: Color,
    val scrim: Color,
)

/**
 * 文字样式，从大到小。
 *
 * @property largeTitle 一级页的大标题
 * @property title1 用户协议页、登录页的页首标题
 * @property title2 页面主角的名字：作者名、播单名；Apple 风格也用来写统计数字
 * @property title3 视频标题、「我的」资料行昵称
 * @property barTitle 顶栏、弹窗、抽屉和全屏表单的标题；Material 3 风格也用来写统计数字
 * @property titleTab 一级页顶栏的标题标签（如「视频 | 图片」）
 * @property headline 分节标题（如「作者的其他视频」「类似视频」、历史日期分组）、作者卡片名、空状态与加载失败标题
 * @property body 正文与输入框文字；加字重 Medium 用于列表项标题
 * @property callout 比正文小一档的内容、单列作品标题
 * @property subhead 列表项说明、按钮与筛选条目文案、双列作品标题
 * @property footnote 脚注
 * @property caption 时间、计数、Material 3 底栏文字与常规数字徽标
 * @property caption2 封面角标、紧凑红点角标；Apple 风格也用于底栏文字
 */
@Immutable
data class AwaraTypography(
    val largeTitle: TextStyle,
    val title1: TextStyle,
    val title2: TextStyle,
    val title3: TextStyle,
    val barTitle: TextStyle,
    val titleTab: TextStyle,
    val headline: TextStyle,
    val body: TextStyle,
    val callout: TextStyle,
    val subhead: TextStyle,
    val footnote: TextStyle,
    val caption: TextStyle,
    val caption2: TextStyle,
)

/**
 * 圆角半径，按元素大小取档，同一类元素用同一档。
 *
 * @property extraSmall 文字标签、角标、最小的缩略图
 * @property small 小缩略图、小控件
 * @property medium 缩略图、输入框
 * @property large 卡片和封面
 * @property extraLarge 列表分组、动作按钮
 * @property bubble 聊天气泡
 * @property popup 菜单、弹窗
 * @property sheet 底部抽屉和全屏表单的上沿
 */
@Immutable
data class AwaraShapes(
    val extraSmall: Dp,
    val small: Dp,
    val medium: Dp,
    val large: Dp,
    val extraLarge: Dp,
    val bubble: Dp,
    val popup: Dp,
    val sheet: Dp,
)

/**
 * 间距和线宽。
 *
 * @property pageEdge 页面左右边距
 * @property group 两个列表分组之间
 * @property row 同一分组里相邻两行之间
 * @property content 一行里图标、文字等内容之间
 * @property hairline 分隔线粗细
 */
@Immutable
data class AwaraSpacing(
    val pageEdge: Dp,
    val group: Dp,
    val row: Dp,
    val content: Dp,
    val hairline: Dp,
)

/**
 * 按压反馈的强度。
 *
 * @property cardScale 卡片、封面按下时缩到多少
 * @property controlScale 按钮、标签等控件按下时缩到多少
 * @property iconScale 圆形图标按钮按下时缩到多少
 * @property dimAlpha 文字按钮按下时的不透明度
 */
@Immutable
data class AwaraPress(
    val cardScale: Float,
    val controlScale: Float,
    val iconScale: Float,
    val dimAlpha: Float,
)
