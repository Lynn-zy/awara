/* 其余页面：下载、导入、历史、收藏、播单、社交、通知私信、设置、登录与首次启动。 */
'use strict';

/* ---------- 下载任务模拟 ---------- */
const DownloadSim = {
  tasks: TASKS.map((t) => ({ ...t })),
  allPaused: false,
  timer: 0,
  has(videoId) { return this.tasks.some((t) => t.video.id === videoId) || DOWNLOADED.some((d) => d.video.id === videoId); },
  add(video, q) {
    const size = q === 'Source' ? 1200 : q === '540' ? 320 : 140;
    this.tasks.push({ id: `t${Date.now()}`, video, state: 'queue', p: 0, q, size, speed: 0 });
    this.schedule();
    this.emit();
  },
  schedule() {
    const running = this.tasks.filter((t) => t.state === 'run').length;
    if (this.allPaused) return;
    this.tasks.filter((t) => t.state === 'queue').slice(0, Math.max(0, 2 - running)).forEach((t) => { t.state = 'run'; t.speed = 1.5 + Math.random() * 1.5; });
  },
  tick() {
    let changed = false;
    this.tasks.forEach((t) => {
      if (t.state === 'run') {
        t.speed = clamp(t.speed + (Math.random() - 0.5) * 0.4, 0.8, 3.6);
        t.p = Math.min(1, t.p + (t.speed * 0.7 * 9) / (t.size || 1000));
        changed = true;
        if (t.p >= 1) {
          t.state = 'done';
          DOWNLOADED.unshift({ q: t.q || 'Source', size: t.size >= 1000 ? `${(t.size / 1000).toFixed(1)} GB` : `${t.size} MB`, date: '今天', video: t.video });
          if (Nav.top()?.name !== 'tasks') snack(`「${t.video.title}」下载完成`, { action: '查看', onAction: () => Nav.push('downloaded') });
        }
      } else if (t.state === 'retry') {
        t.wait = (t.wait ?? 8) - 0.7;
        if (t.wait <= 0) { t.state = 'run'; t.speed = 1.2; t.wait = undefined; }
        changed = true;
      }
    });
    const before = this.tasks.length;
    this.tasks = this.tasks.filter((t) => t.state !== 'done');
    if (before !== this.tasks.length) this.schedule();
    if (changed || before !== this.tasks.length) this.emit();
  },
  summary() {
    const running = this.tasks.filter((t) => t.state === 'run');
    const speed = running.reduce((n, t) => n + t.speed, 0);
    const remaining = running.reduce((n, t) => n + (1 - t.p) * (t.size || 1000), 0);
    const minutes = speed ? Math.max(1, Math.round(remaining / speed / 60)) : 0;
    const percent = running.length ? Math.round((running.reduce((n, t) => n + t.p, 0) / running.length) * 100) : 0;
    return {
      running: running.length, speed,
      queue: this.tasks.filter((t) => t.state === 'queue' || t.state === 'paused').length,
      waiting: this.tasks.filter((t) => t.state === 'queue').length,
      attention: this.tasks.filter((t) => t.state === 'retry' || t.state === 'fail').length,
      eta: `${minutes} 分钟`, percent,
    };
  },
  emit() { document.dispatchEvent(new CustomEvent('downloads')); },
  start() { this.timer = setInterval(() => this.tick(), 700); },
};

/* ---------- 已下载 ---------- */
Screens.downloaded = () => {
  let sort = 'time';
  let byAuthor = false;
  let filter = '';
  const page = el(`<div>${'<div style="height:var(--status-h);flex:none"></div>'}
    ${appbar('已下载', `<button class="ib rp" data-dsearch aria-label="搜索">${ic('search')}</button><button class="ib rp" data-dsort aria-label="排序">${ic('sort')}</button>`)}
    <div class="scroller" data-body></div></div>`);
  const body = $('[data-body]', page);
  liftOnScroll(body, $('.appbar', page));
  const meta2 = (d) => `<span>${d.q} · ${d.size} · ${esc(d.date)}</span>`;
  const sorted = () => {
    const list = DOWNLOADED.filter((d) => !filter || d.video.title.toLowerCase().includes(filter.toLowerCase()));
    if (sort === 'title') list.sort((a, b) => a.video.title.localeCompare(b.video.title));
    if (sort === 'size') list.sort((a, b) => parseFloat(b.size) * (b.size.includes('GB') ? 1000 : 1) - parseFloat(a.size) * (a.size.includes('GB') ? 1000 : 1));
    return list;
  };
  const render = () => {
    const list = sorted();
    if (!DOWNLOADED.length) { body.innerHTML = emptyHtml('download', '还没有下载过视频。在视频页点「下载」即可离线观看。'); return; }
    if (!list.length) { body.innerHTML = emptyHtml('search_off', `没有标题包含「${filter}」的视频`); return; }
    if (byAuthor) {
      const groups = {};
      list.forEach((d) => { (groups[d.video.authorId] ||= []).push(d); });
      body.innerHTML = Object.entries(groups).map(([aid, items]) => `<div class="gh" style="display:flex;align-items:center;gap:8px">${avatar(aid, 's24')}${authorName(aid)}<span class="c-v t-bs" style="font-weight:400">${items.length} 个</span></div>
        <div class="rows">${items.map((d) => videoRow(d.video, { meta2: meta2(d) })).join('')}</div>`).join('');
    } else body.innerHTML = `<div class="rows">${list.map((d) => videoRow(d.video, { meta2: meta2(d) })).join('')}</div>`;
    body.insertAdjacentHTML('beforeend', `<div class="endnote">长按视频可删除或关联作者</div><div style="height:calc(var(--gesture-h) + 16px)"></div>`);
  };
  onLongPress(body, '.row', (row) => {
    const d = DOWNLOADED.find((x) => x.video.id === row.dataset.id);
    openSheet({
      title: d.video.title.length > 18 ? `${d.video.title.slice(0, 18)}…` : d.video.title,
      body: `<div class="li rp" data-op="play"><span class="lead">${ic('play_arrow')}</span><div class="tx"><div class="h">播放</div></div></div>
        <div class="li rp" data-op="external"><span class="lead">${ic('open_in_new')}</span><div class="tx"><div class="h">用第三方播放器打开</div></div></div>
        <div class="li rp" data-op="link"><span class="lead">${ic('person_search')}</span><div class="tx"><div class="h">关联作者</div><div class="s">当前：${authorName(d.video.authorId)}</div></div></div>
        <div class="li rp" data-op="share"><span class="lead">${ic('share')}</span><div class="tx"><div class="h">分享文件</div></div></div>
        <div class="li rp danger" data-op="delete"><span class="lead">${ic('delete')}</span><div class="tx"><div class="h">删除</div></div></div><div style="height:calc(var(--gesture-h) + 8px)"></div>`,
      onMount: (sheet, item) => sheet.addEventListener('click', (e) => {
        const op = e.target.closest('[data-op]')?.dataset.op;
        if (!op) return;
        item.close();
        if (op === 'play') Nav.push('video', { id: d.video.id });
        else if (op === 'external') snack('已交给系统选择播放器');
        else if (op === 'share') snack('已打开系统分享');
        else if (op === 'link') openDialog({
          title: '关联作者',
          text: '本地导入的视频可能缺少作者信息。填写作者的用户名后，会在已下载和历史里显示这位作者。',
          body: `<div class="field"><label>用户名</label><span class="c-v">@</span><input value="${authorById(d.video.authorId).user}"></div>`,
          actions: [{ label: '取消' }, { label: '保存', onClick: () => snack('已更新作者') }],
        });
        else if (op === 'delete') confirmDelete({
          title: '删除这个视频？',
          text: `视频文件会从手机中删除，释放 ${d.size}，无法恢复。`,
          obj: objRow(d.video, `${d.q} · ${d.size}`),
          onConfirm: () => {
            row.animate([{ opacity: 1, height: `${row.offsetHeight}px` }, { opacity: 0, height: '0px', paddingTop: '0px', paddingBottom: '0px' }], { duration: 280, easing: EASE_STD }).onfinish = () => {
              DOWNLOADED.splice(DOWNLOADED.indexOf(d), 1);
              render();
            };
            snack('已删除 1 个视频');
          },
        });
      }),
    });
  });
  page.addEventListener('click', (e) => {
    if (e.target.closest('[data-dsort]')) {
      openMenu(e.target.closest('[data-dsort]'), [
        { label: '下载时间', checked: sort === 'time' && !byAuthor, onClick: () => { sort = 'time'; byAuthor = false; render(); } },
        { label: '标题', checked: sort === 'title' && !byAuthor, onClick: () => { sort = 'title'; byAuthor = false; render(); } },
        { label: '文件大小', checked: sort === 'size' && !byAuthor, onClick: () => { sort = 'size'; byAuthor = false; render(); } },
        { divider: true },
        { label: '按作者分类', checked: byAuthor, onClick: () => { byAuthor = !byAuthor; render(); } },
      ]);
    } else if (e.target.closest('[data-dsearch]')) {
      const bar = $('.appbar', page);
      const field = el(`<div class="rise-in" style="position:absolute;inset:0;display:flex;align-items:center;gap:4px;padding:0 4px;background:var(--sc);z-index:2">
        <button class="ib rp on-surface" data-close>${ic('arrow_back')}</button><input placeholder="搜索已下载的视频" style="flex:1;height:48px;font-size:calc(16px*var(--k));caret-color:var(--primary)"></div>`);
      bar.appendChild(field);
      const input = $('input', field);
      input.focus();
      input.addEventListener('input', () => { filter = input.value.trim(); render(); });
      $('[data-close]', field).onclick = (ev) => { ev.stopPropagation(); filter = ''; field.remove(); render(); };
    }
  });
  render();
  return { el: page };
};

