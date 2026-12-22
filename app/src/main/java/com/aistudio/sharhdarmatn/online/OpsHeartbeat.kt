package com.aistudio.sharhdarmatn.online

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * ────────────────────────────────────────────────────────────────────────────
 *  هارت‌بیت نسخه (v2.23) — گزارش دوره‌ای «این دستگاه چه نسخه‌ای دارد»
 * ────────────────────────────────────────────────────────────────────────────
 *  سرور: addon «bozorgsal-ops» (پورت 8079) — POST /api/v1/ops/heartbeat
 *   بدنه: {device, app, vc, vn, name}  پاسخ: {ok, duel_min_vc, duel_min_ver}
 *  پورت شرح (v3.2.3): همان addon مشترک روی میزبان سرویس اصلی (ServerConfig.OPS_HTTP)
 *   — فیلد app = "sharh" جدا ثبت می‌شود و گیت حد نسخه بین دو اپ مشترک است.
 *
 *  مصرف‌ها:
 *   • پنل ادمین ← تب «نسخه‌ها»: تفکیک کامل نسخه‌ها به تفکیک اپ + آنلاین‌های حالا
 *   • گیت رقابت آنلاین: سرور نسخهٔ حداقلی را در پاسخ می‌دهد و اپ کش می‌کند
 *     (دبل‌چکِ سمت اپ؛ گیت اصلی سمت سرور روی WS رقابت اعمال می‌شود)
 *
 *  استحکام: هر خطای شبکه بی‌صدا بلعیده می‌شود؛ بدون اتصال معتبر هیچ تاثیری
 *  روی اپ ندارد (فقط دوباره در دورهٔ بعد تلاش می‌کند).
 */
object OpsHeartbeat {

    private const val TAG = "OpsHeartbeat"
    private const val BASE_URL = ServerConfig.OPS_HTTP
    private const val PREFS_NAME = "ops_heartbeat_prefs"
    private const val KEY_MIN_VC = "duel_min_vc"
    private const val KEY_MIN_VER = "duel_min_ver"
    private const val INTERVAL_MS = 5 * 60_000L   // هر ۵ دقیقه
    private const val FIRST_RETRY_MS = 20_000L    // اگر تلاش اول نت نداشت، زودتر دوباره

    /** حداقل versionCode مجاز برای رقابت آنلاین — از پاسخ سرور (۰ = نامشخص) */
    @Volatile
    var minDuelVc: Int = 0
        private set

    /** حداقل versionName مجاز (برای نمایش — مثل «2.20») */
    @Volatile
    var minDuelVer: String = ""
        private set

    private var started = false
    private var prefs: SharedPreferences? = null
    private var scope: CoroutineScope? = null

    fun ensureStarted(context: Context, scope: CoroutineScope) {
        if (started) return
        started = true
        val appCtx = context.applicationContext
        prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        this.scope = scope
        minDuelVc = prefs?.getInt(KEY_MIN_VC, 0) ?: 0
        minDuelVer = prefs?.getString(KEY_MIN_VER, "") ?: ""
        scope.launch {
            var attempts = 0
            while (isActive) {
                ping()
                attempts++
                // اگر هنوز پاسخی از سرور نگرفته‌ایم، اول ۲ تلاش زودتر؛ بعد از آن هر ۵ دقیقه
                val waitMs = when {
                    attempts <= 2 && minDuelVc == 0 -> FIRST_RETRY_MS
                    else -> INTERVAL_MS
                }
                delay(waitMs)
            }
        }
    }

    /** یک گزارش فوری — هنگام باز شدن صفحهٔ رقابت آنلاین هم صدا زده می‌شود */
    fun ping() {
        val device = AccountingManager.getDeviceId()
        if (device.isBlank()) return
        val s = scope ?: return
        val vc = appVersionCode()
        val vn = appVersionName()
        val name = AccountingManager.nickname
        s.launch {
            val resp = sendHeartbeat(device, vc, vn, name)
            if (resp != null && resp.optBoolean("ok")) {
                val mvc = resp.optInt("duel_min_vc", 0)
                val mver = resp.optString("duel_min_ver", "")
                if (mvc > 0 && mvc != minDuelVc) {
                    minDuelVc = mvc
                    minDuelVer = mver
                    prefs?.edit()?.putInt(KEY_MIN_VC, mvc)?.putString(KEY_MIN_VER, mver)?.apply()
                    Log.i(TAG, "server gate — min_vc=$mvc min_ver=$mver")
                }
            }
        }
    }

    private fun appVersionCode(): Int = try { com.aistudio.sharhdarmatn.BuildConfig.VERSION_CODE } catch (_: Exception) { 0 }
    private fun appVersionName(): String = try { com.aistudio.sharhdarmatn.BuildConfig.VERSION_NAME ?: "" } catch (_: Exception) { "" }

    private suspend fun sendHeartbeat(device: String, vc: Int, vn: String, name: String): JSONObject? =
        withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val body = JSONObject()
                    .put("device", device)
                    .put("app", ServerConfig.APP_ID)
                    .put("vc", vc)
                    .put("vn", vn)
                    .put("name", (name.ifBlank { "جدول‌باز" }).take(24))
                    .put("model", (Build.MODEL ?: "").take(40))
                connection = URL("$BASE_URL/api/v1/ops/heartbeat").openConnection() as HttpURLConnection
                connection.requestMethod = "POST"
                connection.connectTimeout = 8_000
                connection.readTimeout = 10_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setRequestProperty("Accept", "application/json")
                connection.outputStream.use { os ->
                    os.write(body.toString().toByteArray(Charsets.UTF_8))
                    os.flush()
                }
                if (connection.responseCode in 200..299) {
                    JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                } else null
            } catch (e: Exception) {
                Log.d(TAG, "heartbeat failed: ${e.message}")
                null
            } finally {
                try { connection?.disconnect() } catch (_: Exception) { }
            }
        }
}
