package me.rerere.awara.data.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.annotation.VisibleForTesting
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/**
 * 播放器缓存工厂与生命周期管理器，基于 AndroidX Media3 数据源体系。
 *
 * 核心策略：
 * 1. 固定播放数据 LRU 限额为 1GiB (1024^3 字节)，保持原有的缓存键算法、DefaultDataSource 上游以及忽略错误回退策略；
 * 2. 仅清理播放缓存目录 (player_cache)，绝不删除 image_cache、download_parts、下载成品或数据库设置；
 * 3. 租约与延迟清理：当有活跃数据源或显式租约时延迟清理，确保所有 open 失败或 close 均正确解引用；
 * 4. 正常退出清理保留同一 SimpleCache 实例通过 removeResource 清理所有缓存内容，避免老工厂抛出 released 异常并确保重新进入可用；
 * 5. 冷启动残留补清：在初始化 SimpleCache 实例之前，使用官方 SimpleCache.delete 清理上次被杀进程留下的残留。
 */
@OptIn(UnstableApi::class)
object PlayerCache {
    /** 固定播放数据 LRU 最大缓存容量：1GiB (1024 * 1024 * 1024 字节)。 */
    const val MAX_CACHE_BYTES: Long = 1024L * 1024L * 1024L

    /** 播放器缓存目录名称。 */
    const val CACHE_DIR_NAME: String = "player_cache"

    /** 跨页面与预览的租约接口，用于在活跃读取时保护缓存不被中途清理。 */
    fun interface Lease : AutoCloseable {
        /** 释放租约。如果当前有待处理的应用退出清理且无其他活跃租约，将触发清理。 */
        override fun close()
    }

    private val lock = Any()

    private const val TAG = "PlayerCache"

    @Volatile private var cacheInstance: SimpleCache? = null

    @Volatile private var activeLeaseCount: Int = 0

    @Volatile private var pendingCleanup: Boolean = false

    @Volatile private var cachedAppContext: Context? = null

    /** 活跃的资源完整缓存状态订阅表；由 [lock] 保护，但向 [SimpleCache] 注册/注销监听一律在锁外执行以防 AB-BA 死锁。 */
    private val fullCacheSubscriptions = LinkedHashSet<FullCacheSubscription>()

    /** 应用级清理协程作用域，运行在 IO 调度器上，不依赖已销毁的 Activity 生命周期。 */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun logWarn(message: String, throwable: Throwable? = null) {
        try {
            if (throwable != null) {
                android.util.Log.w(TAG, message, throwable)
            } else {
                android.util.Log.w(TAG, message)
            }
        } catch (_: Throwable) {
            // 兼容非 Android 环境测试
        }
    }

    /**
     * 获取受播放器缓存代理的数据源工厂。
     *
     * 仅构造轻量工厂对象，不触发磁盘 IO。 真实的 [CacheDataSource] 与 [SimpleCache] 实例将在数据源首次 open (IO 线程) 时懒加载创建。
     *
     * @param context 应用程序或页面上下文
     * @param httpFactory 底层 HTTP 数据源工厂，默认使用 [DefaultHttpDataSource.Factory]
     * @return 包含租约跟踪与统一播放缓存配置的 [DataSource.Factory]
     */
    fun get(
        context: Context,
        httpFactory: DataSource.Factory = DefaultHttpDataSource.Factory(),
    ): DataSource.Factory {
        val appContext = context.applicationContext
        cachedAppContext = appContext

        return DataSource.Factory {
            LeasedDataSource(
                onOpen = { acquireInternalLease() },
                onClose = { releaseInternalLease(appContext) },
                delegateProvider = {
                    val currentCache = getOrCreateCache(appContext)
                    val baseCacheFactory =
                        CacheDataSource.Factory()
                            .setCache(currentCache)
                            .setUpstreamDataSourceFactory(
                                DefaultDataSource.Factory(appContext, httpFactory)
                            )
                            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                            .setCacheKeyFactory { dataSpec ->
                                dataSpec.key ?: playbackResourceKey(dataSpec.uri)
                            }
                    baseCacheFactory.createDataSource()
                },
            )
        }
    }

    /**
     * 显式申请一个跨页面或长任务预览的缓存租约。
     *
     * 只要租约未关闭，退出清理逻辑将保持延迟，直至所有租约释放。
     */
    fun acquireLease(): Lease {
        acquireInternalLease()
        var released = false
        return Lease {
            var shouldRelease = false
            synchronized(lock) {
                if (!released) {
                    released = true
                    shouldRelease = true
                }
            }
            if (shouldRelease) {
                val ctx = synchronized(lock) { cachedAppContext }
                if (ctx != null) {
                    releaseInternalLease(ctx)
                } else {
                    synchronized(lock) { if (activeLeaseCount > 0) activeLeaseCount-- }
                }
            }
        }
    }

