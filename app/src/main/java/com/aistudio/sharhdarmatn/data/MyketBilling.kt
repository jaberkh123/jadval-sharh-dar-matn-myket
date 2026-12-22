package com.aistudio.sharhdarmatn.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import com.aistudio.sharhdarmatn.billing.MyketIab

/**
 * پرداخت درون‌برنامه‌ای مایکت (v3.5.2) — لایهٔ پوشش دور کلاینت IAB نسخهٔ ۳ مایکت
 * ([MyketIab] — استاندارد گوگل‌پلی روی سرویس ir.mservices.market).
 *
 * معماری: اپ ← برنامهٔ مایکت (IPC/AIDL) ← سرور مایکت. تعریف محصولات در «پنل
 * توسعه‌دهندگان مایکت» انجام می‌شود و شناسه‌ها باید با [puzzleBatches] و
 * [UNLOCK_ALL_PRODUCT_ID] یکی باشند (شناسه‌ها همان SKUهای پنل بازار هستند).
 *
 * مدل فروش (v2.9.8): ۸ جدولِ «رایگانِ شانسی» (انتخابِ قفل‌شده با seed از بینِ
 * همهٔ ۸۵ جدول — [FREE_PUZZLE_IDS]) + ۷ جدولِ رایگانِ بالای صفحهٔ انتخاب جدول
 * ([TOP_FREE_PUZZLE_IDS] — دستهٔ آخرِ سابق، بدونِ دسته)؛ بقیهٔ ۷۰ جدول «ده‌تا
 * ده‌تا» در ۷ دستهٔ رندوم فروخته می‌شوند — `five`، `six`، `seven`، `eight`،
 * `nine`، `ten`، `eleven` (هر کدام ۱۵٬۰۰۰ تومان در پنل). محصول `haftad`
 * (۸۰٬۰۰۰ تومان) همهٔ دسته‌ها را باز می‌کند. همه غیرمصرف‌شدنی‌اند (consume
 * نمی‌شوند) تا در نصب دوباره با getPurchases بازیابی شوند.
 *
 * نکتهٔ مهاجرت (v2.9.8): آیدی‌های قدیمیِ 10_aval/dovom/sevom/four و چیدمان‌های
 * v2.9.6 و v2.9.7 دیگر معتبر نیستند؛ خریدِ قبلیِ آن‌ها در چیدمانِ جدید دسته‌ای
 * را باز نمی‌کند (خریدِ haftad همچنان همه را باز می‌کند).
 *
 * ⭐ کلید RSA عمومی از پنل توسعه‌دهندگان مایکت: [MyketIab.BASE_64_PUBLIC_KEY]
 * — امضای رسیدها به‌صورت محلی بررسی می‌شود (SHA1withRSA، استاندارد گوگل‌پلی).
 */
object MyketBilling {

    /** کلید RSA عمومی برنامه از پنل توسعه‌دهندگان مایکت */
    const val MYKET_RSA_PUBLIC_KEY = MyketIab.BASE_64_PUBLIC_KEY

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
     * ۷ دسته. آیدی‌های مایکت: five تا eleven (هر کدام ۱۵٬۰۰۰ تومان).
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

    /** دسته‌های بازی — ۷ دستهٔ رندومِ ده‌تایی با آیدی‌های مایکت (v2.9.8) */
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

    /** وضعیت اتصال — معادلِ ConnectionState پولکی */
    enum class ConnectionState { Connected, FailedToConnect, Disconnected }

    /**
     * آیا مایکت روی دستگاه نصب است؟ اگر نبود، صفحهٔ فروشگاه حالت «مایکت در
     * دسترس نیست» را نشان می‌دهد و کاری به سرویس پرداخت ندارد.
     */
    fun isMyketInstalled(context: Context): Boolean = MyketIab.isMyketInstalled(context)

