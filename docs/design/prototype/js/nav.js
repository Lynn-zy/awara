/* 导航栈、页面转场、Android 预测性返回、手势仲裁、滚动物理、M3 下拉刷新、分页器与底部导航栏 */
(() => {
  const AW = window.AW;
  const M = AW.M;
  const SCREEN_W = 390;
  const EDGE = 18;
  const PARALLAX = 0.24;

  // ---------------- 设备缩放与旋转 ----------------
  const Device = (AW.Device = { scale: 1, angle: 0 });
  const fitScale = (landscape) => {
    const stage = document.querySelector('.stage').getBoundingClientRect();
    const needW = landscape ? 866 : 412;
    const needH = landscape ? 412 : 866;
    return Math.min(1, (stage.width - 48) / needW, (stage.height - 48) / needH);
  };
  const applyDevice = () => {
    const holder = document.querySelector('.device-holder');
    const t = Math.abs(Device.angle) / 90;
    Device.scale = M.lerp(fitScale(false), fitScale(true), t);
    holder.style.transform = `scale(${Device.scale}) rotate(${Device.angle}deg)`;
  };
  Device.rotation = new M.Spring({ value: 0, ...M.SPRINGS.page, precision: 0.05, onUpdate: (value) => { Device.angle = value; applyDevice(); } });
  /** 旋转设备框（横屏全屏时用），整台手机像被握在手里转过去 */
  Device.rotate = (degrees) => Device.rotation.to(degrees);
  window.addEventListener('resize', applyDevice);
  Device.fit = applyDevice;

  // ---------------- 滚动物理（鼠标拖动也有惯性和回弹） ----------------
  const Scroll = (AW.Scroll = {});

  // 只由回弹弹簧调用：拖动时也写进弹簧（set），松手才会从手指放开的位置接着走，不会先跳回弹簧记着的旧位置
  const applyOverscroll = (scroller, offset) => {
    scroller._over = offset;
    // 用 translate 而不是 transform：transform 留给列表入场，两者会同时发生
    const shift = (element, value) => { element.style.translate = value ? `0 ${value.toFixed(2)}px` : ''; };
    const bodies = scroller._pull ? scroller._pull.bodies() : [];
    const pullActive = offset > 0 && scroller._pull && (scroller._pull.session || scroller._pull.enabled());
    // M3 下拉刷新：由顶部悬浮圆盘承担主要拉出视觉，内容主体保持轻度阻尼偏移；底部上拉（私信）或无刷新时保留完整位移
    const bodyOffset = pullActive ? offset * 0.32 : offset;
    const pulling = offset > 0 && bodies.length > 0;
    bodies.forEach((element) => shift(element, pulling ? bodyOffset : 0));
    // 列表放在随内容高的分页器里，往下走时不能被分页器的底边裁掉
    scroller.classList.toggle('pulling', pulling);
    shift(scroller.firstElementChild, pulling ? 0 : bodyOffset);
    scroller._onOverscroll && scroller._onOverscroll(offset);
    scroller._pull && scroller._pull.move(offset, bodies, bodyOffset);
  };
  // 回弹的落点：正在下拉刷新时停在露出圆盘的位置，否则回到 0
  const restingOverscroll = (scroller) => (scroller._pull ? scroller._pull.rest() : 0);
  const overscrollSpring = (scroller) => {
    if (!scroller._overSpring) {
      scroller._overSpring = new M.Spring({ value: 0, ...M.SPRINGS.page, precision: 0.3, onUpdate: (value) => applyOverscroll(scroller, value) });
    }
    return scroller._overSpring;
  };

  /** 停住滚动容器里正在进行的惯性、回弹和程序滚动——手指一按下就抓住它 */
  Scroll.stop = (scroller) => {
    if (scroller._momentum) cancelAnimationFrame(scroller._momentum);
    scroller._momentum = 0;
    scroller._scrollSpring && scroller._scrollSpring.stop();
    scroller._overSpring && scroller._overSpring.stop();
  };

  const bounce = (scroller, velocity) => {
    overscrollSpring(scroller).to(restingOverscroll(scroller), { velocity: M.clamp(velocity, -2600, 2600) });
  };

  /** 松手后的惯性：速度按 0.998/ms 指数衰减，撞到边界时把剩余速度交给回弹弹簧 */
  Scroll.momentum = (scroller, velocity) => {
    Scroll.stop(scroller);
    let last = performance.now();
    let speed = velocity;
    const step = (now) => {
      const dt = Math.min(34, now - last);
      last = now;
      speed *= Math.pow(0.998, dt);
      const max = scroller.scrollHeight - scroller.clientHeight;
      const next = scroller.scrollTop + (speed * dt) / 1000;
      if (next < 0 || next > max) {
        scroller.scrollTop = next < 0 ? 0 : max;
        scroller._momentum = 0;
        bounce(scroller, -speed);
        return;
      }
      scroller.scrollTop = next;
      if (Math.abs(speed) < 10) { scroller._momentum = 0; return; }
      scroller._momentum = requestAnimationFrame(step);
    };
    scroller._momentum = requestAnimationFrame(step);
  };

  /** 弹簧滚动到指定位置（回顶、再次点按标签） */
  Scroll.to = (scroller, top) => {
    Scroll.stop(scroller);
    if (!scroller._scrollSpring) {
      scroller._scrollSpring = new M.Spring({ ...M.SPRINGS.page, precision: 0.5, onUpdate: (value) => { scroller.scrollTop = value; } });
    }
    const spring = scroller._scrollSpring;
    spring.value = scroller.scrollTop;
    spring.velocity = 0;
    if (M.reduced()) { scroller.scrollTop = top; return; }
    spring.to(top);
  };

  const mouseScrollCandidate = (scroller) => {
    let startTop = 0;
    return {
      axis: 'y',
      start() {
        Scroll.stop(scroller);
        scroller._held = true;
        startTop = scroller.scrollTop - M.rubberbandInverse(scroller._over || 0, scroller.clientHeight);
      },
      move(dx, dy) {
        const max = Math.max(0, scroller.scrollHeight - scroller.clientHeight);
        const wanted = startTop - dy;
        const height = scroller.clientHeight;
        if (wanted < 0) {
          scroller.scrollTop = 0;
          overscrollSpring(scroller).set(M.rubberband(-wanted, height));
        } else if (wanted > max) {
          scroller.scrollTop = max;
          overscrollSpring(scroller).set(-M.rubberband(wanted - max, height));
        } else {
          scroller.scrollTop = wanted;
          if (scroller._over) overscrollSpring(scroller).set(0);
        }
      },
      end(vx, vy) {
        scroller._held = false;
        if (scroller._over) {
          // 拉过阈值松手：交给下拉刷新，悬浮圆盘停在旋转位
          const hold = scroller._pull ? scroller._pull.release() : 0;
          overscrollSpring(scroller).to(hold, { velocity: vy * M.rubberbandSlope(scroller._over, scroller.clientHeight) });
        } else if (Math.abs(vy) > 60) {
          Scroll.momentum(scroller, -vy);
        }
        scroller._pull && scroller._pull.flush();
        scroller._onRelease && scroller._onRelease();
      },
      cancel() {
        scroller._held = false;
        if (scroller._over) overscrollSpring(scroller).to(restingOverscroll(scroller));
        scroller._pull && scroller._pull.flush();
        scroller._onRelease && scroller._onRelease();
      },
    };
  };

  const PULL_THRESHOLD = 64;
  const PULL_HOLD = 62;
  const TAIL_GAP = 32;
  /**
   * M3 Expressive 下拉刷新（Contained Loading Indicator）：48×48px primary-container 正圆容器 +
   * 38×38px on-primary-container 7 形状变形几何体。下拉时随进度缩放、旋转并变形，触发后连续循环 7 形状变形。
   * @param {HTMLElement} scroller 滚动容器
   * @param {object} options
   *   body 只让这些元素轻度偏移（CSS 选择器）：顶部的标签栏、工具行留在原处，圆盘出现在它们下面；
   *   inset() 整页一起走时，圆盘出现的上沿（顶栏下沿）；light 叠在深色头图上时使用；
   *   tail() 给了就在底部往上拉也能刷新（对话：新内容在末尾），返回最后一条内容的元素，圆盘出现在它下面；
   *   enabled() 此刻能不能刷新，不能时照常回弹、不出圆盘；
   *   onRefresh(finish) 开始请求，数据到了调用 finish(apply)
   */
  Scroll.bindPullRefresh = (scroller, { body = '', inset, tail, onRefresh, light = false, enabled = () => true }) => {
    const indicator = document.createElement('div');
    indicator.className = `ptr m3-loader is-contained${light ? ' light' : ''}`;
    indicator.innerHTML = `<svg class="m3-loader-svg" viewBox="0 0 48 48" aria-hidden="true"><path class="m3-loader-shape" data-morph="ptr" d="${AW.UI.morphShapePath(0, 0)}"></path></svg>`;
    scroller.append(indicator);
    const shapePath = indicator.querySelector('.m3-loader-shape');
    let armed = false;
    const pull = (scroller._pull = {
      // 正在进行的刷新。页面重画后由新的滚动区接着用（见 Scroll.carryOver），所以记着当前是哪个滚动区
      session: null,
      enabled,
      bodies: () => (body ? [...scroller.querySelectorAll(body)] : []),
      spin(on) {
        indicator.classList.toggle('spinning', on);
        if (on) AW.UI.startExpressiveLoop();
      },
      move(offset, bodies, bodyOffset = offset) {
        const { session } = pull;
        if (!session && !enabled()) { indicator.style.opacity = '0'; armed = false; return; }
        const atEnd = offset < 0;
        // 底部往上拉只有给了 tail 才算；正在从顶部刷新时往上推也不算
        const distance = atEnd && !tail ? 0 : Math.abs(offset);
        const yOf = (edge) => (edge - scroller.getBoundingClientRect().top) / Device.scale + scroller.scrollTop;
        const half = (indicator.offsetHeight || 48) / 2;
        const progress = Math.min(1, distance / PULL_THRESHOLD);
        let center;
        if (atEnd) {
          center = tail ? yOf(tail().getBoundingClientRect().bottom) + (distance + TAIL_GAP) / 2 : 0;
        } else {
          const topEdge = bodies.length ? yOf(bodies[0].getBoundingClientRect().top) - bodyOffset : inset();
          center = topEdge + Math.min(offset * 0.68, 68);
        }
        const scale = session ? 1 : 0.55 + 0.45 * progress;
        indicator.style.transform = `translate3d(-50%, ${(center - half).toFixed(1)}px, 0) scale(${scale.toFixed(3)})`;
        indicator.style.opacity = session ? (distance > 4 ? '1' : '0') : M.clamp((distance - 6) / 26, 0, 1).toFixed(3);
        indicator.style.setProperty('--progress', progress.toFixed(3));
        if (session) return;
        // 下拉阶段：随进度实时将几何体从 Circle → SoftBurst → Cookie7 变形并轻旋
        if (shapePath) {
          shapePath.style.opacity = '';
          shapePath.setAttribute('d', AW.UI.morphShapePath(M.reduced() ? 2 : progress * 2.2, M.reduced() ? 0 : progress * 150));
        }
        if (progress >= 1 && !armed) { armed = true; M.haptic(); }
        if (progress < 1) armed = false;
      },
      rest: () => (pull.session ? PULL_HOLD * pull.session.side : 0),
      release() {
        if (pull.session || !armed) return pull.rest();
        const session = (pull.session = { scroller, held: null, side: Math.sign(scroller._over) });
        armed = false;
        pull.spin(true);
        const complete = (apply) => {
          apply();
          const current = session.scroller;
          current._pull.session = null;
          current._pull.spin(false);
          // apply 可能换掉了往下走的那块，先把它放到当前露出的位置，再收回去
          applyOverscroll(current, current._over || 0);
          overscrollSpring(current).to(0);
        };
        onRefresh((apply) => {
          if (session.scroller._held) session.held = () => complete(apply);
          else complete(apply);
        });
        return pull.rest();
      },
      /** 手指松开了：数据早就到了、一直等着换的，现在换 */
      flush() {
        const waiting = pull.session && pull.session.held;
        if (waiting) { pull.session.held = null; waiting(); }
      },
    });
  };

  /**
   * 末尾新增了内容：把底部露出的距离换成滚动距离，画面不动，之后再平滑滚到新的末尾。
   * 新内容不够高、换不完的部分留给回弹。
   */
  Scroll.absorbEnd = (scroller) => {
    const lifted = -(scroller._over || 0);
    if (lifted <= 0) return;
    const taken = Math.min(lifted, scroller.scrollHeight - scroller.clientHeight - scroller.scrollTop);
    overscrollSpring(scroller).set(taken - lifted);
    scroller.scrollTop += taken;
  };

  /**
   * 页面重画后，新的滚动区接着旧的露出位置和刷新状态走，不会一下跳回顶部。
   * @param {HTMLElement} before 重画前的滚动区（已不在页面上）
   * @param {HTMLElement} after 重画后对应的滚动区
   */
  Scroll.carryOver = (before, after) => {
    const session = before._pull && before._pull.session;
    if (session && after._pull) {
      session.scroller = after;
      after._pull.session = session;
      after._pull.spin(true);
    }
    if (!before._over) return;
    const { velocity } = overscrollSpring(before);
    overscrollSpring(before).stop();
    overscrollSpring(after).set(before._over);
    overscrollSpring(after).to(restingOverscroll(after), { velocity });
  };

  const mouseHScrollCandidate = (scroller) => {
    let startLeft = 0;
    return {
      axis: 'x',
      // 只接还能滚的方向：滚到头再往外拖，交给外层（分页器、返回手势），和 Android 的嵌套滚动一样
      accepts(dx) {
        const max = scroller.scrollWidth - scroller.clientWidth;
        return dx < 0 ? scroller.scrollLeft < max - 1 : scroller.scrollLeft > 1;
      },
      start() { startLeft = scroller.scrollLeft; },
      move(dx) { scroller.scrollLeft = startLeft - dx; },
      end() {},
    };
  };

  /**
   * 一级列表页的顶栏（发现、订阅）有两段收起，进度都写进顶栏，样式据此缩放标签、移动和裁切工具行：
   * - --shrink 标签行从大标题收成紧凑标题（0 大，1 紧凑）：往下滚 1:1 收，往上滚不放大，只有靠近顶部或切换页面时放大；
   * - --hide 工具行收进标签行下面（0 露出，1 收起）：朝一个方向滚过 6px 才算数，往下 1:1 收
   *   （离顶部不远时不用等这 6px），往上整条弹回来；停在半截时等手指松开，往下一共滚过半行高
   *   就收完，不到就放回来，中间停顿也接着累计。
   * 两段都不超过已经滚过的距离，回到顶部一定完整露出。
   * @param {HTMLElement[]} scrollers 共享这条顶栏的滚动容器（分页器的每一页各一个）
   * @param {HTMLElement} header 顶栏
   * @param {{tools: () => number, shrink: () => number}} ranges 工具行高度、标签从大到紧凑要滚过的距离
   * @param {{shrink: number, hide: number}} memory 存在页面状态里的进度，页面重绘后原样接上
   * @param {(scroller: HTMLElement) => boolean} isActive 只响应当前可见那一页的滚动
   * @returns {{show: () => void}} show 恢复大标题并叫回工具行（切换页面、回顶时用）
   */
  Scroll.bindCollapsingHeader = (scrollers, header, ranges, memory, isActive = () => true) => {
    const lastTops = new Map();
    // 朝同一个方向连续滚过多少，往下为正，换了方向就重新算
    let travel = 0;
    let idleTimer = 0;
    const progress = (key) => new M.Spring({ value: memory[key], ...M.SPRINGS.layout, precision: 0.002, onUpdate: (value) => {
      memory[key] = value;
      header.style.setProperty(`--${key}`, value.toFixed(3));
    } });
    const shrink = progress('shrink');
    const hide = progress('hide');
    shrink.set(memory.shrink);
    hide.set(memory.hide);
    // 页面重绘时 Nav.render 在挂载之后才把滚动位置恢复回去；等这一轮同步代码跑完再记起点，
    // 恢复位置带来的那次滚动事件就不会被当成「往下滚了一大段」
    queueMicrotask(() => scrollers.forEach((scroller) => lastTops.set(scroller, scroller.scrollTop)));
    const onScroll = (event) => {
      const scroller = event.currentTarget;
      if (!lastTops.has(scroller)) return;
      const top = Math.max(0, scroller.scrollTop);
      const delta = top - lastTops.get(scroller);
      lastTops.set(scroller, top);
      if (!isActive(scroller) || !delta) return;
      const shrinkSpan = ranges.shrink();
      const toolsSpan = ranges.tools();
      const shrinkCeiling = Math.min(1, top / shrinkSpan);
      const hideCeiling = Math.min(1, top / toolsSpan);
      travel = travel * delta > 0 ? travel + delta : delta;
      // 手指抖动、重新按下去时带动的一点都不算换方向
      const turned = Math.abs(travel) >= 6;
      if (delta > 0) {
        shrink.set(Math.min(shrinkCeiling, shrink.value + delta / shrinkSpan));
        // 离开头不远时贴着内容收，从顶部往下滚才没有停顿；正在弹回来的不打断
        if (turned || (top <= toolsSpan && !hide.running)) hide.set(Math.min(hideCeiling, hide.value + delta / toolsSpan));
      } else {
        if (shrink.value > shrinkCeiling) shrink.set(shrinkCeiling);
        if (turned && hide.target !== 0) hide.to(0);
        else if (hide.value > hideCeiling) hide.set(hideCeiling);
      }
      settle(scroller);
    };
    // 停在半截时自己走完。手指还按着就不动，松手以后（惯性也停了）再走
    const settle = (scroller) => {
      clearTimeout(idleTimer);
      idleTimer = setTimeout(() => {
        if (scroller._held || hide.running || hide.value <= 0 || hide.value >= 1) return;
        const toolsSpan = ranges.tools();
        hide.to(travel >= toolsSpan / 2 && scroller.scrollTop > toolsSpan ? 1 : 0);
      }, 140);
    };
    scrollers.forEach((scroller) => {
      scroller.addEventListener('scroll', onScroll, { passive: true });
      scroller._onRelease = () => { if (isActive(scroller)) settle(scroller); };
    });
    return { show: () => { shrink.to(0); hide.to(0); } };
  };

  /** M3 Medium TopAppBar 大标题滚动收起：标题卷进顶栏时，左对齐小标题与 surface-container 底色平滑淡入 */
  Scroll.bindLargeTitle = (page) => {
    const scroller = page.el.querySelector('.scroller');
    const navbar = page.el.querySelector('.navbar');
    const title = page.el.querySelector('.large-title');
    if (!scroller || !navbar) return;
    const navTitle = navbar.querySelector('.nav-title');
    // 一级页的大标题贴着状态栏，和栏内小标题交接：大标题淡出，小标题从下面 12px 处上来，随后顶栏底色出现。
    // 区间和应用一致：矮一点的手机上「我的」滚不了多远，要在滚到底之前交接完，停在哪里都有一个标题看得清
    const update = () => {
      const top = scroller.scrollTop;
      if (!title) {
        navbar.style.setProperty('--bar-o', M.clamp(top / 14, 0, 1).toFixed(3));
        return;
      }
      const ratio = top / title.offsetHeight;
      const shown = M.clamp((ratio - 0.44) / 0.1, 0, 1);
      navbar.style.setProperty('--title-o', shown.toFixed(3));
      navbar.style.setProperty('--bar-o', M.clamp((ratio - 0.49) / 0.09, 0, 1).toFixed(3));
      navTitle.style.transform = `translateY(${((1 - shown) * 12).toFixed(1)}px)`;
      title.style.opacity = (1 - shown).toFixed(3);
    };
    scroller.addEventListener('scroll', update, { passive: true });
    update();
  };

  // ---------------- 分页器：左右滑动切换 ----------------
  /**
   * 横向分页。进度 p 是浮点的页索引，跟手 1:1，两端橡皮筋，松手后按动量投射决定落在哪一页。
   * @param {HTMLElement} element .pager 容器，内含 .pager-track > .pager-page
   * @param {object} options index 初始页；onProgress(p) 每帧回调；onChange(i) 落定回调
   */
  class Pager {
    constructor(element, { index = 0, onProgress, onChange } = {}) {
      this.el = element;
      this.track = element.querySelector('.pager-track');
      this.count = this.track.children.length;
      this.index = index;
      this.onProgress = onProgress;
      this.onChange = onChange;
      this.spring = new M.Spring({ value: index, ...M.SPRINGS.page, precision: 0.0006, onUpdate: (value) => this.apply(value) });
      element.pagerCtl = this;
      this.apply(index);
    }
    /** 翻一页走多远。图片详情一页比屏幕窄，两边露出前后两张 */
    width() { return this.track.clientWidth || SCREEN_W; }
    apply(progress) {
      this.progress = progress;
      this.track.style.transform = `translate3d(${-progress * 100}%,0,0)`;
      this.onProgress && this.onProgress(progress);
    }
    go(index, velocity) {
      const target = M.clamp(index, 0, this.count - 1);
      const changed = target !== this.index;
      this.index = target;
      this.spring.value = this.progress;
      this.spring.to(target, { velocity: velocity || 0 });
      if (changed) this.onChange && this.onChange(target);
    }
    candidate() {
      let startProgress = 0;
      return {
        axis: 'x',
        start: () => { this.spring.stop(); startProgress = this.progress; },
        move: (dx) => {
          const width = this.width();
          let next = startProgress - dx / width;
          const maxIndex = this.count - 1;
          if (next < 0) next = -M.rubberband(-next * width, width) / width;
          if (next > maxIndex) next = maxIndex + M.rubberband((next - maxIndex) * width, width) / width;
          this.apply(next);
        },
        end: (vx) => {
          const width = this.width();
          const projected = this.progress - M.project(vx) / width;
          const base = Math.round(startProgress);
          const target = M.clamp(Math.round(projected), base - 1, base + 1);
          this.go(target, -vx / width);
        },
        cancel: () => this.go(this.index),
      };
    }
  }
  AW.Pager = Pager;

  // ---------------- 导航栈 ----------------
  const Nav = (AW.Nav = {});
  let screen;
  let stackEl;
  let rootLayer;
  let tabbar;
  const visual = []; // 视觉上的层：root 之上依次是 push 进来的页面（包括正在退出的）
  const logical = []; // 逻辑栈：不含正在退出的页面
  const tabPages = {};
  let pidSeq = 0;
  Nav.currentTab = 'discover';
  const TABS = [
    { name: 'discover', label: '发现', icon: 'compass' },
    { name: 'subs', label: '订阅', icon: 'stack', needsLogin: true },
    { name: 'library', label: '库', icon: 'books' },
    { name: 'me', label: '我的', icon: 'user-circle' },
  ];
  const unreadCount = () => AW.UI.unreadMessages() + AW.UI.unreadNotifications();
  const visibleTabs = () => TABS.filter((tab) => !tab.needsLogin || AW.loggedIn());

  const makePage = (name, params = {}) => ({ pid: ++pidSeq, name, params, def: AW.screens[name], state: {}, cleanup: [] });

  /** 渲染一个页面；重绘时保留各滚动容器的位置，以及下拉露出的距离和正在进行的刷新 */
  const renderPage = (page) => {
    const scrollers = [...page.el.querySelectorAll('.scroller, .sheet-body')].map((el) => ({ el, top: el.scrollTop }));
    page.cleanup.forEach((fn) => fn());
    page.cleanup = [];
    page.el.innerHTML = page.def.render(page);
    page.def.mount && page.def.mount(page);
    [...page.el.querySelectorAll('.scroller, .sheet-body')].forEach((el, i) => {
      const before = scrollers[i];
      if (!before) return;
      if (before.top) el.scrollTop = before.top;
      Scroll.carryOver(before.el, el);
    });
  };
  Nav.render = renderPage;

  Nav.pageOf = (element) => {
    const host = element && element.closest('[data-pid]');
    if (!host) return null;
    const pid = Number(host.dataset.pid);
    return [...visual, ...Object.values(tabPages)].find((page) => page.pid === pid) || null;
  };
  Nav.top = () => logical[logical.length - 1] || tabPages[Nav.currentTab];
  Nav.depth = () => logical.length;
  Nav.tabPage = (name) => tabPages[name];

  const layerTransform = (page) => {
    if (page.pb && !M.reduced()) {
      const { p, side } = page.pb;
      const dir = side === 'left' ? 1 : -1;
      if (page.leaving) {
        const out = M.clamp((page.ownX || 0) / SCREEN_W, 0, 1);
        const scale = (1 - 0.1 * p) * (1 - 0.08 * out);
        const tx = dir * (18 * p + 64 * out);
        page.layer.style.transform = `translate3d(${tx.toFixed(1)}px,0,0) scale(${scale.toFixed(4)})`;
        page.layer.style.borderRadius = `${(28 * Math.max(p, out)).toFixed(1)}px`;
        page.layer.style.overflow = 'hidden';
        page.layer.style.opacity = M.clamp(1 - out * 1.35, 0, 1).toFixed(3);
        return;
      }
      const active = p > 0.001;
      const scale = 1 - 0.1 * p;
      const tx = dir * 18 * p;
      page.layer.style.transform = active ? `translate3d(${tx.toFixed(1)}px,0,0) scale(${scale.toFixed(4)})` : '';
      page.layer.style.borderRadius = active ? `${(28 * p).toFixed(1)}px` : '';
      page.layer.style.overflow = active ? 'hidden' : '';
      return;
    }
    const x = (page.ownX || 0) + (page.parallax || 0);
    page.layer.style.transform = x ? `translate3d(${x.toFixed(1)}px,0,0)` : '';
    page.layer.style.borderRadius = '';
    page.layer.style.overflow = '';
  };

  const belowOf = (page) => {
    const index = visual.indexOf(page);
    return index > 0 ? visual[index - 1] : index === 0 ? rootEntry : null;
  };
  let rootEntry;

  /** Android 预测性返回：拖动边缘时按进度 p（0→1）缩放顶层页至 0.90、圆角渐增至 28px 并微移 */
  const applyPredictive = (page, p, side) => {
    const clamped = M.clamp(p, 0, 1);
    page.pb = clamped > 0.001 ? { p: clamped, side } : null;
    if (M.reduced()) {
      page.layer.style.opacity = clamped > 0.001 ? (1 - clamped * 0.25).toFixed(3) : '';
      layerTransform(page);
    } else {
      page.layer.style.opacity = '';
      layerTransform(page);
      page.layer.classList.toggle('has-edge-shadow', clamped > 0.01);
    }
    const below = belowOf(page);
    if (below) {
      if (clamped > 0.001) below.layer.classList.remove('covered');
      else if (!page.leaving && !(page.ownX || 0)) below.layer.classList.add('covered');
      below.parallax = 0;
      layerTransform(below);
      const dim = below.layer.querySelector(':scope > .dim');
      if (dim) {
        const maxDim = AW.effectiveTheme() === 'dark' ? 0.3 : 0.12;
        dim.style.opacity = clamped > 0.001 ? ((1 - clamped * 0.65) * maxDim).toFixed(3) : '0';
      }
    }
    Nav.updateChrome();
  };

  const applyX = (page, x) => {
    page.ownX = x;
    const progress = M.clamp(1 - x / SCREEN_W, 0, 1);
    if (page.pb && page.leaving) {
      if (M.reduced()) {
        page.layer.style.opacity = progress.toFixed(3);
      } else {
        layerTransform(page);
      }
      const below = belowOf(page);
      if (below) {
        below.layer.classList.remove('covered');
        below.parallax = 0;
        layerTransform(below);
        const dim = below.layer.querySelector(':scope > .dim');
        if (dim) {
          const maxDim = AW.effectiveTheme() === 'dark' ? 0.3 : 0.12;
          dim.style.opacity = (progress * (1 - page.pb.p * 0.65) * maxDim).toFixed(3);
        }
      }
      Nav.updateChrome();
      return;
    }
    if (M.reduced()) {
      page.layer.style.opacity = progress.toFixed(3);
      page.ownX = 0;
      layerTransform(page);
    } else {
      // M3 Shared Axis X 风格：平滑推入叠加轻柔淡入，落定后清空内联 opacity
      page.layer.style.opacity = x > 0.5 ? M.clamp(progress * 1.4, 0, 1).toFixed(3) : '';
      layerTransform(page);
      page.layer.classList.toggle('has-edge-shadow', x > 0.5);
    }
    const below = belowOf(page);
    if (below) {
      below.layer.classList.remove('covered');
      below.parallax = M.reduced() ? 0 : -(SCREEN_W - x) * PARALLAX * (x < SCREEN_W ? 1 : 0);
      layerTransform(below);
      const dim = below.layer.querySelector(':scope > .dim');
      if (dim) dim.style.opacity = (progress * (AW.effectiveTheme() === 'dark' ? 0.3 : 0.12)).toFixed(3);
    }
    Nav.updateChrome();
  };

  /** 页面彻底离开：从可见栈移走、执行清理、删掉图层 */
  const discard = (page) => {
    page.spring.stop();
    page.pbSpring && page.pbSpring.stop();
    const index = visual.indexOf(page);
    if (index >= 0) visual.splice(index, 1);
    page.cleanup.forEach((fn) => fn());
    page.def.onLeave && page.def.onLeave(page);
    page.layer.remove();
  };

  const settle = (page) => {
    if (page.leaving) {
      const below = belowOf(page);
      if (below) {
        below.parallax = 0;
        layerTransform(below);
        const dim = below.layer.querySelector(':scope > .dim');
        if (dim) dim.style.opacity = '0';
      }
      discard(page);
    } else {
      const below = belowOf(page);
      if (below && page.ownX === 0 && !page.pb) below.layer.classList.add('covered');
      page.layer.style.opacity = '';
      page.layer.classList.remove('has-edge-shadow');
    }
    Nav.updateChrome();
  };

  /** 推入新页面：M3 共享轴风格顺滑推入，下层页面轻微视差后退并变暗 */
  Nav.push = (name, params = {}, { instant = false, state = {} } = {}) => {
    const covered = Nav.top();
    if (covered && covered.def.onCover) covered.def.onCover(covered);
    const page = makePage(name, params);
    page.state = state;
    page.layer = document.createElement('section');
    page.layer.className = `layer ${page.def.layerClass || ''}`;
    page.layer.dataset.pid = page.pid;
    page.el = document.createElement('div');
    page.el.className = 'page-host';
    page.el.style.cssText = 'position:absolute;inset:0';
    page.layer.append(page.el, Object.assign(document.createElement('div'), { className: 'dim' }));
    stackEl.append(page.layer);
    renderPage(page);
    visual.push(page);
    logical.push(page);
    page.spring = new M.Spring({ value: SCREEN_W, ...M.SPRINGS.page, precision: 0.2, onUpdate: (x) => applyX(page, x), onRest: () => settle(page) });
    if (instant) page.spring.jump(0);
    else {
      applyX(page, SCREEN_W);
      page.spring.to(0);
    }
    page.def.onShow && page.def.onShow(page);
    return page;
  };

  /**
   * 弹出顶层页面；velocity 来自边缘手势，交给弹簧继续走完。
   * count 大于 1 时一次退多层：中间的页面直接移走，只有最上面一层滑出。
   */
  Nav.pop = (velocity = 0, { count = 1 } = {}) => {
    const page = logical.pop();
    if (!page) return false;
    // 退出的页面里正在输入：键盘和页面一起开始退场，不等页面滑出才收
    if (page.el.contains(document.activeElement)) document.activeElement.blur();
    page.pbSpring && page.pbSpring.stop();
    for (let i = 1; i < count && logical.length; i++) discard(logical.pop());
    page.leaving = true;
    page.spring.to(SCREEN_W, { velocity });
    const below = Nav.top();
    below && below.def && below.def.onShow && below.def.onShow(below);
    return true;
  };

  /** 顶层页面自己要先处理的返回（退出多选、关掉行内搜索），由页面定义里的 ownBack(page) 给出；没有时是 null */
  const ownBack = () => {
    const page = Nav.top();
    return (page.def.ownBack && page.def.ownBack(page)) || null;
  };
  /** 此刻返回会不会直接退出顶层页面，判断顺序和 Nav.back 一致。会退出时，边缘手势才让页面跟着手指走 */
  const backLeavesPage = () => logical.length > 0 && !AW.Keyboard.isOpen() && !AW.UI.hasOverlay() && !AW.Player.fullscreen && !ownBack();

  /** 系统返回：键盘开着时先收键盘，再关浮层，再退出全屏，再交给页面自己处理，再退页面，最后回到「发现」 */
  Nav.back = () => {
    if (AW.Boot && AW.Boot.blocking()) return;
    if (AW.Keyboard && AW.Keyboard.dismiss()) return;
    if (AW.UI && AW.UI.closeTop()) return;
    if (AW.Player && AW.Player.fullscreen) { AW.Player.exitFullscreen(); return; }
    const handle = ownBack();
    if (handle) { handle(); return; }
    if (Nav.pop()) return;
    if (Nav.currentTab !== 'discover') Nav.switchTab('discover');
  };

  Nav.replaceTop = (name, params) => {
    const page = Nav.top();
    if (!page || !logical.length) return;
    page.params = params;
    page.state = {};
    renderPage(page);
    page.def.onShow && page.def.onShow(page);
  };

  /** 设置或登录状态变化后重绘所有页面；except 指定的页面跳过 */
  Nav.refreshAll = (except) => {
    if (!AW.loggedIn() && Nav.currentTab === 'subs') Nav.currentTab = 'discover';
    renderTabbar();
    for (const page of Object.values(tabPages)) if (page !== except) renderPage(page);
    for (const page of visual) if (!page.leaving && page !== except) renderPage(page);
    Nav.switchTab(Nav.currentTab, { silent: true });
  };

  /** 状态栏颜色跟随最上面那一层，转场时取过半的那一层 */
  Nav.updateChrome = () => {
    if (!screen) return;
    let top = tabPages[Nav.currentTab];
    for (const page of visual) {
      if ((page.ownX || 0) < SCREEN_W / 2 && !(M.reduced() && page.leaving)) top = page;
    }
    // darkCover：页面上盖着黑底的大图预览
    const style = top && top.darkCover ? 'light' : top && top.def.statusBar ? top.def.statusBar(top) : 'auto';
    screen.classList.toggle('sb-light', style === 'light');
    screen.classList.toggle('sb-dark', style === 'dark');
  };

  // ---------------- 一级页与贴底 M3 NavigationBar ----------------
  const renderTabbar = () => {
    const tabs = visibleTabs();
    // 私信和通知的入口在「我的」里，有未读时在这个标签上提示
    const hasUnread = AW.loggedIn() && unreadCount() > 0;
    tabbar.innerHTML = tabs
      .map((tab) => `<button class="tab" data-tab="${tab.name}"><span class="tab-pill">${AW.icon(tab.icon)}${AW.icon(tab.icon, 'fill')}</span><span>${tab.label}</span>${tab.name === 'me' && hasUnread ? '<i class="tab-dot"></i>' : ''}</button>`)
      .join('');
    tabbar.style.setProperty('--tabs', tabs.length);
    tabbar.querySelectorAll('.tab').forEach((button) => {
      const active = button.dataset.tab === Nav.currentTab;
      button.classList.toggle('on', active);
      button.setAttribute('aria-current', active ? 'page' : 'false');
    });
  };

  /**
   * 底栏按住选中的标签可以左右拖：指示胶囊 1:1 跟手、两端橡皮筋，松手按动量落到最近的标签并切过去。
   * 平时胶囊画在各个标签自己身上（点按时从中间展开），拖动时换成底栏上单独的一颗，落定后再换回来。
   */
  const bindTabbarDrag = () => {
    const pill = document.createElement('span');
    pill.className = 'tab-drag-pill';
    const tabs = () => [...tabbar.querySelectorAll('.tab')];
    const restX = (tab) => tab.offsetLeft + tab.querySelector('.tab-pill').offsetLeft;
    const nearestTo = (x) => tabs().reduce((best, tab) => (Math.abs(restX(tab) - x) < Math.abs(restX(best) - x) ? tab : best));
    const spring = new M.Spring({ ...M.SPRINGS.control, precision: 0.2, onUpdate: (x) => { pill.style.transform = `translate3d(${x.toFixed(2)}px,0,0)`; } });
    const settle = () => {
      spring.stop();
      pill.remove();
      AW.UI.swapWithoutTransition(tabbar, 'is-dragging');
    };
    tabbar.gestureCtl = {
      candidate: (target) => {
        const pressed = target.closest('.tab');
        let startX = 0;
        const drop = (tab, velocity) => {
          spring.to(restX(tab), { velocity, damping: M.releaseDamping(velocity), onRest: settle });
          // 拖一圈又放回原来的标签，只归位；不算再点一次，不回顶
          if (tab.dataset.tab !== Nav.currentTab) Nav.switchTab(tab.dataset.tab);
          else tabs().forEach((item) => item.classList.toggle('on', item === tab));
        };
        return {
          axis: 'x',
          accepts: () => !!pressed && pressed.dataset.tab === Nav.currentTab,
          start: () => {
            startX = pill.isConnected ? spring.value : restX(pressed);
            pill.style.top = `${pressed.offsetTop + pressed.querySelector('.tab-pill').offsetTop}px`;
            tabbar.prepend(pill);
            tabbar.classList.add('is-dragging');
            spring.set(startX);
          },
          move: (dx) => {
            const all = tabs();
            const min = restX(all[0]);
            const max = restX(all[all.length - 1]);
            let x = startX + dx;
            if (x < min) x = min - M.rubberband(min - x, 120);
            if (x > max) x = max + M.rubberband(x - max, 120);
            spring.set(x);
            const nearest = nearestTo(x);
            all.forEach((tab) => tab.classList.toggle('on', tab === nearest));
          },
          end: (vx) => { M.haptic('tick'); drop(nearestTo(spring.value + M.project(vx, 0.97)), vx); },
          cancel: () => drop(tabs().find((tab) => tab.dataset.tab === Nav.currentTab), 0),
        };
      },
    };
    tabbar.addEventListener('click', (event) => {
      const button = event.target.closest('.tab[data-tab]');
      if (!button) return;
      if (pill.isConnected) settle();
      M.haptic('tick');
      Nav.switchTab(button.dataset.tab);
    });
  };

  Nav.switchTab = (name, { silent = false } = {}) => {
    if (!tabPages[name]) return;
    const reselect = name === Nav.currentTab && !silent;
    Nav.currentTab = name;
    for (const [tabName, page] of Object.entries(tabPages)) page.el.classList.toggle('inactive', tabName !== name);
    tabbar.querySelectorAll('.tab').forEach((button) => {
      const active = button.dataset.tab === name;
      button.classList.toggle('on', active);
      button.setAttribute('aria-current', active ? 'page' : 'false');
    });
    const page = tabPages[name];
    if (reselect) {
      const scroller = page.el.querySelector('.pager-page.current .scroller, .scroller');
      if (scroller) Scroll.to(scroller, 0);
      page.header && page.header.show();
    }
    if (!silent) page.def.onShow && page.def.onShow(page);
    Nav.updateChrome();
  };

  // ---------------- 手势仲裁 ----------------
  const G = { active: null, suppressClick: false, afterPress: [] };
  /**
   * 会重绘页面的操作放在这里做：手指还按着就等松手、这一下点按处理完再做，免得正按着的按钮被换掉、点按丢失；没按着时立即做。
   * @param {() => void} callback 要做的操作
   */
  Nav.afterPress = (callback) => { if (G.active) G.afterPress.push(callback); else callback(); };
  // 能被手指（原型里是鼠标）拖动滚动的容器；抽屉里的候选面板（.search-panel）嵌在抽屉内容里，按最里层的那个算
  const SCROLLABLE = '.scroller, .sheet-body, .alert-scroll, .search-panel';
  const localPoint = (event) => {
    const rect = screen.getBoundingClientRect();
    return { x: (event.clientX - rect.left) / Device.scale, y: (event.clientY - rect.top) / Device.scale };
  };
  const pressableSelector = '[data-act], .cell, .vrow, .prow-item, .vcard, .icard, .sug-row, .dr-tab, button, .chip';
  /** 离手指最近的那一层说了算：可按的元素按下即反馈；带 data-nopress 的元素自己没有反馈，也挡住外层（比如行里的拖动把手） */
  const pressableAt = (target) => {
    const nearest = target.closest(`[data-nopress], ${pressableSelector}`);
    return nearest && !nearest.matches('[data-nopress]') ? nearest : null;
  };

  // Android 系统返回手势：边缘拉出一个跟手的返回胶囊（back-hint-knob）
  const backHint = () => document.querySelector('.back-hint');
  const hintSpring = new M.Spring({ value: 0, ...M.SPRINGS.control, precision: 0.2, onUpdate: (value) => placeHint(value) });
  let hintSide = 'left';
  const placeHint = (pull) => {
    const hint = backHint();
    if (!hint) return;
    const shown = Math.min(pull, 64);
    hint.style.opacity = M.clamp(pull / 40, 0, 1).toFixed(3);
    hint.style.left = hintSide === 'left' ? '0px' : '';
    hint.style.right = hintSide === 'right' ? '0px' : '';
    hint.style.transform = `translate3d(${hintSide === 'left' ? shown - 40 : 40 - shown}px,0,0) scale(${0.7 + M.clamp(pull / 64, 0, 1) * 0.3})`;
    const iconEl = hint.querySelector('i');
    if (iconEl) iconEl.style.transform = `rotate(${hintSide === 'left' ? 0 : 180}deg)`;
  };

  const edgeCandidate = (side, y) => {
    const hint = backHint();
    if (backLeavesPage()) {
      const page = logical[logical.length - 1];
      let startPull = 0;
      const snapBack = () => {
        const from = page.pb ? page.pb.p : 0;
        if (from <= 0.001) { applyPredictive(page, 0, side); return; }
        page.pbSpring ??= new M.Spring({ value: from, ...M.SPRINGS.page, precision: 0.002, onUpdate: (value) => applyPredictive(page, value, side) });
        page.pbSpring.onUpdate = (value) => applyPredictive(page, value, side);
        page.pbSpring.value = from;
        page.pbSpring.velocity = 0;
        page.pbSpring.to(0);
      };
      return {
        axis: 'x',
        accepts: (dx) => (side === 'left' ? dx > 0 : dx < 0),
        start() {
          page.spring.stop();
          page.pbSpring && page.pbSpring.stop();
          hintSide = side;
          hintSpring.stop();
          if (hint) hint.style.top = `${M.clamp(y - 60, 60, 700)}px`;
          startPull = page.pb ? page.pb.p * 140 : 0;
        },
        move(dx) {
          const pull = Math.max(0, startPull + (side === 'left' ? dx : -dx));
          const progress = M.clamp(M.rubberband(pull, 320, 0.85) / 140, 0, 1);
          applyPredictive(page, progress, side);
          hintSpring.set(M.rubberband(pull, 300, 0.9));
        },
        end(vx) {
          const inwardVelocity = side === 'left' ? vx : -vx;
          const currentP = page.pb ? page.pb.p : 0;
          const projected = currentP + M.project(inwardVelocity, 0.99) / 260;
          hintSpring.to(0);
          if ((projected > 0.48 || inwardVelocity > 650) && logical[logical.length - 1] === page) {
            M.haptic('commit');
            Nav.pop(Math.max(0, inwardVelocity));
          } else {
            snapBack();
          }
        },
        cancel() {
          hintSpring.to(0);
          snapBack();
        },
      };
    }
    // 按下的地方可能已经让键盘收起了（点空白收键盘），这一次返回仍然只算收键盘
    const keyboardOpen = AW.Keyboard.isOpen();
    return {
      axis: 'x',
      accepts: (dx) => (side === 'left' ? dx > 0 : dx < 0),
      start() {
        hintSide = side;
        hintSpring.stop();
        if (hint) hint.style.top = `${M.clamp(y - 60, 60, 700)}px`;
      },
      move(dx) { hintSpring.set(M.rubberband(Math.abs(dx), 300, 0.9)); },
      end(vx) {
        const pull = hintSpring.value + M.project(Math.abs(vx), 0.99) * 0.2;
        hintSpring.to(0);
        if (pull <= 48) return;
        M.haptic();
        if (keyboardOpen) AW.Keyboard.dismiss(); else Nav.back();
      },
      cancel() { hintSpring.to(0); },
    };
  };

  const collectCandidates = (event, point, target) => {
    const list = [];
    const landscape = screen.classList.contains('landscape');
    if (!landscape && !(AW.Boot && AW.Boot.blocking())) {
      if (point.x < EDGE) list.push(edgeCandidate('left', point.y));
      else if (point.x > SCREEN_W - EDGE) list.push(edgeCandidate('right', point.y));
    }
    // 自带手势的元素（左滑操作行、月历翻页、滚轮、分段按钮、标签页、底栏）挂 gestureCtl；只取离手指最近的一个，排在抽屉和滚动前面
    for (let node = target; node && node !== screen; node = node.parentElement) {
      if (node.gestureCtl) { list.push(node.gestureCtl.candidate(target)); break; }
    }
    // 横排货架嵌在分页器里（视频页「简介 | 评论」）：先滚货架，所以排在分页器前面
    const hscroll = event.pointerType === 'mouse' && target.closest('.chips.scroll, .hscroll');
    if (hscroll) list.push(mouseHScrollCandidate(hscroll));
    const pager = target.closest('.pager');
    if (pager && pager.pagerCtl && !pager.pagerCtl.locked) list.push(pager.pagerCtl.candidate());
    const sheet = target.closest('.sheet');
    if (sheet && sheet.sheetCtl) {
      const candidate = sheet.sheetCtl.candidate(target);
      if (candidate) list.push(candidate);
    }
    if (event.pointerType === 'mouse') {
      const scroller = target.closest(SCROLLABLE);
      if (scroller) list.push(mouseScrollCandidate(scroller));
    }
    return list;
  };

  // ---------------- M3 Ripple 水波纹与按压反馈 ----------------
  const RIPPLE_SKIP = '.switch, .pl-btn, .date-clear, .fold-text-toggle, input, textarea';
  const activeRipples = new Set();
  const fadeRipple = (ripple) => {
    if (!ripple || ripple._fading) return;
    ripple._fading = true;
    activeRipples.delete(ripple);
    ripple.classList.add('is-fading');
    setTimeout(() => ripple.parentElement.remove(), 240);
  };
  const releaseRipples = () => {
    for (const ripple of [...activeRipples]) {
      const elapsed = performance.now() - ripple._born;
      const wait = M.reduced() ? 120 : Math.max(0, 180 - elapsed);
      if (wait > 0) setTimeout(() => fadeRipple(ripple), wait);
      else fadeRipple(ripple);
    }
  };
  const spawnRipple = (pressable, clientX, clientY) => {
    if (!pressable || pressable.matches(RIPPLE_SKIP) || pressable.disabled) return;
    // 底部导航栏标签的涟漪落在 .tab-pill 指示胶囊内，符合 M3 NavigationBar 规范
    const host = pressable.classList.contains('tab')
      ? pressable.querySelector('.tab-pill') || pressable
      : pressable;
    if (!host || getComputedStyle(host).position === 'static') return;
    const rect = host.getBoundingClientRect();
    if (!rect.width || !rect.height) return;
    const x = (clientX - rect.left) / Device.scale;
    const y = (clientY - rect.top) / Device.scale;
    const width = rect.width / Device.scale;
    const height = rect.height / Device.scale;
    const radius = Math.hypot(Math.max(x, width - x), Math.max(y, height - y));
    const size = Math.ceil(radius * 2);
    const ripple = document.createElement('span');
    ripple.className = 'm3-ripple';
    ripple._born = performance.now();
    // CSS 以 transform: translate(-50%, -50%) 居中，因此 left/top 直接传点击坐标
    ripple.style.width = `${size}px`;
    ripple.style.height = `${size}px`;
    ripple.style.left = `${x.toFixed(1)}px`;
    ripple.style.top = `${y.toFixed(1)}px`;
    // 单独一层来裁，不裁按钮本身，原因见 .m3-ripple-clip
    const clip = document.createElement('span');
    clip.className = 'm3-ripple-clip';
    clip.append(ripple);
    host.append(clip);
    activeRipples.add(ripple);
    // 兜底清理：避免页面切换或异常中断时残留 DOM
    setTimeout(() => fadeRipple(ripple), 720);
  };

  // 滚动区里等着出反馈的那一项（见 M.GESTURE.pressDelayMs）
  let pendingPress = null;
  let pressTimer = 0;
  const clearPress = () => {
    clearTimeout(pressTimer);
    pendingPress = null;
    screen.querySelectorAll('.is-pressed').forEach((element) => element.classList.remove('is-pressed'));
    releaseRipples();
  };
  /**
   * 按下反馈：滚动区外的按钮（导航栏、底栏、顶栏工具行）按下即出按压态与 M3 水波纹；
   * 滚动区里的项推迟 100ms，这段时间里判定成滚动就什么都不出现，免得误闪。
   */
  const pressDown = (pressable, inScroller, clientX, clientY) => {
    if (!inScroller) {
      pressable.classList.add('is-pressed');
      spawnRipple(pressable, clientX, clientY);
      return;
    }
    pendingPress = { el: pressable, clientX, clientY };
    pressTimer = setTimeout(() => {
      const target = pendingPress;
      pendingPress = null;
      if (target && screen.contains(target.el)) {
        target.el.classList.add('is-pressed');
        spawnRipple(target.el, target.clientX, target.clientY);
      }
    }, M.GESTURE.pressDelayMs);
  };
  /** 点得比推迟时长还快：抬手时补上按压态与 M3 水波纹，随后淡出清理 */
  const pressTap = () => {
    const target = pendingPress;
    clearPress();
    if (!target || !screen.contains(target.el)) return;
    target.el.classList.add('is-pressed');
    spawnRipple(target.el, target.clientX, target.clientY);
    setTimeout(() => {
      target.el.classList.remove('is-pressed');
      releaseRipples();
    }, parseFloat(getComputedStyle(screen).getPropertyValue('--dur-press')) || 80);
  };

  const onPointerDown = (event) => {
    if (event.button !== 0 || G.active) return;
    G.suppressClick = false;
    const target = event.target;
    const point = localPoint(event);
    // 按下即反馈，不等松手（滚动区里的项推迟 100ms，见 pressDown）
    const pressable = pressableAt(target);
    const scroller = target.closest(SCROLLABLE);
    if (pressable && screen.contains(pressable)) pressDown(pressable, !!scroller, event.clientX, event.clientY);
    // 抓住正在惯性滚动的列表：这一下只是停住，不算点按
    if (scroller && (scroller._momentum || (scroller._overSpring && scroller._overSpring.running) || (scroller._scrollSpring && scroller._scrollSpring.running))) {
      Scroll.stop(scroller);
      clearPress();
      G.suppressClick = true;
    }
    const tracker = new M.VelocityTracker();
    tracker.add(point.x, point.y);
    G.active = { id: event.pointerId, scroller, x0: point.x, y0: point.y, tracker, claimed: null, decided: false, candidates: collectCandidates(event, point, target), slopX: 0, slopY: 0 };
    window.addEventListener('pointermove', onPointerMove);
    window.addEventListener('pointerup', onPointerUp);
    window.addEventListener('pointercancel', onPointerCancel);
  };

  const onPointerMove = (event) => {
    const active = G.active;
    if (!active || event.pointerId !== active.id) return;
    const point = localPoint(event);
    active.tracker.add(point.x, point.y);
    const dx = point.x - active.x0;
    const dy = point.y - active.y0;
    if (!active.decided) {
      if (Math.hypot(dx, dy) < M.GESTURE.slop) return;
      active.decided = true;
      G.suppressClick = true;
      clearPress();
      const axis = Math.abs(dx) > Math.abs(dy) ? 'x' : 'y';
      // axis 为 'any' 的候选（长按抬起后拖动的行）不限方向
      active.claimed = active.candidates.find((candidate) => (candidate.axis === axis || candidate.axis === 'any') && (!candidate.accepts || candidate.accepts(dx, dy))) || null;
      if (!active.claimed) return;
      active.slopX = dx;
      active.slopY = dy;
      active.claimed.start && active.claimed.start();
      try { screen.setPointerCapture(event.pointerId); } catch (error) { /* 指针已结束 */ }
    }
    if (active.claimed) active.claimed.move(dx - active.slopX, dy - active.slopY);
  };

  /** 回弹到一半被按住又没拖动（或手势给了别人）：松手后接着收回去，不会停在半路 */
  const resumeBounce = (scroller, velocity) => {
    if (scroller && scroller._over && !scroller._overSpring.running) overscrollSpring(scroller).to(restingOverscroll(scroller), { velocity });
  };

  const finish = () => {
    window.removeEventListener('pointermove', onPointerMove);
    window.removeEventListener('pointerup', onPointerUp);
    window.removeEventListener('pointercancel', onPointerCancel);
    G.active = null;
    // click 紧跟在 pointerup 后面派发，等它处理完
    setTimeout(() => G.afterPress.splice(0).forEach((callback) => callback()), 0);
  };
  const onPointerUp = (event) => {
    const active = G.active;
    if (!active || event.pointerId !== active.id) return;
    const velocity = active.tracker.velocity();
    if (active.claimed) active.claimed.end(velocity.x, velocity.y);
    resumeBounce(active.scroller, 0);
    if (pendingPress && !active.decided) pressTap();
    else requestAnimationFrame(clearPress);
    finish();
    // 拖动后紧跟的 click 在本轮事件里就会到；没到的话也不能一直压着，否则会吞掉之后键盘触发的点击
    if (G.suppressClick) setTimeout(() => { G.suppressClick = false; }, 0);
  };
  const onPointerCancel = (event) => {
    const active = G.active;
    if (!active || event.pointerId !== active.id) return;
    if (active.claimed && active.claimed.cancel) active.claimed.cancel();
    resumeBounce(active.scroller, 0);
    clearPress();
    finish();
  };

  const onClick = (event) => {
    if (G.suppressClick) {
      G.suppressClick = false;
      event.stopPropagation();
      event.preventDefault();
      return;
    }
    const actionEl = event.target.closest('[data-act]');
    if (!actionEl || !screen.contains(actionEl)) return;
    const handler = AW.actions[actionEl.dataset.act];
    if (!handler) { console.warn('未定义的动作', actionEl.dataset.act); return; }
    event.preventDefault();
    handler(actionEl, event, Nav.pageOf(actionEl));
  };

  Nav.suppressNextClick = () => {
    G.suppressClick = true;
    setTimeout(() => { G.suppressClick = false; }, 0);
  };
  /** 这个指针是否落在 Android 返回手势的边缘区域（横屏全屏时不算） */
  Nav.isEdgePoint = (event) => {
    if (screen.classList.contains('landscape')) return false;
    const { x } = localPoint(event);
    return x < EDGE || x > SCREEN_W - EDGE;
  };

  // ---------------- 启动 ----------------
  Nav.init = () => {
    screen = document.getElementById('screen');
    stackEl = document.getElementById('stack');
    rootLayer = document.createElement('section');
    rootLayer.className = 'layer root';
    rootEntry = { layer: rootLayer, def: {}, ownX: 0, parallax: 0 };
    tabbar = document.createElement('nav');
    tabbar.className = 'tabbar';
    tabbar.setAttribute('aria-label', '主导航');
    for (const tab of TABS) {
      const page = makePage(tab.name);
      page.el = document.createElement('div');
      page.el.className = `tabpage ${page.def.layerClass || ''}`;
      page.el.dataset.pid = page.pid;
      page.layer = rootLayer;
      tabPages[tab.name] = page;
      rootLayer.append(page.el);
    }
    rootLayer.append(tabbar, Object.assign(document.createElement('div'), { className: 'dim' }));
    stackEl.append(rootLayer);
    for (const page of Object.values(tabPages)) renderPage(page);
    bindTabbarDrag();
    renderTabbar();
    Nav.switchTab(Nav.currentTab, { silent: true });

    screen.addEventListener('pointerdown', onPointerDown);
    screen.addEventListener('click', onClick, true);
    screen.addEventListener('wheel', (event) => {
      const scroller = event.target.closest(SCROLLABLE);
      if (!scroller) return;
      // 滚轮接管滚动，但回弹照常走完（不给速度，沿用当时的）
      Scroll.stop(scroller);
      resumeBounce(scroller);
    }, { passive: true });
    // 单按拖动是滚动，不选字，和手机一样；否则从简介、评论文字上起手会选中文字，再拖就成了「拖走文字」，滚不动。双击照常选词
    let pressCount = 0;
    screen.addEventListener('mousedown', (event) => { pressCount = event.detail; }, true);
    screen.addEventListener('selectstart', (event) => {
      const origin = event.target.nodeType === Node.TEXT_NODE ? event.target.parentElement : event.target;
      if (pressCount === 1 && !origin.closest('input, textarea')) event.preventDefault();
    });
    window.addEventListener('keydown', (event) => {
      if (event.key === 'Escape') { event.preventDefault(); Nav.back(); }
    });
  };

  /** 关掉所有浮层和全屏，页面栈清空，只剩一级页 */
  const clearStack = () => {
    AW.UI.closeAll();
    AW.Player && AW.Player.exitFullscreen(true);
    // discard 会先停掉转场弹簧：否则正在退出的页面落定时还会回头改 visual，误删别的页面
    while (visual.length) discard(visual[visual.length - 1]);
    logical.length = 0;
    rootEntry.parallax = 0;
    layerTransform(rootEntry);
    rootLayer.classList.remove('covered');
    rootLayer.querySelector(':scope > .dim').style.opacity = 0;
  };

  const scrollersOf = (page) => [...page.el.querySelectorAll('.scroller')];
  const describePage = (page) => ({ name: page.name, params: page.params, state: page.state, scrolls: scrollersOf(page).map((element) => element.scrollTop) });
  const restoreScrolls = (page, scrolls) => scrollersOf(page).forEach((element, i) => { element.scrollTop = scrolls[i] || 0; });
  /** 记下当前标签、各一级页和页面栈的状态与滚动位置，切换界面风格时交给另一套风格（js/handoff.js） */
  Nav.snapshot = () => ({ tab: Nav.currentTab, tabs: Object.values(tabPages).map(describePage), stack: logical.map(describePage) });
  /** 按 Nav.snapshot 的结果原样恢复，不播转场 */
  Nav.restore = ({ tab, tabs, stack }) => {
    clearStack();
    tabs.forEach(({ name, state, scrolls }) => {
      const page = tabPages[name];
      page.state = state;
      renderPage(page);
      restoreScrolls(page, scrolls);
    });
    Nav.switchTab(tab, { silent: true });
    stack.forEach(({ name, params, state, scrolls }) => restoreScrolls(Nav.push(name, params, { instant: true, state }), scrolls));
    Nav.updateChrome();
  };

  /** 控制面板跳页：清空栈、切到对应标签，再无动画地推入目标页 */
  Nav.jump = ({ tab = 'discover', pages = [], then } = {}) => {
    clearStack();
    Nav.switchTab(tab, { silent: true });
    for (const [name, params] of pages) Nav.push(name, params, { instant: true });
    Nav.updateChrome();
    if (then) setTimeout(then, 60);
  };
})();