    /**
     * 应用 UI 正常结束时的清理入口。
     *
     * 由 ActivityLifecycleCallbacks 识别最后一个 Activity finish 且非配置变更时调用。
     * 若仍有活跃租约，则标记为待清理并在最后租约释放时执行；若无活跃租约，立即在应用级 IO 协程中执行清理。
     */
    fun onAppExit(context: Context) {
        val appContext = context.applicationContext
        var shouldCleanNow = false
        synchronized(lock) {
            cachedAppContext = appContext
            if (activeLeaseCount > 0) {
                pendingCleanup = true
            } else {
                pendingCleanup = false
                shouldCleanNow = true
            }
        }
        if (shouldCleanNow) {
            appScope.launch { performCleanup(appContext) }
        }
    }

    /**
     * 冷启动清理入口。
     *
     * 安排在应用级 IO 协程中执行，不阻塞主线程。 复用同一锁，若异步清理晚到时已存在活跃实例 (cacheInstance != null)，则绝不删除当前会话的缓存文件。
     */
    fun purgeOnStartup(context: Context): kotlinx.coroutines.Job {
        val appContext = context.applicationContext
        cachedAppContext = appContext
        return appScope.launch {
            synchronized(lock) {
                if (cacheInstance != null) {
                    return@synchronized
                }
                purgeDiskRemnants(appContext)
            }
        }
    }

    /**
     * 获取或创建 SimpleCache 实例。
     *
     * 首次初始化前使用 delete 兜底清理冷启动残留，并在创建后全局复用该实例。
     */
    private fun getOrCreateCache(
        context: Context,
        maxBytes: Long = MAX_CACHE_BYTES,
        customDir: File? = null,
    ): SimpleCache {
        var createdCache: SimpleCache? = null
        var pendingSubscriptions: List<FullCacheSubscription> = emptyList()
        val result =
            synchronized(lock) {
                var current = cacheInstance
                if (current == null) {
                    val cacheFolder = customDir ?: File(context.cacheDir, CACHE_DIR_NAME)
                    // 首次实例前兜底清理冷启动残留
                    if (cacheFolder.exists()) {
                        try {
                            SimpleCache.delete(cacheFolder, StandaloneDatabaseProvider(context))
                        } catch (e: Exception) {
                            logWarn(
                                "Failed to delete stale cache folder prior to instance creation",
                                e,
                            )
                        }
                    }
                    current =
                        SimpleCache(
                            cacheFolder,
                            LeastRecentlyUsedCacheEvictor(maxBytes),
                            StandaloneDatabaseProvider(context),
                        )
                    cacheInstance = current
                    createdCache = current
                    pendingSubscriptions = fullCacheSubscriptions.toList()
                }
                current
            }
        createdCache?.let { cache ->
            for (subscription in pendingSubscriptions) {
                subscription.attachIfNeeded(cache)
            }
        }
        return result
    }

    private fun acquireInternalLease() {
        synchronized(lock) { activeLeaseCount++ }
    }

    private fun releaseInternalLease(context: Context) {
        var shouldClean = false
        synchronized(lock) {
            if (activeLeaseCount > 0) {
                activeLeaseCount--
            }
            if (activeLeaseCount == 0 && pendingCleanup) {
                pendingCleanup = false
                shouldClean = true
            }
        }
        if (shouldClean) {
            appScope.launch { performCleanup(context) }
        }
    }

    /**
     * 执行播放器缓存清理。
     *
     * 仅清理 player_cache 目录下的媒体资源，绝不触碰其他任何缓存或数据。
     */
    internal fun performCleanup(context: Context) {
        synchronized(lock) {
            if (activeLeaseCount > 0) {
                pendingCleanup = true
                return
            }
            val current = cacheInstance
            var allCleaned = true
            if (current != null) {
                // 保留同一 SimpleCache 实例，使用 removeResource 清理所有缓存内容
                val keys =
                    try {
                        current.keys.toList()
                    } catch (e: Exception) {
                        logWarn("Failed to enumerate cache keys during cleanup", e)
                        allCleaned = false
                        emptyList()
                    }
                for (key in keys) {
                    try {
                        current.removeResource(key)
                    } catch (e: Exception) {
                        logWarn("Failed to remove cache resource during cleanup", e)
                        allCleaned = false
                    }
                }
            } else {
                allCleaned = purgeDiskRemnants(context)
            }
            // 删除没成功不能当 clean 成功，标记仍 pending 以便有机会重试
            pendingCleanup = !allCleaned
        }
    }

