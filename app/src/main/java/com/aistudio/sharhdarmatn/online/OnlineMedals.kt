package com.aistudio.sharhdarmatn.online

import com.aistudio.sharhdarmatn.R

/**
 * سازگاری با کدهای موجود (لیدربرد، اکانتینگ، ViewModel) — همهٔ منطق واقعی
 * به MedalManager پورت‌شده از جدول بزرگسال منتقل شد (نردبان کانفیگ‌پذیر از
 * سرور + موتور کسب مدال + ماندگاری). این شی فقط نام‌های قدیمی را نگه می‌دارد:
 *  • medalRes → تصویر مدال (۱..۱۰ = همان هنر بزرگسال medal_rank_N)
 *  • evaluate/earnedRankOrders → موتور واقعی کسب مدال (دیگر استاب نیست)
 */
object OnlineMedals {

    val MEDAL_ASPECT = 373f / 669f

    /** نردبان فعلی از MedalManager (کانفیگ سرور یا پیش‌فرض) */
    val TOP_ORDER: Int get() = MedalManager.TOP_ORDER

    /** نام واحد پیشرفت برای UI (بسته به مد سرور) */
    val progressUnit: String get() = MedalManager.progressUnit

    /** موتور واقعی کسب مدال — پورت v3.3.0 از بزرگسال */
    fun evaluate(progress: Int, englishSolved: Int, puzzlesSolved: Int = 0): List<Int> =
        MedalManager.evaluate(progress, englishSolved, puzzlesSolved)

    /** مدال‌های کسب‌شدهٔ محلی (ماندگار در SharedPreferences) */
    val earnedRankOrders: Set<Int> get() = MedalManager.earnedRankOrders

    val isWordsMode: Boolean get() = MedalManager.isWordsMode

    fun medalRes(order: Int): Int = when (order.coerceIn(0, 10)) {
        0 -> R.drawable.online_medal_0      // نشان کوچک درجهٔ ۰ (سرباز — مدال ندارد)
        else -> MedalShelfUi.medalResOf(order)
    }

    fun nameOf(order: Int): String = MedalManager.nameOf(order)

    fun orderOfName(name: String?): Int? = MedalManager.orderOfName(name)

    fun topOrderFor(progress: Int, englishSolved: Int, puzzlesSolved: Int = 0): Int =
        MedalManager.topOrderFor(progress, englishSolved, puzzlesSolved)

    fun topOrderForWords(words: Int): Int = MedalManager.topOrderForWords(words)
}
