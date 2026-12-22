package com.aistudio.sharhdarmatn.online

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import android.net.ConnectivityManager
import android.net.Network

/**
 * ChallengeManager — کلاینت «چالش ماهانهٔ نردبان کلمات» (v2.66 — پورت شرح v3.2.4).
 *
 * سرور منبع حقیقت است: محتوا، ظاهر صفحه، پیشرفت و بررسی پاسخ همه از سرور می‌آیند.
 * اپ فقط رندر می‌کند. آخرین پاسخ موفق در SharedPreferences کش می‌شود تا در حالت
 * آفلاین بنر و صفحهٔ معرفی خالی نمانند (بدون باز کردن پله یا ثبت پیشرفت محلی).
 */
object ChallengeManager {
    private const val TAG = "ChallengeManager"
    private const val BASE = ServerConfig.HTTP
    private const val APP = ServerConfig.APP_ID
    private const val PREFS = "challenge_cache_v1"

    private var scope: CoroutineScope? = null
    private var prefs: SharedPreferences? = null

    class Challenge(
        val id: Int,
        val title: String,
        val subtitle: String,
        val description: String,
        val totalStages: Int,
        val funEvery: Int,
        val bgColor: String,
        val accentColor: String,
        val status: String,
        val revision: Int,
        val homeSchema: String,
    )

    class Stage(
        val no: Int,
        val type: String,
        val title: String,
        val payload: JSONObject,
        val status: String,          // open | locked | done
    )

    class Progress(
        val started: Boolean,
        val currentStage: Int,
        val score: Int,
        val doneCount: Int,
        val completed: Boolean,
    )

    class AnswerResult(
        val correct: Boolean,
        val already: Boolean,
        val nextStage: Int,
        val score: Int,
        val completed: Boolean,
        val reason: String,
    )

    var challenge by mutableStateOf<Challenge?>(null)
        private set
    var progress by mutableStateOf<Progress?>(null)
        private set
    var stages by mutableStateOf<List<Stage>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var offline by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var feedback by mutableStateOf<String?>(null)
        private set

    /** شمارندهٔ تغییر وضعیت برای صفحه‌هایی که به‌روزرسانی می‌خواهند */
    var tick by mutableIntStateOf(0)
        private set

    fun clearFeedback() { feedback = null }

    private fun deviceId(): String = AccountingManager.getDeviceId()

    fun ensureInit(context: Context, coroutineScope: CoroutineScope) {
        if (scope != null) return
        scope = coroutineScope
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        restoreCache()
        watchNetwork(context.applicationContext)
        refresh()
    }

    /** مرحلهٔ ۱۱ — با برگشت اتصال، چالش خودکار به‌روز می‌شود (بدون باز کردن اپ). */
    private var netCallback: ConnectivityManager.NetworkCallback? = null

