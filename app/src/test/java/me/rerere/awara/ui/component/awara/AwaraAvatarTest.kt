package me.rerere.awara.ui.component.awara

import android.graphics.drawable.ColorDrawable
import androidx.compose.ui.unit.dp
import coil.Coil
import coil.ImageLoader
import coil.decode.DataSource
import coil.request.ErrorResult
import coil.request.SuccessResult
import java.io.IOException
import me.rerere.awara.data.entity.DEFAULT_AVATAR_URL
import me.rerere.awara.ui.style.AwaraStyle
import me.rerere.awara.ui.style.AwaraStyleProvider
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import me.rerere.awara.ui.style.runCompose
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val MISSING = "https://i.iwara.tv/image/avatar/gone/a.jpg"

/** 没有头像的人都用网站的默认头像，不用名字首字母。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], shadows = [DefaultSettingsMmkv::class], instrumentedPackages = [MMKV_PACKAGE])
class AwaraAvatarTest {
    private val requested = mutableListOf<Any>()

    @After fun tearDown() = Coil.reset()

    private fun show(model: Any?) {
        val app = RuntimeEnvironment.getApplication()
        Coil.setImageLoader(
            ImageLoader.Builder(app)
                .components {
                    add { chain ->
                        val url = chain.request.data
                        requested += url
                        if (url == MISSING) ErrorResult(null, chain.request, IOException("404"))
                        else SuccessResult(ColorDrawable(), chain.request, DataSource.NETWORK)
                    }
                }
                .build()
        )
        runCompose(
            content = {
                AwaraStyleProvider(AwaraStyle.Material3, darkTheme = false, reducedMotion = true) {
                    AwaraAvatar(model, 32.dp)
                }
            }
        ) {
            it.settle()
        }
    }

    @Test
    fun peopleWithoutAnAvatarGetTheDefaultOne() {
        show(null)
        assertEquals(listOf<Any>(DEFAULT_AVATAR_URL), requested)
    }

    @Test
    fun anAvatarThatFailsToLoadIsReplacedByTheDefaultOne() {
        show(MISSING)
        assertEquals(listOf<Any>(MISSING, DEFAULT_AVATAR_URL), requested)
    }
}
