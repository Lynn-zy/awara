# Awara 设计系统（Material 3 落地参考）

本文记录阶段 1 结束时，Material 3 风格在代码中实际落地的取值与全部共享组件，供阶段 2 及之后编写页面查阅。

两种界面风格（Material 3 / Apple）共用同一套取值名、组件入口与页面代码；本文数值对应 Material 3，Apple 风格外观留待阶段 7 补齐。

## 相关文档

原型说明、开发计划与震动规范里已经写清的内容不在这里重复，直接查对应文档：

| 文档 | 内容 |
| --- | --- |
| [docs/design/redesign-plan.md](docs/design/redesign-plan.md) | 全站页面清单、产品决策、分阶段计划与双风格共码结构 |
| [docs/design/prototype/README.md](docs/design/prototype/README.md) | Material 3 原型说明、官方 M3 Expressive 令牌来源、通用差异清单 |
| [docs/design/prototype-apple/README.md](docs/design/prototype-apple/README.md) | 双风格共用操作规则、键盘避让规则、下拉刷新清单 |
| [docs/design/haptics.md](docs/design/haptics.md) | 震动触发条件与 `HapticFeedbackType` 分档 |
| [PRODUCT.md](PRODUCT.md) | 产品定位、用户场景与硬性约束 |
| [AGENTS.md](AGENTS.md) | 构建门禁、代码组织与核心架构不变量 |

## 编写页面的底线与自动检查

1. **所有取值经 `Awara` 读取**（`app/src/main/java/me/rerere/awara/ui/style/Awara.kt`）：`Awara.colors`、`Awara.typography`、`Awara.shapes`、`Awara.spacing`、`Awara.motion`、`Awara.press`、`Awara.icons`。不在页面硬编码十六进制颜色、字号、圆角、间距或动画参数。封面暗底遮罩与白色前景是例外，收在 `AwaraMediaCover.kt` 与 `AwaraCoverBadge.kt`。
2. **页面不判断风格、不直引 Material 3、不复用旧公共组件**：`Awara.style` 仅限 `ui/component/awara/` 内部切换画法。`PageMaterial3UsageTest` 扫描 `ui/page/`，未在 `material3-page-exemptions.txt` 豁免的页面直接引用 `androidx.compose.material3` 会失败；`ExperimentalMaterial3ExpressiveApi` 注解及实验性接口（`ContainedLoadingIndicator`、`LoadingIndicator`、`MaterialShapes`）只允许在 `ui/component/awara/` 内部使用。旧公共组件不会触发这项测试，重做页面时按「旧公共组件对照与沿用组件」一节替换。
3. **返回与分页走共享入口**：页面拦截返回必须用 `HandlePageBack` 或 `rememberPageBack`（`PageBackTest` 禁止其他文件直接引用 `BackHandler` 与 `PredictiveBackHandler`）；左右滑动页面必须用 `AwaraPager`，不直接用 `HorizontalPager`。
4. **状态留在风格外面**：滚动位置、当前标签、输入草稿、浮层开关由页面或 ViewModel 持有并传给共享组件，切换风格时不重建页面也不丢状态。
5. **震动查表**：新增震动对照 [docs/design/haptics.md](docs/design/haptics.md)，用 `RecordingHaptics` 写测试。
6. **并排的数据用空格隔开**：发布时间、播放数、粉丝数、大小这类并排的几项用 `joinFacts` 连成一行，中间空一个全角宽，不用「·」。前半句是名称、后半句是内容的才用「·」，例如「上次看到这里 · 今天 08:12」「本地视频 · 1080p」。

## 设计取值

以下全部数值核对自 `ui/style/AwaraTokens.kt`、`ui/style/Material3Tokens.kt`、`ui/style/AwaraMotion.kt` 与 `ui/theme/AwaraFonts.kt`。

### 颜色角色（`Awara.colors`）

下表按用途列出静态深浅两套色值。带透明度的 8 位色值采用 Compose 的 `#AARRGGBB` 格式。全部正文与成对容器通过 `AwaraColorsTest` 校验（WCAG AA ≥ 4.5:1）。

#### 底色与层级

| 角色 | 浅色 | 深色 | 用途 |
| --- | --- | --- | --- |
| `background` | `#F7F8FA` | `#131316` | 页面底色（深色为 M3 tone 6 深灰，非纯黑） |
| `backgroundPlain` | `#F7F8FA` | `#131316` | 通栏列表页底色，不用分组卡片的页面使用 |
| `card` | `#FFFFFF` | `#1F1F23` | 分组与卡片底色 |
| `cardNested` | `#E1E5EB` | `#2A2A2F` | 卡片内再套一层的底色 |
| `elevated` | `#FFFFFF` | `#2A2A2F` | 确认弹窗、M3 浅色底部抽屉底色 |
| `floating` | `#FFFFFF` | `#35353A` | 悬在页面上的小块控件：下拉菜单、悬浮页码条 |
| `lifted` | `#D8DDE5` | `#35353A` | 拖动排序时抬起的行 |
| `bar` | `#E9ECF0` | `#1F1F23` | 顶栏抬升态、收拢后的大标题顶栏、底部导航栏、M3 深色底部抽屉（与内部 `fillSecondary` 拉开层级）、全屏表单下拉脱离顶边后的底色、弹窗作品预览框 |

#### 文字、线条与中性填充

| 角色 | 浅色 | 深色 | 用途 |
| --- | --- | --- | --- |
| `label` | `#15171C` | `#F2F2F5` | 正文与标题 |
| `labelSecondary` | `#464A53` | `#A1A1AA` | 说明、时间等次要文字，分组名（加粗），以及可点小图标 |
| `labelTertiary` | `#737780` | `#71717A` | 禁用状态、占位文字与纯装饰 |
| `labelQuaternary` | `#2142464E` | `#1CFFFFFF` | 最弱的装饰 |
| `separator` | `#2142464E` | `#1CFFFFFF` | 分隔线 |
| `outline` | `#737780` | `#71717A` | 控件描边：输入框、未勾选圆圈、关闭态开关边框 |
| `fill` | `#D8DDE5` | `#35353A` | 控件底色第 1 档（搜索胶囊、开关关闭轨道、进度条底轨） |
| `fillSecondary` | `#E1E5EB` | `#2A2A2F` | 控件底色第 2 档（分段按钮底槽、筛选条目默认底、Subtle 按钮） |
| `fillTertiary` | `#E9ECF0` | `#1F1F23` | 控件底色第 3 档 |
| `fillQuaternary` | `#F0F2F5` | `#1B1B1F` | 控件底色第 4 档 |
| `pressed` | `#1715171C` | `#17F2F2F5` | 整行或菜单项按下时叠加的按压底色 |

#### 强调色与媒体强调色

| 角色 | 浅色 | 深色 | 用途 |
| --- | --- | --- | --- |
| `accent` | `#005FA8` | `#7CC0FF` | 强调色文字、链接、标签页指示条与进度条 |
| `accentMuted` | `#4E5D70` | `#B8C4D4` | 比 `accent` 弱一档的强调色：底栏选中项文字 |
| `accentSoft` | `#C6DCF8` | `#364A63` | 浅强调底：底栏胶囊、选中态分段按钮、筛选条目、菜单当前项、次要按钮 |
| `onAccentSoft` | `#0C1F35` | `#E2EAF4` | `accentSoft` 上的文字与图标 |
| `accentContainer` | `#D4E6FF` | `#0D4476` | 比 `accentSoft` 更醒目的强调底：加载指示底板、回顶按钮、进行中状态、日期区间（不表示选中） |
| `onAccentContainer` | `#001C38` | `#D6EAFF` | `accentContainer` 上的文字与图标 |
| `accentFill` | `#005FA8` | `#7CC0FF` | 实心强调底：主按钮、开启态开关轨道、勾选圈 |
| `onAccent` | `#FFFFFF` | `#002E55` | `accentFill` 上的文字与图标 |
| `mediaAccent` | `#7CC0FF` | `#7CC0FF` | 播放器画面上的进度强调色；画面始终是深色底，浅色主题也取深色档 |

