/* 一级页面：发现、订阅、库、我的，以及搜索页。 */
'use strict';

const unreadMail = () => CONVERSATIONS.filter((c) => c.unread).length;
const unreadNotif = () => NOTIFICATIONS.filter((n) => n.unread).length;
const topActions = () => `<button class="ib rp" data-go="search" aria-label="搜索">${ic('search')}</button>
  ${loggedIn() ? `<button class="ib rp" data-go="conversations" aria-label="私信">${ic('mail')}<span class="badge" data-badge="mail">${unreadMail() || ''}</span></button>
  <button class="ib rp" data-go="notifications" aria-label="通知">${ic('notifications')}<span class="badge" data-badge="notif">${unreadNotif() || ''}</span></button>` : ''}`;
const refreshBadges = () => {
  $$('[data-badge="mail"]').forEach((b) => { b.textContent = unreadMail() || ''; b.style.display = unreadMail() ? '' : 'none'; });
  $$('[data-badge="notif"]').forEach((b) => { b.textContent = unreadNotif() || ''; b.style.display = unreadNotif() ? '' : 'none'; });
};

const SORTS = [
  { id: 'date', label: '最新' }, { id: 'trending', label: '热门' }, { id: 'popularity', label: '人气' },
  { id: 'views', label: '浏览最多' }, { id: 'likes', label: '点赞最多' },
];

