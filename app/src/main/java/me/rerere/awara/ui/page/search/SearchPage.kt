package me.rerere.awara.ui.page.search

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.rerere.awara.R
import me.rerere.awara.data.repo.SearchSort
import me.rerere.awara.data.repo.SearchType
import me.rerere.awara.ui.component.common.BackButton
import me.rerere.awara.ui.component.common.EmptyStatus
import me.rerere.awara.ui.component.common.SearchInput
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

@Composable
fun SearchPage(vm: SearchVM = koinViewModel()) {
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
                            vm.state.searchType.availableSorts().map { sort ->
                                SortOption(
                                    name = sort.apiValue,
                                    label = {
                                        Text(
                                            stringResource(
                                                when (sort) {
                                                    SearchSort.DATE -> R.string.search_sort_date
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
    ) {
        Column(
            modifier = Modifier.padding(it),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SearchInput(
                query = vm.query,
                onQueryChange = { vm.query = it },
                value = vm.state.searchType,
                options = SearchOptions,
                onValueChange = { vm.updateSearchType(it) },
                onSearch = { vm.submitSearch() },
                trailingIcon = {
                    IconButton(onClick = { vm.submitSearch() }) {
                        Icon(Icons.Outlined.Search, null)
                    }
                },
            )

            SwipeRefresh(
                state =
                    rememberSwipeRefreshState(
                        vm.state.uiState is UiState.Loading,
                        isError = vm.state.uiState is UiState.Error,
                    ),
                onRefresh = { vm.search(refresh = true)?.await() ?: RefreshResult.Ignored },
                onRefreshSuccess = { gridState.scrollToItem(0) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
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
        }
    }
}

private val SearchOptions =
    listOf(
        SelectOption(value = SearchType.VIDEO, label = { Text(stringResource(R.string.video)) }),
        SelectOption(value = SearchType.IMAGE, label = { Text(stringResource(R.string.image)) }),
        SelectOption(value = SearchType.USER, label = { Text(stringResource(R.string.user)) }),
    )