    /** 清理磁盘残留目录，仅在 SimpleCache 实例未创建时调用。返回是否全部清理成功。 */
    private fun purgeDiskRemnants(context: Context): Boolean {
        val cacheFolder = File(context.cacheDir, CACHE_DIR_NAME)
        if (!cacheFolder.exists()) {
            return true
        }
        return try {
            SimpleCache.delete(cacheFolder, StandaloneDatabaseProvider(context))
            val removed = !cacheFolder.exists()
            if (!removed) logWarn("播放缓存目录仍有残留，将在下次清理时重试")
            removed
        } catch (e: Exception) {
            logWarn("Failed to purge disk remnants in $CACHE_DIR_NAME", e)
            false
        }
    }

    /** 统计当前在线播放缓存占用的媒体数据字节数（忽略空索引文件，确保清理后准确显示 0 B）。 */
    internal fun getCachedBytes(context: Context): Long {
        synchronized(lock) {
            val current = cacheInstance
            if (current != null) {
                return runCatching { current.cacheSpace }.getOrDefault(0L).coerceAtLeast(0L)
            }
            val cacheFolder = File(context.cacheDir, CACHE_DIR_NAME)
            if (!cacheFolder.exists()) return 0L
            return cacheFolder
                .walkTopDown()
                .filter { it.isFile && !it.name.endsWith(".exi", ignoreCase = true) }
                .sumOf { it.length().coerceAtLeast(0L) }
        }
    }

    /**
     * 事件驱动观察指定在线播放地址是否已完整缓存在本地磁盘播放缓存中。
     *
     * 仅在 `http`/`https` 地址上按 [playbackResourceKey] 订阅 [SimpleCache] 的分片增删事件，
     * 平时零轮询、零线程切换、零锁竞争；若订阅时尚未初始化缓存实例，会在首次创建 [SimpleCache] 后自动挂载监听。
     *
     * @param sourceUri 当前播放媒体的业务 URI 字符串
     * @return 持续推送当前资源是否已完整覆盖 `[0, contentLength)` 的去重 [Flow]
     */
    fun observeFullyCached(sourceUri: String?): Flow<Boolean> {
        val raw = sourceUri?.trim()?.takeIf { it.isNotEmpty() } ?: return flowOf(false)
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return flowOf(false)
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return flowOf(false)
        val key = playbackResourceKey(uri)
        return callbackFlow {
                val subscription = FullCacheSubscription(key = key) { fullyCached -> trySend(fullyCached) }
                val existingCache =
                    synchronized(lock) {
                        fullCacheSubscriptions.add(subscription)
                        cacheInstance
                    }
                if (existingCache != null) {
                    subscription.attachIfNeeded(existingCache)
                } else {
                    trySend(false)
                }
                awaitClose {
                    synchronized(lock) { fullCacheSubscriptions.remove(subscription) }
                    subscription.detach()
                }
            }
            .buffer(Channel.CONFLATED)
            .distinctUntilChanged()
            .flowOn(Dispatchers.IO)
    }

    private fun isCacheResourceComplete(cache: Cache, key: String): Boolean =
        runCatching {
                val contentLength = ContentMetadata.getContentLength(cache.getContentMetadata(key))
                contentLength > 0L && cache.isCached(key, 0L, contentLength)
            }
            .getOrDefault(false)

    /** 在数据源抵达 EOF 或关闭提交元数据后，唤醒订阅同一缓存键的观察者重新评估完整度。 */
    private fun notifyKeySubscriptions(key: String?) {
        if (key.isNullOrEmpty()) return
        val targets: List<FullCacheSubscription>
        val currentCache: SimpleCache
        synchronized(lock) {
            currentCache = cacheInstance ?: return
            targets = fullCacheSubscriptions.filter { it.key == key }
        }
        for (subscription in targets) {
            subscription.refresh(currentCache)
        }
    }

