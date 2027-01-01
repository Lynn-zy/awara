/* 播放器：用画布模拟视频画面（随时间变化，可拖动、可换画质），控件层与全屏（Material 3 版） */
(() => {
  const AW = window.AW;
  const M = AW.M;
  const { icon, esc } = AW;

  const QUALITIES = [
    { id: 'Source', scale: 1 },
    { id: '540', scale: 0.42 },
    { id: '360', scale: 0.26 },
  ];
  const SPEEDS = [0.5, 1, 1.5, 2];
  // 播完行为按这个顺序轮换：重复关闭时变淡，循环是单曲重复，连播是无限
  const END_BEHAVIORS = {
    pause: { label: '播完暂停', icon: 'repeat', off: true },
    loop: { label: '循环播放', icon: 'repeat-once' },
    next: { label: '自动连播', icon: 'infinity' },
  };
  // 自动连播只在从「已下载」打开时有（P.queue），在线视频只有前两档
  const endOrder = () => Object.keys(END_BEHAVIORS).filter((key) => key !== 'next' || P.queue);
  const endBehavior = () => (endOrder().includes(P.endBehavior) ? P.endBehavior : 'pause');
  const SCALE_MODES = { fit: '适应', fill: '填充', original: '100%' };
  // 三个档位相对「适应」的画面倍率；双指缩放从当前档位的倍率起步，不跳变
  const SCALE_FACTORS = { fit: 1, fill: 1.28, original: 0.76 };
  // 画面手势的参数和应用一致（PlayerControlGestures / SeekPreviewState / PlayerVideoTransform）
  const GESTURE = { slop: M.GESTURE.slop, edgeGuard: 24, longPressMs: M.GESTURE.longPressMs, seekSpanMax: 60, zoomMin: 0.5, zoomMax: 5 };

  const P = (AW.Player = {
    videoId: null,
    duration: 219,
    time: 0,
    playing: false,
    // 这个视频放过没有：没放过时只有顶栏和右下角的播放按钮，点画面任何地方都是开始放
    started: false,
    // 放不了的原因，没出错时为 null
    failed: null,
    // 从上次的位置接着放时，提示定位到了第几秒；3 秒后清掉
    resumedAt: null,
    speed: 1,
    quality: 'Source',
    endBehavior: 'pause',
    abA: null,
    abB: null,
    scaleMode: 'fit',
    // 全屏双指缩放后的自定义变换 { scale, x, y }；为 null 时按 scaleMode 档位显示
    zoom: null,
    // 竖滑调节的亮度（应用里改的是窗口亮度，原型里只作用在画面上）和媒体音量
    brightness: 0.6,
    volume: 0.5,
    scrubTime: null,
    buffering: false,
    fullscreen: null,
    views: new Set(),
    revealed: false,
  });

  // ---------------- 模拟画面 ----------------
  /** 按时间 t 画出一帧：舞台底色、摆动的光束、跳舞的剪影、飘落的雪 */
  P.drawFrame = (ctx, width, height, t, art) => {
    const [beam, sky, base] = art;
    const sky0 = ctx.createLinearGradient(0, 0, 0, height);
    sky0.addColorStop(0, `hsl(${sky} 52% ${20 + 5 * Math.sin(t * 0.31)}%)`);
    sky0.addColorStop(0.7, `hsl(${(sky + base) / 2} 55% 11%)`);
    sky0.addColorStop(1, `hsl(${base} 60% 5%)`);
    ctx.fillStyle = sky0;
    ctx.fillRect(0, 0, width, height);

    ctx.globalCompositeOperation = 'lighter';
    for (let i = 0; i < 3; i++) {
      const originX = width * (0.22 + 0.28 * i);
      const swing = Math.sin(t * 0.8 + i * 2.1) * 0.55;
      const spread = 0.16;
      const reach = height * 1.25;
      const gradient = ctx.createLinearGradient(originX, 0, originX, reach);
      gradient.addColorStop(0, `hsla(${beam + i * 18}, 100%, 78%, 0.42)`);
      gradient.addColorStop(1, `hsla(${beam + i * 18}, 100%, 60%, 0)`);
      ctx.fillStyle = gradient;
      ctx.beginPath();
      ctx.moveTo(originX, -4);
      ctx.lineTo(originX + Math.tan(swing - spread) * reach, reach);
      ctx.lineTo(originX + Math.tan(swing + spread) * reach, reach);
      ctx.closePath();
      ctx.fill();
    }
    const floor = ctx.createRadialGradient(width / 2, height * 0.98, 0, width / 2, height * 0.98, width * 0.5);
    floor.addColorStop(0, `hsla(${sky}, 90%, 70%, 0.5)`);
    floor.addColorStop(1, 'hsla(0,0%,0%,0)');
    ctx.fillStyle = floor;
    ctx.fillRect(0, height * 0.6, width, height * 0.4);
    ctx.globalCompositeOperation = 'source-over';

    // 剪影：随节拍摆动的简单人形
    const unit = height / 9;
    const cx = width / 2 + Math.sin(t * 0.9) * width * 0.07;
    const groundY = height * 0.93;
    const bob = Math.abs(Math.sin(t * 2.4)) * unit * 0.18;
    const hipY = groundY - unit * 3.1 - bob;
    const shoulderY = hipY - unit * 2.1;
    ctx.strokeStyle = `hsla(${base}, 40%, 4%, 0.92)`;
    ctx.fillStyle = ctx.strokeStyle;
    ctx.lineCap = 'round';
    ctx.lineWidth = unit * 0.55;
    const armA = Math.sin(t * 2.4) * 1.1 - 0.4;
    const armB = Math.sin(t * 2.4 + Math.PI) * 1.1 - 0.4;
    const legA = Math.sin(t * 2.4) * 0.35;
    ctx.beginPath();
    ctx.moveTo(cx, hipY);
    ctx.lineTo(cx + Math.sin(t * 1.2) * unit * 0.2, shoulderY);
    ctx.moveTo(cx, shoulderY + unit * 0.15);
    ctx.lineTo(cx - Math.cos(armA) * unit * 1.6, shoulderY + Math.sin(armA) * unit * 1.6);
    ctx.moveTo(cx, shoulderY + unit * 0.15);
    ctx.lineTo(cx + Math.cos(armB) * unit * 1.6, shoulderY + Math.sin(armB) * unit * 1.6);
    ctx.moveTo(cx, hipY);
    ctx.lineTo(cx - unit * 0.6 + Math.sin(legA) * unit, groundY);
    ctx.moveTo(cx, hipY);
    ctx.lineTo(cx + unit * 0.6 - Math.sin(legA) * unit, groundY);
    ctx.stroke();
    ctx.beginPath();
    ctx.arc(cx + Math.sin(t * 1.2) * unit * 0.25, shoulderY - unit * 0.75, unit * 0.55, 0, Math.PI * 2);
    ctx.fill();
    // 裙摆
    ctx.beginPath();
    ctx.moveTo(cx - unit * 0.3, hipY - unit * 0.4);
    ctx.lineTo(cx + unit * 0.3, hipY - unit * 0.4);
    ctx.lineTo(cx + unit * (1 + 0.25 * Math.sin(t * 2.4)), hipY + unit * 0.9);
    ctx.lineTo(cx - unit * (1 - 0.25 * Math.sin(t * 2.4)), hipY + unit * 0.9);
    ctx.closePath();
    ctx.fill();

    // 雪：位置只由时间决定，所以拖动进度时画面也会对应变化
    ctx.fillStyle = 'rgba(255,255,255,0.85)';
    for (let i = 0; i < 70; i++) {
      const speed = 18 + (i % 5) * 9;
      const x = ((i * 97.3) % width) + Math.sin(t * 0.8 + i) * 10;
      const y = ((i * 53.7 + t * speed) % (height + 20)) - 10;
      const radius = 0.6 + (i % 3) * 0.55;
      ctx.globalAlpha = 0.35 + (i % 4) * 0.15;
      ctx.beginPath();
      ctx.arc(x, y, radius * (height / 220), 0, Math.PI * 2);
      ctx.fill();
    }
    ctx.globalAlpha = 1;
  };

  const qualityOf = (id) => QUALITIES.find((item) => item.id === id) || QUALITIES[0];
  const qualityLabel = (id) => (id === 'Source' ? '原画' : `${id}p`);

  /** 按当前画质设定画布内部分辨率：低画质画得少、放大显示，看起来就是糊的 */
  const sizeCanvas = (canvas) => {
    // 用布局尺寸而不是包围盒：横屏旋转动画过程中包围盒会变形
    const cssWidth = canvas.clientWidth;
    const cssHeight = canvas.clientHeight;
    if (!cssWidth || !cssHeight) return;
    const ratio = Math.min(2, window.devicePixelRatio || 1) * qualityOf(P.isLocal ? P.localQuality : P.quality).scale;
    const width = Math.max(40, Math.round(cssWidth * ratio));
    const height = Math.max(24, Math.round(cssHeight * ratio));
    if (canvas.width !== width || canvas.height !== height) { canvas.width = width; canvas.height = height; }
  };

  const qualityText = () => (P.isLocal ? `本地视频 · ${qualityLabel(P.localQuality)}` : qualityLabel(P.quality));
  // 和倍速一样用菜单：横屏时底部抽屉会盖住大半个画面
  const openQualityMenu = (anchor) => AW.UI.menu(anchor, [
    ...(P.localQuality ? [{ label: `${qualityLabel(P.localQuality)}（本地视频）`, checked: P.isLocal, handler: () => P.setQuality(null) }] : []),
    ...QUALITIES.map(({ id }) => ({ label: qualityLabel(id), checked: !P.isLocal && id === P.quality, handler: () => P.setQuality(id) })),
  ], { title: '播放清晰度', dark: true });

  const currentArt = () => (P.videoId ? AW.video(P.videoId).art : [200, 210, 230]);
  const shownTime = () => (P.scrubTime !== null ? P.scrubTime : P.time);

  const drawViews = () => {
    for (const view of [...P.views]) view.draw();
  };
  const emit = () => { for (const view of [...P.views]) view.update(); };

  // ---------------- 播放时钟 ----------------
  let clockId = 0;
  let clockLast = 0;
  const tick = (now) => {
    const dt = Math.min(0.1, (now - clockLast) / 1000);
    clockLast = now;
    if (P.playing && !P.buffering && P.scrubTime === null) {
      P.time += dt * P.speed;
      if (P.abA !== null && P.abB !== null && P.time >= P.abB) P.time = P.abA;
      if (P.time >= P.duration) {
        P.time = P.duration;
        if (endBehavior() === 'next' && P.queue.length > 1) P.step(1);
        else if (endBehavior() === 'loop') P.time = 0;
        else { P.playing = false; emit(); }
      }
    }
    drawViews();
    for (const view of [...P.views]) view.tickTime();
    clockId = P.views.size ? requestAnimationFrame(tick) : 0;
  };
  const ensureClock = () => {
    if (!clockId && P.views.size) { clockLast = performance.now(); clockId = requestAnimationFrame(tick); }
  };

  let resumedTimer = 0;
  /**
   * 载入视频：按设置决定是否自动播放；记住位置时从上次进度开始。首帧总会画出来。
   * @param {string} videoId 视频 ID
   * @param {{resume?: number, queue?: string[]}} options resume 从第几秒接着放；queue 从「已下载」打开时那一页的视频，按列表顺序
   */
  P.load = (videoId, { resume, queue = null } = {}) => {
    const item = AW.video(videoId);
    const local = AW.D.downloaded.find((entry) => entry.video === videoId);
    P.videoId = videoId;
    P.queue = queue;
    // 下载过的先放本地文件，能在菜单里换成在线的
    P.localQuality = local ? local.quality : null;
    P.isLocal = !!local;
    P.duration = AW.parseDuration(item.duration);
    P.time = resume !== undefined ? resume : AW.S.rememberPosition && item.seen && item.seen < 1 ? item.seen * P.duration : 0;
    P.playing = AW.S.autoPlay;
    P.started = P.playing;
    P.failed = null;
    P.resumedAt = resume === undefined && P.time > 0 ? P.time : null;
    clearTimeout(resumedTimer);
    resumedTimer = setTimeout(() => { P.resumedAt = null; emit(); }, 3000);
    P.abA = null;
    P.abB = null;
    P.scrubTime = null;
    P.zoom = null;
    P.revealed = false;
    emit();
    ensureClock();
  };
  /** 竖屏视频（高大于宽）：按视频文件的宽高判断，不等画面解码、也不看封面 */
  P.isPortrait = (videoId = P.videoId) => {
    const item = videoId && AW.video(videoId);
    return !!item && item.height > item.width;
  };
  const isEnded = () => !P.playing && !P.failed && P.time >= P.duration;
  P.play = () => { if (P.time >= P.duration) P.time = 0; P.playing = true; P.started = true; emit(); };
  P.pause = () => { P.playing = false; emit(); };
  P.toggle = () => (P.playing ? P.pause() : P.play());
  P.seek = (time) => { P.time = M.clamp(time, 0, P.duration); P.resumedAt = null; emit(); };
  /** 放失败以后重试：先缓冲，再从原来的位置接着放 */
  P.retry = () => {
    P.failed = null;
    P.buffering = true;
    emit();
    setTimeout(() => { P.buffering = false; P.play(); }, 900);
  };
  /** 控制面板用：直接看平时不容易碰到的几种状态 */
  P.simulate = (stage) => {
    P.playing = false;
    P.resumedAt = null;
    if (stage === 'first') { P.time = 0; P.started = false; }
    if (stage === 'failed') P.failed = '网络连接超时';
    if (stage === 'ended') P.time = P.duration;
    emit();
  };
  P.setSpeed = (speed) => { P.speed = speed; emit(); P.feedback(`${speed.toFixed(speed % 1 ? 2 : 1).replace(/0$/, '')}x 倍速`); };
  /** 换画质；id 为 null 时放本地文件 */
  P.setQuality = (id) => {
    P.isLocal = !id;
    if (id) P.quality = id;
    P.buffering = true;
    emit();
    setTimeout(() => { P.buffering = false; emit(); }, 650);
    P.feedback(`已切换到 ${qualityText()}`);
  };
  P.cycleEnd = () => {
    const order = endOrder();
    P.endBehavior = order[(order.indexOf(endBehavior()) + 1) % order.length];
    emit();
    P.feedback(END_BEHAVIORS[P.endBehavior].label);
  };

  // A-B 循环和应用一样分开设：A 点、B 点各是一步，菜单里能看到两点的时间，随时清除
  const AB_MIN_SPAN = 0.5;
  /** 把当前位置设为 A 点；新的 A 点不早于原来的 B 点时，B 点作废 */
  P.setAbA = () => {
    P.abA = P.time;
    if (P.abB !== null && P.abB < P.abA + AB_MIN_SPAN) P.abB = null;
    emit();
    P.feedback(`已设 A 点 ${AW.formatTime(P.abA)}`);
  };
  /** 没有 B 点时把当前位置设为 B 点并开始循环；已有 B 点时取消它、保留 A 点 */
  P.toggleAbB = () => {
    if (P.abB !== null) { P.abB = null; emit(); P.feedback('已取消 B 点'); return; }
    if (P.time < P.abA + AB_MIN_SPAN) { P.feedback('B 点需晚于 A 点'); return; }
    P.abB = P.time;
    emit();
    P.feedback(`A-B 循环：${AW.formatTime(P.abA)} - ${AW.formatTime(P.abB)}`);
  };
  P.clearAb = () => { P.abA = null; P.abB = null; emit(); P.feedback('已清除 A-B 循环'); };
  const openAbMenu = (anchor) => AW.UI.menu(anchor, [
    { label: P.abA === null ? '设 A 点' : `A 点 · ${AW.formatTime(P.abA)}`, checked: P.abA !== null, handler: P.setAbA },
    { label: P.abB === null ? '设 B 点' : `B 点 · ${AW.formatTime(P.abB)}`, checked: P.abB !== null, disabled: P.abA === null, handler: P.toggleAbB },
    { separator: true },
    { label: '清除 A-B 循环', destructive: true, disabled: P.abA === null, handler: P.clearAb },
  ], { title: 'A-B 循环', dark: true });
  /** 画面缩放按钮：双指缩放过就先复位到「适应」，否则按 适应 → 填充 → 100% 轮换（和应用的 cycleOrResetMode 一致） */
  P.cycleScale = () => {
    const order = Object.keys(SCALE_MODES);
    P.scaleMode = P.zoom ? 'fit' : order[(order.indexOf(P.scaleMode) + 1) % order.length];
    P.zoom = null;
    emit();
    P.feedback(SCALE_MODES[P.scaleMode]);
  };
  /** 换到「已下载」列表里的上一个（-1）或下一个（1），头尾相接 */
  P.step = (by) => {
    const { queue } = P;
    const at = queue.indexOf(P.videoId) + by;
    AW.Nav.replaceTop('video', { id: queue[(at + queue.length) % queue.length], queue });
    P.play();
  };
  P.feedback = (text) => { for (const view of [...P.views]) view.toast(text); };

  // ---------------- 控件层 ----------------
  const stepButton = (kind, label, iconName) => (P.queue
    ? `<button class="pl-btn" data-pl="${kind}" aria-label="${label}" ${P.queue.length > 1 ? '' : 'disabled'}>${icon(iconName, 'fill')}</button>`
    : '');
  const chromeHtml = (mode) => {
    const full = mode !== 'inline';
    const item = AW.video(P.videoId);
    return `
      <canvas class="pl-canvas"></canvas>
      <div class="pl-spinner">${AW.UI.loadingIndicatorHtml({ contained: true, size: 48, label: '缓冲中' })}</div>
      <div class="pl-mask">${icon('eye-slash')}<span>工作模式已隐藏画面，点击播放</span></div>
      <div class="pl-gesture"></div>
      <i class="pl-glow"></i>
      ${seekFxHtml('left')}
      ${seekFxHtml('right')}
      <div class="pl-toast"></div>
      <div class="pl-boost"><span class="pl-chevrons"><i></i><i></i><i></i></span><span class="num"></span></div>
      <div class="pl-level"><span class="pl-level-icon"></span><span class="pl-level-bar"><i></i></span><span class="pl-level-text num"></span></div>
      <div class="pl-cdn t-caption2"></div>
      <div class="pl-chrome shown">
        <div class="pl-shade"></div>
        <div class="pl-top ${mode === 'port' ? 'two-rows' : ''}">
          <button class="pl-btn" data-pl="back" aria-label="返回">${icon('arrow-back')}</button>
          <div class="pl-title ellipsis">${esc(item.fullTitle || item.title)}</div>
          ${full ? `<button class="pl-btn" data-pl="scale" aria-label="画面缩放模式">${icon('frame-corners')}</button>
            <button class="pl-btn" data-pl="rotate" aria-label="旋转">${icon('device-rotate')}</button>
            <button class="pl-btn pl-ab-btn" data-pl="ab" aria-label="A-B 循环"><span class="pl-ab-badge"></span></button>
            <button class="pl-btn" data-pl="end" aria-label="播完行为"></button>` : ''}
          ${item.deleted ? '' : `<button class="pl-btn pl-qtext" data-pl="quality" aria-label="画质">${esc(qualityText())}</button>`}
        </div>
        <div class="pl-bottom ${mode === 'port' ? 'two-rows' : ''}">
          ${mode === 'port' ? '<div class="pl-progress-row">' : ''}
          ${mode === 'port' ? progressHtml() : ''}
          ${mode === 'port' ? `${timeHtml}</div><div class="pl-buttons-row">` : ''}
          ${stepButton('prev', '上一个', 'skip-back')}
          <button class="pl-btn pl-play" data-pl="play" aria-label="播放">${icon('play', 'fill')}</button>
          ${stepButton('next', '下一个', 'skip-forward')}
          ${mode === 'port' ? '<span class="nav-spacer"></span>' : progressHtml() + timeHtml}
          <button class="pl-btn pl-speed num" data-pl="speed" aria-label="播放倍速">1.0x</button>
          <button class="pl-btn" data-pl="fullscreen" aria-label="全屏">${icon(full ? 'corners-in' : 'corners-out', 'bold')}</button>
          ${mode === 'port' ? '</div>' : ''}
        </div>
      </div>
      <div class="pl-resumed num"></div>
      <button class="pl-start" data-pl="start" aria-label="播放">${icon('play', 'fill')}</button>
      <button class="pl-replay" data-pl="start" aria-label="重新播放">${icon('arrow-counter-clockwise', 'bold')}</button>
      <div class="pl-error">${icon('warning-circle')}<p></p><button class="pl-retry" data-pl="retry">${icon('arrow-clockwise', 'bold')}重试</button></div>
      <div class="pl-preview"><canvas></canvas><span class="num"></span><em class="num"></em></div>
      <div class="pl-mini"><i></i></div>`;
  };
  // 当前时间是主信息，总时长降一级
  const timeHtml = '<span class="pl-time num"><span class="pl-cur"></span><span class="pl-total"></span></span>';
  const seekFxHtml = (side) => {
    const tip = side === 'left' ? -3.5 : 3.5;
    const chevrons = [0, 1, 2].map((index) => {
      const order = side === 'left' ? 2 - index : index;
      const x = 11 + index * 11;
      return `<path d="M${x - tip} 4.5 ${x + tip} 10 ${x - tip} 15.5" style="animation-delay:${order * 119 - 660}ms"/>`;
    });
    return `<div class="pl-fx ${side}"><div class="pl-fx-clip"><i class="pl-glow"></i></div><svg class="pl-fx-chevrons" viewBox="0 0 44 20">${chevrons.join('')}</svg><span class="num"></span><em class="num"></em></div>`;
  };

  const progressHtml = () => '<div class="pl-progress" data-drag><div class="pl-track"><i class="pl-buffer"></i><i class="pl-played"></i><i class="pl-ab"></i></div><span class="pl-ab-mark" data-mark="A"></span><span class="pl-ab-mark" data-mark="B"></span><span class="pl-knob"></span></div>';

  /**
   * 在容器里挂一个播放器视图。inline 是详情页里的竖屏小窗，land/port 是横屏或竖屏全屏。
   * @param {HTMLElement} container 播放器容器
   * @param {'inline' | 'land' | 'port'} [mode] 视图模式
   * @returns {{destroy: Function}} 视图句柄
   */
  P.mountView = (container, mode = 'inline') => {
    container.classList.add('player', `player-${mode}`);
    container.innerHTML = chromeHtml(mode);
    const q = (selector) => container.querySelector(selector);
    const canvas = q('.pl-canvas');
    const ctx = canvas.getContext('2d');
    const chrome = q('.pl-chrome');
    const previewCanvas = q('.pl-preview canvas');
    const previewCtx = previewCanvas.getContext('2d');
    let chromeShown = true;
    let hideTimer = 0;

    /** 画面的缩放档位、双指缩放变换和亮度都由播放器状态决定；双指缩放只在全屏生效 */
    const applyPicture = () => {
      const zoom = mode === 'inline' ? null : P.zoom;
      container.dataset.scale = zoom ? 'fit' : P.scaleMode;
      canvas.style.transform = zoom ? `translate(${zoom.x.toFixed(1)}px, ${zoom.y.toFixed(1)}px) scale(${zoom.scale.toFixed(3)})` : '';
      canvas.style.filter = P.brightness === 0.6 ? '' : `brightness(${(0.4 + P.brightness).toFixed(2)})`;
    };

    const chromeSpring = new M.Spring({ value: 1, ...M.SPRINGS.fade, precision: 0.004, onUpdate: (value) => {
      chrome.style.opacity = value.toFixed(3);
      chrome.classList.toggle('shown', value > 0.5);
      q('.pl-mini').style.opacity = AW.S.minimalProgress ? (1 - value).toFixed(3) : 0;
    } });
    chromeSpring.allowInReducedMotion = true;
    const showChrome = (show) => {
      chromeShown = show;
      chromeSpring.to(show ? 1 : 0);
      clearTimeout(hideTimer);
      if (show && P.playing) hideTimer = setTimeout(() => showChrome(false), 3200);
    };
    const poke = () => { if (chromeShown) showChrome(true); };
    /** 第一次放、播完重放：控件一起收起来 */
    const restart = (element, duration) => {
      element.classList.remove('show');
      void element.offsetWidth;
      element.classList.add('show');
      clearTimeout(element._timer);
      element._timer = setTimeout(() => element.classList.remove('show'), duration);
    };
    // 从点的地方漾开一圈白光，半径按播放器的对角线算
    const glow = (element, point, peak, spread) => {
      const box = container.getBoundingClientRect();
      const offset = element.parentElement === container ? 0 : element.parentElement.getBoundingClientRect().left - box.left;
      const size = Math.hypot(box.width, box.height) * spread * 2;
      element.style.cssText = `left:${point.x - offset}px;top:${point.y}px;width:${size}px;height:${size}px;--peak:${peak}`;
      restart(element, 300);
    };
    /** 开始播放，point 是点的位置 */
    const start = (point) => {
      glow(q('.pl-glow'), point, 0.05, 0.3);
      P.play();
      showChrome(false);
    };

    const view = {
      mode,
      draw() {
        if (P.videoId === null) return;
        sizeCanvas(canvas);
        const art = currentArt();
        P.drawFrame(ctx, canvas.width, canvas.height, shownTime(), art);
      },
      tickTime() {
        const time = shownTime();
        const fraction = P.duration ? time / P.duration : 0;
        container.style.setProperty('--played', fraction.toFixed(4));
        container.style.setProperty('--buffer', Math.min(1, fraction + 0.18).toFixed(4));
        container.querySelectorAll('.pl-cur').forEach((element) => { element.textContent = AW.formatTime(time); });
      },
      update() {
        const item = AW.video(P.videoId);
        // 竖屏视频的画面按视频自己的宽高比放进播放器（样式见 .portrait-video）
        container.classList.toggle('portrait-video', P.isPortrait());
        container.style.setProperty('--video-ar', (item.width / item.height).toFixed(4));
        q('.pl-title').textContent = item.fullTitle || item.title;
        q('[data-pl="play"]').innerHTML = icon(P.playing ? 'pause' : 'play', 'fill');
        q('[data-pl="play"]').setAttribute('aria-label', P.playing ? '暂停' : '播放');
        q('[data-pl="speed"]').textContent = `${P.speed === 1 ? '1.0' : P.speed}x`;
        const qualityButton = q('[data-pl="quality"]');
        if (qualityButton) qualityButton.textContent = qualityText();
        const endButton = q('[data-pl="end"]');
        if (endButton) {
          const behavior = END_BEHAVIORS[endBehavior()];
          endButton.innerHTML = icon(behavior.icon, 'bold');
          endButton.classList.toggle('off', !!behavior.off);
          endButton.setAttribute('aria-label', `播完行为：${behavior.label}`);
        }
        // 框标：没设是白框「A-B」，只设了 A 点是黄框「A-」，循环中是黄底「A-B」
        const abBadge = q('.pl-ab-badge');
        if (abBadge) {
          abBadge.textContent = P.abA !== null && P.abB === null ? 'A-' : 'A-B';
          abBadge.dataset.state = P.abB !== null ? 'on' : P.abA !== null ? 'a' : 'off';
        }
        // 进度条：A、B 两点各有一个小旗，两点之间是黄色区间（所有视图都画，半屏也看得到循环区间）
        const percent = (time) => `${(time / P.duration) * 100}%`;
        container.querySelectorAll('.pl-progress').forEach((progress) => {
          const range = progress.querySelector('.pl-ab');
          range.style.display = P.abB !== null ? 'block' : 'none';
          if (P.abB !== null) { range.style.left = percent(P.abA); range.style.width = percent(P.abB - P.abA); }
          for (const mark of progress.querySelectorAll('.pl-ab-mark')) {
            const time = mark.dataset.mark === 'A' ? P.abA : P.abB;
            mark.style.display = time === null ? 'none' : 'block';
            if (time !== null) mark.style.left = percent(time);
          }
        });
        container.querySelectorAll('.pl-total').forEach((element) => { element.textContent = ` / ${AW.formatTime(P.duration)}`; });
        container.classList.toggle('buffering', P.buffering);
        container.classList.toggle('idle', !P.started && !P.failed);
        container.classList.toggle('ended', isEnded());
        container.classList.toggle('failed', !!P.failed);
        q('.pl-error p').textContent = `视频加载失败：${P.failed}`;
        const resumed = q('.pl-resumed');
        resumed.classList.toggle('show', P.resumedAt !== null);
        if (P.resumedAt !== null) resumed.textContent = `已定位到 ${AW.formatTime(P.resumedAt)}`;
        container.classList.toggle('masked', AW.S.workMode && !P.revealed);
        applyPicture();
        const cdn = q('.pl-cdn');
        cdn.style.display = AW.S.cdnDebug && !item.deleted ? 'block' : 'none';
        // 播放器里分两行，和应用的竖排一致
        cdn.innerHTML = (AW.S.multiCdnPlay ? AW.cdnDebugLines(['hk-02'], 3) : AW.cdnDebugLines(['sg-01'], 1)).map((line) => `<div>${esc(line)}</div>`).join('');
        if (P.playing && chromeShown) showChrome(true);
        if (!P.playing) { clearTimeout(hideTimer); if (!chromeShown) showChrome(true); }
        view.tickTime();
        view.draw();
      },
      toast(text) {
        const toastEl = q('.pl-toast');
        toastEl.textContent = text;
        toastEl.classList.remove('show');
        void toastEl.offsetWidth;
        toastEl.classList.add('show');
        clearTimeout(view.toastTimer);
        view.toastTimer = setTimeout(() => toastEl.classList.remove('show'), 1300);
      },
      destroy() {
        clearTimeout(hideTimer);
        P.views.delete(view);
      },
    };

    // ---- 拖动预览：进度条拖动和画面横滑共用，缩略图跟设置走 ----
    const preview = q('.pl-preview');
    const formatDelta = (seconds) => `${seconds < 0 ? '-' : '+'}${AW.formatTime(Math.abs(seconds))}`;
    /**
     * 在 left（画面像素）处显示 time 的预览；bottom 为 null 时用样式里的默认位置，delta 是横滑时的「+00:08」。
     */
    const showPreview = (time, { left, bottom = null, delta = '' }) => {
      preview.classList.add('show');
      preview.classList.toggle('no-thumb', !AW.S.seekThumbnail);
      preview.style.left = `${left}px`;
      preview.style.bottom = bottom === null ? '' : `${bottom}px`;
      if (AW.S.seekThumbnail) {
        previewCanvas.width = 192;
        previewCanvas.height = 108;
        P.drawFrame(previewCtx, 192, 108, time, currentArt());
      }
      preview.querySelector('span').textContent = AW.formatTime(time);
      preview.querySelector('em').textContent = delta;
    };
    const hidePreview = () => preview.classList.remove('show');

    // ---- 点按与双击：单击立即切换控件显隐，第二下落在两侧才算双击快进/快退 ----
    const gesture = q('.pl-gesture');
    let lastTap = null;
    let streak = null;
    const fx = (side, seconds, point) => {
      const element = q(`.pl-fx.${side}`);
      element.querySelector('span').textContent = `${side === 'left' ? '-' : '+'}${seconds}s`;
      element.querySelector('em').textContent = AW.formatTime(P.time);
      element.style.setProperty('--fx-from', element.classList.contains('show') ? 1 : 0.45);
      restart(element, 600);
      glow(element.querySelector('.pl-glow'), point, 0.2, 0.26);
    };
    const handleTap = (clientX, clientY, rect) => {
      const point = { x: clientX - rect.left, y: clientY - rect.top };
      const fraction = (clientX - rect.left) / rect.width;
      const side = fraction < 0.38 ? 'left' : fraction > 0.62 ? 'right' : 'center';
      const now = performance.now();
      if (container.classList.contains('masked')) { P.revealed = true; start(point); return; }
      if (P.failed) { showChrome(!chromeShown); return; }
      if (!P.started || isEnded()) { start(point); return; }
      if (streak && now < streak.until && side === streak.side && AW.S.doubleTapSeek) {
        streak.total += 10;
        streak.until = now + 700;
        P.seek(P.time + (side === 'left' ? -10 : 10));
        fx(side, streak.total, point);
        return;
      }
      if (lastTap && now - lastTap.time < 300) {
        // 双击：撤销第一下的显隐切换，再执行双击动作
        showChrome(lastTap.chromeBefore);
        if (AW.S.doubleTapSeek && side !== 'center') {
          P.seek(P.time + (side === 'left' ? -10 : 10));
          streak = { side, total: 10, until: now + 700 };
          fx(side, 10, point);
          M.haptic();
        } else {
          P.toggle();
        }
        lastTap = null;
        return;
      }
      lastTap = { time: now, chromeBefore: chromeShown };
      showChrome(!chromeShown);
    };

    // ---- 单指控制手势：横滑调进度，竖滑左半亮度、右半音量，静止长按临时加速 ----
    // 一个触摸序列只控制一种状态；靠近画面边缘 24px 内不起手，留给系统返回和通知栏
    const boostEl = q('.pl-boost');
    const levelEl = q('.pl-level');
    const LEVELS = {
      brightness: { icon: 'sun', label: '亮度', min: 0.02 },
      volume: { icon: 'speaker-high', label: '媒体音量', min: 0 },
    };
    let touch = null;

    const showLevel = (kind) => {
      const value = P[kind];
      // 全屏时竖条放在手指对面一侧，免得被手指挡住；半屏居中
      levelEl.dataset.side = mode === 'inline' ? 'center' : kind === 'brightness' ? 'right' : 'left';
      levelEl.querySelector('.pl-level-icon').innerHTML = icon(LEVELS[kind].icon, 'fill');
      levelEl.querySelector('.pl-level-text').textContent = `${LEVELS[kind].label} ${Math.round(value * 100)}%`;
      levelEl.style.setProperty('--level', value.toFixed(3));
      levelEl.classList.add('show');
    };

    const startSeek = () => {
      touch.kind = 'seek';
      touch.from = P.time;
      // 横滑满宽对应 min(60 秒, 时长的一半)
      touch.span = Math.min(GESTURE.seekSpanMax, P.duration / 2);
      showChrome(true);
      clearTimeout(hideTimer);
    };
    const updateSeek = (dx) => {
      P.scrubTime = M.clamp(touch.from + (dx / touch.rect.width) * touch.span, 0, P.duration);
      showPreview(P.scrubTime, {
        left: (gesture.clientWidth - preview.offsetWidth) / 2,
        bottom: (gesture.clientHeight - preview.offsetHeight) / 2,
        delta: formatDelta(P.scrubTime - touch.from),
      });
      view.tickTime();
      view.draw();
    };
    const endSeek = (commit) => {
      hidePreview();
      if (commit && P.scrubTime !== null) P.seek(P.scrubTime);
      P.scrubTime = null;
      view.tickTime();
      view.draw();
      showChrome(true);
    };

    const startLevel = (kind) => {
      touch.kind = 'level';
      touch.level = kind;
      touch.from = P[kind];
      showLevel(kind);
    };
    const updateLevel = (dy) => {
      // 满高对应完整范围，从起手值算累计位移，来回拖不会累积误差
      P[touch.level] = M.clamp(touch.from - dy / touch.rect.height, LEVELS[touch.level].min, 1);
      showLevel(touch.level);
      applyPicture();
    };

    const startBoost = () => {
      touch.kind = 'boost';
      touch.speedBefore = P.speed;
      // 已经比 2 倍快就不降速
      P.speed = Math.max(2, P.speed);
      emit();
      boostEl.querySelector('.num').textContent = `${P.speed.toFixed(1)}x 倍速中`;
      boostEl.classList.add('show');
      M.haptic('lift');
    };
    const endBoost = (speedBefore) => {
      P.speed = speedBefore;
      emit();
      boostEl.classList.remove('show');
    };

    /** 结束当前单指序列；commit 为 false 时（第二根手指按下、指针被取消）不提交进度 */
    const finishTouch = (commit) => {
      const finished = touch;
      touch = null;
      clearTimeout(finished.timer);
      if (finished.kind === 'seek') endSeek(commit);
      if (finished.kind === 'level') levelEl.classList.remove('show');
      if (finished.kind === 'boost') endBoost(finished.speedBefore);
      return finished;
    };

    // ---- 全屏双指缩放：0.5–5 倍，以双指中点为锚点，可同时平移；触控板捏合（Ctrl + 滚轮）也能用 ----
    const pointers = new Map();
    let pinch = null;
    const localPoint = (clientX, clientY, rect) => {
      const unit = rect.width / gesture.clientWidth;
      return { x: (clientX - rect.left) / unit - gesture.clientWidth / 2, y: (clientY - rect.top) / unit - gesture.clientHeight / 2 };
    };
    const currentZoom = () => P.zoom || { scale: SCALE_FACTORS[P.scaleMode], x: 0, y: 0 };
    /** 从 base 缩放到 nextScale，anchor 点在画面上不动，再平移 pan；平移量夹在画面不露边的范围内 */
    const zoomAround = (base, nextScale, anchor, pan) => {
      const scale = M.clamp(nextScale, GESTURE.zoomMin, GESTURE.zoomMax);
      const ratio = scale / base.scale;
      const maxX = Math.max(0, ((scale - 1) * gesture.clientWidth) / 2);
      const maxY = Math.max(0, ((scale - 1) * gesture.clientHeight) / 2);
      P.zoom = {
        scale,
        x: M.clamp((base.x - anchor.x) * ratio + anchor.x + pan.x, -maxX, maxX),
        y: M.clamp((base.y - anchor.y) * ratio + anchor.y + pan.y, -maxY, maxY),
      };
      applyPicture();
      view.toast(`${scale.toFixed(1)}x`);
    };
    const pinchState = () => {
      const [a, b] = [...pointers.values()];
      return { distance: Math.hypot(a.x - b.x, a.y - b.y), center: { x: (a.x + b.x) / 2, y: (a.y + b.y) / 2 } };
    };
    const startPinch = () => {
      const rect = gesture.getBoundingClientRect();
      const { distance, center } = pinchState();
      pinch = { rect, unit: rect.width / gesture.clientWidth, distance, center, base: { ...currentZoom() } };
    };
    const updatePinch = () => {
      const { distance, center } = pinchState();
      const anchor = localPoint(pinch.center.x, pinch.center.y, pinch.rect);
      const pan = { x: (center.x - pinch.center.x) / pinch.unit, y: (center.y - pinch.center.y) / pinch.unit };
      zoomAround(pinch.base, (pinch.base.scale * distance) / Math.max(1, pinch.distance), anchor, pan);
    };
    if (mode !== 'inline') {
      gesture.addEventListener('wheel', (event) => {
        if (!event.ctrlKey) return;
        event.preventDefault();
        const base = currentZoom();
        const anchor = localPoint(event.clientX, event.clientY, gesture.getBoundingClientRect());
        // 触控板捏合的事件很小、按比例跟手；鼠标滚轮一格可达 100，限一下免得一格就放大近 3 倍
        zoomAround(base, base.scale * Math.exp(-M.clamp(event.deltaY, -50, 50) * 0.01), anchor, { x: 0, y: 0 });
      }, { passive: false });
    }

    gesture.addEventListener('pointerdown', (event) => {
      if (event.button !== 0 || AW.Nav.isEdgePoint(event)) return;
      event.stopPropagation();
      try { gesture.setPointerCapture(event.pointerId); } catch (error) { /* 指针已结束 */ }
      pointers.set(event.pointerId, { x: event.clientX, y: event.clientY });
      if (pointers.size === 2) {
        if (touch) finishTouch(false);
        if (mode !== 'inline') startPinch();
        return;
      }
      if (pointers.size > 2) return;
      const rect = gesture.getBoundingClientRect();
      const unit = rect.width / gesture.clientWidth;
      const x = (event.clientX - rect.left) / unit;
      const y = (event.clientY - rect.top) / unit;
      const guard = GESTURE.edgeGuard;
      const guarded = x < guard || y < guard || x > gesture.clientWidth - guard || y > gesture.clientHeight - guard;
      touch = { id: event.pointerId, x0: event.clientX, y0: event.clientY, rect, unit, kind: 'pending', guarded, leftHalf: x < gesture.clientWidth / 2 };
      if (!guarded) {
        touch.timer = setTimeout(() => {
          if (touch && touch.kind === 'pending' && P.playing && !container.classList.contains('masked')) startBoost();
        }, GESTURE.longPressMs);
      }
    });
    gesture.addEventListener('pointermove', (event) => {
      if (!pointers.has(event.pointerId)) return;
      pointers.set(event.pointerId, { x: event.clientX, y: event.clientY });
      if (pinch) { if (pointers.size >= 2) updatePinch(); return; }
      if (!touch || event.pointerId !== touch.id) return;
      const dx = event.clientX - touch.x0;
      const dy = event.clientY - touch.y0;
      if (touch.kind === 'pending') {
        const ax = Math.abs(dx) / touch.unit;
        const ay = Math.abs(dy) / touch.unit;
        if (ax < GESTURE.slop && ay < GESTURE.slop) return;
        clearTimeout(touch.timer);
        // 方向要明确：一个轴的位移至少是另一个的 1.5 倍，斜着拖不触发
        if (touch.guarded) touch.kind = 'rejected';
        else if (ax >= ay * 1.5) startSeek();
        else if (ay >= ax * 1.5) startLevel(touch.leftHalf ? 'brightness' : 'volume');
        else touch.kind = 'rejected';
      }
      if (touch.kind === 'seek') updateSeek(dx);
      if (touch.kind === 'level') updateLevel(dy);
    });
    const onRelease = (event) => {
      if (!pointers.has(event.pointerId)) return;
      pointers.delete(event.pointerId);
      if (pinch) { if (pointers.size < 2) pinch = null; return; }
      if (!touch || event.pointerId !== touch.id) return;
      const finished = finishTouch(event.type === 'pointerup');
      if (finished.kind === 'pending' && event.type === 'pointerup') handleTap(event.clientX, event.clientY, finished.rect);
    };
    gesture.addEventListener('pointerup', onRelease);
    gesture.addEventListener('pointercancel', onRelease);

    // ---- 进度条：跟手拖动，按下时变粗，拖动时显示缩略图和目标时间 ----
    const progress = q('.pl-progress');
    const knobSpring = new M.Spring({ value: 0, ...M.SPRINGS.control, precision: 0.005, onUpdate: (value) => container.style.setProperty('--scrub', value.toFixed(3)) });
    progress.addEventListener('pointerdown', (event) => {
      if (event.button !== 0) return;
      event.stopPropagation();
      progress.setPointerCapture(event.pointerId);
      knobSpring.to(1);
      clearTimeout(hideTimer);
      const track = q('.pl-track');
      const seekTo = (clientX) => {
        const rect = track.getBoundingClientRect();
        const fraction = M.clamp((clientX - rect.left) / rect.width, 0, 1);
        P.scrubTime = fraction * P.duration;
        if (AW.S.seekThumbnail) {
          const box = container.getBoundingClientRect();
          const scale = AW.Device.scale;
          const width = preview.offsetWidth;
          const left = AW.S.seekPreviewPosition === 'follow'
            ? M.clamp((clientX - box.left) / scale - width / 2, 8, box.width / scale - width - 8)
            : (box.width / scale - width) / 2;
          showPreview(P.scrubTime, { left, delta: formatDelta(P.scrubTime - P.time) });
        }
        view.tickTime();
        view.draw();
      };
      seekTo(event.clientX);
      const onMove = (moveEvent) => seekTo(moveEvent.clientX);
      const onUp = () => {
        progress.removeEventListener('pointermove', onMove);
        progress.removeEventListener('pointerup', onUp);
        progress.removeEventListener('pointercancel', onUp);
        knobSpring.to(0);
        hidePreview();
        P.seek(P.scrubTime);
        P.scrubTime = null;
        showChrome(true);
      };
      progress.addEventListener('pointermove', onMove);
      progress.addEventListener('pointerup', onUp);
      progress.addEventListener('pointercancel', onUp);
    });

    // ---- 控件按钮 ----
    container.addEventListener('pointerdown', (event) => {
      const button = event.target.closest('.pl-btn');
      if (button) { event.stopPropagation(); button.classList.add('is-pressed'); }
    });
    container.addEventListener('pointerup', () => container.querySelectorAll('.pl-btn.is-pressed').forEach((button) => button.classList.remove('is-pressed')));
    container.addEventListener('click', (event) => {
      const button = event.target.closest('[data-pl]');
      if (!button) return;
      event.stopPropagation();
      poke();
      const kind = button.dataset.pl;
      const handlers = {
        back: () => (mode === 'inline' ? AW.Nav.back() : P.exitFullscreen()),
        play: () => P.toggle(),
        start: () => {
          const box = container.getBoundingClientRect();
          const bounds = button.getBoundingClientRect();
          start({ x: bounds.left + bounds.width / 2 - box.left, y: bounds.top + bounds.height / 2 - box.top });
        },
        retry: () => P.retry(),
        prev: () => P.step(-1),
        next: () => P.step(1),
        speed: () => AW.UI.menu(button, SPEEDS.map((speed) => ({ label: `${speed}x`, checked: speed === P.speed, handler: () => P.setSpeed(speed) })), { title: '播放倍速', dark: true }),
        quality: () => openQualityMenu(button),
        end: () => P.cycleEnd(),
        ab: () => openAbMenu(button),
        scale: () => P.cycleScale(),
        rotate: () => P.enterFullscreen(P.fullscreen === 'land' ? 'port' : 'land'),
        // 竖屏视频进竖屏全屏，横屏视频进横屏全屏；之后可以用旋转按钮换
        fullscreen: () => (mode === 'inline' ? P.enterFullscreen(P.isPortrait() ? 'port' : 'land') : P.exitFullscreen()),
      };
      handlers[kind] && handlers[kind]();
    });

    P.views.add(view);
    view.update();
    if (P.playing) showChrome(true);
    ensureClock();
    return view;
  };

  // ---------------- 全屏 ----------------
  let fullscreenLayer = null;
  let fullscreenView = null;
  let fadeSpring = null;

  /** 进入全屏：横屏时整台设备框转过去，画面层反向转正；竖屏全屏只是铺满 */
  P.enterFullscreen = (orientation) => {
    const screen = document.getElementById('screen');
    const overlays = document.getElementById('overlays');
    AW.UI.closeAll();
    if (!fullscreenLayer) {
      const layerEl = document.createElement('div');
      fullscreenLayer = layerEl;
      layerEl.className = 'fs-layer';
      screen.insertBefore(layerEl, overlays);
      // 退出时 fullscreenLayer 会先被清空，淡出动画要拿住自己的那一层
      fadeSpring = new M.Spring({ value: 0, ...M.SPRINGS.fade, precision: 0.004, onUpdate: (value) => { layerEl.style.opacity = value.toFixed(3); } });
      fadeSpring.allowInReducedMotion = true;
      fadeSpring.to(1);
    }
    if (fullscreenView) fullscreenView.destroy();
    P.fullscreen = orientation;
    fullscreenLayer.className = `fs-layer ${orientation}`;
    const host = document.createElement('div');
    host.className = 'fs-host';
    fullscreenLayer.replaceChildren(host);
    fullscreenView = P.mountView(host, orientation);
    const landscape = orientation === 'land';
    screen.classList.add('immersive');
    screen.classList.toggle('landscape', landscape);
    overlays.classList.toggle('landscape', landscape);
    AW.Device.rotate(landscape ? -90 : 0);
    AW.Nav.updateChrome();
  };

  P.exitFullscreen = (instant = false) => {
    if (!P.fullscreen) return;
    const screen = document.getElementById('screen');
    const overlays = document.getElementById('overlays');
    P.fullscreen = null;
    P.zoom = null;
    screen.classList.remove('immersive', 'landscape');
    overlays.classList.remove('landscape');
    AW.Device.rotate(0);
    if (instant) AW.Device.rotation.jump(0);
    const layerEl = fullscreenLayer;
    const viewEl = fullscreenView;
    fullscreenLayer = null;
    fullscreenView = null;
    const done = () => { viewEl && viewEl.destroy(); layerEl && layerEl.remove(); };
    if (instant || !fadeSpring) done();
    else fadeSpring.to(0, { onRest: done });
  };
})();
