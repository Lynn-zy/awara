package me.rerere.awara.ui.component.iwara

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.data.source.APIResult
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.source.runAPICatching
import me.rerere.awara.data.source.stringResource
import me.rerere.awara.data.source.stringResourceOfError
import me.rerere.awara.ui.component.common.UiState
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult

/**
 * 界面提示文案抽象，支持资源字符串、动态异常文本及 API 错误本地化，避免 ViewModel 硬编码语种文本。
 */
sealed interface UiText {
    data class Resource(@StringRes val resId: Int, val args: List<Any> = emptyList()) : UiText

    data class Dynamic(val value: String) : UiText

    data class ApiError(val error: APIResult.Error) : UiText

    @Composable
    @ReadOnlyComposable
    fun asString(): String =
        when (this) {
            is Resource ->
                if (args.isEmpty()) stringResource(resId)
                else stringResource(resId, *args.toTypedArray())
            is Dynamic -> value
            is ApiError -> stringResource(error)
        }

    fun asString(context: Context): String =
        when (this) {
            is Resource ->
                if (args.isEmpty()) context.getString(resId)
                else context.getString(resId, *args.toTypedArray())
            is Dynamic -> value
            is ApiError -> context.stringResourceOfError(error)
        }

    companion object {
        /** 将运行期异常映射为优先保留详细提示、无详情时回退资源文本的 `UiText`。 */
        fun fromException(
            throwable: Throwable,
            @StringRes fallbackResId: Int = R.string.unknown_error,
        ): UiText =
            when {
                throwable is LocalizedException -> Resource(throwable.resId, throwable.args)
                !throwable.localizedMessage.isNullOrBlank() -> Dynamic(throwable.localizedMessage!!)
                !throwable.message.isNullOrBlank() -> Dynamic(throwable.message!!)
                else -> Resource(fallbackResId)
            }
    }
}

/** 携带明确本地化资源 ID 与可选格式化参数的受控异常，用于在 ViewModel 业务校验中传递提示资源而无需依赖 Context。 */
class LocalizedException(
    @StringRes val resId: Int,
    val args: List<Any> = emptyList(),
) : RuntimeException()

/** 按服务端总条数与每页条数向上取整计算最大页码；页大小非法或无数据时返回 0。 */
fun calculateMaxPage(total: Int, limit: Int): Int =
    if (limit <= 0 || total <= 0) 0 else (total + limit - 1) / limit

/**
 * 统一服务端分页列表状态载体：维护条目录目、当前页码、每页条数、总数量、已提交加载页及 UI 状态。
 *
 * @param page 分页模式下是用户要看的页，翻页请求还没回来时已经是目标页；瀑布模式下是已经接上的最后一页
 * @param total 现在的条件下一共多少条，还不知道时为 0
 * @param loadedPage [items] 来自哪一页；换了排序、筛选等条件，旧内容不再对应任何一页时为 `null`
 * @param allowProbeBeyondMaxPage 服务端仅探测到“当前页 + 1”估算总数时为 true，
 *   允许对超出当前 `maxPage` 的跳转执行“先探测再切页”，返回空列表时留在原页并提示无效页码。
 * @param probeTarget 正在探测的超出 `maxPage` 的页码（期间保持当前页与原列表不变），没有探测时为 `null`
 * @param tail 瀑布模式下列表末尾的状态；分页模式不使用
 * @param batch 每换一批内容加一，界面据此回到列表开头；瀑布接上下一页时不变
 * @param batchEntrance 最近一批内容是怎么换上来的，界面据此决定从哪一侧出现
 */
data class PagedFeedState<T>(
    val items: List<T> = emptyList(),
    val page: Int = 1,
    val limit: Int = 32,
    val total: Int = 0,
    val loadedPage: Int? = null,
    val uiState: UiState = UiState.Initial,
    val allowProbeBeyondMaxPage: Boolean = false,
    val probeTarget: Int? = null,
    val mode: BrowseMode = BrowseMode.Paged,
    val tail: FeedTail = FeedTail.Ready,
    val batch: Int = 0,
    val batchEntrance: BatchEntrance = BatchEntrance.InPlace,
) {
    /** 当前依据服务端返回估算或精确计算出的最大页码。 */
    val maxPage: Int
        get() = calculateMaxPage(total = total, limit = limit)

    /** 用户要去的页，包括还没确认存在的页。页码条显示它，连续点箭头时也从它往后数。 */
    val targetPage: Int
        get() = probeTarget ?: page

    /** 是否正在换到另一页，下拉刷新当前页时为 `false`。 */
    val isTurningPage: Boolean
        get() = probeTarget != null || (uiState == UiState.Loading && page != loadedPage)

    /** 当前条件下还没有任何内容：刚打开、换了条件、失败后重试。这时 [items] 可能还是旧条件的，不能显示。 */
    val waitsForFirstBatch: Boolean
        get() = loadedPage == null && (uiState == UiState.Initial || uiState == UiState.Loading)

    /** 瀑布模式滑到接近末尾时是否应当自动加载下一页。 */
    val loadsNextAutomatically: Boolean
        get() =
            mode == BrowseMode.Waterfall && uiState == UiState.Success && tail == FeedTail.Ready
}

