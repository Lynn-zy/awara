package me.rerere.awara.ui.page.video

import android.Manifest
import android.content.Intent
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.core.app.ActivityOptionsCompat
import androidx.room.withTransaction
import androidx.work.Configuration
import androidx.work.impl.WorkManagerImpl
import androidx.work.impl.utils.SynchronousExecutor
import androidx.work.impl.utils.taskexecutor.WorkManagerTaskExecutor
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import me.rerere.awara.data.download.DownloadManager
import me.rerere.awara.data.download.VideoDownloadStatus
import me.rerere.awara.data.entity.DownloadItem
import me.rerere.awara.data.entity.DownloadTask
import me.rerere.awara.data.entity.DownloadTaskStatus
import me.rerere.awara.data.entity.DownloadType
import me.rerere.awara.data.entity.File
import me.rerere.awara.ui.component.awara.OverlayTestScreen
import me.rerere.awara.ui.component.awara.runOverlayCompose
import me.rerere.awara.ui.component.player.PlayerState
import me.rerere.awara.ui.page.video.layout.VideoPagePhoneLayout
import me.rerere.awara.ui.page.video.layout.rememberVideoPageState
import me.rerere.awara.ui.style.DefaultSettingsMmkv
import me.rerere.awara.ui.style.MMKV_PACKAGE
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [33],
    qualifiers = "zh-rCN-w400dp-h860dp-xhdpi",
    shadows = [DefaultSettingsMmkv::class],
    instrumentedPackages = [MMKV_PACKAGE],
)
class VideoDownloadTest : VideoPageTestBase() {
    /** 记下弹过哪些系统界面，结果由测试给 */
    private val systemScreens = FakeSystemScreens()

    @Before
    fun prepare() {
        val config =
            Configuration.Builder()
                .setMinimumLoggingLevel(Log.ASSERT)
                .setExecutor(SynchronousExecutor())
                .setTaskExecutor(SynchronousExecutor())
                .build()
        WorkManagerImpl.setDelegate(
            WorkManagerImpl(app, config, WorkManagerTaskExecutor(SynchronousExecutor()), true)
        )
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        qualities = listOf("Source", "540", "360")
        video = { onlineVideo().copy(file = originalFile()) }
    }

    @After fun stopWork() = WorkManagerImpl.setDelegate(null)

    private fun originalFile() =
        File(
            id = "f",
            mime = "video/mp4",
            name = "v.mp4",
            path = "",
            type = "video",
            width = 1080,
            height = 1920,
            size = 1_027_400_000,
        )

