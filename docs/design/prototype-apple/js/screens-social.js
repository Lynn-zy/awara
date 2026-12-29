/* 社交：关注和粉丝、好友、黑名单、通知、私信列表与对话；登录 */
(() => {
  const AW = window.AW;
  const M = AW.M;
  const { UI, icon, esc, avatar, user } = AW;
  const screens = AW.screens;

  /** 标签栏下面随下拉往下走的那一块（标签栏自己不动，见 UI.bindRefresh 的 body） */
  const pullable = (html) => `<div data-pull>${html}</div>`;

  // ================= 关注和粉丝 =================
  screens.follow = {
    render(page) {
      page.state.tab ??= page.params.tab || 0;
      const list = (ids) => UI.remote('people', () => `<div class="plain-list">${ids.map((id) => UI.userRow(id, AW.loggedIn() ? UI.followButton(id) : '')).join('')}</div>`);
      return UI.secondaryPage({
        title: '关注和粉丝',
        body: `<div class="seg-wrap">${UI.segHtml(['关注中 128', '粉丝 12'], page.state.tab, 'data-follow-seg', true)}</div>
          ${UI.pagerHtml([list(AW.D.following), list(AW.D.followers)].map(pullable), page.state.tab)}`,
      });
    },
    mount(page) {
      AW.Scroll.bindLargeTitle(page);
      UI.linkFlowPager(page, page.el.querySelector('.pager'), page.el.querySelector('[data-follow-seg]'), { index: page.state.tab, onChange: (index) => { page.state.tab = index; } });
      UI.bindRefresh(page, { body: '[data-pull]' });
    },
  };

  // ================= 好友 =================
  // 好友页以好友列表为主；好友请求收在顶部一行入口里（像微信通讯录的「新的朋友」），有新的收到的请求时行尾是红色数字
  screens.friends = {
    render() {
      const incoming = AW.D.friendRequests.length;
      const friends = AW.D.friends.map((id) => UI.userRow(id, `<span class="chev">${icon('caret-right', 'bold')}</span>`)).join('');
      return UI.secondaryPage({
        title: '好友',
        body: UI.remote('people', () => `
          <div class="plain-list">
            <div class="prow-item" data-act="go" data-to="friendRequests">
              <span class="avatar avatar-m entry-icon">${icon('user-plus', 'fill')}</span>
              <div class="prow-body"><div class="t-body medium">好友请求</div></div>
              ${incoming ? `<span class="cell-badge num">${incoming}</span>` : ''}
              <span class="chev">${icon('caret-right', 'bold')}</span>
            </div>
          </div>
          <div class="list-section t-footnote c2">好友 · ${AW.D.friends.length}</div>
          <div class="plain-list">${friends}</div>`),
      });
    },
    mount(page) {
      AW.Scroll.bindLargeTitle(page);
      UI.bindRefresh(page, { refresh: () => AW.fetchNew('friendRequests'), redraw: () => AW.Nav.refreshAll() });
    },
  };

  // 好友请求：收到的（同意 / 拒绝）和发出的（取消请求）分成两页
  screens.friendRequests = {
    render(page) {
      page.state.tab ??= page.params.tab || 0;
      const incoming = AW.D.friendRequests.map((id) => UI.userRow(id, `<div class="row-actions"><button class="btn btn-filled" data-act="friend.accept" data-id="${id}">同意</button><button class="btn btn-gray" data-act="friend.reject" data-id="${id}">拒绝</button></div>`, '想加你为好友')).join('');
      const sent = AW.D.friendRequestsSent.map((id) => UI.userRow(id, `<div class="row-actions"><button class="btn btn-gray" data-act="friend.cancel" data-id="${id}">取消请求</button></div>`, '等待对方同意')).join('');
      const list = (rows, emptyText) => UI.remote('people', () => (rows ? `<div class="plain-list">${rows}</div>` : UI.empty('user-plus', emptyText)));
      return UI.secondaryPage({
        title: '好友请求',
        body: `<div class="seg-wrap">${UI.segHtml([`收到的 ${AW.D.friendRequests.length}`, `发出的 ${AW.D.friendRequestsSent.length}`], page.state.tab, 'data-request-seg', true)}</div>
          ${UI.pagerHtml([list(incoming, '没有收到的好友请求'), list(sent, '没有发出的好友请求')].map(pullable), page.state.tab)}`,
      });
    },
    mount(page) {
      AW.Scroll.bindLargeTitle(page);
      UI.linkFlowPager(page, page.el.querySelector('.pager'), page.el.querySelector('[data-request-seg]'), { index: page.state.tab, onChange: (index) => { page.state.tab = index; } });
      UI.bindRefresh(page, { body: '[data-pull]', refresh: () => AW.fetchNew('friendRequests'), redraw: () => AW.Nav.refreshAll() });
    },
  };

  /** 取消发出的好友请求（好友页的「取消请求」、作者页「等待同意」的菜单共用）：从发出的请求里去掉，提示一下 */
  UI.cancelFriendRequest = (id) => {
    AW.D.friendRequestsSent.splice(AW.D.friendRequestsSent.indexOf(id), 1);
    M.haptic();
    UI.snack(`已取消发给 ${user(id).name} 的好友请求`);
  };

  AW.defineActions({
    'friend.accept': (element, event, page) => {
      const id = element.dataset.id;
      AW.D.friendRequests.splice(AW.D.friendRequests.indexOf(id), 1);
      AW.D.friends.unshift(id);
      M.haptic();
      UI.collapseRemove([element.closest('.prow-item')], () => { AW.Nav.render(page); AW.Nav.refreshAll(page); });
      UI.snack(`已和 ${user(id).name} 成为好友`);
    },
    'friend.cancel': (element, event, page) => {
      UI.cancelFriendRequest(element.dataset.id);
      UI.collapseRemove([element.closest('.prow-item')], () => { AW.Nav.render(page); AW.Nav.refreshAll(page); });
    },
    'friend.reject': (element, event, page) => {
      const id = element.dataset.id;
      AW.D.friendRequests.splice(AW.D.friendRequests.indexOf(id), 1);
      M.haptic();
      UI.collapseRemove([element.closest('.prow-item')], () => { AW.Nav.render(page); AW.Nav.refreshAll(page); });
    },
  });

  // ================= 黑名单 =================
  const hideBlockedNote = () => (AW.S.hideBlocked ? '作品和评论都不显示' : '作品换成占位卡片，评论收成一行，点开能看');
  screens.blocklist = {
    layerClass: 'grouped',
    render() {
      const rows = AW.D.blocklist.map((id) => UI.userRow(id, `<button class="btn btn-gray" data-act="block.remove" data-id="${id}">解除拉黑</button>`)).join('');
      return UI.secondaryPage({
        title: '黑名单',
        body: UI.group(UI.cell({
          title: '完全隐藏他们的内容',
          sub: hideBlockedNote(),
          trail: UI.switchHtml('hideBlocked', AW.S.hideBlocked),
        })) + (rows
          ? UI.group(rows)
          : UI.empty('prohibit', '黑名单为空')),
      });
    },
    mount(page) {
      AW.Scroll.bindLargeTitle(page);
      // 这一页不重绘，滑块的动画才不会断；说明跟着换
      UI.bindSwitches(page.el, (key, value) => {
        AW.setS({ [key]: value }, { except: page });
        page.el.querySelector('.cell-sub').textContent = hideBlockedNote();
      });
    },
  };

  AW.defineActions({
    'block.remove': (element, event, page) => UI.confirmUnblock(element.dataset.id, () => UI.collapseRemove([element.closest('.prow-item')], () => { AW.Nav.render(page); AW.Nav.refreshAll(page); })),
  });

  // ================= 通知 =================
  const notificationText = { reply: '回复了你的评论', videoComment: '评论了你的视频', profile: '在你的主页留言' };
  screens.notifications = {
    layerClass: 'grouped',
    render() {
      const unread = UI.unreadNotifications();
      const cards = AW.D.notifications.map((item) => {
        const target = item.video ? AW.video(item.video) : null;
        return `<div class="group ncard" data-act="notif.open" data-id="${item.id}">
          <div class="ncard-top">
            ${avatar(item.user, 's')}
            <div class="ncard-event t-subhead"><b>${esc(user(item.user).name)}</b> ${notificationText[item.kind]}</div>
            <span class="t-footnote c2 ncard-time">${esc(item.time)}</span>
            ${item.unread ? '<i class="unread-dot" aria-label="未读"></i>' : ''}
          </div>
          <div class="ncard-quote t-subhead">${esc(item.quote)}</div>
          ${target ? `<div class="ncard-video"><div class="thumb mini">${UI.coverArt(target.art)}</div><span class="t-footnote c2 clamp1">来自视频：${esc(target.title)}</span></div>` : ''}
        </div>`;
      }).join('');
      return UI.secondaryPage({
        title: '通知',
        actions: `<button class="nav-btn text" data-act="notif.readAll" ${unread && UI.dataReady() ? '' : 'disabled'}>全部已读</button>`,
        body: UI.remote('notifications', () => cards || UI.empty('bell-simple', '没有通知')),
      });
    },
    mount(page) {
      AW.Scroll.bindLargeTitle(page);
      UI.bindRefresh(page, { refresh: () => AW.fetchNew('notifications'), redraw: () => AW.Nav.refreshAll() });
    },
  };

  /** 未读红点缩小淡出后删掉；done 在消失之后调用（通常是刷新计数），不靠定时器猜时长 */
  const fadeDot = (dot, done) => {
    if (!dot) { done && done(); return; }
    const spring = new M.Spring({ value: 1, ...M.SPRINGS.fade, precision: 0.004, onUpdate: (value) => { dot.style.transform = M.reduced() ? '' : `scale(${value})`; dot.style.opacity = value; } });
    spring.allowInReducedMotion = true;
    spring.to(0, { onRest: () => { dot.remove(); done && done(); } });
  };

  AW.defineActions({
    'notif.readAll': (element, event, page) => {
      AW.D.notifications.forEach((item) => { item.unread = false; });
      const dots = [...page.el.querySelectorAll('.unread-dot')];
      element.disabled = true;
      M.haptic();
      // 红点全部消失后再刷新各处的未读计数
      let pending = dots.length;
      if (!pending) AW.Nav.refreshAll(page);
      dots.forEach((dot) => fadeDot(dot, () => { if (--pending === 0) AW.Nav.refreshAll(page); }));
    },
    'notif.open': (element, event, page) => {
      const item = AW.D.notifications.find((entry) => entry.id === element.dataset.id);
      if (item.unread) { item.unread = false; fadeDot(element.querySelector('.unread-dot')); AW.Nav.refreshAll(page); }
      if (item.video) AW.Nav.push('video', { id: item.video, tab: 1 });
      else AW.Nav.push('author', { id: 'me' });
    },
  });

  // ================= 私信 =================
  screens.conversations = {
    render() {
      const rows = AW.D.conversations.map((item) => `
        <div class="prow-item conv-row" data-act="conv.open" data-id="${item.id}">
          ${avatar(item.user, 'm')}
          <div class="prow-body">
            <div class="conv-top"><span class="t-body semibold ellipsis">${esc(user(item.user).name)}</span><span class="t-footnote c2 num">${esc(item.time)}</span></div>
            <div class="conv-bottom"><span class="t-subhead c2 ellipsis">${esc(item.last)}</span>${item.unread ? '<i class="unread-dot" aria-label="未读"></i>' : ''}</div>
          </div>
        </div>`).join('');
      return UI.secondaryPage({ title: '私信', body: UI.remote('conversations', () => `<div class="plain-list">${rows}</div>`) });
    },
    mount(page) {
      AW.Scroll.bindLargeTitle(page);
      UI.bindRefresh(page, { refresh: () => AW.fetchNew('messages'), redraw: () => AW.Nav.refreshAll() });
    },
  };

  AW.defineActions({
    'conv.open': (element, event, page) => {
      const item = AW.D.conversations.find((entry) => entry.id === element.dataset.id);
      if (item.unread) { item.unread = false; fadeDot(element.querySelector('.unread-dot'), () => AW.Nav.refreshAll(AW.Nav.top())); }
      AW.Nav.push('chat', { id: item.id });
    },
  });

  // 同一个人连续发送的消息归为一组，昵称只在组顶出现一次
  const groupMessages = (list) => {
    const blocks = [];
    for (const message of list) {
      if (message.day) { blocks.push({ day: message.day }); continue; }
      const last = blocks[blocks.length - 1];
      if (last && last.user === message.user) last.items.push(message);
      else blocks.push({ user: message.user, items: [message] });
    }
    return blocks;
  };
  const bubbleGroup = (block) => `
    <div class="msg-group${block.user === 'me' ? ' mine' : ''}">
      ${avatar(block.user, 's')}
      <div class="msg-col">
        <div class="msg-name t-caption c2">${esc(user(block.user).name)}</div>
        ${block.items.map((message) => `<div class="bubble t-subhead">${esc(message.text)}<span class="bubble-time num">${esc(message.time)}</span></div>`).join('')}
      </div>
    </div>`;

  screens.chat = {
    render(page) {
      const messages = AW.D.messages[page.params.id] || [];
      const html = groupMessages(messages).map((block) => (block.day ? `<div class="day-sep t-caption c2">${esc(block.day)}</div>` : bubbleGroup(block))).join('');
      return `
        ${UI.navbar({ title: '消息', solid: true })}
        <div class="scroller"><div class="scroll-content pad-nav chat-content" data-chat>${UI.remote('chat', () => html)}</div></div>
        <div class="composer float-glass chat-composer">
          <div class="composer-row">
            <label class="field composer-field"><input placeholder="输入消息" maxlength="1000" enterkeyhint="send" /></label>
            <button class="composer-send" data-act="chat.send" aria-label="发送" disabled>${icon('arrow-up', 'bold')}</button>
          </div>
        </div>`;
    },
    mount(page) {
      const scroller = page.el.querySelector('.scroller');
      // 打开时停在末尾；之后的重画保留当时的位置
      if (!page.state.opened) {
        page.state.opened = true;
        requestAnimationFrame(() => { scroller.scrollTop = scroller.scrollHeight; });
      }
      // 顶部往下拉、底部往上拉都能刷新：对话停在末尾，长对话不用先翻到最上面。
      // 拿到新消息：新的那条淡入，列表平滑滚到它露出来；没有新消息就什么都不动
      let fresh = false;
      UI.bindRefresh(page, {
        tail: () => { const list = page.el.querySelector('[data-chat]'); return list.lastElementChild || list; },
        refresh: () => { fresh = AW.fetchNew('messages', page.params.id); },
        redraw: () => { if (fresh) AW.Nav.refreshAll(); },
        enter: () => {
          if (!fresh) return;
          UI.enterList([...page.el.querySelectorAll('.bubble')].pop(), 'fade');
          const current = page.el.querySelector('.scroller');
          AW.Scroll.absorbEnd(current);
          const overflow = chatEndOverflow(current, page.el.querySelector('[data-chat]')) - (current._over || 0);
          if (overflow > 0) AW.Scroll.to(current, current.scrollTop + overflow);
        },
      });
      const input = page.el.querySelector('.chat-composer input');
      const send = page.el.querySelector('.chat-composer .composer-send');
      input.addEventListener('input', () => { send.disabled = !input.value.trim(); });
      input.addEventListener('keydown', (event) => { if (event.key === 'Enter' && input.value.trim()) AW.actions['chat.send'](send, event, page); });
    },
    snackBottom: () => 84,
  };

  /**
   * 对话末尾（最后一组消息加内容的底部留白）比滚动区能看到的末尾多出多少（CSS 像素，负数表示还在可见范围内）。
   * 键盘开着时滚动区末尾有一段给键盘让位的留白（.scroller::after），这段不算可见范围；
   * 直接滚到 scrollHeight 会把这段留白也滚出来，短对话会被整个顶出屏幕
   */
  const chatEndOverflow = (scroller, content) => {
    const scale = AW.Device.scale;
    const tail = content.lastElementChild;
    const contentEnd = tail.getBoundingClientRect().bottom / scale + parseFloat(getComputedStyle(tail).marginBottom) + parseFloat(getComputedStyle(content).paddingBottom);
    const visibleEnd = scroller.getBoundingClientRect().bottom / scale - parseFloat(getComputedStyle(scroller, '::after').height);
    return contentEnd - visibleEnd;
  };

  AW.defineActions({
    'chat.send': (element, event, page) => {
      const input = page.el.querySelector('.chat-composer input');
      const text = input.value.trim();
      if (!text) return;
      const list = (AW.D.messages[page.params.id] = AW.D.messages[page.params.id] || []);
      const now = new Date();
      const time = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
      list.push({ user: 'me', text, time });
      const conversation = AW.D.conversations.find((item) => item.id === page.params.id);
      if (conversation) { conversation.last = text; conversation.time = time; }
      input.value = '';
      element.disabled = true;
      const container = page.el.querySelector('[data-chat]');
      const lastGroup = container.lastElementChild;
      let bubble;
      if (lastGroup && lastGroup.classList.contains('mine')) {
        lastGroup.querySelector('.msg-col').insertAdjacentHTML('beforeend', `<div class="bubble t-subhead">${esc(text)}<span class="bubble-time num">${time}</span></div>`);
        bubble = lastGroup.querySelector('.msg-col').lastElementChild;
      } else {
        container.insertAdjacentHTML('beforeend', bubbleGroup({ user: 'me', items: [{ text, time }] }));
        bubble = container.lastElementChild.querySelector('.bubble');
      }
      // 新气泡从输入栏的方向长出来
      if (!M.reduced()) {
        bubble.style.transformOrigin = '100% 100%';
        const spring = new M.Spring({ value: 0, ...M.SPRINGS.lift, precision: 0.002, onUpdate: (value) => { bubble.style.transform = `translate3d(0,${(1 - value) * 40}px,0) scale(${0.7 + 0.3 * value})`; bubble.style.opacity = M.clamp(value * 1.5, 0, 1); } });
        spring.to(1, { onRest: () => { bubble.style.transform = ''; } });
      }
      // 新消息只在会被挡住时才往上滚，滚到对话末尾刚好露出为止；内容不满一屏时不动
      const scroller = page.el.querySelector('.scroller');
      const overflow = chatEndOverflow(scroller, container);
      if (overflow > 0) AW.Scroll.to(scroller, scroller.scrollTop + overflow);
      M.haptic();
    },
  });

  // ================= 登录 =================
  screens.login = {
    render(page) {
      return `
        ${UI.navbar({ title: '' })}
        <div class="scroller"><div class="scroll-content login-content">
          <div class="login-icon">${AW.appIcon(72)}</div>
          <h1 class="t-title1">登录</h1>
          <form class="login-form" data-login-form>
            <div class="group form-group login-group">
              <label class="form-row">${icon('user')}<input data-login="user" enterkeyhint="next" placeholder="用户名或邮箱" autocomplete="username"></label>
              <label class="form-row">${icon('lock-simple')}<input data-login="password" type="password" enterkeyhint="go" placeholder="密码" autocomplete="current-password"><button type="button" class="field-clear" data-login="eye" aria-label="显示密码">${icon('eye')}</button></label>
            </div>
            <div class="login-error t-footnote danger"></div>
            <button type="submit" class="btn btn-filled btn-large btn-block">${page.state.loading ? '<span class="spinner on-tint"></span>登录中…' : '登录'}</button>
          </form>
          <div class="login-links t-footnote"><button class="tint" data-act="login.eula">用户协议</button><span class="c3">·</span><button class="tint" data-act="login.register">注册</button></div>
        </div></div>`;
    },
    mount(page) {
      page.el.querySelector('[data-login="eye"]').addEventListener('click', (event) => {
        event.preventDefault();
        const input = page.el.querySelector('[data-login="password"]');
        input.type = input.type === 'password' ? 'text' : 'password';
        event.currentTarget.innerHTML = icon(input.type === 'password' ? 'eye' : 'eye-slash');
      });
      page.el.querySelector('[data-login-form]').addEventListener('submit', (event) => {
        event.preventDefault();
        AW.actions['login.submit'](null, event, page);
      });
      const userInput = page.el.querySelector('[data-login="user"]');
      if (userInput) userInput.focus({ preventScroll: true });
    },
  };

  /** 摇头：带初速度的弹簧回到原位，像被轻轻推了一下 */
  const shake = (element) => {
    if (M.reduced()) return;
    const spring = new M.Spring({ value: 0, ...M.SPRINGS.shake, precision: 0.1, onUpdate: (value) => { element.style.transform = value ? `translate3d(${value}px,0,0)` : ''; } });
    spring.to(0, { velocity: 900 });
  };

  const isIwaraHost = (host) => host === 'iwara.tv' || host.endsWith('.iwara.tv');

  /** 打开外部链接：Iwara 自家站点直接打开（与应用的 ExternalLinkPolicy 一致），其他站点先提示核实链接，可选择信任站点 */
  UI.externalLink = (url) => {
    const host = url.replace(/^https?:\/\//, '').split('/')[0];
    if (isIwaraHost(host)) { UI.snack('原型里不会真的打开外部链接'); return; }
    UI.alert({
      title: '即将打开外部链接',
      message: `即将离开 Awara 访问第三方网站，请核实链接安全后再继续。<div class="alert-url num">${esc(url)}</div>`,
      check: { label: `一律信任此站点（${host}）`, on: false },
      stacked: true,
      actions: [
        { label: '继续访问', preferred: true, handler: () => UI.snack('原型里不会真的打开外部链接') },
        { label: '复制链接', handler: () => UI.snack('链接已复制', { iconName: 'link' }) },
        { label: '取消', role: 'cancel' },
      ],
    });
  };

  AW.defineActions({
    'login.submit': (element, event, page) => {
      if (page.state.loading) return;
      const name = page.el.querySelector('[data-login="user"]').value.trim();
      const password = page.el.querySelector('[data-login="password"]').value;
      const error = page.el.querySelector('.login-error');
      const group = page.el.querySelector('.login-group');
      if (!name || !password) { error.textContent = '请填写用户名或邮箱和密码'; shake(group); M.haptic('error'); return; }
      if (password === 'wrong') { error.textContent = '用户名或密码错误'; shake(group); M.haptic('error'); return; }
      page.state.loading = true;
      AW.Nav.render(page);
      setTimeout(() => {
        AW.setS({ account: 'ok' });
        AW.Nav.pop();
        UI.snack('登录成功', { iconName: 'check-circle' });
      }, AW.simDelay('request'));
    },
    'login.eula': () => UI.sheet({ title: '用户协议', body: AW.Boot.eulaListHtml(true) }),
    'login.register': () => UI.externalLink('https://www.iwara.tv/register'),
    'link.open': (element) => UI.externalLink(element.href),
  });
})();