/** 一批新内容是怎么换上来的。 */
enum class BatchEntrance {
    /** 刷新、换条件、切换浏览方式，没有前后之分 */
    InPlace,

    /** 往后翻页 */
    FromNextPage,

    /** 往前翻页 */
    FromPreviousPage,
}

/**
 * 通用协程异步加载与下拉刷新执行器：
 * 统一封装任务互斥/强制取消、`runAPICatching`、`CancellationException` 透传以及错误文案归一。
 */
class RefreshRunner<R>(
    private val scope: CoroutineScope,
    @StringRes private val fallbackErrorResId: Int = R.string.unknown_error,
) {
    private var activeJob: Job? = null

    val isRunning: Boolean
        get() = activeJob?.isActive == true

    /**
     * 启动一次请求；若已有任务运行且 `force = false`，返回 `null` 由上层映射为 `RefreshResult.Ignored`。
     */
    fun run(
        force: Boolean = false,
        refresh: Boolean = false,
        onStart: () -> Unit = {},
        request: suspend () -> R,
        onSuccess: (R) -> Unit,
        onFailure: (refresh: Boolean, uiText: UiText, throwable: Throwable?) -> Unit,
        mapApiError: (APIResult.Error) -> UiText = { UiText.ApiError(it) },
        onFinally: () -> Unit = {},
    ): Deferred<RefreshResult>? {
        if (isRunning) {
            if (!force) return null
            activeJob?.cancel()
        }
        // 先登记再启动：请求可能立刻完成，并在回调里发起新的请求
        val deferred =
            scope.async(start = CoroutineStart.LAZY) {
                try {
                    onStart()
                    val result = runAPICatching { request() }
                    currentCoroutineContext().ensureActive()
                    when (result) {
                        is APIResult.Success -> {
                            onSuccess(result.data)
                            RefreshResult.Success
                        }

                        is APIResult.Error -> {
                            val uiText = mapApiError(result)
                            onFailure(refresh, uiText, null)
                            RefreshResult.Failure { Text(uiText.asString()) }
                        }

                        is APIResult.Exception -> {
                            val exception = result.exception
                            if (exception is CancellationException) throw exception
                            val uiText = UiText.fromException(exception, fallbackErrorResId)
                            onFailure(refresh, uiText, exception)
                            RefreshResult.Failure { Text(uiText.asString()) }
                        }
                    }
                } finally {
                    onFinally()
                }
            }
        activeJob = deferred
        deferred.start()
        return deferred
    }

    /** 取消当前进行中的请求，防止重置条件后旧响应回写页面状态。 */
    fun cancel() {
        activeJob?.cancel()
        activeJob = null
    }
}

private val PROBE_INVALID_PAGE_HTTP_STATUSES = setOf(400, 404, 422)

/** 恢复瀑布列表时一次同时请求这么多页，免得一下子发出太多请求 */
private const val PAGES_AT_ONCE = 5

/** 瀑布模式连续几页没有可显示的内容时停止自动加载 */
private const val MAX_HIDDEN_PAGES_IN_ROW = 3

/**
 * 共享服务端分页加载器，同时支持分页和瀑布两种浏览方式。
 *
 * 同一时间只有一个请求有效，新的操作会取消还没回来的旧请求。
 * 下拉刷新失败时回滚至旧列表与旧状态并抛出 `RefreshResult.Failure`；常规加载失败切换为 `UiState.Error`。
 *
 * @param fetchPage 请求某一页，页码从 1 开始
 * @param onSuccess 每次请求成功并更新列表后调用
 * @param onRefreshFailed 下拉刷新失败、恢复成旧列表后调用，给要自己提示的页面用
 * @param waterfall 支持瀑布的列表传入；不传时固定为分页
 */
