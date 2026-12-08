package me.rerere.awara.ui.page.video

import android.os.Looper
import java.lang.reflect.Proxy
import java.time.Instant
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.dto.PlaylistCreationDto
import me.rerere.awara.data.entity.Comment
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.data.entity.DownloadType
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.entity.VideoFile
import me.rerere.awara.data.entity.VideoSrc
import me.rerere.awara.data.repo.CommentRepo
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.data.source.Pager
import me.rerere.awara.ui.component.iwara.comment.CommentState
import me.rerere.awara.ui.component.iwara.comment.CommentStateItem
import me.rerere.awara.ui.page.video.VideoVM.OnlineUrlsState
import me.rerere.awara.ui.page.video.VideoVM.VideoDetailsState
import me.rerere.awara.ui.page.video.VideoVM.VideoEvent
import me.rerere.awara.ui.page.video.VideoVM.VideoState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import me.rerere.awara.ui.component.iwara.MEDIA_CARD_TITLE_LINE_HEIGHT
import me.rerere.awara.ui.component.iwara.withUniformLineHeight
import me.rerere.awara.ui.page.video.pager.PlaylistSheetDetent
import me.rerere.awara.ui.page.video.pager.calculateBottomOverscrollScaleY
import me.rerere.awara.ui.page.video.pager.calculatePlaylistSheetContentHeightDp
import me.rerere.awara.ui.page.video.pager.parseExternalDownloadUri
import me.rerere.awara.ui.page.video.pager.resolvePlaylistSheetSettleDetent
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import retrofit2.Response

