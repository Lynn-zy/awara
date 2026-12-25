package me.rerere.awara.ui.stores

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import me.rerere.awara.data.dto.AccessTokenRes
import me.rerere.awara.data.dto.ProfileDto
import me.rerere.awara.data.dto.Self
import me.rerere.awara.data.entity.Tag
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.APIResult
import me.rerere.awara.data.source.runAPICatching
import me.rerere.compose_setting.preference.mmkvPreference
import me.rerere.compose_setting.preference.rememberStringPreference
import org.koin.compose.koinInject

private const val TAG = "UserStore"
private const val HTTP_UNAUTHORIZED = 401
private val DEFAULT_RECOVERY_RETRY_DELAYS_MS = longArrayOf(1_500L, 3_000L, 6_000L)

/** 当前登录会话的恢复状态。 */
sealed interface UserSessionStatus {
    /** 本地无登录凭据，处于明确未登录态。 */
    data object LoggedOut : UserSessionStatus

    /** 本地持有刷新令牌，正在刷新访问令牌或拉取自身资料。 */
    data object Recovering : UserSessionStatus

    /** 已成功获取自身资料，处于有效登录态。 */
    data object Authenticated : UserSessionStatus

    /** 本地仍持有刷新令牌，但因网络波动或临时故障暂未恢复，可自动与手动重试。 */
    data object RecoveryFailed : UserSessionStatus

    /** 刷新令牌已被服务端判定无效（HTTP 401），需重新登录。 */
    data object SessionExpired : UserSessionStatus
}

/** 持久化会话令牌读写边界，便于同包单测与底层 MMKV 存储解耦。 */
internal interface SessionTokenStorage {
    /** 读取当前持久化保存的刷新令牌；无记录时返回空串。 */
    fun readRefreshToken(): String

    /** 持久化写入最新的访问令牌（副作用：更新本地存储中的 `access_token`）。 */
    fun writeAccessToken(token: String)

    /** 清除本地持久化的全部会话令牌（副作用：删除 `refresh_token` 与 `access_token`）。 */
    fun clearTokens()
}

private object MmkvSessionTokenStorage : SessionTokenStorage {
    override fun readRefreshToken(): String = mmkvPreference.getString("refresh_token", "").orEmpty()

    override fun writeAccessToken(token: String) {
        mmkvPreference.putString("access_token", token)
    }

    override fun clearTokens() {
        mmkvPreference.remove("refresh_token")
        mmkvPreference.remove("access_token")
    }
}

/** 当前登录会话的用户状态快照。 */
data class UserStoreState(
    val refreshing: Boolean = true,
    val sessionStatus: UserSessionStatus = UserSessionStatus.LoggedOut,
    val user: User? = null,
    val profile: ProfileDto? = null,
    val tagBlacklist: List<Tag> = emptyList(),
)

/** 有没有账号：已经登录，或者正在恢复、恢复失败还能重试。登录过期不算，要重新登录。 */
val UserStoreState.hasAccount: Boolean
    get() =
        user != null ||
            sessionStatus == UserSessionStatus.Recovering ||
            sessionStatus == UserSessionStatus.RecoveryFailed

private enum class RecoveryAttemptOutcome {
    AUTHENTICATED,
    TRANSIENT_FAILURE,
    SESSION_EXPIRED,
    STALE_OR_LOGGED_OUT,
}

/**
 * 基于 StateFlow 的轻量用户会话状态容器，承载登录用户信息、黑名单标签、登出清理及可重试的串行会话恢复。
 */
