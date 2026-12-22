package com.aistudio.sharhdarmatn.data

import android.content.Context
import android.util.Log
import com.aistudio.sharhdarmatn.online.AccountingManager
import com.aistudio.sharhdarmatn.online.DuelManager
import com.aistudio.sharhdarmatn.online.ServerConfig
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * ────────────────────────────────────────────────────────────────────────────
 *  چالش روزانه تراویا — کلاینت (v2.19)
 * ────────────────────────────────────────────────────────────────────────────
 *  قواعد (منبع واحد حقیقت = سرور):
 *   • هر روز ۵۰ سوال چهارگزینه‌ای — همهٔ کاربران همان روز دقیقاً همان ۵۰ سوال را می‌بینند
 *   • مهلت: ۲۰ دقیقه — تایمر سمت کلاینت؛ پایان وقت = پایان خودکار تست
 *   • پاسخ انتخاب‌شده قابل تغییر نیست؛ درست = سبز، غلط = قرمز + نمایش درست
 *   • امتیاز: هر درست ۲ امتیاز (سقف ۱۰۰)
 *   • کریستال: هر درست ۲+ و هر دو غلط ۱− (محلی، همان لحظه)
 *   • توقف: حداکثر ۳ بار در هر تست — توقف چهارم = پایان تست و ثبت نتیجه (v2.19)
 *   • هر دستگاه فقط یک‌بار در روز نتیجه ثبت می‌کند (سمت سرور هم تضمین شده)
 *   • رتبهٔ «همان لحظه» بعد از ثبت (addon تراویا رنک) + جدول امروز و برترین‌های کلی (تا ۱۰۰ نفر)
 *   • جایزهٔ ۳ نفر اول روز قبل: ۲۰۰ / ۱۵۰ / ۱۰۰ کریستال — هنگام باز کردن چالش تحویل داده می‌شود
 *   • نفرات برتر روز + دیوار نظرات (یک نظر در روز)
 *
 *  جریان: دکمهٔ خانه → [انجام‌نشده: صفحهٔ توضیح → آزمون → نتیجه]
 *                    → [انجام‌شده: همان صفحهٔ پایانی (نتیجه/نفرات/برترین‌ها/نظرات)]
 */
object DailyChallengeManager {

    private const val TAG = "Daily"
    // سرور تراویا (روترهای /api/v1/daily و /api/v1/travellia روی هاب اصلی — vps)
    private const val BASE = ServerConfig.GROUP_HTTP
    private const val APP_ID = ServerConfig.APP_ID

    // ── قواعد — باید با سرور هماهنگ بماند ──
    // رکورد ۱۰۱ — سرور از رکورد ۶۹ روزِ ۳۵ سوالی می‌سازد (۱۵ بانک A + ۲۰ بانک B)؛
    // متن‌های صفحهٔ اول تراویا و این ثابت هم‌رقم شدند (قبلاً ۵۰ بود)
    const val QUESTIONS_PER_DAY = 35
    const val TIME_LIMIT_S = 20 * 60
    const val SCORE_PER_CORRECT = 2
    const val MAX_PAUSES = 3              // توقف مجاز در هر تست؛ بیشتر = پایان تست
    const val COIN_PER_CORRECT = 2        // کریستال هر پاسخ درست (نام تاریخی؛ واحد کیف مشترک است)
    const val COIN_PER_2_WRONG = 1        // به ازای هر دو پاسخ غلط ۱−
    /** v2.22 — سقف تلاش خودکار ثبت نتیجه (بعد از آن نتیجه در صف می‌ماند) */
    private const val SUBMIT_MAX_ATTEMPTS = 8

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(Dispatchers.IO)

    // ── مدل‌ها ──
    data class DailyQuestion(val id: Int, val q: String, val options: List<String>, val answer: Int)
    data class MyResult(val correct: Int, val wrong: Int, val score: Int, val durationS: Int)
    data class BoardRow(val rank: Int, val name: String, val correct: Int,
                        val wrong: Int, val score: Int, val durationS: Int, val isSelf: Boolean,
                        /* رکورد ۸۷ — uid/آواتار برای لینک پروفایل در صفحهٔ برترین‌ها */
                        val uid: String = "", val avatarV: String? = null)
    data class CommentRow(val id: Int, val name: String, val text: String, val ts: String)

    // v2.19 — رتبهٔ لحظه‌ای / برترین‌های کلی / جایزه
    data class RankInfo(val rank: Int, val total: Int, val points: Int, val date: String)
    data class OverallRow(val rank: Int, val name: String, val points: Int, val isSelf: Boolean,
                          /* رکورد ۸۷ — uid/آواتار/تعداد بازی برای لینک پروفایل در صفحهٔ برترین‌ها */
                          val uid: String = "", val avatarV: String? = null, val plays: Int = 0)
    data class MyOverall(val rank: Int, val points: Int)
    data class RewardInfo(val date: String, val rank: Int, val crystals: Int)

