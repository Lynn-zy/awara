package me.rerere.awara.ui.stores

import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.dto.AccessTokenRes
import me.rerere.awara.data.dto.ProfileDto
import me.rerere.awara.data.dto.Self
import me.rerere.awara.data.entity.User
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import me.rerere.awara.data.source.SessionTokenStorage

/** 验证启动期网络波动下的登录态串行恢复、退避唤醒、在途补拉、401 过期清理与登出竞态隔离。 */
class UserStoreSessionRecoveryTest {

    private class FakeTokenStorage(
        var refreshToken: String = "",
        var accessToken: String = "",
    ) : SessionTokenStorage {
        var clearCount: Int = 0

        override fun readRefreshToken(): String = refreshToken

        override fun readAccessToken(): String = accessToken

        override fun writeAccessToken(token: String) {
            accessToken = token
        }

        override fun clearTokens() {
            clearCount++
            refreshToken = ""
            accessToken = ""
        }
    }

    @Test
    fun startupNetworkFluctuationReleasesSplashImmediatelyAndRecoversViaBackoff() = runBlocking {
        val storage = FakeTokenStorage(refreshToken = "rt_valid")
        val store = UserStore(tokenStorage = storage)
        val recordedDelays = mutableListOf<Long>()
        var renewAttempts = 0
        var profileAttempts = 0
        var splashReleasedBeforeFirstRetry = false

        store.restoreSession(
            renewToken = {
                renewAttempts++
                if (renewAttempts == 1) throw IOException("network blip during splash")
                AccessTokenRes(accessToken = "at_fresh")
            },
            getSelfProfile = {
                profileAttempts++
                assertEquals("at_fresh", storage.accessToken)
                sampleSelf()
            },
            retryDelaysMs = longArrayOf(1_500L, 3_000L),
            waitForRetry = { ms, _ ->
                if (recordedDelays.isEmpty()) {
                    splashReleasedBeforeFirstRetry = !store.state.value.refreshing
                }
                recordedDelays.add(ms)
            },
        )

        assertTrue(splashReleasedBeforeFirstRetry)
        assertEquals(listOf(1_500L), recordedDelays)
        assertEquals(2, renewAttempts)
        assertEquals(1, profileAttempts)
        assertEquals("rt_valid", storage.refreshToken)
        assertEquals("at_fresh", storage.accessToken)
        assertEquals(0, storage.clearCount)
        assertFalse(store.state.value.refreshing)
        assertEquals(UserSessionStatus.Authenticated, store.state.value.sessionStatus)
        assertEquals("u1", store.state.value.user?.id)
    }

    @Test
    fun profileFetchFailureRetriesAndRecoversWithoutLosingRefreshToken() = runBlocking {
        val storage = FakeTokenStorage(refreshToken = "rt_valid")
        val store = UserStore(tokenStorage = storage)
        var profileAttempts = 0

        store.restoreSession(
            renewToken = { AccessTokenRes(accessToken = "at_ok") },
            getSelfProfile = {
                profileAttempts++
                if (profileAttempts == 1) throw IOException("profile timeout")
                sampleSelf()
            },
            retryDelaysMs = longArrayOf(1_000L),
            waitForRetry = { _, _ -> },
        )

        assertEquals(2, profileAttempts)
        assertEquals(UserSessionStatus.Authenticated, store.state.value.sessionStatus)
        assertNotNull(store.state.value.user)
        assertEquals("rt_valid", storage.refreshToken)
    }

