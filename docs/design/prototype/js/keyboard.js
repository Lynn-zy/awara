/* 模拟软键盘与键盘避让（Material 3 原型，适配 80px 贴底 NavigationBar）。
   手机里的输入框一聚焦，屏幕底部弹出一块模拟键盘（只是样子，打字照样用电脑键盘）；键盘露出的高度写进 #screen 的 --ime，
   底部输入栏、抽屉、警告框、提示条、滚动区按它避让，聚焦的那一行每帧都保证露在键盘上方。 */
(() => {
  const AW = window.AW;
  const M = AW.M;
  const { icon } = AW;
  const Keyboard = (AW.Keyboard = { height: 0 });

  // 模拟键盘的高度（含底部手势条区域），接近 Gboard 在 6.1 寸屏上的高度
  const KEYBOARD_H = 300;
  const SCREEN_H = 844;
  // 聚焦的那一行和键盘上沿之间至少留出的距离
  const REVEAL_GAP = 16;
  const TEXT_INPUT = 'input:not([type="checkbox"]):not([type="radio"]):not([type="range"]), textarea';
  // 在这些区域里点按不收起键盘：键盘本身、输入栏、抽屉、警告框、搜索栏、行内搜索、表单，以及搜索页还在输入时的建议区。
  // 其余地方（列表、页面空白）一按下就收起，开始滚动列表也就收起了
  const KEEP_OPEN = '.ime, .composer, .sheet, .alert, .search-head, .inline-search, .form-group, .m3-field, .login-form, [data-search-body]:not([data-phase="results"])';

  // 回车键按 enterkeyhint 显示要做的事：搜索、发送、下一项、前往、完成；没写的是换行
  const ACTION_ICONS = { search: 'magnifying-glass', send: 'paper-plane-right', next: 'arrow-right', go: 'arrow-right', done: 'check' };
  const key = (label, kind = '') => `<span class="ime-key ${kind}">${label}</span>`;
  const keys = (letters, kind = '') => [...letters].map((letter) => key(letter, kind)).join('');
  const row = (html, kind = '') => `<div class="ime-row ${kind}">${html}</div>`;
  const actionKey = (input) => key(icon(ACTION_ICONS[input.getAttribute('enterkeyhint')] || 'arrow-elbow-down-left', 'bold'), 'action');
  const layouts = {
    text: (input) => [
      row(keys('qwertyuiop')),
      row(keys('asdfghjkl'), 'indent'),
      row(key(icon('arrow-fat-up'), 'fn wide') + keys('zxcvbnm') + key(icon('backspace'), 'fn wide')),
      row(key('?123', 'fn wide') + key('，') + key(icon('globe-simple'), 'fn') + key('空格', 'space') + key('。') + actionKey(input)),
    ].join(''),
    // inputmode 为 numeric、decimal、tel 时是数字键盘（跳到指定页）
    number: (input) => [
      row(keys('123') + key('−', 'fn')),
      row(keys('456') + key('空格', 'fn')),
      row(keys('789') + key(icon('backspace'), 'fn')),
      row(key('，', 'fn') + key('0') + key('.', 'fn') + actionKey(input)),
    ].join(''),
  };

  let screen = null;
  let board = null;
  let spring = null;
  let shown = false;
  // 键盘弹出时要一直露在输入栏上方的元素：对话列表的最后一条（anchorChats），以及正在回复的那一条（Keyboard.keepAbove）
  let anchors = [];
  let pendingAnchors = [];

  const focusedInput = () => {
    const element = document.activeElement;
    return element && screen.contains(element) && element.matches(TEXT_INPUT) ? element : null;
  };

  /**
   * 抽屉里带候选面板的搜索区块（筛选里的标签）：从这一节的标题（「标签」）到候选面板（[data-search-results]）。
   * 输入时整块露在抽屉里：候选面板占满剩下的高度（.search-panel），候选多少搜索框都不动，多了只在面板里滑。
   * @param {HTMLElement} input 聚焦的输入框
   * @returns {?{body: HTMLElement, field: HTMLElement, results: HTMLElement, top: HTMLElement}} top 是区块上沿（标题，没有就是搜索框）
   */
  const searchBlockOf = (input) => {
    const body = input.closest('.sheet-body');
    const field = input.closest('.field');
    const holder = field && field.parentElement;
    const results = holder && holder.nextElementSibling;
    if (!body || !results || !results.hasAttribute('data-search-results')) return null;
    let top = holder.previousElementSibling;
    while (top && !top.classList.contains('section-title')) top = top.previousElementSibling;
    return { body, field, results, top: top || field };
  };

  /** 进入搜索：候选面板的高度 = 键盘完全弹出后抽屉内容区的高度 − 标题到搜索框这一段 − 上下留白，正好让整块放进抽屉 */
  const openSearchPanel = ({ body, field, results, top }) => {
    const sheet = body.closest('.sheet');
    // 抽屉此刻最高能有多高：max-height 是带百分比和 --ime 的 calc，读计算样式拿不到像素值，临时撑满量一下
    const height = sheet.style.height;
    sheet.style.height = '9999px';
    const sheetMax = sheet.offsetHeight;
    sheet.style.height = height;
    const finalSheetMax = sheetMax - (KEYBOARD_H - Keyboard.height);
    const finalBody = finalSheetMax - (sheet.offsetHeight - body.offsetHeight);
    const head = (field.getBoundingClientRect().bottom - top.getBoundingClientRect().top) / AW.Device.scale;
    results.style.setProperty('--search-panel-h', `${Math.max(120, finalBody - head - 2 * REVEAL_GAP)}px`);
    results.classList.add('search-panel');
  };
  /** 搜索框上面的已选标签多了或少了一行：候选面板让出或收回这一行，抽屉的高度和搜索框以下都不跳 */
  Keyboard.refitSearch = () => {
    const input = focusedInput();
    const block = input && searchBlockOf(input);
    if (block && block.results.classList.contains('search-panel')) openSearchPanel(block);
  };
  const closeSearchPanels = () => screen.querySelectorAll('.search-panel').forEach((panel) => {
    panel.classList.remove('search-panel');
    panel.style.removeProperty('--search-panel-h');
  });

  /**
   * 让聚焦的那一行露在键盘上方：只滚它所在的滚动区（页面或抽屉内容），被挡住多少滚多少，并留出 REVEAL_GAP。
   * 抽屉里的搜索区块整块露出：下沿（候选面板）放不下就往上滚，但上沿（标题）不滚出抽屉；只往上滚，不往回拉。
   * @param {boolean} smooth 键盘已经完全弹出、只是换了输入框时用弹簧滚过去；键盘动画期间、输入时逐帧直接跟上
   */
  const reveal = (smooth) => {
    const input = focusedInput();
    const scroller = input && input.closest('.scroller, .sheet-body');
    if (!scroller || (scroller._scrollSpring && scroller._scrollSpring.running)) return;
    const scale = AW.Device.scale;
    const box = scroller.getBoundingClientRect();
    const screenHeight = screen.offsetHeight || SCREEN_H;
    const keyboardTop = screen.getBoundingClientRect().top + (screenHeight - Keyboard.height) * scale;
    // 在根页（含 80px 底栏）时同样以键盘上沿与滚动区底边较靠上者为准
    const visibleBottom = Math.min(box.bottom, keyboardTop) - REVEAL_GAP * scale;
    const block = searchBlockOf(input);
    let overflow;
    if (block) {
      const room = block.top.getBoundingClientRect().top - (box.top + REVEAL_GAP * scale);
      overflow = Math.min(block.results.getBoundingClientRect().bottom - visibleBottom, room) / scale;
    } else {
      const field = input.closest('.m3-field, .form-row, .field, .alert-field') || input;
      overflow = (field.getBoundingClientRect().bottom - visibleBottom) / scale;
    }
    if (overflow <= 0) return;
    if (smooth) AW.Scroll.to(scroller, scroller.scrollTop + overflow);
    else scroller.scrollTop += overflow;
  };

  /**
   * 对话列表（私信）键盘弹出前的位置：最后一条消息只在会被输入栏挡住时才往上顶，顶到和列表停在底部时一样的间距；
   * 内容不满一屏、最后一条离输入栏还远时一动不动。正在往上翻看历史（最后一条本来就看不见）的不管。
   * @returns {Array<{scroller: HTMLElement, composer: HTMLElement, el: HTMLElement, keepGap: number}>} keepGap 为视口像素
   */
  const anchorChats = () => [...screen.querySelectorAll('[data-chat]')].map((content) => {
    const scroller = content.closest('.scroller');
    const composer = scroller && scroller.parentElement.querySelector('.composer');
    const bubbles = content.querySelectorAll('.bubble');
    if (!composer || !bubbles.length) return null;
    const last = bubbles[bubbles.length - 1];
    const composerTop = composer.getBoundingClientRect().top;
    const lastBottom = last.getBoundingClientRect().bottom;
    const gap = composerTop - lastBottom;
    if (gap < 0) return null;
    // 列表停在底部时的间距：消息排完（最后一组的下外边距 + 内容的底部留白）贴着滚动区下沿时，最后一条离输入栏多远。
    // 不用内容区的下沿：.scroll-content 有 min-height: 100%，消息不满一屏时它的下沿就是屏幕下沿
    const tail = content.lastElementChild;
    const flowEnd = tail.getBoundingClientRect().bottom + parseFloat(getComputedStyle(tail).marginBottom) * AW.Device.scale;
    const toEnd = flowEnd - lastBottom + parseFloat(getComputedStyle(content).paddingBottom) * AW.Device.scale;
    const restGap = composerTop - (scroller.getBoundingClientRect().bottom - toEnd);
    return { scroller, composer, el: last, keepGap: Math.min(gap, restGap) };
  }).filter(Boolean);

  const apply = (height) => {
    Keyboard.height = height;
    screen.style.setProperty('--ime', `${height.toFixed(1)}px`);
    board.style.transform = `translate3d(0,${(KEYBOARD_H - height).toFixed(1)}px,0)`;
    board.style.visibility = height > 0.5 ? 'visible' : 'hidden';
    anchors.forEach(({ scroller, composer, el, keepGap }) => {
      const gap = composer.getBoundingClientRect().top - el.getBoundingClientRect().bottom;
      if (gap < keepGap) scroller.scrollTop += (keepGap - gap) / AW.Device.scale;
    });
    reveal(false);
  };

  const show = (input) => {
    board.querySelector('.ime-keys').innerHTML = (/^(numeric|decimal|tel)$/.test(input.inputMode) ? layouts.number : layouts.text)(input);
    const block = searchBlockOf(input);
    if (block) openSearchPanel(block);
    if (shown && !spring.running) { reveal(true); return; }
    // 从收起状态弹出时重新找锚点；收到一半又弹出时沿用原来的，再加上新的回复对象
    if (!shown) anchors = Keyboard.height < 1 ? [...anchorChats(), ...pendingAnchors] : [...anchors, ...pendingAnchors];
    pendingAnchors = [];
    shown = true;
    // 显式清掉收起时留下的落定回调：收到一半又弹出时，它不该在弹出落定时执行
    spring.to(KEYBOARD_H, { onRest: null });
  };

  /** 收起键盘（输入框失去焦点、被移出页面、关掉「软键盘」模拟时调用）；落定后清掉对话锚点、去掉候选面板限高 */
  Keyboard.hide = () => {
    if (!shown) return;
    shown = false;
    spring.to(0, { onRest: () => { anchors = []; closeSearchPanels(); } });
  };

  /**
   * 键盘弹出时让某个元素一直露在输入栏上方（正在回复的那条评论）：会被挡住才往上顶，顶到离输入栏 REVEAL_GAP；本来就看得见的不动。
   * 在聚焦输入框之前调用；键盘已经弹出时（换了回复对象）直接用弹簧滚过去。
   * @param {HTMLElement} element 要露出来的元素（在某个 .scroller 里）
   * @param {HTMLElement} composer 底部输入栏
   */
  Keyboard.keepAbove = (element, composer) => {
    const scroller = element.closest('.scroller');
    if (!scroller) return;
    const anchor = { scroller, composer, el: element, keepGap: REVEAL_GAP * AW.Device.scale };
    if (!shown) { pendingAnchors = [anchor]; return; }
    anchors = [...anchors.filter((item) => item.composer !== composer), anchor];
    const gap = composer.getBoundingClientRect().top - element.getBoundingClientRect().bottom;
    if (!spring.running && gap < anchor.keepGap) AW.Scroll.to(scroller, scroller.scrollTop + (anchor.keepGap - gap) / AW.Device.scale);
  };

  /** 键盘是否弹着（正在弹出也算） */
  Keyboard.isOpen = () => shown;

  /**
   * 系统返回：键盘开着时第一下只收起键盘（Android 的行为），不退页面。
   * @returns {boolean} 是否收起了键盘（收起了就不再往下处理返回）
   */
  Keyboard.dismiss = () => {
    if (!shown) return false;
    const input = focusedInput();
    if (input) input.blur();
    Keyboard.hide();
    return true;
  };

  /** 在 #screen 里放好模拟键盘并接上焦点、点按、回车和设置变化；Nav.init 之后调用一次 */
  Keyboard.init = () => {
    screen = document.getElementById('screen');
    board = document.createElement('div');
    board.className = 'ime';
    board.setAttribute('aria-hidden', 'true');
    board.innerHTML = `<div class="ime-bar">${['squares-four', 'smiley', 'clipboard-text', 'gear-six', 'palette'].map((name) => icon(name)).join('')}<span class="ime-spacer"></span>${icon('microphone')}</div><div class="ime-keys"></div>`;
    screen.append(board);
    // 键盘是系统界面：「减少动态效果」时直接出现（Android 的「移除动画」也是这样），不改成淡入
    spring = new M.Spring({ value: 0, ...M.SPRINGS.sheet, precision: 0.3, onUpdate: apply });
    apply(0);

    screen.addEventListener('focusin', (event) => {
      if (AW.S.simKeyboard && event.target.matches(TEXT_INPUT)) show(event.target);
    });
    // 焦点从一个输入框移到另一个时不收起；等这一轮事件走完再看焦点落在哪
    screen.addEventListener('focusout', () => setTimeout(() => { if (!focusedInput()) Keyboard.hide(); }, 0));
    // 聚焦的输入框被移出页面（关掉浮层、退出页面、整页重绘）时，浏览器不发 focusout，这里补上。
    // 搜索区块里输入、选中标签后，候选面板和已选标签会变高变矮：重算面板最高高度，整块重新露出来
    new MutationObserver(() => {
      if (!shown) return;
      const input = focusedInput();
      if (!input) { Keyboard.hide(); return; }
      const block = searchBlockOf(input);
      if (block) { openSearchPanel(block); reveal(false); }
    }).observe(screen, { childList: true, subtree: true });

    screen.addEventListener('pointerdown', (event) => {
      const input = focusedInput();
      // 这一下已经用来收键盘了，松手时列表里的东西据此不再响应
      Keyboard.closedByPress = !!input && !event.target.closest(KEEP_OPEN) && !event.target.closest(TEXT_INPUT);
      if (Keyboard.closedByPress) input.blur();
    }, true);
    // 在保持键盘的区域里点按钮、行时，不让浏览器把焦点从输入框抢走（手机上点这些也不会收起键盘）
    screen.addEventListener('mousedown', (event) => {
      if (focusedInput() && event.target.closest(KEEP_OPEN) && !event.target.closest(TEXT_INPUT)) event.preventDefault();
    }, true);

    // 回车键：「下一项」跳到同一张表单里的下一个输入框；「搜索」「完成」在输入框自己的处理（若有）之后收起键盘
    screen.addEventListener('keydown', (event) => {
      if (event.key !== 'Enter' || event.shiftKey || event.isComposing || !event.target.matches(TEXT_INPUT)) return;
      const input = event.target;
      const hint = input.getAttribute('enterkeyhint');
      if (hint === 'next') {
        event.preventDefault();
        const scope = input.closest('form, .form-group, .sheet-body, .scroll-content') || screen;
        const fields = [...scope.querySelectorAll(TEXT_INPUT)];
        const next = fields[fields.indexOf(input) + 1];
        if (next) next.focus({ preventScroll: true });
        return;
      }
      if ((hint === 'search' || hint === 'done') && !event.defaultPrevented) input.blur();
    });

    AW.onChange((changed) => {
      if (!changed.includes('simKeyboard')) return;
      const input = focusedInput();
      if (!AW.S.simKeyboard) Keyboard.hide();
      else if (input) show(input);
    });
  };
})();
