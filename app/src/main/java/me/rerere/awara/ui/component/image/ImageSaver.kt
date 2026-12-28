package me.rerere.awara.ui.component.image

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.rerere.awara.R
import me.rerere.awara.data.image.ImageGallery
import me.rerere.awara.data.image.ImageSaveResult
import me.rerere.awara.ui.component.awara.AwaraSnackbarState
import me.rerere.awara.ui.style.Awara
import me.rerere.awara.ui.theme.icon.AwaraIconSet
import org.koin.compose.koinInject

/** 保存超过这么久（毫秒）才提示正在保存，很快存完的不多闪一条提示 */
private const val SAVING_HINT_DELAY_MS = 400L

/** 把图片存进相册，过程和结果用提示条告诉用户。用 [rememberImageSaver] 创建。 */
@Stable
class ImageSaver
internal constructor(
    private val gallery: ImageGallery,
    private val snackbar: AwaraSnackbarState,
    private val icons: AwaraIconSet,
    private val context: Context,
    private val scope: CoroutineScope,
) {
    internal lateinit var askForPermission: () -> Unit
    private var waitingForPermission: String? = null

    /** 正在保存，这时再点不起作用 */
    var isSaving by mutableStateOf(false)
        private set

    /** 保存 [url] 这张图。旧系统上没有存储权限时先申请。 */
    fun save(url: String) {
        if (isSaving) return
        if (gallery.needsStoragePermission()) {
            waitingForPermission = url
            askForPermission()
            return
        }
        isSaving = true
        scope.launch {
            val hint = launch {
                delay(SAVING_HINT_DELAY_MS)
                snackbar.show(context.getString(R.string.image_saving), persistent = true)
            }
            try {
                val result = gallery.save(url)
                hint.cancel()
                snackbar.show(
                    message = context.getString(result.message),
                    icon =
                        if (result == ImageSaveResult.Saved) icons.checkCircle else icons.warning,
                )
            } finally {
                isSaving = false
            }
        }
    }

    internal fun onPermissionResult(granted: Boolean) {
        val url = waitingForPermission ?: return
        waitingForPermission = null
        if (granted) {
            save(url)
            return
        }
        snackbar.show(
            message = context.getString(R.string.image_save_permission_required),
            actionLabel = context.getString(R.string.go_to_settings),
            onAction = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    )
                )
            },
            icon = icons.warning,
        )
    }
}

private val ImageSaveResult.message: Int
    get() =
        when (this) {
            ImageSaveResult.Saved -> R.string.image_save_success
            ImageSaveResult.TooLarge -> R.string.image_too_large
            ImageSaveResult.NotAnImage -> R.string.image_invalid_type
            ImageSaveResult.Failed -> R.string.image_save_failed
        }

/**
 * 创建并记住图片保存器。
 *
 * @param snackbar 提示显示在哪里
 */
@Composable
fun rememberImageSaver(snackbar: AwaraSnackbarState): ImageSaver {
    val gallery = koinInject<ImageGallery>()
    val icons = Awara.icons
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saver =
        remember(gallery, snackbar, icons, context, scope) {
            ImageSaver(gallery, snackbar, icons, context, scope)
        }
    val permission =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
            saver::onPermissionResult,
        )
    saver.askForPermission = { permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) }
    return saver
}
