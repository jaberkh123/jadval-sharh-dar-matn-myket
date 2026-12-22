package com.aistudio.sharhdarmatn.ui

import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aistudio.sharhdarmatn.ui.theme.PersianFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * پخش‌کنندهٔ تمام‌صفحهٔ ویدیوی همراهِ برنامه (v3.0.2).
 *
 * نکتهٔ مهم (فیکسِ «Can't play this video»): MediaPlayerِ اندروید از آدرسِ
 * `file:///android_asset/...` پخش نمی‌کند — آن را به‌عنوان مسیرِ فایلِ واقعی
 * باز می‌کند و پیدا نمی‌شود. پس ویدیو پیش از پخش از assets به cacheDir کپی
 * می‌شود و از مسیرِ محلی پخش می‌شود (VideoView و MediaController و بقیهٔ UX
 * مثل قبل). اگر به هر دلیلی پخش خطا بدهد، OnErrorListener دیالوگِ سیستمیِ
 * انگلیسی را حذف می‌کند، پیامِ فارسی می‌دهد و پخش‌کننده بسته می‌شود.
 *
 * @param assetFileName نامِ فایل داخل assets/videos/ (خروجیِ VideoContent)
 * @param onDismiss بستنِ پخش‌کننده
 */
@Composable
fun VideoPlayerDialog(
    assetFileName: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    // کپیِ ویدیو از assets به cache — فایل‌ها کوچک‌اند و هر بار بازنویسی می‌شوند تا کهنه نماند
    var localFile by remember(assetFileName) { mutableStateOf<File?>(null) }
    var loadError by remember(assetFileName) { mutableStateOf(false) }
    LaunchedEffect(assetFileName) {
        localFile = withContext(Dispatchers.IO) {
            try {
                val dir = File(context.cacheDir, "videos").apply { mkdirs() }
                val out = File(dir, assetFileName)
                context.assets.open("videos/$assetFileName").use { input ->
                    out.outputStream().use { output -> input.copyTo(output) }
                }
                out
            } catch (_: Exception) {
                loadError = true
                null
            }
        }
    }

    // برای stopPlayback هنگامِ بستن
    var videoViewRef by remember(assetFileName) { mutableStateOf<VideoView?>(null) }
    DisposableEffect(assetFileName) {
        onDispose { videoViewRef?.stopPlayback() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            val file = localFile
            when {
                file != null -> {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                setVideoPath(file.absolutePath)
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setOnErrorListener { _, _, _ ->
                                    Toast.makeText(ctx, "پخشِ ویدیو ممکن نشد", Toast.LENGTH_SHORT).show()
                                    onDismiss()
                                    true
                                }
                            }.also { videoViewRef = it }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .align(Alignment.Center)
                    )
                    LaunchedEffect(file, videoViewRef) {
                        videoViewRef?.start()
                    }
                }
                loadError -> {
                    Text(
                        text = "بارگذاریِ ویدیو ممکن نشد",
                        color = Color.White,
                        fontFamily = PersianFontFamily,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                else -> {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier
                            .size(44.dp)
                            .align(Alignment.Center)
                    )
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "بستنِ ویدیو",
                    tint = Color.White
                )
            }
        }
    }
}
