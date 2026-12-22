package com.aistudio.sharhdarmatn.online

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aistudio.sharhdarmatn.BuildConfig

/**
 * ────────────────────────────────────────────────────────────────────────────
 *  پیام‌های هدفمند پنل (slugهای «msg_*» از /api/v1/remote) — پورت جدول بزرگسال
 * ────────────────────────────────────────────────────────────────────────────
 *  کلیدهای بخش (sections) در اپ شرح:
 *   • general    → شروع اپ / همهٔ کاربران (پیام خوش‌آمد یا آپدیت نسخه)
 *   • home       → صفحهٔ انتخاب جدول
 *   • game       → ورود به صفحهٔ حل جدول
 *   • duel       → ورود به رقابت آنلاین
 *   • online     → همهٔ صفحه‌های رقابت آنلاین
 *   • profile    → پروفایل من/عمومی
 *   • leaderboard→ جدول رده‌بندی
 *   • friends    → دوستان و افراد آنلاین
 *   • messages   → پیام‌های من
 *   • news       → اطلاعیه‌ها
 *   • challenge  → چالش ماهانه
 *
 *  قاعدهٔ تکرار:
 *   • once    → هر دستگاه هر id را یک‌بار در عمرش می‌بیند
 *   • session → یک‌بار در هر اجرای اپ
 *   • always  → در هر ورود به بخش (برای general مثل session عمل می‌کند)
 *
 *  فیلتر نسخه با versionCode اپ (BuildConfig.VERSION_CODE) انجام می‌شود:
 *   vcs یا بازهٔ min_vc..max_vc.
 */
data class SectionMessage(
    val id: String,
    val title: String?,
    val body: String,
    val link: String?,
    val button: String?,
    val sections: List<String>,
    val minVc: Int,
    val maxVc: Int,
    val vcs: List<Int>,
    val repeat: String,
    val priority: Int,
)

object MessagesManager {

    /** پنجرهٔ پیام جاری — null یعنی فعلاً چیزی نیست (AppContent نشان می‌دهد) */
    var active by mutableStateOf<SectionMessage?>(null)
        private set

    /** پیام‌های دریافت‌شده از آخرین پاسخ سرور */
    var messages: List<SectionMessage> = emptyList()
        private set

    private val appVersionCode: Int
        get() = BuildConfig.VERSION_CODE

    /** «دیده‌شده در این اجرا» — برای repeat=session */
    private val sessionShown = mutableSetOf<String>()

    /** ضدتکرار ورود سریع به همان بخش: کلید آخرین رویداد + زمان آن */
    private var lastEventKey: String? = null
    private var lastEventAt = 0L

    /** از RemoteManager بعد از پارس هر پاسخ سرور صدا زده می‌شود */
    fun onMessages(list: List<SectionMessage>) {
        messages = list
        surfaceGeneral()
    }

    private fun matches(msg: SectionMessage, vc: Int): Boolean {
        if (msg.vcs.isNotEmpty()) return vc in msg.vcs
        return vc >= msg.minVc && vc <= msg.maxVc
    }

    private fun repeatAllows(msg: SectionMessage, treatAlwaysAsSession: Boolean = false): Boolean =
        when (msg.repeat) {
            "always" -> if (treatAlwaysAsSession) msg.id !in sessionShown else true
            "session" -> msg.id !in sessionShown
            else -> RemoteManager.shouldShow("segmsg", msg.id)   // once
        }

    /** پیام در انتظار برای فهرست کلیدهای بخش — بالاترین اولویت، تساوی = id بزرگ‌تر */
    private fun pending(keys: List<String>, treatAlwaysAsSession: Boolean = false): SectionMessage? =
        messages.filter { m ->
            m.sections.any { it in keys } && matches(m, appVersionCode) &&
                repeatAllows(m, treatAlwaysAsSession)
        }.maxWithOrNull(compareBy({ it.priority }, { it.id }))

    /** رویداد ورود به بخش — از AppContent / OnlineRoot با هر تغییر صفحه */
    fun onEnterSection(keys: List<String>) {
        if (keys.isEmpty()) return
        val now = System.currentTimeMillis()
        val key = keys.joinToString("|")
        val recentSameEvent = lastEventKey == key && now - lastEventAt < 60_000
        lastEventKey = key
        lastEventAt = now
        if (active != null) return          // پنجرهٔ قبلی هنوز باز است
        if (recentSameEvent) return         // گذر سریع داخل همان بخش دوباره پنجره نمی‌اندازد
        pending(keys)?.let { show(it) }
    }

    /** پیام عمومی (sections=["general"]) — بعد از هر دریافت سرور و ۱۰ ثانیه پس از شروع اپ */
    fun surfaceGeneral() {
        if (active != null) return
        val now = System.currentTimeMillis()
        val recentSameEvent = lastEventKey == "general" && now - lastEventAt < 60_000
        lastEventKey = "general"
        lastEventAt = now
        if (recentSameEvent) return
        pending(listOf("general"), treatAlwaysAsSession = true)?.let { show(it) }
    }

    private fun show(m: SectionMessage) {
        sessionShown.add(m.id)
        active = m
    }

    /** بستن پنجره — طبق قاعدهٔ repeat ثبت می‌شود (always ثبت نمی‌خواهد) */
    fun dismiss() {
        active?.let { if (it.repeat == "once") RemoteManager.markShown("segmsg", it.id) }
        active = null
    }
}
