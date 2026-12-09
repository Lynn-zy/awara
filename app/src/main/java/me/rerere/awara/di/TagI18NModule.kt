package me.rerere.awara.di

import android.content.Context
import android.os.LocaleList
import android.util.Log
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rerere.awara.data.entity.Tag
import me.rerere.awara.data.tag.IWARA_TAGS_ASSET_PATH
import me.rerere.awara.data.tag.IWARA_TAGS_CACHE_DIR
import me.rerere.awara.data.tag.IWARA_TAGS_CACHE_FILE
import me.rerere.awara.data.tag.IWARA_TAGS_CDN_URL
import me.rerere.awara.data.tag.TagDictionary
import me.rerere.awara.data.tag.TagDictionarySnapshot
import me.rerere.awara.data.tag.TagLocaleKey
import me.rerere.awara.data.tag.assetBeatsCache
import me.rerere.awara.data.tag.isStaleIncoming
import me.rerere.awara.data.tag.peekTagDictionarySnapshot
import me.rerere.awara.data.tag.resolveTagLocaleKey
import me.rerere.awara.data.tag.shouldRebuildDictionary
import me.rerere.awara.util.await
import okhttp3.OkHttpClient
import okhttp3.Request
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

private const val TAG = "TagI18NResolver"
private const val CDN_TIMEOUT_SECONDS = 20L

/**
 * Iwara 标签本地化与热更新服务。
 *
 * 词库数据按以下优先级加载：
 * 1. 应用私有文件目录 `filesDir/tag_dictionary/iwara_tags.min.json` 中的远端热更新缓存；
 * 2. 打包内置资产 `assets/data/iwara_tags.min.json`（冷启动按 `builtAt` 取两者中更新者，避免旧缓存覆盖新发版内置词库）。
 *
 * 应用启动后会在后台静默从 jsDelivr 拉取最新词库并原子落盘，更新完成后自动递增 [dictionaryVersion] 驱动界面重组。
 */
