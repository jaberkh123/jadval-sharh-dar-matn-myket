package com.aistudio.sharhdarmatn.online

import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * ────────────────────────────────────────────────────────────────────────────
 *  تصویر/گیف مدال‌های نردبان از سرور (پورت کامل از جدول بزرگسال v2.54)
 * ────────────────────────────────────────────────────────────────────────────
 *  GET /api/v1/medals/{ord}/media?v={media_v}
 *  • مدیر تصویر یا گیف هر مدال را از پنل عوض می‌کند؛ media_v یکی بالا می‌رود
 *    و کش اپ با همان شماره باطل می‌شود.
 *  • گیف متحرک با ImageDecoder (اندروید ۹+) و در غیر این صورت BitmapFactory.
 *  • هیچ‌وقت کرش نمی‌کند: خطا/۴۰۴ → null و UI تصویر پیش‌فرض اپ را نشان می‌دهد.
 */
object MedalMediaManager {

    private const val TAG = "MedalMedia"
    private const val BASE = ServerConfig.HTTP

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cache = ConcurrentHashMap<Int, Pair<Int, Drawable>>()
    private val loading = ConcurrentHashMap.newKeySet<Int>()

    /** کش هم‌گام — null یعنی هنوز لود نشده یا نسخه عوض شده */
    fun cached(order: Int, mediaV: Int): Drawable? =
        cache[order]?.takeIf { it.first == mediaV }?.second

    fun load(order: Int, mediaV: Int, onReady: (Drawable?) -> Unit) {
        cached(order, mediaV)?.let { onReady(it); return }
        val key = order * 100_000 + mediaV
        if (!loading.add(key)) return
        scope.launch {
            val dr = try {
                var connection: HttpURLConnection? = null
                try {
                    connection = URL("$BASE/api/v1/medals/$order/media?v=$mediaV")
                        .openConnection() as HttpURLConnection
                    connection.connectTimeout = 8_000
                    connection.readTimeout = 12_000
                    if (connection.responseCode == 200) {
                        val bytes = connection.inputStream.use { it.readBytes() }
                        decode(bytes)
                    } else null
                } finally {
                    try { connection?.disconnect() } catch (_: Exception) { }
                }
            } catch (e: Exception) {
                Log.d(TAG, "medal media fetch failed ($order): ${e.message}")
                null
            } finally {
                loading.remove(key)
            }
            if (dr != null) cache[order] = mediaV to dr
            onReady(dr)
        }
    }

    private fun decode(bytes: ByteArray): Drawable? {
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            try {
                val src = android.graphics.ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))
                return android.graphics.ImageDecoder.decodeDrawable(src)
            } catch (e: Exception) {
                Log.d(TAG, "ImageDecoder failed: ${e.message}")
            }
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { BitmapDrawable(null, it) }
    }
}