class PagedListLoader<T>(
    scope: CoroutineScope,
    @StringRes fallbackErrorResId: Int = R.string.load_failed,
    private val getState: () -> PagedFeedState<T>,
    private val updateState: (PagedFeedState<T>) -> Unit,
    private val fetchPage: suspend (page: Int) -> Pager<T>,
    private val onSuccess: ((Pager<T>) -> Unit)? = null,
    private val onRefreshFailed: ((UiText) -> Unit)? = null,
    private val waterfall: WaterfallOptions<T>? = null,
) {
    private val runner = RefreshRunner<Pager<T>>(scope, fallbackErrorResId)
    private var probeGeneration = 0L

    /** 瀑布模式下，最近连续几页没有带来可显示的内容 */
    private var hiddenPagesInRow = 0

    /** 瀑布模式重新加载时，从第 1 页一直加载到第几页 */
    private var resumedPages = 1

    /** 瀑布列表开头有多少条来自第 1 页；私享或已删除的作品会让一页不满 */
    private var firstPageSize = 0

    init {
        if (waterfall != null) {
            switchMode(waterfall.mode.value)
            scope.launch { waterfall.mode.collect(::switchMode) }
        }
    }

    /**
     * 分页模式加载当前页，瀑布模式从第 1 页重新加载，[resume] 失败后重试时仍然加载到原来那一页。
     *
     * 已有请求在路上且 `force = false` 时忽略并返回 `null`，但下拉刷新可以打断瀑布正在加载的下一页。
     *
     * @param refresh 下拉刷新时为 `true`：失败后保留现有列表并通过 `RefreshResult.Failure` 反馈提示。
     *   屏幕上没有加载完的内容时（正在加载或加载失败），和重试一样处理
     */
    fun load(force: Boolean = false, refresh: Boolean = false): Deferred<RefreshResult>? {
        val current = getState()
        val interruptsNextPage = refresh && current.tail == FeedTail.Loading
        if (runner.isRunning && !force && !interruptsNextPage) return null
        val targetPage =
            if (current.mode == BrowseMode.Waterfall) resumedPages else current.page
        val keepsList = refresh && current.isSettled
        return loadBatch(targetPage, refresh = keepsList, keepsLoadedPage = keepsList)
    }

    /**
     * 跳转至目标页码；页码非法、与当前页相同或处于瀑布模式时忽略。
     *
     * 翻页请求没回来时又翻回正显示着的那一页，会取消请求并直接恢复，返回 `null`。
     *
     * 在 `allowProbeBeyondMaxPage` 模式下，当目标页超出当前估算 `maxPage` 时，
     * 仅在确认存在下一页（`maxPage` 大于正显示着的页）的前提下执行“先探测再切页”，
     * 目标页为空列表或参数越界时留在原页并返回失败提示。
     */
    fun jumpPage(targetPage: Int): Deferred<RefreshResult>? {
        val current = getState()
        if (current.mode == BrowseMode.Waterfall) return null
        if (targetPage < 1 || targetPage == current.targetPage) return null
        if (targetPage == current.loadedPage) {
            returnToLoadedPage(targetPage)
            return null
        }
        if (current.allowProbeBeyondMaxPage && targetPage > current.maxPage) {
            // 总页数是加载 loadedPage 时估算的，翻页途中不能拿目标页来比
            if (current.maxPage <= (current.loadedPage ?: current.page)) {
                val invalidText =
                    UiText.Resource(R.string.pagination_invalid_page, listOf(targetPage.toString()))
                return CompletableDeferred(RefreshResult.Failure { Text(invalidText.asString()) })
            }
            return probeJumpPage(targetPage)
        }
        // 旧的一页留到新的到了再换；加载失败时屏幕上已经没有旧的一页，不能再摆出来
        val keepsLoadedPage = current.uiState !is UiState.Error
        return loadBatch(targetPage, refresh = false, keepsLoadedPage = keepsLoadedPage)
    }

    /** 放弃路上的请求，它的结果不会再写进状态。加载状态留在原样，由调用方接着换掉。 */
    fun cancel() {
        probeGeneration++
        runner.cancel()
    }

    /** 重置回第 1 页并强制重新加载（如切换排序、过滤条件或订阅类型时调用）。原来的总数不再对应新条件，一起清掉。 */
    fun reloadFromFirstPage(): Deferred<RefreshResult>? {
        updateState(getState().copy(total = 0))
        return resume(1)
    }

    /**
     * 从第 [page] 页接着看：第一次加载，或者应用被系统回收后恢复。
     *
     * 瀑布模式把前面几页也一起加载，全到了再显示，列表才回得到原来的位置。
     */
    fun resume(page: Int): Deferred<RefreshResult>? {
        resumedPages = page
        return loadBatch(page, refresh = false, keepsLoadedPage = false)
    }

    /**
     * 瀑布模式接上下一页，每次只加载一页。
     *
     * 滑到接近末尾、点「重试」和点「继续加载」都调用这里。没有下一页、正在加载或处于分页模式时忽略并返回 `null`。
     */
    fun loadNext(): Deferred<RefreshResult>? {
        val options = waterfall ?: return null
        val before = getState()
        if (before.mode != BrowseMode.Waterfall || before.uiState != UiState.Success) return null
        when (before.tail) {
            FeedTail.Loading,
            FeedTail.End -> return null
            FeedTail.Paused -> hiddenPagesInRow = 0
            FeedTail.Ready,
            is FeedTail.Failed -> Unit
        }
        val nextPage = before.page + 1
        updateState(before.copy(tail = FeedTail.Loading))
        return runner.run(
            force = true,
            request = { fetchPage(nextPage) },
            onSuccess = { pager ->
                val current = getState()
                val items = (current.items + pager.results).distinctBy(options.keyOf)
                val added = items.drop(current.items.size)
                hiddenPagesInRow = if (added.any(options.isVisible)) 0 else hiddenPagesInRow + 1
                val appended =
                    current.copy(
                        items = items,
                        page = nextPage,
                        limit = pager.limit,
                        total = pager.count,
                        loadedPage = nextPage,
                    )
                // 总数是估算的，服务端返回空页也说明到底了
                val tail = if (pager.results.isEmpty()) FeedTail.End else tailAfterPage(appended)
                updateState(appended.copy(tail = tail))
                onSuccess?.invoke(pager)
            },
            onFailure = { _, uiText, _ ->
                updateState(getState().copy(tail = FeedTail.Failed(uiText)))
            },
        )
    }

    /** 加载一批新内容替换整个列表。瀑布模式是从第 1 页到 [targetPage] 页。 */
    private fun loadBatch(
        targetPage: Int,
        refresh: Boolean,
        keepsLoadedPage: Boolean,
    ): Deferred<RefreshResult>? {
        val before = getState()
        probeGeneration++
        updateState(
            before.copy(
                page = if (refresh) before.page else targetPage,
                loadedPage = if (keepsLoadedPage) before.loadedPage else null,
                uiState = UiState.Loading,
                probeTarget = null,
                tail = FeedTail.Ready,
            )
        )
        return runner.run(
            force = true,
            refresh = refresh,
            request = {
                if (before.mode == BrowseMode.Waterfall) fetchUpTo(targetPage)
                else fetchPage(targetPage)
            },
            onSuccess = { pager -> showBatch(pager, targetPage) },
            onFailure = { isRefresh, uiText, throwable ->
                val current = getState()
                updateState(
                    if (isRefresh) {
                        current.copy(
                            items = before.items,
                            total = before.total,
                            uiState = before.uiState,
                            // 刷新打断的那一页没有加载完，留给下次滑到末尾时再加载
                            tail =
                                if (before.tail == FeedTail.Loading) FeedTail.Ready
                                else before.tail,
                        )
                    } else {
                        current.copy(
                            uiState =
                                UiState.Error(throwable = throwable, reason = uiText)
                        )
                    }
                )
                if (isRefresh) onRefreshFailed?.invoke(uiText)
            },
        )
    }

    /** 瀑布的前 [lastPage] 页，接成一批。 */
    private suspend fun fetchUpTo(lastPage: Int): Pager<T> = coroutineScope {
        val pages =
            (1..lastPage).chunked(PAGES_AT_ONCE).flatMap { group ->
                group.map { async { fetchPage(it) } }.awaitAll()
            }
        firstPageSize = pages.first().results.size
        pages.last().copy(results = pages.flatMap { it.results })
    }

    private fun showBatch(pager: Pager<T>, page: Int) {
        resumedPages = 1
        val current = getState()
        val shownPage = current.loadedPage
        val shown =
            current.copy(
                items = pager.results,
                page = page,
                limit = pager.limit,
                total = pager.count,
                loadedPage = page,
                uiState = if (pager.results.isNotEmpty()) UiState.Success else UiState.Empty,
                batch = current.batch + 1,
                batchEntrance =
                    when {
                        // 瀑布的内容不止一页，换掉它不算翻页
                        current.mode == BrowseMode.Waterfall || shownPage == null ->
                            BatchEntrance.InPlace
                        page > shownPage -> BatchEntrance.FromNextPage
                        page < shownPage -> BatchEntrance.FromPreviousPage
                        else -> BatchEntrance.InPlace
                    },
            )
        updateState(if (shown.mode == BrowseMode.Waterfall) startWaterfall(shown) else shown)
        onSuccess?.invoke(pager)
    }

    /** 把 [start] 里的内容作为瀑布的开头。 */
    private fun startWaterfall(start: PagedFeedState<T>): PagedFeedState<T> {
        val options = requireNotNull(waterfall)
        val items = start.items.distinctBy(options.keyOf)
        hiddenPagesInRow = if (items.any(options.isVisible)) 0 else 1
        return start.copy(
            items = items,
            tail = if (items.isEmpty()) FeedTail.End else tailAfterPage(start),
        )
    }

    private fun tailAfterPage(state: PagedFeedState<T>): FeedTail =
        when {
            state.page >= state.maxPage -> FeedTail.End
            hiddenPagesInRow >= MAX_HIDDEN_PAGES_IN_ROW -> FeedTail.Paused
            else -> FeedTail.Ready
        }

    /**
     * 切换浏览方式并回到第 1 页。
     *
     * 手上已有第 1 页的内容时直接用，不重新请求；否则取消路上的请求，从第 1 页重新加载。
     */
    private fun switchMode(mode: BrowseMode) {
        val current = getState()
        if (current.mode == mode) return
        val switched = current.copy(mode = mode)
        if (current.uiState == UiState.Initial) {
            updateState(switched)
            return
        }
        val hasFirstPage = current.mode == BrowseMode.Waterfall || current.loadedPage == 1
        if (!current.isSettled || !hasFirstPage) {
            updateState(switched)
            reloadFromFirstPage()
            return
        }
        runner.cancel()
        val firstPage =
            switched.copy(
                items =
                    if (current.mode == BrowseMode.Waterfall) current.items.take(firstPageSize)
                    else current.items,
                page = 1,
                loadedPage = 1,
                probeTarget = null,
                tail = FeedTail.Ready,
                batch = current.batch + 1,
                batchEntrance = BatchEntrance.InPlace,
            )
        if (mode == BrowseMode.Waterfall) {
            firstPageSize = firstPage.items.size
            updateState(startWaterfall(firstPage))
        } else {
            updateState(firstPage)
        }
    }

    /** 放弃路上的请求，恢复成 [loadedPage] 加载完的样子。 */
    private fun returnToLoadedPage(loadedPage: Int) {
        runner.cancel()
        val current = getState()
        updateState(
            current.copy(
                page = loadedPage,
                uiState = current.settledUiState,
                probeTarget = null,
            )
        )
    }

    /** 屏幕上是加载完的内容，没有请求在路上，也没有失败。 */
    private val PagedFeedState<T>.isSettled: Boolean
        get() = uiState == UiState.Success || uiState == UiState.Empty

    private val PagedFeedState<T>.settledUiState: UiState
        get() = if (items.isNotEmpty()) UiState.Success else UiState.Empty

    /** 先向服务端探测目标页是否存在有效数据，确认非空后再原子切换当前页与列表。 */
    private fun probeJumpPage(targetPage: Int): Deferred<RefreshResult>? {
        // 探测失败要留在正显示着的那一页；换条件后的第一批还没到时没有这样一页
        val loadedPage = getState().loadedPage ?: return null
        returnToLoadedPage(loadedPage)
        val generation = ++probeGeneration
        val invalidPageText =
            UiText.Resource(R.string.pagination_invalid_page, listOf(targetPage.toString()))
        updateState(getState().copy(probeTarget = targetPage))
        return runner.run(
            force = true,
            refresh = false,
            request = {
                val pager = fetchPage(targetPage)
                if (pager.results.isEmpty()) {
                    throw LocalizedException(
                        resId = R.string.pagination_invalid_page,
                        args = listOf(targetPage.toString()),
                    )
                }
                pager
            },
            onSuccess = { pager -> showBatch(pager, targetPage) },
            onFailure = { _, _, _ ->
                // 探测目标页为空、越界或网络失败时保持原页与原列表不动，仅通过 RefreshResult.Failure 反馈
            },
            mapApiError = { error ->
                if (error.status in PROBE_INVALID_PAGE_HTTP_STATUSES) {
                    invalidPageText
                } else {
                    UiText.ApiError(error)
                }
            },
            onFinally = {
                if (probeGeneration == generation && getState().probeTarget != null) {
                    updateState(getState().copy(probeTarget = null))
                }
            },
        )
    }
}
