# Material 3 Expressive 设计原型说明

本目录是 Awara 的 **Material 3 Expressive（2025–2026）** 交互原型，以 `docs/design/prototype-apple/` 为 100% 业务基准，用于真实实现 Jetpack Compose 界面时的视觉与交互对照，以及未来双主题（Material 3 / Apple）一键切换的契约参考。

## 打开方式

- **直接打开**：双击 `docs/design/prototype/index.html` 用 Chrome 打开即可（纯静态脚本，不依赖构建或本地服务）。
- **本地静态服务**：使用 `.claude/launch.json` 中的 `prototype` 配置，打开 `http://127.0.0.1:5179/prototype/`。
- **切换到 Apple 风格**：在「设置 → 外观与浏览 → 界面风格」里直接切，启动画面盖一下再揭开，接着当前页面用。两个原型文件夹要放在同一级目录。
- 字体（Plus Jakarta Sans、Roboto、Roboto Mono、Noto Sans SC）和图标（Material Symbols Outlined 可变字体）通过 Google Fonts 加载，离线环境会回退系统字体并缺失符号字形。

## 目录结构

```text
docs/design/prototype/
├── index.html             # 设备壳、Pixel 状态栏、左侧控制面板与模块入口
├── css/
│   ├── base.css           # MD3 色彩角色、5 级 Surface、Brand/Plain 与 Emphasized 字阶、10 级圆角、Expressive 弹簧曲线
│   ├── components.css     # M3 Expressive 组件样式（TopAppBar、PrimaryTabRow、分段按钮与筛选条目、7 形状 Loading、Menu、Dialog、Sheet、OutlinedTextField、Ripple、触控热区）
│   └── screens.css        # 各业务页面布局（64dp Flexible NavigationBar、统一 16px 圆角视频操作栏、下载摘要 Wavy 总进度、DateRangePicker 等）
└── js/
    ├── motion.js          # Expressive Spatial / Effects 弹簧参数、速度追踪、动量投射与橡皮筋
    ├── icons.js           # 语义图标名 → Material Symbols Outlined 映射表
    ├── data.js            # 虚构业务数据与刷新增量队列
    ├── core.js            # 全局状态持久化、外观应用（主题 / 壁纸取色 / 减少动态效果 / 工作模式）
    ├── handoff.js         # 切换界面风格：用启动画面盖住，把当前状态交给另一份原型后再揭开（和 Apple 版同名文件内容相同，两份一起改）
    ├── nav.js             # 导航栈、64dp Flexible NavigationBar、Android 预测性返回、Contained Loading 下拉刷新与 Ripple
    ├── ui.js              # 列表卡片、分段按钮、PrimaryTabRow 与分页器联动、7 形状加载器、下载摘要 Wavy 进度条、浮层与表单
    ├── keyboard.js        # 模拟软键盘与 --ime 键盘避让
    ├── date-range.js      # M3 DateRangePicker 自定义日期范围选择器
    ├── player.js          # 画布播放器、直线进度条（按住加粗 / A-B 循环）、缓冲态 7 形状加载器与横竖屏全屏
    ├── screens-main.js    # 启动画面、用户协议、发现、订阅、库、我的
    ├── screens-watch.js   # 视频详情与评论、作者主页、图片详情
    ├── screens-search.js  # 搜索三阶段与筛选抽屉
    ├── screens-library.js # 下载任务（含 Wavy 总进度与环形单任务队列）、已下载、作者分组、关联作者、本地导入与扫描结果、历史、最爱、播单
    ├── screens-social.js  # 关注和粉丝、好友、好友请求、黑名单、通知、私信与对话、登录
    ├── screens-settings.js# 设置首页与四个分类详情、命名格式全屏表单、更新弹窗
    └── panel.js           # 左侧控制面板与 48 个页面直达入口
```

## V3 M3 Expressive 规范与来源契约（Source Contract）

