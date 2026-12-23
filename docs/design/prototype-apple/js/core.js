/* 全局状态、持久化、外观应用与通用小工具 */
(() => {
  const AW = (window.AW = window.AW || {});
  const STORAGE_KEY = 'awara-apple-prototype-v1';

  const defaults = {
    eulaAccepted: false,
    theme: 'dark', // 设置里的「深色模式」：system | light | dark
    layout: 'grid', // 作品列表布局：grid 双列卡片 | list 单列列表
    feedMode: 'page', // 发现页、订阅页、作者主页作品共用的浏览方式：page 分页 | flow 瀑布
    account: 'ok', // ok | recovering | failed | expired | out
    reduceMotion: false, // 应用设置「减少动态效果」
    systemReducedMotion: false, // 控制面板模拟的系统「减少动态效果」
    simKeyboard: true, // 控制面板模拟的系统软键盘：手机里的输入框聚焦时弹出键盘，界面按键盘高度避让（js/keyboard.js）
    reduceTransparency: false, // 应用设置「降低透明度」
    systemReducedTransparency: false, // 控制面板模拟的系统「降低透明度」
    wallpaperColor: false,
    workMode: false,
    largeCovers: true,
    commentImages: true,
    autoPlay: true,
    rememberPosition: true,
    doubleTapSeek: true,
    seekThumbnail: true,
    seekPreviewPosition: 'center',
    minimalProgress: true,
    sensorRotation: false,
    downloadPlayer: 'internal',
    expandedBuffer: false,
    multiCdnPlay: false,
    cdnDebug: false,
    downloadDir: 'Download/Awara',
    namingTemplate: 'Iwara - {title} [{id}] [{quality}]',
    autoResume: true,
    netSim: 'ok', // 控制面板模拟的网络：ok 正常 | slow 慢速（请求要等更久）| loading 加载中 | error 加载失败（联网列表跟着变）
    safGranted: true, // 控制面板模拟的系统授权：下载文件夹有没有写入权限（没有时删除已下载会先要授权）
    autoRetry: true,
    multiCdnDownload: false,
    maxDownloads: 2,
    cacheMegabytes: 286,
    autoCheckUpdate: true,
  };

  const load = () => {
    try {
      return { ...defaults, ...JSON.parse(localStorage.getItem(STORAGE_KEY) || '{}') };
    } catch (error) {
      return { ...defaults };
    }
  };

  AW.S = load();
  const listeners = new Set();

  // 这些设置会改变页面结构，改动后要重新渲染页面；其余只靠 CSS 类即可生效
  const STRUCTURAL_KEYS = new Set(['layout', 'feedMode', 'account', 'commentImages', 'seekThumbnail', 'minimalProgress', 'cdnDebug', 'autoPlay', 'netSim']);

  /**
   * 修改设置：写入本机、刷新外观，并在需要时重绘页面。
   * @param {object} patch 要改的设置项
   * @param {object} options except 不重绘的页面（发起修改的设置页自己负责动画，不被重绘打断）；instant 为 true 时深浅切换不播过渡
   */
  AW.setS = (patch, { except, instant = false } = {}) => {
    const changed = Object.keys(patch).filter((key) => AW.S[key] !== patch[key]);
    if (!changed.length) return;
    Object.assign(AW.S, patch);
    try { localStorage.setItem(STORAGE_KEY, JSON.stringify(AW.S)); } catch (error) { /* 无痕模式下写不进去也不影响原型 */ }
    AW.applyLook({ instant });
    for (const listener of [...listeners]) listener(changed);
    if (changed.some((key) => STRUCTURAL_KEYS.has(key)) && AW.Nav) AW.Nav.refreshAll(except);
  };
  /** 监听设置变化，回调拿到变了的键；返回取消监听的函数（抽屉这类会关掉的界面用） */
  AW.onChange = (listener) => {
    listeners.add(listener);
    return () => listeners.delete(listener);
  };
  AW.resetAll = () => {
    try { localStorage.removeItem(STORAGE_KEY); } catch (error) { /* 同上 */ }
    AW.Handoff.reload();
  };

  const hostPrefersDark = matchMedia('(prefers-color-scheme: dark)');
  AW.effectiveTheme = () => (AW.S.theme === 'system' ? (hostPrefersDark.matches ? 'dark' : 'light') : AW.S.theme);
  AW.loggedIn = () => AW.S.account !== 'out';

  /**
   * 原型里模拟耗时的时长（毫秒），同一种请求全站一样长：
   * page 翻页、跳页；request 一次完整请求（下拉刷新、加载失败重试、登录、恢复登录、站内搜作者、检查更新）；
   * task 本地耗时任务（扫描文件夹、导入），不走网络，不受「慢速」影响。
   * 正常网络下翻页 250ms 就回来，不出转圈；控制面板切到「慢速」才看得到转圈（见 UI.turnPage）。
   * @param {'page' | 'request' | 'task'} kind 哪种耗时
   * @returns {number} 毫秒
   */
  const SIM_MS = { page: 250, request: 900, task: 1200 };
  AW.simDelay = (kind) => SIM_MS[kind] * (AW.S.netSim === 'slow' && kind !== 'task' ? 4 : 1);
  /**
   * 刷新时取一条新数据：从 AW.D.incoming 移进本机的数据里。
   * @param {'notifications' | 'messages' | 'friendRequests'} kind 哪一种
   * @param {string} [conversationId] 在对话里刷新时给对话 ID：只取这个对话的，拿到就算已读
   * @returns {boolean} 有没有取到
   */
  AW.fetchNew = (kind, conversationId) => {
    const queue = AW.D.incoming[kind];
    const index = queue.findIndex((item) => !conversationId || item.conversation === conversationId);
    if (index < 0) return false;
    const [item] = queue.splice(index, 1);
    if (kind === 'notifications') AW.D.notifications.unshift({ ...item, time: '刚刚', unread: true });
    if (kind === 'friendRequests') AW.D.friendRequests.unshift(item);
    if (kind === 'messages') {
      const now = new Date();
      const time = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
      (AW.D.messages[item.conversation] ??= []).push({ user: item.user, text: item.text, time });
      const list = AW.D.conversations;
      const [conversation] = list.splice(list.findIndex((entry) => entry.id === item.conversation), 1);
      list.unshift({ ...conversation, last: item.text, time, unread: !conversationId });
    }
    return true;
  };

  let lookApplied = false;
  /** 把主题、字号、透明度、工作模式等设置落到 DOM 上 */
  AW.applyLook = ({ instant = false } = {}) => {
    const screen = document.getElementById('screen');
    if (!screen) return;
    const dark = AW.effectiveTheme() === 'dark';
    const paintTheme = () => {
      screen.classList.toggle('theme-dark', dark);
      screen.classList.toggle('theme-light', !dark);
      document.body.classList.toggle('host-dark', dark);
    };
    // 深浅切换用浏览器默认的整页交叉淡入淡出（250ms），Apple 要求避免亮度突然跳变；只变透明度，减少动态效果时同样保留。首次上色不过渡
    const switching = lookApplied && !instant && screen.classList.contains('theme-dark') !== dark;
    lookApplied = true;
    if (switching && document.startViewTransition) {
      // 被下一次切换打断、或浏览器拿不到画面时会放弃淡入淡出，ready 随之 reject；主题照样换好，这里接住，免得报未处理的拒绝
      document.startViewTransition(paintTheme).ready.catch(() => {});
    } else {
      paintTheme();
    }
    // 应用设置、控制面板模拟的系统设置、真实的系统设置任一开启即生效（和减少动态效果同一个规则）
    screen.classList.toggle('reduce-transparency', AW.S.reduceTransparency || AW.S.systemReducedTransparency || matchMedia('(prefers-reduced-transparency: reduce)').matches);
    // 样式里的 .reduce-motion 和脚本里的 M.reduced() 用同一个判定：应用设置、控制面板模拟的系统设置、真实的系统设置任一开启
    AW.M.settingsReduced = AW.S.reduceMotion || AW.S.systemReducedMotion;
    screen.classList.toggle('reduce-motion', AW.M.reduced());
    screen.classList.toggle('work-mode', AW.S.workMode);
    screen.classList.toggle('small-covers', !AW.S.largeCovers);
    screen.classList.toggle('wallpaper-color', AW.S.wallpaperColor);
  };
  // 真实的系统设置变了也重新上色
  ['(prefers-color-scheme: dark)', '(prefers-reduced-motion: reduce)', '(prefers-reduced-transparency: reduce)']
    .forEach((query) => matchMedia(query).addEventListener('change', () => AW.applyLook()));

  // ---- 字符串与片段 ----
  const ESCAPES = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };
  AW.esc = (text) => String(text ?? '').replace(/[&<>"']/g, (char) => ESCAPES[char]);

  /** Phosphor 图标；weight 为 ''（常规）、'fill'、'bold' */
  AW.icon = (name, weight = '') => `<i class="${weight ? `ph-${weight}` : 'ph'} ph-${name}" aria-hidden="true"></i>`;

  AW.user = (id) => AW.D.users[id];
  AW.video = (id) => AW.D.videos[id];
  /** 站上还在的视频；本地导入、原视频已删除的不进信息流、搜索和推荐 */
  /** 文件大小：数据里按 GB 存，不足 1 GB 写成 MB */
  AW.formatSize = (gb) => (gb >= 1 ? `${gb.toFixed(1)} GB` : `${Math.round(gb * 1000)} MB`);
  /**
   * 「CDN 连接调试」的两行文字，写法照应用的 CdnConnectionDebugText：已验证可用数量和实际连接的节点分开写。
   * @param {string[]} connected 当前连接的节点名；开了多 CDN 时一般有多个
   * @param {number} available 已验证可用的节点数
   * @returns {string[]} [可用数量, 已连接]；下载卡片用「 · 」连成一行，播放器分两行
   */
  AW.cdnDebugLines = (connected, available) => [`可用CDN数量：${available}`, `已连接：${connected.join(', ') || '无'}`];
  /** 已下载视频的作者：站上取得到就用站上的，取不到用手动关联的；都没有是 null，归入「未知作者」 */
  AW.downloadedAuthor = (entry) => AW.video(entry.video).author || entry.linkedAuthor || null;
  AW.siteVideoIds = () => Object.keys(AW.D.videos).filter((id) => !AW.D.videos[id].deleted);
  /**
   * 在内置标签词库里按中文名、英文名、原始 ID 或中文译名查标签（不区分大小写）。
   * @param {string} text 输入的关键词
   * @returns {{key: string, tag: object, viaAlias: boolean}[]} 命中列表；viaAlias 表示是靠中文译名命中的，
   *   同一个标签可能既按名字又按译名各命中一次
   */
  AW.matchTags = (text) => {
    const needle = text.trim().toLowerCase();
    if (!needle) return [];
    const hits = [];
    for (const [key, tag] of Object.entries(AW.D.tags)) {
      if ([tag.zh, tag.en, tag.id].some((value) => value.toLowerCase().includes(needle))) hits.push({ key, tag, viaAlias: false });
      if (tag.alias && tag.alias.toLowerCase().includes(needle)) hits.push({ key, tag, viaAlias: true });
    }
    return hits;
  };

  /** 头像：用色相生成渐变底和首字母，size 是 CSS 类名后缀（xs/s/m/l/xl） */
  AW.avatar = (userId, size = 'm') => {
    const user = userId && AW.user(userId);
    // 未知作者和站上已注销的作者没有头像，用灰色人形占位（应用里是默认头像）
    if (!user || user.offline) return `<span class="avatar avatar-${size} is-placeholder">${AW.icon('user', 'fill')}</span>`;
    const initial = user.name.replace(/^[^A-Za-z0-9一-龥]+/, '').slice(0, 1).toUpperCase();
    return `<span class="avatar avatar-${size}" style="--h:${user.hue}">${AW.esc(initial)}</span>`;
  };

  AW.coverStyle = (artSeed, variant) => `background:${AW.D.art(artSeed, variant)}`;

  AW.parseDuration = (text) => {
    const [minutes, seconds] = text.split(':').map(Number);
    return minutes * 60 + seconds;
  };
  AW.formatTime = (totalSeconds) => {
    const safe = Math.max(0, Math.floor(totalSeconds));
    return `${String(Math.floor(safe / 60)).padStart(2, '0')}:${String(safe % 60).padStart(2, '0')}`;
  };

  /** 挂在页面宿主（重绘时不会被替换）上的监听器，随页面重绘或离开时一起移除 */
  AW.listen = (page, target, type, handler, options) => {
    target.addEventListener(type, handler, options);
    page.cleanup.push(() => target.removeEventListener(type, handler, options));
  };

  // ---- 事件委托的动作表：data-act="名字" ----
  AW.actions = {};
  AW.defineActions = (map) => Object.assign(AW.actions, map);

  // 运行时可变的数据（点赞、关注、任务进度等），刷新页面即恢复初值
  AW.R = {
    liked: new Set(['v8', 'v19']),
    followedUsers: new Set(AW.D.following),
    tagOriginal: false,
    recentSearches: ['千本桜', 'Ray-MMD 布光', '花火', '神里绫华'],
    // 模拟一个刚发布的新版本：检查更新后 found 变为 true，「我的」与设置里的版本摘要随之改变
    update: { version: '1.7.0', sizeMb: 17.2, found: false, ignored: false },
    batchDoneMb: 0, // 这一批里已经下完、移出列表的任务体积（MB），算下载总进度用
    historyRetention: '永久', // 历史记录保留范围
  };
})();
