package me.rerere.awara.ui.component.iwara

import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.dto.PlaylistCreationDto
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.source.IwaraAPI
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class PlaylistPickerStateTest {

    @Test
    fun computeDiffsReturnsOnlyChangedPlaylistsInOrder() {
        val playlists =
            listOf(
                playlist("a", "收藏", added = true, numVideos = 5),
                playlist("b", "稍后再看", added = false, numVideos = 2),
                playlist("c", "精选", added = true, numVideos = 9),
                playlist("d", "学习", added = false, numVideos = 1),
            )
        // a 保持已加，b 改为加入，c 改为移除，d 保持未加
        val diffs = computePlaylistDiffs(playlists, selectedIds = setOf("a", "b"))
        assertEquals(listOf("b" to true, "c" to false), diffs.map { it.playlist.id to it.targetAdded })
    }

    @Test
    fun partialFailureCommitsSucceededItemsAndRetrySendsOnlyFailedOnes() = runBlocking {
        val requests = mutableListOf<String>()
        val failIds = mutableSetOf("b", "c")
        val syncedSnapshots = mutableListOf<List<Playlist>>()
        val api =
            fakePlaylistApi(
                onAdd = { id ->
                    requests += "add:$id"
                    if (id in failIds) serverError() else Response.success(Unit)
                },
                onRemove = { id ->
                    requests += "remove:$id"
                    if (id in failIds) serverError() else Response.success(Unit)
                },
            )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val initial =
                listOf(
                    playlist("a", "播单A", added = false, numVideos = 1),
                    playlist("b", "播单B", added = false, numVideos = 2),
                    playlist("c", "播单C", added = true, numVideos = 3),
                    playlist("d", "播单D", added = true, numVideos = 4),
                )
            val controller =
                PlaylistPickerController(
                    videoId = "v1",
                    mediaRepo = MediaRepo(OkHttpClient(), api),
                    scope = scope,
                    initialPlaylists = initial,
                    onPlaylistsChanged = { syncedSnapshots += it },
                )

            // 勾选 A、B，取消 C，保留 D 不动
            controller.toggle("a")
            controller.toggle("b")
            controller.toggle("c")

            val firstOutcome = controller.saveChanges()
            assertEquals(PlaylistSaveOutcome.PartialFailure, firstOutcome)
            assertEquals(listOf("add:a", "add:b", "remove:c"), requests)
            // A 已成功并立刻写回确认态，同步给外部，D 未发请求
            val afterFirst = controller.playlists.associateBy { it.id }
            assertEquals(true, afterFirst.getValue("a").added)
            assertEquals(2, afterFirst.getValue("a").numVideos)
            assertEquals(false, afterFirst.getValue("b").added)
            assertEquals(true, afterFirst.getValue("c").added)
            assertEquals(1, syncedSnapshots.size)
            assertEquals(listOf("播单B", "播单C"), controller.failedItems.map { it.title })
            // 用户草稿仍保留，便于直接重试
            assertEquals(setOf("a", "b", "d"), controller.selectedIds)

            // 重试时只重发失败的 B 和 C，绝不重发已成功的 A
            requests.clear()
            failIds.clear()
            val retryOutcome = controller.saveChanges()
            assertEquals(PlaylistSaveOutcome.Succeeded(addedCount = 3), retryOutcome)
            assertEquals(listOf("add:b", "remove:c"), requests)
            assertTrue(controller.failedItems.isEmpty())
            val afterRetry = controller.playlists.associateBy { it.id }
            assertEquals(true, afterRetry.getValue("a").added)
            assertEquals(true, afterRetry.getValue("b").added)
            assertEquals(3, afterRetry.getValue("b").numVideos)
            assertEquals(false, afterRetry.getValue("c").added)
            assertEquals(2, afterRetry.getValue("c").numVideos)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun revertingFailedItemInDraftClearsItsFailureNotice() = runBlocking {
        val api = fakePlaylistApi(onAdd = { serverError() })
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val controller =
                PlaylistPickerController(
                    videoId = "v1",
                    mediaRepo = MediaRepo(OkHttpClient(), api),
                    scope = scope,
                    initialPlaylists = listOf(playlist("a", "播单A", added = false, numVideos = 0)),
                )
            controller.toggle("a")
            assertEquals(PlaylistSaveOutcome.PartialFailure, controller.saveChanges())
            assertEquals(1, controller.failedItems.size)

            // 取消勾选回到服务器已确认态，失败提示同步消去；本次没有任何已提交成功项，点完成返回 NoChanges
            controller.toggle("a")
            assertTrue(controller.failedItems.isEmpty())
            assertEquals(PlaylistSaveOutcome.NoChanges, controller.saveChanges())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun concurrentCreateCallsOnlyCreateOnePlaylistAndPreserveUnsavedDraft() = runBlocking {
        var heldCreate: Continuation<Any>? = null
        val createdTitles = mutableListOf<String>()
        val addedToIds = mutableListOf<String>()
        val api =
            fakePlaylistApi(
                onCreateSuspended = { dto, continuation ->
                    createdTitles += dto.title
                    heldCreate = continuation
                },
                onAdd = { id ->
                    addedToIds += id
                    Response.success(Unit)
                },
            )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val controller =
                PlaylistPickerController(
                    videoId = "v1",
                    mediaRepo = MediaRepo(OkHttpClient(), api),
                    scope = scope,
                    initialPlaylists = listOf(playlist("old", "旧播单", added = false, numVideos = 1)),
                )
            // 先在草稿里勾上旧播单（未点完成）
            controller.toggle("old")

            val first = async(Dispatchers.Unconfined) {
                controller.createPlaylist("  新收藏  ", addCurrentVideo = true)
            }
            // 创建中再次点击，必须同步返回 Busy 不再发请求
            val second = controller.createPlaylist("新收藏", addCurrentVideo = true)
            assertEquals(PlaylistCreateOutcome.Busy, second)

            requireNotNull(heldCreate).resume(playlist("new_1", "新收藏", added = false, numVideos = 0))
            val outcome = first.await()
            assertEquals(
                PlaylistCreateOutcome.Created(
                    title = "新收藏",
                    addedCurrentVideo = true,
                    addFailed = false,
                ),
                outcome,
            )
            assertEquals(listOf("新收藏"), createdTitles)
            assertEquals(listOf("new_1"), addedToIds)
            // 新播单置顶已勾选，且此前对「旧播单」的未保存草稿没有丢
            assertEquals(listOf("new_1", "old"), controller.playlists.map { it.id })
            assertEquals(setOf("new_1", "old"), controller.selectedIds)
            assertFalse(controller.isCreating)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun lateRefreshPreservesUserEditsDuringOpenSession() = runBlocking {
        var heldRefresh: Continuation<Any>? = null
        val api =
            fakePlaylistApi(
                onGetLightSuspended = { continuation -> heldRefresh = continuation },
            )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val initial =
                listOf(
                    playlist("a", "播单A", added = false, numVideos = 1),
                    playlist("b", "播单B", added = true, numVideos = 2),
                )
            val controller =
                PlaylistPickerController(
                    videoId = "v1",
                    mediaRepo = MediaRepo(OkHttpClient(), api),
                    scope = scope,
                    initialPlaylists = initial,
                )
            controller.open(initial)
            // 后台刷新还在路上时，用户已勾选播单 A
            controller.toggle("a")
            assertEquals(setOf("a", "b"), controller.selectedIds)

            // 后台刷新回来带来新播单 C（已加入），不能抹掉用户刚勾上的 A
            requireNotNull(heldRefresh)
                .resume(initial + playlist("c", "播单C", added = true, numVideos = 3))
            assertEquals(setOf("a", "b", "c"), controller.selectedIds)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun saveChangesSubmitsAllDiffsConcurrently() = runBlocking {
        val pending = linkedMapOf<String, Continuation<Any>>()
        val api =
            fakePlaylistApi(
                onAddSuspended = { id, continuation -> pending["add:$id"] = continuation },
                onRemoveSuspended = { id, continuation -> pending["remove:$id"] = continuation },
            )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val initial =
                listOf(
                    playlist("a", "播单A", added = false, numVideos = 1),
                    playlist("b", "播单B", added = false, numVideos = 2),
                    playlist("c", "播单C", added = true, numVideos = 3),
                )
            val controller =
                PlaylistPickerController(
                    videoId = "v1",
                    mediaRepo = MediaRepo(OkHttpClient(), api),
                    scope = scope,
                    initialPlaylists = initial,
                )
            controller.toggle("a")
            controller.toggle("b")
            controller.toggle("c")

            val job = async(Dispatchers.Unconfined) { controller.saveChanges() }
            // 三个差量请求同时发出，无需等前一个超时才发下一个
            assertEquals(setOf("add:a", "add:b", "remove:c"), pending.keys)

            // 乱序返回：c 先成功、a 失败、b 后成功
            pending.getValue("remove:c").resume(Response.success(Unit))
            assertEquals(false, controller.playlists.first { it.id == "c" }.added)
            pending.getValue("add:a").resume(serverError())
            pending.getValue("add:b").resume(Response.success(Unit))

            assertEquals(PlaylistSaveOutcome.PartialFailure, job.await())
            assertEquals(listOf("播单A"), controller.failedItems.map { it.title })
            assertEquals(true, controller.playlists.first { it.id == "b" }.added)
            assertEquals(false, controller.playlists.first { it.id == "c" }.added)
        } finally {
            scope.cancel()
        }
    }

    private fun playlist(id: String, title: String, added: Boolean, numVideos: Int) =
        Playlist(id = id, numVideos = numVideos, title = title, user = null, added = added)

    private fun serverError(): Response<Unit> =
        Response.error(500, """{"message":"server_error"}""".toResponseBody("application/json".toMediaType()))

    private fun fakePlaylistApi(
        onGetLight: () -> List<Playlist> = { emptyList() },
        onGetLightSuspended: ((Continuation<Any>) -> Unit)? = null,
        onAdd: (playlistId: String) -> Response<Unit> = { Response.success(Unit) },
        onAddSuspended: ((playlistId: String, Continuation<Any>) -> Unit)? = null,
        onRemove: (playlistId: String) -> Response<Unit> = { Response.success(Unit) },
        onRemoveSuspended: ((playlistId: String, Continuation<Any>) -> Unit)? = null,
        onCreate: (PlaylistCreationDto) -> Playlist = { dto ->
            playlist("created", dto.title, added = false, numVideos = 0)
        },
        onCreateSuspended: ((PlaylistCreationDto, Continuation<Any>) -> Unit)? = null,
    ): IwaraAPI =
        Proxy.newProxyInstance(IwaraAPI::class.java.classLoader, arrayOf(IwaraAPI::class.java)) {
                _,
                method,
                args ->
            @Suppress("UNCHECKED_CAST")
            when (method.name) {
                "getLightPlaylists" ->
                    if (onGetLightSuspended != null) {
                        onGetLightSuspended(args.last() as Continuation<Any>)
                        COROUTINE_SUSPENDED
                    } else {
                        onGetLight()
                    }
                "addVideoToPlaylist" ->
                    if (onAddSuspended != null) {
                        onAddSuspended(args[0] as String, args.last() as Continuation<Any>)
                        COROUTINE_SUSPENDED
                    } else {
                        onAdd(args[0] as String)
                    }
                "removeVideoFromPlaylist" ->
                    if (onRemoveSuspended != null) {
                        onRemoveSuspended(args[0] as String, args.last() as Continuation<Any>)
                        COROUTINE_SUSPENDED
                    } else {
                        onRemove(args[0] as String)
                    }
                "createPlaylist" ->
                    if (onCreateSuspended != null) {
                        onCreateSuspended(args[0] as PlaylistCreationDto, args.last() as Continuation<Any>)
                        COROUTINE_SUSPENDED
                    } else {
                        onCreate(args[0] as PlaylistCreationDto)
                    }
                else -> error("Unexpected API call: ${method.name}")
            }
        } as IwaraAPI
}
