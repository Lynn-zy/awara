package me.rerere.awara.ui.page.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import me.rerere.awara.data.dto.ProfileDto
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.entity.toAvatarUrl
import me.rerere.awara.data.source.Pager

/** Iwara 官方默认头像 URL（供已销号或无头像作者统一使用） */
internal val DEFAULT_IWARA_AVATAR_URL: String = null.toAvatarUrl()

private val PROFILE_URL_PREFIX_REGEX =
    Regex("^https?://(?:www\\.)?iwara\\.tv/(?:profile|user)/([^/?#]+).*$", RegexOption.IGNORE_CASE)

/**
 * 准备写入数据库的手动关联作者信息。
 *
 * @property authorId 规范化后的作者唯一标识（不含前导 `@`）
 * @property authorName 展示用作者昵称
 * @property authorAvatar 作者头像地址（已销号或无头像时使用 Iwara 默认头像）
 * @property resolvedOnline 是否来自已核实的在线存活账号资料
 * @property usesDefaultAvatar 当前是否回退使用了默认占位头像（区别于在线真实头像或复用本地已有分组头像）
 */
data class ResolvedManualAuthor(
    val authorId: String,
    val authorName: String,
    val authorAvatar: String,
    val resolvedOnline: Boolean,
    val usesDefaultAvatar: Boolean = false,
)

/**
 * 站内作者搜索命中的在线候选作者。
 *
 * @property user 完整的在线用户实体（用于展示角色与会员徽章）
 * @property authorId 规范化后的作者用户名（不含 `@`）
 * @property authorName 展示用作者昵称
 * @property authorAvatar 作者头像地址
 */
data class OnlineAuthorCandidate(
    val user: User,
    val authorId: String,
    val authorName: String,
    val authorAvatar: String,
) {
    /** 将已核实的在线候选作者直接转换为待落库结构，避免重复请求接口。 */
    fun toResolvedManualAuthor(): ResolvedManualAuthor =
        ResolvedManualAuthor(
            authorId = authorId,
            authorName = authorName,
            authorAvatar = authorAvatar,
            resolvedOnline = true,
            usesDefaultAvatar = user.avatar == null,
        )
}

/**
 * 站内作者搜索执行结果。
 *
 * @property query 本次检索的原始关键词（已去除首尾空白）
 * @property candidates 去重且精确匹配置顶的在线作者候选列表
 * @property totalOnlineCount 站内搜索报告的匹配作者总数（用于结果超一页时提示细化关键词）
 * @property fallbackAuthor 仅在无任何在线候选命中且输入为合法作者 ID 时提供的离线/已销号兜底作者
 * @property errorMessage 在线搜索失败且无可用候选时的可读错误原因
 */
data class AuthorSearchResult(
    val query: String,
    val candidates: List<OnlineAuthorCandidate>,
    val totalOnlineCount: Int = candidates.size,
    val fallbackAuthor: ResolvedManualAuthor?,
    val errorMessage: String? = null,
)

/**
 * 规范化用户输入的作者标识（兼容 `@xxx`、`xxx` 以及粘贴的 Iwara 个人主页链接）。
 *
 * @param rawInput 用户原始输入文本
 * @return 合法的作者用户名 ID（不含 `@`）；若输入为空白或包含非法路径字符则返回 null
 */
fun normalizeAuthorHandle(rawInput: String): String? {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return null
    val extracted =
        PROFILE_URL_PREFIX_REGEX.matchEntire(trimmed)?.groupValues?.getOrNull(1) ?: trimmed
    val cleaned = extracted.trim().trimStart('@').trim()
    if (cleaned.isEmpty()) return null
    if (cleaned.any { it.isWhitespace() || it in setOf('/', '\\', '?', '#', '&') }) return null
    return cleaned
}

/**
 * 将用户在搜索框输入的原始文本归一化为适合传给 `/search?type=users` 的查询词。
 *
 * @param rawQuery 用户原始输入文本
 * @return 归一化后的查询词（提取主页链接用户名或去掉前导 `@`，保留昵称中的正常空格）
 */
internal fun normalizeAuthorSearchQuery(rawQuery: String): String {
    val trimmed = rawQuery.trim()
    if (trimmed.isEmpty()) return ""
    val fromUrl = PROFILE_URL_PREFIX_REGEX.matchEntire(trimmed)?.groupValues?.getOrNull(1)
    if (!fromUrl.isNullOrBlank()) return fromUrl.trim().trimStart('@').trim()
    return if (trimmed.startsWith("@")) trimmed.trimStart('@').trim() else trimmed
}

/**
 * 并发调用 Iwara 站内用户搜索与精确个人页查询，合并去重后返回可视化作者候选列表。
 *
 * 当用户输入精确 `@username` 或个人主页链接且在线账号存活时，该精确结果置顶展示；
 * 仅在在线候选为空（未找到或请求失败）且输入为合法作者 ID 时提供 [AuthorSearchResult.fallbackAuthor]
 * 供用户显式确认后再建组，防止输错 ID 静默绑错或与在线结果产生文案矛盾。
 *
 * @param rawQuery 用户输入的昵称、`@username` 或个人主页链接
 * @param existingAuthors 当前已下载列表中已有作者分组（兜底时可复用同 ID 缓存资料）
 * @param searchUsers 站内用户搜索挂起函数
 * @param fetchProfile 精确个人页资料查询挂起函数
 * @return 包含在线候选、总匹配数、可选兜底作者与错误原因的 [AuthorSearchResult]
 */