/* ---------- 发现与订阅共用的作品流 ---------- */
const FeedPane = (feed) => {
  const isDiscover = feed === 'discover';
  const totalPages = isDiscover ? 128 : 12;
  const headerH = isDiscover ? 112 : 64;
  const subState = () => ({ sort: 'date', page: 1, tags: [], year: null, month: null, html: '', scroll: 0, loaded: 0 });
  const state = { sub: 'video', video: subState(), image: subState(), loading: false };
  const cur = () => state[state.sub];
  const filterCount = () => cur().tags.length + (cur().year ? 1 : 0);

  const pane = el(`<div class="pane" data-pane="${feed}">
    <div class="sbfill"></div>
    <div class="collapser">
      <div class="appbar root">
        <div class="ptabs" role="tablist"><button class="ptab on" data-sub="video" role="tab">视频</button><button class="ptab" data-sub="image" role="tab">图片</button><i class="ind"></i></div>
        <span class="acts-slot" style="display:flex">${topActions()}</span>
      </div>
      ${isDiscover ? `<div class="toolrow">
        <button class="chip rp" data-sort>${ic('sort')}<span class="lbl">最新</span>${ic('arrow_drop_down', 's18')}</button>
        <button class="chip rp" data-filter>${ic('tune')}<span>筛选</span><span class="n" hidden></span></button>
        <div class="seg" style="margin-left:auto" role="group" aria-label="浏览方式"><button data-mode="waterfall">瀑布</button><button data-mode="paged">分页</button></div>
      </div>` : ''}
    </div>
    <div class="scroller"><div style="height:calc(${headerH}px + var(--status-h))"></div><div class="content"></div><div class="foot"></div><div style="height:calc(var(--nav-h) + var(--gesture-h) + 72px)"></div></div>
    <div class="floatbar"><button class="fpill top gone rp" data-top aria-label="回到顶部"><span class="ib">${ic('vertical_align_top')}</span></button>
      <div class="fpill"><button class="ib rp" data-prev aria-label="上一页">${ic('chevron_left')}</button><button class="pg rp" data-jump style="height:40px;border-radius:8px"><b>1</b> / ${totalPages}</button><button class="ib rp" data-next aria-label="下一页">${ic('chevron_right')}</button></div></div>
    <button class="fab-top rp" data-top aria-label="回到顶部">${ic('vertical_align_top')}</button>
  </div>`);

  const scroller = $('.scroller', pane);
  const content = $('.content', pane);
  const foot = $('.foot', pane);
  const header = $('.collapser', pane);
  const sbfill = $('.sbfill', pane);
  const floatbar = $('.floatbar', pane);
  const fab = $('.fab-top', pane);
  pane.dataset.ptrOffset = headerH + 28;

  /* 顶栏随滚动收起 */
  let lastY = 0;
  let offset = 0;
  let snapTimer = 0;
  const setHeader = (value, animate) => {
    offset = value;
    header.style.transition = animate ? 'transform .28s var(--ease), background .25s' : 'background .25s';
    header.style.transform = `translateY(${offset}px)`;
  };
  const showHeader = () => setHeader(0, true);
  scroller.addEventListener('scroll', () => {
    const y = scroller.scrollTop;
    const delta = y - lastY;
    lastY = y;
    let next = clamp(offset - delta, -headerH, 0);
    if (y <= 0) next = 0;
    setHeader(next, false);
    const lifted = y > 2;
    header.classList.toggle('scrolled', lifted);
    sbfill.classList.toggle('scrolled', lifted);
    clearTimeout(snapTimer);
    snapTimer = setTimeout(() => {
      if (offset < 0 && offset > -headerH) setHeader(offset < -headerH / 2 && y > headerH ? -headerH : 0, true);
    }, 140);
    updateFloat();
    if (S.browse === 'waterfall' && !state.loading && scroller.scrollHeight - y - scroller.clientHeight < 700) loadMore();
  }, { passive: true });

  const updateFloat = () => {
    const paged = S.browse !== 'waterfall';
    floatbar.classList.toggle('hide', !paged || !content.firstElementChild || content.querySelector('.empty'));
    $('.fpill.top', floatbar).classList.toggle('gone', scroller.scrollTop < 240);
    fab.classList.toggle('show', !paged && scroller.scrollTop > 900);
    $('.pg', floatbar).innerHTML = `<b>${cur().page}</b> / ${totalPages}`;
    $('[data-prev]', floatbar).disabled = cur().page <= 1;
    $('[data-next]', floatbar).disabled = cur().page >= totalPages;
  };

  const updateToolrow = () => {
    if (!isDiscover) return;
    $('[data-sort] .lbl', pane).textContent = SORTS.find((s) => s.id === cur().sort).label;
    const n = filterCount();
    const badge = $('[data-filter] .n', pane);
    badge.hidden = !n;
    badge.textContent = n;
    $('[data-filter]', pane).classList.toggle('on', n > 0);
    $$('[data-mode]', pane).forEach((b) => b.classList.toggle('on', b.dataset.mode === (S.browse === 'waterfall' ? 'waterfall' : 'paged')));
  };

  const renderItems = (page) => {
    const st = cur();
    if (state.sub === 'image') return masonryHtml(genImages(feed + st.sort + st.tags.join(), page, 20));
    const sort = isDiscover ? st.sort : 'date';
    const videos = genVideos(feed + (st.tags.length ? st.tags.join() : '') + (st.year || ''), page, 24, sort);
    const showDivider = page === 1 && (!isDiscover || sort === 'date') && !st.tags.length && !st.year;
    return videoListHtml(videos, { divider: showDivider ? (isDiscover ? 6 : 4) : -1, dividerText: isDiscover ? '今天 08:12' : '昨天 23:40' });
  };

  const footHtml = () => (S.browse === 'waterfall' ? ''
    : `<div class="endnote">第 ${cur().page} 页，共 ${totalPages} 页</div><div class="pager-foot">${cur().page > 1 ? `<button class="btn outlined neutral rp" data-prev>${ic('chevron_left')}上一页</button>` : ''}${cur().page < totalPages ? `<button class="btn tonal rp" data-next>下一页${ic('chevron_right')}</button>` : ''}</div>`);

  const load = async ({ scrollTop = true } = {}) => {
    const st = cur();
    state.loading = true;
    content.innerHTML = skeletonHtml(state.sub === 'image' ? 'masonry' : S.layout);
    foot.innerHTML = '';
    if (scrollTop) { scroller.scrollTop = 0; showHeader(); }
    updateFloat();
    await wait(520);
    state.loading = false;
    if (S.failNext) {
      setState({ failNext: false });
      content.innerHTML = errorHtml('连接 iwara.tv 超时，请检查网络后重试。');
      $('[data-retry]', content).onclick = () => load();
      updateFloat();
      return;
    }
    content.innerHTML = renderItems(st.page);
    content.firstElementChild.classList.add('fade-in');
    st.loaded = st.page;
    foot.innerHTML = footHtml();
    updateFloat();
  };

  const loadMore = async () => {
    const st = cur();
    if (st.loaded >= totalPages) return;
    state.loading = true;
    foot.innerHTML = `<div class="endnote spin" style="color:var(--primary)">${SPINNER}</div>`;
    await wait(650);
    st.loaded += 1;
    st.page = st.loaded;
    const block = el(`<div style="margin-top:12px">${renderItems(st.loaded)}</div>`);
    content.appendChild(block);
    block.classList.add('fade-in');
    foot.innerHTML = '';
    state.loading = false;
    updateFloat();
  };

  const goPage = (page) => {
    cur().page = clamp(page, 1, totalPages);
    load();
  };

  const switchSub = (sub) => {
    if (sub === state.sub) { scrollToTop(); return; }
    cur().html = content.innerHTML;
    cur().foot = foot.innerHTML;
    cur().scroll = scroller.scrollTop;
    state.sub = sub;
    $$('.ptab', pane).forEach((t) => t.classList.toggle('on', t.dataset.sub === sub));
    moveIndicator($('.ptabs', pane));
    updateToolrow();
    if (cur().html) {
      content.innerHTML = cur().html;
      foot.innerHTML = cur().foot;
      content.firstElementChild?.classList.add('pane-in');
      scroller.scrollTop = cur().scroll;
      showHeader();
      updateFloat();
    } else load();
  };

  const scrollToTop = () => {
    scroller.scrollTo({ top: 0, behavior: 'smooth' });
    showHeader();
  };

  /* 交互 */
  pane.addEventListener('click', (e) => {
    const t = e.target;
    if (t.closest('[data-sub]')) switchSub(t.closest('[data-sub]').dataset.sub);
    else if (t.closest('[data-top]')) scrollToTop();
    else if (t.closest('[data-prev]')) goPage(cur().page - 1);
    else if (t.closest('[data-next]')) goPage(cur().page + 1);
    else if (t.closest('[data-jump]')) openJumpDialog();
    else if (t.closest('[data-sort]')) {
      openMenu(t.closest('[data-sort]'), SORTS.map((s) => ({
        label: s.label, checked: s.id === cur().sort,
        onClick: () => { cur().sort = s.id; cur().page = 1; updateToolrow(); load(); },
      })), { align: 'left' });
    } else if (t.closest('[data-filter]')) openFilterSheet();
    else if (t.closest('[data-mode]')) {
      const mode = t.closest('[data-mode]').dataset.mode;
      if ((S.browse === 'waterfall') === (mode === 'waterfall')) return;
      setState({ browse: mode });
    }
  });

  const openJumpDialog = () => openDialog({
    title: '跳到第几页？',
    body: `<div class="field"><label>页码</label><input type="number" min="1" max="${totalPages}" value="${cur().page}" inputmode="numeric"></div><div class="help">共 ${totalPages} 页</div>`,
    actions: [{ label: '取消' }, {
      label: '跳转',
      onClick: (_, dialog) => {
        const value = Number($('input', dialog).value);
        if (!value || value < 1 || value > totalPages) {
          $('.field', dialog).classList.add('err');
          $('.help', dialog).classList.add('err');
          $('.help', dialog).textContent = `请输入 1 到 ${totalPages} 之间的页码`;
          return false;
        }
        goPage(value);
        return true;
      },
    }],
    onMount: (dialog) => { const input = $('input', dialog); setTimeout(() => { input.focus(); input.select(); }, 250); },
  });

  const openFilterSheet = () => {
    const st = cur();
    const draft = { tags: [...st.tags], year: st.year, month: st.month };
    const years = ['2025', '2024', '2023', '2022', '2021'];
    const body = () => `<div style="padding:0 24px 8px">
      <div class="t-ts c-v" style="margin:4px 0 10px">标签</div>
      <div class="tags" style="margin:0" data-tags>${draft.tags.map((id) => `<span class="chip on" data-rm="${id}">${esc(tagById(id).zh)}${ic('close', 'x')}</span>`).join('')}
        <span class="chip plain rp" data-addtag>${ic('add')}添加标签</span></div>
      <div class="t-ts c-v" style="margin:20px 0 10px">发布日期</div>
      <div class="tags" style="margin:0">${['不限', ...years].map((y) => `<button class="chip plain rp ${(draft.year || '不限') === y ? 'on' : ''}" data-year="${y}">${y === '不限' ? y : `${y} 年`}</button>`).join('')}</div>
      ${draft.year ? `<div class="t-ts c-v" style="margin:20px 0 10px">月份</div><div class="tags" style="margin:0">${['全年', ...Array.from({ length: 12 }, (_, i) => `${i + 1}`)].map((m) => `<button class="chip plain rp ${(draft.month || '全年') === m ? 'on' : ''}" data-month="${m}" style="min-width:52px;justify-content:center">${m === '全年' ? m : `${m} 月`}</button>`).join('')}</div>` : ''}
    </div>`;
    openSheet({
      title: '筛选',
      body: body(),
      foot: '<button class="btn outlined neutral rp" data-clear>清空</button><button class="btn filled rp" data-ok>确认</button>',
      onMount: (sheet, item) => {
        const rerender = () => { $('.sh-body', sheet).innerHTML = body(); };
        sheet.addEventListener('click', (e) => {
          const t = e.target;
          if (t.closest('[data-rm]')) { draft.tags = draft.tags.filter((id) => id !== t.closest('[data-rm]').dataset.rm); rerender(); }
          else if (t.closest('[data-year]')) { const y = t.closest('[data-year]').dataset.year; draft.year = y === '不限' ? null : y; draft.month = null; rerender(); }
          else if (t.closest('[data-month]')) { const m = t.closest('[data-month]').dataset.month; draft.month = m === '全年' ? null : m; rerender(); }
          else if (t.closest('[data-addtag]')) pickTag((id) => { if (!draft.tags.includes(id)) draft.tags.push(id); rerender(); });
          else if (t.closest('[data-clear]')) { draft.tags = []; draft.year = null; draft.month = null; rerender(); }
          else if (t.closest('[data-ok]')) {
            Object.assign(st, draft, { page: 1 });
            item.close();
            updateToolrow();
            load();
          }
        });
      },
    });
  };

  pullToRefresh(scroller, pane, async () => {
    cur().page = 1;
    await load({ scrollTop: false });
    snack(isDiscover ? '已刷新' : '订阅已更新到最新');
  });

  document.addEventListener('snack', (e) => { floatbar.classList.toggle('lift', e.detail); fab.classList.toggle('lift', e.detail); });

  const unsub = onState((patch) => {
    if ('layout' in patch && state.sub === 'video') { state.video.html = ''; load({ scrollTop: false }); }
    if ('browse' in patch) { state.video.html = ''; state.image.html = ''; cur().page = 1; updateToolrow(); load(); }
    if ('account' in patch) { $('.acts-slot', pane).innerHTML = topActions(); }
  });

  updateToolrow();
  load();
  requestAnimationFrame(() => moveIndicator($('.ptabs', pane)));
  return { el: pane, scrollToTop, onShow: () => moveIndicator($('.ptabs', pane)), destroy: unsub };
};

