package me.rerere.awara.ui.component.iwara

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import java.io.IOException
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.ui.component.awara.AwaraSnackbarHost
import me.rerere.awara.ui.component.awara.OverlayTestScreen
import me.rerere.awara.ui.component.awara.rememberAwaraSnackbarState
import me.rerere.awara.ui.component.awara.runOverlayCompose
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.ui.page.video.VIDEO_ID
import me.rerere.awara.ui.page.video.VideoEventMessages
import me.rerere.awara.ui.page.video.VideoPageTestBase
import me.rerere.awara.ui.page.video.VideoVM
import me.rerere.awara.ui.page.video.layout.VideoPagePhoneLayout
import me.rerere.awara.ui.page.video.layout.rememberVideoPageState
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    qualifiers = "zh-rCN-w400dp-h860dp-xhdpi",
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class SaveToPlaylistSheetTest : VideoPageTestBase() {

    @After fun resetSettings() = DefaultSettingsMmkv.ints.clear()

    private fun onVideoPage(vm: VideoVM = viewModel(), check: (OverlayTestScreen) -> Unit) {
        vm.settled()
        runOverlayCompose(
            content = {
                Themed {
                    VideoPagePhoneLayout(
                        vm,
                        rememberVideoPageState(),
                        PlayerState.VideoSize.UNKNOWN,
                    ) {}
                    VideoEventMessages(vm.events)
                }
            }
        ) { screen ->
            screen.settle()
            check(screen)
        }
    }

    private fun OverlayTestScreen.openPlaylistSheet() {
        val button = requireNotNull(findContentDescription("播单")) { "没有播单按钮" }
        button.config[SemanticsActions.OnClick].action?.invoke()
        settle()
    }

    private fun OverlayTestScreen.playlistButtonState() =
        requireNotNull(findContentDescription("播单")).config.getOrNull(
            SemanticsProperties.StateDescription
        )

    private fun OverlayTestScreen.toggleStateOf(title: String): ToggleableState? =
        allNodes()
            .firstOrNull { node ->
                SemanticsProperties.ToggleableState in node.config &&
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == title } == true
            }
            ?.config
            ?.getOrNull(SemanticsProperties.ToggleableState)

    @Test
    fun draftChangesDoNotSubmitOnDismissAndOnlyChangedPlaylistsSubmitOnDone() {
        logIn()
        playlists =
            listOf(
                Playlist("p1", 12, "稍后再看", null, added = true),
                Playlist("p2", 4, "精选 MMD", null, added = false),
                Playlist("p3", 9, "收藏合集", null, added = false),
            )
        onVideoPage { screen ->
            assertEquals("已加入播单", screen.playlistButtonState())
            screen.openPlaylistSheet()
            assertNotNull(screen.findText("保存到播单"))
            assertNotNull(screen.findUnmergedText("共 12 个视频"))
            assertNotNull(screen.findText("已加入 1 个播单"))
            assertEquals(ToggleableState.On, screen.toggleStateOf("稍后再看"))
            assertEquals(ToggleableState.Off, screen.toggleStateOf("精选 MMD"))

            // 勾选和取消勾选只改草稿并发出开/关震动，不立即发请求
            screen.clickText("精选 MMD")
            screen.settle()
            screen.clickText("稍后再看")
            screen.settle()
            assertEquals(
                listOf(HapticFeedbackType.ToggleOn, HapticFeedbackType.ToggleOff),
                haptics.vibrations,
            )
            assertEquals("草稿不提前发请求", emptyList<String>(), playlistMutations)
            assertNotNull(screen.findText("已加入 1 个播单"))

            // 直接按返回关掉不算
            screen.pressBack()
            screen.settle()
            assertNull(screen.findText("保存到播单"))
            assertEquals(emptyList<String>(), playlistMutations)
            assertEquals("已加入播单", screen.playlistButtonState())

            // 重新打开应按服务器归属重新勾好
            screen.openPlaylistSheet()
            assertEquals(ToggleableState.On, screen.toggleStateOf("稍后再看"))
            assertEquals(ToggleableState.Off, screen.toggleStateOf("精选 MMD"))

            // 只新勾「精选 MMD」并点「完成」：仅提交 p2，不重复提交未变的 p1 和 p3
            screen.clickText("精选 MMD")
            screen.settle()
            assertNotNull(screen.findText("已加入 2 个播单"))
            screen.clickText("完成")
            screen.settle()
            assertEquals(listOf("add:p2"), playlistMutations)
            assertNull("保存成功后抽屉收起", screen.findText("保存到播单"))
            assertNotNull("外部页面提示加入个数", screen.findText("已加入 2 个播单"))
            assertEquals("已加入播单", screen.playlistButtonState())

            // 全部取消后点「完成」：按钮恢复未加入，并提示未加入播单
            playlistMutations.clear()
            screen.openPlaylistSheet()
            screen.clickText("稍后再看")
            screen.clickText("精选 MMD")
            screen.settle()
            assertNotNull(screen.findText("已加入 0 个播单"))
            screen.clickText("完成")
            screen.settle()
            assertEquals(listOf("remove:p1", "remove:p2"), playlistMutations)
            assertEquals("未加入播单", screen.playlistButtonState())
            assertNotNull(screen.findText("未加入播单"))
        }
    }

    @Test
    fun partialFailureReportsFailedNamesKeepsSucceededAndRetriesOnlyFailed() {
        logIn()
        playlists =
            listOf(
                Playlist("p1", 3, "动作参考", null, added = false),
                Playlist("p2", 5, "高清收藏", null, added = false),
                Playlist("p3", 8, "旧播单", null, added = true),
            )
        failingPlaylistIds += "p2"
        onVideoPage { screen ->
            screen.openPlaylistSheet()
            screen.clickText("动作参考")
            screen.clickText("高清收藏")
            screen.settle()
            screen.clickText("完成")
            screen.settle()

            // p1 成功已立刻生效，p2 失败：抽屉保留打开并指出「高清收藏」失败
            assertNotNull("部分失败时抽屉不关闭", screen.findText("保存到播单"))
            assertNotNull(screen.findText("以下播单保存失败：高清收藏"))
            assertEquals(listOf("add:p1", "add:p2"), playlistMutations)
            assertEquals(true, playlists.first { it.id == "p1" }.added)
            assertEquals(false, playlists.first { it.id == "p2" }.added)

            // 恢复网络后点重试：只重发 p2，不再重发已成功的 p1
            playlistMutations.clear()
            failingPlaylistIds.clear()
            screen.clickText("重试")
            screen.settle()
            assertEquals(listOf("add:p2"), playlistMutations)
            assertNull("全部成功后关闭抽屉", screen.findText("保存到播单"))
            assertNotNull(screen.findText("已加入 3 个播单"))
        }
    }

    @Test
    fun searchFiltersPlaylistsAndCreateDialogSupportsAutoAddAndPreventsDuplicates() {
        logIn()
        playlists =
            listOf(
                Playlist("p1", 2, "原神舞蹈", null, added = false),
                Playlist("p2", 7, "音乐演出", null, added = false),
            )
        onVideoPage { screen ->
            screen.openPlaylistSheet()
            screen.setInputText("舞蹈")
            assertNotNull(screen.findText("原神舞蹈"))
            assertNull(screen.findText("音乐演出"))

            // 无匹配时可直接按搜索词新建
            screen.setInputText("4K 收藏")
            assertNotNull(screen.findText("未找到匹配的播单"))
            screen.clickText("新建“4K 收藏”")
            screen.settle()
            assertNotNull(screen.findText("新建播单"))
            assertEquals(ToggleableState.On, screen.toggleStateOf("创建后立即加入当前视频"))

            // 请求在途时重复点击「创建」，只建出一个播单
            held += "createPlaylist"
            screen.clickText("创建")
            screen.frames(2)
            assertEquals(listOf("createPlaylist"), calls.filter { it == "createPlaylist" })
            val createButton = requireNotNull(screen.findText("创建"))
            assertTrue("创建中禁用按钮防重复", SemanticsProperties.Disabled in createButton.config)
            answer(
                "createPlaylist",
                Playlist("pl_new", 0, "4K 收藏", null, added = false),
            )
            screen.settle()

            assertNull("创建成功后关闭弹窗", screen.findText("新建播单"))
            assertNotNull(screen.findText("已创建“4K 收藏”并加入当前视频"))
            assertNotNull("置顶展示新播单", screen.findText("4K 收藏"))
            assertEquals(ToggleableState.On, screen.toggleStateOf("4K 收藏"))
            assertEquals("详情页播单按钮立即同步高亮", "已加入播单", screen.playlistButtonState())
        }
    }

    @Test
    fun emptyLoadingAndErrorStatesWorkAndSheetWorksStandaloneByVideoId() {
        // 独立按 videoId 使用 SaveToPlaylistSheet（不依赖 VideoVM）
        val vm = viewModel()
        var visible by mutableStateOf(true)
        var savedCount = 0
        held += "getLightPlaylists"
        runOverlayCompose(
            content = {
                Themed {
                    val snackbar = rememberAwaraSnackbarState()
                    SaveToPlaylistSheet(
                        visible = visible,
                        videoId = VIDEO_ID,
                        snackbar = snackbar,
                        onPlaylistsChanged = { list -> savedCount = list.count { it.added == true } },
                        onDismissRequest = { visible = false },
                        mediaRepo = vm.mediaRepo,
                    )
                    AwaraSnackbarHost(snackbar)
                }
            }
        ) { screen ->
            // 1. 加载中：没有底栏完成按钮和新建按钮
            assertNotNull(screen.findText("保存到播单"))
            assertNull(screen.findText("完成"))
            assertNull(screen.findText("新建"))

            // 2. 加载失败后可重试
            answer("getLightPlaylists", emptyList<Playlist>(), failure = java.io.IOException("网络断开"))
            screen.settle()
            assertNotNull(screen.findText("加载失败"))
            assertNotNull(screen.findText("网络断开"))

            // 3. 重试返回空列表：提示新建
            playlists = emptyList()
            screen.clickText("重试")
            screen.settle()
            assertNotNull(screen.findText("还没有播单"))
            assertNotNull(screen.findText("新建播单"))

            // 4. 在空状态新建播单（取消勾「创建后立即加入当前视频」）
            screen.clickText("新建播单")
            screen.settle()
            screen.setInputText("我的新播单")
            screen.clickText("创建后立即加入当前视频")
            screen.settle()
            screen.clickText("创建")
            screen.settle()
            assertNotNull(screen.findText("已创建播单“我的新播单”"))
            assertEquals(ToggleableState.Off, screen.toggleStateOf("我的新播单"))
            assertEquals(0, savedCount)
        }
    }

    @Test
    fun keyboardDoesNotCoverSearchBarOrCreateDialogFieldsAndButtons() {
        logIn()
        playlists = List(12) { Playlist("p$it", it + 1, "播单 $it", null, added = it == 0) }
        onVideoPage { screen ->
            screen.openPlaylistSheet()
            screen.focusInput("搜索播单")
            val imeHeightPx = 600
            screen.showKeyboard(visible = true, heightPx = imeHeightPx)
            val imeTop = (screen.screenHeightPx - imeHeightPx).toFloat()

            val searchBounds = requireNotNull(screen.findText("搜索播单")).boundsInRoot
            val doneBounds = requireNotNull(screen.findText("完成")).boundsInRoot
            assertTrue("搜索框底部(${searchBounds.bottom})应在键盘上方($imeTop)", searchBounds.bottom <= imeTop)
            assertTrue("完成按钮底部(${doneBounds.bottom})应在键盘上方($imeTop)", doneBounds.bottom <= imeTop)

            // 打开新建播单弹窗并弹出软键盘：输入框、复选框与「创建」按钮都在键盘上方
            screen.clickText("新建")
            screen.settle()
            screen.showKeyboard(visible = true, heightPx = imeHeightPx)
            val inputBounds = requireNotNull(screen.findFocusedInput()).boundsInRoot
            val autoAddBounds = requireNotNull(screen.findText("创建后立即加入当前视频")).boundsInRoot
            val createBounds = requireNotNull(screen.findText("创建")).boundsInRoot
            assertTrue("输入框在键盘上方", inputBounds.bottom <= imeTop)
            assertTrue("复选框在键盘上方", autoAddBounds.bottom <= imeTop)
            assertTrue("创建按钮在键盘上方", createBounds.bottom <= imeTop)
        }
    }

    @Test
    fun dragDownDismissesOnlyAfterListReachesTop() {
        logIn()
        playlists = List(25) { Playlist("p$it", it + 1, "播单项目 $it", null, added = false) }
        onVideoPage { screen ->
            screen.openPlaylistSheet()
            val listTopItem = requireNotNull(screen.findText("播单项目 0")).boundsInRoot
            val cx = listTopItem.center.x

            // 先缓慢往上滚出顶部几项（不靠大惯性冲到底）
            screen.press(cx, 1200f).apply {
                moveTo(cx, 720f, steps = 16, stepMillis = 24)
                hold(60)
                lift()
            }
            screen.settle()
            assertNull("播单 0 已滚出视口", screen.findText("播单项目 0"))

            // 列表未在顶部时大幅往下拖：只把列表滚回顶部，不把抽屉甩关
            screen.press(cx, 500f).apply {
                moveTo(cx, 1450f, steps = 12)
                lift()
            }
            screen.settle()
            assertNotNull("从非顶部往下拖不关闭抽屉", screen.findText("保存到播单"))
            assertNotNull("列表已回到顶部", screen.findText("播单项目 0"))

            // 列表已经在顶部后再往下拖：关闭抽屉
            val topBounds = requireNotNull(screen.findText("播单项目 0")).boundsInRoot
            screen.press(cx, topBounds.center.y).apply {
                moveTo(cx, 1650f, steps = 12)
                lift()
            }
            screen.settle()
            assertNull("列表到顶后再往下拖应关闭抽屉", screen.findText("保存到播单"))
            assertFalse(screen.activeDialogCount() > 0)
        }
    }

    @Test
    fun partialFailureThenUncheckFailedStillAnnouncesCommittedCountAndBannerAllowsDrag() {
        logIn()
        playlists =
            listOf(
                Playlist("p1", 3, "动作参考", null, added = false),
                Playlist("p2", 5, "高清收藏", null, added = false),
            )
        failingPlaylistIds += "p2"
        onVideoPage { screen ->
            screen.openPlaylistSheet()
            screen.clickText("动作参考")
            screen.clickText("高清收藏")
            screen.settle()
            screen.clickText("完成")
            screen.settle()

            assertNotNull(screen.findText("以下播单保存失败：高清收藏"))
            // 横屏矮视口叠加失败横幅与软键盘时，搜索框仍在键盘上方且列表不被压成 0dp
            screen.resize(widthPx = 1720, heightPx = 800)
            screen.showKeyboard(visible = true, heightPx = 360)
            val imeTop = (800 - 360).toFloat()
            val searchBounds = requireNotNull(screen.findText("搜索播单")).boundsInRoot
            assertTrue("横屏搜索框在键盘上方", searchBounds.bottom <= imeTop)
            assertNotNull("横屏叠加失败横幅时列表仍可滚动/访问", screen.findText("以下播单保存失败：高清收藏"))
            screen.showKeyboard(visible = false)
            screen.resize(widthPx = 800, heightPx = 1720)

            // 取消勾选失败项再点「完成」：抽屉关闭且因为动作参考已生效，应提示已加入 1 个播单
            playlistMutations.clear()
            screen.clickText("高清收藏")
            screen.settle()
            assertNull("取消失败项后错误横幅消去", screen.findText("以下播单保存失败：高清收藏"))
            screen.clickText("完成")
            screen.settle()
            assertEquals("不再发新请求", emptyList<String>(), playlistMutations)
            assertNull(screen.findText("保存到播单"))
            assertNotNull(screen.findText("已加入 1 个播单"))
        }
    }

    @Test
    fun createPlaylistWithAutoAddFailureShowsNoticeAndLeavesUnchecked() {
        logIn()
        playlists = listOf(Playlist("p1", 1, "默认播单", null, added = false))
        failingPlaylistIds += "pl_created_1"
        onVideoPage { screen ->
            screen.openPlaylistSheet()
            screen.clickText("新建")
            screen.settle()
            screen.setInputText("自动加入失败测试")
            screen.clickText("创建")
            screen.settle()

            assertNull("创建成功但加入失败时关闭新建弹窗", screen.findText("新建播单"))
            assertNotNull(screen.findText("已创建“自动加入失败测试”，但自动加入失败，请手动勾选"))
            assertNotNull(screen.findText("自动加入失败测试"))
            assertEquals(ToggleableState.Off, screen.toggleStateOf("自动加入失败测试"))
        }
    }

    @Test
    @Config(
        sdk = [33],
        qualifiers = "zh-rCN-w360dp-h800dp-xhdpi",
        shadows = [DefaultSettingsMmkv::class],
        instrumentedPackages = [MMKV_PACKAGE],
    )
    fun partialFailureBannerStaysVisibleInLongPlaylistList() {
        logIn()
        playlists =
            List(20) { index ->
                Playlist("p$index", index + 1, "长列表播单 $index", null, added = false)
            }
        failingPlaylistIds += "p0"
        onVideoPage { screen ->
            screen.openPlaylistSheet()
            screen.clickText("长列表播单 0")
            screen.settle()
            screen.clickText("完成")
            screen.settle()

            val banner = requireNotNull(screen.findText("以下播单保存失败：长列表播单 0")) { "缺少失败提示横幅" }
            assertTrue("20 个播单时失败横幅必须滚进视口可见，实际 bounds=${banner.boundsInRoot}", banner.boundsInRoot.height > 0f)
            val retry = requireNotNull(screen.findText("重试")) { "缺少重试按钮" }
            assertTrue("重试按钮必须可见，实际 bounds=${retry.boundsInRoot}", retry.boundsInRoot.height > 0f)
        }
    }

    @Test
    @Config(
        sdk = [33],
        qualifiers = "zh-rCN-w360dp-h800dp-xhdpi",
        shadows = [DefaultSettingsMmkv::class],
        instrumentedPackages = [MMKV_PACKAGE],
    )
    fun newlyCreatedPlaylistStaysVisibleAtTopInLongPlaylistList() {
        logIn()
        playlists =
            List(20) { index ->
                Playlist("p$index", index + 1, "长列表播单 $index", null, added = false)
            }
        onVideoPage { screen ->
            screen.openPlaylistSheet()
            screen.clickText("新建")
            screen.settle()
            screen.setInputText("置顶新播单")
            screen.clickText("创建")
            screen.settle()

            val createdRow = requireNotNull(screen.findText("置顶新播单")) { "找不到新建播单行" }
            assertTrue("20 个播单时新建播单必须滚回顶部可见，实际 bounds=${createdRow.boundsInRoot}", createdRow.boundsInRoot.height > 0f)
        }
    }

    @Test
    fun sheetCanBeDismissedWhileSavingAndAppliesSucceededChanges() {
        logIn()
        playlists = listOf(Playlist("p1", 3, "慢网络播单", null, added = false))
        onVideoPage { screen ->
            screen.openPlaylistSheet()
            screen.clickText("慢网络播单")
            screen.settle()

            held += "addVideoToPlaylist"
            screen.clickText("完成")
            screen.frames(2)

            // 保存请求尚未返回时按返回，抽屉应立即关闭不卡死用户
            screen.pressBack()
            screen.settle()
            assertNull("保存期间按返回应关闭抽屉", screen.findText("保存到播单"))

            // 后台请求随后完成，已成功项照常写回详情页并弹出成功提示
            answer("addVideoToPlaylist", retrofit2.Response.success(Unit))
            screen.settle()
            assertEquals("已加入播单", screen.playlistButtonState())
            assertNotNull(screen.findText("已加入 1 个播单"))
        }
    }

    @Test
    fun dismissingWhileSavingAndScrollingAwayStillCommitsAndShowsSuccessNotice() {
        logIn()
        fillBothTabs()
        playlists = listOf(Playlist("p1", 3, "慢网络播单", null, added = false))
        val vm = viewModel()
        onVideoPage(vm) { screen ->
            screen.openPlaylistSheet()
            screen.clickText("慢网络播单")
            screen.settle()

            held += "addVideoToPlaylist"
            screen.clickText("完成")
            screen.frames(2)

            // 保存尚未返回时按返回关闭抽屉，再往下滑让简介信息行滚出屏幕被回收
            screen.pressBack()
            screen.settle()
            assertNull("抽屉已关闭", screen.findText("保存到播单"))

            val cx = screen.screenWidthPx / 2f
            repeat(4) {
                screen.press(cx, screen.screenHeightPx * 0.85f).apply {
                    moveTo(cx, screen.screenHeightPx * 0.2f, steps = 10)
                    lift()
                }
                screen.settle()
            }
            assertNull("简介信息行已滚出视口被回收", screen.findContentDescription("播单"))

            // 后台请求随后返回：不应因列表项回收被取消，归属与提示均正常落地
            answer("addVideoToPlaylist", retrofit2.Response.success(Unit))
            screen.settle()
            assertTrue(
                "ViewModel 播单归属已更新",
                vm.state.playlist.any { it.id == "p1" && it.added == true },
            )
            assertNotNull("下滑后仍弹出成功提示", screen.findText("已加入 1 个播单"))
        }
    }

    @Test
    fun dismissingWhileSavingAndScrollingAwayStillShowsFailureNotice() {
        logIn()
        fillBothTabs()
        playlists = listOf(Playlist("p1", 3, "失败播单", null, added = false))
        onVideoPage { screen ->
            screen.openPlaylistSheet()
            screen.clickText("失败播单")
            screen.settle()

            held += "addVideoToPlaylist"
            screen.clickText("完成")
            screen.frames(2)

            screen.pressBack()
            screen.settle()

            val cx = screen.screenWidthPx / 2f
            repeat(4) {
                screen.press(cx, screen.screenHeightPx * 0.85f).apply {
                    moveTo(cx, screen.screenHeightPx * 0.2f, steps = 10)
                    lift()
                }
                screen.settle()
            }
            assertNull("简介信息行已滚出视口被回收", screen.findContentDescription("播单"))

            answer("addVideoToPlaylist", Unit, failure = IOException("断网"))
            screen.settle()
            assertNotNull("下滑后仍弹出部分失败提示", screen.findText("以下播单保存失败：失败播单"))
        }
    }

    @Test
    fun externalScopeKeepsSaveAliveAfterSheetLeavesComposition() {
        val vm = viewModel()
        playlists = listOf(Playlist("p1", 2, "外层作用域播单", null, added = false))
        var visible by mutableStateOf(true)
        var mounted by mutableStateOf(true)
        var syncedCount = 0
        runOverlayCompose(
            content = {
                Themed {
                    val snackbar = rememberAwaraSnackbarState()
                    val outerScope = rememberCoroutineScope()
                    if (mounted) {
                        SaveToPlaylistSheet(
                            visible = visible,
                            videoId = VIDEO_ID,
                            initialPlaylists = playlists,
                            snackbar = snackbar,
                            onPlaylistsChanged = { list ->
                                syncedCount = list.count { it.added == true }
                            },
                            onDismissRequest = { visible = false },
                            scope = outerScope,
                            mediaRepo = vm.mediaRepo,
                        )
                    }
                    AwaraSnackbarHost(snackbar)
                }
            }
        ) { screen ->
            screen.settle()
            screen.clickText("外层作用域播单")
            screen.settle()

            held += "addVideoToPlaylist"
            screen.clickText("完成")
            screen.frames(2)

            // 关闭抽屉并强制把 SaveToPlaylistSheet 移出组合树
            visible = false
            mounted = false
            screen.settle()

            answer("addVideoToPlaylist", retrofit2.Response.success(Unit))
            screen.settle()
            assertEquals("离开组合后仍通过外层作用域写回归属", 1, syncedCount)
            assertNotNull("离开组合后仍经外部 snackbar 提示", screen.findText("已加入 1 个播单"))
        }
    }
}
