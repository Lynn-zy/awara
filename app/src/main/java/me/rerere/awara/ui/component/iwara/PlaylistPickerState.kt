package me.rerere.awara.ui.component.iwara

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.source.APIResult
import me.rerere.awara.data.source.runAPICatching

/**
 * 按关键词过滤播单列表（大小写不敏感包含匹配）。
 *
 * @param playlists 全部播单列表
 * @param query 搜索词，为空白时原样返回
 * @return 过滤后的播单列表
 */
internal fun filterPlaylistsByQuery(
    playlists: List<Playlist>,
    query: String,
): List<Playlist> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return playlists
    return playlists.filter { it.title.contains(trimmed, ignoreCase = true) }
}

/**
 * 生成指定播单增减当前视频后的确认态副本，并同步调整视频数。
 *
 * @param playlists 当前播单列表
 * @param playlistId 目标播单 ID
 * @param added 目标归属状态
 * @return 更新后的播单列表副本
 */
internal fun applyPlaylistMembershipDelta(
    playlists: List<Playlist>,
    playlistId: String,
    added: Boolean,
): List<Playlist> =
    playlists.map { item ->
        if (item.id != playlistId) {
            item
        } else {
            val wasAdded = item.added == true
            val delta =
                when {
                    !wasAdded && added -> 1
                    wasAdded && !added -> -1
                    else -> 0
                }
            item.copy(
                added = added,
                numVideos = (item.numVideos + delta).coerceAtLeast(0),
            )
        }
    }

/** 单条需要向服务器提交的播单归属差量。 */
internal data class PlaylistMembershipDiff(
    val playlist: Playlist,
    val targetAdded: Boolean,
)

/**
 * 比对服务器已确认归属与抽屉内当前勾选草稿，只返回确实发生变化的播单。
 *
 * @param playlists 服务器已确认的播单列表
 * @param selectedIds 抽屉内当前勾选的播单 ID 集合
 * @return 需要提交的新增或移除项，顺序与 [playlists] 一致
 */
internal fun computePlaylistDiffs(
    playlists: List<Playlist>,
    selectedIds: Set<String>,
): List<PlaylistMembershipDiff> =
    playlists.mapNotNull { playlist ->
        val confirmedAdded = playlist.added == true
        val wantedAdded = playlist.id in selectedIds
        if (confirmedAdded == wantedAdded) null
        else PlaylistMembershipDiff(playlist = playlist, targetAdded = wantedAdded)
    }

/** 单条播单保存失败明细。 */
internal data class PlaylistSaveFailure(
    val playlistId: String,
    val title: String,
)

/** 播单列表加载状态。 */
internal sealed interface PlaylistLoadState {
    data object Loading : PlaylistLoadState

    data object Ready : PlaylistLoadState

    data class Failed(val reason: UiText) : PlaylistLoadState
}

/** 点击「完成」或「重试」提交差量后的结果。 */
internal sealed interface PlaylistSaveOutcome {
    /** 正在保存或创建中，忽略重入调用。 */
    data object Busy : PlaylistSaveOutcome

    /** 本次打开未产生任何已提交或待提交的变化，未发起请求。 */
    data object NoChanges : PlaylistSaveOutcome

    /** 全部差量均已保存成功，[addedCount] 为保存后当前视频所在播单总数。 */
    data class Succeeded(val addedCount: Int) : PlaylistSaveOutcome

    /** 至少一个播单提交失败；成功项已立即生效，失败项记录在 [PlaylistPickerController.failedItems] 供重试。 */
    data object PartialFailure : PlaylistSaveOutcome
}

/** 新建播单结果。 */
internal sealed interface PlaylistCreateOutcome {
    /** 已有创建或保存请求在进行，忽略重入点击。 */
    data object Busy : PlaylistCreateOutcome

    /** 标题为空白，未发起请求。 */
    data object BlankTitle : PlaylistCreateOutcome

