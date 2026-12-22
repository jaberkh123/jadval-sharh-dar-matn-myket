package com.aistudio.sharhdarmatn.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import ir.cafebazaar.poolakey.Connection
import ir.cafebazaar.poolakey.ConnectionState
import ir.cafebazaar.poolakey.Payment
import ir.cafebazaar.poolakey.config.PaymentConfiguration
import ir.cafebazaar.poolakey.config.SecurityCheck
import ir.cafebazaar.poolakey.entity.PurchaseInfo
import ir.cafebazaar.poolakey.request.PurchaseRequest

/**
 * پرداخت درون‌برنامه‌ای بازار (v2.9) — لایهٔ پوشش دور کتابخانهٔ پولکی 2.3.0.
 *
 * معماری: اپ ← برنامهٔ بازار (IPC) ← سرور بازار. تعریف محصولات در «پنل پرداخت بازار»
 * انجام می‌شود و شناسه‌ها باید با [puzzleBatches] و [UNLOCK_ALL_PRODUCT_ID] یکی باشند.
 *
 * مدل فروش (v2.9.8): ۸ جدولِ «رایگانِ شانسی» (انتخابِ قفل‌شده با seed از بینِ
 * همهٔ ۸۵ جدول — [FREE_PUZZLE_IDS]) + ۷ جدولِ رایگانِ بالای صفحهٔ انتخاب جدول
 * ([TOP_FREE_PUZZLE_IDS] — دستهٔ آخرِ سابق، بدونِ دسته)؛ بقیهٔ ۷۰ جدول «ده‌تا
 * ده‌تا» در ۷ دستهٔ رندوم فروخته می‌شوند — `five`، `six`، `seven`، `eight`،
 * `nine`، `ten`، `eleven` (هر کدام ۱۵٬۰۰۰ تومان در پنل). محصول `haftad`
 * (۸۰٬۰۰۰ تومان) همهٔ دسته‌ها را باز می‌کند. همه غیرمصرف‌شدنی‌اند (consume
 * نمی‌شوند) تا در نصب دوباره با queryPurchases بازیابی شوند.
 *
 * نکتهٔ مهاجرت (v2.9.8): آیدی‌های قدیمیِ 10_aval/dovom/sevom/four و چیدمان‌های
 * v2.9.6 و v2.9.7 دیگر معتبر نیستند؛ خریدِ قبلیِ آن‌ها در چیدمانِ جدید دسته‌ای
 * را باز نمی‌کند (خریدِ haftad همچنان همه را باز می‌کند).
 *
 * ⭐ پرشده از پنل: [BAZAAR_RSA_PUBLIC_KEY] — پیشخان بازار → پرداخت درون‌برنامه‌ای → کلید RSA
 *
 * نکتهٔ امنیتی: با پر بودن کلید RSA، امضای رسیدها به‌صورت محلی بررسی می‌شود
 * (SecurityCheck.Enable)؛ اعتبارسنجی قطعی سمت سرور (REST بازار) در نسخه‌های بعدی.
 */
object BazaarBilling {

    // کلید RSA عمومی برنامه از پیشخان بازار (امضای محلی رسیدها با این کلید بررسی می‌شود)
    const val BAZAAR_RSA_PUBLIC_KEY =
        "MIHNMA0GCSqGSIb3DQEBAQUAA4G7ADCBtwKBrwDO/tM+V8uyMWT+XORMjGsMwjTdPkMn/Wr6LomakT5zPxJWhGFkl0guHsUiXbHa3iQv72kq14gjSFD5l/qvsDY7BYN7y1La5+vaRultvDEPp+2n6Xhb9eHZ8E8yRbGi33HKW2GJJxxZFKlu7C3T0E9SyjYy01PIg3+sh85px43o+eYWqqpU6QrBJzFzpoyfkrW/OwrB6dvmDh5mcSUR3/4RLxaRx+UvdwvDCF21oe0CAwEAAQ=="

    /** پکیج برنامهٔ بازار برای بررسی نصب بودن و لینک خرید */
    private const val BAZAAR_PACKAGE = "com.farsitel.bazaar"

    /** محصول «باز کردن همهٔ دسته‌ها» (۸۰٬۰۰۰ تومان در پنل) — غیرمصرف‌شدنی */
    const val UNLOCK_ALL_PRODUCT_ID = "haftad"

    /**
     * v2.9.7: شناسه‌های ۸ جدولِ رایگان — انتخابِ «کاملاً شانسی» اما قفل‌شده با
     * seed=20261206 از بینِ همهٔ ۸۵ جدول؛ بینِ بیلدها پایدار می‌ماند.
     */
    val FREE_PUZZLE_IDS: Set<String> = setOf(
        "kianian",
        "abedi",
        "magellan",
        "hatami",
        "musk",
        "shadmehr",
        "ferdosipour",
        "hawking"
    )