#### 语义状态与分类色

| 角色 | 浅色 | 深色 | 用途 |
| --- | --- | --- | --- |
| `danger` | `#BA1A1A` | `#FFB4AB` | 危险操作、错误文字与图标（只用红色文字，不配红底） |
| `dangerSoft` / `onDangerSoft` | `#FFDAD6` / `#410002` | `#93000A` / `#FFDAD6` | 浅红底与前景：已删库等错误标签 |
| `dangerFill` / `onDanger` | `#BA1A1A` / `#FFFFFF` | `#FFB4AB` / `#690005` | 实心红底与前景：未读与待处理数字角标、左滑删除 |
| `warning` | `#8A5000` | `#FFCD8C` | 等待、重试等提醒 |
| `warningSoft` / `onWarningSoft` | `#FDE6C6` / `#5A3300` | `#4A300C` / `#FFCD8C` | 浅橙底与前景 |
| `success` | `#1B6738` | `#9EE2B6` | 已完成、已下载 |
| `successSoft` / `onSuccessSoft` | `#D3F0DE` / `#0F4E2A` | `#163626` / `#9EE2B6` | 浅绿底与前景 |
| `highlight` | `#6C4A94` | `#DFB8FF` | 第二强调色：匹配标签等需与 `accent` 区分的内容 |
| `highlightSoft` / `onHighlightSoft` | `#EFE0FF` / `#260A49` | `#4E2D70` / `#F3E0FF` | 浅紫底与前景 |
| `like` | `#B61C58` | `#FF9DBB` | 喜欢与最爱 |
| `likeSoft` / `onLikeSoft` | `#FFE0EA` / `#9E1A48` | `#3D1826` / `#FF9DBB` | 浅粉底与前景 |
| `roleAdminSoft` / `onRoleAdminSoft` | `#FDE5D2` / `#7A3B10` | `#4E2C15` / `#F9C692` | 管理员身份徽标浅底与前景（固定色，不随壁纸色板偏移） |
| `roleModeratorSoft` / `onRoleModeratorSoft` | `#EFE0FF` / `#4B2578` | `#3D2463` / `#E6D0FF` | 高级版主、版主与社区助理身份徽标浅底与前景（固定色） |
| `rolePremiumSoft` / `onRolePremiumSoft` | `#FCE0F2` / `#94156B` | `#541D44` / `#FFA8E4` | 会员身份徽标浅底与前景（固定色） |
| `teal` | `#006879` | `#7FD4E8` | 扩展图标分类色 |
| `neutral` | `#737780` | `#71717A` | 中性灰图标底 |

#### Snackbar（提示条）与遮罩

| 角色 | 浅色 | 深色 | 用途 |
| --- | --- | --- | --- |
| `snackbar` | `#292C32` | `#F2F2F5` | Snackbar 反色底 |
| `onSnackbar` | `#F0F2F6` | `#1E1E22` | Snackbar 正文 |
| `snackbarAccent` | `#7CC0FF` | `#005FA8` | Snackbar 图标与操作按钮 |
| `scrim` | `#57000000` | `#9E000000` | 浮层背后的遮罩 |

补充规则：
- **禁用透明度**：共享组件统一使用 `AwaraControlDefaults.kt` 中的 `DISABLED_CONTENT_ALPHA = 0.38f` 与 `DISABLED_CONTAINER_ALPHA = 0.12f`。
- **壁纸取色**：Android 12+ 通过 `readWallpaperPalette()` 读取系统色板，再由 `wallpaperMaterial3Colors()` 映射到全部语义角色。成对色保持 HCT 明度差 ≥ 50，浅色 `accentSoft` 混入 25% `accent1_200`，避免偏灰壁纸下选中胶囊与底槽糊成一片。Android 12 以下及预览回退 `Material3Tokens.kt` 内的鼠尾草青与暖琥珀参考色板。
- **视频画面与封面**：播放器与大图黑底保持纯黑；压在播放器画面上的提示、菜单和按钮一律用深色取值，底色见 `AwaraOnMediaDefaults`；封面暗底、渐变条、角标前景与喜欢过的心形（`#FF5C8A`）固定在 `AwaraMediaCover.kt` 与 `AwaraCoverBadge.kt`，不随深浅主题变。

### 字阶与字体（`Awara.typography`）

应用不做系统字号缩放，`FixedTextSizeActivity` 在 Activity 级覆盖 `fontScale = 1f`，保证弹窗、菜单等独立窗口同样固定字号。所有字阶行高按倍数计算并在行内垂直居中（`LineHeightStyle.Alignment.Center`、`Trim.None`）。

字体槽定义在 `ui/theme/AwaraFonts.kt`：
- `AwaraFonts.Brand`：内置可变字体 `Plus Jakarta Sans`（字重 400–800），中文与日文自动回退系统字体。
- `AwaraFonts.Plain`：`FontFamily.SansSerif`（系统无衬线字体）。
- `AwaraFonts.Mono`：`FontFamily.Monospace`（代码、调试与规则表达式）。
- 列表时长、点赞数、页码等需要对齐的数字附加 `fontFeatureSettings = "tnum"`。

| 档位 | 字号 | 行高倍数 | 字重 | 字距 | 字体槽 | 用途 |
| --- | --- | --- | --- | --- | --- | --- |
| `largeTitle` | `30.sp` | `1.2` | Bold (700) | `-0.02.em` | Brand | 一级页大标题（「库」「我的」） |
| `title1` | `26.sp` | `1.24` | Bold (700) | `-0.02.em` | Brand | 用户协议页、登录页的页首标题（阶段 4 启用） |
| `title2` | `22.sp` | `1.28` | SemiBold (600) | `-0.015.em` | Brand | 页面主角名（作者名、播单名）、下载摘要总速度、关于页应用名 |
| `title3` | `18.sp` | `1.32` | SemiBold (600) | `-0.01.em` | Brand | 视频标题、「我的」资料行昵称 |
| `barTitle` | `20.sp` | `1.3` | SemiBold (600) | `-0.015.em` | Brand | 顶栏、弹窗、抽屉、全屏表单标题，以及 M3 统计数字 |
| `titleTab` | `20.sp` | `1.2` | Bold (700) | `-0.02.em` | Brand | 一级页顶栏标题标签（「视频 \| 图片」） |
| `headline` | `16.sp` | `1.4` | SemiBold (600) | `0.sp` | Plain | 分节标题（「作者的其他视频」「类似视频」、历史日期分组）、作者卡片名、图片详情标题、空状态与加载失败标题 |
| `body` | `16.sp` | `1.48` | Normal (400) | `0.sp` | Plain | 正文与输入框文字；加字重 `Medium` 用于列表项标题（`AwaraListGroup`） |
| `callout` | `15.sp` | `1.44` | Normal (400) | `0.sp` | Plain | 比正文小一档的内容、单列作品标题 |
| `subhead` | `14.sp` | `1.42` | Normal (400) | `0.sp` | Plain | 列表项说明、按钮/筛选条目/标签文案、双列作品标题 |
| `footnote` | `13.sp` | `1.38` | Normal (400) | `0.sp` | Plain | 脚注、双列与单列的作者名、单列元信息、提示说明 |
| `caption` | `12.sp` | `1.34` | Normal (400) | `0.3.sp` | Plain | 时间、计数、辅助错误文案、M3 底栏文字、常规数字徽标（`compact = false`） |
| `caption2` | `11.sp` | `1.35` | SemiBold (600) | `0.4.sp` | Plain | 封面角标、紧凑红点数字角标（`compact = true`）；Apple 风格也用于底栏文字 |

### 圆角（`Awara.shapes`）

