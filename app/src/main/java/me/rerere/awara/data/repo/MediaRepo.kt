package me.rerere.awara.data.repo

import java.io.IOException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import me.rerere.awara.data.dto.PlaylistCreationDto
import me.rerere.awara.data.entity.FavoriteImage
import me.rerere.awara.data.entity.FavoriteVideo
import me.rerere.awara.data.entity.FreshCounts
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.Playlist
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.Video
import me.rerere.awara.data.entity.VideoFile
import me.rerere.awara.data.entity.WorkLike
import me.rerere.awara.data.entity.availableVideoFiles
import me.rerere.awara.data.entity.signature
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.data.source.Pager
import me.rerere.awara.data.source.isIwaraSourceEndpoint
import me.rerere.awara.util.JsonInstance
import me.rerere.awara.util.await
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Response

/** 搜索目标类型，对应 `/search` 接口的 `type` 参数。 */
enum class SearchType(val apiValue: String) {
    VIDEO("videos"),
    IMAGE("images"),
    USER("users");

    /** 当前搜索类型是否支持附加标签芯片筛选。 */
    val supportsTags: Boolean
        get() = this == VIDEO || this == IMAGE

    /**
     * 返回当前搜索类型与查询模式下主站支持的排序方式。
     *
     * @param isPureTagList 是否为纯标签列表查询（仅选标签、无关键词、无日期范围），
     *   该模式走 `/videos` 或 `/images` 列表接口，支持热门与人气排序；其余走 `/search`
     * @return 可选排序方式列表
     */
    fun availableSorts(isPureTagList: Boolean = false): List<SearchSort> =
        when (this) {
            USER -> listOf(SearchSort.RELEVANCE, SearchSort.DATE)
            VIDEO, IMAGE ->
                if (isPureTagList) {
                    listOf(
                        SearchSort.DATE,
                        SearchSort.TRENDING,
                        SearchSort.POPULARITY,
                        SearchSort.VIEWS,
                        SearchSort.LIKES,
                    )
                } else {
                    listOf(SearchSort.RELEVANCE, SearchSort.DATE, SearchSort.VIEWS, SearchSort.LIKES)
                }
        }

    /**
     * 返回当前搜索类型与查询模式的默认排序方式。
     *
     * @param isPureTagList 是否为纯标签列表查询
     * @return 默认排序方式
     */
    fun defaultSort(isPureTagList: Boolean = false): SearchSort =
        if (isPureTagList && supportsTags) SearchSort.DATE else SearchSort.RELEVANCE
}

/** 搜索排序方式，覆盖 `/search` 与 `/videos?tags=...` 所需的 `sort` 查询参数。 */
enum class SearchSort(val apiValue: String) {
    RELEVANCE("relevance"),
    DATE("date"),
    TRENDING("trending"),
    POPULARITY("popularity"),
    VIEWS("views"),
    LIKES("likes");

    companion object {
        /** 根据接口参数值解析搜索排序枚举，未匹配时返回 `null`。 */
        fun fromApiValue(value: String): SearchSort? = values().firstOrNull { it.apiValue == value }
    }
}

class MediaRepo(private val okHttpClient: OkHttpClient, private val iwaraAPI: IwaraAPI) {
    /** 这里点成的喜欢和取消，列表据此跟着变 */
    val likeChanges = LikeChanges()

    suspend fun getVideoList(queryMap: Map<String, String>) = iwaraAPI.getVideoList(queryMap)

    suspend fun getImageList(queryMap: Map<String, String>) = iwaraAPI.getImageList(queryMap)

    suspend fun getVideo(id: String) = iwaraAPI.getVideo(id)

    suspend fun parseVideoUrl(video: Video): List<VideoFile> {
        val fileUrl = (video.fileUrl ?: error("No file url")).toHttpUrl()
        require(fileUrl.isIwaraSourceEndpoint()) { "不受信任的视频源接口" }
        val hash = video.signature
        val request = Request.Builder().url(fileUrl).header("x-version", hash).get().build()
        return okHttpClient.newCall(request).await().use { response ->
            if (!response.isSuccessful) {
                throw IOException("获取视频清晰度失败（HTTP ${response.code}）")
            }
            val body = response.body ?: throw IOException("视频源响应为空")
            JsonInstance.decodeFromString<List<VideoFile>>(body.string()).availableVideoFiles()
        }
    }

    suspend fun getRelatedVideos(id: String) = iwaraAPI.getRelatedVideo(id)

