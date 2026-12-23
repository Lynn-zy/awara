/* 全局状态、持久化、外观应用与通用小工具（Material 3 成品原型） */
(() => {
  const AW = (window.AW = window.AW || {});
  const STORAGE_KEY = 'awara-m3-prototype-v2';

  const defaults = {
    eulaAccepted: false,
    theme: 'dark', // 设置里的「深色模式」：system | light | dark
    layout: 'grid', // 作品列表布局：grid 双列卡片 | list 单列列表
    feedMode: 'page', // 发现页、订阅页、作者主页作品、评论等共用的浏览方式：page 分页 | flow 瀑布
    account: 'ok', // ok | recovering | failed | expired | out
    reduceMotion: false, // 应用设置「减少动态效果」
    systemReducedMotion: false, // 控制面板模拟的系统「减少动态效果」
    simKeyboard: true, // 控制面板模拟的系统软键盘（js/keyboard.js）
    wallpaperColor: false, // Material You 跟随壁纸取色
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
    netSim: 'ok', // ok | slow | loading | error
    safGranted: true, // 下载文件夹写入权限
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

  const STRUCTURAL_KEYS = new Set(['layout', 'feedMode', 'account', 'commentImages', 'seekThumbnail', 'minimalProgress', 'cdnDebug', 'autoPlay', 'netSim']);

  /**
   * 修改设置：写入本机、刷新外观，并在需要时重绘页面。
   * @param {object} patch 要改的设置项
   * @param {object} options except 不重绘的页面；instant 为 true 时深浅切换不播过渡
   */
  AW.setS = (patch, { except, instant = false } = {}) => {
    const changed = Object.keys(patch).filter((key) => AW.S[key] !== patch[key]);
    if (!changed.length) return;
    Object.assign(AW.S, patch);
    try { localStorage.setItem(STORAGE_KEY, JSON.stringify(AW.S)); } catch (error) { /* 无痕模式忽略 */ }
    AW.applyLook({ instant });
    for (const listener of [...listeners]) listener(changed);
    if (changed.some((key) => STRUCTURAL_KEYS.has(key)) && AW.Nav) AW.Nav.refreshAll(except);
  };

  AW.onChange = (listener) => {
    listeners.add(listener);
    return () => listeners.delete(listener);
  };

  AW.resetAll = () => {
    try { localStorage.removeItem(STORAGE_KEY); } catch (error) { /* 忽略 */ }
    AW.Handoff.reload();
  };

  const hostPrefersDark = matchMedia('(prefers-color-scheme: dark)');
  AW.effectiveTheme = () => (AW.S.theme === 'system' ? (hostPrefersDark.matches ? 'dark' : 'light') : AW.S.theme);
  AW.loggedIn = () => AW.S.account !== 'out';

  const SIM_MS = { page: 250, request: 900, task: 1200 };
  AW.simDelay = (kind) => SIM_MS[kind] * (AW.S.netSim === 'slow' && kind !== 'task' ? 4 : 1);

  /**
   * 刷新时从 AW.D.incoming 取出一条新数据。
   * @param {'notifications' | 'messages' | 'friendRequests'} kind 哪一种
   * @param {string} [conversationId] 对话页刷新时限定对话 ID
   * @returns {boolean} 是否取到新数据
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
  /** 把主题、壁纸动态色、减少动态效果、工作模式等落到 DOM 上 */
  AW.applyLook = ({ instant = false } = {}) => {
    const screen = document.getElementById('screen');
    if (!screen) return;
    const dark = AW.effectiveTheme() === 'dark';
    const paintTheme = () => {
      screen.classList.toggle('theme-dark', dark);
      screen.classList.toggle('theme-light', !dark);
      document.body.classList.toggle('host-dark', dark);
    };
    const switching = lookApplied && !instant && screen.classList.contains('theme-dark') !== dark;
    lookApplied = true;
    if (switching && document.startViewTransition) {
      document.startViewTransition(paintTheme).ready.catch(() => {});
    } else {
      paintTheme();
    }
    AW.M.settingsReduced = AW.S.reduceMotion || AW.S.systemReducedMotion;
    screen.classList.toggle('reduce-motion', AW.M.reduced());
    screen.classList.toggle('work-mode', AW.S.workMode);
    screen.classList.toggle('small-covers', !AW.S.largeCovers);
    screen.classList.toggle('wallpaper-color', AW.S.wallpaperColor);
  };

  ['(prefers-color-scheme: dark)', '(prefers-reduced-motion: reduce)']
    .forEach((query) => matchMedia(query).addEventListener('change', () => AW.applyLook()));

  // ---- 字符串与片段 ----
  const ESCAPES = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };
  AW.esc = (text) => String(text ?? '').replace(/[&<>"']/g, (char) => ESCAPES[char]);

  AW.user = (id) => AW.D.users[id];
  AW.video = (id) => AW.D.videos[id];
  AW.formatSize = (gb) => (gb >= 1 ? `${gb.toFixed(1)} GB` : `${Math.round(gb * 1000)} MB`);
  AW.cdnDebugLines = (connected, available) => [`可用CDN数量：${available}`, `已连接：${connected.join(', ') || '无'}`];
  AW.downloadedAuthor = (entry) => AW.video(entry.video).author || entry.linkedAuthor || null;
  AW.siteVideoIds = () => Object.keys(AW.D.videos).filter((id) => !AW.D.videos[id].deleted);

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

  /** 头像：用色相生成色块和首字母，离线/未知作者用占位图标 */
  AW.avatar = (userId, size = 'm') => {
    const user = userId && AW.user(userId);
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

  AW.listen = (page, target, type, handler, options) => {
    target.addEventListener(type, handler, options);
    page.cleanup.push(() => target.removeEventListener(type, handler, options));
  };

  AW.actions = {};
  AW.defineActions = (map) => Object.assign(AW.actions, map);

  AW.R = {
    liked: new Set(['v8', 'v19']),
    followedUsers: new Set(AW.D.following),
    tagOriginal: false,
    recentSearches: ['千本桜', 'Ray-MMD 布光', '花火', '神里绫华'],
    update: { version: '1.7.0', sizeMb: 17.2, found: false, ignored: false },
    batchDoneMb: 0, // 这一批里已经下完、移出列表的任务体积（MB），算下载总进度用
    historyRetention: '永久', // 历史记录保留范围
  };
})();
