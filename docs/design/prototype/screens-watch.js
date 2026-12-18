/* 观看相关页面：视频详情、播放器、评论、作者主页、图片详情。 */
'use strict';

const fmtTime = (sec) => fmtDur(Math.max(0, Math.floor(sec)));
const END_MODES = [
  { id: 'stop', icon: 'repeat', label: '播完后停止' },
  { id: 'repeat', icon: 'repeat_one', label: '单个循环' },
  { id: 'next', icon: 'queue_play_next', label: '播完后自动播放下一个' },
];
const SPEEDS = [0.5, 0.75, 1, 1.25, 1.5, 2];

/* ---------- 播放器（原版结构，新视觉） ---------- */
const createPlayer = (video, { onBack, onToggleFullscreen, hasAdjacent = false }) => {
  const st = {
    t: S.rememberPos && video.progress && video.progress < 1 ? video.progress * video.dur : 0,
    playing: false, loading: true, speed: 1, quality: 'Source', endMode: 'stop',
    ab: null, abStep: 0, fill: false, visible: true, fullscreen: false, ended: false,
  };
  const node = el(`<div class="player loading" role="region" aria-label="播放器">
    <div class="art-host" style="position:absolute;inset:0">${artHtml(video.seed)}</div>
    <div class="seekfx l">${ic('fast_rewind')}<span>10 秒</span></div><div class="seekfx r">${ic('fast_forward')}<span>10 秒</span></div>
    <div class="buffering spin">${SPINNER.replace('spinner', 'spinner" style="width:40px;height:40px')}</div>
    <div class="pmsg"></div>
    <div class="ctl"></div>
    <div class="mini-prog"><i></i></div></div>`);
  const ctl = $('.ctl', node);
  let hideTimer = 0;
  let tickTimer = 0;
  let msgTimer = 0;

  const message = (text) => {
    const box = $('.pmsg', node);
    box.textContent = text;
    box.classList.add('on');
    clearTimeout(msgTimer);
    msgTimer = setTimeout(() => box.classList.remove('on'), 1400);
  };

  const renderControls = () => {
    const fs = st.fullscreen;
    const endMode = END_MODES.find((m) => m.id === st.endMode);
    const playBtn = `<button class="pib rp" data-p="play" aria-label="播放或暂停">${ic(st.ended ? 'replay' : st.playing ? 'pause' : 'play_arrow')}</button>`;
    const slider = `<div class="slider" data-p="slider"><div class="track"><i class="buf"></i>${st.ab ? '<i class="ab"></i>' : ''}<i class="done"></i></div><i class="thumb"></i>
      <div class="seekpv"><div class="pv">${artHtml(video.seed, true)}</div><div class="pt">00:00</div></div></div>`;
    const time = `<span class="ptime" data-p="time"></span>`;
    const speed = `<button class="spd rp" data-p="speed">${st.speed === 1 ? '1.0' : st.speed}x</button>`;
    ctl.innerHTML = `
      <div class="ptop">
        <button class="pib rp" data-p="back" aria-label="返回">${ic('arrow_back')}</button>
        <div class="ptitle">${esc(video.title)}</div>
        ${fs ? `<button class="pib rp" data-p="fit" aria-label="缩放">${ic('fit_screen')}</button>
          <button class="pib rp" data-p="rotate" aria-label="旋转">${ic('screen_rotation')}</button>
          <button class="pib rp ${st.ab ? 'on' : ''}" data-p="ab" aria-label="A-B 循环"><span style="font-size:13px;font-weight:700;letter-spacing:.02em">${st.abStep === 1 ? 'A-' : 'A-B'}</span></button>` : ''}
        <button class="pib rp ${st.endMode !== 'stop' ? 'on' : ''}" data-p="end" aria-label="${endMode.label}">${ic(endMode.icon)}</button>
        <button class="qbtn rp" data-p="quality">${st.quality}</button>
      </div>
      <div class="pbot"><div class="prow">
        ${fs && hasAdjacent ? `<button class="pib rp" data-p="prev" aria-label="上一个">${ic('skip_previous')}</button>` : ''}${playBtn}${fs && hasAdjacent ? `<button class="pib rp" data-p="next" aria-label="下一个">${ic('skip_next')}</button>` : ''}
        ${slider}${time}${speed}
        <button class="pib rp" data-p="fs" aria-label="${fs ? '退出全屏' : '全屏'}">${ic(fs ? 'fullscreen_exit' : 'fullscreen')}</button>
      </div></div>`;
    update();
  };

  const update = () => {
    const f = st.t / video.dur;
    const buf = Math.min(1, f + (st.playing || st.t > 0 ? 0.18 : 0.06));
    $('.done', ctl) && ($('.done', ctl).style.width = `${f * 100}%`);
    $('.buf', ctl) && ($('.buf', ctl).style.width = `${buf * 100}%`);
    $('.thumb', ctl) && ($('.thumb', ctl).style.left = `${f * 100}%`);
    if ($('.ab', ctl) && st.ab) { $('.ab', ctl).style.left = `${(st.ab[0] / video.dur) * 100}%`; $('.ab', ctl).style.width = `${((st.ab[1] - st.ab[0]) / video.dur) * 100}%`; }
    const timeNode = $('[data-p="time"]', ctl);
    if (timeNode) timeNode.textContent = `${fmtTime(st.t)} / ${fmtTime(video.dur)}`;
    $('.mini-prog i', node).style.width = `${f * 100}%`;
    $('.mini-prog', node).style.display = S.minimalProgress ? '' : 'none';
    const playIcon = $('[data-p="play"] .ms', ctl);
    if (playIcon) playIcon.textContent = st.ended ? 'replay' : st.playing ? 'pause' : 'play_arrow';
    node.classList.toggle('playing', st.playing);
    node.classList.toggle('loading', st.loading);
    $('.art-host .art', node).classList.toggle('fit-crop', st.fill);
  };

  const show = () => {
    st.visible = true;
    node.classList.remove('hide-ctl');
    clearTimeout(hideTimer);
    if (st.playing) hideTimer = setTimeout(hide, 3000);
  };
  const hide = () => { st.visible = false; node.classList.add('hide-ctl'); };

  const play = () => {
    if (st.ended) { st.t = 0; st.ended = false; }
    st.playing = true;
    update();
    show();
  };
  const pause = () => { st.playing = false; update(); show(); };

  const tick = () => {
    if (!st.playing || st.loading) return;
    st.t += 0.25 * st.speed;
    if (st.ab && st.abStep === 2 && st.t >= st.ab[1]) st.t = st.ab[0];
    if (st.t >= video.dur) {
      if (st.endMode === 'repeat') { st.t = 0; message('从头播放'); }
      else if (st.endMode === 'next') { st.t = 0; message('即将播放：相关推荐的第一个'); }
      else { st.t = video.dur; st.playing = false; st.ended = true; show(); }
    }
    update();
  };

  /* 进度条拖动与缩略图预览 */
  const dragSlider = (event, slider) => {
    event.stopPropagation();
    slider.setPointerCapture(event.pointerId);
    slider.classList.add('drag');
    clearTimeout(hideTimer);
    const preview = $('.seekpv', slider);
    preview.style.display = S.seekThumb ? '' : 'none';
    const at = (e) => {
      const rect = slider.getBoundingClientRect();
      const f = clamp((e.clientX - rect.left) / rect.width, 0, 1);
      st.t = f * video.dur;
      st.ended = false;
      update();
      $('.pt', preview).textContent = fmtTime(st.t);
      if (S.seekPos === 'follow') { preview.style.left = `${f * 100}%`; preview.style.bottom = ''; }
      else { preview.style.left = '50%'; }
      $('.pv .scene', preview).style.filter = `hue-rotate(${f * 60}deg) brightness(${0.85 + f * 0.3})`;
    };
    at(event);
    const move = (e) => at(e);
    const up = () => {
      slider.classList.remove('drag');
      slider.removeEventListener('pointermove', move);
      slider.removeEventListener('pointerup', up);
      if (st.playing) { st.loading = true; update(); setTimeout(() => { st.loading = false; update(); }, 350); }
      show();
    };
    slider.addEventListener('pointermove', move);
    slider.addEventListener('pointerup', up);
  };

  node.addEventListener('pointerdown', (e) => {
    const slider = e.target.closest('[data-p="slider"]');
    if (slider) dragSlider(e, slider);
  });

  /* 单击切换控件，双击快进快退或暂停 */
  let lastTap = 0;
  let tapTimer = 0;
  node.addEventListener('click', (e) => {
    const action = e.target.closest('[data-p]')?.dataset.p;
    if (action) {
      e.stopPropagation();
      show();
      handle(action, e.target.closest('[data-p]'));
      return;
    }
    if (e.target.closest('.ptop, .pbot')) return;
    const now = performance.now();
    if (now - lastTap < 280) {
      clearTimeout(tapTimer);
      lastTap = 0;
      const rect = node.getBoundingClientRect();
      const x = (e.clientX - rect.left) / rect.width;
      if (S.doubleTapSeek && (x < 0.36 || x > 0.64)) {
        const forward = x > 0.5;
        st.t = clamp(st.t + (forward ? 10 : -10), 0, video.dur);
        const fx = $(forward ? '.seekfx.r' : '.seekfx.l', node);
        fx.classList.remove('go'); void fx.offsetWidth; fx.classList.add('go');
        update();
      } else (st.playing ? pause() : play());
      return;
    }
    lastTap = now;
    tapTimer = setTimeout(() => (st.visible ? hide() : show()), 260);
  });

  const handle = (action, button) => {
    if (action === 'play') st.playing ? pause() : play();
    else if (action === 'back') onBack();
    else if (action === 'fs') onToggleFullscreen();
    else if (action === 'prev' || action === 'next') message(action === 'prev' ? '已经是第一个了' : '下一个：相关推荐的第一个');
    else if (action === 'end') {
      const i = END_MODES.findIndex((m) => m.id === st.endMode);
      st.endMode = END_MODES[(i + 1) % END_MODES.length].id;
      message(END_MODES.find((m) => m.id === st.endMode).label);
      renderControls();
    } else if (action === 'fit') { st.fill = !st.fill; message(st.fill ? '填充屏幕' : '适应屏幕'); update(); }
    else if (action === 'rotate') message('已切换横屏方向');
    else if (action === 'ab') {
      if (st.abStep === 0) { st.abStep = 1; st.ab = [st.t, Math.min(video.dur, st.t + 1)]; message(`A 点：${fmtTime(st.t)}`); }
      else if (st.abStep === 1) { st.abStep = 2; st.ab = [st.ab[0], Math.max(st.t, st.ab[0] + 2)]; message(`A-B 循环：${fmtTime(st.ab[0])} - ${fmtTime(st.ab[1])}`); }
      else { st.abStep = 0; st.ab = null; message('已关闭 A-B 循环'); }
      renderControls();
    } else if (action === 'speed') {
      openMenu(button, SPEEDS.map((s) => ({ label: `${s}x`, checked: s === st.speed, onClick: () => { st.speed = s; renderControls(); message(`${s}x 倍速`); } })));
    } else if (action === 'quality') {
      openMenu(button, [['Source', '原画'], ['540', '540p'], ['360', '360p']].map(([q, label]) => ({
        label, trail: q === 'Source' ? '1.2 GB' : q === '540' ? '320 MB' : '140 MB', checked: q === st.quality,
        onClick: () => { st.quality = q; st.loading = true; renderControls(); setTimeout(() => { st.loading = false; update(); message(`已切换到 ${label}`); }, 600); },
      })));
    }
  };

  renderControls();
  setTimeout(() => {
    st.loading = false;
    if (S.autoPlay) play(); else { update(); show(); }
  }, 750);
  tickTimer = setInterval(tick, 250);

  return {
    el: node,
    setFullscreen(value) { st.fullscreen = value; renderControls(); show(); },
    pause,
    destroy() { clearInterval(tickTimer); clearTimeout(hideTimer); },
  };
};

