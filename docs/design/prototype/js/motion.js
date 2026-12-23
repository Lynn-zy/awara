/* Material 3 Expressive 物理动效内核：弹簧、速度追踪、动量投射、橡皮筋。
   对应 Compose Material3 MotionScheme（Standard / Expressive 弹簧档位，可随时打断衔接速度）。 */
(() => {
  const AW = (window.AW = window.AW || {});
  const M = (AW.M = {});

  const systemReduced = matchMedia('(prefers-reduced-motion: reduce)');
  M.settingsReduced = false;
  /** 是否处于「减少动态效果」：应用设置、控制面板模拟的系统设置、真实的系统设置任一开启即生效 */
  M.reduced = () => M.settingsReduced || systemReduced.matches;

  /**
   * Material 3 Expressive 官方物理弹簧档位（对齐 Compose ExpressiveMotionTokens v0_14_0）：
   * - Spatial（位移、尺寸、形变）：带弹性回弹（fast damping ~0.6–0.72 / default damping ~0.80–0.88）；
   * - Effects（透明度、色彩）：临界阻尼（damping = 1.0），永不过冲。
   * 换算关系：response = 2π / √stiffness（fast spatial 800→0.222s、default spatial 380→0.322s、default effects 1600→0.157s）。
   */
  M.SPRINGS = {
    // 页面转场、标签页左右滑、日历翻月、滚动定位、越界回弹（Default Spatial）
    page: { response: 0.34, damping: 0.88 },
    // 底部抽屉、图片信息抽屉、模拟软键盘（Default Spatial，利落稳健）
    sheet: { response: 0.32, damping: 0.86 },
    // 菜单、对话框、Snackbar、FAB 弹出（Fast Spatial，带微妙 Expressive 回弹）
    popup: { response: 0.24, damping: 0.72 },
    // 浮层退出（Default Effects，临界阻尼永不过冲）
    popupOut: { response: 0.16, damping: 1 },
    // Switch、Connected Button Group、PrimaryTab、进度条加粗、返回胶囊（Fast Spatial）
    control: { response: 0.23, damping: 0.70 },
    // 行换位、列表入场、展开收起、顶栏工具行收放（Expressive Default Spatial: stiffness 380 / damping 0.8）
    layout: { response: 0.32, damping: 0.80 },
    // 纯透明度和色彩过渡（Expressive Default Effects: stiffness 1600 / damping 1.0，绝不过冲）
    fade: { response: 0.16, damping: 1 },
    // 长按抬起、消息气泡长出（Fast Spatial）
    lift: { response: 0.24, damping: 0.68 },
    // 点赞等高情绪强调
    pop: { response: 0.30, damping: 0.56 },
    // 输入错误摇头
    shake: { response: 0.26, damping: 0.25 },
  };

  /** 松手时的阻尼：带动量甩出（> 300px/s）呈现 Expressive 回弹，轻放则稳健落定 */
  M.releaseDamping = (velocity) => (Math.abs(velocity) > 300 ? 0.76 : 0.90);

  M.clamp = (v, lo, hi) => Math.min(hi, Math.max(lo, v));
  M.lerp = (a, b, t) => a + (b - a) * t;

  /** 动量投射：按松手速度推算惯性落点 */
  M.project = (velocity, decelerationRate = 0.998) =>
    ((velocity / 1000) * decelerationRate) / (1 - decelerationRate);

  /** 橡皮筋阻尼 */
  M.rubberband = (overshoot, dimension, constant = 0.55) =>
    (overshoot * dimension * constant) / (dimension + constant * Math.abs(overshoot));
  M.rubberbandInverse = (offset, dimension, constant = 0.55) =>
    (offset * dimension) / (constant * (dimension - Math.abs(offset)));
  M.rubberbandSlope = (offset, dimension, constant = 0.55) =>
    constant * (1 - Math.abs(offset) / dimension) ** 2;

  const HAPTIC_MS = { tick: 3, select: 5, commit: 8, lift: 10, error: 12 };
  M.haptic = (kind = 'commit') => {
    try { navigator.vibrate && navigator.vibrate(HAPTIC_MS[kind]); } catch (error) { /* 桌面浏览器不支持震动 */ }
  };

  /** 手势判定阈值：与 Android ViewConfiguration / Compose TapIndicationDelay 对齐 */
  M.GESTURE = { slop: 8, longPressMs: 500, pressDelayMs: 100 };

  const activeSprings = new Set();
  let frameId = 0;
  let lastTime = 0;
  const tick = (now) => {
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

  /** 可打断弹簧：随时改目标都从当前位置与当前速度平滑衔接 */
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

    set(value) {
      this.stop();
      this.restCallback = null;
      this.value = value;
      this.target = value;
      this.velocity = 0;
      this.onUpdate && this.onUpdate(value, 0);
      return this;
    }

    jump(value) {
      this.stop();
      this.value = value;
      this.target = value;
      this.velocity = 0;
      this.onUpdate && this.onUpdate(value, 0);
      this.finish();
      return this;
    }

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

  /** 记录最近约 100ms 指针位置计算松手速度（px/s） */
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

  /** 透明度过渡：减少动态效果时替代位移和缩放 */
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