全圆胶囊直接使用 `CircleShape`（按压需要压方过渡的按钮用 `visualHeight / 2` 避免弹簧回弹拉平圆角）。嵌套圆角遵循 `inner = outer - padding`。

| 档位 | 数值 | 用途 |
| --- | --- | --- |
| `extraSmall` | `4.dp` | 分组内行内角、统计块内角、文字标签、单列时长角标、骨架默认圆角 |
| `small` | `8.dp` | 小缩略图、按钮按压压方态（Small / Medium）、M3 回顶按钮按压态 |
| `medium` | `12.dp` | 输入框、单列视频行封面、菜单选中项、弹窗作品预览框、按钮按压压方态（Large）、Snackbar |
| `large` | `16.dp` | 作品卡片与双列封面、视频详情操作按钮、M3 下拉菜单外框、M3 回顶按钮默认态、抽屉选项行 |
| `extraLarge` | `20.dp` | 列表分组外角、资料行卡片、统计块外角 |
| `bubble` | `20.dp` | 私信聊天气泡 |
| `popup` | `28.dp` | 确认弹窗外框（下拉菜单 M3 用 `large` 16dp，不用此档） |
| `sheet` | `28.dp` | 底部抽屉上沿、全屏表单下拉脱离顶边后的上沿 |

### 间距与列表排版常量（`Awara.spacing`）

| 档位 | 数值 | 用途 |
| --- | --- | --- |
| `pageEdge` | `16.dp` | 页面左右边距 |
| `group` | `20.dp` | 相邻列表分组之间、页面底部收尾留白 |
| `row` | `2.dp` | 同一列表分组内相邻行之间、水平统计块之间 |
| `content` | `12.dp` | 行内图标与文字之间、元素常规间距 |
| `hairline` | `1.dp` | 分隔线粗细 |

作品列表与骨架屏的排版尺寸统一收在 `AwaraMediaCardDefaults`（`ui/component/awara/AwaraMediaCard.kt`），骨架屏直接引用，避免加载完成后跳高：
- **双列卡片**：封面比例 `220:160`、网格左右边距 `12.dp`、顶部微距 `4.dp`、列间距 `10.dp`、M3 行间距 `8.dp`（图片瀑布流纵距 `8.dp`）。卡片底下自己还留了 `6.dp`，算在作者的点按范围里，看上去一共隔 `14.dp`。作者头像 `30.dp`，右边叠着名字和发布时间。
- **单列列表**：左侧封面 `140×102.dp`、水平内边距 `16.dp`、M3 垂直内边距 `9.dp`、封面与正文间距 `12.dp`。

### 动效档位、按压反馈与震动

#### 弹簧档位（`Awara.motion`）

每档弹簧以 `(response, damping)` 定义，`AwaraSpring.spec()` 按 `stiffness = (2π / response)²` 转为 Compose `spring()`。数值由 `AwaraMotionTest` 逐项与原型 `js/motion.js` 核对。

| 档位 | `response` | `damping` | 用途 |
| --- | --- | --- | --- |
| `page` | `0.34f` | `0.88f` | 页面推入返回、标签页左右滑、回顶与滚动定位 |
| `sheet` | `0.32f` | `0.86f` | 底部抽屉、全屏表单滑入与落定 |
| `popup` | `0.24f` | `0.72f` | 菜单、弹窗、Snackbar、回顶按钮弹出 |
| `popupOut` | `0.16f` | `1.0f` | 菜单、弹窗、Snackbar、回顶按钮收起 |
| `control` | `0.23f` | `0.70f` | 开关、分段按钮、底栏胶囊、按钮按压缩放与圆角形变 |
| `layout` | `0.32f` | `0.80f` | 行换位、流式标签增减、顶栏工具行收放、翻页整块滑入 |
| `fade` | `0.16f` | `1.0f` | 仅变颜色或透明度，永不过冲 |
| `lift` | `0.24f` | `0.68f` | 长按拖动排序抬起 |
| `pop` | `0.30f` | `0.56f` | 点赞等强调反馈 |
| `shake` | `0.26f` | `0.25f` | 输入错误摇头 |

- **减少动态效果**：应用设置「减少动态效果」或系统「移除动画」任一开启时生效。`AwaraMotion.reduce()` 将 `reduced` 置为 `true`，除 `fade` 外的 9 档弹簧均转为 `snap()`，同时通过 `toMotionScheme()` 同步注入 `MaterialTheme.motionScheme`。需要把位移改成淡入淡出（或把波浪与变形加载降级为呼吸与直线）的组件读取 `Awara.motion.reduced`。
- **按压反馈（`Awara.press`）**：`cardScale = 0.98f`、`controlScale = 0.96f`、`iconScale = 0.9f`、`dimAlpha = 0.68f`。减少动态效果时禁用缩放形变（见 `AwaraControlDefaults.awaraPressScale`）。
- **震动**：见 [docs/design/haptics.md](docs/design/haptics.md)。

### 图标（`Awara.icons`）

图标按用途定义在 `ui/theme/icon/AwaraIconSpec.kt`（`AwaraIconSet`，清点目录与中文用途见 `AwaraIconCatalog.kt`）。Material 3 注入 `MaterialSymbolsIconSet`（Material Symbols Outlined），Apple 注入 `PhosphorIconSet`。两套通过无状态 getter 延迟加载，不引入 `material-icons-extended`。

## 共享组件

### 相近组件选型速查

写页面时优先按这张表拍板，避免混用：

| 场景 | 选这个 | 不要混成 | 区分依据 |
| --- | --- | --- | --- |
| 普通二级页顶栏 | `AwaraTopBar` | `AwaraLargeTitleTopBar` / `AwaraFeedTopBar` | 有返回键与单行标题，无大标题收拢和工具行 |
| 一级页大标题（「库」「我的」） | `AwaraLargeTitlePage` | `AwaraTopBar` | 30sp 大标题随滚动收拢为 20sp 顶栏标题 |
| 发现 / 订阅两段顶栏 | `AwaraFeedTopBar` | `AwaraTopBar` + `AwaraTabRow` | 标题行本身是「视频 \| 图片」标签，下方工具行随滚动收起 |
| 切换内容分区（可左右滑） | `AwaraTabRow`（接 `PagerState`） | `AwaraSegmentedControl` | 内容切换用标签，指示条跟手；发现/订阅顶栏特例用 `AwaraTitleTabs` |
| 切换显示方式或选项 | `AwaraSegmentedControl` | `AwaraTabRow` / `AwaraFilterChip` | 互斥短选项（瀑布\|分页、评级、设置项），支持拖动切换 |
| 找东西的搜索输入 | `AwaraSearchField` | `AwaraTextField` | 灰底胶囊、放大镜、仅占位提示与清除键，无悬浮标签与报错区 |
| 表单填写字段 | `AwaraTextField` | `AwaraSearchField` | 描边方框，带悬浮标签、辅助与报错说明，弹窗内单行自动接键盘「完成」 |
| 通用操作按钮与筛选条目 | `AwaraButton` / `AwaraIconButton` 与 `AwaraFilterChip` | 互换 | 动作按钮用 `AwaraButton`（纯图标用 `AwaraIconButton`）；排序筛选、年份与已选作品 Tag 用 `AwaraFilterChip`，固定列宽网格（6 列月份）用 `AwaraCompactChoiceChip` |
| 浮层容器四选一 | 短操作与播放清晰度用 `AwaraDropdownMenu`，确认用 `AwaraAlertDialog`，多选/筛选/下载画质用 `AwaraBottomSheet`，多字段输入用 `AwaraFullScreenSheet` | 拿弹窗做长列表或拿抽屉做多字段表单 | 按交互密度与输入复杂度分层 |
| 作品列表展示 | 整页列表用 `VideoFeed` / `ImageFeed` + `WorkFeedFloatingBar` | 页面自己写 `LazyVerticalGrid` + `AwaraPaginationBar` | 内置黑名单过滤、骨架屏、空/错态、翻页入场、瀑布续加载与「上次看到这里」插槽；仅非标准容器时直接用 `AwaraVideoCard` / `AwaraImageCard` / `AwaraVideoRow` |
| 加载与进度表达 | 列表首屏用 `AwaraSkeleton*`，独立等待/下拉用 `AwaraLoadingIndicator(prominent=true)`，局部等待用 `prominent=false`，下载总进度用 `AwaraProgressBar(prominent=true)` | 混用圆圈与骨架，或在普通进度条上开波浪 | 波浪进度条只用于下载总进度等需要突出活跃态的位置，播放器仍用直线进度条 |
| 左右滑页面与系统返回 | `AwaraPager`、`HandlePageBack` / `rememberPageBack` | `HorizontalPager`、`BackHandler` | `AwaraPager` 防止横向翻页与惯性列表互吞手势；`HandlePageBack` 防止底层页面抢走返回 |
| 带阴影且淡入淡出的浮层卡片 | `Modifier.overlayCard`（仅共享组件内部） | 自己叠 `graphicsLayer { alpha }` + `shadow()` | 半透明图层直接裁阴影会出直角灰框 |