/* ---------- 下载任务 ---------- */
Screens.tasks = () => {
  const page = el(`<div><div style="height:var(--status-h);flex:none"></div>
    ${appbar('下载任务', `<button class="ib rp" data-tmore aria-label="更多">${ic('more_vert')}</button>`)}
    <div class="scroller" data-body></div></div>`);
  const body = $('[data-body]', page);
  liftOnScroll(body, $('.appbar', page));
  const statusLine = (t) => {
    if (t.state === 'run') return `<span class="s1">下载中</span><span>${Math.round(t.p * 100)}%</span><span>${t.speed.toFixed(1)} MB/s · 剩余 ${Math.max(1, Math.round(((1 - t.p) * (t.size || 1000)) / t.speed / 60))} 分钟</span>`;
    if (t.state === 'queue') return `<span class="s1">排队中</span><span>${t.q || 'Source'} · ${t.size >= 1000 ? `${(t.size / 1000).toFixed(1)} GB` : `${t.size || 980} MB`}</span>`;
    if (t.state === 'paused') return `<span class="s1">已暂停</span><span>${Math.round(t.p * 100)}%</span>`;
    if (t.state === 'retry') return `<span class="s1">等待自动重试（${t.tries || 1}/3）</span><span>${Math.round(t.p * 100)}%</span>`;
    return `<span class="s1">失败：${esc(t.reason || '网络连接中断')}</span><span class="c-p" style="font-weight:500">点按重试</span>`;
  };
  const cls = (t) => ({ run: 'run', retry: 'warn', fail: 'err' }[t.state] || '');
  const lpCls = (t) => ({ retry: 'warn', fail: 'err', paused: 'paused', queue: 'paused' }[t.state] || '');
  const rowHtml = (t) => `<div class="task ${cls(t)} rp" data-tid="${t.id}" role="button">
    <div class="cover">${artHtml(t.video.seed)}</div>
    <div class="grow"><div class="tt clamp1">${esc(t.video.title)}</div><div class="st">${statusLine(t)}</div>
      <div class="lp ${lpCls(t)}" style="margin-top:8px"><i style="width:${t.p * 100}%"></i></div></div>
    ${t.state === 'run' ? `<button class="ib rp" data-pause aria-label="暂停">${ic('pause')}</button>` : t.state === 'paused' ? `<button class="ib rp" data-resume aria-label="继续">${ic('play_arrow')}</button>` : `<button class="ib rp" data-trow aria-label="更多">${ic('more_vert')}</button>`}</div>`;
  const summaryHtml = () => {
    const s = DownloadSim.summary();
    const parts = [s.running && `${s.running} 个下载中`, s.queue && `${s.queue} 个排队`, s.attention && `${s.attention} 个需要处理`].filter(Boolean).join(' · ') || '没有任务';
    return `<div class="sumcard"><div class="grow"><div class="spd">${s.speed ? `${s.speed.toFixed(1)} MB/s` : '已暂停'}</div><div class="s">${parts}</div></div>
      <button class="btn small rp" data-all>${DownloadSim.allPaused || !s.running ? `${ic('play_arrow')}全部开始` : `${ic('pause')}全部暂停`}</button></div>`;
  };
  const render = () => {
    if (!DownloadSim.tasks.length) { body.innerHTML = emptyHtml('download_done', '所有任务都已完成', '<button class="btn tonal rp" data-go="downloaded">查看已下载</button>'); return; }
    body.innerHTML = `${summaryHtml()}<div data-rows>${DownloadSim.tasks.map(rowHtml).join('')}</div><div style="height:calc(var(--gesture-h) + 16px)"></div>`;
  };
  /* 只更新进度，不重建节点，保证水波纹和菜单不被打断 */
  const refresh = () => {
    if (!body.isConnected) return;
    const ids = DownloadSim.tasks.map((t) => t.id).join();
    if (body.dataset.ids !== ids) { body.dataset.ids = ids; render(); return; }
    $('.sumcard', body)?.replaceWith(el(summaryHtml()));
    DownloadSim.tasks.forEach((t) => {
      const row = $(`[data-tid="${t.id}"]`, body);
      if (!row) return;
      if (row.dataset.state !== t.state) { row.dataset.state = t.state; row.replaceWith(el(rowHtml(t))); return; }
      $('.st', row).innerHTML = statusLine(t);
      $('.lp i', row).style.width = `${t.p * 100}%`;
    });
  };
  document.addEventListener('downloads', refresh);
  body.addEventListener('click', (e) => {
    const row = e.target.closest('[data-tid]');
    const task = row && DownloadSim.tasks.find((t) => t.id === row.dataset.tid);
    if (e.target.closest('[data-all]')) {
      const s = DownloadSim.summary();
      if (s.running && !DownloadSim.allPaused) {
        DownloadSim.allPaused = true;
        DownloadSim.tasks.forEach((t) => { if (t.state === 'run' || t.state === 'queue') t.state = 'paused'; });
        snack('已暂停全部任务');
      } else {
        DownloadSim.allPaused = false;
        DownloadSim.tasks.forEach((t) => { if (t.state === 'paused') t.state = 'queue'; });
        DownloadSim.schedule();
      }
      DownloadSim.emit();
      return;
    }
    if (!task) return;
    if (e.target.closest('[data-pause]')) { task.state = 'paused'; DownloadSim.schedule(); DownloadSim.emit(); }
    else if (e.target.closest('[data-resume]')) { DownloadSim.allPaused = false; task.state = 'queue'; DownloadSim.schedule(); DownloadSim.emit(); }
    else if (e.target.closest('[data-trow]')) {
      openMenu(e.target.closest('[data-trow]'), [
        ...(task.state === 'fail' || task.state === 'retry' ? [{ label: '立即重试', icon: 'refresh', onClick: () => { task.state = 'run'; task.speed = 1.6; DownloadSim.emit(); } }] : []),
        ...(task.state === 'queue' ? [{ label: '优先下载', icon: 'vertical_align_top', onClick: () => { DownloadSim.tasks.splice(DownloadSim.tasks.indexOf(task), 1); DownloadSim.tasks.unshift(task); task.state = 'run'; task.speed = 2; DownloadSim.emit(); } }] : []),
        { label: '查看视频', icon: 'movie', onClick: () => Nav.push('video', { id: task.video.id }) },
        { divider: true },
        { label: '取消下载', icon: 'close', danger: true, onClick: () => confirmDelete({
          title: '取消下载？', text: `已下载的 ${Math.round(task.p * 100)}% 会被删除，下次需要从头下载。`, obj: objRow(task.video), label: '取消下载',
          onConfirm: () => { DownloadSim.tasks.splice(DownloadSim.tasks.indexOf(task), 1); DownloadSim.schedule(); DownloadSim.emit(); snack('已取消下载'); },
        }) },
      ]);
    } else if (task.state === 'fail') { task.state = 'run'; task.speed = 1.4; DownloadSim.emit(); snack('正在重试'); }
  });
  page.addEventListener('click', (e) => {
    if (!e.target.closest('[data-tmore]')) return;
    openMenu(e.target.closest('[data-tmore]'), [
      { label: '重试所有失败任务', icon: 'refresh', onClick: () => { DownloadSim.tasks.forEach((t) => { if (t.state === 'fail') { t.state = 'run'; t.speed = 1.5; } }); DownloadSim.emit(); } },
      { label: '清除失败任务', icon: 'delete_sweep', onClick: () => { DownloadSim.tasks = DownloadSim.tasks.filter((t) => t.state !== 'fail'); DownloadSim.emit(); } },
      { label: '下载设置', icon: 'settings', onClick: () => Nav.push('settings-cat', { cat: 'download' }) },
    ]);
  });
  render();
  body.dataset.ids = DownloadSim.tasks.map((t) => t.id).join();
  return { el: page, onDestroy: () => document.removeEventListener('downloads', refresh) };
};

/* ---------- 本地导入：设置页 ---------- */
const IMPORT_STATE = {
  dir: 'Download/Awara', dirNote: '下载目录', recursive: true,
  rules: [{ kind: '模板', text: '{author} - {title} [{id}]' }, { kind: '正则', text: '^(?<title>.+)_(?<id>\\w+)$' }],
};
const testRule = (kind, text, file) => {
  if (!text.trim()) return { ok: false, msg: '规则为空' };
  if (kind === '模板') {
    if (!text.includes('{title}') || !text.includes('{id}')) return { ok: false, msg: '模板必须包含 {title} 和 {id}' };
    const pattern = text.replace(/[.*+?^$()|[\]\\]/g, '\\$&').replace('{title}', '(?<title>.+?)').replace('{id}', '(?<id>[A-Za-z0-9]{6,})').replace('{author}', '(?<author>.+?)').replace('{quality}', '(?<quality>\\w+)');
    const m = file.replace(/\.(mp4|mkv|webm)$/, '').match(new RegExp(`^${pattern}`));
    return m ? { ok: true, msg: `标题「${m.groups.title}」· ID ${m.groups.id}` } : { ok: false, msg: '没有匹配' };
  }
  try {
    const m = file.replace(/\.(mp4|mkv|webm)$/, '').match(new RegExp(text));
    return m?.groups?.id ? { ok: true, msg: `标题「${m.groups.title || '—'}」· ID ${m.groups.id}` } : { ok: false, msg: '没有匹配，或缺少名为 id 的分组' };
  } catch { return { ok: false, msg: '正则写法有误' }; }
};
const openRuleEditor = (rule, onSave) => {
  const draft = { kind: rule?.kind || '模板', text: rule?.text || '', sample: 'RikuMotion - 恋爱サーキュレーション [mN7bVc]' };
  openFullDialog({
    title: rule ? '编辑扫描规则' : '添加扫描规则',
    action: '保存',
    body: `<div style="padding:16px;display:flex;flex-direction:column;gap:20px">
      <div class="seg big" role="group">${['模板', '正则'].map((k) => `<button class="${draft.kind === k ? 'on' : ''}" data-kind="${k}">${ic('check', 'ck')}${k}</button>`).join('')}</div>
      <div><div class="field"><label>规则</label><input class="mono" data-rule value="${esc(draft.text)}" placeholder="{author} - {title} [{id}]"></div><div class="help" data-hint></div></div>
      <div><div class="t-ts c-v" style="margin-bottom:8px">可用的占位符</div><div class="tags" style="margin:0">${['{title}', '{id}', '{author}', '{quality}'].map((p) => `<button class="chip plain rp mono" data-ph="${p}">${p}</button>`).join('')}</div></div>
      <div><div class="field"><label>测试文件名</label><input data-sample value="${esc(draft.sample)}"></div><div class="help" data-result></div></div></div>`,
    onMount: (dialog) => {
      const ruleInput = $('[data-rule]', dialog);
      const update = () => {
        draft.text = ruleInput.value;
        draft.sample = $('[data-sample]', dialog).value;
        $('[data-hint]', dialog).textContent = draft.kind === '模板' ? '用占位符描述文件名，必须包含 {title} 和 {id}' : '用命名分组 (?<title>…) 和 (?<id>…) 取出标题与 ID';
        const r = testRule(draft.kind, draft.text, draft.sample);
        const out = $('[data-result]', dialog);
        out.innerHTML = r.ok ? `<span style="color:var(--success)">${ic('check_circle', 's16')} ${esc(r.msg)}</span>` : `<span class="c-e">${esc(r.msg)}</span>`;
        $('.ms', out)?.style.setProperty('vertical-align', '-3px');
      };
      dialog.addEventListener('input', update);
      dialog.addEventListener('click', (e) => {
        const k = e.target.closest('[data-kind]');
        if (k) { draft.kind = k.dataset.kind; $$('[data-kind]', dialog).forEach((b) => b.classList.toggle('on', b === k)); update(); }
        const ph = e.target.closest('[data-ph]');
        if (ph) { ruleInput.value += ph.dataset.ph; ruleInput.focus(); update(); }
      });
      update();
    },
    onAction: (dialog) => {
      if (!testRule(draft.kind, draft.text, draft.sample).ok && !draft.text.includes('{id}') && draft.kind === '模板') {
        $('[data-rule]', dialog).closest('.field').classList.add('err');
        return false;
      }
      onSave({ kind: draft.kind, text: draft.text });
      return true;
    },
  });
};

