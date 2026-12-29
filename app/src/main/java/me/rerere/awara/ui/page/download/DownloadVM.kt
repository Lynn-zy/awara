package me.rerere.awara.ui.page.download

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.util.Collections
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import me.rerere.awara.data.download.DownloadStorage
import me.rerere.awara.data.download.LocalVideoThumbnailGenerator
import me.rerere.awara.data.download.SafTreeWriteTarget
import me.rerere.awara.data.entity.DEFAULT_AVATAR_URL
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.data.entity.canLinkAuthor
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.SearchSort
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.di.AppDatabase
import me.rerere.awara.ui.component.common.UiState
import me.rerere.awara.ui.component.iwara.UiText
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class DownloadVM(
    private val appDatabase: AppDatabase,
    private val downloadStorage: DownloadStorage,
    private val userRepo: UserRepo,
    private val mediaRepo: MediaRepo,
) : ViewModel(), KoinComponent {
    private val appContext: Context by inject()
    var state by mutableStateOf(DownloadState())
        private set

    private var observeJob: Job? = null
    // 记录当前会话已尝试提取过本地封面的记录 ID，防止损坏视频重复解码死循环
    private val attemptedThumbnailKeys: MutableSet<String> =
        Collections.synchronizedSet(HashSet())
    private val thumbnailSemaphore = Semaphore(2)

    init {
        loadDownloadedItems()
    }

    /** 重新查询数据库后确认通知目标，不把页面尚未刷新的列表快照当作删除依据。 */
    suspend fun resolveFocusTarget(resourceId: String): DownloadFocusTarget? =
        withContext(Dispatchers.IO) {
            findDownloadFocusTarget(
                appDatabase.downloadDao().getDownloadedItems().first(),
                resourceId,
            )
        }

    fun loadDownloadedItems() {
        observeJob?.cancel()
        observeJob =
            viewModelScope.launch {
                appDatabase
                    .downloadDao()
                    .getDownloadedItems()
                    .onStart { state = state.copy(uiState = UiState.Loading) }
                    .catch { throwable ->
                        if (throwable is CancellationException) throw throwable
                        val reason =
                            throwable.localizedMessage?.takeIf { it.isNotBlank() }
                                ?: throwable.javaClass.simpleName
                        state =
                            state.copy(
                                uiState =
                                    UiState.Error(throwable = throwable, reason = UiText.Dynamic(reason))
                            )
                    }
                    .collect { items ->
                        state =
                            state.copy(
                                uiState = if (items.isEmpty()) UiState.Empty else UiState.Success,
                                items = items,
                            )
                        scheduleMissingLocalThumbnails(items)
                    }
            }
    }

    /**
     * 自动检查列表中缺失封面或本地缩略图已丢失的记录，后台低并发截取第 6 秒画面补齐封面。
     */
    private fun scheduleMissingLocalThumbnails(items: List<DownloadItem>) {
        for (item in items) {
            val thumb = item.thumbnail.trim()
            val needsLocalCover =
                thumb.isEmpty() ||
                    (thumb.startsWith("file://") &&
                        !LocalVideoThumbnailGenerator.isExistingLocalThumbnailUri(thumb))
            if (needsLocalCover) {
                healBrokenThumbnail(item)
            }
        }
    }

    /**
     * 当视频无封面或远程封面已失效（404）时，从本地视频截取第 6 秒关键帧并原子更新数据库封面字段。
     */
    fun healBrokenThumbnail(item: DownloadItem) {
        if (item.uri.isBlank()) return
        val attemptKey = "${item.id}:${item.thumbnail}"
        if (!attemptedThumbnailKeys.add(attemptKey)) return

        viewModelScope.launch(Dispatchers.IO) {
            thumbnailSemaphore.withPermit {
                val generatedUri =
                    LocalVideoThumbnailGenerator.generateAndSaveThumbnail(
                        context = appContext,
                        resourceId = item.resourceId,
                        videoUriString = item.uri,
                        knownDurationMs = item.durationMs,
                    ) ?: return@withPermit
                appDatabase
                    .downloadDao()
                    .compareAndSetThumbnail(
                        id = item.id,
                        expectedOldThumbnail = item.thumbnail,
                        newThumbnail = generatedUri,
                    )
            }
        }
    }

    /**
     * 将目标视频关联至已下载列表中已有的作者分组，更新数据库并在执行期间维护 `state.linkingAuthor` 状态。
     *
     * @param items 待关联的已下载视频集合（自动过滤不可手动关联条目）
     * @param group 目标已有作者分组
     * @param onSuccess 写库成功回调，参数为实际更新的记录数
     * @param onError 异常失败回调，参数为可读错误原因
     */
    fun linkItemsToExistingGroup(
        items: Collection<DownloadItem>,
        group: DownloadAuthorGroup,
        onSuccess: (updatedCount: Int) -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        if (group.isUnknownAuthor) return
        persistManualAuthor(
            items = items,
            authorId = group.authorId,
            authorName = group.authorName.ifBlank { group.authorId },
            authorAvatar = group.avatar.ifBlank { DEFAULT_AVATAR_URL },
            onSuccess = onSuccess,
            onError = onError,
        )
    }

    /**
     * 复用 Iwara 站内用户搜索与精确个人页查询，为关联作者弹窗提供可视化候选作者卡片列表。
     *
     * @param rawQuery 用户输入的昵称、`@username` 或个人主页链接
     * @param existingAuthors 当前已下载列表中已有的作者分组（无在线命中时用于兜底复用本地缓存资料）
     * @return 包含在线候选作者、匹配总数及可选兜底项的 [AuthorSearchResult]
     */
    suspend fun searchOnlineAuthors(
        rawQuery: String,
        existingAuthors: List<DownloadAuthorGroup>,
    ): AuthorSearchResult =
        withContext(Dispatchers.IO) {
            searchOnlineAuthorsForLink(
                rawQuery = rawQuery,
                existingAuthors = existingAuthors,
                searchUsers = { query ->
                    mediaRepo.searchUser(query = query, page = 0, sort = SearchSort.RELEVANCE)
                },
                fetchProfile = { username -> userRepo.getProfile(username) },
            )
        }

    /**
     * 将目标视频关联至用户已确认的在线作者或离线/已销号兜底作者，写入 Room 数据库并在期间维护 `state.linkingAuthor` 加载态。
     *
     * @param items 待关联的已下载视频集合（自动过滤不可手动关联条目）
     * @param author 用户勾选确认后的目标作者资料
     * @param onSuccess 写库成功回调，返回落库作者资料与实际更新条数
     * @param onError 写库异常回调，返回可读错误原因
     */
    fun linkItemsToResolvedAuthor(
        items: Collection<DownloadItem>,
        author: ResolvedManualAuthor,
        onSuccess: (resolved: ResolvedManualAuthor, updatedCount: Int) -> Unit = { _, _ -> },
        onError: (String) -> Unit = {},
    ) {
        persistManualAuthor(
            items = items,
            authorId = author.authorId,
            authorName = author.authorName.ifBlank { author.authorId },
            authorAvatar = author.authorAvatar.ifBlank { DEFAULT_AVATAR_URL },
            onSuccess = { updated -> onSuccess(author, updated) },
            onError = onError,
        )
    }

    private fun persistManualAuthor(
        items: Collection<DownloadItem>,
        authorId: String,
        authorName: String,
        authorAvatar: String,
        onSuccess: (updatedCount: Int) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (state.linkingAuthor) return
        val eligibleIds = items.filter { it.canLinkAuthor }.map { it.id }.distinct()
        if (eligibleIds.isEmpty()) return

        viewModelScope.launch {
            state = state.copy(linkingAuthor = true)
            try {
                val updated =
                    withContext(Dispatchers.IO) {
                        appDatabase
                            .downloadDao()
                            .updateManualAuthor(
                                ids = eligibleIds,
                                authorId = authorId,
                                authorName = authorName,
                                authorAvatar = authorAvatar,
                            )
                    }
                onSuccess(updated)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val reason =
                    e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                onError(reason)
            } finally {
                state = state.copy(linkingAuthor = false)
            }
        }
    }

    fun delete(
        items: Collection<DownloadItem>,
        onComplete: ((successIds: Set<Int>, failedIds: Set<Int>) -> Unit)? = null,
    ) {
        val targetItems = items.filter { it.id !in state.deletingIds }
        if (targetItems.isEmpty()) return
        val targetIds = targetItems.map { it.id }.toSet()
        // 调度前同步保护正在删除的 ID 并清空旧的待补授权请求，避免重复点击与旧状态残留
        state =
            state.copy(
                deletingIds = state.deletingIds + targetIds,
                pendingDeleteWritePermission = null,
            )

        viewModelScope.launch {
            val successIds = mutableSetOf<Int>()
            val failedIds = mutableSetOf<Int>()
            val permissionRetryItems = mutableListOf<DownloadItem>()
            var missingPermissionTarget: SafTreeWriteTarget? = null
            var lastError: String? = null

            try {
                for (item in targetItems) {
                    val rawUri = item.uri.trim()
                    val parsedUri = rawUri.takeIf { it.isNotEmpty() }?.let(Uri::parse)
                    // 同批次中属于已确认缺写权限目录的其余条目直接归入待补授权重试列表，避免重复失败 IPC
                    if (
                        missingPermissionTarget != null &&
                            parsedUri != null &&
                            downloadStorage.matchesSafTreeWriteTarget(
                                parsedUri,
                                missingPermissionTarget,
                            )
                    ) {
                        failedIds.add(item.id)
                        permissionRetryItems.add(item)
                        continue
                    }
                    try {
                        withContext(Dispatchers.IO) {
                            if (parsedUri != null) {
                                downloadStorage.delete(parsedUri)
                            }
                            // 文件删除成功后，即便外部取消也必须保证清理 Room 记录及本地缩略图文件
                            withContext(NonCancellable) {
                                appDatabase.downloadDao().deleteDownloadItem(item)
                                LocalVideoThumbnailGenerator.deleteThumbnailForResource(
                                    appContext,
                                    item.resourceId,
                                )
                            }
                        }
                        successIds.add(item.id)
                    } catch (e: CancellationException) {
                        // 协程取消信号不可吞咽
                        throw e
                    } catch (e: SecurityException) {
                        failedIds.add(item.id)
                        val missingTarget =
                            parsedUri?.let { uri ->
                                withContext(Dispatchers.IO) {
                                    downloadStorage.findMissingSafWriteTarget(uri)
                                }
                            }
                        if (missingTarget != null && missingPermissionTarget == null) {
                            missingPermissionTarget = missingTarget
                            permissionRetryItems.add(item)
                        } else {
                            lastError =
                                e.localizedMessage?.takeIf { it.isNotBlank() }
                                    ?: e.javaClass.simpleName
                        }
                    } catch (e: Exception) {
                        // 逐项独立失败记录，保留文件与记录以便重试
                        failedIds.add(item.id)
                        lastError =
                            e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                    }
                }
            } finally {
                val pendingPermission =
                    missingPermissionTarget?.let { target ->
                        PendingDeleteWritePermission(
                            target = target,
                            items = permissionRetryItems.toList(),
                        )
                    }
                state =
                    state.copy(
                        deletingIds = state.deletingIds - targetIds,
                        deleteError = lastError ?: state.deleteError,
                        pendingDeleteWritePermission =
                            pendingPermission ?: state.pendingDeleteWritePermission,
                    )
                onComplete?.invoke(successIds, failedIds)
            }
        }
    }

    fun clearDeleteError() {
        state = state.copy(deleteError = null)
    }

    /** 清除因 SAF 目录缺少写入权限而挂起的删除补授权请求。 */
    fun clearPendingDeleteWritePermission() {
        state = state.copy(pendingDeleteWritePermission = null)
    }

    /**
     * 删除本地 SAF 视频时缺少目录写入权限的待补授权请求。
     *
     * @property target 需要通过系统选择器补授读写权限的 SAF 目录信息
     * @property items 授权成功后将自动重试删除的下载记录列表
     */
    data class PendingDeleteWritePermission(
        val target: SafTreeWriteTarget,
        val items: List<DownloadItem>,
    )

    data class DownloadState(
        val uiState: UiState = UiState.Loading,
        val items: List<DownloadItem> = emptyList(),
        val deletingIds: Set<Int> = emptySet(),
        val deleteError: String? = null,
        val pendingDeleteWritePermission: PendingDeleteWritePermission? = null,
        val linkingAuthor: Boolean = false,
    )
}