    /**
     * v2.9.8: شناسه‌های ۷ جدولِ رایگانِ بالای صفحهٔ انتخاب جدول — همان دستهٔ
     * هشتمِ سابق (twelve) که حالا بدونِ دسته و همیشه باز نمایش داده می‌شود.
     */
    val TOP_FREE_PUZZLE_IDS: Set<String> = setOf(
        "pasteur",
        "billgates",
        "jobs",
        "hitchcock",
        "archimedes",
        "zuckerberg"
    )

    /**
     * چیدمانِ رندومِ ثابتِ دسته‌ها (v2.9.8) — ۷۰ جدولِ غیرِرایگان «ده‌تا ده‌تا» در
     * ۷ دسته. آیدی‌های بازار: five تا eleven (هر کدام ۱۵٬۰۰۰ تومان).
     */
    private val BATCH_FIVE_IDS = listOf(
        "chavoshi",
        "fardin",
        "spielberg",
        "armstrong",
        "fleming",
        "mozart",
        "einstein",
        "oprah",
        "ford",
        "pashaei"
    )

    private val BATCH_SIX_IDS = listOf(
        "kopernik",
        "mehrjui",
        "brando",
        "aristotle",
        "curie",
        "homer",
        "davinci",
        "panahi",
        "rezazadeh",
        "kalhor"
    )

    private val BATCH_SEVEN_IDS = listOf(
        "banietemad",
        "lennon",
        "tesla",
        "nolan",
        "shajarian",
        "mmakhmalbaf",
        "beckham",
        "beyonce",
        "shahnaz",
        "goethe"
    )

    private val BATCH_EIGHT_IDS = listOf(
        "mccartney",
        "kepler",
        "behdad",
        "tarantino",
        "samira",
        "kiarostami",
        "hugo",
        "jackiechan",
        "homayoun",
        "darwin"
    )

    private val BATCH_NINE_IDS = listOf(
        "galileo",
        "mirzakhani",
        "isaacnewton",
        "kimiai",
        "hitler",
        "taylorswift",
        "lavoisier",
        "jackson",
        "mrbeast",
        "entezami"
    )

    private val BATCH_TEN_IDS = listOf(
        "madonna",
        "shakespeare",
        "tolstoy",
        "javan",
        "modiri",
        "bobdylan",
        "newton",
        "vossoughi",
        "nazeri",
        "elvis"
    )

    private val BATCH_ELEVEN_IDS = listOf(
        "alidoosti",
        "parvin",
        "mandela",
        "eltonjohn",
        "motamedarya",
        "columbus",
        "farhadi",
        "hosseini",
        "michelangelo",
        "majidi"
    )

    /** یک دسته از جدول‌های بازی — فهرستِ شناسه‌ها (چیدمانِ رندومِ ثابت) */
    data class PuzzleBatch(
        val number: Int,
        val title: String,
        val puzzleIds: List<String>,
        val productId: String
    ) {
        val size: Int get() = puzzleIds.size
    }

    /** دسته‌های بازی — ۷ دستهٔ رندومِ ده‌تایی با آیدی‌های بازار (v2.9.8) */
    val puzzleBatches: List<PuzzleBatch> = listOf(
        PuzzleBatch(1, "دستهٔ اول", BATCH_FIVE_IDS, "five"),
        PuzzleBatch(2, "دستهٔ دوم", BATCH_SIX_IDS, "six"),
        PuzzleBatch(3, "دستهٔ سوم", BATCH_SEVEN_IDS, "seven"),
        PuzzleBatch(4, "دستهٔ چهارم", BATCH_EIGHT_IDS, "eight"),
        PuzzleBatch(5, "دستهٔ پنجم", BATCH_NINE_IDS, "nine"),
        PuzzleBatch(6, "دستهٔ ششم", BATCH_TEN_IDS, "ten"),
        PuzzleBatch(7, "دستهٔ هفتم", BATCH_ELEVEN_IDS, "eleven")
    )

    /** همهٔ شناسه‌های محصول فعال (برای دریافت قیمت و بازیابی خرید) */
    val allProductIds: List<String> =
        puzzleBatches.mapNotNull { it.productId } + UNLOCK_ALL_PRODUCT_ID

    private var payment: Payment? = null
    private var connection: Connection? = null

