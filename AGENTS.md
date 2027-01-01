# Awara Agent Guide

## 构建、验证与测试门禁

- **验证完成判据（Completion Criteria）**：任何代码改动完成后，必须执行并通过 `./gradlew testDebugUnitTest lintVitalRelease`（与 [ci.yml](.github/workflows/ci.yml) 门禁一致）；涉及混淆规则、资源压缩或签名发版配置时，必须额外通过 `./gradlew assembleRelease`。
- **真机与模拟器验证约定**：本项目已移除 `androidTest` 仪器测试；允许在本地启动 Android 模拟器（如通过 Android CLI 启动 `Awara_API35`）安装 Debug APK 进行界面、深浅主题与交互验证；需要物理真机手势、高刷或系统解码验证时，构建 Debug APK（`./gradlew assembleDebug`）并放置至 `apk/` 目录供用户手动安装验证。
- **JDK 路径覆盖**：`gradle.properties` 中的 `org.gradle.java.home` 指向本地固定 Windows JDK 路径；若当前环境路径不同，执行 Gradle 时显式附加 `-Dorg.gradle.java.home="$JAVA_HOME"`。
- **回环网络单测（Tight Loop）**：使用 `MockWebServer` 编写断流、重试或 CDN 换源单测时，必须将服务端绑定至 `InetAddress.getByName("127.0.0.1")` 并使用 `127.0.0.1` 构造请求 URL，规避双栈环境下 `localhost` 反向解析耗时或断流后切入未监听 IPv6 导致的偶发失败。
- **测试资产隔离**：`app/src/test/resources` 下的测试素材、`Robolectric` 与 `LeakCanary` 仅限 JVM 单元测试或 Debug 变体，严禁进入正式 `release` APK。

## 代码组织

- **一个文件只因一类原因改动**：往文件里加内容前，先看它和文件现有的职责是不是同一件事，不是就另开文件。例如弹窗窗口、抽屉拖动手势、卡片阴影各有各的改动原因，不放在一起。评审时按重构坏味道 Divergent Change 判断：一个文件因为几种不相干的原因被改，就该拆开。双轴审查 skill 的 Standards 一轴也查这一条。
- **700 行提醒线**：`src/main` 下单个 Kotlin 文件的纯代码（不计注释、空行、`package` 和 `import`）超过 700 行时，`SourceFileSizeTest` 会失败，提醒停下来检查职责。行数是信号，易读和好维护才是目的：
  - 混了几件事，按职责拆开。
  - 只做一件事、拆开反而更难读，就保留原样，在 `app/src/test/resources/large-file-exemptions.txt` 写明理由。把一件事切成两半、为过线删注释或压缩排版，都比长文件更难维护。
  - 重新设计计划已经排定要重做的旧界面可以暂缓，在同一份名单里写明阶段，重做时拆开并从名单划掉。
  - 没到 700 行但已经混了几件事的文件，同样要拆。
- **实验室展示页**（`ui/page/lab/`）只进 Debug 包，不受 700 行约束。

## 多语言资源同步

- **四语言强制对齐**：新增或修改任何 UI 字符串资源时，必须在同一改动中同步更新 `app/src/main/res/` 下的全部四个资源目录：`values/`（英文默认）、`values-zh-rCN/`（简中）、`values-zh-rTW/`（繁中）、`values-ja/`（日文），确保资源 key 与语义完全一致。

## 核心架构不变量（Invariants & Gotchas）

### 播放器与流媒体链路（`ui/component/player/` & `data/playback/`）

- **高刷新率保护**：所有 `ExoPlayer.Builder` 实例必须显式配置 `.setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)`，防止视频内容帧率请求将设备屏幕锁定在 60Hz。
- **首帧渲染与自动播放解耦**：媒体源就绪后统一调用 `prepare()` 以通过视频渲染器呈现真实首帧；`setting.auto_play` 仅决定 `playWhenReady` 意图，禁止采用“先播放再暂停”或用封面图冒充视频首帧。
- **上游数据源串联顺序**：在线播放固定按 `CDN/HTTP 上游 -> PlaybackReadAheadDataSource (1 MiB 环形队列，暂停时 10 KiB/s 低速保活) -> PlayerCache (1 GiB LRU)` 串联；主动限速预读不计入 CDN 吞吐评分与慢源检测。
- **跨 CDN 共享缓存键**：可信 Iwara 播放 URL 的缓存键（`PlaybackResourceKey`）仅提取文件名、路径与画质，剥离 CDN 主机名与临时签名参数，确保多 CDN 换源、单次 403 签名刷新与独立在线取帧器（`NetworkSeekThumbnail`）共享同一磁盘缓存分片且无需重建 `MediaItem`。
- **本地与在线取帧隔离**：拖动进度条缩略图预览对本地 `file`/`content` URI 使用会话级复用的 `MediaMetadataRetriever`（`LocalSeekThumbnail`）；对在线 HTTPS 视频使用独立 `FrameExtractor` 与只读共享缓存（`NetworkSeekThumbnail`，单次目标网络预算 2 MiB），严禁将 HTTP(S) URL 传入平台 `MediaMetadataRetriever` 或通过 seek 主播放器取帧。

### 下载、存储与缓存清理边界（`data/download/` & `util/AppCacheManager.kt`）