/* ---------- 横屏全屏 ---------- */
const rotateDevice = (landscape) => {
  const device = $('#device');
  device.style.transition = 'none';
  device.classList.toggle('landscape', landscape);
  fitDevice();
  const base = device.style.transform || '';
  device.animate([{ transform: `${base} rotate(${landscape ? 90 : -90}deg)` }, { transform: base || 'none' }], { duration: 520, easing: EASE_STD });
  requestAnimationFrame(() => { device.style.transition = ''; });
};

Screens.fullscreen = ({ player, onExit }) => {
  const page = el('<div class="fs-page"></div>');
  page.appendChild(player.el);
  return { el: page, bar: () => 'hidden', onBack: () => { onExit(); return true; } };
};

/* ---------- 视频详情 ---------- */
const DESC = '雪夜舞台的布光练习，镜头全部手 K，副歌部分用了慢推。\n模型：神里绫华 v2（配布地址 https://bowlroll.net/file/318204）\n动作：千本桜 Motion · RikuMotion\nRay-MMD 1.5.2 · 天空盒自制 · 60fps 实机渲染';

Screens.video = ({ id }) => {
  const video = VIDEO_REGISTRY.get(id) || genVideos('discover')[0];
  const author = authorById(video.authorId);
  const related = genVideos('related', Number(String(video.seed).slice(-1)) + 1, 10, 'popularity');
  let fullscreen = false;
  let tagMode = 'zh';
  const page = el(`<div>
    <div class="vp-wrap"><div class="vp-slot"></div></div>
    <div class="stabs fill" role="tablist"><button class="stab on rp" data-vt="0"><span class="lb">简介</span></button><button class="stab rp" data-vt="1"><span class="lb">评论</span><span class="cnt">${video.comments}</span></button><i class="ind"></i></div>
    <div class="vtrack" style="flex:1;min-height:0;display:flex;width:200%;transition:transform .4s var(--ease)">
      <div class="scroller" data-intro style="width:50%"></div>
      <div style="width:50%;display:flex;flex-direction:column;min-height:0" data-cpane></div>
    </div></div>`);

  const player = createPlayer(video, {
    onBack: () => (fullscreen ? exitFullscreen() : Nav.back()),
    onToggleFullscreen: () => (fullscreen ? exitFullscreen() : enterFullscreen()),
    hasAdjacent: true,
  });
  $('.vp-slot', page).appendChild(player.el);

  const enterFullscreen = () => {
    fullscreen = true;
    Nav.push('fullscreen', { player, onExit: exitFullscreen }, { animate: false });
    player.setFullscreen(true);
    rotateDevice(true);
  };
  const exitFullscreen = () => {
    fullscreen = false;
    $('.vp-slot', page).appendChild(player.el);
    player.setFullscreen(false);
    Nav.pop({ animated: false });
    rotateDevice(false);
  };

  /* 简介 */
  const intro = $('[data-intro]', page);
  const renderTags = () => video.tags.map((tid) => {
    const t = tagById(tid);
    return `<button class="tag rp" data-tag="${tid}">${esc(tagMode === 'zh' ? t.zh : t.id)}</button>`;
  }).join('') + `<button class="tag tr rp" data-tagmode aria-label="切换标签显示">${ic('translate', 's16')}${tagMode === 'zh' ? '译' : '原'}</button>`;
  const descHtml = esc(DESC).replace(/(https:\/\/[^\s）]+)/, '<a data-link="$1">$1</a>');
  intro.innerHTML = `<div class="dsec">
      <div class="vtitle" data-expand role="button" aria-expanded="false"><span class="grow">${esc(video.title)}</span>${ic('expand_more')}</div>
      <div class="vstat"><span>${ic('play_arrow')}${fmtCount(video.views)} 播放</span><span>${ic('schedule')}${esc(video.time)}</span><span>${ic('hd')}Source · 1080p</span><span class="rp" data-likes style="border-radius:4px;cursor:pointer">${ic('favorite')}<b data-likecount style="font-weight:500">${fmtCount(video.likes)}</b> 人喜欢${ic('chevron_right', 's16')}</span></div>
      <div class="desc-more"><div class="desc">${descHtml}</div></div>
      <div class="acts">
        <button class="act rp ${video.liked ? 'on' : ''}" data-act="like">${ic('favorite')}<span>喜欢</span></button>
        <button class="act rp" data-act="playlist">${ic('playlist_add')}<span>播单</span></button>
        <button class="act rp" data-act="download">${ic('download')}<span>下载</span></button>
        <button class="act rp" data-act="share">${ic('share')}<span>分享</span></button>
      </div>
      <div class="authcard rp" role="button" data-go="author" data-id="${author.id}">${avatar(author.id, 's40')}<div class="grow"><div class="nm"><span class="clamp1">${esc(author.name)}</span></div><div class="sub">${author.fans} 粉丝 · ${author.online}</div></div>${author.id === 'me' ? '' : followButton(author.id)}</div>
      <div class="tags" data-tags>${renderTags()}</div>
    </div>
    <div class="secttl">相关推荐</div>
    <div class="rows">${related.map((v) => videoRow(v)).join('')}</div>
    <div style="height:calc(var(--gesture-h) + 24px)"></div>`;

  intro.addEventListener('click', (e) => {
    const t = e.target;
    if (t.closest('[data-expand]')) {
      const node = t.closest('[data-expand]');
      node.classList.toggle('open');
      node.setAttribute('aria-expanded', node.classList.contains('open'));
    } else if (t.closest('[data-link]')) openExternalLink(t.closest('[data-link]').dataset.link);
    else if (t.closest('[data-tagmode]')) { tagMode = tagMode === 'zh' ? 'id' : 'zh'; $('[data-tags]', intro).innerHTML = renderTags(); }
    else if (t.closest('[data-tag]')) openTagSheet(t.closest('[data-tag]').dataset.tag);
    else if (t.closest('[data-likes]')) openLikesSheet(video);
    else if (t.closest('[data-act]')) {
      const btn = t.closest('[data-act]');
      const act = btn.dataset.act;
      if (act === 'like') {
        if (!loggedIn()) { snack('登录后才能点赞', { action: '登录', onAction: () => Nav.push('login') }); return; }
        video.liked = !video.liked;
        video.likes += video.liked ? 1 : -1;
        btn.classList.toggle('on', video.liked);
        $('.ms', btn).classList.remove('pop'); void btn.offsetWidth;
        if (video.liked) $('.ms', btn).classList.add('pop');
        $('[data-likecount]', intro).textContent = fmtCount(video.likes);
      } else if (act === 'playlist') {
        if (!loggedIn()) { snack('登录后才能使用播单', { action: '登录', onAction: () => Nav.push('login') }); return; }
        openPlaylistSheet(video, btn);
      } else if (act === 'download') openQualitySheet(video);
      else if (act === 'share') snack('作品链接已复制');
    }
  });

  /* 评论 */
  const cpane = $('[data-cpane]', page);
  const comments = CommentThread(cpane, { list: COMMENTS, uploader: video.authorId, placeholder: '发表评论…' });

  const tabs = $('.stabs', page);
  const selectTab = (index) => {
    $$('.stab', tabs).forEach((b) => b.classList.toggle('on', Number(b.dataset.vt) === index));
    moveIndicator(tabs);
    $('.vtrack', page).style.transform = `translateX(${index * -50}%)`;
    if (index === 1) comments.reveal();
    setTimeout(() => Snack.reposition(), 420);
  };
  tabs.addEventListener('click', (e) => { const b = e.target.closest('[data-vt]'); if (b) selectTab(Number(b.dataset.vt)); });
  requestAnimationFrame(() => moveIndicator(tabs));

  return {
    el: page,
    bar: () => 'dark',
    onShow: () => moveIndicator(tabs),
    onDestroy: () => player.destroy(),
    onBack: () => {
      if (fullscreen) { exitFullscreen(); return true; }
      return false;
    },
  };
};

