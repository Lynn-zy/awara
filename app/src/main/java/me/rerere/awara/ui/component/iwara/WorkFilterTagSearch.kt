package me.rerere.awara.ui.component.iwara

import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import me.rerere.awara.data.entity.Tag
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.search.mergeTagSuggestions
import me.rerere.awara.data.source.onError
import me.rerere.awara.data.source.onException
import me.rerere.awara.data.source.onSuccess
import me.rerere.awara.data.source.runAPICatching
import me.rerere.awara.di.TagI18NResolver
import org.koin.compose.koinInject

private const val WORK_TAG_SUGGEST_DEBOUNCE_MS = 250L
private const val WORK_TAG_LOCAL_LIMIT = 15

/** 远端标签补全查询结果。 */
sealed interface WorkTagRemoteResult {
    data class Success(val tags: List<Tag>) : WorkTagRemoteResult

    data class Failure(val message: UiText) : WorkTagRemoteResult
}

/**
 * 作品筛选抽屉的标签多语言检索与显示数据源。
 *
 * 生产环境默认经由 [rememberDefaultWorkFilterTagSource] 接入 [TagI18NResolver] 与 [MediaRepo]，
 * 单测与组件预览可直接传入内存实现以脱离网络与全局 DI。
 */
interface WorkFilterTagSource {
    /** 词库版本号；变化时通知界面重新计算标签译名与本地匹配结果。 */
    val version: Int
        get() = 0

    /**
     * 解析标签在当前系统语言下的展示名。
     *
     * @param tagId 标签原始 ID
     * @param locales 当前系统首选语言列表
     * @return 本地化译名，缺失时返回美化后的原始 ID
     */
    fun displayName(tagId: String, locales: LocaleList): String

    /**
     * 在本地多语言词库中即时搜索标签（支持中/日/英文及原始 ID）。
     *
     * @param query 去除空白后的检索关键词
     * @param locales 当前系统首选语言列表
     * @param limit 返回结果条数上限
     * @return 按匹配度排序的本地标签列表
     */
    fun searchLocal(query: String, locales: LocaleList, limit: Int): List<Tag>

    /**
     * 向服务端请求防抖后的远端标签补全；协程取消时正常向上抛出 [CancellationException]，
     * 业务或网络异常转换为 [WorkTagRemoteResult.Failure]。
     *
     * @param query 去除空白后的检索关键词
     * @return 远端补全结果或错误信息
     */
    suspend fun searchRemote(query: String): WorkTagRemoteResult
}

/**
 * 标签实时联想结果快照。
 *
 * @property trimmedQuery 去除首尾空白后的当前检索词
 * @property suggestions 本地优先、按 ID 去重后的合并候选标签
 * @property remoteLoading 远端补全是否仍在请求中
 * @property remoteError 远端补全失败时的错误提示
 */
@Immutable
internal data class WorkTagSuggestionState(
    val trimmedQuery: String,
    val suggestions: List<Tag>,
    val remoteLoading: Boolean,
    val remoteError: UiText?,
)

/** 创建并记住接入 Koin [TagI18NResolver] 与 [MediaRepo] 的默认标签检索数据源。 */
@Composable
internal fun rememberDefaultWorkFilterTagSource(): WorkFilterTagSource {
    val resolver = koinInject<TagI18NResolver>()
    val mediaRepo = koinInject<MediaRepo>()
    val dictionaryVersionState = resolver.dictionaryVersion.collectAsState()
    return remember(resolver, mediaRepo) {
        object : WorkFilterTagSource {
            override val version: Int
                get() = dictionaryVersionState.value

            override fun displayName(tagId: String, locales: LocaleList): String =
                resolver.displayName(tagId, locales)

            override fun searchLocal(query: String, locales: LocaleList, limit: Int): List<Tag> =
                resolver.searchLocal(query = query, locales = locales, limit = limit)

            override suspend fun searchRemote(query: String): WorkTagRemoteResult {
                var result: WorkTagRemoteResult = WorkTagRemoteResult.Success(emptyList())
                runAPICatching { mediaRepo.getTagsSuggestions(query) }
                    .onSuccess { pager -> result = WorkTagRemoteResult.Success(pager.results) }
                    .onError { error -> result = WorkTagRemoteResult.Failure(UiText.ApiError(error)) }
                    .onException { exception ->
                        if (exception.exception is CancellationException) throw exception.exception
                        result = WorkTagRemoteResult.Failure(UiText.fromException(exception.exception))
                    }
                return result
            }
        }
    }
}

/**
 * 驱动本地多语言词库即时匹配 + 250ms 防抖远端补全，并按 ID 去重合并候选标签。
 *
 * @param query 搜索框当前文本
 * @param tagSource 标签检索数据源
 * @return 当前检索词对应的候选列表、加载态与错误信息
 */
@Composable
internal fun rememberWorkTagSuggestionState(
    query: String,
    tagSource: WorkFilterTagSource,
): WorkTagSuggestionState {
    val locales = LocalConfiguration.current.locales
    val trimmedQuery = query.trim()
    var remoteMatches by remember { mutableStateOf<List<Tag>>(emptyList()) }
    var remoteToken by remember { mutableStateOf("") }
    var remoteLoading by remember { mutableStateOf(false) }
    var remoteError by remember { mutableStateOf<UiText?>(null) }

    val localMatches =
        remember(trimmedQuery, locales, tagSource, tagSource.version) {
            if (trimmedQuery.isEmpty()) {
                emptyList()
            } else {
                tagSource.searchLocal(
                    query = trimmedQuery,
                    locales = locales,
                    limit = WORK_TAG_LOCAL_LIMIT,
                )
            }
        }

    LaunchedEffect(trimmedQuery, tagSource) {
        if (trimmedQuery.isEmpty()) {
            remoteMatches = emptyList()
            remoteToken = ""
            remoteLoading = false
            remoteError = null
            return@LaunchedEffect
        }
        remoteMatches = emptyList()
        remoteToken = trimmedQuery
        remoteLoading = true
        remoteError = null
        try {
            delay(WORK_TAG_SUGGEST_DEBOUNCE_MS)
            when (val result = tagSource.searchRemote(trimmedQuery)) {
                is WorkTagRemoteResult.Success -> {
                    if (remoteToken == trimmedQuery) {
                        remoteMatches = result.tags
                    }
                }

                is WorkTagRemoteResult.Failure -> {
                    if (remoteToken == trimmedQuery) {
                        remoteError = result.message
                    }
                }
            }
        } finally {
            if (isActive && remoteToken == trimmedQuery) {
                remoteLoading = false
            }
        }
    }

    val mergedSuggestions =
        remember(trimmedQuery, localMatches, remoteMatches, remoteToken) {
            if (trimmedQuery.isEmpty()) {
                emptyList()
            } else {
                val activeRemote = if (remoteToken == trimmedQuery) remoteMatches else emptyList()
                mergeTagSuggestions(localMatches = localMatches, remoteMatches = activeRemote)
            }
        }

    return WorkTagSuggestionState(
        trimmedQuery = trimmedQuery,
        suggestions = mergedSuggestions,
        // LaunchedEffect 首帧尚未执行时 remoteToken 仍为旧词，提前视为加载中，避免先闪一帧无结果文案
        remoteLoading = trimmedQuery.isNotEmpty() && (remoteLoading || remoteToken != trimmedQuery),
        remoteError = if (remoteToken == trimmedQuery) remoteError else null,
    )
}
