package me.rerere.awara.ui.page.video

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import java.io.IOException
import java.time.Instant
import me.rerere.awara.data.entity.User
import me.rerere.awara.ui.component.awara.OverlayTestScreen
import me.rerere.awara.ui.component.awara.runOverlayCompose
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.ui.page.video.layout.VideoPagePhoneLayout
import me.rerere.awara.ui.page.video.layout.rememberVideoPageState
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import retrofit2.HttpException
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
class VideoLikesSheetTest : VideoPageTestBase() {

    @After fun resetSettings() = DefaultSettingsMmkv.ints.clear()

    private fun onPage(vm: VideoVM = viewModel(), check: (OverlayTestScreen) -> Unit) {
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

    private fun OverlayTestScreen.openLikesSheet() {
        val link =
            requireNotNull(
                allNodes().firstOrNull { node ->
                    node.config
                        .getOrNull(SemanticsProperties.Text)
                        ?.any { it.text.endsWith("人喜欢") } == true
                }
            ) {
                "没有「N 人喜欢」入口"
            }
        link.config[SemanticsActions.OnClick].action?.invoke()
        settle()
    }

    private fun sampleUser(
        id: String,
        name: String,
        username: String = id,
        role: String = "user",
        premium: Boolean = false,
        following: Boolean = false,
    ) =
        User(
            id = id,
            name = name,
            username = username,
            status = "active",
            role = role,
            followedBy = false,
            following = following,
            friend = false,
            premium = premium,
            seenAt = Instant.EPOCH,
            avatar = null,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
            deletedAt = null,
        )

    private fun OverlayTestScreen.followButtonsInTopSheet() =
        allNodes().filter { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it == "关注" } == true &&
                node.boundsInRoot.top > 0f
        }

    @Test
    fun displaysTotalCountBadgesSelfWithoutFollowAndNavigatesOnRowClick() {
        logIn(id = "me")
        videoLikesUsers =
            listOf(
                sampleUser(id = "me", name = "我自己", username = "my_handle"),
                sampleUser(
                    id = "u_admin",
                    name = "管理员甲",
                    username = "admin_a",
                    role = "admin",
                    premium = true,
                    following = false,
                ),
                sampleUser(
                    id = "u_mod",
                    name = "高级版主乙",
                    username = "officer_b",
                    role = "officer",
                    following = true,
                ),
            )
        onPage { screen ->
            screen.openLikesSheet()
            assertNotNull(screen.findText("谁喜欢了这个视频"))
            assertNotNull("标题旁总数", screen.findText("3"))
            assertNotNull("自己副标题带「我」", screen.findText("@my_handle · 我"))
            assertNotNull(screen.findText("管理员甲"))
            assertNotNull(screen.findText("@admin_a"))
            assertNotNull("管理员身份徽标", screen.findText("管理员"))
            assertNotNull("会员身份徽标", screen.findText("会员"))
            assertNotNull("高级版主身份徽标", screen.findText("高级版主"))

            // 只有一页时不显示翻页栏与翻页按钮
            assertNull(screen.findContentDescription("上一页"))
            assertNull(screen.findContentDescription("下一页"))

            // 自己那一行没有关注按钮：3 行中仅其余 2 行有关注按钮（再加上底下的视频作者卡片 1 个）
            val selfRow = requireNotNull(screen.findText("@my_handle · 我")).boundsInRoot
            val followButtons = screen.followButtonsInTopSheet()
            assertTrue(
                "自己那一行同一水平高度不应出现关注按钮",
                followButtons.none { btn ->
                    val y = btn.boundsInRoot.center.y
                    y in (selfRow.top - 40f)..(selfRow.bottom + 40f)
                },
            )

            // 点击用户行：抽屉收起并进入其主页
            screen.clickText("管理员甲")
            screen.settle()
            assertNull("点击用户后抽屉收起", screen.findText("谁喜欢了这个视频"))
            assertEquals("user/{name}" to "admin_a", destination())
        }
    }

