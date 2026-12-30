/* 原型数据：全部虚构，不联网。作品、作者沿用定稿草图里的虚构内容并补足数量。 */
(() => {
  const AW = (window.AW = window.AW || {});

  const users = {
    kuro: { id: 'kuro', premium: true, name: 'KuroStudio_Official', handle: 'kurostudio', hue: 218, followers: '12.4k', following: '86', joined: '2021 年 3 月', online: '2 小时前在线', bio: 'MMD 与 Blender 舞蹈作品，每周更新。模型与动作的配布信息见各作品简介。灯光预设和镜头脚本会在作品发布一周后整理到播单「布光参考」里，欢迎留言交流。', works: 86 },
    aoi: { id: 'aoi', name: 'AoiRender', handle: 'aoirender', hue: 196, followers: '1.2 万', following: '210', joined: '2020 年 8 月', online: '在线', bio: '雪景、夜景布光研究。Ray-MMD 1.5.2 用户。', works: 86 },
    mina: { id: 'mina', name: 'MinaWorks 3D 工作室', handle: 'minaworks', hue: 276, followers: '8.1k', following: '32', joined: '2019 年 11 月', online: '昨天在线', bio: 'Blender 布料与毛发模拟。', works: 41 },
    sora: { id: 'sora', name: 'Sora3D', handle: 'sora3d', hue: 330, followers: '3.6k', following: '128', joined: '2022 年 1 月', online: '5 分钟前在线', bio: '崩铁 MMD，动作自制。', works: 57 },
    riku: { id: 'riku', role: 'limited', name: 'RikuMotion', handle: 'rikumotion', hue: 28, followers: '940', following: '77', joined: '2023 年 6 月', online: '3 天前在线', bio: '镜头运动练习。', works: 19 },
    neko: { id: 'neko', name: 'NekoLab', handle: 'nekolab', hue: 162, followers: '5.2k', following: '40', joined: '2020 年 2 月', online: '1 小时前在线', bio: '水下、体积光、焦散。', works: 63 },
    hinata: { id: 'hinata', role: 'officer', name: 'Hinata_MMD', handle: 'hinata_mmd', hue: 44, followers: '620', following: '301', joined: '2022 年 9 月', online: '在线', bio: '', works: 7 },
    yuki: { id: 'yuki', role: 'admin', name: 'Yuki3D', handle: 'yuki3d', hue: 188, followers: '410', following: '95', joined: '2023 年 2 月', online: '昨天在线', bio: '', works: 12 },
    tsuki: { id: 'tsuki', role: 'moderator', name: 'TsukiMotion', handle: 'tsukimotion', hue: 256, followers: '2.3k', following: '64', joined: '2021 年 7 月', online: '6 小时前在线', bio: '', works: 30 },
    hoshi: { id: 'hoshi', role: 'restricted', name: 'Hoshino_Render', handle: 'hoshino', hue: 8, followers: '1.7k', following: '12', joined: '2020 年 5 月', online: '2 天前在线', bio: '', works: 25 },
    lumen: { id: 'lumen', name: 'LumenBox', handle: 'lumenbox', hue: 120, followers: '4.4k', following: '18', joined: '2019 年 4 月', online: '在线', bio: '', works: 48 },
    kaede: { id: 'kaede', premium: true, name: 'Kaede_Dance', handle: 'kaede', hue: 350, followers: '9.8k', following: '150', joined: '2021 年 12 月', online: '1 周前在线', bio: '', works: 72 },
    me: { id: 'me', name: 'AoiFan', handle: 'aoifan', hue: 232, followers: '12', following: '128', joined: '2022 年 4 月', online: '在线', bio: '喜欢雪景和夜景舞台。', works: 3 },
  };

  // 用户的 role（admin、officer、moderator、janitor 是身份，limited、restricted 是账号状态，其他值原样显示）和 premium（会员），
  // 对应接口的 user.role / user.premium；没写的是普通用户
  // art: [光束色相, 天空色相, 底色色相]，用来合成舞台灯光风格的封面
  const videoRows = [
    ['v1', '【MMD】ヒバナ · 4K 60fps 舞台灯光版', 'kuro', '1.8k', '3 小时前', '04:18', [330, 210, 250]],
    ['v2', '【原神MMD】神里绫华 · 千本桜 雪夜版', 'aoi', '942', '5 小时前', '03:39', [200, 205, 220]],
    ['v7', '霓虹反射布光研究 #14 · 夜景舞台', 'aoi', '520', '4 小时前', '03:21', [300, 280, 265]],
    ['v3', 'Blender 角色布料解算 · 雨夜街景长镜头', 'mina', '3.2k', '昨天', '06:12', [40, 220, 215]],
    ['v4', '【崩铁MMD】花火 · ラビットホール', 'sora', '615', '昨天', '02:54', [350, 330, 300]],
    ['v5', '双人舞台镜头衔接 · 恋爱サーキュレーション', 'riku', '480', '2 天前', '05:06', [50, 20, 350]],
    ['v6', '水下体积光与焦散测试 · 初音ミク', 'neko', '2.1k', '2 天前', '01:47', [175, 190, 200]],
    ['v8', '【MMD】夕焼けステージ 一镜到底', 'kuro', '5.6k', '2 天前', '07:40', [28, 15, 280]],
    ['v13', '【蔚蓝档案MMD】アロナ · 晴天ステージ', 'tsuki', '1.1k', '3 天前', '03:12', [195, 210, 230]],
    ['v14', 'Blender 毛发模拟 · 风中长发测试', 'mina', '860', '3 天前', '02:08', [90, 150, 170]],
    ['v9', '【MMD】ロキ 三人舞台 光追版', 'kuro', '2.7k', '4 天前', '05:58', [0, 260, 245]],
    ['v15', '【MMD】シャルル · 逆光剪影', 'hoshi', '1.4k', '4 天前', '04:44', [20, 200, 210]],
    ['v16', '【原神MMD】甘雨 · 月下独舞', 'lumen', '2.9k', '5 天前', '05:21', [210, 230, 240]],
    ['v17', '【初音ミク】Tell Your World · 体积雾', 'neko', '760', '5 天前', '04:02', [170, 180, 190]],
    ['v18', '镜头运动练习 · 环绕跟拍 30 秒', 'riku', '312', '6 天前', '00:32', [45, 35, 25]],
    ['v19', '【崩铁MMD】流萤 · 星空舞台', 'kaede', '4.4k', '1 周前', '03:48', [140, 240, 255]],
    ['v20', '【MMD】KING · 霓虹走廊', 'sora', '2.2k', '1 周前', '02:39', [310, 190, 270]],
    ['v21', '卡通渲染描边测试 · Toon Shader v3', 'hoshi', '198', '1 周前', '01:15', [60, 300, 230]],
    ['v22', '【MMD】极乐净土 · 灯笼祭', 'kaede', '6.1k', '2 周前', '03:59', [15, 350, 330]],
    ['v23', '【MMD】ヴァンパイア · 红月', 'tsuki', '1.9k', '2 周前', '03:26', [355, 340, 320]],
    ['v24', '雨天路面反射 · Eevee 实时渲染', 'mina', '640', '2 周前', '02:47', [200, 215, 225]],
    ['v10', '【MMD】千本桜 雪夜舞台 重制', 'kuro', '3.3k', '11 月 28 日', '03:52', [205, 220, 235]],
    ['v11', '【MMD】水中ステージ 试做', 'neko', '1.0k', '11 月 20 日', '02:31', [180, 200, 215]],
    ['v12', '夜景舞台布光测试 #9', 'aoi', '402', '11 月 16 日', '02:12', [260, 240, 250]],
  ];

  // 视频文件的像素宽高，对应接口的 file.width / file.height（列表接口里就有）。没列出的都是 1920×1080
  const PORTRAIT_FILES = { v16: [1080, 1920], v19: [2160, 3840] };
  const videos = {};
  for (const [id, title, author, likes, time, duration, art] of videoRows) {
    const [width, height] = PORTRAIT_FILES[id] || [1920, 1080];
    videos[id] = { id, title, author, likes, time, duration, art, width, height, views: '12.1k', quality: 'Source 1080p' };
  }
  // 导入的本地文件：站上的原视频已删除，取不到作者，在「已下载」里归入「未知作者」，可以手动关联
  for (const [id, title, duration, art] of [
    ['l1', '雪夜布光 #3', '03:05', [215, 225, 240]],
    ['l2', '夜景舞台 #11', '02:48', [265, 245, 255]],
    ['l3', '布料解算 B 版', '04:10', [35, 215, 220]],
  ]) {
    videos[id] = { id, title, author: null, likes: '0', time: '站上已删除', duration, art, width: 1920, height: 1080, views: '—', quality: 'Source', deleted: true };
  }
  videos.v2.fullTitle = '【原神MMD】神里绫华 · 千本桜 雪夜版 · 60fps 实机渲染';
  videos.v2.views = '24.6k';
  videos.v2.seen = 0.33;
  videos.v4.private = true;
  videos.v8.seen = 0.68;
  videos.v1.views = '31.2k';
  // 简介正文（接口的 body）。网址显示时会缩短成可点的链接；没写简介的视频不显示这一块
  videos.v2.description = '用 Ray-MMD 1.5.2 做的雪夜舞台，天空盒和雪花粒子是自己调的。动作配布见下方链接，模型使用规约请看原作者页面。\n动作：https://bowlroll.net/file/312458\n模型：神里绫华（官方配布），使用前请阅读规约。\n喜欢的话点个赞，评论区说说下次想看谁跳。';
  videos.v1.description = '4K 60fps 舞台灯光版，换了新的体积光和镜头。\n音乐：ヒバナ / DECO*27\n上一版：https://www.iwara.tv/video/k3hibana2024';
  videos.v4.description = '只截了副歌部分。';
  videos.v16.description = '竖屏版本，手机上全屏看效果最好。\n设定图：https://www.pixiv.net/artworks/112233445\n横屏版下周发。';
  videos.v2.tags = ['genshin', 'ayaka', 'mmd', 'senbonzakura', 'fps60'];

  const tags = {
    genshin: { id: 'genshin_impact', zh: '原神', en: 'Genshin Impact' },
    ayaka: { id: 'kamisato_ayaka', zh: '神里绫华', en: 'Kamisato Ayaka' },
    mmd: { id: 'mmd', zh: 'MMD', en: 'MMD' },
    senbonzakura: { id: 'senbonzakura', zh: '千本桜', en: 'Senbonzakura', alias: '千本樱' },
    fps60: { id: '60fps', zh: '60fps', en: '60fps' },
    hsr: { id: 'honkai_star_rail', zh: '崩坏：星穹铁道', en: 'Honkai: Star Rail' },
    ba: { id: 'blue_archive', zh: '蔚蓝档案', en: 'Blue Archive' },
    miku: { id: 'hatsune_miku', zh: '初音未来', en: 'Hatsune Miku' },
    blender: { id: 'blender', zh: 'Blender', en: 'Blender' },
    dance: { id: 'dance', zh: '舞蹈', en: 'Dance' },
    sparkle: { id: 'sparkle_(honkai)', zh: '花火', en: 'Sparkle' },
    ganyu: { id: 'ganyu', zh: '甘雨', en: 'Ganyu' },
  };

  const imageRows = [
    ['i1', '雪夜舞台设定图 · 神里绫华 新衣装', 'aoi', '1.2k', '12 月 13 日', 5, 0.75, [200, 210, 230]],
    ['i2', '霓虹街景概念稿', 'kuro', '860', '12 月 12 日', 3, 1.33, [300, 260, 250]],
    ['i3', '花火 · 角色立绘练习', 'sora', '2.4k', '12 月 12 日', 1, 0.66, [340, 320, 290]],
    ['i4', '水下光束 · 场景草图', 'neko', '540', '12 月 11 日', 4, 1, [180, 195, 210]],
    ['i5', '布料材质对比表', 'mina', '320', '12 月 10 日', 2, 0.8, [40, 30, 220]],
    ['i6', '晴天舞台 · 背景美术', 'tsuki', '1.6k', '12 月 9 日', 6, 1.5, [200, 190, 215]],
    ['i7', '流萤 · 星空插画', 'kaede', '3.1k', '12 月 8 日', 1, 0.62, [150, 245, 255]],
    ['i8', '夜樱 · 灯笼祭', 'kaede', '2.0k', '12 月 6 日', 3, 0.75, [10, 345, 320]],
    ['i9', '机甲概念设定', 'hoshi', '980', '12 月 5 日', 8, 1.25, [25, 210, 220]],
    ['i10', 'Toon Shader 描边对比', 'hoshi', '210', '12 月 3 日', 2, 1.6, [60, 290, 240]],
    ['i11', '月下甘雨', 'lumen', '2.7k', '12 月 1 日', 1, 0.7, [215, 230, 245]],
    ['i12', '舞台灯光布置平面图', 'riku', '150', '11 月 29 日', 1, 1, [45, 30, 240]],
  ];
  const images = {};
  for (const [id, title, author, likes, time, count, ratio, art] of imageRows) {
    images[id] = { id, title, author, likes, time, count, ratio, art, views: '8.4k' };
  }
  images.i7.description = '流萤在星空下抬头的一瞬间。先用 Blender 摆了一版光位，再导出到 PS 里重画。\n\n' + Array.from({ length: 9 }, (_, i) => `过程记录 ${i + 1}：调整了这一层的明暗和颜色，远处的星点压暗一档，让人物的轮廓更清楚。`).join('\n\n');
  images.i1.description = '雪夜舞台用的新衣装设定，共 5 张：正面、背面、细节、配色和舞台布光示意。衣装模型会和视频一起配布，请勿二次配布。';

  const comments = {
    v2: [
      { id: 'c1', user: 'hinata', time: '2 小时前', text: '雪夜的布光好绝，镜头推进到副歌那一下太舒服了。请问用的是哪个版本的 Ray-MMD？', open: true, replies: [
        { id: 'c1r1', user: 'aoi', time: '1 小时前', text: '1.5.2，天空盒换成了自己调的夜景。' },
        { id: 'c1r2', user: 'yuki', time: '40 分钟前', text: '收到，回去试试！' },
      ] },
      { id: 'c2', user: 'sora', time: '3 小时前', text: '第 01:12 的转身有点穿模，不过整体很棒。', replies: [
        { id: 'c2r1', user: 'aoi', time: '2 小时前', text: '确实，裙摆的碰撞体没调好，下一版修。' },
        { id: 'c2r2', user: 'riku', time: '2 小时前', text: '这个角度看不太出来，问题不大。' },
        { id: 'c2r3', user: 'sora', time: '1 小时前', text: '期待修正版！' },
        { id: 'c2r4', user: 'neko', time: '50 分钟前', text: '可以试试把物理的步进调高一点。' },
        { id: 'c2r5', user: 'aoi', time: '30 分钟前', text: '好主意，谢谢。' },
      ] },
      { id: 'c3', user: 'neko', time: '5 小时前', text: '水面那段可以分享一下材质节点吗？', replies: [] },
      { id: 'c4', user: 'riku', time: '6 小时前', text: '做了一张同场景的对比截图，左边是默认天空盒。', image: [205, 230], replies: [] },
      { id: 'c5', user: 'me', time: '1 天前', text: '雪花粒子的密度刚刚好，不会抢主体。', replies: [] },
      { id: 'c6', user: 'kaede', time: '1 天前', text: '求动作配布！', replies: [] },
    ],
    'author:kuro': [
      { id: 'a1', user: 'hinata', time: '3 小时前', text: '每周都在等更新，辛苦了！', replies: [] },
      { id: 'a2', user: 'riku', time: '昨天', text: '可以转载到 B 站吗？会注明出处', replies: [
        { id: 'a2r1', user: 'kuro', time: '昨天', text: '可以，注明原链接就好。' },
      ] },
      { id: 'a3', user: 'yuki', time: '12 月 10 日', text: '灯光预设什么时候整理？', replies: [] },
    ],
  };

  const notifications = [
    { id: 'n1', user: 'aoi', kind: 'reply', time: '10 分钟前', quote: '下一版会修掉，谢谢指出！', video: 'v2', unread: true },
    { id: 'n2', user: 'hinata', kind: 'videoComment', time: '2 小时前', quote: '镜头推进到副歌那一下太舒服了', video: 'v1', unread: true },
    { id: 'n3', user: 'riku', kind: 'profile', time: '昨天', quote: '可以转载到 B 站吗？会注明出处', unread: false },
    { id: 'n4', user: 'neko', kind: 'reply', time: '12 月 10 日', quote: '材质节点我整理好再发', video: 'v6', unread: false },
  ];

  const conversations = [
    { id: 'cv1', user: 'aoi', last: '好的，模型配布链接发你了', time: '22:10', unread: true },
    { id: 'cv2', user: 'sora', last: '收到，我这周末先出一版布光给你看。', time: '10:02', unread: false },
    { id: 'cv3', user: 'riku', last: '收到，感谢！', time: '12 月 11 日', unread: false },
    { id: 'cv4', user: 'hinata', last: '[图片]', time: '12 月 9 日', unread: false },
  ];

  const messages = {
    cv2: [
      { day: '12 月 13 日' },
      { user: 'sora', text: '你好！看了你的雪夜布光，下周要不要一起做个合作作品？', time: '21:02' },
      { user: 'sora', text: '我负责动作，你负责布光和镜头。', time: '21:03' },
      { user: 'me', text: '好啊！我最近在研究水面倒影，正好可以放进去。曲子你有想法吗？', time: '21:40' },
      { day: '今天' },
      { user: 'sora', text: '想用千本桜，节奏比较好剪。', time: '09:15' },
      { user: 'sora', text: '模型我先发你测试用的版本。', time: '09:16' },
      { user: 'me', text: '收到，我这周末先出一版布光给你看。', time: '10:02' },
    ],
    cv1: [
      { day: '今天' },
      { user: 'me', text: '雪夜那个天空盒可以分享吗？', time: '21:50' },
      { user: 'aoi', text: '可以，我打包一下。', time: '22:05' },
      { user: 'aoi', text: '好的，模型配布链接发你了', time: '22:10' },
    ],
    cv3: [{ day: '12 月 11 日' }, { user: 'me', text: '镜头脚本已经发到邮箱了。', time: '20:31' }, { user: 'riku', text: '收到，感谢！', time: '20:45' }],
    cv4: [{ day: '12 月 9 日' }, { user: 'hinata', text: '[图片]', time: '18:12' }],
  };

  const playlists = [
    { id: 'p1', name: 'MMD 收藏', count: 42, art: [330, 210, 250], items: ['v1', 'v8', 'v9', 'v22', 'v20', 'v23', 'v10'] },
    { id: 'p2', name: '布光参考', count: 18, art: [200, 205, 220], items: ['v2', 'v7', 'v12', 'v17', 'v6'] },
    { id: 'p3', name: '舞蹈动作', count: 27, art: [350, 330, 300], items: ['v4', 'v5', 'v19', 'v13'] },
    { id: 'p4', name: '稍后再看', count: 9, art: [40, 220, 215], items: ['v3', 'v14', 'v24'] },
    { id: 'p5', name: '雪景合集', count: 12, art: [205, 220, 235], items: ['v2', 'v10', 'v16'] },
    { id: 'p6', name: '镜头参考', count: 6, art: [45, 35, 25], items: ['v18', 'v5', 'v3'] },
  ];

  const downloaded = [
    { video: 'v1', quality: 'Source', size: 1.2, date: '12 月 13 日', order: 16 },
    { video: 'v8', quality: '1080', size: 0.64, date: '12 月 12 日', order: 15 },
    { video: 'v3', quality: 'Source', size: 2.1, date: '12 月 10 日', order: 14 },
    { video: 'v6', quality: '540', size: 0.18, date: '12 月 8 日', order: 13 },
    { video: 'v2', quality: 'Source', size: 0.98, date: '12 月 6 日', order: 12 },
    { video: 'v9', quality: 'Source', size: 1.6, date: '12 月 5 日', order: 11 },
    { video: 'v16', quality: '1080', size: 0.82, date: '12 月 3 日', order: 10 },
    { video: 'v19', quality: 'Source', size: 1.1, date: '12 月 1 日', order: 9 },
    { video: 'v13', quality: '540', size: 0.26, date: '11 月 30 日', order: 8 },
    { video: 'v22', quality: 'Source', size: 0.94, date: '11 月 28 日', order: 7 },
    { video: 'v15', quality: '1080', size: 0.71, date: '11 月 26 日', order: 6 },
    { video: 'v17', quality: '360', size: 0.09, date: '11 月 24 日', order: 5 },
    { video: 'v24', quality: 'Source', size: 0.66, date: '11 月 20 日', order: 4 },
    { video: 'v5', quality: '1080', size: 0.58, date: '11 月 18 日', order: 3 },
    { video: 'l1', quality: 'Source', size: 0.74, date: '11 月 15 日', order: 2 },
    { video: 'l2', quality: 'Source', size: 0.61, date: '11 月 15 日', order: 1 },
    { video: 'l3', quality: '540', size: 0.22, date: '11 月 15 日', order: 0 },
  ];

  const tasks = [
    { id: 't1', video: 'v4', state: 'downloading', progress: 0.38, speed: 2.4, quality: 'Source', size: '1.1 GB' },
    { id: 't2', video: 'v5', state: 'downloading', progress: 0.62, speed: 1.7, quality: '1080', size: '820 MB' },
    { id: 't3', video: 'v10', state: 'queued', progress: 0, speed: 0, quality: 'Source', size: '1.4 GB' },
    { id: 't4', video: 'v11', state: 'retry', progress: 0.21, speed: 0, quality: 'Source', size: '760 MB', attempt: 1 },
    { id: 't5', video: 'v12', state: 'failed', progress: 0.47, speed: 0, quality: '540', size: '210 MB', reason: '网络连接中断' },
  ];

  const history = [
    { group: '今天', video: 'v2', watched: '03:39', done: true, at: '22:43', progress: 1 },
    { group: '今天', video: 'v4', watched: '01:20', at: '20:15', progress: 0.46 },
    { group: '今天', video: 'v1', watched: '02:10', at: '19:02', progress: 0.5 },
    { group: '昨天', video: 'v6', watched: '01:47', done: true, at: '昨天 23:05', progress: 1 },
    { group: '昨天', video: 'v8', watched: '05:12', at: '昨天 22:30', progress: 0.68 },
    { group: '更早', video: 'v19', watched: '00:40', at: '12 月 11 日', progress: 0.17 },
    { group: '更早', video: 'v3', watched: '06:12', done: true, at: '12 月 10 日', progress: 1 },
    { group: '更早', video: 'v16', watched: '03:01', at: '12 月 8 日', progress: 0.56 },
  ];

  const favorites = { videos: ['v8', 'v1', 'v19', 'v22', 'v6', 'v2', 'v16', 'v3', 'v9', 'v13'], images: ['i1', 'i7', 'i3', 'i8', 'i11', 'i6'] };

  const following = ['kuro', 'aoi', 'mina', 'riku', 'neko', 'sora', 'kaede', 'lumen'];
  const followers = ['hinata', 'yuki', 'riku', 'tsuki', 'hoshi'];
  const friends = ['aoi', 'sora', 'riku', 'neko', 'hinata', 'yuki'];
  // 好友请求：收到的（别人发给我）和发出的（我发给别人、对方还没同意）
  const friendRequests = ['tsuki', 'kaede'];
  const friendRequestsSent = ['mina'];
  const blocklist = ['hoshi', 'lumen'];
  // 「服务器」上已经有、本机还没拿到的新数据：接口没有长连接，刷新时才取到（AW.fetchNew，每次各取一条）
  const incoming = {
    notifications: [
      { id: 'n5', user: 'kaede', kind: 'videoComment', quote: '求动作配布！副歌那段转身太帅了', video: 'v1' },
      { id: 'n6', user: 'sora', kind: 'reply', quote: '水面反射我用的是屏幕空间的', video: 'v2' },
    ],
    messages: [
      { conversation: 'cv2', user: 'sora', text: '布光我看到了，副歌那段能再暗一点吗？' },
      { conversation: 'cv1', user: 'aoi', text: '对了，天空盒要配 Ray-MMD 1.5.2 用。' },
      { conversation: 'cv2', user: 'sora', text: '副歌改完我再发你一版。' },
    ],
    friendRequests: ['kuro'],
  };

  const importResults = (() => {
    const ready = [
      ['Iwara - 千本桜 雪夜舞台 重制 [k3J9xQ] [Source].mp4', '千本桜 雪夜舞台 重制', 'k3J9xQ', 'Source', '当前命名'],
      ['Iwara - 水中ステージ 试做 [pL0aZ2] [540].mp4', '水中ステージ 试做', 'pL0aZ2', '540', '当前命名'],
      ['RikuMotion - 恋爱サーキュレーション [mN7bVc].mkv', '恋爱サーキュレーション', 'mN7bVc', '按分辨率推断', '自定义 1'],
      ['花火 ラビットホール [Qe5tYu] [Source].mp4', '花火 ラビットホール', 'Qe5tYu', 'Source', '官网默认'],
    ];
    const extraTitles = ['夕焼けステージ 一镜到底', 'ロキ 三人舞台 光追版', '晴天ステージ', '风中长发测试', '逆光剪影', '月下独舞', 'Tell Your World 体积雾', '环绕跟拍 30 秒', '星空舞台', '霓虹走廊', 'Toon Shader v3', '灯笼祭', '红月', '雨天路面反射', '雪夜布光 #3', '雪夜布光 #4', '夜景舞台 #10', '夜景舞台 #11', '布料解算 B 版', '水面倒影测试', '双人舞台 #2', '花火 竖屏版', '甘雨 雪景', '镜头练习 #7', '焦散测试 #5', '舞台烟雾', '体积光 #2', '蓝色舞台', '红色舞台', '流萤 慢动作', '极乐净土 横版', '千本桜 竖版'];
    const letters = 'aBcDeFgHiJkLmNoPqRsTuVwXyZ0123456789';
    const idFor = (i) => Array.from({ length: 6 }, (_, j) => letters[(i * 7 + j * 13) % letters.length]).join('');
    const qualities = ['Source', '540', '360', 'Source'];
    extraTitles.forEach((title, i) => {
      const id = idFor(i + 3);
      const quality = qualities[i % 4];
      ready.push([`Iwara - ${title} [${id}] [${quality}].mp4`, title, id, quality, i % 5 === 4 ? '官网默认' : '当前命名']);
    });
    const exists = [
      ['Iwara - ヒバナ 4K 60fps 舞台灯光版 [aB3xQ1] [Source].mp4', 'ヒバナ 4K 60fps 舞台灯光版', 'aB3xQ1', 'Source', '当前命名'],
      ['Iwara - 夕焼けステージ [cD4yR2] [1080].mp4', '夕焼けステージ', 'cD4yR2', '1080', '当前命名'],
      ['Iwara - 水下体积光与焦散测试 [eF5zS3] [540].mp4', '水下体积光与焦散测试', 'eF5zS3', '540', '当前命名'],
      ['神里绫华 千本桜 雪夜版 [gH6aT4] [Source].mp4', '神里绫华 千本桜 雪夜版', 'gH6aT4', 'Source', '官网默认'],
    ];
    const unmatched = [['屏幕录制 2026-12-01.mp4'], ['新建视频 (1).webm']];
    return { ready: ready.slice(0, 36), exists, unmatched };
  })();

  /** 按种子给出舞台灯光风格的封面背景（CSS background） */
  const art = ([beam, sky, base], variant = 0) => {
    const x = 30 + ((beam * 7 + variant * 23) % 45);
    return [
      `radial-gradient(60% 45% at ${x}% 22%, hsl(${beam} 95% 72% / .85), transparent 70%)`,
      `conic-gradient(from 168deg at ${x}% -8%, transparent 0 8deg, hsl(${beam} 100% 85% / .28) 11deg, transparent 15deg 24deg, hsl(${sky} 100% 85% / .2) 28deg, transparent 33deg)`,
      `radial-gradient(80% 30% at 50% 100%, hsl(${sky} 80% 60% / .55), transparent 70%)`,
      `linear-gradient(172deg, hsl(${sky} 55% 32%), hsl(${base} 60% 9%))`,
    ].join(',');
  };

  AW.D = { users, videos, tags, images, comments, notifications, conversations, messages, playlists, downloaded, tasks, history, favorites, following, followers, friends, friendRequests, friendRequestsSent, blocklist, incoming, importResults, art };
})();
