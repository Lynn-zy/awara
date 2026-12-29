package me.rerere.awara.data.user

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.repo.UserRepo

/** 拉黑一个人：先在本机生效，关注过的再去取消关注。点完就离开页面也会做完。 */
class UserBlocker(val blocklist: UserBlocklist, private val userRepo: UserRepo) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableUnfollowed = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** 因为拉黑而取消了关注的人的 id，正显示着他的关注状态的页面据此更新 */
    val unfollowed: SharedFlow<String> = mutableUnfollowed.asSharedFlow()

    /** 名单存不下来时抛出异常，这时什么都没变。 */
    suspend fun block(user: User): BlockUserResult =
        scope
            .async {
                blocklist.blockAndUnfollow(user) { userId ->
                    userRepo.unfollowUser(userId)
                    mutableUnfollowed.tryEmit(userId)
                }
            }
            .await()
}
