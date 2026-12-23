/* 「界面风格」切换：带着此刻的状态打开另一套风格的原型，接着原来的页面继续用。
   交接的是设置（AW.S）、运行时状态（AW.R）、数据（AW.D）和页面栈，所以这四样的结构和页面名两份原型必须相同。
   本文件在 prototype 和 prototype-apple 里内容一样，改动时两份一起改。要在 core.js 之后、其他脚本之前加载。 */
(() => {
  const AW = window.AW;
  const M = AW.M;
  const STORAGE_KEY = 'awara-style-handoff';
  // 翻页请求里存的是计时器编号，换了文档就没有意义，不带过去
  const TRANSIENT_KEYS = new Set(['paging', 'commentPaging']);
  // 另一套风格的字体和图标没到齐之前先不显示，免得图标缺一截；断网时最多等这么久
  const FONT_WAIT_MS = 1500;

  const encode = (key, value) => {
    if (TRANSIENT_KEYS.has(key)) return undefined;
    return value instanceof Set ? { $set: [...value] } : value;
  };
  const decode = (key, value) => (value && value.$set ? new Set(value.$set) : value);

  /** 取出另一套风格留下的状态，只用一次：之后刷新页面照常冷启动、恢复初值 */
  const receive = () => {
    const text = sessionStorage.getItem(STORAGE_KEY);
    sessionStorage.removeItem(STORAGE_KEY);
    return text ? JSON.parse(text, decode) : null;
  };

  const received = receive();
  if (received) {
    AW.setS(received.settings);
    Object.assign(AW.R, received.runtime);
    Object.assign(AW.D, received.data);
  }

  AW.Handoff = {
    /**
     * 淡出当前画面，带着状态换到另一套风格的原型。
     * @param {string} url 另一份原型的入口页
     */
    switchTo(url) {
      document.getElementById('screen').style.pointerEvents = 'none';
      M.fade(document.getElementById('stack'), 1, 0, { onRest: () => {
        const state = {
          settings: AW.S,
          runtime: AW.R,
          data: AW.D,
          nav: AW.Nav.snapshot(),
          panelScroll: document.getElementById('panel').scrollTop,
        };
        sessionStorage.setItem(STORAGE_KEY, JSON.stringify(state, encode));
        location.replace(url);
      } });
    },
    /**
     * 从另一套风格切过来时，恢复页面栈和滚动位置，字体到齐后淡入。
     * @returns {boolean} 是不是切过来的；不是就照常冷启动
     */
    resume() {
      if (!received) return false;
      const stack = document.getElementById('stack');
      stack.style.opacity = '0';
      stack.style.pointerEvents = 'none'; // 还没显示出来的页面不接受点按
      AW.Nav.restore(received.nav);
      document.getElementById('panel').scrollTop = received.panelScroll;
      const timeout = new Promise((resolve) => { setTimeout(resolve, FONT_WAIT_MS); });
      Promise.race([document.fonts.ready, timeout]).then(() => {
        stack.style.pointerEvents = '';
        M.fade(stack, 0, 1, { onRest: () => { stack.style.opacity = ''; } });
      });
      return true;
    },
  };
})();
