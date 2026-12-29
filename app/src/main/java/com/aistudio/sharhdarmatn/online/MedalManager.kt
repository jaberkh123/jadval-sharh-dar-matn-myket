package com.aistudio.sharhdarmatn.online

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * ────────────────────────────────────────────────────────────────────────────
 *  مدال‌های شرح در متن (پورت کامل از جدول بزرگسال v2.54) — نردبان کامل از سرور
 * ────────────────────────────────────────────────────────────────────────────
 *  نردبان (همهٔ مدال‌ها با نام، آستانهٔ کلمهٔ درست و شرط‌های جانبی) از سرور می‌آید:
 *  GET /api/v1/medals ← تب «🏆 قوانین مدال‌ها» پنل ادمین مشترک
 *  نام هر مدال، قانونش (آستانهٔ کلمه + شرط جدول/جدول انگلیسی) و تصویر یا گیف آن
 *  را عوض می‌کند؛ اپ بدون انتشار نسخهٔ جدید حداکثر ۶ ساعت بعد (MedalConfigManager)
 *  نردبان تازه را می‌گیرد و ارزیابی مدال‌ها را دوباره انجام می‌دهد.
 *
 *  نردبان پیش‌فرض (اگر سرور در دسترس نبود):
 *   • تا «سرگرد»: هر ۲۰۰۰ کلمه یک درجه (۲/۴/۶/۸ هزار)
 *   • هر ۳۰۰۰ کلمه: سرهنگ ۱۱٬۰۰۰، فرمانده ۱۴٬۰۰۰
 *   • هر ۴۰۰۰ کلمه: ژنرال ۱۸٬۰۰۰، پادشاه ۲۲٬۰۰۰
 *   • امپراطور ۲۸٬۰۰۰ و خداجدول ۳۴٬۰۰۰ (+ کامل کردن ۵۰۰ جدول)
 *
 *  استحکام: بدون اینترنت/۴۰۴/JSON خراب → آخرین نردبان معتبر یا پیش‌فرض؛
 *  تعویض قوانین هیچ مدالی را پس نمی‌گیرد (earnedRankOrders فقط جمع می‌شود).
 */
object MedalManager {

    private const val TAG = "MedalManager"
    private const val PREFS_NAME = "medali_prefs"
    private const val KEY_EARNED = "earned_rank_orders"   // StringSet از "1".."10"

    /** سقف ذخیرهٔ مدال‌های کسب‌شده (نردبان سرور حداکثر ۱۰ مدال) */
    const val MAX_ORDER = 12

    /** نام درجه‌های پیش‌فرض — اندیس ۰ تا ۱۰ (۰ = سرباز، مدال ندارد) */
    val NAMES = listOf(
        "سرباز",               // 0 — شروع؛ مدال ندارد
        "سرباز حرفه‌ای",        // 1
        "ستوان",                // 2
        "سروان",                // 3
        "سرگرد",                // 4
        "سرهنگ",                // 5
        "فرمانده",              // 6
        "ژنرال",                // 7
        "پادشاه جدول",          // 8
        "امپراطور جدول",        // 9
        "خداجدول",              // 10 — بالاترین مدال (+ شرط جدول)
    )

    const val DEF_PUZZLES_PER_MEDAL = 30

    /** گام پیش‌فرض هر درجه — اندیس ۰..۹ = مدال ۱..۱۰ */
    val DEF_WORD_STEPS = listOf(2000, 2000, 2000, 2000, 3000, 3000, 4000, 4000, 6000, 6000)

    /** یک مدال نردبان — نام، قانون (آستانهٔ مطلق) و نسخهٔ تصویر/گیف سرور */
    data class LadderMedal(
        val order: Int,
        val name: String,
        val minWords: Int,
        val minPuzzles: Int = 0,
        val minEnglish: Int = 0,
        val mediaV: Int = 0,
    )