- **缓存清理安全边界**：`AppCacheManager` 与 `PlayerCache`（基于读者租约延迟清理）仅清理 `cacheDir/image_cache`、`cacheDir/player_cache` 及 `cacheDir`/`externalCacheDir` 下的临时文件；绝不清理 `filesDir/download_parts`（下载分块与断点日志）、已下载成品文件、Room 数据库（`awara.db`，Schema 导出于 `app/schemas/`）及 MMKV 偏好设置。
- **分块断点、自定义命名与本地导入扫描**：分块下载（`SegmentedDownloader`）以原子刷盘的区间日志（`DownloadRangeStore`）校验恢复进度，绝不以稀疏临时文件长度判定下载完成。下载成品默认采用与官网一致的命名模板 `Iwara - {title} [{id}] [{quality}]`（自动附加 `.mp4`，原画为 `[Source]`，转码档位如 `[540]`、`[360]`），并支持在设置页自定义模板（必含 `{title}` 与 `{id}`、占位符间需有分隔符、超长仅截断标题/作者不截断 ID）。本地导入扫描（`DownloadFolderScanner` + 独立页面 `LocalVideoImportPage`）支持选择任意文件夹（不改动默认下载目录）与可选有界递归子目录，按「自定义规则（模板/正则双模式）→ 当前下载模板自动规则 → 官网默认规则」依次匹配 `.mp4`/`.mkv`/`.webm`（兼容系统 `(1)` 重名序号，并强制校验 `isValidIwaraResourceId`），在本地提取第 6 秒封面并后台限流（并发上限 3）补全作者与元数据。

### 下载队列（`data/download/DownloadQueue.kt`）

- **谁在下载只由 `DownloadQueue.schedule` 决定**：列表顺序就是下载顺序，排在最前面的「同时下载任务数」个在下载，其余停在 `QUEUED`。改了任务的状态、位置或名额之后调它，不在别处判断该不该派作业。拿着任务的命令锁或传输锁时不能调，会互相等死。
- **下一个由下载作业自己接上**：`DownloadWorker` 在返回之前重新安排，并等后面的作业进入前台服务再退出。Android 12 起应用在后台时不能新开前台服务，只能这样接力；接不上时按普通后台作业分段下载。
- **`QUEUED` 和 `PAUSED` 不能混用**：被挤下来、被系统中断、断了网的都是 `QUEUED`，会自己接着下；`PAUSED` 要用户来继续。
- **断网不算失败**：有没有网、传输出错是不是因为断网，都由 `DownloadNetwork` 判断。断网的任务留在原位置排队，不计重试次数；网要稳住几秒才接着下。有网时出的错照常记成失败。
- **签名链接在开始传输时才换**（`DownloadManager.renewSource`），排队可能很久，提前换了也会过期。

### 本地用户黑名单（`data/user/UserBlocklist.kt`）

- **过滤范围与主页豁免**：本地黑名单跨账号及未登录态共用，不调用服务端拉黑接口。作用于在线列表（首页视频/图片、订阅、搜索、收藏、播单详情、视频相关推荐）和评论、留言，按用户 ID 精确匹配，不改动服务端分页总数、不自动翻页补满；主动访问被拉黑用户主页（包括他自己写的留言）、历史记录、已下载列表与通知均保持完整展示与正常播放。
- **两种显示方式**：黑名单页的「完全隐藏」开关（默认开）决定他们的内容是完全不显示，还是换成占位（作品是占位卡片，评论收成一行，点开能看）。列表和评论都用 `rememberBlockedDisplay` 查该怎么显示，不各自判断；瀑布列表算有没有可显示的内容用 `UserBlocklist.hides`，不用 `isBlocked`。

### 签名与发版约定

- **包名隔离与发版门禁**：`debug` 变体携带 `.debug` 包名后缀以支持与正式版共存；正式 Release 签名由本地私有 `keystore.properties` 或 CI 环境变量注入（缺失时回退 Debug 签名供开发构建）。推送 `v*` 标签触发 [release.yml](.github/workflows/release.yml) 时强制校验正式证书与 `versionName` 一致性；本地 `apk/` 目录下的安装包不纳入 Git。发版前在根目录 `CHANGELOG.md` 维护对应 `## [X.Y.Z]` 章节（[release.yml](.github/workflows/release.yml) 优先提取该章节作为 Release 与应用内更新弹窗正文，缺失时自动提取 `feat`/`fix` 提交兜底）。

## Agent skills

### Issue tracker

创建/查询/关闭 Issue、子任务与阻塞依赖或运行 `/wayfinder` 探路图时：使用 GitHub Issues（`Lynn-zy/awara`）与 `gh` CLI 操作（外部 PR 默认不进入分类队列）。详见 `docs/agents/issue-tracker.md`。

### Triage labels

执行 `/triage` 或将分类角色映射为追踪器标签时：使用 `needs-triage`、`needs-info`、`ready-for-agent`、`ready-for-human`、`wontfix` 五个标准状态标签。详见 `docs/agents/triage-labels.md`。

### Domain docs

探索代码库前、命名领域概念或核查架构决策冲突时：单上下文布局，读取根目录 `GLOSSARY.md` 与 `docs/adr/`（文件缺失时静默继续）。详见 `docs/agents/domain.md`。

### 设计系统

编写或重做界面页面、选用或新增共享组件、查询设计取值、添加震动反馈或核对与原型差异时：先读根目录 `DESIGN.md`（震动分档在 `docs/design/haptics.md`）。

### 重新设计的分工协作

认领、实现、评审或接手带 `track:logic` / `track:visual` 标签的 issue 与对应 PR 时：先读 `docs/agents/collaboration.md`，按其中的分支、评审、合并与书写要求执行。
