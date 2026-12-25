package me.rerere.awara.data.entity

import java.time.Instant
import kotlinx.serialization.Serializable
import me.rerere.awara.util.InstantSerializer

@Serializable
data class User(
    val id: String,
    val username: String? = null,
    val name: String? = null,
    @Serializable(with = InstantSerializer::class) val createdAt: Instant,
    @Serializable(with = InstantSerializer::class) val deletedAt: Instant?,
    val followedBy: Boolean,
    val following: Boolean,
    val friend: Boolean,
    val premium: Boolean,
    val role: String,
    @Serializable(with = InstantSerializer::class) val seenAt: Instant?,
    val status: String? = null,
    @Serializable(with = InstantSerializer::class) val updatedAt: Instant,
    val avatar: File?,
) {
    // 账号注销或无有效用户名时不暴露主页导航标识
    val profileIdentifier: String?
        get() = if (deletedAt != null || username.isNullOrBlank()) null else username
}

/**
 * 解析用于界面展示的用户名称；当昵称与用户名均为空白时返回 `null`，由界面层回退本地化未知用户文案。
 *
 * @param user 目标用户实体
 * @return 可用于展示的昵称或用户名，缺失时返回 `null`
 */
internal fun resolveUserDisplayName(user: User?): String? =
    user?.name?.takeIf { it.isNotBlank() } ?: user?.username?.takeIf { it.isNotBlank() }

@Serializable
data class Follower(
    val id: Int,
    @Serializable(with = InstantSerializer::class) val createdAt: Instant,
    val follower: User,
)

@Serializable
data class Following(
    val id: Int,
    @Serializable(with = InstantSerializer::class) val createdAt: Instant,
    val user: User,
)