Screens.import = () => {
  const page = el(`<div><div style="height:var(--status-h);flex:none"></div>${appbar('导入本地视频')}<div class="scroller" data-body></div>
    <div class="bottombar"><button class="btn filled rp" data-scan>${ic('search')}开始扫描</button></div></div>`);
  const body = $('[data-body]', page);
  liftOnScroll(body, $('.appbar', page));
  const render = () => {
    body.innerHTML = `
      <div class="gh">扫描目录</div>
      <div class="dirbox">${ic('folder', 'c-p')}<div class="grow"><div class="t-ts">${esc(IMPORT_STATE.dir)}</div><div class="t-bs c-v">${esc(IMPORT_STATE.dirNote)}</div></div><button class="btn small outlined rp" data-pick>选择文件夹</button></div>
      <div class="srow rp" role="switch" data-rec><div class="tx"><div class="h">包含子文件夹</div><div class="s">最多 5 层，跳过隐藏与系统目录</div></div><span class="sw ${IMPORT_STATE.recursive ? 'on' : ''}"></span></div>
      <div class="gh">匹配规则</div>
      <div class="li"><span class="lead">${ic('auto_awesome')}</span><div class="tx"><div class="h">当前下载命名规则</div><div class="s mono" style="font-size:12.5px">Iwara - {title} [{id}] [{quality}] · 自动生效</div></div></div>
      <div class="li"><span class="lead">${ic('public')}</span><div class="tx"><div class="h">官网默认命名</div><div class="s">兜底匹配 · 支持 .mp4 / .mkv / .webm</div></div></div>
      <div class="gh">自定义扫描规则 · ${IMPORT_STATE.rules.length} 条</div>
      <div data-rules>${IMPORT_STATE.rules.map((r, i) => `<div class="rule" data-ri="${i}"><span class="kind">${r.kind}</span><code class="grow" data-edit role="button" style="cursor:pointer">${esc(r.text)}</code><button class="ib rp" data-rdel aria-label="删除规则" style="width:40px;height:40px">${ic('close', 's20')}</button><span class="grip" aria-label="拖动排序">${ic('drag_handle')}</span></div>`).join('')}</div>
      <div style="display:flex;gap:8px;padding:4px 16px 0"><button class="btn tonal rp" data-addrule>${ic('add')}添加规则</button><button class="btn outlined neutral rp" data-test>${ic('science')}匹配测试</button></div>
      <div class="t-bs c-v" style="padding:12px 16px 24px;line-height:1.6">按「自定义规则 → 当前下载命名 → 官网默认命名」的顺序匹配，排在前面的规则优先。拖动右侧把手调整顺序。</div>`;
  };
  /* 规则拖动排序 */
  body.addEventListener('pointerdown', (e) => {
    const grip = e.target.closest('.grip');
    if (!grip) return;
    e.preventDefault();
    const card = grip.closest('.rule');
    const cards = $$('.rule', body);
    const from = Number(card.dataset.ri);
    const startY = e.clientY;
    const height = card.offsetHeight + 8;
    card.classList.add('dragging');
    grip.setPointerCapture(e.pointerId);
    let to = from;
    const move = (ev) => {
      const dy = (ev.clientY - startY) / DEV_SCALE;
      card.style.transform = `translateY(${dy}px) scale(1.02)`;
      to = clamp(from + Math.round(dy / height), 0, cards.length - 1);
      cards.forEach((c, i) => {
        if (c === card) return;
        const shift = from < to && i > from && i <= to ? -height : from > to && i < from && i >= to ? height : 0;
        c.style.transition = 'transform .2s var(--ease)';
        c.style.transform = shift ? `translateY(${shift}px)` : '';
      });
    };
    const up = () => {
      grip.removeEventListener('pointermove', move);
      grip.removeEventListener('pointerup', up);
      const [moved] = IMPORT_STATE.rules.splice(from, 1);
      IMPORT_STATE.rules.splice(to, 0, moved);
      render();
      if (from !== to) snack('规则顺序已更新');
    };
    grip.addEventListener('pointermove', move);
    grip.addEventListener('pointerup', up);
  });
  page.addEventListener('click', (e) => {
    const t = e.target;
    if (t.closest('[data-rec]')) { IMPORT_STATE.recursive = toggleSwitch($('.sw', t.closest('[data-rec]'))); }
    else if (t.closest('[data-pick]')) {
      const dirs = [['Download/Awara', '下载目录'], ['Download', '系统下载'], ['Movies', '影片'], ['DCIM/Camera', '相机'], ['Documents/MMD', '自定义文件夹']];
      openSheet({
        title: '选择文件夹',
        body: dirs.map(([d, note]) => `<div class="li rp" role="radio" data-dir="${d}" data-note="${note}"><span class="radio ${d === IMPORT_STATE.dir ? 'on' : ''}"></span>${ic('folder', 'c-v')}<div class="tx"><div class="h">${d}</div><div class="s">${note}</div></div></div>`).join('') + '<div class="t-bs c-v" style="padding:8px 24px 16px">真机上这里会打开系统的文件夹选择器，不会改动默认下载目录。</div>',
        onMount: (sheet, item) => sheet.addEventListener('click', (ev) => {
          const row = ev.target.closest('[data-dir]');
          if (!row) return;
          IMPORT_STATE.dir = row.dataset.dir;
          IMPORT_STATE.dirNote = row.dataset.note;
          setTimeout(() => { item.close(); render(); }, 150);
          $$('.radio', sheet).forEach((r) => r.classList.toggle('on', r.closest('[data-dir]') === row));
        }),
      });
    } else if (t.closest('[data-edit]')) {
      const i = Number(t.closest('[data-ri]').dataset.ri);
      openRuleEditor(IMPORT_STATE.rules[i], (r) => { IMPORT_STATE.rules[i] = r; render(); snack('规则已保存'); });
    } else if (t.closest('[data-rdel]')) {
      const i = Number(t.closest('[data-ri]').dataset.ri);
      const removed = IMPORT_STATE.rules.splice(i, 1)[0];
      render();
      snack('已删除规则', { action: '撤销', onAction: () => { IMPORT_STATE.rules.splice(i, 0, removed); render(); } });
    } else if (t.closest('[data-addrule]')) openRuleEditor(null, (r) => { IMPORT_STATE.rules.push(r); render(); snack('已添加规则'); });
    else if (t.closest('[data-test]')) {
      openDialog({
        title: '匹配测试',
        text: '输入一个文件名，看看会命中哪条规则、解析出什么。',
        body: `<div class="field"><label>文件名</label><input value="RikuMotion - 恋爱サーキュレーション [mN7bVc].mkv"></div><div class="help" data-out style="margin-top:10px;line-height:1.6"></div>`,
        actions: [{ label: '关闭' }],
        onMount: (dialog) => {
          const run = () => {
            const name = $('input', dialog).value;
            const all = [...IMPORT_STATE.rules.map((r, i) => ({ ...r, label: `自定义 ${i + 1}` })), { kind: '模板', text: 'Iwara - {title} [{id}] [{quality}]', label: '当前命名' }, { kind: '模板', text: '{title} [{id}]', label: '官网默认' }];
            const hit = all.map((r) => ({ r, res: testRule(r.kind, r.text, name) })).find((x) => x.res.ok);
            $('[data-out]', dialog).innerHTML = hit ? `<span style="color:var(--success);font-weight:500">命中「${hit.r.label}」</span><br>${esc(hit.res.msg)}` : '<span class="c-e" style="font-weight:500">所有规则都没有匹配</span><br>这个文件会出现在扫描结果的「未匹配」里。';
          };
          $('input', dialog).addEventListener('input', run);
          run();
        },
      });
    } else if (t.closest('[data-scan]')) Nav.push('import-result');
  });
  render();
  return { el: page };
};