/* ---------- 评论线程（视频评论与作者留言共用） ---------- */
const CommentThread = (container, { list, uploader, placeholder }) => {
  container.innerHTML = `<div class="scroller" data-clist></div>
    <div class="cbar"><div class="grow" style="position:relative;display:flex;align-items:center;gap:6px">
      <span class="qchip" data-replying hidden></span><input placeholder="${esc(placeholder)}" aria-label="${esc(placeholder)}"></div>
      <button class="ib rp" data-send aria-label="发送" disabled>${ic('send')}</button></div>`;
  const scroller = $('[data-clist]', container);
  const input = $('input', container);
  const send = $('[data-send]', container);
  const replyChip = $('[data-replying]', container);
  let replyTo = null;

  const one = (c, isReply) => {
    const a = authorById(c.a);
    const isUp = c.a === uploader;
    const imgHtml = c.img ? `<div class="cimg rp" data-img="${c.img}">${artHtml(c.img, false)}${S.commentImg ? '' : `<span class="load">${ic('image', 's18')}加载图片</span>`}</div>` : '';
    return `<div class="cm" data-cid="${c.id}">${avatar(c.a, isReply ? 's24' : 's32')}
      <div class="cbody">
        <div class="chead"><b class="clamp1" style="max-width:140px">${esc(a.name)}</b>${isUp ? '<span class="role">作者</span>' : ''}<span>· ${esc(c.t)}</span>
          <button class="ib rp" data-cmore aria-label="更多">${ic('more_vert')}</button></div>
        <div class="ctext" data-text>${esc(c.text)}</div>${imgHtml}
        <div class="cops"><button class="tbtn rp" data-reply>${ic('reply')}回复</button>
          ${!isReply && c.replies?.length ? `<button class="tbtn p rp" data-toggle>${c.open ? `收起回复${ic('expand_less')}` : `展开 ${c.replies.length} 条回复${ic('expand_more')}`}</button>` : ''}</div>
      </div></div>`;
  };
  const group = (c) => `<div class="cgroup" data-gid="${c.id}">${one(c, false)}<div class="replies" style="height:${c.open ? 'auto' : '0px'}">${(c.replies || []).map((r) => one(r, true)).join('')}</div></div>`;
  const render = () => {
    scroller.innerHTML = `<div class="toolrow" style="padding:4px 8px 0 16px"><span class="t-ts grow">${list.reduce((n, c) => n + 1 + (c.replies?.length || 0), 0)} 条评论</span>
      <button class="chip plain rp" data-csort><span>最新</span>${ic('arrow_drop_down', 's18')}</button></div>${list.map(group).join('')}<div class="endnote">没有更多评论了</div>`;
  };
  const find = (id) => {
    for (const c of list) {
      if (c.id === id) return { item: c, parent: null };
      const r = c.replies?.find((x) => x.id === id);
      if (r) return { item: r, parent: c };
    }
    return {};
  };

  const toggleReplies = (gid) => {
    const c = list.find((x) => x.id === gid);
    const groupNode = $(`[data-gid="${gid}"]`, scroller);
    const box = $('.replies', groupNode);
    const full = box.scrollHeight;
    c.open = !c.open;
    box.style.height = c.open ? '0px' : `${full}px`;
    requestAnimationFrame(() => { box.style.height = c.open ? `${full}px` : '0px'; });
    setTimeout(() => { if (c.open) box.style.height = 'auto'; }, 360);
    $('[data-toggle]', groupNode).innerHTML = c.open ? `收起回复${ic('expand_less')}` : `展开 ${c.replies.length} 条回复${ic('expand_more')}`;
  };

  const startReply = (c) => {
    if (!loggedIn()) { snack('登录后才能评论', { action: '登录', onAction: () => Nav.push('login') }); return; }
    replyTo = c;
    replyChip.hidden = false;
    replyChip.innerHTML = `<i>回复</i>@${esc(authorById(c.a).name)}<span class="ms rp" data-cancelreply>close</span>`;
    input.placeholder = '写下你的回复';
    input.focus();
  };
  const cancelReply = () => { replyTo = null; replyChip.hidden = true; input.placeholder = placeholder; };

  container.addEventListener('click', (e) => {
    const t = e.target;
    const cm = t.closest('[data-cid]');
    if (t.closest('[data-cancelreply]')) { cancelReply(); return; }
    if (t.closest('[data-send]')) { submit(); return; }
    if (t.closest('[data-csort]')) {
      openMenu(t.closest('[data-csort]'), [{ label: '最新', checked: true }, { label: '最早' }, { label: '只看作者' }], { align: 'right' });
      return;
    }
    if (!cm) return;
    const { item, parent } = find(cm.dataset.cid);
    if (t.closest('[data-toggle]')) toggleReplies(item.id);
    else if (t.closest('[data-reply]')) startReply(parent || item);
    else if (t.closest('[data-img]')) {
      const box = t.closest('[data-img]');
      const loader = $('.load', box);
      if (loader) { loader.innerHTML = `<span class="spin">${SPINNER.replace('spinner', 'spinner" style="width:20px;height:20px')}</span>`; setTimeout(() => loader.remove(), 600); }
      else openImagePreview(Number(box.dataset.img));
    } else if (t.closest('[data-cmore]')) {
      const mine = item.a === 'me';
      openMenu(t.closest('[data-cmore]'), [
        { label: '复制内容', icon: 'content_copy', onClick: () => snack('评论已复制') },
        ...(mine ? [
          { label: '编辑', icon: 'edit', onClick: () => editComment(item, cm) },
          { label: '删除', icon: 'delete', danger: true, onClick: () => deleteComment(item, parent, cm) },
        ] : [
          { label: '查看主页', icon: 'person', onClick: () => Nav.push('author', { id: item.a }) },
        ]),
      ]);
    }
  });
  input.addEventListener('input', () => { send.disabled = !input.value.trim(); send.style.color = input.value.trim() ? 'var(--primary)' : ''; });
  input.addEventListener('keydown', (e) => {
    if (e.key === 'Enter') submit();
    if (e.key === 'Backspace' && !input.value && replyTo) cancelReply();
  });
  input.addEventListener('focus', () => { if (!loggedIn()) { input.blur(); snack('登录后才能评论', { action: '登录', onAction: () => Nav.push('login') }); } });

  const submit = () => {
    const text = input.value.trim();
    if (!text) return;
    const comment = { id: `mine-${Date.now()}`, a: 'me', t: '刚刚', text, replies: [] };
    if (replyTo) {
      replyTo.replies = replyTo.replies || [];
      replyTo.replies.push(comment);
      replyTo.open = true;
    } else list.unshift(comment);
    input.value = '';
    send.disabled = true;
    send.style.color = '';
    const target = replyTo;
    cancelReply();
    render();
    const node = $(`[data-cid="${comment.id}"]`, scroller);
    node.classList.add('new-flash');
    node.scrollIntoView({ block: 'center', behavior: 'smooth' });
    snack(target ? '回复已发送' : '评论已发表');
  };

  const editComment = (item, node) => openDialog({
    title: '编辑评论',
    body: `<div class="field" style="height:auto;padding:12px 16px;align-items:flex-start"><label>评论内容</label><textarea rows="4" style="flex:1;resize:none;font-size:calc(16px*var(--k));line-height:1.5;caret-color:var(--primary)">${esc(item.text)}</textarea></div>`,
    actions: [{ label: '取消' }, {
      label: '保存',
      onClick: (_, dialog) => {
        item.text = $('textarea', dialog).value.trim() || item.text;
        $('[data-text]', node).textContent = item.text;
        node.classList.remove('new-flash'); void node.offsetWidth; node.classList.add('new-flash');
        snack('评论已更新');
      },
    }],
    onMount: (dialog) => setTimeout(() => $('textarea', dialog).focus(), 250),
  });

  const deleteComment = (item, parent, node) => confirmDelete({
    title: '删除这条评论？',
    text: parent ? '删除后，这条回复会从对话里消失，无法恢复。' : `删除后无法恢复。${item.replies?.length ? `下面的 ${item.replies.length} 条回复也会一起隐藏。` : ''}`,
    onConfirm: () => {
      const target = parent ? $(`[data-cid="${item.id}"]`, scroller) : node.closest('.cgroup');
      target.animate([{ opacity: 1, height: `${target.offsetHeight}px` }, { opacity: 0, height: '0px' }], { duration: 280, easing: EASE_STD }).onfinish = () => {
        if (parent) parent.replies = parent.replies.filter((r) => r !== item);
        else list.splice(list.indexOf(item), 1);
        render();
      };
      snack('评论已删除');
    },
  });

  let revealed = false;
  return {
    reveal() {
      if (revealed) return;
      revealed = true;
      scroller.innerHTML = `<div style="padding:8px 16px">${Array.from({ length: 4 }, () => '<div style="display:flex;gap:12px;padding:12px 0"><div class="sk" style="width:32px;height:32px;border-radius:16px;flex:none"></div><div class="grow"><div class="sk" style="height:12px;width:40%"></div><div class="sk" style="height:14px;width:90%;margin-top:10px"></div><div class="sk" style="height:14px;width:70%;margin-top:6px"></div></div></div>').join('')}</div>`;
      setTimeout(render, 420);
    },
  };
};