### 页面骨架、导航与返回

文件均位于 `app/src/main/java/me/rerere/awara/ui/` 下（下表省略公共前缀）。

| 组件 / 入口 | 什么时候用 | 接口所在文件 | 说明 |
| --- | --- | --- | --- |
| `AwaraPage` | 所有重做页面的根骨架 | `component/awara/AwaraPage.kt` | 传 `topBar`、`bottomBar`、`floatingBar`、`snackbarHost`；列表需消费传入的 `PaddingValues` |
| `AwaraTopBar` | 普通二级页顶栏 | `component/awara/AwaraTopBar.kt` | 内容滚到顶栏下时传 `elevated = true`；无返回键时 `onBack = null`；头部滚走后淡入标题传 `titleAlpha` |
| `AwaraLargeTitlePage`、`AwaraLargeTitleTopBar`、`AwaraLargeTitle`、`rememberAwaraLargeTitleState` | 带滚动收拢大标题的一级页（「库」「我的」） | `component/awara/AwaraLargeTitleTopBar.kt` | 优先直接用 `AwaraLargeTitlePage`；使用 `LazyListState` 且 `firstVisibleItemIndex > 0` 时需传不小于 `state.effectiveHeightPx` 的收拢值 |
| `AwaraFeedTopBar`、`AwaraTitleTabs`、`AwaraFeedToolRow`、`AwaraBrowseModeControl`、`AwaraFeedHeaderState` | 发现页、订阅页两段顶栏与工具行 | `component/awara/AwaraFeedHeader.kt`、`AwaraFeedHeaderState.kt` | 列表顶部按 `AwaraFeedTopBarDefaults.expandedHeight` 留白且收起时不要改，避免列表跳动；两页共用的骨架是 `ui/page/index/pager/IndexFeedPage.kt`，页面只给出两个列表和工具行 |
| `AwaraBottomBar`、`AwaraBottomBarItem` | 手机竖屏底部主导航 | `component/awara/AwaraBottomBar.kt` | 点已选中的项仍触发 `onSelect`（用于回顶），拖回原处不触发 |
| `AwaraNavigationRail`、`Modifier.besideNavigationRail` | 宽屏代替底栏的侧边导航 | `component/awara/AwaraNavigationRail.kt` | 复用 `AwaraBottomBarItem`；侧栏旁内容必须加 `besideNavigationRail()`，避免刘海双重留白 |
| `AwaraPager` | 一切左右滑动切换的页面容器 | `component/awara/AwaraPager.kt` | 必须传 `isListMoving` 报告当前页列表是否在滚动或越界回弹；页内 `AwaraWorkShelfRow` 横滑时优先滚货架，滚到尽头继续拖才翻页；相邻的页要提前准备好（例如看图）时传 `preloadedPages`；翻页时两页中间要留缝，传 `pageSpacing` |
| `AwaraTabRow` | 内容分区标签栏（简介\|评论、关注\|粉丝、扫描结果等） | `component/awara/AwaraTabRow.kt` | 占满页面宽度放，左右边距自带；内容在分页器里时用接 `PagerState` 的重载；标签多时传 `scrollable = true` |
| `HandlePageBack`、`rememberPageBack` | 页面级返回拦截与顶栏返回按钮 | `component/awara/PageBack.kt` | 固定顺序：收键盘 → 关页内浮层 → 退全屏 → 退多选 → 关行内搜索 → 离开页面；弹窗、菜单和抽屉自带窗口不需传入 |
| `PageNavHost` | 应用根导航容器（页面只注册 `page()`） | `PageNavHost.kt` | 提供转场、预测性返回预览与 `LocalIsCurrentPage` |

### 基础控件与输入