class UserStore
internal constructor(
    initialState: UserStoreState = UserStoreState(),
    private val tokenStorage: SessionTokenStorage = MmkvSessionTokenStorage,
) {
    /** 默认构造：使用 MMKV 持久化令牌存储与默认初始状态。 */
    constructor() : this(initialState = UserStoreState(), tokenStorage = MmkvSessionTokenStorage)

    private val _state = MutableStateFlow(initialState)
    val state: StateFlow<UserStoreState> = _state.asStateFlow()

    private val _recoveryTrigger = MutableStateFlow(0L)
    internal val recoveryTrigger: StateFlow<Long> = _recoveryTrigger.asStateFlow()

    private val sessionGeneration = AtomicLong(0L)
    private val retryWakeupSignal = AtomicReference<CompletableDeferred<Unit>?>(null)
    private val retryRequestedWhileInFlight = AtomicBoolean(false)

    private fun applySelf(self: Self) {
        _state.update {
            it.copy(
                refreshing = false,
                sessionStatus = UserSessionStatus.Authenticated,
                user = self.user,
                tagBlacklist = self.tagBlacklist,
                profile = self.profile,
            )
        }
    }

    private fun resetSessionState(status: UserSessionStatus) {
        _state.update {
            it.copy(
                refreshing = false,
                sessionStatus = status,
                user = null,
                profile = null,
                tagBlacklist = emptyList(),
            )
        }
    }

    /**
     * 请求重新尝试恢复登录态（用于网络恢复、切回前台、手动点击重试或登录成功后补拉）。
     *
     * 副作用：
     * - 若当前处于 `RecoveryFailed` 或 `force == true`，递增恢复触发器启动新一轮恢复；
     * - 若当前处于 `Recovering` 的退避等待期，立即唤醒等待进入下一次尝试；
     * - 若当前正在执行在途请求，则记下补拉标志，本轮失败后立即追加一次最新网络下的尝试。
     *
     * @param force 为 true 时无视当前恢复状态，强制触发新一轮会话恢复
     * @return 是否实际接纳并调度了本次恢复请求
     */
    fun requestRecovery(force: Boolean = false): Boolean {
        if (force) {
            retryRequestedWhileInFlight.set(false)
            retryWakeupSignal.getAndSet(null)?.complete(Unit)
            _recoveryTrigger.update { it + 1L }
            return true
        }
        val current = _state.value
        if (current.user != null || tokenStorage.readRefreshToken().isBlank()) return false
        return when (current.sessionStatus) {
            UserSessionStatus.RecoveryFailed -> {
                _recoveryTrigger.update { it + 1L }
                true
            }

            UserSessionStatus.Recovering -> {
                val waitingSignal = retryWakeupSignal.getAndSet(null)
                if (waitingSignal != null) {
                    waitingSignal.complete(Unit)
                } else {
                    // 正在执行在途网络请求，记录补拉意图，确保本轮失败后立刻再试而不漏掉刚连通的网络
                    retryRequestedWhileInFlight.set(true)
                }
                true
            }

            UserSessionStatus.LoggedOut,
            UserSessionStatus.Authenticated,
            UserSessionStatus.SessionExpired -> false
        }
    }

    /** 当前是否持有本地刷新令牌且仍需恢复登录态（处于恢复中或失败待重试状态）。 */
    fun needsAutomaticRecovery(): Boolean {
        val current = _state.value
        return current.user == null &&
            (current.sessionStatus == UserSessionStatus.RecoveryFailed ||
                current.sessionStatus == UserSessionStatus.Recovering) &&
            tokenStorage.readRefreshToken().isNotBlank()
    }

    /**
     * 从 [tokenStorage] 读取刷新令牌并串行执行会话恢复：先刷新 access_token，成功后再拉取自身资料；
     * 首次遇到临时故障时立即释放启动首屏等待（`refreshing = false`），再按退避延迟自动重试，
     * 期间支持外部通过 [requestRecovery] 立即唤醒退避或在末次失败后补拉一次。
     *
     * @param renewToken 刷新访问令牌的接口调用
     * @param getSelfProfile 获取当前登录用户资料的接口调用
     * @param retryDelaysMs 首次失败后的后台自动重试退避间隔（毫秒）
     * @param waitForRetry 退避等待函数，接收等待时长与可提前唤醒信号；单测可注入可控实现
     */
    internal suspend fun restoreSession(
        renewToken: suspend () -> AccessTokenRes,
        getSelfProfile: suspend () -> Self,
        retryDelaysMs: LongArray = DEFAULT_RECOVERY_RETRY_DELAYS_MS,
        waitForRetry: suspend (Long, CompletableDeferred<Unit>) -> Unit = { ms, wakeup ->
            withTimeoutOrNull(ms) { wakeup.await() }
        },
    ) {
        val generation = sessionGeneration.incrementAndGet()
        retryRequestedWhileInFlight.set(false)
        retryWakeupSignal.getAndSet(null)?.complete(Unit)

        if (tokenStorage.readRefreshToken().isBlank()) {
            // 401 清理本地令牌后会再次收到空 refresh_token，保留过期提示而非覆写为普通未登录
            val nextStatus =
                if (_state.value.sessionStatus == UserSessionStatus.SessionExpired) {
                    UserSessionStatus.SessionExpired
                } else {
                    UserSessionStatus.LoggedOut
                }
            resetSessionState(nextStatus)
            return
        }

        _state.update { it.copy(sessionStatus = UserSessionStatus.Recovering) }

        val firstOutcome = attemptSingleRestore(generation, renewToken, getSelfProfile)
        // 无论首次尝试成功或失败都立刻放行首屏，避免网络抖动或离线场景卡死启动页
        if (generation == sessionGeneration.get()) {
            _state.update { it.copy(refreshing = false) }
        }
        if (firstOutcome != RecoveryAttemptOutcome.TRANSIENT_FAILURE) return

        var retryIndex = 0
        while (true) {
            if (generation != sessionGeneration.get() || tokenStorage.readRefreshToken().isBlank()) {
                return
            }
            val immediateRetry = retryRequestedWhileInFlight.getAndSet(false)
            if (!immediateRetry) {
                if (retryIndex >= retryDelaysMs.size) break
                val delayMs = retryDelaysMs[retryIndex++]
                val wakeup = CompletableDeferred<Unit>()
                retryWakeupSignal.set(wakeup)
                try {
                    waitForRetry(delayMs, wakeup)
                } finally {
                    retryWakeupSignal.compareAndSet(wakeup, null)
                }
                // 退避期间若通过 requestRecovery 唤醒，清空可能残留的在途标志后再发起重试
                retryRequestedWhileInFlight.set(false)
            }
            if (generation != sessionGeneration.get() || tokenStorage.readRefreshToken().isBlank()) {
                return
            }
            val outcome = attemptSingleRestore(generation, renewToken, getSelfProfile)
            if (outcome != RecoveryAttemptOutcome.TRANSIENT_FAILURE) return
        }

        if (generation == sessionGeneration.get()) {
            _state.update { current ->
                if (current.user == null && current.sessionStatus == UserSessionStatus.Recovering) {
                    current.copy(sessionStatus = UserSessionStatus.RecoveryFailed)
                } else {
                    current
                }
            }
        }
    }

    private suspend fun attemptSingleRestore(
        generation: Long,
        renewToken: suspend () -> AccessTokenRes,
        getSelfProfile: suspend () -> Self,
    ): RecoveryAttemptOutcome {
        if (generation != sessionGeneration.get() || tokenStorage.readRefreshToken().isBlank()) {
            return RecoveryAttemptOutcome.STALE_OR_LOGGED_OUT
        }

        logInfo("UserStore: renew access token start")
        val renewResult = runAPICatching { renewToken() }
        if (generation != sessionGeneration.get()) return RecoveryAttemptOutcome.STALE_OR_LOGGED_OUT

        when (renewResult) {
            is APIResult.Success -> {
                tokenStorage.writeAccessToken(renewResult.data.accessToken)
                logInfo("UserStore: renew access token success")
            }

            is APIResult.Error -> {
                logWarn("UserStore: renew access token error: $renewResult")
                if (renewResult.status == HTTP_UNAUTHORIZED) {
                    tokenStorage.clearTokens()
                    resetSessionState(UserSessionStatus.SessionExpired)
                    return RecoveryAttemptOutcome.SESSION_EXPIRED
                }
                return RecoveryAttemptOutcome.TRANSIENT_FAILURE
            }

            is APIResult.Exception -> {
                if (renewResult.exception is CancellationException) throw renewResult.exception
                logWarn("UserStore: renew access token exception", renewResult.exception)
                return RecoveryAttemptOutcome.TRANSIENT_FAILURE
            }
        }

        logInfo("UserStore: get user info start")
        val profileResult = runAPICatching { getSelfProfile() }
        if (generation != sessionGeneration.get()) return RecoveryAttemptOutcome.STALE_OR_LOGGED_OUT

        return when (profileResult) {
            is APIResult.Success -> {
                applySelf(profileResult.data)
                logInfo("UserStore: get user info success")
                RecoveryAttemptOutcome.AUTHENTICATED
            }

            is APIResult.Error -> {
                logWarn("UserStore: get user info error: $profileResult")
                RecoveryAttemptOutcome.TRANSIENT_FAILURE
            }

            is APIResult.Exception -> {
                if (profileResult.exception is CancellationException) throw profileResult.exception
                logWarn("UserStore: get user info exception", profileResult.exception)
                RecoveryAttemptOutcome.TRANSIENT_FAILURE
            }
        }
    }

    /** 清空本地持久化令牌并重置内存中的会话状态。 */
    fun logout() {
        sessionGeneration.incrementAndGet()
        retryRequestedWhileInFlight.set(false)
        retryWakeupSignal.getAndSet(null)?.complete(Unit)
        tokenStorage.clearTokens()
        resetSessionState(UserSessionStatus.LoggedOut)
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

val LocalUserStore = staticCompositionLocalOf { UserStore() }

/** 在 Compose 中订阅当前 UserStore 状态。 */
@Composable
fun UserStore.collectAsState(): UserStoreState = state.collectAsState().value

/**
 * 承载全局登录态生命周期：监听持久化 `refresh_token` 与恢复触发器并串行刷新令牌和用户资料，
 * 同时注册应用返回前台与系统网络连通监听以自动补拉登录态。
 *
 * @param userRepo 用户仓库，用于发起令牌刷新与获取自身资料请求
 * @param content 依赖全局登录态的子界面树
 */
@Composable
fun UserStoreProvider(
    userRepo: UserRepo = koinInject(),
    content: @Composable () -> Unit,
) {
    val store = LocalUserStore.current
    val refreshToken by rememberStringPreference(key = "refresh_token", default = "")
    val recoveryTrigger by store.recoveryTrigger.collectAsState()

    // 将令牌刷新与拉取用户资料串行合并，避免并发拿旧 access_token 抢跑以及失败后永久失联
    LaunchedEffect(refreshToken, recoveryTrigger) {
        store.restoreSession(
            renewToken = { userRepo.renewToken() },
            getSelfProfile = { userRepo.getSelfProfile() },
        )
    }

    ObserveForegroundSessionRecovery(store)
    ObserveNetworkSessionRecovery(store)

    content()
}

@Composable
private fun ObserveForegroundSessionRecovery(store: UserStore) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, store) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                store.requestRecovery()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

@Composable
private fun ObserveNetworkSessionRecovery(store: UserStore) {
    val context = LocalContext.current
    DisposableEffect(context, store) {
        val connectivityManager =
            context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE)
                as? ConnectivityManager ?: return@DisposableEffect onDispose {}
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                private var lastValidatedNetwork: Network? = null

                override fun onAvailable(network: Network) {
                    store.requestRecovery()
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities,
                ) {
                    // 仅在网络首次进入已验证连通态时触发补拉，避免同一网络信号变化反复重试
                    val validated =
                        networkCapabilities.hasCapability(
                            NetworkCapabilities.NET_CAPABILITY_VALIDATED
                        )
                    if (validated && lastValidatedNetwork != network) {
                        lastValidatedNetwork = network
                        store.requestRecovery()
                    }
                }

                override fun onLost(network: Network) {
                    if (lastValidatedNetwork == network) {
                        lastValidatedNetwork = null
                    }
                }
            }
        val registered =
            runCatching {
                    connectivityManager.registerDefaultNetworkCallback(callback)
                    true
                }
                .getOrElse { error ->
                    logWarn("UserStoreProvider: register network callback failed", error)
                    false
                }
        onDispose {
            if (registered) {
                runCatching { connectivityManager.unregisterNetworkCallback(callback) }
            }
        }
    }
}