/* 从标签词库里挑一个标签（筛选与搜索共用） */
const pickTag = (onPick) => {
  const list = (q) => TAGS.filter((t) => !q || [t.id, t.zh, t.ja, t.en || ''].some((s) => s.toLowerCase().includes(q.toLowerCase())))
    .map((t) => `<button class="sugg rp" data-tag="${t.id}">${ic('sell')}<span class="k">${esc(t.zh)}</span><span class="kind">${esc(t.ja === t.zh ? t.id : t.ja)}</span></button>`).join('') || emptyHtml('search_off', '词库里没有这个标签');
  openSheet({
    title: '添加标签',
    body: `<div style="padding:0 16px 8px"><div class="field" style="height:48px;border-radius:24px;background:var(--sc-high);border:0">${ic('search')}<input placeholder="中文、日文或标签 ID" autocomplete="off"></div></div><div data-list>${list('')}</div>`,
    onMount: (sheet, item) => {
      const input = $('input', sheet);
      input.addEventListener('input', () => { $('[data-list]', sheet).innerHTML = list(input.value.trim()); });
      sheet.addEventListener('click', (e) => {
        const b = e.target.closest('[data-tag]');
        if (b) { item.close(); onPick(b.dataset.tag); }
      });
    },
  });
};

/* ---------- 库 ---------- */
const LibraryPane = () => {
  const pane = el(`<div class="pane" data-pane="library">
    <div style="height:var(--status-h);flex:none"></div>
    <div class="appbar root"><div class="title">库</div><span class="acts-slot" style="display:flex">${topActions()}</span></div>
    <div class="scroller" data-body></div></div>`);
  const body = $('[data-body]', pane);
  liftOnScroll(body, $('.appbar', pane));
  const render = () => {
    const last = HISTORY[0].items[0].video;
    body.innerHTML = `
      <div class="gh">离线</div>
      <div class="li rp tall" role="button" data-go="tasks"><span class="lead">${ic('download')}</span><div class="tx"><div class="h">下载</div><div class="s" data-dlsum></div><div class="lbar" data-dlbar><div class="lp"><i></i></div><span class="t-lm"></span></div></div>${ic('chevron_right', 'trail')}</div>
      <div class="li rp tall" role="button" data-go="downloaded"><span class="lead">${ic('download_done')}</span><div class="tx"><div class="h">已下载</div><div class="s">${DOWNLOADED.length} 个视频 · 占用 7.2 GB</div></div>${ic('chevron_right', 'trail')}</div>
      <div class="li rp tall" role="button" data-go="import"><span class="lead">${ic('drive_folder_upload')}</span><div class="tx"><div class="h">导入本地视频</div><div class="s">从任意文件夹扫描 Iwara 视频</div></div>${ic('chevron_right', 'trail')}</div>
      <div class="gh">记录</div>
      <div class="li rp tall" role="button" data-go="history"><span class="lead">${ic('history')}</span><div class="tx"><div class="h">历史</div><div class="s clamp1">${HISTORY.some((g) => g.items.length) ? `最近：${esc(last.title)} · 5 分钟前` : '还没有观看记录'}</div></div>${ic('chevron_right', 'trail')}</div>
      ${loggedIn() ? `<div class="gh">收藏</div>
      <div class="li rp tall" role="button" data-go="playlists"><span class="lead">${ic('playlist_play')}</span><div class="tx"><div class="h">播单</div><div class="s">${PLAYLISTS.length} 个播单</div></div>${ic('chevron_right', 'trail')}</div>
      <div class="li rp tall" role="button" data-go="favorites"><span class="lead">${ic('favorite')}</span><div class="tx"><div class="h">最爱</div><div class="s">1,204 个作品</div></div>${ic('chevron_right', 'trail')}</div>` : ''}
      <div style="height:calc(var(--nav-h) + var(--gesture-h) + 24px)"></div>`;
    updateDownloads();
  };
  const updateDownloads = () => {
    const sum = $('[data-dlsum]', body);
    if (!sum) return;
    const info = DownloadSim.summary();
    sum.textContent = info.running ? `${info.running} 个任务下载中 · 剩余约 ${info.eta}` : info.waiting ? `${info.waiting} 个任务等待中` : '没有进行中的任务';
    $('[data-dlbar]', body).style.display = info.running ? '' : 'none';
    $('[data-dlbar] i', body).style.width = `${info.percent}%`;
    $('[data-dlbar] .t-lm', body).textContent = `${info.percent}%`;
  };
  document.addEventListener('downloads', updateDownloads);
  onState((patch) => { if ('account' in patch) { $('.acts-slot', pane).innerHTML = topActions(); render(); } });
  render();
  return { el: pane, scrollToTop: () => body.scrollTo({ top: 0, behavior: 'smooth' }), onShow: render };
};