| 组件 / 入口 | 什么时候用 | 接口所在文件 | 说明 |
| --- | --- | --- | --- |
| `AwaraText` | 页面内所有文本 | `component/awara/AwaraText.kt` | 配合 `Awara.typography` 与 `Awara.colors` |
| `AwaraButton`、`AwaraButtonVariant`、`AwaraButtonSize` | 常规操作按钮 | `component/awara/AwaraButton.kt` | 五变体（`Primary` / `Secondary` / `Subtle` / `Text` / `Destructive`）三尺寸，触控不小于 `48.dp` |
| `AwaraIconButton` | 顶栏与工具区纯图标按钮 | `component/awara/AwaraIconButton.kt` | 触控 `48.dp`，必须提供 `contentDescription`，支持 `selected` 态 |
| `AwaraSegmentedControl` | 互斥显示方式或短选项切换 | `component/awara/AwaraSegmentedControl.kt` | 默认包裹文字，占满一行传 `Modifier.fillMaxWidth()`；工具行传 `compact = true` |
| `AwaraFilterChip`、`AwaraCompactChoiceChip` | 排序与筛选触发按钮、年份/月份/作品 Tag 筛选条目 | `component/awara/AwaraFilterChip.kt` | 打开菜单或删标签等动作项传 `role = Role.Button`，筛选开关用默认 `Role.Checkbox`；等宽网格用 `AwaraCompactChoiceChip` |
| `AwaraSwitch` | 布尔设置开关 | `component/awara/AwaraSwitch.kt` | 整行可点时优先用 `AwaraListGroupScope.switchItem`，或传 `tapsHandledByParent = true` |
| `AwaraCheckbox`、`AwaraCheckboxRow` | 复选框视觉指示与单行复选项（弹窗勾选、用户协议确认） | `component/awara/AwaraCheckbox.kt` | Material 3 为 4dp 圆角方框、Apple 为圆形勾选圈；`AwaraCheckboxRow` 触控高 48dp 并自带开/关震动 |
| `AwaraSearchField` | 搜索页、行内搜索、抽屉内搜索（标签、播单、关联作者） | `component/awara/AwaraSearchField.kt` | 高 `48.dp` 胶囊，自带聚焦防遮挡与清除按钮 |
| `AwaraTextField` | 需要填写与校验的字段（跳页、命名格式、登录、发私信、扫描规则） | `component/awara/AwaraTextField.kt` | 悬浮标签与错误说明；在 `AwaraAlertDialog` 内且单行时自动绑定键盘「完成」确认 |
| `AwaraAvatar` | 卡片作者、资料行、评论与用户列表头像 | `component/awara/AwaraAvatar.kt` | 没设置头像、账号已注销、加载不出来都显示网站的默认头像，全应用不用名字首字母；没登录时用 `AwaraGuestAvatar` |
| `AwaraCountBadge` | 未读私信/通知数、待处理好友请求数 | `component/awara/AwaraCountBadge.kt` | `count <= 0` 不渲染，大于 99 显示 `99+`；按钮或格子角标传 `compact = true` |
| `AwaraCoverBadge` | 封面角标（私享、图集张数、单列时长） | `component/awara/AwaraCoverBadge.kt` | `pill = true` 为胶囊（私享、多图），`pill = false` 为小圆角矩形（单列时长） |
| `AwaraCoverCheckMark` | 封面角上的勾选圈（选几张图片保存） | `component/awara/AwaraCoverBadge.kt` | 只管画，点按、震动和读屏由外层的 `toggleable` 处理 |
| `AwaraLabelTag`、`AwaraLabelTagTone`、`AwaraLabelBadge`、`AwaraUserNameLine` | 用户名旁小标签（身份徽标、评论「作者」「我」、作者页「已拉黑」）与不挤掉徽标的名字行 | `component/awara/AwaraLabelTag.kt` | 名字超长时优先省略名字保住徽标；360dp 窄屏配合英/日文多枚长徽标放不下时自动折行显示徽标 |
| `AwaraUserRoleBadges`、`rememberUserRoleLabelBadges`、`resolveUserRoleBadges` | 全站统一的 Iwara 身份与账号状态徽标（取代已删除的 `UserStatus`） | `component/iwara/UserRoleBadge.kt` | `limited`（受限）仅作者主页传 `showLimited = true`，列表、评论与作者卡片隐藏；`officer` 为「高级版主」，`restricted` 为「封禁」 |
| `AwaraFollowButton`、`AwaraFollowState` | 全站共用的关注按钮（作者卡片、点赞列表、关注/粉丝列表、用户搜索） | `component/awara/AwaraFollowButton.kt` | 三态（`NotFollowing` / `Following` / `Loading`）按当前语言锁定等宽，切态宽度不跳，触控高 48dp |
| `AwaraFoldableText`、`formatFoldableUrlLabel` | 视频简介、作者简介共用的可折叠长文本 | `component/awara/AwaraFoldableText.kt` | 复用 `RichText` 解析 Markdown 与安全链接（裸网址去协议超 28 字截短，具名链接保留原文）；默认两行渐隐并显示「展开」，折叠态高度只算可见内容、展开态预留至多伸出 16dp 的 48dp 可点区，统一配合 `ActionRowTopSpacing`（16dp）使用 |
| `AwaraVideoActionRow`、`AwaraVideoDownloadState` | 视频简介区一行四个等宽操作按钮（喜欢、播单、下载、分享） | `component/awara/AwaraVideoActionRow.kt` | 圆角 16dp，点喜欢时心形用 `pop` 弹簧轻弹且按钮等宽不跳；覆盖已喜欢、已加播单、下载中、已下载语义底色与读屏状态 |
| `AwaraFloatingLikeButton` | 悬浮在图片和抽屉上面的喜欢按钮（图片详情） | `component/awara/AwaraFloatingLikeButton.kt` | `48.dp` 见方，只有图标，喜欢数写在页面的信息行里；底色不透明、带影子；已经喜欢是浅粉底，刚点喜欢时图标弹一下 |
| `AwaraAuthorCard`、`AwaraAuthorCardSkeleton` | 视频和图片详情的作者卡片。页面里直接用下面的 `WorkAuthorCard` | `component/awara/AwaraAuthorCard.kt` | 44dp 头像、名字与 `badges`、粉丝与作品数、关注按钮；`isStatsLoading` 时两个数字用等高骨架占位，到达后高度不跳；拿不到的数字显示 `—`；放在抽屉里传 `isOnSheet = true`，换成亮一级的底色 |
| `WorkAuthorCard` | 把作者数据接到 `AwaraAuthorCard` 上，视频和图片详情共用 | `component/iwara/WorkAuthorCard.kt` | 身份徽标、点进主页、能不能关注、没登录去登录页都已内置；作者注销时只说明一句 |
| `AwaraTagFlow`、`AwaraTagChip`、`AwaraTagTranslationToggle`、`AwaraTagItem` | 作品标签折行流式区与「译 / 原」显示切换 | `component/awara/AwaraTagSection.kt` | 标签短按搜索、可选长按查看详情；32dp 视觉胶囊配 48dp 触控热区 |
| `WorkTags`、`TagInfoSheet` | 视频和图片详情共用的标签区：译名、点按搜索、长按看标签信息 | `component/iwara/WorkTags.kt`、`TagInfoSheet.kt` | 传作品的 `tags` 就行，译名和跳转搜索已内置，不用再接 `AwaraTagFlow` |
| `AwaraInlineLink` | 夹在一行小字里能点的几个字（「942 人喜欢」） | `component/awara/AwaraInlineLink.kt` | 强调色，Material 3 加粗，Apple 风格右边带小箭头；视觉只有一行字高，触控自动扩到 48dp |
| `WorkFacts` | 视频和图片详情标题下面的一行数据，最后是能点的喜欢数 | `component/iwara/WorkFacts.kt` | 点喜欢数看是谁喜欢了，配合 `WorkLikersSheet` 用；没登录时是普通文字，点不了 |
| `OptimisticSwitch`、`reactionClick`、`canChangeFollowing` | 点一下就变、失败再变回来的开关：喜欢、关注 | `component/iwara/OptimisticSwitch.kt`、`Reactions.kt` | `OptimisticSwitch` 放在 ViewModel 里，连点只发最后要的样子；`reactionClick` 管没登录去登录页和震动；`canChangeFollowing` 为假时不显示关注按钮 |
| `AwaraWorkShelf`、`AwaraWorkShelfHeader`、`AwaraWorkShelfRow`、`AwaraWorkShelfItem`、`AwaraWorkShelfSkeleton` | 视频简介「作者的其他视频」与已下载「作者专辑」共用的横排作品货架 | `component/awara/AwaraWorkShelf.kt` | 150×84dp 封面配右下时长与两行标题；置于 `AwaraPager` 内自动登记横向滚动区，先滚货架滚到头再翻页；货架还在滑时竖着滑，页面立刻跟手（`ShelfFling.kt`） |
| `AwaraVideoIntroSkeleton`、`AwaraVideoIntroDefaults` | 视频简介区整块骨架屏与排版间距/字阶单一真源 | `component/awara/AwaraVideoIntroSkeleton.kt`、`AwaraVideoIntroDefaults.kt` | 与真实简介共用间距和字阶（M3 视频标题为 `title3` 加粗 700、字距 `-0.015em`），替换后不跳高 |
| `AwaraCommentThread`、`AwaraCommentItem`、`AwaraCommentReplies`、`AwaraCommentDivider`、`AwaraCommentBody`、`AwaraCommentImage` | 视频评论与作者主页留言共用的评论条目、缩进回复展开区、正文与内嵌图片 | `component/awara/AwaraCommentItem.kt`、`AwaraCommentReplies.kt`、`AwaraCommentBody.kt`、`AwaraCommentDefaults.kt` | 正文沿用 `RichText` Markdown 与安全网址点击；评论图片关闭自动加载时显示「加载图片」按钮，加载中按 5:3 占位，失败可重试，成功态可点开大图预览；传 `onItemClick` 时点文字和空白处有反应，按下垫一块圆角底色；回复展开与收起连续过渡、中途可反向且下方评论不跳动 |
| `AwaraCommentComposer` | 视频评论、作者留言与私信对话共用的底部输入栏 | `component/awara/AwaraCommentComposer.kt` | 1–4 行自动增高，超 4 行框内滚动；支持回复提示条与取消、发送中进度、未登录态切换「登录后发表评论」；输入框里有替用户填好的字时用 `hasContent` 说明能不能发；默认 `staysAboveImagePreview()` |
| `CommentSection`、`CommentThreads`、`CommentSource` | 整个评论区：列表、回复、输入栏、编辑和删除。视频评论和作者留言已接 | `component/iwara/comment/` | `CommentThreads` 放在 ViewModel 里，加载、翻页、发表和草稿都归它；新的来源实现 `CommentSource`，按网站的顺序（最早的在前）给就行；页面传 `RowFeedScroll`，`listModifier` 挂在下拉刷新里面；现在能不能写、为什么不能写用 `CommentAccess` 说明 |
| `AwaraBlockedWorkCard`、`AwaraBlockedWorkRow` | 在线列表里黑名单作者的作品换成的占位 | `component/awara/AwaraBlockedWork.kt` | 不露封面、标题和作者，点了照样进详情；评论收成一行用 `AwaraCommentItemData.foldedText` |
| `AwaraCommentItemSkeleton`、`AwaraCommentListSkeleton` | 评论列表骨架屏 | `component/awara/AwaraCommentSkeleton.kt` | 与 `AwaraCommentItem` 共享 `AwaraCommentDefaults` 全部尺寸与字阶，替换后不跳高 |