以下明确区分**直接取自官方 Compose M3 Expressive 令牌（`androidx.compose.material3.tokens`）的精确数值**与**Awara 结合双主题同构与业务密度作出的产品设计决策**，避免混淆规范基准与本地定制。

### 来自官方 M3 Expressive 令牌（From M3）

- **Flexible Navigation Bar**（`NavigationBar` / `NavigationBarVerticalItem` v0_11_0）：
  - 内容区高度 `ContainerHeight = 64.0dp`（替代旧 M3 的 `80.0dp`）；
  - 竖向胶囊指示器 `ActiveIndicatorWidth = 56.0dp`、`ActiveIndicatorHeight = 32.0dp`、`ItemActiveIndicatorShape = CornerFull`、`ItemActiveIndicatorIconLabelSpace = 4.0dp`、`IconSize = 24.0dp`。
- **7 形状 Contained Loading Indicator**（`LoadingIndicator` v0_7_0）：
  - `ContainerWidth = 48.0dp`、`ContainerHeight = 48.0dp`、`ContainerShape = CornerFull`（`primary-container` 底）、内部变形图形 `ActiveSize = 38.0dp`（`on-primary-container`），循环切换 7 种 M3 Expressive 抽象几何形态。
- **Wavy Linear Progress Indicator**（`LinearProgressIndicator` v0_7_0）：
  - `ActiveThickness = 4.0dp`、`ActiveWaveAmplitude = 3.0dp`、`ActiveWaveWavelength = 40.0dp`、`WaveHeight = 10.0dp`、`TrackActiveSpace = 4.0dp`、`StopSize = 4.0dp` 末端圆点（本原型应用于下载任务摘要卡全局总进度）。
- **10 级 Shape 阶梯与光学圆角**（`ShapeTokens` 14_1_0）：
  - `0 / 4 / 8 / 12 / 16 / 20 / 28 / 32 / 48 / full`（`20 / 32 / 48dp` 为 Expressive 新增）；嵌套圆角遵循 `inner = outer − padding`。
- **30 级字阶（15 Baseline + 15 Emphasized）**（`TypeScaleTokens` v0_103）：
  - 同字号与行高，仅字重和字距变化：`Title Medium/Small` 与全部 `Label` 升至 **Bold**，`Display / Headline / Title Large` 升至 **Medium** 且字距归零；大字阶走 Brand 字体槽，正文与标签走 Plain 字体槽。
- **Expressive Motion Springs**（`ExpressiveMotionTokens` v0_14_0）：
  - Spatial（位移动画与圆角形变，允许轻微回弹）：Default `damping 0.8 / stiffness 380`、Fast `0.6 / 800`、Slow `0.8 / 200`；
  - Effects（颜色与透明度，阻尼恒为 `1.0` 永不过冲）：Default `1.0 / 1600`、Fast `1.0 / 3800`、Slow `1.0 / 800`；
  - Web 映射曲线：Fast spatial `cubic-bezier(0.42, 1.67, 0.21, 0.90) 350ms`、Default spatial `(0.38, 1.21, 0.22, 1.00) 500ms`、Fast effects `(0.31, 0.94, 0.34, 1.00) 150ms`、Default effects `(0.34, 0.80, 0.34, 1.00) 200ms`。

### Awara 产品设计决策（Product Decisions, not in M3）