    /**
     * 播单创建成功。
     *
     * @property title 创建后的播单名称
     * @property addedCurrentVideo 是否已把当前视频加入该播单
     * @property addFailed 勾选了立即加入但加入请求失败
     */
    data class Created(
        val title: String,
        val addedCurrentVideo: Boolean,
        val addFailed: Boolean,
    ) : PlaylistCreateOutcome

    /** 创建播单接口本身失败。 */
    data class Failed(val reason: UiText) : PlaylistCreateOutcome
}

/**
 * 与具体页面 ViewModel 解耦的「保存到播单」状态控制器，仅依赖 [videoId] 与 [mediaRepo]。
 *
 * 维护服务器已确认播单列表 [playlists] 与抽屉内勾选草稿 [selectedIds] 两层状态：
 * 打开抽屉时按当前归属初始化草稿并静默拉取最新播单；勾选只改草稿不发请求；点「完成」仅提交差量，
 * 成功项即时生效并经 [onPlaylistsChanged] 同步调用方，失败项保留草稿并记录至 [failedItems] 供重试。
 *
 * @param videoId 目标视频 ID
 * @param mediaRepo 播单数据仓库
 * @param scope 协程作用域（主线程调度）
 * @param initialPlaylists 调用方已有缓存（例如详情页预拉结果），为空时打开先展示骨架屏
 * @param onPlaylistsChanged 服务器确认态发生变化时同步外部（用于刷新详情页「播单」按钮等）
 */