### 列表分组与一级页模块

| 组件 / 入口 | 什么时候用 | 接口所在文件 | 说明 |
| --- | --- | --- | --- |
| `AwaraListGroup`、`AwaraItemTone` | 分组单列入口、设置页分组、「库」「我的」列表 | `component/awara/AwaraListGroup.kt` | 提供 `item`、`switchItem`（整行合并开关语义）、`customItem`；行尾文字自动限宽省略 |
| `AwaraUserRow`、`AwaraUserRowDivider`、`AwaraUserListSkeleton` | 平铺用户列表行（点赞列表、关注/粉丝、好友、用户搜索）与等高骨架屏 | `component/awara/AwaraUserRow.kt` | 44dp `AwaraAvatar`、名字与身份徽标、`@用户名` 副标题及右侧可选关注按钮；行间缩进分隔线从头像右侧起始 |
| `AwaraProfileRow`、`AwaraProfileSubtitleTone` | 「我的」页顶部账号资料与会话状态卡 | `component/awara/AwaraProfileRow.kt` | 不可点状态（如恢复中）传 `onClick = null`；警示与过期态用 `Warning` / `Danger` |
| `AwaraStatTiles`、`AwaraStatTileItem` | 水平等宽数字统计块（关注、粉丝、好友） | `component/awara/AwaraStatTiles.kt` | 未加载或失败传 `count = null` 显示占位横线，不传 `0` |

### 作品卡片、列表容器与分页/瀑布体系

| 组件 / 入口 | 什么时候用 | 接口所在文件 | 说明 |
| --- | --- | --- | --- |
| `AwaraVideoCard`、`AwaraImageCard`、`AwaraVideoRow`、`AwaraMediaCardDefaults` | 作品双列视频卡、双列图片卡、单列视频行 | `component/awara/AwaraMediaCard.kt` | 双列卡不展示已看变暗或进度条；`AwaraVideoRow` 的 `watchProgress` 与 `metaOverride` 仅限阶段 3 历史页传入；作者那一块单独可点，`onAuthorClick` 为空（账号注销、没有主页）时和点作品一样；`isLiked` 让心形变粉红 |
| `AwaraPlaylistRow`、`AwaraPlaylistListSkeleton` | 播单列表与作者主页播单标签的单列播单行及骨架屏 | `component/awara/AwaraPlaylistRow.kt` | 与 `AwaraVideoRow` 共用 140×102 封面与双风格按压，右下角标展示视频数 |
| `AwaraPlaylistHeader`、`AwaraPlaylistHeaderSkeleton` | 播单详情顶部居中封面拼图、播单名与作者/数量头部及骨架屏 | `component/awara/AwaraPlaylistHeader.kt` | 180×180 拼图按 0–4 张图自适应排布并接入工作模式遮罩；`onTitleTopMeasured` 联动顶栏标题淡入 |
| `WorkCountToolRow` | 作品列表上方的「总数 + 瀑布 \| 分页」工具行（最爱、播单详情） | `component/iwara/WorkCountToolRow.kt` | 向上滚动跟列表滚走，下拉刷新时保持原地不动，从工具行往下拖也能触发刷新 |
| `VideoFeed`、`ImageFeed`、`FeedInsertion` | 视频/图片作品列表页（发现、订阅、搜索、最爱、播单、作者作品） | `component/iwara/WorkFeed.kt` | 接 `PagedFeedState`，列表状态、黑名单过滤、骨架屏与瀑布续加载均已内置；顶栏高度传给 `topPadding` 且收起时不要改；一部都没有时要说别的，传 `emptyText` |
| `AwaraLastSeenDivider`、`rememberLastSeenInsertion` | 订阅页及发现页按日期排序时的「上次看到这里」分隔线 | `component/awara/AwaraLastSeenDivider.kt`、`component/iwara/LastSeenInsertion.kt` | 单列传 `inRows = true`；无法区分新旧的排序或筛选把 `list` 传 `null` |
| `WorkFeedFloatingBar` | 作品列表右下角悬浮控件，放在 `AwaraPage.floatingBar` | `component/iwara/WorkFeedFloatingBar.kt` | 自动在页码条与回顶按钮间切换；列表底部按 `WorkFeedFloatingBarDefaults.clearance` 留白；列表不是作品（评论）时用同一文件里的 `FeedFloatingBar`，位置自己定 |
| `AwaraPaginationBar` | 分页模式悬浮页码条 | `component/awara/AwaraPaginationBar.kt` | 一般经 `WorkFeedFloatingBar` 使用，点击页码打开跳页弹窗 |
| `AwaraJumpPageDialog`、`validateJumpPageInput` | 点击页码条后输入目标页码 | `component/awara/AwaraJumpPageDialog.kt` | 服务端总页数仅为估算时传 `allowProbeBeyondMaxPage = true` |
| `AwaraScrollToTopButton` | 滚过一屏后出现的回顶按钮 | `component/awara/AwaraScrollToTopButton.kt` | 放在 `AwaraPage.floatingBar` 内，不触发 Snackbar 上下跳位 |
| `WorkSortMenu`、`WorkSortAndFilterControls` | 作品排序下拉菜单与排序/筛选组合条 | `component/iwara/WorkSortMenu.kt` | 放在触发按钮同一 `Box` 内自动锚定；搜索排序用 `SearchSort.toWorkSortItem` |
| `WorkFilterSheet` | 发现页与作者主页筛选抽屉 | `component/iwara/WorkFilterSheet.kt` | 作者主页传 `showRating = false`；多个列表共用一个抽屉时传不同 `target` 隔离草稿 |
| `PagedListLoader`、`PagedFeedState`、`RefreshRunner`、`BrowseMode`、`BrowseModeStore`、`VideoListLayout` | 列表分页/瀑布状态机、下拉刷新执行器与全站共享浏览设置 | `component/iwara/PagedListLoader.kt`、`BrowseMode.kt`、`VideoListLayout.kt` | 全站「瀑布 \| 分页」与「双列 \| 单列」共用设置，一处修改其余列表即时同步 |
| `AwaraPullToRefresh` | 所有有网络请求的列表与页面下拉刷新 | `component/awara/AwaraPullToRefresh.kt` | 首屏未返回时传 `enabled = false`；空态和错态需保持可滚动以支持下拉重试 |
| `AwaraFeedTail`、`LoadNextPageEffect` | 瀑布列表末尾状态与接近末尾自动续加载 | `component/awara/AwaraFeedTail.kt` | 失败与暂停态需用户点击 `onLoadNext` 触发 |
| `AwaraSkeleton*`、`AwaraEmptyState`、`AwaraErrorState` | 列表加载骨架屏、空状态、错误重试 | `component/awara/AwaraListStates.kt` | 骨架屏 `columns` 需与真实列表一致；空态和错态嵌入已有滚动容器时传 `scrollable = false` |

### 浮层与反馈