suspend fun searchOnlineAuthorsForLink(
    rawQuery: String,
    existingAuthors: List<DownloadAuthorGroup> = emptyList(),
    searchUsers: suspend (query: String) -> Pager<User>,
    fetchProfile: suspend (username: String) -> ProfileDto,
): AuthorSearchResult {
    val trimmedQuery = rawQuery.trim()
    val searchQuery = normalizeAuthorSearchQuery(trimmedQuery)
    if (searchQuery.isEmpty()) {
        return AuthorSearchResult(query = "", candidates = emptyList(), fallbackAuthor = null)
    }
    val exactHandle = normalizeAuthorHandle(trimmedQuery)

    return coroutineScope {
        val exactDeferred =
            exactHandle?.let { handle ->
                async {
                    try {
                        val user = fetchProfile(handle).user
                        if (user != null && user.deletedAt == null) {
                            user.toOnlineAuthorCandidate(fallbackUsername = handle)
                        } else {
                            null
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }
            }

        var searchFailure: Throwable? = null
        var reportedTotalCount = 0
        val searchDeferred =
            async {
                try {
                    val pager = searchUsers(searchQuery)
                    reportedTotalCount = pager.count
                    pager.results
                        .asSequence()
                        .filter { it.deletedAt == null }
                        .mapNotNull { it.toOnlineAuthorCandidate() }
                        .toList()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    searchFailure = e
                    emptyList()
                }
            }

        val exactCandidate = exactDeferred?.await()
        val searchCandidates = searchDeferred.await()

        val merged = LinkedHashMap<String, OnlineAuthorCandidate>()
        if (exactCandidate != null) {
            merged[exactCandidate.authorId.lowercase()] = exactCandidate
        }
        for (candidate in searchCandidates) {
            val key = candidate.authorId.lowercase()
            if (key !in merged) {
                merged[key] = candidate
            }
        }
        val candidates = merged.values.toList()
        val totalOnlineCount = maxOf(reportedTotalCount, candidates.size)

        // 仅在搜索无任何在线命中（或请求失败）且输入为合法作者 ID 时才提供显式离线/销号兜底卡。
        val fallbackAuthor =
            if (candidates.isEmpty() && exactHandle != null) {
                buildFallbackManualAuthor(exactHandle, existingAuthors)
            } else {
                null
            }

        val errorMessage =
            if (candidates.isEmpty()) {
                searchFailure?.let { error ->
                    error.localizedMessage?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
                }
            } else {
                null
            }

        AuthorSearchResult(
            query = trimmedQuery,
            candidates = candidates,
            totalOnlineCount = totalOnlineCount,
            fallbackAuthor = fallbackAuthor,
            errorMessage = errorMessage,
        )
    }
}

private fun User.toOnlineAuthorCandidate(fallbackUsername: String? = null): OnlineAuthorCandidate? {
    val resolvedId =
        username?.trim()?.takeIf { it.isNotEmpty() }
            ?: fallbackUsername?.trim()?.takeIf { it.isNotEmpty() }
            ?: return null
    val resolvedName = name?.trim()?.takeIf { it.isNotEmpty() } ?: resolvedId
    return OnlineAuthorCandidate(
        user = this,
        authorId = resolvedId,
        authorName = resolvedName,
        authorAvatar = avatar.toAvatarUrl(),
    )
}

/**
 * 为站内搜索无结果的合法作者 ID 构建离线/已销号兜底作者资料。
 *
 * 优先复用本地已下载分组中同 ID 的缓存昵称与头像，否则使用 Iwara 官方默认头像并标记 [ResolvedManualAuthor.usesDefaultAvatar]。
 *
 * @param handle 已规范化的作者 ID（不含 `@`）
 * @param existingAuthors 当前已下载列表中已有的作者分组
 * @return 构建完成的离线兜底 [ResolvedManualAuthor]
 */
internal fun buildFallbackManualAuthor(
    handle: String,
    existingAuthors: List<DownloadAuthorGroup>,
): ResolvedManualAuthor {
    val matchedGroup =
        existingAuthors.firstOrNull {
            !it.isUnknownAuthor && it.authorId.equals(handle, ignoreCase = true)
        }
    if (matchedGroup != null) {
        val hasLocalAvatar =
            matchedGroup.avatar.isNotBlank() && matchedGroup.avatar != DEFAULT_IWARA_AVATAR_URL
        return ResolvedManualAuthor(
            authorId = matchedGroup.authorId,
            authorName = matchedGroup.authorName.ifBlank { matchedGroup.authorId },
            authorAvatar = if (hasLocalAvatar) matchedGroup.avatar else DEFAULT_IWARA_AVATAR_URL,
            resolvedOnline = false,
            usesDefaultAvatar = !hasLocalAvatar,
        )
    }
    return ResolvedManualAuthor(
        authorId = handle,
        authorName = handle,
        authorAvatar = DEFAULT_IWARA_AVATAR_URL,
        resolvedOnline = false,
        usesDefaultAvatar = true,
    )
}
