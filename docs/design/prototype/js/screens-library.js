/* 库：下载任务（含模拟进度）、已下载、本地导入与扫描结果、历史、最爱、播单 */
(() => {
  const AW = window.AW;
  const M = AW.M;
  const { UI, icon, esc, video, user } = AW;
  const screens = AW.screens;

  // ================= 下载任务时钟 =================
  const Tasks = (AW.Tasks = { listeners: new Set() });
  const SIZE_MB = { Source: 980, 1080: 820, 540: 260, 360: 120 };
  const sizeOf = (task) => (task.app ? task.sizeMb : SIZE_MB[task.quality] || 600);
  /** 任务下载的是什么：视频任务显示封面和标题，应用更新任务显示应用图标和版本 */
  const subjectOf = (task) => (task.app
    ? { title: `Awara ${task.app}`, thumb: `<div class="app-thumb">${AW.appIcon(40)}</div>` }
    : { title: video(task.video).title, thumb: UI.coverArt(video(task.video).art) });
  Tasks.subscribe = (listener) => { Tasks.listeners.add(listener); return () => Tasks.listeners.delete(listener); };
  // 派发前复制一份：监听者在回调里重绘页面时会退订旧监听、订阅新监听，直接遍历原集合会无限循环
  const notify = (structural) => { for (const listener of [...Tasks.listeners]) listener(structural); };
  const active = () => AW.D.tasks.filter((task) => task.state === 'downloading');
  // 和应用的 filterPausableTasks 一致：全部暂停覆盖下载中、排队、等待重试；全部开始只恢复已暂停（filterManualResumableTasks）
  const PAUSABLE = new Set(['downloading', 'queued', 'retry']);
  const nonFailedTasks = () => AW.D.tasks.filter((task) => task.state !== 'failed');
  const syncBatchDone = () => { if (!nonFailedTasks().length) AW.R.batchDoneMb = 0; };

  /**
   * 全局下载总进度（按体积加权 + 本批次已完成累加）：
   * 任意任务（含 APP 更新）在 99% → 100% 完成移出队列瞬间，分子分母严格守恒，总进度条绝不倒退。
   * @returns {number} 0..1 区间内的总进度
   */
  Tasks.overallProgress = () => {
    const pool = nonFailedTasks();
    if (!pool.length) { AW.R.batchDoneMb = 0; return 0; }
    let totalMb = AW.R.batchDoneMb;
    let doneMb = AW.R.batchDoneMb;
    for (const task of pool) {
      const size = sizeOf(task);
      totalMb += size;
      doneMb += size * M.clamp(task.progress, 0, 1);
    }
    return totalMb > 0 ? M.clamp(doneMb / totalMb, 0, 1) : 0;
  };

  /** 库首页摘要：下载中的任务数、剩余时间、总进度 */
  Tasks.summary = () => {
    const running = active();
    const progress = Tasks.overallProgress();
    if (!running.length) {
      const waiting = AW.D.tasks.length;
      return { text: waiting ? `${waiting} 个任务未在下载` : '没有下载任务', progress };
    }
    const remaining = Math.max(...running.map((task) => ((1 - task.progress) * sizeOf(task)) / Math.max(0.3, task.speed)));
    return { text: `${running.length} 个任务下载中\u2003剩余约 ${Math.max(1, Math.round(remaining / 60))} 分钟`, progress };
  };
  Tasks.speed = () => active().reduce((sum, task) => sum + task.speed, 0);
  const runnable = (task) => task.state === 'downloading' || task.state === 'queued';
  /**
   * 调度：列表顺序就是下载顺序。排在最前面的「同时下载任务数」个可下载任务（下载中或排队）在下载，
   * 其余排队（已下载的进度保留）。拖动排序、开始、暂停、完成、加任务、改上限之后都重排一次：
   * 把排队的任务拖到最前面，它马上开始，原来排在最后的那个下载中任务回到排队。
   */
  const schedule = () => {
    let slots = AW.S.maxDownloads;
    for (const task of AW.D.tasks.filter(runnable)) {
      const run = slots > 0;
      slots -= 1;
      if (run && task.state === 'queued') { task.state = 'downloading'; task.speed = 1.6 + Math.random(); }
      if (!run && task.state === 'downloading') { task.state = 'queued'; task.speed = 0; }
    }
  };
  AW.onChange((changed) => {
    if (!changed.includes('maxDownloads')) return;
    schedule();
    notify(true);
  });
  Tasks.add = (videoId, quality) => {
    AW.D.tasks.push({ id: `t${Date.now()}`, video: videoId, state: 'queued', progress: 0, speed: 0, quality, size: `${SIZE_MB[quality] || 600} MB` });
    schedule();
    notify(true);
  };
  /**
   * 下载应用更新包，作为一条「应用更新」任务出现在下载任务里。
   * @returns {boolean} false 表示这个版本已经在下载列表中
   */
  Tasks.addAppUpdate = (version, sizeMb) => {
    if (AW.D.tasks.some((task) => task.app === version)) return false;
    // 应用更新排在最前面，马上开始
    AW.D.tasks.unshift({ id: `app-${version}`, app: version, state: 'queued', progress: 0, speed: 0, quality: '应用更新', size: `${sizeMb} MB`, sizeMb });
    schedule();
    notify(true);
    return true;
  };
  Tasks.setState = (task, state) => {
    task.state = state;
    task.speed = 0;
    syncBatchDone();
    schedule();
    notify(true);
  };
  Tasks.remove = (task) => {
    AW.D.tasks.splice(AW.D.tasks.indexOf(task), 1);
    syncBatchDone();
    schedule();
    notify(true);
  };
  // 启动时算「未完成」的状态（应用的 isStartupUnfinishedStatus）：排队、下载中、已暂停、等待重试，失败的不算
  const STARTUP_UNFINISHED = new Set(['downloading', 'queued', 'paused', 'retry']);
  /**
   * 应用启动时关掉了「自动开始未完成的下载任务」、又有未完成的任务，就问一次（应用的 UnfinishedDownloadsDialog）。
   * 启动时这些任务还没开始传输：「继续下载」恢复全部（包括原来暂停的），「暂不继续」让它们保持暂停。
   * @param {{ force?: boolean }} options force 为 true 时不看设置也问（控制面板直达用）
   */
  Tasks.promptUnfinished = ({ force = false } = {}) => {
    const unfinished = AW.D.tasks.filter((task) => STARTUP_UNFINISHED.has(task.state));
    if (!unfinished.length || (AW.S.autoResume && !force)) return;
    unfinished.forEach((task) => { task.state = 'paused'; task.speed = 0; });
    notify(true);
    UI.alert({
      title: '继续未完成的下载？',
      message: `有 ${unfinished.length} 个下载任务没有完成。暂不继续的话，它们会保持暂停。`,
      actions: [
        { label: '暂不继续', role: 'cancel' },
        { label: '继续下载', preferred: true, handler: () => {
          unfinished.filter((task) => AW.D.tasks.includes(task)).forEach((task) => { task.state = 'queued'; task.reason = ''; });
          schedule();
          notify(true);
          UI.snack(`已继续 ${unfinished.length} 个下载任务`, { iconName: 'download-simple', action: { label: '查看', handler: () => AW.Nav.push('tasks') } });
        } },
      ],
    });
  };
  setInterval(() => {
    let structural = false;
    for (const task of [...AW.D.tasks]) {
      if (task.state === 'downloading') {
        task.speed = M.clamp(task.speed + (Math.random() - 0.5) * 0.4, 0.6, 3.4);
        task.progress = Math.min(1, task.progress + (task.speed * 0.5) / sizeOf(task) * 0.8);
        if (task.progress >= 1) {
          AW.R.batchDoneMb += sizeOf(task);
          AW.D.tasks.splice(AW.D.tasks.indexOf(task), 1);
          if (task.app) {
            UI.snack(`${task.app} 已下载完成，点击立即安装`, { iconName: 'check-circle', action: { label: '安装', handler: () => UI.snack('原型里不会真的安装应用') } });
          } else {
            // 换更高画质下载完：替换原来那条记录（应用里同时删掉旧文件），不会出现两条
            const replaced = AW.D.downloaded.findIndex((entry) => entry.video === task.video);
            if (replaced >= 0) AW.D.downloaded.splice(replaced, 1);
            AW.D.downloaded.unshift({ video: task.video, quality: task.quality, size: sizeOf(task) / 1000, date: '今天', order: Date.now() });
          }
          structural = true;
        }
      }
      if (task.state === 'retry') {
        task.wait = (task.wait || 12) - 0.5;
        // 重试时间到：重新变成可下载，按它在列表里的位置决定马上下载还是排队
        if (task.wait <= 0) { task.wait = 0; task.attempt = (task.attempt || 1) + 1; task.state = 'queued'; task.speed = 0; structural = true; }
      }
    }
    if (structural) { syncBatchDone(); schedule(); }
    notify(structural);
  }, 500);

  // ================= 下载任务页 =================
  const STATE_TEXT = {
    downloading: (task) => [`下载中 ${Math.round(task.progress * 100)}%`, `${task.speed.toFixed(1)} MB/s\u2003剩余 ${Math.max(1, Math.round(((1 - task.progress) * sizeOf(task)) / task.speed / 60))} 分钟`],
    // 被排在前面的任务挤下来的，进度保留，一起写出来
    queued: (task) => [task.progress > 0 ? `排队中 ${Math.round(task.progress * 100)}%` : '排队中', `${task.quality}\u2003${task.size}`],
    paused: (task) => [`已暂停 ${Math.round(task.progress * 100)}%`, `${task.quality}\u2003${task.size}`],
    retry: (task) => [`等待自动重试（${task.attempt || 1}/3）`, `${Math.round(task.progress * 100)}%\u2003${Math.ceil(task.wait || 12)} 秒后重试`],
    // 重试在环形按钮上，明细只写画质与大小
    failed: (task) => [`失败：${task.reason || '网络连接中断'}`, `${task.quality}\u2003${task.size}`],
  };
  const RING_CIRCUMFERENCE = 2 * Math.PI * 16;
  /**
   * 每种状态的主操作，环形按钮和更多菜单第一项共用。都不改变下载顺序：下载中和排队中的暂停（排队中的圆环仍显示沙漏），
   * 已暂停、等待重试、失败的回到原位置排队，轮到了才下载。插队用拖动排序或菜单里的「立即开始」。
   */
  const PRIMARY_ACTION = {
    downloading: { label: '暂停', menuIcon: 'pause', ringIcon: icon('pause', 'fill') },
    queued: { label: '暂停', menuIcon: 'pause', ringIcon: icon('hourglass-medium', 'bold') },
    paused: { label: '继续', menuIcon: 'play', ringIcon: icon('play', 'fill') },
    retry: { label: '重试', menuIcon: 'arrow-clockwise', ringIcon: icon('arrow-clockwise', 'bold') },
    failed: { label: '重试', menuIcon: 'arrow-clockwise', ringIcon: icon('arrow-clockwise', 'bold') },
  };
  const runPrimaryAction = (task) => {
    if (runnable(task)) { Tasks.setState(task, 'paused'); return; }
    task.reason = '';
    task.wait = 12;
    Tasks.setState(task, 'queued');
  };
  /** 按现在的位置轮得到它吗（把它算作可下载）：轮不到的任务，菜单里才给「立即开始」 */
  const wouldRun = (task) => AW.D.tasks.filter((item) => runnable(item) || item === task).indexOf(task) < AW.S.maxDownloads;
  /** 立即开始：排到最前面马上下载，名额满了的话，原来排在最后的那个下载中任务回到排队 */
  const startNow = (task) => {
    task.reason = '';
    task.wait = 12;
    AW.D.tasks.splice(AW.D.tasks.indexOf(task), 1);
    AW.D.tasks.unshift(task);
    Tasks.setState(task, 'queued');
  };
  const ringOffset = (task) => (RING_CIRCUMFERENCE * (1 - task.progress)).toFixed(2);
  // 「CDN 连接调试」打开时，下载中的任务多一行当前连接的节点（应用里只有正在传输的任务有连接快照）；可用数量只在播放器里显示
  const cdnLine = (task) => {
    if (!AW.S.cdnDebug || task.state !== 'downloading') return '';
    const [, connected] = AW.S.multiCdnDownload ? AW.cdnDebugLines(['hk-02', 'sg-01'], 3) : AW.cdnDebugLines(['sg-01'], 1);
    return `<div class="task-cdn t-caption2 c2 ellipsis">${esc(connected)}</div>`;
  };

  /** 任务行：标题两行、状态与明细；右侧环形进度按钮（M3 CircularProgressIndicator + 居中操作图标）既是进度也是主操作，点行本身打开更多菜单 */
  const taskRow = (task) => {
    const item = subjectOf(task);
    const [status, detail] = STATE_TEXT[task.state](task);
    return `
      <div class="task-row state-${task.state}" data-task="${task.id}" data-act="task.more" data-id="${task.id}">
        <div class="thumb task-thumb">${item.thumb}</div>
        <div class="task-body">
          <div class="t-subhead medium clamp2 task-title">${esc(item.title)}</div>
          <div class="task-status t-caption"><span class="status-text">${esc(status)}</span><span class="c2 num detail-text">${esc(detail)}</span></div>
          ${cdnLine(task)}
        </div>
        <button class="ring-btn" data-act="task.ring" data-id="${task.id}" aria-label="${PRIMARY_ACTION[task.state].label}">
          <svg viewBox="0 0 36 36" aria-hidden="true"><circle class="ring-track" cx="18" cy="18" r="16"></circle>
            <circle class="ring-fill" cx="18" cy="18" r="16" stroke-dasharray="${RING_CIRCUMFERENCE.toFixed(2)}" stroke-dashoffset="${ringOffset(task)}"></circle></svg>
          ${PRIMARY_ACTION[task.state].ringIcon}
        </button>
      </div>`;
  };
  const taskCounts = () => {
    const count = (state) => AW.D.tasks.filter((task) => task.state === state).length;
    const attention = count('retry') + count('failed');
    return [`${count('downloading')} 个下载中`, count('queued') ? `${count('queued')} 个排队` : '', count('paused') ? `${count('paused')} 个已暂停` : '', attention ? `${attention} 个需要处理` : ''].filter(Boolean).join('\u2003');
  };

  /**
   * 整页重画，留下来的任务行从原来的位置滑到新位置：顺序变了（排到最前面、下完一个、加了一个）时看得出谁去了哪。
   * 跨过好几行的那一行浮在上面、带底色，滑过别的行时不和它们的内容叠在一起。
   */
  const renderTasks = (page) => {
    const tops = new Map([...page.el.querySelectorAll('.task-row')].map((row) => [row.dataset.task, row.getBoundingClientRect().top]));
    AW.Nav.render(page);
    if (M.reduced()) return;
    const background = getComputedStyle(page.layer).backgroundColor;
    page.el.querySelectorAll('.task-row').forEach((row) => {
      const from = tops.get(row.dataset.task);
      if (from === undefined) return;
      const delta = (from - row.getBoundingClientRect().top) / AW.Device.scale;
      if (Math.abs(delta) < 1) return;
      const leaping = Math.abs(delta) > row.offsetHeight * 1.5;
      if (leaping) { row.style.zIndex = '2'; row.style.background = background; }
      const spring = new M.Spring({ value: delta, ...M.SPRINGS.layout, precision: 0.3, onUpdate: (y) => { row.style.transform = y ? `translate3d(0,${y.toFixed(1)}px,0)` : ''; } });
      spring.to(0, { onRest: () => { row.style.zIndex = ''; row.style.background = ''; } });
    });
  };

  /** 下载任务摘要卡底部的全局总进度状态：使用按体积加权的 overallProgress，全部暂停时展平为直线但保持进度值 */
  const summaryProgress = () => ({
    progress: Tasks.overallProgress(),
    active: active().length > 0,
    visible: AW.D.tasks.length > 0,
  });
  const renderWavyBar = (state) => {
    if (!state.visible) return '';
    if (typeof UI.wavyLinearHtml === 'function') return UI.wavyLinearHtml({ progress: state.progress, active: state.active });
    const pct = (M.clamp(state.progress, 0, 1) * 100).toFixed(1);
    return `<div class="m3-wavy-bar${state.active ? ' is-active' : ''}" style="--p:${state.progress.toFixed(4)}"><span class="m3-wavy-fill" style="width:${pct}%"></span></div>`;
  };

  screens.tasks = {
    render() {
      const pausable = AW.D.tasks.some((task) => PAUSABLE.has(task.state));
      const resumable = AW.D.tasks.some((task) => task.state === 'paused');
      const wavy = summaryProgress();
      const summary = `<div class="group dl-summary task-summary">
        <div class="ts-top"><b class="t-title2 dl-speed num" data-live="speed">${Tasks.speed().toFixed(1)} MB/s</b>
          <button class="btn btn-tinted" data-act="task.toggleAll" ${pausable || resumable ? '' : 'disabled'}>${icon(pausable ? 'pause' : 'play', 'fill')}${pausable ? '全部暂停' : '全部开始'}</button></div>
        <div class="t-footnote c2" data-live="counts">${taskCounts()}</div>
        ${wavy.visible ? `<div class="dl-wavy-wrap" data-live="wavy">${renderWavyBar(wavy)}</div>` : ''}
      </div>`;
      const list = AW.D.tasks.length ? `<div class="task-list">${AW.D.tasks.map(taskRow).join('')}</div>` : UI.empty('download-simple', '没有下载任务');
      return UI.secondaryPage({ title: '下载任务', actions: UI.navIcon('dots-three-circle', 'task.menu', '', 0, '更多'), body: summary + list });
    },
    mount(page) {
      AW.Scroll.bindLargeTitle(page);
      // 长按拖动排序：列表顺序就是下载顺序，落定后重新调度（拖到前面的马上开始，挤下来的回到排队）。拖动期间推迟整页重绘
      const list = page.el.querySelector('.task-list');
      const dragging = list ? UI.bindDragReorder(list, '.task-row', (rows) => {
        const order = rows.map((row) => row.dataset.task);
        const rank = (task) => (order.includes(task.id) ? order.indexOf(task.id) : order.length);
        AW.D.tasks.sort((a, b) => rank(a) - rank(b));
        schedule();
        notify(true);
      }) : () => false;
      page.cleanup.push(Tasks.subscribe((structural) => {
        if (structural) { if (!dragging()) renderTasks(page); return; }
        const speed = page.el.querySelector('[data-live="speed"]');
        if (speed) speed.textContent = `${Tasks.speed().toFixed(1)} MB/s`;
        const wavyHost = page.el.querySelector('[data-live="wavy"]');
        if (wavyHost) {
          const state = summaryProgress();
          if (typeof UI.updateWavyLinear === 'function') UI.updateWavyLinear(wavyHost, state);
          else {
            const bar = wavyHost.querySelector('.m3-wavy-bar');
            if (bar && bar.style.getPropertyValue('--p') !== '') {
              bar.style.setProperty('--p', state.progress.toFixed(4));
              bar.classList.toggle('is-active', state.active);
              const fill = bar.querySelector('.m3-wavy-fill');
              if (fill) fill.style.width = `${(M.clamp(state.progress, 0, 1) * 100).toFixed(1)}%`;
            } else {
              wavyHost.innerHTML = renderWavyBar(state);
            }
          }
        }
        for (const task of AW.D.tasks) {
          const row = page.el.querySelector(`[data-task="${task.id}"]`);
          if (!row) continue;
          const [status, detail] = STATE_TEXT[task.state](task);
          row.querySelector('.ring-fill').setAttribute('stroke-dashoffset', ringOffset(task));
          row.querySelector('.status-text').textContent = status;
          row.querySelector('.detail-text').textContent = detail;
        }
      }));
    },
  };

  const findTask = (id) => AW.D.tasks.find((task) => task.id === id);
  const confirmCancel = (task) => UI.alert({
    title: '取消下载？',
    message: task.progress > 0 ? `已下载的 ${Math.round(task.progress * 100)}% 会被删除。` : '这个任务会从列表中移除。',
    item: { thumb: subjectOf(task).thumb, title: subjectOf(task).title, sub: `${task.quality}\u2003${task.size}` },
    actions: [
      { label: '继续下载', role: 'cancel', preferred: true },
      { label: '取消下载', role: 'destructive', handler: () => { Tasks.remove(task); UI.snack('已取消下载'); } },
    ],
  });

  AW.defineActions({
    'task.toggleAll': () => {
      const pausable = AW.D.tasks.filter((task) => PAUSABLE.has(task.state));
      if (pausable.length) {
        // 全部暂停：下载中、排队、等待重试的都停下，之后单独开始一个不会带起别的
        pausable.forEach((task) => { task.state = 'paused'; task.speed = 0; });
      } else {
        AW.D.tasks.filter((task) => task.state === 'paused').forEach((task) => { task.state = 'queued'; });
        schedule();
      }
      notify(true);
    },
    'task.menu': (element) => UI.menu(element, [{ label: '下载设置', icon: 'gear-six', handler: () => AW.Nav.push('settingsDetail', { category: 'download' }) }]),
    'task.ring': (element) => { runPrimaryAction(findTask(element.dataset.id)); M.haptic(); },
    // 菜单从行右侧的环形按钮展开
    'task.more': (row) => {
      const task = findTask(row.dataset.id);
      const primary = PRIMARY_ACTION[task.state];
      UI.menu(row.querySelector('.ring-btn'), [
        { label: primary.label, icon: primary.menuIcon, handler: () => runPrimaryAction(task) },
        ...(task.state !== 'downloading' && !wouldRun(task) ? [{ label: '立即开始', icon: 'lightning', handler: () => startNow(task) }] : []),
        { separator: true },
        { label: '取消下载', icon: 'x-circle', destructive: true, handler: () => confirmCancel(task) },
      ]);
    },
  });

  // ================= 已下载 =================
  const authorName = (authorId) => (authorId ? user(authorId).name : '未知作者');
  // 和应用一致：站上取不到作者的视频（未知，或者已经手动关联过）才能关联或修改关联
  const canLinkAuthor = (entry) => !video(entry.video).author;
  const entriesOf = (authorId) => AW.D.downloaded.filter((entry) => AW.downloadedAuthor(entry) === authorId);

  /**
   * 已下载的一行：封面、标题、作者头像与名字、画质大小日期，右侧更多按钮；左滑删除。
   * 多选时左侧换成勾选圈，点行就是勾选，不再左滑。
   */
  const downloadedRow = (entry, { selecting = false, selected = false } = {}) => {
    const item = video(entry.video);
    const authorId = AW.downloadedAuthor(entry);
    const row = `
        <article class="vrow dl-row${selected ? ' selected' : ''}" data-act="${selecting ? 'downloaded.toggle' : 'downloaded.play'}" data-id="${entry.video}">
          <div class="thumb">${UI.coverArt(item.art)}<span class="dur">${esc(item.duration)}</span>${selecting ? `<span class="select-mark">${selected ? icon('check', 'bold') : ''}</span>` : ''}</div>
          <div class="vrow-body">
            <div class="vrow-title clamp2">${esc(item.title)}</div>
            <div class="vrow-by">${AW.avatar(authorId, 'xs')}<span class="ellipsis">${esc(authorName(authorId))}</span></div>
            <div class="vrow-meta">${[entry.quality, AW.formatSize(entry.size), entry.date].map((part) => `<span class="meta-part">${esc(part)}</span>`).join('\u2003')}</div>
          </div>
          ${selecting ? '' : `<button class="row-more" data-act="downloaded.more" data-id="${entry.video}" aria-label="更多操作">${icon('dots-three', 'bold')}</button>`}
        </article>`;
    if (selecting) return row;
    return `<div class="swipe-row" data-swipe="delete" data-video="${entry.video}">
      <div class="swipe-actions"><button class="swipe-btn" data-swipe-action="delete">${icon('trash', 'fill')}<span>删除</span></button></div>
      <div class="swipe-content">${row}</div>
    </div>`;
  };

  const SORT_KEYS = { time: (entry) => entry.order, name: (entry) => video(entry.video).title, size: (entry) => entry.size };
  const sortEntries = (entries, sort, desc) => [...entries].sort((a, b) => (SORT_KEYS[sort](a) > SORT_KEYS[sort](b) ? 1 : -1) * (desc ? -1 : 1));
  const latestEntry = (entries) => entries.reduce((latest, entry) => (entry.order > latest.order ? entry : latest));
  const groupStats = (entries) => `${entries.length} 个视频\u2003${AW.formatSize(entries.reduce((sum, entry) => sum + entry.size, 0))}\u2003${latestEntry(entries).date}`;
  // 作者分组跟着列表的排序走（时间看最近一次下载、名称看作者名、大小看合计），未知作者固定在最后
  const GROUP_SORT_KEYS = {
    time: (group) => latestEntry(group.entries).order,
    name: (group) => authorName(group.authorId).toLowerCase(),
    size: (group) => group.entries.reduce((sum, entry) => sum + entry.size, 0),
  };
  const groupByAuthor = (entries, sort, desc) => {
    const groups = new Map();
    for (const entry of entries) {
      const authorId = AW.downloadedAuthor(entry);
      if (!groups.has(authorId)) groups.set(authorId, []);
      groups.get(authorId).push(entry);
    }
    const key = GROUP_SORT_KEYS[sort];
    return [...groups.entries()]
      .map(([authorId, list]) => ({ authorId, entries: list }))
      .sort((a, b) => (!a.authorId - !b.authorId) || (key(a) > key(b) ? 1 : -1) * (desc ? -1 : 1));
  };

  // 作者列表：和应用一样一行一个作者，点进去是这个作者的视频（原生 M3 无披露箭头）
  const authorFolderRow = (group) => `
    <div class="author-folder" data-act="downloaded.folder" data-author="${group.authorId || ''}">
      ${AW.avatar(group.authorId, 'm')}
      <div class="af-body"><div class="af-name ellipsis">${esc(authorName(group.authorId))}</div><div class="t-footnote c2 num ellipsis">${groupStats(group.entries)}</div></div>
    </div>`;
  // 作者专辑：作者行下面横排这位作者的封面，像专辑货架
  const authorAlbum = (group) => `
    <section class="author-album">
      <div class="album-head" data-act="downloaded.folder" data-author="${group.authorId || ''}">
        ${AW.avatar(group.authorId, 's')}
        <div class="af-body"><div class="af-name ellipsis">${esc(authorName(group.authorId))}</div><div class="t-caption c2 num ellipsis">${groupStats(group.entries)}</div></div>
        <span class="album-all text-link-btn">查看全部</span>
      </div>
      <div class="album-row hscroll">${group.entries.map((entry) => UI.albumCard(entry.video, 'downloaded.play')).join('')}</div>
    </section>`;

  // ================= 多选：平铺列表和作者文件夹共用 =================
  /**
   * 多选时的顶栏标题、「完成」按钮和底部工具栏。长按一行进入多选并选中它，作者文件夹另有「选择」按钮。
   * @param {object} page 当前页面；state.selectableIds 是这一页能选的视频（「全选」用）
   * @param {boolean} linkable 是否给批量关联作者（和应用一致，只在未知作者分组里有）
   * @returns {{title: string, actions: string, toolbar: string} | null} 不在多选时为 null
   */
  const selectionChrome = (page, linkable) => {
    const state = page.state;
    if (!state.selecting) return null;
    const count = state.selected.length;
    const allSelected = state.selectableIds.length && count === state.selectableIds.length;
    return {
      title: count ? `已选择 ${count} 项` : '选择视频',
      actions: '<button class="nav-btn text" data-act="dlsel.done">完成</button>',
      toolbar: `<div class="bottom-bar select-bar">
          <button class="btn btn-gray" data-act="dlsel.all">${allSelected ? '取消全选' : '全选'}</button>
          <span class="nav-spacer"></span>
          ${linkable ? `<button class="btn btn-tinted" data-act="dlsel.link" ${count ? '' : 'disabled'}>${icon('user-plus', 'bold')}关联作者</button>` : ''}
          <button class="btn btn-gray danger-text" data-act="dlsel.delete" ${count ? '' : 'disabled'}>${icon('trash', 'bold')}删除</button>
        </div>`,
    };
  };
  const startSelecting = (page, firstId) => {
    page.state.selecting = true;
    page.state.selected = firstId ? [firstId] : [];
    AW.Nav.render(page);
  };
  const stopSelecting = (page) => {
    page.state.selecting = false;
    page.state.selected = [];
    AW.Nav.render(page);
  };
  /** 两个列表页共用：不在多选时可以左滑删除；任何时候长按一行都进入多选（已经在多选时长按等于勾选） */
  const bindDownloadedRows = (page) => {
    const scroller = page.el.querySelector('.scroller');
    if (!page.state.selecting) UI.bindSwipeRows(scroller, (kind, row, close) => confirmDelete([row.dataset.video], page, close));
    UI.bindLongPress(scroller, '.dl-row', (row) => {
      if (page.state.selecting) { AW.actions['downloaded.toggle'](row, null, page); return; }
      startSelecting(page, row.dataset.id);
    });
  };

  screens.downloaded = {
    render(page) {
      const state = page.state;
      state.sort ??= 'time';
      state.desc ??= true;
      state.byAuthor ??= false;
      state.authorView ??= 'list';
      state.query ??= '';
      state.selected ??= [];
      const matched = AW.D.downloaded.filter((entry) => !state.query || video(entry.video).title.toLowerCase().includes(state.query.toLowerCase()));
      const list = sortEntries(matched, state.sort, state.desc);
      // 多选只在平铺列表里有；按作者分类时每行是作者，不能选
      if (state.byAuthor) state.selecting = false;
      state.selectableIds = list.map((entry) => entry.video);
      const selection = selectionChrome(page, false);
      let body;
      if (!list.length) body = UI.empty(state.query ? 'magnifying-glass' : 'download-simple', state.query ? '没有匹配的视频' : '还没有下载的视频');
      else if (state.byAuthor) {
        const groups = groupByAuthor(list, state.sort, state.desc);
        body = state.authorView === 'album'
          ? `<div class="author-albums">${groups.map(authorAlbum).join('')}</div>`
          : `<div class="author-folders">${groups.map(authorFolderRow).join('')}</div>`;
      } else {
        const selecting = !!selection;
        body = `<div class="vlist${selecting ? ' selecting' : ''}">${list.map((entry) => downloadedRow(entry, { selecting, selected: state.selected.includes(entry.video) })).join('')}</div>`;
      }
      const search = UI.inlineSearchHtml(state, '搜索已下载');
      return UI.secondaryPage({
        title: selection ? selection.title : '已下载',
        actions: selection ? selection.actions : UI.navIcon('magnifying-glass', 'downloaded.search', '', 0, '搜索') + UI.navIcon('sort-ascending', 'downloaded.sort', '', 0, '排序与分组'),
        body: search + body,
        after: selection ? selection.toolbar : '',
      });
    },
    mount(page) {
      AW.Scroll.bindLargeTitle(page);
      bindDownloadedRows(page);
      UI.bindInlineSearch(page);
    },
    // 从作者文件夹回来时重画：那边可能删除或关联过
    onShow: (page) => AW.Nav.render(page),
    // 返回先退出多选，再关掉搜索，最后才离开页面（和现有应用一致）
    ownBack: (page) => (page.state.selecting ? () => stopSelecting(page) : UI.inlineSearchBack(page)),
  };

  // ================= 作者文件夹 =================
  screens.downloadedFolder = {
    render(page) {
      const authorId = page.params.author || null;
      const state = page.state;
      state.selected ??= [];
      const entries = sortEntries(entriesOf(authorId), 'time', true);
      state.selectableIds = entries.map((entry) => entry.video);
      const selection = selectionChrome(page, !authorId);
      const person = authorId && user(authorId);
      const actions = selection
        ? selection.actions
        : `${person && !person.offline ? UI.navIcon('user-circle', 'openUser', `data-id="${authorId}"`, 0, '作者主页') : ''}${entries.length ? '<button class="nav-btn text" data-act="dlsel.start">选择</button>' : ''}`;
      const body = entries.length
        ? `<div class="folder-summary t-footnote c2 num">${groupStats(entries)}</div>
           <div class="vlist${selection ? ' selecting' : ''}">${entries.map((entry) => downloadedRow(entry, { selecting: !!selection, selected: state.selected.includes(entry.video) })).join('')}</div>`
        : UI.empty('folder-open', '该分类下暂无视频');
      return UI.secondaryPage({ title: selection ? selection.title : authorName(authorId), actions, body, after: selection ? selection.toolbar : '' });
    },
    mount(page) {
      AW.Scroll.bindLargeTitle(page);
      bindDownloadedRows(page);
    },
    ownBack: (page) => (page.state.selecting ? () => stopSelecting(page) : null),
  };

  /** 删掉已下载的视频：对应的行收起后重画，提示删了几个 */
  const deleteEntries = (videoIds, page) => {
    const entries = videoIds.map((id) => AW.D.downloaded.find((item) => item.video === id)).filter(Boolean);
    for (const entry of entries) AW.D.downloaded.splice(AW.D.downloaded.indexOf(entry), 1);
    page.state.selecting = false;
    page.state.selected = [];
    const rows = videoIds.map((id) => page.el.querySelector(`[data-video="${id}"], .dl-row[data-id="${id}"]`)).filter(Boolean);
    UI.collapseRemove(rows, () => AW.Nav.render(page));
    UI.snack(entries.length === 1 ? '已删除' : `已删除 ${entries.length} 个视频`);
  };
  /**
   * 删除时缺少下载文件夹的写入权限（应用的 SafWritePermissionDialogHost）：先说明，再打开系统的文件夹选择器
   * （原型里是文件夹抽屉）。选对了就记住授权、接着删除；选错了提示要选哪个，可以再点删除重来。
   * @param {string[]} videoIds 要删除的视频
   * @param {object} page 已下载页（或作者文件夹页）
   */
  const askFolderPermission = (videoIds, page) => {
    const folder = AW.S.downloadDir;
    UI.alert({
      title: '需要文件夹写入权限',
      message: `缺少「${folder}」的写入权限，无法删除本地视频文件。授权后会接着删除。`,
      actions: [
        { label: '取消', role: 'cancel' },
        { label: '去授权', preferred: true, handler: () => {
          UI.folderSheet(folder, (picked) => {
            if (picked !== folder) { UI.snack(`请选择「${folder}」文件夹以授予写入权限`, { iconName: 'warning-circle' }); return; }
            AW.setS({ safGranted: true });
            deleteEntries(videoIds, page);
          });
        } },
      ],
    });
  };
  UI.askFolderPermission = askFolderPermission;
  const confirmDelete = (videoIds, page, onCancel) => {
    const entries = videoIds.map((id) => AW.D.downloaded.find((item) => item.video === id));
    const single = entries.length === 1;
    const item = video(entries[0].video);
    UI.alert({
      title: single ? '删除这个视频？' : `删除 ${entries.length} 个视频？`,
      message: single ? '本地文件也会被移除。' : '选中视频的本地文件也会被移除。',
      item: single ? { art: item.art, title: item.title, sub: `${entries[0].quality}\u2003${AW.formatSize(entries[0].size)}` } : undefined,
      actions: [
        { label: '取消', role: 'cancel', preferred: true, handler: () => onCancel && onCancel() },
        { label: '删除', role: 'destructive', handler: () => (AW.S.safGranted ? deleteEntries(videoIds, page) : askFolderPermission(videoIds, page)) },
      ],
    });
  };

  AW.defineActions({
    'downloaded.play': (element, event, page) => {
      if (AW.S.downloadPlayer === 'external') { UI.snack('使用系统播放器播放', { iconName: 'arrow-square-out' }); return; }
      const { id } = element.dataset;
      const queue = [...page.el.querySelectorAll('[data-act="downloaded.play"]')].map((row) => row.dataset.id);
      AW.Nav.push('video', { id, queue });
    },
    'downloaded.more': (element, event, page) => {
      const entry = AW.D.downloaded.find((item) => item.video === element.dataset.id);
      const items = [];
      if (!video(entry.video).deleted) items.push({ label: '进入视频详情页', icon: 'info', handler: () => AW.Nav.push('video', { id: entry.video }) });
      items.push({ label: '使用系统播放器播放', icon: 'arrow-square-out', handler: () => UI.snack('使用系统播放器播放', { iconName: 'arrow-square-out' }) });
      if (canLinkAuthor(entry)) items.push({ label: entry.linkedAuthor ? '修改关联作者' : '关联作者', icon: 'user-plus', handler: () => openLinkAuthor([entry], () => AW.Nav.render(page)) });
      items.push({ separator: true }, { label: '删除', icon: 'trash', destructive: true, handler: () => confirmDelete([entry.video], page) });
      UI.menu(element, items);
    },
    'downloaded.folder': (element) => AW.Nav.push('downloadedFolder', { author: element.dataset.author }),
    'downloaded.search': (element, event, page) => UI.toggleInlineSearch(page),
    'downloaded.sort': (element, event, page) => {
      const state = page.state;
      const pick = (patch) => () => { Object.assign(state, patch); AW.Nav.render(page); };
      const option = (label, active, handler, extra = {}) => ({ label, checked: active, selected: active, on: active, handler, ...extra });
      const items = [
        option('时间', state.sort === 'time', pick({ sort: 'time' })),
        option('名称', state.sort === 'name', pick({ sort: 'name' })),
        option('大小', state.sort === 'size', pick({ sort: 'size' })),
        { separator: true },
        option('降序', state.desc, pick({ desc: true })),
        option('升序', !state.desc, pick({ desc: false })),
        { separator: true },
        option('按作者分类', state.byAuthor, pick({ byAuthor: !state.byAuthor })),
      ];
      if (state.byAuthor) {
        items.push(
          { separator: true },
          option('作者列表', state.authorView === 'list', pick({ authorView: 'list' }), { icon: 'list-bullets' }),
          option('作者专辑', state.authorView === 'album', pick({ authorView: 'album' }), { icon: 'squares-four' }),
        );
      }
      UI.menu(element, items, { title: '排序与分组' });
    },
    'downloaded.toggle': (element, event, page) => {
      const id = element.dataset.id;
      const selected = page.state.selected;
      page.state.selected = selected.includes(id) ? selected.filter((item) => item !== id) : [...selected, id];
      M.haptic('select');
      AW.Nav.render(page);
    },
    'dlsel.start': (element, event, page) => startSelecting(page, null),
    'dlsel.done': (element, event, page) => stopSelecting(page),
    'dlsel.all': (element, event, page) => {
      const all = page.state.selectableIds;
      page.state.selected = page.state.selected.length === all.length ? [] : [...all];
      AW.Nav.render(page);
    },
    'dlsel.delete': (element, event, page) => confirmDelete(page.state.selected, page),
    'dlsel.link': (element, event, page) => openLinkAuthor(page.state.selected.map((id) => AW.D.downloaded.find((entry) => entry.video === id)), () => stopSelecting(page)),
  });

  // ================= 关联作者 =================
  // 和应用的 normalizeAuthorHandle 一致：接受 @ID、ID 或主页链接；带空白或路径字符的不算合法 ID
  const normalizeHandle = (raw) => {
    const text = raw.trim();
    const fromUrl = text.match(/^https?:\/\/(?:www\.)?iwara\.tv\/(?:profile|user)\/([^/?#]+)/i);
    const cleaned = (fromUrl ? fromUrl[1] : text).trim().replace(/^@/, '').trim();
    return cleaned && !/[\s/\\?#&]/.test(cleaned) ? cleaned : null;
  };
  /** 站内作者搜索（原型在虚构用户里找）：昵称或 @ID 都行，@ID 完全一致的排最前 */
  const searchSiteAuthors = (raw) => {
    const handle = (normalizeHandle(raw) || '').toLowerCase();
    const needle = (raw.trim().match(/iwara\.tv\/(?:profile|user)\/([^/?#]+)/i) || [])[1] || raw.trim().replace(/^@/, '');
    const lower = needle.toLowerCase();
    return Object.values(AW.D.users)
      .filter((person) => person.id !== 'me' && !person.offline && (person.name.toLowerCase().includes(lower) || person.handle.toLowerCase().includes(lower)))
      .sort((a, b) => (b.handle.toLowerCase() === handle) - (a.handle.toLowerCase() === handle));
  };
  // 站内找不到账号时按 ID 建组；同一个 ID 之前建过离线分组就复用
  const offlineAuthorFor = (handle) => Object.values(AW.D.users).find((person) => person.offline && person.handle.toLowerCase() === handle.toLowerCase());

  /**
   * 关联作者抽屉（应用里的 LinkAuthorDialog）：「移入已有分组」直接沿用已下载里某位作者的资料；
   * 「站内搜索」手动点搜索后从作者卡片里选，找不到账号时可以显式选择按 ID 建离线分组。
   * @param {object[]} entries 要关联的已下载条目，多个时是批量关联
   * @param {() => void} onLinked 关联写入后调用，发起的页面在这里退出多选、重画
   */
  const openLinkAuthor = (entries, onLinked) => {
    const relink = entries.length === 1 && !!entries[0].linkedAuthor;
    const baseTitle = relink ? '修改关联作者' : '关联作者';
    const groups = groupByAuthor(AW.D.downloaded, 'name', false).filter((group) => group.authorId);
    const initial = relink ? entries[0].linkedAuthor : null;
    const draft = {
      mode: groups.length ? 0 : 1,
      groupId: groups.some((group) => group.authorId === initial) ? initial : groups[0] && groups[0].authorId,
      filter: '',
      query: initial ? `@${user(initial).handle}` : '',
      search: 'idle', // idle | loading | done
      results: [],
      fallback: null,
      picked: null, // 站内搜索选中的用户 ID，或 'fallback'
    };
    const visibleGroups = () => {
      const needle = draft.filter.trim().replace(/^@/, '').toLowerCase();
      return groups.filter((group) => !needle || authorName(group.authorId).toLowerCase().includes(needle) || user(group.authorId).handle.toLowerCase().includes(needle));
    };
    const pickRow = (attrs, avatarHtml, title, sub, on) => `
      <div class="cell link-row${on ? ' is-selected' : ''}" ${attrs}>${avatarHtml}
        <div class="cell-body"><div class="cell-title ellipsis">${title}</div><div class="cell-sub">${sub}</div></div>
        <div class="cell-trail link-check">${on ? icon('check', 'bold') : ''}</div>
      </div>`;
    const groupListHtml = () => {
      const list = visibleGroups();
      if (!list.length) return '<div class="link-note t-footnote c2">未找到匹配内容</div>';
      return `<div class="sheet-list link-list">${list.map((group) => pickRow(`data-pick-group="${group.authorId}"`, AW.avatar(group.authorId, 's'), esc(authorName(group.authorId)), `@${esc(user(group.authorId).handle)}\u2003${group.entries.length} 个视频`, draft.groupId === group.authorId)).join('')}</div>`;
    };
    const onlineHtml = () => {
      if (draft.search === 'idle') return '<div class="link-note t-footnote c2">输入作者昵称、@ID 或主页链接并点击搜索，确认作者卡片后再选择关联。</div>';
      if (draft.search === 'loading') return '<div class="link-note t-footnote c2"><span class="spinner"></span>正在搜索…</div>';
      if (draft.results.length) {
        return `<div class="sheet-list link-list">${draft.results.map((person) => pickRow(`data-pick-user="${person.id}"`, AW.avatar(person.id, 's'), `<span class="name-line"><span class="ellipsis">${esc(person.name)}</span>${UI.roleBadges(person.id)}</span>`, `@${esc(person.handle)}\u2003${esc(person.followers)} 粉丝`, draft.picked === person.id)).join('')}</div>`;
      }
      if (draft.fallback) {
        const reused = offlineAuthorFor(draft.fallback);
        return `<div class="link-note t-footnote c2">未找到匹配的在线作者</div>
          <div class="sheet-list link-list">${pickRow('data-pick-user="fallback"', AW.avatar(reused ? reused.id : null, 's'), `仍按 @${esc(draft.fallback)} 建组关联`,
            reused ? '未找到在线账号，将复用本地已有分组的作者资料' : '未找到在线账号，将按已销号或离线作者建组（使用默认头像）', draft.picked === 'fallback')}</div>`;
      }
      return '<div class="link-note t-footnote c2">未找到匹配的在线作者</div>';
    };
    const canConfirm = () => (draft.mode === 0 ? !!draft.groupId && visibleGroups().some((group) => group.authorId === draft.groupId) : !!draft.picked);
    UI.sheet({
      title: entries.length > 1 ? `${baseTitle}（已选 ${entries.length} 项）` : baseTitle,
      body: `
        <div class="seg-wrap">${UI.segHtml(['移入已有分组', '站内搜索'], draft.mode, 'data-link-seg')}</div>
        <div data-link-pane="0" class="${draft.mode === 0 ? '' : 'hidden'}">
          <div class="link-search"><label class="field">${icon('magnifying-glass')}<input data-group-filter enterkeyhint="search" placeholder="搜索作者名称或作者 ID"></label></div>
          <div data-group-list>${groupListHtml()}</div>
        </div>
        <div data-link-pane="1" class="${draft.mode === 1 ? '' : 'hidden'}">
          <div class="link-search link-online"><label class="field">${icon('magnifying-glass')}<input data-online-query enterkeyhint="search" placeholder="作者昵称、@ID 或主页链接" value="${esc(draft.query)}"></label>
            <button class="btn btn-tinted" data-link="search" ${draft.query.trim() ? '' : 'disabled'}>搜索</button></div>
          <div data-online-results>${onlineHtml()}</div>
        </div>`,
      foot: '<button class="btn btn-gray btn-large" data-link="cancel" style="flex:1">取消</button><button class="btn btn-filled btn-large" data-link="ok" style="flex:2">确认</button>',
      onMount: (sheet, api) => {
        const okButton = sheet.querySelector('[data-link="ok"]');
        const searchButton = sheet.querySelector('[data-link="search"]');
        const queryInput = sheet.querySelector('[data-online-query]');
        const refresh = () => {
          sheet.querySelector('[data-group-list]').innerHTML = groupListHtml();
          sheet.querySelector('[data-online-results]').innerHTML = onlineHtml();
          searchButton.disabled = !draft.query.trim() || draft.search === 'loading';
          okButton.disabled = !canConfirm();
        };
        refresh();
        UI.bindSeg(sheet.querySelector('[data-link-seg]'), { index: draft.mode, onSelect: (index) => {
          draft.mode = index;
          sheet.querySelectorAll('[data-link-pane]').forEach((pane) => pane.classList.toggle('hidden', Number(pane.dataset.linkPane) !== index));
          refresh();
        } });
        sheet.querySelector('[data-group-filter]').addEventListener('input', (event) => { draft.filter = event.target.value; refresh(); });
        const runSearch = () => {
          if (!draft.query.trim() || draft.search === 'loading') return;
          // 新搜索前清掉旧选择，免得把上一次的结果绑给新关键词
          draft.picked = null;
          draft.search = 'loading';
          refresh();
          setTimeout(() => {
            draft.results = searchSiteAuthors(draft.query);
            draft.fallback = draft.results.length ? null : normalizeHandle(draft.query);
            draft.search = 'done';
            refresh();
          }, AW.simDelay('request'));
        };
        queryInput.addEventListener('input', () => {
          draft.query = queryInput.value;
          // 改了关键词就清掉选择，没重新搜索之前不能确认
          draft.picked = null;
          if (!draft.query.trim()) draft.search = 'idle';
          refresh();
        });
        queryInput.addEventListener('keydown', (event) => { if (event.key === 'Enter') { event.preventDefault(); runSearch(); } });
        sheet.addEventListener('click', (event) => {
          const group = event.target.closest('[data-pick-group]');
          if (group) { draft.groupId = group.dataset.pickGroup; M.haptic('select'); refresh(); return; }
          const person = event.target.closest('[data-pick-user]');
          if (person) { draft.picked = person.dataset.pickUser; M.haptic('select'); refresh(); return; }
          const action = event.target.closest('[data-link]');
          if (!action) return;
          if (action.dataset.link === 'search') { runSearch(); return; }
          if (action.dataset.link === 'cancel') { api.close(); return; }
          if (!canConfirm()) return;
          let authorId = draft.mode === 0 ? draft.groupId : draft.picked;
          const offline = authorId === 'fallback';
          if (offline) {
            const reused = offlineAuthorFor(draft.fallback);
            authorId = reused ? reused.id : `offline:${draft.fallback}`;
            AW.D.users[authorId] ??= { id: authorId, name: draft.fallback, handle: draft.fallback, offline: true, hue: 0 };
          }
          for (const entry of entries) entry.linkedAuthor = authorId;
          api.close();
          onLinked();
          const name = authorName(authorId);
          UI.snack(offline ? `已关联至 ${name}（在线资料不可用，已使用默认头像）` : `已关联至作者：${name}`, { iconName: 'check-circle' });
        });
      },
    });
  };

  UI.openLinkAuthor = openLinkAuthor;

  // ================= 本地导入 =================
  const importState = {
    folder: 'Download/Awara',
    recursive: true,
    rules: [{ mode: '模板', text: '{author} - {title} [{id}]' }, { mode: '正则', text: '^(?<title>.+)_(?<id>\\w+)$' }],
  };

  /** 选择文件夹：原型里用一个抽屉代替系统的文件夹选择器（抽屉内直接平铺 .sheet-list，不盒中套盒） */
  UI.folderSheet = (current, onPick) => {
    const folders = [['Download/Awara', '下载目录'], ['Movies/Iwara', ''], ['Download/Telegram', ''], ['DCIM/Screen recordings', '']];
    UI.sheet({
      title: '选择文件夹',
      body: `<div class="sheet-list">${folders.map(([path, note]) => UI.cell({ icon: 'folder', tone: 'primary', color: 'var(--teal)', title: esc(path), sub: note, className: path === current ? 'is-selected' : '', attrs: `data-folder="${path}"`, tappable: true, trail: path === current ? `<span class="tint">${icon('check', 'bold')}</span>` : '' })).join('')}</div>`,
      onMount: (sheet, api) => {
        sheet.addEventListener('click', (event) => {
          const cell = event.target.closest('[data-folder]');
          if (!cell) return;
          api.close();
          onPick(cell.dataset.folder);
        });
      },
    });
  };

  const ruleRow = (rule, index) => `
    <div class="cell rule-row" data-rule="${index}" data-act="import.editRule" data-index="${index}">
      <span class="rule-mode t-caption2">${rule.mode}</span>
      <code class="rule-text">${esc(rule.text)}</code>
      <span class="drag-handle" data-drag-handle data-nopress aria-label="拖动排序">${icon('dots-six-vertical', 'bold')}</span>
    </div>`;

  screens.import = {
    layerClass: 'grouped',
    render(page) {
      const state = importState;
      const folderGroup = UI.group([
        UI.cell({ icon: 'folder', tone: 'primary', color: 'var(--teal)', title: esc(state.folder), sub: state.folder === AW.S.downloadDir ? '下载目录' : '自选文件夹', trail: '<button class="btn btn-plain" data-act="import.pickFolder">选择文件夹</button>' }),
        UI.cell({ title: '包含子文件夹', sub: '最多 5 层，跳过隐藏与系统目录', trail: UI.switchHtml('recursive', state.recursive) }),
      ].join(''), { title: '扫描目录', footer: '导入不会移动原文件或变更下载目录。' });
      const ruleGroup = UI.group([
        UI.cell({ title: '当前下载命名规则', sub: `${esc(AW.S.namingTemplate)} · 自动生效` }),
        UI.cell({ title: '官网默认命名', sub: '兜底匹配 · 支持 .mp4 / .mkv / .webm' }),
      ].join(''), { title: '匹配规则' });
      const customGroup = `
        <div class="section-title t-footnote c2">自定义扫描规则 · ${state.rules.length} 条</div>
        <div class="group rules-group">
          <div class="rules-list">${state.rules.map(ruleRow).join('')}</div>
          <div class="cell rule-actions" data-nopress>
            <button class="btn btn-plain" data-act="import.addRule">${icon('plus', 'bold')}添加规则</button>
            <span class="nav-spacer"></span>
            <button class="btn btn-plain" data-act="import.test">${icon('flask', 'bold')}匹配测试</button>
          </div>
        </div>`;
      return UI.secondaryPage({
        title: '导入本地视频',
        body: folderGroup + ruleGroup + customGroup + '<div style="height:90px"></div>',
        after: `<div class="bottom-bar"><button class="btn btn-filled btn-large btn-block" data-act="import.scan">${page.state.scanning ? '<span class="spinner on-tint"></span>正在扫描…' : '开始扫描'}</button></div>`,
      });
    },
    mount(page) {
      AW.Scroll.bindLargeTitle(page);
      UI.bindSwitches(page.el, (key, value) => { importState.recursive = value; });
      // 按住把手拖动排序（和下载任务同一个组件，只是用把手抬起）；规则按顺序匹配，落定后重画
      const rulesList = page.el.querySelector('.rules-list');
      if (rulesList) UI.bindDragReorder(rulesList, '.rule-row', (rows) => {
        importState.rules = rows.map((row) => importState.rules[Number(row.dataset.rule)]);
        AW.Nav.render(page);
      }, { handle: '[data-drag-handle]' });
    },
  };

  const validateRule = (mode, text) => {
    if (!text.trim()) return '规则内容不能为空';
    if (!/\{title\}|\(\?<title>/.test(text)) return '必须包含 {title} 或 (?<title>...) 捕获标题';
    if (!/\{id\}|\(\?<id>/.test(text)) return '必须包含 {id} 或 (?<id>...) 捕获视频 ID';
    if (mode === '正则') { try { new RegExp(text.replace(/\{(title|id|quality)\}/g, '(.+)')); } catch (error) { return `正则语法错误：${error.message}`; } }
    return '';
  };

  const openRuleEditor = (page, index) => {
    const editing = index !== undefined;
    const rule = editing ? { ...importState.rules[index] } : { mode: '模板', text: '' };
    const presets = [['作者 - 标题 [ID]', '模板', '{author} - {title} [{id}]'], ['标题_ID', '模板', '{title}_{id}'], ['标题 [ID]', '模板', '{title} [{id}]'], ['前缀 - 标题 [ID]（正则）', '正则', '^.+? - (?<title>.+) \\[(?<id>\\w+)\\]$']];
    const hint = () => (rule.mode === '模板' ? '无需转义特殊符号。必填 {title} 和 {id}，可选 {quality}、{author}、{date} 或 {*} 通配忽略段。' : '针对去除扩展名后的文件名整串匹配。可直接用 {title}、{id}、{quality} 简写，也支持原生 (?<title>...) / (?<id>...) 命名捕获组。');
    UI.formSheet({
      title: editing ? '编辑扫描规则' : '添加扫描规则',
      confirmLabel: editing ? '保存' : '添加',
      canConfirm: editing,
      body: `
        <div class="seg-wrap form-seg">${UI.segHtml(['模板模式', '进阶正则'], rule.mode === '模板' ? 0 : 1, 'data-rule-mode')}</div>
        <label class="m3-field">
          <span class="m3-field-label" data-rule-label>${rule.mode === '模板' ? '扫描模板' : '正则表达式'}</span>
          <input class="mono" data-rule-text enterkeyhint="done" placeholder="${rule.mode === '模板' ? '例如 {author} - {title} [{id}]' : '例如 ^(?<title>.+)_(?<id>\\w+)$'}" value="${esc(rule.text)}">
        </label>
        <div class="group-footer t-footnote" data-rule-hint><span class="c2">${esc(hint())}</span></div>
        ${editing ? '' : `<div class="section-title t-footnote c2">快速添加常见格式</div><div class="chips sheet-chips">${presets.map(([label, mode, text]) => `<button class="chip" data-preset-mode="${mode}" data-preset="${esc(text)}">${esc(label)}</button>`).join('')}</div>`}
        ${editing ? `<div class="group" style="margin-top:12px">${UI.cell({ title: '删除规则', className: 'destructive center', tappable: true, attrs: 'data-rule-delete' })}</div>` : ''}`,
      onMount: (sheet) => {
        const input = sheet.querySelector('[data-rule-text]');
        const labelEl = sheet.querySelector('[data-rule-label]');
        const hintEl = sheet.querySelector('[data-rule-hint]');
        const confirm = sheet.querySelector('[data-form="confirm"]');
        const check = () => {
          rule.text = input.value;
          const error = validateRule(rule.mode, rule.text);
          const duplicate = importState.rules.some((item, i) => i !== index && item.text === rule.text);
          const message = rule.text ? error || (duplicate ? '已存在相同的扫描规则' : '') : '';
          hintEl.innerHTML = message ? `<span class="danger">${esc(message)}</span>` : `<span class="c2">${esc(hint())}</span>`;
          confirm.disabled = !!error || duplicate;
        };
        UI.bindSeg(sheet.querySelector('[data-rule-mode]'), { index: rule.mode === '模板' ? 0 : 1, onSelect: (i) => {
          rule.mode = i === 0 ? '模板' : '正则';
          if (labelEl) labelEl.textContent = i === 0 ? '扫描模板' : '正则表达式';
          input.placeholder = i === 0 ? '例如 {author} - {title} [{id}]' : '例如 ^(?<title>.+)_(?<id>\\w+)$';
          check();
        } });
        input.addEventListener('input', check);
        sheet.addEventListener('click', (event) => {
          const preset = event.target.closest('[data-preset]');
          if (preset) { rule.mode = preset.dataset.presetMode; input.value = preset.dataset.preset; sheet.querySelector('[data-rule-mode]').querySelectorAll('button')[rule.mode === '模板' ? 0 : 1].click(); check(); }
          if (event.target.closest('[data-rule-delete]')) {
            importState.rules.splice(index, 1);
            sheet.querySelector('[data-form="cancel"]').click();
            AW.Nav.render(page);
            UI.snack('已删除规则');
          }
        });
        if (editing) check();
        input.focus({ preventScroll: true });
      },
      onConfirm: () => {
        if (editing) importState.rules[index] = rule; else importState.rules.push(rule);
        AW.Nav.render(page);
      },
    });
  };

  const parseFileName = (name) => {
    const base = name.replace(/\.(mp4|mkv|webm)$/i, '');
    const official = base.match(/^Iwara - (.+) \[(\w{5,})\] \[(\w+)\]$/);
    if (official) return { source: '命中当前下载命名格式', title: official[1], id: official[2], quality: official[3] };
    const custom = base.match(/^(.+?) - (.+) \[(\w{5,})\]$/);
    if (custom) return { source: '命中自定义规则：自定义 1', title: custom[2], id: custom[3], quality: '导入时按视频分辨率自动推断' };
    const fallback = base.match(/^(.+) \[(\w{5,})\](?: \[(\w+)\])?$/);
    if (fallback) return { source: '命中官网默认格式', title: fallback[1], id: fallback[2], quality: fallback[3] || '导入时按视频分辨率自动推断' };
    return null;
  };

  const openTester = () => {
    const sample = 'RikuMotion - 恋爱サーキュレーション [mN7bVc].mkv';
    const result = (name) => {
      const parsed = parseFileName(name);
      if (!parsed) return `<div class="sheet-list"><div class="cell" data-nopress><div class="cell-body"><div class="cell-title danger">未匹配</div><div class="cell-sub">未匹配任何规则（请检查文件名格式、扩展名或 Iwara 视频 ID 是否合法）</div></div></div></div>`;
      return `<div class="sheet-list">${[
        UI.cell({ icon: 'check-circle', tone: 'tertiary', color: 'var(--green)', title: '匹配成功', sub: esc(parsed.source) }),
        UI.cell({ title: '标题', trail: `<span class="tester-value">${esc(parsed.title)}</span>` }),
        UI.cell({ title: '视频 ID', trail: `<span class="num">${esc(parsed.id)}</span>` }),
        UI.cell({ title: '画质', trail: `<span class="tester-value">${esc(parsed.quality)}</span>` }),
      ].join('')}</div>`;
    };
    UI.sheet({
      title: '文件名匹配测试',
      body: `<div class="sheet-search"><label class="field"><input data-test-input enterkeyhint="done" value="${esc(sample)}" placeholder="输入测试文件名"></label></div><div data-test-result>${result(sample)}</div>`,
      onMount: (sheet) => {
        const input = sheet.querySelector('[data-test-input]');
        input.addEventListener('input', () => { sheet.querySelector('[data-test-result]').innerHTML = result(input.value); });
      },
    });
  };

  AW.defineActions({
    'import.pickFolder': (element, event, page) => UI.folderSheet(importState.folder, (folder) => { importState.folder = folder; AW.Nav.render(page); }),
    'import.addRule': (element, event, page) => openRuleEditor(page),
    'import.editRule': (element, event, page) => openRuleEditor(page, Number(element.dataset.index)),
    'import.test': () => openTester(),
    'import.scan': (element, event, page) => {
      if (page.state.scanning) return;
      page.state.scanning = true;
      AW.Nav.render(page);
      setTimeout(() => {
        page.state.scanning = false;
        AW.Nav.render(page);
        AW.Nav.push('scanResult');
      }, AW.simDelay('task'));
    },
  });

  // ================= 扫描结果 =================
  screens.scanResult = {
    layerClass: 'grouped',
    render(page) {
      const results = AW.D.importResults;
      page.state.filter ??= 0;
      const lists = [results.ready, results.exists, results.unmatched];
      const tags = { 当前命名: 'tint', 自定义: 'indigo', 官网默认: 'gray' };
      const rows = (list, kind) => list.map((row) => kind === 2
        ? `<div class="cell file-row"><span class="file-icon muted">${icon('file-video')}</span><div class="cell-body"><div class="t-subhead medium clamp2 break">${esc(row[0])}</div><div class="cell-sub">未匹配任何规则</div></div></div>`
        : `<div class="cell file-row"><span class="file-icon">${icon('film-strip')}</span><div class="cell-body"><div class="t-subhead medium clamp2 break">${esc(row[0])}</div><div class="cell-sub">${esc(row[1])}\u2003<span class="num">${esc(row[2])}</span>\u2003${esc(row[3])}</div></div><span class="match-tag ${tags[row[4].replace(/ \d+$/, '')] || 'gray'}">${esc(row[4])}</span></div>`).join('');
      const pages = lists.map((list, i) => `<div class="group file-group">${rows(list, i)}</div>`);
      return UI.secondaryPage({
        title: '扫描结果',
        body: `
          <div class="group scan-summary"><div class="cell" data-nopress><span class="cell-icon tone-primary" style="--ic:var(--teal)">${icon('folder-open', 'fill')}</span><div class="cell-body"><div class="t-headline">扫描到 ${results.ready.length + results.exists.length + results.unmatched.length} 个视频</div><div class="cell-sub">${esc(importState.folder)}${importState.recursive ? ' · 包含子文件夹' : ''}</div></div></div></div>
          ${UI.primaryTabsHtml([UI.tabLabel('可导入', results.ready.length), UI.tabLabel('已存在', results.exists.length), UI.tabLabel('未匹配', results.unmatched.length)], page.state.filter, 'data-scan-tabs')}
          ${UI.pagerHtml(pages, page.state.filter)}
          <div style="height:96px"></div>`,
        after: `<div class="bottom-bar"><button class="btn btn-filled btn-large btn-block" data-act="scan.import">${page.state.importing ? '<span class="spinner on-tint"></span>正在导入…' : `导入 ${results.ready.length} 个视频`}</button></div>`,
      });
    },
    mount(page) {
      AW.Scroll.bindLargeTitle(page);
      UI.linkFlowPager(page, page.el.querySelector('.pager'), page.el.querySelector('[data-scan-tabs]'), { index: page.state.filter, onChange: (index) => { page.state.filter = index; } });
    },
  };

  AW.defineActions({
    'scan.import': (element, event, page) => {
      if (page.state.importing) return;
      page.state.importing = true;
      AW.Nav.render(page);
      setTimeout(() => {
        const results = AW.D.importResults;
        // 结果页和导入页一起退掉，回到已下载；提示和操作同一帧出现
        AW.Nav.pop(0, { count: 2 });
        UI.snack(`新导入 ${results.ready.length} 个\u2003已存在 ${results.exists.length} 个`, { iconName: 'check-circle', action: { label: '查看', handler: () => AW.Nav.push('downloaded') } });
      }, AW.simDelay('task'));
    },
  });

  // ================= 历史 =================
  screens.history = {
    render(page) {
      const state = page.state;
      state.query ??= '';
      const entries = AW.D.history.filter((entry) => !state.query || video(entry.video).title.toLowerCase().includes(state.query.toLowerCase()));
      const groups = ['今天', '昨天', '更早'].map((name) => [name, entries.filter((entry) => entry.group === name)]).filter(([, list]) => list.length);
      const extra = (entry) => (AW.S.layout === 'grid'
        ? { progress: entry.progress, stripText: entry.done ? '看完' : `看到 ${entry.watched}`, time: entry.at }
        : { progress: entry.progress, progressLine: true, meta: `${entry.done ? '看完' : `看到 ${entry.watched}`}\u2003${esc(entry.at)}` });
      const body = groups.length
        ? groups.map(([name, list]) => `<div class="list-section t-headline">${name}</div>${UI.works(list.map((entry) => entry.video), { everyone: true, flow: false, extra: (id) => extra(list.find((entry) => entry.video === id)) })}`).join('')
        : UI.empty('clock-counter-clockwise', state.query ? '没有匹配的记录' : '没有观看记录');
      const search = UI.inlineSearchHtml(state, '搜索标题');
      return UI.secondaryPage({
        title: '历史',
        actions: UI.navIcon('magnifying-glass', 'history.search', '', 0, '搜索') + UI.navIcon('dots-three-circle', 'history.more', '', 0, '更多'),
        body: search + body,
      });
    },
    mount(page) {
      AW.Scroll.bindLargeTitle(page);
      UI.bindInlineSearch(page);
    },
    ownBack: (page) => UI.inlineSearchBack(page),
  };

  AW.defineActions({
    'history.search': (element, event, page) => UI.toggleInlineSearch(page),
    'history.more': (element, event, page) => UI.menu(element, [
      { label: '历史记录保留范围', icon: 'hourglass-medium', handler: () => {
        const options = ['永久', '一个月（30 天）', '一周'];
        UI.sheet({
          title: '历史记录保留范围',
          body: `<div class="sheet-list">${options.map((option) => UI.cell({ title: option, className: option === AW.R.historyRetention ? 'is-selected' : '', tappable: true, attrs: `data-retention="${option}"`, trail: option === AW.R.historyRetention ? `<span class="tint">${icon('check', 'bold')}</span>` : '' })).join('')}</div><div class="sheet-note t-footnote c2">超出保留范围的历史记录会被删除。</div>`,
          onMount: (sheet, api) => {
            sheet.addEventListener('click', (event2) => {
              const cell = event2.target.closest('[data-retention]');
              if (!cell) return;
              AW.R.historyRetention = cell.dataset.retention;
              api.close();
              UI.snack(`保留范围：${AW.R.historyRetention}`);
            });
          },
        });
      } },
      { separator: true },
      { label: '清空历史记录', icon: 'trash', destructive: true, handler: () => UI.confirmClearHistory(page) },
    ]),
  });

  /** 清空历史的确认框（控制面板的「确认弹窗」也直接打开它） */
  UI.confirmClearHistory = (page) => UI.alert({
    title: '清空历史记录？',
    message: `${AW.D.history.length} 条观看记录和观看进度都会被删除，此操作无法撤销。`,
    actions: [
      { label: '取消', role: 'cancel', preferred: true },
      { label: '清空', role: 'destructive', handler: () => { AW.D.history.length = 0; AW.Nav.render(page); AW.Nav.refreshAll(page); UI.snack('已清空历史记录'); } },
    ],
  });

  // ================= 最爱、播单详情：分页作品列表 =================
  // 原型里最爱和播单的作品总数（决定页数，接口每页 32 个）；显示的作品不够一页时用站上其他作品补
  const PER_PAGE = 32;
  const FAVORITE_TOTALS = [86, 40];
  const pagesOf = (total) => Math.max(1, Math.ceil(total / PER_PAGE));
  /** 一份分页列表的状态（页码、翻页请求、刷新次数），存在页面状态里，重绘后接着用 */
  const listState = (holder, key) => (holder[key] ??= { pageNo: 1, paging: {}, refreshes: 0 });
  /** 一份列表的工具行：左边写总数，右边是和其他作品列表共用的紧凑无框「瀑布 | 分页」 */
  const listTools = (label) => `<div class="tools-row list-tools"><span class="t-footnote c2 num">${label}</span><span class="nav-spacer"></span>${UI.segHtml(['瀑布', '分页'], AW.S.feedMode === 'flow' ? 0 : 1, 'data-mode-seg', { compact: true })}</div>`;
  /** 「瀑布 | 分页」：滑块落定再写设置（设置变化会重绘这几页），重绘后当前列表整块淡入 */
  const bindListModes = (page, enter) => page.el.querySelectorAll('.list-tools [data-mode-seg]').forEach((seg) => UI.bindSeg(seg, {
    index: AW.S.feedMode === 'flow' ? 0 : 1,
    onSettle: (index) => { AW.setS({ feedMode: index === 0 ? 'flow' : 'page' }); enter('fade'); },
  }));
  const pool = (ids, all) => [...ids, ...all.filter((id) => !ids.includes(id))];

  // ---- 最爱 ----
  const favoriteList = (page, tab) => listState(page.state.lists ??= {}, tab);
  const favoriteBody = (page, tab) => {
    const list = favoriteList(page, tab);
    const ids = tab === 0 ? AW.D.favorites.videos : AW.D.favorites.images;
    const shown = UI.pageIds(pool(ids, tab === 0 ? AW.siteVideoIds() : Object.keys(AW.D.images)), list.pageNo, list.refreshes * 2);
    return `${listTools(`${FAVORITE_TOTALS[tab]} 个${tab === 0 ? '视频' : '图片'}`)}
      <div data-list="${tab}">${UI.remote(tab === 0 ? 'works' : 'masonry', () => (tab === 0 ? UI.works(shown) : UI.masonry(shown)))}</div>`;
  };
  const enterFavorites = (page, motion) => {
    const element = page.el.querySelector(`[data-list="${page.state.tab}"]`);
    if (element) UI.enterList(element, motion);
  };

  screens.favorites = {
    render(page) {
      page.state.tab ??= 0;
      return UI.secondaryPage({
        title: '最爱',
        dock: 'list-dock',
        body: `${UI.primaryTabsHtml(['视频', '图片'], page.state.tab, 'data-favorite-tabs')}
          ${UI.pagerHtml([favoriteBody(page, 0), favoriteBody(page, 1)], page.state.tab)}`,
      });
    },
    mount(page) {
      const scroller = page.el.querySelector('.scroller');
      AW.Scroll.bindLargeTitle(page);
      // 右下角：分页模式是当前那份列表的页码条（视频、图片各记各的页码），否则是回顶按钮
      const fillDock = UI.bindListDock(page.el.querySelector('.list-dock'), {
        act: 'favorites',
        scrollers: [scroller],
        current: () => scroller,
        pageState: () => ({ pageNo: favoriteList(page, page.state.tab).pageNo, pages: pagesOf(FAVORITE_TOTALS[page.state.tab]) }),
      });
      fillDock();
      UI.linkFlowPager(page, page.el.querySelector('.pager'), page.el.querySelector('[data-favorite-tabs]'), {
        index: page.state.tab,
        onChange: (index) => { page.state.tab = index; fillDock(true); },
      });
      bindListModes(page, (motion) => enterFavorites(page, motion));
      UI.bindRefresh(page, { body: '[data-list]', refresh: () => { favoriteList(page, page.state.tab).refreshes += 1; } });
    },
  };
  // 页码条和回顶：和其他作品列表同一套；数据到了重画、回到这份列表开头，新的一页从对应的一侧整块滑入
  UI.definePageFloatActions('favorites', (element, page) => {
    const tab = page.state.tab;
    const list = favoriteList(page, tab);
    return {
      pageNo: list.pageNo,
      pages: pagesOf(FAVORITE_TOTALS[tab]),
      paging: list.paging,
      scroller: page.el.querySelector('.scroller'),
      load: (target, direction) => {
        list.pageNo = target;
        AW.Nav.render(page);
        page.el.querySelector('.scroller').scrollTop = 0;
        enterFavorites(page, direction);
      },
    };
  });

  // ================= 播单 =================
  screens.playlists = {
    render() {
      return UI.secondaryPage({ title: '播单', body: UI.remote('rows', () => `<div class="vlist">${AW.D.playlists.map(UI.playlistRow).join('')}</div>`) });
    },
    mount(page) {
      AW.Scroll.bindLargeTitle(page);
      UI.bindRefresh(page);
    },
  };

  // ---- 播单详情 ----
  const playlistOf = (page) => AW.D.playlists.find((item) => item.id === page.params.id) || AW.D.playlists[0];
  const enterPlaylist = (page, motion) => {
    const element = page.el.querySelector('[data-list="playlist"]');
    if (element) UI.enterList(element, motion);
  };
  screens.playlist = {
    render(page) {
      const playlist = playlistOf(page);
      const list = listState(page.state, 'list');
      const mosaic = playlist.items.slice(0, 4).map((id) => `<div class="mosaic-cell">${UI.coverArt(video(id).art)}</div>`).join('');
      const shown = pagesOf(playlist.count) > 1 ? UI.pageIds(pool(playlist.items, AW.siteVideoIds()), list.pageNo, list.refreshes * 2) : playlist.items;
      return UI.secondaryPage({
        title: playlist.name,
        dock: 'list-dock',
        body: `<div class="playlist-head">
            <div class="mosaic">${mosaic}</div>
            <div class="t-title2">${esc(playlist.name)}</div>
            <div class="t-subhead c2">AoiFan\u2003共 ${playlist.count} 个视频</div>
          </div>
          ${listTools(`${playlist.count} 个视频`)}
          <div data-list="playlist">${UI.remote('works', () => UI.works(shown))}</div>`,
      });
    },
    mount(page) {
      const scroller = page.el.querySelector('.scroller');
      const navbar = page.el.querySelector('.navbar');
      navbar.classList.remove('solid');
      const update = () => {
        navbar.style.setProperty('--bar-o', M.clamp(scroller.scrollTop / 10, 0, 1).toFixed(3));
        navbar.style.setProperty('--title-o', M.clamp((scroller.scrollTop - 150) / 40, 0, 1).toFixed(3));
      };
      scroller.addEventListener('scroll', update, { passive: true });
      update();
      const fillDock = UI.bindListDock(page.el.querySelector('.list-dock'), {
        act: 'playlist',
        scrollers: [scroller],
        current: () => scroller,
        pageState: () => ({ pageNo: listState(page.state, 'list').pageNo, pages: pagesOf(playlistOf(page).count) }),
      });
      fillDock();
      bindListModes(page, (motion) => enterPlaylist(page, motion));
      UI.bindRefresh(page, { refresh: () => { listState(page.state, 'list').refreshes += 1; }, enter: () => enterPlaylist(page, 'fade') });
    },
  };
  UI.definePageFloatActions('playlist', (element, page) => {
    const list = listState(page.state, 'list');
    return {
      pageNo: list.pageNo,
      pages: pagesOf(playlistOf(page).count),
      paging: list.paging,
      scroller: page.el.querySelector('.scroller'),
      load: (target, direction) => {
        list.pageNo = target;
        AW.Nav.render(page);
        // 回到列表开头：头部（封面拼图、名称）留在上面
        const scroller = page.el.querySelector('.scroller');
        const tools = page.el.querySelector('.list-tools');
        const listTop = (tools.getBoundingClientRect().top - scroller.getBoundingClientRect().top) / AW.Device.scale + scroller.scrollTop;
        scroller.scrollTop = Math.min(scroller.scrollTop, listTop - page.el.querySelector('.navbar').offsetHeight);
        enterPlaylist(page, direction);
      },
    };
  });
})();