| 组件 / 入口 | 什么时候用 | 接口所在文件 | 说明 |
| --- | --- | --- | --- |
| `AwaraAlertDialog`、`AwaraDialogAction`、`AwaraDialogMediaPreview` | 确认弹窗、带单行输入或作品小封面的弹窗 | `component/awara/AwaraAlertDialog.kt` | 超过 2 个按钮或 `stackedActions = true` 自动纵向排列；危险操作只用红字；按钮点击不自动改外部 `visible` |
| `AwaraDropdownMenu`、`AwaraMenuScope` | 排序、倍速、播放清晰度、更多操作等锚点菜单 | `component/awara/AwaraDropdownMenu.kt` | 放在触发按钮同一 `Box` 内自动锚定；内部由 `MenuSlide.kt`（`MenuSlideState`、`slidesToSelect`）提供短菜单按住滑选，需滚动时自动让给滚动 |
| `AwaraBottomSheet`、`AwaraSheetSectionTitle`、`AwaraSheetChoiceList`、`AwaraSheetCheckList`、`AwaraCountPill` | 筛选、保存到播单、点赞列表、下载画质选择等底部抽屉 | `component/awara/AwaraBottomSheet.kt`、`AwaraSheetPrimitives.kt`、`AwaraSheetCheckList.kt` | 内置 `LazyColumn` 时传 `scrollable = false`；抽屉内弹提示用自带的 `snackbarHost` 槽，避免被抽屉窗口遮挡；`AwaraSheetChoiceList` 单选传 `singleChoice = true`，不能选的项传 `enabled = false`，行尾说明用 `trailingText`；`AwaraSheetCheckList` 供可滚动左侧勾选框列表与骨架屏复用；`AwaraCountPill` 用于标题旁数字胶囊 |
| `SaveToPlaylistSheet` | 全站共用的「保存到播单」抽屉（视频详情、播单详情、搜索结果） | `component/iwara/SaveToPlaylistSheet.kt` | 按 `videoId` 驱动，不绑定页面 ViewModel；打开按当前归属初始化草稿，点「完成」仅提交差量，部分失败保留成功项并支持重试，内置新建播单弹窗；挂在可滚动项内时传入长生命周期 `scope` 避免滚动回收取消保存 |
| `WorkLikersSheet`、`WorkLikers` | 视频和图片详情共用的「谁喜欢了」抽屉 | `component/iwara/WorkLikersSheet.kt`、`WorkLikers.kt` | `WorkLikers` 放在 ViewModel 里，告诉它去哪里拿名单、作者是谁；翻页、关注、失败提示都已内置；作者也在名单里时，和作者卡片用同一个关注开关 |
| `AwaraFullScreenSheet` | 多字段表单（发起私信、命名格式、扫描规则） | `component/awara/AwaraFullScreenSheet.kt` | 内置 `LazyColumn` 时传 `scrollable = false`；表单内弹提示用自带的 `snackbarHost` 槽 |
| `AwaraSnackbarHost`、`rememberAwaraSnackbarState` | 短暂提示反馈（取代 Toast） | `component/awara/AwaraSnackbar.kt` | 最多 1 个操作按钮；停留时间按内容自动选（一行 3 秒、两行 3.8 秒、带按钮 4.4 秒），常驻传 `persistent = true`；显示进度时用 `update` 原地换文字 |
| `AwaraLoadingIndicator` | 独立居中/下拉刷新（`prominent = true`）或轻量局部加载（`prominent = false`） | `component/awara/AwaraLoadingIndicator.kt` | 随下拉手势驱动时传 `progress`，减少动态效果自动降级为柔和呼吸 |
| `AwaraProgressBar`、`AwaraIndeterminateProgressBar` | 确定/不确定进度条 | `component/awara/AwaraProgressBar.kt` | `prominent = true` 仅用于下载总进度，暂停或减少动态效果自动展平为直线 |

### 看图

| 组件 / 入口 | 什么时候用 | 接口所在文件 | 说明 |
| --- | --- | --- | --- |
| `LocalImagePreview`、`rememberImagePreviewSource`、`Modifier.imagePreviewSource` | 点小图放大到全屏（评论图片、头像、头图） | `component/image/ImagePreviewState.kt`、`ImagePreviewSource.kt` | 每个页面由 `PageNavHost` 包好了 `ImagePreviewHost`；`imagePreviewSource` 标在图片本身上，不要标在带边框的容器上；抽屉和弹窗里要自己再包一层 |
| `PreviewGallery` | 一组图点开后能左右翻（图片详情） | `component/image/ImagePreviewState.kt` | 传给 `LocalImagePreview` 的 `open(gallery, page)`；`onTurn` 里让页面跟着翻到同一张，关闭时才缩得回去；`thumbnail` 传已经加载过的图，原图下载好以前先顶着 |
| `Modifier.staysAboveImagePreview` | 压在小图上面的悬浮条、输入栏 | `component/image/ImagePreviewSource.kt` | 图从它下面飞出、飞回它下面 |
| `Modifier.slidesOutForImagePreview` | 看大图时要让出位置的抽屉（图片详情的信息抽屉） | `component/image/ImagePreviewSource.kt` | 跟着图片放大往下滑出屏幕，往下拖着关闭时跟着回来；页面上别的东西要跟着变，读 `LocalImagePreview.current.openness` |
| `OnBlackBackdrop` | 压在视频画面、全屏图片上的一整块内容，里面的共享组件一律用深色取值 | `component/awara/AwaraOnMedia.kt` | 浅色主题下菜单、按钮也是深色；播放器控件层、大图预览、播放器加载封面都套它 |
| `AwaraOnMediaPill`、`AwaraOnMediaText`、`AwaraOnMediaIcon`、`AwaraOnMediaIconButton`、`AwaraOnMediaLoading`、`Modifier.onMediaPress` | 播放器画面上的提示胶囊、一行小字、配字的小图标、图标按钮、加载圈和按压反馈 | `component/awara/AwaraOnMedia.kt` | 颜色取 `AwaraOnMediaDefaults`。视频画在单独一层，模糊不到，Apple 风格用更深的底色代替毛玻璃；普通页面上的按钮用 `AwaraIconButton` |
| `rememberFullImagePainter`、`FullImageStatus` | 黑底看大图：解码到放大也清楚的大小、加载圈和单张重试 | `component/image/FullImage.kt` | 大图预览用。`FullImageStatus` 自带深色底，图片详情的浅色背景上也用它 |
| `rememberImageSaver` | 把一张或一批图片存进相册 | `component/image/ImageSaver.kt` | 自带旧系统的权限申请、进度和结果提示，保存中 `isSaving` 为真；一批里有没存成的，提示条上能只重试那几张 |

### 共用手势、动效与排版辅助

| 组件 / 入口 | 什么时候用 | 接口所在文件 | 说明 |
| --- | --- | --- | --- |
| `AwaraSwipeRow`、`SwipeRowsState`、`closesSwipeOnTouchOutside` | 已下载等列表行左滑删除 | `component/awara/AwaraSwipeRow.kt` | 操作完成或取消后必须调 `SwipeRowsState.close()`；多选时传 `enabled = false` |
| `rememberReorderState`、`reordersOnLongPress`、`reorderableItem` | 下载任务、扫描规则长按拖动排序 | `component/awara/ReorderState.kt` | `onReorder` 回调里需立即更新 `items` 再持久化，否则松手先跳回原处 |
| `SelectionState`、`selectsOnLongPress` | 已下载、作者文件夹等长按进入多选 | `component/awara/SelectionState.kt` | 页面需同时提供显式「选择」按钮，不能只靠长按进入 |
| `CollapsibleTop`、`Modifier.collapses`、`Modifier.measures` | 列表上方能收起的一块（竖屏播放器、作者主页的头图）：往上推先收它，往下拉先展开它，展开到底才轮到下拉刷新 | `component/awara/CollapsibleTop.kt` | `collapses` 挂在列表外面、下拉刷新里面，放到外面手指拖动会先触发刷新；`measures` 挂在最外层不动的地方，松手后惯性才接得上 |
| `rememberOutsideDragState`、`dragsList`、`takesOverDrags` | 列表外区域（顶栏、标签栏）纵向拖动联动列表与下拉刷新 | `component/awara/OutsideDrag.kt` | 区域不在 `AwaraPullToRefresh` 内时传 `handOverTo`，并在列表外挂 `takesOverDrags` |
| `AnimatedFlow` | 换行流式条目增减过渡（筛选已选标签等） | `component/awara/AnimatedFlow.kt` | `internal`，供模块内共享组件复用；`items` 不能有重复 |
| `Modifier.awaraHorizontalEdgeFade` | 横向滚动行溢出边缘渐隐（工具行、年份行） | `component/awara/AwaraEdgeFade.kt` | 支持 `ScrollState` 与 `LazyListState`，放在 `horizontalScroll` 前面 |
| `Modifier.overlayCard` | 浮层组件内部淡入淡出带阴影卡片 | `component/awara/OverlayCard.kt` | `internal`，供 `ui/component/awara/` 内部复用（菜单、弹窗、Snackbar、回顶按钮） |
| `FeedScroll`、`GridFeedScroll`、`MasonryFeedScroll`、`RowFeedScroll` | 统一追踪网格、瀑布流和单列列表的滚动位移、首屏判定、惯性状态与回顶 | `component/awara/FeedScroll.kt` | 供 `AwaraPager`、`AwaraFeedHeaderState`、`WorkFeedFloatingBar` 共享 |

