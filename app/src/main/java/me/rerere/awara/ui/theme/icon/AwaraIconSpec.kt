package me.rerere.awara.ui.theme.icon

import androidx.compose.ui.graphics.vector.ImageVector

/**
 * 应用支持的矢量图标套组。
 *
 * - [MaterialSymbols]：Material 3 风格使用（Google Material Symbols Outlined）。
 * - [Phosphor]：Apple 风格使用（Phosphor Icons Regular / Fill）。
 */
enum class AwaraIconPack {
    MaterialSymbols,
    Phosphor,
}

/**
 * 语义图标功能分组，用于预览画廊与资产清点。
 */
enum class AwaraIconCategory(val label: String) {
    Navigation("导航与方向"),
    Destination("主导航区域"),
    Action("通用操作"),
    FilterAndSort("筛选、排序与布局"),
    Social("互动与社交"),
    MediaAndPlayer("媒体与播放"),
    Storage("下载与存储"),
    StatusAndNetwork("状态与网络"),
    SettingsAndTools("设置与工具"),
    InputAssist("输入辅助"),
}

/**
 * 单个语义图标用途的元数据条目。
 *
 * @property name 按用途命名的稳定标识名（与 [AwaraIconSet] 属性名一致）
 * @property label 中文用途说明
 * @property category 所属功能分组
 * @property resolve 从指定套组读取常规描边 [ImageVector]
 * @property resolveFilled 从指定套组读取实心 [ImageVector]，无实心变体时为 `null`
 */
data class AwaraIconEntry(
    val name: String,
    val label: String,
    val category: AwaraIconCategory,
    val resolve: (AwaraIconSet) -> ImageVector,
    val resolveFilled: ((AwaraIconSet) -> ImageVector)?,
) {
    val hasFilled: Boolean
        get() = resolveFilled != null
}

/**
 * 按用途命名的统一语义图标集接口。
 *
 * 调用方只依赖语义名称（如 `back`、`like`、`likeFilled`、`download`），
 * 由当前界面风格注入 [AwaraIcons.MaterialSymbols] 或 [AwaraIcons.Phosphor] 实现。
 */
