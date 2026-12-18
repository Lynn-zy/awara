/* 原型用的虚构数据：作品、作者和数字都是编的，只用来撑起版面。 */
'use strict';

const seeded = (seed) => {
  let state = (seed * 2654435761) >>> 0 || 1;
  return () => {
    state ^= state << 13; state >>>= 0;
    state ^= state >> 17;
    state ^= state << 5; state >>>= 0;
    return state / 4294967296;
  };
};

/* ---------- 封面：按种子生成的舞台光场景 ---------- */
const FIGURE_PATHS = [
  'M50 15a12 12 0 1 1 0 24a12 12 0 1 1 0-24ZM40 42q10-5 20 0l5 46q14 52 22 110H13q8-58 22-110Z|M60 50q16-20 22-44|M40 52q-14 18-18 44',
  'M50 15a12 12 0 1 1 0 24a12 12 0 1 1 0-24ZM40 42q10-5 20 0l4 50q8 50 10 106H62l-12-70l-12 70H26q2-56 10-106Z|M60 50q18 6 26 26|M40 50q-18 6-26 26',
  'M50 15a12 12 0 1 1 0 24a12 12 0 1 1 0-24ZM40 42q10-5 20 0l6 44q16 56 26 112H8q10-56 26-112Z|M60 48q12-22 4-44|M40 48q-12-22-4-44',
];

const figureSvg = (rand, rim) => {
  const [body, armA, armB] = FIGURE_PATHS[Math.floor(rand() * FIGURE_PATHS.length)].split('|');
  const flip = rand() > 0.5 ? 'scale(-1,1) translate(-100,0)' : '';
  const hair = rand() > 0.4 ? `<path d="M40 22q-14 40-6 80" stroke="#07070c" stroke-width="7" fill="none" stroke-linecap="round"/>` : '';
  return `<svg class="fig" viewBox="0 0 100 200" preserveAspectRatio="xMidYMax meet"><g transform="${flip}">
    <g stroke="${rim}" stroke-opacity=".55" stroke-width="2.2" fill="none" stroke-linecap="round"><path d="${body}"/><path d="${armA}" stroke-width="9"/><path d="${armB}" stroke-width="9"/></g>
    <path d="${body}" fill="#07070c"/>${hair}
    <path d="${armA}" stroke="#07070c" stroke-width="6.5" fill="none" stroke-linecap="round"/><path d="${armB}" stroke="#07070c" stroke-width="6.5" fill="none" stroke-linecap="round"/></svg>`;
};