/* ---------- 我的 ---------- */
const ACCOUNT_TEXT = {
  ok: null,
  restoring: { s: '正在恢复登录…', cls: '' },
  failed: { s: '恢复登录失败 · 点按重试', cls: 'warn' },
  expired: { s: '登录已过期 · 点按重新登录', cls: 'warn' },
  none: { s: '登录后可以订阅作者、收藏和发表评论', cls: '' },
};
const MePane = () => {
  const pane = el(`<div class="pane" data-pane="me">
    <div style="height:var(--status-h);flex:none"></div>
    <div class="appbar root"><div class="title">我的</div><span class="acts-slot" style="display:flex">${topActions()}</span></div>
    <div class="scroller" data-body></div></div>`);
  const body = $('[data-body]', pane);
  liftOnScroll(body, $('.appbar', pane));
  const render = () => {
    const state = ACCOUNT_TEXT[S.account];
    const profile = S.account === 'none'
      ? `<button class="profile rp" data-act="login"><span class="av s56" style="background:var(--sc-highest);color:var(--on-surface-variant)">${ic('person')}</span><div class="tx grow"><div class="h">未登录</div><div class="s">${state.s}</div></div><span class="btn filled small">登录</span></button>`
      : `<button class="profile rp ${state?.cls || ''}" data-act="${S.account === 'ok' ? 'mine' : S.account}">${avatar('me', 's56')}<div class="tx grow"><div class="h">${esc(ME.name)}</div><div class="s">${state ? (S.account === 'restoring' ? `<span class="spin" style="display:inline-flex;vertical-align:-5px;margin-right:4px;color:var(--primary)">${SPINNER.replace('spinner', 'spinner" style="width:16px;height:16px')}</span>` : '') + state.s : `@${ME.user} · 查看我的主页`}</div></div>${ic('chevron_right', 'c-v')}</button>`;
    body.innerHTML = `${profile}
      ${S.account !== 'none' ? `<div class="stats3">
        <button class="stat rp" data-go="follows" data-tab="following"><span class="n">${FOLLOWING.length + 121}</span><span class="l">关注</span></button>
        <button class="stat rp" data-go="follows" data-tab="fans"><span class="n">${ME.fans}</span><span class="l">粉丝</span></button>
        <button class="stat rp" data-go="friends"><span class="n">${FRIENDS.length + 4}</span><span class="l">好友</span>${FRIEND_REQ.length ? `<span class="req">${FRIEND_REQ.length}</span>` : ''}</button>
      </div>` : ''}
      <div style="height:12px"></div>
      <div class="li rp tall" role="button" data-go="blocklist"><span class="lead">${ic('block')}</span><div class="tx"><div class="h">黑名单</div><div class="s">本机屏蔽 ${BLOCKED.length} 位作者</div></div>${ic('chevron_right', 'trail')}</div>
      <div class="li rp tall" role="button" data-go="settings"><span class="lead">${ic('settings')}</span><div class="tx"><div class="h">设置</div><div class="s">外观与浏览、播放器、下载与存储</div></div>${ic('chevron_right', 'trail')}</div>
      <div class="li rp tall" role="button" data-go="settings-cat" data-cat="about"><span class="lead">${ic('info')}</span><div class="tx"><div class="h">关于与更新</div><div class="s">${S.hasUpdate ? '<span class="c-p">发现新版本 1.7.0</span>' : '当前版本 1.6.0 · 已是最新'}</div></div>${ic('chevron_right', 'trail')}</div>
      ${S.account !== 'none' ? `<div class="li rp tall danger" role="button" data-act="logout"><span class="lead">${ic('logout')}</span><div class="tx"><div class="h">退出登录</div><div class="s">退出后订阅、播单和最爱不可用</div></div></div>` : ''}
      <div style="height:calc(var(--nav-h) + var(--gesture-h) + 24px)"></div>`;
  };
  body.addEventListener('click', (e) => {
    const act = e.target.closest('[data-act]')?.dataset.act;
    if (!act) return;
    if (act === 'login' || act === 'expired') Nav.push('login');
    else if (act === 'mine') Nav.push('author', { id: 'me' });
    else if (act === 'failed') {
      setState({ account: 'restoring' });
      setTimeout(() => { setState({ account: 'ok' }); snack('已恢复登录'); }, 1400);
    } else if (act === 'logout') {
      openDialog({
        title: '退出登录？',
        text: '退出后订阅、播单和最爱不可用。已下载的视频和本机历史不受影响。',
        actions: [{ label: '取消' }, { label: '退出登录', danger: true, onClick: () => { setState({ account: 'none' }); snack('已退出登录'); } }],
      });
    }
  });
  onState((patch) => { if ('account' in patch || 'hasUpdate' in patch) { $('.acts-slot', pane).innerHTML = topActions(); render(); } });
  render();
  return { el: pane, scrollToTop: () => body.scrollTo({ top: 0, behavior: 'smooth' }), onShow: render };
};