    // ── فازها ──
    enum class Phase { IDLE, LOADING, READY, DONE_TODAY, ERROR }
    enum class QuizPhase { NOT_STARTED, PLAYING, FINISHED }

    // ── حالت UI (Compose reactive) ──
    var phase by mutableStateOf(Phase.IDLE)
        private set
    var errorNote by mutableStateOf("")
        private set
    var fetchedDate by mutableStateOf("")
        private set
    var questions by mutableStateOf<List<DailyQuestion>>(emptyList())
        private set
    var myResult by mutableStateOf<MyResult?>(null)
        private set
    var submitting by mutableStateOf(false)
        private set
    var submitNote by mutableStateOf("")
        private set

    // آزمون
    var quizPhase by mutableStateOf(QuizPhase.NOT_STARTED)
        private set
    var quizIndex by mutableStateOf(0)
        private set
    var picked by mutableStateOf<IntArray>(IntArray(QUESTIONS_PER_DAY) { -1 })
        private set
    var remainingS by mutableStateOf(TIME_LIMIT_S)
        private set
    var showFinishConfirm by mutableStateOf(false)

    // توقف (v2.19)
    var pauseCount by mutableStateOf(0)
        private set
    var paused by mutableStateOf(false)
        private set
    val pausesLeft: Int get() = (MAX_PAUSES - pauseCount).coerceAtLeast(0)

    // v2.26 — خروج اجباری (توقف/بازگشت چهارم): پیام «از بازی خارج شدید» روی نتیجه می‌ماند
    var exitForced by mutableStateOf(false)
        private set

    // رتبهٔ لحظه‌ای / برترین‌ها / جایزه (v2.19)
    var myRank by mutableStateOf<RankInfo?>(null)
        private set
    var rankLoading by mutableStateOf(false)
        private set
    var overallBoard by mutableStateOf<List<OverallRow>>(emptyList())
        private set
    var overallCount by mutableStateOf(0)
        private set
    var myOverall by mutableStateOf<MyOverall?>(null)
        private set
    var overallLoading by mutableStateOf(false)
        private set
    var addonAvailable by mutableStateOf(true)
        private set
    var pendingReward by mutableStateOf<RewardInfo?>(null)
        private set
    var rewardBusy by mutableStateOf(false)
        private set
    var rewardNote by mutableStateOf("")
        private set

    /** کریستال چالش فقط یک‌بار در هر اجرای آزمون کرئدیت شود (گارد UI) */
    var crystalCreditedRun = false

    // نتیجه / تب‌ها
    var board by mutableStateOf<List<BoardRow>>(emptyList())
        private set
    var boardCount by mutableStateOf(0)
        private set
    var boardLoading by mutableStateOf(false)
        private set
    var comments by mutableStateOf<List<CommentRow>>(emptyList())
        private set
    var commentsLoading by mutableStateOf(false)
        private set
    var commentSending by mutableStateOf(false)
        private set
    var commentNote by mutableStateOf("")
        private set

    private var prefs: android.content.SharedPreferences? = null
    private var timerJob: Job? = null
    private var lastFetchJob: Job? = null
    private var lastAddonProbe = 0L   // اگر addon 404 داد، تا ۶ ساعت دوباره امتحان نکن (به‌جز claim/flush دستی)