- **色彩与动态主题**：默认静态深色用 M3 规定明度的深灰，底色 `#131316`（tone 6），容器 `#1B1B1F` → `#35353A`（tone 10、12、17、22）；卡片用 `surface-container`（`#1F1F23`），和底色才分得开。原来是和 Apple 版一样的纯黑，12-27 改成深灰：纯黑和卡片反差大，看着偏硬，M3 本身也不用纯黑。播放器和看图的背景仍是纯黑。配合纯净品牌蓝 `primary: #7CC0FF` 与紫罗兰 `tertiary: #DFB8FF`；浅色采用纯净中性浅面（`surface: #F7F8FA`、纯白卡片 `#FFFFFF`、`primary: #005FA8`、`tertiary: #6C4A94`）；开启「跟随壁纸取色」（`.wallpaper-color`）时按 M3 官方标准低色度（Neutral `Chroma = 6`）在基底上克制叠加微青色相（深色 `#0E1513` → `#303634`），并搭配鼠尾草青 `primary` 与暖琥珀 `tertiary`。全部文本与容器配对满足 WCAG AA（≥ 4.5:1），全站零 `backdrop-filter`。
- **颜色角色的分工（12-23 统一）**：同一种含义在所有页面只用一种颜色。
  - 选中态一律是 `secondary-container` + Bold：底栏指示器、筛选条目、分段按钮、菜单当前项、已加播单。四套配色的 `secondary-container` 都重新调过，和分段槽、底栏底色分得开；
  - `primary` 给主按钮、链接、进度、标签页指示条，`primary-container` 给下载中等进行中的状态；
  - 分组名（设置、「库」、筛选抽屉、搜索建议里的小标题）用 `on-surface-variant` 加粗（12-28 定）。原来是 `primary`，看着像能点的，也和开关、选中项抢眼；
  - 「喜欢」和「最爱」一律是粉色 `like-container`：视频页按钮、图片页按钮、库里的「最爱」图标；
  - `error` 只给错误、删除和未读（数字徽标与未读圆点同色），不当装饰色用；
  - `--media-accent` 给播放器上的进度条、滑块。画面始终是深色底，所以浅色主题也用深色那一档 primary（`#7CC0FF`，壁纸取色时 `#7ED6C5`），已播与未播部分的对比度不低于 3:1。
- **标签页与分段按钮的分工（12-23 统一）**：切换**内容**用 PrimaryTabRow（视频详情、作者主页、最爱、关注和粉丝、好友请求、扫描结果），可以左右滑动，内容不满一屏时下面的空白处也能滑，指示条与文案同宽；切换**显示方式或选项**用分段按钮（瀑布 | 分页、评级、设置项、规则模式）。首页和订阅的「视频 | 图片」直接用标题当标签。
- **字体与固定字号**：Brand 槽选用 `Plus Jakarta Sans`，Plain 槽选用 `Roboto + Noto Sans SC`；按项目 12-17 决定采用固定像素字阶，不做全局字号缩放。Headline 与 Title Large 的 Emphasized 官方是 Medium，这里加重到 600–700。
- **弹簧取值**：`js/motion.js` 在官方 Expressive 档位上把阻尼调高了一点，小控件约 `0.70`（官方 Fast spatial `0.6`），页面 `0.88`（官方 Default spatial `0.8`），回弹更收敛。
- **搜索框和填写框的分工（12-26 定）**：找东西的输入用灰底胶囊（`.field`），对应 M3 的 Search，只有占位提示；要填写的字段用描边方框（`.m3-field`），对应 M3 的 Outlined text field，一定带悬浮标签。抽屉里的胶囊高 48px，底色用 `surface-container-highest`，和抽屉底色隔两档才看得清边界。
- **标题字号**：顶栏、弹窗、抽屉和全屏表单的标题都是 20px，字重 600。
- **顶栏与底栏高度**：TopAppBar `50px`（官方 `64dp`），多露出一截作品；底栏是 `64px` 内容区加 `24px` 手势导航区，共 `88px`。
- **高密度内容适配与视觉克制（V3.1 / V3.2 校准）**：
  - **分段切换控件（`.seg`）与筛选芯片（`.chip`）保持统一圆角胶囊形态**：取消方圆割裂形变，`.seg` 采用无硬边框的柔和圆角胶囊槽（内部按钮统一全圆角），工具行筛选芯片与右侧「瀑布 | 分页」保持一致的圆角形态，通过 `secondary-container` 底色与 Emphasized Bold 区分选中态；
  - **工具行放不下时横向滚动**：英文、日文文案较长，360dp 宽的手机上排序和筛选放不下，左侧这一段可以横向滚动并渐隐，右侧「瀑布 | 分页」始终完整；
  - **视频详情 4 操作按钮保持统一 `16px`（`CornerLarge`）圆角**：不作椭圆↔方形变或按压扩宽挤压，通过柔和语义容器色（默认 `surface-container-high`、已喜欢 `like-container`、已加播单 `secondary-container`、下载中 `primary-container`、已下载 `success-container`）与描边/实心图标清晰区分状态；
  - **Wavy 波浪进度条克制使用**：M3 Expressive Wavy 波浪进度条仅用于下载任务摘要卡的全局总进度（有活跃任务时呈流动波浪，全部暂停或减少动态效果时展平为直线），与下方单任务环形进度队列呼应；视频播放器保持干净利落的直线进度条（完整保留按住加粗、拖动预览与 A-B 循环高亮）；
  - 列表悬浮页码条高度收窄至 `44px`（官方标准 FloatingToolbar 为 `64dp`），减少对双列视频封面的遮挡。
