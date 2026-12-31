/* 启动画面、用户协议，以及四个一级页：发现、订阅、库、我的（Material 3） */
(() => {
  const AW = window.AW;
  const M = AW.M;
  const { UI, icon, esc, avatar } = AW;
  const screens = (AW.screens = AW.screens || {});

  /** 应用图标：黑底、白色多边形菱形，内含播放三角 */
  AW.appIcon = (size = 88) => `<svg class="app-icon" width="${size}" height="${size}" viewBox="0 0 100 100" aria-hidden="true">
    <rect width="100" height="100" rx="23" fill="#000"/>
    <path d="M50 16 L82 50 L50 84 L18 50 Z" fill="none" stroke="#fff" stroke-width="6" stroke-linejoin="round"/>
    <path d="M43 38 L62 50 L43 62 Z" fill="#fff"/>
  </svg>`;

  // ================= 启动画面与用户协议 =================
  const Boot = (AW.Boot = { showing: null });
  Boot.blocking = () => Boot.showing !== null;

  const bootLayer = (className, html) => {
    const element = document.createElement('div');
    element.className = `boot-layer ${className}`;
    element.innerHTML = html;
    document.getElementById('screen').append(element);
    return element;
  };

  /** 让应用内容「显现」：从略小、透明长到原大，减少动态效果时只做淡入；onRest 在显现完成后调用 */
  const materializeApp = (onRest) => {
    const stack = document.getElementById('stack');
    const spring = new M.Spring({ value: 0, ...M.SPRINGS.page, precision: 0.002, onUpdate: (value) => {
      stack.style.opacity = value.toFixed(3);
      stack.style.transform = M.reduced() || value >= 1 ? '' : `scale(${0.95 + 0.05 * value})`;
    } });
    spring.allowInReducedMotion = true;
    spring.to(1, { onRest });
  };

  /** 进入应用：内容显现完成后检查有没有未完成的下载任务要问（和应用启动时的 UnfinishedDownloadsDialog 一致） */
  const enterApp = () => materializeApp(() => AW.Tasks.promptUnfinished());

  const dismissLayer = (element, { lift = false } = {}) => {
    // 退场一开始就放行指针：淡出过程中用户已经可以操作下面的应用
    element.style.pointerEvents = 'none';
    const spring = new M.Spring({ value: 1, ...M.SPRINGS.page, precision: 0.003, onUpdate: (value) => {
      element.style.opacity = value.toFixed(3);
      if (!M.reduced()) element.style.transform = lift ? `scale(${1 + (1 - value) * 0.06})` : `scale(${0.94 + 0.06 * value})`;
    }, onRest: () => element.remove() });
    spring.allowInReducedMotion = true;
    spring.to(0);
  };

  const iwaraPolicyLink = (label, url) => `<a class="text-link" href="${url}" draggable="false" data-act="link.open">《${label}》</a>`;
  const EULA_ITEMS = [
    '本软件仅供学习交流使用，不得用于商业用途。',
    '本软件为第三方客户端，与 Iwara 官方无关。',
    '使用本软件请遵守当地法律法规。',
    '本软件不会收集任何用户数据，仅会与 iwara.tv 通信。',
    `使用本软件即表示您同意 Iwara 官方的${iwaraPolicyLink('服务条款', 'https://www.iwara.tv/page/terms-of-service')}与`
      + `${iwaraPolicyLink('隐私政策', 'https://www.iwara.tv/page/privacy-policy')}，`
      + `并在评论、私信等互动中遵守${iwaraPolicyLink('社区规则', 'https://www.iwara.tv/rules')}。`,
  ];

  /**
   * 用户协议条目列表，首次启动页和登录页的协议抽屉共用。
   * @param {boolean} inSheet 放在抽屉里时为 true，加上抽屉的左右边距
   * @returns {string} 列表 HTML
   */
  Boot.eulaListHtml = (inSheet = false) => `<ol class="eula-list${inSheet ? ' in-sheet' : ''}">${EULA_ITEMS.map((text, i) => `<li><span class="eula-num num">${i + 1}</span><span>${text}</span></li>`).join('')}</ol>`;

  Boot.showEula = () => {
    Boot.showing = 'eula';
    const element = bootLayer('eula', `
      <div class="eula-scroll">
        <div class="eula-icon">${AW.appIcon(76)}</div>
        <h1 class="t-title1 t-emph-display">使用 Awara 前请阅读</h1>
        ${Boot.eulaListHtml()}
      </div>
      <div class="eula-foot">
        <button class="eula-check" data-eula="check"><span class="check">${icon('check', 'bold')}</span><span class="t-subhead">我已阅读并同意以上协议</span></button>
        <button class="btn btn-filled btn-large btn-block disabled" data-eula="agree">同意并继续</button>
      </div>`);
    let agreed = false;
    const agreeButton = element.querySelector('[data-eula="agree"]');
    element.querySelector('[data-eula="check"]').addEventListener('click', (event) => {
      agreed = !agreed;
      UI.setCheck(event.currentTarget.querySelector('.check'), agreed);
      agreeButton.classList.toggle('disabled', !agreed);
    });
    agreeButton.addEventListener('click', () => {
      if (!agreed) return;
      AW.setS({ eulaAccepted: true });
      Boot.showing = null;
      dismissLayer(element, { lift: true });
      enterApp();
      AW.Nav.updateChrome();
    });
    document.getElementById('screen').classList.remove('sb-light');
  };

  const splashLayer = () => bootLayer('splash', `<div class="splash-icon">${AW.appIcon(96)}</div>`);

  let bootTimer = 0;
  /** 收起启动流程（控制面板跳到别的页面时）：删掉启动画面和协议页、取消还没走完的计时，应用直接显示 */
  Boot.cancel = () => {
    clearTimeout(bootTimer);
    document.querySelectorAll('.boot-layer').forEach((element) => element.remove());
    Boot.showing = null;
    const stack = document.getElementById('stack');
    stack.style.opacity = '';
    stack.style.transform = '';
  };

  /** 冷启动：系统启动画面期间恢复登录，结束后进入协议页或直接显现应用 */
  Boot.start = ({ forceEula = false } = {}) => {
    Boot.cancel();
    AW.Nav.jump({ tab: 'discover' });
    const stack = document.getElementById('stack');
    stack.style.opacity = 0;
    Boot.showing = 'splash';
    const splash = splashLayer();
    const accountBefore = AW.S.account;
    if (accountBefore === 'ok') AW.S.account = 'recovering';
    bootTimer = setTimeout(() => {
      if (accountBefore === 'ok') AW.S.account = 'ok';
      AW.Nav.refreshAll();
      Boot.showing = null;
      dismissLayer(splash, { lift: true });
      if (forceEula || !AW.S.eulaAccepted) Boot.showEula();
      else enterApp();
    }, 1150);
  };

  /**
   * 用启动画面盖住当前界面（切换界面风格时用）：和冷启动是同一个画面，只是淡入盖上来。
   * @returns {Promise<string>} 盖严之后给出启动画面的底色，交给另一套风格接着演
   */
  Boot.cover = () => new Promise((resolve) => {
    Boot.cancel();
    Boot.showing = 'splash';
    const splash = splashLayer();
    const mark = splash.querySelector('.splash-icon');
    splash.style.opacity = 0;
    const spring = new M.Spring({ value: 0, ...M.SPRINGS.fade, precision: 0.004, onUpdate: (value) => {
      splash.style.opacity = value.toFixed(3);
      if (!M.reduced()) mark.style.transform = `scale(${0.88 + 0.12 * value})`;
    } });
    spring.allowInReducedMotion = true;
    spring.to(1, { onRest: () => resolve(getComputedStyle(splash).backgroundColor) });
  });
  /** 接着另一套风格的启动画面往下演：直接盖严，底色从对方的颜色过渡到自己的 */
  Boot.coverFrom = (color) => {
    Boot.cancel();
    Boot.showing = 'splash';
    const splash = splashLayer();
    splash.animate({ backgroundColor: [color, getComputedStyle(splash).backgroundColor] }, { duration: 200, easing: 'ease' });
  };
  /** 揭开启动画面，露出下面的界面，和冷启动进入应用时一样 */
  Boot.uncover = () => {
    Boot.showing = null;
    dismissLayer(document.querySelector('.boot-layer.splash'), { lift: true });
    materializeApp();
  };

  // ================= 一级页公共部分 =================
  /** 一级页顶栏（不含状态栏）的高度：标签行 52px + 工具行 46px，与 CSS 一致 */
  const TAB_ROW_H = 52;
  const TOOLS_ROW_H = 46;
  const headerRange = () => TAB_ROW_H + TOOLS_ROW_H;
  // 顶栏收起的两段距离：工具行的高度；标签行缩成紧凑标题所需的滚动距离（等于标签行高度）
  const headerRanges = { tools: () => TOOLS_ROW_H, shrink: () => TAB_ROW_H };
  // 适配 M3 Expressive 64px Flexible Navigation Bar，动态读取 --tabbar-h 避免与底栏或浮动页码条重叠
  const navBarHeight = () => {
    const screen = document.getElementById('screen');
    return (screen && parseFloat(getComputedStyle(screen).getPropertyValue('--tabbar-h'))) || 64;
  };
  const SNACK_GAP = 12;
  const PAGE_BAR_OFFSET = 56;
  const rotate = (list, by) => list.map((_, i) => list[(i + by) % list.length]);
  const allImageIds = () => Object.keys(AW.D.images);
  const totalPages = (page) => (page.name === 'discover' ? 48 : AW.R.followedUsers.size ? 12 : 1);

  /**
   * 发现页、订阅页视频和图片两页列表的内容。下拉刷新只换这一层，不重建页面。
   * 原型里翻页、刷新都用轮换模拟新内容：pageNo 是页码，refreshes 是下拉刷新的次数，视频和图片各记各的。
   * @returns {string[]} [视频列表, 图片列表]
   */
  const feedLists = (page) => {
    const [videos, images] = page.state.lists;
    const discover = page.name === 'discover';
    const flow = AW.S.feedMode === 'flow';
    if (!discover && !AW.R.followedUsers.size) {
      const text = '还没有关注任何人<br>关注后，他们的新作品会出现在这里';
      return [UI.remote('works', () => UI.empty('film-strip', text)), UI.remote('masonry', () => UI.empty('images', text))];
    }
    const shiftOf = (list) => (list.refreshes || 0) * 2;
    const source = rotate(discover ? AW.siteVideoIds() : AW.siteVideoIds().filter((id) => AW.R.followedUsers.has(AW.video(id).author)), shiftOf(videos));
    const videoIds = flow ? source : discover ? rotate(source, (videos.pageNo - 1) * 5).slice(0, 16) : rotate(source, (videos.pageNo - 1) * 3);
    const imageIds = discover
      ? rotate(allImageIds(), (images.pageNo - 1) * 2 + shiftOf(images))
      : allImageIds().filter((id) => AW.R.followedUsers.has(AW.D.images[id].author));
    // 按别的方式排序、筛了年份时分不出新旧，不画分隔线
    const dividerOf = (list, after) => ((flow || list.pageNo === 1) && (!discover || (list.sort === '日期' && !list.filter.date))
      ? { after, text: `上次看到这里 · <b>${discover ? '今天 08:12' : '昨天 23:40'}</b>` }
      : null);
    return [
      UI.remote('works', () => UI.works(videoIds, { divider: dividerOf(videos, discover ? 6 : 4) })),
      UI.remote('masonry', () => UI.masonry(imageIds, { divider: dividerOf(images, 2) })),
    ];
  };

  /** 工具行里的排序和筛选，写的是正在看的那个列表的条件 */
  const sortToolsHtml = ({ sort, filter }) => {
    const count = UI.worksFilterCount(filter);
    return `<button class="chip${sort !== '日期' ? ' on is-on' : ''}" data-act="feed.sort">${icon('sort-ascending')}${esc(sort)}</button>
      <button class="chip${count ? ' on is-on' : ''}" data-act="feed.filter">${icon('sliders-horizontal')}筛选${count ? `<span class="count num">${count}</span>` : ''}</button>`;
  };

  /**
   * 发现页和订阅页共用的骨架：M3 Primary Tab 标签头 + 工具行 + 左右分页 + 浮动页码。
   * 「瀑布 | 分页」是和作者主页共用的设置（AW.S.feedMode），在哪一页切换，其他页都跟着变。
   * @param {object} options name 页面名；sortable 是否有排序与筛选（只有发现页有）
   */
  const feedScreen = ({ name, sortable }) => ({
    render(page) {
      const s = page.state;
      s.tab ??= 0;
      // 视频和图片各记各的页码、排序和筛选。date 为 null 表示不限；month 为 null 表示只按年（对应接口的 YYYY 与 YYYY-M）
      s.lists ??= [0, 1].map(() => ({ pageNo: 1, sort: '日期', filter: { rating: '全部', date: null, tags: [] } }));
      const flow = AW.S.feedMode === 'flow';
      const scroller = (html) => `<div class="scroller"><div class="scroll-content feed-content pad-tabbar">${html}</div></div>`;
      return `
        <div class="tabhead">
          <div class="tabhead-bg"></div>
          <div class="tabhead-inner">
            <div class="tabhead-row">
              <div class="title-tabs" role="tablist" style="--tab-p:${s.tab}">
                <button class="title-tab" role="tab" aria-selected="${s.tab === 0}" data-act="feed.tab" data-index="0" style="--on:${s.tab === 0 ? 1 : 0}">视频</button>
                <button class="title-tab" role="tab" aria-selected="${s.tab === 1}" data-act="feed.tab" data-index="1" style="--on:${s.tab === 1 ? 1 : 0}">图片</button>
                <i class="title-tab-indicator" aria-hidden="true"></i>
              </div>
              <div class="tabhead-actions">${UI.topActions()}</div>
            </div>
            <div class="tools-row">
              <div class="chips scroll tools-chips">${sortable ? sortToolsHtml(s.lists[s.tab]) : ''}</div>
              ${UI.segHtml(['瀑布', '分页'], flow ? 0 : 1, 'data-mode-seg', { compact: true })}
            </div>
          </div>
        </div>
        ${UI.pagerHtml(feedLists(page).map(scroller), s.tab)}
        <div class="float-dock feed-dock"></div>`;
    },
    mount(page) {
      const s = page.state;
      // 顶栏收起进度存在页面状态里：改排序、切瀑布 | 分页等重绘后原样接上
      s.header ??= { shrink: 0, hide: 0 };
      const header = page.el.querySelector('.tabhead');
      const tabsWrap = page.el.querySelector('.title-tabs');
      const titleTabs = [...page.el.querySelectorAll('.title-tab')];
      const indicator = page.el.querySelector('.title-tab-indicator');
      const scrollers = [...page.el.querySelectorAll('.pager-page .scroller')];
      // 驱动 M3 Primary Tab 底部 3px 圆角指示条，同时同步各标签激活进度与 CSS 变量
      const syncTabIndicator = (progress) => {
        const clamped = M.clamp(progress, 0, 1);
        titleTabs.forEach((tab, i) => {
          const on = M.clamp(1 - Math.abs(clamped - i), 0, 1);
          tab.style.setProperty('--on', on.toFixed(3));
          tab.setAttribute('aria-selected', String(on > 0.5));
        });
        if (tabsWrap) tabsWrap.style.setProperty('--tab-p', clamped.toFixed(3));
        if (indicator && titleTabs.length >= 2) {
          const left = M.lerp(titleTabs[0].offsetLeft, titleTabs[1].offsetLeft, clamped);
          const width = M.lerp(titleTabs[0].offsetWidth, titleTabs[1].offsetWidth, clamped);
          if (width > 0) {
            indicator.style.transform = `translate3d(${left.toFixed(1)}px,0,0)`;
            indicator.style.width = `${width.toFixed(1)}px`;
          }
        }
      };
      page.pager = new AW.Pager(page.el.querySelector('.pager'), {
        index: s.tab,
        onProgress: syncTabIndicator,
        onChange: (index) => {
          s.tab = index;
          syncTabIndicator(index);
          page.el.querySelectorAll('.pager-page').forEach((element, i) => element.classList.toggle('current', i === index));
          page.header.show();
          if (sortable) page.el.querySelector('.tools-chips').innerHTML = sortToolsHtml(s.lists[index]);
          updateToolFades();
          fillDock();
        },
      });
      syncTabIndicator(s.tab);
      requestAnimationFrame(() => { if (page.el.isConnected) syncTabIndicator(s.tab); });
      if (document.fonts && document.fonts.ready) {
        document.fonts.ready.then(() => { if (page.el.isConnected) syncTabIndicator(s.tab); });
      }
      const updateToolFades = UI.bindEdgeFades(page.el.querySelector('.tools-chips'));
      page.header = AW.Scroll.bindCollapsingHeader(scrollers, header, headerRanges, s.header, (scroller) => scroller.closest('.pager-page').classList.contains('current'));
      // 等滑块落定再写设置：设置变化会重绘发现页和订阅页
      UI.bindSeg(page.el.querySelector('[data-mode-seg]'), { index: AW.S.feedMode === 'flow' ? 0 : 1, onSettle: (index) => {
        AW.setS({ feedMode: index === 0 ? 'flow' : 'page' });
        enterFeed(page, 'fade');
      } });
      // 右下角：分页模式是页码条（自带回顶），瀑布模式是向下滚过一屏才出现的回顶按钮；视频、图片各有各的页码
      const fillDock = UI.bindListDock(page.el.querySelector('.feed-dock'), { act: 'feed', scrollers, current: () => currentScroller(page), pageState: () => ({ pageNo: s.lists[s.tab].pageNo, pages: totalPages(page) }) });
      fillDock();
      page.el.querySelectorAll('.feed-content').forEach((content) => { content.style.paddingTop = `calc(var(--status-h) + ${headerRange()}px + 6px)`; });
      // 下拉刷新：顶栏（标签和工具行）不动，刷新指示圆盘出现在它下面；刷完只换当前这一页的列表
      const statusHeight = parseFloat(getComputedStyle(page.el).getPropertyValue('--status-h')) || 0;
      scrollers.forEach((scroller, index) => {
        const content = () => page.el.querySelectorAll('.pager-page .scroller')[index].querySelector('.feed-content');
        UI.bindRefresh(page, {
          scroller,
          inset: () => statusHeight + headerRange(),
          refresh: () => { s.lists[index].refreshes = (s.lists[index].refreshes || 0) + 1; },
          redraw: () => { content().innerHTML = feedLists(page)[index]; },
          enter: () => UI.enterList(content(), 'fade'),
        });
      });
    },
    snackBottom: () => (AW.S.feedMode === 'page' ? navBarHeight() + SNACK_GAP + PAGE_BAR_OFFSET : navBarHeight() + SNACK_GAP),
  });

  screens.discover = feedScreen({ name: 'discover', sortable: true });
  screens.subs = feedScreen({ name: 'subs', sortable: false });

  const currentList = (page) => page.state.lists[page.state.tab];
  const currentScroller = (page) => page.el.querySelector('.pager-page.current .scroller');
  /** 筛选按钮上的数字：评级不是「全部」、选了年份、每个标签，各算一个 */
  UI.worksFilterCount = (filter) => (filter.rating && filter.rating !== '全部' ? 1 : 0) + (filter.date ? 1 : 0) + filter.tags.length;

  /**
   * 作品筛选抽屉：评级、年份（可再选月份）、标签。发现页和作者主页共用。
   * 作者主页不给评级：接口带 user= 时会忽略评级（应用的 normalizeAuthorFilters）。
   * @param {{rating?: string, date: ?{year: number, month: ?number}, tags: string[]}} current 当前条件
   * @param {{rating: boolean, onApply: (filter: object) => void}} options rating 是否有评级一节；onApply 确认时调用
   */
  const openWorksFilter = (current, { rating, onApply }) => {
    // 没点「确认」就关掉时，选到一半的条件存在 current.unconfirmed 里，下次打开接着选；确认后 current 会换成新的
    const { unconfirmed, ...applied } = current;
    const draft = JSON.parse(JSON.stringify(unconfirmed || applied));
    const today = AW.Day.parts(AW.Day.today());
    // 和应用一致：2014 年起到今年，新的在前
    const years = Array.from({ length: today.year - 2014 + 1 }, (_, i) => today.year - i);
    const yearChips = () => `<button class="chip${draft.date ? '' : ' on is-on'}" data-year="">不限</button>${years.map((year) => `<button class="chip${draft.date && draft.date.year === year ? ' on is-on' : ''}" data-year="${year}">${year} 年</button>`).join('')}`;
    // 今年还没到的月份不可选
    const monthBlock = () => draft.date ? `
      <div class="section-title t-footnote c2">${draft.date.year} 年月份（可选）</div>
      <div class="month-grid sheet-chips">${Array.from({ length: 12 }, (_, i) => i + 1).map((month) => `<button class="chip${draft.date.month === month ? ' on is-on' : ''}" data-month="${month}"${draft.date.year === today.year && month > today.month + 1 ? ' disabled' : ''}>${month} 月</button>`).join('')}</div>` : '';
    // 标签和应用一致：没有预选，输入即时检索词库，点结果可连续多选，已选的排在搜索框上面
    const pickedTags = () => (draft.tags.length ? `<div class="chips sheet-chips picked-tags">${draft.tags.map((key) => `<button class="chip on is-on" data-tag="${key}" data-key="${key}">${esc(AW.D.tags[key].zh)}${icon('x', 'bold')}</button>`).join('')}</div>` : '');
    const tagResults = (query) => {
      if (!query.trim()) return '<div class="tag-guide t-footnote c2">输入关键词实时检索标签，点击可连续多选</div>';
      const keys = [...new Set(AW.matchTags(query).map((hit) => hit.key))].slice(0, 8);
      if (!keys.length) return '<div class="tag-guide t-footnote c2">未找到匹配的标签</div>';
      return `<div class="sheet-list tag-results">${keys.map((key) => {
        const tag = AW.D.tags[key];
        const picked = draft.tags.includes(key);
        return `<div class="cell" data-tag="${key}">
          <div class="cell-body"><div class="cell-title">${esc(tag.zh)}</div>${tag.en !== tag.zh ? `<div class="cell-sub">${esc(tag.en)}</div>` : ''}</div>
          <div class="cell-trail tag-check">${picked ? icon('check', 'bold') : ''}</div>
        </div>`;
      }).join('')}</div>`;
    };
    const body = () => `
      ${rating ? `<div class="section-title t-footnote c2">评级</div>
      <div class="seg-wrap">${UI.segHtml(['全部', '全年龄', '成人'], ['全部', '全年龄', '成人'].indexOf(draft.rating), 'data-rating')}</div>` : ''}
      <div class="section-title t-footnote c2">年份</div>
      <div class="chips scroll hscroll sheet-chips year-chips" data-years>${yearChips()}</div>
      <div class="month-block" data-months>${monthBlock()}</div>
      <div class="section-title t-footnote c2">标签</div>
      <div data-picked-tags>${pickedTags()}</div>
      <div class="tag-search"><label class="field">${icon('magnifying-glass')}<input data-tag-query enterkeyhint="search" placeholder="搜索标签（支持中/日/英文）"></label></div>
      <div data-tag-results data-search-results>${tagResults('')}</div>`;
    UI.sheet({
      title: '筛选',
      onClose: () => {
        const isCleared = (!draft.rating || draft.rating === '全部') && !draft.date && !draft.tags.length;
        if (isCleared) delete current.unconfirmed; else current.unconfirmed = draft;
      },
      body: body(),
      foot: '<button class="btn btn-gray btn-large" data-filter="clear" style="flex:1">清空</button><button class="btn btn-filled btn-large" data-filter="ok" style="flex:2">确认</button>',
      onMount: (sheet, api) => {
        let updateYearFades = () => {};
        const bind = () => {
          const segEl = sheet.querySelector('[data-rating]');
          if (segEl) UI.bindSeg(segEl, { index: ['全部', '全年龄', '成人'].indexOf(draft.rating), onSelect: (i) => { draft.rating = ['全部', '全年龄', '成人'][i]; } });
          // 已选的年份滚到这一行中间
          const yearRow = sheet.querySelector('[data-years]');
          const picked = yearRow.querySelector('.chip.on');
          yearRow.scrollLeft = picked.offsetLeft - (yearRow.clientWidth - picked.offsetWidth) / 2;
          updateYearFades = UI.bindEdgeFades(yearRow);
          const queryInput = sheet.querySelector('[data-tag-query]');
          queryInput.addEventListener('input', () => { sheet.querySelector('[data-tag-results]').innerHTML = tagResults(queryInput.value); });
        };
        bind();
        // 选年份时展开月份，取消年份时收起；只换年份就原地重画
        const setDate = (date) => {
          const block = sheet.querySelector('[data-months]');
          const wasOpen = !!draft.date;
          draft.date = date;
          sheet.querySelector('[data-years]').innerHTML = yearChips();
          updateYearFades();
          if (date) block.innerHTML = monthBlock();
          if (wasOpen !== !!date) UI.springHeight(block, !!date, date ? { from: 0 } : {});
        };
        sheet.addEventListener('click', (event) => {
          const year = event.target.closest('[data-year]');
          const month = event.target.closest('[data-month]');
          const tag = event.target.closest('[data-tag]');
          if (year) {
            const picked = Number(year.dataset.year);
            // 再点已选的年份等于不限
            setDate(!picked || (draft.date && draft.date.year === picked) ? null : { year: picked, month: null });
          }
          if (month) {
            const picked = Number(month.dataset.month);
            // 再点已选的月份只取消月份，年份保留
            setDate({ year: draft.date.year, month: draft.date.month === picked ? null : picked });
          }
          if (tag) {
            const key = tag.dataset.tag;
            draft.tags = draft.tags.includes(key) ? draft.tags.filter((item) => item !== key) : [...draft.tags, key];
            UI.reflow(sheet.querySelector('[data-picked-tags]'), pickedTags(), AW.Keyboard.refitSearch);
            sheet.querySelector('[data-tag-results]').innerHTML = tagResults(sheet.querySelector('[data-tag-query]').value);
            M.haptic('select');
          }
          const action = event.target.closest('[data-filter]');
          if (!action) return;
          if (action.dataset.filter === 'clear') {
            if (rating) draft.rating = '全部';
            draft.date = null;
            draft.tags = [];
            sheet.querySelector('.sheet-body-content').innerHTML = body();
            bind();
            return;
          }
          api.close();
          onApply(draft);
        });
      },
    });
  };

  UI.openWorksFilter = openWorksFilter;

  AW.defineActions({
    'feed.tab': (element, event, page) => page.pager.go(Number(element.dataset.index)),
    'feed.sort': (element, event, page) => {
      const list = currentList(page);
      const options = ['日期', '趋势', '流行', '播放量', '喜欢'];
      UI.menu(element, options.map((label) => {
        const active = label === list.sort;
        return { label, checked: active, selected: active, on: active, handler: () => { list.sort = label; reloadFeed(page); } };
      }), { title: '排序' });
    },
    'feed.filter': (element, event, page) => {
      const list = currentList(page);
      openWorksFilter(list.filter, { rating: true, onApply: (filter) => { list.filter = filter; reloadFeed(page); } });
    },
  });
  // 页码条和回顶：翻页时旧的一页留着；数据到了这个列表回到顶部、顶栏露出，新的一页从对应的一侧整块滑入
  UI.definePageFloatActions('feed', (element, page) => {
    const { tab } = page.state;
    const list = currentList(page);
    return {
      pageNo: list.pageNo,
      pages: totalPages(page),
      paging: (list.paging ??= {}),
      scroller: currentScroller(page),
      toTop: () => page.header.show(),
      load: (target, direction) => { list.pageNo = target; showBatch(page, tab, direction); },
    };
  });

  /** 让当前那一页的列表入场（换了一批内容之后调用，见 UI.enterList） */
  const enterFeed = (page, motion) => {
    const content = page.el.querySelector('.pager-page.current .feed-content');
    if (content) UI.enterList(content, motion);
  };
  /** 第 tab 个列表换了一批内容：重绘并回到开头，正在看它时整块入场；另一个列表留在原处 */
  const showBatch = (page, tab, motion) => {
    AW.Nav.render(page);
    page.el.querySelectorAll('.pager-page .scroller')[tab].scrollTop = 0;
    if (page.state.tab !== tab) return;
    page.header.show();
    enterFeed(page, motion);
  };
  /** 正在看的列表换了排序、筛选：回到第 1 页 */
  const reloadFeed = (page) => {
    const list = currentList(page);
    UI.cancelTurn(list.paging);
    list.pageNo = 1;
    showBatch(page, page.state.tab, 'fade');
  };

  // ================= 库 =================
  // 「库」「我的」采用 M3 Medium TopAppBar：大标题展开，滚动收起为左对齐 Small TopAppBar
  const rootNav = (title) => UI.navbar({ title, back: false });

  screens.library = {
    layerClass: 'grouped',
    render() {
      const summary = AW.Tasks.summary();
      const downloaded = AW.D.downloaded;
      const size = downloaded.reduce((sum, item) => sum + item.size, 0);
      const last = AW.D.history[0];
      const lastWatched = last ? `最近：${esc(AW.video(last.video).title)}\u20035 分钟前` : '没有观看记录';
      const offline = [
        UI.cell({ icon: 'download-simple', tone: 'primary', color: 'var(--tint)', title: '下载', act: 'go', attrs: 'data-to="tasks"',
          sub: `<span data-live="task-sub">${summary.text}</span>`,
          extra: `<div class="progress-line"><i data-live="task-bar" style="transform:scaleX(${summary.progress})"></i></div>`,
          trail: `<span class="num" data-live="task-pct">${Math.round(summary.progress * 100)}%</span>` }),
        UI.cell({ icon: 'check-circle', tone: 'secondary', color: 'var(--green)', title: '已下载', sub: `${downloaded.length} 个视频\u2003占用 ${size.toFixed(1)} GB`, act: 'go', attrs: 'data-to="downloaded"' }),
        UI.cell({ icon: 'folder-open', tone: 'tertiary', color: 'var(--indigo)', title: '导入本地视频', sub: '从任意文件夹扫描 Iwara 视频', act: 'go', attrs: 'data-to="import"' }),
      ].join('');
      const record = UI.cell({ icon: 'clock-counter-clockwise', tone: 'secondary', color: 'var(--orange)', title: '历史', sub: `<span class="clamp1">${lastWatched}</span>`, act: 'go', attrs: 'data-to="history"' });
      const collect = AW.loggedIn()
        ? UI.group([
          UI.cell({ icon: 'playlist', tone: 'tertiary', color: 'var(--pink)', title: '播单', sub: `${AW.D.playlists.length} 个播单`, act: 'go', attrs: 'data-to="playlists"' }),
          UI.cell({ icon: 'heart', tone: 'like', color: 'var(--pink)', title: '最爱', sub: `${AW.D.favorites.videos.length + AW.D.favorites.images.length} 个作品`, act: 'go', attrs: 'data-to="favorites"' }),
        ].join(''), { title: '收藏' })
        : '';
      return `${rootNav('库')}
        <div class="scroller"><div class="scroll-content pad-root pad-tabbar">
          <h1 class="large-title big-title t-large t-emph-display">库</h1>
          ${UI.group(offline, { title: '离线' })}
          ${UI.group(record, { title: '记录' })}
          ${collect}
        </div></div>`;
    },
    mount(page) {
      AW.Scroll.bindLargeTitle(page);
      const update = () => {
        const summary = AW.Tasks.summary();
        const sub = page.el.querySelector('[data-live="task-sub"]');
        if (!sub) return;
        sub.textContent = summary.text;
        page.el.querySelector('[data-live="task-bar"]').style.transform = `scaleX(${summary.progress})`;
        page.el.querySelector('[data-live="task-pct"]').textContent = `${Math.round(summary.progress * 100)}%`;
      };
      page.cleanup.push(AW.Tasks.subscribe(update));
    },
    snackBottom: () => navBarHeight() + SNACK_GAP,
  };

  // ================= 我的 =================
  const profileCell = () => {
    const me = AW.user('me');
    const state = AW.S.account;
    if (state === 'out') {
      return `<div class="cell profile-cell" data-act="go" data-to="login">
        <span class="avatar avatar-l avatar-empty">${icon('user', 'fill')}</span>
        <div class="cell-body"><div class="t-title3">未登录</div><div class="cell-sub">点按登录</div></div></div>`;
    }
    const subs = {
      ok: `@${esc(me.handle)}`,
      recovering: '<span class="inline-spinner"><span class="spinner"></span>正在恢复登录…</span>',
      failed: '<span style="color:var(--orange)">登录状态暂未恢复 · 点按重试</span>',
      expired: '<span class="danger">登录已过期 · 点击重新登录</span>',
    };
    const acts = { ok: 'data-act="openUser" data-id="me"', recovering: 'data-nopress', failed: 'data-act="me.retry"', expired: 'data-act="go" data-to="login"' };
    return `<div class="cell profile-cell" ${acts[state]}>
      ${avatar('me', 'l')}
      <div class="cell-body"><div class="t-title3">${esc(me.name)}</div><div class="cell-sub">${subs[state]}</div></div></div>`;
  };

  /** 私信与通知：从一级页顶栏移到「我的」，摘要写最新一条，行尾是未读数 */
  const inboxGroup = () => {
    const unreadBadge = (count) => (count ? `<span class="cell-badge num">${count}</span>` : '');
    const lastConversation = AW.D.conversations[0];
    const lastNotification = AW.D.notifications[0];
    const notificationText = { reply: '回复了你的评论', videoComment: '评论了你的视频', profile: '在你的主页留言' };
    return UI.group([
      UI.cell({ icon: 'envelope-simple', tone: 'primary', color: 'var(--tint)', title: '私信', act: 'go', attrs: 'data-to="conversations"',
        sub: lastConversation ? `<span class="clamp1">${esc(AW.user(lastConversation.user).name)}：${esc(lastConversation.last)}</span>` : '没有私信',
        trail: unreadBadge(UI.unreadMessages()) }),
      UI.cell({ icon: 'bell-simple', tone: 'tertiary', color: 'var(--indigo)', title: '通知', act: 'go', attrs: 'data-to="notifications"',
        sub: lastNotification ? `<span class="clamp1">${esc(AW.user(lastNotification.user).name)} ${notificationText[lastNotification.kind]}</span>` : '没有通知',
        trail: unreadBadge(UI.unreadNotifications()) }),
    ].join(''));
  };

  screens.me = {
    layerClass: 'grouped',
    render() {
      const logged = AW.loggedIn();
      const stats = logged
        ? `<div class="group stat-group">
            <button class="stat-tile" data-act="go" data-to="follow" data-params='{"tab":0}'><b class="t-title2 num stat-num">128</b><span class="t-footnote c2">关注</span></button>
            <button class="stat-tile" data-act="go" data-to="follow" data-params='{"tab":1}'><b class="t-title2 num stat-num">12</b><span class="t-footnote c2">粉丝</span></button>
            <button class="stat-tile" data-act="go" data-to="friends"><b class="t-title2 num stat-num">${AW.D.friends.length}${AW.D.friendRequests.length ? `<span class="badge stat-badge">${AW.D.friendRequests.length}</span>` : ''}</b><span class="t-footnote c2">好友</span></button>
          </div>`
        : '';
      const rows = [
        UI.cell({ icon: 'prohibit', tone: 'neutral', color: 'var(--gray)', title: '黑名单', sub: `本机屏蔽 ${AW.D.blocklist.length} 位作者`, act: 'go', attrs: 'data-to="blocklist"' }),
        UI.cell({ icon: 'gear-six', tone: 'neutral', color: 'var(--gray)', title: '设置', sub: '外观与浏览、播放器、下载与存储', act: 'go', attrs: 'data-to="settings"' }),
        UI.cell({ icon: 'info', tone: 'primary', color: 'var(--tint)', title: '关于与更新', sub: UI.versionSummary(), act: 'go', attrs: 'data-to="settingsDetail" data-params=\'{"category":"about"}\'' }),
      ].join('');
      const logout = logged ? UI.group(UI.cell({ title: '退出登录', sub: '退出后订阅、播单和最爱不可用', act: 'me.logout', className: 'destructive' })) : '';
      return `${rootNav('我的')}
        <div class="scroller"><div class="scroll-content pad-root pad-tabbar">
          <h1 class="large-title big-title t-large t-emph-display">我的</h1>
          <div class="group">${profileCell()}</div>
          ${stats}
          ${logged ? inboxGroup() : ''}
          ${UI.group(rows)}
          ${logout}
        </div></div>`;
    },
    mount(page) {
      AW.Scroll.bindLargeTitle(page);
      // 未读数、好友请求数和最近一条私信、通知都来自接口；刷新指示圆盘出现在状态栏和大标题之间，数字原地更新，不整页淡入
      const content = page.el.querySelector('.scroll-content');
      UI.bindRefresh(page, {
        enabled: AW.loggedIn,
        inset: () => parseFloat(getComputedStyle(content).paddingTop),
        refresh: () => ['notifications', 'messages', 'friendRequests'].forEach((kind) => AW.fetchNew(kind)),
        redraw: () => AW.Nav.refreshAll(),
        enter: () => {},
      });
    },
    snackBottom: () => navBarHeight() + SNACK_GAP,
  };

  AW.defineActions({
    'me.retry': () => {
      AW.setS({ account: 'recovering' });
      setTimeout(() => { AW.setS({ account: 'ok' }); UI.snack('已恢复登录', { iconName: 'check-circle' }); }, AW.simDelay('request'));
    },
    'me.logout': () => UI.alert({
      title: '退出登录？',
      message: '退出后订阅、播单和最爱不可用，下载和历史仍保留在本机。',
      actions: [
        { label: '取消', role: 'cancel', preferred: true },
        { label: '退出登录', role: 'destructive', handler: () => { AW.setS({ account: 'out' }); UI.snack('已退出登录'); } },
      ],
    }),
  });
})();