/* 返回一个 .art 节点的 HTML；withFigure 为 false 时只画场景 */
const artHtml = (seed, withFigure = true) => {
  const rand = seeded(seed + 17);
  const h1 = Math.floor(rand() * 360);
  const h2 = (h1 + 40 + Math.floor(rand() * 120)) % 360;
  const h3 = (h1 + 180 + Math.floor(rand() * 60)) % 360;
  const kind = seed % 6;
  let bg;
  switch (kind) {
    case 0: // 舞台追光
      bg = `radial-gradient(ellipse 34% 80% at 28% -8%, hsla(${h2},95%,82%,.6), transparent 72%), radial-gradient(ellipse 34% 80% at 74% -8%, hsla(${h3},95%,78%,.5), transparent 72%), radial-gradient(ellipse 90% 28% at 50% 104%, hsla(${h1},85%,62%,.7), transparent 70%), linear-gradient(hsl(${h1},45%,15%), hsl(${h1},55%,5%))`;
      break;
    case 1: // 夕阳地平线
      bg = `radial-gradient(circle at 50% 64%, hsla(${(h1 % 50) + 15},100%,72%,.95) 0, hsla(${(h1 % 50) + 15},100%,60%,.0) 26%), linear-gradient(hsl(${h2},55%,28%), hsl(${(h1 % 50) + 10},80%,58%) 62%, hsl(${h2},35%,13%) 62.5%, hsl(${h2},40%,7%))`;
      break;
    case 2: // 霓虹街区
      bg = `repeating-linear-gradient(90deg, hsla(${h2},100%,70%,.16) 0 2px, transparent 2px 26px), radial-gradient(ellipse at 20% 30%, hsla(${h2},100%,64%,.65), transparent 45%), radial-gradient(ellipse at 82% 60%, hsla(${h3},100%,60%,.55), transparent 45%), linear-gradient(hsl(${h1},50%,12%), hsl(${h1},60%,4%))`;
      break;
    case 3: // 水下焦散
      bg = `repeating-radial-gradient(circle at 30% 20%, hsla(${(h1 % 60) + 170},90%,85%,.12) 0 3px, transparent 3px 16px), radial-gradient(ellipse 70% 50% at 50% 0, hsla(${(h1 % 60) + 170},90%,75%,.6), transparent 70%), linear-gradient(hsl(${(h1 % 60) + 190},70%,28%), hsl(${(h1 % 60) + 210},80%,8%))`;
      break;
    case 4: // 雪夜
      bg = `radial-gradient(circle, rgba(255,255,255,.75) 1px, transparent 1.6px) 0 0 / 23px 23px, radial-gradient(circle, rgba(255,255,255,.45) 1px, transparent 1.5px) 11px 7px / 31px 31px, radial-gradient(circle at 76% 22%, hsla(${h2},60%,90%,.85) 0, transparent 16%), linear-gradient(hsl(${(h1 % 40) + 210},45%,22%), hsl(${(h1 % 40) + 220},55%,7%))`;
      break;
    default: // 柔光樱色
      bg = `radial-gradient(circle at 20% 25%, hsla(${(h1 % 40) + 330},90%,82%,.85) 0, transparent 32%), radial-gradient(circle at 80% 70%, hsla(${h2},85%,75%,.7) 0, transparent 38%), radial-gradient(circle at 60% 15%, hsla(${h3},90%,85%,.5) 0, transparent 30%), linear-gradient(150deg, hsl(${(h1 % 40) + 320},45%,40%), hsl(${h2},40%,18%))`;
  }
  const rim = `hsl(${kind === 4 ? 210 : h2},100%,85%)`;
  const glow = `<i class="glow" style="width:46%;height:46%;left:${10 + rand() * 40}%;top:${rand() * 40}%;background:hsla(${h2},100%,75%,.35)"></i>`;
  const fig = withFigure && seed % 5 !== 3 ? figureSvg(rand, rim) : '';
  return `<div class="art"><div class="scene" style="background:${bg}">${glow}${fig}</div></div>`;
};

const avatarStyle = (seed) => {
  const rand = seeded(seed * 7 + 3);
  const hue = Math.floor(rand() * 360);
  return `background:linear-gradient(140deg, hsl(${hue},55%,52%), hsl(${(hue + 40) % 360},50%,36%))`;
};