    private class FullCacheSubscription(
        val key: String,
        private val onStateChanged: (Boolean) -> Unit,
    ) {
        private val attachedCache = AtomicReference<SimpleCache?>()
        private val disposed = AtomicBoolean(false)

        private val listener =
            object : Cache.Listener {
                override fun onSpanAdded(cache: Cache, span: CacheSpan) {
                    onStateChanged(isCacheResourceComplete(cache, key))
                }

                override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
                    onStateChanged(isCacheResourceComplete(cache, key))
                }

                override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) =
                    Unit
            }

        fun attachIfNeeded(cache: SimpleCache) {
            if (disposed.get() || !attachedCache.compareAndSet(null, cache)) return
            runCatching {
                cache.addListener(key, listener)
                onStateChanged(isCacheResourceComplete(cache, key))
            }
            if (disposed.get()) {
                attachedCache.compareAndSet(cache, null)
                runCatching { cache.removeListener(key, listener) }
            }
        }

        fun refresh(cache: SimpleCache) {
            if (disposed.get()) return
            onStateChanged(isCacheResourceComplete(cache, key))
        }

        fun detach() {
            disposed.set(true)
            val cache = attachedCache.getAndSet(null) ?: return
            runCatching { cache.removeListener(key, listener) }
        }
    }

    /** 供测试使用的自定义初始化（如小预算 LRU 夹具）。 */
    @VisibleForTesting
    internal fun initForTesting(
        context: Context,
        maxBytes: Long = MAX_CACHE_BYTES,
        customDir: File? = null,
    ): SimpleCache {
        synchronized(lock) {
            resetForTesting()
            cachedAppContext = context.applicationContext
            return getOrCreateCache(context.applicationContext, maxBytes, customDir)
        }
    }

    /** 供测试重置全局状态，避免不同测试用例与 Robolectric cacheDir 相互污染。 */
    @VisibleForTesting
    internal fun resetForTesting() {
        val staleSubscriptions: List<FullCacheSubscription>
        synchronized(lock) {
            staleSubscriptions = fullCacheSubscriptions.toList()
            fullCacheSubscriptions.clear()
        }
        for (subscription in staleSubscriptions) {
            subscription.detach()
        }
        synchronized(lock) {
            cacheInstance?.let {
                try {
                    it.release()
                } catch (e: Exception) {
                    logWarn("Failed to release SimpleCache during reset", e)
                }
            }
            cacheInstance = null
            activeLeaseCount = 0
            pendingCleanup = false
            cachedAppContext = null
        }
    }

    /** 查询当前是否存在待处理的延迟或失败重试清理标记，供测试校验失败恢复状态。 */
    @VisibleForTesting
    internal fun isPendingCleanup(): Boolean = synchronized(lock) { pendingCleanup }

    /** 包装 DataSource，在 open 时自动登记租约，在 open 失败或 close 时正确释放租约并关闭底层资源。 */
    private class LeasedDataSource(
        private val onOpen: () -> Unit,
        private val onClose: () -> Unit,
        private val delegateProvider: () -> DataSource,
    ) : DataSource {
        private var delegate: DataSource? = null
        private val pendingListeners = mutableListOf<TransferListener>()
        private var isOpened = false
        private var activeCacheKey: String? = null

        private fun getOrCreateDelegate(): DataSource {
            synchronized(this) {
                var d = delegate
                if (d == null) {
                    d = delegateProvider()
                    for (listener in pendingListeners) {
                        d.addTransferListener(listener)
                    }
                    pendingListeners.clear()
                    delegate = d
                }
                return d
            }
        }

        override fun addTransferListener(transferListener: TransferListener) {
            synchronized(this) {
                val d = delegate
                if (d != null) {
                    d.addTransferListener(transferListener)
                } else {
                    pendingListeners.add(transferListener)
                }
            }
        }

        override fun open(dataSpec: DataSpec): Long {
            onOpen()
            val cacheKey = dataSpec.key ?: playbackResourceKey(dataSpec.uri)
            try {
                val d = getOrCreateDelegate()
                val bytes = d.open(dataSpec)
                synchronized(this) {
                    isOpened = true
                    activeCacheKey = cacheKey
                }
                return bytes
            } catch (openException: Throwable) {
                try {
                    synchronized(this) { delegate?.close() }
                } catch (closeException: Throwable) {
                    openException.addSuppressed(closeException)
                } finally {
                    synchronized(this) {
                        delegate = null
                        activeCacheKey = null
                    }
                    onClose()
                }
                throw openException
            }
        }

        /** 从已打开的底层数据源读取字节；未先调用 [open] 时立即快速失败。 */
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val activeDelegate =
                delegate
                    ?: throw IllegalStateException("LeasedDataSource read called before open")
            val count = activeDelegate.read(buffer, offset, length)
            if (count == androidx.media3.common.C.RESULT_END_OF_INPUT) {
                notifyKeySubscriptions(synchronized(this) { activeCacheKey })
            }
            return count
        }

        override fun getUri(): Uri? = delegate?.uri

        override fun getResponseHeaders(): Map<String, List<String>> =
            delegate?.responseHeaders ?: emptyMap()

        override fun close() {
            var needOnClose = false
            var closedKey: String? = null
            try {
                synchronized(this) { delegate?.close() }
            } finally {
                synchronized(this) {
                    delegate = null
                    closedKey = activeCacheKey
                    activeCacheKey = null
                    if (isOpened) {
                        isOpened = false
                        needOnClose = true
                    }
                }
                if (needOnClose) {
                    notifyKeySubscriptions(closedKey)
                    onClose()
                }
            }
        }
    }
}