/* ---------- 根页面：底部导航 ---------- */
const NAV_ITEMS = [
  { id: 'discover', icon: 'explore', label: '发现' },
  { id: 'subs', icon: 'subscriptions', label: '订阅' },
  { id: 'library', icon: 'video_library', label: '库' },
  { id: 'me', icon: 'person', label: '我的' },
];
const Root = {
  current: 'discover',
  panes: {},
  page: null,
  create(id) {
    if (id === 'discover') return FeedPane('discover');
    if (id === 'subs') return FeedPane('subs');
    if (id === 'library') return LibraryPane();
    return MePane();
  },
  select(id, { instant = false } = {}) {
    if (id === 'subs' && !loggedIn()) id = 'discover';
    const container = $('.panes', this.page);
    if (id === this.current && this.panes[id]) { this.panes[id].scrollToTop(); return; }
    const old = this.panes[this.current];
    if (!this.panes[id]) {
      this.panes[id] = this.create(id);
      container.appendChild(this.panes[id].el);
    }
    const next = this.panes[id];
    this.current = id;
    $$('.navbar .ni', this.page).forEach((n) => n.classList.toggle('on', n.dataset.tab === id));
    if (old && old !== next) {
      if (instant) old.el.hidden = true;
      else old.el.animate([{ opacity: 1 }, { opacity: 0 }], { duration: 90, easing: 'linear' }).onfinish = () => { old.el.hidden = true; };
    }
    next.el.hidden = false;
    if (!instant && old !== next) next.el.animate([{ opacity: 0, transform: 'scale(.98)' }, { opacity: 1, transform: 'none' }], { duration: 260, delay: 80, easing: EASE_ENTER, fill: 'backwards' });
    next.onShow?.();
  },
};