/* ---------- 作者 ---------- */
const AUTHORS = [
  { id: 'a1', name: 'KuroStudio_Official', user: 'kurostudio', fans: '12.4k', follows: 86, joined: '2021 年 3 月', online: '2 小时前在线', isOnline: false, bio: 'MMD 与 Blender 舞蹈作品，每周更新。模型与动作的配布信息见各作品简介。\n合作请私信，商业委托暂不接。转载请注明出处并附原链接。' },
  { id: 'a2', name: 'AoiRender', user: 'aoirender', fans: '8.9k', follows: 142, joined: '2020 年 11 月', online: '在线', isOnline: true, bio: 'Ray-MMD 布光研究。雪夜系列持续更新中。' },
  { id: 'a3', name: 'MinaWorks 3D 工作室', user: 'minaworks', fans: '5.1k', follows: 33, joined: '2022 年 6 月', online: '昨天在线', isOnline: false, bio: 'Blender 布料与物理解算测试。' },
  { id: 'a4', name: 'NekoLab', user: 'nekolab', fans: '3.6k', follows: 210, joined: '2019 年 8 月', online: '5 分钟前在线', isOnline: false, bio: '水下、焦散与体积光。' },
  { id: 'a5', name: 'Hinata_MMD', user: 'hinata_mmd', fans: '2.2k', follows: 98, joined: '2023 年 1 月', online: '3 天前在线', isOnline: false, bio: '舞台镜头与运镜练习。' },
  { id: 'a6', name: 'Sora3D', user: 'sora3d', fans: '6.7k', follows: 120, joined: '2021 年 9 月', online: '在线', isOnline: true, bio: '动作捕捉与双人舞台。' },
  { id: 'a7', name: 'RikuMotion', user: 'rikumotion', fans: '1.9k', follows: 64, joined: '2022 年 2 月', online: '1 小时前在线', isOnline: false, bio: '动作数据整理与重定向。' },
  { id: 'a8', name: 'Yuki3D', user: 'yuki3d', fans: '980', follows: 45, joined: '2024 年 4 月', online: '昨天在线', isOnline: false, bio: '初学 Blender，欢迎指点。' },
  { id: 'a9', name: 'Tsukimi_Dance', user: 'tsukimi', fans: '15.2k', follows: 12, joined: '2018 年 5 月', online: '在线', isOnline: true, bio: '竖屏舞蹈专门。' },
  { id: 'a10', name: 'HoshinoBlend', user: 'hoshino', fans: '4.4k', follows: 77, joined: '2020 年 2 月', online: '4 小时前在线', isOnline: false, bio: 'EEVEE 实时渲染场景。' },
];
const ME = { id: 'me', name: 'AoiFan', user: 'aoifan', fans: '12', follows: 128, friends: 8, friendReq: 2, joined: '2022 年 7 月', online: '在线', isOnline: true, bio: '只看不做的观众。' };
const authorById = (id) => (id === 'me' ? ME : AUTHORS.find((a) => a.id === id));
AUTHORS.concat([ME]).forEach((a, i) => { a.seed = i + 3; });

/* ---------- 标签词库（四语言词库的一部分） ---------- */
const TAGS = [
  { id: 'mmd', zh: 'MMD', ja: 'MMD' },
  { id: 'genshin_impact', zh: '原神', ja: '原神', en: 'Genshin Impact' },
  { id: 'honkai_star_rail', zh: '崩坏：星穹铁道', ja: '崩壊：スターレイル' },
  { id: 'blue_archive', zh: '蔚蓝档案', ja: 'ブルーアーカイブ' },
  { id: 'hatsune_miku', zh: '初音未来', ja: '初音ミク' },
  { id: '60fps', zh: '60fps', ja: '60fps' },
  { id: 'blender', zh: 'Blender', ja: 'Blender' },
  { id: 'dance', zh: '舞蹈', ja: 'ダンス' },
  { id: 'senbonzakura', zh: '千本樱', ja: '千本桜' },
  { id: 'kamisato_ayaka', zh: '神里绫华', ja: '神里綾華' },
  { id: 'ray_mmd', zh: 'Ray-MMD', ja: 'Ray-MMD' },
  { id: '4k', zh: '4K', ja: '4K' },
  { id: 'sparkle', zh: '花火', ja: '花火' },
  { id: 'hu_tao', zh: '胡桃', ja: '胡桃' },
  { id: 'nahida', zh: '纳西妲', ja: 'ナヒーダ' },
  { id: 'raiden_shogun', zh: '雷电将军', ja: '雷電将軍' },
  { id: 'silver_wolf', zh: '银狼', ja: '銀狼' },
  { id: 'takanashi_hoshino', zh: '小鸟游星野', ja: '小鳥遊ホシノ' },
  { id: 'tendou_arisu', zh: '天童爱丽丝', ja: '天童アリス' },
  { id: 'vertical', zh: '竖屏', ja: '縦画面' },
  { id: 'stage', zh: '舞台', ja: 'ステージ' },
  { id: 'lighting', zh: '布光', ja: 'ライティング' },
];
const tagById = (id) => TAGS.find((t) => t.id === id);