    /**
     * اتصال به سرویس پرداخت مایکت. اگر قبلاً متصل شده، بلافاصله جواب می‌دهد.
     * نتیجهٔ نهایی با [ConnectionState] برگردانده می‌شود.
     */
    fun connect(context: Context, onResult: (ConnectionState) -> Unit) {
        MyketIab.connect(
            context,
            MyketIab.ConnectCallbacks(
                onConnected = { onResult(ConnectionState.Connected) },
                onFailed = { onResult(ConnectionState.FailedToConnect) },
                onDisconnected = { onResult(ConnectionState.Disconnected) }
            )
        )
    }

    /** قطع اتصال — در onDestroy اکتیویتی صدا زده شود */
    fun disconnect() {
        MyketIab.disconnect()
    }

    /**
     * شروع جریان خرید: صفحهٔ پرداخت مایکت باز می‌شود.
     * onSuccess فقط وضعیت موفق را می‌دهد؛ بررسی نهایی state در ViewModel انجام می‌شود.
     */
    fun purchase(
        activity: ComponentActivity,
        productId: String,
        onSuccess: (MyketIab.MyketPurchase) -> Unit,
        onCanceled: () -> Unit,
        onFailed: (Throwable) -> Unit,
        onFlowBegan: () -> Unit = {},
        onFlowFailed: (Throwable) -> Unit = {}
    ) {
        MyketIab.launchPurchaseFlow(
            activity = activity,
            sku = productId,
            payload = "sharh-dm-${System.currentTimeMillis()}",
            onFlowBegan = onFlowBegan,
            onResult = { result ->
                when (result) {
                    is MyketIab.PurchaseResult.Success -> onSuccess(result.purchase)
                    is MyketIab.PurchaseResult.Canceled -> onCanceled()
                    is MyketIab.PurchaseResult.Failed -> onFailed(IllegalStateException(result.message))
                }
            }
        )
    }

    /**
     * مصرف‌کردن محصول مصرف‌شدنی — بعد از شارژ سکه صدا زده می‌شود تا رسید
     * از فهرست خریدهای باز کاربر پاک شود و دوباره قابل استفاده نباشد.
     */
    fun consume(purchaseToken: String, onSucceed: () -> Unit, onFailed: (Throwable) -> Unit) {
        MyketIab.consume(
            purchaseToken = purchaseToken,
            onSucceed = onSucceed,
            onFailed = { onFailed(IllegalStateException(it)) }
        )
    }

    /**
     * بازیابی خریدهای باز (consume‌نشده) کاربر — هنگام شروع اپ و دکمهٔ «بازیابی».
     * رسیدهای مصرف‌شده در این فهرست نمی‌آیند.
     */
    fun queryPurchases(
        onResult: (List<MyketIab.MyketPurchase>) -> Unit,
        onFailed: (Throwable) -> Unit
    ) {
        MyketIab.getPurchases(
            onResult = onResult,
            onFailed = { onFailed(IllegalStateException(it)) }
        )
    }

    /** قیمت‌های نمایشی محصولات از خودِ مایکت (مثل «۱۵٬۰۰۰ ریال») */
    fun querySkuPrices(
        productIds: List<String>,
        onResult: (Map<String, String>) -> Unit,
        onFailed: (Throwable) -> Unit
    ) {
        MyketIab.getSkuDetails(
            productIds = productIds,
            onResult = { skus -> onResult(skus.associate { it.productId to it.price }) },
            onFailed = { onFailed(IllegalStateException(it)) }
        )
    }

    /** باز کردن صفحهٔ برنامهٔ مایکت (برای دکمهٔ «نصب مایکت») */
    fun openMyketPage(context: Context, packageName: String) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("myket://application?id=$packageName")
            setPackage(MyketIab.MYKET_PACKAGE)
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            try {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://myket.ir/app/$packageName"))
                )
            } catch (ex: Exception) {
                ex.printStackTrace()
            }
        }
    }
}