    /** نردبان پیش‌فرض — دقیقاً همان قواعد نسخه‌های قبل */
    val DEF_LADDER: List<LadderMedal> = run {
        val steps = DEF_WORD_STEPS
        var acc = 0
        steps.mapIndexed { i, s ->
            acc += s
            LadderMedal(
                order = i + 1,
                name = NAMES[i + 1],
                minWords = acc,
                minPuzzles = if (i == steps.lastIndex) 500 else 0,
            )
        }
    }

    // ── کانفیگ نردبان (از سرور یا پیش‌فرض) ──

    data class Config(
        val mode: String = DEF_MODE,                     // "words" | "puzzles"
        val ladder: List<LadderMedal> = DEF_LADDER,      // نردبان کامل از سرور
        val puzzlesPerMedal: Int = DEF_PUZZLES_PER_MEDAL,
        val version: Int = 3,
    ) {
        companion object {
            const val DEF_MODE = "words"
        }

        /** تعداد مدال‌های نردبان فعلی */
        val topOrder: Int get() = ladder.size

        /** شرط‌های مدال بالاترین نردبان */
        val englishForTop: Int get() = ladder.lastOrNull()?.minEnglish ?: 0
        val puzzlesForTop: Int get() = ladder.lastOrNull()?.minPuzzles ?: 0

        /** گام هر درجه (اختلاف آستانه‌ها) — برای متن راهنما */
        val wordSteps: List<Int> get() = ladder.mapIndexed { i, m ->
            m.minWords - (ladder.getOrNull(i - 1)?.minWords ?: 0)
        }
    }

    /** کانفیگ فعلی — mutableStateOf تا UI با تغییر نردبان سرور تازه شود */
    var config by mutableStateOf(Config())
        private set

    val isWordsMode: Boolean get() = config.mode != "puzzles"

    /** سازگاری: تعداد مدال‌های نردبان فعلی */
    val TOP_ORDER: Int get() = config.topOrder

    const val START_ORDER = 0