/* ---------- 本地导入：扫描结果 ---------- */
Screens['import-result'] = () => {
  const files = [];
  const rand = seeded(77);
  for (let i = 0; i < 36; i++) {
    const base = BASE_VIDEOS[i % BASE_VIDEOS.length][0].replace(/^【[^】]*】/, '');
    const id = Math.random().toString(36).slice(2, 8);
    const q = ['Source', '1080', '540'][Math.floor(rand() * 3)];
    const rule = i % 9 === 4 ? '自定义 1' : i % 7 === 3 ? '官网默认' : '当前命名';
    files.push(i < 4 ? { ...IMPORT_FILES[i], state: 'ok' } : { fn: rule === '自定义 1' ? `${authorById(BASE_VIDEOS[i % BASE_VIDEOS.length][1]).name} - ${base} [${id}].mkv` : rule === '官网默认' ? `${base} [${id}] [${q}].mp4` : `Iwara - ${base} [${id}] [${q}].mp4`, title: base, id, q: rule === '自定义 1' ? '按分辨率推断' : q, rule, state: 'ok' });
  }
  files.push(...IMPORT_FILES.filter((f) => f.state === 'exists'), { ...IMPORT_FILES[5], fn: 'Iwara - 千本桜 雪夜版 [Rt66Yw] [Source].mp4', title: '千本桜 雪夜版', id: 'Rt66Yw' }, { ...IMPORT_FILES[6], fn: 'Iwara - ロキ 光追版 [Lp09Aa] [540].mp4', title: 'ロキ 光追版', id: 'Lp09Aa', q: '540' });
  files.push(...IMPORT_FILES.filter((f) => f.state === 'miss'));
  const count = { ok: files.filter((f) => f.state === 'ok').length, exists: files.filter((f) => f.state === 'exists').length, miss: files.filter((f) => f.state === 'miss').length };
  let filterState = 'ok';
  const selected = new Set(files.filter((f) => f.state === 'ok').map((f) => f.fn));
  const page = el(`<div><div style="height:var(--status-h);flex:none"></div>${appbar('扫描结果')}<div class="scroller" data-body style="display:flex;flex-direction:column"></div>
    <div class="bottombar" data-bb style="display:none"><button class="btn filled rp" data-import></button></div></div>`);
  const body = $('[data-body]', page);
  liftOnScroll(body, $('.appbar', page));

  const scanning = () => {
    body.innerHTML = `<div class="scanning"><div class="t-bm c-v">正在扫描 ${esc(IMPORT_STATE.dir)}${IMPORT_STATE.recursive ? ' 及子文件夹' : ''}</div><div class="big" data-n>0</div><div class="t-bm c-v">个视频文件</div><div class="lp indet" style="width:200px;flex:none"><i></i></div><div class="t-bs c-o mono" data-path style="max-width:300px" class="clamp1"></div></div>`;
    let n = 0;
    const total = files.length;
    const timer = setInterval(() => {
      n = Math.min(total, n + 1 + Math.floor(Math.random() * 3));
      const numberNode = $('[data-n]', body);
      if (!numberNode) { clearInterval(timer); return; }
      numberNode.textContent = n;
      $('[data-path]', body).textContent = `${IMPORT_STATE.dir}/${files[Math.min(n, total - 1)].fn.slice(0, 34)}…`;
      if (n >= total) { clearInterval(timer); setTimeout(results, 400); }
    }, 70);
  };

  const fileHtml = (f) => `<div class="fileitem ${f.state === 'ok' ? 'rp' : ''}" data-fn="${esc(f.fn)}" ${f.state === 'ok' ? 'role="checkbox"' : ''}>
    ${f.state === 'ok' ? `<span class="cbw" style="margin:-4px -4px 0 -8px"><span class="cb ${selected.has(f.fn) ? 'on' : ''}">${ic('check')}</span></span>` : `<span class="fic">${ic(f.state === 'miss' ? 'help' : 'movie')}</span>`}
    <div class="grow"><div class="fn">${esc(f.fn)}</div>
      ${f.state === 'miss' ? '<div class="pr c-v" style="font-weight:400">没有规则匹配这个文件名</div><div class="rl"><span class="pilltag e">未匹配</span><button class="tbtn rp" data-addfor style="height:28px;padding:0 8px;font-size:12px">添加规则</button></div>'
        : `<div class="pr">${esc(f.title)}</div><div class="rl"><span class="pilltag mono">${esc(f.id)}</span><span class="pilltag">${esc(f.q)}</span><span class="pilltag p">${esc(f.rule)}</span>${f.state === 'exists' ? '<span class="pilltag">已在已下载中</span>' : ''}</div>`}
    </div></div>`;

  const results = () => {
    body.innerHTML = `<div style="padding:8px 16px 0" class="fade-in"><div class="t-hs">扫描到 ${files.length} 个视频</div><div class="t-bm c-v" style="margin-top:4px">${esc(IMPORT_STATE.dir)}${IMPORT_STATE.recursive ? ' · 包含子文件夹' : ''}</div></div>
      <div class="toolrow" style="padding:12px 16px 4px;height:auto;flex-wrap:wrap">${[['ok', '可导入'], ['exists', '已存在'], ['miss', '未匹配']].map(([id, label]) => `<button class="chip plain rp ${filterState === id ? 'on' : ''}" data-fs="${id}">${filterState === id ? ic('check', 's18') : ''}${label} ${count[id]}</button>`).join('')}</div>
      ${filterState === 'ok' ? `<div style="display:flex;align-items:center;padding:4px 16px 0 8px"><button class="tbtn rp" data-selall style="color:var(--on-surface-variant)">${selected.size === count.ok ? '取消全选' : '全选'}</button><span class="t-bs c-v" style="margin-left:auto">已选 ${selected.size} 个</span></div>` : ''}
      <div data-files>${files.filter((f) => f.state === filterState).map(fileHtml).join('')}</div><div style="height:16px"></div>`;
    $('[data-bb]', page).style.display = '';
    const btn = $('[data-import]', page);
    btn.textContent = `导入 ${selected.size} 个视频`;
    btn.disabled = !selected.size;
  };

  page.addEventListener('click', (e) => {
    const t = e.target;
    if (t.closest('[data-fs]')) { filterState = t.closest('[data-fs]').dataset.fs; results(); }
    else if (t.closest('[data-selall]')) { if (selected.size === count.ok) selected.clear(); else files.filter((f) => f.state === 'ok').forEach((f) => selected.add(f.fn)); results(); }
    else if (t.closest('[data-addfor]')) openRuleEditor(null, (r) => { IMPORT_STATE.rules.push(r); snack('已添加规则，重新扫描后生效', { action: '重新扫描', onAction: scanning }); });
    else if (t.closest('[data-fn][role="checkbox"]')) {
      const row = t.closest('[data-fn]');
      const fn = row.dataset.fn;
      if (selected.has(fn)) selected.delete(fn); else selected.add(fn);
      $('.cb', row).classList.toggle('on', selected.has(fn));
      const btn = $('[data-import]', page);
      btn.textContent = `导入 ${selected.size} 个视频`;
      btn.disabled = !selected.size;
      const counter = $('[data-selall]', body)?.nextElementSibling;
      if (counter) counter.textContent = `已选 ${selected.size} 个`;
    } else if (t.closest('[data-import]')) {
      const btn = t.closest('[data-import]');
      btn.classList.add('loading');
      btn.innerHTML = `${SPINNER}正在导入`;
      $('.spinner', btn).parentElement.classList.add('spin');
      setTimeout(() => {
        const n = selected.size;
        Nav.pop();
        setTimeout(() => { Nav.pop(); snack(`已导入 ${n} 个视频，作者信息会在后台补全`, { action: '查看', onAction: () => Nav.push('downloaded') }); }, 340);
      }, 1300);
    }
  });
  scanning();
  return { el: page };
};