- **彻底去 Apple 化与原生 Android 细节**：全站列表移除 `>` / `›` 披露箭头；状态栏采用 Pixel 三角信号 `signal_cellular_4_bar`；设置页多选项全部改为上下舒展（`.cell-stacked`）配柔和圆角分段胶囊；底部抽屉采用平铺 `.sheet-list` 去除盒中套盒；全屏表单使用 `OutlinedTextField`（`.m3-field`）；Vertical Segmented Menu 选中项采用 `secondary-container` 圆角高亮；`DateRangePicker` 去外框并以连续 `primary-container` 色带衔接起止区间。
- **无障碍与减少动态效果**：可点击元素统一接入 Ripple（滚动区内按下延迟 `100ms`）；小于 48px 的按钮用 `::after` 把触控区补到 `48×48`，相邻元素挨得近时以不互相盖住为准（折行的筛选条目约 40px 高）。水波纹由 `.m3-ripple-clip` 单独裁切，按钮自己不要设 `overflow: hidden`，否则补出来的触控区会一起被裁掉；开启「减少动态效果」后，Wavy 波浪展平为直线、7 形状加载器降级为柔和呼吸、页面与浮层改淡入淡出。

## 和应用不同、以应用为准的地方（12-26 核对，两版通用）

照着原型做应用时，这几处不用改回来：

- **页码条**：应用按 360dp 宽的手机收小成 180 × 40dp，两种风格的位置和操作一样，换风格不用重新适应。
- **可点区域**：菜单每行、顶栏图标按钮都不小于 48dp，这是 Android 的要求。两版原型的顶栏图标是 44px。
- **底栏**：图标和文字在 64dp 内容区里上下居中，原型偏下 4px。
- **「库」「我的」的大标题**：离状态栏更近，「我的」在 360dp 宽的手机上正好放得下一屏。
- **封面角标**：画集张数、时长的角标比原型矮。原型没设行高，被默认行高撑高了。
- **视频和图片各记各的**页码、排序和筛选，原型是共用一份。
- **筛选里搜标签**：键盘弹出后，标签区在应用里占满抽屉剩下的高度，搜索框只在键盘弹出时挪一次，候选多少都不动。原型按候选的高度滚，打字时会上下跳。
- **已选标签增减**：应用里去掉的淡出，后面的滑过来补位，换行时搜索框跟着平滑地挪。原型是直接变。
- **没登录时的「关注」**：应用里作者卡片一直有「关注」，没登录点了去登录页，登录完回到这个视频，和「喜欢」一样。原型没登录时不显示这个按钮。
- **大图预览**：应用里多了双指缩放、双击放大、放大后拖动平移、没放大时往下拖关闭，顶栏多一个复制图片链接的按钮，按钮后面垫了一层渐变的黑色。原型是鼠标操作的，只有点一下关闭和保存。

## 与 `prototype-apple` 双主题同构对照

两套原型共用完全一致的 48 个路由入口、状态结构与业务交互，对应正式 App 设置中的「外观与浏览 → 界面风格（Material 3 / Apple）」。