    @Test
    fun followUpdatesOptimisticallyCoalescesRapidTapsAndRevertsWithNoticeOnFailure() {
        logIn(id = "me")
        videoLikesUsers =
            listOf(
                sampleUser(id = "u1", name = "用户一号", username = "user_one", following = false),
            )
        onPage { screen ->
            screen.openLikesSheet()
            val followBtn =
                requireNotNull(
                    screen.allNodes().firstOrNull { node ->
                        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("关注") ==
                            true &&
                            node.config.getOrNull(SemanticsProperties.StateDescription) == "未关注"
                    }
                )

            // 点关注立刻变已关注并震动，失败后变回来且不再次震动，同时在抽屉内提示失败原因
            held += "followUser"
            followBtn.config[SemanticsActions.OnClick].action?.invoke()
            screen.settle()
            assertEquals(listOf(HapticFeedbackType.ToggleOn), haptics.vibrations)
            assertNotNull(
                "未答复前已切为已关注",
                screen.allNodes().firstOrNull {
                    it.config.getOrNull(SemanticsProperties.StateDescription) == "已关注"
                },
            )
            answer("followUser", Unit, failure = IOException("服务繁忙"))
            screen.frames(6)
            assertNull(
                "失败后变回未关注",
                screen.allNodes().firstOrNull {
                    it.config.getOrNull(SemanticsProperties.StateDescription) == "已关注"
                },
            )
            assertNotNull("抽屉内提示关注失败", screen.findText("关注失败：服务繁忙"))
            assertEquals("失败变回不再震动", 1, haptics.vibrations.size)

            // 连点两次（关注 → 取消关注）：在途只发一次 followUser，返回后只补发最后想要的 unfollowUser
            calls.clear()
            held += "followUser"
            val clickFollow = {
                val btn =
                    requireNotNull(
                        screen.allNodes().firstOrNull {
                            it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("关注") ==
                                true
                        }
                    )
                btn.config[SemanticsActions.OnClick].action?.invoke()
                screen.settle()
            }
            clickFollow()
            clickFollow()
            assertEquals(listOf("followUser"), calls.filter { it == "followUser" || it == "unfollowUser" })
            assertEquals(
                listOf(
                    HapticFeedbackType.ToggleOn,
                    HapticFeedbackType.ToggleOn,
                    HapticFeedbackType.ToggleOff,
                ),
                haptics.vibrations,
            )

            answer("followUser", retrofit2.Response.success(Unit))
            screen.settle()
            assertEquals(
                listOf("followUser", "unfollowUser"),
                calls.filter { it == "followUser" || it == "unfollowUser" },
            )
            assertNotNull("点击关注不应关闭抽屉", screen.findText("谁喜欢了这个视频"))
        }
    }

    @Test
    fun paginationKeepsOldPageWhileLoadingScrollsToTopOnArrivalAndRetriesOnFailure() {
        logIn(id = "me")
        videoLikesUsers =
            List(26) { index ->
                sampleUser(id = "u$index", name = "点赞用户 $index", username = "liker_$index")
            }
        onPage { screen ->
            screen.openLikesSheet()
            assertNotNull(screen.findText("26"))
            assertNotNull(screen.findText("第 1 / 2 页"))
            assertNotNull(screen.findText("点赞用户 0"))
            val prev = requireNotNull(screen.findContentDescription("上一页"))
            val next = requireNotNull(screen.findContentDescription("下一页"))
            assertTrue("第一页上一页禁用", SemanticsProperties.Disabled in prev.config)
            assertFalse("有下一页可点", SemanticsProperties.Disabled in next.config)

            // 往下滚离第一行
            val firstBounds = requireNotNull(screen.findText("点赞用户 0")).boundsInRoot
            val cx = firstBounds.center.x
            screen.press(cx, 1200f).apply {
                moveTo(cx, 400f, steps = 10)
                lift()
            }
            screen.settle()
            assertNull("用户 0 已滚出视口", screen.findText("点赞用户 0"))

            // 翻到第 2 页：加载期间旧页留着不清空
            held += "getVideoLikes"
            next.config[SemanticsActions.OnClick].action?.invoke()
            screen.frames(4)
            assertNotNull("翻页中保留旧页页码", screen.findText("第 1 / 2 页"))
            assertTrue(
                "翻页中旧页内容仍在",
                (5..19).any { screen.findText("点赞用户 $it") != null },
            )

            // 翻页失败：保留旧页并在抽屉内提示重试
            answer("getVideoLikes", Unit, failure = IOException("超时"))
            screen.frames(6)
            assertNotNull(screen.findText("翻页失败：超时"))
            assertNotNull(screen.findText("第 1 / 2 页"))

            // 点重试到达第 2 页：展示第 2 页且回到开头（用户 20 在顶部）
            screen.clickText("重试")
            screen.settle()
            assertNotNull(screen.findText("第 2 / 2 页"))
            assertNotNull("新页到达回到开头", screen.findText("点赞用户 20"))
        }
    }