/* ---------- 作品 ---------- */
const BASE_VIDEOS = [
  ['【MMD】ヒバナ · 4K 60fps 舞台灯光版', 'a1', ['mmd', '4k', '60fps', 'stage', 'hatsune_miku']],
  ['【原神MMD】神里绫华 · 千本桜 雪夜版', 'a2', ['mmd', 'genshin_impact', 'kamisato_ayaka', 'senbonzakura', 'ray_mmd', '60fps']],
  ['【MMD】夕焼けステージ 一镜到底', 'a1', ['mmd', 'stage', 'dance']],
  ['Blender 角色布料解算 · 雨夜街景长镜头', 'a3', ['blender', 'lighting']],
  ['水下体积光与焦散测试 · 初音ミク', 'a4', ['mmd', 'hatsune_miku', 'lighting']],
  ['【崩铁MMD】花火 · ラビットホール', 'a6', ['mmd', 'honkai_star_rail', 'sparkle', 'dance']],
  ['双人舞台镜头衔接 · 恋爱サーキュレーション', 'a5', ['mmd', 'stage', 'dance']],
  ['【MMD】千本桜 雪夜舞台 重制', 'a1', ['mmd', 'senbonzakura', 'stage']],
  ['【MMD】水中ステージ 试做', 'a4', ['mmd', 'stage']],
  ['夜景舞台布光测试 #9', 'a2', ['ray_mmd', 'lighting']],
  ['【MMD】ロキ 三人舞台 光追版', 'a1', ['mmd', 'stage', '4k']],
  ['【蔚蓝档案】星野 · 好き！雪！本気マジック', 'a9', ['mmd', 'blue_archive', 'takanashi_hoshino', 'dance']],
  ['【MMD】Lamb. 霓虹街区 竖屏', 'a9', ['mmd', 'vertical', 'dance']],
  ['Ray-MMD 1.5.2 晴天草原 色彩校正', 'a2', ['ray_mmd', 'lighting']],
  ['【原神MMD】胡桃 · 粉骨砕身カジノゥ', 'a6', ['mmd', 'genshin_impact', 'hu_tao', 'dance']],
  ['【MMD】気まぐれメルシィ 教室版', 'a5', ['mmd', 'dance']],
  ['极简白棚 · 动作捕捉原始数据对比', 'a7', ['dance']],
  ['【MMD】シャルル 雨中天台', 'a8', ['mmd', 'dance']],
  ['【崩铁MMD】银狼 · 劣等上等', 'a6', ['mmd', 'honkai_star_rail', 'silver_wolf', '60fps']],
  ['樱花隧道 镜头运动练习', 'a5', ['mmd', 'stage']],
  ['【MMD】ドーナツホール 霓虹灯管', 'a10', ['mmd', 'lighting']],
  ['【原神MMD】纳西妲 · 酔いどれ知らず', 'a2', ['mmd', 'genshin_impact', 'nahida', 'dance']],
  ['Blender EEVEE 实时渲染 · 灯笼祭夜景', 'a10', ['blender', 'lighting']],
  ['【MMD】アイドル 舞台全景 4K', 'a1', ['mmd', '4k', 'stage']],
  ['【MMD】绯色月下 古风庭院', 'a3', ['mmd', 'stage']],
  ['【MMD】ゴーストルール 剪影版', 'a8', ['mmd', 'dance']],
  ['天台日落 · 发丝物理测试', 'a3', ['blender']],
  ['【蔚蓝档案】爱丽丝 · ダーリンダンス', 'a9', ['mmd', 'blue_archive', 'tendou_arisu', 'dance']],
  ['【MMD】KING 竖屏 60fps', 'a9', ['mmd', 'vertical', '60fps']],
  ['【原神MMD】雷电将军 · 桃源恋歌', 'a2', ['mmd', 'genshin_impact', 'raiden_shogun']],
  ['【MMD】威风堂々 合唱舞台', 'a7', ['mmd', 'stage']],
  ['体积雾与镜面地板 · 舞台布光 #12', 'a4', ['lighting', 'ray_mmd']],
];