interface AwaraIconSet {
    val back: ImageVector
    val arrowForward: ImageVector
    val arrowUp: ImageVector
    val arrowDown: ImageVector
    val scrollToTop: ImageVector
    val chevronLeft: ImageVector
    val chevronRight: ImageVector
    val chevronUp: ImageVector
    val chevronDown: ImageVector
    val chevronUpDown: ImageVector
    val openInNew: ImageVector
    val openInNewFilled: ImageVector
    val reply: ImageVector
    val refresh: ImageVector
    val reset: ImageVector
    val discover: ImageVector
    val discoverFilled: ImageVector
    val subscriptions: ImageVector
    val subscriptionsFilled: ImageVector
    val library: ImageVector
    val libraryFilled: ImageVector
    val profile: ImageVector
    val profileFilled: ImageVector
    val search: ImageVector
    val add: ImageVector
    val close: ImageVector
    val check: ImageVector
    val doneAll: ImageVector
    val edit: ImageVector
    val rename: ImageVector
    val delete: ImageVector
    val deleteFilled: ImageVector
    val deleteSweep: ImageVector
    val clearAll: ImageVector
    val copy: ImageVector
    val paste: ImageVector
    val share: ImageVector
    val send: ImageVector
    val link: ImageVector
    val linkFilled: ImageVector
    val more: ImageVector
    val moreCircle: ImageVector
    val dragHandle: ImageVector
    val logout: ImageVector
    val sort: ImageVector
    val filter: ImageVector
    val tune: ImageVector
    val listView: ImageVector
    val gridView: ImageVector
    val relevance: ImageVector
    val trending: ImageVector
    val popularity: ImageVector
    val popularityFilled: ImageVector
    val rating: ImageVector
    val tag: ImageVector
    val translate: ImageVector
    val language: ImageVector
    val calendar: ImageVector
    val dateRange: ImageVector
    val clock: ImageVector
    val history: ImageVector
    val historyFilled: ImageVector
    val hourglass: ImageVector
    val like: ImageVector
    val likeFilled: ImageVector
    val comment: ImageVector
    val quickReply: ImageVector
    val message: ImageVector
    val messageFilled: ImageVector
    val notifications: ImageVector
    val notificationsFilled: ImageVector
    val user: ImageVector
    val userFilled: ImageVector
    val users: ImageVector
    val userAdd: ImageVector
    val userAddFilled: ImageVector
    val userCheck: ImageVector
    val userOff: ImageVector
    val userRemove: ImageVector
    val block: ImageVector
    val blockFilled: ImageVector
    val video: ImageVector
    val videoFile: ImageVector
    val movie: ImageVector
    val image: ImageVector
    val images: ImageVector
    val imagesFilled: ImageVector
    val imageBroken: ImageVector
    val play: ImageVector
    val playFilled: ImageVector
    val pause: ImageVector
    val pauseFilled: ImageVector
    val player: ImageVector
    val playerFilled: ImageVector
    val skipPrevious: ImageVector
    val skipPreviousFilled: ImageVector
    val skipNext: ImageVector
    val skipNextFilled: ImageVector
    val rewind: ImageVector
    val rewindFilled: ImageVector
    val fastForward: ImageVector
    val fastForwardFilled: ImageVector
    val repeat: ImageVector
    val repeatOne: ImageVector
    val autoPlayNext: ImageVector
    val queueNext: ImageVector
    val autoPlay: ImageVector
    val playlist: ImageVector
    val playlistFilled: ImageVector
    val playlistAdd: ImageVector
    val playlistCheck: ImageVector
    val fullscreen: ImageVector
    val fullscreenExit: ImageVector
    val screenRotate: ImageVector
    val aspectRatio: ImageVector
    val fitScreen: ImageVector
    val fillScreen: ImageVector
    val zoomIn: ImageVector
    val volume: ImageVector
    val volumeFilled: ImageVector
    val brightness: ImageVector
    val brightnessFilled: ImageVector
    val progressBar: ImageVector
    val download: ImageVector
    val downloadFilled: ImageVector
    val downloading: ImageVector
    val downloadingFilled: ImageVector
    val folder: ImageVector
    val folderFilled: ImageVector
    val folderOpen: ImageVector
    val folderOpenFilled: ImageVector
    val folderImport: ImageVector
    val priorityStart: ImageVector
    val checkCircle: ImageVector
    val checkCircleFilled: ImageVector
    val error: ImageVector
    val errorFilled: ImageVector
    val warning: ImageVector
    val warningFilled: ImageVector
    val info: ImageVector
    val infoFilled: ImageVector
    val help: ImageVector
    val privateLock: ImageVector
    val privateLockFilled: ImageVector
    val visibility: ImageVector
    val visibilityOff: ImageVector
    val cloudOff: ImageVector
    val wifi: ImageVector
    val wifiFilled: ImageVector
    val wifiOff: ImageVector
    val signal: ImageVector
    val signalFilled: ImageVector
    val battery: ImageVector
    val batteryFilled: ImageVector
    val settings: ImageVector
    val settingsFilled: ImageVector
    val palette: ImageVector
    val paletteFilled: ImageVector
    val interfaceStyle: ImageVector
    val workMode: ImageVector
    val layers: ImageVector
    val multiRoute: ImageVector
    val sourceInfo: ImageVector
    val systemUpdate: ImageVector
    val autoUpdate: ImageVector
    val lab: ImageVector
    val github: ImageVector
    val githubFilled: ImageVector
    val keyboardReturn: ImageVector
    val keyboardShift: ImageVector
    val backspace: ImageVector
    val microphone: ImageVector
    val emoji: ImageVector
}

/**
 * Awara 全量内置语义图标入口。
 */
object AwaraIcons {
    /** Material 3 风格图标套组（Material Symbols Outlined）。 */
    val MaterialSymbols: AwaraIconSet = MaterialSymbolsIconSet

    /** Apple 风格图标套组（Phosphor Icons）。 */
    val Phosphor: AwaraIconSet = PhosphorIconSet

    /**
     * 按图标套组类型获取对应的 [AwaraIconSet]。
     *
     * @param pack 目标图标套组
     * @return 对应风格的语义图标集
     */
    fun forPack(pack: AwaraIconPack): AwaraIconSet =
        when (pack) {
            AwaraIconPack.MaterialSymbols -> MaterialSymbols
            AwaraIconPack.Phosphor -> Phosphor
        }

