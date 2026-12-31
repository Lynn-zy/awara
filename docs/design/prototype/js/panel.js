/* 左侧控制面板：外观、账号、系统模拟开关，以及直达各页 */
(() => {
  const AW = window.AW;
  const { esc } = AW;
  const Panel = (AW.Panel = {});

  const videoPage = ['video', { id: 'v2' }];
  /** 每个入口：所在标签页、要依次推入的页面、推入后要做的事 */
  const ROUTES = [
    ['启动', [
      ['启动画面', () => AW.Boot.start()],
      ['用户协议', () => AW.Boot.start({ forceEula: true })],
    ]],
    ['一级页', [
      ['发现', { tab: 'discover' }],
      ['订阅', { tab: 'subs', needsLogin: true }],
      ['库', { tab: 'library' }],
      ['我的', { tab: 'me' }],
    ]],
    ['观看', [
      ['视频详情', { pages: [videoPage] }],
      ['竖屏视频', { pages: [['video', { id: 'v16' }]] }],
      ['评论', { pages: [['video', { id: 'v2', tab: 1 }]] }],
      ['横屏全屏', { pages: [videoPage], then: () => AW.Player.enterFullscreen('land') }],
      ['竖屏全屏', { pages: [videoPage], then: () => AW.Player.enterFullscreen('port') }],
      ['第一次播放', { pages: [videoPage], then: () => AW.Player.simulate('first') }],
      ['播完', { pages: [videoPage], then: () => AW.Player.simulate('ended') }],
      ['播放失败', { pages: [videoPage], then: () => AW.Player.simulate('failed') }],
      ['作者主页', { pages: [['author', { id: 'kuro' }]] }],
      ['图片详情', { pages: [['image', { id: 'i1' }]] }],
    ]],
    ['搜索', [
      ['打开时', { pages: [['search', {}]] }],
      ['输入时', { pages: [['search', { tokens: [{ kind: 'tag', value: '原神' }, { kind: 'tag', value: 'MMD' }, { kind: 'date', preset: '近 30 天' }], query: '千本' }]] }],
      ['看结果时', { pages: [['search', { tokens: [{ kind: 'tag', value: '原神' }], query: '千本桜', submitted: true }]] }],
      ['搜索用户', { pages: [['search', { type: 'user', tokens: [{ kind: 'tag', value: '原神' }], query: 'a', submitted: true }]] }],
      ['自定义日期', { pages: [['search', { tokens: [{ kind: 'tag', value: '原神' }], query: '千本桜', submitted: true }]], then: () => AW.UI.openSearchFilter(AW.Nav.top(), { custom: true }) }],
    ]],
    ['库', [
      ['下载任务', { tab: 'library', pages: [['tasks', {}]] }],
      ['已下载', { tab: 'library', pages: [['downloaded', {}]] }],
      ['未知作者分组', { tab: 'library', pages: [['downloaded', {}], ['downloadedFolder', { author: '' }]] }],
      ['本地导入', { tab: 'library', pages: [['import', {}]] }],
      ['扫描结果', { tab: 'library', pages: [['import', {}], ['scanResult', {}]] }],
      ['历史', { tab: 'library', pages: [['history', {}]] }],
      ['最爱', { tab: 'library', pages: [['favorites', {}]], needsLogin: true }],
      ['播单', { tab: 'library', pages: [['playlists', {}]], needsLogin: true }],
      ['播单详情', { tab: 'library', pages: [['playlists', {}], ['playlist', { id: 'p1' }]], needsLogin: true }],
    ]],
    ['社交', [
      ['关注和粉丝', { tab: 'me', pages: [['follow', { tab: 0 }]] }],
      ['好友', { tab: 'me', pages: [['friends', {}]] }],
      ['好友请求', { tab: 'me', pages: [['friends', {}], ['friendRequests', {}]] }],
      ['黑名单', { tab: 'me', pages: [['blocklist', {}]] }],
      ['通知', { tab: 'me', pages: [['notifications', {}]] }],
      ['私信', { tab: 'me', pages: [['conversations', {}]] }],
      ['私信对话', { tab: 'me', pages: [['conversations', {}], ['chat', { id: 'cv2' }]] }],
    ]],
    ['设置', [
      ['设置', { tab: 'me', pages: [['settings', {}]] }],
      ['外观与浏览', { tab: 'me', pages: [['settings', {}], ['settingsDetail', { category: 'appearance' }]] }],
      ['播放器', { tab: 'me', pages: [['settings', {}], ['settingsDetail', { category: 'player' }]] }],
      ['下载与存储', { tab: 'me', pages: [['settings', {}], ['settingsDetail', { category: 'download' }]] }],
      ['关于与更新', { tab: 'me', pages: [['settings', {}], ['settingsDetail', { category: 'about' }]] }],
      ['登录', { tab: 'me', pages: [['login', {}]] }],
    ]],
    ['通用规则', [
      ['确认弹窗', { tab: 'library', pages: [['history', {}]], then: () => AW.UI.confirmClearHistory(AW.Nav.top()) }],
      ['底部抽屉', { pages: [videoPage], then: () => AW.UI.openPlaylistSheet(), needsLogin: true }],
      ['Snackbar', { tab: 'me', pages: [['follow', { tab: 0 }]], then: () => AW.UI.snack('黑名单保存失败，请重试。', { action: { label: '重试', handler: () => AW.UI.snack('已加入本地黑名单') } }) }],
      ['外链确认', { tab: 'me', pages: [['settings', {}], ['settingsDetail', { category: 'about' }]], then: () => AW.UI.externalLink('https://github.com/Lynn-zy/awara') }],
      ['更新提示', { tab: 'me', pages: [['settings', {}], ['settingsDetail', { category: 'about' }]], then: () => { Object.assign(AW.R.update, { found: true, ignored: false }); AW.Nav.refreshAll(); AW.UI.updateDialog(); } }],
      ['点赞列表', { pages: [videoPage], then: () => AW.UI.openLikesSheet('v2'), needsLogin: true }],
      ['未完成下载', { tab: 'library', then: () => AW.Tasks.promptUnfinished({ force: true }) }],
      ['补授权写入', { tab: 'library', pages: [['downloaded', {}]], then: () => AW.UI.askFolderPermission(['v6'], AW.Nav.top()) }],
    ]],
  ];

  const routeTable = [];
  const seg = (name, options, current) => `<div class="pseg" data-pseg="${name}">${options.map(([value, label]) => {
    const active = String(value) === String(current);
    return `<button data-value="${value}" class="${active ? 'on' : ''}" aria-pressed="${active}">${label}</button>`;
  }).join('')}</div>`;
  const toggle = (name, on) => `<button class="pswitch${on ? ' on' : ''}" data-ptoggle="${name}" role="switch" aria-checked="${on}"></button>`;

  Panel.render = () => {
    const S = AW.S;
    routeTable.length = 0;
    const jumps = ROUTES.map(([group, items]) => `<div class="pj-group">${group}</div>${items.map(([label, route]) => {
      routeTable.push(route);
      return `<button data-route="${routeTable.length - 1}">${esc(label)}</button>`;
    }).join('')}`).join('');
    document.getElementById('panel').innerHTML = `
      <h1>Awara · Material 3 Expressive 原型</h1>
      <p class="lede">已升级至 Material 3 Expressive（2025–2026）规范，以 Apple 成品原型为 100% 业务基准，供未来 App 双主题一键切换对照。数据全部虚构，不联网读写。</p>
      <h2>外观</h2>
      <div class="prow"><span>主题</span>${seg('theme', [['light', '浅色'], ['dark', '深色']], AW.effectiveTheme())}</div>
      <div class="prow"><span>跟随壁纸取色</span>${toggle('wallpaperColor', S.wallpaperColor)}</div>
      <div class="prow"><span>减少动态效果</span>${toggle('reduceMotion', S.reduceMotion)}</div>
      <div class="prow"><span>作品列表</span>${seg('layout', [['grid', '双列'], ['list', '单列']], S.layout)}</div>
      <h2>账号</h2>
      <div class="prow"><span>登录状态</span>${seg('login', [['in', '已登录'], ['out', '未登录']], S.account === 'out' ? 'out' : 'in')}</div>
      ${S.account !== 'out' ? `<div class="prow"><span>账号状态</span><select data-pselect="account">${[['ok', '正常'], ['recovering', '恢复中'], ['failed', '恢复失败'], ['expired', '已过期']].map(([value, label]) => `<option value="${value}" ${S.account === value ? 'selected' : ''}>${label}</option>`).join('')}</select></div>` : ''}
      <h2>模拟系统设置</h2>
      <div class="prow"><span>软键盘</span>${toggle('simKeyboard', S.simKeyboard)}</div>
      <div class="prow"><span>网络</span>${seg('netSim', [['ok', '正常'], ['slow', '慢速'], ['loading', '加载中'], ['error', '失败']], S.netSim)}</div>
      <div class="prow"><span>文件夹写入权限</span>${toggle('safGranted', S.safGranted)}</div>
      <h2>直达页面</h2>
      <div class="pjump">${jumps}</div>
      <div class="phint">
        <b>手势</b>：从屏幕左边缘或右边缘向内拖动触发 Android 预测性返回，顶层页面跟手缩放并露出返回箭头，松手按距离或速度决定退出或回位；<b>Esc</b> 同样等于系统返回。<br>
        鼠标在列表上拖动可以滚动，松手有惯性并触发回弹；下拉刷新弹出悬浮圆盘，抽屉、全屏表单、Snackbar、开关、分段按钮、标签页和底栏选中的标签都可以按住拖。
      </div>
      <div class="pactions"><button data-paction="restart">重新启动</button><button data-paction="reset">重置原型</button></div>`;
  };

  const runRoute = (route) => {
    if (typeof route === 'function') { route(); return; }
    AW.Boot.cancel();
    if (route.needsLogin && !AW.loggedIn()) {
      AW.Nav.jump({ tab: route.tab || 'discover' });
      AW.UI.snack('未登录时这一页不可用，先在面板里切到「已登录」');
      return;
    }
    AW.Nav.jump({ tab: route.tab || 'discover', pages: route.pages || [], then: route.then });
  };

  /** 面板改了设置后，手机里正开着的设置页也跟着更新，两边的开关始终一致 */
  const change = (patch) => {
    AW.setS(patch);
    const page = AW.Nav.top();
    if (page.name === 'settingsDetail') AW.Nav.render(page);
  };

  Panel.init = () => {
    const panel = document.getElementById('panel');
    panel.addEventListener('click', (event) => {
      const segButton = event.target.closest('[data-pseg] button');
      if (segButton) {
        const name = segButton.parentElement.dataset.pseg;
        const value = segButton.dataset.value;
        if (name === 'theme') change({ theme: value });
        if (name === 'layout') change({ layout: value });
        if (name === 'netSim') change({ netSim: value });
        if (name === 'login') change({ account: value === 'out' ? 'out' : 'ok' });
        return;
      }
      const toggleButton = event.target.closest('[data-ptoggle]');
      if (toggleButton) { change({ [toggleButton.dataset.ptoggle]: !AW.S[toggleButton.dataset.ptoggle] }); return; }
      const routeButton = event.target.closest('[data-route]');
      if (routeButton) { runRoute(routeTable[Number(routeButton.dataset.route)]); return; }
      const action = event.target.closest('[data-paction]');
      if (action && action.dataset.paction === 'restart') AW.Boot.start();
      if (action && action.dataset.paction === 'reset') AW.resetAll();
    });
    panel.addEventListener('change', (event) => {
      if (event.target.matches('[data-pselect="account"]')) change({ account: event.target.value });
    });
    AW.onChange(() => Panel.render());
    Panel.render();
  };
})();
