package me.rerere.awara.ui.page.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.repo.SearchSort
import me.rerere.awara.data.repo.SearchType
import me.rerere.awara.data.search.SearchDateRange
import me.rerere.awara.data.search.TagSuggestInputContext
import me.rerere.awara.data.search.resolveTagSuggestInputContext
import me.rerere.awara.di.TagI18NResolver
import me.rerere.awara.ui.component.common.BackButton
import me.rerere.awara.ui.component.common.EmptyStatus
import me.rerere.awara.ui.component.common.SelectOption
import me.rerere.awara.ui.component.common.UiState
import me.rerere.awara.ui.component.common.UiStateBox
import me.rerere.awara.ui.component.common.pullrefresh.RefreshResult
import me.rerere.awara.ui.component.common.pullrefresh.SwipeRefresh
import me.rerere.awara.ui.component.common.pullrefresh.rememberSwipeRefreshState
import me.rerere.awara.ui.component.ext.DynamicStaggeredGridCells
import me.rerere.awara.ui.component.iwara.MediaCard
import me.rerere.awara.ui.component.iwara.PaginationBar
import me.rerere.awara.ui.component.iwara.UserCard
import me.rerere.awara.ui.component.iwara.param.SortButton
import me.rerere.awara.ui.component.iwara.param.SortOption
import me.rerere.awara.ui.hooks.OnlineWorksEmptyStatus
import me.rerere.awara.ui.hooks.PageScrollEffect
import me.rerere.awara.ui.hooks.onlineWorksState
import me.rerere.awara.ui.hooks.rememberUnblockedWorks
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SearchPage(vm: SearchVM = koinViewModel()) {
    val tagI18NResolver = koinInject<TagI18NResolver>()
    val dictionaryVersion by tagI18NResolver.dictionaryVersion.collectAsState()
    val locales = LocalConfiguration.current.locales
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val inputFocusRequester = remember { FocusRequester() }

    var inputFocused by remember { mutableStateOf(false) }
    var dismissedSuggestForQuery by remember { mutableStateOf<String?>(null) }
    var showDateDialog by remember { mutableStateOf(false) }
    var showExactMatchHelp by remember { mutableStateOf(false) }

    // 用户搜索不隐藏账号，以便始终可以主动进入其主页。
    val visibleVideos = rememberUnblockedWorks(vm.state.videoList) { it.user?.id }
    val visibleImages = rememberUnblockedWorks(vm.state.imageList) { it.user?.id }
    val displaySearchType = vm.state.loadedSearchType ?: vm.state.searchType
    val hasVisibleResults =
        when (displaySearchType) {
            SearchType.VIDEO -> visibleVideos.isNotEmpty()
            SearchType.IMAGE -> visibleImages.isNotEmpty()
            SearchType.USER -> vm.state.userList.isNotEmpty()
        }
    val gridState = key(vm.state.loadedSearchType) { rememberLazyStaggeredGridState() }
    PageScrollEffect(vm.state.loadedPage) { gridState.scrollToItem(0) }

    val suggestContext =
        remember(vm.query, vm.state.searchType, locales, dictionaryVersion) {
            if (!vm.state.searchType.supportsTags) {
                TagSuggestInputContext.EMPTY
            } else {
                resolveTagSuggestInputContext(vm.query) { token ->
                    tagI18NResolver.searchLocal(token, locales, limit = 15)
                }
            }
        }

    // 统一在活跃词条或搜索类别变化时驱动远端联想，避免按键时双重扫描词库，并在从用户切回视频/图片时自动补发联想。
    LaunchedEffect(suggestContext.queryToken, vm.state.searchType) {
        vm.requestRemoteTagSuggestions(suggestContext.queryToken)
    }

    val mergedTagSuggestions =
        remember(
            suggestContext,
            vm.state.remoteTagSuggestions,
            vm.state.remoteTagSuggestionsToken,
        ) {
            if (suggestContext.queryToken.isEmpty()) {
                emptyList()
            } else {
                val remoteForCurrentToken =
                    if (vm.state.remoteTagSuggestionsToken == suggestContext.queryToken) {
                        vm.state.remoteTagSuggestions
                    } else {
                        emptyList()
                    }
                val seen = HashSet<String>(suggestContext.localMatches.size + remoteForCurrentToken.size)
                buildList {
                    for (tag in suggestContext.localMatches) {
                        if (seen.add(tag.id)) add(tag)
                    }
                    for (tag in remoteForCurrentToken) {
                        if (seen.add(tag.id)) add(tag)
                    }
                }
            }
        }

    val showSuggestMenu =
        vm.state.searchType.supportsTags &&
            inputFocused &&
            suggestContext.queryToken.isNotEmpty() &&
            dismissedSuggestForQuery != vm.query &&
            mergedTagSuggestions.isNotEmpty()

    val submitSearchAndCloseIme = {
        dismissedSuggestForQuery = vm.query
        keyboardController?.hide()
        focusManager.clearFocus()
        vm.submitSearch()
    }

    val exactMatchEnabled =
        vm.query.isNotBlank() ||
            ((!vm.state.searchType.supportsTags || vm.state.selectedTags.isEmpty()) &&
                vm.state.dateRange.isEmpty)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.search)) },
                navigationIcon = { BackButton() },
            )
        },
        bottomBar = {
            PaginationBar(
                page = vm.state.page,
                limit = 32,
                total = vm.state.count,
                onPageChange = { vm.jumpToPage(it) },
                contentPadding = WindowInsets.navigationBars.asPaddingValues(),
                leading = {
                    SortButton(
                        sort = vm.state.sort.apiValue,
                        onSortChange = { apiValue ->
                            SearchSort.fromApiValue(apiValue)?.let(vm::updateSort)
                        },
                        sortOptions =
                            vm.availableSorts().map { sort ->
                                SortOption(
                                    name = sort.apiValue,
                                    label = {
                                        Text(
                                            stringResource(
                                                when (sort) {
                                                    SearchSort.DATE -> R.string.search_sort_date
                                                    SearchSort.TRENDING -> R.string.sort_trending
                                                    SearchSort.POPULARITY -> R.string.sort_popularity
                                                    SearchSort.VIEWS -> R.string.sort_views
                                                    SearchSort.LIKES -> R.string.sort_likes
                                                    SearchSort.RELEVANCE ->
                                                        R.string.search_sort_relevance
                                                }
                                            ),
                                            maxLines = 1,
                                        )
                                    },
                                )
                            },
                    )
                },
            )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier.padding(paddingValues).fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SearchTokenBar(
                query = vm.query,
                selectedTags = vm.state.selectedTags,
                searchType = vm.state.searchType,
                searchOptions = SearchOptions,
                tagI18NResolver = tagI18NResolver,
                locales = locales,
                dictionaryVersion = dictionaryVersion,
                inputFocused = inputFocused,
                focusRequester = inputFocusRequester,
                onQueryChange = { newValue ->
                    dismissedSuggestForQuery = null
                    vm.updateQuery(newValue)
                },
                onSearchTypeChange = { nextType ->
                    dismissedSuggestForQuery = null
                    vm.updateSearchType(nextType)
                },
                onRemoveTag = vm::removeTag,
                onRemoveLastTag = vm::removeLastTag,
                onClearAll = {
                    dismissedSuggestForQuery = null
                    vm.clearInputAndTags()
                },
                onSearch = submitSearchAndCloseIme,
                onFocusChange = { focused -> inputFocused = focused },
            )

            SearchFilterToolbar(
                dateRange = vm.state.dateRange,
                exactMatch = vm.state.exactMatch,
                exactMatchEnabled = exactMatchEnabled,
                onOpenDatePicker = {
                    keyboardController?.hide()
                    focusManager.clearFocus()
                    showDateDialog = true
                },
                onClearDateRange = { vm.updateDateRange(SearchDateRange.EMPTY) },
                onToggleExactMatch = vm::toggleExactMatch,
                onOpenExactMatchHelp = {
                    keyboardController?.hide()
                    focusManager.clearFocus()
                    showExactMatchHelp = true
                },
            )

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                SwipeRefresh(
                    state =
                        rememberSwipeRefreshState(
                            vm.state.uiState is UiState.Loading,
                            isError = vm.state.uiState is UiState.Error,
                        ),
                    onRefresh = { vm.search(refresh = true)?.await() ?: RefreshResult.Ignored },
                    onRefreshSuccess = { gridState.scrollToItem(0) },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    UiStateBox(
                        modifier = Modifier.fillMaxSize(),
                        state = onlineWorksState(vm.state.uiState, hasVisibleResults),
                        emptyStatus = {
                            if (displaySearchType == SearchType.USER) EmptyStatus()
                            else OnlineWorksEmptyStatus()
                        },
                        onErrorRetry = { vm.search(force = true) },
                    ) {
                        LazyVerticalStaggeredGrid(
                            state = gridState,
                            columns = DynamicStaggeredGridCells(150.dp, 2, 4),
                            contentPadding = PaddingValues(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalItemSpacing = 8.dp,
                            modifier = Modifier.matchParentSize(),
                        ) {
                            when (displaySearchType) {
                                SearchType.VIDEO -> {
                                    items(visibleVideos, key = { it.id }) { MediaCard(media = it) }
                                }

                                SearchType.IMAGE -> {
                                    items(visibleImages, key = { it.id }) { MediaCard(media = it) }
                                }

                                SearchType.USER -> {
                                    items(vm.state.userList, key = { it.id }) { UserCard(user = it) }
                                }
                            }
                        }
                    }
                }

                if (showSuggestMenu) {
                    SearchTagSuggestionMenu(
                        activeToken = suggestContext.queryToken,
                        retainedPrefix = suggestContext.retainedPrefix,
                        suggestions = mergedTagSuggestions,
                        selectedTags = vm.state.selectedTags,
                        remoteLoading =
                            vm.state.remoteTagSuggestionsLoading &&
                                vm.state.remoteTagSuggestionsToken == suggestContext.queryToken,
                        tagI18NResolver = tagI18NResolver,
                        locales = locales,
                        dictionaryVersion = dictionaryVersion,
                        onSelectTag = { tag ->
                            dismissedSuggestForQuery = suggestContext.retainedPrefix
                            vm.insertTag(tag.id, retainedPrefix = suggestContext.retainedPrefix)
                            inputFocusRequester.requestFocus()
                        },
                        onDismiss = { dismissedSuggestForQuery = vm.query },
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 2.dp),
                    )
                }
            }
        }
    }

    if (showDateDialog) {
        SearchDateRangeSheet(
            initialRange = vm.state.dateRange,
            onApply = vm::updateDateRange,
            onDismiss = { showDateDialog = false },
        )
    }

    if (showExactMatchHelp) {
        ExactMatchHelpDialog(onDismiss = { showExactMatchHelp = false })
    }
}

private val SearchOptions =
    listOf(
        SelectOption(SearchType.VIDEO) { Text(stringResource(R.string.video)) },
        SelectOption(SearchType.IMAGE) { Text(stringResource(R.string.image)) },
        SelectOption(SearchType.USER) { Text(stringResource(R.string.user)) },
    )