/* 评论图片预览 */
const openImagePreview = (seed) => {
  const node = el(`<div class="fsd on" style="background:#000;z-index:95;transform:none;animation:fadein .25s">
    <div style="position:absolute;inset:0;display:flex;align-items:center"><div style="width:100%;aspect-ratio:4/3;position:relative">${artHtml(seed, false)}</div></div>
    <div class="appbar" style="background:transparent;margin-top:var(--status-h);color:#fff;position:relative"><button class="ib rp" data-x style="color:#fff">${ic('close')}</button><div class="title"></div><button class="ib rp" style="color:#fff" data-save>${ic('download')}</button></div></div>`);
  host().appendChild(node);
  const item = { close() { Overlay.remove(item); node.animate([{ opacity: 1 }, { opacity: 0 }], { duration: 180 }).onfinish = () => node.remove(); } };
  Overlay.add(item);
  $('[data-x]', node).onclick = () => item.close();
  $('[data-save]', node).onclick = () => snack('图片已保存到相册');
};

/* ---------- 观看相关的抽屉 ---------- */
const openPlaylistSheet = (video, actButton) => {
  const joined = new Set(video.playlists || []);
  const lists = [...PLAYLISTS];
  const rows = (q = '') => lists.filter((p) => p.name.includes(q)).map((p) => `<div class="li rp" role="checkbox" data-pl="${p.id}" style="min-height:64px"><span class="cbw"><span class="cb ${joined.has(p.id) ? 'on' : ''}">${ic('check')}</span></span><div class="tx"><div class="h">${esc(p.name)}</div><div class="s">共 ${p.count + (joined.has(p.id) ? 1 : 0)} 个视频</div></div></div>`).join('') || emptyHtml('playlist_remove', '没有匹配的播单');
  openSheet({
    title: '保存到播单',
    titleTrail: `<button class="tbtn rp" data-new>${ic('add')}新建</button>`,
    body: `<div style="padding:0 16px 8px"><div class="field" style="height:48px;border-radius:24px;background:var(--sc-high);border:0">${ic('search')}<input placeholder="搜索播单" autocomplete="off"></div></div><div data-new-slot></div><div data-rows>${rows()}</div>`,
    foot: `<span class="t-bm c-v grow" data-status style="align-self:center;flex:1"></span><button class="btn filled rp" data-done style="flex:none">完成</button>`,
    onMount: (sheet, item) => {
      const status = () => { $('[data-status]', sheet).textContent = joined.size ? `已加入 ${joined.size} 个播单` : '还没有加入播单'; };
      status();
      $('input', sheet).addEventListener('input', (e) => { $('[data-rows]', sheet).innerHTML = rows(e.target.value.trim()); });
      sheet.addEventListener('click', (e) => {
        const row = e.target.closest('[data-pl]');
        if (row) {
          const id = row.dataset.pl;
          if (joined.has(id)) joined.delete(id); else joined.add(id);
          $('.cb', row).classList.toggle('on', joined.has(id));
          $('.s', row).textContent = `共 ${lists.find((p) => p.id === id).count + (joined.has(id) ? 1 : 0)} 个视频`;
          status();
        } else if (e.target.closest('[data-new]')) {
          const slot = $('[data-new-slot]', sheet);
          if (slot.innerHTML) return;
          slot.innerHTML = `<div class="rise-in" style="display:flex;gap:8px;padding:4px 16px 12px;align-items:center"><div class="field grow" style="height:48px"><label>新播单名称</label><input></div><button class="btn tonal rp" data-create>创建</button></div>`;
          setTimeout(() => $('input', slot).focus(), 50);
        } else if (e.target.closest('[data-create]')) {
          const name = $('[data-new-slot] input', sheet).value.trim();
          if (!name) { $('[data-new-slot] .field', sheet).classList.add('err'); return; }
          const p = { id: `p${Date.now()}`, name, count: 0, seed: 40 };
          lists.unshift(p);
          PLAYLISTS.unshift(p);
          joined.add(p.id);
          $('[data-new-slot]', sheet).innerHTML = '';
          $('[data-rows]', sheet).innerHTML = rows();
          status();
        } else if (e.target.closest('[data-done]')) item.close();
      });
    },
    onClose: () => {
      video.playlists = [...joined];
      actButton.classList.toggle('on', joined.size > 0);
      $('.ms', actButton).textContent = joined.size ? 'playlist_add_check' : 'playlist_add';
      if (joined.size) snack(`已保存到 ${joined.size} 个播单`);
    },
  });
};