    /**
     * اعمال کانفیگ JSON از سرور — هر فیلد نامعتبر/خارج از بازه نادیده گرفته
     * می‌شود (کل کانفیگ خراب = بدون تغییر). خروجی: آیا چیزی عوض شد؟
     */
    fun applyServerJson(o: org.json.JSONObject?): Boolean {
        if (o == null) return false
        val cur = config
        fun Int.bounded(lo: Int, hi: Int, fallback: Int) = if (this in lo..hi) this else fallback
        val mode = o.optString("mode", cur.mode).let { if (it == "words" || it == "puzzles") it else cur.mode }

        var ladder = cur.ladder
        val arr = o.optJSONArray("medals")
        if (arr != null && arr.length() in 1..MAX_ORDER) {
            val parsed = mutableListOf<LadderMedal>()
            var prevWords = -1
            var valid = true
            for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i) ?: continue
                val name = m.optString("name", "").trim().take(40)
                val words = m.optInt("min_words", -1)
                if (name.isEmpty() || words < 0 || words > 1_000_000 || words <= prevWords) {
                    valid = false
                    break
                }
                prevWords = words
                parsed.add(
                    LadderMedal(
                        order = parsed.size + 1,
                        name = name,
                        minWords = words,
                        minPuzzles = m.optInt("min_puzzles", 0).bounded(0, 100_000, 0),
                        minEnglish = m.optInt("min_english", 0).bounded(0, 100_000, 0),
                        mediaV = m.optInt("media_v", 0).bounded(0, Int.MAX_VALUE, 0),
                    )
                )
            }
            if (valid && parsed.isNotEmpty()) ladder = parsed
        } else if (arr == null) {
            // قالب قدیمی — بازسازی نردبان ۱۰تایی پیش‌فرض با گام‌های ارسالی
            var steps = DEF_WORD_STEPS
            val stepsArr = o.optJSONArray("word_steps")
            if (stepsArr != null && stepsArr.length() == steps.size) {
                steps = (steps.indices).map { i -> stepsArr.optInt(i, steps[i]).bounded(100, 200_000, steps[i]) }
            } else if (o.has("words_per_rank")) {
                val wpr = o.optInt("words_per_rank", 2000).bounded(100, 200_000, 2000)
                val wpma = o.optInt("words_per_medal_after", 3000).bounded(100, 200_000, 3000)
                val co = o.optInt("commander_order", 6).bounded(1, 9, 6)
                steps = (steps.indices).map { if (it < co) wpr else wpma }
            }
            val legacy = o.has("word_steps") || o.has("words_per_rank") ||
                    o.has("puzzles_for_top") || o.has("english_for_top")
            if (legacy) {
                val pft = o.optInt("puzzles_for_top", 500).bounded(0, 100_000, 500)
                val eft = o.optInt("english_for_top", 0).bounded(0, 1000, 0)
                var acc = 0
                ladder = steps.mapIndexed { i, s ->
                    acc += s
                    LadderMedal(
                        order = i + 1,
                        name = NAMES[i + 1],
                        minWords = acc,
                        minPuzzles = if (i == steps.lastIndex) pft else 0,
                        minEnglish = if (i == steps.lastIndex) eft else 0,
                    )
                }
            }
        }

        val ppm = o.optInt("puzzles_per_medal", cur.puzzlesPerMedal).bounded(1, 1000, cur.puzzlesPerMedal)
        val ver = o.optInt("version", cur.version).bounded(1, Int.MAX_VALUE, cur.version)
        val next = Config(mode, ladder, ppm, ver)
        if (next == cur) return false
        config = next
        Log.i(TAG, "config applied — mode=$mode medals=${ladder.size} top=${ladder.lastOrNull()?.name}")
        return true
    }

    // ── آستانه‌ها ──

    /** آستانهٔ کلمهٔ هر مدال (اندیس = ترتیب مدال − ۱) */
    fun thresholds(c: Config = config): List<Int> = c.ladder.map { it.minWords }

    fun nameOf(order: Int): String {
        if (order <= 0) return NAMES[0]
        return config.ladder.getOrNull(order - 1)?.name
            ?: config.ladder.lastOrNull()?.name
            ?: NAMES.getOrElse(order) { NAMES.last() }
    }

    /** ترتیب مدال از نام (پروفایل/لیدربرد — سرور هم rank_name را از همین نردبان می‌سازد) */
    fun orderOfName(name: String?): Int? {
        val t = name?.trim()?.replace("\u200c", " ") ?: return null
        return config.ladder.firstOrNull { it.name.trim().replace("\u200c", " ") == t }?.order
    }

    /** شرط‌های جانبی یک مدال (جدول کامل / جدول انگلیسی) */
    private fun sideConditionsMet(m: LadderMedal, englishSolved: Int, puzzlesSolved: Int): Boolean {
        if (m.minEnglish > 0 && englishSolved < m.minEnglish) return false
        if (m.minPuzzles > 0 && puzzlesSolved < m.minPuzzles) return false
        return true
    }

    /**
     * بالاترین مدالی که با این پیشرفت به دست می‌آید (۰ = هیچ).
     * @param progress در مد words = تعداد کلمات درست؛ در مد puzzles = جدول‌های متمایز
     */
    fun topOrderFor(progress: Int, englishSolved: Int, puzzlesSolved: Int = 0): Int {
        var top = 0
        for (m in config.ladder) {
            if (progress < m.minWords) break
            if (!sideConditionsMet(m, englishSolved, puzzlesSolved)) break
            top = m.order
        }
        return top
    }

    /** برای نمایش (لیدربرد بازیکنان بدون rank_name) — بدون شرط‌های جانبی بالاترین مدال */
    fun topOrderForWords(words: Int): Int {
        var top = 0
        val ladder = config.ladder
        for (i in ladder.indices) {
            if (i == ladder.lastIndex) break   // بالاترین مدال شرط‌دار است — اینجا حذف
            if (words >= ladder[i].minWords) top = ladder[i].order else break
        }
        return top
    }

    /** هدف بعدی برای UI — kind: "words" | "puzzles" | "english" | "top-puzzles" */
    data class NextGoal(val order: Int, val kind: String, val remaining: Int)

    fun nextGoal(progress: Int, englishSolved: Int, puzzlesSolved: Int = 0): NextGoal? {
        val target = topOrderFor(progress, englishSolved, puzzlesSolved) + 1
        val m = config.ladder.getOrNull(target - 1) ?: return null
        if (progress < m.minWords) {
            return NextGoal(target, if (isWordsMode) "words" else "puzzles", (m.minWords - progress).coerceAtLeast(0))
        }
        if (m.minPuzzles > 0 && puzzlesSolved < m.minPuzzles) {
            return NextGoal(target, "top-puzzles", (m.minPuzzles - puzzlesSolved).coerceAtLeast(0))
        }
        if (m.minEnglish > 0 && englishSolved < m.minEnglish) {
            return NextGoal(target, "english", (m.minEnglish - englishSolved).coerceAtLeast(0))
        }
        return NextGoal(target, if (isWordsMode) "words" else "puzzles", 0)
    }

    // ── حالت واکنش‌گرا (Compose) ──
    /** ترتیب مدال‌های کسب‌شده */
    var earnedRankOrders by mutableStateOf(emptySet<Int>())
        private set

    /** ترتیب درجهٔ فعلی = بالاترین مدال کسب‌شده (۰ = سرباز) */
    val currentRankOrder: Int
        get() = earnedRankOrders.filter { it <= config.topOrder }.maxOrNull() ?: START_ORDER

    /** نام درجهٔ فعلی — برای پروفایل و قفسهٔ مدال */
    val currentRankName: String get() = nameOf(currentRankOrder)

    private var prefs: SharedPreferences? = null

    /** از ViewModel با context صدا زده می‌شود — idempotent */
    fun ensureInit(context: Context) {
        if (prefs != null) return
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        earnedRankOrders = (prefs!!.getStringSet(KEY_EARNED, emptySet()) ?: emptySet())
            .mapNotNull { it.toIntOrNull() }
            .filter { it in 1..MAX_ORDER }
            .toSet()
        Log.d(TAG, "init — orders=$earnedRankOrders medals=${config.topOrder} mode=${config.mode}")
    }

    private fun persist() {
        val p = prefs ?: return
        p.edit()
            .putStringSet(KEY_EARNED, earnedRankOrders.map { it.toString() }.toSet())
            .apply()
    }

    /**
     * ارزیابی بر اساس پیشرفت فعلی (کلمه یا جدول — بسته به مد) — idempotent.
     * فقط مدال‌های تازه برمی‌گردد (مرتب بر اساس ترتیب). مدال‌های قبلی هیچ‌وقت
     * با تعویض مد/نردبان پس گرفته نمی‌شوند.
     */
    fun evaluate(progress: Int, englishSolved: Int = 0, puzzlesSolved: Int = 0): List<Int> {
        val newly = mutableListOf<Int>()
        val target = topOrderFor(progress, englishSolved, puzzlesSolved)
        val current = earnedRankOrders.toMutableSet()
        for (o in 1..target) {
            if (o !in current) {
                current.add(o)
                newly.add(o)
                Log.d(TAG, "medal earned — order=$o (${nameOf(o)}) progress=$progress english=$englishSolved puzzles=$puzzlesSolved")
            }
        }
        if (newly.isNotEmpty()) {
            earnedRankOrders = current.toSet()
            persist()
        }
        return newly
    }

    /** rec223 — پذیرش مدال‌های کسب‌شدهٔ سرور (حساب مشترک بزرگسال و شرح در متن) */
    fun adoptServerMask(context: Context, mask: Int) {
        if (mask <= 0) return
        ensureInit(context)
        val current = earnedRankOrders.toMutableSet()
        var changed = false
        for (o in 1..config.topOrder.coerceAtMost(10)) {
            if (((mask shr (o - 1)) and 1) == 1 && o !in current) {
                current.add(o)
                changed = true
            }
        }
        if (changed) {
            earnedRankOrders = current.toSet()
            persist()
            Log.d(TAG, "adoptServerMask — medals from server: $earnedRankOrders")
        }
    }

    /** «پاک کردن تمام پیشرفت‌ها» در تنظیمات — همهٔ مدال‌ها صفر می‌شود */
    fun resetAll() {
        earnedRankOrders = emptySet()
        persist()
        Log.d(TAG, "resetAll — medals cleared")
    }

    // ── راهنمای کسب مدال (دیالوگ جزئیات) ──

    private val PERSIAN_DIGITS = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
    private fun Int.fa(): String = this.toString().map { if (it.isDigit()) PERSIAN_DIGITS[it - '0'] else it }.joinToString("")

    /** عدد با جداکنندهٔ هزارگان فارسی — ۳۴٬۰۰۰ */
    fun faGrouped(n: Int): String {
        val s = n.fa()
        return s.reversed().chunked(3).joinToString("٬").reversed()
    }

    /** نام واحد پیشرفت برای UI */
    val progressUnit: String get() = if (isWordsMode) "کلمهٔ درست" else "جدول"

    /**
     * توضیح پلکانِ یک درجه — گروهِ گام‌های برابر که این مدال در آن است.
     * خروجی مثل «هر ۳٬۰۰۰ کلمه یک درجه از «سرگرد» تا «فرمانده»».
     */
    private fun stepLabel(order: Int): String {
        val c = config
        val idx = order - 1
        val m = c.ladder.getOrNull(idx) ?: return ""
        val step = m.minWords - (c.ladder.getOrNull(idx - 1)?.minWords ?: 0)
        var start = idx
        while (start > 0) {
            val s = c.ladder[start].minWords - c.ladder[start - 1].minWords
            if (s != step) break
            start--
        }
        val runLen = idx - start + 1
        return if (runLen >= 2) {
            val from = nameOf(start)             // مدالِ قبل از شروع گروه (۰ = سرباز)
            "هر ${faGrouped(step)} کلمه یک درجه از «$from» تا «${nameOf(order)}»"
        } else {
            "«${faGrouped(step)}» کلمه بعد از «${nameOf(order - 1)}»"
        }
    }

    /** توضیح «چطور این مدال کسب می‌شود» — متناسب با نردبان و مد فعلی */
    fun earnGuideOf(order: Int): String {
        val m = config.ladder.getOrNull(order - 1) ?: return ""
        val isTop = order == config.topOrder
        if (!isWordsMode) {
            return if (isTop && m.minPuzzles > 0)
                "با حل کردن حداقل ${faGrouped(m.minPuzzles)} جدول به دست می‌آید — بالاترین افتخار شرح در متن! 🏆"
            else
                "با حل کردن ${faGrouped(m.minWords)} جدول به دست می‌آید."
        }
        var s = "با رسیدن به ${faGrouped(m.minWords)} کلمهٔ درست"
        val conds = mutableListOf<String>()
        if (m.minPuzzles > 0) conds.add("کامل کردن ${faGrouped(m.minPuzzles)} جدول")
        if (m.minEnglish > 0) conds.add("حل کردن ${faGrouped(m.minEnglish)} جدول انگلیسی")
        if (conds.isNotEmpty()) s += " + " + conds.joinToString(" و ")
        s += if (isTop) " به دست می‌آید — بالاترین افتخار شرح در متن! 🏆"
        else " به دست می‌آید (${stepLabel(order)})."
        return s
    }
}