**两版只能在外观、动效和控件样式上不同，同一个操作的结果必须一样**（12-23 逐页对照并补齐）。完整规则写在 [Apple 版 README 的「和 Material 3 版共用的操作规则」](../prototype-apple/README.md#和-material-3-版共用的操作规则12-23-定)：按住选中项拖动切换、从哪里起手能下拉刷新、全屏表单下拉关闭、系统返回的先后顺序、播单勾选、下载总进度、切换风格的动画和保留哪些状态。改动操作时两份原型一起改。这一版的画法：

- 底栏拖动时，指示胶囊从标签上换成底栏上单独的一颗（`.tab-drag-pill`）跟着手指走，经过的标签随之变成选中样式，落定后换回标签自己的胶囊。
- 分段按钮拖动时，选中底色从按钮换到容器上（`.seg.is-dragging::before`）跟着手指走；点按时仍是直接切换底色。
- 标签页拖动时，指示条和页面一起 1:1 跟手。
- 全屏表单往下拖开时，上沿两角从直角变成 28px 圆角；深色下底色同时从 `surface` 换成 `surface-container`，否则和底下的页面分不出边缘。
- 返回会先收键盘、关浮层、退出多选或关掉行内搜索时，边缘手势只拉出返回胶囊，不播放预测性返回的缩放预览。

| 维度 | Material 3 Expressive 原型 (`docs/design/prototype/`) | Apple 原型 (`docs/design/prototype-apple/`) |
| --- | --- | --- |
| 业务路由与数据 | 48 个入口、`AW.D` / `AW.S` 业务契约完全一致 | 100% 同构基准 |
| 图标与状态栏 | Material Symbols Outlined（`js/icons.js` 映射）+ Pixel 三角信号 | Phosphor Icons 2.1.2 + 柱状信号 |
| 色彩与材质 | 默认深灰暗面（`#131316` 起的 5 级中性灰阶）与纯净浅面；开启壁纸取色按 Neutral `Chroma = 6` 克制叠加微青动态色相，零毛玻璃 | 纯黑 OLED 深色 + 毛玻璃（`.glass` / `.float-glass`）+「降低透明度」设置 |
| 底部导航 | 64dp Flexible NavigationBar（另加 24dp 手势导航区）+ 56×32dp 胶囊指示器 + Emphasized 标签 | 悬浮玻璃标签栏 + 透镜滑块 |
| 顶栏与返回 | 50px 左对齐 TopAppBar + `arrow_back` + 双边缘 Android 预测性返回 | 居中标题栏 + `caret-left` + 左边缘整页跟手右滑返回、右边缘返回气泡 |
| 列表与菜单 | 无边框 Expressive 分段容器（外 20px / 内 4px / 2px 缝）、无 `>` 箭头、Vertical Segmented Menu（`secondary-container` 高亮） | iOS Inset Grouped 列表 + 实心彩色圆角图标块 + 披露箭头 |
| 内容切换 | PrimaryTabRow（可左右滑动，指示条与文案同宽） | 带悬浮白滑块的分段控件 |
| 开关与按钮组 | 52×32px M3 Switch、无硬边框圆角胶囊分段按钮（只切显示方式，设置页上下舒展）与筛选芯片、视频详情 4 操作按钮统一 `16px`（`CornerLarge`）圆角 | 51×31px iOS Switch、带悬浮白滑块的分段控件 |
| 加载与进度 | 48dp Contained 7 形状变形 Loading Indicator、下载摘要 Wavy 波浪总进度条、播放器直线进度条 | 旋转菊花、下载摘要直线总进度条、播放器直线进度条 |
| 抽屉与弹窗 | 底层静止的 ModalBottomSheet（平铺 `.sheet-list`）、左对齐 AlertDialog、OutlinedTextField 全屏表单 | 底层推远缩放的 Sheet、居中分隔线 AlertDialog |
| 设置项 | 有「界面风格（Material 3 / Apple）」；没有「降低透明度」，因为没有毛玻璃 | 有「界面风格（Material 3 / Apple）」和「降低透明度」 |