const openQualitySheet = (video) => {
  const options = [['Source', '原画', '约 1.2 GB'], ['540', '540p', '约 320 MB'], ['360', '360p', '约 140 MB']];
  let chosen = 'Source';
  const done = DownloadSim.has(video.id);
  openSheet({
    title: '下载',
    body: `${done ? `<div class="hint" style="margin-top:0">${ic('info', 's16')} 这个视频已经在下载任务里了。</div>` : ''}
      ${options.map(([q, label, size]) => `<div class="li rp" role="radio" data-q="${q}"><span class="radio ${q === chosen ? 'on' : ''}"></span><div class="tx"><div class="h">${label}</div><div class="s">${size} · MP4</div></div></div>`).join('')}
      <div class="t-bs c-v" style="padding:8px 24px 4px">保存到 Download/Awara，文件名按「下载与存储」里的命名格式生成。</div>`,
    foot: '<button class="btn outlined neutral rp" data-x>取消</button><button class="btn filled rp" data-ok>下载</button>',
    onMount: (sheet, item) => {
      sheet.addEventListener('click', (e) => {
        const row = e.target.closest('[data-q]');
        if (row) { chosen = row.dataset.q; $$('.radio', sheet).forEach((r) => r.classList.toggle('on', r.closest('[data-q]').dataset.q === chosen)); }
        else if (e.target.closest('[data-x]')) item.close();
        else if (e.target.closest('[data-ok]')) {
          item.close();
          DownloadSim.add(video, chosen);
          snack(`已加入下载任务（${options.find((o) => o[0] === chosen)[1]}）`, { action: '查看', onAction: () => Nav.push('tasks') });
        }
      });
    },
  });
};

