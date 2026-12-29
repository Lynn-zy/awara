package me.rerere.awara.ui.page.user

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import java.io.IOException
import java.lang.reflect.Proxy
import java.time.Instant
import me.rerere.awara.data.dto.CommentCreationDto
import me.rerere.awara.data.dto.FriendStatusDto
import me.rerere.awara.data.dto.ProfileDto
import me.rerere.awara.data.entity.Comment
import me.rerere.awara.data.entity.Follower
import me.rerere.awara.data.entity.Following
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.repo.CommentRepo
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.SearchSort
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.user.UserBlocker
import me.rerere.awara.data.user.UserBlocklist
import me.rerere.awara.ui.component.iwara.BrowseModeStore
import me.rerere.awara.ui.component.iwara.comment.CommentDraft
import me.rerere.awara.ui.component.iwara.param.FilterKeys
import me.rerere.awara.ui.component.iwara.param.FilterValue
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import retrofit2.Response

/** 驱动真实 UserVM 验证作者主页筛选判重、粉丝计数同步/补拉与站内搜索排序兼容切换。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class UserVMAuthorFeaturesTest {
    private val models = ViewModelStore()
    private lateinit var blocklist: UserBlocklist

    private var followingState = false
    private var followerTotal = 120
    private var failInitialFollowerCount = false
    private var videoListCalls = 0
    private val guestbookRequests = mutableListOf<String>()
    private val guestbookPosts = mutableListOf<Pair<String, String>>()
    private var searchVideoQueries = mutableListOf<String>()
    private var searchPlaylistQueries = mutableListOf<String>()

    @Before
    fun setUp() {
        blocklist = UserBlocklist({ "" }, {})
        followingState = false
        followerTotal = 120
        failInitialFollowerCount = false
        videoListCalls = 0
        searchVideoQueries = mutableListOf()
        searchPlaylistQueries = mutableListOf()
    }

    @After
    fun tearDown() {
        models.clear()
    }

    @Test
    fun applyVideoFiltersSkipsReloadWhenNormalizedFiltersUnchanged() {
        val vm = createViewModel()
        val initialCalls = videoListCalls

        // 空筛选确认（或仅含服务端忽略的 rating）不应触发重复加载
        assertNull(vm.applyVideoFilters(emptyList()))
        assertNull(vm.applyVideoFilters(listOf(FilterValue(FilterKeys.RATING, "ecchi"))))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(initialCalls, videoListCalls)

        // 真正变更筛选后才触发重刷
        vm.applyVideoFilters(listOf(FilterValue(FilterKeys.TAGS, "mmd")))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(initialCalls + 1, videoListCalls)

        // 再次提交相同标签不重复刷页
        assertNull(vm.applyVideoFilters(listOf(FilterValue(FilterKeys.TAGS, "mmd"))))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(initialCalls + 1, videoListCalls)
    }

    @Test
    fun followUpdatesFollowerCountAndBackfillsWhenInitialCountFailed() {
        // 首拉粉丝数失败时应停留在 null，关注成功后自动补拉权威粉丝数
        failInitialFollowerCount = true
        val vm = createViewModel()
        assertNull(vm.state.followerCount)

        failInitialFollowerCount = false
        followerTotal = 121
        vm.followOrUnfollow()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(true, vm.state.profile?.user?.following)
        assertEquals(121, vm.state.followerCount)

        // 已有基准计数时取关应立即同步 -1
        vm.followOrUnfollow()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(false, vm.state.profile?.user?.following)
        assertEquals(120, vm.state.followerCount)
    }

    @Test
    fun applyAuthorSearchSwitchesSortsAndQueriesWithAuthorToken() {
        val vm = createViewModel()
        vm.updateVideoSort(SearchSort.TRENDING)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(SearchSort.TRENDING, vm.state.videoSort)

        // 进入搜索态：trending 退化为 relevance，且拼装 {author:name_author}
        vm.applyAuthorSearch("miku")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(SearchSort.RELEVANCE, vm.state.videoSort)
        assertEquals(listOf("miku {author:name_author}"), searchVideoQueries)
        assertEquals(listOf("miku {author:name_author}"), searchPlaylistQueries)

        // 退出搜索态：relevance 自动回退为 date
        vm.applyAuthorSearch("")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(SearchSort.DATE, vm.state.videoSort)
    }

    /** 留言挂在资料的 id 下面，路由里带的是用户名，不能拿它去请求 */
    @Test
    fun guestbookBelongsToTheProfileId() {
        val vm = createViewModel()
        assertEquals(listOf("author"), guestbookRequests)

        vm.comments.draft = CommentDraft("来过")
        vm.comments.send(me = null)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf("author" to "来过"), guestbookPosts)
        assertEquals(listOf("来过"), vm.comments.feed.items.map { it.body })
    }

    private fun createViewModel(): UserVM {
        var followerFetchAttempt = 0
        val api =
            Proxy.newProxyInstance(
                IwaraAPI::class.java.classLoader,
                arrayOf(IwaraAPI::class.java),
            ) { _, method, arguments ->
                when (method.name) {
                    "getProfile" -> ProfileDto(buildUser(followingState), null, Instant.EPOCH, null)
                    "getVideoList" -> {
                        videoListCalls++
                        Pager<Video>(0, 32, 0, emptyList())
                    }
                    "getImageList" -> Pager<Image>(0, 32, 0, emptyList())
                    "getPlaylists" -> Pager<Playlist>(0, 32, 0, emptyList())
                    "getProfileComments" -> {
                        guestbookRequests += arguments!![0] as String
                        Pager<Comment>(0, 32, 0, emptyList())
                    }
                    "postProfileComment" -> {
                        val body = (arguments!![1] as CommentCreationDto).body
                        guestbookPosts += arguments[0] as String to body
                        Comment(body, Instant.EPOCH, Instant.EPOCH, "new", 0, user = null)
                    }
                    "getFriendStatus" -> FriendStatusDto("none")
                    "getUserFollowers" -> {
                        followerFetchAttempt++
                        if (failInitialFollowerCount && followerFetchAttempt == 1) {
                            throw IOException("network error")
                        }
                        Pager<Follower>(
                            count = followerTotal,
                            limit = 1,
                            page = 0,
                            results = emptyList(),
                        )
                    }
                    "getUserFollowing" ->
                        Pager<Following>(count = 15, limit = 1, page = 0, results = emptyList())
                    "followUser" -> {
                        followingState = true
                        Response.success(Unit)
                    }
                    "unfollowUser" -> {
                        followingState = false
                        Response.success(Unit)
                    }
                    "searchVideo" -> {
                        searchVideoQueries.add(arguments!![1] as String)
                        Pager<Video>(0, 32, 0, emptyList())
                    }
                    "searchImage" -> Pager<Image>(0, 32, 0, emptyList())
                    "searchPlaylist" -> {
                        searchPlaylistQueries.add(arguments!![1] as String)
                        Pager<Playlist>(0, 32, 0, emptyList())
                    }
                    else -> error("Unexpected API call: ${method.name}")
                }
            } as IwaraAPI

        val vm =
            UserVM(
                SavedStateHandle(mapOf("id" to "name_author")),
                UserRepo(api),
                MediaRepo(OkHttpClient(), api),
                CommentRepo(api),
                UserBlocker(blocklist, UserRepo(api)),
                BrowseModeStore(readValue = { 0 }, writeValue = {}),
            )
        models.put("author_features", vm)
        shadowOf(Looper.getMainLooper()).idle()
        return vm
    }

    private fun buildUser(following: Boolean): User =
        User(
            id = "author",
            username = "name_author",
            name = "Author",
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
            deletedAt = null,
            followedBy = false,
            following = following,
            friend = false,
            premium = false,
            role = "user",
            seenAt = null,
            avatar = null,
        )
}