/* ---------- 历史 ---------- */
Screens.history = () => {
  const page = el(`<div><div style="height:var(--status-h);flex:none"></div>
    ${appbar('历史', `<button class="ib rp" data-hsearch aria-label="搜索">${ic('search')}</button><button class="ib rp" data-hmore aria-label="更多">${ic('more_vert')}</button>`)}
    <div class="scroller" data-body></div></div>`);
  const body = $('[data-body]', page);
  let filter = '';
  liftOnScroll(body, $('.appbar', page));
  const label = (it) => `${it.progress >= 1 ? '看完' : `看到 ${fmtTime(it.video.dur * it.progress)}`} · ${esc(it.at)}`;
  const render = () => {
    const groups = HISTORY.map((g) => ({ ...g, items: g.items.filter((it) => !filter || it.video.title.toLowerCase().includes(filter.toLowerCase())) })).filter((g) => g.items.length);
    if (!HISTORY.some((g) => g.items.length)) { body.innerHTML = emptyHtml('history', '还没有观看记录'); return; }
    if (!groups.length) { body.innerHTML = emptyHtml('search_off', `历史里没有「${filter}」`); return; }
    body.innerHTML = groups.map((g) => `<div class="gh">${g.group}</div>${S.layout === 'list'
      ? `<div class="rows">${g.items.map((it) => videoRow({ ...it.video, progress: it.progress }, { meta2: label(it) })).join('')}</div>`
      : `<div class="grid">${g.items.map((it) => videoCard({ ...it.video, progress: it.progress, time: it.progress >= 1 ? '看完' : `看到 ${fmtTime(it.video.dur * it.progress)}` })).join('')}</div>`}`).join('') + '<div class="endnote">长按可从历史中删除</div><div style="height:calc(var(--gesture-h) + 16px)"></div>';
  };
  onLongPress(body, '[data-id]', (node) => {
    openMenu(node.querySelector('.cover') || node, [{ label: '从历史中删除', icon: 'delete', danger: true, onClick: () => {
      HISTORY.forEach((g) => { g.items = g.items.filter((it) => it.video.id !== node.dataset.id); });
      node.animate([{ opacity: 1, transform: 'none' }, { opacity: 0, transform: 'scale(.95)' }], { duration: 200 }).onfinish = render;
      snack('已删除 1 条记录');
    } }], { align: 'left' });
  });
  page.addEventListener('click', (e) => {
    if (e.target.closest('[data-hmore]')) {
      openMenu(e.target.closest('[data-hmore]'), [
        { label: '保留范围', icon: 'schedule', trail: S.historyKeep, onClick: () => openSheet({
          title: '历史保留范围',
          body: ['30 天', '90 天', '180 天', '永久保留'].map((k) => `<div class="li rp" role="radio" data-keep="${k}"><span class="radio ${S.historyKeep === k ? 'on' : ''}"></span><div class="tx"><div class="h">${k}</div></div></div>`).join('') + '<div class="t-bs c-v" style="padding:8px 24px 16px">超过范围的记录会在下次启动时清理。</div>',
          onMount: (sheet, item) => sheet.addEventListener('click', (ev) => {
            const row = ev.target.closest('[data-keep]');
            if (!row) return;
            setState({ historyKeep: row.dataset.keep });
            $$('.radio', sheet).forEach((r) => r.classList.toggle('on', r.closest('[data-keep]') === row));
            setTimeout(() => item.close(), 160);
          }),
        }) },
        { divider: true },
        { label: '清空历史', icon: 'delete_sweep', danger: true, onClick: () => {
          const n = HISTORY.reduce((s, g) => s + g.items.length, 0) + 118;
          openDialog({
            title: '清空历史记录？',
            text: `${n} 条观看记录和观看进度都会被删除，无法恢复。已下载的视频不受影响。`,
            actions: [{ label: '取消' }, { label: '清空', danger: true, onClick: () => { HISTORY.forEach((g) => { g.items = []; }); render(); snack('历史记录已清空'); } }],
          });
        } },
      ]);
    } else if (e.target.closest('[data-hsearch]')) {
      const bar = $('.appbar', page);
      const field = el(`<div class="rise-in" style="position:absolute;inset:0;display:flex;align-items:center;gap:4px;padding:0 4px;background:var(--sc);z-index:2">
        <button class="ib rp on-surface" data-close>${ic('arrow_back')}</button><input placeholder="搜索历史" style="flex:1;height:48px;font-size:calc(16px*var(--k));caret-color:var(--primary)"></div>`);
      bar.appendChild(field);
      $('input', field).focus();
      $('input', field).addEventListener('input', (ev) => { filter = ev.target.value.trim(); render(); });
      $('[data-close]', field).onclick = (ev) => { ev.stopPropagation(); filter = ''; field.remove(); render(); };
    }
  });
  const unsub = onState((p) => { if ('layout' in p) render(); });
  render();
  return { el: page, onDestroy: unsub };
};

/* ---------- 最爱 ---------- */
Screens.favorites = () => {
  let kind = 'video';
  const page = el(`<div><div style="height:var(--status-h);flex:none"></div>${appbar('最爱')}
    <div style="padding:4px 16px 8px;flex:none"><div class="seg big" role="group">${[['video', '视频'], ['image', '图片']].map(([id, label]) => `<button class="${id === kind ? 'on' : ''}" data-k="${id}">${ic('check', 'ck')}${label}</button>`).join('')}</div></div>
    <div class="scroller" data-body></div></div>`);
  const body = $('[data-body]', page);
  liftOnScroll(body, $('.appbar', page));
  const render = async () => {
    body.innerHTML = skeletonHtml(kind === 'image' ? 'masonry' : S.layout);
    await wait(380);
    body.innerHTML = (kind === 'video' ? videoListHtml(genVideos('fav', 1, 16, 'likes')) : masonryHtml(genImages('fav', 1, 14))) + '<div style="height:calc(var(--gesture-h) + 16px)"></div>';
    body.firstElementChild.classList.add('fade-in');
  };
  page.addEventListener('click', (e) => {
    const b = e.target.closest('[data-k]');
    if (!b || b.dataset.k === kind) return;
    kind = b.dataset.k;
    $$('[data-k]', page).forEach((x) => x.classList.toggle('on', x === b));
    render();
  });
  const unsub = onState((p) => { if ('layout' in p && kind === 'video') render(); });
  render();
  return { el: page, onDestroy: unsub };
};

/* ---------- 播单 ---------- */
Screens.playlists = () => {
  const page = el(`<div><div style="height:var(--status-h);flex:none"></div>${appbar('播单', `<button class="ib rp" data-new aria-label="新建播单">${ic('add')}</button>`)}<div class="scroller" data-body></div></div>`);
  const body = $('[data-body]', page);
  liftOnScroll(body, $('.appbar', page));
  const render = () => { body.innerHTML = PLAYLISTS.length ? `${PLAYLISTS.map(playlistRow).join('')}<div class="endnote">长按播单可重命名或删除</div>` : emptyHtml('playlist_play', '还没有播单', '<button class="btn tonal rp" data-new>新建播单</button>'); };
  const createDialog = (p) => openDialog({
    title: p ? '重命名播单' : '新建播单',
    body: `<div class="field"><label>播单名称</label><input value="${esc(p?.name || '')}" maxlength="40"></div>`,
    actions: [{ label: '取消' }, {
      label: p ? '保存' : '创建',
      onClick: (_, dialog) => {
        const name = $('input', dialog).value.trim();
        if (!name) { $('.field', dialog).classList.add('err'); return false; }
        if (p) p.name = name; else PLAYLISTS.unshift({ id: `p${Date.now()}`, name, count: 0, seed: 44 });
        render();
        snack(p ? '已重命名' : `已创建「${name}」`);
        return true;
      },
    }],
    onMount: (dialog) => setTimeout(() => $('input', dialog).focus(), 250),
  });
  onLongPress(body, '[data-go="playlist"]', (node) => {
    const p = PLAYLISTS.find((x) => x.id === node.dataset.id);
    openMenu(node.querySelector('.cover'), [
      { label: '重命名', icon: 'edit', onClick: () => createDialog(p) },
      { label: '删除播单', icon: 'delete', danger: true, onClick: () => confirmDelete({
        title: `删除「${p.name}」？`, text: `播单里的 ${p.count} 个视频不会被删除，只是不再归在这个播单里。`, label: '删除',
        onConfirm: () => { PLAYLISTS.splice(PLAYLISTS.indexOf(p), 1); render(); snack('播单已删除'); },
      }) },
    ], { align: 'left' });
  });
  page.addEventListener('click', (e) => { if (e.target.closest('[data-new]')) createDialog(); });
  render();
  return { el: page };
};

Screens.playlist = ({ id }) => {
  const p = PLAYLISTS.find((x) => x.id === id) || PLAYLISTS[0];
  const videos = genVideos('playlist', p.seed, Math.min(p.count, 14), 'date');
  const page = el(`<div><div style="height:var(--status-h);flex:none"></div>${appbar(p.name, `<button class="ib rp" data-pshare aria-label="分享">${ic('share')}</button>`)}
    <div class="scroller" data-body>
      <div style="padding:8px 16px 16px;display:flex;gap:16px;align-items:center">
        <div class="cover" style="width:132px;height:96px;border-radius:12px;flex:none;aspect-ratio:auto">${artHtml(p.seed)}</div>
        <div class="grow"><div class="t-tl" style="font-size:calc(20px*var(--k))">${esc(p.name)}</div><div class="t-bm c-v" style="margin-top:4px">${p.count} 个视频 · ${esc(ME.name)} · 公开</div>
          <button class="btn filled small rp" data-go="video" data-id="${videos[0]?.id}" style="margin-top:12px">${ic('play_arrow')}播放全部</button></div></div>
      <div data-list></div><div style="height:calc(var(--gesture-h) + 16px)"></div></div></div>`);
  const body = $('[data-body]', page);
  liftOnScroll(body, $('.appbar', page));
  const render = () => { $('[data-list]', page).innerHTML = videos.length ? videoListHtml(videos) : emptyHtml('playlist_add', '这个播单还是空的。在视频页点「播单」把作品加进来。'); };
  page.addEventListener('click', (e) => { if (e.target.closest('[data-pshare]')) snack('播单链接已复制'); });
  const unsub = onState((x) => { if ('layout' in x) render(); });
  render();
  return { el: page, onDestroy: unsub };
};

/* ---------- 关注与粉丝、好友、黑名单 ---------- */
const userRow = (id, trail) => {
  const a = authorById(id);
  return `<div class="urow rp" role="button" data-go="author" data-id="${id}" data-uid="${id}">${avatar(id, 's48')}<div class="tx grow"><div class="h clamp1">${esc(a.name)}</div><div class="s">@${a.user}</div></div>${trail}</div>`;
};

Screens.follows = ({ tab = 'following' }) => {
  let current = tab;
  const page = el(`<div><div style="height:var(--status-h);flex:none"></div>${appbar('关注和粉丝')}
    <div class="stabs fill" role="tablist"><button class="stab rp ${current === 'following' ? 'on' : ''}" data-ft="following"><span class="lb">关注中</span><span class="cnt">${FOLLOWING.length + 121}</span></button><button class="stab rp ${current === 'fans' ? 'on' : ''}" data-ft="fans"><span class="lb">粉丝</span><span class="cnt">${ME.fans}</span></button><i class="ind"></i></div>
    <div class="scroller" data-body></div></div>`);
  const body = $('[data-body]', page);
  const tabs = $('.stabs', page);
  const render = () => {
    const ids = current === 'following' ? [...FOLLOWING] : FANS;
    body.innerHTML = `<div class="fade-in">${ids.map((id) => userRow(id, followButton(id))).join('')}</div><div class="endnote">只显示前 ${ids.length} 位</div>`;
  };
  tabs.addEventListener('click', (e) => {
    const b = e.target.closest('[data-ft]');
    if (!b) return;
    current = b.dataset.ft;
    $$('.stab', tabs).forEach((x) => x.classList.toggle('on', x === b));
    moveIndicator(tabs);
    render();
  });
  render();
  requestAnimationFrame(() => moveIndicator(tabs));
  return { el: page, onShow: () => moveIndicator(tabs) };
};

