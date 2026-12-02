package me.rerere.awara.ui.page.image

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import java.lang.reflect.Proxy
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger
import me.rerere.awara.data.entity.File
import me.rerere.awara.data.entity.Image
import me.rerere.awara.data.entity.User
import me.rerere.awara.data.repo.MediaRepo
import me.rerere.awara.data.repo.UserRepo
import me.rerere.awara.data.source.IwaraAPI
import me.rerere.awara.di.AppDatabase
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import retrofit2.Response

/** 验证图片详情页订阅/取消订阅采用局部状态更新，不再触发整页详情重载。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class ImageVMFollowTest {

    @Test
    fun followOrUnfollowUpdatesAuthorFollowingLocallyWithoutReloadingImage() {
        val getImageCalls = AtomicInteger(0)
        val followCalls = AtomicInteger(0)
        val unfollowCalls = AtomicInteger(0)
        val author =
            User(
                id = "author_1",
                name = "Artist",
                username = "artist_1",
                status = "active",
                role = "user",
                followedBy = false,
                following = false,
                friend = false,
                premium = false,
                seenAt = null,
                avatar = null,
                createdAt = Instant.EPOCH,
                updatedAt = Instant.EPOCH,
                deletedAt = null,
            )
        val thumbnail =
            File(
                id = "file_1",
                mime = "image/jpeg",
                name = "thumb.jpg",
                path = "/thumb.jpg",
                type = "image",
            )
        val image =
            Image(
                id = "img_1",
                slug = null,
                title = "Sample Image",
                body = null,
                rating = "general",
                liked = false,
                numImages = 1,
                numLikes = 10,
                numViews = 100,
                numComments = 0,
                files = emptyList(),
                thumbnail = thumbnail,
                user = author,
                tags = emptyList(),
                createdAt = Instant.EPOCH,
                updatedAt = Instant.EPOCH,
                deletedAt = null,
            )

        val api =
            Proxy.newProxyInstance(
                IwaraAPI::class.java.classLoader,
                arrayOf(IwaraAPI::class.java),
            ) { _, method, _ ->
                when (method.name) {
                    "getImage" -> {
                        getImageCalls.incrementAndGet()
                        image
                    }
                    "followUser" -> {
                        followCalls.incrementAndGet()
                        Response.success(Unit)
                    }
                    "unfollowUser" -> {
                        unfollowCalls.incrementAndGet()
                        Response.success(Unit)
                    }
                    else -> error("Unexpected API call: ${method.name}")
                }
            } as IwaraAPI

        val db =
            Room.inMemoryDatabaseBuilder(
                    RuntimeEnvironment.getApplication(),
                    AppDatabase::class.java,
                )
                .allowMainThreadQueries()
                .build()
        try {
            val vm =
                ImageVM(
                    savedStateHandle = SavedStateHandle(mapOf("id" to "img_1")),
                    mediaRepo = MediaRepo(OkHttpClient(), api),
                    userRepo = UserRepo(api),
                    appDatabase = db,
                )
            shadowOf(Looper.getMainLooper()).idle()

            assertEquals(1, getImageCalls.get())
            assertEquals(false, vm.state.state?.user?.following)

            vm.followOrUnfollow()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, followCalls.get())
            assertEquals(1, getImageCalls.get())
            assertTrue(vm.state.state?.user?.following == true)
            assertFalse(vm.state.followLoading)

            vm.followOrUnfollow()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, unfollowCalls.get())
            assertEquals(1, getImageCalls.get())
            assertTrue(vm.state.state?.user?.following == false)
            assertFalse(vm.state.followLoading)
        } finally {
            db.close()
        }
    }
}