const openLikesSheet = (video) => openSheet({
  title: `${fmtCount(video.likes)} 人喜欢`,
  body: AUTHORS.map((a) => `<div class="urow rp" role="button" data-go="author" data-id="${a.id}" style="min-height:64px">${avatar(a.id, 's40')}<div class="tx grow"><div class="h clamp1">${esc(a.name)}</div><div class="s">@${a.user}</div></div>${followButton(a.id)}</div>`).join(''),
});

const openTagSheet = (tagId) => {
  const t = tagById(tagId);
  openSheet({
    title: t.zh,
    body: `<div style="padding:0 24px 8px">
      <div class="srow" style="padding:8px 0;min-height:48px"><div class="tx"><div class="s">标签 ID</div><div class="h mono" style="font-size:15px">${esc(t.id)}</div></div></div>
      <div class="srow" style="padding:8px 0;min-height:48px"><div class="tx"><div class="s">日文</div><div class="h">${esc(t.ja)}</div></div></div>
      ${t.en ? `<div class="srow" style="padding:8px 0;min-height:48px"><div class="tx"><div class="s">英文</div><div class="h">${esc(t.en)}</div></div></div>` : ''}
      <div class="t-bs c-v" style="margin-top:8px">约 ${(t.id.length * 4321) % 90000 + 1200} 个作品使用这个标签</div></div>`,
    foot: '<button class="btn outlined neutral rp" data-copy>复制标签</button><button class="btn filled rp" data-search>搜索这个标签</button>',
    onMount: (sheet, item) => {
      $('[data-copy]', sheet).onclick = () => { item.close(); snack(`已复制 ${t.id}`); };
      $('[data-search]', sheet).onclick = () => { item.close(); Nav.push('search', { tag: tagId }); };
    },
  });
};