Screens.friends = () => {
  const page = el(`<div><div style="height:var(--status-h);flex:none"></div>${appbar('好友')}<div class="scroller" data-body></div></div>`);
  const body = $('[data-body]', page);
  liftOnScroll(body, $('.appbar', page));
  const render = () => {
    body.innerHTML = `${FRIEND_REQ.length ? `<div class="gh">好友请求 · ${FRIEND_REQ.length}</div>${FRIEND_REQ.map((id) => userRow(id, `<div style="display:flex;gap:8px"><button class="btn small outlined neutral rp" data-deny="${id}">拒绝</button><button class="btn small filled rp" data-accept="${id}">同意</button></div>`)).join('')}` : ''}
      <div class="gh">好友 · ${FRIENDS.length}</div>${FRIENDS.map((id) => userRow(id, `<button class="ib rp" data-fmore="${id}" aria-label="更多">${ic('more_vert')}</button>`)).join('')}`;
  };
  const collapse = (row, then) => row.animate([{ opacity: 1, height: `${row.offsetHeight}px` }, { opacity: 0, height: '0px', minHeight: '0px', paddingTop: '0px', paddingBottom: '0px' }], { duration: 260, easing: EASE_STD }).onfinish = then;
  body.addEventListener('click', (e) => {
    const accept = e.target.closest('[data-accept]');
    const deny = e.target.closest('[data-deny]');
    const more = e.target.closest('[data-fmore]');
    if (accept || deny || more) e.stopPropagation(); else return;
    if (accept || deny) {
      const id = (accept || deny).dataset.accept || (deny || accept).dataset.deny;
      collapse(e.target.closest('.urow'), () => {
        FRIEND_REQ.splice(FRIEND_REQ.indexOf(id), 1);
        if (accept) FRIENDS.unshift(id);
        render();
      });
      snack(accept ? `已添加 ${authorById(id).name} 为好友` : '已拒绝好友请求');
    } else {
      const id = more.dataset.fmore;
      openMenu(more, [
        { label: '发私信', icon: 'mail', onClick: () => openNewMessage(authorById(id)) },
        { label: '删除好友', icon: 'person_remove', danger: true, onClick: () => confirmDelete({
          title: `删除好友 ${authorById(id).name}？`, text: '对方不会收到通知。之后需要重新发送好友请求。', label: '删除',
          onConfirm: () => { FRIENDS.splice(FRIENDS.indexOf(id), 1); render(); snack('已删除好友'); },
        }) },
      ]);
    }
  }, true);
  render();
  return { el: page };
};

Screens.blocklist = () => {
  const page = el(`<div><div style="height:var(--status-h);flex:none"></div>${appbar('黑名单')}<div class="scroller" data-body></div></div>`);
  const body = $('[data-body]', page);
  liftOnScroll(body, $('.appbar', page));
  const render = () => {
    body.innerHTML = BLOCKED.length ? `<div class="hint" style="margin-top:4px">${ic('info', 's16')} 只在本机生效，不会同步到 Iwara 账号，也不会通知对方。被拉黑作者的主页、历史和已下载的视频仍然正常显示。</div>
      ${BLOCKED.map((id) => userRow(id, `<button class="btn small outlined rp" data-unblock="${id}">解除</button>`)).join('')}`
      : emptyHtml('block', '黑名单是空的。在作者主页的「更多」里可以拉黑。');
    $('.hint .ms', body)?.style.setProperty('vertical-align', '-3px');
  };
  body.addEventListener('click', (e) => {
    const b = e.target.closest('[data-unblock]');
    if (!b) return;
    e.stopPropagation();
    const id = b.dataset.unblock;
    const row = b.closest('.urow');
    row.animate([{ opacity: 1, height: `${row.offsetHeight}px` }, { opacity: 0, height: '0px', minHeight: '0px', paddingTop: '0px', paddingBottom: '0px' }], { duration: 260, easing: EASE_STD }).onfinish = () => {
      const i = BLOCKED.indexOf(id);
      BLOCKED.splice(i, 1);
      render();
      snack(`已解除拉黑 ${authorById(id).name}`, { action: '撤销', onAction: () => { BLOCKED.splice(i, 0, id); render(); } });
    };
  }, true);
  render();
  return { el: page };
};

/* ---------- 通知与私信 ---------- */
Screens.notifications = () => {
  const page = el(`<div><div style="height:var(--status-h);flex:none"></div>${appbar('通知', `<button class="tbtn rp" data-readall style="margin-right:8px">${ic('done_all')}全部已读</button>`)}<div class="scroller" data-body></div></div>`);
  const body = $('[data-body]', page);
  liftOnScroll(body, $('.appbar', page));
  const render = () => {
    body.innerHTML = `<div style="height:4px"></div>${NOTIFICATIONS.map((n) => {
      const v = n.video != null ? makeVideo(n.video, `notif-${n.video}`, 3, seeded(n.video + 9)) : null;
      return `<div class="ncard rp" role="button" data-nid="${n.id}">
        <div class="nh">${avatar(n.a, 's32')}<div class="ev"><b>${authorName(n.a)}</b> ${n.ev}</div><span class="tm">${n.t}<span class="udot ${n.unread ? '' : 'gone'}" aria-label="${n.unread ? '未读' : ''}"></span></span></div>
        <div class="quote">${esc(n.text)}</div>
        ${v ? `<div class="from"><div class="cover">${artHtml(v.seed)}</div><span class="clamp2">来自视频：${esc(v.title)}</span></div>` : ''}</div>`;
    }).join('')}<div style="height:calc(var(--gesture-h) + 16px)"></div>`;
    $('[data-readall]', page).disabled = !unreadNotif();
  };
  page.addEventListener('click', (e) => {
    if (e.target.closest('[data-readall]')) {
      NOTIFICATIONS.forEach((n) => { n.unread = false; });
      $$('.udot', body).forEach((d) => d.classList.add('gone'));
      $('[data-readall]', page).disabled = true;
      refreshBadges();
      return;
    }
    const card = e.target.closest('[data-nid]');
    if (!card) return;
    const n = NOTIFICATIONS.find((x) => x.id === card.dataset.nid);
    n.unread = false;
    $('.udot', card).classList.add('gone');
    refreshBadges();
    setTimeout(() => {
      if (n.video != null) Nav.push('video', { id: makeVideo(n.video, `notif-${n.video}`, 3, seeded(n.video + 9)).id });
      else Nav.push('author', { id: 'me' });
    }, 160);
  });
  render();
  return { el: page };
};

Screens.conversations = () => {
  const page = el(`<div><div style="height:var(--status-h);flex:none"></div>${appbar('私信')}<div class="scroller" data-body></div></div>`);
  const body = $('[data-body]', page);
  liftOnScroll(body, $('.appbar', page));
  const render = () => {
    body.innerHTML = CONVERSATIONS.map((c) => `<div class="conv rp ${c.unread ? 'unread' : ''}" role="button" data-cid="${c.id}">${avatar(c.a, 's48')}
      <div class="tx"><div class="h clamp1">${authorName(c.a)}</div><div class="s clamp1">${esc(c.last)}</div></div>
      <div class="rt"><span class="tm">${c.t}</span><span class="udot ${c.unread ? '' : 'gone'}"></span></div></div>`).join('') + '<div class="endnote">要给新的作者发私信，请到对方主页点「私信」</div>';
  };
  body.addEventListener('click', (e) => {
    const row = e.target.closest('[data-cid]');
    if (!row) return;
    const c = CONVERSATIONS.find((x) => x.id === row.dataset.cid);
    c.unread = false;
    refreshBadges();
    Nav.push('chat', { id: c.id });
  });
  render();
  return { el: page, onShow: render };
};

Screens.chat = ({ id }) => {
  const conv = CONVERSATIONS.find((c) => c.id === id) || CONVERSATIONS[1];
  const msgs = MESSAGES[conv.id] || (MESSAGES[conv.id] = [{ day: '12 月 11 日' }, { from: conv.a, text: '你好，看了你的作品，想请教一下布光。', t: '20:31' }, { from: 'me', text: '可以呀，你想问哪一部分？', t: '20:45' }, { day: '今天' }, { from: conv.a, text: conv.last, t: conv.t.includes(':') ? conv.t : '09:20' }]);
  const page = el(`<div><div style="height:var(--status-h);flex:none"></div>
    ${appbar('消息', `<button class="ib rp" data-go="author" data-id="${conv.a}" aria-label="查看主页">${ic('account_circle')}</button>`)}
    <div class="scroller" data-body style="background:var(--surface)"><div class="msgs"></div></div>
    <div class="cbar"><input placeholder="输入消息" aria-label="输入消息"><button class="ib rp" data-send aria-label="发送" disabled>${ic('send')}</button></div></div>`);
  const body = $('[data-body]', page);
  const list = $('.msgs', page);
  const input = $('input', page);
  const send = $('[data-send]', page);
  liftOnScroll(body, $('.appbar', page));
  const render = () => {
    let html = '';
    let group = null;
    const flush = () => {
      if (!group) return;
      const mine = group.from === 'me';
      html += `<div class="mgrp ${mine ? 'me' : ''}">${avatar(group.from, 's32')}<div class="bubs">${`<div class="who2">${mine ? esc(ME.name) : authorName(group.from)}</div>`}${group.items.map((m) => `<div class="bub ${m.fresh ? 'in' : ''} ${m.sending ? 'sending' : ''}">${esc(m.text)}<span class="bt">${m.sending ? '发送中' : m.t}</span></div>`).join('')}</div></div>`;
      group = null;
    };
    msgs.forEach((m) => {
      if (m.day) { flush(); html += `<div class="dsep">${m.day}</div>`; return; }
      if (!group || group.from !== m.from) { flush(); group = { from: m.from, items: [] }; }
      group.items.push(m);
    });
    flush();
    list.innerHTML = html;
    msgs.forEach((m) => { m.fresh = false; });
  };
  const submit = () => {
    const text = input.value.trim();
    if (!text) return;
    const now = new Date();
    const msg = { from: 'me', text, t: `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`, fresh: true, sending: true };
    msgs.push(msg);
    conv.last = text;
    conv.t = msg.t;
    input.value = '';
    send.disabled = true;
    send.style.color = '';
    render();
    body.scrollTo({ top: body.scrollHeight, behavior: 'smooth' });
    setTimeout(() => { msg.sending = false; const last = $$('.bub', list).pop(); last.classList.remove('sending'); $('.bt', last).textContent = msg.t; }, 700);
  };
  input.addEventListener('input', () => { send.disabled = !input.value.trim(); send.style.color = input.value.trim() ? 'var(--primary)' : ''; });
  input.addEventListener('keydown', (e) => { if (e.key === 'Enter') submit(); });
  send.addEventListener('click', submit);
  render();
  requestAnimationFrame(() => { body.scrollTop = body.scrollHeight; });
  return { el: page };
};

