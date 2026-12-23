/* 设置：分类列表与四个分类详情；设置项会真的改变原型的行为 */
(() => {
  const AW = window.AW;
  const { UI, icon, esc } = AW;
  const screens = AW.screens;

  const CATEGORIES = {
    appearance: { title: '外观与浏览', icon: 'palette', tone: 'primary', color: 'var(--indigo)' },
    player: { title: '播放器', icon: 'play-circle', tone: 'secondary', color: 'var(--orange)' },
    download: { title: '下载与存储', icon: 'download-simple', tone: 'tertiary', color: 'var(--green)' },
    // 分类行只有标题；关于与更新那一行在行尾显示版本，有新版本时显示可更新到的版本
    about: { title: '关于与更新', icon: 'info', tone: 'neutral', color: 'var(--gray)', status: () => (AW.R.update.found ? `<span class="tint num">${AW.R.update.version} 可用</span>` : '<span class="cell-value num">1.6.0</span>') },
  };

  screens.settings = {
    layerClass: 'grouped settings-page',
    render() {
      const cells = Object.entries(CATEGORIES).map(([key, item]) => UI.cell({
        icon: item.icon, tone: item.tone, color: item.color, title: item.title, trail: item.status && item.status(),
        act: 'go', attrs: `data-to="settingsDetail" data-params='{"category":"${key}"}'`,
      })).join('');
      return UI.secondaryPage({ title: '设置', body: UI.group(cells) });
    },
    mount(page) { AW.Scroll.bindLargeTitle(page); },
  };

  /** 「我的」和设置分类里共用的版本摘要 */
  UI.versionSummary = () => `当前版本 1.6.0 · ${AW.R.update.found ? `可更新到 ${AW.R.update.version}` : '已是最新'}`;

  const CHANGELOG = [
    ['新增', ['本地导入先预览扫描结果，确认后再导入', '历史记录可以设置保留范围', '搜索会记住最近的搜索词，只保存在本机']],
    ['改进', ['底部导航调整为发现、订阅、库、我的四项', '作品列表可以切换为单列列表', '订阅页用「上次看到这里」标出上次浏览的位置']],
    ['修复', ['多 CDN 换源后进度条偶尔回跳', '网络切换后下载任务停在排队中']],
  ];

  /**
   * 更新提示：版本号、可滚动的更新内容，按钮沿用现有的「下载更新」「不再提醒此版本」「关闭」。
   * 已经忽略过的版本在手动检查时仍会提示，但不再显示「不再提醒此版本」。
   */
  UI.updateDialog = () => {
    const update = AW.R.update;
    const actions = [{
      label: '下载更新',
      preferred: true,
      handler: () => {
        const added = AW.Tasks.addAppUpdate(update.version, update.sizeMb);
        UI.snack(added ? '已开始下载更新，可在下载任务中查看进度' : '该版本更新已在下载中，可在下载任务中查看进度', {
          iconName: 'download-simple',
          action: { label: '查看', handler: () => AW.Nav.push('tasks') },
        });
      },
    }];
    if (!update.ignored) {
      actions.push({ label: '不再提醒此版本', handler: () => { update.ignored = true; UI.snack(`已忽略 ${update.version} 的更新提醒`); } });
    }
    actions.push({ label: '关闭', role: 'cancel' });
    UI.alert({
      title: '发现新版本',
      message: `<span class="num">${update.version}</span> · 当前版本 1.6.0 · 安装包 ${update.sizeMb} MB`,
      body: CHANGELOG.map(([heading, items]) => `<div class="changelog-heading">${heading}</div><ul class="changelog-list">${items.map((text) => `<li>${esc(text)}</li>`).join('')}</ul>`).join(''),
      actions,
      stacked: true,
    });
  };

  // 说明写在设置项里；设置页的行最少 56dp 高（.settings-page），分段选择项采用上下舒展布局（.cell-stacked）+ M3 Expressive Connected Button Group
  const switchCell = (key, title, sub = '') => UI.cell({ title, sub, trail: UI.switchHtml(key, !!AW.S[key]) });
  const valueCell = (title, value, act) => UI.cell({ title, act, trail: `<span class="cell-value" data-value>${esc(value)}</span>${icon('caret-down')}`, className: 'menu-cell' });
  const segCell = (title, labels, index, attrs, sub = '') => `
    <div class="cell cell-stacked seg-cell" data-nopress>
      <div class="cell-body"><div class="cell-title">${title}</div>${sub ? `<div class="cell-sub">${sub}</div>` : ''}</div>
      ${UI.segHtml(labels, index, attrs)}
    </div>`;

  const THEMES = ['system', 'light', 'dark'];
  const PREVIEW_POSITIONS = ['center', 'follow'];
  const DOWNLOAD_PLAYERS = ['internal', 'external'];
  const sections = {
    appearance: () => [
      UI.group([
        segCell('界面风格', ['Material 3', 'Apple'], 0, 'data-setting-seg="uiStyle"'),
        segCell('深色模式', ['跟随系统', '浅色', '深色'], THEMES.indexOf(AW.S.theme), 'data-setting-seg="theme"'),
        switchCell('wallpaperColor', '跟随壁纸取色', '随系统壁纸生成 Material You 动态配色'),
        switchCell('reduceMotion', '减少动态效果'),
      ].join(''), { title: '外观' }),
      UI.group([
        segCell('作品列表布局', ['双列卡片', '单列列表'], AW.S.layout === 'grid' ? 0 : 1, 'data-setting-seg="layout"'),
        switchCell('commentImages', '评论图片自动加载'),
        switchCell('largeCovers', '视频封面加载大图', '关闭后改用小图，加载更快'),
        switchCell('workMode', '工作模式', '视频封面会模糊'),
      ].join(''), { title: '浏览' }),
    ].join(''),
    player: () => [
      UI.group([
        switchCell('autoPlay', '自动播放', '进入视频详情页后自动播放'),
        switchCell('doubleTapSeek', '双击快进/快退', '双击画面左右两侧快退或快进'),
        switchCell('sensorRotation', '启用重力感应旋屏', '全屏时跟随设备方向翻转横屏'),
      ].join(''), { title: '播放与手势' }),
      UI.group([
        switchCell('rememberPosition', '记住上次播放位置'),
        switchCell('seekThumbnail', '滑动缩略图预览'),
        `<div class="cell-wrap" data-depends="seekThumbnail" ${AW.S.seekThumbnail ? '' : 'style="height:0;opacity:0;overflow:hidden"'}>${segCell('缩略图显示位置', ['视频中间', '跟随进度条滑块'], PREVIEW_POSITIONS.indexOf(AW.S.seekPreviewPosition), 'data-setting-seg="seekPreviewPosition"')}</div>`,
        switchCell('minimalProgress', '收起控件时显示底部细进度条'),
      ].join(''), { title: '播放进度' }),
      UI.group(segCell('已下载视频的播放器', ['内置', '第三方'], DOWNLOAD_PLAYERS.indexOf(AW.S.downloadPlayer), 'data-setting-seg="downloadPlayer"'), { title: '已下载视频' }),
      UI.group([
        switchCell('expandedBuffer', '扩大缓冲区', '增大视频向后预读缓冲的范围，会消耗更多内存与流量'),
        switchCell('multiCdnPlay', '多 CDN 播放（实验）', '视频缓冲时自动换用更快的 CDN 节点'),
        switchCell('cdnDebug', 'CDN 连接调试（实验）', '在播放器和下载任务中显示连接的 CDN 节点'),
      ].join(''), { title: '网络与实验' }),
    ].join(''),
    download: () => [
      UI.group([
        UI.cell({ title: '视频下载文件夹', sub: esc(AW.S.downloadDir), act: 'settings.folder' }),
        UI.cell({ title: '下载视频命名格式', sub: `<code class="mono-inline">${esc(AW.S.namingTemplate)}</code>`, act: 'settings.naming' }),
      ].join(''), { title: '下载' }),
      UI.group([
        valueCell('同时下载任务数', `${AW.S.maxDownloads}`, 'settings.maxDownloads'),
        switchCell('autoResume', '自动开始未完成的下载任务'),
      ].join(''), { title: '下载任务' }),
      UI.group([
        switchCell('autoRetry', '下载失败时静默重试', '最多重试 3 次'),
        switchCell('multiCdnDownload', '多 CDN 下载（实验）', '同时从多个可用 CDN 节点下载'),
      ].join('')),
      UI.group(UI.cell({ title: '清除缓存', sub: `当前占用 ${AW.S.cacheMegabytes ? `${AW.S.cacheMegabytes} MB` : '0 B'}`, act: 'settings.clearCache' }), { title: '存储' }),
    ].join(''),
    about: (page) => [
      `<div class="about-head">${AW.appIcon(76)}<div class="t-title2">Awara</div><div class="t-subhead c2">版本 1.6.0</div></div>`,
      UI.group([
        UI.cell({ title: '版本信息', trail: '<span class="num">1.6.0</span>', act: 'settings.version' }),
        UI.cell({
          title: '检查更新',
          act: 'settings.checkUpdate',
          trail: page.state.checking
            ? '<span class="inline-spinner"><span class="spinner"></span>检查中…</span>'
            : AW.R.update.found ? `<span class="tint num">${AW.R.update.version} 可用</span>` : '',
        }),
        switchCell('autoCheckUpdate', '自动检查更新', '启动时检查 GitHub 上的新版本'),
      ].join('')),
      UI.group([
        UI.cell({ icon: 'github-logo', tone: 'neutral', color: 'var(--gray)', title: 'awara', sub: '原作者仓库', trail: '<span class="removed-tag t-caption2">已删库</span>' }),
        UI.cell({ icon: 'github-logo', tone: 'neutral', color: 'var(--gray)', title: 'Lynn-zy/awara', sub: '当前维护', act: 'settings.repo' }),
      ].join(''), { title: '源代码仓库' }),
    ].join(''),
  };

  screens.settingsDetail = {
    layerClass: 'grouped settings-page',
    render(page) {
      const category = CATEGORIES[page.params.category] || CATEGORIES.appearance;
      return UI.secondaryPage({ title: category.title, body: sections[page.params.category || 'appearance'](page) });
    },
    mount(page) {
      AW.Scroll.bindLargeTitle(page);
      UI.bindSwitches(page.el, (key, value) => {
        AW.setS({ [key]: value }, { except: page });
        if (key === 'seekThumbnail') {
          const wrap = page.el.querySelector('[data-depends="seekThumbnail"]');
          if (wrap) UI.springHeight(wrap, value);
        }
      });
      page.el.querySelectorAll('[data-setting-seg]').forEach((segEl) => {
        const key = segEl.dataset.settingSeg;
        if (key === 'uiStyle') {
          let segApi;
          segApi = UI.bindSeg(segEl, {
            index: 0,
            onSettle: (i) => {
              if (i !== 1) return;
              // 原型页面固定展示 Material 3；切回选中态并提示打开 Apple 风格原型对照
              requestAnimationFrame(() => segApi && segApi.select(0));
              UI.snack('正式 App 中可一键切换至 Apple 风格主题；当前原型请对比 prototype-apple', {
                iconName: 'style',
                action: {
                  label: '打开对比',
                  handler: () => window.open('../prototype-apple/index.html', '_blank', 'noopener'),
                },
              });
            },
          });
          return;
        }
        const SEG_MAP = {
          theme: [THEMES.indexOf(AW.S.theme), (i) => ({ theme: THEMES[i] })],
          layout: [AW.S.layout === 'grid' ? 0 : 1, (i) => ({ layout: i === 0 ? 'grid' : 'list' })],
          seekPreviewPosition: [PREVIEW_POSITIONS.indexOf(AW.S.seekPreviewPosition), (i) => ({ seekPreviewPosition: PREVIEW_POSITIONS[i] })],
          downloadPlayer: [DOWNLOAD_PLAYERS.indexOf(AW.S.downloadPlayer), (i) => ({ downloadPlayer: DOWNLOAD_PLAYERS[i] })],
        };
        const [index, toPatch] = SEG_MAP[key];
        UI.bindSeg(segEl, { index: Math.max(0, index), onSettle: (i) => {
          AW.setS(toPatch(i), { except: page });
        } });
      });
    },
  };

  const refreshValue = (element, text) => { const value = element.querySelector('[data-value]'); if (value) value.textContent = text; };

  AW.defineActions({
    'settings.maxDownloads': (element) => UI.menu(element, [1, 2, 3, 4, 5].map((count) => {
      const active = AW.S.maxDownloads === count;
      return {
        label: `${count}`,
        checked: active,
        selected: active,
        on: active,
        handler: () => { AW.setS({ maxDownloads: count }); refreshValue(element, `${count}`); },
      };
    }), { title: '同时下载任务数' }),
    'settings.folder': (element, event, page) => UI.folderSheet(AW.S.downloadDir, (folder) => { AW.setS({ downloadDir: folder }); AW.Nav.render(page); UI.snack('下载文件夹已更改'); }),
    'settings.naming': (element, event, page) => openNamingSheet(page),
    'settings.clearCache': (element, event, page) => {
      const size = AW.S.cacheMegabytes;
      if (!size) { UI.snack('当前没有可清理的缓存'); return; }
      UI.alert({
        title: '清除缓存？',
        message: `清除图片与在线播放视频等缓存数据（共 ${size} MB）。`,
        actions: [
          { label: '取消', role: 'cancel', preferred: true },
          { label: '清除', role: 'destructive', handler: () => { AW.setS({ cacheMegabytes: 0 }); AW.Nav.render(page); UI.snack(`已清除缓存，释放 ${size} MB`, { iconName: 'check-circle' }); } },
        ],
      });
    },
    'settings.version': () => UI.alert({
      title: '版本信息',
      message: '<div class="version-table num">版本 1.6.0（160）<br>构建 2026-12-14 · release<br>Compose 与 Material 3 依赖以实际构建为准</div>',
      actions: [{ label: '好', preferred: true }],
    }),
    'settings.checkUpdate': (element, event, page) => {
      if (page.state.checking) return;
      page.state.checking = true;
      AW.Nav.render(page);
      setTimeout(() => {
        page.state.checking = false;
        AW.R.update.found = true;
        AW.Nav.refreshAll();
        UI.updateDialog();
      }, AW.simDelay('request'));
    },
    'settings.repo': () => UI.externalLink('https://github.com/Lynn-zy/awara'),
  });

  /** 下载命名格式：必含 {title} 与 {id}，占位符之间要有分隔符，实时预览文件名 */
  const openNamingSheet = (page) => {
    const placeholders = ['{title}', '{id}', '{quality}', '{author}', '{date}'];
    const sample = { '{title}': '千本桜 雪夜舞台 重制', '{id}': 'k3J9xQ', '{quality}': 'Source', '{author}': 'KuroStudio_Official', '{date}': '2026-12-14' };
    const validate = (template) => {
      if (!template.includes('{title}') || !template.includes('{id}')) return '必须包含 {title} 和 {id}';
      if (/\}\{/.test(template)) return '占位符之间需要分隔符';
      return '';
    };
    const preview = (template) => `${placeholders.reduce((text, key) => text.split(key).join(sample[key]), template)}.mp4`;
    UI.formSheet({
      title: '下载视频命名格式',
      confirmLabel: '保存',
      body: `
        <label class="m3-field">
          <span class="m3-field-label">命名模板</span>
          <input class="mono" data-naming enterkeyhint="done" placeholder="例如 Iwara - {title} [{id}] [{quality}]" value="${esc(AW.S.namingTemplate)}">
        </label>
        <div class="group-footer t-footnote" data-naming-hint></div>
        <div class="section-title t-footnote c2">插入占位符</div>
        <div class="chips sheet-chips">${placeholders.map((key) => `<button class="chip mono" data-insert="${key}">${key}</button>`).join('')}</div>
        <div class="section-title t-footnote c2">预览</div>
        <div class="group naming-preview-card"><div class="cell" data-nopress><div class="cell-body"><div class="t-subhead break" data-naming-preview></div></div></div></div>
        <div class="sheet-chips"><button class="btn btn-plain" data-naming-reset>${icon('arrow-counter-clockwise', 'bold')}恢复为官网默认格式</button></div>`,
      onMount: (sheet) => {
        const input = sheet.querySelector('[data-naming]');
        const confirm = sheet.querySelector('[data-form="confirm"]');
        const update = () => {
          const error = validate(input.value);
          sheet.querySelector('[data-naming-hint]').innerHTML = error ? `<span class="danger">${esc(error)}</span>` : '<span class="c2">必含 {title} 与 {id}，占位符之间要有分隔符。</span>';
          sheet.querySelector('[data-naming-preview]').textContent = preview(input.value);
          confirm.disabled = !!error;
        };
        input.addEventListener('input', update);
        sheet.addEventListener('click', (event) => {
          const insert = event.target.closest('[data-insert]');
          if (insert) {
            const start = input.selectionStart ?? input.value.length;
            input.value = `${input.value.slice(0, start)}${insert.dataset.insert}${input.value.slice(input.selectionEnd ?? start)}`;
            input.focus();
            update();
          }
          if (event.target.closest('[data-naming-reset]')) { input.value = 'Iwara - {title} [{id}] [{quality}]'; update(); }
        });
        update();
      },
      onConfirm: (sheet) => {
        const value = sheet.querySelector('[data-naming]').value;
        if (validate(value)) return false;
        AW.setS({ namingTemplate: value });
        AW.Nav.render(page);
        UI.snack('下载命名格式已保存', { iconName: 'check-circle' });
        return true;
      },
    });
  };
})();