const REL_TIMES = ['3 分钟前', '18 分钟前', '42 分钟前', '1 小时前', '2 小时前', '3 小时前', '5 小时前', '8 小时前', '11 小时前', '昨天', '昨天', '2 天前', '2 天前', '3 天前', '4 天前', '5 天前', '6 天前', '12 月 8 日', '12 月 7 日', '12 月 6 日', '12 月 5 日', '12 月 3 日', '12 月 1 日', '11 月 29 日', '11 月 28 日', '11 月 26 日', '11 月 24 日', '11 月 21 日', '11 月 19 日', '11 月 16 日', '11 月 14 日', '11 月 12 日'];
const fmtCount = (n) => (n >= 10000 ? (n / 10000).toFixed(1).replace(/\.0$/, '') + '万' : n >= 1000 ? (n / 1000).toFixed(1).replace(/\.0$/, '') + 'k' : String(n));
const fmtDur = (sec) => `${String(Math.floor(sec / 60)).padStart(2, '0')}:${String(sec % 60).padStart(2, '0')}`;

const VIDEO_REGISTRY = new Map();

/* 生成一页作品；feed 用来区分发现、订阅、作者等列表，page 决定洗牌顺序 */
const makeVideo = (baseIndex, uid, timeIndex, rand) => {
  const [title, authorId, tags] = BASE_VIDEOS[baseIndex % BASE_VIDEOS.length];
  const id = `v${uid}`;
  if (VIDEO_REGISTRY.has(id)) return VIDEO_REGISTRY.get(id);
  const likes = Math.floor(200 + rand() * 9000);
  const video = {
    id, seed: baseIndex * 13 + 5, title, authorId, tags,
    likes, views: Math.floor(likes * (18 + rand() * 30)),
    time: REL_TIMES[Math.min(timeIndex, REL_TIMES.length - 1)],
    dur: Math.floor(130 + rand() * 330),
    priv: rand() < 0.07,
    progress: rand() < 0.16 ? (rand() < 0.4 ? 1 : 0.15 + rand() * 0.7) : null,
    comments: Math.floor(4 + rand() * 180),
    liked: false,
  };
  VIDEO_REGISTRY.set(id, video);
  return video;
};

const genVideos = (feed, page = 1, count = 24, sort = 'date') => {
  const feedSeed = { discover: 11, subs: 23, author: 37, search: 41, related: 53, fav: 61, playlist: 71 }[feed] || 5;
  const sortSeed = { date: 0, trending: 3, popularity: 5, views: 7, likes: 9 }[sort] || 0;
  const rand = seeded(feedSeed * 100 + page * 7 + sortSeed);
  const list = [];
  for (let i = 0; i < count; i++) {
    const baseIndex = Math.floor(rand() * BASE_VIDEOS.length * 7) % BASE_VIDEOS.length;
    const uid = `${feed}-${sort}-${page}-${i}`;
    const timeIndex = sort === 'date' ? (page - 1) * count + i : Math.floor(rand() * REL_TIMES.length);
    list.push(makeVideo(baseIndex, uid, timeIndex, rand));
  }
  return list;
};

