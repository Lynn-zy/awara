package me.rerere.awara.ui.page.search

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Tag
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.SearchSort
import me.rerere.awara.data.repo.SearchType
import me.rerere.awara.data.search.SearchDateRange
import me.rerere.awara.data.search.composeIwaraSearchQuery
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.source.onSuccess
import me.rerere.awara.data.source.runAPICatching
import me.rerere.awara.ui.component.common.UiState
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.iwara.RefreshRunner
import me.rerere.compose_setting.preference.mmkvPreference

private const val SEARCH_EXACT_MATCH_KEY = "search.exact_match"
private const val TAG_SUGGESTION_DEBOUNCE_MS = 250L

class SearchVM
private constructor(
    savedStateHandle: SavedStateHandle,
    private val mediaRepo: MediaRepo,
    readExactMatch: () -> Boolean,
    private val writeExactMatch: (Boolean) -> Unit,
) : ViewModel() {
    constructor(
        savedStateHandle: SavedStateHandle,
        mediaRepo: MediaRepo,
    ) : this(
        savedStateHandle = savedStateHandle,
        mediaRepo = mediaRepo,
        readExactMatch = { mmkvPreference.getBoolean(SEARCH_EXACT_MATCH_KEY, true) },
        writeExactMatch = { enabled -> mmkvPreference.putBoolean(SEARCH_EXACT_MATCH_KEY, enabled) },
    )

    var state by mutableStateOf(SearchState(exactMatch = readExactMatch()))
        private set

    var query by mutableStateOf("")
        private set

    private val searchRunner =
        RefreshRunner<SearchResultPayload>(viewModelScope, fallbackErrorResId = R.string.unknown_error)

    private var remoteTagSuggestJob: Job? = null

    init {
        val initialTag = savedStateHandle.get<String>("tag")?.trim()?.takeIf { it.isNotEmpty() }
        if (initialTag != null) {
            state =
                state.copy(
                    searchType = SearchType.VIDEO,
                    selectedTags = listOf(initialTag),
                    sort = SearchType.VIDEO.defaultSort(isPureTagList = true),
                )
            search(force = true)
        }
    }

    /**
     * 判断给定条件是否处于纯标签列表模式（仅选标签、无关键词、无日期范围），
     * 该模式走列表接口并支持热门/人气排序。
     *
     * @param searchType 搜索目标类别
     * @param selectedTags 已选标签 ID 列表
     * @param rawQuery 自由文本关键词
     * @param dateRange 发布/注册日期范围
     * @return 为纯标签列表模式时返回 `true`
     */
    fun isPureTagListDraft(
        searchType: SearchType = state.searchType,
        selectedTags: List<String> = state.selectedTags,
        rawQuery: String = query,
        dateRange: SearchDateRange = state.dateRange,
    ): Boolean =
        searchType.supportsTags &&
            selectedTags.isNotEmpty() &&
            rawQuery.isBlank() &&
            dateRange.isEmpty

    /**
     * 返回当前草稿条件下合法的排序方式列表。
     *
     * @return 当前模式支持的排序枚举列表
     */
    fun availableSorts(): List<SearchSort> =
        state.searchType.availableSorts(isPureTagList = isPureTagListDraft())

    /**
     * 检查当前草稿是否存在至少一项有效检索条件（关键词、标签或日期范围）。
     *
     * @return 存在有效条件返回 `true`
     */
    fun hasActiveCriteria(): Boolean {
        val effectiveTags = if (state.searchType.supportsTags) state.selectedTags else emptyList()
        return query.isNotBlank() || effectiveTags.isNotEmpty() || !state.dateRange.isEmpty
    }

    /**
     * 执行视频、图片或用户检索：
     * - 纯标签（无关键词且无日期范围）走 `/videos?tags=...` 或 `/images?tags=...` 以保留热门/人气排序；
     * - 含关键词或日期范围（可同时叠加标签）走 `/search` 并拼装花括号筛选语法。
     *
     * 手势刷新失败时恢复旧状态保留原列表，非手势失败发布可重试错误。
     *
     * @param force 是否取消在途请求强制重发
     * @param refresh 是否为下拉手势刷新
     * @return 请求协程句柄；当前无有效查询条件时返回 `null`
     */
    fun search(force: Boolean = false, refresh: Boolean = false): Deferred<RefreshResult>? {
        val requestedType = state.searchType
        val requestedTags = if (requestedType.supportsTags) state.selectedTags else emptyList()
        val requestedKeyword = query.trim()
        val requestedDateRange = state.dateRange
        if (requestedKeyword.isEmpty() && requestedTags.isEmpty() && requestedDateRange.isEmpty) {
            return null
        }

        val pureTagList = isPureTagListDraft(requestedType, requestedTags, requestedKeyword, requestedDateRange)
        val requestedExactMatch = state.exactMatch
        val composedQuery =
            if (pureTagList) {
                ""
            } else {
                composeIwaraSearchQuery(
                    keyword = requestedKeyword,
                    tags = requestedTags,
                    dateRange = requestedDateRange,
                    exactMatch = requestedExactMatch,
                )
            }
        // 诸如仅输入单个孤立双引号在精确匹配剥离后可能变为空串，避免发出空 /search 请求。
        if (!pureTagList && composedQuery.isEmpty()) {
            return null
        }

        val requestedSort = normalizeSort(requestedType, pureTagList, state.sort)
        val requestedPage = state.page - 1
        val snapshot = state

        return searchRunner.run(
            force = force,
            refresh = refresh,
            onStart = {
                if (!refresh) {
                    state = state.copy(uiState = UiState.Loading, sort = requestedSort)
                }
            },
            request = {
                if (pureTagList) {
                    when (requestedType) {
                        SearchType.VIDEO ->
                            SearchResultPayload.Videos(
                                mediaRepo.searchVideosByTags(
                                    tags = requestedTags,
                                    page = requestedPage,
                                    sort = requestedSort,
                                )
                            )
                        SearchType.IMAGE ->
                            SearchResultPayload.Images(
                                mediaRepo.searchImagesByTags(
                                    tags = requestedTags,
                                    page = requestedPage,
                                    sort = requestedSort,
                                )
                            )
                        SearchType.USER -> error("用户搜索不支持纯标签列表查询")
                    }
                } else {
                    when (requestedType) {
                        SearchType.VIDEO ->
                            SearchResultPayload.Videos(
                                mediaRepo.searchVideo(composedQuery, requestedPage, requestedSort)
                            )
                        SearchType.IMAGE ->
                            SearchResultPayload.Images(
                                mediaRepo.searchImage(composedQuery, requestedPage, requestedSort)
                            )
                        SearchType.USER ->
                            SearchResultPayload.Users(
                                mediaRepo.searchUser(composedQuery, requestedPage, requestedSort)
                            )
                    }
                }
            },
            onSuccess = { payload ->
                state =
                    when (payload) {
                        is SearchResultPayload.Videos ->
                            state.copy(
                                uiState =
                                    if (payload.pager.results.isEmpty()) UiState.Empty
                                    else UiState.Success,
                                count = payload.pager.count,
                                videoList = payload.pager.results,
                                loadedPage = requestedPage + 1,
                                loadedSearchType = requestedType,
                            )
                        is SearchResultPayload.Images ->
                            state.copy(
                                uiState =
                                    if (payload.pager.results.isEmpty()) UiState.Empty
                                    else UiState.Success,
                                count = payload.pager.count,
                                imageList = payload.pager.results,
                                loadedPage = requestedPage + 1,
                                loadedSearchType = requestedType,
                            )
                        is SearchResultPayload.Users ->
                            state.copy(
                                uiState =
                                    if (payload.pager.results.isEmpty()) UiState.Empty
                                    else UiState.Success,
                                count = payload.pager.count,
                                userList = payload.pager.results,
                                loadedPage = requestedPage + 1,
                                loadedSearchType = requestedType,
                            )
                    }
            },
            onFailure = { isRefresh, uiText, throwable ->
                state =
                    if (isRefresh) {
                        state.copy(
                            uiState = snapshot.uiState,
                            count = snapshot.count,
                            videoList = snapshot.videoList,
                            imageList = snapshot.imageList,
                            userList = snapshot.userList,
                        )
                    } else {
                        state.copy(
                            uiState =
                                UiState.Error(
                                    throwable = throwable,
                                    message = { Text(uiText.asString()) },
                                )
                        )
                    }
            },
        )
    }

    /** 主动提交搜索，取消前次在途请求并从第 1 页重新检索当前草稿条件。 */
    fun submitSearch() {
        if (!hasActiveCriteria()) return
        cancelRemoteTagSuggestions()
        state = state.copy(page = 1)
        search(force = true)
    }

    /**
     * 更新输入框草稿文本并同步归一化排序；不自动发起主搜索请求。
     *
     * @param newQuery 输入框最新完整文本
     */
    fun updateQuery(newQuery: String) {
        query = newQuery
        val nextSort = normalizeSort(state.searchType, isPureTagListDraft(), state.sort)
        if (state.sort != nextSort) {
            state = state.copy(sort = nextSort)
        }
    }

    /**
     * 按当前活跃联想词条防抖请求 `/autocomplete/tags` 远端补全。
     *
     * 切换到新词条时立即清空旧词的远端建议列表，避免防抖期间或网络失败时串显过期候选。
     *
     * @param suggestToken 从输入中提取出的活跃候选词条；为空或当前类别不支持标签时取消并清空远端候选
     */
    fun requestRemoteTagSuggestions(suggestToken: String) {
        val cleanToken = if (state.searchType.supportsTags) suggestToken.trim() else ""
        if (cleanToken.isEmpty()) {
            cancelRemoteTagSuggestions()
            return
        }
        if (
            cleanToken == state.remoteTagSuggestionsToken &&
                (state.remoteTagSuggestionsLoading || state.remoteTagSuggestions.isNotEmpty())
        ) {
            return
        }
        remoteTagSuggestJob?.cancel()
        state =
            state.copy(
                remoteTagSuggestions = emptyList(),
                remoteTagSuggestionsToken = cleanToken,
                remoteTagSuggestionsLoading = true,
            )
        remoteTagSuggestJob =
            viewModelScope.launch {
                try {
                    delay(TAG_SUGGESTION_DEBOUNCE_MS)
                    runAPICatching { mediaRepo.getTagsSuggestions(cleanToken) }
                        .onSuccess { pager ->
                            if (state.remoteTagSuggestionsToken == cleanToken) {
                                state = state.copy(remoteTagSuggestions = pager.results)
                            }
                        }
                } catch (e: CancellationException) {
                    throw e
                } finally {
                    if (isActive && state.remoteTagSuggestionsToken == cleanToken) {
                        state = state.copy(remoteTagSuggestionsLoading = false)
                    }
                }
            }
    }

    /**
     * 插入标签芯片到输入框并仅保留前置关键词文本；不自动发起网络请求，等待用户统一点击搜索。
     *
     * @param tagId 选中的原始标签 ID
     * @param retainedPrefix 消费掉当前联想词条后应保留在输入框中的前置文本
     */
    fun insertTag(tagId: String, retainedPrefix: String = "") {
        if (!state.searchType.supportsTags) return
        val cleanId = tagId.trim()
        if (cleanId.isEmpty()) return
        cancelRemoteTagSuggestions()
        query = retainedPrefix
        val nextTags =
            if (cleanId in state.selectedTags) state.selectedTags
            else state.selectedTags + cleanId
        val nextSort =
            normalizeSort(
                searchType = state.searchType,
                isPureTagList = isPureTagListDraft(selectedTags = nextTags, rawQuery = retainedPrefix),
                currentSort = state.sort,
            )
        state = state.copy(selectedTags = nextTags, sort = nextSort)
    }

    /** 从输入框移除指定标签芯片；不自动发起网络请求。 */
    fun removeTag(tagId: String) {
        if (tagId !in state.selectedTags) return
        val nextTags = state.selectedTags.filterNot { it == tagId }
        val nextSort =
            normalizeSort(
                searchType = state.searchType,
                isPureTagList = isPureTagListDraft(selectedTags = nextTags),
                currentSort = state.sort,
            )
        state = state.copy(selectedTags = nextTags, sort = nextSort)
    }

    /** 删除输入框中最后一个标签芯片（用于空输入退格快捷删除）；不自动发起网络请求。 */
    fun removeLastTag() {
        val lastTag = state.selectedTags.lastOrNull() ?: return
        removeTag(lastTag)
    }

    /** 一键清空输入框中的自由文本与已选标签芯片；不自动发起网络请求。 */
    fun clearInputAndTags() {
        cancelRemoteTagSuggestions()
        query = ""
        val nextSort =
            normalizeSort(
                searchType = state.searchType,
                isPureTagList = false,
                currentSort = state.sort,
            )
        state = state.copy(selectedTags = emptyList(), sort = nextSort)
    }

    /** 更新发布/注册日期范围筛选条件；不自动发起网络请求，非法起止顺序将被忽略。 */
    fun updateDateRange(dateRange: SearchDateRange) {
        if (!dateRange.isValid) return
        val nextSort =
            normalizeSort(
                searchType = state.searchType,
                isPureTagList = isPureTagListDraft(dateRange = dateRange),
                currentSort = state.sort,
            )
        state = state.copy(dateRange = dateRange, sort = nextSort)
    }

    /** 切换中日文关键词精确匹配开关并持久化；若当前已有搜索会话且含关键词则立即从第 1 页刷新。 */
    fun toggleExactMatch() {
        val nextEnabled = !state.exactMatch
        writeExactMatch(nextEnabled)
        val shouldRefresh = state.uiState != UiState.Initial && query.isNotBlank()
        state = state.copy(exactMatch = nextEnabled, page = if (shouldRefresh) 1 else state.page)
        if (shouldRefresh) {
            search(force = true)
        }
    }

    /**
     * 切换搜索目标类别（视频/图片/用户），切到用户时清除不支持的标签芯片并归一化排序。
     *
     * @param type 目标搜索类别
     */
    fun updateSearchType(type: SearchType) {
        if (state.searchType == type) return
        cancelRemoteTagSuggestions()
        val nextTags = if (type.supportsTags) state.selectedTags else emptyList()
        val nextPureTagList = isPureTagListDraft(searchType = type, selectedTags = nextTags)
        val nextSort = normalizeSort(type, nextPureTagList, state.sort)
        val hasActiveSearch = state.uiState != UiState.Initial
        val canSearchNow = query.isNotBlank() || nextTags.isNotEmpty() || !state.dateRange.isEmpty
        if (hasActiveSearch && canSearchNow) {
            state =
                state.copy(
                    searchType = type,
                    selectedTags = nextTags,
                    sort = nextSort,
                    page = 1,
                )
            search(force = true)
        } else {
            searchRunner.cancel()
            state =
                state.copy(
                    searchType = type,
                    selectedTags = nextTags,
                    sort = nextSort,
                    page = 1,
                    loadedSearchType = null,
                    loadedPage = null,
                    uiState = UiState.Initial,
                    count = 0,
                    videoList = emptyList(),
                    imageList = emptyList(),
                    userList = emptyList(),
                )
        }
    }

    /**
     * 切换排序方式并回到第 1 页；仅在已有搜索会话且当前条件有效时自动刷新。
     *
     * @param sort 目标排序方式
     */
    fun updateSort(sort: SearchSort) {
        val allowed = availableSorts()
        if (sort !in allowed || state.sort == sort) return
        state = state.copy(sort = sort, page = 1)
        if (state.uiState != UiState.Initial && hasActiveCriteria()) {
            search(force = true)
        }
    }

    /**
     * 跳转到指定 1 基页码并立即重新检索；当前无有效检索条件时忽略翻页避免页码与结果脱节。
     *
     * @param page 目标 1 基页码
     */
    fun jumpToPage(page: Int) {
        if (page == state.page || !hasActiveCriteria()) return
        state = state.copy(page = page)
        search(force = true)
    }

    private fun cancelRemoteTagSuggestions() {
        remoteTagSuggestJob?.cancel()
        if (
            state.remoteTagSuggestions.isNotEmpty() ||
                state.remoteTagSuggestionsToken.isNotEmpty() ||
                state.remoteTagSuggestionsLoading
        ) {
            state =
                state.copy(
                    remoteTagSuggestions = emptyList(),
                    remoteTagSuggestionsToken = "",
                    remoteTagSuggestionsLoading = false,
                )
        }
    }

    private fun normalizeSort(
        searchType: SearchType,
        isPureTagList: Boolean,
        currentSort: SearchSort,
    ): SearchSort {
        val allowed = searchType.availableSorts(isPureTagList = isPureTagList)
        return if (currentSort in allowed) currentSort else searchType.defaultSort(isPureTagList)
    }

    private sealed interface SearchResultPayload {
        data class Videos(val pager: Pager<Video>) : SearchResultPayload

        data class Images(val pager: Pager<Image>) : SearchResultPayload

        data class Users(val pager: Pager<User>) : SearchResultPayload
    }

    data class SearchState(
        val uiState: UiState = UiState.Initial,
        val searchType: SearchType = SearchType.VIDEO,
        val selectedTags: List<String> = emptyList(),
        val dateRange: SearchDateRange = SearchDateRange.EMPTY,
        val exactMatch: Boolean = true,
        val sort: SearchSort = SearchSort.RELEVANCE,
        val remoteTagSuggestions: List<Tag> = emptyList(),
        val remoteTagSuggestionsToken: String = "",
        val remoteTagSuggestionsLoading: Boolean = false,
        val loadedSearchType: SearchType? = null,
        val count: Int = 0,
        val page: Int = 1,
        val loadedPage: Int? = null,
        val videoList: List<Video> = emptyList(),
        val imageList: List<Image> = emptyList(),
        val userList: List<User> = emptyList(),
    )

    companion object {
        /** 供单元测试注入内存偏好存储的构造入口，不暴露给生产 Koin 容器。 */
        internal fun createForTest(
            savedStateHandle: SavedStateHandle = SavedStateHandle(),
            mediaRepo: MediaRepo,
            readExactMatch: () -> Boolean = { true },
            writeExactMatch: (Boolean) -> Unit = {},
        ): SearchVM =
            SearchVM(
                savedStateHandle = savedStateHandle,
                mediaRepo = mediaRepo,
                readExactMatch = readExactMatch,
                writeExactMatch = writeExactMatch,
            )
    }
}
