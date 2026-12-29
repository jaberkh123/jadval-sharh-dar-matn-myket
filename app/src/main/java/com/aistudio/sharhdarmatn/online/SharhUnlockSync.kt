package com.aistudio.sharhdarmatn.online

import android.content.Context
import android.media.MediaDrm
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID

/**
 * ────────────────────────────────────────────────────────────────────────────
 * rec223 — اشتراک «شرح در متن مشاهیر» با اپ «جدول بزرگسال»
 * ────────────────────────────────────────────────────────────────────────────
 * ۱) خریدها: محصولات خریداری‌شدهٔ کاربر (دسته‌ها + «باز کردن همه») با «شناسهٔ
 *    مشترک دستگاه» روی سرور اصلی ثبت می‌شود تا در بخش «چالش شرح در متن» اپ
 *    جدول بزرگسال هم باز شوند (همان قرارداد rec211 اپ کافه‌بازار).
 * ۲) بازکردن جدول: هر جدولی که کاربر در همین اپ باز می‌کند روی سرور ثبت می‌شود
 *    تا گزارش روزانهٔ «چند نفر جدول باز کردند» در پنل (پورت ۸۰۹۰، تب گزارش) ساخته شود.
 * ۳) اکانت: همین شناسهٔ مشترک، شناسهٔ حساب سرور است → پروفایل/امتیاز/دوستان
 *    در جدول بزرگسال عیناً همان است و امتیازهای این اپ جمع می‌شود.
 *
 * شناسهٔ مشترک دستگاه: Widevine MediaDrm به امضای اپ وابسته نیست ⇒ در همهٔ
 * اپ‌ها یک مقدار یکسان می‌دهد؛ اگر در دسترس نبود به ANDROID_ID برمی‌گردد.
 */
object SharhUnlockSync {

    /** ثبت محصولات خریداری‌شده (دسته‌ها + باز کردن همه) */
    private const val SYNC_URL = "https://vps.golestanjaber.ir/api/v1/sharh/unlock"

    /** ثبت «بازکردن جدول» برای گزارش روزانهٔ پنل (rec223) */
    private const val OPEN_URL = "https://vps.golestanjaber.ir/api/v1/sharh/open"

    /**
     * شناسهٔ مشترک دستگاه بین اپ «شرح در متن» و «جدول بزرگسال».
     * کد یکسان در هر دو اپ (rec211/212) — در اولین محاسبه در prefs کش می‌شود.
     */
    fun sharedDeviceId(context: Context): String {
        val prefs = context.getSharedPreferences("sharh_dm_prefs", Context.MODE_PRIVATE)
        val cached = prefs.getString("shared_device_key", "") ?: ""
        if (cached.length == 32) return cached
        val widevine = try {
            if (Build.VERSION.SDK_INT >= 18) {
                val drm = MediaDrm(UUID.fromString("edef8ba9-79d6-4ace-a3c8-27dcd51d21ed"))
                try {
                    val bytes = drm.getPropertyByteArray(MediaDrm.PROPERTY_DEVICE_UNIQUE_ID)
                    bytes.joinToString("") { "%02x".format(it) }
                } finally {
                    runCatching { drm.close() }
                }
            } else ""
        } catch (_: Throwable) {
            ""
        }
        val raw = widevine.ifEmpty {
            try {
                android.provider.Settings.Secure.getString(
                    context.contentResolver, android.provider.Settings.Secure.ANDROID_ID
                ) ?: ""
            } catch (_: Throwable) {
                ""
            }
        }.ifEmpty { UUID.randomUUID().toString().replace("-", "") }
        val key = try {
            MessageDigest.getInstance("SHA-256")
                .digest(("sharh-sync|$raw").toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
                .take(32)
        } catch (_: Throwable) {
            raw.take(32).padEnd(32, '0')
        }
        prefs.edit().putString("shared_device_key", key).apply()
        return key
    }

    /** ثبت محصولات خریداری‌شده روی سرور (بدون بلاک‌کردن UI) */
    fun push(context: Context, owned: Set<String>) {
        val products = owned.filter { it.isNotBlank() }.distinct()
        if (products.isEmpty()) return
        val appCtx = context.applicationContext
        val key = sharedDeviceId(appCtx)
        Thread {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(SYNC_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                }
                val body = JSONObject()
                    .put("device", key)
                    .put("products", JSONArray(products))
                    .put("source", "sharh")
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
                conn.responseCode
            } catch (_: Throwable) {
            } finally {
                runCatching { conn?.disconnect() }
            }
        }.start()
    }

    /**
     * rec223 — ثبت «بازکردن یک جدول» روی سرور (گزارش روزانهٔ پنل ۸۰۹۰).
     * بدون بلاک‌کردن UI؛ خطا بی‌صدا نادیده گرفته می‌شود.
     */
    fun reportOpen(context: Context, puzzleId: String) {
        if (puzzleId.isBlank()) return
        val appCtx = context.applicationContext
        val key = sharedDeviceId(appCtx)
        Thread {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(OPEN_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                }
                val body = JSONObject()
                    .put("device", key)
                    .put("puzzle_id", puzzleId.take(48))
                    .put("source", "sharh")
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }
                conn.responseCode
            } catch (_: Throwable) {
            } finally {
                runCatching { conn?.disconnect() }
            }
        }.start()
    }
}
