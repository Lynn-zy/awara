/* 原型骨架：状态、主题、页面栈、预测性返回、菜单、抽屉、弹窗、Snackbar 与共用组件。 */
'use strict';

const $ = (selector, root = document) => root.querySelector(selector);
const $$ = (selector, root = document) => [...root.querySelectorAll(selector)];
const el = (html) => {
  const template = document.createElement('template');
  template.innerHTML = html.trim();
  return template.content.firstElementChild;
};
const esc = (value) => String(value ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const ic = (name, cls = '') => `<span class="ms ${cls}">${name}</span>`;
const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
const clamp = (v, min, max) => Math.min(max, Math.max(min, v));
const SPINNER = '<svg class="spinner" viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/></svg>';

/* ---------- 全局状态（存在 localStorage，刷新后保留） ---------- */
const DEFAULT_STATE = {
  theme: 'system', wallpaper: false, layout: 'grid', workMode: false, commentImg: true,
  autoPlay: true, rememberPos: true, doubleTapSeek: true, sensorRotate: true, seekThumb: true, seekPos: 'follow',
  minimalProgress: true, downloadPlayer: 'internal', expandedBuffer: false, multiCdnPlay: false,
  autoResume: true, autoRetry: true, multiCdnDl: false, cdnDebug: false, autoUpdate: true,
  fontScale: 1, account: 'ok', eula: false, cacheSize: '1.3 GB', historyKeep: '90 天',
  hasUpdate: false, failNext: false, browse: 'paged',
};
const S = Object.assign({}, DEFAULT_STATE, JSON.parse(localStorage.getItem('awara-proto-v1') || '{}'));
const stateListeners = new Set();
const loggedIn = () => S.account !== 'none';
const setState = (patch) => {
  Object.assign(S, patch);
  localStorage.setItem('awara-proto-v1', JSON.stringify(S));
  applyTheme('theme' in patch || 'wallpaper' in patch);
  stateListeners.forEach((fn) => fn(patch));
};
const onState = (fn) => { stateListeners.add(fn); return () => stateListeners.delete(fn); };

const systemDark = matchMedia('(prefers-color-scheme: dark)');
const isDark = () => S.theme === 'dark' || (S.theme === 'system' && systemDark.matches);
const applyTheme = (animate) => {
  const app = $('#screen');
  const run = () => {
    app.classList.toggle('dark', isDark());
    app.classList.toggle('light', !isDark());
    app.classList.toggle('wall', S.wallpaper);
    app.classList.toggle('work', S.workMode);
    app.style.setProperty('--k', S.fontScale);
    document.body.classList.toggle('host-light', !isDark());
  };
  if (animate && document.startViewTransition) document.startViewTransition(run);
  else run();
};
systemDark.addEventListener('change', () => applyTheme(true));

/* 设备在小窗口里会整体缩放，拖动距离要除以这个比例 */
let DEV_SCALE = 1;
const fitDevice = () => {
  const device = $('#device');
  const stage = $('#stage');
  if (innerWidth <= 760) { device.style.transform = ''; DEV_SCALE = 1; return; }
  const landscape = device.classList.contains('landscape');
  const w = landscape ? 844 : 390;
  const h = landscape ? 390 : 844;
  DEV_SCALE = Math.min(1, (stage.clientHeight - 48) / h, (stage.clientWidth - 48) / w);
  device.style.transform = DEV_SCALE < 1 ? `scale(${DEV_SCALE})` : '';
};
addEventListener('resize', fitDevice);

/* 把屏幕上的指针坐标换算成设备内坐标 */
const toLocal = (clientX, clientY) => {
  const rect = $('#screen').getBoundingClientRect();
  return { x: (clientX - rect.left) / DEV_SCALE, y: (clientY - rect.top) / DEV_SCALE, w: rect.width / DEV_SCALE, h: rect.height / DEV_SCALE };
};

/* ---------- 水波纹 ---------- */
document.addEventListener('pointerdown', (event) => {
  const target = event.target.closest('.rp');
  if (!target || target.disabled || event.button > 0) return;
  const rect = target.getBoundingClientRect();
  const scale = rect.width / (target.offsetWidth || 1) || 1;
  const size = Math.hypot(target.offsetWidth, target.offsetHeight) * 2;
  const ripple = document.createElement('span');
  ripple.className = 'ripple';
  const x = (event.clientX - rect.left) / scale;
  const y = (event.clientY - rect.top) / scale;
  ripple.style.cssText = `width:${size}px;height:${size}px;left:${x - size / 2}px;top:${y - size / 2}px`;
  target.appendChild(ripple);
  const release = () => {
    ripple.classList.add('out');
    setTimeout(() => ripple.remove(), 500);
    removeEventListener('pointerup', release);
    removeEventListener('pointercancel', release);
  };
  addEventListener('pointerup', release);
  addEventListener('pointercancel', release);
});

/* ---------- 系统栏 ---------- */
const updateClock = () => {
  const now = new Date();
  $('#clock').textContent = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
};
const updateSystemBars = () => {
  const top = Nav.top();
  const bar = top?.bar?.() ?? 'auto';
  $('.statusbar').classList.toggle('on-dark', bar === 'dark');
  $('.statusbar').classList.toggle('hidden', bar === 'hidden');
  $('.gesture').classList.toggle('on-dark', bar === 'dark' || bar === 'hidden');
};

/* ---------- 页面栈与转场 ---------- */
const Screens = {};
const EASE_ENTER = 'cubic-bezier(.05,.7,.1,1)';
const EASE_STD = 'cubic-bezier(.2,0,0,1)';

const Nav = {
  stack: [],
  top() { return this.stack[this.stack.length - 1]; },
  below() { return this.stack[this.stack.length - 2]; },
  isRoot() { return this.stack.length === 1 && this.top()?.name === 'root'; },

  build(name, params) {
    const page = Screens[name](params || {});
    page.name = name;
    page.params = params || {};
    page.el.classList.add('page');
    page.el.appendChild(el('<div class="dimmer"></div>'));
    return page;
  },

  push(name, params, { animate = true } = {}) {
    if (!Screens[name]) return;
    Overlay.closeAll();
    const prev = this.top();
    const page = this.build(name, params);
    $('#pages').appendChild(page.el);
    this.stack.push(page);
    const duration = animate ? 450 : 0;
    page.el.animate([{ transform: 'translateX(100%)' }, { transform: 'translateX(0)' }], { duration, easing: EASE_ENTER });
    page.el.classList.add('pb-shadow');
    setTimeout(() => page.el.classList.remove('pb-shadow'), duration);
    if (prev) {
      prev.el.animate([{ transform: 'translateX(0)' }, { transform: 'translateX(-25%)' }], { duration, easing: EASE_ENTER });
      prev.el.style.transform = 'translateX(-25%)';
      $('.dimmer', prev.el).animate([{ opacity: 0 }, { opacity: 0.32 }], { duration, easing: EASE_ENTER });
      $('.dimmer', prev.el).style.opacity = 0.32;
      prev.onHide?.();
    }
    page.onShow?.();
    updateSystemBars();
    Snack.reposition();
  },

  /* 返回：先关浮层，再交给页面自己处理，最后出栈 */
  back() {
    if (Overlay.closeTop()) return true;
    const top = this.top();
    if (top?.onBack?.()) return true;
    if (this.stack.length <= 1) return false;
    this.pop();
    return true;
  },

  pop({ animated = true, fromGesture = null } = {}) {
    const top = this.stack.pop();
    const prev = this.top();
    top.onHide?.();
    const finish = () => { top.el.remove(); top.onDestroy?.(); };
    if (animated) {
      const duration = 320;
      const from = fromGesture?.from || 'translateX(0)';
      top.el.animate([{ transform: from, borderRadius: fromGesture ? '32px' : '0px' }, { transform: fromGesture ? `translateX(${fromGesture.dir > 0 ? '' : '-'}100%) scale(.9)` : 'translateX(100%)', borderRadius: fromGesture ? '32px' : '0px' }], { duration, easing: EASE_STD, fill: 'forwards' }).onfinish = finish;
      prev.el.animate([{ transform: prev.el.style.transform || 'translateX(-25%)' }, { transform: 'translateX(0)' }], { duration, easing: EASE_STD });
      $('.dimmer', prev.el).animate([{ opacity: $('.dimmer', prev.el).style.opacity || 0.32 }, { opacity: 0 }], { duration, easing: EASE_STD });
    } else finish();
    prev.el.style.transform = '';
    $('.dimmer', prev.el).style.opacity = 0;
    prev.onShow?.();
    updateSystemBars();
    Snack.reposition();
  },

  /* 替换整个页面栈，用于启动流程 */
  reset(name, params, { fade = true } = {}) {
    Overlay.closeAll();
    const old = this.stack.splice(0);
    const page = this.build(name, params);
    $('#pages').appendChild(page.el);
    this.stack.push(page);
    if (fade) page.el.animate([{ opacity: 0, transform: 'scale(.96)' }, { opacity: 1, transform: 'none' }], { duration: 420, easing: EASE_ENTER });
    old.forEach((p) => { p.onHide?.(); p.el.remove(); p.onDestroy?.(); });
    page.onShow?.();
    updateSystemBars();
  },
};

/* 预测性返回：从屏幕左右边缘拖动，页面缩小并露出下一层 */
const setupPredictiveBack = () => {
  const screen = $('#screen');
  screen.addEventListener('pointerdown', (event) => {
    if (Nav.stack.length < 2 || Overlay.any() || event.button > 0) return;
    const start = toLocal(event.clientX, event.clientY);
    const edge = start.x < 20 ? 1 : start.x > start.w - 20 ? -1 : 0;
    if (!edge || $('#device').classList.contains('landscape')) return;
    event.preventDefault();
    const top = Nav.top();
    const prev = Nav.below();
    let progress = 0;
    screen.setPointerCapture(event.pointerId);
    const move = (e) => {
      const p = toLocal(e.clientX, e.clientY);
      progress = clamp(((p.x - start.x) * edge) / (start.w * 0.55), 0, 1);
      const eased = 1 - Math.pow(1 - progress, 2);
      top.el.style.transform = `translateX(${edge * eased * 28}px) scale(${1 - eased * 0.1})`;
      top.el.style.borderRadius = `${eased * 32}px`;
      top.el.style.boxShadow = `0 0 ${eased * 40}px rgba(0,0,0,${eased * 0.5})`;
      prev.el.style.transform = `translateX(${-25 + eased * 12}%)`;
      $('.dimmer', prev.el).style.opacity = 0.32 * (1 - eased * 0.6);
    };
    const up = () => {
      screen.removeEventListener('pointermove', move);
      screen.removeEventListener('pointerup', up);
      screen.removeEventListener('pointercancel', up);
      const fromTransform = top.el.style.transform;
      top.el.style.borderRadius = ''; top.el.style.boxShadow = '';
      if (progress > 0.3) {
        top.el.style.transform = '';
        Overlay.closeAll();
        Nav.pop({ fromGesture: { from: fromTransform, dir: edge } });
      } else {
        top.el.animate([{ transform: fromTransform }, { transform: 'none' }], { duration: 250, easing: EASE_STD });
        top.el.style.transform = '';
        prev.el.style.transform = 'translateX(-25%)';
        $('.dimmer', prev.el).style.opacity = 0.32;
      }
    };
    screen.addEventListener('pointermove', move);
    screen.addEventListener('pointerup', up);
    screen.addEventListener('pointercancel', up);
  });
};

/* ---------- 浮层：菜单、抽屉、弹窗 ---------- */
const Overlay = {
  items: [],
  any() { return this.items.length > 0; },
  add(item) { this.items.push(item); },
  remove(item) { this.items = this.items.filter((i) => i !== item); },
  closeTop() {
    const item = this.items[this.items.length - 1];
    if (!item) return false;
    item.close();
    return true;
  },
  closeAll() { [...this.items].reverse().forEach((i) => i.close(true)); },
};
const host = () => $('#overlay');

/* 下拉菜单。items: { label, icon, checked, danger, divider, onClick } */
const openMenu = (anchor, items, { align = 'right' } = {}) => {
  const screenRect = $('#screen').getBoundingClientRect();
  const a = anchor.getBoundingClientRect();
  const scrim = el('<div class="scrim clear" style="z-index:89"></div>');
  const menu = el(`<div class="menu" role="menu">${items.map((it, i) => (it.divider ? '<div class="mdiv"></div>'
    : `<button class="mi rp ${it.danger ? 'danger' : ''} ${it.checked ? 'sel' : ''}" data-i="${i}" role="menuitem">${it.icon ? ic(it.icon) : ''}<span class="grow" style="text-align:left">${esc(it.label)}</span>${it.checked ? ic('check', 'ck') : ''}${it.trail ? `<span class="c-v t-bs">${esc(it.trail)}</span>` : ''}</button>`)).join('')}</div>`);
  host().append(scrim, menu);
  const local = {
    top: (a.bottom - screenRect.top) / DEV_SCALE + 2,
    left: (a.left - screenRect.left) / DEV_SCALE,
    right: (screenRect.right - a.right) / DEV_SCALE,
    h: screenRect.height / DEV_SCALE,
  };
  if (align === 'left') { menu.style.left = `${Math.max(8, local.left)}px`; menu.style.transformOrigin = 'top left'; }
  else { menu.style.right = `${Math.max(8, local.right)}px`; }
  const menuHeight = menu.offsetHeight;
  if (local.top + menuHeight > local.h - 24) {
    menu.style.top = `${Math.max(32, (a.top - screenRect.top) / DEV_SCALE - menuHeight - 2)}px`;
    menu.style.transformOrigin = align === 'left' ? 'bottom left' : 'bottom right';
  } else menu.style.top = `${local.top}px`;
  const item = {
    close() {
      Overlay.remove(item);
      scrim.remove();
      menu.classList.add('closing');
      setTimeout(() => menu.remove(), 150);
    },
  };
  Overlay.add(item);
  scrim.addEventListener('pointerdown', () => item.close());
  menu.addEventListener('click', (e) => {
    const btn = e.target.closest('[data-i]');
    if (!btn) return;
    const chosen = items[Number(btn.dataset.i)];
    setTimeout(() => { item.close(); chosen.onClick?.(); }, 90);
  });
  return item;
};

/* 底部抽屉：带拖动条和标题行，可以下拉关闭 */
const openSheet = ({ title, titleTrail = '', body = '', foot = '', onMount, onClose, cls = '' }) => {
  const scrim = el('<div class="scrim"></div>');
  const sheet = el(`<div class="sheet ${cls}" role="dialog" aria-label="${esc(title || '')}">
    <div class="handle"><i></i></div>
    ${title ? `<div class="sh-title"><div class="t-tl">${esc(title)}</div>${titleTrail}</div>` : ''}
    <div class="sh-body">${body}</div>${foot ? `<div class="sh-foot">${foot}</div>` : ''}</div>`);
  host().append(scrim, sheet);
  requestAnimationFrame(() => requestAnimationFrame(() => { scrim.classList.add('on'); sheet.classList.add('on'); }));
  const item = {
    el: sheet,
    close(instant) {
      Overlay.remove(item);
      scrim.classList.remove('on');
      sheet.style.transform = '';
      sheet.classList.add('closing');
      sheet.classList.remove('on');
      setTimeout(() => { scrim.remove(); sheet.remove(); }, instant ? 0 : 260);
      onClose?.();
    },
  };
  Overlay.add(item);
  scrim.addEventListener('click', () => item.close());
  /* 拖动关闭 */
  const handle = $('.handle', sheet);
  const dragZone = [handle, $('.sh-title', sheet)].filter(Boolean);
  dragZone.forEach((zone) => zone.addEventListener('pointerdown', (event) => {
    if (event.target.closest('button')) return;
    const startY = event.clientY;
    const startTime = performance.now();
    let dy = 0;
    zone.setPointerCapture(event.pointerId);
    sheet.style.transition = 'none';
    const move = (e) => { dy = Math.max(0, (e.clientY - startY) / DEV_SCALE); sheet.style.transform = `translateY(${dy}px)`; };
    const up = () => {
      zone.removeEventListener('pointermove', move);
      zone.removeEventListener('pointerup', up);
      sheet.style.transition = '';
      const velocity = dy / (performance.now() - startTime);
      if (dy > 110 || velocity > 0.6) item.close();
      else sheet.style.transform = '';
    };
    zone.addEventListener('pointermove', move);
    zone.addEventListener('pointerup', up);
  }));
  onMount?.(sheet, item);
  return item;
};

/* 标准 Material 3 对话框。actions: { label, danger, primary, onClick(close) → 返回 false 时不关闭 } */
const openDialog = ({ title, text = '', obj = '', body = '', actions = [], onMount, cls = '' }) => {
  const scrim = el('<div class="scrim" style="z-index:90"></div>');
  const dialog = el(`<div class="dlg ${cls}" role="alertdialog" aria-label="${esc(title)}">
    <div class="d-title">${esc(title)}</div>
    ${text ? `<div class="d-text">${text}</div>` : ''}${obj}${body ? `<div class="d-body">${body}</div>` : ''}
    <div class="d-act">${actions.map((a, i) => `<button class="btn text rp ${a.danger ? 'danger' : ''}" data-a="${i}" ${a.left ? 'style="margin-right:auto"' : ''} ${a.danger ? 'style="color:var(--error)"' : ''}>${esc(a.label)}</button>`).join('')}</div></div>`);
  host().append(scrim, dialog);
  requestAnimationFrame(() => requestAnimationFrame(() => { scrim.classList.add('on'); dialog.classList.add('on'); }));
  const item = {
    el: dialog,
    close(instant) {
      Overlay.remove(item);
      scrim.classList.remove('on');
      dialog.classList.add('closing');
      setTimeout(() => { scrim.remove(); dialog.remove(); }, instant ? 0 : 200);
    },
  };
  Overlay.add(item);
  scrim.addEventListener('click', () => item.close());
  dialog.addEventListener('click', (e) => {
    const btn = e.target.closest('[data-a]');
    if (!btn) return;
    const action = actions[Number(btn.dataset.a)];
    const result = action.onClick?.(item, dialog);
    if (result !== false) item.close();
  });
  onMount?.(dialog, item);
  return item;
};

/* 全屏对话框：多字段输入 */
const openFullDialog = ({ title, action, body, onAction, onMount }) => {
  const dialog = el(`<div class="fsd" role="dialog" aria-label="${esc(title)}">
    <div class="appbar">${`<button class="ib rp on-surface" data-close aria-label="关闭">${ic('close')}</button>`}<div class="title">${esc(title)}</div><button class="btn text rp" data-ok style="margin-right:4px">${esc(action)}</button></div>
    <div class="scroller">${body}</div></div>`);
  host().append(dialog);
  requestAnimationFrame(() => requestAnimationFrame(() => dialog.classList.add('on')));
  const item = {
    el: dialog,
    close(instant) {
      Overlay.remove(item);
      dialog.classList.add('closing');
      setTimeout(() => dialog.remove(), instant ? 0 : 260);
    },
  };
  Overlay.add(item);
  $('[data-close]', dialog).onclick = () => item.close();
  $('[data-ok]', dialog).onclick = () => { if (onAction?.(dialog, item) !== false) item.close(); };
  onMount?.(dialog, item);
  return item;
};

/* ---------- Snackbar ---------- */
const Snack = {
  current: null,
  timer: 0,
  show(message, { action, onAction, duration = 4000 } = {}) {
    this.hide(true);
    const node = el(`<div class="snack" role="status"><div class="msg">${esc(message)}</div>${action ? `<button class="act rp">${esc(action)}</button>` : ''}</div>`);
    host().appendChild(node);
    this.current = node;
    this.reposition();
    requestAnimationFrame(() => requestAnimationFrame(() => node.classList.add('on')));
    if (action) $('.act', node).onclick = () => { this.hide(); onAction?.(); };
    this.timer = setTimeout(() => this.hide(), duration);
    document.dispatchEvent(new CustomEvent('snack', { detail: true }));
  },
  hide(instant) {
    clearTimeout(this.timer);
    const node = this.current;
    if (!node) return;
    this.current = null;
    node.classList.remove('on');
    setTimeout(() => node.remove(), instant ? 0 : 300);
    document.dispatchEvent(new CustomEvent('snack', { detail: false }));
  },
  /* 有底部导航、评论输入栏或底部操作栏时，Snackbar 显示在它们上方 */
  reposition() {
    if (!this.current) return;
    const top = Nav.top();
    const screenRect = $('#screen').getBoundingClientRect();
    const onScreen = (b) => { const r = b.getBoundingClientRect(); return b.offsetParent && r.left >= screenRect.left - 1 && r.right <= screenRect.right + 1; };
    const bars = top ? $$('.cbar, .bottombar', top.el).filter(onScreen) : [];
    const barHeight = Math.max(0, ...bars.map((b) => b.offsetHeight));
    this.current.classList.toggle('with-nav', Nav.isRoot());
    this.current.style.bottom = !Nav.isRoot() && barHeight ? `${barHeight + 8}px` : '';
  },
};
const snack = (message, options) => Snack.show(message, options);

/* ---------- 共用组件 ---------- */
const avatar = (authorId, size = 's20') => {
  const a = authorById(authorId);
  return `<span class="av ${size}" style="${avatarStyle(a.seed)}">${esc(a.name[0])}</span>`;
};
const authorName = (authorId) => esc(authorById(authorId).name);

const coverHtml = (v, { strip = true } = {}) => `<div class="cover">${artHtml(v.seed)}${v.priv ? '<span class="priv">私享</span>' : ''}
  ${strip ? `<div class="strip"><span class="lk">${ic('favorite', 'fill')}${fmtCount(v.likes)} · ${esc(v.time)}</span><span class="dur">${fmtDur(v.dur)}</span></div>` : `<span class="dur" style="position:absolute;right:6px;bottom:6px">${fmtDur(v.dur)}</span>`}
  ${v.progress != null ? `<i class="prog" style="width:${Math.round(v.progress * 100)}%"></i>` : ''}</div>`;

const videoCard = (v) => `<div class="card rp ${v.progress != null ? 'seen' : ''}" role="button" tabindex="0" data-go="video" data-id="${v.id}">
  ${coverHtml(v)}<div class="tt">${esc(v.title)}</div>
  <div class="who">${avatar(v.authorId)}<span>${authorName(v.authorId)}</span></div></div>`;

const videoRow = (v, { meta2 } = {}) => `<div class="row rp ${v.progress != null ? 'seen' : ''}" role="button" tabindex="0" data-go="video" data-id="${v.id}">
  ${coverHtml(v, { strip: false })}
  <div class="side"><div class="rt">${esc(v.title)}</div>
  <div class="meta">${avatar(v.authorId)}<span class="clamp1">${authorName(v.authorId)}</span></div>
  <div class="meta2">${meta2 ?? `${ic('favorite', 'fill')}${fmtCount(v.likes)} · ${esc(v.time)}`}</div></div></div>`;

const imageTile = (img) => `<div class="tile rp" role="button" tabindex="0" data-go="image" data-id="${img.id}">
  <div class="img cover" style="aspect-ratio:${img.ratio}">${artHtml(img.seed)}${img.pages > 1 ? `<span class="pages">${ic('photo_library')}${img.pages}</span>` : ''}</div>
  <div class="tt">${esc(img.title)}</div><div class="who">${avatar(img.authorId)}<span>${authorName(img.authorId)}</span></div></div>`;

/* 按布局设置渲染作品列表，divider 是插在第几项之前的「上次看到这里」 */
const videoListHtml = (videos, { divider = -1, dividerText = '' } = {}) => {
  const line = `<div class="lastseen" role="separator">上次看到这里 · ${esc(dividerText)}</div>`;
  if (S.layout === 'list') {
    return `<div class="rows">${videos.map((v, i) => (i === divider ? line : '') + videoRow(v)).join('')}</div>`;
  }
  return `<div class="grid">${videos.map((v, i) => (i === divider ? line : '') + videoCard(v)).join('')}</div>`;
};

const masonryHtml = (images) => {
  const cols = [[], []];
  const heights = [0, 0];
  images.forEach((img) => {
    const col = heights[0] <= heights[1] ? 0 : 1;
    cols[col].push(img);
    heights[col] += 1 / img.ratio + 0.35;
  });
  return `<div class="masonry">${cols.map((c) => `<div class="col">${c.map(imageTile).join('')}</div>`).join('')}</div>`;
};

const skeletonHtml = (kind = S.layout) => {
  if (kind === 'list') {
    return `<div class="rows">${Array.from({ length: 7 }, () => `<div class="row"><div class="sk" style="width:140px;height:102px;border-radius:8px;flex:none"></div><div class="side"><div class="sk" style="height:14px;width:92%"></div><div class="sk" style="height:14px;width:60%;margin-top:8px"></div><div class="sk" style="height:12px;width:40%;margin-top:14px"></div></div></div>`).join('')}</div>`;
  }
  if (kind === 'masonry') {
    return `<div class="masonry">${[0, 1].map((c) => `<div class="col">${[1.33, 0.8, 1.1].map((r, i) => `<div class="skcard"><div class="sk" style="aspect-ratio:${c ? 1 / r : r};border-radius:0"></div><div style="padding:8px 10px 10px"><div class="sk" style="height:12px;width:80%"></div></div></div>`).join('')}</div>`).join('')}</div>`;
  }
  return `<div class="grid">${Array.from({ length: 8 }, () => `<div class="skcard"><div class="sk cv"></div><div style="padding:10px"><div class="sk" style="height:12px;width:92%"></div><div class="sk" style="height:12px;width:56%;margin-top:6px"></div><div style="display:flex;gap:6px;margin-top:10px;align-items:center"><div class="sk" style="width:20px;height:20px;border-radius:10px"></div><div class="sk" style="height:10px;width:50%"></div></div></div></div>`).join('')}</div>`;
};

const emptyHtml = (icon, text, action = '') => `<div class="empty fade-in">${ic(icon)}<div class="t-bm">${esc(text)}</div>${action}</div>`;
const errorHtml = (reason) => `<div class="empty fade-in">${ic('cloud_off')}<div class="t-tm" style="color:var(--on-surface)">加载失败</div><div class="t-bm">${esc(reason)}</div><button class="btn tonal rp" data-retry>${ic('refresh')}重试</button></div>`;

/* 二级页面顶栏：返回、标题、最多两个操作 */
const appbar = (title, actions = '', { back = true } = {}) => `<div class="appbar">${back ? `<button class="ib rp on-surface" data-back aria-label="返回">${ic('arrow_back')}</button>` : ''}<div class="title">${esc(title)}</div>${actions}</div>`;

/* 顶栏随内容滚动变色 */
const liftOnScroll = (scroller, bar) => {
  scroller.addEventListener('scroll', () => bar.classList.toggle('lifted', scroller.scrollTop > 2), { passive: true });
};

/* 标签指示条跟随选中项 */
const moveIndicator = (tabs) => {
  const on = $('.on', tabs);
  const ind = $('.ind', tabs);
  if (!on || !ind) return;
  const label = $('.lb', on) || on;
  const left = on.offsetLeft + (label === on ? 0 : label.offsetLeft);
  ind.style.left = `${left}px`;
  ind.style.width = `${label.offsetWidth}px`;
};

/* 开关、单选、复选的公共点击行为 */
const toggleSwitch = (node) => { node.classList.toggle('on'); node.setAttribute('aria-checked', node.classList.contains('on')); return node.classList.contains('on'); };

/* 长按（触摸 500ms 或右键）*/
const onLongPress = (root, selector, handler) => {
  let timer = 0;
  root.addEventListener('pointerdown', (e) => {
    const target = e.target.closest(selector);
    if (!target) return;
    timer = setTimeout(() => { target.dataset.longpressed = '1'; handler(target, e); }, 520);
  });
  ['pointerup', 'pointerleave', 'pointercancel', 'pointermove'].forEach((type) => root.addEventListener(type, (e) => {
    if (type === 'pointermove' && Math.abs(e.movementX) + Math.abs(e.movementY) < 3) return;
    clearTimeout(timer);
  }));
  root.addEventListener('contextmenu', (e) => {
    const target = e.target.closest(selector);
    if (!target) return;
    e.preventDefault();
    handler(target, e);
  });
  root.addEventListener('click', (e) => {
    const target = e.target.closest(selector);
    if (target?.dataset.longpressed) { e.stopPropagation(); e.preventDefault(); delete target.dataset.longpressed; }
  }, true);
};

/* 下拉刷新：在列表顶部继续往下拖 */
const pullToRefresh = (scroller, container, onRefresh) => {
  const indicator = el(`<div class="ptr">${SPINNER}</div>`);
  container.appendChild(indicator);
  const circle = $('circle', indicator);
  scroller.addEventListener('pointerdown', (event) => {
    if (scroller.scrollTop > 0 || event.button > 0 || indicator.classList.contains('spin')) return;
    if (event.target.closest('input, .seg, .chip')) return;
    const startY = event.clientY;
    let dy = 0;
    let active = false;
    const move = (e) => {
      dy = (e.clientY - startY) / DEV_SCALE;
      if (!active && dy > 8) { active = true; scroller.setPointerCapture(e.pointerId); scroller.classList.add('pulling'); }
      if (!active) return;
      const pull = Math.min(dy * 0.55, 120);
      indicator.style.transition = 'none';
      indicator.style.transform = `translateY(${pull - 40 + (Number(container.dataset.ptrOffset) || 0)}px) rotate(${pull * 3}deg)`;
      circle.style.strokeDasharray = `${Math.min(pull / 2, 44)} 80`;
      indicator.style.opacity = Math.min(1, pull / 60);
    };
    const up = () => {
      scroller.removeEventListener('pointermove', move);
      scroller.removeEventListener('pointerup', up);
      scroller.removeEventListener('pointercancel', up);
      indicator.style.transition = 'transform .3s var(--ease), opacity .2s';
      circle.style.strokeDasharray = '';
      if (active && dy * 0.55 > 70) {
        indicator.classList.add('spin');
        indicator.style.transform = `translateY(${30 + (Number(container.dataset.ptrOffset) || 0)}px)`;
        Promise.resolve(onRefresh()).then(() => {
          indicator.classList.remove('spin');
          indicator.style.transform = 'translateY(-60px) scale(.6)';
          indicator.style.opacity = 0;
        });
      } else {
        indicator.style.transform = 'translateY(-60px)';
        indicator.style.opacity = 0;
      }
      setTimeout(() => scroller.classList.remove('pulling'), 0);
    };
    scroller.addEventListener('pointermove', move);
    scroller.addEventListener('pointerup', up);
    scroller.addEventListener('pointercancel', up);
  });
  // 拖动结束后不要触发卡片点击
  scroller.addEventListener('click', (e) => { if (scroller.classList.contains('pulling')) { e.stopPropagation(); e.preventDefault(); } }, true);
};

/* 常用弹窗 */
const confirmDelete = ({ title, text, obj = '', label = '删除', onConfirm }) => openDialog({
  title, text, obj,
  actions: [{ label: '取消' }, { label, danger: true, onClick: () => onConfirm?.() }],
});

const objRow = (v, extra = '') => `<div class="d-obj">${coverHtml(v, { strip: false }).replace('class="cover"', 'class="cover"')}<div class="grow"><div class="t-ts clamp2">${esc(v.title)}</div><div class="t-bs c-v" style="margin-top:2px">${extra || authorName(v.authorId)}</div></div></div>`;

const openExternalLink = (url) => {
  const hostName = url.replace(/^https?:\/\//, '').split('/')[0];
  openDialog({
    title: '打开外部链接？',
    text: '这个链接不在 iwara.tv，会用浏览器打开。请确认地址可信再继续。',
    body: `<div class="mono t-bs" style="padding:12px;border-radius:8px;background:var(--sc-highest);word-break:break-all;color:var(--on-surface)">${esc(url)}</div>
      <button class="agree rp" data-trust style="margin-top:8px"><span class="cbw"><span class="cb">${ic('check')}</span></span><span class="t-bm">以后直接打开 ${esc(hostName)} 的链接</span></button>`,
    actions: [{ label: '取消' }, { label: '打开', onClick: () => snack(`已在浏览器打开 ${hostName}`) }],
    onMount: (dialog) => { $('[data-trust]', dialog).onclick = () => $('.cb', dialog).classList.toggle('on'); },
  });
};

const openUpdateDialog = () => openDialog({
  title: '发现新版本 1.7.0',
  text: '当前版本 1.6.0 · 安装包 18.6 MB',
  body: `<div class="t-bm" style="line-height:1.7;color:var(--on-surface)"><div class="t-ts" style="margin-bottom:4px">新功能</div>· 全新的界面：底部导航改为发现、订阅、库、我的<br>· 作品列表可以在双列卡片和单列列表之间切换<br>· 订阅页显示「上次看到这里」<br>· 搜索支持 tag: 和 date: 前缀<br><div class="t-ts" style="margin:12px 0 4px">修复</div>· 横屏播放时偶尔丢失进度条<br>· 下载任务在网络切换后卡在排队中<br>· 评论图片在深色模式下的边框颜色</div>`,
  actions: [
    { label: '不再提醒此版本', left: true, onClick: () => snack('1.7.0 不再提醒') },
    { label: '关闭' },
    { label: '下载更新', onClick: () => snack('正在浏览器中下载 1.7.0') },
  ],
  cls: 'update',
});

/* 关注按钮的统一切换 */
const followButton = (authorId, small = true) => {
  const following = FOLLOWING.includes(authorId);
  return `<button class="btn ${small ? 'small' : ''} ${following ? 'tonal' : 'filled'} rp" data-follow="${authorId}">${following ? '已关注' : `${ic('add')}关注`}</button>`;
};
document.addEventListener('click', (e) => {
  const btn = e.target.closest('[data-follow]');
  if (!btn || !$('#screen').contains(btn)) return;
  e.stopPropagation();
  if (!loggedIn()) { snack('登录后才能关注作者', { action: '登录', onAction: () => Nav.push('login') }); return; }
  const id = btn.dataset.follow;
  const index = FOLLOWING.indexOf(id);
  if (index >= 0) {
    FOLLOWING.splice(index, 1);
    snack(`已取消关注 ${authorById(id).name}`, { action: '撤销', onAction: () => { FOLLOWING.push(id); refreshFollowButtons(id); } });
  } else FOLLOWING.push(id);
  refreshFollowButtons(id);
}, true);
const refreshFollowButtons = (id) => {
  $$(`[data-follow="${id}"]`).forEach((btn) => {
    const following = FOLLOWING.includes(id);
    btn.classList.toggle('tonal', following);
    btn.classList.toggle('filled', !following);
    btn.innerHTML = following ? '已关注' : `${ic('add')}关注`;
  });
};

/* 全局点击：data-go 进入页面，data-back 返回 */
document.addEventListener('click', (e) => {
  if (!$('#screen').contains(e.target)) return;
  const back = e.target.closest('[data-back]');
  if (back) { Nav.back(); return; }
  const go = e.target.closest('[data-go]');
  if (go) Nav.push(go.dataset.go, { ...go.dataset });
});
document.addEventListener('keydown', (e) => {
  if (e.key === 'Escape' || (e.altKey && e.key === 'ArrowLeft')) { e.preventDefault(); Nav.back(); }
  if (e.key === 'Enter' && e.target.matches?.('[role="button"]')) e.target.click();
});