    private fun onPage(vm: VideoVM = viewModel(), check: (OverlayTestScreen) -> Unit) {
        vm.settled()
        runOverlayCompose(
            content = {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides systemScreens) {
                    Themed {
                        VideoPagePhoneLayout(
                            vm,
                            rememberVideoPageState(),
                            PlayerState.VideoSize.UNKNOWN,
                        ) {}
                        VideoEventMessages(vm.events, isPlaylistSheetOpen = { false })
                    }
                }
            }
        ) { screen ->
            screen.settle()
            check(screen)
        }
    }

    private fun OverlayTestScreen.downloadButton() =
        requireNotNull(
            listOf("下载", "下载中", "已下载").firstNotNullOfOrNull(::findContentDescription)
        ) {
            "没有下载按钮"
        }

    private fun OverlayTestScreen.downloadState() =
        downloadButton().config.getOrNull(SemanticsProperties.StateDescription)

    private fun OverlayTestScreen.clickDownload() {
        downloadButton().config[SemanticsActions.OnClick].action?.invoke()
        settle()
    }

    private fun OverlayTestScreen.choose(text: String) {
        clickText(text)
        settle()
    }

    private fun OverlayTestScreen.waitForText(text: String) =
        waitUntil({ "没有出现「$text」" }) {
            frames(2)
            findText(text) != null
        }

    private fun OverlayTestScreen.hasTextStartingWith(start: String) =
        allNodes().any { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith(start) } == true
        }

    /** 抽屉里能选的几档 */
    private fun OverlayTestScreen.enabledQualities() =
        listOf("原画", "540p", "360p").filter { name ->
            val row = requireNotNull(findText(name)) { "没有「$name」" }
            SemanticsProperties.Disabled !in row.config
        }

    private fun tasks(): List<DownloadTask> = runBlocking { db.downloadTaskDao().getAllTasksList() }

    private fun task(status: DownloadTaskStatus = DownloadTaskStatus.RUNNING) =
        DownloadTask(
            taskId = "task",
            resourceId = VIDEO_ID,
            title = "在线标题",
            url = "",
            thumbnail = "",
            directoryUri = "",
            status = status,
        )

    private fun downloadedItem(quality: String) =
        DownloadItem(
            id = 1,
            title = "在线标题",
            thumbnail = "",
            uri = "file:///gone.mp4",
            type = DownloadType.VIDEO,
            resourceId = VIDEO_ID,
            time = Instant.EPOCH,
            quality = quality,
        )

    /** 下载任务完成时，应用在一个事务里删掉任务、写进已下载 */
    private fun finishTask(quality: String) = runBlocking {
        db.withTransaction {
            db.downloadTaskDao().delete("task")
            db.downloadDao().insertDownloadItem(downloadedItem(quality))
        }
    }

    @Test
    fun theButtonFollowsTheDownloadWhileThePageStaysOpen() {
        val vm = viewModel()
        onPage(vm) { screen ->
            fun waitFor(state: String) =
                waitUntil({ "按钮没变成「$state」，还是「${screen.downloadState()}」" }) {
                    screen.frames(2)
                    screen.downloadState() == state
                }
            waitFor("未下载")
            runBlocking { db.downloadTaskDao().insert(task()) }
            waitFor("下载中")
            runBlocking { db.downloadTaskDao().delete("task") }
            waitFor("未下载")
            runBlocking { db.downloadTaskDao().insert(task()) }
            waitFor("下载中")
            finishTask("540")
            waitFor("已下载")
            runBlocking { db.downloadDao().deleteDownloadItem(downloadedItem("540")) }
            waitFor("未下载")
        }
    }

    /** 下载完成那一刻不能先闪一下「未下载」 */
    @Test
    fun finishingGoesStraightToDownloaded() {
        val seen = mutableListOf<VideoDownloadStatus>()
        val scope = CoroutineScope(Dispatchers.Main.immediate)
        val manager = GlobalContext.get().get<DownloadManager>()
        scope.launch { manager.observeVideoStatus(VIDEO_ID).collect { seen += it } }
        fun waitForSize(size: Int) = waitUntil({ "$seen" }) { seen.size == size }
        waitForSize(1)
        runBlocking { db.downloadTaskDao().insert(task()) }
        waitForSize(2)
        finishTask("540")
        waitForSize(3)
        scope.cancel()
        val running = VideoDownloadStatus(taskStatus = DownloadTaskStatus.RUNNING)
        assertEquals(
            listOf(VideoDownloadStatus(), running, VideoDownloadStatus(downloadedQuality = "540")),
            seen,
        )
    }

    @Test
    fun aNewVideoOffersEveryQualityAndSaysWhatTheFileWillBeCalled() {
        onPage { screen ->
            screen.clickDownload()
            assertNotNull(screen.findText("选择下载清晰度"))
            assertEquals(listOf("原画", "540p", "360p"), screen.enabledQualities())
            assertNotNull("原画写分辨率和大小", screen.findUnmergedText("1080p · 979.8 MiB"))
            assertNotNull(screen.findText("保存为 Iwara - 在线标题 [abc] [Source].mp4"))

            screen.choose("540p")
            assertNotNull(screen.findText("保存为 Iwara - 在线标题 [abc] [540].mp4"))
            assertEquals("换一档震一下", 1, haptics.vibrations.size)

            screen.pressBack()
            screen.settle()
            screen.clickDownload()
            assertNotNull("上次选的不算", screen.findText("保存为 Iwara - 在线标题 [abc] [Source].mp4"))
            screen.choose("540p")

            screen.choose("下载")
            screen.waitForText("已加入下载任务")
            val task = tasks().single()
            assertEquals("540", task.quality)
            assertEquals("https://files.iwara.tv/d/540", task.url)
            assertNull("抽屉收起来了", screen.findText("选择下载清晰度"))

            screen.choose("查看")
            assertEquals("download/manager", destination().first)
        }
    }

    /** 抽屉收起的动画还没走完时又点了一下 */
    @Test
    fun tappingDownloadTwiceAddsOneTask() {
        onPage { screen ->
            screen.clickDownload()
            screen.clickText("下载")
            screen.frames(2)
            screen.clickText("下载")
            // 第二下要是也算数，会先闪一下「启动下载失败」，再被成功的提示盖掉
            var hasFailed = false
            waitUntil({ "没有加进去" }) {
                screen.frames(1)
                hasFailed = hasFailed || screen.hasTextStartingWith("启动下载失败")
                screen.findText("已加入下载任务") != null
            }
            assertFalse(hasFailed)
            assertEquals(1, tasks().size)
        }
    }

    @Test
    fun aVideoAlreadyInTheTasksLeadsThereInstead() {
        runBlocking { db.downloadTaskDao().insert(task(DownloadTaskStatus.PAUSED)) }
        val vm = viewModel()
        onPage(vm) { screen ->
            waitUntil({ "没读到任务" }) { vm.state.download.taskStatus != null }
            screen.settle()
            screen.clickDownload()
            assertNotNull(screen.findText("下载已暂停"))
            assertNull(screen.findText("选择下载清晰度"))
            screen.choose("查看")
            assertEquals("download/manager", destination().first)
        }
    }

    @Test
    fun aDownloadedVideoOnlyOffersHigherQualities() {
        runBlocking { db.downloadDao().insertDownloadItem(downloadedItem("540")) }
        val vm = viewModel()
        onPage(vm) { screen ->
            waitUntil({ "没读到已下载" }) { vm.state.download.downloadedQuality != null }
            screen.settle()
            screen.clickDownload()
            assertNotNull(screen.findText("下载更高画质"))
            assertEquals(listOf("原画"), screen.enabledQualities())
            assertNotNull("当前那档写着已下载", screen.findUnmergedText("已下载"))
            screen.choose("下载并替换 540p 版本")
            screen.waitForText("已加入下载任务")
            assertEquals("source", tasks().single().quality)
        }
    }

    @Test
    fun theOriginalAlreadyDownloadedOnlySaysSo() {
        runBlocking { db.downloadDao().insertDownloadItem(downloadedItem("Source")) }
        val vm = viewModel()
        onPage(vm) { screen ->
            waitUntil({ "没读到已下载" }) { vm.state.download.downloadedQuality != null }
            screen.settle()
            screen.clickDownload()
            assertNotNull(screen.findText("已下载"))
            assertNull(screen.findText("下载更高画质"))
        }
    }

    /** 站上最高只有 540，已经下过了。正在放本地文件，要拿到播放地址才知道没有更高的 */
    @Test
    fun nothingBetterOnTheSiteOnlySaysSo() {
        qualities = listOf("540", "360")
        val item = downloaded()
        runBlocking {
            val saved = requireNotNull(db.downloadDao().getDownloadItem(item.resourceId))
            db.downloadDao().deleteDownloadItem(saved)
            db.downloadDao().insertDownloadItem(saved.copy(quality = "540"))
        }
        val vm = viewModel()
        onPage(vm) { screen ->
            waitUntil({ "没读到已下载" }) { vm.state.download.downloadedQuality != null }
            screen.settle()
            screen.clickDownload()
            waitUntil({ "没拿到播放地址" }) { vm.state.details.urls.isNotEmpty() }
            screen.settle()
            assertNull(screen.findText("下载更高画质"))
            assertNotNull(screen.findText("已下载"))
        }
    }

    @Test
    fun aMissingSourceIsFetchedInTheSheetAndCanBeRetried() {
        sourceStatus = 500
        val vm = viewModel()
        onPage(vm) { screen ->
            screen.clickDownload()
            screen.waitForText("重试")
            assertNotNull("抽屉还开着", screen.findText("选择下载清晰度"))
            listOf("下载", "用浏览器打开").forEach { button ->
                val node = requireNotNull(screen.findText(button))
                assertTrue("还不能$button", SemanticsProperties.Disabled in node.config)
            }
            assertFalse("原因只在抽屉里说", screen.hasTextStartingWith("视频清晰度加载失败"))

            sourceStatus = 200
            screen.choose("重试")
            screen.waitForText("540p")
            assertEquals(listOf("原画", "540p", "360p"), screen.enabledQualities())
        }
    }

    /** 没给通知权限时先说明原因，允许以后接着下选好的那一档 */
    @Test
    fun allowingNotificationsContinuesTheSameDownload() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        onPage { screen ->
            screen.clickDownload()
            screen.choose("360p")
            screen.choose("下载")
            assertNotNull("先说原因", screen.findText("下载在后台进行，靠通知显示进度。允许以后接着下载。"))
            assertTrue(systemScreens.opened.isEmpty())

            screen.choose("去允许")
            assertEquals(listOf<Any?>(Manifest.permission.POST_NOTIFICATIONS), systemScreens.opened)
            shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
            systemScreens.answer(true)
            screen.waitForText("已加入下载任务")
            assertEquals("360", tasks().single().quality)
        }
    }

    /** 系统的询问里拒绝了，改去设置里打开，回来接着下载 */
    @Test
    fun refusingThenAllowingInSettingsStillContinues() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        onPage { screen ->
            screen.clickDownload()
            screen.choose("540p")
            screen.choose("下载")
            screen.choose("去允许")
            systemScreens.answer(false)
            screen.settle()
            assertNotNull(screen.findText("没有通知权限，还不能下载"))
            assertTrue(tasks().isEmpty())

            screen.choose("前往设置")
            val settings = systemScreens.opened.last() as Intent
            assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, settings.action)
            shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
            systemScreens.answer(ActivityResult(0, null))
            screen.waitForText("已加入下载任务")
            assertEquals("540", tasks().single().quality)
        }
    }

    @Test
    fun theBrowserOpensTheChosenQuality() {
        onPage { screen ->
            screen.clickDownload()
            screen.choose("360p")
            screen.choose("用浏览器打开")
            val opened = shadowOf(app).nextStartedActivity
            assertEquals(Intent.ACTION_VIEW, opened.action)
            assertEquals("https://files.iwara.tv/d/360", opened.dataString)
            assertTrue("没有加下载任务", tasks().isEmpty())
            assertFalse(screen.activeDialogCount() > 0)
        }
    }

    /** 播放器里换画质也会去拿播放地址，失败的原因要有地方说 */
    @Test
    fun aSourceFailureOutsideTheSheetIsStillExplained() {
        downloaded()
        val vm = viewModel()
        onPage(vm) { screen ->
            sourceStatus = 500
            vm.requestOnlineUrls(announcesFailure = true)
            waitUntil({ "没有说明原因" }) {
                screen.frames(2)
                screen.hasTextStartingWith("视频清晰度加载失败")
            }
        }
    }
}

private class FakeSystemScreens : ActivityResultRegistryOwner {
    val opened = mutableListOf<Any?>()
    private var requestCode = 0

    override val activityResultRegistry =
        object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?,
            ) {
                opened += input
                this@FakeSystemScreens.requestCode = requestCode
            }
        }

    /** 用户在刚打开的系统界面里做完了，回到应用 */
    fun answer(result: Any) {
        activityResultRegistry.dispatchResult(requestCode, result)
    }
}