class TagI18NResolver
internal constructor(
    private val readAssetJson: () -> String?,
    private val cacheFile: File?,
    private val fetchRemoteJson: (suspend () -> String?)?,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    constructor(
        context: Context,
        okHttpClient: OkHttpClient? = null,
        cdnUrl: String = IWARA_TAGS_CDN_URL,
    ) : this(
        readAssetJson = createAssetTagReader(context),
        cacheFile =
            File(File(context.applicationContext.filesDir, IWARA_TAGS_CACHE_DIR), IWARA_TAGS_CACHE_FILE),
        fetchRemoteJson = okHttpClient?.let { client -> createRemoteTagFetcher(client, cdnUrl) },
    )

    @Volatile private var dictionary: TagDictionary = TagDictionary.EMPTY

    private val _dictionaryVersion = MutableStateFlow(0)

    /** 每次词库本地加载或远端热更新完成后自增，供 Compose 订阅以触发自动重组。 */
    val dictionaryVersion: StateFlow<Int> = _dictionaryVersion.asStateFlow()

    private val localLoadCompleted = AtomicBoolean(false)
    private val asyncInitStarted = AtomicBoolean(false)

    /** 启动后台初始化：先加载本地最新词库，再静默向 CDN 检查热更新。幂等，可安全重复调用。 */
    fun startAsyncInitialization() {
        if (!asyncInitStarted.compareAndSet(false, true)) return
        scope.launch {
            loadLocalFreshest()
            refreshFromRemote()
        }
    }

    /**
     * 同步确保本地词库已加载。
     *
     * 副作用：首次调用时会同步读取本地缓存文件及内置资产并解析写入内存词典。
     */
    fun ensureLoadedSync() {
        if (localLoadCompleted.get()) return
        synchronized(this) {
            if (localLoadCompleted.get()) return
            loadLocalFreshest()
        }
    }

    /**
     * 返回当前已加载词库的快照元信息；若尚未加载成功则返回 `null`。
     *
     * 副作用：若词库尚未初始化会先触发一次同步本地加载。
     */
    fun currentSnapshot(): TagDictionarySnapshot? {
        ensureLoadedSync()
        return dictionary.snapshot
    }

    /**
     * 获取标签在当前系统语言下的本地化展示名。
     *
     * @param tag 目标标签实体
     * @param locales 系统首选语言列表
     * @return 本地化译名，缺失时返回美化后的原始 ID
     */
    fun displayName(tag: Tag, locales: LocaleList): String = displayName(tag.id, locales)

    /**
     * 获取标签 ID 在当前系统语言下的本地化展示名。
     *
     * @param tagId 原始标签 ID
     * @param locales 系统首选语言列表
     * @return 本地化译名，缺失时返回美化后的原始 ID
     */
    fun displayName(tagId: String, locales: LocaleList): String {
        ensureLoadedSync()
        return dictionary.displayName(tagId, locales.toTagLocaleKey())
    }

    /**
     * 判断指定标签在词库中是否收录了区别于原始 ID 的有效译名。
     *
     * @param tagId 原始标签 ID
     * @param locales 系统首选语言列表
     * @return 词库命中且译名与原始 ID 不同时返回 `true`
     */
    fun hasMeaningfulTranslation(tagId: String, locales: LocaleList): Boolean {
        ensureLoadedSync()
        return dictionary.hasMeaningfulTranslation(tagId, locales.toTagLocaleKey())
    }

    /**
     * 返回「译名 (原始ID)」格式，供搜索候选与筛选联想辨识使用。
     *
     * @param tagId 原始标签 ID
     * @param locales 系统首选语言列表
     * @return 带原始 ID 标注的展示文本
     */
    fun displayNameWithId(tagId: String, locales: LocaleList): String {
        ensureLoadedSync()
        return dictionary.displayNameWithId(tagId, locales.toTagLocaleKey())
    }

    /**
     * 使用当前词库执行多语言本地标签检索。
     *
     * @param query 搜索关键词
     * @param locales 系统首选语言列表
     * @param limit 返回条数上限
     * @return 按相关度排序的匹配标签列表
     */
    fun searchLocal(query: String, locales: LocaleList, limit: Int = 30): List<Tag> {
        ensureLoadedSync()
        return dictionary.searchLocal(query, locales.toTagLocaleKey(), limit = limit)
    }

    /**
     * 主动从远端 CDN 拉取最新词库并按防降级规则决定是否落盘与热替换。
     *
     * @return 是否实际应用了新版词库到内存
     */
    suspend fun refreshFromRemote(): Boolean {
        val fetcher = fetchRemoteJson ?: return false
        return withContext(Dispatchers.IO) {
            if (!localLoadCompleted.get()) {
                ensureLoadedSync()
            }
            val content =
                try {
                    fetcher()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logWarn("远端标签词库请求异常", e)
                    null
                } ?: return@withContext false

            val incomingSnapshot = peekTagDictionarySnapshot(content) ?: return@withContext false
            val current = dictionary.snapshot?.takeIf { it.count > 0 }
            val stale = isStaleIncoming(current, incomingSnapshot)
            val changed = shouldRebuildDictionary(current, incomingSnapshot)
            var applied = false

            if (changed) {
                val parsed = TagDictionary.parse(content) ?: return@withContext false
                publishDictionary(parsed)
                applied = true
            }
            if (!stale) {
                writeCacheAtomically(content)
            }
            logInfo(
                "标签词库热更新完成: v${incomingSnapshot.version}/${incomingSnapshot.rev} " +
                    "(${incomingSnapshot.count} 条, ${if (stale) "远端更旧已忽略" else if (applied) "已应用" else "无变化"})",
            )
            applied
        }
    }

    private fun loadLocalFreshest() {
        val cacheRaw = readCacheJson()
        val assetRaw = readAssetJson()
        val selectedRaw =
            when {
                cacheRaw == null -> assetRaw
                assetRaw == null -> cacheRaw
                else -> {
                    val useAsset =
                        assetBeatsCache(
                            cache = peekTagDictionarySnapshot(cacheRaw),
                            asset = peekTagDictionarySnapshot(assetRaw),
                        )
                    if (useAsset) assetRaw else cacheRaw
                }
            }
        val parsed =
            selectedRaw?.let(TagDictionary::parse)
                ?: assetRaw?.takeIf { it !== selectedRaw }?.let(TagDictionary::parse)
        if (parsed != null) {
            publishDictionary(parsed)
        }
        localLoadCompleted.set(true)
    }

    private fun publishDictionary(next: TagDictionary) {
        dictionary = next
        _dictionaryVersion.update { it + 1 }
    }

    private fun readCacheJson(): String? {
        val file = cacheFile ?: return null
        if (!file.isFile) return null
        return runCatching { file.readText().takeIf { it.isNotBlank() } }
            .onFailure { logWarn("读取标签词库缓存失败", it) }
            .getOrNull()
    }

    private fun writeCacheAtomically(content: String) {
        val target = cacheFile ?: return
        runCatching {
                target.parentFile?.mkdirs()
                val tempFile = File(target.parentFile, "${target.name}.tmp")
                tempFile.writeText(content)
                if (!tempFile.renameTo(target)) {
                    target.writeText(content)
                    tempFile.delete()
                }
            }
            .onFailure { logWarn("写入标签词库缓存失败", it) }
    }
}

private fun logInfo(message: String) {
    runCatching { Log.i(TAG, message) }
}

private fun logWarn(message: String, throwable: Throwable? = null) {
    runCatching {
        if (throwable != null) Log.w(TAG, message, throwable) else Log.w(TAG, message)
    }
}

private fun createAssetTagReader(context: Context): () -> String? {
    val appContext = context.applicationContext
    return {
        kotlin
            .runCatching {
                appContext.assets.open(IWARA_TAGS_ASSET_PATH).bufferedReader().use { it.readText() }
            }
            .onFailure { logWarn("读取内置标签词库失败", it) }
            .getOrNull()
    }
}

private fun createRemoteTagFetcher(
    okHttpClient: OkHttpClient,
    cdnUrl: String,
): suspend () -> String? {
    val fetchClient =
        okHttpClient
            .newBuilder()
            .connectTimeout(CDN_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(CDN_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    return {
        val request = Request.Builder().url(cdnUrl).get().build()
        fetchClient.newCall(request).await().use { response ->
            if (!response.isSuccessful) {
                logWarn("远端标签词库拉取失败: HTTP ${response.code}")
                null
            } else {
                response.body?.string()?.takeIf { it.isNotBlank() }
            }
        }
    }
}

private fun LocaleList.toTagLocaleKey(): TagLocaleKey {
    val tags = ArrayList<String>(size())
    for (i in 0 until size()) {
        tags.add(get(i).toLanguageTag())
    }
    return resolveTagLocaleKey(tags)
}

val tagI18NModule = module {
    single {
        TagI18NResolver(
            context = androidContext(),
            okHttpClient = get(),
        )
    }
}