@Stable
internal class PlaylistPickerController(
    private val videoId: String,
    private val mediaRepo: MediaRepo,
    private val scope: CoroutineScope,
    initialPlaylists: List<Playlist> = emptyList(),
    private val onPlaylistsChanged: (List<Playlist>) -> Unit = {},
) {
    /** 服务器已确认的最新播单列表。 */
    var playlists by mutableStateOf(initialPlaylists)
        private set

    /** 抽屉内用户当前勾选的播单 ID 草稿集合。 */
    var selectedIds by mutableStateOf(confirmedIdsOf(initialPlaylists))
        private set

    var loadState by mutableStateOf<PlaylistLoadState>(
        if (initialPlaylists.isNotEmpty()) PlaylistLoadState.Ready else PlaylistLoadState.Loading
    )
        private set

    var isSaving by mutableStateOf(false)
        private set

    var isCreating by mutableStateOf(false)
        private set

    /** 最近一次保存中失败的播单列表；用户手动改回已确认态或重试成功后自动消去。 */
    var failedItems by mutableStateOf<List<PlaylistSaveFailure>>(emptyList())
        private set

    /** 抽屉内当前勾选的总数（含被搜索词暂时过滤掉的已勾选播单）。 */
    val selectedCount: Int
        get() = playlists.count { it.id in selectedIds }

    private var loadJob: Job? = null
    private var mutationVersion = 0L
    private var userEditedInSession = false
    private var committedAnyInSession = false

    /**
     * 打开抽屉时重置草稿为当前已确认归属，并向服务器刷新最新播单。
     *
     * @param latestKnown 调用方此刻已知的最新播单缓存
     */
    fun open(latestKnown: List<Playlist> = playlists) {
        if (isSaving || isCreating) return
        playlists = latestKnown
        selectedIds = confirmedIdsOf(latestKnown)
        failedItems = emptyList()
        userEditedInSession = false
        committedAnyInSession = false
        loadState =
            if (latestKnown.isNotEmpty()) PlaylistLoadState.Ready else PlaylistLoadState.Loading
        refresh(showLoading = latestKnown.isEmpty())
    }

    /** 加载失败时手动重试拉取播单列表。 */
    fun reload() {
        if (isSaving || isCreating) return
        refresh(showLoading = true)
    }

    /** 切换单个播单在抽屉草稿中的勾选状态，不发起网络请求。 */
    fun toggle(playlistId: String) {
        if (isSaving || isCreating) return
        val target = playlists.firstOrNull { it.id == playlistId } ?: return
        userEditedInSession = true
        val nextSelected =
            if (playlistId in selectedIds) selectedIds - playlistId else selectedIds + playlistId
        selectedIds = nextSelected
        val matchesConfirmed = (target.added == true) == (playlistId in nextSelected)
        if (matchesConfirmed && failedItems.any { it.playlistId == playlistId }) {
            failedItems = failedItems.filterNot { it.playlistId == playlistId }
        }
    }

    /**
     * 提交草稿相对服务器已确认态的差量变化。
     *
     * 每个变更项独立提交：成功项立刻更新 [playlists] 并回调 [onPlaylistsChanged]，
     * 失败项不改 [playlists] 且保留用户勾选草稿，再次调用即可只重试失败项。
     *
     * @return 本次提交结果（无变化、全成功、部分失败或忙碌忽略）
     */
    suspend fun saveChanges(): PlaylistSaveOutcome {
        if (isSaving || isCreating) return PlaylistSaveOutcome.Busy
        val diffs = computePlaylistDiffs(playlists, selectedIds)
        if (diffs.isEmpty()) {
            failedItems = emptyList()
            return if (committedAnyInSession) {
                PlaylistSaveOutcome.Succeeded(addedCount = playlists.count { it.added == true })
            } else {
                PlaylistSaveOutcome.NoChanges
            }
        }
        isSaving = true
        failedItems = emptyList()
        loadJob?.cancel()
        try {
            val failures =
                coroutineScope {
                    diffs
                        .map { diff ->
                            async {
                                val result =
                                    runAPICatching {
                                        // 沿用 MediaRepo 既有参数位次：首位 playlistId、次位 videoId
                                        if (diff.targetAdded) {
                                            mediaRepo.addVideoToPlaylist(diff.playlist.id, videoId)
                                        } else {
                                            mediaRepo.removeVideoFromPlaylist(
                                                diff.playlist.id,
                                                videoId,
                                            )
                                        }
                                    }
                                when (result) {
                                    is APIResult.Success -> {
                                        mutationVersion++
                                        committedAnyInSession = true
                                        playlists =
                                            applyPlaylistMembershipDelta(
                                                playlists = playlists,
                                                playlistId = diff.playlist.id,
                                                added = diff.targetAdded,
                                            )
                                        onPlaylistsChanged(playlists)
                                        null
                                    }
                                    is APIResult.Error ->
                                        PlaylistSaveFailure(
                                            playlistId = diff.playlist.id,
                                            title = diff.playlist.title,
                                        )
                                    is APIResult.Exception -> {
                                        if (result.exception is CancellationException) {
                                            throw result.exception
                                        }
                                        PlaylistSaveFailure(
                                            playlistId = diff.playlist.id,
                                            title = diff.playlist.title,
                                        )
                                    }
                                }
                            }
                        }
                        .awaitAll()
                        .filterNotNull()
                }
            failedItems = failures
            return if (failures.isEmpty()) {
                PlaylistSaveOutcome.Succeeded(addedCount = playlists.count { it.added == true })
            } else {
                PlaylistSaveOutcome.PartialFailure
            }
        } finally {
            isSaving = false
        }
    }

    /**
     * 新建播单；[addCurrentVideo] 为 true 时紧接着把当前视频加入新建播单。
     *
     * 同步阶段即置位 [isCreating]，重复点击或回车连击不会创建重复播单。
     *
     * @param title 新播单名称（自动去首尾空白）
     * @param addCurrentVideo 创建成功后是否立即加入当前视频
     * @return 创建结果（成功、空白拦截、失败或忙碌忽略）
     */
    suspend fun createPlaylist(title: String, addCurrentVideo: Boolean): PlaylistCreateOutcome {
        if (isCreating || isSaving) return PlaylistCreateOutcome.Busy
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return PlaylistCreateOutcome.BlankTitle

        isCreating = true
        loadJob?.cancel()
        try {
            val createResult = runAPICatching { mediaRepo.createPlaylist(trimmed) }
            val created =
                when (createResult) {
                    is APIResult.Success -> createResult.data
                    is APIResult.Error -> {
                        return PlaylistCreateOutcome.Failed(UiText.ApiError(createResult))
                    }
                    is APIResult.Exception -> {
                        if (createResult.exception is CancellationException) {
                            throw createResult.exception
                        }
                        return PlaylistCreateOutcome.Failed(
                            UiText.fromException(createResult.exception)
                        )
                    }
                }

            mutationVersion++
            if (!addCurrentVideo) {
                prependCreatedPlaylist(created.copy(added = false), selectInDraft = false)
                return PlaylistCreateOutcome.Created(
                    title = created.title,
                    addedCurrentVideo = false,
                    addFailed = false,
                )
            }

            val addResult = runAPICatching { mediaRepo.addVideoToPlaylist(created.id, videoId) }
            val addedOk =
                when (addResult) {
                    is APIResult.Success -> true
                    is APIResult.Error -> false
                    is APIResult.Exception -> {
                        if (addResult.exception is CancellationException) throw addResult.exception
                        false
                    }
                }

            mutationVersion++
            if (addedOk) {
                prependCreatedPlaylist(
                    created.copy(added = true, numVideos = maxOf(created.numVideos, 1)),
                    selectInDraft = true,
                )
            } else {
                prependCreatedPlaylist(created.copy(added = false), selectInDraft = false)
            }
            return PlaylistCreateOutcome.Created(
                title = created.title,
                addedCurrentVideo = addedOk,
                addFailed = !addedOk,
            )
        } finally {
            isCreating = false
        }
    }

    private fun refresh(showLoading: Boolean) {
        loadJob?.cancel()
        val requestVersion = mutationVersion
        if (showLoading) {
            loadState = PlaylistLoadState.Loading
        }
        loadJob =
            scope.launch {
                val result = runAPICatching { mediaRepo.getLightPlaylist(videoId) }
                when (result) {
                    is APIResult.Success -> {
                        if (requestVersion != mutationVersion || isSaving || isCreating) {
                            return@launch
                        }
                        val fetched = result.data
                        val previousConfirmed = confirmedIdsOf(playlists)
                        playlists = fetched
                        selectedIds =
                            if (!userEditedInSession) {
                                confirmedIdsOf(fetched)
                            } else {
                                // 保留用户正在抽屉里改动的勾选差量，同时纳入服务器上其他未动项的最新状态
                                val validIds = fetched.mapTo(mutableSetOf()) { it.id }
                                val userAdded = (selectedIds - previousConfirmed).intersect(validIds)
                                val userRemoved = previousConfirmed - selectedIds
                                (confirmedIdsOf(fetched) + userAdded) - userRemoved
                            }
                        loadState = PlaylistLoadState.Ready
                        onPlaylistsChanged(fetched)
                    }
                    is APIResult.Error -> {
                        if (playlists.isEmpty()) {
                            loadState = PlaylistLoadState.Failed(UiText.ApiError(result))
                        }
                    }
                    is APIResult.Exception -> {
                        if (result.exception is CancellationException) throw result.exception
                        if (playlists.isEmpty()) {
                            loadState =
                                PlaylistLoadState.Failed(UiText.fromException(result.exception))
                        }
                    }
                }
            }
    }

    private fun prependCreatedPlaylist(playlist: Playlist, selectInDraft: Boolean) {
        val rest = playlists.filterNot { it.id == playlist.id }
        playlists = listOf(playlist) + rest
        selectedIds =
            if (selectInDraft) selectedIds + playlist.id else selectedIds - playlist.id
        loadState = PlaylistLoadState.Ready
        onPlaylistsChanged(playlists)
    }

    private fun confirmedIdsOf(list: List<Playlist>): Set<String> =
        list.filter { it.added == true }.mapTo(mutableSetOf()) { it.id }
}
