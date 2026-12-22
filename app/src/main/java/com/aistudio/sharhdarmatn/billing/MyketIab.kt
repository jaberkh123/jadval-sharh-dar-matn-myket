package com.aistudio.sharhdarmatn.billing

import android.app.Activity
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.os.BundleCompat
import com.android.vending.billing.IInAppBillingService
import org.json.JSONObject
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/**
 * ────────────────────────────────────────────────────────────────────────────
 *  v3.5.2 — کلاینت سطح‌پایین خرید درون‌برنامه‌ای مایکت (IAB نسخهٔ ۳)
 * ────────────────────────────────────────────────────────────────────────────
 *
 * مایکت از استاندارد گوگل‌پلی برای پرداخت درون‌برنامه‌ای استفاده می‌کند:
 *  • سرویس AIDL «com.android.vending.billing.IInAppBillingService» با اکشنِ
 *    «ir.mservices.market.InAppBillingService.BIND» روی پکیج «ir.mservices.market».
 *  • مجوز «ir.mservices.market.BILLING» + بلوک <queries> در AndroidManifest
 *    (برای package visibility روی targetSdk ≥ ۳۰).
 *  • امضای رسیدها با کلید RSA عمومیِ برنامه (از پنل توسعه‌دهندگان مایکت) —
 *    راستی‌آزمایی محلی با SHA1withRSA مثل گوگل‌پلی.
 *  • شناسهٔ محصولات همان SKUهای پنل مایکت است (پنج‌تا یازده‌تا + haftad و
 *    SKUهای کاتالوگ) — غیرمصرف‌شدنی‌ها با getPurchases بازیابی می‌شوند.
 *
 * نکات پیاده‌سازی:
 *  • تمام فراخوانی‌های AIDL روی یک executor تک‌نخ اجرا می‌شوند (IPC همگام است
 *    و نباید روی نخ اصلی اجرا شود)؛ جواب‌ها روی نخ اصلی برگردانده می‌شوند.
 *  • جریان خرید با activityResultRegistry اکتیویتی اجرا می‌شود (مثل Poolakey —
 *    بدون onActivityResult دستی در MainActivity).
 *  • اتصال: bindService + isBillingSupported(3) — اگر مایکت نصب نباشد یا نسخهٔ
 *    آن IAB نسخهٔ ۳ را پشتیبانی نکند، connect با پیام واضح شکست می‌خورد.
 */
object MyketIab {

    /** پکیج برنامهٔ مایکت — بررسی نصب بودن + لینک صفحهٔ اپ */
    const val MYKET_PACKAGE = "ir.mservices.market"

    /** اکشن bind سرویس خرید درون‌برنامه‌ای مایکت */
    private const val BIND_ACTION = "ir.mservices.market.InAppBillingService.BIND"

    /** نسخهٔ API خرید درون‌برنامه‌ای (استاندارد v3 گوگل‌پلی) */
    private const val API_VERSION = 3
    private const val TYPE_INAPP = "inapp"

    /**
     * کلید RSA عمومی برنامه از پنل توسعه‌دهندگان مایکت — امضای رسیدها با این
     * کلید به‌صورت محلی راستی‌آزمایی می‌شود.
     */
    const val BASE_64_PUBLIC_KEY =
        "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQCiSvPLvA6ocbKq56P7R5ZUsOzjywSrLXBVluETGLF1ONsbJgDwUQgZXYjMkxmIzLTpHiVD2tspxP6wxy++9ssJJPMhSzZXvGV4qRvLlRSOAqN2a/xI9u6KgN0PNwg+5LfIjXXQ+lRcY5F9tbGVRVlxi7dC2sDFwA+wrTY8WFYgwQIDAQAB"

    /** وضعیت خرید — استاندارد v3: صفر یعنی خریده‌شده */
    enum class PurchaseState { PURCHASED, NOT_PURCHASED }

    /** جزئیات قیمت یک SKU از خود مایکت (مثل «۱۵٬۰۰۰ ریال») */
    data class MyketSku(
        val productId: String,
        val price: String,
        val title: String,
        val description: String
    )

    /** یک خرید — معادلِ PurchaseInfo پولکی (فیلدهای استفاده‌شده در ViewModel) */
    data class MyketPurchase(
        val productId: String,
        val purchaseToken: String,
        val purchaseState: PurchaseState,
        val purchaseTime: Long,
        val signatureVerified: Boolean
    )