const videosByAuthor = (authorId, count = 12) => {
  const list = [];
  let i = 0;
  BASE_VIDEOS.forEach((entry, baseIndex) => {
    if (entry[1] === authorId && list.length < count) {
      list.push(makeVideo(baseIndex, `au-${authorId}-${i}`, i * 2 + 1, seeded(baseIndex + 99)));
      i++;
    }
  });
  while (list.length < 6) {
    const baseIndex = (list.length * 5 + authorId.length) % BASE_VIDEOS.length;
    const video = makeVideo(baseIndex, `au-${authorId}-x${list.length}`, list.length * 3 + 4, seeded(baseIndex + 7));
    video.authorId = authorId;
    list.push(video);
  }
  return list;
};

/* ---------- 图片 ---------- */
const IMAGE_TITLES = ['雪夜舞台设定图 · 神里绫华 新衣装', '布光参考 · 霓虹天台', '角色三视图 · 原创偶像服', '截图合集 · 千本桜 雪夜版', 'Blender 材质球测试', '水面倒影研究 #3', '花火 · 舞台海报', '场景概念 · 灯笼祭', '动作关键帧对照表', '天台日落 · 发丝细节', '樱花隧道 · 构图草稿', '舞台全景 · 4K 截帧', '换装合集 · 冬季限定', '镜面地板 · 体积雾', '剪影海报 · ゴーストルール', '夕焼け · 色彩校正前后'];
const IMAGE_REGISTRY = new Map();
const genImages = (feed, page = 1, count = 20) => {
  const rand = seeded(page * 31 + feed.length * 3);
  const list = [];
  for (let i = 0; i < count; i++) {
    const t = Math.floor(rand() * IMAGE_TITLES.length);
    const id = `i-${feed}-${page}-${i}`;
    const image = {
      id, seed: t * 11 + i + 2, title: IMAGE_TITLES[t], authorId: AUTHORS[Math.floor(rand() * AUTHORS.length)].id,
      ratio: [0.75, 1, 1.33, 0.66, 1.5, 0.8][Math.floor(rand() * 6)], pages: 1 + Math.floor(rand() * 6),
      likes: Math.floor(80 + rand() * 4000), views: Math.floor(1000 + rand() * 60000), time: REL_TIMES[Math.min(i + (page - 1) * count, REL_TIMES.length - 1)],
      tags: ['mmd', 'lighting', 'stage'], liked: false,
    };
    IMAGE_REGISTRY.set(id, image);
    list.push(image);
  }
  return list;
};

/* ---------- 评论 ---------- */
const COMMENTS = [
  { id: 'c1', a: 'a5', t: '2 小时前', text: '雪夜的布光好绝，镜头推进到副歌那一下太舒服了。请问用的是哪个版本的 Ray-MMD？', replies: [
    { id: 'c1r1', a: 'a2', up: true, t: '1 小时前', text: '1.5.2，天空盒换成了自己调的夜景。' },
    { id: 'c1r2', a: 'a8', t: '40 分钟前', text: '收到，回去试试！' },
  ] },
  { id: 'c2', a: 'a6', t: '3 小时前', text: '第 01:12 的转身有点穿模，不过整体很棒。', replies: [
    { id: 'c2r1', a: 'a2', up: true, t: '3 小时前', text: '看到了，是裙摆的碰撞体没跟上，下一版修。' },
    { id: 'c2r2', a: 'a6', t: '2 小时前', text: '期待！' },
    { id: 'c2r3', a: 'a7', t: '2 小时前', text: '可以试试把物理的步数加到 4。' },
    { id: 'c2r4', a: 'a2', up: true, t: '1 小时前', text: '好主意，我试一下。' },
    { id: 'c2r5', a: 'a4', t: '50 分钟前', text: '我之前也遇到过，加步数之后好很多。' },
  ] },
  { id: 'c3', a: 'a4', t: '5 小时前', text: '水面那段可以分享一下材质节点吗？', img: 31, replies: [] },
  { id: 'c4', a: 'a9', t: '昨天', text: '配色好舒服，收藏了。', replies: [
    { id: 'c4r1', a: 'a10', t: '昨天', text: '同感，冷色调里那一点暖光很加分。' },
  ] },
  { id: 'c5', a: 'a3', t: '2 天前', text: '雪花粒子是 MME 还是后期加的？', replies: [] },
  { id: 'c6', a: 'a7', t: '3 天前', text: '动作数据可以借用吗？会注明出处。', replies: [] },
];

