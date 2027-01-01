/* Material Design 3 共用组件片段、交互控件与浮层（ModalBottomSheet、Full-Screen Dialog、AlertDialog、Menu、Snackbar） */
(() => {
  const AW = window.AW;
  const M = AW.M;
  const { esc, icon, avatar, user, video } = AW;
  const UI = (AW.UI = {});
  const SCREEN_H = 844;

  /**
   * 去掉一个状态类，并且这次样式变化不播过渡。拖动时临时画的选中底色换回按钮自己的底色时用：
   * 位置和颜色都一样，播过渡反而会闪一下。
   */
  UI.swapWithoutTransition = (element, className) => {
    element.classList.add('no-transition');
    element.classList.remove(className);
    void element.offsetWidth; // 立刻按新样式排一次版，去掉 no-transition 后就没有变化可播了
    element.classList.remove('no-transition');
  };

  // ================= 片段 =================
  const heart = icon('heart', 'fill');
  /** 自己点了喜欢以后的数字。缩写过的（1.8k）加一看不出来，不变 */
  UI.bumpCount = (text) => {
    if (/k$/.test(text)) return text;
    const number = Number(text.replace(/,/g, ''));
    return Number.isFinite(number) ? String(number + 1) : text;
  };

  /** 红心和喜欢数。自己喜欢过的红心是粉红的，没登录时都不算 */
  const likeStat = (id) => {
    const item = AW.D.videos[id] || AW.D.images[id];
    const liked = AW.loggedIn() && AW.R.liked.has(id);
    return `<span class="like-stat${liked ? ' on' : ''}" data-like-stat="${id}">${heart} ${esc(liked ? UI.bumpCount(item.likes) : item.likes)}</span>`;
  };
  /** 在详情页点了喜欢或取消，底下列表里的同一个作品跟着变 */
  UI.syncLiked = (id) => document.querySelectorAll(`[data-like-stat="${id}"]`).forEach((element) => { element.outerHTML = likeStat(id); });

  /**
   * M3 Small / Medium TopAppBar：统一左对齐（返回箭头 + 左对齐标题 + 弹性占位 + 右侧操作按钮）。
   * 滚动后由 Scroll.bindLargeTitle 驱动 --bar-o（surface-container 底色）与 --title-o（标题显隐）。
   */
  UI.navbar = ({ title = '', back = true, actions = '', solid = false, leading = '', inlineTitle = false } = {}) => {
    const start = back ? `<button class="nav-btn back" data-act="back" aria-label="返回">${icon('arrow-back')}</button>` : leading;
    const titleHtml = `<div class="nav-title t-headline ellipsis">${esc(title)}</div>`;
    const row = `<div class="navrow">${start}${titleHtml}<span class="nav-spacer"></span>${actions}</div>`;
    return `
    <header class="navbar${solid ? ' solid' : ''}"${inlineTitle ? ' style="--title-o:1"' : ''}>
      <div class="navbar-bg"></div>
      ${row}
    </header>`;
  };

  /**
   * 标准二级页骨架：左对齐 Small TopAppBar + 滚动区。
   * @param {object} options dock 有分页列表时给右下角浮动区一个类名（见 UI.bindListDock），列表底部留出它的位置
   */
  UI.secondaryPage = ({ title, actions = '', body = '', after = '', dock = '' }) => `
    ${UI.navbar({ title, actions, inlineTitle: true })}
    <div class="scroller"><div class="scroll-content pad-nav ${dock ? 'pad-dock' : 'pad-safe'}">
      ${body}
    </div></div>
    ${dock ? `<div class="float-dock low ${dock}"></div>` : ''}
    ${after}`;

  UI.navIcon = (name, act, attrs = '', badge = 0, label = '') =>
    `<button class="nav-btn" data-act="${act}" ${attrs} aria-label="${esc(label || name)}">${icon(name)}${badge ? `<span class="badge">${badge}</span>` : ''}</button>`;

  UI.unreadMessages = () => AW.D.conversations.filter((item) => item.unread).length;
  UI.unreadNotifications = () => AW.D.notifications.filter((item) => item.unread).length;
  /** 一级页右上角：搜索、私信、通知；未登录时只留搜索 */
  UI.topActions = () =>
    UI.navIcon('magnifying-glass', 'openSearch', '', 0, '搜索') +
    (AW.loggedIn()
      ? UI.navIcon('envelope-simple', 'go', 'data-to="conversations"', UI.unreadMessages(), '私信') +
        UI.navIcon('bell-simple', 'go', 'data-to="notifications"', UI.unreadNotifications(), '通知')
      : '');

  UI.coverArt = (seed, variant) => `<div class="art" style="${AW.coverStyle(seed, variant)}"></div>`;

  const videoMetaLeft = (id, extra) => (extra && extra.stripText ? extra.stripText : likeStat(id));

  /** 双列卡片底下的作者：头像、名字和时间，点了进主页。在作者自己的主页里只写时间 */
  const cardByline = (author, time, noAuthor) => (noAuthor
    ? `<div class="vby"><span class="vby-text"><small>${esc(time)}</small></span></div>`
    : `<div class="vby" data-act="openUser" data-id="${author}">${avatar(author, 'xs')}<span class="vby-text"><b>${esc(user(author).name)}</b><small>${esc(time)}</small></span></div>`);

  const isBlocked = (author) => AW.D.blocklist.includes(author);
  /** 黑名单作者的作品换成的占位，点了照样进详情 */
  const blockedWork = (id, kind) => {
    const act = kind === 'image' ? 'openImage' : 'openVideo';
    const text = `已拉黑用户的${kind === 'image' ? '图片' : '视频'}`;
    if (kind === 'row') {
      return `<article class="vrow" data-act="${act}" data-id="${id}"><div class="thumb blocked-cover">${icon('prohibit')}</div><div class="vrow-body blocked-row c2">${text}</div></article>`;
    }
    const ratio = kind === 'image' ? ` style="aspect-ratio:${AW.D.images[id].ratio}"` : '';
    return `<article class="vcard" data-act="${act}" data-id="${id}"><div class="vcover blocked-cover"${ratio}>${icon('prohibit')}</div><div class="vtitle c2">${text}</div></article>`;
  };

  UI.vcard = (id, extra = {}) => {
    const item = video(id);
    return `<article class="vcard" data-act="openVideo" data-id="${id}">
      <div class="vcover">${UI.coverArt(item.art)}
        ${item.private ? `<span class="private-tag">${icon('lock-simple', 'fill')}私享</span>` : ''}
        <div class="vstrip"><span>${videoMetaLeft(id, extra)}</span><b>${esc(item.duration)}</b></div>
      </div>
      <div class="vtitle clamp2">${esc(item.title)}</div>
      ${cardByline(item.author, extra.time || item.time, extra.noAuthor)}
    </article>`;
  };

  UI.vrow = (id, extra = {}) => {
    const item = video(id);
    const seen = extra.progress !== undefined ? extra.progress : item.seen;
    return `<article class="vrow" data-act="openVideo" data-id="${id}">
      <div class="thumb">${UI.coverArt(item.art)}<span class="dur">${esc(item.duration)}</span></div>
      <div class="vrow-body">
        <div class="vrow-title clamp2">${esc(item.title)}</div>
        ${extra.noAuthor ? '' : `<div class="vrow-by" data-act="openUser" data-id="${item.author}">${avatar(item.author, 'xs')}<span class="ellipsis">${esc(user(item.author).name)}</span></div>`}
        <div class="vrow-meta">${extra.meta || `${likeStat(id)}\u2003${esc(item.time)}`}</div>
        ${extra.progressLine ? `<div class="progress-line"><i style="width:${Math.round(seen * 100)}%"></i></div>` : ''}
      </div>
    </article>`;
  };

  UI.seenMark = (text) => `<div class="seen-mark">${text}</div>`;

  /** 横排货架里的视频小卡片（封面加两行标题）：已下载的「作者专辑」和视频详情的「作者的其他视频」共用 */
  UI.albumCard = (id, act = 'openVideo') => {
    const item = video(id);
    return `<article class="album-card" data-act="${act}" data-id="${id}">
      <div class="album-thumb">${UI.coverArt(item.art)}<span class="dur">${esc(item.duration)}</span></div>
      <div class="album-title t-footnote medium clamp2">${esc(item.title)}</div>
    </article>`;
  };

  /**
   * 可折叠的长文字（视频简介、作者简介共用）：默认最多两行，放不下时第二行末尾压一个渐隐的「展开」，
   * 点开在原地展开全文、末尾「收起」，高度连续变化。放不下要在挂载后量（UI.measureFoldText），没放不下时不出现按钮。
   * @param {string} html 已转义的正文，可以含链接和换行
   * @param {{key: string, page: object, className?: string}} options key 展开状态记在 page.state.fold[key]，重绘后保持；
   *   className 给外层加的类（各处自己的间距）
   */
  UI.foldText = (html, { key, page, className = '' }) => {
    const open = !!(page.state.fold && page.state.fold[key]);
    return `<div class="fold-text t-subhead ${className}${open ? ' open' : ''}" data-fold="${key}">
      <div class="fold-text-body">${html}</div>
      <button class="fold-text-toggle" data-act="foldText.toggle">${open ? '收起' : '展开'}</button>
    </div>`;
  };
  /** 量出哪些折叠文字放不下两行，给它们显示「展开」；页面挂载后调用 */
  UI.measureFoldText = (root) => root.querySelectorAll('[data-fold]:not(.open)').forEach((fold) => {
    const body = fold.querySelector('.fold-text-body');
    fold.classList.toggle('clamped', body.scrollHeight > body.clientHeight + 1);
  });

  // 瀑布模式一次加载多少个作品
  const FLOW_BATCH = 8;
  /**
   * 瀑布列表：先放第一批，滑到接近末尾自动放下一批，放完写「已经到底了」。
   * @param {string[]} items 每一项的 HTML
   * @param {(items: string[]) => string} wrap 把这些项包成列表
   * @param {number} [batch] 一批几项
   */
  UI.flowList = (items, wrap, batch = FLOW_BATCH) => {
    let count = 0;
    // 第二批起先藏着（data-flow 是第几批）；「上次看到这里」跟着它后面那一项走，不占数
    const marked = items.map((html) => {
      const at = Math.floor(count / batch);
      if (!html.startsWith('<div class="seen-mark"')) count += 1;
      return at ? html.replace('class="', `data-flow="${at}" class="`) : html;
    });
    return `${wrap(marked)}<div class="feed-tail t-footnote c2">${count > batch ? '' : '已经到底了'}</div>`;
  };
  const loadNearEnd = (scroller) => {
    const box = scroller.getBoundingClientRect();
    const tail = [...scroller.querySelectorAll('.feed-tail:empty')].find((item) => item.offsetParent && item.getBoundingClientRect().top < box.bottom + 600 * AW.Device.scale);
    if (!tail) return;
    tail.innerHTML = '<span class="spinner"></span>正在加载…';
    setTimeout(() => {
      const waiting = [...tail.previousElementSibling.querySelectorAll('[data-flow]')];
      const next = Math.min(...waiting.map((item) => Number(item.dataset.flow)));
      const batch = waiting.filter((item) => Number(item.dataset.flow) === next);
      batch.forEach((item) => { item.removeAttribute('data-flow'); M.fade(item, 0, 1); });
      tail.innerHTML = batch.length < waiting.length ? '' : '已经到底了';
      if (scroller.isConnected) loadNearEnd(scroller);
    }, AW.simDelay('request'));
  };
  document.addEventListener('scroll', (event) => { if (event.target.matches?.('.scroller')) loadNearEnd(event.target); }, { capture: true, passive: true });

  const allHiddenHtml = () => UI.empty('eye-slash', '本页没有可显示的作品');
  /**
   * 作品列表：按「作品列表布局」设置输出双列卡片或单列列表。
   * @param {string[]} ids 视频 ID
   * @param {object} options divider {after, text} 分隔线；extra(id) 返回每项的附加显示；layout 覆盖设置；
   *   everyone 黑名单里的人也照常显示，作者主页和历史用；flow 跟着「瀑布 | 分页」设置，不分页的列表（历史、类似视频）传 false
   */
  UI.works = (ids, { divider, extra, layout, everyone, flow = AW.S.feedMode === 'flow' } = {}) => {
    const mode = layout || AW.S.layout;
    const parts = [];
    if (ids.length && !everyone && AW.S.hideBlocked && ids.every((id) => isBlocked(video(id).author))) return allHiddenHtml();
    ids.forEach((id, index) => {
      if (divider && index === divider.after) parts.push(UI.seenMark(divider.text));
      if (!everyone && isBlocked(video(id).author)) {
        if (!AW.S.hideBlocked) parts.push(blockedWork(id, mode === 'grid' ? 'card' : 'row'));
        return;
      }
      const more = extra ? extra(id) : {};
      parts.push(mode === 'grid' ? UI.vcard(id, more) : UI.vrow(id, { ...more, progressLine: more.progressLine }));
    });
    const wrap = (items) => `<div class="${mode === 'grid' ? 'vgrid' : 'vlist'}">${items.join('')}</div>`;
    return flow ? UI.flowList(parts, wrap) : wrap(parts);
  };

  UI.icard = (id) => {
    const item = AW.D.images[id];
    return `<article class="icard" data-act="openImage" data-id="${id}">
      <div class="icover" style="aspect-ratio:${item.ratio}">${UI.coverArt(item.art, 2)}
        ${item.count > 1 ? `<span class="icount">${icon('images', 'fill')}${item.count}</span>` : ''}
        <div class="vstrip"><span>${likeStat(id)}</span></div>
      </div>
      <div class="vtitle clamp2">${esc(item.title)}</div>
      ${cardByline(item.author, item.time)}
    </article>`;
  };

  /**
   * 图片固定用双列瀑布流：按累计高度把卡片分到较矮的一列。
   * @param {string[]} ids 图片 ID
   * @param {object} options divider、everyone、flow 和 UI.works 的一样
   */
  UI.masonry = (ids, { everyone, divider, flow = AW.S.feedMode === 'flow' } = {}) => {
    if (ids.length && !everyone && AW.S.hideBlocked && ids.every((id) => isBlocked(AW.D.images[id].author))) return allHiddenHtml();
    if (divider) return UI.masonry(ids.slice(0, divider.after), { everyone, flow: false }) + UI.seenMark(divider.text) + UI.masonry(ids.slice(divider.after), { everyone, flow });
    const isFolded = (id) => !everyone && isBlocked(AW.D.images[id].author);
    const shown = ids.filter((id) => !(isFolded(id) && AW.S.hideBlocked));
    const wrap = (cards) => {
      const columns = [[], []];
      const heights = [0, 0];
      cards.forEach((card, index) => {
        const column = heights[0] <= heights[1] ? 0 : 1;
        columns[column].push(card);
        heights[column] += 1 / AW.D.images[shown[index]].ratio + 0.32;
      });
      return `<div class="masonry">${columns.map((column) => `<div class="masonry-col">${column.join('')}</div>`).join('')}</div>`;
    };
    const cards = shown.map((id) => (isFolded(id) ? blockedWork(id, 'image') : UI.icard(id)));
    return flow ? UI.flowList(cards, wrap) : wrap(cards);
  };

  const ICON_TONES = {
    primary: 'var(--md-sys-color-primary)',
    secondary: 'var(--md-sys-color-secondary)',
    tertiary: 'var(--md-sys-color-tertiary)',
    like: 'var(--md-ext-like)',
    error: 'var(--md-sys-color-error)',
    neutral: 'var(--md-sys-color-on-surface-variant)',
  };

  /**
   * M3 列表单元格：
   * - 原生 M3 ListItem 规范：默认不渲染右侧 `>` 披露箭头；仅显式传 chevron: 'expand' / 'collapse' 时渲染展开指示；
   * - 支持 stacked: true 上下舒展布局（顶部标题/副标题，下方独占一行铺开分段控件等）；
   * - 图标容器采用柔和 Tonal 圆形底，支持语义 tone（primary/secondary/tertiary/like/error/neutral，error 只给错误和删除）或自定义 color。
   */
  UI.cell = ({
    icon: iconName, color, tone = '', title, sub = '',
    trail = '', control = '', trailing = '', chevron = false,
    stacked = false, act = '', tappable = false, attrs = '',
    extra = '', className = '', titleClass = '',
  } = {}) => {
    const toneClass = tone ? ` tone-${tone}` : '';
    const iconColor = (tone && ICON_TONES[tone]) || color || 'var(--tint)';
    const iconHtml = iconName ? `<span class="cell-icon${toneClass}" style="--ic:${iconColor}">${icon(iconName, 'fill')}</span>` : '';
    const chevronHtml = chevron === 'expand'
      ? `<span class="chev">${icon('caret-down')}</span>`
      : chevron === 'collapse'
        ? `<span class="chev">${icon('caret-up')}</span>`
        : '';
    if (stacked) {
      const stackedControl = control || trailing || trail;
      const bodyHtml = `<div class="cell-body"><div class="cell-title ${titleClass}">${title}</div>${sub ? `<div class="cell-sub">${sub}</div>` : ''}${extra}</div>`;
      return `
        <div class="cell cell-stacked${iconName ? ' has-icon' : ''} ${className}" ${act ? `data-act="${act}"` : tappable ? '' : 'data-nopress'} ${attrs}>
          ${iconName ? `<div class="cell-head">${iconHtml}${bodyHtml}</div>` : bodyHtml}
          ${stackedControl ? `<div class="cell-control">${stackedControl}</div>` : ''}
        </div>`;
    }
    const trailContent = trail || trailing;
    return `
      <div class="cell${iconName ? ' has-icon' : ''} ${className}" ${act ? `data-act="${act}"` : tappable ? '' : 'data-nopress'} ${attrs}>
        ${iconHtml}
        <div class="cell-body"><div class="cell-title ${titleClass}">${title}</div>${sub ? `<div class="cell-sub">${sub}</div>` : ''}${extra}</div>
        ${trailContent || chevronHtml ? `<div class="cell-trail">${trailContent}${chevronHtml}</div>` : ''}
      </div>`;
  };

  UI.group = (cells, { title = '', footer = '', titleAction = '' } = {}) => `
    ${title ? `<div class="section-title t-footnote c2${titleAction ? ' with-action' : ''}">${title}${titleAction}</div>` : ''}
    <div class="group">${cells}</div>
    ${footer ? `<div class="group-footer t-footnote c2">${footer}</div>` : ''}`;

  /** BottomSheet 内通透平铺列表（去盒中套盒，直接落在抽屉表面） */
  UI.sheetList = (cells, { title = '', footer = '', titleAction = '' } = {}) => `
    ${title ? `<div class="section-title t-footnote c2${titleAction ? ' with-action' : ''}">${title}${titleAction}</div>` : ''}
    <div class="sheet-list">${cells}</div>
    ${footer ? `<div class="group-footer t-footnote c2">${footer}</div>` : ''}`;

  /**
   * M3 OutlinedTextField：12px 圆角线框 + 顶部悬浮 Label（.m3-field-label），支持单行 input 与多行 textarea。
   * @param {object} options id / name / label / value / placeholder / multiline / rows / type / inputmode / enterkeyhint / attrs / className / helper / error
   * @returns {string}
   */
  UI.outlinedField = ({
    id = '', name = '', label = '', value = '', placeholder = '',
    multiline = false, rows = 3, type = 'text', inputmode = '',
    enterkeyhint = '', attrs = '', className = '', helper = '', error = '',
  } = {}) => {
    const common = [
      id && `id="${esc(id)}"`,
      name && `name="${esc(name)}"`,
      placeholder && `placeholder="${esc(placeholder)}"`,
      inputmode && `inputmode="${esc(inputmode)}"`,
      enterkeyhint && `enterkeyhint="${esc(enterkeyhint)}"`,
      attrs,
    ].filter(Boolean).join(' ');
    const control = multiline
      ? `<textarea class="m3-field-input" rows="${rows}" ${common}>${esc(value)}</textarea>`
      : `<input class="m3-field-input" type="${esc(type)}" value="${esc(value)}" ${common} />`;
    const note = error
      ? `<div class="m3-field-helper is-error">${esc(error)}</div>`
      : helper
        ? `<div class="m3-field-helper">${esc(helper)}</div>`
        : '';
    return `
      <div class="m3-field${error ? ' is-error' : ''} ${className}">
        ${label ? `<label class="m3-field-label"${id ? ` for="${esc(id)}"` : ''}>${esc(label)}</label>` : ''}
        ${control}
        ${note}
      </div>`;
  };

  /** M3 Switch：52×32px 轨道，滑块内嵌勾号，--on 驱动位置、尺寸、轨道着色与勾号显隐 */
  UI.switchHtml = (key, on, extraAttrs = '') => `
    <button class="switch" data-switch="${key}" role="switch" aria-checked="${on}" style="--on:${on ? 1 : 0}" ${extraAttrs}>
      <span class="switch-fill"></span>
      <span class="switch-knob"><span class="switch-check">${icon('check', 'bold')}</span></span>
    </button>`;

  /**
   * 分段按钮：切换显示方式或选项（切换内容用 UI.primaryTabsHtml）。
   * @param {string[]} labels 选项文案
   * @param {number} [index] 初始选中索引
   * @param {string} [attrs] 附加 HTML 属性
   * @param {{compact?: boolean}} [options] compact 是工具行里和筛选条目等高的 32px 版本
   * @returns {string}
   */
  UI.segHtml = (labels, index = 0, attrs = '', { compact = false } = {}) => {
    const classes = compact ? 'seg seg-compact' : 'seg';
    return `
    <div class="${classes}" style="--n:${labels.length};--pos:${index}" ${attrs}>
      ${labels.map((label, i) => `<button class="${i === index ? 'on is-on' : ''}" data-seg-index="${i}" aria-pressed="${i === index}">${label}</button>`).join('')}
    </div>`;
  };

  // ---------- M3 Expressive 7 形状变形 Loading Indicator 与 Wavy 波浪进度条 ----------
  const MORPH_SAMPLES = 48;
  const MORPH_RADIUS = 17.5;
  const MORPH_SHAPES = (() => {
    const formulas = [
      () => 0.88, // Circle
      (a) => 0.81 + 0.16 * Math.cos(10 * a), // SoftBurst
      (a) => 0.82 + 0.16 * Math.cos(7 * a), // Cookie7
      (a) => 0.74 + 0.24 * (0.86 * Math.cos(4 * a) + 0.14 * Math.cos(8 * a)), // Clover4
      (a) => 0.77 + 0.21 * Math.cos(6 * a), // Flower
      (a) => 0.76 + 0.22 * Math.cos(2 * a) + 0.05 * Math.cos(4 * a), // Pill
      (a) => 0.82 + 0.17 * Math.cos(8 * a), // Sunny
    ];
    return formulas.map((fn) => Array.from({ length: MORPH_SAMPLES }, (_, i) => MORPH_RADIUS * fn((i / MORPH_SAMPLES) * Math.PI * 2)));
  })();

  /**
   * 按浮点步进与旋转角生成 7 形状（Circle / SoftBurst / Cookie7 / Clover4 / Flower / Pill / Sunny）平滑变形 SVG 路径。
   * @param {number} stepFloat 0..7 连续形态进度
   * @param {number} [rotDeg] 旋转角度（度）
   * @returns {string} 48×48 viewBox 下的闭合 C1 曲线路径
   */
  UI.morphShapePath = (stepFloat, rotDeg = 0) => {
    const total = MORPH_SHAPES.length;
    const wrapped = ((stepFloat % total) + total) % total;
    const i0 = Math.floor(wrapped);
    const i1 = (i0 + 1) % total;
    const rawT = wrapped - i0;
    const eased = rawT < 0.5 ? 4 * rawT * rawT * rawT : 1 - Math.pow(-2 * rawT + 2, 3) / 2;
    const s0 = MORPH_SHAPES[i0];
    const s1 = MORPH_SHAPES[i1];
    const rot = (rotDeg * Math.PI) / 180;
    const pts = [];
    for (let i = 0; i < MORPH_SAMPLES; i++) {
      const angle = (i / MORPH_SAMPLES) * Math.PI * 2 + rot;
      const r = s0[i] + (s1[i] - s0[i]) * eased;
      pts.push([24 + Math.cos(angle) * r, 24 + Math.sin(angle) * r]);
    }
    const last = pts[MORPH_SAMPLES - 1];
    const first = pts[0];
    let d = `M${((last[0] + first[0]) / 2).toFixed(2)} ${((last[1] + first[1]) / 2).toFixed(2)}`;
    for (let i = 0; i < MORPH_SAMPLES; i++) {
      const cur = pts[i];
      const next = pts[(i + 1) % MORPH_SAMPLES];
      d += ` Q${cur[0].toFixed(2)} ${cur[1].toFixed(2)} ${((cur[0] + next[0]) / 2).toFixed(2)} ${((cur[1] + next[1]) / 2).toFixed(2)}`;
    }
    return `${d} Z`;
  };

  /**
   * 生成水平正弦波浪 SVG 路径（从 x=2 到 endX），amp <= 0.05 时平滑退化为标准直线。
   * @param {number} endX 终点 x（px）
   * @param {number} [midY] 中心线 y（px）
   * @param {number} [amp] 振幅（px，默认 2.5，0 为直线）
   * @param {number} [wavelength] 波长（px，默认 28）
   * @param {number} [phase] 相位（弧度）
   * @returns {string} SVG path d
   */
  UI.wavyPath = (endX, midY = 6, amp = 2.5, wavelength = 28, phase = 0) => {
    if (endX <= 2) return '';
    const startX = 2;
    if (amp <= 0.05) return `M${startX} ${midY} L${endX.toFixed(1)} ${midY}`;
    const step = 3;
    const k = (Math.PI * 2) / wavelength;
    let d = '';
    for (let x = startX; x <= endX; x += step) {
      const tail = Math.min(1, (endX - x) / 6);
      const y = midY + Math.sin(x * k - phase) * amp * tail;
      d += (d ? ' L' : 'M') + `${x.toFixed(1)} ${y.toFixed(2)}`;
    }
    d += ` L${endX.toFixed(1)} ${midY.toFixed(2)}`;
    return d;
  };

  let expressiveRaf = 0;
  let expressiveLast = 0;
  const tickExpressive = (now) => {
    const dt = Math.min(0.05, Math.max(0.001, (now - expressiveLast) / 1000));
    expressiveLast = now;
    const reduced = M.reduced();
    const morphNodes = document.querySelectorAll('.m3-loader [data-morph="auto"], .ptr.spinning [data-morph="ptr"]');
    const wavyBars = document.querySelectorAll('[data-wavy-bar]');
    let keepRunning = false;

    if (morphNodes.length) {
      keepRunning = true;
      const stepFloat = reduced ? 2 : (now / 680) % MORPH_SHAPES.length;
      const rotDeg = reduced ? 0 : (now / 680) * 90;
      const pathD = UI.morphShapePath(stepFloat, rotDeg);
      const breath = reduced ? (0.7 + 0.3 * (0.5 + 0.5 * Math.sin(now / 700))).toFixed(3) : '';
      morphNodes.forEach((node) => {
        node.setAttribute('d', pathD);
        node.style.opacity = breath;
      });
    }

    wavyBars.forEach((bar) => {
      const p = M.clamp(parseFloat(bar.dataset.wavyP) || 0, 0, 1);
      const isActive = bar.dataset.wavyActive === '1' && !reduced;
      const targetAmp = isActive ? 2.5 : 0;
      if (bar._wavyAmp === undefined) bar._wavyAmp = targetAmp;
      if (bar._wavyPhase === undefined) bar._wavyPhase = 0;
      bar._wavyAmp += (targetAmp - bar._wavyAmp) * Math.min(1, dt * 14);
      if (Math.abs(bar._wavyAmp - targetAmp) < 0.03) bar._wavyAmp = targetAmp;
      if (bar._wavyAmp > 0.03) {
        bar._wavyPhase += dt * 5.2;
        keepRunning = true;
      } else if (bar._wavyAmp !== targetAmp) {
        keepRunning = true;
      }
      const activeEnd = Math.max(0, p * 314);
      const gap = activeEnd > 2 ? 7 : 0;
      const trackStart = Math.min(314, activeEnd + gap);
      const activeEl = bar.querySelector('.m3-wavy-active');
      const trackEl = bar.querySelector('.m3-wavy-track');
      if (activeEl) activeEl.setAttribute('d', UI.wavyPath(activeEnd, 6, bar._wavyAmp, 28, bar._wavyPhase));
      if (trackEl) trackEl.setAttribute('d', trackStart < 312 ? `M${trackStart.toFixed(1)} 6 L314 6` : '');
    });

    expressiveRaf = keepRunning ? requestAnimationFrame(tickExpressive) : 0;
  };

  /** 启动共享的 Expressive 动效循环（无活跃加载器/波浪条时自动休眠，零空转） */
  UI.startExpressiveLoop = () => {
    if (expressiveRaf) return;
    expressiveLast = performance.now();
    expressiveRaf = requestAnimationFrame(tickExpressive);
  };

  const DEFAULT_MORPH_PATH = UI.morphShapePath(2, 0);

  /**
   * M3 Expressive 7 形状变形 Loading Indicator（48×48dp 容器 / 38×38dp 图形，可选无容器居中态）。
   * @param {{contained?: boolean, size?: number, label?: string}} [options]
   * @returns {string}
   */
  UI.loadingIndicatorHtml = ({ contained = true, size = 48, label = '加载中' } = {}) => {
    requestAnimationFrame(() => UI.startExpressiveLoop());
    return `<span class="m3-loader${contained ? ' is-contained' : ''}" role="progressbar" aria-label="${esc(label)}" style="--loader-size:${size}px"><svg class="m3-loader-svg" viewBox="0 0 48 48" aria-hidden="true"><path class="m3-loader-shape" data-morph="auto" d="${DEFAULT_MORPH_PATH}"></path></svg></span>`;
  };

  /**
   * M3 Expressive Wavy Linear Progress Indicator：活跃时呈现流动正弦波浪线 + 4px stop indicator 圆点，
   * 暂停或减少动态效果时平滑展平为直线。
   * @param {{progress?: number, active?: boolean}} [options]
   * @returns {string}
   */
  UI.wavyLinearHtml = ({ progress = 0.5, active = true } = {}) => {
    const p = M.clamp(Number(progress) || 0, 0, 1);
    const activeEnd = Math.max(0, p * 314);
    const gap = activeEnd > 2 ? 7 : 0;
    const trackStart = Math.min(314, activeEnd + gap);
    const amp = active && !M.reduced() ? 2.5 : 0;
    const activePath = UI.wavyPath(activeEnd, 6, amp, 28, 0);
    const trackPath = trackStart < 312 ? `M${trackStart.toFixed(1)} 6 L314 6` : '';
    if (active) requestAnimationFrame(() => UI.startExpressiveLoop());
    return `<div class="m3-wavy-bar${active ? ' is-active' : ' is-paused'}" style="--p:${p.toFixed(4)}" data-wavy-bar data-wavy-p="${p.toFixed(4)}" data-wavy-active="${active ? '1' : '0'}"><svg class="m3-wavy-svg" viewBox="0 0 320 12" preserveAspectRatio="none" aria-hidden="true"><path class="m3-wavy-track" d="${trackPath}"></path><path class="m3-wavy-active" d="${activePath}"></path></svg><span class="m3-wavy-stop" aria-hidden="true"></span></div>`;
  };

  /**
   * 原地更新波浪进度条进度与活跃态（保留波浪连续相位不跳变，暂停时平滑展平为直线）。
   * @param {HTMLElement} host 包含 .m3-wavy-bar 的容器或条本身
   * @param {{progress?: number, active?: boolean}} state
   */
  UI.updateWavyLinear = (host, { progress = 0, active = false } = {}) => {
    const bar = host && (host.matches('[data-wavy-bar]') ? host : host.querySelector('[data-wavy-bar]'));
    if (!bar) return;
    const p = M.clamp(Number(progress) || 0, 0, 1);
    bar.dataset.wavyP = p.toFixed(4);
    bar.dataset.wavyActive = active ? '1' : '0';
    bar.style.setProperty('--p', p.toFixed(4));
    bar.classList.toggle('is-active', !!active);
    bar.classList.toggle('is-paused', !active);
    UI.startExpressiveLoop();
  };

  /** 标签文案后面跟数量，数量和文案同一基线 */
  UI.tabLabel = (text, count) => `${text} <span class="num">${count}</span>`;
  /**
   * M3 PrimaryTabRow：切换同一页里的几类内容（切换显示方式用 UI.segHtml）。用 UI.linkPager / UI.linkFlowPager 接到分页器上。
   * @param {string[]} labels 标签 HTML（带数量的用 UI.tabLabel）
   * @param {number} [index] 初始选中索引
   * @param {string} [attrs] 附加 HTML 属性
   * @returns {string}
   */
  UI.primaryTabsHtml = (labels, index = 0, attrs = '') => `
    <div class="m3-tabs" role="tablist" ${attrs}>
      ${labels.map((label, i) => `<button class="m3-tab${i === index ? ' is-on' : ''}" role="tab" aria-selected="${i === index}"><span class="m3-tab-label">${label}</span></button>`).join('')}
      <span class="m3-tab-ind" aria-hidden="true"></span>
    </div>`;

  UI.pagerHtml = (pages, index = 0) => `
    <div class="pager"><div class="pager-track">
      ${pages.map((html, i) => `<div class="pager-page${i === index ? ' current' : ''}" style="left:${i * 100}%">${html}</div>`).join('')}
    </div></div>`;

  UI.empty = (iconName, text, button = '') => `<div class="empty">${icon(iconName)}<div class="t-callout">${text}</div>${button}</div>`;

  // ---------- 联网列表的加载中与加载失败 ----------
  const skLine = (width, type = '') => `<span class="sk-line${type ? ` ${type}` : ''}" style="width:${width}%"></span>`;
  const skAvatar = (size) => `<span class="avatar avatar-${size} skeleton"></span>`;
  const repeat = (count, make) => Array.from({ length: count }, (_, i) => make(i)).join('');
  const skHidden = (html) => `<span class="sk-hidden">${html}</span>`;
  const SKELETONS = {
    works: () => (AW.S.layout === 'grid'
      ? `<div class="vgrid" inert aria-hidden="true">${repeat(6, (i) => `<div class="vcard"><div class="vcover skeleton"></div><div class="vtitle">${skLine(92)}${skLine(i % 2 ? 48 : 66)}</div><div class="vby">${skAvatar('xs')}<span class="vby-text"><b>${skLine(62)}</b><small>${skLine(40)}</small></span></div></div>`)}</div>`
      : SKELETONS.rows()),
    rows: () => `<div class="vlist" inert aria-hidden="true">${repeat(6, (i) => `<div class="vrow"><div class="thumb skeleton"></div><div class="vrow-body">${skLine(92)}${skLine(i % 2 ? 52 : 72)}${skLine(36)}</div></div>`)}</div>`,
    masonry: () => `<div class="masonry" inert aria-hidden="true">${[[0.75, 1.3, 0.8], [1.25, 0.72, 1]].map((column) => `<div class="masonry-col">${column.map((ratio) => `<div class="icard"><div class="icover skeleton" style="aspect-ratio:${ratio}"></div><div class="vtitle">${skLine(82)}</div><div class="vby">${skAvatar('xs')}<span class="vby-text"><b>${skLine(60)}</b><small>${skLine(38)}</small></span></div></div>`).join('')}</div>`).join('')}</div>`,
    people: () => `<div class="plain-list" inert aria-hidden="true">${repeat(8, (i) => `<div class="prow-item">${skAvatar('m')}<div class="prow-body">${skLine(i % 2 ? 38 : 50, 't-body')}${skLine(30, 't-footnote')}</div><span class="sk-pill skeleton"></span></div>`)}</div>`,
    conversations: () => `<div class="plain-list" inert aria-hidden="true">${repeat(8, (i) => `<div class="prow-item conv-row">${skAvatar('m')}<div class="prow-body"><div class="conv-top">${skLine(i % 2 ? 34 : 46, 't-body')}</div><div class="conv-bottom">${skLine(i % 3 ? 78 : 58, 't-subhead')}</div></div></div>`)}</div>`,
    comments: () => `<div class="comments" inert aria-hidden="true">${repeat(5, (i) => `<div class="cthread"><div class="cm">${skAvatar('s')}<div class="cm-body">${skLine(32, 't-subhead')}${skLine(94, 't-subhead')}${i % 2 ? '' : skLine(60, 't-subhead')}</div></div></div>`)}</div>`,
    notifications: () => repeat(4, () => `<div class="group ncard" inert aria-hidden="true"><div class="ncard-top">${skAvatar('s')}<div class="ncard-event">${skLine(68, 't-subhead')}</div></div>${skLine(90, 't-subhead')}${skLine(54, 't-subhead')}</div>`),
    cells: () => `<div class="group" inert aria-hidden="true">${repeat(4, (i) => `<div class="cell"><span class="check skeleton"></span><div class="cell-body">${skLine(i % 2 ? 36 : 48, 'cell-title')}${skLine(26, 'cell-sub')}</div></div>`)}</div>`,
    videoIntro: () => `<div class="intro" inert aria-hidden="true">
      <div class="t-title3">${skLine(94)}${skLine(56)}</div>
      <div class="t-footnote intro-stat">${skLine(44)}</div>
      <div class="intro-desc t-subhead">${skLine(96)}${skLine(68)}</div>
      <div class="action-row">${repeat(4, () => `<span class="act-btn skeleton">${icon('heart').replace('class="', 'class="sk-hidden ')}${skHidden('播单')}</span>`)}</div>
      <div class="group author-card"><div class="cell">${skAvatar('m')}<div class="cell-body">${skLine(44, 't-headline')}${skLine(30, 'cell-sub')}</div><span class="btn skeleton" style="min-width:76px">${skHidden('关注')}</span></div></div>
      <div class="chips tag-chips">${['原神 MMD', '舞蹈', '60fps', '译 | 原'].map((text) => `<span class="chip skeleton">${skHidden(text)}</span>`).join('')}</div>
    </div>`,
    authorHead: () => `<div class="hero skeleton"></div>
      <div class="ahead" inert aria-hidden="true">
        <div class="arow"><span class="avatar-ring">${skAvatar('xl')}</span><span class="nav-spacer"></span><span class="btn skeleton">${skHidden('加好友')}</span><span class="btn skeleton" style="min-width:76px">${skHidden('关注')}</span></div>
        <div class="t-title2 aname">${skLine(48)}</div>
        <div class="t-subhead ahandle">${skLine(36)}</div>
        <div class="t-subhead astats">${skLine(72)}</div>
        <div class="t-subhead abio">${skLine(92)}${skLine(60)}</div>
      </div>`,
    imageInfo: () => `<div class="is-head" inert aria-hidden="true"><div class="t-headline">${skLine(78)}</div><div class="t-footnote is-meta">${skLine(60)}</div><div class="group author-card"><div class="cell">${skAvatar('m')}<div class="cell-body">${skLine(44, 't-headline')}${skLine(30, 'cell-sub')}</div><span class="btn skeleton" style="min-width:76px">${skHidden('关注')}</span></div></div></div>`,
    chat: () => repeat(6, (i) => `<div class="sk-bubble skeleton${i % 3 === 1 ? ' mine' : ''}" aria-hidden="true" style="width:${[58, 46, 70, 38, 62, 50][i]}%"></div>`),
  };
  /** 页面数据到了没有（控制面板「模拟网络」为正常或慢速）。没到时，依赖数据的页码条、按钮之类也不显示 */
  UI.dataReady = () => AW.S.netSim === 'ok' || AW.S.netSim === 'slow';
  /** 加载失败：原因和「重试」。重试先出骨架屏，再出内容 */
  UI.loadError = () => `<div class="empty load-error">${icon('wifi-slash')}<div class="t-headline">加载失败</div><div class="t-subhead">连接 iwara.tv 超时</div><button class="btn btn-tinted" data-act="net.retry">${icon('arrow-clockwise', 'bold')}重试</button></div>`;
  /**
   * 联网列表的三种状态，跟着控制面板的「模拟网络」：正常时出内容，加载中出骨架屏，加载失败出原因和「重试」。
   * @param {keyof SKELETONS} kind 骨架屏照哪种列表排
   * @param {() => string} render 正常时的内容
   * @returns {string} 列表区域的 HTML
   */
  UI.remote = (kind, render) => (AW.S.netSim === 'loading' ? UI.skeleton(kind) : AW.S.netSim === 'error' ? UI.loadError() : render());
  /** 直接要某种骨架（详情页在加载中时自己拼布局用） */
  UI.skeleton = (kind) => SKELETONS[kind]();
  /**
   * 抽屉不随设置重画：抽屉里的联网列表用这个跟着网络状态重画（比如在抽屉里点了「重试」）。
   * @param {() => void} refill 按当前网络状态重画抽屉内容
   * @returns {() => void} 抽屉关掉时调用，停止跟随
   */
  UI.followNet = (refill) => AW.onChange((changed) => { if (changed.includes('netSim')) refill(); });
  AW.defineActions({
    'net.retry': () => {
      AW.setS({ netSim: 'loading' });
      setTimeout(() => AW.setS({ netSim: 'ok' }), AW.simDelay('request'));
    },
  });

  // 身份和账号状态徽标：普通用户不显示，未知的身份原样显示，会员另加一个
  const ROLE_BADGES = { admin: ['管理员', 'role-admin'], officer: ['高级版主', 'role-moderator'], moderator: ['版主', 'role-moderator'], janitor: ['社区助理', 'role-moderator'], limited: ['受限', ''], restricted: ['封禁', 'role-restricted'] };
  /**
   * 用户名旁边的身份徽标（管理员、版主等）、账号状态徽标（受限、封禁）和会员徽标。
   * @param {string} userId 用户 ID；找不到的用户返回空字符串
   * @param {{withLimited?: boolean}} options withLimited 是否显示「受限」：只在作者主页显示
   * @returns {string} 若干个 .label-tag，普通用户为空
   */
  UI.roleBadges = (userId, { withLimited = false } = {}) => {
    const person = userId && AW.D.users[userId];
    if (!person) return '';
    const badges = [];
    const role = (person.role || '').trim();
    if (role && role.toLowerCase() !== 'user' && (withLimited || role.toLowerCase() !== 'limited')) {
      const [label, kind] = ROLE_BADGES[role.toLowerCase()] || [role, ''];
      badges.push(`<span class="label-tag ${kind}">${esc(label)}</span>`);
    }
    if (person.premium) badges.push('<span class="label-tag role-premium">会员</span>');
    return badges.join('');
  };
  /** 名字加徽标的一行：名字放不下时省略名字，徽标始终完整显示 */
  UI.nameLine = (userId, name, nameClass) => `<div class="name-line"><span class="${nameClass} ellipsis">${esc(name)}</span>${UI.roleBadges(userId)}</div>`;

  UI.userRow = (userId, trailing = '', sub = '') => {
    const person = user(userId);
    return `<div class="prow-item" data-act="openUser" data-id="${userId}">
      ${avatar(userId, 'm')}
      <div class="prow-body">${UI.nameLine(userId, person.name, 't-body medium')}<div class="t-footnote c2">${sub || '@' + esc(person.handle)}</div></div>
      ${trailing}
    </div>`;
  };

  UI.followButton = (userId) => {
    const followed = AW.loggedIn() && AW.R.followedUsers.has(userId);
    return `<button class="btn ${followed ? 'btn-gray' : 'btn-filled'}" data-act="toggleFollow" data-id="${userId}" style="min-width:76px">${followed ? '已关注' : '关注'}</button>`;
  };

  // ================= 交互控件 =================

  /**
   * 绑定 M3 Switch：点按切换，也可以按住滑块 1:1 跟手拖动（travel = 20px），按压时滑块扩张至 28px；
   * 统一由 CSS 自定义属性 --on（0→1）与 .is-pressed 驱动滑块位置、尺寸、轨道着色与勾号显隐。
   * @param {HTMLElement} root 查找 .switch[data-switch] 的范围
   * @param {(key: string, value: boolean, element: HTMLElement) => void} onChange 落定后的回调
   */
  UI.bindSwitches = (root, onChange) => {
    const TRAVEL = 20;
    root.querySelectorAll('.switch[data-switch]').forEach((element) => {
      let on = element.getAttribute('aria-checked') === 'true';
      const draw = (progress) => {
        element.style.setProperty('--on', M.clamp(progress, 0, 1).toFixed(3));
      };
      const spring = new M.Spring({ value: on ? 1 : 0, ...M.SPRINGS.control, precision: 0.004, onUpdate: draw });
      draw(on ? 1 : 0);
      const commit = (value) => {
        const changed = value !== on;
        on = value;
        element.setAttribute('aria-checked', String(on));
        spring.to(on ? 1 : 0);
        if (changed) { M.haptic('select'); onChange(element.dataset.switch, on, element); }
      };
      element.switchSet = (value) => {
        on = value;
        element.setAttribute('aria-checked', String(on));
        spring.to(on ? 1 : 0);
      };
      // 整行都能点；滑块自己管按下和拖动
      const row = element.closest('.cell');
      row.removeAttribute('data-nopress');
      row.addEventListener('click', (event) => { if (!event.target.closest('.switch')) commit(!on); });
      element.addEventListener('pointerdown', (event) => {
        if (event.button !== 0) return;
        event.stopPropagation();
        element.setPointerCapture(event.pointerId);
        element.classList.add('is-pressed');
        const startX = event.clientX;
        const startProgress = spring.value;
        let dragging = false;
        const onMove = (moveEvent) => {
          const dx = (moveEvent.clientX - startX) / AW.Device.scale;
          if (!dragging && Math.abs(dx) > 4) dragging = true;
          if (dragging) spring.set(M.clamp(startProgress + dx / TRAVEL, 0, 1));
        };
        const onUp = (upEvent) => {
          element.removeEventListener('pointermove', onMove);
          element.removeEventListener('pointerup', onUp);
          element.removeEventListener('pointercancel', onUp);
          element.classList.remove('is-pressed');
          if (upEvent.type === 'pointercancel') { spring.to(on ? 1 : 0); return; }
          commit(dragging ? spring.value > 0.5 : !on);
        };
        element.addEventListener('pointermove', onMove);
        element.addEventListener('pointerup', onUp);
        element.addEventListener('pointercancel', onUp);
      });
      element.addEventListener('click', (event) => {
        event.stopPropagation();
        if (event.detail === 0) commit(!on); // 键盘触发
      });
    });
  };

  /**
   * 按住选中的那一格横着拖：位置 1:1 跟手，两端到头为止，松手按动量落到最近的一格。分段按钮和标签页共用。
   * 从别的格子起手、或者竖着拖都不接，交给外层，所以从这些控件上往下拉照样能滚动和刷新。
   * @param {HTMLElement} element 容器，每一格是一个等宽的 button
   * @param {object} options index() 当前选中的格；position() 此刻的位置（浮点格索引）；
   *   onDrag(position) 拖动中的位置；onDrop(index, velocity) 松手后落到哪一格、当时的速度（格/秒）
   */
  const bindThumbDrag = (element, { index, position, onDrag, onDrop }) => {
    const buttons = [...element.querySelectorAll('button')];
    const last = buttons.length - 1;
    const step = () => element.offsetWidth / buttons.length;
    element.gestureCtl = {
      candidate: (target) => {
        const onThumb = buttons.indexOf(target.closest('button')) === index();
        let start = 0;
        let dragged = 0;
        return {
          axis: 'x',
          accepts: () => onThumb,
          start: () => { start = position(); dragged = start; },
          move: (dx) => { dragged = M.clamp(start + dx / step(), 0, last); onDrag(dragged); },
          end: (vx) => {
            const velocity = vx / step();
            onDrop(M.clamp(Math.round(dragged + M.project(velocity, 0.99)), 0, last), velocity);
          },
          cancel: () => onDrop(index(), 0),
        };
      },
    };
  };

  /**
   * 绑定分段按钮：点击立即切换；按住选中的那一格横着拖时，选中底色 1:1 跟手，松手落到最近的一格。
   * @param {HTMLElement} element .seg 容器
   * @param {object} options index 初始选中；onSelect(i) 选中变化时立即调用；
   *   onSettle(i) 底色到位后调用：会重绘这个控件所在页面的设置写在这里，不会半路被重绘打断
   * @returns {{select: (i: number) => void}} 控制句柄
   */
  UI.bindSeg = (element, { index = 0, onSelect, onSettle } = {}) => {
    const buttons = [...element.querySelectorAll('[data-seg-index]')];
    let current = index;
    let settled = index;
    let settleTimer = 0;
    const paint = (position) => {
      const shown = M.clamp(position, 0, buttons.length - 1);
      element.style.setProperty('--pos', shown.toFixed(4));
      buttons.forEach((button, i) => {
        const active = i === Math.round(shown);
        button.classList.toggle('on', active);
        button.classList.toggle('is-on', active);
        button.setAttribute('aria-pressed', String(active));
      });
    };
    // 平时底色画在选中的按钮上，拖动时换成容器上一块跟手的底色（.seg.is-dragging::before），落定再换回来
    const thumb = new M.Spring({ value: index, ...M.SPRINGS.control, precision: 0.004, onUpdate: paint });
    const choose = (target) => {
      if (target === current) return;
      current = target;
      M.haptic('tick');
      onSelect && onSelect(target);
    };
    const settle = () => AW.Nav.afterPress(() => {
      if (thumb.running) return; // 等松手的这段时间又被拖走了，这次松手后会再落定一次
      UI.swapWithoutTransition(element, 'is-dragging');
      if (current === settled) return;
      settled = current;
      onSettle && onSettle(current);
    });
    const select = (target) => {
      choose(target);
      thumb.set(target);
      clearTimeout(settleTimer);
      if (M.reduced()) settle(); else settleTimer = setTimeout(settle, 120);
    };
    element.addEventListener('click', (event) => {
      const button = event.target.closest('[data-seg-index]');
      if (!button) return;
      event.stopPropagation();
      select(Number(button.dataset.segIndex));
    });
    bindThumbDrag(element, {
      index: () => current,
      position: () => thumb.value,
      onDrag: (position) => { clearTimeout(settleTimer); element.classList.add('is-dragging'); thumb.set(position); },
      onDrop: (target, velocity) => { choose(target); thumb.to(target, { velocity, onRest: settle }); },
    });
    paint(index);
    return { select };
  };

  /**
   * 画 M3 PrimaryTabRow（.m3-tabs）：选中态和底部指示条都由分页器的进度驱动，左右滑动时 1:1 跟手。
   * @param {HTMLElement} element .m3-tabs 容器
   * @returns {(progress: number) => void} 按分页器进度（浮点页索引）刷新
   */
  const primaryTabsPainter = (element) => {
    const buttons = [...element.querySelectorAll('.m3-tab')];
    const labels = buttons.map((button) => button.querySelector('.m3-tab-label'));
    const indicator = element.querySelector('.m3-tab-ind');
    // M3：指示条和文案同宽、两侧各缩进 2px，最短 24px
    const measure = (i) => {
      const width = Math.max(24, labels[i].offsetWidth - 4);
      return { left: buttons[i].offsetLeft + (buttons[i].offsetWidth - width) / 2, width };
    };
    let progress = 0;
    const paint = (next = progress) => {
      progress = M.clamp(next, 0, buttons.length - 1);
      const nearest = Math.round(progress);
      buttons.forEach((button, i) => {
        button.classList.toggle('is-on', i === nearest);
        button.setAttribute('aria-selected', String(i === nearest));
      });
      const from = measure(Math.floor(progress));
      const to = measure(Math.ceil(progress));
      const t = progress - Math.floor(progress);
      indicator.style.transform = `translate3d(${M.lerp(from.left, to.left, t).toFixed(2)}px,0,0)`;
      indicator.style.width = `${M.lerp(from.width, to.width, t).toFixed(2)}px`;
    };
    // 页面挂载时可能还没排版、字体可能还没到，量好后再画一次
    const repaint = () => { if (element.isConnected) paint(); };
    requestAnimationFrame(repaint);
    document.fonts.ready.then(repaint);
    return paint;
  };

  /** 标签和分页器联动：点标签翻页，按住选中的标签拖动时页面 1:1 跟着走 */
  const bindPagerTabs = (element, pager) => {
    const buttons = [...element.querySelectorAll('button')];
    element.addEventListener('click', (event) => {
      const target = buttons.indexOf(event.target.closest('button'));
      if (target < 0) return;
      event.stopPropagation();
      if (target !== pager.index) M.haptic('tick');
      pager.go(target);
    });
    bindThumbDrag(element, {
      index: () => pager.index,
      position: () => pager.progress,
      onDrag: (position) => { pager.spring.stop(); pager.apply(position); },
      onDrop: (target, velocity) => { if (target !== pager.index) M.haptic('tick'); pager.go(target, velocity); },
    });
  };

  /** 把标签页接到分页器上：左右滑内容、点标签、按住选中的标签拖动是同一件事 */
  UI.linkPager = (page, pagerEl, tabsEl, { index = 0, onChange, onProgress } = {}) => {
    const paintTabs = primaryTabsPainter(tabsEl);
    const pager = new AW.Pager(pagerEl, {
      index,
      onProgress: (progress) => {
        paintTabs(progress);
        onProgress && onProgress(progress);
      },
      onChange: (i) => {
        pagerEl.querySelectorAll('.pager-page').forEach((pageEl, j) => pageEl.classList.toggle('current', j === i));
        onChange && onChange(i);
      },
    });
    bindPagerTabs(tabsEl, pager);
    return pager;
  };

  /** 放在滚动容器里的分页（各页高度不同）：分页器高度随翻页进度在两页高度之间连续插值 */
  UI.linkFlowPager = (page, pagerEl, tabsEl, { index = 0, onChange, onProgress } = {}) => {
    pagerEl.classList.add('flow');
    const pageEls = [...pagerEl.querySelectorAll('.pager-page')];
    const size = (progress) => {
      const heights = pageEls.map((element) => element.offsetHeight);
      const low = M.clamp(Math.floor(progress), 0, heights.length - 1);
      const high = M.clamp(Math.ceil(progress), 0, heights.length - 1);
      pagerEl.style.height = `${M.lerp(heights[low], heights[high], M.clamp(progress - Math.floor(progress), 0, 1))}px`;
    };
    const pager = UI.linkPager(page, pagerEl, tabsEl, { index, onChange, onProgress: (progress) => { size(progress); onProgress && onProgress(progress); } });
    pager.resize = () => size(pager.progress);
    // 页内展开回复、删除评论等会改变高度
    const observer = new ResizeObserver(() => pager.resize());
    pageEls.forEach((element) => observer.observe(element));
    page.cleanup.push(() => observer.disconnect());
    requestAnimationFrame(pager.resize);
    return pager;
  };

  /** 左滑操作：露出右侧按钮，滑过大半直接执行，两端有阻尼 */
  UI.bindSwipeRows = (root, onAction) => {
    let openRow = null;
    root.querySelectorAll('[data-swipe]').forEach((row) => {
      const content = row.querySelector('.swipe-content');
      const actions = row.querySelector('.swipe-actions');
      const width = () => actions.offsetWidth;
      const spring = new M.Spring({ value: 0, ...M.SPRINGS.control, precision: 0.2, onUpdate: (x) => {
        content.style.transform = x ? `translate3d(${x}px,0,0)` : '';
        actions.style.setProperty('--reveal', M.clamp(-x / width(), 0, 1.6).toFixed(3));
        actions.style.visibility = x < 0 ? 'visible' : 'hidden';
      } });
      const close = () => { spring.to(0); if (openRow === row) openRow = null; };
      row.swipeClose = close;
      row.gestureCtl = {
        candidate: () => {
          let start = 0;
          return {
            axis: 'x',
            accepts: (dx) => dx < 0 || spring.value < 0,
            start: () => {
              if (openRow && openRow !== row) openRow.swipeClose();
              spring.stop();
              start = spring.value;
            },
            move: (dx) => {
              let x = start + dx;
              if (x > 0) x = M.rubberband(x, 200) * 0.5;
              const full = row.offsetWidth * 0.62;
              if (x < -full) x = -full - M.rubberband(-x - full, row.offsetWidth);
              spring.set(x);
            },
            end: (vx) => {
              const projected = spring.value + M.project(vx, 0.99);
              if (spring.value < -row.offsetWidth * 0.55) {
                spring.to(-row.offsetWidth, { velocity: vx });
                M.haptic();
                onAction(row.dataset.swipe, row, () => close());
                return;
              }
              if (projected < -width() / 2) { spring.to(-width(), { velocity: vx, damping: M.releaseDamping(vx) }); openRow = row; }
              else close();
            },
            cancel: close,
          };
        },
      };
      actions.querySelectorAll('[data-swipe-action]').forEach((button) => {
        button.addEventListener('click', (event) => {
          event.stopPropagation();
          onAction(button.dataset.swipeAction, row, () => close());
        });
      });
    });
    root.addEventListener('pointerdown', (event) => {
      if (openRow && !event.target.closest('.swipe-actions')) {
        if (!event.target.closest('[data-swipe]') || event.target.closest('[data-swipe]') !== openRow) openRow.swipeClose();
      }
    }, true);
  };

  /**
   * 长按：按住 0.5 秒不动就触发；手指移动超过 8px 算拖动（滚动、左滑），不再触发。触发后松手的那次点按会被吞掉。
   * @param {HTMLElement} root 监听范围
   * @param {string} selector 可以长按的元素
   * @param {(element: HTMLElement) => void} onLongPress 触发时调用，参数是被长按的元素
   */
  UI.bindLongPress = (root, selector, onLongPress) => {
    root.addEventListener('pointerdown', (event) => {
      const target = event.button === 0 && event.target.closest(selector);
      if (!target) return;
      const x0 = event.clientX;
      const y0 = event.clientY;
      let fired = false;
      const timer = setTimeout(() => {
        fired = true;
        target.classList.remove('is-pressed');
        M.haptic('lift');
        onLongPress(target);
      }, M.GESTURE.longPressMs);
      const swallowClick = (clickEvent) => { clickEvent.stopPropagation(); clickEvent.preventDefault(); };
      const stop = () => {
        clearTimeout(timer);
        window.removeEventListener('pointermove', onMove);
        window.removeEventListener('pointerup', onUp);
        window.removeEventListener('pointercancel', stop);
      };
      const onMove = (moveEvent) => { if (Math.hypot(moveEvent.clientX - x0, moveEvent.clientY - y0) > M.GESTURE.slop) stop(); };
      const onUp = () => {
        stop();
        if (!fired) return;
        window.addEventListener('click', swallowClick, { capture: true, once: true });
        setTimeout(() => window.removeEventListener('click', swallowClick, { capture: true }), 0);
      };
      window.addEventListener('pointermove', onMove);
      window.addEventListener('pointerup', onUp);
      window.addEventListener('pointercancel', stop);
    });
  };

  /**
   * 拖动排序：行抬起后跟手拖动，其余行用弹簧让位，松手落定；拖到可视区上下边缘时列表自动滚动。
   * 兼容 M3 Expressive 分组列表项之间的 2px 微缝（自动测量相邻行间距）。
   * @param {HTMLElement} list 行的直接父元素
   * @param {string} itemSelector 可以拖动的行
   * @param {(rows: HTMLElement[]) => void} onDrop 落定后调用，参数是新顺序的行
   * @param {{handle?: string}} options handle 把手的选择器；把手要带 data-nopress
   * @returns {() => boolean} 是否正在拖动；拖动期间调用方要推迟整页重绘
   */
  UI.bindDragReorder = (list, itemSelector, onDrop, { handle } = {}) => {
    const scroller = list.closest('.scroller');
    const navbar = list.closest('.layer')?.querySelector('.navbar');
    let drag = null;
    let downY = 0;
    list.addEventListener('pointerdown', (event) => {
      downY = event.clientY;
      const grip = handle && event.button === 0 && event.target.closest(handle);
      if (grip) {
        event.preventDefault();
        lift(grip.closest(itemSelector));
      }
    });
    const paint = (state) => {
      state.row.style.transform = `translate3d(0,${state.y.toFixed(1)}px,0) scale(${(1 + 0.03 * state.lift.value).toFixed(4)})`;
    };
    const follow = () => {
      drag.y = (drag.clientY - drag.downY) / AW.Device.scale + scroller.scrollTop - drag.scrollTop0;
      paint(drag);
      const center = drag.tops[drag.from] + drag.heights[drag.from] / 2 + drag.y;
      const to = drag.rows.filter((row, i) => i !== drag.from && drag.tops[i] + drag.heights[i] / 2 < center).length;
      if (to === drag.to) return;
      drag.to = to;
      M.haptic('tick');
      const stride = drag.heights[drag.from] + drag.gap;
      drag.rows.forEach((row, i) => {
        if (i === drag.from) return;
        const down = to < drag.from && i >= to && i < drag.from;
        const up = to > drag.from && i > drag.from && i <= to;
        drag.springs[i].to(down ? stride : up ? -stride : 0);
      });
    };
    const autoScroll = () => {
      if (!drag || drag.dropping) return;
      const rect = scroller.getBoundingClientRect();
      const top = Math.max(rect.top, navbar ? navbar.getBoundingClientRect().bottom : rect.top);
      const edge = 64 * AW.Device.scale;
      const speed = drag.clientY < top + edge ? (drag.clientY - top) / edge - 1 : drag.clientY > rect.bottom - edge ? 1 - (rect.bottom - drag.clientY) / edge : 0;
      if (drag.moved && speed) {
        const before = scroller.scrollTop;
        scroller.scrollTop = before + M.clamp(speed, -1, 1) * 9;
        if (scroller.scrollTop !== before) follow();
      }
      drag.frame = requestAnimationFrame(autoScroll);
    };
    const drop = () => {
      if (!drag || drag.dropping) return;
      const state = drag;
      state.dropping = true;
      cancelAnimationFrame(state.frame);
      if (handle) AW.Nav.suppressNextClick();
      const { from, to, heights, gap } = state;
      const target = to > from
        ? heights.slice(from + 1, to + 1).reduce((sum, h) => sum + h + gap, 0)
        : -heights.slice(to, from).reduce((sum, h) => sum + h + gap, 0);
      state.lift.to(0);
      const settle = new M.Spring({ value: state.y, ...M.SPRINGS.layout, precision: 0.3, onUpdate: (y) => { state.y = y; paint(state); } });
      settle.to(target, { onRest: () => {
        state.lift.stop();
        state.springs.forEach((spring) => spring && spring.stop());
        const order = state.rows.filter((row, i) => i !== from);
        order.splice(to, 0, state.row);
        drag = null;
        onDrop(order);
        state.rows.forEach((row) => { row.style.transform = ''; });
        state.row.classList.remove('is-lifted');
      } });
    };
    const lift = (row) => {
      const rows = [...list.children].filter((element) => element.matches(itemSelector));
      if (drag || rows.length < 2) return;
      const tops = rows.map((element) => element.offsetTop);
      const heights = rows.map((element) => element.offsetHeight);
      const gap = Math.max(0, tops[1] - (tops[0] + heights[0]));
      const state = {
        row, rows, from: rows.indexOf(row), y: 0, downY, clientY: downY, moved: false, dropping: false,
        tops, heights, gap,
        scrollTop0: scroller.scrollTop,
        springs: rows.map((element) => (element === row ? null : new M.Spring({ value: 0, ...M.SPRINGS.layout, precision: 0.2, onUpdate: (y) => {
          element.style.transform = y ? `translate3d(0,${y.toFixed(1)}px,0)` : '';
        } }))),
      };
      state.to = state.from;
      state.lift = new M.Spring({ value: 0, ...M.SPRINGS.lift, precision: 0.002, onUpdate: () => paint(state) });
      drag = state;
      row.classList.remove('is-pressed');
      row.classList.add('is-lifted');
      state.lift.to(1);
      if (handle) M.haptic('lift');
      const onMove = (event) => { state.clientY = event.clientY; };
      const release = () => {
        window.removeEventListener('pointermove', onMove, true);
        window.removeEventListener('pointerup', release);
        window.removeEventListener('pointercancel', release);
        if (drag === state && !state.moved) drop();
      };
      window.addEventListener('pointermove', onMove, true);
      window.addEventListener('pointerup', release);
      window.addEventListener('pointercancel', release);
      state.frame = requestAnimationFrame(autoScroll);
    };
    list.gestureCtl = {
      candidate: () => ({
        axis: 'any',
        accepts: () => !!drag && !drag.dropping,
        start: () => { drag.moved = true; },
        move: follow,
        end: drop,
        cancel: drop,
      }),
    };
    if (!handle) UI.bindLongPress(list, itemSelector, lift);
    return () => !!drag;
  };

  /**
   * M3 回顶 Small FAB：当前滚动容器往下滚过 600px 后在右下角浮现，回到上面就收起。
   * @param {HTMLElement} button 回顶按钮
   * @param {HTMLElement[]} scrollers 页面里的滚动容器
   * @param {() => ?HTMLElement} current 当前那一页的滚动容器
   * @returns {() => void} 切页、切标签后调用，重新判断要不要显示
   */
  UI.bindTopFloat = (button, scrollers, current) => {
    const spring = new M.Spring({ value: 0, ...M.SPRINGS.popup, precision: 0.004, onUpdate: (value) => {
      const shown = value >= 1;
      button.style.transition = shown ? '' : 'none';
      button.style.opacity = value.toFixed(3);
      button.style.transform = shown || M.reduced() ? '' : `scale(${0.86 + 0.14 * value})`;
      button.style.pointerEvents = value > 0.5 ? 'auto' : 'none';
    } });
    spring.allowInReducedMotion = true;
    spring.set(0);
    const update = () => {
      const scroller = current();
      spring.to(scroller && scroller.scrollTop > 600 ? 1 : 0);
    };
    scrollers.forEach((scroller) => scroller.addEventListener('scroll', update, { passive: true }));
    return update;
  };

  /**
   * M3 浮动页码条「↑ | ‹ 2 / 48 ›」：surface-container-high + Level 3 阴影胶囊（无毛玻璃）。
   * @param {number} pageNo 当前页
   * @param {number} pages 总页数
   * @param {string} act 动作名前缀
   * @param {string} [attrs] 附加属性
   * @returns {string} 页码条 HTML
   */
  UI.pageFloatHtml = (pageNo, pages, act, attrs = '') => `
    <div class="page-float">
      <button class="pf-btn" data-act="${act}.top" ${attrs} aria-label="回到顶部">${icon('arrow-line-up', 'bold')}</button>
      <span class="pf-sep"></span>
      <button class="pf-btn" data-act="${act}.prev" ${attrs} aria-label="上一页" ${pageNo <= 1 ? 'disabled' : ''}>${icon('caret-left', 'bold')}</button>
      <button class="pf-num num" data-act="${act}.jump" ${attrs} aria-label="跳转到指定页"><b>${pageNo}</b><span class="pf-total"><span> / ${pages}</span><i class="spinner"></i></span></button>
      <button class="pf-btn" data-act="${act}.next" ${attrs} aria-label="下一页" ${pageNo >= pages ? 'disabled' : ''}>${icon('caret-right', 'bold')}</button>
    </div>`;

  /**
   * 列表右下角的浮动区：分页模式、不止一页、数据到了时放 M3 页码条，其余情况放 M3 回顶 Small FAB。
   * @param {HTMLElement} dock 空的 float-dock
   * @param {object} options act / scrollers / current / pageState
   * @returns {(animate?: boolean) => void} 更新函数（附带 updateTop）
   */
  UI.bindListDock = (dock, { act, scrollers, current, pageState }) => {
    dock.innerHTML = `<button class="top-float" data-act="${act}.top" aria-label="回到顶部">${icon('arrow-line-up', 'bold')}</button>`;
    const topButton = dock.firstElementChild;
    const updateTop = UI.bindTopFloat(topButton, scrollers, current);
    const fill = (animate = false) => {
      dock.querySelector('.page-float')?.remove();
      const list = pageState();
      const paged = AW.S.feedMode === 'page' && !!list && list.pages > 1 && UI.dataReady();
      topButton.style.display = paged ? 'none' : '';
      if (paged) {
        dock.insertAdjacentHTML('afterbegin', UI.pageFloatHtml(list.pageNo, list.pages, list.act || act, list.attrs));
        if (animate) M.fade(dock.querySelector('.page-float'), 0, 1);
      }
      updateTop();
    };
    fill.updateTop = updateTop;
    return fill;
  };

  // 翻页请求超过这个时长还没回来才出转圈；转圈出现后至少留这么久，免得一闪而过
  const PAGE_SPINNER_DELAY_MS = 300;
  const PAGE_SPINNER_MIN_MS = 400;
  const paintPageFloat = (float, shownPage, pages, spinning) => {
    if (!float || !float.isConnected) return;
    const num = float.querySelector('.pf-num');
    num.querySelector('b').textContent = shownPage;
    num.classList.toggle('is-loading', spinning);
    num.setAttribute('aria-busy', String(spinning));
    float.querySelector('[data-act$=".prev"]').disabled = shownPage <= 1;
    float.querySelector('[data-act$=".next"]').disabled = shownPage >= pages;
  };

  /**
   * 翻页请求（所有分页列表共用）。
   * @param {object} paging 这个列表的翻页状态
   * @param {object} options float / pageNo / pages / step / to / load
   */
  UI.turnPage = (paging, { float, pageNo, pages, step = 0, to, load }) => {
    const base = paging.target ?? pageNo;
    const target = M.clamp(to ?? base + step, 1, pages);
    if (target === base) return;
    if (target === pageNo) {
      UI.cancelTurn(paging);
      paintPageFloat(float, pageNo, pages, false);
      return;
    }
    clearTimeout(paging.request);
    const token = (paging.token || 0) + 1;
    paging.token = token;
    paging.target = target;
    paintPageFloat(float, target, pages, !!paging.spinnerAt);
    if (!paging.spinnerAt) {
      clearTimeout(paging.spinnerTimer);
      paging.spinnerTimer = setTimeout(() => {
        paging.spinnerTimer = null;
        paging.spinnerAt = performance.now();
        paintPageFloat(float, paging.target, pages, true);
      }, PAGE_SPINNER_DELAY_MS);
    }
    paging.request = setTimeout(() => {
      const hold = paging.spinnerAt ? Math.max(0, PAGE_SPINNER_MIN_MS - (performance.now() - paging.spinnerAt)) : 0;
      paging.request = setTimeout(() => {
        if (paging.token !== token) return;
        clearTimeout(paging.spinnerTimer);
        Object.assign(paging, { target: null, request: null, spinnerTimer: null, spinnerAt: 0 });
        load(target, target > pageNo ? 'right' : 'left');
      }, hold);
    }, AW.simDelay('page'));
  };

  /** 作废正在路上的翻页请求 */
  UI.cancelTurn = (paging) => {
    if (!paging) return;
    clearTimeout(paging.request);
    clearTimeout(paging.spinnerTimer);
    Object.assign(paging, { target: null, request: null, spinnerTimer: null, spinnerAt: 0, token: (paging.token || 0) + 1 });
  };

  /** 页码条和回顶按钮的动作（回顶、上一页、下一页、跳页），所有分页列表同一套行为 */
  UI.definePageFloatActions = (act, listOf) => {
    const turn = (element, page, move) => {
      const list = listOf(element, page);
      UI.turnPage(list.paging, { float: element.closest('.page-float'), pageNo: list.pageNo, pages: list.pages, ...move, load: list.load });
    };
    AW.defineActions({
      [`${act}.top`]: (element, event, page) => {
        const list = listOf(element, page);
        AW.Scroll.to(list.scroller, 0);
        list.toTop && list.toTop();
      },
      [`${act}.prev`]: (element, event, page) => turn(element, page, { step: -1 }),
      [`${act}.next`]: (element, event, page) => turn(element, page, { step: 1 }),
      [`${act}.jump`]: (element, event, page) => UI.askPage(listOf(element, page).pages, (to) => turn(element, page, { to })),
    });
  };

  /** 原型里一页显示哪些作品：瀑布模式一次 24 个，分页模式一页 12 个 */
  UI.pageIds = (pool, pageNo, shift = 0) => {
    const flow = AW.S.feedMode === 'flow';
    const by = shift + (flow ? 0 : (pageNo - 1) * 5);
    return pool.map((_, i) => pool[(i + by) % pool.length]).slice(0, flow ? 24 : 12);
  };

  /** 「跳转到指定页」M3 对话框 */
  UI.askPage = (pages, onJump) => UI.alert({
    title: '跳转到指定页',
    message: `共 ${pages} 页`,
    field: { value: '', placeholder: `1–${pages}`, numeric: true },
    actions: [
      { label: '取消', role: 'cancel' },
      { label: '跳转', preferred: true, handler: (box) => {
        const text = box.querySelector('textarea').value.trim();
        const target = Number(text);
        const error = !text ? '请输入页码'
          : !Number.isInteger(target) ? '请输入有效的整数页码'
            : target < 1 ? '页码不能小于 1'
              : target > pages ? `页码不能超过总页数（${pages}）` : '';
        if (error) {
          box.querySelector('.alert-field-error').textContent = error;
          M.haptic('error');
          return false;
        }
        onJump(target);
        return true;
      } },
    ],
  });

  /**
   * 一排会换行的条目增减时的过渡：去掉的原地淡出，新加的淡入，留下的滑到新位置，容器高度跟着变。
   * 连着点时从此刻看到的位置接着走。
   * @param {HTMLElement} box 容器，条目带 data-key
   * @param {string} html 增减以后的内容
   * @param {() => void} [onFrame] 高度变化的每一帧调用
   */
  UI.reflow = (box, html, onFrame = () => {}) => {
    const scale = AW.Device.scale;
    const keyed = () => [...box.querySelectorAll('[data-key]')];
    const before = new Map(keyed().map((item) => [item.dataset.key, { item, rect: item.getBoundingClientRect() }]));
    const origin = box.getBoundingClientRect();
    const from = box.offsetHeight;
    box.style.height = '';
    box.innerHTML = html;
    const to = box.offsetHeight;
    const moves = keyed().map((item) => {
      const old = before.get(item.dataset.key);
      before.delete(item.dataset.key);
      const rect = item.getBoundingClientRect();
      return { item, isNew: !old, dx: old ? (old.rect.left - rect.left) / scale : 0, dy: old ? (old.rect.top - rect.top) / scale : 0 };
    });
    const leaving = [...before.values()].map(({ item, rect }) => {
      item.removeAttribute('data-key');
      Object.assign(item.style, { position: 'absolute', left: `${(rect.left - origin.left) / scale}px`, top: `${(rect.top - origin.top) / scale}px`, margin: '0', transform: '', pointerEvents: 'none' });
      (box.firstElementChild || box).append(item);
      return item;
    });
    const draw = (t) => {
      box.style.height = `${M.lerp(from, to, t).toFixed(1)}px`;
      for (const { item, isNew, dx, dy } of moves) {
        item.style.transform = t === 1 ? '' : `translate3d(${(dx * (1 - t)).toFixed(1)}px,${(dy * (1 - t)).toFixed(1)}px,0)`;
        item.style.opacity = isNew ? M.clamp(t, 0, 1) : '';
      }
      for (const item of leaving) item.style.opacity = M.clamp(1 - t * 2, 0, 1);
      onFrame();
    };
    box._reflow ??= new M.Spring({ ...M.SPRINGS.layout, precision: 0.004 });
    box._reflow.onUpdate = draw;
    box._reflow.set(0);
    box._reflow.to(1, { onRest: () => {
      leaving.forEach((item) => item.remove());
      box.style.height = '';
      onFrame();
    } });
  };

  /** 换了一批内容后让列表整块入场 */
  UI.enterList = (list, motion) => {
    const dx = M.reduced() ? 0 : motion === 'right' ? 20 : motion === 'left' ? -20 : 0;
    const spring = list._enter ||= new M.Spring({ value: 0, ...M.SPRINGS.fade, precision: 0.004, onUpdate: (progress) => {
      list.style.opacity = progress.toFixed(3);
      list.style.transform = list._enterDx ? `translate3d(${(list._enterDx * (1 - progress)).toFixed(1)}px,0,0)` : '';
    } });
    spring.allowInReducedMotion = true;
    list._enterDx = dx;
    spring.set(spring.running ? spring.value : 0);
    spring.to(1, { ...(dx ? M.SPRINGS.layout : M.SPRINGS.fade), onRest: () => { list.style.opacity = ''; list.style.transform = ''; } });
  };

  /**
   * 联网页面下拉刷新封装。
   * @param {object} page 页面对象
   * @param {object} [options] scroller / body / inset / tail / light / enabled / refresh / redraw / enter
   */
  UI.bindRefresh = (page, {
    scroller = page.el.querySelector('.scroller'), body = '', inset, tail, light, enabled = () => true, refresh = () => {},
    redraw = () => AW.Nav.render(page),
    enter = () => (body ? page.el.querySelectorAll(body) : [page.el.querySelector('.scroll-content')]).forEach((list) => UI.enterList(list, 'fade')),
  } = {}) => {
    const navbar = page.el.querySelector('.navbar');
    AW.Scroll.bindPullRefresh(scroller, {
      body,
      tail,
      light,
      inset: inset || (() => (navbar ? navbar.offsetHeight : scroller.firstElementChild.offsetTop)),
      enabled: () => AW.S.netSim !== 'loading' && enabled(),
      onRefresh: (finish) => setTimeout(() => finish(() => {
        if (!page.el.isConnected) return;
        refresh();
        if (AW.S.netSim === 'error') AW.setS({ netSim: 'ok' });
        redraw();
        enter();
      }), AW.simDelay('request')),
    });
  };

  /** 横向滚动区的边缘渐隐 */
  UI.bindEdgeFades = (element) => {
    const update = () => {
      const max = element.scrollWidth - element.clientWidth;
      element.classList.toggle('edge-fade-start', element.scrollLeft > 1);
      element.classList.toggle('edge-fade-end', element.scrollLeft < max - 1);
    };
    element.addEventListener('scroll', update, { passive: true });
    update();
    return update;
  };

  /** 行内搜索框（已下载、历史共用） */
  UI.inlineSearchHtml = (state, placeholder) => (state.searching
    ? `<div class="inline-search"><label class="field">${icon('magnifying-glass')}<input data-inline-search enterkeyhint="search" placeholder="${esc(placeholder)}" value="${esc(state.query)}"></label></div>`
    : '');
  UI.toggleInlineSearch = (page) => {
    const state = page.state;
    if (state.searching) {
      state.searching = false;
      const clear = () => { state.query = ''; AW.Nav.render(page); };
      const box = page.el.querySelector('.inline-search');
      if (box) UI.springHeight(box, false, { onRest: clear }); else clear();
      return;
    }
    state.searching = true;
    AW.Nav.render(page);
    const box = page.el.querySelector('.inline-search');
    box.querySelector('input').focus({ preventScroll: true });
    UI.springHeight(box, true, { from: 0 });
  };
  /** 行内搜索开着时，返回先关掉搜索；给页面定义的 ownBack 用，没开时是 null */
  UI.inlineSearchBack = (page) => (page.state.searching ? () => UI.toggleInlineSearch(page) : null);
  UI.bindInlineSearch = (page) => {
    const input = page.el.querySelector('[data-inline-search]');
    if (!input) return;
    input.addEventListener('input', () => {
      page.state.query = input.value;
      const caret = input.selectionStart;
      AW.Nav.render(page);
      const fresh = page.el.querySelector('[data-inline-search]');
      fresh.focus({ preventScroll: true });
      fresh.setSelectionRange(caret, caret);
    });
  };

  /** M3 复选框切换弹性反馈 */
  UI.setCheck = (check, on) => {
    check.classList.toggle('on', on);
    M.haptic('select');
    if (M.reduced()) return;
    new M.Spring({ value: 0.8, ...M.SPRINGS.control, precision: 0.002, onUpdate: (value) => { check.style.scale = value === 1 ? '' : value.toFixed(3); } }).to(1);
  };

  /** 高度弹簧：连续展开或收起区块 */
  UI.springHeight = (element, open, { from, onRest } = {}) => {
    const start = from ?? element.getBoundingClientRect().height / AW.Device.scale;
    element.style.height = 'auto';
    element.style.paddingTop = '';
    element.style.paddingBottom = '';
    const full = element.offsetHeight;
    const style = getComputedStyle(element);
    const padTop = parseFloat(style.paddingTop);
    const padBottom = parseFloat(style.paddingBottom);
    element.style.overflow = 'hidden';
    const apply = (value) => {
      const progress = M.clamp(value / Math.max(1, full), 0, 1);
      element.style.height = `${Math.max(0, value)}px`;
      element.style.paddingTop = `${padTop * progress}px`;
      element.style.paddingBottom = `${padBottom * progress}px`;
      element.style.opacity = progress.toFixed(3);
    };
    apply(start);
    const spring = (element._heightSpring ??= new M.Spring({ value: start, ...M.SPRINGS.layout, precision: 0.5 }));
    if (!spring.running) { spring.value = start; spring.velocity = 0; }
    spring.onUpdate = apply;
    spring.to(open ? full : 0, { onRest: () => {
      if (open) ['height', 'overflow', 'paddingTop', 'paddingBottom', 'opacity'].forEach((key) => { element.style[key] = ''; });
      onRest && onRest();
    } });
  };

  /** 收起并删掉一组元素，全部删完后调用 done */
  UI.collapseRemove = (elements, done) => {
    let pending = elements.length;
    if (!pending) { done && done(); return; }
    elements.forEach((element) => UI.springHeight(element, false, { onRest: () => {
      element.remove();
      if (--pending === 0 && done) done();
    } }));
  };

  // ================= 浮层 =================
  const overlayStack = [];
  const layer = () => document.getElementById('overlays');

  UI.hasOverlay = () => overlayStack.length > 0;
  UI.closeTop = () => {
    const top = overlayStack[overlayStack.length - 1];
    if (!top) return false;
    top.close();
    return true;
  };
  UI.closeAll = () => {
    while (overlayStack.length) overlayStack.pop().destroy();
    if (UI.snackEntry) UI.snackEntry.destroy();
  };
  const register = (entry) => { overlayStack.push(entry); return entry; };
  /** 浮层开始关闭（或直接销毁）时移出栈；里面正在输入的话同时收起键盘，不等浮层退场 */
  const unregister = (entry) => {
    const index = overlayStack.indexOf(entry);
    if (index >= 0) overlayStack.splice(index, 1);
    if (entry.el && entry.el.contains(document.activeElement)) document.activeElement.blur();
  };
  /** 自建的浮层（如评论图片预览）登记进返回栈，系统返回时先关它；entry 需要 close() 与 destroy() */
  UI.registerExternal = register;
  UI.closeExternal = unregister;

  const createOverlay = (className, html) => {
    const element = document.createElement('div');
    element.className = `ov ${className}`;
    element.innerHTML = html;
    layer().append(element);
    return element;
  };

  /**
   * M3 ModalBottomSheet / Full-Screen Dialog：
   * 底层页面保持静止（无底层推远缩放），只显示 .scrim 暗幕与弹簧滑入；底部抽屉和全屏表单都能跟手下拉关闭。
   * @param {object} options title / headLeft / headRight / body / foot / onMount / onClose / form / className
   * @returns {{el: HTMLElement, close: Function}} 句柄
   */
  UI.sheet = ({ title = '', headRight = '', headLeft = '', body = '', foot = '', onMount, onClose, form = false, className = '' } = {}) => {
    const head = form
      ? `<div class="form-head">${headLeft}<div class="t-headline ellipsis">${esc(title)}</div>${headRight}</div>`
      : title || headRight
        ? `<div class="sheet-head"><div class="t-headline">${esc(title)}</div>${headRight}</div>`
        : '';
    const element = createOverlay('ov-sheet', `<div class="scrim"></div>
      <div class="sheet ${form ? 'form-sheet' : ''} ${className}" role="dialog" aria-label="${esc(title)}">
        ${form ? '' : '<div class="grabber-zone"><div class="grabber"></div></div>'}
        ${head}
        <div class="sheet-body"><div class="sheet-body-content">${body}</div></div>
        ${foot ? `<div class="sheet-foot">${foot}</div>` : ''}
      </div>`);
    const sheet = element.querySelector('.sheet');
    const scrim = element.querySelector('.scrim');
    const bodyEl = element.querySelector('.sheet-body');
    let closing = false;
    const height = () => sheet.offsetHeight || SCREEN_H;
    const apply = (y) => {
      const progress = M.clamp(1 - y / height(), 0, 1);
      if (M.reduced()) {
        sheet.style.transform = y < 0 ? `translate3d(0,${y}px,0)` : '';
        sheet.style.opacity = progress.toFixed(3);
      } else {
        sheet.style.transform = `translate3d(0,${y}px,0)`;
      }
      scrim.style.opacity = progress.toFixed(3);
      // 全屏表单离开屏幕顶边时，上沿两角随拉开的距离变圆，贴回顶边时恢复直角
      if (form) sheet.style.setProperty('--lift', M.clamp(y / 56, 0, 1).toFixed(3));
    };
    const spring = new M.Spring({ value: SCREEN_H, ...M.SPRINGS.sheet, precision: 0.3, onUpdate: apply });
    spring.allowInReducedMotion = true;
    const destroy = () => {
      unregister(entry);
      element.remove();
    };
    const close = (velocity = 0) => {
      if (closing) return;
      closing = true;
      unregister(entry);
      element.style.pointerEvents = 'none';
      onClose && onClose();
      spring.to(height() + 24, { velocity, onRest: destroy });
    };
    const entry = register({ kind: 'sheet', close: () => close(), destroy, el: element });
    scrim.addEventListener('click', () => close());
    sheet.sheetCtl = {
      candidate: (target) => {
        const handleArea = target.closest('.grabber-zone, .sheet-head, .form-head, .sheet-foot');
        const inBody = target.closest('.sheet-body');
        if (!handleArea && !inBody) return null;
        let start = 0;
        return {
          axis: 'y',
          accepts: (dx, dy) => (handleArea ? true : bodyEl.scrollTop <= 0 && dy > 0),
          start: () => { spring.stop(); start = spring.value; },
          move: (dx, dy) => {
            let y = start + dy;
            // 全屏表单已经贴着屏幕顶边，不能再往上拉
            if (y < 0) y = form ? 0 : -M.rubberband(-y, SCREEN_H, 0.3);
            spring.set(y);
          },
          end: (vx, vy) => {
            const projected = spring.value + M.project(vy);
            if (projected > height() * 0.45) close(vy);
            else spring.to(0, { velocity: vy, damping: M.releaseDamping(vy) });
          },
          cancel: () => spring.to(0),
        };
      },
    };
    apply(height());
    spring.value = height();
    requestAnimationFrame(() => spring.to(0));
    const api = { el: sheet, close: () => close() };
    onMount && onMount(sheet, api);
    return api;
  };

  /** M3 Full-Screen Dialog：左上关闭图标按钮 + 左对齐标题 + 右上确认按钮 */
  UI.formSheet = ({ title, confirmLabel = '完成', body, onConfirm, onMount, canConfirm = true }) => {
    const api = UI.sheet({
      form: true,
      title,
      headLeft: `<button class="nav-btn" data-form="cancel" aria-label="关闭">${icon('x')}</button>`,
      headRight: `<button class="nav-btn text confirm" data-form="confirm" ${canConfirm ? '' : 'disabled'}>${esc(confirmLabel)}</button>`,
      body,
      onMount: (sheet, handle) => {
        sheet.querySelector('[data-form="cancel"]').addEventListener('click', () => handle.close());
        sheet.querySelector('[data-form="confirm"]').addEventListener('click', () => {
          if (onConfirm && onConfirm(sheet) === false) return;
          handle.close();
        });
        onMount && onMount(sheet, handle);
      },
    });
    return api;
  };

  /**
   * M3 AlertDialog：28px 圆角、左对齐标题与正文、右下角右对齐 TextButton；
   * 弹出从 0.90 缩放至 1.0 并淡入，关闭反向微缩淡出。
   * @param {object} options title / message / item / field / check / body / actions / stacked / onMount
   */
  UI.alert = ({ title, message = '', item, field, check, body = '', actions = [], stacked = false, onMount } = {}) => {
    const itemHtml = item
      ? `<div class="alert-item"><div class="thumb">${item.thumb || UI.coverArt(item.art)}</div><div style="min-width:0"><div class="t-footnote semibold clamp2">${esc(item.title)}</div>${item.sub ? `<div class="t-caption c2">${esc(item.sub)}</div>` : ''}</div></div>`
      : '';
    const bodyHtml = body ? `<div class="alert-scroll"><div class="alert-scroll-content">${body}</div></div>` : '';
    const fieldHtml = field ? `<div class="alert-field"><textarea enterkeyhint="done" placeholder="${esc(field.placeholder || '')}"${field.numeric ? ' inputmode="numeric" rows="1"' : ''}>${esc(field.value || '')}</textarea><div class="alert-field-error t-footnote" role="alert"></div></div>` : '';
    const checkHtml = check ? `<div class="alert-check" data-alert-check><span class="check${check.on ? ' on' : ''}">${icon('check', 'bold')}</span><span>${esc(check.label)}</span></div>` : '';
    const element = createOverlay('ov-alert', `<div class="scrim"></div>
      <div class="alert" role="alertdialog" aria-label="${esc(title)}">
        <div class="alert-body">
          <div class="alert-title">${esc(title)}</div>
          ${message ? `<div class="alert-msg">${message}</div>` : ''}
          ${bodyHtml}${itemHtml}${fieldHtml}${checkHtml}
        </div>
        <div class="alert-actions${stacked || actions.length > 2 ? ' stacked' : ''}">
          ${actions.map((action, i) => `<button data-alert-action="${i}" class="${action.role === 'destructive' ? 'destructive' : ''} ${action.preferred ? 'preferred' : ''}">${esc(action.label)}</button>`).join('')}
        </div>
      </div>`);
    const box = element.querySelector('.alert');
    const scrim = element.querySelector('.scrim');
    const apply = (progress) => {
      const clamped = M.clamp(progress, 0, 1);
      const scale = M.reduced() ? 1 : 0.9 + 0.1 * clamped;
      box.style.transform = `translate(-50%,-50%) scale(${scale.toFixed(4)})`;
      box.style.opacity = clamped.toFixed(3);
      scrim.style.opacity = clamped.toFixed(3);
    };
    const spring = new M.Spring({ value: 0, ...M.SPRINGS.popup, precision: 0.003, onUpdate: apply });
    spring.allowInReducedMotion = true;
    apply(0);
    const destroy = () => { unregister(entry); element.remove(); };
    const close = () => {
      unregister(entry);
      element.style.pointerEvents = 'none';
      spring.to(0, { ...M.SPRINGS.popupOut, onRest: destroy });
    };
    const entry = register({ kind: 'alert', close, destroy, el: element });
    if (check) {
      element.querySelector('[data-alert-check]').addEventListener('click', (event) => {
        const checkBox = event.currentTarget.querySelector('.check');
        UI.setCheck(checkBox, !checkBox.classList.contains('on'));
      });
    }
    element.querySelectorAll('[data-alert-action]').forEach((button) => {
      button.addEventListener('click', () => {
        const action = actions[Number(button.dataset.alertAction)];
        if (action.handler && action.handler(box) === false) return;
        close();
      });
    });
    requestAnimationFrame(() => spring.to(1));
    const textarea = element.querySelector('textarea');
    if (textarea) {
      textarea.addEventListener('keydown', (event) => {
        if (event.key !== 'Enter' || event.shiftKey || event.isComposing) return;
        event.preventDefault();
        (element.querySelector('[data-alert-action].preferred') || element.querySelector('[data-alert-action]:last-child')).click();
      });
      textarea.addEventListener('input', () => { box.querySelector('.alert-field-error').textContent = ''; });
      textarea.focus({ preventScroll: true });
    }
    onMount && onMount(box);
    return { el: box, close };
  };

  /**
   * M3 DropdownMenu：选中项带 .is-selected（secondary-container 高亮），左侧功能图标、右侧选中勾号；
   * 支持按住滑选、松手触发。
   * @param {HTMLElement} anchor 触发元素
   * @param {Array<{label, icon, checked, destructive, disabled, handler, separator}>} items 菜单项
   */
  UI.menu = (anchor, items, { title = '', dark = false } = {}) => {
    const container = layer();
    const screenRect = container.getBoundingClientRect();
    const boundsW = container.offsetWidth;
    const boundsH = container.offsetHeight;
    const rect = anchor.getBoundingClientRect();
    const scale = AW.Device.scale;
    const anchorBox = {
      left: (rect.left - screenRect.left) / scale,
      right: (rect.right - screenRect.left) / scale,
      top: (rect.top - screenRect.top) / scale,
      bottom: (rect.bottom - screenRect.top) / scale,
    };
    const isSelected = (item) => !!(item.checked || item.selected || item.on);
    const hasChecks = items.some((item) => item.checked !== undefined || item.selected !== undefined || item.on !== undefined);
    const element = createOverlay('ov-menu', `<div class="menu" role="menu">
      ${title ? `<div class="menu-title">${esc(title)}</div>` : ''}
      ${items.map((item, i) => {
        if (item.separator) return '<div class="menu-sep"></div>';
        const active = isSelected(item);
        return `
        <button class="menu-item${active ? ' is-on is-selected' : ''}${item.destructive ? ' destructive' : ''}" role="menuitem" data-menu-index="${i}"${item.disabled ? ' disabled' : ''}>
          ${item.icon ? `<span class="mi-icon">${icon(item.icon)}</span>` : ''}
          <span class="mi-label">${esc(item.label)}</span>
          ${hasChecks ? `<span class="mi-check">${active ? icon('check', 'bold') : ''}</span>` : ''}
        </button>`;
      }).join('')}
    </div>`);
    // 播放器上的菜单压在画面上，浅色主题也用深色的
    if (dark) element.classList.add('theme-dark', ...(AW.S.wallpaperColor ? ['wallpaper-color'] : []));
    const menu = element.querySelector('.menu');
    const width = menu.offsetWidth;
    const height = menu.offsetHeight;
    const alignRight = anchorBox.left + (anchorBox.right - anchorBox.left) / 2 > boundsW / 2;
    let left = alignRight ? anchorBox.right - width : anchorBox.left;
    left = M.clamp(left, 10, boundsW - width - 10);
    const below = anchorBox.bottom + 6 + height < boundsH - 30;
    const top = below ? anchorBox.bottom + 6 : Math.max(40, anchorBox.top - 6 - height);
    menu.style.left = `${left}px`;
    menu.style.top = `${top}px`;
    const originX = M.clamp((anchorBox.left + anchorBox.right) / 2 - left, 0, width);
    menu.style.transformOrigin = `${originX}px ${below ? 0 : height}px`;
    const apply = (progress) => {
      const clamped = M.clamp(progress, 0, 1);
      const scale2 = M.reduced() ? 1 : 0.84 + 0.16 * clamped;
      menu.style.transform = `scale(${scale2.toFixed(4)})`;
      menu.style.opacity = M.clamp(clamped * 1.4, 0, 1).toFixed(3);
    };
    const spring = new M.Spring({ value: 0, ...M.SPRINGS.popup, precision: 0.003, onUpdate: apply });
    spring.allowInReducedMotion = true;
    apply(0);
    const destroy = () => { unregister(entry); element.remove(); };
    const close = () => {
      unregister(entry);
      element.style.pointerEvents = 'none';
      spring.to(0, { ...M.SPRINGS.popupOut, onRest: destroy });
    };
    const entry = register({ kind: 'menu', close, destroy, el: element });
    const run = (index) => {
      const item = items[index];
      close();
      if (item && item.handler) setTimeout(() => item.handler(), 0);
    };
    let pressing = false;
    const hotAt = (event) => {
      const hit = document.elementFromPoint(event.clientX, event.clientY);
      const button = hit && hit.closest('.menu-item:not(:disabled)');
      menu.querySelectorAll('.menu-item').forEach((item) => item.classList.toggle('hot', item === button));
      return button;
    };
    element.addEventListener('pointerdown', (event) => {
      event.stopPropagation();
      if (!event.target.closest('.menu')) { close(); return; }
      pressing = true;
      menu.setPointerCapture(event.pointerId);
      hotAt(event);
    });
    menu.addEventListener('pointermove', (event) => { if (pressing) hotAt(event); });
    menu.addEventListener('pointerup', (event) => {
      if (!pressing) return;
      pressing = false;
      const button = hotAt(event);
      if (button) run(Number(button.dataset.menuIndex));
    });
    menu.addEventListener('pointercancel', () => { pressing = false; });
    element.addEventListener('click', (event) => event.stopPropagation());
    requestAnimationFrame(() => spring.to(1));
    return { close };
  };

  /** 提示条停留多久，按内容自动选（两版相同，理由见「和 Material 3 版共用的操作规则」） */
  const SNACK_MS = { oneLine: 3000, twoLines: 3800, action: 4400 };

  /**
   * M3 Snackbar：inverse-surface 实色条；根页面按 64px Flexible NavigationBar 实测高度 + 12px 避让，支持下滑关闭与键盘避让。
   * @param {string} text 提示文本
   * @param {{action?: {label: string, handler?: Function}, iconName?: string}} [options]
   */
  UI.snack = (text, { action, iconName } = {}) => {
    if (UI.snackEntry) UI.snackEntry.close();
    const page = AW.Nav.top();
    const onRoot = AW.Nav.depth() === 0;
    const tabbarEl = onRoot ? document.querySelector('.tabbar') : null;
    const rootBottom = (tabbarEl && tabbarEl.offsetHeight ? tabbarEl.offsetHeight : 76) + 12;
    const bottom = page && page.def.snackBottom ? page.def.snackBottom(page) : onRoot ? rootBottom : 24;
    const element = document.createElement('div');
    element.className = 'snack';
    // 键盘弹出时整体上移一个键盘高度，不被挡住（--ime 见 js/keyboard.js）
    element.style.bottom = `calc(${bottom}px + var(--ime, 0px))`;
    element.innerHTML = `${iconName ? `<span class="snack-icon">${icon(iconName, 'fill')}</span>` : ''}<span class="snack-text">${esc(text)}</span>${action ? `<button>${esc(action.label)}</button>` : ''}`;
    layer().append(element);
    const apply = (y) => {
      const progress = M.clamp(1 - y / 90, 0, 1);
      element.style.transform = M.reduced() ? '' : `translate3d(0,${y}px,0) scale(${0.96 + 0.04 * progress})`;
      element.style.opacity = progress.toFixed(3);
    };
    const spring = new M.Spring({ value: 90, ...M.SPRINGS.popup, precision: 0.2, onUpdate: apply });
    spring.allowInReducedMotion = true;
    apply(90);
    let timer = 0;
    const destroy = () => { clearTimeout(timer); element.remove(); if (UI.snackEntry === entry) UI.snackEntry = null; };
    const close = (velocity = 0) => {
      clearTimeout(timer);
      element.style.pointerEvents = 'none';
      spring.to(110, { velocity, ...M.SPRINGS.popupOut, onRest: destroy });
    };
    const entry = { close, destroy };
    UI.snackEntry = entry;
    const textEl = element.querySelector('.snack-text');
    const lines = Math.round(textEl.offsetHeight / parseFloat(getComputedStyle(textEl).lineHeight));
    const duration = action ? SNACK_MS.action : lines > 1 ? SNACK_MS.twoLines : SNACK_MS.oneLine;
    const arm = () => { clearTimeout(timer); timer = setTimeout(() => close(), duration); };
    if (action) {
      element.querySelector('button').addEventListener('click', (event) => {
        event.stopPropagation();
        close();
        action.handler && action.handler();
      });
    }
    element.addEventListener('pointerdown', (event) => {
      if (event.target.closest('button')) return;
      event.stopPropagation();
      clearTimeout(timer);
      spring.stop();
      element.setPointerCapture(event.pointerId);
      const startY = event.clientY;
      const start = spring.value;
      const tracker = new M.VelocityTracker();
      const onMove = (moveEvent) => {
        const dy = (moveEvent.clientY - startY) / AW.Device.scale;
        tracker.add(0, dy);
        spring.set(dy < 0 ? -M.rubberband(-dy, 200, 0.4) + start : start + dy);
      };
      const onUp = () => {
        element.removeEventListener('pointermove', onMove);
        element.removeEventListener('pointerup', onUp);
        element.removeEventListener('pointercancel', onUp);
        const velocity = tracker.velocity().y;
        if (spring.value + M.project(velocity) > 40) close(velocity);
        else { spring.to(0, { velocity }); arm(); }
      };
      element.addEventListener('pointermove', onMove);
      element.addEventListener('pointerup', onUp);
      element.addEventListener('pointercancel', onUp);
    });
    requestAnimationFrame(() => spring.to(0));
    arm();
    return entry;
  };

  // ================= 通用动作 =================
  AW.defineActions({
    back: () => AW.Nav.back(),
    openVideo: (element) => AW.Nav.push('video', { id: element.dataset.id }),
    'foldText.toggle': (element, event, page) => {
      const fold = element.closest('[data-fold]');
      const states = (page.state.fold ??= {});
      const open = !states[fold.dataset.fold];
      states[fold.dataset.fold] = open;
      const showOpen = () => { fold.classList.add('open'); fold.classList.remove('clamped'); element.textContent = '收起'; };
      const showClosed = () => { fold.classList.remove('open'); fold.classList.add('clamped'); element.textContent = '展开'; };
      const from = fold.offsetHeight;
      fold.style.height = '';
      if (open) showOpen(); else showClosed();
      const to = fold.offsetHeight;
      if (M.reduced() || Math.abs(from - to) < 0.5) { fold.style.overflow = ''; return; }
      showOpen();
      fold.style.overflow = 'hidden';
      fold.style.height = `${from}px`;
      fold._heightSpring ??= new M.Spring({ value: from, ...M.SPRINGS.layout, precision: 0.5, onUpdate: (height) => { fold.style.height = `${height.toFixed(1)}px`; } });
      fold._heightSpring.to(to, { onRest: () => {
        fold.style.height = '';
        fold.style.overflow = '';
        if (!open) showClosed();
      } });
    },
    openImage: (element) => AW.Nav.push('image', { id: element.dataset.id }),
    openUser: (element) => AW.Nav.push('author', { id: element.dataset.id }),
    openSearch: () => AW.Nav.push('search', {}),
    go: (element) => AW.Nav.push(element.dataset.to, element.dataset.params ? JSON.parse(element.dataset.params) : {}),
    toggleFollow: (element) => {
      if (!AW.loggedIn()) { AW.Nav.push('login'); return; }
      const id = element.dataset.id;
      const followed = AW.R.followedUsers.has(id);
      if (followed) AW.R.followedUsers.delete(id); else AW.R.followedUsers.add(id);
      element.classList.toggle('btn-gray', !followed);
      element.classList.toggle('btn-filled', followed);
      element.textContent = followed ? '关注' : '已关注';
      M.haptic();
    },
  });
})();