    /** نتیجهٔ جریان خرید */
    sealed class PurchaseResult {
        data class Success(val purchase: MyketPurchase) : PurchaseResult()
        data object Canceled : PurchaseResult()
        data class Failed(val message: String) : PurchaseResult()
    }

    /** شنوندهٔ اتصال — مثل رفتار connect پولکی */
    class ConnectCallbacks(
        val onConnected: () -> Unit,
        val onFailed: (String) -> Unit,
        val onDisconnected: () -> Unit
    )

    private val mainHandler = Handler(Looper.getMainLooper())

    /** اجرای یک بلوک روی نخ اصلی (همهٔ callbackها به کالر برگردانده می‌شوند) */
    private fun main(block: () -> Unit) {
        mainHandler.post(block)
    }

    private val executor = Executors.newSingleThreadExecutor()

    @Volatile
    private var service: IInAppBillingService? = null
    @Volatile
    private var appContext: Context? = null
    private var bound = false

    private val pendingConnects = CopyOnWriteArrayList<ConnectCallbacks>()
    private val persistentDisconnected = CopyOnWriteArrayList<() -> Unit>()

    private val serviceConn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val s = IInAppBillingService.Stub.asInterface(binder)
            if (s == null) {
                failPendingConnects("اتصال به سرویس پرداخت مایکت برقرار نشد")
                return
            }
            // مطابق startSetup کلاسیک: بعد از اتصال، پشتیبانی IAB v3 چک می‌شود
            executor.execute {
                try {
                    val pkg = appContext?.packageName ?: ""
                    val supported = s.isBillingSupported(API_VERSION, pkg, TYPE_INAPP)
                    if (supported == 0) {
                        service = s
                        fireConnected()
                    } else {
                        failPendingConnects("نسخهٔ مایکت نصب‌شده از خرید درون‌برنامه‌ای پشتیبانی نمی‌کند")
                    }
                } catch (e: Exception) {
                    failPendingConnects("بررسی پشتیبانی پرداخت ناموفق بود: ${e.message ?: ""}")
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            fireDisconnected()
        }
    }

