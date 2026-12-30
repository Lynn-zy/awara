/* 搜索：打开时、输入时、看结果时，同一页面的三个阶段（Material 3） */
(() => {
  const AW = window.AW;
  const M = AW.M;
  const { UI, icon, esc } = AW;

  // 搜索类型和应用的 SearchType 一致：视频、图片支持标签，用户只认关键词和日期（注册日期），排序也少
  const WORK_SORTS = ['相关性', '最新', '流行', '播放量', '喜欢'];
  const TYPES = {
    video: { label: '视频', icon: 'video-camera', supportsTags: true, sorts: WORK_SORTS, placeholder: '关键词或标签' },
    image: { label: '图片', icon: 'image', supportsTags: true, sorts: WORK_SORTS, placeholder: '关键词或标签' },
    user: { label: '用户', icon: 'user', supportsTags: false, sorts: ['相关性', '最新'], placeholder: '用户名' },
  };
  /** 标签和作者条件只对作品搜索生效；切到用户时它们留在搜索栏里但变淡、不参与搜索，切回来就恢复 */
  const tokenActive = (state, token) => TYPES[state.type].supportsTags || token.kind === 'date';
  const activeTokens = (state) => state.tokens.filter((token) => tokenActive(state, token));
  // 日期预设与它们对应的起止纪元日（和应用里 SearchDatePreset 的算法一致）
  const DATE_PRESETS = {
    '近 7 天': (today) => [today - 6, today],
    '近 30 天': (today) => [today - 29, today],
    '近 1 年': (today) => { const p = AW.Day.parts(today); return [AW.Day.of(p.year - 1, p.month, p.date), today]; },
    '今年': (today) => [AW.Day.of(AW.Day.parts(today).year, 0, 1), today],
  };
  const DATE_OPTIONS = Object.keys(DATE_PRESETS);
  const KIND_LABEL = { tag: 'tag', date: 'date', author: '作者' };

  /** 日期条件写成预设名，或像应用里那样写成 yy-MM-dd 的起止 */
  const dateLabel = ({ preset, from, to }) => {
    if (preset) return preset;
    if (from !== null && to !== null) return `${AW.Day.short(from)} – ${AW.Day.short(to)}`;
    return from !== null ? `${AW.Day.short(from)} 起` : `${AW.Day.short(to)} 止`;
  };
  const tokenText = (token) => (token.kind === 'date' ? dateLabel(token) : token.value);
  // 同一种条件里，日期只能有一个，标签和作者按值区分
  const sameSlot = (a, b) => a.kind === b.kind && (a.kind === 'date' || a.value === b.value);

  const phaseOf = (state) => (state.submitted ? 'results' : state.tokens.length || state.query ? 'typing' : 'open');

  const tagMatches = (text) => AW.matchTags(text).slice(0, 6).map(({ tag, viaAlias }) => (viaAlias
    ? { value: tag.zh, label: `${tag.alias}（中文译名）`, note: '同一标签' }
    : { value: tag.zh, label: tag.zh, note: tag.en !== tag.zh ? tag.en : '标签' }));

  const tokensHtml = (state) => state.tokens.map((token, i) => `
    <span class="token${tokenActive(state, token) ? '' : ' is-off'}"><em>${KIND_LABEL[token.kind]}</em>${esc(tokenText(token))}<button data-token-remove="${i}" aria-label="删除条件">${icon('x', 'bold')}</button></span>`).join('');

  // 建议是通栏列表而不是带底色的卡片：页面上只有搜索栏是「框」，不会看成第二个输入框
  const suggestionRow = (iconName, html, note, attrs) => `
    <div class="sug-row" ${attrs}><span class="sug-icon">${icon(iconName)}</span><span class="sug-text t-body ellipsis">${html}</span>${note ? `<span class="sug-note t-footnote">${note}</span>` : ''}</div>`;

  // 打开时只有本机的最近搜索；没有固定的标签推荐（接口和词库都没有热度数据），找标签靠输入时的联想
  const openBody = () => `
    ${AW.R.recentSearches.length ? `<div class="section-title t-footnote c2 with-action">最近搜索<button class="tint t-footnote" data-search="clearRecent">清除</button></div>
    <div class="chips search-chips">${AW.R.recentSearches.map((text) => `<button class="chip" data-recent="${esc(text)}">${icon('clock-counter-clockwise')}${esc(text)}</button>`).join('')}</div>` : ''}`;

  /** 「搜索」行：把关键词和已选条件写在一行里，点下去会搜什么一目了然 */
  const submitRow = (state, keyword) => {
    const verb = state.type === 'user' ? '搜索用户' : '搜索';
    const conditions = activeTokens(state).map((token) => `${KIND_LABEL[token.kind]} ${esc(tokenText(token))}`).join(' · ');
    const html = keyword
      ? `${verb} <strong>${esc(keyword)}</strong>${conditions ? `<span class="sug-cond"> · ${conditions}</span>` : ''}`
      : `${verb} <span class="sug-cond">${conditions}</span>`;
    return suggestionRow(state.type === 'user' ? 'user' : 'magnifying-glass', html, '', 'data-search="submit"');
  };

  // 「搜索」行永远在最上面，标签建议排在它下面：输入后不用往下找搜索按钮
  const typingBody = (state) => {
    const supportsTags = TYPES[state.type].supportsTags;
    // 用户搜索没有标签，`tag:` 只是普通文字
    const prefix = state.query.match(supportsTags ? /^(tag|date)[:：]\s*(.*)$/i : /^(date)[:：]\s*(.*)$/i);
    const kind = prefix && prefix[1].toLowerCase();
    const text = (prefix ? prefix[2] : state.query).trim();
    const sections = [];
    if (kind === 'date') {
      const rows = DATE_OPTIONS.map((option) => suggestionRow('calendar-blank', `<b>date:</b> ${option}`, '日期范围', `data-add-date="${option}"`));
      rows.push(suggestionRow('calendar-dots', '<b>date:</b> 自定义范围…', '选择起止日期', 'data-search="customDate"'));
      sections.push(`<div class="sug-list">${rows.join('')}</div>`);
    } else {
      if (!kind && (text || activeTokens(state).length)) sections.push(`<div class="sug-list">${submitRow(state, text)}</div>`);
      const tags = (supportsTags ? tagMatches(text) : []).map((match) => {
        const added = state.tokens.some((token) => token.kind === 'tag' && token.value === match.value);
        return suggestionRow('tag', `<b>tag:</b> ${esc(match.label)}`, added ? '已添加' : esc(match.note), added ? 'data-nopress' : `data-add-tag="${esc(match.value)}"`);
      });
      if (tags.length) sections.push(`<div class="sug-section t-footnote c2">标签</div><div class="sug-list">${tags.join('')}</div>`);
    }
    return `${sections.join('')}`;
  };

  const resultIds = (state) => {
    const words = [state.query, ...state.tokens.filter((token) => token.kind === 'tag').map((token) => token.value)].filter(Boolean);
    const author = state.tokens.find((token) => token.kind === 'author');
    let ids = AW.siteVideoIds();
    if (author) ids = ids.filter((id) => AW.user(AW.video(id).author).name === author.value);
    const textHits = ids.filter((id) => state.query && AW.video(id).title.includes(state.query));
    if (textHits.length) return textHits;
    if (author || !words.length) return ids;
    return ids.filter((id) => words.some((word) => AW.video(id).title.toLowerCase().includes(word.toLowerCase()))).concat(ids.slice(0, 4)).filter((id, i, list) => list.indexOf(id) === i);
  };

  const peopleIds = (state) => Object.keys(AW.D.users).filter((id) => id !== 'me' && (!state.query || AW.user(id).name.toLowerCase().includes(state.query.toLowerCase())));
  /**
   * 搜索结果有几页。原型里：视频命中够一页（12 个）时按 286 条结果模拟 9 页，命中少就只有一页；图片按 4 页模拟；
   * 用户结果只有几个人，一页。
   */
  const resultPages = (state) => (state.type === 'image' ? 4 : state.type === 'user' ? 1 : resultIds(state).length >= 12 ? 9 : 1);
  /** 这一页显示的结果：多页时按页码、排序、刷新次数轮换（真实命中排在前面） */
  const pageOfResults = (state, ids, pool) => (resultPages(state) > 1
    ? UI.pageIds([...ids, ...pool.filter((id) => !ids.includes(id))], state.pageNo, TYPES[state.type].sorts.indexOf(state.sort) + (state.refreshes || 0) * 2)
    : ids);

  /** 结果页：工具行（排序、筛选、瀑布 | 分页，和作品列表共用浏览方式）+ 结果列表 */
  const defaultSortOf = (type) => (TYPES[type].sorts.includes('流行') ? '流行' : '相关性');
  const resultsBody = (state) => {
    const filterCount = (state.tokens.some((token) => token.kind === 'date') ? 1 : 0) + (state.exact ? 1 : 0);
    const sortActive = state.sort !== defaultSortOf(state.type);
    const tools = `<div class="tools-row search-tools">
      <div class="chips scroll tools-chips"><button class="chip${sortActive ? ' on is-on' : ''}" data-search="sort">${icon('sort-ascending')}${esc(state.sort)}</button>
      <button class="chip${filterCount ? ' on is-on' : ''}" data-search="filter">${icon('sliders-horizontal')}筛选${filterCount ? ` · ${filterCount}` : ''}</button></div>
      ${UI.segHtml(['瀑布', '分页'], AW.S.feedMode === 'flow' ? 0 : 1, 'data-mode-seg', { compact: true })}
    </div>`;
    const results = (html) => `${tools}<div class="search-results" data-results>${html}</div>`;
    if (state.type === 'user') {
      const people = peopleIds(state);
      return results(UI.remote('people', () => (people.length ? `<div class="plain-list">${people.map((id) => UI.userRow(id, AW.loggedIn() ? UI.followButton(id) : '', `@${esc(AW.user(id).handle)}\u2003${esc(AW.user(id).followers)} 粉丝`)).join('')}</div>` : UI.empty('users', '没有找到相关用户'))));
    }
    if (state.type === 'image') {
      const images = Object.keys(AW.D.images);
      return results(UI.remote('masonry', () => UI.masonry(pageOfResults(state, images, images))));
    }
    const ids = resultIds(state);
    return results(UI.remote('works', () => (ids.length ? UI.works(pageOfResults(state, ids, AW.siteVideoIds())) : UI.empty('magnifying-glass', '没有找到相关作品'))));
  };
  /** 结果整批换了（提交、切类型、排序、筛选、刷新、切浏览方式）后整块淡入；翻页时按方向整块滑入 */
  const enterResults = (page, motion) => {
    const list = page.el.querySelector('[data-results]');
    if (list) UI.enterList(list, motion);
  };
  /** 搜索条件变了：作废路上的翻页请求，回到第 1 页 */
  const restartResults = (state) => {
    UI.cancelTurn(state.paging);
    state.pageNo = 1;
  };

  AW.screens.search = {
    render(page) {
      const state = page.state;
      if (!state.ready) {
        state.ready = true;
        state.type = page.params.type || 'video';
        state.tokens = page.params.tokens ? [...page.params.tokens] : [];
        if (page.params.author) state.tokens.push({ kind: 'author', value: AW.user(page.params.author).name });
        state.query = page.params.query || '';
        state.submitted = !!page.params.submitted;
        state.sort = TYPES[state.type].sorts.includes('流行') ? '流行' : '相关性';
        state.exact = false;
        state.pageNo = 1;
        state.paging = {};
      }
      // 类型是搜索的限定词，放在搜索框最左边：始终看得见在搜什么，点一下换，不多占一行
      return `
        <header class="navbar search-head">
          <div class="navbar-bg"></div>
          <div class="navrow">
            <button class="nav-btn back" data-act="back" aria-label="返回">${icon('arrow-back')}</button>
            <label class="field search-field"><button class="search-type" data-search="type" aria-label="搜索类型"><span>${TYPES[state.type].label}</span>${icon('caret-down', 'bold')}</button><span class="tokens hscroll">${tokensHtml(state)}</span><input placeholder="${state.tokens.length ? '' : TYPES[state.type].placeholder}" value="${esc(state.query)}" enterkeyhint="search" /><button class="field-clear${state.query ? '' : ' hidden'}" data-search="clearQuery" aria-label="清空">${icon('x-circle', 'fill')}</button></label>
          </div>
        </header>
        <div class="scroller"><div class="scroll-content search-content pad-dock" data-search-body></div></div>
        <div class="float-dock low search-dock"></div>`;
    },
    mount(page) {
      const state = page.state;
      const input = page.el.querySelector('input');
      const body = page.el.querySelector('[data-search-body]');
      const tokensEl = page.el.querySelector('.tokens');
      const clearButton = page.el.querySelector('.field-clear');
      // 条件小块多了会横向滚动，两侧按能滚的方向渐隐
      const updateTokenFades = UI.bindEdgeFades(tokensEl);
      const draw = () => {
        const phase = phaseOf(state);
        body.dataset.phase = phase;
        body.innerHTML = phase === 'open' ? openBody() : phase === 'typing' ? typingBody(state) : resultsBody(state);
        // 第一条可点的建议就是键盘搜索键会执行的动作，图标用强调色标出来
        const defaultRow = body.querySelector('.sug-row:not([data-nopress])');
        if (defaultRow) defaultRow.classList.add('is-default');
        if (input.value !== state.query) input.value = state.query;
        tokensEl.innerHTML = tokensHtml(state);
        // 滚到最新的一块，和后面的输入光标连在一起
        tokensEl.scrollLeft = tokensEl.scrollWidth;
        updateTokenFades();
        input.placeholder = state.tokens.length ? '' : TYPES[state.type].placeholder;
        typeButton.querySelector('span').textContent = TYPES[state.type].label;
        clearButton.classList.toggle('hidden', !state.query);
        const toolsChips = body.querySelector('.tools-chips');
        if (toolsChips) UI.bindEdgeFades(toolsChips);
        // 「瀑布 | 分页」和发现页、作者主页共用；滑块落定再写设置，设置变化会重绘本页，重绘后结果整块淡入
        const modeSeg = body.querySelector('[data-mode-seg]');
        if (modeSeg) UI.bindSeg(modeSeg, { index: AW.S.feedMode === 'flow' ? 0 : 1, onSettle: (index) => {
          AW.setS({ feedMode: index === 0 ? 'flow' : 'page' });
          enterResults(page, 'fade');
        } });
        fillDock();
      };
      page.redraw = draw;
      const typeButton = page.el.querySelector('.search-type');
      const navbar = page.el.querySelector('.search-head');
      const scroller = page.el.querySelector('.scroller');
      // 右下角：出了结果、分页模式且不止一页时是页码条，其余情况是滚过一屏才浮现的回顶按钮
      const fillDock = UI.bindListDock(page.el.querySelector('.search-dock'), {
        act: 'search',
        scrollers: [scroller],
        current: () => scroller,
        pageState: () => (phaseOf(state) === 'results' ? { pageNo: state.pageNo, pages: resultPages(state) } : null),
      });
      // 下拉刷新：只有出了结果才能刷，刷完结果整块淡入
      UI.bindRefresh(page, {
        scroller,
        body: '[data-results]',
        enabled: () => phaseOf(state) === 'results',
        refresh: () => { state.refreshes = (state.refreshes || 0) + 1; },
        redraw: draw,
      });
      // 顶部透明，内容卷到搜索栏下面时 Tonal Surface 顶栏平滑显现
      const updateBar = () => navbar.style.setProperty('--bar-o', M.clamp(scroller.scrollTop / 10, 0, 1).toFixed(3));
      scroller.addEventListener('scroll', updateBar, { passive: true });
      const setType = (type) => {
        if (type === state.type) return;
        const pausedTags = state.tokens.some((token) => token.kind !== 'date') && !TYPES[type].supportsTags;
        state.type = type;
        if (!TYPES[type].sorts.includes(state.sort)) state.sort = '相关性';
        restartResults(state);
        draw();
        enterResults(page, 'fade');
        if (pausedTags) UI.snack('用户搜索不按标签筛选');
      };
      const openTypeMenu = () => UI.menu(typeButton, Object.entries(TYPES).map(([key, type]) => {
        const active = key === state.type;
        return {
          label: type.label,
          icon: type.icon,
          checked: active,
          selected: active,
          on: active,
          handler: () => setType(key),
        };
      }), { title: '搜索类型' });
      const submit = () => {
        const text = state.query.trim();
        if (text && !AW.R.recentSearches.includes(text)) AW.R.recentSearches.unshift(text);
        AW.R.recentSearches = AW.R.recentSearches.slice(0, 8);
        state.submitted = true;
        input.blur();
        restartResults(state);
        draw();
        scroller.scrollTop = 0;
        enterResults(page, 'fade');
      };
      const addToken = (token) => {
        state.tokens = [...state.tokens.filter((item) => !sameSlot(item, token)), token];
        state.query = '';
        state.submitted = false;
        draw();
        input.focus();
        M.haptic('select');
      };
      input.addEventListener('input', () => { state.query = input.value; state.submitted = false; draw(); });
      input.addEventListener('focus', () => { if (state.submitted) { state.submitted = false; draw(); } });
      input.addEventListener('keydown', (event) => {
        if (event.key === 'Enter') {
          event.preventDefault();
          const defaultRow = body.querySelector('.sug-row.is-default');
          if (defaultRow) defaultRow.click();
          else submit();
        }
        if (event.key === 'Backspace' && !input.value && state.tokens.length) { state.tokens.pop(); draw(); }
      });
      AW.listen(page, page.el, 'click', (event) => {
        const remove = event.target.closest('[data-token-remove]');
        if (remove) { event.preventDefault(); state.tokens.splice(Number(remove.dataset.tokenRemove), 1); state.submitted = false; draw(); return; }
        const recent = event.target.closest('[data-recent]');
        if (recent) { state.query = recent.dataset.recent; submit(); return; }
        const tag = event.target.closest('[data-add-tag]');
        if (tag) { addToken({ kind: 'tag', value: tag.dataset.addTag }); return; }
        const date = event.target.closest('[data-add-date]');
        if (date) { addToken({ kind: 'date', preset: date.dataset.addDate }); return; }
        const action = event.target.closest('[data-search]');
        if (!action) return;
        const kind = action.dataset.search;
        if (kind === 'type') { event.preventDefault(); openTypeMenu(); }
        if (kind === 'submit') submit();
        if (kind === 'clearQuery') { event.preventDefault(); state.query = ''; state.submitted = false; draw(); input.focus(); }
        if (kind === 'clearRecent') { AW.R.recentSearches = []; draw(); }
        if (kind === 'sort') {
          UI.menu(action, TYPES[state.type].sorts.map((label) => {
            const active = label === state.sort;
            return { label, checked: active, selected: active, on: active, handler: () => { state.sort = label; restartResults(state); draw(); enterResults(page, 'fade'); } };
          }), { title: '排序' });
        }
        if (kind === 'filter') openSearchFilter(page);
        if (kind === 'customDate') openSearchFilter(page, { custom: true });
      });
      draw();
      if (phaseOf(state) !== 'results') input.focus({ preventScroll: true });
    },
  };

  /**
   * 搜索筛选抽屉：日期预设、自定义起止日期、精确匹配。确认后写回搜索条件。
   * @param {object} page 搜索页
   * @param {{custom?: boolean}} options custom 为 true 时直接展开自定义日期（输入 date: 后选「自定义范围…」）
   */
  const openSearchFilter = (page, { custom = false } = {}) => {
    const state = page.state;
    const current = state.tokens.find((token) => token.kind === 'date');
    const draft = {
      date: custom ? '自定义' : current ? current.preset || '自定义' : '不限',
      from: current && !current.preset ? current.from : null,
      to: current && !current.preset ? current.to : null,
      exact: state.exact,
    };
    const options = ['不限', ...DATE_OPTIONS, '自定义'];
    const chips = () => options.map((option) => `<button class="chip${draft.date === option ? ' on is-on' : ''}" data-date="${option}">${option === '自定义' ? `${icon('calendar-dots')}自定义` : option}</button>`).join('');
    UI.sheet({
      title: '筛选',
      body: `
        <div class="section-title t-footnote c2">${state.type === 'user' ? '注册日期' : '日期'}</div>
        <div class="chips sheet-chips" data-date-chips>${chips()}</div>
        <div class="custom-range${draft.date === '自定义' ? '' : ' hidden'}" data-custom-range></div>
        <div class="sheet-list">${UI.cell({ title: '精确匹配', sub: '按完整词组搜索中文、日文关键词', trail: UI.switchHtml('exact', draft.exact) })}</div>`,
      foot: '<button class="btn btn-gray btn-large" data-f="clear" style="flex:1">清空</button><button class="btn btn-filled btn-large" data-f="ok" style="flex:2">确认</button>',
      onMount: (sheet, api) => {
        const rangeEl = sheet.querySelector('[data-custom-range]');
        const picker = UI.dateRange(rangeEl, { from: draft.from, to: draft.to, onChange: ({ from, to }) => { draft.from = from; draft.to = to; } });
        const selectDate = (option) => {
          const wasCustom = draft.date === '自定义';
          // 从预设切到自定义时，把预设的起止带进日历，在它的基础上改
          if (option === '自定义' && DATE_PRESETS[draft.date]) {
            [draft.from, draft.to] = DATE_PRESETS[draft.date](AW.Day.today());
            picker.set({ from: draft.from, to: draft.to });
          }
          draft.date = option;
          sheet.querySelector('[data-date-chips]').innerHTML = chips();
          if (wasCustom !== (option === '自定义')) {
            const wasHidden = rangeEl.classList.contains('hidden');
            rangeEl.classList.remove('hidden');
            UI.springHeight(rangeEl, option === '自定义', wasHidden ? { from: 0 } : {});
          }
        };
        UI.bindSwitches(sheet, (key, value) => { draft.exact = value; });
        sheet.addEventListener('click', (event) => {
          const chip = event.target.closest('[data-date]');
          if (chip) { selectDate(chip.dataset.date); return; }
          const action = event.target.closest('[data-f]');
          if (!action) return;
          if (action.dataset.f === 'clear') {
            draft.from = null;
            draft.to = null;
            draft.exact = false;
            picker.set({ from: null, to: null });
            selectDate('不限');
            const toggle = sheet.querySelector('.switch');
            toggle.switchSet && toggle.switchSet(false);
            return;
          }
          const hasRange = draft.from !== null || draft.to !== null;
          const dateToken = DATE_PRESETS[draft.date] ? { kind: 'date', preset: draft.date }
            : draft.date === '自定义' && hasRange ? { kind: 'date', from: draft.from, to: draft.to } : null;
          state.tokens = state.tokens.filter((token) => token.kind !== 'date');
          if (dateToken) state.tokens.push(dateToken);
          state.exact = draft.exact;
          // 输入 date: 后来选的自定义范围，这段前缀已经变成了日期条件
          if (/^date[:：]/i.test(state.query)) state.query = '';
          api.close();
          restartResults(state);
          page.redraw();
          enterResults(page, 'fade');
        });
      },
    });
  };
  UI.openSearchFilter = openSearchFilter;

  // 结果的页码条和回顶：和作品列表同一套；数据到了重画结果、回到顶部，新的一页从对应的一侧整块滑入
  UI.definePageFloatActions('search', (element, page) => ({
    pageNo: page.state.pageNo,
    pages: resultPages(page.state),
    paging: page.state.paging,
    scroller: page.el.querySelector('.scroller'),
    load: (target, direction) => {
      page.state.pageNo = target;
      page.redraw();
      page.el.querySelector('.scroller').scrollTop = 0;
      enterResults(page, direction);
    },
  }));
})();