    // ──────────────────────────── تاریخ تهران ────────────────────────────
    fun tehranToday(): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Tehran"))
        return String.format(
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.getSharedPreferences("daily_challenge", Context.MODE_PRIVATE)
        }
    }

    /** آیا امروز (طبق حافظهٔ محلی) انجام شده؟ — سرور مرجع نهایی است. */
    fun isDoneTodayLocal(): Boolean =
        prefs?.getBoolean("done_${tehranToday()}", false) == true

    /** دکمهٔ خانه: چالش فعال و انجام‌نشده = حالت هشدار */
    fun alertActive(): Boolean =
        phase == Phase.READY && fetchedDate == tehranToday() && !isDoneTodayLocal()

    // ──────────────────────────── دریافت چالش ────────────────────────────
    fun fetchDaily(onReady: () -> Unit = {}) {
        lastFetchJob?.cancel()
        lastFetchJob = scope.launch {
            // v2.22 — نتیجهٔ معلق امروز (شکست ثبت در نسخهٔ قبل) اول از اینجا تلاش می‌شود
            flushPendingMainResult()
            if (isDoneTodayLocal()) {
                // بهینه‌سازی: اگر محلاً امروز انجام داده — فقط رتبه/نظر را بگیر
                fetchedDate = tehranToday()
                phase = Phase.DONE_TODAY
                // v2.21 — فیکس «نتیجه‌ای برام نمونده»: بعد از ری‌استارت اپ myResult
                // خالی می‌ماند و تب «نتیجهٔ من» پیام خالی می‌داد؛ نتیجه از سرور گرفته می‌شود
                if (myResult == null) fetchMyResult()
                fetchDailyBoard()
                fetchComments()
                checkRewards()
                flushPendingRankResults()
                withMain { onReady() }
                return@launch
            }
            phase = Phase.LOADING
            errorNote = ""
            val device = AccountingManager.getDeviceId()
            val url = "$BASE/api/v1/daily?app=$APP_ID&device=$device"
            try {
                val body = get(url)
                val j = JSONObject(body)
                fetchedDate = j.optString("date", tehranToday())
                if (j.optBoolean("done", false)) {
                    val r = j.optJSONObject("my_result")
                    if (r != null) {
                        myResult = MyResult(
                            correct = r.optInt("correct"), wrong = r.optInt("wrong"),
                            score = r.optInt("score"), durationS = r.optInt("duration_s")
                        )
                    }
                    markDoneLocal()
                    phase = Phase.DONE_TODAY
                    fetchDailyBoard()
                    fetchComments()
                    checkRewards()
                    flushPendingRankResults()
                } else {
                    val arr = j.optJSONArray("questions") ?: JSONArray()
                    val list = ArrayList<DailyQuestion>(arr.length())
                    for (i in 0 until arr.length()) {
                        val q = arr.getJSONObject(i)
                        val opts = ArrayList<String>(4)
                        val oa = q.optJSONArray("options")
                        for (k in 0 until (oa?.length() ?: 0)) opts.add(oa!!.getString(k))
                        list.add(DailyQuestion(q.optInt("id"), q.optString("q"), opts, q.optInt("answer")))
                    }
                    questions = list
                    phase = if (list.isEmpty()) Phase.ERROR else Phase.READY
                    if (list.isEmpty()) errorNote = "سوالات امروز خالی است"
                }
            } catch (e: HttpError) {
                Log.e(TAG, "fetchDaily failed (HTTP ${e.code})", e)
                phase = Phase.ERROR
                errorNote = if (e.code == 404) "سرویس چالش روزانه روی سرور در دسترس نیست — بعداً تلاش کنید"
                            else "خطای سرور (کد ${e.code}) — بعداً تلاش کنید"
            } catch (e: Exception) {
                Log.e(TAG, "fetchDaily failed", e)
                phase = Phase.ERROR
                errorNote = "اتصال به سرور ممکن نشد — اینترنت را چک کنید و دوباره تلاش کنید"
            }
            withMain { onReady() }
        }
    }

    /** کلیک دکمهٔ خانه: تازه‌سازی؛ تصمیم مقصد در لایهٔ UI با phase گرفته می‌شود */

    // ──────────────────────────── آزمون ────────────────────────────
    fun startQuiz() {
        if (quizPhase == QuizPhase.PLAYING) return   // v2.26 — ری‌استارت وسط تست ممکن نیست (مسیر تقلب بسته شد)
        picked = IntArray(questions.size.coerceAtLeast(QUESTIONS_PER_DAY)) { -1 }
        quizIndex = 0
        remainingS = TIME_LIMIT_S
        pauseCount = 0
        paused = false
        exitForced = false
        quizPhase = QuizPhase.PLAYING
        showFinishConfirm = false
        DuelManager.setTriviaBusy(true)   // v2.26 — تا پایان تست از لیست دعوت‌ها بیرون
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive && quizPhase == QuizPhase.PLAYING && remainingS > 0) {
                delay(1000)
                if (quizPhase != QuizPhase.PLAYING) break
                if (paused) continue          // توقف: شمارش معکوس متوقف می‌ماند
                remainingS -= 1
                if (remainingS <= 0) {
                    remainingS = 0
                    finishQuiz(auto = true)
                }
            }
        }
    }

    /** توقف تست — حداکثر MAX_PAUSES بار؛ در حالت توقف سوالات پوشانده می‌شود */
    fun pauseQuiz() {
        if (quizPhase != QuizPhase.PLAYING || paused) return
        if (pausesLeft <= 0) return
        pauseCount += 1
        paused = true
        Log.i(TAG, "quiz paused ($pauseCount/$MAX_PAUSES)")
    }

    fun resumeQuiz() {
        if (quizPhase != QuizPhase.PLAYING) return
        paused = false
    }

    fun cancelQuiz() {
        timerJob?.cancel()
        quizPhase = QuizPhase.NOT_STARTED
        paused = false
        DuelManager.setTriviaBusy(false)   // v2.26 — اگر جایی هنوز صدازده می‌شود، وضعیت لابی درست شود
        showFinishConfirm = false
    }

    /** انتخاب گزینه — یک‌بار برای همیشه؛ درست/غلط همین‌جا معلوم می‌شود */
    fun pickAnswer(optionIdx: Int) {
        if (quizPhase != QuizPhase.PLAYING) return
        if (quizIndex !in picked.indices) return
        if (picked[quizIndex] != -1) return            // قفل پاسخ
        picked = picked.copyOf().also { it[quizIndex] = optionIdx }
        val q = questions.getOrNull(quizIndex) ?: return
        if (optionIdx == q.answer) {
            com.aistudio.sharhdarmatn.ui.SoundManager.playSuccess()                  // آلارم درست
        } else {
            com.aistudio.sharhdarmatn.ui.SoundManager.playScoreLoss()                // آلارم غلط
        }
    }

    fun goTo(index: Int) {
        if (questions.isEmpty()) return
        quizIndex = index.coerceIn(0, questions.size - 1)
    }
    fun next() = goTo(quizIndex + 1)
    fun prev() = goTo(quizIndex - 1)

    fun answeredCount(): Int = picked.count { it != -1 }
    fun correctCount(): Int =
        questions.indices.count { i -> picked[i] != -1 && picked[i] == questions[i].answer }
    fun wrongCount(): Int = answeredCount() - correctCount()

    /** کریستال چالش: هر درست ۲+ و هر دو غلط ۱− */
    fun computeCrystalDelta(correct: Int, wrong: Int): Int =
        correct * COIN_PER_CORRECT - (wrong / 2) * COIN_PER_2_WRONG

    /**
     * v2.26 — بازگشت (دکمهٔ سیستم یا فلش داخل صفحه) وسط آزمون:
     *  • تا ۳ بار مجاز: تایمر می‌ایستد، سوالات پوشیده می‌شود و کاربر می‌تواند
     *    بیرون برود و برگردد (همان قاعدهٔ دکمهٔ توقف — هر بازگشت یکی از ۳ مجاز را مصرف می‌کند).
     *  • بار چهارم = «از بازی خارج شدید»: تست همان‌جا تمام و نتیجهٔ تا این لحظه ثبت می‌شود.
     *  مسیر قبلیِ «خروج بدون ثبت نتیجه + شروع دوباره» حذف شد — تقلبِ
     *  «برو بیرون، جواب را پیدا کن، برگرد و از اول بزن» بسته است.
     *
     *  خروجی true یعنی تست تمام شد (UI به صفحهٔ نتیجه می‌رود)؛ false یعنی متوقف شد (UI به خانه می‌رود).
     */
    fun onQuizBack(): Boolean {
        if (quizPhase != QuizPhase.PLAYING) return false
        if (pausesLeft > 0) {
            pauseCount += 1
            paused = true
            Log.i(TAG, "quiz paused via back ($pauseCount/$MAX_PAUSES)")
            return false
        }
        Log.i(TAG, "quiz force-exited via 4th back")
        finishQuiz(auto = false, exitForced = true)
        return true
    }

    fun finishQuiz(auto: Boolean = false, exitForced: Boolean = false) {
        if (quizPhase != QuizPhase.PLAYING) return
        timerJob?.cancel()
        paused = false
        this.exitForced = exitForced
        quizPhase = QuizPhase.FINISHED
        DuelManager.setTriviaBusy(false)   // v2.26 — دوباره دعوت‌پذیر
        submitResult(auto)
    }

    private fun submitResult(auto: Boolean, attempts: Int = 0) {
        val device = AccountingManager.getDeviceId()
        val name = AccountingManager.nickname.trim().ifBlank { "جدول‌باز" }
        val correct = correctCount()
        val wrong = wrongCount()
        val duration = TIME_LIMIT_S - remainingS
        val pauses = pauseCount
        submitting = true
        submitNote = when {
            exitForced -> "🚪 از بازی خارج شدید — نتیجهٔ تا همین لحظهٔ شما ثبت شد."
            auto -> "⏰ زمان تمام شد — نتیجه ثبت می‌شود…"
            else -> ""
        }
        scope.launch {
            try {
                val j = JSONObject()
                    .put("app", APP_ID)
                    .put("device", device)
                    .put("name", name)
                    .put("correct", correct)
                    .put("wrong", wrong)
                    .put("duration_s", duration)
                val body = post("$BASE/api/v1/daily/result", j)
                val r = JSONObject(body)
                val res = r.optJSONObject("result")
                if (res != null) {
                    myResult = MyResult(
                        correct = res.optInt("correct"), wrong = res.optInt("wrong"),
                        score = res.optInt("score"), durationS = res.optInt("duration_s")
                    )
                }
                if (r.optBoolean("duplicate", false)) {
                    submitNote = "نتیجهٔ قبلی امروز نگه داشته شد"
                }
                markDoneLocal()
                phase = Phase.DONE_TODAY
                // v2.22 — نتیجهٔ معلق قبلی امروز (اگر ثبتش قبلاً شکست خورده بود) دیگر لازم نیست
                clearPendingMainResult()
                // رتبهٔ همان لحظه + جدول‌ها + جوایز (v2.19)
                queueRankResult(tehranToday(), correct, wrong, duration, pauses)
                flushPendingRankResults()
                checkRewards()
                fetchDailyBoard()
                fetchComments()
            } catch (e: Exception) {
                Log.e(TAG, "submitResult failed (attempt ${attempts + 1})", e)
                if (attempts + 1 >= SUBMIT_MAX_ATTEMPTS) {
                    // v2.22 — نتیجه در صف می‌ماند تا در اولین فرصت (باز شدن چالش) خودکار ثبت شود
                    savePendingMainResult(correct, wrong, duration, pauses)
                    submitNote = "ثبت نتیجه ممکن نشد — اینترنت را بررسی کنید؛ در اولین فرصت خودکار ثبت می‌شود"
                    submitting = false
                    return@launch
                }
                submitNote = "ثبت نتیجه ممکن نشد — دوباره تلاش می‌کنیم…"
                // تلاش مجدد پس از ۳ ثانیه (تا وقتی صفحهٔ نتیجه باز است)
                delay(3000)
                if (phase != Phase.DONE_TODAY) {
                    submitting = false
                    submitResult(auto, attempts + 1)
                    return@launch
                }
            }
            submitting = false
        }
    }

    // ──────────────────────────── نفرات برتر (امروز + برترین‌های کلی) ────────────────────────────

    /** نتیجهٔ خود کاربر از سرور — بعد از ری‌استارت اپ یا حل در نسخهٔ قبلی (v2.21) */
    private fun fetchMyResult() {
        scope.launch {
            try {
                val device = AccountingManager.getDeviceId()
                val j = JSONObject(get("$BASE/api/v1/daily?app=$APP_ID&device=$device"))
                if (!j.optBoolean("done", false)) return@launch
                val r = j.optJSONObject("my_result") ?: return@launch
                if (myResult == null) {
                    myResult = MyResult(
                        correct = r.optInt("correct"), wrong = r.optInt("wrong"),
                        score = r.optInt("score"), durationS = r.optInt("duration_s")
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "fetchMyResult failed", e)
            }
        }
    }

    /**
     * جدول امروز: اول addon تراویا رنک (تایم‌بریک زمان تضمین‌شده)؛ نبود → جدول سرویس اصلی.
     * v2.22 فیکس کرش: کل فراخوانی شبکه همیشه داخل coroutine IO اجرا می‌شود —
     * قبلاً get() روی ترد فراخوان (LaunchedEffect = ترد اصلی UI) اجرا می‌شد و
     * NetworkOnMainThreadException می‌داد؛ یعنی باز کردن «نتیجهٔ امروز» یا
     * «برترین‌های تراویا» در اولین اتصال واقعی اپ را کرش می‌داد.
     */
    fun fetchDailyBoard() {
        boardLoading = true
        scope.launch {
            var ok = false
            if (addonUsable()) {
                try {
                    val device = AccountingManager.getDeviceId()
                    val url = "$BASE/api/v1/travellia/leaderboard?app=$APP_ID&device=$device&type=daily&limit=100"
                    val j = JSONObject(get(url))
                    board = parseBoardRows(j.optJSONArray("board"))
                    boardCount = j.optInt("count", board.size)
                    // v2.21 — رتبهٔ خود کاربر از همان پاسخ (بعد از ری‌استارت هم رتبه دیده می‌شود)
                    val me = j.optJSONObject("me")
                    if (me != null && myRank == null) {
                        myRank = RankInfo(
                            rank = me.optInt("rank"), total = j.optInt("count", 0),
                            points = me.optInt("score"), date = j.optString("date", tehranToday())
                        )
                    }
                    ok = true
                } catch (e: HttpError) {
                    if (e.code == 404) markAddonUnavailable()
                    Log.w(TAG, "addon daily board failed (code ${e.code}) — fallback to main")
                } catch (e: Exception) {
                    Log.w(TAG, "addon daily board failed — fallback to main", e)
                }
            }
            if (ok) {
                boardLoading = false
            } else {
                fetchMainBoard()   // خودش coroutine دارد و boardLoading را می‌بندد
            }
        }
    }

    private fun fetchMainBoard() {
        boardLoading = true
        scope.launch {
            try {
                val device = AccountingManager.getDeviceId()
                val url = "$BASE/api/v1/daily/leaderboard?app=$APP_ID&device=$device"
                val j = JSONObject(get(url))
                board = parseBoardRows(j.optJSONArray("board"))
                boardCount = j.optInt("count", board.size)
            } catch (e: Exception) {
                Log.e(TAG, "leaderboard failed", e)
            }
            boardLoading = false
        }
    }

    private fun parseBoardRows(arr: JSONArray?): List<BoardRow> {
        val list = ArrayList<BoardRow>(arr?.length() ?: 0)
        for (i in 0 until (arr?.length() ?: 0)) {
            val r = arr!!.getJSONObject(i)
            list.add(BoardRow(
                rank = r.optInt("rank"), name = r.optString("name"),
                correct = r.optInt("correct"), wrong = r.optInt("wrong"),
                score = r.optInt("score"), durationS = r.optInt("duration_s"),
                isSelf = r.optBoolean("self", false),
                uid = r.optString("uid", ""),
                avatarV = r.optString("avatar_v", "").takeUnless { it.isBlank() || it.equals("null", true) }
            ))
        }
        return list
    }

    /** برترین‌های کلی تراویا — مجموع امتیاز کل روزها (تا ۱۰۰ نفر) */
    fun fetchOverallBoard() {
        overallLoading = true
        scope.launch {
            try {
                if (!addonUsable()) throw HttpError(404, "addon off")
                val device = AccountingManager.getDeviceId()
                val url = "$BASE/api/v1/travellia/leaderboard?app=$APP_ID&device=$device&type=overall&limit=100"
                val j = JSONObject(get(url))
                val arr = j.optJSONArray("board") ?: JSONArray()
                val list = ArrayList<OverallRow>(arr.length())
                for (i in 0 until arr.length()) {
                    val r = arr.getJSONObject(i)
                    list.add(OverallRow(
                        rank = r.optInt("rank"), name = r.optString("name"),
                        points = r.optInt("points"), isSelf = r.optBoolean("self", false),
                        uid = r.optString("uid", ""),
                        avatarV = r.optString("avatar_v", "").takeUnless { it.isBlank() || it.equals("null", true) },
                        plays = r.optInt("plays", 0)
                    ))
                }
                overallBoard = list
                overallCount = j.optInt("count", list.size)
                val me = j.optJSONObject("me")
                myOverall = if (me != null) MyOverall(me.optInt("rank"), me.optInt("points"))
                            else j.optInt("my_rank", -1).takeIf { it > 0 }?.let { MyOverall(it, 0) }
                addonAvailable = true
            } catch (e: HttpError) {
                if (e.code == 404) markAddonUnavailable()
            } catch (e: Exception) {
                Log.e(TAG, "overall board failed", e)
            }
            overallLoading = false
        }
    }

    // ──────────────────────────── رتبهٔ همان لحظه (addon) ────────────────────────────

    private fun addonUsable(): Boolean =
        addonAvailable || (System.currentTimeMillis() - lastAddonProbe > 6 * 3600_000L)

    private fun markAddonUnavailable() {
        addonAvailable = false
        lastAddonProbe = System.currentTimeMillis()
    }

    private fun pendingKey() = "pending_rank_results"

    private fun pendingRankResults(): MutableList<JSONObject> {
        val raw = prefs?.getString(pendingKey(), null) ?: return mutableListOf()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapTo(ArrayList()) { arr.getJSONObject(it) }
        } catch (e: Exception) { mutableListOf() }
    }

    private fun savePendingRankResults(list: List<JSONObject>) {
        prefs?.edit()?.putString(pendingKey(), JSONArray(list).toString())?.apply()
    }

    /** نتیجه در صف تا ثبت در addon رنک بماند (حتی اگر الان addon نصب نباشد — بعداً سینک می‌شود) */
    private fun queueRankResult(date: String, correct: Int, wrong: Int, duration: Int, pauses: Int) {
        val list = pendingRankResults().toMutableList()
        list.removeAll { it.optString("date") == date }
        list.add(JSONObject()
            .put("date", date).put("correct", correct).put("wrong", wrong)
            .put("duration_s", duration).put("pauses", pauses))
        while (list.size > 7) list.removeAt(0)
        savePendingRankResults(list)
    }

    /** ارسال صف نتایج به addon — موفق/رد‌شده حذف، خطای شبکه/سرور می‌ماند */
    fun flushPendingRankResults() {
        if (!addonUsable() || pendingRankResults().isEmpty()) return
        scope.launch {
            val device = AccountingManager.getDeviceId()
            val name = AccountingManager.nickname.trim().ifBlank { "جدول‌باز" }
            var list = pendingRankResults()
            var changed = false
            for (item in list.toList()) {
                try {
                    val body = post("$BASE/api/v1/travellia/result", JSONObject(item.toString())
                        .put("app", APP_ID).put("device", device).put("name", name))
                    val r = JSONObject(body)
                    if (r.optBoolean("ok", false)) {
                        if (r.optString("date") == tehranToday()) {
                            myRank = RankInfo(
                                rank = r.optInt("rank"), total = r.optInt("total"),
                                points = r.optInt("points"), date = r.optString("date")
                            )
                        }
                        list = list.filter { it.optString("date") != item.optString("date") }.toMutableList()
                        changed = true
                        addonAvailable = true
                    }
                } catch (e: HttpError) {
                    if (e.code == 404) { markAddonUnavailable(); break }
                    if (e.code in 400..499) {   // رد قطعی — از صف حذف
                        list = list.filter { it.optString("date") != item.optString("date") }.toMutableList()
                        changed = true
                    } else break
                } catch (e: Exception) {
                    Log.w(TAG, "flush rank result failed", e)
                    break
                }
            }
            if (changed) savePendingRankResults(list)
        }
    }

    // ── صف نتیجهٔ سرویس اصلی (v2.22) — وقتی ثبت /api/v1/daily/result بعد از
    //    سقف تلاش‌ها هم ممکن نشد، نتیجه در صف می‌ماند و در اولین fetchDaily
    //    خودکار دوباره ارسال می‌شود (سرور خودش نتیجهٔ تکراری روز را رد می‌کند) ──

    private fun savePendingMainResult(correct: Int, wrong: Int, duration: Int, pauses: Int) {
        prefs?.edit()?.putString("pending_main_result", JSONObject()
            .put("date", tehranToday()).put("correct", correct).put("wrong", wrong)
            .put("duration_s", duration).put("pauses", pauses).toString())?.apply()
    }

    private fun clearPendingMainResult() {
        prefs?.edit()?.remove("pending_main_result")?.apply()
    }

    /** نتیجهٔ معلق امروز را به سرویس اصلی می‌فرستد — بدون هیچ خطای رو به بیرون */
    private fun flushPendingMainResult() {
        val raw = prefs?.getString("pending_main_result", null) ?: return
        val j = try { JSONObject(raw) } catch (e: Exception) { clearPendingMainResult(); return }
        if (j.optString("date") != tehranToday()) { clearPendingMainResult(); return }   // نتیجهٔ روزهای قبل قابل ثبت نیست
        if (phase == Phase.DONE_TODAY && myResult != null) { clearPendingMainResult(); return }
        scope.launch {
            try {
                val body = post("$BASE/api/v1/daily/result", JSONObject()
                    .put("app", APP_ID)
                    .put("device", AccountingManager.getDeviceId())
                    .put("name", AccountingManager.nickname.trim().ifBlank { "جدول‌باز" })
                    .put("correct", j.optInt("correct"))
                    .put("wrong", j.optInt("wrong"))
                    .put("duration_s", j.optInt("duration_s")))
                val r = JSONObject(body)
                val res = r.optJSONObject("result")
                if (res != null && myResult == null) {
                    myResult = MyResult(
                        correct = res.optInt("correct"), wrong = res.optInt("wrong"),
                        score = res.optInt("score"), durationS = res.optInt("duration_s")
                    )
                }
                clearPendingMainResult()
                markDoneLocal()
                phase = Phase.DONE_TODAY
                queueRankResult(tehranToday(), j.optInt("correct"), j.optInt("wrong"),
                    j.optInt("duration_s"), j.optInt("pauses"))
                flushPendingRankResults()
                Log.i(TAG, "pending main result flushed")
            } catch (e: Exception) {
                Log.w(TAG, "pending main result still pending: ${e.message}")
            }
        }
    }

    // ──────────────────────────── جوایز ۳ نفر اول ────────────────────────────

    /** جایزهٔ در انتظار (روز قبل) — هنگام باز کردن بخش چالش چک می‌شود */
    fun checkRewards() {
        scope.launch {
            try {
                val device = AccountingManager.getDeviceId()
                val j = JSONObject(get("$BASE/api/v1/travellia/rewards?app=$APP_ID&device=$device"))
                val rw = j.optJSONObject("reward")
                pendingReward = if (rw != null && !rw.optBoolean("claimed", false) && rw.optInt("crystals", 0) > 0)
                    RewardInfo(rw.optString("date"), rw.optInt("rank"), rw.optInt("crystals"))
                else null
                if (pendingReward != null) addonAvailable = true
            } catch (e: HttpError) {
                if (e.code == 404) markAddonUnavailable()
            } catch (e: Exception) {
                Log.w(TAG, "rewards check failed", e)
            }
        }
    }

    /** بستن پنجرهٔ جایزه بدون دریافت */
    fun dismissReward() {
        if (!rewardBusy) pendingReward = null
    }

    /** دریافت جایزه — کریستال فقط بعد از تأیید سرور اضافه می‌شود (onDone در UI می‌ریزدش) */
    fun claimReward(onDone: (Boolean, RewardInfo?, String) -> Unit) {
        if (rewardBusy) return
        rewardBusy = true
        rewardNote = ""
        scope.launch {
            try {
                val j = JSONObject()
                    .put("app", APP_ID)
                    .put("device", AccountingManager.getDeviceId())
                val body = post("$BASE/api/v1/travellia/rewards/claim", j)
                val r = JSONObject(body)
                val rw = r.optJSONObject("reward")
                if (r.optBoolean("claimed", false) && rw != null) {
                    val info = RewardInfo(rw.optString("date"), rw.optInt("rank"), rw.optInt("crystals"))
                    pendingReward = null
                    rewardNote = "💎 ${info.crystals} کریستال جایزه اضافه شد!"
                    withMain { onDone(true, info, rewardNote) }
                } else {
                    pendingReward = null
                    withMain { onDone(false, null, "جایزه‌ای برای دریافت نبود") }
                }
            } catch (e: HttpError) {
                if (e.code == 404) markAddonUnavailable()
                withMain { onDone(false, null, "سرور جایزه در دسترس نیست — بعداً تلاش کنید") }
            } catch (e: Exception) {
                Log.e(TAG, "claim failed", e)
                withMain { onDone(false, null, "اتصال ممکن نشد — دوباره تلاش کنید") }
            }
            rewardBusy = false
        }
    }

    // ──────────────────────────── نظرات ────────────────────────────
    fun fetchComments() {
        commentsLoading = true
        scope.launch {
            try {
                val j = JSONObject(get("$BASE/api/v1/daily/comments?app=$APP_ID"))
                val arr = j.optJSONArray("comments") ?: JSONArray()
                val list = ArrayList<CommentRow>(arr.length())
                for (i in 0 until arr.length()) {
                    val r = arr.getJSONObject(i)
                    list.add(CommentRow(
                        id = r.optInt("id"), name = r.optString("name"),
                        text = r.optString("text"), ts = r.optString("ts")
                    ))
                }
                comments = list
            } catch (e: Exception) {
                Log.e(TAG, "comments failed", e)
            }
            commentsLoading = false
        }
    }

    fun postComment(text: String, onDone: (Boolean, String) -> Unit) {
        if (commentSending) return
        commentSending = true
        commentNote = ""
        scope.launch {
            try {
                val j = JSONObject()
                    .put("app", APP_ID)
                    .put("device", AccountingManager.getDeviceId())
                    .put("name", AccountingManager.nickname.trim().ifBlank { "جدول‌باز" })
                    .put("text", text.trim())
                val body = post("$BASE/api/v1/daily/comments", j)
                JSONObject(body)
                fetchComments()
                withMain { onDone(true, "نظر شما ثبت شد ✅") }
            } catch (e: HttpError) {
                withMain { onDone(false, e.message ?: "ارسال ممکن نشد") }
            } catch (e: Exception) {
                Log.e(TAG, "postComment failed", e)
                withMain { onDone(false, "اتصال ممکن نشد — دوباره تلاش کنید") }
            }
            commentSending = false
        }
    }

    // ──────────────────────────── کمکی‌ها ────────────────────────────
    private fun markDoneLocal() {
        prefs?.edit()?.putBoolean("done_${tehranToday()}", true)?.apply()
    }

    private class HttpError(val code: Int, message: String) : Exception(message)

    private fun get(url: String): String {
        val req = Request.Builder().url(url)
            .header("User-Agent", "jadval-sharh-daily/v1.0").build()
        client.newCall(req).execute().use { resp ->
            val b = resp.body?.string() ?: ""
            if (!resp.isSuccessful) throw HttpError(resp.code, b.ifBlank { "HTTP ${resp.code}" })
            return b
        }
    }

    private fun post(url: String, json: JSONObject): String {
        val req = Request.Builder().url(url)
            .post(json.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("User-Agent", "jadval-sharh-daily/v1.0").build()
        client.newCall(req).execute().use { resp ->
            val b = resp.body?.string() ?: ""
            if (!resp.isSuccessful) {
                // پیام خطای فارسی سرور (detail) استخراج می‌شود
                val detail = try { JSONObject(b).optString("detail") } catch (e: Exception) { "" }
                throw HttpError(resp.code, detail.ifBlank { "HTTP ${resp.code}" })
            }
            return b
        }
    }

    private fun withMain(block: () -> Unit) {
        android.os.Handler(android.os.Looper.getMainLooper()).post(block)
    }
}
