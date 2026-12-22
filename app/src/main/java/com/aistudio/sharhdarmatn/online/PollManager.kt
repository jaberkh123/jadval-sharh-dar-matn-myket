package com.aistudio.sharhdarmatn.online

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * PollManager — رکورد ۹۳: نظرسنجی تیم توسعه + اعلام باگ + شمارش اشتراک‌گذاری
 *
 * همهٔ مسیرها «افزودنی»اند و کلاینت‌های قدیمی هیچ‌کدام را صدا نمی‌زنند:
 *  • GET  /api/v1/poll/active?device=…  → سؤال/نتیجهٔ فعال + رأی خودم
 *  • POST /api/v1/poll/vote             → ثبت/تغییر رأی (تا وقتی سؤال باز است)
 *  • POST /api/v1/bug                   → اعلام باگ به مدیریت
 *  • POST /api/v1/share/log             → شمارش اشتراک‌گذاری لینک نصب
 *
 * available = null (هنوز نمی‌دانیم) / false (غیرفعال — پنل سؤال یا جوابی نداشته) / true
 */
object PollManager {
    private const val TAG = "PollManager"
    private val BASE_URL = ServerConfig.HTTP
    private val scope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default
    )

    /** یک نظرسنجی (نتیجهٔ GET /poll/active) */
    data class PollUi(
        val pollId: Int,
        val question: String,
        val type: String,            // "choice" | "text"
        val options: List<String>,
        val mode: String,            // "question" | "result"
        val resultText: String,
        val myChoice: Int?,          // رأی فعلی خودم (choice)
        val myText: String?,         // رأی فعلی خودم (text)
        val tallies: List<Int>,      // شمارش گزینه‌ها (فقط در حالت نتیجه)
        val totalVotes: Int,
    )

    /** وضعیت کلی: null = نامشخص، false = غیرفعال، true = فعال */
    var available by androidx.compose.runtime.mutableStateOf<Boolean?>(null)
        private set
    /** حالت اعلام نتیجه (به‌جای سؤال) — برای زیرنویس دکمهٔ صفحهٔ اول */
    var resultMode by androidx.compose.runtime.mutableStateOf(false)
        private set
    /** نظرسنجی جاری (فقط وقتی فعال است پر می‌شود) */
    var poll by androidx.compose.runtime.mutableStateOf<PollUi?>(null)
        private set
    /** در جریان بودن ثبت رأی/شبکه */
    var busy by androidx.compose.runtime.mutableStateOf(false)
        private set

    private var lastFetchMs = 0L
    private val FETCH_CACHE_MS = 3 * 60_000L

    /** گرفتن وضعیت نظرسنجی (کش ۳ دقیقه‌ای؛ force برای صفحهٔ نظرسنجی) */
    fun refresh(force: Boolean = false, onDone: (Boolean) -> Unit = {}) {
        if (!force && lastFetchMs > 0 && System.currentTimeMillis() - lastFetchMs < FETCH_CACHE_MS) {
            onDone(available == true)
            return
        }
        lastFetchMs = System.currentTimeMillis()
        val dev = AccountingManager.getDeviceId()
        scope.launch {
            val url = "$BASE_URL/api/v1/poll/active?device=$dev"
            val resp = httpGet(url)
            try {
                if (resp == null) {
                    available = null
                    onDone(false)
                    return@launch
                }
                val obj = JSONObject(resp)
                if (!obj.optBoolean("ok", false) || !obj.optBoolean("active", false)) {
                    available = false
                    poll = null
                    onDone(false)
                    return@launch
                }
                available = true
                resultMode = obj.optString("mode", "question") == "result"
                poll = PollUi(
                    pollId = obj.optInt("poll_id", 0),
                    question = obj.optString("question", ""),
                    type = if (obj.optString("type", "choice") == "text") "text" else "choice",
                    options = buildList {
                        val arr = obj.optJSONArray("options")
                        if (arr != null) for (i in 0 until arr.length()) add(arr.optString(i))
                    },
                    mode = if (resultMode) "result" else "question",
                    resultText = obj.optString("result_text", ""),
                    myChoice = if (obj.has("my_choice") && !obj.isNull("my_choice")) obj.optInt("my_choice") else null,
                    myText = if (obj.has("my_text")) obj.optString("my_text", "").ifBlank { null } else null,
                    tallies = buildList {
                        val arr = obj.optJSONArray("tallies")
                        if (arr != null) for (i in 0 until arr.length()) add(arr.optInt(i))
                    },
                    totalVotes = obj.optInt("total_votes", 0),
                )
                onDone(true)
            } catch (e: Exception) {
                Log.d(TAG, "refresh failed: ${e.message}")
                onDone(false)
            }
        }
    }

    /**
     * ثبت/تغییر رأی. onResult(ok, پیام فارسی) — بعد از موفقیت poll تازه می‌شود.
     */
    fun vote(choiceIdx: Int?, text: String?, onResult: (Boolean, String) -> Unit) {
        val p = poll ?: run { onResult(false, "نظرسنجی در دسترس نیست"); return }
        if (busy) return
        busy = true
        val body = JSONObject()
            .put("device_id", AccountingManager.getDeviceId())
            .put("poll_id", p.pollId)
        if (p.type == "choice") body.put("choice_idx", choiceIdx ?: -1) else body.put("text", text ?: "")
        scope.launch {
            var resp: JSONObject? = null
            var err: String? = null
            try {
                val (r, e) = postJson("$BASE_URL/api/v1/poll/vote", body)
                resp = r; err = e
            } catch (e: Exception) {
                Log.d(TAG, "vote post failed: ${e.message}")
                err = "network"
            }
            busy = false
            if (resp != null && resp.optBoolean("ok", false)) {
                // خواندن تازهٔ وضعیت (رأی من + شمارش‌ها)
                lastFetchMs = 0L
                refresh(force = true)
                onMain { onResult(true, "رأی شما ثبت شد ✓") }
            } else {
                onMain { onResult(false, humanizePollError(err)) }
            }
        }
    }

    // ── رکورد ۹۴ — فیکس کرش «اعلام باگ»: scope روی Dispatchers.Default است و
    //    Toast فقط از ترد دارای Looper مجاز است؛ پاسخ به‌صراحت به Main برمی‌گردد.
    private fun onMain(block: () -> Unit) {
        android.os.Handler(android.os.Looper.getMainLooper()).post(block)
    }

    /** ارسال اعلام باگ به مدیریت — onResult(ok, پیام فارسی) — همیشه از Main صدا زده می‌شود */
    fun sendBug(text: String, appVer: String, onResult: (Boolean, String) -> Unit) {
        val t = text.trim()
        if (t.isEmpty()) { onResult(false, "متن باگ را بنویسید"); return }
        if (busy) return
        busy = true
        val body = JSONObject()
            .put("device_id", AccountingManager.getDeviceId())
            .put("app_ver", appVer)
            .put("text", t)
        scope.launch {
            var resp: JSONObject? = null
            var err: String? = null
            try {
                val (r, e) = postJson("$BASE_URL/api/v1/bug", body)
                resp = r; err = e
            } catch (e: Exception) {
                Log.d(TAG, "bug post failed: ${e.message}")
                err = "network"
            }
            busy = false
            val ok = resp != null && resp.optBoolean("ok", false)
            val msg = if (ok) "باگ شما ثبت شد — ممنون! 🐞" else humanizePollError(err)
            onMain { onResult(ok, msg) }
        }
    }

    /** شمارش اشتراک‌گذاری (fire-and-forget — نتیجه مهم نیست) */
    fun logShare() {
        val body = JSONObject().put("device_id", AccountingManager.getDeviceId())
        scope.launch {
            try { postJson("$BASE_URL/api/v1/share/log", body) } catch (_: Exception) { }
        }
    }

    /** رکورد ۱۰۵ — ثبت پاسخ بله/خیر کاربر به پیام «درخواست اشتراک‌گذاری» پنل */
    fun answerSharePrompt(promptId: Long, yes: Boolean) {
        val body = JSONObject()
            .put("device_id", AccountingManager.getDeviceId())
            .put("prompt_id", promptId)
            .put("answer", if (yes) "yes" else "no")
        scope.launch {
            try { postJson("$BASE_URL/api/v1/share/prompt/answer", body) } catch (_: Exception) { }
        }
    }

    /** پیام فارسی خطاهای سرور برای این سه مسیر */
    private fun humanizePollError(err: String?): String = when (err ?: "network") {
        "poll_not_found" -> "نظرسنجی پیدا نشد — صفحه را دوباره باز کنید"
        "poll_closed" -> "رأی‌گیری این نظرسنجی تمام شده است"
        "bad_choice" -> "گزینهٔ نامعتبر"
        "empty_text" -> "متن را بنویسید"
        "cooldown" -> "کمی صبر کنید و دوباره بفرستید"
        "daily_limit" -> "سقف ارسال امروز پر شده است — فردا با ما"
        "invalid device_id", "bad json", "bad poll_id", "bad choice" -> "خطای ورودی — دوباره تلاش کنید"
        "429" -> "تلاش زیاد — کمی صبر کنید"
        "network" -> "ارتباط با سرور برقرار نشد — اینترنت را بررسی کنید"
        else -> "خطای نامشخص — دوباره تلاش کنید"
    }

    // ─────────────────────── شبکه (عین الگوی SocialManager) ───────────────────────

    private suspend fun httpGet(url: String): String? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        var connection: java.net.HttpURLConnection? = null
        try {
            connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode !in 200..299) return@withContext null
            connection.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            Log.d(TAG, "get failed: ${e.message}")
            null
        } finally {
            try { connection?.disconnect() } catch (_: Exception) { }
        }
    }

    /** POST JSON → (بدنه یا null، متن خطای سرور در حالت خطا) */
    private suspend fun postJson(url: String, body: JSONObject): Pair<JSONObject?, String?> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            var connection: java.net.HttpURLConnection? = null
            try {
                connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                connection.requestMethod = "POST"
                connection.connectTimeout = 10_000
                connection.readTimeout = 15_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setRequestProperty("Accept", "application/json")
                connection.outputStream.use { os ->
                    os.write(body.toString().toByteArray(Charsets.UTF_8))
                    os.flush()
                }
                val code = connection.responseCode
                if (code in 200..299) {
                    val text = connection.inputStream.bufferedReader().use { it.readText() }
                    JSONObject(text) to null
                } else {
                    val errText = try {
                        connection.errorStream?.bufferedReader()?.use { it.readText() }
                    } catch (_: Exception) { null }
                    val detail = try {
                        errText?.let { JSONObject(it).optString("detail", "") } ?: ""
                    } catch (_: Exception) { errText ?: "" }
                    null to detail
                }
            } catch (e: Exception) {
                Log.d(TAG, "post failed: ${e.message}")
                null to "network"
            } finally {
                try { connection?.disconnect() } catch (_: Exception) { }
            }
        }
}