### 旧公共组件对照与沿用组件

`ui/component/common/` 与 `ui/component/iwara/` 里仍保留一批待清理的旧组件。`PageMaterial3UsageTest` 只拦截页面直接引用 `androidx.compose.material3`，不会拦截这些旧组件；重做页面时按表替换：

| 旧组件 | 换成 |
| --- | --- |
| `Button`、`BackButton`、`BetterTabBar` | `AwaraButton`、`AwaraTopBar` 的返回键、`AwaraTabRow` |
| `DialogProvider`（`LocalDialogProvider`）、`SelectButton` | `AwaraAlertDialog`、`AwaraDropdownMenu` |
| `MessageProvider`（`LocalMessageProvider`）、Toast | `AwaraSnackbarHost` |
| `Spin`、`Skeleton`、`EmptyStatus`、`ErrorStatus` | `AwaraLoadingIndicator`、`AwaraSkeleton*`、`AwaraEmptyState`、`AwaraErrorState` |
| `SearchInput` / `LocalSearchInput`、`SwipeRefresh` | `AwaraSearchField`、`AwaraPullToRefresh` |
| `Avatar`（`common` 与 `iwara`）、`Tag`、`TagChip`、`MediaBadge` | `AwaraAvatar`、`AwaraFilterChip`、`AwaraCoverBadge` |
| `MediaCard`、`PagedMediaGrid`（`PagedStaggeredGridPage`）、`PaginationBar` | `VideoFeed` / `ImageFeed`、`WorkFeedFloatingBar` |

以下公共组件与工具没有新替代品，重做页面时继续沿用：
- `RichText`（`ui/component/iwara/RichText.kt`）：简介、评论、私信的 Markdown 渲染。
- `WorkModeCoverBox`（`ui/component/common/WorkModeMask.kt`）：工作模式封面遮罩（不经 `AwaraVideoCard`/`AwaraImageCard`/`AwaraVideoRow` 画封面时直接包裹）。
- `shownLikesOf`（`ui/hooks/ShownLikes.kt`）：列表里一部作品显示多少喜欢、自己喜欢过没有。在详情页点成的喜欢和取消记在 `LikeChanges` 里，列表不用刷新就跟着变。画作品卡片时用它，不直接读 `numLikes` 和 `liked`。
- `rememberBlockedDisplay`、`rememberListedWorks`（`ui/hooks/OnlineBlocklist.kt`）：黑名单里的人的内容该照常显示、换成占位还是不显示。不走 `VideoFeed` / `ImageFeed` 的在线列表用后者去掉完全隐藏的，再用 `ListedMediaCard` 画。
- `rememberDownloadPermissionGate`、`DownloadPermissionDialog`（`ui/component/iwara/DownloadPermissionGate.kt`）：下载前检查通知和存储权限，没有时说明原因再去要，给了以后接着做原来的事。
- `Context.openUrl`（`util/ContextUtil.kt`）：打开链接，非 Iwara 外部网页自动先弹外链确认。

## 和原型不一致的地方及原因

两版通用的几处已确认差异见 [Material 3 原型说明「和应用不同、以应用为准的地方」](docs/design/prototype/README.md#和应用不同以应用为准的地方12-26-核对两版通用)，这里不再重复。

以下是原型说明未覆盖、代码中实际落地的差异及原因：

| 位置 | 代码做法 | 原型做法 | 原因 |
| --- | --- | --- | --- |
| 颜色与字阶结构 | 统一抽象为双风格共用的 `AwaraColors` 与 `AwaraTypography`（含 `barTitle` 与 `titleTab`），通过 `FixedTextSizeActivity` 在 Activity 级固定 `fontScale = 1f` | 30 级 M3 CSS 字阶变量映射到 `--t-*`，单页 DOM 固定像素 | 一套页面代码同时驱动 Material 3 与 Apple 两种风格；Activity 级覆写可覆盖弹窗和菜单的独立窗口 |
| 壁纸取色 | Android 12+ 实时读系统色板映射（规则见上文「颜色角色」），Android 12 以下回退原型参考色板；阶段 1 `Theme.kt` 暂传 `wallpaperColor = false` | 固定一套鼠尾草青与暖琥珀参考色板，在控制面板实时开关 | 真实设备需要适配任意壁纸色相并守住 AA 对比度；设置页「跟随壁纸取色」在阶段 4 重做设置页时接通新体系 |
| 横屏矮视口与软键盘 | 浮层在软键盘弹出且剩余高度不足时按先底栏再顶栏顺序让位（不重建输入框），确认弹窗内单行输入框由键盘「完成」触发首选确认；筛选抽屉矮视口放不下整块时允许标题与已选标签滚出顶部保住搜索框和候选区 | 仅做 390dp 手机竖屏演示，无横屏键盘压缩 | 防止横屏软键盘把输入框挤出屏幕，同时避免重建输入框导致焦点丢失 |
| 窄屏省略与宽屏多列 | 列表行尾文字限宽 `156.dp` 省略；宽屏切换 `AwaraNavigationRail`，视频卡片按最小宽 `146.dp` 排 2–4 列，单列宽屏按 `360.dp` 排 1–3 列 | 仅做 390dp 手机竖屏单/双列演示 | 保证长文案不挤没标题，宽屏下卡片不会被拉得过大 |
| 跳页探测与标签检索 | `AwaraJumpPageDialog` 支持服务端估算总页数时超页探测（`allowProbeBeyondMaxPage`）；`WorkFilterSheet` 结合本地四语言译名词库与远端接口回退检索 | 固定总页数、内置静态标签列表 | 适配 Iwara 真实接口不总返回精确总页数以及多语言标签检索需求 |
| 浮层淡入阴影 | 菜单、弹窗、Snackbar 与回顶按钮经 `Modifier.overlayCard` 扩出阴影缓冲区后再设图层透明度 | 直接用 CSS `box-shadow` 与 `opacity` | Android 硬件图层在半透明时会按组件边界裁切伸出的阴影形成直角灰框 |
| 阶段 1 边界 | 正式版不暴露「界面风格」开关（仅 `BuildConfig.LAB_ENABLED` 实验室可切）；Apple 风格毛玻璃与「降低透明度」尚未实现；未重做的旧页面仍在 `material3-page-exemptions.txt` 豁免名单内 | 两套原型可直接互相切换，含全部 48 个页面 | 按 [redesign-plan.md](docs/design/redesign-plan.md) 先完成 Material 3 版并逐阶段清空豁免，Apple 风格与切换在阶段 7–8 落地 |