/* ---------- 作者主页 ---------- */
Screens.author = ({ id }) => {
  const author = authorById(id) || AUTHORS[0];
  const mine = author.id === 'me';
  const videos = videosByAuthor(author.id, 10);
  const images = genImages(`author${author.id}`, 1, 10).map((img) => ({ ...img, authorId: author.id }));
  images.forEach((img) => IMAGE_REGISTRY.set(img.id, img));
  const guestbook = [
    { id: 'g1', a: 'a7', t: '昨天', text: '可以转载到 B 站吗？会注明出处', replies: [{ id: 'g1r1', a: author.id, t: '昨天', text: '可以的，记得附原链接～' }] },
    { id: 'g2', a: 'a8', t: '3 天前', text: '每周都在等更新！', replies: [] },
    { id: 'g3', a: 'a5', t: '12 月 2 日', text: '雪夜系列太好看了', replies: [] },
  ];
  let tab = 0;
  let filter = '';
  const page = el(`<div>
    <div class="abar"><button class="ib rp" data-back aria-label="返回">${ic('arrow_back')}</button><div class="atitle">${esc(author.name)}</div>
      <button class="ib rp" data-asearch aria-label="作者内搜索">${ic('search')}</button>
      ${mine ? '' : `<button class="ib rp" data-mail aria-label="私信">${ic('mail')}</button>`}
      <button class="ib rp" data-amore aria-label="更多">${ic('more_vert')}</button></div>
    <div class="scroller" data-body>
      <div class="ahero">${artHtml(author.seed * 7 + 2, false)}</div>
      <div class="aprof">
        <div class="avrow">${avatar(author.id, 's88')}<div class="btns">${mine ? '' : `<button class="btn small outlined rp" data-friend>${ic('person_add')}加好友</button>${followButton(author.id)}`}</div></div>
        <div class="name">${esc(author.name)}</div>
        <div class="uname">@${author.user} · <span class="online ${author.isOnline ? '' : 'off'}"></span>${author.online}</div>
        <div class="stats"><span class="lnk rp" data-go="follows" data-tab="fans" style="border-radius:4px"><b>${author.fans}</b> 粉丝</span>·<span class="lnk rp" data-go="follows" data-tab="following" style="border-radius:4px"><b>${author.follows}</b> 关注</span>·<span>加入于 ${author.joined}</span></div>
        <div class="bio clamp2" data-bio>${esc(author.bio)}</div>
        <button class="tbtn rp" data-bioexp style="margin-left:-12px;height:32px">展开</button>
      </div>
      <div class="stabs fill sticky" role="tablist">${['视频', '图片', '播单', '留言'].map((label, i) => `<button class="stab rp ${i === 0 ? 'on' : ''}" data-at="${i}"><span class="lb">${label}</span></button>`).join('')}<i class="ind"></i></div>
      <div data-tabbody style="min-height:600px"></div>
      <div style="height:calc(var(--gesture-h) + 24px)"></div>
    </div>
    <div data-guest style="display:none"></div></div>`);
  const body = $('[data-body]', page);
  const bar = $('.abar', page);
  const tabs = $('.stabs', page);
  const tabBody = $('[data-tabbody]', page);
  let solid = false;

  body.addEventListener('scroll', () => {
    const next = body.scrollTop > 180 - 92 - 4;
    if (next !== solid) { solid = next; bar.classList.toggle('solid', solid); updateSystemBars(); }
  }, { passive: true });

  const renderTab = () => {
    $('[data-guest]', page).style.display = 'none';
    if (tab === 0) {
      const list = videos.filter((v) => !filter || v.title.toLowerCase().includes(filter.toLowerCase()));
      tabBody.innerHTML = `${filter ? `<div class="t-bs c-v" style="padding:12px 16px 0">「${esc(filter)}」共 ${list.length} 个作品</div>` : '<div style="height:8px"></div>'}${list.length ? videoListHtml(list) : emptyHtml('search_off', '这位作者没有匹配的作品')}`;
    } else if (tab === 1) tabBody.innerHTML = `<div style="height:8px"></div>${masonryHtml(images)}`;
    else if (tab === 2) {
      tabBody.innerHTML = `<div style="height:8px"></div>${PLAYLISTS.slice(0, 4).map((p) => playlistRow(p)).join('')}`;
    } else {
      tabBody.innerHTML = '';
      const guest = $('[data-guest]', page);
      guest.style.display = '';
      if (!guest.dataset.ready) {
        guest.dataset.ready = '1';
        guest.style.cssText = 'position:absolute;left:0;right:0;bottom:0;top:calc(var(--status-h) + 64px + 48px);display:flex;flex-direction:column;background:var(--surface);z-index:5';
        CommentThread(guest, { list: guestbook, uploader: author.id, placeholder: '给作者留言…' }).reveal();
      }
    }
    tabBody.firstElementChild?.classList.add('fade-in');
  };

  page.addEventListener('click', (e) => {
    const t = e.target;
    const tabBtn = t.closest('[data-at]');
    if (tabBtn) {
      tab = Number(tabBtn.dataset.at);
      $$('.stab', tabs).forEach((b) => b.classList.toggle('on', b === tabBtn));
      moveIndicator(tabs);
      const stick = $('.aprof', page).offsetTop + $('.aprof', page).offsetHeight - 92;
      if (tab === 3) body.scrollTo({ top: stick, behavior: 'smooth' });
      renderTab();
      if (tab === 3) { bar.classList.add('solid'); solid = true; updateSystemBars(); }
    } else if (t.closest('[data-bioexp]')) {
      const bio = $('[data-bio]', page);
      bio.classList.toggle('clamp2');
      t.closest('[data-bioexp]').textContent = bio.classList.contains('clamp2') ? '展开' : '收起';
    } else if (t.closest('[data-friend]')) {
      if (!loggedIn()) { snack('登录后才能加好友', { action: '登录', onAction: () => Nav.push('login') }); return; }
      const btn = t.closest('[data-friend]');
      btn.disabled = true;
      btn.innerHTML = `${ic('schedule')}已申请`;
      snack('好友申请已发送');
    } else if (t.closest('[data-mail]')) {
      if (!loggedIn()) { snack('登录后才能发私信', { action: '登录', onAction: () => Nav.push('login') }); return; }
      openNewMessage(author);
    } else if (t.closest('[data-asearch]')) openAuthorSearch();
    else if (t.closest('[data-amore]')) {
      openMenu(t.closest('[data-amore]'), [
        { label: '分享主页', icon: 'share', onClick: () => snack('主页链接已复制') },
        { label: '复制用户名', icon: 'content_copy', onClick: () => snack(`已复制 @${author.user}`) },
        ...(mine ? [] : [{ divider: true }, {
          label: BLOCKED.includes(author.id) ? '解除拉黑' : '拉黑', icon: 'block', danger: !BLOCKED.includes(author.id),
          onClick: () => (BLOCKED.includes(author.id) ? (BLOCKED.splice(BLOCKED.indexOf(author.id), 1), snack('已解除拉黑')) : openDialog({
            title: `拉黑 ${author.name}？`,
            text: '本机的发现、订阅、搜索和推荐里不再显示这位作者的作品。主页、历史和已下载的视频不受影响，也不会通知对方。',
            actions: [{ label: '取消' }, { label: '拉黑', danger: true, onClick: () => { BLOCKED.push(author.id); snack(`已拉黑 ${author.name}`, { action: '撤销', onAction: () => BLOCKED.splice(BLOCKED.indexOf(author.id), 1) }); } }],
          })),
        }]),
      ]);
    }
  });

  const openAuthorSearch = () => {
    if (tab !== 0) $('[data-at="0"]', tabs).click();
    const field = el(`<div class="rise-in" style="position:absolute;inset:var(--status-h) 0 0 0;height:64px;display:flex;align-items:center;gap:4px;padding:0 4px;background:var(--sc);color:var(--on-surface);z-index:8">
      <button class="ib rp on-surface" data-close>${ic('arrow_back')}</button><input placeholder="在 ${esc(author.name)} 的作品中搜索" style="flex:1;height:48px;font-size:calc(16px*var(--k));caret-color:var(--primary)"></div>`);
    bar.appendChild(field);
    const input = $('input', field);
    input.focus();
    const stick = $('.aprof', page).offsetTop + $('.aprof', page).offsetHeight - 92;
    body.scrollTo({ top: stick, behavior: 'smooth' });
    input.addEventListener('input', () => { filter = input.value.trim(); renderTab(); });
    $('[data-close]', field).onclick = (e) => { e.stopPropagation(); filter = ''; field.remove(); renderTab(); };
  };

  renderTab();
  requestAnimationFrame(() => moveIndicator(tabs));
  return { el: page, bar: () => (solid ? 'auto' : 'dark'), onShow: () => moveIndicator(tabs) };
};

const playlistRow = (p) => `<div class="li rp" role="button" data-go="playlist" data-id="${p.id}" style="min-height:88px">
  <div class="cover" style="width:96px;height:70px;border-radius:8px;flex:none;aspect-ratio:auto">${artHtml(p.seed)}<span class="dur" style="position:absolute;right:6px;bottom:6px;display:flex;align-items:center;gap:2px">${ic('playlist_play', 's16')}${p.count}</span></div>
  <div class="tx"><div class="h clamp1">${esc(p.name)}</div><div class="s">${p.count} 个视频 · 公开</div></div></div>`;

/* 发起私信：多个字段，用全屏对话框 */
const openNewMessage = (author) => openFullDialog({
  title: '发起私信',
  action: '发送',
  body: `<div style="padding:16px;display:flex;flex-direction:column;gap:20px">
    <div style="display:flex;align-items:center;gap:12px">${avatar(author.id, 's40')}<div><div class="t-ts">${esc(author.name)}</div><div class="t-bs c-v">@${author.user}</div></div></div>
    <div><div class="field"><label>标题</label><input data-title placeholder="例如：合作邀请" maxlength="60"></div><div class="help">对方会在会话列表里看到标题</div></div>
    <div class="field" style="height:auto;padding:12px 16px;align-items:flex-start"><label>内容</label><textarea data-body rows="8" style="flex:1;resize:none;font-size:calc(16px*var(--k));line-height:1.5;caret-color:var(--primary)" placeholder="想说的话"></textarea></div></div>`,
  onMount: (dialog) => setTimeout(() => $('[data-title]', dialog).focus(), 420),
  onAction: (dialog) => {
    const title = $('[data-title]', dialog);
    if (!title.value.trim()) {
      title.closest('.field').classList.add('err');
      $('.help', dialog).classList.add('err');
      $('.help', dialog).textContent = '请填写标题';
      return false;
    }
    snack('私信已发送', { action: '查看', onAction: () => Nav.push('conversations') });
    return true;
  },
});

