/* 「界面风格」切换：两套风格是两份原型，叠在同一个网页里。先打开的那份是宿主，另一份装在铺满窗口的 iframe 里（客人）。
   切换时先用启动画面盖住，把此刻的状态交给另一份，它在启动画面底下恢复到同一页，再揭开。两份都一直开着，来回切不用重新加载。
   交接的是设置（AW.S）、运行时状态（AW.R）、数据（AW.D）和页面栈，所以这四样的结构和页面名两份原型必须相同。
   本文件在 prototype 和 prototype-apple 里内容一样，改动时两份一起改。要在 core.js 之后、其他脚本之前加载。 */
(() => {
  const AW = window.AW;
  const GUEST_NAME = 'awara-style-guest';
  const RELOAD_KEY = 'awara-style-shown';
  const OTHER_PAGE = location.pathname.includes('/prototype-apple/') ? '../prototype/index.html' : '../prototype-apple/index.html';
  const isGuest = window.parent !== window && window.name === GUEST_NAME;

  // 启动画面从盖严到揭开至少停这么久：太短只是闪一下，看不出是什么；太长像应用重启了
  const HOLD_MS = 400;
  // 字体和图标没到齐之前不揭开，免得图标缺一截；断网时最多等这么久
  const FONT_WAIT_MS = 1500;
  // 翻页请求里存的是计时器编号，换了文档就没有意义，不带过去
  const TRANSIENT_KEYS = new Set(['paging', 'commentPaging']);

  const { body } = document;
  const panel = document.getElementById('panel');
  const stage = document.querySelector('.stage');
  const ownTitle = document.title;
  let frame = null; // 只有宿主有：装着另一套风格的 iframe
  let frameReady = null;
  let markFrameReady = null;

  if (isGuest) body.classList.add('style-idle');
  else {
    // 换到另一套风格后刷新网页：打开的仍是宿主这份，转到刚才显示的那一份去
    const shownOther = sessionStorage.getItem(RELOAD_KEY);
    sessionStorage.removeItem(RELOAD_KEY);
    if (shownOther && performance.getEntriesByType('navigation')[0].type === 'reload') location.replace(OTHER_PAGE);
  }

  const encode = (key, value) => {
    if (TRANSIENT_KEYS.has(key)) return undefined;
    return value instanceof Set ? { $set: [...value] } : value;
  };
  const decode = (key, value) => (value && value.$set ? new Set(value.$set) : value);

  // 直接双击打开文件时，两份原型互相读不到对方的页面，只能发消息；目标来源也写不了具体地址
  const peer = () => (isGuest ? window.parent : frame && frame.contentWindow);
  const send = (type, detail = {}) => peer().postMessage({ type, ...detail }, '*');

  const wait = (ms) => new Promise((resolve) => { setTimeout(resolve, ms); });

  /** 接过对方的状态，在启动画面底下恢复到同一页，再揭开 */
  const takeOver = async ({ settings, runtime, data, nav, panelScroll }, { splashColor, coveredAt }) => {
    AW.setS(settings, { instant: true });
    Object.assign(AW.R, runtime);
    Object.assign(AW.D, data);
    AW.Nav.restore(nav);
    AW.Panel.render();
    panel.scrollTop = panelScroll;
    AW.Boot.coverFrom(splashColor);
    if (isGuest) {
      body.classList.remove('style-idle');
      send('shown');
    } else {
      stage.inert = panel.inert = false;
      frame.style.visibility = 'hidden';
      document.title = ownTitle;
      sessionStorage.removeItem(RELOAD_KEY);
      frame.blur();
      window.focus();
      send('idle');
    }
    await Promise.all([Promise.race([document.fonts.ready, wait(FONT_WAIT_MS)]), wait(coveredAt + HOLD_MS - Date.now())]);
    AW.Boot.uncover();
  };

  const handlers = {
    // 客人 → 宿主
    ready: ({ title }) => { frame.dataset.title = title; markFrameReady(); },
    shown: () => {
      stage.inert = panel.inert = true;
      document.title = frame.dataset.title;
      sessionStorage.setItem(RELOAD_KEY, '1');
      frame.focus();
      AW.Boot.cancel();
    },
    reload: () => location.reload(),
    // 宿主 → 客人
    idle: () => {
      body.classList.add('style-idle');
      AW.Boot.cancel();
    },
    // 两个方向都有
    take: ({ state, ...cover }) => takeOver(JSON.parse(state, decode), cover),
  };
  window.addEventListener('message', (event) => {
    if (peer() && event.source === peer()) handlers[event.data.type](event.data);
  });

  AW.Handoff = {
    /** 所有脚本就绪后调用：宿主照常启动应用；客人不启动，隐身等着接班 */
    start() {
      if (isGuest) send('ready', { title: ownTitle });
      else AW.Boot.start();
    },
    /**
     * 提前把另一套风格载进来，点切换时就不用等。打开带「界面风格」的设置页时调用，重复调用没有影响。
     * @returns {Promise<void>} 另一套风格就绪；客人的对方就是宿主，本来就开着
     */
    async prepare() {
      if (!isGuest && !frame) {
        frame = Object.assign(document.createElement('iframe'), { className: 'style-frame', name: GUEST_NAME, src: OTHER_PAGE, title: '另一套界面风格' });
        frame.style.visibility = 'hidden';
        frameReady = new Promise((resolve) => { markFrameReady = resolve; });
        body.append(frame);
      }
      await frameReady;
    },
    /** 换到另一套风格：启动画面盖严后再交接，对方没载完时就停在启动画面上等 */
    async switchStyle() {
      const splashColor = await AW.Boot.cover();
      const coveredAt = Date.now();
      await AW.Handoff.prepare();
      if (frame) frame.style.visibility = '';
      const state = { settings: AW.S, runtime: AW.R, data: AW.D, nav: AW.Nav.snapshot(), panelScroll: panel.scrollTop };
      send('take', { state: JSON.stringify(state, encode), splashColor, coveredAt });
    },
    /** 重新加载整个网页；在 iframe 里时由宿主来做，否则只会重载 iframe 自己 */
    reload() {
      if (isGuest) send('reload');
      else location.reload();
    },
  };
})();