/* ---------- 设置 ---------- */
const SETTING_CATS = [
  { id: 'look', icon: 'palette', title: '外观与浏览', desc: '深色模式、跟随壁纸取色、作品列表布局、工作模式' },
  { id: 'player', icon: 'play_circle', title: '播放器', desc: '自动播放、手势控制、进度预览、缓冲与网络' },
  { id: 'download', icon: 'download', title: '下载与存储', desc: '下载文件夹、命名格式、任务恢复与重试、缓存清理' },
  { id: 'about', icon: 'info', title: '关于与更新', desc: '版本信息、检查更新、源代码仓库' },
];
Screens.settings = () => {
  const page = el(`<div><div style="height:var(--status-h);flex:none"></div>${appbar('设置')}
    <div class="scroller" data-body>${SETTING_CATS.map((c) => `<div class="catcard rp" role="button" data-go="settings-cat" data-cat="${c.id}"><span class="ic">${ic(c.icon)}</span><div class="grow"><div class="t-bl">${c.title}</div><div class="t-bm c-v" style="margin-top:2px">${c.desc}</div></div>${ic('chevron_right', 'c-v')}</div>`).join('')}</div></div>`);
  liftOnScroll($('[data-body]', page), $('.appbar', page));
  return { el: page };
};

const swRow = (key, title, desc = '') => `<div class="srow rp" role="switch" aria-checked="${!!S[key]}" data-sw="${key}"><div class="tx"><div class="h">${title}</div>${desc ? `<div class="s">${desc}</div>` : ''}</div><span class="sw ${S[key] ? 'on' : ''}"></span></div>`;
const segRow = (key, title, options, desc = '') => `<div class="sblock"><div class="h">${title}</div>${desc ? `<div class="t-bm c-v" style="margin:-6px 0 10px">${desc}</div>` : ''}<div class="seg big" role="group">${options.map(([v, label]) => `<button class="${S[key] === v ? 'on' : ''}" data-seg="${key}" data-v="${v}">${ic('check', 'ck')}${label}</button>`).join('')}</div></div>`;
const navRow = (act, title, desc, icon = 'chevron_right') => `<div class="srow rp" role="button" data-sact="${act}"><div class="tx"><div class="h">${title}</div><div class="s" data-desc="${act}">${desc}</div></div>${icon ? ic(icon, 'c-v') : ''}</div>`;

Screens['settings-cat'] = ({ cat }) => {
  const meta = SETTING_CATS.find((c) => c.id === cat) || SETTING_CATS[0];
  const page = el(`<div><div style="height:var(--status-h);flex:none"></div>${appbar(meta.title)}<div class="scroller" data-body></div></div>`);
  const body = $('[data-body]', page);
  liftOnScroll(body, $('.appbar', page));
  const render = () => {
    if (cat === 'look') {
      body.innerHTML = `<div class="gh">外观</div>${segRow('theme', '深色模式', [['system', '跟随系统'], ['light', '浅色'], ['dark', '深色']])}
        ${swRow('wallpaper', '跟随壁纸取色', '用系统壁纸的颜色代替 Awara 蓝')}
        <div class="gh">浏览</div>${segRow('layout', '作品列表布局', [['grid', '双列卡片'], ['list', '单列列表']], '已下载固定单列，图片固定双列瀑布流')}
        ${swRow('workMode', '工作模式', '视频封面会模糊')}
        <div class="gh">评论图片</div>${swRow('commentImg', '自动加载并显示', '关闭时，点击「加载图片」后才加载并显示图片')}<div style="height:24px"></div>`;
    } else if (cat === 'player') {
      body.innerHTML = `<div class="gh">播放与交互</div>
        ${swRow('autoPlay', '自动播放', '进入详情页后自动播放；关闭后仍会预缓冲并显示视频首帧')}
        ${swRow('rememberPos', '记住上次播放位置', '重新播放之前看过的视频时，自动定位到上次播放位置')}
        ${swRow('doubleTapSeek', '双击快进/快退', '双击画面左右两侧快退或快进；关闭后画面任意位置双击均切换播放/暂停')}
        ${swRow('sensorRotate', '启用重力感应旋屏', '全屏横屏播放时根据设备方向自动切换正反横屏')}
        ${swRow('seekThumb', '滑动缩略图预览', '拖动进度条时显示对应位置的画面')}
        ${S.seekThumb ? segRow('seekPos', '缩略图显示位置', [['center', '视频中间'], ['follow', '跟随进度条滑块']]) : ''}
        ${swRow('minimalProgress', '收起控件时显示底部细进度条')}
        ${segRow('downloadPlayer', '已下载视频的播放器', [['internal', '内置'], ['external', '第三方']], '选择用来播放已下载视频的播放器')}
        <div class="gh">网络与实验</div>
        ${swRow('expandedBuffer', '扩大缓冲区', '增加预读数据量以减少卡顿，会消耗更多内存与流量；下次打开视频生效')}
        ${swRow('multiCdnPlay', '多 CDN 播放（实验）', '验证可用节点后在缓冲视频时进行 CDN 启发式调度；下次打开视频生效')}<div style="height:24px"></div>`;
    } else if (cat === 'download') {
      body.innerHTML = `<div class="gh">下载</div>
        ${navRow('folder', '下载文件夹', 'Download/Awara')}
        ${navRow('naming', '下载视频命名格式', '<span class="mono">Iwara - {title} [{id}] [{quality}]</span>')}
        ${swRow('autoResume', '自动开始未完成的下载任务', '应用启动时自动继续未完成的下载任务')}
        ${swRow('autoRetry', '下载失败时静默重试', '后台自动静默重试 3 次')}
        ${swRow('multiCdnDl', '多 CDN 下载（实验）', '验证可用节点后并行下载，关闭时不探测其他节点；下次启动或恢复时生效')}
        ${swRow('cdnDebug', 'CDN 连接调试（实验）', '显示下载与在线播放中已验证的可用 CDN 数量和当前连接的节点名称')}
        <div class="gh">存储</div>
        ${navRow('cache', '清除缓存', `当前占用 ${S.cacheSize}`, '')}<div style="height:24px"></div>`;
    } else {
      body.innerHTML = `<div style="display:flex;flex-direction:column;align-items:center;padding:24px 16px 8px"><div class="appicon">${ic('play_arrow', 'fill')}</div><div class="t-tl" style="margin-top:12px">Awara</div><div class="t-bm c-v" style="margin-top:2px">1.6.0 · Iwara 第三方客户端</div></div>
        <div class="gh">更新</div>
        ${swRow('autoUpdate', '自动检查更新', '应用启动时自动检查 GitHub 新版本')}
        ${navRow('check', '检查更新', S.hasUpdate ? '<span class="c-p">发现新版本 1.7.0</span>' : '当前已是最新版本', '')}
        ${navRow('version', '版本信息', '1.6.0 (160) · release', '')}
        <div class="gh">源代码仓库</div>
        <div class="srow rp" role="button" data-sact="repo-old"><div class="tx"><div class="h" style="display:flex;align-items:center;gap:8px">re-ovo/awara <span class="pilltag e">已删库</span></div><div class="s">原作者仓库</div></div></div>
        <div class="srow rp" role="button" data-sact="repo"><div class="tx"><div class="h">Lynn-zy/awara</div><div class="s">当前维护 · 点击前往 GitHub</div></div>${ic('open_in_new', 'c-v')}</div><div style="height:24px"></div>`;
    }
  };
  body.addEventListener('click', (e) => {
    const t = e.target;
    const sw = t.closest('[data-sw]');
    const seg = t.closest('[data-seg]');
    const act = t.closest('[data-sact]')?.dataset.sact;
    if (sw) {
      const key = sw.dataset.sw;
      const on = toggleSwitch($('.sw', sw));
      setState({ [key]: on });
      if (key === 'seekThumb') render();
    } else if (seg) {
      setState({ [seg.dataset.seg]: seg.dataset.v });
      $$(`[data-seg="${seg.dataset.seg}"]`, body).forEach((b) => b.classList.toggle('on', b === seg));
    } else if (act === 'folder') snack('真机上这里会打开系统的文件夹选择器');
    else if (act === 'naming') openNamingDialog();
    else if (act === 'cache') {
      if (S.cacheSize === '0 B') { snack('当前没有可清理的缓存'); return; }
      openDialog({
        title: '清除缓存？',
        text: `清除图片与在线播放视频等缓存数据（共 ${S.cacheSize}）。已下载的视频、历史和设置不受影响。`,
        actions: [{ label: '取消' }, { label: '清除', danger: true, onClick: () => { const size = S.cacheSize; setState({ cacheSize: '0 B' }); render(); snack(`已清除缓存，释放 ${size}`); } }],
      });
    } else if (act === 'check') {
      const desc = $('[data-desc="check"]', body);
      desc.innerHTML = `<span class="spin" style="display:inline-flex;vertical-align:-4px;margin-right:6px;color:var(--primary)">${SPINNER.replace('spinner', 'spinner" style="width:16px;height:16px')}</span>检查中…`;
      setTimeout(() => {
        if (S.hasUpdate) { openUpdateDialog(); render(); }
        else { desc.textContent = '当前已是最新版本'; snack('已是最新版本'); }
      }, 1100);
    } else if (act === 'version') {
      openDialog({
        title: '版本信息',
        body: `<div class="t-bm" style="display:grid;grid-template-columns:auto 1fr;gap:8px 16px;color:var(--on-surface)"><span class="c-v">版本</span><span>1.6.0 (160)</span><span class="c-v">构建类型</span><span>release</span><span class="c-v">提交</span><span class="mono">f1325eb</span><span class="c-v">构建时间</span><span>2026-12-10 21:04</span><span class="c-v">系统</span><span>Android 15 · arm64-v8a</span></div>`,
        actions: [{ label: '复制', onClick: () => snack('版本信息已复制') }, { label: '关闭' }],
      });
    } else if (act === 'repo') openExternalLink('https://github.com/Lynn-zy/awara');
    else if (act === 'repo-old') snack('原作者仓库已删除，无法打开');
  });
  const openNamingDialog = () => {
    let template = 'Iwara - {title} [{id}] [{quality}]';
    openFullDialog({
      title: '下载视频命名格式',
      action: '保存',
      body: `<div style="padding:16px;display:flex;flex-direction:column;gap:20px">
        <div><div class="field"><label>命名模板</label><input class="mono" data-tpl value="${esc(template)}"></div><div class="help" data-err>自动加上 .mp4 扩展名</div></div>
        <div><div class="t-ts c-v" style="margin-bottom:8px">占位符</div><div class="tags" style="margin:0">${['{title}', '{id}', '{author}', '{quality}', '{date}'].map((p) => `<button class="chip plain rp mono" data-ph="${p}">${p}</button>`).join('')}</div></div>
        <div style="padding:12px 16px;border-radius:12px;background:var(--sc-low)"><div class="t-bs c-v">预览</div><div class="mono t-bm" data-pv style="margin-top:4px;word-break:break-all"></div></div>
        <button class="btn outlined neutral rp" data-reset style="align-self:flex-start">恢复官网默认格式</button>
        <div class="t-bs c-v" style="line-height:1.6">模板必须包含 {title} 和 {id}，占位符之间要有分隔符。文件名过长时只截断标题和作者，不截断 ID。</div></div>`,
      onMount: (dialog) => {
        const input = $('[data-tpl]', dialog);
        const check = () => {
          template = input.value;
          const ok = template.includes('{title}') && template.includes('{id}') && !/\}\{/.test(template);
          $('[data-err]', dialog).textContent = ok ? '自动加上 .mp4 扩展名' : !/\}\{/.test(template) ? '模板必须包含 {title} 和 {id}' : '占位符之间需要分隔符';
          $('[data-err]', dialog).classList.toggle('err', !ok);
          input.closest('.field').classList.toggle('err', !ok);
          $('[data-pv]', dialog).textContent = `${template.replace('{title}', '千本桜 雪夜舞台 重制').replace('{id}', 'k3J9xQ').replace('{quality}', 'Source').replace('{author}', 'KuroStudio_Official').replace('{date}', '2026-12-15')}.mp4`;
          return ok;
        };
        input.addEventListener('input', check);
        dialog.addEventListener('click', (e) => {
          const ph = e.target.closest('[data-ph]');
          if (ph) { input.value += ph.dataset.ph; check(); }
          if (e.target.closest('[data-reset]')) { input.value = 'Iwara - {title} [{id}] [{quality}]'; check(); }
        });
        dialog.dataset.check = '1';
        dialog.check = check;
        check();
      },
      onAction: (dialog) => {
        if (!dialog.check()) return false;
        $('[data-desc="naming"]', body).innerHTML = `<span class="mono">${esc(template)}</span>`;
        snack('命名格式已保存，之后的下载生效');
        return true;
      },
    });
  };
  render();
  return { el: page };
};

