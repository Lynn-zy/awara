/* 日期范围选择：起止两行 + 内嵌月历。月历左右拖动或点箭头翻月，点月份标题换成年、月两个滚轮。
   日期一律用「纪元日」整数（1970-01-01 起的天数，按本地日历计），和应用里的 epochDay 一致，不做时区换算。 */
(() => {
  const AW = window.AW;
  const M = AW.M;
  const { UI, icon } = AW;

  const DAY_MS = 86400000;
  const MIN_YEAR = 2014; // 和应用里日期筛选的最早年份一致
  const WEEKDAYS = ['一', '二', '三', '四', '五', '六', '日'];
  const pad = (value) => String(value).padStart(2, '0');

  /** 纪元日工具。month 一律从 0 开始 */
  const Day = (AW.Day = {
    of: (year, month, date) => Math.round(Date.UTC(year, month, date) / DAY_MS),
    today: () => {
      const now = new Date();
      return Day.of(now.getFullYear(), now.getMonth(), now.getDate());
    },
    parts: (day) => {
      const date = new Date(day * DAY_MS);
      return { year: date.getUTCFullYear(), month: date.getUTCMonth(), date: date.getUTCDate(), weekday: date.getUTCDay() };
    },
    /** yy-MM-dd，和应用里搜索栏日期小块的写法一致 */
    short: (day) => {
      const { year, month, date } = Day.parts(day);
      return `${pad(year % 100)}-${pad(month + 1)}-${pad(date)}`;
    },
    /** yyyy-MM-dd，和应用里起止日期的写法一致 */
    iso: (day) => {
      const { year, month, date } = Day.parts(day);
      return `${year}-${pad(month + 1)}-${pad(date)}`;
    },
  });

  /**
   * 年月滚轮：跟手拖动，松手按动量投射吸附到最近一项；鼠标滚轮和点按也能选。
   * @param {HTMLElement} element 滚轮容器
   * @param {string[]} labels 各项文字
   * @param {{limit: () => number, onChange: (index: number) => void}} options limit 返回当前可选的最大下标，
   *   超出的项变淡且吸附不过去；onChange 在中间那一项变化时调用
   * @returns {{jump: (index: number) => void, clamp: () => void}}
   */
  const wheel = (element, labels, { limit, onChange }) => {
    element.innerHTML = labels.map((label, i) => `<div class="wheel-item" data-wheel-index="${i}">${label}</div>`).join('');
    const items = [...element.children];
    const itemHeight = () => items[0].offsetHeight;
    let centered = -1;
    const paint = (position) => {
      const height = itemHeight();
      const radius = height * 2.4;
      const max = limit();
      items.forEach((item, i) => {
        const angle = ((i - position) * height) / radius;
        if (Math.abs(angle) > 1.4) { item.style.visibility = 'hidden'; return; }
        item.style.visibility = '';
        item.style.transform = `translate3d(0,${(radius * Math.sin(angle)).toFixed(2)}px,0) scaleY(${Math.cos(angle).toFixed(3)})`;
        item.style.opacity = ((0.2 + 0.8 * Math.cos(angle)) * (i > max ? 0.35 : 1)).toFixed(3);
      });
      const nearest = M.clamp(Math.round(position), 0, max);
      if (nearest !== centered) {
        if (centered >= 0) M.haptic('tick');
        centered = nearest;
        onChange(nearest);
      }
    };
    const spring = new M.Spring({ value: 0, ...M.SPRINGS.page, precision: 0.002, onUpdate: paint });
    const settle = (index, velocity) => spring.to(M.clamp(index, 0, limit()), { velocity });
    element.gestureCtl = {
      candidate: () => {
        let start = 0;
        return {
          axis: 'y',
          start: () => { spring.stop(); start = spring.value; },
          move: (dx, dy) => {
            const height = itemHeight();
            const max = limit();
            let position = start - dy / height;
            if (position < 0) position = -M.rubberband(-position * height, 160) / height;
            if (position > max) position = max + M.rubberband((position - max) * height, 160) / height;
            spring.set(position);
          },
          end: (vx, vy) => settle(Math.round(spring.value + M.project(-vy) / itemHeight()), -vy / itemHeight()),
          cancel: () => settle(Math.round(spring.value)),
        };
      },
    };
    element.addEventListener('click', (event) => {
      const item = event.target.closest('[data-wheel-index]');
      if (item) settle(Number(item.dataset.wheelIndex));
    });
    // 触控板一次会送来很多小步，攒够一格才走一格
    let pending = 0;
    element.addEventListener('wheel', (event) => {
      event.preventDefault();
      pending += event.deltaY;
      if (Math.abs(pending) < 40) return;
      settle(Math.round(spring.target) + Math.sign(pending));
      pending = 0;
    }, { passive: false });
    return {
      /** 直接摆到某一项，不触发 onChange */
      jump: (index) => { centered = index; spring.set(index); },
      /** 可选范围变了（换了年份）：超出的退回来，没超出也重画一遍深浅 */
      clamp: () => { if (spring.target > limit()) settle(limit()); else paint(spring.value); },
    };
  };

  /**
   * 在 root 里挂一个起止日期选择器。两端都可以不填：只填开始是「某天之后」，只填结束是「某天之前」。
   * 选日期的顺序和应用一致：先定开始，自动切到结束；结束早于开始时两端对调。
   * @param {HTMLElement} root 容器，原有内容会被替换
   * @param {{from: number|null, to: number|null, onChange: (range: {from: number|null, to: number|null}) => void}} options
   *   from、to 为纪元日，null 表示这一端不限；onChange 在每次选定或清除后调用
   * @returns {{set: (range: {from: number|null, to: number|null}) => void}} set 用于外部改写（预设带入、清空）
   */
  UI.dateRange = (root, { from = null, to = null, onChange }) => {
    const today = Day.today();
    const todayParts = Day.parts(today);
    const minMonth = MIN_YEAR * 12;
    const maxMonth = todayParts.year * 12 + todayParts.month;
    const range = { from, to };
    let active = 'from';
    let month = maxMonth; // 年 × 12 + 月，月从 0 开始

    root.innerHTML = `
      <div class="date-range">
        <div class="dr-header">
          ${['from', 'to'].map((bound) => `
            <div class="dr-tab date-bound" data-bound="${bound}" role="button" tabindex="0">
              <div class="dr-tab-label">${bound === 'from' ? '开始日期' : '结束日期'}</div>
              <div class="dr-tab-row">
                <span class="dr-tab-val date-pill"></span>
                <button class="dr-clear date-clear" data-clear="${bound}" aria-label="清除">${icon('x')}</button>
              </div>
            </div>`).join('')}
        </div>
        <div class="cal">
          <div class="cal-head">
            <button class="cal-title" data-cal="wheels"><span></span>${icon('caret-down')}</button>
            <button class="cal-arrow" data-cal="-1" aria-label="上个月">${icon('caret-left', 'bold')}</button>
            <button class="cal-arrow" data-cal="1" aria-label="下个月">${icon('caret-right', 'bold')}</button>
          </div>
          <div class="cal-body">
            <div class="cal-week t-caption c2">${WEEKDAYS.map((name) => `<span>${name}</span>`).join('')}</div>
            <div class="cal-viewport"><div class="cal-strip"></div></div>
            <div class="cal-wheels"><div class="wheel-band"></div><div class="wheel" data-wheel="year"></div><div class="wheel" data-wheel="month"></div></div>
          </div>
        </div>
      </div>
      <div class="group-footer t-footnote c2">支持仅填开始或结束日期，筛选某天之后或之前的内容。</div>`;
    const cal = root.querySelector('.cal');
    const title = cal.querySelector('.cal-title span');
    const viewport = cal.querySelector('.cal-viewport');
    const strip = cal.querySelector('.cal-strip');
    const arrows = [...cal.querySelectorAll('.cal-arrow')];

    const gridHtml = (index) => {
      if (index < minMonth || index > maxMonth) return '<div class="cal-grid"></div>';
      const year = Math.floor(index / 12);
      const first = Day.of(year, index % 12, 1);
      const count = Day.of(year, (index % 12) + 1, 1) - first;
      const lead = (Day.parts(first).weekday + 6) % 7;
      const both = range.from !== null && range.to !== null;
      const cells = Array.from({ length: lead }, () => '<span class="cal-day cal-cell is-pad"></span>');
      const single = both && range.from === range.to;
      for (let day = first; day < first + count; day++) {
        const classes = [
          day === today && 'is-today',
          day === range.from && 'is-start range-start',
          day === range.to && 'is-end range-end',
          both && day >= range.from && day <= range.to && 'in-range',
          single && day === range.from && 'is-single',
        ].filter(Boolean).join(' ');
        cells.push(`<button class="cal-day cal-cell ${classes}" data-day="${day}"${day > today ? ' disabled' : ''}><span class="num">${day - first + 1}</span></button>`);
      }
      // 固定 6 行，翻月时高度不跳
      while (cells.length < 42) cells.push('<span class="cal-day cal-cell is-pad"></span>');
      return `<div class="cal-grid">${cells.join('')}</div>`;
    };

    const refresh = () => {
      for (const bound of ['from', 'to']) {
        const row = root.querySelector(`[data-bound="${bound}"]`);
        row.classList.toggle('is-active', active === bound);
        row.classList.toggle('is-empty', range[bound] === null);
        row.querySelector('.date-pill').textContent = range[bound] === null ? '不限' : Day.iso(range[bound]);
      }
      title.textContent = `${Math.floor(month / 12)} 年 ${(month % 12) + 1} 月`;
      arrows[0].disabled = month <= minMonth;
      arrows[1].disabled = month >= maxMonth;
      strip.innerHTML = [month - 1, month, month + 1].map(gridHtml).join('');
    };

    // 三个月并排，中间是当前月；偏移量用 px，静止位置交给百分比，隐藏时量不到宽度也不会错位
    const slide = new M.Spring({ value: 0, ...M.SPRINGS.page, precision: 0.3, onUpdate: (x) => {
      strip.style.transform = `translate3d(calc(-100% / 3 + ${x.toFixed(2)}px),0,0)`;
    } });
    // 翻页动画还没停时又要改月份：先让它落定，免得落定回调晚到又翻一次
    const finishTurn = () => slide.jump(slide.target);
    const canGo = (direction) => (direction > 0 ? month < maxMonth : month > minMonth);
    const turn = (direction, velocity = 0) => {
      slide.to(-direction * viewport.clientWidth, { velocity, onRest: () => { month += direction; refresh(); slide.set(0); } });
    };
    viewport.gestureCtl = {
      candidate: () => {
        let start = 0;
        return {
          axis: 'x',
          start: () => { slide.stop(); start = slide.value; },
          move: (dx) => {
            const width = viewport.clientWidth;
            let x = M.clamp(start + dx, -width, width);
            // 更早到 2014 年、更晚到本月为止，越拉越紧
            if (x > 0 && !canGo(-1)) x = M.rubberband(x, width);
            if (x < 0 && !canGo(1)) x = -M.rubberband(-x, width);
            slide.set(x);
          },
          end: (vx) => {
            const half = viewport.clientWidth / 2;
            const projected = slide.value + M.project(vx);
            const direction = projected < -half ? 1 : projected > half ? -1 : 0;
            if (direction && canGo(direction)) turn(direction, vx);
            else slide.to(0, { velocity: vx });
          },
          cancel: () => slide.to(0),
        };
      },
    };

    const years = Array.from({ length: todayParts.year - MIN_YEAR + 1 }, (_, i) => `${MIN_YEAR + i} 年`);
    const months = Array.from({ length: 12 }, (_, i) => `${i + 1} 月`);
    let wheelYear = 0;
    let wheelMonth = 0;
    const showWheelMonth = () => {
      month = M.clamp((MIN_YEAR + wheelYear) * 12 + wheelMonth, minMonth, maxMonth);
      title.textContent = `${Math.floor(month / 12)} 年 ${(month % 12) + 1} 月`;
    };
    const monthWheel = wheel(cal.querySelector('[data-wheel="month"]'), months, {
      limit: () => (MIN_YEAR + wheelYear === todayParts.year ? todayParts.month : 11),
      onChange: (index) => { wheelMonth = index; showWheelMonth(); },
    });
    const yearWheel = wheel(cal.querySelector('[data-wheel="year"]'), years, {
      limit: () => years.length - 1,
      onChange: (index) => { wheelYear = index; showWheelMonth(); monthWheel.clamp(); },
    });
    const toggleWheels = () => {
      const open = !cal.classList.contains('wheels-open');
      if (open) {
        finishTurn();
        wheelYear = Math.floor(month / 12) - MIN_YEAR;
        wheelMonth = month % 12;
        yearWheel.jump(wheelYear);
        monthWheel.jump(wheelMonth);
      }
      cal.classList.toggle('wheels-open', open);
      if (!open) refresh();
    };

    const showMonthOf = (day) => {
      const parts = Day.parts(day);
      month = parts.year * 12 + parts.month;
    };
    const pick = (day) => {
      if (active === 'from') {
        range.from = day;
        if (range.to !== null && day > range.to) range.to = null;
        active = 'to';
      } else if (range.from !== null && day < range.from) {
        range.to = range.from;
        range.from = day;
      } else {
        range.to = day;
      }
      M.haptic('select');
      refresh();
      onChange({ ...range });
    };

    root.addEventListener('click', (event) => {
      const clear = event.target.closest('[data-clear]');
      if (clear) {
        range[clear.dataset.clear] = null;
        active = clear.dataset.clear;
        refresh();
        onChange({ ...range });
        return;
      }
      const bound = event.target.closest('[data-bound]');
      if (bound) {
        active = bound.dataset.bound;
        if (range[active] !== null) { finishTurn(); showMonthOf(range[active]); }
        refresh();
        return;
      }
      const day = event.target.closest('[data-day]');
      if (day) { pick(Number(day.dataset.day)); return; }
      const control = event.target.closest('[data-cal]');
      if (!control) return;
      if (control.dataset.cal === 'wheels') { toggleWheels(); return; }
      const direction = Number(control.dataset.cal);
      finishTurn();
      if (canGo(direction)) turn(direction);
    });

    const set = (next) => {
      finishTurn();
      range.from = next.from;
      range.to = next.to;
      active = range.from !== null && range.to === null ? 'to' : 'from';
      showMonthOf(range.to ?? range.from ?? today);
      cal.classList.remove('wheels-open');
      refresh();
    };
    set(range);
    return { set };
  };
})();