    /** آیا مایکت روی دستگاه نصب است؟ */
    fun isMyketInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(MYKET_PACKAGE, 0)
        true
    } catch (e: Exception) {
        false
    }

    /**
     * اتصال به سرویس پرداخت مایکت. اگر قبلاً متصل شده بلافاصله onConnected
     * می‌آید؛ در نبودِ مایکت/پشتیبانی IAB، onFailed با پیام واضح صدا زده می‌شود.
     */
    fun connect(context: Context, callbacks: ConnectCallbacks) {
        val app = context.applicationContext
        if (service != null) {
            callbacks.onConnected()
            return
        }
        pendingConnects.add(callbacks)
        if (persistentDisconnected.size > 32) persistentDisconnected.clear()
        persistentDisconnected.add(callbacks.onDisconnected)
        if (bound) return // اتصال در جریان است — منتظر onServiceConnected
        appContext = app
        val intent = Intent(BIND_ACTION).setPackage(MYKET_PACKAGE)
        val resolved = try {
            app.packageManager.resolveService(intent, 0) != null
        } catch (e: Exception) {
            false
        }
        if (!resolved) {
            bound = false
            failPendingConnects("مایکت روی دستگاه نصب نیست؛ برای خرید ابتدا مایکت را نصب کنید")
            return
        }
        bound = true
        val boundOk = try {
            app.bindService(intent, serviceConn, Context.BIND_AUTO_CREATE)
        } catch (e: Exception) {
            false
        }
        if (!boundOk) {
            bound = false
            failPendingConnects("اتصال به سرویس پرداخت مایکت برقرار نشد")
        }
    }

    /** قطع اتصال — در onDestroy اکتیویتی صدا زده شود */
    fun disconnect() {
        try {
            if (bound) appContext?.unbindService(serviceConn)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        bound = false
        service = null
        appContext = null
        pendingConnects.clear()
        persistentDisconnected.clear()
    }

    /** قیمت‌های نمایشی SKUها از خود مایکت */
    fun getSkuDetails(
        productIds: List<String>,
        onResult: (List<MyketSku>) -> Unit,
        onFailed: (String) -> Unit
    ) {
        val s = service
        val pkg = appContext?.packageName
        if (s == null || pkg == null) {
            main { onFailed("اتصال به پرداخت مایکت برقرار نیست") }
            return
        }
        executor.execute {
            try {
                val query = Bundle().apply {
                    putStringArrayList("ITEM_ID_LIST", ArrayList(productIds))
                }
                val bundle = s.getSkuDetails(API_VERSION, pkg, TYPE_INAPP, query)
                val code = bundle.getInt("RESPONSE_CODE")
                if (code != 0) throw IllegalStateException("پاسخ مایکت ناموفق بود (کد $code)")
                val details = bundle.getStringArrayList("DETAILS_LIST") ?: ArrayList()
                main { onResult(details.mapNotNull { parseSku(it) }) }
            } catch (e: Exception) {
                main { onFailed(e.message ?: "دریافت قیمت‌ها ناموفق بود") }
            }
        }
    }

    /**
     * بازیابی همهٔ خریدهای باز کاربر (consume‌نشده) — با دنبالهٔ continuation
     * تا فهرست کامل شود. رسیدهای مصرف‌شده در فهرست نمی‌آیند.
     */
    fun getPurchases(
        onResult: (List<MyketPurchase>) -> Unit,
        onFailed: (String) -> Unit
    ) {
        val s = service
        val pkg = appContext?.packageName
        if (s == null || pkg == null) {
            main { onFailed("اتصال به پرداخت مایکت برقرار نیست") }
            return
        }
        executor.execute {
            try {
                val out = mutableListOf<MyketPurchase>()
                var continuation: String? = null
                do {
                    val bundle = s.getPurchases(API_VERSION, pkg, TYPE_INAPP, continuation)
                    val code = bundle.getInt("RESPONSE_CODE")
                    if (code != 0) throw IllegalStateException("پاسخ مایکت ناموفق بود (کد $code)")
                    val dataList = bundle.getStringArrayList("INAPP_PURCHASE_DATA_LIST")
                        ?: ArrayList()
                    val sigList = bundle.getStringArrayList("INAPP_DATA_SIGNATURE_LIST")
                        ?: ArrayList()
                    dataList.forEachIndexed { i, json ->
                        out += parsePurchase(json, sigList.getOrNull(i) ?: "")
                    }
                    continuation = bundle.getString("INAPP_CONTINUATION_TOKEN")
                } while (!continuation.isNullOrBlank())
                main { onResult(out) }
            } catch (e: Exception) {
                main { onFailed(e.message ?: "بازیابی خریدها ناموفق بود") }
            }
        }
    }

    /**
     * شروع جریان خرید: دیالوگ پرداخت مایکت باز می‌شود. نتیجهٔ نهایی با
     * [PurchaseResult] روی نخ اصلی برمی‌گردد.
     */
    fun launchPurchaseFlow(
        activity: ComponentActivity,
        sku: String,
        payload: String,
        onFlowBegan: () -> Unit = {},
        onResult: (PurchaseResult) -> Unit
    ) {
        val s = service
        val pkg = appContext?.packageName
        if (s == null || pkg == null) {
            onResult(PurchaseResult.Failed("اتصال به پرداخت مایکت برقرار نیست"))
            return
        }
        executor.execute {
            try {
                val bundle = s.getBuyIntent(API_VERSION, pkg, sku, TYPE_INAPP, payload)
                val code = bundle.getInt("RESPONSE_CODE")
                // ITEM_ALREADY_OWNED — محصول از قبل خریده شده
                if (code == 7) {
                    main { onResult(PurchaseResult.Failed("این محصول قبلاً خریده شده است")) }
                    return@execute
                }
                val pi: PendingIntent? = if (code == 0)
                    BundleCompat.getParcelable(bundle, "BUY_INTENT", PendingIntent::class.java)
                else null
                if (code != 0 || pi == null) {
                    main { onResult(PurchaseResult.Failed("شروع خرید ناموفق بود (کد $code)")) }
                    return@execute
                }
                main {
                    onFlowBegan()
                    val launcher = activity.activityResultRegistry.register(
                        "sharh-myket-purchase-${System.nanoTime()}",
                        ActivityResultContracts.StartIntentSenderForResult()
                    ) { result -> handleActivityResult(result, sku, onResult) }
                    launcher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                }
            } catch (e: Exception) {
                main { onResult(PurchaseResult.Failed(e.message ?: "شروع خرید ناموفق بود")) }
            }
        }
    }

    /** مصرف‌کردن رسید (برای محصولات مصرف‌شدنی مثل سکه) */
    fun consume(
        purchaseToken: String,
        onSucceed: () -> Unit,
        onFailed: (String) -> Unit
    ) {
        val s = service
        val pkg = appContext?.packageName
        if (s == null || pkg == null) {
            main { onFailed("اتصال به پرداخت مایکت برقرار نیست") }
            return
        }
        executor.execute {
            try {
                val code = s.consumePurchase(API_VERSION, pkg, purchaseToken)
                if (code != 0) throw IllegalStateException("مصرف رسید ناموفق بود (کد $code)")
                main { onSucceed() }
            } catch (e: Exception) {
                main { onFailed(e.message ?: "مصرف رسید ناموفق بود") }
            }
        }
    }

    // ───────────────────────── داخلی ─────────────────────────

    private fun fireConnected() {
        val snapshot = pendingConnects.toList()
        pendingConnects.clear()
        snapshot.forEach { main { it.onConnected() } }
    }

    private fun fireDisconnected() {
        persistentDisconnected.forEach { main { it() } }
    }

    private fun failPendingConnects(message: String) {
        val snapshot = pendingConnects.toList()
        pendingConnects.clear()
        snapshot.forEach { main { it.onFailed(message) } }
    }

    private fun handleActivityResult(
        result: androidx.activity.result.ActivityResult,
        sku: String,
        onResult: (PurchaseResult) -> Unit
    ) {
        val data = result.data
        if (result.resultCode != Activity.RESULT_OK) {
            onResult(PurchaseResult.Canceled)
            return
        }
        val response = data?.getIntExtra("RESPONSE_CODE", 0) ?: 0
        if (response != 0) {
            onResult(PurchaseResult.Failed("پرداخت ناموفق بود (کد $response)"))
            return
        }
        val json = data?.getStringExtra("INAPP_PURCHASE_DATA")
        if (json.isNullOrBlank()) {
            onResult(PurchaseResult.Failed("پاسخ پرداخت ناقص بود"))
            return
        }
        val signature = data.getStringArrayListExtra("INAPP_DATA_SIGNATURE_LIST")?.firstOrNull()
            ?: data.getStringExtra("INAPP_DATA_SIGNATURE")
            ?: ""
        val purchase = parsePurchase(json, signature)
        if (purchase.productId != sku) {
            onResult(PurchaseResult.Failed("محصول برگشتی با درخواست مطابقت ندارد"))
            return
        }
        if (!purchase.signatureVerified) {
            onResult(PurchaseResult.Failed("امضای رسید معتبر نیست"))
            return
        }
        onResult(PurchaseResult.Success(purchase))
    }

    private fun parseSku(json: String): MyketSku? = try {
        val o = JSONObject(json)
        MyketSku(
            productId = o.optString("productId"),
            price = o.optString("price"),
            title = o.optString("title"),
            description = o.optString("description")
        )
    } catch (e: Exception) {
        null
    }

    private fun parsePurchase(json: String, signature: String): MyketPurchase {
        val o = JSONObject(json)
        val state = if (o.optInt("purchaseState", 1) == 0) PurchaseState.PURCHASED
        else PurchaseState.NOT_PURCHASED
        val verified = signature.isNotBlank() &&
            verifySignedData(BASE_64_PUBLIC_KEY, json, signature)
        return MyketPurchase(
            productId = o.optString("productId"),
            purchaseToken = o.optString("purchaseToken"),
            purchaseState = state,
            purchaseTime = o.optLong("purchaseTime", 0),
            signatureVerified = verified
        )
    }

    /**
     * راستی‌آزمایی امضا — استاندارد گوگل‌پلی v3: SHA1withRSA روی متن رسید
     * با کلید RSA عمومیِ پنل.
     */
    private fun verifySignedData(publicKeyBase64: String, signedData: String, signatureBase64: String): Boolean {
        return try {
            val keySpec = X509EncodedKeySpec(Base64.decode(publicKeyBase64, Base64.DEFAULT))
            val publicKey = KeyFactory.getInstance("RSA").generatePublic(keySpec)
            val sig = Signature.getInstance("SHA1withRSA")
            sig.initVerify(publicKey)
            sig.update(signedData.toByteArray(Charsets.UTF_8))
            sig.verify(Base64.decode(signatureBase64, Base64.DEFAULT))
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
}
