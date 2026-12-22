package com.aistudio.sharhdarmatn.online

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * کش آواتار بازیکنان دیگر — برش مینیمال از SocialManager خواهر
 * (لیدربرد/تاریخچهٔ دوئل فقط همین سه چیز را می‌خواهند: tick، کش، لود).
 */
object OnlineAvatars {

    private const val TAG = "OnlineAvatars"

    /** با هر آواتار تازه لودشده یکی اضافه می‌شود تا Compose دوباره بخواند */
    var avatarTick by mutableIntStateOf(0)
        private set

    private val scope = CoroutineScope(Dispatchers.Default)
    private val avatarCache = HashMap<String, Bitmap>()
    // کشِ منفی آواتار — دستگاه‌های بدون عکس تا ۱۰ دقیقه دوباره پرس نشوند (رکورد ۱۱۸)
    private val avatarMissAt = java.util.concurrent.ConcurrentHashMap<String, Long>()

/**
     * آواتار یک دستگاه را برمی‌گرداند (از کش یا سرور).
     * نتیجه از طریق onReady می‌آید — نتیجهٔ null یعنی عکس ندارد.
     */
    fun loadAvatar(device: String, onReady: (Bitmap?) -> Unit) {
        if (device.isBlank()) { onReady(null); return }
        avatarCache[device]?.let { onReady(it); return }
        // کشِ منفی کوتاه‌مدت: کاربرِ بدون عکس تا ۱۰ دقیقه دوباره پرس نشود
        // (لیدربرد رقابت‌ها برای همهٔ بازیکنان عکس را می‌خواهد — رکورد ۱۱۸)
        avatarMissAt[device]?.let { at ->
            if (System.currentTimeMillis() - at < 600_000L) { onReady(null); return }
        }
        val s = scope ?: run { onReady(null); return }
        s.launch {
            val bmp = withContext(Dispatchers.IO) {
                try {
                    // v3.3.2 — فال‌بک گروه: آواتار بازیکن هم‌گروه (بزرگسال) از addon
                    // بزرگسال خوانده می‌شود؛ در دیتابیس شرح ثبت نیست (لابی مشترک آرنا).
                    val urls = listOf(
                        "${ServerConfig.HTTP}/api/v1/avatar/$device",
                        "${ServerConfig.GROUP_HTTP}/api/v1/avatar/$device"
                    )
                    var decoded: Bitmap? = null
                    var last: HttpURLConnection? = null
                    for (u in urls) {
                        val c = URL(u).openConnection() as HttpURLConnection
                        last = c
                        c.connectTimeout = 8_000
                        c.readTimeout = 12_000
                        if (c.responseCode == 200) {
                            val bytes = c.inputStream.use { it.readBytes() }
                            decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            if (decoded != null) break
                        }
                        c.disconnect()
                    }
                    last?.disconnect()
                    decoded
                } catch (e: Exception) {
                    Log.d(TAG, "avatar fetch failed: ${e.message}")
                    null
                }
            }
            if (bmp != null) {
                avatarCache[device] = bmp
                avatarTick++
            } else {
                avatarMissAt[device] = System.currentTimeMillis()
            }
            onReady(bmp)
        }
    }

    /** خواندن هم‌گام از کش (برای Compose) — null اگر هنوز لود نشده */
    fun cachedAvatar(device: String): Bitmap? = avatarCache[device]

    // ── v3.3.0 — مدال سرورداری: delegate به SocialManager (کش واقعی + دریافت از سرور) ──
    /** کش هم‌گام تصویر/گیف مدال سرورداری — null یعنی هنوز لود نشده */
    fun cachedMedalMedia(id: Int): android.graphics.drawable.Drawable? =
        SocialManager.cachedMedalMedia(id)

    /** دریافت تصویر/گیف مدال سرورداری — delegate به SocialManager */
    fun loadMedalMedia(id: Int, onReady: (android.graphics.drawable.Drawable?) -> Unit) =
        SocialManager.loadMedalMedia(id, onReady)
}
