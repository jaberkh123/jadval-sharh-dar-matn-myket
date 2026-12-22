package com.aistudio.sharhdarmatn.online

/**
 * ────────────────────────────────────────────────────────────────────────────
 *  منبع واحدِ آدرس سرور «جدول شرح در متن» — کانتینر اختصاصی شرح (rec133)
 * ────────────────────────────────────────────────────────────────────────────
 *  دامنهٔ sharh.golestanjaber.ir → Caddy → کانتینر shahrjadval-sharh:8084
 *  و مسیرهای /api/v1/ws/duel* → کانتینر رقابت (آرنا:8082).
 *  روی Caddy تأیید شده و E2E دوئل از همین مسیر سبز است (rec137).
 *
 *  ⚠ هاردکد IP/دامنه در اپ ممنوع — همهٔ اتصال‌ها فقط از همین آبجکت بخوانند.
 */
object ServerConfig {

    /** شناسهٔ این اپ نزد سرور (چنداپلیکیشنی: shahr | bozorgsal | sharh) */
    const val APP_ID = "sharh"

    /** دامنهٔ اختصاص‌شده به کانتینر شرح (رکورد A در زون golestanjaber.ir) */
    const val HOST = "sharh.golestanjaber.ir"

    /** پایهٔ همهٔ فراخوانی‌های REST (اکانتینگ، سوشال، آمار، ادمین) — روی TLS */
    const val HTTP = "https://sharh.golestanjaber.ir"

    /** مسیر WebSocket رقابت آنلاین ۱v۱ — روی TLS */
    const val WS_DUEL = "wss://sharh.golestanjaber.ir/api/v1/ws/duel"

    /** مسیر WebSocket لابی رقابت (لیست آنلاین‌ها + دعوت) */
    const val WS_DUEL_LOBBY = "wss://sharh.golestanjaber.ir/api/v1/ws/duel_lobby"

    /**
     * میزبان addon عملیات (bozorgsal-ops:8079) — هارت‌بیت نسخه (v3.2.3 پورت v2.23).
     * فقط این میزبان مسیر /api/v1/ops* را دارد؛ کانتینر شرح/آرنا endpoint عملیات ندارد.
     */
    const val OPS_HTTP = "https://vps.golestanjaber.ir"

    /**
     * v3.3.2 — میزبان addon اپ هم‌گروه (بزرگسال) برای فال‌بک پروفایل/آواتار.
     * لابی و مسابقهٔ رقابت روی آرنا «گروه مشترک» است (bozorgsal + sharh)؛ بازیکن‌های
     * بزرگسال در لیست‌های شرح (افراد آنلاین/حریف) دیده می‌شوند ولی در دیتابیس
     * شرح ثبت نیستند و /social/profile روی کانتینر شرح 404 می‌دهد — پروفایل و
     * آواتارشان از همین میزبان خوانده می‌شود (تست سروری: ok=True، رزا ✓).
     */
    const val GROUP_HTTP = "https://vps.golestanjaber.ir"
}