    private fun watchNetwork(appContext: Context) {
        if (netCallback != null) return
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                runCatching { onNetworkAvailable() }
            }
        }
        try {
            cm.registerDefaultNetworkCallback(cb)
            netCallback = cb
        } catch (e: Exception) {
            Log.d(TAG, "network callback failed: ${e.message}")
        }
    }

    /** بنر خانه فقط وقتی چالش منتشرشده داریم (یا کش آفلاین آن). */
    fun hasChallenge(): Boolean = challenge != null

    fun mediaUrl(path: String?): String {
        val p = (path ?: "").trim()
        if (p.isEmpty()) return ""
        return if (p.startsWith("http://") || p.startsWith("https://")) p else BASE + p
    }

    // ── HTTP ──
    private suspend fun httpGetFull(url: String): Pair<Int, String?> =
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                conn = URL(url).openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                conn.connectTimeout = 8_000
                conn.readTimeout = 15_000
                conn.setRequestProperty("Accept", "application/json")
                val code = conn.responseCode
                if (code !in 200..299) code to null
                else code to (conn.inputStream.bufferedReader().use { it.readText() })
            } catch (e: Exception) {
                Log.d(TAG, "get failed: ${e.message}")
                0 to null
            } finally {
                try { conn?.disconnect() } catch (_: Exception) { }
            }
        }

    private suspend fun httpGet(url: String): String? {
        val (code, text) = httpGetFull(url)
        return if (code in 200..299) text else null
    }

    private suspend fun httpPost(url: String, body: JSONObject): Pair<Int, String?> =
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                conn = URL(url).openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 8_000
                conn.readTimeout = 15_000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }
                code to text
            } catch (e: Exception) {
                Log.d(TAG, "post failed: ${e.message}")
                0 to null
            } finally {
                try { conn?.disconnect() } catch (_: Exception) { }
            }
        }

    // ── کش ──
    private fun restoreCache() {
        try {
            val raw = prefs?.getString("active", "") ?: ""
            if (raw.isNotBlank()) parseActive(JSONObject(raw))?.let { challenge = it }
            val praw = prefs?.getString("progress", "") ?: ""
            if (praw.isNotBlank()) progress = parseProgress(JSONObject(praw))
            val sraw = prefs?.getString("stages", "") ?: ""
            if (sraw.isNotBlank()) stages = parseStages(JSONArray(sraw))
        } catch (e: Exception) {
            Log.d(TAG, "cache read failed: ${e.message}")
        }
    }

    private fun saveCache(active: JSONObject?, prog: JSONObject?, st: JSONArray?) {
        val e = prefs?.edit() ?: return
        if (active != null) e.putString("active", active.toString())
        if (prog != null) e.putString("progress", prog.toString())
        if (st != null) e.putString("stages", st.toString())
        e.apply()
    }

    // ── پارس ──
    private fun parseActive(o: JSONObject): Challenge? {
        val ch = o.optJSONObject("challenge") ?: return null
        val theme = ch.optJSONObject("theme") ?: JSONObject()
        val home = ch.opt("home_schema")
        return Challenge(
            id = ch.optInt("id"),
            title = ch.optString("title"),
            subtitle = ch.optString("subtitle"),
            description = ch.optString("description"),
            totalStages = ch.optInt("total_stages", 0),
            funEvery = ch.optInt("fun_every", 0),
            bgColor = theme.optString("bg", ""),
            accentColor = theme.optString("accent", ""),
            status = ch.optString("status"),
            revision = o.optInt("revision", ch.optInt("revision", 0)),
            homeSchema = if (home == null || home == JSONObject.NULL) "" else home.toString(),
        )
    }

    private fun parseProgress(o: JSONObject): Progress = Progress(
        started = o.optBoolean("started", false),
        currentStage = o.optInt("current_stage", 1),
        score = o.optInt("score", 0),
        doneCount = o.optInt("done_count", 0),
        completed = o.optBoolean("completed", false),
    )

    private fun parseStages(arr: JSONArray): List<Stage> {
        val out = ArrayList<Stage>(arr.length())
        for (i in 0 until arr.length()) {
            val s = arr.optJSONObject(i) ?: continue
            out.add(
                Stage(
                    no = s.optInt("stage_no"),
                    type = s.optString("activity_type", "word_ladder"),
                    title = s.optString("title"),
                    payload = s.optJSONObject("payload") ?: JSONObject(),
                    status = s.optString("status", "open"),
                )
            )
        }
        return out
    }

    // ── API ──
    /**
     * دریافت چالش فعال + پیشرفت + پنجرهٔ پله‌ها.
     * مرحلهٔ ۱۱ — تلاش مجدد خودکار: قطعی شبکه تا ۳ بار با تأخیر افزایشی (۱٫۵s/۳s)
     * دوباره زده می‌شود؛ ۴۰۴ یعنی «چالشی منتشر نشده» (خطای شبکه نیست) و کش پاک می‌شود.
     */
    fun refresh(attempt: Int = 0) {
        val sc = scope ?: return
        sc.launch {
            loading = true
            if (attempt == 0) error = null
            val (code, text) = httpGetFull("$BASE/api/v1/challenge/active?app=$APP&device=${deviceId()}")
            val activeObj = try {
                if (code in 200..299) JSONObject(text ?: "") else null
            } catch (e: Exception) {
                null
            }

            if (activeObj == null && code != 404) {
                // قطعی شبکه/خطای سرور → آفلاین + تلاش مجدد خودکار
                offline = true
                loading = false
                tick++
                if (attempt < 2) {
                    delay(1_500L * (attempt + 1))
                    refresh(attempt + 1)
                }
                return@launch
            }

            offline = false
            if (activeObj == null) {
                // 404: چالشی منتشر نشده است → کش هم پاک می‌شود
                challenge = null
                progress = null
                stages = emptyList()
                prefs?.edit()?.clear()?.apply()
                loading = false
                tick++
                return@launch
            }

            val parsed = parseActive(activeObj)
            if (parsed == null) {
                if (activeObj.has("challenge")) {
                    // سرور زنده است ولی چالشی منتشر نیست (challenge:null) → کش پاک می‌شود
                    challenge = null
                    progress = null
                    stages = emptyList()
                    prefs?.edit()?.clear()?.apply()
                }
                // پاسخ ناقص/نامعتبر (بدون کلید challenge) → کش قبلی حفظ می‌شود
                loading = false
                tick++
                return@launch
            }
            challenge = parsed
            saveCache(activeObj, null, null)
            loadProgress(parsed)
            loadStages(1, 20, parsed)
            loading = false
            tick++
        }
    }

    /** بازگشت اتصال → به‌روزرسانی خودکار (مرحلهٔ ۱۱). */
    fun onNetworkAvailable() {
        if (loading) return          // تازه‌سازی در جریان است → تکرار نمی‌شود
        if (offline || challenge == null) refresh()
    }

    private suspend fun loadProgress(ch: Challenge) {
        val raw = httpGet("$BASE/api/v1/challenge/progress?app=$APP&device=${deviceId()}") ?: return
        try {
            val o = JSONObject(raw)
            if (o.optBoolean("ok", false)) {
                progress = parseProgress(o)
                saveCache(null, o, null)
            }
        } catch (e: Exception) {
            Log.d(TAG, "progress parse failed: ${e.message}")
        }
    }

    fun loadStages(from: Int, to: Int, ch: Challenge? = challenge) {
        val c = ch ?: return
        val sc = scope ?: return
        sc.launch {
            val raw = httpGet(
                "$BASE/api/v1/challenge/stages?app=$APP&device=${deviceId()}&from=$from&to=$to"
            ) ?: return@launch
            try {
                val o = JSONObject(raw)
                val arr = o.optJSONArray("stages") ?: JSONArray()
                stages = parseStages(arr)
                o.optJSONObject("progress")?.let { progress = parseProgress(it) }
                saveCache(null, o.optJSONObject("progress"), arr)
                tick++
            } catch (e: Exception) {
                Log.d(TAG, "stages parse failed: ${e.message}")
            }
        }
    }

    /** شروع چالش (idempotent) — سرور منبع حقیقت است. */
    fun start(onDone: (Boolean) -> Unit = {}) {
        val sc = scope ?: return
        sc.launch {
            val (code, text) = httpPost(
                "$BASE/api/v1/challenge/start",
                JSONObject().put("app", APP).put("device", deviceId())
            )
            if (code !in 200..299) {
                offline = code == 0
                feedback = if (offline) "اتصال به سرور نیست" else "شروع چالش نشد"
                onDone(false)
                return@launch
            }
            try {
                val o = JSONObject(text ?: "{}")
                progress = parseProgress(o)
                saveCache(null, o, null)
                tick++
                onDone(true)
            } catch (e: Exception) {
                onDone(false)
            }
        }
    }

    /** فرستادن پاسخ برای بررسی در سرور (کلاینت هیچ‌وقت پله را خودش باز نمی‌کند). */
    fun submitAnswer(stageNo: Int, answer: Any?, onDone: (AnswerResult?) -> Unit) {
        val sc = scope ?: return
        sc.launch {
            val body = JSONObject().put("app", APP).put("device", deviceId())
            body.put("answer", answer ?: JSONObject.NULL)
            val (code, text) = httpPost(
                "$BASE/api/v1/challenge/stage/$stageNo/answer", body
            )
            if (code !in 200..299) {
                offline = code == 0
                val msg = try {
                    JSONObject(text ?: "{}").optString("detail")
                } catch (e: Exception) {
                    ""
                }
                feedback = msg.ifBlank {
                    if (offline) "اتصال به سرور نیست" else "پاسخ بررسی نشد"
                }
                onDone(null)
                return@launch
            }
            try {
                val o = JSONObject(text ?: "{}")
                val r = AnswerResult(
                    correct = o.optBoolean("correct", false),
                    already = o.optBoolean("already", false),
                    nextStage = o.optInt("next_stage", stageNo),
                    score = o.optInt("score", 0),
                    completed = o.optBoolean("completed", false),
                    reason = o.optString("reason"),
                )
                progress = Progress(
                    started = true,
                    currentStage = r.nextStage,
                    score = r.score,
                    doneCount = progress?.doneCount ?: 0,
                    completed = r.completed,
                )
                if (r.correct) {
                    val arr = org.json.JSONArray()
                    stages.forEach { s ->
                        arr.put(
                            JSONObject()
                                .put("stage_no", s.no).put("activity_type", s.type)
                                .put("title", s.title).put("payload", s.payload)
                                .put(
                                    "status",
                                    if (s.no < r.nextStage) "done" else if (s.no == r.nextStage) "open" else "locked"
                                )
                        )
                    }
                    stages = parseStages(arr)
                }
                saveCache(null, JSONObject()
                    .put("started", true)
                    .put("current_stage", r.nextStage)
                    .put("score", r.score)
                    .put("done_count", progress?.doneCount ?: 0)
                    .put("completed", r.completed), null)
                tick++
                onDone(r)
            } catch (e: Exception) {
                feedback = "پاسخ سرور خوانده نشد"
                onDone(null)
            }
        }
    }

    fun currentStage(): Stage? {
        val cur = progress?.currentStage ?: 1
        return stages.firstOrNull { it.no == cur }
    }
}
