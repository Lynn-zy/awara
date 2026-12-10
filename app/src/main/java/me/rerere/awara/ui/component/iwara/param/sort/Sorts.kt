package me.rerere.awara.ui.component.iwara.param.sort

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.RemoveRedEye
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import me.rerere.awara.R
import me.rerere.awara.data.repo.SearchSort
import me.rerere.awara.ui.component.iwara.param.SortOption

/**
 * 返回排序方式对应的 Material Outlined 图标，供首页列表与搜索页排序菜单共用。
 *
 * @param sortApiValue 接口约定的排序参数值（如 `date`、`trending`、`relevance`）
 * @return 对应的矢量图标；未知排序值时回退通用排序图标
 */
fun sortOptionIcon(sortApiValue: String): ImageVector =
    when (sortApiValue) {
        SearchSort.RELEVANCE.apiValue -> Icons.Outlined.AutoAwesome
        SearchSort.DATE.apiValue -> Icons.Outlined.CalendarMonth
        SearchSort.TRENDING.apiValue -> Icons.Outlined.LocalFireDepartment
        SearchSort.POPULARITY.apiValue -> Icons.Outlined.Star
        SearchSort.VIEWS.apiValue -> Icons.Outlined.RemoveRedEye
        SearchSort.LIKES.apiValue -> Icons.Outlined.Favorite
        else -> Icons.Outlined.Sort
    }

/**
 * 将搜索排序枚举映射为携带统一文案与左侧图标的 [SortOption]。
 *
 * @receiver 搜索排序枚举值
 * @return 可直接供 `SortButton` 渲染的排序选项
 */
fun SearchSort.toSortOption(): SortOption {
    val labelRes =
        when (this) {
            SearchSort.DATE -> R.string.search_sort_date
            SearchSort.TRENDING -> R.string.sort_trending
            SearchSort.POPULARITY -> R.string.sort_popularity
            SearchSort.VIEWS -> R.string.sort_views
            SearchSort.LIKES -> R.string.sort_likes
            SearchSort.RELEVANCE -> R.string.search_sort_relevance
        }
    return buildSortOption(sort = this, labelRes = labelRes)
}

private fun buildSortOption(sort: SearchSort, @StringRes labelRes: Int): SortOption {
    val iconVector = sortOptionIcon(sort.apiValue)
    return SortOption(
        name = sort.apiValue,
        label = { Text(stringResource(labelRes), maxLines = 1) },
        icon = { Icon(iconVector, null) },
    )
}

val MediaSortOptions =
    listOf(
        buildSortOption(SearchSort.DATE, R.string.sort_date),
        buildSortOption(SearchSort.TRENDING, R.string.sort_trending),
        buildSortOption(SearchSort.POPULARITY, R.string.sort_popularity),
        buildSortOption(SearchSort.VIEWS, R.string.sort_views),
        buildSortOption(SearchSort.LIKES, R.string.sort_likes),
    )