Screens.root = () => {
  const page = el(`<div><div class="panes" style="position:absolute;inset:0"></div>
    <nav class="navbar" role="navigation">${NAV_ITEMS.map((n) => `<button class="ni" data-tab="${n.id}" aria-label="${n.label}"><span class="pill rp">${ic(n.icon)}</span><span class="lbl">${n.label}</span></button>`).join('')}</nav></div>`);
  Root.page = page;
  Root.panes = {};
  Root.current = 'discover';
  const syncNav = () => {
    $('.navbar [data-tab="subs"]', page).classList.toggle('gone', !loggedIn());
    if (!loggedIn() && Root.current === 'subs') Root.select('discover', { instant: true });
  };
  $('.navbar', page).addEventListener('click', (e) => {
    const item = e.target.closest('[data-tab]');
    if (item) Root.select(item.dataset.tab);
  });
  onState((patch) => { if ('account' in patch) syncNav(); });
  syncNav();
  Root.select('discover', { instant: true });
  return {
    el: page,
    onShow: () => { Root.panes[Root.current]?.onShow?.(); refreshBadges(); },
    onBack: () => {
      if (Root.current !== 'discover') { Root.select('discover'); return true; }
      return false;
    },
  };
};

/* ---------- 搜索：打开时、输入时、看结果时 ---------- */
const DATE_OPTIONS = ['近 7 天', '近 30 天', '近 1 年', '今年'];
Screens.search = (params) => {
  const state = {
    type: 'video', chips: [], text: '', phase: 'open', sort: 'popularity', exact: false, date: null,
  };
  if (params.tag) { state.chips.push({ k: 'tag', v: tagById(params.tag).zh, id: params.tag }); state.phase = 'results'; }
  const page = el(`<div>
    <div class="sbar"><button class="ib rp" data-back aria-label="返回">${ic('arrow_back')}</button>
      <div class="sin"><span data-chips style="display:contents"></span><input placeholder="关键词或标签" autocomplete="off" enterkeyhint="search" aria-label="搜索"></div>
      <button class="ib rp" data-clear aria-label="清除" hidden>${ic('close')}</button></div>
    <div class="stype" role="tablist">${[['video', '视频'], ['image', '图片'], ['user', '用户']].map(([id, label]) => `<button class="chip plain rp" data-type="${id}">${label}</button>`).join('')}</div>
    <div class="scroller" data-body></div></div>`);
  const input = $('input', page);
  const body = $('[data-body]', page);
  const chipsHost = $('[data-chips]', page);

  const renderChips = () => {
    chipsHost.innerHTML = state.chips.map((c, i) => `<span class="qchip"><i>${c.k}</i>${esc(c.v)}<span class="ms rp" data-rmchip="${i}">close</span></span>`).join('');
    $('[data-clear]', page).hidden = !state.chips.length && !state.text;
    input.placeholder = state.chips.length ? '' : '关键词或标签';
  };
  const renderTypes = () => $$('[data-type]', page).forEach((b) => b.classList.toggle('on', b.dataset.type === state.type));

  const openPhase = () => `
    <div class="secttl" style="padding-top:16px"><span>最近搜索</span>${RECENT_SEARCH.length ? '<button class="tbtn rp" data-clearrecent>清除</button>' : ''}</div>
    ${RECENT_SEARCH.length ? `<div class="recent">${RECENT_SEARCH.map((q) => `<button class="chip plain rp" data-recent="${esc(q)}" style="padding-left:8px">${ic('history')}${esc(q)}</button>`).join('')}</div>` : '<div class="t-bm c-v" style="padding:4px 16px">搜索过的关键词会保存在本机。</div>'}
    <div class="secttl"><span>标签</span></div>
    <div class="recent">${TAGS.slice(0, 12).map((t) => `<button class="chip plain rp" data-addtag="${t.id}">${esc(t.zh)}</button>`).join('')}</div>
    <div class="hint">输入 <code>tag:</code> 添加标签，<code>date:</code> 选择日期范围，用 <code>"…"</code> 精确匹配。标签支持中文、日文译名和原始 ID。</div>`;

  const highlight = (text, q) => {
    const i = text.toLowerCase().indexOf(q.toLowerCase());
    return i < 0 ? esc(text) : `${esc(text.slice(0, i))}<mark>${esc(text.slice(i, i + q.length))}</mark>${esc(text.slice(i + q.length))}`;
  };
  const typingPhase = () => {
    const raw = state.text.trim();
    const lower = raw.toLowerCase();
    if (lower.startsWith('date:')) {
      return `<div class="gh c-v">日期范围</div>${DATE_OPTIONS.map((d) => `<button class="sugg rp" data-date="${d}">${ic('date_range')}<span class="k">${d}</span></button>`).join('')}
        <button class="sugg rp" data-date="custom">${ic('edit_calendar')}<span class="k">自定义…</span></button>`;
    }
    const q = lower.startsWith('tag:') ? raw.slice(4).trim() : raw;
    const matches = q ? TAGS.filter((t) => [t.id, t.zh, t.ja, t.en || ''].some((s) => s.toLowerCase().includes(q.toLowerCase()))).slice(0, 6) : TAGS.slice(0, 6);
    const tagRows = matches.map((t) => {
      const shown = [t.ja, t.zh, t.id].find((s) => s.toLowerCase().includes(q.toLowerCase())) || t.zh;
      return `<button class="sugg rp" data-addtag="${t.id}">${ic('sell')}<span class="k">tag: ${highlight(shown, q)}${shown !== t.zh ? `<span class="c-v t-bm">（${esc(t.zh)}）</span>` : ''}</span><span class="kind">${shown === t.zh ? '标签' : '同一标签'}</span></button>`;
    }).join('');
    const keyword = !lower.startsWith('tag:') && raw ? `<button class="sugg rp" data-submit>${ic('search')}<span class="k">${esc(raw)}</span><span class="kind">作为关键词</span></button>` : '';
    return `${tagRows}${keyword}${!tagRows && !keyword ? emptyHtml('sell', '词库里没有匹配的标签') : ''}
      <div class="hint">输入 <code>tag:</code> 添加标签，<code>date:</code> 选择日期范围，用 <code>"…"</code> 精确匹配。</div>`;
  };

  const resultsPhase = () => {
    const n = (state.date ? 1 : 0) + (state.exact ? 1 : 0);
    const tool = state.type === 'user' ? '' : `<div class="toolrow" style="padding-left:16px">
      <button class="chip rp" data-rsort>${ic('sort')}<span>${SORTS.find((s) => s.id === state.sort)?.label || '相关'}</span>${ic('arrow_drop_down', 's18')}</button>
      <button class="chip rp ${n ? 'on' : ''}" data-rfilter>${ic('tune')}<span>筛选</span>${n ? `<span class="n">${n}</span>` : ''}</button>
      <span class="t-bs c-v" style="margin-left:auto">约 ${state.type === 'video' ? '1,284' : '326'} 个结果</span></div>`;
    return `${tool}<div data-results>${skeletonHtml(state.type === 'image' ? 'masonry' : state.type === 'user' ? 'list' : S.layout)}</div><div style="height:calc(var(--gesture-h) + 24px)"></div>`;
  };
  const fillResults = async () => {
    const host = $('[data-results]', body);
    await wait(450);
    if (!host.isConnected) return;
    const seedKey = state.chips.map((c) => c.v).join() + state.text + state.sort + (state.date || '');
    if (state.type === 'video') host.innerHTML = videoListHtml(genVideos(`search${seedKey}`, 1, 16, state.sort));
    else if (state.type === 'image') host.innerHTML = masonryHtml(genImages(`search${seedKey}`, 1, 14));
    else host.innerHTML = AUTHORS.slice(0, 7).map((a) => `<div class="urow rp" role="button" data-go="author" data-id="${a.id}">${avatar(a.id, 's48')}<div class="tx grow"><div class="h clamp1">${esc(a.name)}</div><div class="s">@${a.user} · ${a.fans} 粉丝</div></div>${followButton(a.id)}</div>`).join('');
    host.firstElementChild?.classList.add('fade-in');
  };

  const render = () => {
    renderChips();
    renderTypes();
    $('.stype', page).style.display = state.phase === 'typing' ? 'none' : '';
    if (state.phase === 'open') body.innerHTML = openPhase();
    else if (state.phase === 'typing') body.innerHTML = typingPhase();
    else { body.innerHTML = resultsPhase(); fillResults(); }
  };

  const submit = () => {
    const raw = state.text.trim();
    if (!raw && !state.chips.length) return;
    if (raw) {
      const i = RECENT_SEARCH.indexOf(raw);
      if (i >= 0) RECENT_SEARCH.splice(i, 1);
      RECENT_SEARCH.unshift(raw);
      if (RECENT_SEARCH.length > 8) RECENT_SEARCH.pop();
    }
    state.phase = 'results';
    input.blur();
    render();
  };
  const addTag = (id) => {
    if (!state.chips.some((c) => c.id === id)) state.chips.push({ k: 'tag', v: tagById(id).zh, id });
    state.text = '';
    input.value = '';
    state.phase = 'typing';
    render();
    input.focus();
  };
  const setDate = (label) => {
    state.chips = state.chips.filter((c) => c.k !== 'date');
    state.chips.push({ k: 'date', v: label });
    state.date = label;
    state.text = '';
    input.value = '';
    render();
    input.focus();
  };

  input.addEventListener('input', () => {
    state.text = input.value;
    state.phase = state.text || document.activeElement === input ? 'typing' : 'open';
    render();
  });
  input.addEventListener('focus', () => { if (state.phase === 'results') { state.phase = 'typing'; render(); } });
  input.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') { e.preventDefault(); submit(); }
    if (e.key === 'Backspace' && !input.value && state.chips.length) {
      const removed = state.chips.pop();
      if (removed.k === 'date') state.date = null;
      render();
    }
  });

  page.addEventListener('click', (e) => {
    const t = e.target;
    const rm = t.closest('[data-rmchip]');
    if (rm) {
      const removed = state.chips.splice(Number(rm.dataset.rmchip), 1)[0];
      if (removed?.k === 'date') state.date = null;
      if (!state.chips.length && !state.text) state.phase = 'open';
      render();
      return;
    }
    if (t.closest('[data-clear]')) { state.chips = []; state.text = ''; input.value = ''; state.date = null; state.phase = 'open'; render(); input.focus(); }
    else if (t.closest('[data-type]')) { state.type = t.closest('[data-type]').dataset.type; if (state.phase === 'results') render(); else renderTypes(); }
    else if (t.closest('[data-recent]')) { state.text = t.closest('[data-recent]').dataset.recent; input.value = state.text; submit(); }
    else if (t.closest('[data-clearrecent]')) { RECENT_SEARCH.splice(0); render(); }
    else if (t.closest('[data-addtag]')) addTag(t.closest('[data-addtag]').dataset.addtag);
    else if (t.closest('[data-date]')) {
      const d = t.closest('[data-date]').dataset.date;
      if (d === 'custom') openDateRange((label) => setDate(label)); else setDate(d);
    } else if (t.closest('[data-submit]')) submit();
    else if (t.closest('[data-rsort]')) {
      openMenu(t.closest('[data-rsort]'), [{ id: 'popularity', label: '相关' }, ...SORTS.filter((s) => s.id !== 'popularity')].map((s) => ({
        label: s.label, checked: s.id === state.sort, onClick: () => { state.sort = s.id; render(); },
      })), { align: 'left' });
    } else if (t.closest('[data-rfilter]')) openResultFilter();
  });

  const openDateRange = (onPick) => openSheet({
    title: '自定义日期范围',
    body: `<div style="padding:4px 24px 8px;display:flex;flex-direction:column;gap:16px">
      <div class="field"><label>开始日期</label><input value="2024-10-01"></div>
      <div class="field"><label>结束日期</label><input value="2024-12-15"></div></div>`,
    foot: '<button class="btn outlined neutral rp" data-x>取消</button><button class="btn filled rp" data-ok>确认</button>',
    onMount: (sheet, item) => {
      $('[data-x]', sheet).onclick = () => item.close();
      $('[data-ok]', sheet).onclick = () => { const [a, b] = $$('input', sheet).map((i) => i.value.slice(5).replace('-', '/')); item.close(); onPick(`${a} 至 ${b}`); };
    },
  });

  const openResultFilter = () => {
    const draft = { date: state.date, exact: state.exact };
    const body2 = () => `<div style="padding:0 24px 12px">
      <div class="t-ts c-v" style="margin:4px 0 10px">日期</div>
      <div class="tags" style="margin:0">${['不限', ...DATE_OPTIONS].map((d) => `<button class="chip plain rp ${(draft.date || '不限') === d ? 'on' : ''}" data-d="${d}">${d}</button>`).join('')}
        <button class="chip rp ${draft.date && !DATE_OPTIONS.includes(draft.date) ? 'on' : ''}" data-d="custom">${ic('date_range')}${draft.date && !DATE_OPTIONS.includes(draft.date) ? esc(draft.date) : '自定义'}</button></div>
      <div class="srow" style="padding:16px 0 0"><div class="tx"><div class="h" style="display:flex;align-items:center;gap:4px">精确匹配<button class="ib rp" data-help style="width:32px;height:32px">${ic('help', 's18')}</button></div><div class="s">按完整词组搜索中文、日文关键词</div></div><span class="sw ${draft.exact ? 'on' : ''}" role="switch" data-exact></span></div></div>`;
    openSheet({
      title: '筛选',
      body: body2(),
      foot: '<button class="btn outlined neutral rp" data-clearf>清空</button><button class="btn filled rp" data-ok>确认</button>',
      onMount: (sheet, item) => {
        const rerender = () => { $('.sh-body', sheet).innerHTML = body2(); };
        sheet.addEventListener('click', (e) => {
          const t = e.target;
          if (t.closest('[data-d]')) {
            const d = t.closest('[data-d]').dataset.d;
            if (d === 'custom') openDateRange((label) => { draft.date = label; rerender(); });
            else { draft.date = d === '不限' ? null : d; rerender(); }
          } else if (t.closest('[data-exact]')) { draft.exact = toggleSwitch(t.closest('[data-exact]')); }
          else if (t.closest('[data-help]')) {
            openDialog({ title: '什么是精确匹配？', text: '默认会把中文、日文关键词拆成单字或词语分别匹配，结果更多但可能不相关。打开后，只返回标题或简介里包含完整词组的作品，例如「千本桜」不会匹配到只含「桜」的作品。', actions: [{ label: '知道了' }] });
          } else if (t.closest('[data-clearf]')) { draft.date = null; draft.exact = false; rerender(); }
          else if (t.closest('[data-ok]')) {
            state.date = draft.date;
            state.exact = draft.exact;
            state.chips = state.chips.filter((c) => c.k !== 'date');
            if (draft.date) state.chips.push({ k: 'date', v: draft.date });
            item.close();
            render();
          }
        });
      },
    });
  };

  render();
  if (state.phase !== 'results') setTimeout(() => input.focus(), 460);
  return {
    el: page,
    onBack: () => {
      if (state.phase === 'typing' && (state.text || state.chips.length) && document.activeElement === input) { input.blur(); state.phase = state.chips.length || state.text ? 'results' : 'open'; render(); return true; }
      return false;
    },
  };
};
