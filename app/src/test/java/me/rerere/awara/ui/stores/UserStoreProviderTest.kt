package me.rerere.awara.ui.stores

import androidx.compose.runtime.CompositionLocalProvider
import java.time.Instant
import me.rerere.awara.data.dto.AccessTokenRes
import me.rerere.awara.data.dto.ProfileDto
import me.rerere.awara.data.dto.Self
import me.rerere.awara.data.repo.LikeChanges
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.SessionTokenStorage
import me.rerere.awara.ui.page.SitePageTestBase
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import me.rerere.awara.ui.style.runCompose
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [33],
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class UserStoreProviderTest : SitePageTestBase() {
    private class Tokens(var refresh: String) : SessionTokenStorage {
        override fun readRefreshToken() = refresh

        override fun readAccessToken() = "access"

        override fun writeAccessToken(token: String) = Unit

        override fun clearTokens() {
            refresh = ""
        }
    }

    override fun respond(method: String, arguments: Array<Any?>): Any =
        when (method) {
            "renewToken" -> AccessTokenRes("access")
            "getSelfProfile" -> {
                val me = user("me")
                Self(
                    tagBlacklist = emptyList(),
                    user = me,
                    profile = ProfileDto(me, header = null, updatedAt = Instant.EPOCH, body = null),
                )
            }
            else -> error("恢复登录不该调用 $method")
        }

    /** 自己退出和登录过期都算，下一个登录的可能是另一个人 */
    @Test
    fun likesAreForgottenOnceTheAccountIsGone() {
        val store = UserStore(UserStoreState(), Tokens("refresh"))
        val changes = LikeChanges()
        runCompose(
            content = {
                CompositionLocalProvider(LocalUserStore provides store) {
                    UserStoreProvider(UserRepo(api), changes) {}
                }
            }
        ) { screen ->
            screen.settle()
            assertEquals("me", store.state.value.user?.id)
            changes.record("video", liked = true)
            store.requestRecovery(force = true)
            screen.settle()
            assertEquals("重新恢复同一个账号时留着", mapOf("video" to true), changes.entries.value)

            store.logout()
            screen.settle()
            assertEquals(emptyMap<String, Boolean>(), changes.entries.value)
        }
    }
}