/* ---------- 图片详情：沉浸全屏与上拉信息抽屉 ---------- */
Screens.image = ({ id }) => {
  const img = IMAGE_REGISTRY.get(id) || genImages('discover')[0];
  const author = authorById(img.authorId);
  const count = Math.max(img.pages, 1);
  let index = 0;
  let chrome = true;
  let zoom = false;
  const page = el(`<div class="iv">
    <div class="track">${Array.from({ length: count }, (_, i) => `<div class="slide"><div class="pic" style="aspect-ratio:${img.ratio}">${artHtml(img.seed + i * 3)}</div></div>`).join('')}</div>
    <div class="ibar"><button class="ib rp" data-back aria-label="返回">${ic('arrow_back')}</button><div class="pgn">1 / ${count}</div>
      <button class="ib rp" data-ishare aria-label="分享">${ic('share')}</button><button class="ib rp" data-imore aria-label="更多">${ic('more_vert')}</button></div>
    ${count > 1 ? `<div class="dots">${Array.from({ length: count }, (_, i) => `<i class="${i === 0 ? 'on' : ''}"></i>`).join('')}</div>` : ''}
    <div class="isheet"><div class="handle"><i></i></div>
      <div class="it">${esc(img.title)}</div>
      <div class="im">${avatar(author.id, 's20')}<span>${esc(author.name)}</span>·<span>${esc(img.time)}</span>·<span>${ic('favorite', 's16')} <span data-lk>${fmtCount(img.likes)}</span></span>·<span>浏览 ${fmtCount(img.views)}</span></div>
      <div class="ibtns"><button class="btn tonal small rp ${img.liked ? 'on' : ''}" data-ilike>${ic('favorite', img.liked ? 'fill' : '')}喜欢</button>${author.id === 'me' ? '' : followButton(author.id)}</div>
      <div class="more"><div class="desc" style="margin-top:16px">设定图与截帧合集，衣装是这次雪夜舞台的新版本。\n上一版的配色太灰，这次把高光调暖了一点。</div>
        <div class="tags">${img.tags.map((t) => `<span class="tag">${esc(tagById(t).zh)}</span>`).join('')}</div>
        <button class="btn small outlined rp" data-go="author" data-id="${author.id}" style="margin-top:16px;color:#fff;border-color:rgba(255,255,255,.4)">查看作者主页</button></div>
    </div></div>`);
  const track = $('.track', page);
  const sheet = $('.isheet', page);

  const setIndex = (i, animate = true) => {
    index = clamp(i, 0, count - 1);
    track.style.transition = animate ? 'transform .38s var(--ease)' : 'none';
    track.style.transform = `translateX(${-index * 100}%)`;
    $('.pgn', page).textContent = `${index + 1} / ${count}`;
    $$('.dots i', page).forEach((d, di) => d.classList.toggle('on', di === index));
    if (zoom) toggleZoom();
  };
  const placeDots = () => { const dots = $('.dots', page); if (dots) dots.style.bottom = `${sheet.offsetHeight + 12}px`; };
  const toggleZoom = () => { zoom = !zoom; $$('.pic', page)[index].style.transform = zoom ? 'scale(2)' : ''; };

  /* 左右滑动翻页 */
  let lastTap = 0;
  let tapTimer = 0;
  track.addEventListener('pointerdown', (e) => {
    const startX = e.clientX;
    let dx = 0;
    track.setPointerCapture(e.pointerId);
    track.style.transition = 'none';
    const move = (ev) => {
      dx = (ev.clientX - startX) / DEV_SCALE;
      if (zoom) return;
      const resist = (index === 0 && dx > 0) || (index === count - 1 && dx < 0) ? 0.3 : 1;
      track.style.transform = `translateX(calc(${-index * 100}% + ${dx * resist}px))`;
    };
    const up = () => {
      track.removeEventListener('pointermove', move);
      track.removeEventListener('pointerup', up);
      if (Math.abs(dx) > 60 && !zoom) setIndex(index + (dx < 0 ? 1 : -1));
      else {
        setIndex(index);
        if (Math.abs(dx) < 6) {
          const now = performance.now();
          if (now - lastTap < 280) { clearTimeout(tapTimer); lastTap = 0; toggleZoom(); }
          else {
            lastTap = now;
            tapTimer = setTimeout(() => { chrome = !chrome; page.classList.toggle('chrome-off', !chrome); }, 270);
          }
        }
      }
    };
    track.addEventListener('pointermove', move);
    track.addEventListener('pointerup', up);
  });

  /* 信息抽屉上拉展开 */
  $('.handle', sheet).addEventListener('pointerdown', (e) => {
    const startY = e.clientY;
    let dy = 0;
    $('.handle', sheet).setPointerCapture(e.pointerId);
    const move = (ev) => { dy = (ev.clientY - startY) / DEV_SCALE; };
    const up = () => {
      $('.handle', sheet).removeEventListener('pointermove', move);
      $('.handle', sheet).removeEventListener('pointerup', up);
      if (dy < -30) sheet.classList.add('open');
      else if (dy > 30) sheet.classList.remove('open');
      else sheet.classList.toggle('open');
      setTimeout(placeDots, 420);
    };
    $('.handle', sheet).addEventListener('pointermove', move);
    $('.handle', sheet).addEventListener('pointerup', up);
  });

  page.addEventListener('click', (e) => {
    if (e.target.closest('[data-ilike]')) {
      if (!loggedIn()) { snack('登录后才能点赞', { action: '登录', onAction: () => Nav.push('login') }); return; }
      const btn = e.target.closest('[data-ilike]');
      img.liked = !img.liked;
      img.likes += img.liked ? 1 : -1;
      btn.classList.toggle('on', img.liked);
      $('.ms', btn).classList.toggle('fill', img.liked);
      $('.ms', btn).classList.remove('pop'); void btn.offsetWidth; if (img.liked) $('.ms', btn).classList.add('pop');
      $('[data-lk]', page).textContent = fmtCount(img.likes);
    } else if (e.target.closest('[data-ishare]')) snack('作品链接已复制');
    else if (e.target.closest('[data-imore]')) {
      openMenu(e.target.closest('[data-imore]'), [
        { label: '保存这一张', icon: 'download', onClick: () => snack(`第 ${index + 1} 张已保存到相册`) },
        { label: '保存全部', icon: 'photo_library', onClick: () => snack(`${count} 张图片已保存到相册`) },
        { label: '复制链接', icon: 'link', onClick: () => snack('作品链接已复制') },
      ]);
    }
  });
  const keys = (e) => { if (Nav.top()?.el === page) { if (e.key === 'ArrowRight') setIndex(index + 1); if (e.key === 'ArrowLeft' && !e.altKey) setIndex(index - 1); } };
  document.addEventListener('keydown', keys);
  requestAnimationFrame(placeDots);
  return { el: page, bar: () => 'dark', onDestroy: () => document.removeEventListener('keydown', keys) };
};