    /** 点赞视频，办成后记进 [likeChanges]；服务端返回非 2xx 时抛出异常。 */
    suspend fun likeVideo(id: String) =
        changeLike(id, liked = true) { iwaraAPI.likeVideo(id) }

    /** 取消点赞视频，办成后记进 [likeChanges]；服务端返回非 2xx 时抛出异常。 */
    suspend fun unlikeVideo(id: String) =
        changeLike(id, liked = false) { iwaraAPI.unlikeVideo(id) }

    /**
     * 分页获取点赞指定视频的用户列表。
     *
     * @param id 目标视频 ID
     * @param page 0 基页码
     * @param limit 每页数量上限
     * @return 点赞记录分页结果
     */
    suspend fun getVideoLikes(id: String, page: Int = 0, limit: Int = 20): Pager<WorkLike> =
        iwaraAPI.getVideoLikes(id = id, page = page, limit = limit)

    /** 同 [getVideoLikes]，查图片的。 */
    suspend fun getImageLikes(id: String, page: Int = 0, limit: Int = 20): Pager<WorkLike> =
        iwaraAPI.getImageLikes(id = id, page = page, limit = limit)

    /** 现在有多少人喜欢这个视频，比详情里的新，见 [FreshCounts]。 */
    suspend fun getVideoLikeCount(id: String): Int = getVideoLikes(id, limit = 1).count

    /** 现在有多少人喜欢这组图片，比详情里的新，见 [FreshCounts]。 */
    suspend fun getImageLikeCount(id: String): Int = getImageLikes(id, limit = 1).count

    /** 点赞图片，办成后记进 [likeChanges]；服务端返回非 2xx 时抛出异常。 */
    suspend fun likeImage(id: String) =
        changeLike(id, liked = true) { iwaraAPI.likeImage(id) }

    /** 取消点赞图片，办成后记进 [likeChanges]；服务端返回非 2xx 时抛出异常。 */
    suspend fun unlikeImage(id: String) =
        changeLike(id, liked = false) { iwaraAPI.unlikeImage(id) }

    /** 点完就离开页面也要做完并记下来，否则网站上变了、列表里没变。 */
    private suspend fun changeLike(
        id: String,
        liked: Boolean,
        request: suspend () -> Response<Unit>,
    ) =
        withContext(NonCancellable) {
            request().requireSuccess()
            likeChanges.record(id, liked)
        }

    suspend fun getImage(id: String) = iwaraAPI.getImage(id)

    suspend fun getTagsSuggestions(query: String) = iwaraAPI.autoCompleteTags(query)

    suspend fun getPlaylists(userId: String, page: Int) =
        iwaraAPI.getPlaylists(mapOf("page" to page.toString(), "user" to userId))

    suspend fun getPlaylistContent(playlistId: String, page: Int) =
        iwaraAPI.getPlaylist(id = playlistId, page = page)

    suspend fun getLightPlaylist(videoId: String) = iwaraAPI.getLightPlaylists(videoId)

    /** 将视频添加到播单；服务端返回非 2xx 时抛出异常。 */
    suspend fun addVideoToPlaylist(videoId: String, playlistId: String) =
        iwaraAPI.addVideoToPlaylist(videoId, playlistId).requireSuccess()

    /** 从播单移除视频；服务端返回非 2xx 时抛出异常。 */
    suspend fun removeVideoFromPlaylist(videoId: String, playlistId: String) =
        iwaraAPI.removeVideoFromPlaylist(videoId, playlistId).requireSuccess()

    suspend fun createPlaylist(title: String) =
        iwaraAPI.createPlaylist(PlaylistCreationDto(title = title))

    suspend fun getFavoriteVideos(page: Int): Pager<FavoriteVideo> =
        iwaraAPI.getFavoriteVideos(page = page)

    suspend fun getFavoriteImages(page: Int): Pager<FavoriteImage> =
        iwaraAPI.getFavoriteImages(page = page)

    /**
     * 使用强类型搜索排序参数检索视频；非 `/search` 支持的排序会自动归一化为相关性排序。
     *
     * @param query 完整搜索查询串（可含自由文本与 `{tags:[...]}` / `{date:...}` 筛选）
     * @param page 0 基页码
     * @param sort 目标排序方式
     * @return 视频分页结果
     */
    suspend fun searchVideo(query: String, page: Int, sort: SearchSort): Pager<Video> {
        val safeSort =
            if (sort in SearchType.VIDEO.availableSorts(isPureTagList = false)) sort
            else SearchSort.RELEVANCE
        return iwaraAPI.searchVideo(
            query = query,
            page = page,
            type = SearchType.VIDEO.apiValue,
            sort = safeSort.apiValue,
        )
    }

