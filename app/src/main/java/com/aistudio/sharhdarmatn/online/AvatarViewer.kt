package com.aistudio.sharhdarmatn.online

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * ────────────────────────────────────────────────────────────────────────────
 *  نمایش تمام‌صفحهٔ عکس پروفایل (پورت کامل از جدول بزرگسال v2.00)
 * ────────────────────────────────────────────────────────────────────────────
 *  • بلافاصله نسخهٔ در دسترس (کش/WS) نشان داده می‌شود تا منتظر نماند
 *  • هم‌زمان نسخهٔ «کامل» از سرور (بدون برش مربعی، تا ۱۴۴۰px) گرفته و جایگزین می‌شود
 *  • زوم دو انگشتی + جابه‌جایی با انگشت؛ دابل‌تپ = بزرگ/بازگشت؛ تپ ساده = بستن
 */
@Composable
fun AvatarViewerDialog(deviceId: String, initial: android.graphics.Bitmap?, onDismiss: () -> Unit) {
    val sm = SocialManager
    var bmp by remember(deviceId) {
        mutableStateOf(initial ?: sm.cachedAvatarFull(deviceId))
    }
    var loading by remember(deviceId) { mutableStateOf(bmp == null) }
    LaunchedEffect(deviceId) {
        sm.loadAvatarFull(deviceId) { loaded ->
            if (loaded != null) bmp = loaded
            loading = false
        }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF000000).copy(alpha = 0.96f))
                .pointerInput(deviceId) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 6f)
                        offset = if (scale > 1f) {
                            Offset(offset.x + pan.x, offset.y + pan.y)
                        } else {
                            Offset.Zero
                        }
                    }
                }
                .pointerInput(deviceId) {
                    detectTapGestures(
                        onTap = { onDismiss() },
                        onDoubleTap = {
                            if (scale > 1.2f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.5f
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val current = bmp
            if (current != null) {
                Image(
                    bitmap = current.asImageBitmap(),
                    contentDescription = "عکس پروفایل در اندازهٔ کامل",
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                    contentScale = ContentScale.Fit
                )
            } else if (loading) {
                CircularProgressIndicator(color = Color.White)
            } else {
                Text(
                    text = "عکسی برای نمایش نیست",
                    color = Color(0xFFBBBBBB),
                    fontSize = 14.sp
                )
            }
            Text(
                text = "برای بستن ضربه بزنید • دوبار ضربه = بزرگ‌نمایی",
                color = Color(0x99FFFFFF),
                fontSize = 11.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp)
            )
        }
    }
}