/** 验证播放器条目解析、外链下载 URL 校验及视频社交操作协作者的行为契约。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class VideoUiHelperRobolectricTest {

    @Test
    fun resolvePlayerSyncItemsSelectsLocalOnlineOrEmptyBasedOnDetailsState() {
        val validLocal =
            DownloadItem(
                title = "本地缓存",
                thumbnail = "",
                uri = "content://media/external/downloads/9",
                type = DownloadType.VIDEO,
                resourceId = "vid_sync",
                time = Instant.EPOCH,
                quality = "",
            )
        val localItems =
            resolvePlayerSyncItems(
                videoId = "vid_sync",
                details = VideoDetailsState.Local(item = validLocal, playingLocal = true),
            )
        assertNotNull(localItems)
        assertEquals(1, localItems!!.size)
        assertEquals("local", localItems.first().quality)
        assertEquals("content://media/external/downloads/9", localItems.first().mediaItem.localConfiguration?.uri?.toString())

        // 本地 URI 为空时跳过更新，避免误清空播放器
        val blankUriLocal = validLocal.copy(uri = "   ")
        assertNull(
            resolvePlayerSyncItems(
                videoId = "vid_sync",
                details = VideoDetailsState.Local(item = blankUriLocal, playingLocal = true),
            )
        )

        // 加载中返回 null，不打断当前播放状态
        assertNull(resolvePlayerSyncItems(videoId = "vid_sync", details = VideoDetailsState.Loading()))

        // 非本地播放且已解析在线地址时仅映射可播放清晰度条目
        val onlineVideo = VideoPlaybackLoadTest.createDummyVideo("vid_sync")
        val onlineFiles =
            listOf(
                VideoFile(
                    id = "f1",
                    name = "540",
                    type = "video/mp4",
                    src = VideoSrc(download = "//cdn.iwara.tv/dl/540", view = "//cdn.iwara.tv/view/540"),
                ),
                VideoFile(
                    id = "f2",
                    name = "preview",
                    type = "video/mp4",
                    src = VideoSrc(download = "//cdn.iwara.tv/dl/p", view = "//cdn.iwara.tv/view/p"),
                ),
            )
        val onlineItems =
            resolvePlayerSyncItems(
                videoId = "vid_sync",
                details =
                    VideoDetailsState.Online.Loaded(
                        localFileUnavailable = false,
                        video = onlineVideo,
                        onlineUrlsState = OnlineUrlsState.Loaded(onlineFiles),
                    ),
            )
        assertEquals(listOf("540"), onlineItems?.map { it.quality })
        assertEquals(
            "https://cdn.iwara.tv/view/540",
            onlineItems?.first()?.mediaItem?.localConfiguration?.uri?.toString(),
        )

        // 完成加载但既无本地又无在线源时清空播放器队列
        assertEquals(
            emptyList<Any>(),
            resolvePlayerSyncItems(
                videoId = "vid_sync",
                details =
                    VideoDetailsState.Online.Failed(
                        localFileUnavailable = false,
                        isOnlineRemoved = true,
                        errorReason = "errors.notFound",
                    ),
            ),
        )
    }

    @Test
    fun parseExternalDownloadUriAllowsOnlyHttpAndHttpsWithHost() {
        val validHttps = parseExternalDownloadUri("  https://files.iwara.tv/video.mp4?token=1  ")
        assertEquals("https://files.iwara.tv/video.mp4?token=1", validHttps?.toString())
        assertEquals("http", parseExternalDownloadUri("HTTP://example.com/a.mp4")?.scheme?.lowercase())

        assertNull(parseExternalDownloadUri(""))
        assertNull(parseExternalDownloadUri("   "))
        assertNull(parseExternalDownloadUri("https:///missing-host.mp4"))
        assertNull(parseExternalDownloadUri("file:///sdcard/movie.mp4"))
        assertNull(parseExternalDownloadUri("javascript:alert(1)"))
    }

    @Test
    fun playlistSheetHeightAlignsTopEdgeWithLandscapeVideoFirstTitleLine() {
        // 412x840 竖屏手机：16:9 播放器 231.75dp + 64dp 顶距 + 48dp 拖把 => 内容高度 496.25dp
        assertEquals(
            496.25f,
            calculatePlaylistSheetContentHeightDp(screenWidthDp = 412, screenHeightDp = 840),
            0.01f,
        )
        // 横屏较矮视口下保底 220dp 且不超过扣除拖把后的最大高度
        assertEquals(
            220f,
            calculatePlaylistSheetContentHeightDp(screenWidthDp = 840, screenHeightDp = 360),
            0.01f,
        )
    }

    @Test
    fun playlistSheetSettleEnforcesTwoStageExpandAndCollapse() {
        val half = 500f
        val full = 1000f
        val fling = 420f
        val maxDismiss = 120f

        // 半屏上滑超过阈值或快速上甩 -> 展开铺满
        assertEquals(
            PlaylistSheetDetent.FULL,
            resolvePlaylistSheetSettleDetent(
                startDetent = PlaylistSheetDetent.HALF,
                currentHeightPx = 660f,
                dismissTranslationPx = 0f,
                halfHeightPx = half,
                fullHeightPx = full,
                velocityYPxPerSec = 0f,
                flingVelocityThresholdPx = fling,
                maxDismissDistanceThresholdPx = maxDismiss,
            ),
        )
        assertEquals(
            PlaylistSheetDetent.FULL,
            resolvePlaylistSheetSettleDetent(
                startDetent = PlaylistSheetDetent.HALF,
                currentHeightPx = 530f,
                dismissTranslationPx = 0f,
                halfHeightPx = half,
                fullHeightPx = full,
                velocityYPxPerSec = -800f,
                flingVelocityThresholdPx = fling,
                maxDismissDistanceThresholdPx = maxDismiss,
            ),
        )

        // 铺满态快速或大幅下拉 -> 仅回到半屏，绝不在单次手势中直接收起
        assertEquals(
            PlaylistSheetDetent.HALF,
            resolvePlaylistSheetSettleDetent(
                startDetent = PlaylistSheetDetent.FULL,
                currentHeightPx = half,
                dismissTranslationPx = 300f,
                halfHeightPx = half,
                fullHeightPx = full,
                velocityYPxPerSec = 2000f,
                flingVelocityThresholdPx = fling,
                maxDismissDistanceThresholdPx = maxDismiss,
            ),
        )

        // 铺满态轻微下拉未达阈值且无下滑速度 -> 回弹铺满
        assertEquals(
            PlaylistSheetDetent.FULL,
            resolvePlaylistSheetSettleDetent(
                startDetent = PlaylistSheetDetent.FULL,
                currentHeightPx = 950f,
                dismissTranslationPx = 0f,
                halfHeightPx = half,
                fullHeightPx = full,
                velocityYPxPerSec = 0f,
                flingVelocityThresholdPx = fling,
                maxDismissDistanceThresholdPx = maxDismiss,
            ),
        )

        // 回到半屏后再次下拉超过阈值或快速下甩 -> 收起关闭
        assertEquals(
            PlaylistSheetDetent.HIDDEN,
            resolvePlaylistSheetSettleDetent(
                startDetent = PlaylistSheetDetent.HALF,
                currentHeightPx = half,
                dismissTranslationPx = 140f,
                halfHeightPx = half,
                fullHeightPx = full,
                velocityYPxPerSec = 0f,
                flingVelocityThresholdPx = fling,
                maxDismissDistanceThresholdPx = maxDismiss,
            ),
        )
        assertEquals(
            PlaylistSheetDetent.HIDDEN,
            resolvePlaylistSheetSettleDetent(
                startDetent = PlaylistSheetDetent.HALF,
                currentHeightPx = half,
                dismissTranslationPx = 20f,
                halfHeightPx = half,
                fullHeightPx = full,
                velocityYPxPerSec = 900f,
                flingVelocityThresholdPx = fling,
                maxDismissDistanceThresholdPx = maxDismiss,
            ),
        )
    }

    @Test
    fun playlistSheetBottomOverscrollScaleIsMonotonicAndBounded() {
        assertEquals(1f, calculateBottomOverscrollScaleY(0f, 180f), 0.0001f)
        assertEquals(1f, calculateBottomOverscrollScaleY(-50f, 180f), 0.0001f)
        val slight = calculateBottomOverscrollScaleY(60f, 180f)
        val medium = calculateBottomOverscrollScaleY(200f, 180f)
        val extreme = calculateBottomOverscrollScaleY(10_000f, 180f)
        assertTrue(slight > 1f)
        assertTrue(medium > slight)
        assertTrue(extreme > medium)
        assertTrue(extreme <= 1.075f + 0.0001f)
    }

    @Test
    fun uniformLineHeightStyleDisablesFontPaddingAndLocksLineHeight() {
        val style = TextStyle(fontSize = 14.sp).withUniformLineHeight(MEDIA_CARD_TITLE_LINE_HEIGHT)
        assertEquals(MEDIA_CARD_TITLE_LINE_HEIGHT, style.lineHeight)
        @Suppress("DEPRECATION")
        assertEquals(false, style.platformStyle?.paragraphStyle?.includeFontPadding)
        assertEquals(LineHeightStyle.Alignment.Center, style.lineHeightStyle?.alignment)
        assertEquals(LineHeightStyle.Trim.None, style.lineHeightStyle?.trim)
    }

    @Test
    fun socialActionDelegateUpdatesPlaylistLikeAndFollowStateLocally() {
        val video = VideoPlaybackLoadTest.createDummyVideo("vid_social")
        val failNextPlaylistOp = AtomicBoolean(false)
        val playlistIdPassed = AtomicReference<String?>(null)
        val createdTitles = mutableListOf<String>()
        val emittedEvents = mutableListOf<VideoEvent>()

        val api =
            Proxy.newProxyInstance(
                IwaraAPI::class.java.classLoader,
                arrayOf(IwaraAPI::class.java),
            ) { _, method, args ->
                when (method.name) {
                    "likeVideo",
                    "unlikeVideo",
                    "followUser",
                    "unfollowUser" -> Response.success(Unit)
                    "addVideoToPlaylist" -> {
                        playlistIdPassed.set(args?.get(0) as? String)
                        if (failNextPlaylistOp.getAndSet(false)) {
                            Response.error<Unit>(500, "err".toResponseBody("text/plain".toMediaType()))
                        } else {
                            Response.success(Unit)
                        }
                    }
                    "removeVideoFromPlaylist" -> {
                        playlistIdPassed.set(args?.get(0) as? String)
                        if (failNextPlaylistOp.getAndSet(false)) {
                            Response.error<Unit>(500, "err".toResponseBody("text/plain".toMediaType()))
                        } else {
                            Response.success(Unit)
                        }
                    }
                    "createPlaylist" -> {
                        val dto = args?.get(0) as PlaylistCreationDto
                        createdTitles += dto.title
                        Playlist(
                            id = "pl_new",
                            numVideos = 0,
                            title = dto.title,
                            user = null,
                            added = false,
                        )
                    }
                    "getLightPlaylists" ->
                        listOf(
                            Playlist(
                                id = "pl_1",
                                numVideos = 2,
                                title = "Fav",
                                user = null,
                                added = false,
                            )
                        )
                    else -> error("Unexpected API call: ${method.name}")
                }
            } as IwaraAPI

        val stateRef =
            AtomicReference(
                VideoState(
                    details =
                        VideoDetailsState.Online.Loaded(
                            localFileUnavailable = false,
                            video = video,
                            onlineUrlsState = OnlineUrlsState.Idle,
                        ),
                    playlist =
                        listOf(
                            Playlist(
                                id = "pl_1",
                                numVideos = 2,
                                title = "Fav",
                                user = null,
                                added = false,
                            )
                        ),
                )
            )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            val delegate =
                VideoSocialActionDelegate(
                    videoId = "vid_social",
                    mediaRepo = MediaRepo(OkHttpClient(), api),
                    userRepo = UserRepo(api),
                    scope = scope,
                    readState = { stateRef.get() },
                    updateState = { transform -> stateRef.set(transform(stateRef.get())) },
                    emitEvent = { event -> emittedEvents += event },
                )

            delegate.likeOrUnlike()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(stateRef.get().details.interactiveVideo?.liked == true)
            assertFalse(stateRef.get().likeLoading)

            // 在线视频态关注与取消关注：直接局部翻转 following，不触发 getVideo 重载
            delegate.followOrUnfollow()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(stateRef.get().details.interactiveVideo?.user?.following == true)
            assertFalse(stateRef.get().followLoading)

            delegate.followOrUnfollow()
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse(stateRef.get().details.interactiveVideo?.user?.following == true)
            assertFalse(stateRef.get().followLoading)

            // 播单单行乐观添加与移除
            delegate.updatePlaylistMembership("pl_1", add = true)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals("pl_1", playlistIdPassed.get())
            assertEquals(true, stateRef.get().playlist.first().added)
            assertEquals(3, stateRef.get().playlist.first().numVideos)
            assertTrue(stateRef.get().playlistPendingIds.isEmpty())

            // 接口失败时精确回滚状态并发送失败事件
            failNextPlaylistOp.set(true)
            delegate.updatePlaylistMembership("pl_1", add = false)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(true, stateRef.get().playlist.first().added)
            assertEquals(3, stateRef.get().playlist.first().numVideos)
            assertTrue(stateRef.get().playlistPendingIds.isEmpty())
            assertTrue(emittedEvents.last() is VideoEvent.PlaylistToggleFailed)

            // 新建播单默认自动加入当前视频，并置顶展示；空白标题会被拦截
            runBlocking {
                assertFalse(delegate.createPlaylist("   ", addCurrentVideo = true))
                assertTrue(delegate.createPlaylist("  Dance 4K  ", addCurrentVideo = true))
            }
            assertEquals(listOf("Dance 4K"), createdTitles)
            assertEquals("pl_new", stateRef.get().playlist.first().id)
            assertEquals(true, stateRef.get().playlist.first().added)
            assertEquals(1, stateRef.get().playlist.first().numVideos)
            assertEquals(
                listOf("pl_new"),
                filterPlaylistsByQuery(stateRef.get().playlist, "dance").map { it.id },
            )

            // 离线视频已删但作者存活场景：关注成功后直接翻转本地作者关注态
            val offlineAuthor = video.user!!.copy(following = false)
            stateRef.set(
                VideoState(
                    details =
                        VideoDetailsState.Local(
                            item =
                                DownloadItem(
                                    title = "offline",
                                    thumbnail = "",
                                    uri = "file:///offline.mp4",
                                    type = DownloadType.VIDEO,
                                    resourceId = "vid_social",
                                    time = Instant.EPOCH,
                                ),
                            metadata =
                                VideoDetailsState.Local.Metadata.OfflineFallback(
                                    LocalOfflineStatus.VideoDeleted(offlineAuthor)
                                ),
                        )
                )
            )
            delegate.followOrUnfollow()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(true, stateRef.get().details.offlineDeletedAuthor?.following)
            assertFalse(stateRef.get().followLoading)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun playlistRefreshIgnoresStaleResponseAfterConcurrentMutation() {
        val video = VideoPlaybackLoadTest.createDummyVideo("vid_race")
        val refreshStarted = CountDownLatch(1)
        val refreshGate = CompletableDeferred<List<Playlist>>()
        val addDone = CountDownLatch(1)
        val api =
            Proxy.newProxyInstance(
                IwaraAPI::class.java.classLoader,
                arrayOf(IwaraAPI::class.java),
            ) { _, method, _ ->
                when (method.name) {
                    "getLightPlaylists" -> {
                        refreshStarted.countDown()
                        runBlocking { refreshGate.await() }
                    }
                    "addVideoToPlaylist" -> {
                        addDone.countDown()
                        Response.success(Unit)
                    }
                    else -> error("Unexpected API call: ${method.name}")
                }
            } as IwaraAPI

        val initialPlaylist =
            Playlist(id = "pl_1", numVideos = 1, title = "Later", user = null, added = false)
        val stateRef =
            AtomicReference(
                VideoState(
                    details =
                        VideoDetailsState.Online.Loaded(
                            localFileUnavailable = false,
                            video = video,
                            onlineUrlsState = OnlineUrlsState.Idle,
                        ),
                    playlist = listOf(initialPlaylist),
                )
            )
        val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val delegate =
                VideoSocialActionDelegate(
                    videoId = "vid_race",
                    mediaRepo = MediaRepo(OkHttpClient(), api),
                    userRepo = UserRepo(api),
                    scope = bgScope,
                    readState = { stateRef.get() },
                    updateState = { transform -> stateRef.set(transform(stateRef.get())) },
                )
            delegate.loadPlaylistForVideo()
            assertTrue(refreshStarted.await(3, TimeUnit.SECONDS))

            // 刷新尚未返回期间完成了勾选，晚到旧响应不得将其覆盖回 false
            delegate.updatePlaylistMembership("pl_1", add = true)
            assertTrue(addDone.await(3, TimeUnit.SECONDS))
            refreshGate.complete(listOf(initialPlaylist))
            // 等待刷新协程收尾后核验乐观勾选状态未被晚到响应覆盖
            val deadline = System.currentTimeMillis() + 2000L
            while (stateRef.get().playlistPendingIds.isNotEmpty() && System.currentTimeMillis() < deadline) {
                Thread.sleep(10)
            }
            assertEquals(true, stateRef.get().playlist.first().added)
        } finally {
            bgScope.cancel()
        }
    }

    @Test
    fun commentDelegateHandlesEditAndDeletePageRollback() {
        val video = VideoPlaybackLoadTest.createDummyVideo("vid_comm")
        val deletedIds = mutableListOf<String>()
        val requestedPages = mutableListOf<Int>()
        val comment =
            Comment(
                id = "c_last",
                body = "old body",
                createdAt = Instant.EPOCH,
                updatedAt = Instant.EPOCH,
                numReplies = 0,
                user = video.user,
                parent = null,
            )
        val api =
            Proxy.newProxyInstance(
                IwaraAPI::class.java.classLoader,
                arrayOf(IwaraAPI::class.java),
            ) { _, method, args ->
                when (method.name) {
                    "updateComment" -> Response.success(Unit)
                    "deleteComment" -> {
                        deletedIds += args?.get(0) as String
                        Response.success(Unit)
                    }
                    "getVideoComments" -> {
                        val params = args?.get(1) as? Map<*, *>
                        val page = params?.get("page")?.toString()?.toInt() ?: 0
                        requestedPages += page
                        Pager(count = 32, limit = 32, page = page, results = emptyList<Comment>())
                    }
                    else -> error("Unexpected API call: ${method.name}")
                }
            } as IwaraAPI

        val stateRef =
            AtomicReference(
                VideoState(
                    details =
                        VideoDetailsState.Online.Loaded(
                            localFileUnavailable = false,
                            video = video,
                            onlineUrlsState = OnlineUrlsState.Idle,
                        ),
                    commentState =
                        CommentState(
                            stack =
                                listOf(
                                    CommentStateItem(
                                        page = 2,
                                        limit = 32,
                                        total = 33,
                                        comments = listOf(comment),
                                        loadedPage = 2,
                                    )
                                )
                        ),
                )
            )
        val emittedEvents = mutableListOf<VideoEvent>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            val delegate =
                VideoCommentDelegate(
                    videoId = "vid_comm",
                    commentRepo = CommentRepo(api),
                    scope = scope,
                    readState = { stateRef.get() },
                    updateCommentState = { transform ->
                        val current = stateRef.get()
                        stateRef.set(current.copy(commentState = transform(current.commentState)))
                    },
                    emitEvent = { emittedEvents += it },
                )

            runBlocking {
                assertTrue(delegate.editComment("c_last", "updated body"))
            }
            shadowOf(Looper.getMainLooper()).idle()
            // 第二页仅一条评论被删除时，应自动退回第一页并请求 page=0
            runBlocking {
                assertTrue(delegate.deleteComment("c_last"))
            }
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(listOf("c_last"), deletedIds)
            assertEquals(1, stateRef.get().commentState.stack.last().page)
            assertTrue(requestedPages.contains(0))
        } finally {
            scope.cancel()
        }
    }
}