    /**
     * آیا بازار روی دستگاه نصب است؟ اگر نبود، صفحهٔ فروشگاه حالت «بازار در دسترس نیست»
     * را نشان می‌دهد و کاری به سرویس پرداخت ندارد.
     */
    fun isBazaarInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(BAZAAR_PACKAGE, 0)
        true
    } catch (e: Exception) {
        false
    }

    /** ساخت (یک‌بار) شیء Payment با Application Context */
    fun ensurePayment(context: Context): Payment {
        payment?.let { return it }
        val securityCheck = if (BAZAAR_RSA_PUBLIC_KEY.isNotBlank()) {
            SecurityCheck.Enable(rsaPublicKey = BAZAAR_RSA_PUBLIC_KEY)
        } else {
            SecurityCheck.Disable
        }
        val config = PaymentConfiguration(localSecurityCheck = securityCheck)
        val created = Payment(context.applicationContext, config)
        payment = created
        return created
    }

    /**
     * اتصال به سرویس پرداخت بازار. اگر قبلاً متصل شده، بلافاصله جواب می‌دهد.
     * نتیجهٔ نهایی با ConnectionState برگردانده می‌شود.
     */
    fun connect(context: Context, onResult: (ConnectionState) -> Unit) {
        if (connection?.getState() == ConnectionState.Connected) {
            onResult(ConnectionState.Connected)
            return
        }
        disconnect()
        val p = ensurePayment(context)
        connection = p.connect {
            connectionSucceed { onResult(ConnectionState.Connected) }
            connectionFailed { onResult(ConnectionState.FailedToConnect) }
            disconnected { onResult(ConnectionState.Disconnected) }
        }
    }

    /** قطع اتصال — در onDestroy اکتیویتی صدا زده شود */
    fun disconnect() {
        try {
            connection?.disconnect()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        connection = null
    }

    /**
     * شروع جریان خرید: صفحهٔ پرداخت بازار باز می‌شود.
     * purchaseSucceed فقط وضعیت موفق را می‌دهد؛ بررسی نهایی state در ViewModel انجام می‌شود.
     */
    fun purchase(
        activity: ComponentActivity,
        productId: String,
        onSuccess: (PurchaseInfo) -> Unit,
        onCanceled: () -> Unit,
        onFailed: (Throwable) -> Unit,
        onFlowBegan: () -> Unit = {},
        onFlowFailed: (Throwable) -> Unit = {}
    ) {
        val p = ensurePayment(activity)
        val request = PurchaseRequest(
            productId = productId,
            payload = "sharh-dm-${System.currentTimeMillis()}"
        )
        p.purchaseProduct(registry = activity.activityResultRegistry, request = request) {
            purchaseFlowBegan { onFlowBegan() }
            failedToBeginFlow { throwable -> onFlowFailed(throwable) }
            purchaseSucceed { purchaseInfo -> onSuccess(purchaseInfo) }
            purchaseCanceled { onCanceled() }
            purchaseFailed { throwable -> onFailed(throwable) }
        }
    }

    /**
     * مصرف‌کردن محصول مصرف‌شدنی — بعد از شارژ سکه صدا زده می‌شود تا رسید
     * از فهرست خریدهای باز کاربر پاک شود و دوباره قابل استفاده نباشد.
     */
    fun consume(purchaseToken: String, onSucceed: () -> Unit, onFailed: (Throwable) -> Unit) {
        val p = payment ?: run { onFailed(IllegalStateException("Payment not initialized")); return }
        p.consumeProduct(purchaseToken = purchaseToken) {
            consumeSucceed { onSucceed() }
            consumeFailed { throwable -> onFailed(throwable) }
        }
    }

    /**
     * بازیابی خریدهای باز (consume‌نشده) کاربر — هنگام شروع اپ و دکمهٔ «بازیابی».
     * رسیدهای مصرف‌شده در این فهرست نمی‌آیند.
     */
    fun queryPurchases(
        onResult: (List<PurchaseInfo>) -> Unit,
        onFailed: (Throwable) -> Unit
    ) {
        val p = payment ?: run { onFailed(IllegalStateException("Payment not initialized")); return }
        p.getPurchasedProducts {
            querySucceed { purchases -> onResult(purchases) }
            queryFailed { throwable -> onFailed(throwable) }
        }
    }

    /** قیمت‌های نمایشی محصولات از خودِ بازار (مثل «۱٬۰۰۰ تومان») */
    fun querySkuPrices(
        productIds: List<String>,
        onResult: (Map<String, String>) -> Unit,
        onFailed: (Throwable) -> Unit
    ) {
        val p = payment ?: run { onFailed(IllegalStateException("Payment not initialized")); return }
        p.getInAppSkuDetails(skuIds = productIds) {
            getSkuDetailsSucceed { details ->
                onResult(details.associate { it.sku to it.price })
            }
            getSkuDetailsFailed { throwable -> onFailed(throwable) }
        }
    }

    /** باز کردن صفحهٔ برنامهٔ بازار (برای دکمهٔ «نصب بازار») */
    fun openBazaarPage(context: Context, packageName: String) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("bazaar://details?id=$packageName")
            setPackage(BAZAAR_PACKAGE)
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            try {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://cafebazaar.ir/app/$packageName"))
                )
            } catch (ex: Exception) {
                ex.printStackTrace()
            }
        }
    }
}