    /**
     * 使用强类型搜索排序参数检索图片；非 `/search` 支持的排序会自动归一化为相关性排序。
     *
     * @param query 完整搜索查询串（可含自由文本与 `{tags:[...]}` / `{date:...}` 筛选）
     * @param page 0 基页码
     * @param sort 目标排序方式
     * @return 图片分页结果
     */
    suspend fun searchImage(query: String, page: Int, sort: SearchSort): Pager<Image> {
        val safeSort =
            if (sort in SearchType.IMAGE.availableSorts(isPureTagList = false)) sort
            else SearchSort.RELEVANCE
        return iwaraAPI.searchImage(
            query = query,
            page = page,
            type = SearchType.IMAGE.apiValue,
            sort = safeSort.apiValue,
        )
    }

    /**
     * 使用强类型搜索排序参数检索用户；非用户支持排序会自动归一化为相关性排序。
     *
     * @param query 完整搜索查询串
     * @param page 0 基页码
     * @param sort 目标排序方式
     * @return 用户分页结果
     */
    suspend fun searchUser(query: String, page: Int, sort: SearchSort): Pager<User> {
        val safeSort = if (sort in SearchType.USER.availableSorts()) sort else SearchSort.RELEVANCE
        return iwaraAPI.searchUser(
            query = query,
            page = page,
            type = SearchType.USER.apiValue,
            sort = safeSort.apiValue,
        )
    }

    /**
     * 通过 `/search?type=playlists` 检索播单（供作者主页内播单搜索使用）；非支持排序会自动归一化为相关度排序。
     *
     * @param query 完整搜索查询串（如 `关键词 {author:username}`）
     * @param page 0 基页码
     * @param sort 排序方式，默认按相关度排序
     * @return 播单分页结果
     */
    suspend fun searchPlaylist(
        query: String,
        page: Int,
        sort: SearchSort = SearchSort.RELEVANCE,
    ): Pager<Playlist> {
        val safeSort =
            if (sort == SearchSort.RELEVANCE || sort == SearchSort.DATE) sort
            else SearchSort.RELEVANCE
        return iwaraAPI.searchPlaylist(
            query = query,
            page = page,
            type = SEARCH_TYPE_PLAYLISTS,
            sort = safeSort.apiValue,
        )
    }

    private companion object {
        const val SEARCH_TYPE_PLAYLISTS = "playlists"
    }

    /**
     * 按一个或多个标签 ID 组合精确筛选视频列表；非列表模式支持的排序会归一化为最新排序。
     *
     * @param tags 参与交集筛选的原始标签 ID 列表（不可为空）
     * @param page 0 基页码
     * @param sort 目标排序方式
     * @param limit 每页数量上限
     * @return 匹配标签组合的视频分页结果
     */
    suspend fun searchVideosByTags(
        tags: List<String>,
        page: Int,
        sort: SearchSort,
        limit: Int = 32,
    ): Pager<Video> =
        iwaraAPI.getVideoList(
            buildTagListQueryMap(
                searchType = SearchType.VIDEO,
                tags = tags,
                page = page,
                sort = sort,
                limit = limit,
            )
        )

    /**
     * 按一个或多个标签 ID 组合精确筛选图片列表；非列表模式支持的排序会归一化为最新排序。
     *
     * @param tags 参与交集筛选的原始标签 ID 列表（不可为空）
     * @param page 0 基页码
     * @param sort 目标排序方式
     * @param limit 每页数量上限
     * @return 匹配标签组合的图片分页结果
     */
    suspend fun searchImagesByTags(
        tags: List<String>,
        page: Int,
        sort: SearchSort,
        limit: Int = 32,
    ): Pager<Image> =
        iwaraAPI.getImageList(
            buildTagListQueryMap(
                searchType = SearchType.IMAGE,
                tags = tags,
                page = page,
                sort = sort,
                limit = limit,
            )
        )

    private fun buildTagListQueryMap(
        searchType: SearchType,
        tags: List<String>,
        page: Int,
        sort: SearchSort,
        limit: Int,
    ): Map<String, String> {
        val cleanTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        require(cleanTags.isNotEmpty()) { "标签列表不能为空" }
        val safeSort =
            if (sort in searchType.availableSorts(isPureTagList = true)) sort
            else SearchSort.DATE
        return mapOf(
            "tags" to cleanTags.joinToString(","),
            "page" to page.toString(),
            "limit" to limit.toString(),
            "sort" to safeSort.apiValue,
        )
    }
}