/* ---------- 通知、私信 ---------- */
const NOTIFICATIONS = [
  { id: 'n1', a: 'a2', ev: '回复了你的评论', t: '10 分钟前', text: '下一版会修掉，谢谢指出！', video: 1, unread: true },
  { id: 'n2', a: 'a5', ev: '评论了你的视频', t: '2 小时前', text: '镜头推进到副歌那一下太舒服了', video: 0, unread: true },
  { id: 'n3', a: 'a7', ev: '在你的主页留言', t: '昨天', text: '可以转载到 B 站吗？会注明出处', unread: true },
  { id: 'n4', a: 'a4', ev: '回复了你的评论', t: '12 月 10 日', text: '材质节点我整理好再发', video: 4, unread: false },
  { id: 'n5', a: 'a6', ev: '评论了你的视频', t: '12 月 9 日', text: '这个运镜是手 K 的吗？', video: 6, unread: false },
  { id: 'n6', a: 'a9', ev: '在你的主页留言', t: '12 月 6 日', text: '谢谢关注～', unread: false },
];
const CONVERSATIONS = [
  { id: 'm1', a: 'a2', last: '好的，模型配布链接发你了', t: '22:10', unread: true },
  { id: 'm2', a: 'a6', last: '下周一起做个合作作品？', t: '昨天', unread: true },
  { id: 'm3', a: 'a7', last: '收到，感谢！', t: '12 月 11 日', unread: false },
  { id: 'm4', a: 'a5', last: '[图片]', t: '12 月 9 日', unread: false },
  { id: 'm5', a: 'a10', last: '灯笼祭的场景文件还在吗？', t: '12 月 2 日', unread: false },
];
const MESSAGES = {
  m2: [
    { day: '12 月 13 日' },
    { from: 'a6', text: '你好！看了你的雪夜布光，下周要不要一起做个合作作品？', t: '21:02' },
    { from: 'a6', text: '我负责动作，你负责布光和镜头。', t: '21:03' },
    { from: 'me', text: '好啊！我最近在研究水面倒影，正好可以放进去。曲子你有想法吗？', t: '21:40' },
    { day: '今天' },
    { from: 'a6', text: '想用千本桜，节奏比较好剪。', t: '09:15' },
    { from: 'a6', text: '模型我先发你测试用的版本。', t: '09:16' },
    { from: 'me', text: '收到，我这周末先出一版布光给你看。', t: '10:02' },
  ],
};

/* ---------- 库：下载、历史、播单 ---------- */
const DOWNLOADED = [
  { base: 0, q: 'Source', size: '1.2 GB', date: '12 月 13 日' },
  { base: 2, q: '1080', size: '640 MB', date: '12 月 12 日' },
  { base: 3, q: 'Source', size: '2.1 GB', date: '12 月 10 日' },
  { base: 4, q: '540', size: '180 MB', date: '12 月 8 日' },
  { base: 1, q: 'Source', size: '980 MB', date: '12 月 6 日' },
  { base: 13, q: '1080', size: '520 MB', date: '12 月 2 日' },
  { base: 21, q: 'Source', size: '1.4 GB', date: '11 月 30 日' },
  { base: 9, q: '540', size: '210 MB', date: '11 月 27 日' },
].map((d, i) => ({ ...d, video: makeVideo(d.base, `dl-${i}`, i * 3 + 4, seeded(i + 300)) }));

