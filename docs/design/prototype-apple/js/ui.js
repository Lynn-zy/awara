/* 共用组件片段、交互控件与浮层（抽屉、警告框、菜单、Snackbar、全屏表单） */
(() => {
  const AW = window.AW;
  const M = AW.M;
  const { esc, icon, avatar, user, video } = AW;
  const UI = (AW.UI = {});
  const SCREEN_H = 844;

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

  UI.navbar = ({ title = '', back = true, actions = '', solid = false, leading = '', inlineTitle = false } = {}) => {
    const start = back ? `<button class="nav-btn back" data-act="back" aria-label="返回">${icon('caret-left', 'bold')}</button>` : leading;
    const titleHtml = `<div class="nav-title t-headline ellipsis">${esc(title)}</div>`;
    // 栏内标题分三栏：两侧至少放得下各自的按钮，标题在中间居中，太长就省略，不会压到按钮
    const row = inlineTitle
      ? `<div class="navrow centered"><div class="nav-side">${start}</div>${titleHtml}<div class="nav-side end">${actions}</div></div>`
      : `<div class="navrow">${start}${titleHtml}<span class="nav-spacer"></span>${actions}</div>`;
    return `
    <header class="navbar${solid ? ' solid' : ''}"${inlineTitle ? ' style="--title-o:1"' : ''}>
      <div class="navbar-bg"></div>
      ${row}
    </header>`;
  };

  /** 标准二级页：返回、居中小标题和操作按钮在同一行，内容卷到栏下时材质淡入 */
  /**
   * 二级页骨架：导航栏（大标题）+ 滚动区。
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
   *   everyone 黑名单里的人也照常显示，作者主页和历史用
   */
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

  /**
   * 设置式单元格。act 是点按动作；点按由外层统一接管的（抽屉里的选项）传 tappable；两者都没有就是静态行，按下没有反馈。
   */
  UI.cell = ({ icon: iconName, color, title, sub = '', trail = '', chevron = false, act = '', tappable = false, attrs = '', extra = '', className = '', titleClass = '' }) => `
    <div class="cell${iconName ? ' has-icon' : ''} ${className}" ${act ? `data-act="${act}"` : tappable ? '' : 'data-nopress'} ${attrs}>
      ${iconName ? `<span class="cell-icon" style="background:${color || 'var(--tint)'}">${icon(iconName, 'fill')}</span>` : ''}
      <div class="cell-body"><div class="cell-title ${titleClass}">${title}</div>${sub ? `<div class="cell-sub">${sub}</div>` : ''}${extra}</div>
      ${trail || chevron ? `<div class="cell-trail">${trail}${chevron ? `<span class="chev">${icon('caret-right', 'bold')}</span>` : ''}</div>` : ''}
    </div>`;

  UI.group = (cells, { title = '', footer = '', titleAction = '' } = {}) => `
    ${title ? `<div class="section-title t-footnote c2${titleAction ? ' with-action' : ''}">${title}${titleAction}</div>` : ''}
    <div class="group">${cells}</div>
    ${footer ? `<div class="group-footer t-footnote c2">${footer}</div>` : ''}`;

  UI.switchHtml = (key, on, extraAttrs = '') => `
    <button class="switch" data-switch="${key}" role="switch" aria-checked="${on}" ${extraAttrs}>
      <span class="switch-fill"></span><span class="switch-knob"></span>
    </button>`;

  UI.segHtml = (labels, index = 0, attrs = '', wide = false) => `
    <div class="seg${wide ? ' wide' : ''}" style="--n:${labels.length};--pos:${index}" ${attrs}>
      <span class="seg-thumb"></span>
      ${labels.map((label, i) => `<button class="${i === index ? 'on' : ''}" data-seg-index="${i}">${label}</button>`).join('')}
    </div>`;

  UI.pagerHtml = (pages, index = 0) => `
    <div class="pager"><div class="pager-track">
      ${pages.map((html, i) => `<div class="pager-page${i === index ? ' current' : ''}" style="left:${i * 100}%">${html}</div>`).join('')}
    </div></div>`;

  UI.empty = (iconName, text, button = '') => `<div class="empty">${icon(iconName)}<div class="t-callout">${text}</div>${button}</div>`;

  // ---------- 联网列表的加载中与加载失败（定稿通用规则：加载中用骨架屏，失败显示原因和「重试」） ----------
  // type 是对应真实文字的字号类（t-body、t-footnote 等）：灰条占的行高和那行字一样
  const skLine = (width, type = '') => `<span class="sk-line${type ? ` ${type}` : ''}" style="width:${width}%"></span>`;
  const skAvatar = (size) => `<span class="avatar avatar-${size} skeleton"></span>`;
  const repeat = (count, make) => Array.from({ length: count }, (_, i) => make(i)).join('');
  // 隐藏的真实内容把灰块撑成和真按钮、标签一样大，不用写死尺寸
  const skHidden = (html) => `<span class="sk-hidden">${html}</span>`;
  // 骨架屏沿用真实列表的结构类，尺寸和加载出来的内容一致，内容到了不跳动；inert 让整块不响应输入，按下没有反馈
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
   * 本机数据（已下载、下载任务、历史、黑名单）不经过这里。详情页（视频、作者、图片）也用它出各自的骨架。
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

  // 身份和账号状态徽标：普通用户不显示，未知的身份原样显示，会员另加一个（规则同现有应用 resolveUserRoleBadges）。
  // 译名按官网账号页对各角色的职能说明起（用户 12-18 定），从高到低：管理员（全部功能）、高级版主（编辑页面和规则、可用 PURGE）、
  // 版主（封禁用户、编辑删除内容）、社区助理（看私密视频和管理后台、发警告）；受限是新注册用户的默认状态，封禁只给被封禁的用户
  const ROLE_BADGES = { admin: ['管理员', 'role-admin'], officer: ['高级版主', 'role-moderator'], moderator: ['版主', 'role-moderator'], janitor: ['社区助理', 'role-moderator'], limited: ['受限', ''], restricted: ['封禁', 'role-restricted'] };
  /**
   * 用户名旁边的身份徽标（管理员、版主等）、账号状态徽标（受限、封禁）和会员徽标。
   * @param {string} userId 用户 ID；找不到的用户返回空字符串
   * @param {{withLimited?: boolean}} options withLimited 是否显示「受限」：新用户默认都是受限，只在作者主页显示，列表和评论里不显示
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
   * 绑定开关：点按切换，也可以按住滑块拖动；松手按位置吸附。
   * @param {HTMLElement} root 查找 .switch[data-switch] 的范围
   * @param {(key: string, value: boolean, element: HTMLElement) => void} onChange 落定后的回调
   */
  UI.bindSwitches = (root, onChange) => {
    root.querySelectorAll('.switch[data-switch]').forEach((element) => {
      const knob = element.querySelector('.switch-knob');
      const fill = element.querySelector('.switch-fill');
      const metrics = () => {
        const width = element.offsetWidth;
        const knobSize = element.offsetHeight - 4 * (width / 51);
        return { travel: width - knobSize - 4 * (width / 51), knobSize };
      };
      let on = element.getAttribute('aria-checked') === 'true';
      let stretch = 0;
      const draw = (x) => {
        const { travel, knobSize } = metrics();
        const progress = M.clamp(x / travel, 0, 1);
        element.style.setProperty('--on', progress.toFixed(3));
        fill.style.opacity = progress;
        const extra = stretch * knobSize * 0.24;
        knob.style.width = `${knobSize + extra}px`;
        knob.style.transform = `translate3d(${x - extra * progress}px,0,0)`;
      };
      const position = new M.Spring({ value: 0, ...M.SPRINGS.control, precision: 0.1, onUpdate: draw });
      const stretchSpring = new M.Spring({ value: 0, ...M.SPRINGS.control, precision: 0.005, onUpdate: (value) => { stretch = value; draw(position.value); } });
      requestAnimationFrame(() => position.set(on ? metrics().travel : 0));
      const commit = (value) => {
        const changed = value !== on;
        on = value;
        element.setAttribute('aria-checked', String(on));
        position.to(on ? metrics().travel : 0);
        if (changed) { M.haptic('select'); onChange(element.dataset.switch, on, element); }
      };
      element.switchSet = (value) => { on = value; element.setAttribute('aria-checked', String(on)); position.to(on ? metrics().travel : 0); };
      // 整行都能点；滑块自己管按下和拖动
      const row = element.closest('.cell');
      row.removeAttribute('data-nopress');
      row.addEventListener('click', (event) => { if (!event.target.closest('.switch')) commit(!on); });
      element.addEventListener('pointerdown', (event) => {
        if (event.button !== 0) return;
        event.stopPropagation();
        element.setPointerCapture(event.pointerId);
        stretchSpring.to(1);
        const startX = event.clientX;
        const startPosition = position.value;
        let dragging = false;
        const onMove = (moveEvent) => {
          const dx = (moveEvent.clientX - startX) / AW.Device.scale;
          if (!dragging && Math.abs(dx) > 4) dragging = true;
          if (dragging) position.set(M.clamp(startPosition + dx, 0, metrics().travel));
        };
        const onUp = (upEvent) => {
          element.removeEventListener('pointermove', onMove);
          element.removeEventListener('pointerup', onUp);
          element.removeEventListener('pointercancel', onUp);
          stretchSpring.to(0);
          if (upEvent.type === 'pointercancel') { position.to(on ? metrics().travel : 0); return; }
          commit(dragging ? position.value > metrics().travel / 2 : !on);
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

  /** 把滑块画到 position（浮点格索引），离它最近的那一格算选中 */
  const paintSeg = (element, position) => {
    const buttons = [...element.querySelectorAll('[data-seg-index]')];
    const nearest = M.clamp(Math.round(position), 0, buttons.length - 1);
    element.style.setProperty('--pos', position.toFixed(4));
    buttons.forEach((button, i) => button.classList.toggle('on', i === nearest));
  };

  /**
   * 绑定分段控件：点按切换，按住滑块可以拖动。切换内容的（接分页器）用 UI.linkPager。
   * @param {object} options index 初始选中；onSelect(i) 选中变化时立即调用；
   *   onSettle(i) 滑块到位后调用：会重绘这个控件所在页面的设置写在这里，滑块不会半路被重绘打断
   * @returns {{select: (i: number) => void}} 控制句柄
   */
  UI.bindSeg = (element, { index = 0, onSelect, onSettle } = {}) => {
    let current = index;
    let settled = index;
    let dragging = false;
    // 滑块离目标不到 5% 格宽就算到位，肉眼已经看不出差别
    const settle = () => {
      if (current === settled || Math.abs(spring.value - current) >= 0.05) return;
      settled = current;
      onSettle && onSettle(current);
    };
    const spring = new M.Spring({ value: index, ...M.SPRINGS.control, precision: 0.001, onUpdate: (position) => {
      paintSeg(element, position);
      if (!dragging && current !== settled) AW.Nav.afterPress(settle);
    } });
    const select = (target, velocity = 0) => {
      dragging = false;
      if (target !== current) {
        current = target;
        M.haptic('tick');
        onSelect && onSelect(target);
      }
      spring.to(target, { velocity });
    };
    element.addEventListener('click', (event) => {
      const button = event.target.closest('[data-seg-index]');
      if (!button) return;
      event.stopPropagation();
      select(Number(button.dataset.segIndex));
    });
    bindThumbDrag(element, {
      index: () => current,
      position: () => spring.value,
      onDrag: (position) => { dragging = true; spring.set(position); },
      onDrop: select,
    });
    paintSeg(element, index);
    return { select };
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

  /** 分段控件当标签页用：滑块由分页器的进度驱动，左右滑内容、点标签、拖滑块是同一件事 */
  UI.linkPager = (page, pagerEl, segEl, { index = 0, onChange, onProgress } = {}) => {
    const pager = new AW.Pager(pagerEl, {
      index,
      onProgress: (progress) => {
        paintSeg(segEl, progress);
        onProgress && onProgress(progress);
      },
      onChange: (i) => {
        pagerEl.querySelectorAll('.pager-page').forEach((pageEl, j) => pageEl.classList.toggle('current', j === i));
        onChange && onChange(i);
      },
    });
    bindPagerTabs(segEl, pager);
    return pager;
  };

  /** 放在滚动容器里的分页（各页高度不同）：分页器高度随翻页进度在两页高度之间连续插值 */
  UI.linkFlowPager = (page, pagerEl, segEl, { index = 0, onChange, onProgress } = {}) => {
    pagerEl.classList.add('flow');
    const pageEls = [...pagerEl.querySelectorAll('.pager-page')];
    const size = (progress) => {
      const heights = pageEls.map((element) => element.offsetHeight);
      const low = M.clamp(Math.floor(progress), 0, heights.length - 1);
      const high = M.clamp(Math.ceil(progress), 0, heights.length - 1);
      pagerEl.style.height = `${M.lerp(heights[low], heights[high], M.clamp(progress - Math.floor(progress), 0, 1))}px`;
    };
    const pager = UI.linkPager(page, pagerEl, segEl, { index, onChange, onProgress: (progress) => { size(progress); onProgress && onProgress(progress); } });
    pager.resize = () => size(pager.progress);
    // 页内展开回复、删除评论等会改变高度
    const observer = new ResizeObserver(() => pager.resize());
    pageEls.forEach((element) => observer.observe(element));
    page.cleanup.push(() => observer.disconnect());
    requestAnimationFrame(pager.resize);
    return pager;
  };

  /** 左滑操作：露出右侧按钮，滑过大半直接执行（与 iOS 列表一致），两端有阻尼 */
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
        // 点按紧跟着 pointerup 在同一轮事件里派发，下一轮就撤掉，免得吞掉之后的点按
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
   * 两种抬起方式：没有把手时长按 500ms 抬起（iOS「提醒事项」式）；有把手时按住把手立即抬起（编辑式排序）。
   * 行之间不能有间距（按行高算让位距离）。
   * @param {HTMLElement} list 行的直接父元素
   * @param {string} itemSelector 可以拖动的行
   * @param {(rows: HTMLElement[]) => void} onDrop 落定后调用，参数是新顺序的行（位置没变也调用）；
   *   调用时各行还停在落定后的位置（位移之后才清），可以在里面重画或调换节点
   * @param {{handle?: string}} options handle 把手的选择器；把手要带 data-nopress，按住时整行不出按压高亮
   * @returns {() => boolean} 是否正在拖动；拖动期间调用方要推迟整页重绘
   */
  UI.bindDragReorder = (list, itemSelector, onDrop, { handle } = {}) => {
    const scroller = list.closest('.scroller');
    const navbar = list.closest('.layer')?.querySelector('.navbar');
    let drag = null;
    // 按下时的指针位置：拖动时行和手指保持按下时的相对位置，不扣仲裁器认领前的那几像素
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
    // 跟手：位置 = 手指从按下起的位移 + 自动滚动的距离；抬起行的中线越过几行的中线，就排到第几位，其余行让位
    const follow = () => {
      drag.y = (drag.clientY - drag.downY) / AW.Device.scale + scroller.scrollTop - drag.scrollTop0;
      paint(drag);
      const center = drag.tops[drag.from] + drag.heights[drag.from] / 2 + drag.y;
      const to = drag.rows.filter((row, i) => i !== drag.from && drag.tops[i] + drag.heights[i] / 2 < center).length;
      if (to === drag.to) return;
      drag.to = to;
      M.haptic('tick');
      const height = drag.heights[drag.from];
      drag.rows.forEach((row, i) => {
        if (i === drag.from) return;
        const down = to < drag.from && i >= to && i < drag.from;
        const up = to > drag.from && i > drag.from && i <= to;
        drag.springs[i].to(down ? height : up ? -height : 0);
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
      // 把手在行里面：松手后的那次点按不能打开这一行
      if (handle) AW.Nav.suppressNextClick();
      const { from, to, heights } = state;
      const target = to > from ? heights.slice(from + 1, to + 1).reduce((sum, h) => sum + h, 0) : -heights.slice(to, from).reduce((sum, h) => sum + h, 0);
      state.lift.to(0);
      const settle = new M.Spring({ value: state.y, ...M.SPRINGS.layout, precision: 0.3, onUpdate: (y) => { state.y = y; paint(state); } });
      settle.to(target, { onRest: () => {
        state.lift.stop();
        state.springs.forEach((spring) => spring && spring.stop());
        const order = state.rows.filter((row, i) => i !== from);
        order.splice(to, 0, state.row);
        drag = null;
        // 先通知、后清位移：调用方重画时量到的是落定后的位置，不会以为这些行又移动了一次而重播动画
        onDrop(order);
        state.rows.forEach((row) => { row.style.transform = ''; });
        state.row.classList.remove('is-lifted');
      } });
    };
    const lift = (row) => {
      const rows = [...list.children].filter((element) => element.matches(itemSelector));
      if (drag || rows.length < 2) return;
      const state = {
        row, rows, from: rows.indexOf(row), y: 0, downY, clientY: downY, moved: false, dropping: false,
        tops: rows.map((element) => element.offsetTop),
        heights: rows.map((element) => element.offsetHeight),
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
      // 捕获阶段读指针位置，比仲裁器的移动回调先拿到；抬起后没拖就松手：原地放下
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
    // 抬起后的拖动排在列表滚动前面认领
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
   * 回顶按钮：当前那个滚动容器往下滚过 600px 后在右下角浮现（从 0.9 倍放大并淡入），回到上面就收起。
   * 所有作品列表、评论共用。
   * @param {HTMLElement} button 回顶按钮
   * @param {HTMLElement[]} scrollers 页面里的滚动容器
   * @param {() => ?HTMLElement} current 当前那一页的滚动容器
   * @returns {() => void} 切页、切标签后调用，重新判断要不要显示
   */
  UI.bindTopFloat = (button, scrollers, current) => {
    const spring = new M.Spring({ value: 0, ...M.SPRINGS.popup, precision: 0.004, onUpdate: (value) => {
      // 显隐由弹簧逐帧驱动，期间关掉按压反馈的 CSS 过渡；完全出现后交还给 CSS，按下才有缩小反馈
      const shown = value >= 1;
      button.style.transition = shown ? '' : 'none';
      button.style.opacity = value.toFixed(3);
      button.style.transform = shown || M.reduced() ? '' : `scale(${0.9 + 0.1 * value})`;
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
   * 分页模式的浮动页码条「↑ | ‹ 2 / 48 ›」：回顶、翻页，点页码跳到指定页。所有分页列表共用；
   * 只有一页时不放它，换成回顶按钮（见 UI.bindListDock）。
   * @param {number} pageNo 当前页
   * @param {number} pages 总页数
   * @param {string} act 动作名前缀：按钮依次是 `${act}.top`、`${act}.prev`、`${act}.jump`、`${act}.next`，行为见 UI.definePageFloatActions
   * @param {string} attrs 附加在四个按钮上的属性（比如评论的 data-key）
   * @returns {string} 页码条 HTML（不含外层的 float-dock）
   */
  UI.pageFloatHtml = (pageNo, pages, act, attrs = '') => `
    <div class="page-float float-glass">
      <button class="pf-btn" data-act="${act}.top" ${attrs} aria-label="回到顶部">${icon('arrow-line-up', 'bold')}</button>
      <span class="pf-sep"></span>
      <button class="pf-btn" data-act="${act}.prev" ${attrs} aria-label="上一页" ${pageNo <= 1 ? 'disabled' : ''}>${icon('caret-left', 'bold')}</button>
      <button class="pf-num num" data-act="${act}.jump" ${attrs} aria-label="跳转到指定页"><b>${pageNo}</b><span class="pf-total"><span> / ${pages}</span><i class="spinner"></i></span></button>
      <button class="pf-btn" data-act="${act}.next" ${attrs} aria-label="下一页" ${pageNo >= pages ? 'disabled' : ''}>${icon('caret-right', 'bold')}</button>
    </div>`;

  /**
   * 列表右下角的浮动区（所有分页作品列表共用）：分页模式、不止一页、数据到了时放页码条（自带回顶），
   * 其余情况放滚过一屏才浮现的回顶按钮。
   * @param {HTMLElement} dock 空的 float-dock
   * @param {object} options
   *   act 回顶按钮的动作名前缀；scrollers 页面里的滚动容器；current() 当前那一页的滚动容器；
   *   pageState() 当前那份列表 { pageNo, pages, act?, attrs? }（act、attrs 给页码条用，默认同回顶），没有分页时返回 null
   * @returns {(animate?: boolean) => void} 切标签、切类型、重画列表后调用，重新决定放哪个；animate 时页码条淡入。
   *   它的 updateTop() 只重新判断回顶按钮（同一份列表换了滚动容器时用）
   */
  UI.bindListDock = (dock, { act, scrollers, current, pageState }) => {
    dock.innerHTML = `<button class="top-float float-glass" data-act="${act}.top" aria-label="回到顶部">${icon('arrow-line-up', 'bold')}</button>`;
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
  /** 页码条显示 shownPage：加载中只把「/ 总页数」换成转圈，页码和按钮不动；两端的箭头按目标页禁用 */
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
   * 翻页请求（所有分页列表共用）。点一下页码条马上显示目标页；请求期间还能接着点，目标页累加，只认最后一次请求的结果；
   * 来回点回到当前页就取消请求。旧的一页一直留在屏幕上，最新这次请求超过 300ms 还没回来，页码旁才出现转圈，转圈出现后至少留 400ms。
   * @param {object} paging 这个列表的翻页状态，调用方存在 page.state 里（重绘后接着用）
   * @param {object} options
   *   float 被点的页码条；pageNo 屏幕上这一页的页码；pages 总页数；
   *   step 相对目标页走几页（‹ -1、› +1），to 直接去哪一页（跳页），二选一；
   *   load(target, direction) 数据到了调用：调用方换内容、滚回列表开头、让列表入场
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
    // 转圈按最新这次请求计时；已经转起来的就接着转，不收起再出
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

  /** 换了排序、筛选、内容整批重来时作废正在路上的翻页请求，免得旧请求回来又把页码改掉 */
  UI.cancelTurn = (paging) => {
    if (!paging) return;
    clearTimeout(paging.request);
    clearTimeout(paging.spinnerTimer);
    Object.assign(paging, { target: null, request: null, spinnerTimer: null, spinnerAt: 0, token: (paging.token || 0) + 1 });
  };

  /**
   * 页码条和回顶按钮的动作（回顶、上一页、下一页、跳页），所有分页列表同一套行为。
   * @param {string} act 动作名前缀，和 UI.pageFloatHtml / UI.bindListDock 的 act 一致
   * @param {(element: HTMLElement, page: object) => object} listOf 按被点的按钮找到对应的列表：
   *   { pageNo, pages, paging（翻页状态）, scroller, toTop?（回顶时额外要做的事）, load(target, direction) }
   */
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

  /**
   * 原型里一页显示哪些作品：按页轮换一份候选，模拟翻页、排序换来的新内容。瀑布模式一次 24 个，分页模式一页 12 个。
   * @param {string[]} pool 候选作品（真实作品在前，不够时用站上其他作品补）
   * @param {number} pageNo 页码，从 1 开始
   * @param {number} shift 额外的轮换量（排序、刷新次数）
   * @returns {string[]} 这一页的作品 ID
   */
  UI.pageIds = (pool, pageNo, shift = 0) => {
    const flow = AW.S.feedMode === 'flow';
    const by = shift + (flow ? 0 : (pageNo - 1) * 5);
    return pool.map((_, i) => pool[(i + by) % pool.length]).slice(0, flow ? 24 : 12);
  };

  /**
   * 「跳转到指定页」对话框，只有一个数字输入框。页码不对时提示「无效页码：x」，和应用一致。
   * @param {number} pages 总页数
   * @param {(target: number) => void} onJump 输入合法时调用；目标就是当前页时由调用方忽略
   */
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

  /**
   * 换了一批内容后让列表入场：整块一起动，不逐项错开。翻页、换排序一天要做很多次，规范要求高频界面一个容器只入场一次、不错落。
   * - 'left' / 'right'：翻页，整块从这一侧滑入 20px 并淡入，说明是往前还是往后翻；
   * - 'fade'：没有方向的换批（排序、筛选、切换浏览方式、下拉刷新、搜索），只淡入。
   * 减少动态效果时都只淡入。连续触发时从当前的透明度接着走，不闪。
   * @param {HTMLElement} list 列表那一块（不含工具行）
   * @param {'fade' | 'left' | 'right'} motion 入场方式
   */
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
   * 下拉刷新。接口没有长连接，新数据要刷新才拿得到，所以联网的页面都接它；只有本机数据的页面（历史、已下载、黑名单、设置等）不接。
   * 加载失败时下拉等于重试；骨架屏还在时不能刷。
   * @param {object} page
   * @param {object} [options]
   *   scroller 滚动区，默认页面里的第一个；
   *   body 只让请求回来的列表往下走（CSS 选择器）：顶部有标签栏或工具行的页面给，它们留在原处，圈出现在它们下面；
   *   inset() 整页一起走时圈的上沿，默认是导航栏下沿；light 圈用白色；enabled() 另外的可刷新条件；
   *   tail() 在底部往上拉也能刷新，返回最后一条内容的元素（只有对话用：新消息在末尾）；
   *   refresh() 请求回来时更新数据；redraw() 换上新内容，默认重画这一页；enter() 新内容入场，默认 body（没有就是整页内容）淡入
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
        // 刷新途中页面已经关掉
        if (!page.el.isConnected) return;
        refresh();
        // 失败后重试成功：网络恢复，各页跟着重画
        if (AW.S.netSim === 'error') AW.setS({ netSim: 'ok' });
        redraw();
        enter();
      }), AW.simDelay('request')),
    });
  };

  /**
   * 横向滚动区的边缘渐隐：能往哪边滚，就在哪一边渐隐，提示那边还有内容。
   * @param {HTMLElement} element 横向滚动的容器
   * @returns {() => void} 内容或滚动位置被代码改动后调用，重新判断两侧
   */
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

  /**
   * 行内搜索框（已下载、历史共用）：导航栏的放大镜开合；打开时展开并聚焦，关闭时原路收起，收完再清空关键词。
   * 用 page.state 的 searching、query 两个字段；输入时整页重画并保留光标。
   */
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

  /**
   * 复选圈切换：换状态、轻震一下，圈缩小后用弹簧弹回。播单、用户协议、警告框里的勾选共用。
   * 弹回走独立的 scale 属性，不和 .check 自己的 transform 过渡打架。
   */
  UI.setCheck = (check, on) => {
    check.classList.toggle('on', on);
    M.haptic('select');
    if (M.reduced()) return;
    new M.Spring({ value: 0.8, ...M.SPRINGS.control, precision: 0.002, onUpdate: (value) => { check.style.scale = value === 1 ? '' : value.toFixed(3); } }).to(1);
  };

  /**
   * 高度弹簧：展开或收起区块时从当前高度连续过渡，中途再切换会从当时的高度接着走。
   * 上下内边距跟着高度按比例收放：border-box 的盒子只收高度的话，收到内边距那么高就停住了。
   * @param {HTMLElement} element 要收放的区块
   * @param {boolean} open 展开还是收起
   * @param {object} [options] from 起始高度，刚插入、要从无长出来的区块传 0，默认取当前高度；
   *   onRest 落定后调用，收起后删除这类后续动作接在这里，不靠定时器猜动画多长
   */
  UI.springHeight = (element, open, { from, onRest } = {}) => {
    const start = from ?? element.getBoundingClientRect().height / AW.Device.scale;
    // 量自然尺寸：先撤掉上一次收放留下的内联高度和内边距
    element.style.height = 'auto';
    element.style.paddingTop = '';
    element.style.paddingBottom = '';
    // 不用 scrollHeight：它把按钮外扩的透明可点区域也算进去，展开会多走几像素、落定时再跳回来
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
    // 同一个区块只用一个弹簧：中途反向时带着当时的速度掉头，不先停住再起步
    const spring = (element._heightSpring ??= new M.Spring({ value: start, ...M.SPRINGS.layout, precision: 0.5 }));
    if (!spring.running) { spring.value = start; spring.velocity = 0; }
    spring.onUpdate = apply;
    spring.to(open ? full : 0, { onRest: () => {
      if (open) ['height', 'overflow', 'paddingTop', 'paddingBottom', 'opacity'].forEach((key) => { element.style[key] = ''; });
      onRest && onRest();
    } });
  };

  /**
   * 收起并删掉一组元素（删行、删评论、删已下载）：全部收起、删掉之后调用 done。
   * @param {HTMLElement[]} elements 要删的元素
   * @param {() => void} [done] 全部删完后调用，通常是重画页面
   */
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
  const stackEl = () => document.getElementById('stack');
  const backdropLevels = new Map();

  /** 模态内容把下面的页面推远：缩小、变圆角；多个浮层取最大值 */
  const setBackdrop = (owner, progress) => {
    if (progress <= 0) backdropLevels.delete(owner);
    else backdropLevels.set(owner, progress);
    const level = Math.max(0, ...backdropLevels.values());
    const stack = stackEl();
    document.getElementById('screen').classList.toggle('backdrop-pushed', level > 0.5 && !M.reduced());
    if (!level || M.reduced()) {
      stack.style.transform = '';
      stack.style.borderRadius = '';
      stack.style.overflow = '';
      return;
    }
    stack.style.transform = `translate3d(0,${level * 10}px,0) scale(${1 - level * 0.07})`;
    stack.style.borderRadius = `${level * 26}px`;
    stack.style.overflow = 'hidden';
  };

  UI.hasOverlay = () => overlayStack.length > 0;
  UI.closeTop = () => {
    const top = overlayStack[overlayStack.length - 1];
    if (!top) return false;
    top.close();
    return true;
  };
  UI.closeAll = () => {
    while (overlayStack.length) overlayStack.pop().destroy();
    backdropLevels.clear();
    setBackdrop(null, 0);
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
   * 底部抽屉：拖动条和标题栏可拖，内容滚到顶后继续下拉也可拖；松手按动量投射决定收回还是关闭。
   * @param {object} options title 标题；headRight 标题右侧按钮；body 内容；foot 底部按钮行；
   *   onMount(sheetEl, api) 挂载回调；onClose() 关闭回调；form 为 true 时是全屏表单（iOS 卡片式页面）
   * @returns {{el: HTMLElement, close: Function}} 句柄
   */
  UI.sheet = ({ title = '', headRight = '', headLeft = '', body = '', foot = '', onMount, onClose, form = false, className = '' } = {}) => {
    const head = form
      ? `<div class="form-head">${headLeft}<div class="t-headline">${esc(title)}</div>${headRight}</div>`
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
    const height = () => sheet.offsetHeight;
    const tall = () => form || height() > SCREEN_H * 0.6;
    const apply = (y) => {
      const progress = M.clamp(1 - y / height(), 0, 1);
      if (M.reduced()) {
        sheet.style.transform = y < 0 ? `translate3d(0,${y}px,0)` : '';
        sheet.style.opacity = progress.toFixed(3);
      } else {
        sheet.style.transform = `translate3d(0,${y}px,0)`;
      }
      scrim.style.opacity = progress.toFixed(3);
      setBackdrop(entry, tall() ? progress : 0);
    };
    const spring = new M.Spring({ value: SCREEN_H, ...M.SPRINGS.sheet, precision: 0.3, onUpdate: apply });
    spring.allowInReducedMotion = true;
    const destroy = () => {
      unregister(entry);
      setBackdrop(entry, 0);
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
            if (y < 0) y = -M.rubberband(-y, SCREEN_H, 0.3);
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
    // 先按内容测出高度，再从屏幕下沿弹上来
    apply(height());
    spring.value = height();
    requestAnimationFrame(() => spring.to(0));
    const api = { el: sheet, close: () => close() };
    onMount && onMount(sheet, api);
    return api;
  };

  /** 全屏对话框：iOS 卡片式页面，左「取消」右主操作 */
  UI.formSheet = ({ title, confirmLabel = '完成', body, onConfirm, onMount, canConfirm = true }) => {
    let api;
    api = UI.sheet({
      form: true,
      title,
      headLeft: '<button class="nav-btn text" data-form="cancel">取消</button>',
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
   * 警告框（确认操作）：问句标题、写明后果的说明、可选的作品小封面行；危险操作只用红色文字。
   * @param {object} options title、message、item {art 或 thumb（自定义缩略图 HTML）, title, sub}、field {value, placeholder}、
   *   check {label, on}、body 可滚动的长正文 HTML（如更新内容）、
   *   actions [{label, role: 'cancel'|'destructive'|'default', preferred, handler(alertEl)}]、stacked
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
      const scale = M.reduced() ? 1 : 1.1 - 0.1 * progress;
      box.style.transform = `translate(-50%,-50%) scale(${scale})`;
      box.style.opacity = M.clamp(progress, 0, 1).toFixed(3);
      scrim.style.opacity = M.clamp(progress, 0, 1).toFixed(3);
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
        const box = event.currentTarget.querySelector('.check');
        UI.setCheck(box, !box.classList.contains('on'));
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
      // 回车键等于点首选按钮（「跳转」），和键盘上的「完成」一致；Shift+回车照常换行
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
   * 下拉菜单：从触发按钮的位置长出来，关闭时缩回原处；按住后滑过菜单项、松手即选中。
   * @param {HTMLElement} anchor 触发元素
   * @param {Array<{label, icon, checked, destructive, handler, separator}>} items 菜单项
   */
  UI.menu = (anchor, items, { title = '', dark = false } = {}) => {
    // 以浮层容器为参照：横屏全屏时容器随画面一起转正，坐标依然成立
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
    const hasChecks = items.some((item) => item.checked !== undefined);
    const element = createOverlay('ov-menu', `<div class="menu" role="menu">
      ${title ? `<div class="menu-title">${esc(title)}</div>` : ''}
      ${items.map((item, i) => (item.separator ? '<div class="menu-sep"></div>' : `
        <button class="menu-item${item.destructive ? ' destructive' : ''}" role="menuitem" data-menu-index="${i}"${item.disabled ? ' disabled' : ''}>
          ${hasChecks ? `<span class="mi-check">${item.checked ? icon('check', 'bold') : ''}</span>` : ''}
          <span class="mi-label">${esc(item.label)}</span>
          ${item.icon ? `<span class="mi-icon">${icon(item.icon)}</span>` : ''}
        </button>`)).join('')}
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
      const scale2 = M.reduced() ? 1 : 0.35 + 0.65 * progress;
      menu.style.transform = `scale(${scale2})`;
      menu.style.opacity = M.clamp(progress * 1.4, 0, 1).toFixed(3);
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

  /** 短暂反馈：浮在底部导航之上的玻璃胶囊，最多一个操作，可下滑关掉 */
  UI.snack = (text, { action, iconName } = {}) => {
    if (UI.snackEntry) UI.snackEntry.close();
    const page = AW.Nav.top();
    const onRoot = AW.Nav.depth() === 0;
    const bottom = page && page.def.snackBottom ? page.def.snackBottom(page) : onRoot ? 26 + 64 + 14 : 40;
    const element = document.createElement('div');
    element.className = 'snack float-glass';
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
    // 收放的是整块（正文加按钮）。动画期间一律按展开的样子排、由外层裁掉：
    // 收起时全文留到落定才截成两行，不会先截断再收拢；按钮也一直在正文下面，落定前不换位置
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
