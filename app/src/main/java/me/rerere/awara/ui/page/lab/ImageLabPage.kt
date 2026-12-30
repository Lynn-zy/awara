package me.rerere.awara.ui.page.lab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.memory.MemoryCache
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.rerere.awara.ui.component.awara.AwaraListGroup
import me.rerere.awara.ui.component.awara.AwaraPage
import me.rerere.awara.ui.component.awara.AwaraPager
import me.rerere.awara.ui.component.awara.AwaraText
import me.rerere.awara.ui.component.awara.AwaraTopBar
import me.rerere.awara.ui.component.image.LocalImagePreview
import me.rerere.awara.ui.component.image.PreviewImage
import me.rerere.awara.ui.component.image.imagePreviewSource
import me.rerere.awara.ui.component.image.rememberImagePreviewSource
import me.rerere.awara.ui.component.image.rememberZoomableState
import me.rerere.awara.ui.component.image.staysAboveImagePreview
import me.rerere.awara.ui.component.image.zoomable
import me.rerere.awara.ui.style.Awara

/** 一直连不上的地址，用来看加载中 */
private const val SLOW_URL = "https://10.255.255.1/slow.png"

/** 马上失败的地址 */
private const val BROKEN_URL = "https://127.0.0.1:9/broken.png"

/** 站点自带的默认头像，用来试保存到相册 */
private const val ONLINE_URL = "https://iwara.tv/images/default-avatar.jpg"

/** 现画的测试图：格子上写着行号和列号，放大时能看出是不是以手指为准。要在后台线程创建。 */
internal class SampleImages(context: Context) {
    private val folder = File(context.cacheDir, "lab_images").apply { mkdirs() }
    val wide = draw("wide", 1600, 900, hue = 210f)
    val tall = draw("tall", 900, 1600, hue = 150f)
    val square = draw("square", 1200, 1200, hue = 20f)
    val strip = draw("strip", 700, 2800, hue = 280f)

    /** 按名字取，例如 `wide` */
    fun named(name: String): String =
        when (name) {
            "wide" -> wide
            "tall" -> tall
            "square" -> square
            else -> strip
        }

    private fun draw(name: String, width: Int, height: Int, hue: Float): String {
        val file = File(folder, "$name.png")
        if (!file.exists()) {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
            for (row in 0..height / 100) for (column in 0..width / 100) {
                val light = if ((row + column) % 2 == 0) 0.55f else 0.7f
                paint.color = AndroidColor.HSVToColor(floatArrayOf(hue, 0.45f, light))
                val left = column * 100f
                val top = row * 100f
                canvas.drawRect(left, top, left + 100, top + 100, paint)
                paint.color = AndroidColor.WHITE
                paint.textSize = 32f
                canvas.drawText("$row,$column", left + 50, top + 61, paint)
            }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        return "file://${file.path}"
    }
}

/**
 * 看图容器、大图预览和图片详情页的实验页。
 *
 * @param onOpenDetail 打开图片详情页的一种情况
 */
@Composable
fun ImageLabPage(onOpenDetail: (ImageLabScene) -> Unit, onLeave: () -> Unit) {
    val context = LocalContext.current
    val samples by
        produceState<SampleImages?>(null) {
            value = withContext(Dispatchers.IO) { SampleImages(context) }
        }
    AwaraPage(topBar = { AwaraTopBar(title = "看图与大图预览", onBack = onLeave) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            samples?.let { Samples(it, onOpenDetail) }
            Box(
                Modifier.align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(16.dp)
                    .staysAboveImagePreview()
                    .shadow(4.dp, CircleShape)
                    .background(Awara.colors.accent, CircleShape)
                    .padding(horizontal = 24.dp, vertical = 14.dp)
            ) {
                AwaraText("悬浮条：图从它下面飞出来", color = Awara.colors.onAccent)
            }
        }
    }
}

@Composable
private fun Samples(samples: SampleImages, onOpenDetail: (ImageLabScene) -> Unit) {
    val list = rememberLazyListState()
    LazyColumn(
        state = list,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            AwaraListGroup(title = "图片详情页") {
                ImageLabScene.entries.forEach { scene ->
                    item(scene.title, onClick = { onOpenDetail(scene) })
                }
            }
        }
        item {
            Section("点小图放大", "横图、竖图、圆头像、很高的长图") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Thumbnail(samples.wide, 128.dp, 72.dp)
                    Thumbnail(samples.tall, 54.dp, 96.dp)
                    Thumbnail(samples.square, 64.dp, 64.dp, corner = Dp.Infinity)
                    Thumbnail(samples.strip, 40.dp, 96.dp)
                }
            }
        }
        item {
            Section("原图加载不出来", "左边一直在加载，右边马上失败，可以重试") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Thumbnail(samples.wide, 128.dp, 72.dp, url = SLOW_URL)
                    Thumbnail(samples.wide, 128.dp, 72.dp, url = BROKEN_URL)
                }
            }
        }
        item {
            Section("试保存", "网站自带的默认头像，要联网") {
                Thumbnail(ONLINE_URL, 96.dp, 96.dp)
            }
        }
        item {
            Section("左右翻页里的看图容器", "没放大直接翻页；放大后先平移，拖到边再拖才翻") {
                val images = listOf(samples.wide, samples.tall, samples.square)
                AwaraPager(
                    state = rememberPagerState { images.size },
                    isListMoving = { list.isScrollInProgress },
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(320.dp)
                            .clip(RoundedCornerShape(Awara.shapes.medium))
                            .background(Color.Black),
                ) { page ->
                    var size by remember { mutableStateOf(Size.Zero) }
                    AsyncImage(
                        model = images[page],
                        contentDescription = "第 ${page + 1} 张",
                        onSuccess = { size = it.painter.intrinsicSize },
                        modifier = Modifier.fillMaxSize().zoomable(rememberZoomableState(size)),
                    )
                }
            }
        }
        items(12) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Thumbnail(samples.wide, 128.dp, 72.dp)
                AwaraText("第 ${it + 1} 行，滚到边上半截露着时点它", color = Awara.colors.labelSecondary)
            }
        }
    }
}

@Composable
private fun Section(title: String, note: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AwaraText(title, style = Awara.typography.headline)
        AwaraText(note, style = Awara.typography.footnote, color = Awara.colors.labelSecondary)
        content()
    }
}

/** 一张裁切显示的小图。[url] 是放大后加载的地址，不传就是小图自己。 */
@Composable
private fun Thumbnail(
    model: String,
    width: Dp,
    height: Dp,
    corner: Dp = 10.dp,
    url: String = model,
) {
    val preview = LocalImagePreview.current
    val source = rememberImagePreviewSource()
    val painter = rememberAsyncImagePainter(model, contentScale = ContentScale.Crop)
    val key = (painter.state as? AsyncImagePainter.State.Success)?.result?.memoryCacheKey
    Image(
        painter = painter,
        contentDescription = "测试图片",
        contentScale = ContentScale.Crop,
        modifier =
            Modifier.size(width, height)
                .imagePreviewSource(source, corner)
                .clip(if (corner == Dp.Infinity) CircleShape else RoundedCornerShape(corner))
                .clickable {
                    preview.open(
                        PreviewImage(url, "测试图片", key ?: MemoryCache.Key(model)),
                        source,
                    )
                },
    )
}