    @Test
    fun loadingErrorAndEmptyStatesRenderProperly() {
        logIn(id = "me")
        videoLikesUsers = emptyList()
        held += "getVideoLikes"
        onPage { screen ->
            screen.openLikesSheet()
            assertNotNull(screen.findText("谁喜欢了这个视频"))
            assertNull("加载中无翻页按钮", screen.findContentDescription("下一页"))

            answer("getVideoLikes", Unit, failure = IOException("连接失败"))
            screen.settle()
            assertNotNull(screen.findText("加载失败"))
            assertNotNull(screen.findText("连接失败"))

            // 重试后无人点赞，显示空状态
            screen.clickText("重试")
            screen.settle()
            assertNotNull(screen.findText("暂时还没有用户喜欢这个视频"))
            assertNull(screen.findContentDescription("下一页"))
        }
    }

    @Test
    fun dragDownDismissesOnlyAfterLikesListReachesTop() {
        logIn(id = "me")
        videoLikesUsers =
            List(20) { index ->
                sampleUser(id = "u$index", name = "滚屏用户 $index", username = "scroll_$index")
            }
        onPage { screen ->
            screen.openLikesSheet()
            val topBounds = requireNotNull(screen.findText("滚屏用户 0")).boundsInRoot
            val cx = topBounds.center.x

            // 先把列表往上滚离顶部
            screen.press(cx, 1200f).apply {
                moveTo(cx, 450f, steps = 10)
                lift()
            }
            screen.settle()
            assertNull(screen.findText("滚屏用户 0"))

            // 列表不在顶部时向下拖：只滚回顶部，不关抽屉
            screen.press(cx, 550f).apply {
                moveTo(cx, 1300f, steps = 12)
                lift()
            }
            screen.settle()
            assertNotNull("列表未到顶下拉不关闭抽屉", screen.findText("谁喜欢了这个视频"))
            assertNotNull(screen.findText("滚屏用户 0"))

            // 列表到顶后再向下拖：关闭抽屉
            val refreshedTop = requireNotNull(screen.findText("滚屏用户 0")).boundsInRoot
            screen.press(cx, refreshedTop.center.y).apply {
                moveTo(cx, 1650f, steps = 12)
                lift()
            }
            screen.settle()
            assertNull("列表到顶后再向下拖应关闭抽屉", screen.findText("谁喜欢了这个视频"))
            assertFalse(screen.activeDialogCount() > 0)
        }
    }

    @Test
    fun reopeningLikesSheetScrollsToTopClearsOldPageErrorAndShowsErrorStateWhenOffline() {
        logIn(id = "me")
        videoLikesUsers =
            List(26) { index ->
                sampleUser(id = "u$index", name = "重开用户 $index", username = "reopen_$index")
            }
        onPage { screen ->
            // 1. 滚动后触发翻页失败，再关闭抽屉重开：回到第 0 项，且不误弹上次翻页失败条
            screen.openLikesSheet()
            val firstBounds = requireNotNull(screen.findText("重开用户 0")).boundsInRoot
            screen.press(firstBounds.center.x, 1200f).apply {
                moveTo(firstBounds.center.x, 450f, steps = 10)
                lift()
            }
            screen.settle()
            assertNull("已滚离用户 0", screen.findText("重开用户 0"))

            failing += "getVideoLikes"
            requireNotNull(screen.findContentDescription("下一页"))
                .config[SemanticsActions.OnClick]
                .action
                ?.invoke()
            screen.frames(6)
            assertNotNull("翻页失败提示", screen.findText("翻页失败：断网"))

            screen.pressBack()
            screen.settle()
            failing.clear()
            screen.openLikesSheet()
            assertNotNull("重开后回到开头展示用户 0", screen.findText("重开用户 0"))
            assertNull("重开后不再误弹上次翻页失败提示", screen.findText("翻页失败：断网"))

            // 2. 关掉后断网重开：显示全屏加载失败态，而非误报「翻页失败」
            screen.pressBack()
            screen.settle()
            failing += "getVideoLikes"
            screen.openLikesSheet()
            assertNotNull("断网重开显示加载失败态", screen.findText("加载失败"))
            assertNull("不应误判为翻页失败", screen.findText("翻页失败：断网"))
        }
    }