/* ---------- 登录 ---------- */
Screens.login = () => {
  const page = el(`<div><div class="scroller"><div style="position:absolute;top:var(--status-h);left:4px;z-index:2"><button class="ib rp on-surface" data-back aria-label="返回">${ic('arrow_back')}</button></div>
    <div class="login"><div class="appicon">${ic('play_arrow', 'fill')}</div><div class="t-hs" style="margin-top:20px">登录 Iwara</div><div class="t-bm c-v" style="margin-top:6px">使用 iwara.tv 的账号登录</div>
      <form autocomplete="off" onsubmit="return false">
        <div class="field"><label>用户名或邮箱</label>${ic('person')}<input data-user autocomplete="off"></div><div class="help" data-uhelp></div>
        <div class="field"><label>密码</label>${ic('lock')}<input data-pass type="password" autocomplete="off"><button type="button" class="ib rp" data-eye style="width:40px;height:40px;margin-right:-8px" aria-label="显示密码">${ic('visibility')}</button></div><div class="help" data-phelp>原型里随便填；密码填 wrong 可以看到错误状态</div>
        <button class="btn filled block rp" data-login disabled style="margin-top:12px;height:48px;border-radius:24px">登录</button>
      </form>
      <div class="links"><button class="tbtn rp" data-eula style="height:32px;font-size:13px">用户协议</button><span style="align-self:center">·</span><button class="tbtn rp" data-signup style="height:32px;font-size:13px">注册账号</button></div>
    </div></div></div>`);
  const user = $('[data-user]', page);
  const pass = $('[data-pass]', page);
  const btn = $('[data-login]', page);
  const sync = () => { btn.disabled = !user.value.trim() || !pass.value; };
  page.addEventListener('input', () => {
    sync();
    $$('.field', page).forEach((f) => f.classList.remove('err'));
    $('[data-phelp]', page).classList.remove('err');
  });
  page.addEventListener('click', async (e) => {
    if (e.target.closest('[data-eye]')) {
      const show = pass.type === 'password';
      pass.type = show ? 'text' : 'password';
      $('[data-eye] .ms', page).textContent = show ? 'visibility_off' : 'visibility';
    } else if (e.target.closest('[data-eula]')) openEulaSheet();
    else if (e.target.closest('[data-signup]')) openExternalLink('https://www.iwara.tv/register');
    else if (e.target.closest('[data-login]') && !btn.disabled) {
      btn.classList.add('loading', 'spin');
      btn.innerHTML = `${SPINNER}正在登录`;
      await wait(1200);
      btn.classList.remove('loading', 'spin');
      btn.textContent = '登录';
      if (pass.value === 'wrong') {
        pass.closest('.field').classList.add('err');
        $('[data-phelp]', page).classList.add('err');
        $('[data-phelp]', page).textContent = '用户名或密码错误';
        return;
      }
      setState({ account: 'ok' });
      Nav.pop();
      snack(`欢迎回来，${ME.name}`);
    }
  });
  page.addEventListener('keydown', (e) => { if (e.key === 'Enter' && !btn.disabled) btn.click(); });
  setTimeout(() => user.focus(), 480);
  return { el: page };
};

/* ---------- 首次启动：用户协议 ---------- */
const EULA_ITEMS = ['本软件仅供学习交流使用，不得用于商业用途，不得二次开发。', '请勿在任何公开社交平台上发布本软件的相关内容。', '使用本软件请遵守当地法律法规。', '本软件不会收集任何用户数据，仅会与 iwara.tv 通信。', '本软件为第三方客户端，与 Iwara 官方无关。'];
const openEulaSheet = () => openSheet({ title: '用户协议', body: `<div class="eula" style="padding:0 24px 24px"><ol style="margin-top:0">${EULA_ITEMS.map((t) => `<li>${t}</li>`).join('')}</ol></div>` });

Screens.eula = () => {
  const page = el(`<div><div class="scroller"><div class="eula">
    <div class="appicon">${ic('play_arrow', 'fill')}</div>
    <div class="t-hs" style="margin-top:24px">使用 Awara 前请阅读</div>
    <div class="t-bm c-v" style="margin-top:8px">Awara 是第三方 Iwara 客户端，与 Iwara 官方无关。</div>
    <ol>${EULA_ITEMS.map((t) => `<li>${t}</li>`).join('')}</ol>
    <button class="agree rp" data-agree role="checkbox" aria-checked="false"><span class="cbw"><span class="cb">${ic('check')}</span></span><span class="t-bl">我已阅读并同意以上协议</span></button>
    <div style="height:120px"></div></div></div>
    <div class="bottombar" style="background:var(--surface)"><button class="btn filled rp" data-go-on disabled style="height:48px;border-radius:24px">同意并继续</button></div></div>`);
  page.addEventListener('click', (e) => {
    if (e.target.closest('[data-agree]')) {
      const box = $('.cb', page);
      box.classList.toggle('on');
      $('[data-agree]', page).setAttribute('aria-checked', box.classList.contains('on'));
      $('[data-go-on]', page).disabled = !box.classList.contains('on');
    } else if (e.target.closest('[data-go-on]')) {
      setState({ eula: true });
      Nav.reset('root');
    }
  });
  return { el: page, onBack: () => true };
};

/* ---------- 启动：系统启动画面 ---------- */
const bootApp = async () => {
  const splash = el(`<div class="splash"><div class="appicon">${ic('play_arrow', 'fill')}</div></div>`);
  $('#overlay').appendChild(splash);
  const restoring = loggedIn() && S.account !== 'none';
  await wait(restoring ? 1100 : 700);
  Nav.reset(S.eula ? 'root' : 'eula', {}, { fade: false });
  const icon = $('.appicon', splash);
  icon.animate([{ transform: 'scale(1)', opacity: 1 }, { transform: 'scale(1.6)', opacity: 0 }], { duration: 380, easing: EASE_STD, fill: 'forwards' });
  splash.animate([{ opacity: 1 }, { opacity: 0 }], { duration: 380, delay: 120, easing: 'linear', fill: 'forwards' }).onfinish = () => splash.remove();
};
