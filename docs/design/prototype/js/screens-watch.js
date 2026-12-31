/* 观看：视频详情与评论、作者主页、图片详情（Material 3） */
(() => {
  const AW = window.AW;
  const M = AW.M;
  const { UI, icon, esc, avatar, user, video } = AW;
  const screens = AW.screens;
  const P = AW.Player;

  // 7 形状变形 M3 Expressive 加载指示器（向下兼容降级）
  const loadingIndicator = (opts = { contained: false, size: 48 }) =>
    (UI.loadingIndicatorHtml ? UI.loadingIndicatorHtml(opts) : '<span class="spinner large" aria-label="加载中"></span>');
  /** 记录每个视频所属的播单集合，让详情页「播单」按钮和播单抽屉实时联动圆↔方形变 */
  const videoPlaylistsOf = (id) => {
    const map = (AW.R.videoPlaylists ??= {});
    if (!map[id]) {
      const existing = AW.D.playlists.filter((list) => Array.isArray(list.items) && list.items.includes(id)).map((list) => list.id);
      map[id] = new Set(existing.length ? existing : id === 'v2' ? ['p1', 'p2'] : []);
    }
    return map[id];
  };

  // ================= 评论组件（视频评论与作者留言共用） =================
  // 评论按页存放：第 1 页的键就是视频 ID 或 author:作者，之后的页是「键@页码」
  const COMMENTS_PER_PAGE = 20;
  const pageKeyOf = (key, pageNo) => (pageNo > 1 ? `${key}@${pageNo}` : key);
  const baseKeyOf = (pageKey) => pageKey.split('@')[0];
  const threadsOf = (pageKey) => (AW.D.comments[pageKey] ??= generatedPage(pageKey));
  /** 评论总数：第 1 页的真实数据，加上虚构的更早评论（只有 v2 有） */
  const commentCount = (key) => threadsOf(key).reduce((sum, thread) => sum + 1 + thread.replies.length, 0) + (key === 'v2' ? 116 : 0);
  const commentPages = (key) => Math.max(1, Math.ceil(commentCount(key) / COMMENTS_PER_PAGE));
  // 第 2 页以后的评论按页码虚构，同一页每次打开都一样
  const OLDER_TEXTS = ['雪花粒子的密度刚好，不会糊画面。', '请问天空盒是自己做的吗？', '镜头第二段的推拉好舒服。', '这个模型的头发物理调得真好。', '收藏了，等配布。', '60 帧看着太顺了。', '灯光颜色和音乐的情绪很搭。', '求动作出处！', '第三次刷了，还是好看。', '背景的远景处理学到了。'];
  const generatedPage = (pageKey) => {
    const [key, pageText] = pageKey.split('@');
    const pageNo = Number(pageText);
    if (!pageNo) return [];
    const people = Object.keys(AW.D.users).filter((id) => id !== 'me');
    return Array.from({ length: 5 }, (_, i) => {
      const seed = pageNo * 7 + i * 3;
      const reply = (j) => ({ id: `${pageKey}-${i}-${j}`, user: people[(seed + j + 2) % people.length], time: `${pageNo * 2} 天前`, text: OLDER_TEXTS[(seed + j + 5) % OLDER_TEXTS.length], replies: [] });
      return {
        id: `${pageKey}-${i}`, user: people[seed % people.length], time: `${pageNo * 2 - 1} 天前`,
        text: OLDER_TEXTS[seed % OLDER_TEXTS.length],
        replies: i % 2 === 0 ? Array.from({ length: (i % 4) / 2 + 1 }, (_, j) => reply(j)) : [],
      };
    });
  };
  const findComment = (key, id) => {
    for (const thread of threadsOf(key)) {
      if (thread.id === id) return { comment: thread, thread, list: threadsOf(key) };
      const reply = thread.replies.find((item) => item.id === id);
      if (reply) return { comment: reply, thread, list: thread.replies };
    }
    return null;
  };
  const authorOfKey = (pageKey) => {
    const key = baseKeyOf(pageKey);
    return key.startsWith('author:') ? key.slice(7) : video(key).author;
  };

  const isBlockedUser = (id) => id !== 'me' && AW.D.blocklist.includes(id);
  /** 作者主页是主动进去看的，他在自己主页写的留言照常显示 */
  const isBlockedComment = (key, comment) => isBlockedUser(comment.user) && baseKeyOf(key) !== `author:${comment.user}`;
  /** 完全隐藏时黑名单里的人的评论连同下面的回复都不显示 */
  const isHiddenComment = (key, comment) => AW.S.hideBlocked && isBlockedComment(key, comment);
  const shownReplies = (key, thread) => thread.replies.filter((reply) => !isHiddenComment(key, reply));
  /** 黑名单里的人的评论收成一行，点开才看得到是谁、写了什么 */
  const foldedCommentHtml = (key, comment, isTop, toggle) => `<div class="cm cm-folded" data-act="comment.unfold" data-key="${key}" data-cid="${comment.id}">
      <span class="avatar avatar-${isTop ? 's' : 'xs'} is-placeholder">${icon('prohibit')}</span>
      <div class="cm-body">
        <div class="cm-head"><span class="t-subhead c2">已拉黑用户的${key.startsWith('author:') ? '留言' : '评论'}</span><span class="cm-show">显示</span></div>
        ${toggle ? `<div class="cm-actions"><span class="nav-spacer"></span>${toggle}</div>` : ''}
      </div>
    </div>`;

  const commentHtml = (key, comment, isTop, thread) => {
    const person = user(comment.user);
    const badge = comment.user === authorOfKey(key) ? '<span class="label-tag tint">作者</span>' : comment.user === 'me' ? '<span class="label-tag">我</span>' : '';
    const image = comment.image
      ? AW.S.commentImages || comment.imageLoaded
        ? `<button class="cm-image" data-act="comment.image" data-art="${comment.image.join(',')}">${UI.coverArt([comment.image[0], comment.image[1], comment.image[1] + 20])}</button>`
        : `<button class="btn btn-gray cm-load" data-act="comment.loadImage" data-key="${key}" data-cid="${comment.id}">${icon('image', 'bold')}加载图片</button>`
      : '';
    const replyCount = shownReplies(key, thread).length;
    const toggle = isTop && replyCount
      ? `<button class="cm-toggle" data-act="comment.toggle">${thread.open ? `收起回复${icon('caret-up', 'bold')}` : `展开 ${replyCount} 条回复${icon('caret-down', 'bold')}`}</button>`
      : '';
    if (isBlockedComment(key, comment) && !comment.unfolded) return foldedCommentHtml(key, comment, isTop, toggle);
    return `<div class="cm" data-act="comment.tap" data-cid="${comment.id}">
      <button class="cm-avatar" data-act="openUser" data-id="${comment.user}">${avatar(comment.user, isTop ? 's' : 'xs')}</button>
      <div class="cm-body">
        <div class="cm-head"><b class="t-subhead semibold ellipsis">${esc(person.name)}</b>${UI.roleBadges(comment.user)}${badge}<span class="t-footnote c2 cm-time">${esc(comment.time)}</span>
          <button class="cm-more" data-act="comment.more" data-key="${key}" data-cid="${comment.id}" aria-label="评论操作">${icon('dots-three', 'bold')}</button></div>
        <p class="cm-text t-subhead">${esc(comment.text)}</p>
        ${image}
        <div class="cm-actions">
          <button class="cm-reply" data-act="comment.reply" data-key="${key}" data-thread="${thread.id}" data-user="${comment.user}" data-name="${esc(person.name)}" data-mention="${isTop ? '' : `@${esc(person.name)} `}">${icon('arrow-bend-up-left')}回复</button>
          <span class="nav-spacer"></span>${toggle}
        </div>
      </div>
    </div>`;
  };

  const threadHtml = (key, thread) => `
    <div class="cthread" data-thread="${thread.id}">
      ${commentHtml(key, thread, true, thread)}
      <div class="creplies${thread.open ? '' : ' closed'}">${shownReplies(key, thread).map((reply) => commentHtml(key, reply, false, thread)).join('')}</div>
    </div>`;

  /**
   * 评论列表：顶部一行「N 条评论 … 瀑布 | 分页」（和作品列表共用浏览方式），下面是评论。
   * 瀑布模式先加载第 1 页，滑到接近末尾接着加载；分页模式只有当前页，页码条浮在输入栏上方（commentFloatHtml）。
   * @param {string} key 视频 ID，或 author:作者 ID（作者主页的留言）
   * @param {number} pageNo 分页模式的当前页码，从 1 开始
   */
  UI.comments = (key, pageNo = 1) => `<div class="comment-pages" data-comment-key="${key}">${UI.remote('comments', () => commentsBody(key, pageNo))}</div>`;
  const commentsBody = (key, pageNo) => {
    const author = key.startsWith('author:');
    if (!threadsOf(key).length) return UI.empty('chat-circle', author ? '还没有留言' : '还没有评论，来说点什么');
    const flow = AW.S.feedMode === 'flow';
    const pageNos = flow ? Array.from({ length: commentPages(key) }, (_, i) => i + 1) : [pageNo];
    const pagesHtml = pageNos.map((no) => {
      const pageKey = pageKeyOf(key, no);
      const threads = threadsOf(pageKey).filter((thread) => !isHiddenComment(pageKey, thread));
      return threads.length ? `<div class="comments" data-comments="${pageKey}">${threads.map((thread) => threadHtml(pageKey, thread)).join('')}</div>` : '';
    }).filter(Boolean);
    let lists = flow ? UI.flowList(pagesHtml, (pages) => `<div>${pages.join('')}</div>`, 1) : pagesHtml.join('');
    if (!pagesHtml.length) lists = UI.empty('eye-slash', `这一页都是已拉黑用户的${author ? '留言' : '评论'}`);
    return `
      <div class="tools-row comment-tools"><span class="t-footnote c2 num">${commentCount(key)} 条${author ? '留言' : '评论'}</span><span class="nav-spacer"></span>${UI.segHtml(['瀑布', '分页'], flow ? 0 : 1, `data-mode-seg data-comment-mode="${key}"`, { compact: true })}</div>
      <div class="comment-lists">${lists}</div>`;
  };
  const currentCommentPage = (page, key) => (page.state.commentPages || {})[key] || 1;
  /** 评论的页码条：分页模式且不止一页时才有，和发现页同一个；其余情况右下角是回顶按钮 */
  const commentFloatHtml = (page, key) => {
    const pages = commentPages(key);
    return AW.S.feedMode === 'page' && pages > 1 && UI.dataReady() ? UI.pageFloatHtml(currentCommentPage(page, key), pages, 'comments', `data-key="${key}"`) : '';
  };
  const commentFloatOf = (page, key) => page.el.querySelector(`.page-float [data-act="comments.jump"][data-key="${key}"]`)?.closest('.page-float');
  /**
   * 某一块（评论、作品列表）的开头贴在吸顶栏下面时，它所在滚动区的 scrollTop 应该是多少。
   * 吸顶栏是页面顶栏（作者主页的 author-bar 也是 .navbar）和作者主页吸顶的标签行；视频页的评论区上面没有吸顶栏。
   * @returns {{scroller: HTMLElement, top: number}} top 已扣掉吸顶栏，可能超出能滚的范围（交给浏览器截断）
   */
  const blockTopUnderBars = (page, block) => {
    const scroller = block.closest('.scroller');
    const stuck = [...page.el.querySelectorAll('.navbar, .author-tabs')].reduce((sum, element) => sum + element.offsetHeight, 0);
    const top = (block.getBoundingClientRect().top - scroller.getBoundingClientRect().top) / AW.Device.scale + scroller.scrollTop - stuck;
    return { scroller, top };
  };
  /** 换页：原地重画这一块并换掉页码条，滚回评论开头（吸顶的栏下面）；还没滚到评论时不往下滚 */
  const showCommentPage = (page, key, pageNo) => {
    (page.state.commentPages ??= {})[key] = pageNo;
    const wrap = page.el.querySelector(`[data-comment-key="${key}"]`);
    wrap.outerHTML = UI.comments(key, pageNo);
    const fresh = page.el.querySelector(`[data-comment-key="${key}"]`);
    const float = commentFloatOf(page, key);
    if (float) float.outerHTML = commentFloatHtml(page, key);
    bindCommentModes(page, fresh);
    const { scroller, top } = blockTopUnderBars(page, fresh);
    scroller.scrollTop = Math.max(0, Math.min(scroller.scrollTop, top));
    return fresh;
  };
  /** 评论列表那一块（不含顶部的工具行），换页、换浏览方式后整块入场 */
  const enterComments = (wrap, motion) => {
    const lists = wrap && wrap.querySelector('.comment-lists');
    if (lists) UI.enterList(lists, motion);
  };
  /**
   * 评论顶部的「瀑布 | 分页」：和作品列表共用设置，滑块落定再写；设置变化会重绘页面，重绘后评论整块淡入。
   * @param {HTMLElement} root 在哪个范围里找（换页只重画了评论这一块，只绑新的那个）
   */
  const bindCommentModes = (page, root = page.el) => {
    root.querySelectorAll('[data-comment-mode]').forEach((seg) => UI.bindSeg(seg, { index: AW.S.feedMode === 'flow' ? 0 : 1, onSettle: (index) => {
      AW.setS({ feedMode: index === 0 ? 'flow' : 'page' });
      enterComments(page.el.querySelector(`[data-comment-key="${seg.dataset.commentMode}"]`), 'fade');
    } }));
  };

  // M3 底部评论输入栏：使用 Tonal Surface 容器，不使用毛玻璃
  UI.composer = (key, placeholder = '发表评论…') => (AW.loggedIn()
    ? `<div class="composer" data-composer="${key}" data-placeholder="${placeholder}">
        <div class="composer-reply"><span>回复 <b></b></span><button data-act="composer.clearReply" aria-label="取消回复">${icon('x-circle', 'fill')}</button></div>
        <div class="composer-row">${avatar('me', 's')}
          <label class="field composer-field"><input placeholder="${placeholder}" maxlength="500" enterkeyhint="send" /></label>
          <button class="composer-send" data-act="composer.send" aria-label="发送评论" disabled>${icon('arrow-up', 'bold')}</button>
        </div>
      </div>`
    : `<div class="composer"><div class="composer-row"><button class="btn btn-tinted btn-block" data-act="go" data-to="login">登录后${key.startsWith('author:') ? '留言' : '发表评论'}</button></div></div>`);

  /** 开头替用户填好的「@对方 」之后，用户自己写的字 */
  const writtenIn = (composer) => {
    const { value } = composer.querySelector('input');
    const mention = (composer.dataset.mention || '').trimEnd();
    return (value.startsWith(mention) ? value.slice(mention.length) : value).trim();
  };

  /** 换掉开头的「@对方 」，用户写的字留着。只有两层，回复别人的回复时要靠它说明回的是谁 */
  const setMention = (composer, mention) => {
    const written = writtenIn(composer);
    composer.dataset.mention = mention;
    composer.querySelector('input').value = mention + written;
    composer.querySelector('.composer-send').disabled = !written;
  };

  /**
   * 输入栏换成回复某一条的样子。
   * @param {{thread: string, threadPage: string, replyUser: string, replyName: string}} target 一级评论的 ID、它所在的页（可能在第 2 页以后）、回复的是谁
   */
  const showReplyTarget = (composer, target) => {
    Object.assign(composer.dataset, target);
    composer.classList.add('replying');
    composer.querySelector('.composer-reply b').textContent = target.replyName;
    composer.querySelector('input').placeholder = `回复 ${target.replyName}`;
  };

  /** 给评论输入栏绑上输入与回复目标 */
  const bindComposer = (page) => {
    const composer = page.el.querySelector('[data-composer]');
    if (!composer) return;
    const input = composer.querySelector('input');
    const send = composer.querySelector('.composer-send');
    input.addEventListener('input', () => { send.disabled = !writtenIn(composer); });
    // 页面重绘后，写到一半的字和回复的是谁都还在
    const { state } = page;
    if (state.draft) {
      const { text, reply } = state.draft;
      if (reply) showReplyTarget(composer, reply);
      input.value = text;
      send.disabled = !writtenIn(composer);
    }
    page.cleanup.push(() => {
      const { thread, threadPage, replyUser, replyName, mention } = composer.dataset;
      state.draft = { text: input.value, reply: thread && { thread, threadPage, replyUser, replyName, mention } };
    });
    input.addEventListener('keydown', (event) => { if (event.key === 'Enter' && writtenIn(composer)) AW.actions['composer.send'](send, event, page); });
    // 写新评论、新留言：键盘一弹就把评论列表的开头滚到吸顶栏下面，免得输入栏上方只剩头图和资料（作者主页的留言）；
    // 已经往下翻到评论里的不动。回复某一条时由「回复」负责露出那一条（Keyboard.keepAbove）
    input.addEventListener('focus', () => {
      if (!AW.S.simKeyboard || composer.classList.contains('replying')) return;
      const list = page.el.querySelector(`[data-comment-key="${composer.dataset.composer}"]`);
      if (!list) return;
      const { scroller, top } = blockTopUnderBars(page, list);
      if (scroller.scrollTop < top - 1) AW.Scroll.to(scroller, top);
    });
  };

  const rerenderThread = (key, threadId, root) => {
    const thread = threadsOf(key).find((item) => item.id === threadId);
    const element = root.querySelector(`[data-comments="${key}"] [data-thread="${threadId}"]`);
    if (thread && element) element.outerHTML = threadHtml(key, thread);
  };

  AW.defineActions({
    'comment.toggle': (element) => {
      const threadEl = element.closest('.cthread');
      const key = element.closest('[data-comments]').dataset.comments;
      const thread = threadsOf(key).find((item) => item.id === threadEl.dataset.thread);
      thread.open = !thread.open;
      const replies = threadEl.querySelector('.creplies');
      // 先按当前高度起步（收着时是 0），再去掉收起的类：之后高度由内联样式接管
      UI.springHeight(replies, thread.open);
      replies.classList.remove('closed');
      element.innerHTML = thread.open ? `收起回复${icon('caret-up', 'bold')}` : `展开 ${shownReplies(key, thread).length} 条回复${icon('caret-down', 'bold')}`;
    },
    'comment.unfold': (element, event, page) => {
      const { key, cid } = element.dataset;
      const found = findComment(key, cid);
      found.comment.unfolded = true;
      rerenderThread(key, found.thread.id, page.el);
    },
    'comment.more': (element, event, page) => {
      const { key, cid } = element.dataset;
      const found = findComment(key, cid);
      if (!found) return;
      const mine = found.comment.user === 'me';
      const items = [{ label: '复制', icon: 'copy', handler: () => UI.snack('已复制评论', { iconName: 'check-circle' }) }];
      if (mine) {
        items.unshift({ label: '编辑评论', icon: 'pencil-simple', handler: () => UI.alert({
          title: '编辑评论',
          field: { value: found.comment.text, placeholder: '输入评论内容' },
          actions: [
            { label: '取消', role: 'cancel' },
            { label: '保存', preferred: true, handler: (box) => {
              const text = box.querySelector('textarea').value.trim();
              if (!text) return false;
              found.comment.text = text;
              rerenderThread(key, found.thread.id, page.el);
              return true;
            } },
          ],
        }) });
        items.push({ separator: true }, { label: '删除评论', icon: 'trash', destructive: true, handler: () => UI.alert({
          title: '删除这条评论？',
          message: '此操作无法撤销。',
          actions: [
            { label: '取消', role: 'cancel', preferred: true },
            { label: '删除', role: 'destructive', handler: () => {
              const target = page.el.querySelector(`[data-comments="${key}"] [data-cid="${cid}"]`);
              const removeFrom = found.list;
              removeFrom.splice(removeFrom.indexOf(found.comment), 1);
              const element2 = found.thread === found.comment ? target.closest('.cthread') : target;
              UI.collapseRemove([element2], () => { if (found.thread !== found.comment) rerenderThread(key, found.thread.id, page.el); });
              UI.snack('已删除评论');
            } },
          ],
        }) });
      }
      if (!mine) {
        const author = found.comment.user;
        const done = () => {
          // 正在回复的这一组要被收起或隐藏了，改成发一级评论，写好的字留着
          const composer = page.el.querySelector('[data-composer]');
          const isAnswering = composer && composer.dataset.thread && (composer.dataset.replyUser === author || composer.dataset.thread === found.thread.id && found.thread.user === author);
          if (isAnswering) AW.actions['composer.clearReply'](composer.querySelector('[data-act="composer.clearReply"]'));
          AW.Nav.render(page);
        };
        items.push({ separator: true }, AW.D.blocklist.includes(author)
          ? { label: '解除拉黑', icon: 'prohibit', handler: () => UI.confirmUnblock(author, done) }
          : { label: '拉黑用户', icon: 'prohibit', destructive: true, handler: () => UI.confirmBlock(author, done) });
      }
      UI.menu(element, items);
    },
    // 点评论的文字和空白处等于点「回复」。没登录时不跳走；键盘开着时这一下只收键盘
    'comment.tap': (element, event, page) => {
      if (!AW.loggedIn() || AW.Keyboard.closedByPress) return;
      AW.actions['comment.reply'](element.querySelector('.cm-reply'), event, page);
    },
    'comment.reply': (element, event, page) => {
      if (!AW.loggedIn()) { AW.Nav.push('login'); return; }
      const composer = page.el.querySelector(`[data-composer="${baseKeyOf(element.dataset.key)}"]`);
      if (!composer) return;
      const { thread, key, user: replyUser, name: replyName } = element.dataset;
      showReplyTarget(composer, { thread, threadPage: key, replyUser, replyName });
      setMention(composer, element.dataset.mention);
      // 键盘弹出后，被回复的那一条要露在输入栏上方
      AW.Keyboard.keepAbove(element.closest('.cm'), composer);
      composer.querySelector('input').focus();
    },
    'composer.clearReply': (element) => {
      const composer = element.closest('[data-composer]');
      delete composer.dataset.thread;
      delete composer.dataset.threadPage;
      composer.classList.remove('replying');
      composer.querySelector('input').placeholder = composer.dataset.placeholder;
      setMention(composer, '');
    },
    'composer.send': (element, event, page) => {
      const composer = element.closest('[data-composer]');
      const input = composer.querySelector('input');
      if (!writtenIn(composer)) return;
      const text = input.value.trim();
      input.value = '';
      element.disabled = true;
      const key = composer.dataset.composer;
      const comment = { id: `n${Date.now()}`, user: 'me', time: '刚刚', text, replies: [] };
      const threadId = composer.dataset.thread;
      if (threadId) {
        const pageKey = composer.dataset.threadPage;
        const thread = threadsOf(pageKey).find((item) => item.id === threadId);
        thread.replies.push(comment);
        thread.open = true;
        rerenderThread(pageKey, threadId, page.el);
        AW.actions['composer.clearReply'](composer.querySelector('[data-act="composer.clearReply"]'));
      } else {
        // 新评论排在第 1 页最前面；正在看后面的页时先翻回第 1 页
        if (currentCommentPage(page, key) !== 1) showCommentPage(page, key, 1);
        threadsOf(key).unshift(comment);
        const list = page.el.querySelector(`[data-comments="${key}"]`);
        if (list) {
          list.insertAdjacentHTML('afterbegin', threadHtml(key, comment));
          UI.springHeight(list.firstElementChild, true, { from: 0 });
          const scroller = list.closest('.scroller');
          if (scroller) AW.Scroll.to(scroller, 0);
        } else {
          AW.Nav.render(page);
        }
      }
      M.haptic();
    },
    'comment.loadImage': (element, event, page) => {
      const found = findComment(element.dataset.key, element.dataset.cid);
      found.comment.imageLoaded = true;
      rerenderThread(element.dataset.key, found.thread.id, page.el);
    },
    'comment.image': (element) => {
      const art = element.dataset.art.split(',').map(Number);
      openImagePreview(element, { content: UI.coverArt([art[0], art[1], art[1] + 20]) });
    },
    'video.linkAuthor': (element, event, page) => {
      const entry = AW.D.downloaded.find((downloaded) => downloaded.video === element.dataset.id);
      UI.openLinkAuthor([entry], () => AW.Nav.render(page));
    },
  });
  // 评论的页码条和回顶：和作品列表同一套；数据到了原地换掉这一块、滚回评论开头，新的一页从对应的一侧整块滑入
  UI.definePageFloatActions('comments', (element, page) => {
    const key = element.dataset.key;
    return {
      pageNo: currentCommentPage(page, key),
      pages: commentPages(key),
      paging: ((page.state.commentPaging ??= {})[key] ??= {}),
      scroller: page.el.querySelector(`[data-comment-key="${key}"]`).closest('.scroller'),
      load: (target, direction) => enterComments(showCommentPage(page, key, target), direction),
    };
  });

  const MAX_ZOOM = 5;
  const DOUBLE_TAP_ZOOM = 2.5;
  const DOUBLE_TAP_MS = 300;
  /**
   * 看图的缩放和平移，图片详情和大图预览共用。view 的 x、y 是图片中心离可视区中心多远，s 是倍数；
   * 下面的 focus 是手指离可视区中心多远。
   * @param {object} options stage() 可视区的大小；image() 没放大时图片的大小；draw() 画一帧；onZoom(zoomed) 放大或复原时调用
   */
  const createZoom = ({ stage, image, draw, onZoom = () => {} }) => {
    const view = { x: 0, y: 0, s: 1 };
    const springOf = (key, precision) => new M.Spring({ value: view[key], ...M.SPRINGS.page, precision, onUpdate: (value) => { view[key] = value; draw(); } });
    const x = springOf('x', 0.2);
    const y = springOf('y', 0.2);
    const s = springOf('s', 0.002);
    const limitOf = (scale) => ({ x: Math.max(0, (image().w * scale - stage().w) / 2), y: Math.max(0, (image().h * scale - stage().h) / 2) });
    const inside = (scale, to) => {
      const limit = limitOf(scale);
      return { x: M.clamp(to.x, -limit.x, limit.x), y: M.clamp(to.y, -limit.y, limit.y) };
    };
    const isZoomed = () => view.s > 1.01;
    return {
      view,
      isZoomed,
      /** 双击：在点按处放大，再双击复原 */
      toggle(focus) {
        const scale = isZoomed() ? 1 : DOUBLE_TAP_ZOOM;
        const to = inside(scale, { x: -focus.x * (scale - 1), y: -focus.y * (scale - 1) });
        x.to(to.x);
        y.to(to.y);
        s.to(scale);
        onZoom(scale > 1);
      },
      /** 滚轮代替双指：以指针那一点为准 */
      pinch(factor, focus) {
        const scale = M.clamp(view.s * factor, 1, MAX_ZOOM);
        const k = scale / view.s;
        const to = inside(scale, { x: focus.x - (focus.x - view.x) * k, y: focus.y - (focus.y - view.y) * k });
        x.set(to.x);
        y.set(to.y);
        s.set(scale);
        onZoom(isZoomed());
      },
      /** 按住放大的图：跟手平移，过边有阻力，松手有惯性 */
      grab() {
        x.stop();
        y.stop();
        const from = { x: view.x, y: view.y };
        const limit = limitOf(view.s);
        const held = (value, max) => (Math.abs(value) > max ? Math.sign(value) * (max + M.rubberband(Math.abs(value) - max, stage().w)) : value);
        return {
          move(dx, dy) { x.set(held(from.x + dx, limit.x)); y.set(held(from.y + dy, limit.y)); },
          release(velocity) {
            const to = inside(view.s, { x: view.x + M.project(velocity.x, 0.995), y: view.y + M.project(velocity.y, 0.995) });
            x.to(to.x, { velocity: velocity.x });
            y.to(to.y, { velocity: velocity.y });
          },
        };
      },
      reset() { x.set(0); y.set(0); s.set(1); onZoom(false); },
    };
  };
  const focusIn = (element, event) => {
    const rect = element.getBoundingClientRect();
    return { x: (event.clientX - rect.left - rect.width / 2) / AW.Device.scale, y: (event.clientY - rect.top - rect.height / 2) / AW.Device.scale };
  };
  const bindWheelZoom = (element, zoom) => element.addEventListener('wheel', (event) => {
    event.preventDefault();
    zoom.pinch(Math.exp(-event.deltaY * 0.002), focusIn(element, event));
  }, { passive: false });

  /**
   * 量被点的图在页面上的位置（相对页面层，CSS 像素）。
   * @returns {{live: object, rest: object, radius: number, clip: object}} live 此刻看到的样子（可能正被按着、缩小了）；
   *   rest 松手后的原样；radius 圆角；clip 四边各被多少像素的滚动区边缘或吸顶标签栏挡住
   */
  const measureSlot = (source, page) => {
    const scale = AW.Device.scale;
    const origin = page.layer.getBoundingClientRect();
    const boxOf = (element) => {
      const r = element.getBoundingClientRect();
      return { x: (r.left - origin.left) / scale, y: (r.top - origin.top) / scale, w: r.width / scale, h: r.height / scale };
    };
    const live = boxOf(source);
    // 按下的缩小以可点的那一层为中心，按它当前的比例还原
    const pressed = source.closest('[data-act]');
    const k = new DOMMatrix(getComputedStyle(pressed).transform).a;
    const p = boxOf(pressed);
    const center = { x: p.x + p.w / 2, y: p.y + p.h / 2 };
    const rest = { x: center.x + (live.x - center.x) / k, y: center.y + (live.y - center.y) / k, w: live.w / k, h: live.h / k };
    const radiusText = getComputedStyle(source).borderTopLeftRadius;
    const radius = radiusText.endsWith('%') ? (rest.w * parseFloat(radiusText)) / 100 : parseFloat(radiusText) || 0;
    const view = boxOf(source.closest('.scroller'));
    const bars = [...page.el.querySelectorAll('.video-tabs, .author-tabs')].map(boxOf).filter((bar) => bar.y <= rest.y && bar.y + bar.h > view.y);
    const top = Math.max(view.y, ...bars.map((bar) => bar.y + bar.h));
    return { live, rest, radius, clip: { top: Math.max(0, top - rest.y), bottom: Math.max(0, rest.y + rest.h - view.y - view.h) } };
  };

  /**
   * 大图预览：从被点的那张图的位置放大到全屏宽，关闭时缩回去。评论图片、作者头图、作者头像共用。
   * 预览放在图所在的页面层里，不放全局浮层：收回途中又返回一次，它跟着这个页面一起退走，不会飞到下一页上。
   * 页面上压着原图的东西（头图上的头像和顶栏按钮、评论上的输入栏和页码条）在大图上方复制一份，随放大淡出、随收回淡入，
   * 图就一直在它们后面。
   * 双击或滚轮放大，放大后拖动平移；没放大时往下拖关闭，点一下也关闭。
   * @param {HTMLElement} source 被点的那张图本身：起点的位置、大小和圆角取它的（头像是圆的，放大时连续变成直角）
   * @param {{content: string, ratio?: number}} options content 大图内容的 HTML，尺寸要随容器缩放；带 data-ip-fade 的部分只属于
   *   页面上的小图（头图的暗角），放大时淡出；ratio 大图的宽高比（宽 / 高），不给就和起点一样。头图在页面上是裁过的，预览按原图比例显示完整的图
   * @param {{index: number, items: Array<{content: string, ratio: number}>, sourceOf: (index: number) => HTMLElement, onTurn: (index: number) => void, onProgress: (progress: number) => void}} [gallery]
   *   一组图左右翻着看：没放大时横着拖翻页，翻到哪张就缩回哪张那里。onTurn 让页面在底下跟着翻过去；
   *   onProgress 每一帧报一次展开了多少（0 是原处，1 是占满整屏），页面上的抽屉跟着让开
   */
  const openImagePreview = (source, { content, ratio }, gallery) => {
    const page = AW.Nav.pageOf(source);
    let slot = measureSlot(source, page);
    let index = gallery ? gallery.index : 0;
    const targetOf = (value) => {
      const h = Math.min(844, 390 / value);
      return { w: h * value, h, x: (390 - h * value) / 2, y: (844 - h) / 2 };
    };
    let target = targetOf(ratio || slot.rest.w / slot.rest.h);
    const element = document.createElement('div');
    element.className = 'image-preview';
    // 大图预览永远是黑底：按钮用深色主题的配色，不随应用的浅色主题变
    element.innerHTML = `<div class="ip-bg"></div>${gallery ? '<div class="ip-img" data-side="-1"></div><div class="ip-img" data-side="1"></div>' : ''}<div class="ip-img" data-side="0">${content}</div><div class="ip-over"></div>
      <div class="ip-bar theme-dark"><button class="nav-btn" data-ip="close" aria-label="关闭">${icon('x', 'bold')}</button><span class="nav-spacer ip-count num" data-ip-count></span><button class="nav-btn" data-ip="link" aria-label="复制图片链接">${icon('link', 'bold')}</button><button class="btn btn-gray" data-ip="save">${icon('download-simple', 'bold')}保存图片</button></div>`;
    const img = element.querySelector('.ip-img[data-side="0"]');
    const sides = [...element.querySelectorAll('.ip-img:not([data-side="0"])')];
    const count = element.querySelector('[data-ip-count]');
    /** 两边各放一张，拖的时候跟着露出来 */
    const fillSides = () => {
      if (!gallery) return;
      count.textContent = gallery.items.length > 1 ? `${index + 1} / ${gallery.items.length}` : '';
      for (const side of sides) {
        const item = gallery.items[index + Number(side.dataset.side)];
        side.innerHTML = item ? item.content : '';
      }
    };
    fillSides();
    const bg = element.querySelector('.ip-bg');
    const bar = element.querySelector('.ip-bar');
    const over = element.querySelector('.ip-over');
    const shade = element.querySelector('[data-ip-fade]');
    const copyCovering = () => {
      const origin = page.layer.getBoundingClientRect();
      const s = source.getBoundingClientRect();
      over.replaceChildren(...[...page.el.querySelectorAll('.navbar, .composer, .float-dock, .avatar-ring')].flatMap((item) => {
        const r = item.getBoundingClientRect();
        if (item.contains(source) || r.right <= s.left || r.left >= s.right || r.bottom <= s.top || r.top >= s.bottom) return [];
        const copy = item.cloneNode(true);
        const px = (value) => `${value / AW.Device.scale}px`;
        copy.classList.remove('is-pressed');
        Object.assign(copy.style, { position: 'absolute', left: px(r.left - origin.left), top: px(r.top - origin.top), right: 'auto', bottom: 'auto', width: px(r.width), height: px(r.height), margin: '0', transform: 'none', transition: 'none' });
        return [copy];
      }));
    };
    copyCovering();
    page.layer.append(element);
    let settled = 0;
    let progress = 0;
    // 没放大时往下拖：图跟着手指、越往下越小，黑底变淡，按钮先消失。from 是手指按着的那一点，缩小时它不动
    const drag = { x: 0, y: 0, from: { x: 0, y: 0 } };
    const dragged = () => M.clamp(drag.y / (844 * 0.6), 0, 1);
    /** 完全放大时图片在哪里，算上缩放、平移和往下拖 */
    const openRect = () => {
      const { x, y, s } = zoom.view;
      const w = target.w * s;
      const h = target.h * s;
      const k = 1 - 0.3 * dragged();
      const left = target.x + (target.w - w) / 2 + x;
      const top = target.y + (target.h - h) / 2 + y;
      return { x: drag.from.x + (left - drag.from.x) * k + drag.x, y: drag.from.y + (top - drag.from.y) * k + drag.y, w: w * k, h: h * k };
    };
    // 翻页：拖了多少，1 是下一张正好到位
    let turned = 0;
    const draw = () => {
      const t = progress;
      const open = openRect();
      const mix = (key) => M.lerp(M.lerp(slot.live[key], slot.rest[key], settled), open[key], t);
      const hidden = 1 - M.clamp(t, 0, 1);
      img.style.transform = `translate3d(${mix('x') - turned * 390}px,${mix('y')}px,0)`;
      for (const side of sides) {
        const step = Number(side.dataset.side);
        const item = turned * step > 0 && gallery.items[index + step];
        side.style.visibility = item ? '' : 'hidden';
        if (!item) continue;
        const at = targetOf(item.ratio);
        Object.assign(side.style, { transform: `translate3d(${at.x + (step - turned) * 390}px,${at.y}px,0)`, width: `${at.w}px`, height: `${at.h}px` });
      }
      img.style.width = `${mix('w')}px`;
      img.style.height = `${mix('h')}px`;
      img.style.borderRadius = `${Math.max(0, M.lerp(slot.radius, 0, t))}px`;
      img.style.clipPath = slot.clip.top || slot.clip.bottom ? `inset(${slot.clip.top * hidden}px 0 ${slot.clip.bottom * hidden}px)` : '';
      bg.style.opacity = M.clamp(t, 0, 1) * (1 - dragged());
      bar.style.opacity = M.clamp(t * 2 - 1, 0, 1) * M.clamp(1 - dragged() * 3, 0, 1);
      for (const copy of over.children) copy.style.opacity = M.clamp(1 - t * 2, 0, 1);
      if (shade) shade.style.opacity = hidden;
      if (gallery) gallery.onProgress(M.clamp(t, 0, 1) * (1 - dragged()));
    };
    const spring = new M.Spring({ value: 0, ...M.SPRINGS.page, precision: 0.002, onUpdate: (value) => { progress = value; draw(); } });
    // 点下去时图还缩着：从看到的大小飞起，路上把按下的缩小放开，不会一开始跳大一圈
    const release = new M.Spring({ value: 0, ...M.SPRINGS.control, precision: 0.004, onUpdate: (value) => { settled = value; draw(); } });
    const zoom = createZoom({ stage: () => ({ w: 390, h: 844 }), image: () => target, draw });
    bindWheelZoom(element, zoom);
    const backX = new M.Spring({ ...M.SPRINGS.page, precision: 0.2, onUpdate: (value) => { drag.x = value; draw(); } });
    const backY = new M.Spring({ ...M.SPRINGS.page, precision: 0.2, onUpdate: (value) => { drag.y = value; draw(); } });
    /** 翻到了第几张：大图换成它，页面在底下也翻过去，关闭时缩回它那里 */
    const turnTo = (next) => {
      if (next === index) return;
      zoom.reset();
      turned -= next - index;
      index = next;
      const item = gallery.items[index];
      img.innerHTML = item.content;
      target = targetOf(item.ratio);
      source.style.visibility = '';
      gallery.onTurn(index);
      source = gallery.sourceOf(index);
      if (!reduced) source.style.visibility = 'hidden';
      fillSides();
    };
    const turning = new M.Spring({ ...M.SPRINGS.page, precision: 0.0006, onUpdate: (value) => { turned = value; draw(); } });
    const reduced = M.reduced();
    // 放大的就是被点的那张：飞行期间原处的图藏起来，不会同时看到两张；减少动态效果时整块淡入淡出，原图不用藏
    if (reduced) {
      settled = progress = 1;
      draw();
      M.fade(element, 0, 1);
    } else {
      source.style.visibility = 'hidden';
      draw();
      spring.to(1);
      release.to(1);
    }
    const setStatusBar = (light) => { page.darkCover = light; AW.Nav.updateChrome(); };
    setStatusBar(true);
    const done = () => { element.remove(); source.style.visibility = ''; if (gallery) gallery.onProgress(0); };
    /** @param {{x: number, y: number}} [thrown] 往下拖着松手时的速度，图片接着这个速度飞回去 */
    const close = (thrown) => {
      element.style.pointerEvents = 'none';
      setStatusBar(false);
      if (reduced) M.fade(element, 1, 0, { onRest: done });
      else {
        slot = measureSlot(source, page);
        copyCovering();
        const open = openRect();
        const path = { x: open.x + open.w / 2 - slot.rest.x - slot.rest.w / 2, y: open.y + open.h / 2 - slot.rest.y - slot.rest.h / 2 };
        const length = path.x ** 2 + path.y ** 2;
        const velocity = thrown && length > 1 ? M.clamp((thrown.x * path.x + thrown.y * path.y) / length, -10, 10) : undefined;
        spring.to(0, { velocity, onRest: done });
      }
      UI.closeExternal(entry);
    };
    const entry = { close: () => close(), destroy: () => { page.darkCover = false; done(); } };
    UI.registerExternal(entry);
    element.addEventListener('pointerdown', (event) => {
      if (event.button !== 0 || event.target.closest('.ip-bar') || AW.Nav.isEdgePoint(event)) return;
      const from = { x: drag.x, y: drag.y };
      const pan = zoom.isZoomed() && zoom.grab();
      if (!pan) {
        backX.stop();
        backY.stop();
        // 弹回到一半又按住时还用上次按着的那一点，换了会跳
        if (!drag.y) {
          const focus = focusIn(element, event);
          drag.from = { x: focus.x + 195, y: focus.y + 422 };
        }
      }
      const tracker = new M.VelocityTracker();
      let mode = drag.y ? 'drag' : '';
      turning.stop();
      const turnedFrom = turned;
      const onMove = (moveEvent) => {
        const dx = (moveEvent.clientX - event.clientX) / AW.Device.scale;
        const dy = (moveEvent.clientY - event.clientY) / AW.Device.scale;
        tracker.add(dx, dy);
        if (!mode && Math.hypot(dx, dy) > M.GESTURE.slop) mode = pan ? 'pan' : dy > Math.abs(dx) ? 'drag' : gallery && Math.abs(dx) > Math.abs(dy) ? 'turn' : 'none';
        if (mode === 'pan') pan.move(dx, dy);
        if (mode === 'turn') {
          const next = turnedFrom - dx / 390;
          const ended = next < 0 ? index === 0 : index === gallery.items.length - 1;
          turned = ended ? Math.sign(next) * M.rubberband(Math.abs(next) * 390, 390) / 390 : M.clamp(next, -1, 1);
          draw();
        }
        if (mode === 'drag') {
          const y = from.y + dy;
          Object.assign(drag, { x: from.x + dx, y: y < 0 ? -M.rubberband(-y, 422) : y });
          draw();
        }
      };
      const onUp = () => {
        window.removeEventListener('pointermove', onMove);
        window.removeEventListener('pointerup', onUp);
        window.removeEventListener('pointercancel', onUp);
        const velocity = tracker.velocity();
        if (mode === 'pan') pan.release(velocity);
        if (mode === 'turn' || turned) {
          const landing = M.clamp(Math.round(turned - M.project(velocity.x) / 390), -1, 1);
          turnTo(M.clamp(index + (mode === 'turn' ? landing : 0), 0, gallery.items.length - 1));
          turning.value = turned;
          turning.to(0, { velocity: -velocity.x / 390 });
        }
        if (mode !== 'drag') return;
        if (drag.y + M.project(velocity.y) > 844 * 0.15) { close(velocity); return; }
        for (const [back, key] of [[backX, 'x'], [backY, 'y']]) {
          back.value = drag[key];
          back.to(0, { velocity: velocity[key] });
        }
      };
      window.addEventListener('pointermove', onMove);
      window.addEventListener('pointerup', onUp);
      window.addEventListener('pointercancel', onUp);
    });
    // 点一下关闭，要先等一会儿看是不是双击
    let pendingTap = 0;
    element.addEventListener('click', (event) => {
      const action = event.target.closest('[data-ip]')?.dataset.ip;
      if (action === 'close') { close(); return; }
      if (action === 'save') { UI.snack('图片已保存', { iconName: 'check-circle' }); return; }
      if (action === 'link') { UI.snack('已复制到剪贴板', { iconName: 'link' }); return; }
      if (event.target.closest('.ip-bar')) return;
      if (pendingTap) {
        clearTimeout(pendingTap);
        pendingTap = 0;
        zoom.toggle(focusIn(element, event));
        return;
      }
      pendingTap = setTimeout(() => { pendingTap = 0; if (element.isConnected) close(); }, DOUBLE_TAP_MS);
    });
  };

  // ================= 视频详情 =================
  const authorCardHtml = (authorId) => {
    const author = user(authorId);
    return `<div class="group author-card">
          <div class="cell" data-act="openUser" data-id="${author.id}">
            ${avatar(author.id, 'm')}
            <div class="cell-body">${UI.nameLine(author.id, author.name, 't-headline')}<div class="cell-sub">${esc(author.followers)}关注者\u2003${author.works} 个作品</div></div>
            ${UI.followButton(author.id)}
          </div>
        </div>`;
  };

  /**
   * 站上已删除的本地视频：只能播放本地文件，没有清晰度选择、评论、点赞和播单，所以不分「简介 | 评论」，
   * 播放器下面直接是标题、作者和文件信息（分组列表样式）。作者可以在这里直接关联或修改。
   */
  const localDetailHtml = (id) => {
    const item = video(id);
    const entry = AW.D.downloaded.find((downloaded) => downloaded.video === id);
    const authorId = AW.downloadedAuthor(entry);
    const author = authorId && user(authorId);
    const linkButton = `<button class="btn btn-small ${author ? 'btn-gray' : 'btn-tinted'}" data-act="video.linkAuthor" data-id="${id}">${author ? '修改' : '关联作者'}</button>`;
    // 站上找得到的作者点进主页；未知作者和已注销的作者没有主页
    const authorCell = `<div class="cell" ${author && !author.offline ? `data-act="openUser" data-id="${authorId}"` : 'data-nopress'}>
        ${avatar(authorId, 'm')}
        <div class="cell-body"><div class="cell-title ellipsis">${esc(author ? author.name : '未知作者')}</div>
          ${author ? `<div class="cell-sub">@${esc(author.handle)} · ${author.offline ? '站上找不到这个账号' : '手动关联'}</div>` : ''}</div>
        <div class="cell-trail">${linkButton}</div>
      </div>`;
    return `
      <div class="local-head">
        <h2 class="t-title3 t-emph-title">${esc(item.title)}</h2>
        <div class="local-status t-footnote"><span class="is-downloaded">${icon('check-circle', 'fill')}已下载</span><span class="is-deleted">${icon('cloud-slash')}站上已删除</span></div>
      </div>
      ${UI.group(authorCell, { title: '作者' })}
      ${UI.group([
        UI.cell({ title: '画质', trail: esc(entry.quality) }),
        UI.cell({ title: '大小', trail: AW.formatSize(entry.size) }),
        UI.cell({ title: '下载日期', trail: esc(entry.date) }),
      ].join(''), { title: '文件' })}`;
  };

  // 画质从低到高；已下载的视频只能换更高的画质重新下载（应用的 evaluateDownloadEnqueue）
  const QUALITY_RANK = ['360', '540', '1080', 'Source'];
  const downloadedEntry = (id) => AW.D.downloaded.find((entry) => entry.video === id);
  const activeTask = (id) => AW.D.tasks.find((task) => task.video === id);
  /** 下载按钮的三种状态：可下载、下载中（.is-active）、已下载（.is-done） */
  const downloadButtonHtml = (id) => {
    const entry = downloadedEntry(id);
    if (activeTask(id)) return `<button class="act-btn is-active is-downloading" data-act="video.download" data-id="${id}">${icon('arrow-circle-down', 'fill')}<span>下载中</span></button>`;
    if (entry) return `<button class="act-btn is-done is-downloaded" data-act="video.download" data-id="${id}">${icon('check-circle', 'fill')}<span>已下载</span></button>`;
    return `<button class="act-btn" data-act="video.download" data-id="${id}">${icon('download-simple')}<span>下载</span></button>`;
  };
  /** 播单按钮：已加入任一播单时呈现 M3 Expressive 选中圆→方形变 */
  const playlistButtonHtml = (id) => {
    const inPlaylist = AW.loggedIn() && videoPlaylistsOf(id).size > 0;
    return `<button class="act-btn${inPlaylist ? ' on is-on' : ''}" data-act="video.playlist" data-id="${id}">${icon('playlist', inPlaylist ? 'fill' : '')}<span>播单</span></button>`;
  };

  // 简介里的网址做成可点的链接，显示时去掉协议、过长的截短（和现有应用缩略显示裸链接一致）；换行照原样
  const URL_PATTERN = /https?:\/\/\S+/g;
  const shortUrl = (url) => {
    const bare = url.replace(/^https?:\/\/(www\.)?/, '');
    return bare.length > 28 ? `${bare.slice(0, 27)}…` : bare;
  };
  const plainText = (text) => esc(text).replace(/\n/g, '<br>');
  const richText = (text) => {
    let html = '';
    let last = 0;
    for (const match of text.matchAll(URL_PATTERN)) {
      html += plainText(text.slice(last, match.index));
      html += `<a class="text-link" href="${esc(match[0])}" draggable="false" data-act="link.open">${esc(shortUrl(match[0]))}</a>`;
      last = match.index + match[0].length;
    }
    return html + plainText(text.slice(last));
  };
  /** 作者的其他视频：横排货架，「全部」进作者主页。作者在黑名单里或没有其他视频时不显示（和现有应用一致） */
  const authorMoreHtml = (id) => {
    const item = video(id);
    if (!item.author || AW.D.blocklist.includes(item.author)) return '';
    const ids = Object.values(AW.D.videos).filter((other) => other.author === item.author && other.id !== id && !other.deleted).map((other) => other.id);
    if (!ids.length) return '';
    return `
      <section class="video-section">
        <div class="album-head" data-act="go" data-to="author" data-params='{"id":"${item.author}"}'>
          <div class="af-body t-headline">作者的其他视频</div>
          <span class="album-all text-link-btn t-subhead">查看全部</span>
        </div>
        <div class="album-row hscroll">${ids.map((other) => UI.albumCard(other)).join('')}</div>
      </section>`;
  };
  // 类似视频：别的作者的作品，黑名单里的人按设置隐藏或换成占位；用和发现页一样的列表，跟随作品列表布局设置
  const SIMILAR_COUNT = 8;
  const similarHtml = (id) => {
    const item = video(id);
    const pool = Object.values(AW.D.videos).filter((other) => !other.deleted && other.id !== id && other.author !== item.author && !(AW.S.hideBlocked && AW.D.blocklist.includes(other.author)));
    // 原型里按当前视频在列表里的位置轮换着取，每个视频看到的类似视频不一样，同一个视频每次一样
    const start = Object.keys(AW.D.videos).indexOf(id) % Math.max(1, pool.length);
    const ids = [...pool.slice(start), ...pool.slice(0, start)].slice(0, SIMILAR_COUNT).map((other) => other.id);
    if (!ids.length) return '';
    return `
      <section class="video-section">
        <div class="video-section-title t-headline">类似视频</div>
        ${UI.works(ids, { flow: false })}
      </section>`;
  };

  const introHtml = (id, page) => {
    const item = video(id);
    const liked = AW.R.liked.has(id);
    const likeCount = liked ? bump(item.likes) : item.likes;
    const tags = (item.tags || ['mmd', 'dance', 'fps60']).map((key) => AW.D.tags[key]);
    return `
      <div class="intro">
        <h2 class="t-title3 t-emph-title intro-title">${esc(item.fullTitle || item.title)}</h2>
        <div class="t-footnote c2 num intro-stat">${esc(item.views)} 次播放\u2003${esc(item.time)}
          ${AW.loggedIn()
            ? `<button class="intro-likes text-link-btn" data-act="video.likes" data-id="${id}"><span data-like-count>${esc(likeCount)}</span> 人喜欢</button>`
            : `<span>${esc(likeCount)} 人喜欢</span>`}</div>
        ${item.description ? UI.foldText(richText(item.description), { key: 'desc', page, className: 'intro-desc' }) : ''}
        <div class="action-row act-row btn-group-std">
          <button class="act-btn${liked ? ' on is-on' : ''}" data-act="video.like" data-id="${id}">${icon('heart', liked ? 'fill' : '')}<span class="num">${esc(likeCount)}</span></button>
          ${playlistButtonHtml(id)}
          ${downloadButtonHtml(id)}
          <button class="act-btn" data-act="video.share" data-id="${id}">${icon('export')}<span>分享</span></button>
        </div>
        ${authorCardHtml(item.author)}
        <div class="chips tag-chips">
          ${tags.map((tag) => `<button class="chip tag-chip" data-act="video.tag" data-tag="${tag.id}">${esc(AW.R.tagOriginal ? tag.id : tag.zh)}</button>`).join('')}
          <button class="chip tag-chip tag-toggle" data-act="video.tagMode" aria-label="${AW.R.tagOriginal ? '显示标签译名' : '显示原始标签'}"><span class="${AW.R.tagOriginal ? '' : 'on-part'}">译</span> / <span class="${AW.R.tagOriginal ? 'on-part' : ''}">原</span></button>
        </div>
      </div>`;
  };
  const bump = UI.bumpCount;

  // 播放器收起时（横屏视频一直是这个高度）是 16:9：390 × 9 / 16
  const PLAYER_MIN_H = 219;
  // 展开的竖屏播放器下面，除了标题、作者卡、一行标签，再留出手势条和一点间距
  const PORTRAIT_BOTTOM_GAP = 36;
  /**
   * 竖屏视频的半屏播放器。和现有应用一样：展开时撑到下面刚好露出标题（按两行算）、作者卡和一行标签，
   * 往上滚先把播放器收到 16:9 的高度，再滚内容；滚回顶部再展开。
   * 播放器和标签行盖在滚动区上方，滚动区一直按收起时的位置排，内容前面空出能收起的那段高度，所以内容始终跟手 1:1。
   * 两个标签页共用收起的程度：内容还停在开头的那一页跟着当前页收起，已经滚下去的那页切过去时播放器收到底。
   * @returns {(progress?: number) => void} 按标签页切换进度刷新播放器高度；不给进度就用上一次的
   */
  const bindPortraitPlayer = (page) => {
    const host = page.el.querySelector('.video-player-host');
    const tabs = page.el.querySelector('.video-tabs');
    const body = page.el.querySelector('.video-body');
    const scrollers = [...body.querySelectorAll('.pager-page > .scroller')];
    // 用简介的骨架屏量「标题两行、作者卡、一行标签」有多高：和真实内容一样大，不随标题行数、加载状态变，播放器从第一帧起就不跳
    const probe = document.createElement('div');
    probe.className = 'scroll-content';
    probe.style.cssText = 'position:absolute;left:0;right:0;top:0;visibility:hidden';
    probe.innerHTML = UI.skeleton('videoIntro');
    body.append(probe);
    const reserve = (probe.querySelector('.tag-chips .chip').getBoundingClientRect().bottom - probe.getBoundingClientRect().top) / AW.Device.scale;
    probe.remove();
    const item = video(page.params.id);
    // 最高不超过画面铺满宽度时的高度
    const pictureHeight = host.clientWidth * (item.height / item.width);
    const range = Math.round(M.clamp(body.offsetHeight - reserve - PORTRAIT_BOTTOM_GAP, 0, pictureHeight - PLAYER_MIN_H));
    body.style.setProperty('--player-range', `${range}px`);
    let progress = page.state.tab;
    const collapsedBy = (scroller) => M.clamp(scroller.scrollTop, 0, range);
    const apply = () => {
      const extra = range - M.lerp(collapsedBy(scrollers[0]), collapsedBy(scrollers[1]), M.clamp(progress, 0, 1));
      host.style.height = `calc(var(--status-h) + ${(PLAYER_MIN_H + extra).toFixed(1)}px)`;
      tabs.style.transform = extra > 0.5 ? `translate3d(0,${extra.toFixed(1)}px,0)` : '';
    };
    scrollers.forEach((scroller, index) => scroller.addEventListener('scroll', () => {
      const other = scrollers[1 - index];
      // 只由当前页带动另一页；另一页的内容还在开头时，跟着收起同样多
      if (index === page.state.tab && other.scrollTop <= range) other.scrollTop = collapsedBy(scroller);
      apply();
    }, { passive: true }));
    apply();
    return (next = progress) => { progress = next; apply(); };
  };

  /** 「简介」页的全部内容：视频信息、作者的其他视频、类似视频 */
  const introPageHtml = (id, page) => UI.remote('videoIntro', () => introHtml(id, page) + authorMoreHtml(id) + similarHtml(id));
  /** 简介、评论各自下拉刷新，播放器和「简介 | 评论」不动，播放不中断；评论的「129 条 … 瀑布 | 分页」也不动 */
  const bindVideoRefresh = (page, id) => {
    const scrollerOf = (index) => page.el.querySelectorAll('.video-body .pager-page > .scroller')[index];
    UI.bindRefresh(page, {
      scroller: scrollerOf(0),
      redraw: () => { scrollerOf(0).firstElementChild.innerHTML = introPageHtml(id, page); UI.measureFoldText(page.el); },
      enter: () => UI.enterList(scrollerOf(0).firstElementChild, 'fade'),
    });
    UI.bindRefresh(page, {
      scroller: scrollerOf(1),
      body: '.comment-lists',
      redraw: () => showCommentPage(page, id, currentCommentPage(page, id)),
      enter: () => enterComments(scrollerOf(1), 'fade'),
    });
  };

  screens.video = {
    layerClass: 'video-layer',
    statusBar: () => 'light',
    render(page) {
      const id = page.params.id;
      if (video(id).deleted) {
        return `
        <div class="video-player-host"><div class="video-player"></div></div>
        <div class="video-body local"><div class="scroller"><div class="scroll-content pad-safe">${localDetailHtml(id)}</div></div></div>`;
      }
      page.state.tab ??= page.params.tab || 0;
      const ready = UI.dataReady();
      // 视频信息还没到：播放器位置先黑着（加载中 7 形状变形指示器），左上角留返回按钮；简介和评论是骨架屏或失败提示，没有输入栏
      const player = ready ? '<div class="video-player"></div>'
        : `<div class="player-wait theme-dark"><button class="pl-btn" data-act="back" aria-label="返回">${icon('arrow-back')}</button>${AW.S.netSim === 'loading' ? loadingIndicator({ contained: false, size: 48 }) : ''}</div>`;
      return `
        <div class="video-player-host">${player}</div>
        <div class="video-tabs">
          ${UI.primaryTabsHtml(['简介', ready ? UI.tabLabel('评论', commentCount(id)) : '评论'], page.state.tab, 'data-video-tabs')}
        </div>
        <div class="video-body">${UI.pagerHtml([
          `<div class="scroller"><div class="scroll-content pad-safe">${introPageHtml(id, page)}</div></div>`,
          `<div class="scroller"><div class="scroll-content comments-content">${UI.comments(id, currentCommentPage(page, id))}</div></div>`,
        ], page.state.tab)}</div>
        ${ready ? `${UI.composer(id)}
        <div class="float-dock comments-dock">${commentFloatHtml(page, id) || `<button class="top-float" data-act="comments.top" data-key="${id}" aria-label="回到顶部">${icon('arrow-line-up', 'bold')}</button>`}</div>` : ''}`;
    },
    mount(page) {
      const id = page.params.id;
      // 横竖屏按视频文件的宽高定（列表里就有），视频信息还在加载时播放器也已经是对的形状
      const syncPortraitPlayer = !video(id).deleted && P.isPortrait(id) ? bindPortraitPlayer(page) : null;
      if (!video(id).deleted) {
        bindVideoRefresh(page, id);
        UI.bindLongPress(page.el.querySelector('.video-body'), '[data-act="video.tag"]', (chip) => openTagSheet(chip.dataset.tag));
      }
      if (!video(id).deleted && !UI.dataReady()) {
        // 视频信息还没到：不载入播放器、不播放，只有两页可以切换；数据到了重绘时再载入
        if (P.videoId === id) P.pause();
        page.state.loaded = false;
        page.pager = UI.linkPager(page, page.el.querySelector('.pager'), page.el.querySelector('[data-video-tabs]'), {
          index: page.state.tab,
          onChange: (index) => { page.state.tab = index; },
          onProgress: (progress) => syncPortraitPlayer && syncPortraitPlayer(progress),
        });
        return;
      }
      // 新打开的详情页按设置重新载入；同一页面因设置变化重绘时保留播放状态
      if (!page.state.loaded || P.videoId !== id) {
        P.load(id, { resume: page.state.time, queue: page.params.queue });
        page.state.loaded = true;
      }
      const view = P.mountView(page.el.querySelector('.video-player'), 'inline');
      page.cleanup.push(() => view.destroy());
      // 本地视频没有评论标签页和输入栏
      if (video(id).deleted) return;
      // 加入下载、下载完成、取消下载时，下载按钮跟着换状态
      page.cleanup.push(AW.Tasks.subscribe((structural) => {
        const button = structural && page.el.querySelector(`[data-act="video.download"][data-id="${id}"]`);
        if (button) button.outerHTML = downloadButtonHtml(id);
      }));
      UI.measureFoldText(page.el);
      const composer = page.el.querySelector('.composer');
      const dock = page.el.querySelector('.comments-dock');
      const placeComposer = (progress) => {
        if (!composer) return;
        const shown = M.clamp(progress, 0, 1);
        composer.style.transform = M.reduced() ? '' : `translate3d(0,${(1 - shown) * (composer.offsetHeight + 40)}px,0)`;
        composer.style.opacity = M.reduced() ? (shown > 0.5 ? 1 : 0) : 1;
        composer.style.pointerEvents = shown > 0.5 ? 'auto' : 'none';
        // 评论的页码条（或回顶按钮）只在评论页出现，跟输入栏一起滑入滑出
        dock.style.transform = M.reduced() ? '' : `translate3d(0,${((1 - shown) * (composer.offsetHeight + 96)).toFixed(1)}px,0)`;
        dock.style.opacity = M.reduced() ? (shown > 0.5 ? 1 : 0) : shown.toFixed(3);
        dock.style.visibility = shown > 0.01 ? '' : 'hidden';
      };
      page.pager = UI.linkPager(page, page.el.querySelector('.pager'), page.el.querySelector('[data-video-tabs]'), {
        index: page.state.tab,
        onChange: (index) => { page.state.tab = index; },
        onProgress: (progress) => {
          placeComposer(progress);
          if (syncPortraitPlayer) syncPortraitPlayer(progress);
        },
      });
      placeComposer(page.state.tab);
      // 页码条浮在输入栏上方：输入栏高度写进变量，回复时输入栏变高也跟着升
      const syncComposerHeight = () => page.el.style.setProperty('--composer-h', `${composer.offsetHeight}px`);
      const composerObserver = new ResizeObserver(syncComposerHeight);
      composerObserver.observe(composer);
      page.cleanup.push(() => composerObserver.disconnect());
      syncComposerHeight();
      const commentsScroller = page.el.querySelector('.comments-content').closest('.scroller');
      const topButton = dock.querySelector('.top-float');
      if (topButton) UI.bindTopFloat(topButton, [commentsScroller], () => commentsScroller);
      bindCommentModes(page);
      bindComposer(page);
    },
    onShow(page) { if (P.videoId !== page.params.id) AW.Nav.render(page); },
    onCover(page) { page.state.time = P.time; P.pause(); },
    onLeave(page) { if (P.videoId === page.params.id) P.pause(); },
    // 评论页的提示条浮在输入栏和页码条上面
    snackBottom: (page) => (page.state.tab === 1 ? 142 : 40),
  };

  const openPlaylistSheet = (videoId = 'v2', triggerEl = null) => {
    if (!AW.loggedIn()) { AW.Nav.push('login'); return; }
    const savedSet = videoPlaylistsOf(videoId);
    const chosen = new Set(savedSet);
    const syncVideoButton = () => {
      savedSet.clear();
      chosen.forEach((listId) => savedSet.add(listId));
      const root = triggerEl ? triggerEl.closest('.layer') : document;
      const btn = root && root.querySelector(`[data-act="video.playlist"][data-id="${videoId}"]`);
      if (btn) btn.outerHTML = playlistButtonHtml(videoId);
    };
    const rows = () => AW.D.playlists.map((list) => `
      <div class="cell" data-pl-id="${list.id}" role="checkbox" aria-checked="${chosen.has(list.id)}">
        <span class="check${chosen.has(list.id) ? ' on' : ''}">${icon('check', 'bold')}</span>
        <div class="cell-body"><div class="cell-title">${esc(list.name)}</div><div class="cell-sub">共 ${list.count} 个视频</div></div>
      </div>`).join('');
    const playlistBody = () => UI.remote('cells', () => `<div class="sheet-search"><label class="field">${icon('magnifying-glass')}<input placeholder="搜索播单" data-pl-search enterkeyhint="search"></label></div><div class="sheet-list">${rows()}</div>`);
    let stopFollow = () => {};
    UI.sheet({
      title: '保存到播单',
      headRight: `<button class="btn btn-plain" data-sheet="new">${icon('plus', 'bold')}新建</button>`,
      body: playlistBody(),
      foot: `<span class="t-footnote c2 sheet-foot-text" data-pl-count>已加入 ${chosen.size} 个播单</span><button class="btn btn-filled btn-large" data-sheet="done">完成</button>`,
      onMount: (sheet, api) => {
        const refreshCount = () => { sheet.querySelector('[data-pl-count]').textContent = chosen.size ? `已加入 ${chosen.size} 个播单` : '点击播单即可加入'; };
        // 播单还没加载到时，依赖播单的「新建」和底栏先不显示；网络状态变了（抽屉里点了重试）就重画
        const showReady = () => {
          sheet.querySelector('.sheet-foot').style.display = UI.dataReady() ? '' : 'none';
          sheet.querySelector('[data-sheet="new"]').style.visibility = UI.dataReady() ? '' : 'hidden';
        };
        showReady();
        stopFollow = UI.followNet(() => { sheet.querySelector('.sheet-body-content').innerHTML = playlistBody(); showReady(); });
        sheet.addEventListener('click', (event) => {
          const cell = event.target.closest('[data-pl-id]');
          if (cell) {
            const listId = cell.dataset.plId;
            if (chosen.has(listId)) chosen.delete(listId); else chosen.add(listId);
            UI.setCheck(cell.querySelector('.check'), chosen.has(listId));
            refreshCount();
          }
          const action = event.target.closest('[data-sheet]');
          if (!action) return;
          if (action.dataset.sheet === 'done') { syncVideoButton(); api.close(); UI.snack(chosen.size ? `已加入 ${chosen.size} 个播单` : '未加入播单'); }
          if (action.dataset.sheet === 'new') {
            UI.alert({
              title: '新建播单',
              field: { placeholder: '输入新播单名称' },
              check: { label: '创建后立即加入当前视频', on: true },
              actions: [
                { label: '取消', role: 'cancel' },
                { label: '创建', preferred: true, handler: (box) => {
                  const name = box.querySelector('textarea').value.trim();
                  if (!name) return false;
                  const list = { id: `p${Date.now()}`, name, count: 0, art: [210, 220, 240], items: [] };
                  AW.D.playlists.unshift(list);
                  if (box.querySelector('.check.on')) { chosen.add(list.id); list.count = 1; }
                  sheet.querySelector('.sheet-body .sheet-list').innerHTML = rows();
                  refreshCount();
                  UI.snack(chosen.has(list.id) ? `已创建“${name}”并加入当前视频` : `已创建播单“${name}”`);
                  return true;
                } },
              ],
            });
          }
        });
        // 挂在抽屉上：内容重画后搜索框换了一个，照样生效
        sheet.addEventListener('input', (event) => {
          if (!event.target.matches('[data-pl-search]')) return;
          const query = event.target.value.trim();
          sheet.querySelectorAll('[data-pl-id]').forEach((cell) => {
            const list = AW.D.playlists.find((item) => item.id === cell.dataset.plId);
            cell.classList.toggle('hidden', !!query && !list.name.includes(query));
          });
        });
      },
      onClose: () => stopFollow(),
    });
  };

  UI.openPlaylistSheet = openPlaylistSheet;

  const PER_PAGE = 20;
  const parseCount = (text) => (/k$/.test(text) ? Math.round(parseFloat(text) * 1000) : Number(text));

  /** 视频和图片共用的点赞列表抽屉：分页的用户列表，自己点过赞时排在第一位；点用户进入主页时抽屉随之收起 */
  const openLikesSheet = (id) => {
    const image = AW.D.images[id];
    const item = image || video(id);
    const liked = AW.R.liked.has(id);
    const countText = liked ? bump(item.likes) : item.likes;
    const totalPages = Math.max(1, Math.ceil(parseCount(countText) / PER_PAGE));
    const others = Object.keys(AW.D.users).filter((userId) => userId !== 'me' && userId !== item.author);
    let pageNo = 1;
    const rows = () => {
      const shift = ((pageNo - 1) * 3) % others.length;
      const pageUsers = [...others.slice(shift), ...others.slice(0, shift)];
      const list = pageNo === 1 && liked ? ['me', ...pageUsers] : pageUsers;
      return list.map((userId) => (userId === 'me'
        ? UI.userRow('me', '', `@${esc(AW.user('me').handle)} · 我`)
        : UI.userRow(userId, UI.followButton(userId)))).join('');
    };
    const pageLabel = () => `第 ${pageNo} / ${totalPages} 页`;
    const likersBody = () => UI.remote('people', () => `<div class="sheet-list plain-list likers-list" data-likers>${rows()}</div>`);
    let stopFollow = () => {};
    UI.sheet({
      title: image ? '谁喜欢了这组图片' : '谁喜欢了这个视频',
      headRight: `<span class="count-pill num">${esc(countText)}</span>`,
      body: likersBody(),
      foot: `<span class="t-footnote c2 num sheet-foot-text" data-like-page>${pageLabel()}</span>
        <button class="round-btn" data-like-step="-1" aria-label="上一页" disabled>${icon('caret-left', 'bold')}</button>
        <button class="round-btn" data-like-step="1" aria-label="下一页" ${totalPages > 1 ? '' : 'disabled'}>${icon('caret-right', 'bold')}</button>`,
      onMount: (sheet, api) => {
        // 数据没到时没有可翻的页，底栏先不显示；网络状态变了（抽屉里点了重试）就重画
        const showReady = () => { sheet.querySelector('.sheet-foot').style.display = UI.dataReady() ? '' : 'none'; };
        showReady();
        stopFollow = UI.followNet(() => { sheet.querySelector('.sheet-body-content').innerHTML = likersBody(); showReady(); });
        sheet.addEventListener('click', (event) => {
          if (event.target.closest('[data-act="openUser"]') && !event.target.closest('[data-act="toggleFollow"]')) {
            api.close(); // 全局动作已推入作者主页，这里只负责收起抽屉
            return;
          }
          const step = event.target.closest('[data-like-step]');
          if (!step) return;
          pageNo = M.clamp(pageNo + Number(step.dataset.likeStep), 1, totalPages);
          sheet.querySelector('[data-likers]').innerHTML = rows();
          sheet.querySelector('[data-like-page]').textContent = pageLabel();
          sheet.querySelector('[data-like-step="-1"]').disabled = pageNo === 1;
          sheet.querySelector('[data-like-step="1"]').disabled = pageNo === totalPages;
          AW.Scroll.to(sheet.querySelector('.sheet-body'), 0);
        });
      },
      onClose: () => stopFollow(),
    });
  };

  const openDownloadSheet = (id) => {
    const notice = { paused: '下载已暂停', failed: '下载失败了' }[activeTask(id)?.state] || '已经在下载中';
    if (activeTask(id)) { UI.snack(notice, { iconName: 'arrow-circle-down', action: { label: '查看', handler: () => AW.Nav.push('tasks') } }); return; }
    // 站上只给原画的大小
    const options = [['Source', '1080p\u2003980 MB'], ['540', ''], ['360', '']];
    const qualityName = (quality) => (quality === 'Source' ? '原画' : `${quality}p`);
    const entry = downloadedEntry(id);
    const floor = entry ? QUALITY_RANK.indexOf(entry.quality) : -1;
    const allowed = (quality) => QUALITY_RANK.indexOf(quality) > floor;
    if (!options.some(([quality]) => allowed(quality))) { UI.snack('已下载', { iconName: 'check-circle' }); return; }
    let choice = options.find(([quality]) => allowed(quality))[0];
    // 已下载过：只能换更高的画质，下完替换原文件（应用的 DownloadTaskFinalizer 入库时替换记录、提交后删旧文件）。
    // 已下载的画质和更低的画质不能选，已下载的那一档在右侧写明
    const rows = () => options.map(([quality, sub]) => UI.cell({
      title: qualityName(quality),
      sub,
      tappable: allowed(quality),
      attrs: allowed(quality) ? `data-q="${quality}" role="radio"` : 'aria-disabled="true"',
      className: allowed(quality) ? '' : 'is-disabled',
      trail: entry && quality === entry.quality ? '<span class="c2">已下载</span>' : choice === quality ? `<span class="tint">${icon('check', 'bold')}</span>` : '',
    })).join('');
    UI.sheet({
      title: entry ? '下载更高画质' : '选择下载清晰度',
      body: `<div class="sheet-list">${rows()}</div><div class="sheet-note t-footnote c2">保存为 ${esc(AW.S.namingTemplate.replace('{title}', video(id).title).replace('{id}', 'k3J9xQ').replace('{quality}', choice))}.mp4</div>`,
      foot: `<div class="sheet-foot-stack">
        <button class="btn btn-filled btn-large btn-block" data-dl="ok">${entry ? `下载并替换 ${qualityName(entry.quality)} 版本` : '下载'}</button>
        <button class="btn btn-plain btn-block" data-dl="browser">用浏览器打开</button>
      </div>`,
      onMount: (sheet, api) => {
        sheet.addEventListener('click', (event) => {
          const cell = event.target.closest('[data-q]');
          if (cell) { choice = cell.dataset.q; sheet.querySelector('.sheet-list').innerHTML = rows(); return; }
          const button = event.target.closest('[data-dl]');
          if (button?.dataset.dl === 'browser') {
            api.close();
            UI.snack(`用浏览器打开 ${qualityName(choice)} 的下载链接`, { iconName: 'arrow-square-out' });
            return;
          }
          if (button) {
            api.close();
            AW.Tasks.add(id, choice);
            UI.snack('已加入下载任务', { iconName: 'download-simple', action: { label: '查看', handler: () => AW.Nav.push('tasks') } });
          }
        });
      },
    });
  };

  const tagOf = (tagId) => Object.values(AW.D.tags).find((item) => item.id === tagId);
  const searchTag = (tagId) => AW.Nav.push('search', { tokens: [{ kind: 'tag', value: tagOf(tagId).zh }], submitted: true });
  /** 长按标签打开；点一下直接搜索（12-28 定） */
  const openTagSheet = (tagId) => {
    const tag = tagOf(tagId);
    const copyRow = (label, value) => UI.cell({
      title: esc(value), sub: label, tappable: true, attrs: 'data-copy role="button"', trail: icon('copy'),
    });
    UI.sheet({
      title: '标签信息',
      body: `<div class="sheet-list">${[
        copyRow('译名', `${tag.zh}${tag.alias ? ` · ${tag.alias}` : ''}`),
        copyRow('英文', tag.en),
        copyRow('原始标签', tag.id),
      ].join('')}</div>`,
      foot: `<button class="btn btn-filled btn-large btn-block" data-tag-search>${icon('magnifying-glass', 'bold')}搜索此标签</button>`,
      onMount: (sheet, api) => {
        sheet.querySelectorAll('[data-copy]').forEach((row) => {
          // 图标变成对勾，一秒半后变回来。用提示条会盖住下面的按钮
          const trail = row.querySelector('.cell-trail');
          let timer = 0;
          row.addEventListener('click', () => {
            trail.innerHTML = `<span class="tint">${icon('check', 'bold')}</span>`;
            clearTimeout(timer);
            timer = setTimeout(() => { trail.innerHTML = icon('copy'); }, 1500);
          });
        });
        sheet.querySelector('[data-tag-search]').addEventListener('click', () => {
          api.close();
          searchTag(tagId);
        });
      },
    });
  };

  UI.openLikesSheet = openLikesSheet;

  AW.defineActions({
    'video.like': (element) => {
      const id = element.dataset.id;
      if (!AW.loggedIn()) { AW.Nav.push('login'); return; }
      const liked = !AW.R.liked.has(id);
      if (liked) AW.R.liked.add(id); else AW.R.liked.delete(id);
      UI.syncLiked(id);
      element.classList.toggle('on', liked);
      element.classList.toggle('is-on', liked);
      const count = liked ? bump(video(id).likes) : video(id).likes;
      element.innerHTML = `${icon('heart', liked ? 'fill' : '')}<span class="num">${esc(count)}</span>`;
      const statCount = element.closest('.intro').querySelector('[data-like-count]');
      if (statCount) statCount.textContent = count;
      if (liked && !M.reduced()) {
        const glyph = element.querySelector('i');
        const pop = new M.Spring({ value: 0.6, ...M.SPRINGS.pop, precision: 0.002, onUpdate: (value) => { glyph.style.transform = `scale(${value})`; } });
        pop.to(1);
      }
      M.haptic();
    },
    'video.playlist': (element) => openPlaylistSheet(element.dataset.id, element),
    'video.likes': (element) => openLikesSheet(element.dataset.id),
    'video.download': (element) => openDownloadSheet(element.dataset.id),
    'video.share': () => UI.snack('链接已复制', { iconName: 'link' }),
    'video.tag': (element) => searchTag(element.dataset.tag),
    'video.tagMode': (element, event, page) => {
      AW.R.tagOriginal = !AW.R.tagOriginal;
      page.el.querySelectorAll('[data-act="video.tag"]').forEach((chip) => {
        const tag = Object.values(AW.D.tags).find((item) => item.id === chip.dataset.tag);
        chip.textContent = AW.R.tagOriginal ? tag.id : tag.zh;
      });
      element.innerHTML = `<span class="${AW.R.tagOriginal ? '' : 'on-part'}">译</span> / <span class="${AW.R.tagOriginal ? 'on-part' : ''}">原</span>`;
    },
  });

  // ================= 作者主页 =================
  // 作者作品和应用一致：/videos、/images 带 user= 分页（每页 32 个），排序五种，筛选只有年份和标签（接口带 user= 时忽略评级）
  const WORK_SORTS = ['日期', '趋势', '流行', '播放量', '喜欢'];
  const WORKS_PER_PAGE = 32;
  /** 视频（tab 0）、图片（tab 1）各自的排序、筛选、页码，存在页面状态里 */
  const worksState = (page, tab) => {
    page.state.works ??= {};
    page.state.works[tab] ??= { sort: '日期', filter: { date: null, tags: [] }, pageNo: 1, pages: 1 };
    return page.state.works[tab];
  };

  /**
   * 作者的视频或图片列表：工具行（排序、筛选、瀑布 | 分页）和作品。分页模式的页码条浮在右下角（authorPageFloatHtml）。
   * 原型里排序、筛选、翻页用轮换模拟新内容；筛选后总数按四成估算。原型数据里每位作者只有几个作品，
   * 不够一页时用站上其他作品补位（卡片不显示作者，看不出来）：分页模式每页 12 个，瀑布模式先加载 24 个。
   * @param {number} tab 0 视频，1 图片
   * @param {string[]} ids 这位作者的作品
   * @param {number} total 作品总数（决定页数）
   */
  const authorWorksHtml = (page, tab, ids, total) => {
    if (!ids.length) return tab === 0 ? UI.empty('film-strip', '还没有作品') : UI.empty('images', '还没有图片');
    const works = worksState(page, tab);
    const filterCount = UI.worksFilterCount(works.filter);
    const others = tab === 0 ? AW.siteVideoIds() : Object.keys(AW.D.images);
    const pool = [...ids, ...others.filter((id) => !ids.includes(id))];
    const matched = filterCount ? pool.filter((_, i) => i % 3 !== 2) : pool;
    works.pages = Math.max(1, Math.ceil((filterCount ? Math.round(total * 0.4) : total) / WORKS_PER_PAGE));
    works.pageNo = Math.min(works.pageNo, works.pages);
    // 瀑布模式一直往下加载，没有页码；分页模式按页轮换
    const flow = AW.S.feedMode === 'flow';
    const shown = UI.pageIds(matched, works.pageNo, WORK_SORTS.indexOf(works.sort));
    const list = UI.remote(tab === 0 ? 'works' : 'masonry', () => (!shown.length ? UI.empty('funnel', '没有符合条件的作品')
      : tab === 0 ? UI.works(shown, { everyone: true, extra: () => ({ noAuthor: true }) }) : UI.masonry(shown, { everyone: true })));
    return `
      <div class="tools-row author-tools">
        <div class="chips scroll tools-chips"><button class="chip${works.sort !== '日期' ? ' on is-on' : ''}" data-act="authorWorks.sort" data-tab="${tab}">${icon('sort-ascending')}${esc(works.sort)}</button>
        <button class="chip${filterCount ? ' on is-on' : ''}" data-act="authorWorks.filter" data-tab="${tab}">${icon('sliders-horizontal')}筛选${filterCount ? `<span class="count num">${filterCount}</span>` : ''}</button></div>
        ${UI.segHtml(['瀑布', '分页'], flow ? 0 : 1, `data-mode-seg data-tab="${tab}"`, { compact: true })}
      </div>
      <div class="author-works" data-works="${tab}">${list}</div>`;
  };
  /** 右下角页码条对应的列表：作品页按各自的页码，留言页是作者留言的评论分页（页码条用评论的动作），播单页没有分页 */
  const authorPageState = (page) => {
    const tab = page.state.tab;
    if (tab === 3) {
      const key = `author:${page.params.id}`;
      return { pageNo: currentCommentPage(page, key), pages: commentPages(key), act: 'comments', attrs: `data-key="${key}"` };
    }
    const works = page.state.works?.[tab];
    return works ? { pageNo: works.pageNo, pages: works.pages } : null;
  };
  const enterAuthorWorks = (page, tab, motion) => {
    const list = page.el.querySelector(`[data-works="${tab}"]`);
    if (list) UI.enterList(list, motion);
  };
  /** 排序、筛选变了：回到第 1 页重新加载，列表整块淡入 */
  const reloadAuthorWorks = (page, tab) => {
    const works = worksState(page, tab);
    UI.cancelTurn(works.paging);
    works.pageNo = 1;
    AW.Nav.render(page);
    enterAuthorWorks(page, tab, 'fade');
  };
  // 作品页的页码条和回顶：数据到了滚回列表开头（吸顶的标签行下面，还没滚到列表时不往下滚），新的一页从对应的一侧整块滑入
  UI.definePageFloatActions('author', (element, page) => {
    const tab = page.state.tab;
    const works = worksState(page, tab);
    return {
      pageNo: works.pageNo,
      pages: works.pages,
      paging: (works.paging ??= {}),
      scroller: page.el.querySelector('.author-scroller'),
      load: (target, direction) => {
        works.pageNo = target;
        AW.Nav.render(page);
        const { scroller, top } = blockTopUnderBars(page, page.el.querySelector(`[data-act="authorWorks.sort"][data-tab="${tab}"]`).closest('.tools-row'));
        scroller.scrollTop = Math.min(scroller.scrollTop, top);
        enterAuthorWorks(page, tab, direction);
      },
    };
  });

  /** 作者页的好友按钮：加好友、等待同意（点了能取消）、已是朋友 */
  const friendButtonHtml = (id, { friend, requested }) => {
    const [iconName, label] = friend ? ['user-check', '已是朋友'] : requested ? ['hourglass-medium', '等待同意'] : ['user-plus', '加好友'];
    return `<button class="btn btn-gray" data-act="author.friend" data-id="${id}" ${friend ? 'disabled' : ''}>${icon(iconName, 'bold')}${label}</button>`;
  };

  screens.author = {
    // 资料没到时没有深色头图（骨架是浅灰块，失败时没有头图），状态栏按页面底色
    statusBar: (page) => (!UI.dataReady() || page.state.barO > 0.6 ? 'auto' : 'light'),
    render(page) {
      const id = page.params.id;
      const person = user(id);
      const self = id === 'me';
      page.state.tab ??= 0;
      page.state.barO ??= 0;
      // 资料加载失败：没有头图，顶栏用普通的实色样式，只有返回和失败提示
      if (AW.S.netSim === 'error') return `${UI.navbar({ solid: true })}<div class="scroller"><div class="scroll-content pad-nav">${UI.loadError()}</div></div>`;
      const ready = UI.dataReady();
      const videos = Object.keys(AW.D.videos).filter((videoId) => AW.video(videoId).author === id);
      const images = Object.keys(AW.D.images).filter((imageId) => AW.D.images[imageId].author === id);
      const lists = id === 'kuro' || self ? AW.D.playlists.slice(0, self ? 6 : 2) : [];
      const blocked = AW.D.blocklist.includes(id);
      const friend = AW.D.friends.includes(id);
      const requested = AW.D.friendRequestsSent.includes(id);
      const pages = [
        authorWorksHtml(page, 0, videos, person.works || videos.length),
        authorWorksHtml(page, 1, images, images.length),
        UI.remote('rows', () => (lists.length ? `<div class="vlist">${lists.map(playlistRow).join('')}</div>` : UI.empty('playlist', '还没有公开的播单'))),
        UI.comments(`author:${id}`, currentCommentPage(page, `author:${id}`)),
      ];
      // 头图上的顶栏图标按钮：带深色半透明底保证对比度，滚上后随 --bar-o 平滑融入 surface-container 顶栏
      const scrimButton = (name, act, label, attrs = '') => `<button class="nav-btn scrim-circle" data-act="${act}" aria-label="${label}" ${attrs}>${icon(name)}</button>`;
      return `
        <header class="navbar author-bar" style="--bar-o:${page.state.barO};--title-o:${page.state.barO}">
          <div class="navbar-bg"></div>
          <div class="navrow">
            ${scrimButton('arrow-back', 'back', '返回')}
            <div class="nav-title t-headline ellipsis">${ready ? esc(person.name) : ''}</div>
            <span class="nav-spacer"></span>
            ${ready ? `
              ${scrimButton('magnifying-glass', 'author.search', '作者内搜索', `data-id="${id}"`)}
              ${self ? '' : scrimButton('envelope-simple', 'author.message', '私信', `data-id="${id}"`)}
              ${scrimButton('dots-three', 'author.more', '更多', `data-id="${id}"`)}` : ''}
          </div>
        </header>
        <div class="scroller author-scroller"><div class="scroll-content">
          ${UI.remote('authorHead', () => `
          <div class="hero" data-act="author.headerImage" data-id="${id}" style="${AW.coverStyle([person.hue, person.hue + 30, person.hue + 60], 1)}"><div class="hero-shade"></div></div>
          <div class="ahead">
            <div class="arow">
              <span class="avatar-ring" data-act="author.avatarImage" data-id="${id}">${avatar(id, 'xl')}</span>
              <span class="nav-spacer"></span>
              ${self ? '' : `${friendButtonHtml(id, { friend, requested })}
              ${UI.followButton(id)}`}
            </div>
            <div class="t-title2 t-emph-display aname"><span class="ellipsis">${esc(person.name)}</span>${UI.roleBadges(id, { withLimited: true })}${blocked ? '<span class="label-tag">已拉黑</span>' : ''}</div>
            <div class="t-subhead c2 ahandle">@${esc(person.handle)}\u2003<i class="online-dot${person.online === '在线' ? ' live' : ''}"></i>${esc(person.online)}</div>
            <div class="astats t-subhead">
              <button data-act="go" data-to="follow" data-params='{"tab":1,"user":"${id}"}'><b class="num stat-num">${esc(person.followers)}</b> 粉丝</button>
              <button data-act="go" data-to="follow" data-params='{"tab":0,"user":"${id}"}'><b class="num stat-num">${esc(person.following)}</b> 关注</button>
              <span class="c2">加入于 ${esc(person.joined)}</span>
            </div>
            ${person.bio ? UI.foldText(esc(person.bio), { key: 'bio', page, className: 'abio' }) : ''}
          </div>`)}
          <div class="author-tabs">${UI.primaryTabsHtml(['视频', '图片', '播单', '留言'], page.state.tab, 'data-author-tabs')}</div>
          ${UI.pagerHtml(pages.map((html) => `<div class="author-tab-page">${html}</div>`), page.state.tab)}
        </div></div>
        <div class="float-dock low author-dock"></div>
        ${ready ? UI.composer(`author:${id}`, '留言…') : ''}`;
    },
    mount(page) {
      // 资料加载失败的页面只有返回和失败提示：只接下拉刷新，拉一下就是重试
      if (AW.S.netSim === 'error') { UI.bindRefresh(page); return; }
      UI.measureFoldText(page.el);
      const scroller = page.el.querySelector('.scroller');
      const navbar = page.el.querySelector('.author-bar');
      const hero = page.el.querySelector('.hero');
      // 头图是 2:1（样式里定），高度从页面上量，宽度变了也跟着对
      const heroHeight = hero.offsetHeight;
      const pagerEl = page.el.querySelector('.pager');
      const composer = page.el.querySelector('.composer');
      const dock = page.el.querySelector('.author-dock');
      // 右下角：作品页、留言页在分页模式下是页码条（自带回顶）；其余情况是滚过一屏才浮现的回顶按钮。切换标签页时换掉
      const fillDock = UI.bindListDock(dock, { act: 'author', scrollers: [scroller], current: () => scroller, pageState: () => authorPageState(page) });
      fillDock();
      const placeComposer = (progress) => {
        if (!composer) return;
        const shown = M.clamp(1 - Math.abs(progress - 3), 0, 1);
        composer.style.transform = M.reduced() ? '' : `translate3d(0,${(1 - shown) * (composer.offsetHeight + 40)}px,0)`;
        composer.style.opacity = M.reduced() ? (shown > 0.5 ? 1 : 0) : 1;
        composer.style.pointerEvents = shown > 0.5 ? 'auto' : 'none';
        // 留言页底部有输入栏：右下角的按钮升到输入栏上方（和视频评论页一样隔 10px），列表底部也多留出这段高度
        const rise = shown * (composer.offsetHeight + 8);
        dock.style.transform = `translate3d(0,${(-rise).toFixed(1)}px,0)`;
        scroller.style.setProperty('--composer-space', `${rise.toFixed(1)}px`);
      };
      page.pager = UI.linkFlowPager(page, pagerEl, page.el.querySelector('[data-author-tabs]'), {
        index: page.state.tab,
        onChange: (index) => { page.state.tab = index; fillDock(true); },
        onProgress: placeComposer,
      });
      placeComposer(page.state.tab);
      const onScroll = () => {
        const progress = M.clamp((scroller.scrollTop - (heroHeight - 120)) / 60, 0, 1);
        const crossed = (progress > 0.6) !== (page.state.barO > 0.6);
        page.state.barO = progress;
        navbar.style.setProperty('--bar-o', progress.toFixed(3));
        navbar.style.setProperty('--title-o', progress.toFixed(3));
        if (crossed) AW.Nav.updateChrome();
      };
      scroller.addEventListener('scroll', onScroll, { passive: true });
      // 顶部回弹时头图被拉伸放大，像被手指拽着
      scroller._onOverscroll = (offset) => {
        hero.style.transform = offset > 0 ? `scale(${(heroHeight + offset) / heroHeight})` : '';
      };
      // 下拉刷新：资料也来自接口，所以整页一起走，刷新指示圆盘叠在头图上方；刷完当前标签页的内容淡入
      UI.bindRefresh(page, { light: true, enter: () => UI.enterList(page.el.querySelector('.pager-page.current'), 'fade') });
      // 「瀑布 | 分页」和发现页、订阅页共用；等滑块落定再写设置，设置变化会重绘这几页
      page.el.querySelectorAll('.author-tools .tools-chips').forEach(UI.bindEdgeFades);
      page.el.querySelectorAll('.author-tools [data-mode-seg]').forEach((seg) => UI.bindSeg(seg, { index: AW.S.feedMode === 'flow' ? 0 : 1, onSettle: (index) => {
        AW.setS({ feedMode: index === 0 ? 'flow' : 'page' });
        enterAuthorWorks(page, Number(seg.dataset.tab), 'fade');
      } }));
      bindCommentModes(page);
      bindComposer(page);
    },
    snackBottom: (page) => (page.state.tab === 3 ? 142 : 40),
  };

  const playlistRow = (list) => `
    <article class="vrow" data-act="go" data-to="playlist" data-params='{"id":"${list.id}"}'>
      <div class="thumb">${UI.coverArt(list.art)}<span class="dur">${icon('playlist')} ${list.count}</span></div>
      <div class="vrow-body"><div class="vrow-title">${esc(list.name)}</div><div class="vrow-meta">共 ${list.count} 个视频</div></div>
    </article>`;
  UI.playlistRow = playlistRow;

  AW.defineActions({
    'authorWorks.sort': (element, event, page) => {
      const tab = Number(element.dataset.tab);
      const works = worksState(page, tab);
      UI.menu(element, WORK_SORTS.map((label) => {
        const active = label === works.sort;
        return { label, checked: active, selected: active, on: active, handler: () => { works.sort = label; reloadAuthorWorks(page, tab); } };
      }), { title: '排序' });
    },
    'authorWorks.filter': (element, event, page) => {
      const tab = Number(element.dataset.tab);
      const works = worksState(page, tab);
      UI.openWorksFilter(works.filter, { rating: false, onApply: (filter) => { works.filter = filter; reloadAuthorWorks(page, tab); } });
    },
    // 头图在页面上按 2:1 裁过；点开按原图比例看完整的图（原型里按官网建议的 1500×430，应用里用接口返回的 header 宽高）
    'author.headerImage': (element) => {
      const person = AW.user(element.dataset.id);
      openImagePreview(element, { content: `<div class="art" style="${AW.coverStyle([person.hue, person.hue + 30, person.hue + 60], 1)}"></div><div class="hero-shade" data-ip-fade></div>`, ratio: 1500 / 430 });
    },
    // 飞出去的是头像本身，外面那圈底色留在原处当槽位
    'author.avatarImage': (element) => openImagePreview(element.querySelector('.avatar'), { content: AW.avatar(element.dataset.id, 'preview') }),
    'author.search': (element) => AW.Nav.push('search', { author: element.dataset.id }),
    // 加好友；已经发过请求时点「等待同意」可以取消请求（现有应用里点这个按钮就是取消）
    'author.friend': (element) => {
      if (!AW.loggedIn()) { AW.Nav.push('login'); return; }
      const id = element.dataset.id;
      if (AW.D.friendRequestsSent.includes(id)) {
        UI.menu(element, [{ label: '取消好友请求', icon: 'x-circle', destructive: true, handler: () => {
          UI.cancelFriendRequest(id);
          element.outerHTML = friendButtonHtml(id, { friend: false, requested: false });
        } }]);
        return;
      }
      AW.D.friendRequestsSent.push(id);
      element.outerHTML = friendButtonHtml(id, { friend: false, requested: true });
      M.haptic();
      UI.snack('已发送好友请求');
    },
    'author.message': (element) => {
      if (!AW.loggedIn()) { AW.Nav.push('login'); return; }
      const person = user(element.dataset.id);
      UI.formSheet({
        title: '发起会话',
        confirmLabel: '发送',
        canConfirm: false,
        body: `<div class="form-to t-subhead c2">发给 ${avatar(person.id, 'xs')} <b>${esc(person.name)}</b></div>
          <div class="group form-group">
            <label class="form-row"><input data-conv="title" enterkeyhint="next" placeholder="标题" maxlength="60"></label>
            <label class="form-row tall"><textarea data-conv="body" enterkeyhint="enter" placeholder="内容" rows="6"></textarea></label>
          </div>`,
        onMount: (sheet) => {
          const confirm = sheet.querySelector('[data-form="confirm"]');
          const check = () => { confirm.disabled = !(sheet.querySelector('[data-conv="title"]').value.trim() && sheet.querySelector('[data-conv="body"]').value.trim()); };
          sheet.addEventListener('input', check);
          sheet.querySelector('[data-conv="title"]').focus({ preventScroll: true });
        },
        onConfirm: () => { UI.snack('会话创建成功', { iconName: 'check-circle' }); },
      });
    },
    'author.more': (element, event, page) => {
      const id = element.dataset.id;
      const blocked = AW.D.blocklist.includes(id);
      const items = [{ label: '分享作者主页', icon: 'export', handler: () => UI.snack('主页链接已复制', { iconName: 'link' }) }];
      if (id !== 'me') {
        items.push({ separator: true });
        items.push(blocked
          ? { label: '解除拉黑', icon: 'prohibit', handler: () => confirmUnblock(id, () => AW.Nav.render(page)) }
          : { label: '拉黑用户', icon: 'prohibit', destructive: true, handler: () => UI.confirmBlock(id, () => AW.Nav.render(page)) });
      }
      UI.menu(element, items);
    },
  });

  /** 拉黑前问一句，作者主页和评论的「更多」共用 */
  UI.confirmBlock = (id, done) => UI.alert({
    title: `将 ${user(id).name} 加入本地黑名单？`,
    message: '同时取消关注。其作品和评论会隐藏或折叠，可以在「黑名单」里改。仍可进入其主页查看，历史和已下载内容不受影响。',
    actions: [
      { label: '取消', role: 'cancel', preferred: true },
      { label: '拉黑用户', role: 'destructive', handler: () => {
        AW.D.blocklist.push(id);
        AW.R.followedUsers.delete(id);
        // 以前点开看过的重新收起
        for (const thread of Object.values(AW.D.comments).flat()) for (const comment of [thread, ...thread.replies]) if (comment.user === id) comment.unfolded = false;
        done && done();
        UI.snack('已加入本地黑名单');
      } },
    ],
  });

  /** 解除拉黑的确认：文案沿用现有字符串 */
  const confirmUnblock = (id, done) => UI.alert({
    title: `解除对 ${user(id).name} 的拉黑？`,
    message: '其作品和评论将重新显示，但不会自动重新关注。',
    actions: [
      { label: '取消', role: 'cancel', preferred: true },
      { label: '解除拉黑', handler: () => {
        AW.D.blocklist.splice(AW.D.blocklist.indexOf(id), 1);
        done && done();
        UI.snack('已解除拉黑');
      } },
    ],
  });
  UI.confirmUnblock = confirmUnblock;

  // ================= 图片详情 =================
  const imageLikeHtml = (liked) => icon('heart', liked ? 'fill' : 'bold');
  const imageLikeCount = (item, liked) => (liked ? bump(item.likes) : item.likes);
  /** 「喜欢 N」点了看是谁，和视频的「N 人喜欢」一样；没登录时看不了 */
  const imageLikersHtml = (item, liked) => {
    const text = `<span>喜欢 <span data-like-count>${esc(imageLikeCount(item, liked))}</span></span>`;
    return AW.loggedIn() ? `<button class="intro-likes text-link-btn" data-act="video.likes" data-id="${item.id}">${text}</button>` : text;
  };
  screens.image = {
    layerClass: 'image-layer',
    // 信息抽屉展开着，返回先收起它
    ownBack: (page) => (page.isSheetOpen && page.isSheetOpen() ? page.collapseSheet : null),
    render(page) {
      page.isSheetOpen = null;
      // 图片信息还没到：中间转圈或失败提示，只留返回按钮；加载中底部是收起状态的信息栏骨架
      if (!UI.dataReady()) {
        const loading = AW.S.netSim === 'loading';
        return `
        <div class="image-stage">${loading ? `<div class="image-wait">${loadingIndicator({ contained: false, size: 48 })}</div>` : UI.loadError()}</div>
        <div class="image-top"><button class="nav-btn" data-act="back" aria-label="返回">${icon('arrow-back')}</button></div>
        ${loading ? `<div class="image-sheet is-waiting"><div class="grabber-zone"><div class="grabber"></div></div>${UI.skeleton('imageInfo')}</div>` : ''}`;
      }
      const item = AW.D.images[page.params.id];
      page.state.index ??= 0;
      const pages = Array.from({ length: item.count }, (_, i) => {
        const ratio = i % 3 === 1 ? 1.3 : item.ratio;
        return `<button class="image-card" data-act="image.open" data-index="${i}" data-ratio="${ratio}" style="--ratio:${ratio}" aria-label="查看大图"><span class="image-art">${UI.coverArt([item.art[0] + i * 25, item.art[1] + i * 10, item.art[2]], i + 2)}</span></button>`;
      });
      const liked = AW.R.liked.has(item.id);
      const tags = ['genshin', 'ayaka', 'mmd'].map((key) => AW.D.tags[key]);
      return `
        <div class="image-stage scroller">${UI.pagerHtml(pages, page.state.index)}</div>
        <div class="image-top">
          <button class="nav-btn" data-act="back" aria-label="返回">${icon('arrow-back')}</button>
          <div class="image-count t-headline num">${item.count > 1 ? `<span data-image-index>${page.state.index + 1}</span> / ${item.count}` : ''}</div>
          <button class="nav-btn" data-act="image.save" aria-label="保存图片">${icon('download-simple')}</button>
          <button class="nav-btn" data-act="video.share" aria-label="分享">${icon('export')}</button>
        </div>
        <div class="image-sheet">
          <button class="is-like${liked ? ' on' : ''}" data-act="image.like" data-id="${item.id}" aria-label="喜欢" aria-pressed="${liked}">${imageLikeHtml(liked)}</button>
          <div class="grabber-zone"><div class="grabber"></div></div>
          <div class="is-head">
            <div class="t-headline clamp2">${esc(item.title)}</div>
            <div class="t-footnote c2 num is-meta">${esc(item.time)}&emsp;浏览 ${esc(item.views)}&emsp;${imageLikersHtml(item, liked)}</div>
            ${authorCardHtml(item.author)}
          </div>
          <div class="is-more">
            <p class="t-subhead">${esc(item.description || '作者没有填写简介')}</p>
            <div class="chips">${tags.map((tag) => `<button class="chip tag-chip" data-act="video.tag" data-tag="${tag.id}">${esc(tag.zh)}</button>`).join('')}</div>
          </div>
        </div>`;
    },
    mount(page) {
      if (!UI.dataReady()) return;
      const pagerEl = page.el.querySelector('.pager');
      const countEl = page.el.querySelector('[data-image-index]');
      const pager = new AW.Pager(pagerEl, {
        index: page.state.index,
        onChange: (index) => {
          page.state.index = index;
          if (countEl) countEl.textContent = index + 1;
        },
      });
      const sheet = page.el.querySelector('.image-sheet');
      const more = sheet.querySelector('.is-more');
      UI.bindLongPress(sheet, '[data-act="video.tag"]', (chip) => openTagSheet(chip.dataset.tag));
      // ---- 信息抽屉：两个停靠位，跟手拖动，按投射吸附 ----
      // 抽屉向下多伸出 60px 防止上拉露底，可见高度要减掉这一截
      const expandedHeight = () => sheet.offsetHeight - 60;
      const collapsedHeight = () => sheet.querySelector('.grabber-zone').offsetHeight + sheet.querySelector('.is-head').offsetHeight + 34;
      const collapsedY = () => Math.max(0, expandedHeight() - collapsedHeight());
      const stage = page.el.querySelector('.image-stage');
      // 看大图时抽屉往下让开，连同伸在上面的喜欢按钮和影子都到屏幕外
      let away = 0;
      const drawSheet = () => {
        const y = sheetSpring.value;
        sheet.style.transform = `translate3d(0,${y + away * (expandedHeight() - y + 60)}px,0)`;
        sheet.style.setProperty('--open', M.clamp(1 - y / Math.max(1, collapsedY()), 0, 1).toFixed(3));
      };
      const sheetSpring = new M.Spring({ value: 0, ...M.SPRINGS.sheet, precision: 0.3, onUpdate: drawSheet });
      const topBar = page.el.querySelector('.image-top');
      page.makeRoom = (progress) => { away = progress; drawSheet(); topBar.style.opacity = 1 - progress; };
      requestAnimationFrame(() => {
        sheetSpring.set(collapsedY());
        // 图片放在顶栏和收起的抽屉之间；抽屉拉开时盖在图片上，图片不动
        stage.style.bottom = `${collapsedHeight()}px`;
        stage.style.setProperty('--room', `${stage.clientHeight}px`);
      });
      const textSpring = new M.Spring({ value: 0, ...M.SPRINGS.page, precision: 0.5, onUpdate: (y) => { more.scrollTop = y; } });
      let isOpen = false;
      const settleSheet = (open, motion = {}) => {
        isOpen = open;
        // 收起以后，里面的文字回到开头，下次拉上来从头看
        sheetSpring.to(open ? 0 : collapsedY(), { ...motion, onRest: () => { if (!isOpen) more.scrollTop = 0; } });
      };
      page.isSheetOpen = () => isOpen;
      page.collapseSheet = () => settleSheet(false);
      sheet.addEventListener('pointerdown', (event) => {
        if (event.button !== 0) return;
        event.stopPropagation();
        const pressable = event.target.closest('button, .cell');
        if (pressable) pressable.classList.add('is-pressed');
        sheetSpring.stop();
        const startY = event.clientY;
        const start = sheetSpring.value;
        const tracker = new M.VelocityTracker();
        let dragging = false;
        // 展开后先滚里面的文字。滚回顶上要松手再往下拖，抽屉才收起
        textSpring.stop();
        const textStart = more.scrollTop;
        const textMax = more.scrollHeight - more.clientHeight;
        let scrollsText = false;
        const onMove = (moveEvent) => {
          const dy = (moveEvent.clientY - startY) / AW.Device.scale;
          tracker.add(0, dy);
          if (!dragging && Math.abs(dy) > M.GESTURE.slop) {
            dragging = true;
            scrollsText = start <= 0.5 && more.contains(event.target) && textMax > 0 && (dy < 0 || textStart > 0);
            if (pressable) pressable.classList.remove('is-pressed');
          }
          if (!dragging) return;
          if (scrollsText) { textSpring.set(M.clamp(textStart - dy, 0, textMax)); return; }
          let y = start + dy;
          if (y < 0) y = -M.rubberband(-y, 844, 0.3);
          const low = collapsedY();
          if (y > low) y = low + M.rubberband(y - low, 844, 0.3);
          sheetSpring.set(y);
        };
        const onUp = (upEvent) => {
          window.removeEventListener('pointermove', onMove);
          window.removeEventListener('pointerup', onUp);
          window.removeEventListener('pointercancel', onUp);
          if (pressable) pressable.classList.remove('is-pressed');
          if (!dragging) {
            if (event.target.closest('.grabber-zone')) settleSheet(!isOpen);
            else settleSheet(isOpen);
            return;
          }
          const velocity = tracker.velocity().y;
          if (scrollsText) {
            textSpring.to(M.clamp(more.scrollTop - M.project(velocity), 0, textMax), { velocity: -velocity });
            return;
          }
          const projected = sheetSpring.value + M.project(velocity);
          settleSheet(Math.abs(projected) < Math.abs(projected - collapsedY()), { velocity, damping: M.releaseDamping(velocity) });
        };
        window.addEventListener('pointermove', onMove);
        window.addEventListener('pointerup', onUp);
        window.addEventListener('pointercancel', onUp);
      });
    },
  };

  /** 选几张保存：当前看的这张先勾上 */
  const openImagePicker = (page, item, save) => {
    const arts = [...page.el.querySelectorAll('.image-art')].map((art) => art.innerHTML);
    const picked = new Set([page.state.index]);
    const picker = UI.sheet({
      title: '选择要保存的图片',
      headRight: '<button class="btn btn-plain btn-small" data-pick-all></button>',
      body: `<div class="pick-grid">${arts.map((art, i) => `<button class="pick-image" data-pick="${i}" aria-label="第 ${i + 1} 张">${art}<span class="pick-no num">${i + 1}</span><span class="pick-mark">${icon('check', 'bold')}</span></button>`).join('')}</div>`,
      foot: '<button class="btn btn-filled btn-large btn-block" data-pick-save></button>',
      onMount: (sheet) => {
        const all = sheet.querySelector('[data-pick-all]');
        const confirm = sheet.querySelector('[data-pick-save]');
        const draw = () => {
          sheet.querySelectorAll('[data-pick]').forEach((cell) => { const on = picked.has(Number(cell.dataset.pick)); cell.classList.toggle('on', on); cell.setAttribute('aria-pressed', on); });
          all.textContent = picked.size === arts.length ? '取消全选' : '全选';
          confirm.textContent = `保存 ${picked.size} 张`;
          confirm.disabled = !picked.size;
        };
        sheet.addEventListener('click', (event) => {
          const cell = event.target.closest('[data-pick]');
          if (cell) { const i = Number(cell.dataset.pick); if (!picked.delete(i)) picked.add(i); M.haptic(); draw(); return; }
          if (event.target.closest('[data-pick-all]')) { if (picked.size === arts.length) picked.clear(); else arts.forEach((_, i) => picked.add(i)); draw(); return; }
          if (event.target.closest('[data-pick-save]')) { picker.close(); save(picked.size); }
        });
        draw();
      },
    });
  };

  AW.defineActions({
    // 从原处放大成整屏的大图，左右翻着看，翻到哪张就缩回哪张
    'image.open': (element, event, page) => {
      const pagerEl = element.closest('.pager');
      const cards = [...pagerEl.querySelectorAll('.image-card')];
      const itemOf = (card) => ({ content: card.querySelector('.image-art').innerHTML, ratio: Number(card.dataset.ratio) });
      const index = Number(element.dataset.index);
      openImagePreview(element.querySelector('.image-art'), itemOf(element), {
        index,
        items: cards.map(itemOf),
        sourceOf: (next) => cards[next].querySelector('.image-art'),
        onTurn: (next) => { pagerEl.pagerCtl.go(next); pagerEl.pagerCtl.spring.stop(); pagerEl.pagerCtl.apply(next); },
        onProgress: page.makeRoom,
      });
    },
    'image.like': (element) => {
      if (!AW.loggedIn()) { AW.Nav.push('login'); return; }
      const id = element.dataset.id;
      const liked = !AW.R.liked.has(id);
      if (liked) AW.R.liked.add(id); else AW.R.liked.delete(id);
      UI.syncLiked(id);
      element.classList.toggle('on', liked);
      element.setAttribute('aria-pressed', liked);
      element.innerHTML = imageLikeHtml(liked);
      element.closest('.image-sheet').querySelector('[data-like-count]').textContent = imageLikeCount(AW.D.images[id], liked);
      if (liked && !M.reduced()) {
        const glyph = element.querySelector('i');
        new M.Spring({ value: 0.6, ...M.SPRINGS.pop, precision: 0.002, onUpdate: (value) => { glyph.style.transform = `scale(${value})`; } }).to(1);
      }
      M.haptic();
    },
    // 只有一张直接存；多张时先问存哪些
    'image.save': (element, event, page) => {
      const item = AW.D.images[page.params.id];
      const save = (count) => UI.snack(count > 1 ? `已保存 ${count} 张图片` : '图片已保存', { iconName: 'check-circle' });
      if (item.count === 1) { save(1); return; }
      UI.menu(element, [
        { label: '保存这一张', icon: 'image', handler: () => save(1) },
        { label: `保存全部 ${item.count} 张`, icon: 'images', handler: () => save(item.count) },
        { label: '选几张保存…', icon: 'check-circle', handler: () => openImagePicker(page, item, save) },
      ]);
    },
  });
})();