    @Test
    fun followingVideoAuthorInsideLikesSheetSyncsWithAuthorCardWithoutDuplicateRequest() {
        logIn(id = "me")
        val author = requireNotNull(onlineVideo().user)
        videoLikesUsers = listOf(author)
        onPage { screen ->
            screen.openLikesSheet()
            held += "followUser"
            calls.clear()
            val followBtn =
                requireNotNull(
                    screen.allNodes().firstOrNull { node ->
                        node.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("关注") ==
                            true
                    }
                )
            followBtn.config[SemanticsActions.OnClick].action?.invoke()
            screen.settle()

            // 未答复前关闭抽屉回到简介页：作者卡片已同步显示「已关注」，不发第二个请求
            screen.pressBack()
            screen.settle()
            val authorFollowBtn = requireNotNull(screen.findContentDescription("关注"))
            assertEquals(
                "已关注",
                authorFollowBtn.config.getOrNull(SemanticsProperties.StateDescription),
            )
            assertEquals(listOf("followUser"), calls.filter { it == "followUser" })

            answer("followUser", retrofit2.Response.success(Unit))
            screen.settle()
            assertEquals(listOf("followUser"), calls.filter { it == "followUser" })
        }
    }

    @Test
    fun lateLikeConfirmationDoesNotClearOpenLikesSheetPagination() {
        logIn(id = "me")
        videoLikesUsers =
            List(45) { index ->
                sampleUser(id = "lk_$index", name = "点赞用户 $index", username = "lk_$index")
            }
        onPage { screen ->
            held += "likeVideo"
            val likeBtn =
                requireNotNull(
                    screen.allNodes().firstOrNull { node ->
                        node.config
                            .getOrNull(SemanticsProperties.ContentDescription)
                            ?.any { it.startsWith("喜欢，") } == true
                    }
                )
            likeBtn.config[SemanticsActions.OnClick].action?.invoke()
            screen.settle()

            // 点赞请求还在路上就立刻打开点赞列表
            screen.openLikesSheet()
            assertNotNull("打开时展示总数 45", screen.findText("45"))
            assertNotNull("打开时展示第 1 / 3 页", screen.findText("第 1 / 3 页"))

            // 喜欢请求稍后成功，不能清空正在展示的点赞列表总数与翻页栏
            answer("likeVideo", retrofit2.Response.success(Unit))
            screen.settle()
            assertNotNull("点赞成功后总数仍为 45", screen.findText("45"))
            assertNotNull("点赞成功后翻页栏仍在", screen.findText("第 1 / 3 页"))
        }
    }

    @Test
    fun pageFailureTranslatesServerErrorCodeWithUiText() {
        logIn(id = "me")
        videoLikesUsers =
            List(25) { index ->
                sampleUser(id = "u_$index", name = "用户 $index", username = "u_$index")
            }
        onPage { screen ->
            screen.openLikesSheet()
            assertNotNull(screen.findText("第 1 / 2 页"))

            held += "getVideoLikes"
            requireNotNull(screen.findContentDescription("下一页"))
                .config[SemanticsActions.OnClick]
                .action
                ?.invoke()
            screen.frames(2)

            val notFound =
                HttpException(
                    retrofit2.Response.error<Any>(
                        404,
                        """{"message":"errors.notFound"}"""
                            .toResponseBody("application/json".toMediaType()),
                    )
                )
            answer("getVideoLikes", Any(), failure = notFound)
            screen.frames(6)

            assertNull("翻页失败不应暴露原始错误码 errors.notFound", screen.findText("翻页失败：errors.notFound"))
            assertNotNull(
                "应使用本地化中文提示",
                screen.allNodes().firstOrNull { node ->
                    node.config
                        .getOrNull(SemanticsProperties.Text)
                        ?.any { it.text.startsWith("翻页失败：") && "errors.notFound" !in it.text } ==
                        true
                },
            )
        }
    }
}
