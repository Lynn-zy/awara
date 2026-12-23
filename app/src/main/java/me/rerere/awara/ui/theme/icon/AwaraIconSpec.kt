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
 * @property hasFilled 是否同时提供实心变体
 * @property prototypeKey 对应 Material 3 原型 `icons.js` 中的键名（现有应用补充项为 `null`）
 * @property materialSymbolName 上游 Material Symbols 图标名
 * @property phosphorName 上游 Phosphor 图标名
 * @property resolve 从指定套组读取常规描边 [ImageVector]
 * @property resolveFilled 从指定套组读取实心 [ImageVector]，无实心变体时为 `null`
 */
data class AwaraIconEntry(
    val name: String,
    val label: String,
    val category: AwaraIconCategory,
    val hasFilled: Boolean,
    val prototypeKey: String?,
    val materialSymbolName: String,
    val phosphorName: String,
    val resolve: (AwaraIconSet) -> ImageVector,
    val resolveFilled: ((AwaraIconSet) -> ImageVector)?,
)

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
            AwaraIconEntry("back", "返回", AwaraIconCategory.Navigation, false, "arrow-back", "arrow_back", "caret-left", { it.back }, null),
            AwaraIconEntry("arrowForward", "前进", AwaraIconCategory.Navigation, false, "arrow-right", "arrow_forward", "arrow-right", { it.arrowForward }, null),
            AwaraIconEntry("arrowUp", "向上/升序", AwaraIconCategory.Navigation, false, "arrow-up", "arrow_upward", "arrow-up", { it.arrowUp }, null),
            AwaraIconEntry("arrowDown", "向下/降序", AwaraIconCategory.Navigation, false, null, "arrow_downward", "arrow-down", { it.arrowDown }, null),
            AwaraIconEntry("scrollToTop", "回到顶部", AwaraIconCategory.Navigation, false, "arrow-line-up", "vertical_align_top", "arrow-line-up", { it.scrollToTop }, null),
            AwaraIconEntry("chevronLeft", "向左/上一页", AwaraIconCategory.Navigation, false, "caret-left", "chevron_left", "caret-left", { it.chevronLeft }, null),
            AwaraIconEntry("chevronRight", "向右/下一页", AwaraIconCategory.Navigation, false, "caret-right", "chevron_right", "caret-right", { it.chevronRight }, null),
            AwaraIconEntry("chevronUp", "向上收起", AwaraIconCategory.Navigation, false, "caret-up", "expand_less", "caret-up", { it.chevronUp }, null),
            AwaraIconEntry("chevronDown", "向下展开", AwaraIconCategory.Navigation, false, "caret-down", "arrow_drop_down", "caret-down", { it.chevronDown }, null),
            AwaraIconEntry("chevronUpDown", "上下选择", AwaraIconCategory.Navigation, false, "caret-up-down", "unfold_more", "caret-up-down", { it.chevronUpDown }, null),
            AwaraIconEntry("openInNew", "外部打开", AwaraIconCategory.Navigation, true, "arrow-square-out", "open_in_new", "arrow-square-out", { it.openInNew }, { it.openInNewFilled }),
            AwaraIconEntry("reply", "回复", AwaraIconCategory.Navigation, false, "arrow-bend-up-left", "reply", "arrow-bend-up-left", { it.reply }, null),
            AwaraIconEntry("refresh", "刷新/重试", AwaraIconCategory.Navigation, false, "arrow-clockwise", "refresh", "arrow-clockwise", { it.refresh }, null),
            AwaraIconEntry("reset", "重置/重播", AwaraIconCategory.Navigation, false, "arrow-counter-clockwise", "restart_alt", "arrow-counter-clockwise", { it.reset }, null),
            AwaraIconEntry("discover", "发现", AwaraIconCategory.Destination, true, "compass", "explore", "compass", { it.discover }, { it.discoverFilled }),
            AwaraIconEntry("subscriptions", "订阅", AwaraIconCategory.Destination, true, "stack", "subscriptions", "stack", { it.subscriptions }, { it.subscriptionsFilled }),
            AwaraIconEntry("library", "库", AwaraIconCategory.Destination, true, "books", "video_library", "books", { it.library }, { it.libraryFilled }),
            AwaraIconEntry("profile", "我的", AwaraIconCategory.Destination, true, "user-circle", "account_circle", "user-circle", { it.profile }, { it.profileFilled }),
            AwaraIconEntry("search", "搜索", AwaraIconCategory.Action, false, "magnifying-glass", "search", "magnifying-glass", { it.search }, null),
            AwaraIconEntry("add", "添加", AwaraIconCategory.Action, false, "plus", "add", "plus", { it.add }, null),
            AwaraIconEntry("close", "关闭", AwaraIconCategory.Action, false, "x", "close", "x", { it.close }, null),
            AwaraIconEntry("check", "勾选", AwaraIconCategory.Action, false, "check", "check", "check", { it.check }, null),
            AwaraIconEntry("doneAll", "全部已读", AwaraIconCategory.Action, false, null, "done_all", "checks", { it.doneAll }, null),
            AwaraIconEntry("edit", "编辑", AwaraIconCategory.Action, false, "pencil-simple", "edit", "pencil-simple", { it.edit }, null),
            AwaraIconEntry("rename", "命名模板", AwaraIconCategory.Action, false, null, "drive_file_rename_outline", "note-pencil", { it.rename }, null),
            AwaraIconEntry("delete", "删除", AwaraIconCategory.Action, true, "trash", "delete", "trash", { it.delete }, { it.deleteFilled }),
            AwaraIconEntry("deleteSweep", "清空记录", AwaraIconCategory.Action, false, null, "delete_sweep", "trash-simple", { it.deleteSweep }, null),
            AwaraIconEntry("clearAll", "清除全部", AwaraIconCategory.Action, false, null, "clear_all", "broom", { it.clearAll }, null),
            AwaraIconEntry("copy", "复制", AwaraIconCategory.Action, false, "copy", "content_copy", "copy", { it.copy }, null),
            AwaraIconEntry("paste", "粘贴", AwaraIconCategory.Action, false, "clipboard-text", "content_paste", "clipboard-text", { it.paste }, null),
            AwaraIconEntry("share", "分享", AwaraIconCategory.Action, false, "export", "share", "export", { it.share }, null),
            AwaraIconEntry("send", "发送", AwaraIconCategory.Action, false, "paper-plane-right", "send", "paper-plane-right", { it.send }, null),
            AwaraIconEntry("link", "链接", AwaraIconCategory.Action, true, "link", "link", "link", { it.link }, { it.linkFilled }),
            AwaraIconEntry("more", "更多", AwaraIconCategory.Action, false, "dots-three", "more_vert", "dots-three", { it.more }, null),
            AwaraIconEntry("moreCircle", "圆形更多", AwaraIconCategory.Action, false, "dots-three-circle", "more_vert", "dots-three-circle", { it.moreCircle }, null),
            AwaraIconEntry("dragHandle", "拖动排序", AwaraIconCategory.Action, false, "dots-six-vertical", "drag_indicator", "dots-six-vertical", { it.dragHandle }, null),
            AwaraIconEntry("logout", "退出登录", AwaraIconCategory.Action, false, null, "logout", "sign-out", { it.logout }, null),
            AwaraIconEntry("sort", "排序", AwaraIconCategory.FilterAndSort, false, "sort-ascending", "sort", "sort-ascending", { it.sort }, null),
            AwaraIconEntry("filter", "筛选", AwaraIconCategory.FilterAndSort, false, "funnel", "filter_alt", "funnel", { it.filter }, null),
            AwaraIconEntry("tune", "高级筛选", AwaraIconCategory.FilterAndSort, false, "sliders-horizontal", "tune", "sliders-horizontal", { it.tune }, null),
            AwaraIconEntry("listView", "单列列表", AwaraIconCategory.FilterAndSort, false, "list-bullets", "view_list", "list-bullets", { it.listView }, null),
            AwaraIconEntry("gridView", "双列卡片", AwaraIconCategory.FilterAndSort, false, "squares-four", "grid_view", "squares-four", { it.gridView }, null),
            AwaraIconEntry("relevance", "相关性", AwaraIconCategory.FilterAndSort, false, null, "auto_awesome", "sparkle", { it.relevance }, null),
            AwaraIconEntry("trending", "热门趋势", AwaraIconCategory.FilterAndSort, false, null, "local_fire_department", "fire", { it.trending }, null),
            AwaraIconEntry("popularity", "人气/星标", AwaraIconCategory.FilterAndSort, true, null, "star", "star", { it.popularity }, { it.popularityFilled }),
            AwaraIconEntry("rating", "内容分级", AwaraIconCategory.FilterAndSort, false, null, "shield", "shield", { it.rating }, null),
            AwaraIconEntry("tag", "标签", AwaraIconCategory.FilterAndSort, false, "tag", "sell", "tag", { it.tag }, null),
            AwaraIconEntry("translate", "翻译", AwaraIconCategory.FilterAndSort, false, null, "translate", "translate", { it.translate }, null),
            AwaraIconEntry("language", "语言/地区", AwaraIconCategory.FilterAndSort, false, "globe-simple", "language", "globe-simple", { it.language }, null),
            AwaraIconEntry("calendar", "日历/日期", AwaraIconCategory.FilterAndSort, false, "calendar-blank", "calendar_today", "calendar-blank", { it.calendar }, null),
            AwaraIconEntry("dateRange", "日期范围", AwaraIconCategory.FilterAndSort, false, "calendar-dots", "date_range", "calendar-dots", { it.dateRange }, null),
            AwaraIconEntry("clock", "时间", AwaraIconCategory.FilterAndSort, false, null, "schedule", "clock", { it.clock }, null),
            AwaraIconEntry("history", "历史记录", AwaraIconCategory.FilterAndSort, true, "clock-counter-clockwise", "history", "clock-counter-clockwise", { it.history }, { it.historyFilled }),
            AwaraIconEntry("hourglass", "保留范围/等待", AwaraIconCategory.FilterAndSort, false, "hourglass-medium", "hourglass_top", "hourglass-medium", { it.hourglass }, null),
            AwaraIconEntry("like", "喜欢/最爱", AwaraIconCategory.Social, true, "heart", "favorite", "heart", { it.like }, { it.likeFilled }),
            AwaraIconEntry("comment", "评论", AwaraIconCategory.Social, false, "chat-circle", "chat_bubble", "chat-circle", { it.comment }, null),
            AwaraIconEntry("quickReply", "新回复通知", AwaraIconCategory.Social, false, null, "quickreply", "chats-circle", { it.quickReply }, null),
            AwaraIconEntry("message", "私信", AwaraIconCategory.Social, true, "envelope-simple", "mail", "envelope-simple", { it.message }, { it.messageFilled }),
            AwaraIconEntry("notifications", "通知", AwaraIconCategory.Social, true, "bell-simple", "notifications", "bell-simple", { it.notifications }, { it.notificationsFilled }),
            AwaraIconEntry("user", "用户", AwaraIconCategory.Social, true, "user", "person", "user", { it.user }, { it.userFilled }),
            AwaraIconEntry("users", "好友/用户组", AwaraIconCategory.Social, false, "users", "group", "users", { it.users }, null),
            AwaraIconEntry("userAdd", "加好友/关联作者", AwaraIconCategory.Social, true, "user-plus", "person_add", "user-plus", { it.userAdd }, { it.userAddFilled }),
            AwaraIconEntry("userCheck", "已是好友", AwaraIconCategory.Social, false, "user-check", "how_to_reg", "user-check", { it.userCheck }, null),
            AwaraIconEntry("userOff", "离线/未关联用户", AwaraIconCategory.Social, false, null, "person_off", "user-circle-minus", { it.userOff }, null),
            AwaraIconEntry("userRemove", "移除用户", AwaraIconCategory.Social, false, null, "person_remove", "user-minus", { it.userRemove }, null),
            AwaraIconEntry("block", "黑名单/拉黑", AwaraIconCategory.Social, true, "prohibit", "block", "prohibit", { it.block }, { it.blockFilled }),
            AwaraIconEntry("video", "视频", AwaraIconCategory.MediaAndPlayer, false, "video-camera", "videocam", "video-camera", { it.video }, null),
            AwaraIconEntry("videoFile", "本地视频文件", AwaraIconCategory.MediaAndPlayer, false, "file-video", "video_file", "file-video", { it.videoFile }, null),
            AwaraIconEntry("movie", "影片/作品", AwaraIconCategory.MediaAndPlayer, false, "film-strip", "movie", "film-strip", { it.movie }, null),
            AwaraIconEntry("image", "图片", AwaraIconCategory.MediaAndPlayer, false, "image", "image", "image", { it.image }, null),
            AwaraIconEntry("images", "多图/图集", AwaraIconCategory.MediaAndPlayer, true, "images", "photo_library", "images", { it.images }, { it.imagesFilled }),
            AwaraIconEntry("imageBroken", "图片不可用", AwaraIconCategory.MediaAndPlayer, false, null, "image_not_supported", "image-broken", { it.imageBroken }, null),
            AwaraIconEntry("play", "播放", AwaraIconCategory.MediaAndPlayer, true, "play", "play_arrow", "play", { it.play }, { it.playFilled }),
            AwaraIconEntry("pause", "暂停", AwaraIconCategory.MediaAndPlayer, true, "pause", "pause", "pause", { it.pause }, { it.pauseFilled }),
            AwaraIconEntry("player", "播放器", AwaraIconCategory.MediaAndPlayer, true, "play-circle", "smart_display", "play-circle", { it.player }, { it.playerFilled }),
            AwaraIconEntry("skipPrevious", "上一个", AwaraIconCategory.MediaAndPlayer, true, "skip-back", "skip_previous", "skip-back", { it.skipPrevious }, { it.skipPreviousFilled }),
            AwaraIconEntry("skipNext", "下一个", AwaraIconCategory.MediaAndPlayer, true, "skip-forward", "skip_next", "skip-forward", { it.skipNext }, { it.skipNextFilled }),
            AwaraIconEntry("rewind", "快退", AwaraIconCategory.MediaAndPlayer, true, "rewind", "fast_rewind", "rewind", { it.rewind }, { it.rewindFilled }),
            AwaraIconEntry("fastForward", "快进", AwaraIconCategory.MediaAndPlayer, true, "fast-forward", "fast_forward", "fast-forward", { it.fastForward }, { it.fastForwardFilled }),
            AwaraIconEntry("repeat", "播完暂停", AwaraIconCategory.MediaAndPlayer, false, "repeat", "repeat", "repeat", { it.repeat }, null),
            AwaraIconEntry("repeatOne", "循环播放", AwaraIconCategory.MediaAndPlayer, false, "repeat-once", "repeat_one", "repeat-once", { it.repeatOne }, null),
            AwaraIconEntry("autoPlayNext", "自动连播", AwaraIconCategory.MediaAndPlayer, false, "infinity", "all_inclusive", "infinity", { it.autoPlayNext }, null),
            AwaraIconEntry("queueNext", "播放下一个", AwaraIconCategory.MediaAndPlayer, false, null, "queue_play_next", "queue", { it.queueNext }, null),
            AwaraIconEntry("autoPlay", "自动播放", AwaraIconCategory.MediaAndPlayer, false, null, "auto_mode", "arrows-clockwise", { it.autoPlay }, null),
            AwaraIconEntry("playlist", "播单", AwaraIconCategory.MediaAndPlayer, true, "playlist", "playlist_play", "playlist", { it.playlist }, { it.playlistFilled }),
            AwaraIconEntry("playlistAdd", "加入播单", AwaraIconCategory.MediaAndPlayer, false, null, "playlist_add", "list-plus", { it.playlistAdd }, null),
            AwaraIconEntry("playlistCheck", "已在播单", AwaraIconCategory.MediaAndPlayer, false, null, "playlist_add_check", "list-checks", { it.playlistCheck }, null),
            AwaraIconEntry("fullscreen", "进入全屏", AwaraIconCategory.MediaAndPlayer, false, "corners-out", "fullscreen", "corners-out", { it.fullscreen }, null),
            AwaraIconEntry("fullscreenExit", "退出全屏", AwaraIconCategory.MediaAndPlayer, false, "corners-in", "fullscreen_exit", "corners-in", { it.fullscreenExit }, null),
            AwaraIconEntry("screenRotate", "旋转屏幕", AwaraIconCategory.MediaAndPlayer, false, "device-rotate", "screen_rotation", "device-rotate", { it.screenRotate }, null),
            AwaraIconEntry("aspectRatio", "原始比例", AwaraIconCategory.MediaAndPlayer, false, "frame-corners", "aspect_ratio", "frame-corners", { it.aspectRatio }, null),
            AwaraIconEntry("fitScreen", "适应屏幕", AwaraIconCategory.MediaAndPlayer, false, null, "fit_screen", "arrows-in-simple", { it.fitScreen }, null),
            AwaraIconEntry("fillScreen", "填充屏幕", AwaraIconCategory.MediaAndPlayer, false, null, "zoom_out_map", "arrows-out", { it.fillScreen }, null),
            AwaraIconEntry("zoomIn", "放大预览", AwaraIconCategory.MediaAndPlayer, false, null, "zoom_in", "magnifying-glass-plus", { it.zoomIn }, null),
            AwaraIconEntry("volume", "音量", AwaraIconCategory.MediaAndPlayer, true, "speaker-high", "volume_up", "speaker-high", { it.volume }, { it.volumeFilled }),
            AwaraIconEntry("brightness", "亮度/浅色模式", AwaraIconCategory.MediaAndPlayer, true, "sun", "light_mode", "sun", { it.brightness }, { it.brightnessFilled }),
            AwaraIconEntry("progressBar", "进度条", AwaraIconCategory.MediaAndPlayer, false, null, "linear_scale", "faders-horizontal", { it.progressBar }, null),
            AwaraIconEntry("download", "下载", AwaraIconCategory.Storage, true, "download-simple", "download", "download-simple", { it.download }, { it.downloadFilled }),
            AwaraIconEntry("downloading", "下载中", AwaraIconCategory.Storage, true, "arrow-circle-down", "downloading", "arrow-circle-down", { it.downloading }, { it.downloadingFilled }),
            AwaraIconEntry("folder", "文件夹", AwaraIconCategory.Storage, true, "folder", "folder", "folder", { it.folder }, { it.folderFilled }),
            AwaraIconEntry("folderOpen", "打开文件夹", AwaraIconCategory.Storage, true, "folder-open", "folder_open", "folder-open", { it.folderOpen }, { it.folderOpenFilled }),
            AwaraIconEntry("folderImport", "导入本地视频", AwaraIconCategory.Storage, false, null, "drive_folder_upload", "folder-plus", { it.folderImport }, null),
            AwaraIconEntry("priorityStart", "立即开始", AwaraIconCategory.Storage, false, "lightning", "bolt", "lightning", { it.priorityStart }, null),
            AwaraIconEntry("checkCircle", "已完成/成功", AwaraIconCategory.StatusAndNetwork, true, "check-circle", "check_circle", "check-circle", { it.checkCircle }, { it.checkCircleFilled }),
            AwaraIconEntry("error", "错误/取消/清空", AwaraIconCategory.StatusAndNetwork, true, "x-circle", "cancel", "x-circle", { it.error }, { it.errorFilled }),
            AwaraIconEntry("warning", "警告", AwaraIconCategory.StatusAndNetwork, true, "warning-circle", "warning", "warning-circle", { it.warning }, { it.warningFilled }),
            AwaraIconEntry("info", "信息/关于", AwaraIconCategory.StatusAndNetwork, true, "info", "info", "info", { it.info }, { it.infoFilled }),
            AwaraIconEntry("help", "帮助", AwaraIconCategory.StatusAndNetwork, false, null, "help", "question", { it.help }, null),
            AwaraIconEntry("privateLock", "私享/锁定", AwaraIconCategory.StatusAndNetwork, true, "lock-simple", "lock", "lock-simple", { it.privateLock }, { it.privateLockFilled }),
            AwaraIconEntry("visibility", "可见/浏览数", AwaraIconCategory.StatusAndNetwork, false, "eye", "visibility", "eye", { it.visibility }, null),
            AwaraIconEntry("visibilityOff", "隐藏/工作遮罩", AwaraIconCategory.StatusAndNetwork, false, "eye-slash", "visibility_off", "eye-slash", { it.visibilityOff }, null),
            AwaraIconEntry("cloudOff", "站上已删除/离线", AwaraIconCategory.StatusAndNetwork, false, "cloud-slash", "cloud_off", "cloud-slash", { it.cloudOff }, null),
            AwaraIconEntry("wifi", "无线网络", AwaraIconCategory.StatusAndNetwork, true, "wifi-high", "wifi", "wifi-high", { it.wifi }, { it.wifiFilled }),
            AwaraIconEntry("wifiOff", "断网/加载失败", AwaraIconCategory.StatusAndNetwork, false, "wifi-slash", "wifi_off", "wifi-slash", { it.wifiOff }, null),
            AwaraIconEntry("signal", "移动信号", AwaraIconCategory.StatusAndNetwork, true, "cell-signal-full", "signal_cellular_alt", "cell-signal-full", { it.signal }, { it.signalFilled }),
            AwaraIconEntry("battery", "电量", AwaraIconCategory.StatusAndNetwork, true, "battery-high", "battery_5_bar", "battery-high", { it.battery }, { it.batteryFilled }),
            AwaraIconEntry("settings", "设置", AwaraIconCategory.SettingsAndTools, true, "gear-six", "settings", "gear-six", { it.settings }, { it.settingsFilled }),
            AwaraIconEntry("palette", "外观与配色", AwaraIconCategory.SettingsAndTools, true, "palette", "palette", "palette", { it.palette }, { it.paletteFilled }),
            AwaraIconEntry("interfaceStyle", "界面风格", AwaraIconCategory.SettingsAndTools, false, "style", "style", "swatches", { it.interfaceStyle }, null),
            AwaraIconEntry("workMode", "工作模式", AwaraIconCategory.SettingsAndTools, false, null, "home_work", "briefcase", { it.workMode }, null),
            AwaraIconEntry("layers", "扩展缓冲/层级", AwaraIconCategory.SettingsAndTools, false, null, "layers", "stack-simple", { it.layers }, null),
            AwaraIconEntry("multiRoute", "多 CDN 线路", AwaraIconCategory.SettingsAndTools, false, null, "alt_route", "git-fork", { it.multiRoute }, null),
            AwaraIconEntry("sourceInfo", "节点信息", AwaraIconCategory.SettingsAndTools, false, null, "dns", "hard-drives", { it.sourceInfo }, null),
            AwaraIconEntry("systemUpdate", "应用更新", AwaraIconCategory.SettingsAndTools, false, null, "system_update", "cloud-arrow-down", { it.systemUpdate }, null),
            AwaraIconEntry("autoUpdate", "自动检查更新", AwaraIconCategory.SettingsAndTools, false, null, "update", "clock-clockwise", { it.autoUpdate }, null),
            AwaraIconEntry("lab", "实验室/测试", AwaraIconCategory.SettingsAndTools, false, "flask", "science", "flask", { it.lab }, null),
            AwaraIconEntry("github", "开源仓库", AwaraIconCategory.SettingsAndTools, true, "github-logo", "code", "github-logo", { it.github }, { it.githubFilled }),
            AwaraIconEntry("keyboardReturn", "回车", AwaraIconCategory.InputAssist, false, "arrow-elbow-down-left", "keyboard_return", "arrow-elbow-down-left", { it.keyboardReturn }, null),
            AwaraIconEntry("keyboardShift", "大小写切换", AwaraIconCategory.InputAssist, false, "arrow-fat-up", "shift", "arrow-fat-up", { it.keyboardShift }, null),
            AwaraIconEntry("backspace", "退格", AwaraIconCategory.InputAssist, false, "backspace", "backspace", "backspace", { it.backspace }, null),
            AwaraIconEntry("microphone", "语音输入", AwaraIconCategory.InputAssist, false, "microphone", "mic", "microphone", { it.microphone }, null),
            AwaraIconEntry("emoji", "表情", AwaraIconCategory.InputAssist, false, "smiley", "mood", "smiley", { it.emoji }, null),
        )
}