const TASKS = [
  { base: 5, state: 'run', p: 0.38, speed: 2.4, size: 1460 },
  { base: 6, state: 'run', p: 0.62, speed: 1.7, size: 820 },
  { base: 7, state: 'queue', p: 0, q: 'Source', size: 1400 },
  { base: 8, state: 'retry', p: 0.21, tries: 1 },
  { base: 9, state: 'fail', p: 0.47, reason: '网络连接中断' },
].map((t, i) => ({ ...t, id: `t${i}`, video: makeVideo(t.base, `task-${i}`, i + 1, seeded(i + 400)) }));

const HISTORY = [
  { group: '今天', items: [[1, 0.33, '5 分钟前'], [5, 1, '1 小时前'], [12, 0.72, '3 小时前']] },
  { group: '昨天', items: [[0, 1, '23:41'], [3, 0.18, '22:10'], [20, 0.55, '20:02']] },
  { group: '更早', items: [[7, 1, '12 月 11 日'], [14, 0.4, '12 月 10 日'], [22, 1, '12 月 8 日'], [11, 0.9, '12 月 6 日']] },
].map((g, gi) => ({ group: g.group, items: g.items.map(([base, progress, at], i) => {
  const video = makeVideo(base, `his-${gi}-${i}`, base + 2, seeded(base + 500));
  return { video, progress, at };
}) }));

const PLAYLISTS = [
  { id: 'p1', name: '雪夜系列', count: 12, seed: 4 },
  { id: 'p2', name: '布光参考', count: 34, seed: 15 },
  { id: 'p3', name: '舞蹈动作库', count: 58, seed: 21 },
  { id: 'p4', name: '稍后看', count: 9, seed: 33 },
  { id: 'p5', name: 'Blender 教程', count: 21, seed: 27 },
  { id: 'p6', name: '合作候选', count: 4, seed: 9 },
];

const FOLLOWING = ['a1', 'a2', 'a4', 'a6', 'a9', 'a10', 'a3'];
const FANS = ['a8', 'a5', 'a7', 'a6'];
const FRIENDS = ['a2', 'a6', 'a7', 'a4'];
const FRIEND_REQ = ['a8', 'a10'];
const BLOCKED = ['a3', 'a7', 'a10'];

const RECENT_SEARCH = ['千本桜', 'Ray-MMD 布光', '花火', '神里绫华'];

const IMPORT_FILES = [
  { fn: 'Iwara - 千本桜 雪夜舞台 重制 [k3J9xQ] [Source].mp4', title: '千本桜 雪夜舞台 重制', id: 'k3J9xQ', q: 'Source', rule: '当前命名', state: 'ok' },
  { fn: 'Iwara - 水中ステージ 试做 [pL0aZ2] [540].mp4', title: '水中ステージ 试做', id: 'pL0aZ2', q: '540', rule: '当前命名', state: 'ok' },
  { fn: 'RikuMotion - 恋爱サーキュレーション [mN7bVc].mkv', title: '恋爱サーキュレーション', id: 'mN7bVc', q: '按分辨率推断', rule: '自定义 1', state: 'ok' },
  { fn: '花火 ラビットホール [Qe5tYu] [Source].mp4', title: '花火 ラビットホール', id: 'Qe5tYu', q: 'Source', rule: '官网默认', state: 'ok' },
  { fn: 'Iwara - ロキ 三人舞台 光追版 [Zx81Lm] [1080].mp4', title: 'ロキ 三人舞台 光追版', id: 'Zx81Lm', q: '1080', rule: '当前命名', state: 'ok' },
  { fn: 'Iwara - ヒバナ 4K 60fps [aB3dEf] [Source].mp4', title: 'ヒバナ 4K 60fps', id: 'aB3dEf', q: 'Source', rule: '当前命名', state: 'exists' },
  { fn: 'Iwara - 夕焼けステージ [Hq72Pp] [1080].mp4', title: '夕焼けステージ', id: 'Hq72Pp', q: '1080', rule: '当前命名', state: 'exists' },
  { fn: 'VID_20241203_221004.mp4', state: 'miss' },
  { fn: '录屏 2024-12-01 舞台参考.webm', state: 'miss' },
];