    @Test
    fun persistentNetworkOutageEntersRecoveryFailedAndRecoversOnSubsequentTrigger() = runBlocking {
        val storage = FakeTokenStorage(refreshToken = "rt_valid")
        val store = UserStore(tokenStorage = storage)

        store.restoreSession(
            renewToken = { throw IOException("offline") },
            getSelfProfile = { sampleSelf() },
            retryDelaysMs = longArrayOf(1_500L, 3_000L),
            waitForRetry = { _, _ -> },
        )

        assertFalse(store.state.value.refreshing)
        assertEquals(UserSessionStatus.RecoveryFailed, store.state.value.sessionStatus)
        assertNull(store.state.value.user)
        assertEquals("rt_valid", storage.refreshToken)
        assertTrue(store.needsAutomaticRecovery())

        val triggerBefore = store.recoveryTrigger.value
        assertTrue(store.requestRecovery())
        assertEquals(triggerBefore + 1L, store.recoveryTrigger.value)

        // 模拟网络恢复或返回前台重新触发恢复：refreshing 保持 false，不重建主导航
        store.restoreSession(
            renewToken = { AccessTokenRes(accessToken = "at_recovered") },
            getSelfProfile = { sampleSelf() },
            retryDelaysMs = longArrayOf(1_500L),
            waitForRetry = { _, _ -> },
        )

        assertFalse(store.state.value.refreshing)
        assertEquals(UserSessionStatus.Authenticated, store.state.value.sessionStatus)
        assertEquals("u1", store.state.value.user?.id)
        assertFalse(store.needsAutomaticRecovery())
    }

    @Test
    fun requestRecoveryDuringBackoffWakesWaitingRetryImmediately() = runBlocking {
        val storage = FakeTokenStorage(refreshToken = "rt_valid")
        val store = UserStore(tokenStorage = storage)
        val enteredBackoff = CompletableDeferred<Unit>()
        var renewAttempts = 0

        val job = async {
            store.restoreSession(
                renewToken = {
                    renewAttempts++
                    if (renewAttempts == 1) throw IOException("initial blip")
                    AccessTokenRes(accessToken = "at_woken")
                },
                getSelfProfile = { sampleSelf() },
                retryDelaysMs = longArrayOf(60_000L),
                waitForRetry = { _, wakeup ->
                    enteredBackoff.complete(Unit)
                    wakeup.await()
                },
            )
        }

        enteredBackoff.await()
        assertTrue(store.requestRecovery())
        job.await()

        assertEquals(2, renewAttempts)
        assertEquals(UserSessionStatus.Authenticated, store.state.value.sessionStatus)
        assertEquals("at_woken", storage.accessToken)
    }

    @Test
    fun requestRecoveryDuringLastInFlightAttemptSchedulesImmediateFollowUpAttempt() = runBlocking {
        val storage = FakeTokenStorage(refreshToken = "rt_valid")
        val store = UserStore(tokenStorage = storage)
        val attemptInFlight = CompletableDeferred<Unit>()
        val failAttempt = CompletableDeferred<Unit>()
        var renewAttempts = 0

        val job = async {
            store.restoreSession(
                renewToken = {
                    renewAttempts++
                    if (renewAttempts == 1) {
                        attemptInFlight.complete(Unit)
                        failAttempt.await()
                        throw IOException("timed out right as network validated")
                    }
                    AccessTokenRes(accessToken = "at_followup")
                },
                getSelfProfile = { sampleSelf() },
                retryDelaysMs = longArrayOf(),
                waitForRetry = { _, _ -> },
            )
        }

        attemptInFlight.await()
        // 末次在途请求尚未结束时网络连通：记录补拉标志，失败后立刻补试而不漏掉
        assertTrue(store.requestRecovery())
        failAttempt.complete(Unit)
        job.await()

        assertEquals(2, renewAttempts)
        assertEquals(UserSessionStatus.Authenticated, store.state.value.sessionStatus)
        assertEquals("at_followup", storage.accessToken)
    }

    @Test
    fun renewToken403TreatedAsTransientFailureWithoutClearingRefreshToken() = runBlocking {
        val storage = FakeTokenStorage(refreshToken = "rt_valid")
        val store = UserStore(tokenStorage = storage)

        store.restoreSession(
            renewToken = { throw httpException(403, """{"message":"cloudflare"}""") },
            getSelfProfile = { sampleSelf() },
            retryDelaysMs = longArrayOf(),
            waitForRetry = { _, _ -> },
        )

        assertEquals("rt_valid", storage.refreshToken)
        assertEquals(0, storage.clearCount)
        assertEquals(UserSessionStatus.RecoveryFailed, store.state.value.sessionStatus)
        assertTrue(store.needsAutomaticRecovery())
    }

