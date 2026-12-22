package com.aistudio.sharhdarmatn.ui

import android.media.AudioManager
import android.net.Uri
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aistudio.sharhdarmatn.ui.theme.PersianFontFamily

/**
 * v3.2 — پخش ویدیوی جدول‌های سروری: استریمِ مستقیمِ URL با VideoView
 * (همان خانوادهٔ پخشِ ویدیوی داخلیِ اپ — بدون وابستگیِ جدید؛ برخلاف
 * VideoPlayerDialog که برای فایلِ assets است، این‌جا URL اینترنتی پخش می‌شود.)
 * v3.5 — با `cacheId`: اگر فایل محلیِ کش‌شدهٔ همان آدرس موجود باشد از همان پخش می‌شود
 * («دانلود مخفیانه») وگرنه استریم + شروع دانلود بی‌صدا در پس‌زمینه.
 */
@Composable
fun RemoteVideoPlayerDialog(url: String, onDismiss: () -> Unit, cacheId: String? = null) {
    if (url.isEmpty()) return
    val context = LocalContext.current
    val localFile = remember(url, cacheId) {
        cacheId?.let { com.aistudio.sharhdarmatn.data.VideoCache.localFile(context, it, url) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF03045E).copy(alpha = 0.95f), RoundedCornerShape(20.dp))
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ویدیوی جدول",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = PersianFontFamily
                )
                Text(
                    text = "بستن ✕",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = PersianFontFamily,
                    modifier = Modifier
                        .clickable { onDismiss() }
                        .background(Color.White.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setAudioFocusRequest(AudioManager.AUDIOFOCUS_GAIN)
                        setMediaController(MediaController(ctx).apply { setAnchorView(this@apply) })
                        val local = localFile
                        if (local != null && local.exists()) {
                            setVideoPath(local.absolutePath)
                        } else {
                            setVideoURI(Uri.parse(url))
                            // شروع دانلود بی‌صدا برای پخش‌های بعدی (v3.5)
                            cacheId?.let { com.aistudio.sharhdarmatn.data.VideoCache.ensure(ctx, it, url) }
                        }
                        setOnPreparedListener { mp ->
                            mp.isLooping = false
                            mp.start()
                        }
                        setOnErrorListener { _, _, _ ->
                            Toast.makeText(
                                ctx,
                                "پخش ویدیو ممکن نشد — اتصال اینترنت را بررسی کنید",
                                Toast.LENGTH_LONG
                            ).show()
                            onDismiss()
                            true
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            )
        }
    }
}
