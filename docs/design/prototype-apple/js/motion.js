/* 物理动效内核：弹簧、速度追踪、动量投射、橡皮筋。
   弹簧参数沿用 Apple 的两参数模型：damping（阻尼比，1 = 临界阻尼）与 response（响应时间，秒）。 */
(() => {
  const AW = (window.AW = window.AW || {});
  const M = (AW.M = {});

  const systemReduced = matchMedia('(prefers-reduced-motion: reduce)');
  M.settingsReduced = false;
  /** 是否处于「减少动态效果」：应用设置、控制面板模拟的系统设置、真实的系统设置任一开启即生效 */
  M.reduced = () => M.settingsReduced || systemReduced.matches;

  /**
   * 弹簧档位：同一种动效全站共用一组参数，组件里只写档位名，不写具体数值。
   * damping 1 是临界阻尼（不回弹）；只有带着动量松手的手势才回弹，见 M.releaseDamping。
   */
  M.SPRINGS = {
    // 页面级位移：推入返回、标签页左右滑、日历翻月、滚到指定位置、越界回弹、滚轮选择器、
    // 图片缩放与放大预览、列表入场、启动显现、设备旋转
    page: { response: 0.4, damping: 1 },
    // 从屏幕边缘滑入的面板：底部抽屉、图片信息抽屉、模拟软键盘
    sheet: { response: 0.36, damping: 1 },
    // 从按钮或屏幕中央弹出的浮层：菜单、警告框、Snackbar、回顶按钮；收起比弹出快，用 popupOut
    popup: { response: 0.3, damping: 1 },
    popupOut: { response: 0.22, damping: 1 },
    // 控件自身的滑块：分段控件、标签栏透镜、开关、左滑操作、进度条加粗、返回气泡
    control: { response: 0.32, damping: 1 },
    // 布局变化：行换位与让位、拖动落定、展开收起、顶栏收起
    layout: { response: 0.34, damping: 1 },
    // 只变透明度：播放器控件显隐、未读红点消失，以及减少动态效果时替代位移的淡入淡出
    fade: { response: 0.24, damping: 1 },
    // 拿起：拖动排序抬起、标签栏透镜按住放大、消息气泡长出
    lift: { response: 0.3, damping: 0.8 },
    // 庆祝式强调：点赞
    pop: { response: 0.4, damping: 0.5 },
    // 摇头：输入有误
    shake: { response: 0.3, damping: 0.25 },
  };

  /** 松手时的阻尼：甩出去（超过 300px/s）才带一点回弹，慢慢松手不回弹 */
  M.releaseDamping = (velocity) => (Math.abs(velocity) > 300 ? 0.8 : 1);

  M.clamp = (v, lo, hi) => Math.min(hi, Math.max(lo, v));
  M.lerp = (a, b, t) => a + (b - a) * t;

  /** Apple 示例代码里的动量投射：按速度推算手指松开后元素会停在哪里（d≈0.998 接近滚动减速） */
  M.project = (velocity, decelerationRate = 0.998) =>
    ((velocity / 1000) * decelerationRate) / (1 - decelerationRate);

  /** 橡皮筋阻尼：越过边界越多，跟手越少 */
  M.rubberband = (overshoot, dimension, constant = 0.55) =>
    (overshoot * dimension * constant) / (dimension + constant * Math.abs(overshoot));
  /** 橡皮筋反算：内容露出 offset 时手指实际拉过了多少。内容停在半路又被按住时从这里接着拉，不会猛地缩一截 */
  M.rubberbandInverse = (offset, dimension, constant = 0.55) =>
    (offset * dimension) / (constant * (dimension - Math.abs(offset)));
  /** 内容露出 offset 时，它的速度是手指速度的几倍（小于 1）；松手把内容自己的速度交给弹簧，拖动和回弹之间才没有接缝 */
  M.rubberbandSlope = (offset, dimension, constant = 0.55) =>
    constant * (1 - Math.abs(offset) / dimension) ** 2;

  /**
   * 震动按用途分档，同一种操作全站一样强；只在有意义的瞬间给（Apple：反馈要有因果、别滥用）。
   * tick 滑过一格（滚轮、分段、拖动换位）；select 选中或取消（勾选、开关、选日期）；
   * commit 提交或吸附到位（发送、点赞、关注、返回、下拉到位）；lift 长按拿起；error 出错
   */
  const HAPTIC_MS = { tick: 3, select: 5, commit: 8, lift: 10, error: 12 };
  M.haptic = (kind = 'commit') => {
    try { navigator.vibrate && navigator.vibrate(HAPTIC_MS[kind]); } catch (error) { /* 桌面浏览器不支持震动 */ }
  };

  /**
   * 手势判定，全站一致：移动超过 slop 才算拖动，按住 longPressMs 不动算长按；
   * 滚动区里的项按下后等 pressDelayMs 才给反馈（Android 的点按时长，Compose 的 clickable 在可滚动容器里同样推迟）
   */
  M.GESTURE = { slop: 8, longPressMs: 500, pressDelayMs: 100 };

  // 所有弹簧共用一个与显示器同步的时钟
  const activeSprings = new Set();
  let frameId = 0;
  let lastTime = 0;
  const tick = (now) => {
    // 按真实时间推进：掉帧时动画照样按时完成；上限只防标签页挂起后回来时的超大步长
    const dt = Math.min(0.25, Math.max(0.001, (now - lastTime) / 1000));
    lastTime = now;
    for (const spring of [...activeSprings]) spring.step(dt);
    frameId = activeSprings.size ? requestAnimationFrame(tick) : 0;
  };
  const schedule = (spring) => {
    activeSprings.add(spring);
    if (!frameId) {
      lastTime = performance.now();
      frameId = requestAnimationFrame(tick);
    }
  };

  /**
   * 可打断的弹簧。to() 总是从当前呈现值和当前速度出发，所以中途改目标不会跳帧，也不会撞墙式急停。
   * @param {object} options value 初值；response 响应时间（秒）与 damping 阻尼比，取自 M.SPRINGS 的档位；
   *   precision 静止判定精度；onUpdate(value, velocity) 每帧回调；onRest(value) 静止回调
   */
  class Spring {
    constructor({ value = 0, response, damping, precision = 0.1, onUpdate, onRest } = {}) {
      this.value = value;
      this.target = value;
      this.velocity = 0;
      this.baseResponse = response;
      this.baseDamping = damping;
      this.response = response;
      this.damping = damping;
      this.precision = precision;
      this.onUpdate = onUpdate;
      this.onRest = onRest;
      this.running = false;
    }

    /**
     * 改目标并开始动画；velocity 传入手势松开时的速度（单位/秒），实现拖动与动画之间无缝衔接。
     * response、damping 只对这一次动画生效（比如收起用 popupOut、甩出去用 M.releaseDamping），下一次回到档位值。
     */
    to(target, { velocity, response, damping, onRest } = {}) {
      this.target = target;
      if (velocity !== undefined) this.velocity = velocity;
      this.response = response ?? this.baseResponse;
      this.damping = damping ?? this.baseDamping;
      if (onRest !== undefined) this.restCallback = onRest;
      if (M.reduced() && !this.allowInReducedMotion) return this.jump(target);
      this.running = true;
      schedule(this);
      return this;
    }

    /** 手势 1:1 跟手：停掉动画、丢弃未完成的回调，把值直接设成手指位置 */
    set(value) {
      this.stop();
      this.restCallback = null;
      this.value = value;
      this.target = value;
      this.velocity = 0;
      this.onUpdate && this.onUpdate(value, 0);
      return this;
    }

    /** 立即完成：跳到目标并触发静止回调（减少动态效果时用） */
    jump(value) {
      this.stop();
      this.value = value;
      this.target = value;
      this.velocity = 0;
      this.onUpdate && this.onUpdate(value, 0);
      this.finish();
      return this;
    }

    /** 抓住正在运动的元素：停在当前呈现值 */
    stop() {
      this.running = false;
      activeSprings.delete(this);
      return this;
    }

    finish() {
      const callback = this.restCallback;
      this.restCallback = null;
      callback && callback(this.value);
      this.onRest && this.onRest(this.value);
    }

    step(dt) {
      const stiffness = Math.pow((2 * Math.PI) / this.response, 2);
      const friction = (4 * Math.PI * this.damping) / this.response;
      const substeps = Math.max(1, Math.ceil(dt / (1 / 240)));
      const h = dt / substeps;
      for (let i = 0; i < substeps; i++) {
        const acceleration = -stiffness * (this.value - this.target) - friction * this.velocity;
        this.velocity += acceleration * h;
        this.value += this.velocity * h;
      }
      const settled =
        Math.abs(this.value - this.target) < this.precision &&
        Math.abs(this.velocity) < this.precision * 12;
      if (settled) {
        this.value = this.target;
        this.velocity = 0;
        this.running = false;
        activeSprings.delete(this);
        this.onUpdate && this.onUpdate(this.value, 0);
        this.finish();
        return;
      }
      this.onUpdate && this.onUpdate(this.value, this.velocity);
    }
  }
  M.Spring = Spring;

  /** 记录最近约 100ms 的指针位置，松手时据此算出速度（px/s）；手指停住超过 80ms 视为静止释放 */
  class VelocityTracker {
    constructor() {
      this.samples = [];
    }
    add(x, y, time = performance.now()) {
      this.samples.push({ x, y, time });
      while (this.samples.length > 2 && time - this.samples[0].time > 100) this.samples.shift();
    }
    velocity() {
      const samples = this.samples;
      if (samples.length < 2) return { x: 0, y: 0 };
      const first = samples[0];
      const last = samples[samples.length - 1];
      if (performance.now() - last.time > 80) return { x: 0, y: 0 };
      const seconds = (last.time - first.time) / 1000;
      if (seconds <= 0.004) return { x: 0, y: 0 };
      return { x: (last.x - first.x) / seconds, y: (last.y - first.y) / seconds };
    }
  }
  M.VelocityTracker = VelocityTracker;

  /** 透明度过渡：减少动态效果时用来替代位移和缩放的温和反馈 */
  M.fade = (element, from, to, { onRest } = {}) => {
    const spring = new Spring({
      value: from,
      ...M.SPRINGS.fade,
      precision: 0.004,
      onUpdate: (value) => { element.style.opacity = value; },
    });
    spring.allowInReducedMotion = true;
    element.style.opacity = from;
    spring.to(to, { onRest });
    return spring;
  };
})();