    /** 全部语义图标的有序元数据清单，供全量预览与测试校验使用。 */
    val catalog: List<AwaraIconEntry> =
        listOf(
            AwaraIconEntry("back", "返回", AwaraIconCategory.Navigation, { it.back }, null),
            AwaraIconEntry("arrowForward", "前进", AwaraIconCategory.Navigation, { it.arrowForward }, null),
            AwaraIconEntry("arrowUp", "向上/升序", AwaraIconCategory.Navigation, { it.arrowUp }, null),
            AwaraIconEntry("arrowDown", "向下/降序", AwaraIconCategory.Navigation, { it.arrowDown }, null),
            AwaraIconEntry("scrollToTop", "回到顶部", AwaraIconCategory.Navigation, { it.scrollToTop }, null),
            AwaraIconEntry("chevronLeft", "向左/上一页", AwaraIconCategory.Navigation, { it.chevronLeft }, null),
            AwaraIconEntry("chevronRight", "向右/下一页", AwaraIconCategory.Navigation, { it.chevronRight }, null),
            AwaraIconEntry("chevronUp", "向上收起", AwaraIconCategory.Navigation, { it.chevronUp }, null),
            AwaraIconEntry("chevronDown", "向下展开", AwaraIconCategory.Navigation, { it.chevronDown }, null),
            AwaraIconEntry("chevronUpDown", "上下选择", AwaraIconCategory.Navigation, { it.chevronUpDown }, null),
            AwaraIconEntry("openInNew", "外部打开", AwaraIconCategory.Navigation, { it.openInNew }, { it.openInNewFilled }),
            AwaraIconEntry("reply", "回复", AwaraIconCategory.Navigation, { it.reply }, null),
            AwaraIconEntry("refresh", "刷新/重试", AwaraIconCategory.Navigation, { it.refresh }, null),
            AwaraIconEntry("reset", "重置/重播", AwaraIconCategory.Navigation, { it.reset }, null),
            AwaraIconEntry("discover", "发现", AwaraIconCategory.Destination, { it.discover }, { it.discoverFilled }),
            AwaraIconEntry("subscriptions", "订阅", AwaraIconCategory.Destination, { it.subscriptions }, { it.subscriptionsFilled }),
            AwaraIconEntry("library", "库", AwaraIconCategory.Destination, { it.library }, { it.libraryFilled }),
            AwaraIconEntry("profile", "我的", AwaraIconCategory.Destination, { it.profile }, { it.profileFilled }),
            AwaraIconEntry("search", "搜索", AwaraIconCategory.Action, { it.search }, null),
            AwaraIconEntry("add", "添加", AwaraIconCategory.Action, { it.add }, null),
            AwaraIconEntry("close", "关闭", AwaraIconCategory.Action, { it.close }, null),
            AwaraIconEntry("check", "勾选", AwaraIconCategory.Action, { it.check }, null),
            AwaraIconEntry("doneAll", "全部已读", AwaraIconCategory.Action, { it.doneAll }, null),
            AwaraIconEntry("edit", "编辑", AwaraIconCategory.Action, { it.edit }, null),
            AwaraIconEntry("rename", "命名模板", AwaraIconCategory.Action, { it.rename }, null),
            AwaraIconEntry("delete", "删除", AwaraIconCategory.Action, { it.delete }, { it.deleteFilled }),
            AwaraIconEntry("deleteSweep", "清空记录", AwaraIconCategory.Action, { it.deleteSweep }, null),
            AwaraIconEntry("clearAll", "清除全部", AwaraIconCategory.Action, { it.clearAll }, null),
            AwaraIconEntry("copy", "复制", AwaraIconCategory.Action, { it.copy }, null),
            AwaraIconEntry("paste", "粘贴", AwaraIconCategory.Action, { it.paste }, null),
            AwaraIconEntry("share", "分享", AwaraIconCategory.Action, { it.share }, null),
            AwaraIconEntry("send", "发送", AwaraIconCategory.Action, { it.send }, null),
            AwaraIconEntry("link", "链接", AwaraIconCategory.Action, { it.link }, { it.linkFilled }),
            AwaraIconEntry("more", "更多", AwaraIconCategory.Action, { it.more }, null),
            AwaraIconEntry("moreCircle", "圆形更多", AwaraIconCategory.Action, { it.moreCircle }, null),
            AwaraIconEntry("dragHandle", "拖动排序", AwaraIconCategory.Action, { it.dragHandle }, null),
            AwaraIconEntry("logout", "退出登录", AwaraIconCategory.Action, { it.logout }, null),
            AwaraIconEntry("sort", "排序", AwaraIconCategory.FilterAndSort, { it.sort }, null),
            AwaraIconEntry("filter", "筛选", AwaraIconCategory.FilterAndSort, { it.filter }, null),
            AwaraIconEntry("tune", "高级筛选", AwaraIconCategory.FilterAndSort, { it.tune }, null),
            AwaraIconEntry("listView", "单列列表", AwaraIconCategory.FilterAndSort, { it.listView }, null),
            AwaraIconEntry("gridView", "双列卡片", AwaraIconCategory.FilterAndSort, { it.gridView }, null),
            AwaraIconEntry("relevance", "相关性", AwaraIconCategory.FilterAndSort, { it.relevance }, null),
            AwaraIconEntry("trending", "热门趋势", AwaraIconCategory.FilterAndSort, { it.trending }, null),
            AwaraIconEntry("popularity", "人气/星标", AwaraIconCategory.FilterAndSort, { it.popularity }, { it.popularityFilled }),
            AwaraIconEntry("rating", "内容分级", AwaraIconCategory.FilterAndSort, { it.rating }, null),
            AwaraIconEntry("tag", "标签", AwaraIconCategory.FilterAndSort, { it.tag }, null),
            AwaraIconEntry("translate", "翻译", AwaraIconCategory.FilterAndSort, { it.translate }, null),
            AwaraIconEntry("language", "语言/地区", AwaraIconCategory.FilterAndSort, { it.language }, null),
            AwaraIconEntry("calendar", "日历/日期", AwaraIconCategory.FilterAndSort, { it.calendar }, null),
            AwaraIconEntry("dateRange", "日期范围", AwaraIconCategory.FilterAndSort, { it.dateRange }, null),
            AwaraIconEntry("clock", "时间", AwaraIconCategory.FilterAndSort, { it.clock }, null),
            AwaraIconEntry("history", "历史记录", AwaraIconCategory.FilterAndSort, { it.history }, { it.historyFilled }),
            AwaraIconEntry("hourglass", "保留范围/等待", AwaraIconCategory.FilterAndSort, { it.hourglass }, null),
            AwaraIconEntry("like", "喜欢/最爱", AwaraIconCategory.Social, { it.like }, { it.likeFilled }),
            AwaraIconEntry("comment", "评论", AwaraIconCategory.Social, { it.comment }, null),
            AwaraIconEntry("quickReply", "新回复通知", AwaraIconCategory.Social, { it.quickReply }, null),
            AwaraIconEntry("message", "私信", AwaraIconCategory.Social, { it.message }, { it.messageFilled }),
            AwaraIconEntry("notifications", "通知", AwaraIconCategory.Social, { it.notifications }, { it.notificationsFilled }),
            AwaraIconEntry("user", "用户", AwaraIconCategory.Social, { it.user }, { it.userFilled }),
            AwaraIconEntry("users", "好友/用户组", AwaraIconCategory.Social, { it.users }, null),
            AwaraIconEntry("userAdd", "加好友/关联作者", AwaraIconCategory.Social, { it.userAdd }, { it.userAddFilled }),
            AwaraIconEntry("userCheck", "已是好友", AwaraIconCategory.Social, { it.userCheck }, null),
            AwaraIconEntry("userOff", "离线/未关联用户", AwaraIconCategory.Social, { it.userOff }, null),
            AwaraIconEntry("userRemove", "移除用户", AwaraIconCategory.Social, { it.userRemove }, null),
            AwaraIconEntry("block", "黑名单/拉黑", AwaraIconCategory.Social, { it.block }, { it.blockFilled }),
            AwaraIconEntry("video", "视频", AwaraIconCategory.MediaAndPlayer, { it.video }, null),
            AwaraIconEntry("videoFile", "本地视频文件", AwaraIconCategory.MediaAndPlayer, { it.videoFile }, null),
            AwaraIconEntry("movie", "影片/作品", AwaraIconCategory.MediaAndPlayer, { it.movie }, null),
            AwaraIconEntry("image", "图片", AwaraIconCategory.MediaAndPlayer, { it.image }, null),
            AwaraIconEntry("images", "多图/图集", AwaraIconCategory.MediaAndPlayer, { it.images }, { it.imagesFilled }),
            AwaraIconEntry("imageBroken", "图片不可用", AwaraIconCategory.MediaAndPlayer, { it.imageBroken }, null),
            AwaraIconEntry("play", "播放", AwaraIconCategory.MediaAndPlayer, { it.play }, { it.playFilled }),
            AwaraIconEntry("pause", "暂停", AwaraIconCategory.MediaAndPlayer, { it.pause }, { it.pauseFilled }),
            AwaraIconEntry("player", "播放器", AwaraIconCategory.MediaAndPlayer, { it.player }, { it.playerFilled }),
            AwaraIconEntry("skipPrevious", "上一个", AwaraIconCategory.MediaAndPlayer, { it.skipPrevious }, { it.skipPreviousFilled }),
            AwaraIconEntry("skipNext", "下一个", AwaraIconCategory.MediaAndPlayer, { it.skipNext }, { it.skipNextFilled }),
            AwaraIconEntry("rewind", "快退", AwaraIconCategory.MediaAndPlayer, { it.rewind }, { it.rewindFilled }),
            AwaraIconEntry("fastForward", "快进", AwaraIconCategory.MediaAndPlayer, { it.fastForward }, { it.fastForwardFilled }),
            AwaraIconEntry("repeat", "播完暂停", AwaraIconCategory.MediaAndPlayer, { it.repeat }, null),
            AwaraIconEntry("repeatOne", "循环播放", AwaraIconCategory.MediaAndPlayer, { it.repeatOne }, null),
            AwaraIconEntry("autoPlayNext", "自动连播", AwaraIconCategory.MediaAndPlayer, { it.autoPlayNext }, null),
            AwaraIconEntry("queueNext", "播放下一个", AwaraIconCategory.MediaAndPlayer, { it.queueNext }, null),
            AwaraIconEntry("autoPlay", "自动播放", AwaraIconCategory.MediaAndPlayer, { it.autoPlay }, null),
            AwaraIconEntry("playlist", "播单", AwaraIconCategory.MediaAndPlayer, { it.playlist }, { it.playlistFilled }),
            AwaraIconEntry("playlistAdd", "加入播单", AwaraIconCategory.MediaAndPlayer, { it.playlistAdd }, null),
            AwaraIconEntry("playlistCheck", "已在播单", AwaraIconCategory.MediaAndPlayer, { it.playlistCheck }, null),
            AwaraIconEntry("fullscreen", "进入全屏", AwaraIconCategory.MediaAndPlayer, { it.fullscreen }, null),
            AwaraIconEntry("fullscreenExit", "退出全屏", AwaraIconCategory.MediaAndPlayer, { it.fullscreenExit }, null),
            AwaraIconEntry("screenRotate", "旋转屏幕", AwaraIconCategory.MediaAndPlayer, { it.screenRotate }, null),
            AwaraIconEntry("aspectRatio", "原始比例", AwaraIconCategory.MediaAndPlayer, { it.aspectRatio }, null),
            AwaraIconEntry("fitScreen", "适应屏幕", AwaraIconCategory.MediaAndPlayer, { it.fitScreen }, null),
            AwaraIconEntry("fillScreen", "填充屏幕", AwaraIconCategory.MediaAndPlayer, { it.fillScreen }, null),
            AwaraIconEntry("zoomIn", "放大预览", AwaraIconCategory.MediaAndPlayer, { it.zoomIn }, null),
            AwaraIconEntry("volume", "音量", AwaraIconCategory.MediaAndPlayer, { it.volume }, { it.volumeFilled }),
            AwaraIconEntry("brightness", "亮度/浅色模式", AwaraIconCategory.MediaAndPlayer, { it.brightness }, { it.brightnessFilled }),
            AwaraIconEntry("progressBar", "进度条", AwaraIconCategory.MediaAndPlayer, { it.progressBar }, null),
            AwaraIconEntry("download", "下载", AwaraIconCategory.Storage, { it.download }, { it.downloadFilled }),
            AwaraIconEntry("downloading", "下载中", AwaraIconCategory.Storage, { it.downloading }, { it.downloadingFilled }),
            AwaraIconEntry("folder", "文件夹", AwaraIconCategory.Storage, { it.folder }, { it.folderFilled }),
            AwaraIconEntry("folderOpen", "打开文件夹", AwaraIconCategory.Storage, { it.folderOpen }, { it.folderOpenFilled }),
            AwaraIconEntry("folderImport", "导入本地视频", AwaraIconCategory.Storage, { it.folderImport }, null),
            AwaraIconEntry("priorityStart", "立即开始", AwaraIconCategory.Storage, { it.priorityStart }, null),
            AwaraIconEntry("checkCircle", "已完成/成功", AwaraIconCategory.StatusAndNetwork, { it.checkCircle }, { it.checkCircleFilled }),
            AwaraIconEntry("error", "错误/取消/清空", AwaraIconCategory.StatusAndNetwork, { it.error }, { it.errorFilled }),
            AwaraIconEntry("warning", "警告", AwaraIconCategory.StatusAndNetwork, { it.warning }, { it.warningFilled }),
            AwaraIconEntry("info", "信息/关于", AwaraIconCategory.StatusAndNetwork, { it.info }, { it.infoFilled }),
            AwaraIconEntry("help", "帮助", AwaraIconCategory.StatusAndNetwork, { it.help }, null),
            AwaraIconEntry("privateLock", "私享/锁定", AwaraIconCategory.StatusAndNetwork, { it.privateLock }, { it.privateLockFilled }),
            AwaraIconEntry("visibility", "可见/浏览数", AwaraIconCategory.StatusAndNetwork, { it.visibility }, null),
            AwaraIconEntry("visibilityOff", "隐藏/工作遮罩", AwaraIconCategory.StatusAndNetwork, { it.visibilityOff }, null),
            AwaraIconEntry("cloudOff", "站上已删除/离线", AwaraIconCategory.StatusAndNetwork, { it.cloudOff }, null),
            AwaraIconEntry("wifi", "无线网络", AwaraIconCategory.StatusAndNetwork, { it.wifi }, { it.wifiFilled }),
            AwaraIconEntry("wifiOff", "断网/加载失败", AwaraIconCategory.StatusAndNetwork, { it.wifiOff }, null),
            AwaraIconEntry("signal", "移动信号", AwaraIconCategory.StatusAndNetwork, { it.signal }, { it.signalFilled }),
            AwaraIconEntry("battery", "电量", AwaraIconCategory.StatusAndNetwork, { it.battery }, { it.batteryFilled }),
            AwaraIconEntry("settings", "设置", AwaraIconCategory.SettingsAndTools, { it.settings }, { it.settingsFilled }),
            AwaraIconEntry("palette", "外观与配色", AwaraIconCategory.SettingsAndTools, { it.palette }, { it.paletteFilled }),
            AwaraIconEntry("interfaceStyle", "界面风格", AwaraIconCategory.SettingsAndTools, { it.interfaceStyle }, null),
            AwaraIconEntry("workMode", "工作模式", AwaraIconCategory.SettingsAndTools, { it.workMode }, null),
            AwaraIconEntry("layers", "扩展缓冲/层级", AwaraIconCategory.SettingsAndTools, { it.layers }, null),
            AwaraIconEntry("multiRoute", "多 CDN 线路", AwaraIconCategory.SettingsAndTools, { it.multiRoute }, null),
            AwaraIconEntry("sourceInfo", "节点信息", AwaraIconCategory.SettingsAndTools, { it.sourceInfo }, null),
            AwaraIconEntry("systemUpdate", "应用更新", AwaraIconCategory.SettingsAndTools, { it.systemUpdate }, null),
            AwaraIconEntry("autoUpdate", "自动检查更新", AwaraIconCategory.SettingsAndTools, { it.autoUpdate }, null),
            AwaraIconEntry("lab", "实验室/测试", AwaraIconCategory.SettingsAndTools, { it.lab }, null),
            AwaraIconEntry("github", "开源仓库", AwaraIconCategory.SettingsAndTools, { it.github }, { it.githubFilled }),
            AwaraIconEntry("keyboardReturn", "回车", AwaraIconCategory.InputAssist, { it.keyboardReturn }, null),
            AwaraIconEntry("keyboardShift", "大小写切换", AwaraIconCategory.InputAssist, { it.keyboardShift }, null),
            AwaraIconEntry("backspace", "退格", AwaraIconCategory.InputAssist, { it.backspace }, null),
            AwaraIconEntry("microphone", "语音输入", AwaraIconCategory.InputAssist, { it.microphone }, null),
            AwaraIconEntry("emoji", "表情", AwaraIconCategory.InputAssist, { it.emoji }, null),
        )
}