    @Test
    fun renewToken401ClearsTokensAndPreservesSessionExpiredAcrossEmptyTokenSync() = runBlocking {
        val storage = FakeTokenStorage(refreshToken = "rt_expired", accessToken = "at_old")
        val store = UserStore(tokenStorage = storage)

        store.restoreSession(
            renewToken = { throw httpException(401, """{"message":"errors.unauthorized"}""") },
            getSelfProfile = { sampleSelf() },
            retryDelaysMs = longArrayOf(1_500L),
            waitForRetry = { _, _ -> },
        )

        assertEquals(1, storage.clearCount)
        assertEquals("", storage.refreshToken)
        assertEquals("", storage.accessToken)
        assertFalse(store.state.value.refreshing)
        assertEquals(UserSessionStatus.SessionExpired, store.state.value.sessionStatus)
        assertFalse(store.needsAutomaticRecovery())

        // 清空本地令牌后 Compose 观察到 refreshToken 变为 ""，应保留 SessionExpired 提示
        store.restoreSession(
            renewToken = { AccessTokenRes("unused") },
            getSelfProfile = { sampleSelf() },
            retryDelaysMs = longArrayOf(),
            waitForRetry = { _, _ -> },
        )
        assertEquals(UserSessionStatus.SessionExpired, store.state.value.sessionStatus)
    }

    @Test
    fun logoutDuringInFlightRecoveryDiscardsStaleProfileResult() = runBlocking {
        val storage = FakeTokenStorage(refreshToken = "rt_valid")
        val store = UserStore(tokenStorage = storage)
        val renewStarted = CompletableDeferred<Unit>()
        val releaseRenew = CompletableDeferred<AccessTokenRes>()

        val recoveryJob = async {
            store.restoreSession(
                renewToken = {
                    renewStarted.complete(Unit)
                    releaseRenew.await()
                },
                getSelfProfile = { sampleSelf() },
                retryDelaysMs = longArrayOf(),
                waitForRetry = { _, _ -> },
            )
        }

        renewStarted.await()
        store.logout()
        releaseRenew.complete(AccessTokenRes("at_stale"))
        recoveryJob.await()

        assertEquals("", storage.refreshToken)
        assertEquals("", storage.accessToken)
        assertNull(store.state.value.user)
        assertEquals(UserSessionStatus.LoggedOut, store.state.value.sessionStatus)
    }

    @Test
    fun emptyRefreshTokenReleasesSplashImmediatelyWithoutNetworkCalls() = runBlocking {
        val storage = FakeTokenStorage(refreshToken = "")
        val store = UserStore(tokenStorage = storage)
        var called = false

        store.restoreSession(
            renewToken = {
                called = true
                AccessTokenRes("unused")
            },
            getSelfProfile = {
                called = true
                sampleSelf()
            },
        )

        assertFalse(called)
        assertFalse(store.state.value.refreshing)
        assertEquals(UserSessionStatus.LoggedOut, store.state.value.sessionStatus)
        assertNull(store.state.value.user)
    }

    private fun httpException(code: Int, body: String): HttpException =
        HttpException(
            Response.error<String>(code, body.toResponseBody("application/json".toMediaType()))
        )

    private fun sampleSelf(): Self {
        val user =
            User(
                id = "u1",
                username = "tester",
                name = "测试用户",
                createdAt = Instant.EPOCH,
                deletedAt = null,
                followedBy = false,
                following = false,
                friend = false,
                premium = false,
                role = "user",
                seenAt = null,
                status = "active",
                updatedAt = Instant.EPOCH,
                avatar = null,
            )
        return Self(
            tagBlacklist = emptyList(),
            user = user,
            profile = ProfileDto(user = user, header = null, updatedAt = Instant.EPOCH, body = null),
        )
    }
}
