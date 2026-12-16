package com.aistudio.sharhdarmatn.billing

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultRegistry
import com.aistudio.sharhdarmatn.data.RemoteCatalog
import ir.cafebazaar.poolakey.Connection
import ir.cafebazaar.poolakey.Payment
import ir.cafebazaar.poolakey.config.PaymentConfiguration
import ir.cafebazaar.poolakey.config.SecurityCheck
import ir.cafebazaar.poolakey.request.PurchaseRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * v2.7 — پرداخت درون‌برنامه‌ای کافه‌بازار با SDK رسمیِ «Poolakey» (2.3.0 از JitPack).
 *
 * نقش: باز کردن قفلِ جدول‌های پولی که SKU آن‌ها در کاتالوگِ پنل تعریف شده.
 *  • purchase: با activityResultRegistry اکتیویتی اجرا می‌شود (از Poolakey 2.0 به بعد
 *    نیازی به onActivityResult دستی نیست) — دیالوگِ پرداخت را خودِ اپِ کافه‌بازار باز می‌کند.
 *  • restore: getPurchasedProducts برای «بازیابی خریدها» بعد از نصبِ دوباره.
 *  • کلید RSA (اگر در پنل تنظیم شده باشد) امضای خرید را راستی‌آزمایی می‌کند؛ اگر خالی
 *    باشد SecurityCheck.Disable استفاده می‌شود (تعریفِ رسمیِ Poolakey).
 *
 * SKUهای بازار: فقط حروف کوچک لاتین، رقم، «_» و «.» — در پیشخوان بازار ساخته می‌شوند.
 */
object BazaarBilling {

    sealed class ConnectionState {
        data object Idle : ConnectionState()
        data object Connecting : ConnectionState()
        data object Connected : ConnectionState()
        data class Failed(val message: String) : ConnectionState()
    }

    sealed class BillingResult {
        data class Success(val productId: String, val purchaseToken: String) : BillingResult()
        data object Canceled : BillingResult()
        data class Failed(val message: String) : BillingResult()
    }

    private var payment: Payment? = null
    private var connection: Connection? = null
    private var configuredRsaKey: String? = null

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    /**
     * ساخت/تازه‌سازی Payment — کلید RSA از کاتالوگ می‌آید؛ اگر در پنل عوض شود،
     * Payment با کلید جدید از نو ساخته می‌شود.
     */
    fun ensureConfigured(context: Context, rsaKey: String) {
        val cleanKey = rsaKey.trim()
        if (payment != null && configuredRsaKey == cleanKey) return
        connection?.disconnect()
        connection = null
        val securityCheck = if (cleanKey.isNotEmpty()) SecurityCheck.Enable(cleanKey) else SecurityCheck.Disable
        payment = Payment(context.applicationContext, PaymentConfiguration(securityCheck))
        configuredRsaKey = cleanKey
        _connectionState.value = ConnectionState.Idle
    }

    private fun connect(
        onReady: () -> Unit,
        onFailed: (String) -> Unit
    ) {
        val p = payment
        if (p == null) {
            onFailed("پرداخت هنوز راه‌اندازی نشده است")
            return
        }
        if (_connectionState.value == ConnectionState.Connected) {
            onReady()
            return
        }
        if (_connectionState.value == ConnectionState.Connecting) {
            onFailed("در حال اتصال به کافه‌بازار... چند لحظه بعد دوباره امتحان کنید")
            return
        }
        _connectionState.value = ConnectionState.Connecting
        connection = p.connect {
            connectionSucceed {
                _connectionState.value = ConnectionState.Connected
                onReady()
            }
            connectionFailed { throwable ->
                // بدون import مستقیمِ کلاس‌های استثنا — با نام کلاس تشخیص می‌دهیم تا
                // به نسخهٔ خاصی از Poolakey گره نخورد
                val msg = if (throwable.javaClass.simpleName == "BazaarNotFoundException")
                    "کافه‌بازار روی دستگاه نصب نیست؛ برای خرید ابتدا کافه‌بازار را نصب کنید"
                else throwable.message ?: "اتصال به کافه‌بازار برقرار نشد"
                _connectionState.value = ConnectionState.Failed(msg)
                onFailed(msg)
            }
            disconnected {
                if (_connectionState.value == ConnectionState.Connected) {
                    _connectionState.value = ConnectionState.Idle
                }
            }
        }
    }

    /** شروع خرید یک محصول (غیرمصرفی — باز کردن قفل جدول) */
    fun purchase(
        activity: ComponentActivity,
        productId: String,
        payload: String,
        onResult: (BillingResult) -> Unit
    ) {
        connect(
            onReady = {
                val registry: ActivityResultRegistry = activity.activityResultRegistry
                payment?.purchaseProduct(
                    registry = registry,
                    request = PurchaseRequest(
                        productId = productId,
                        payload = payload,
                        dynamicPriceToken = null
                    )
                ) {
                    purchaseFlowBegan { /* صفحهٔ پرداخت کافه‌بازار باز شد */ }
                    failedToBeginFlow { throwable ->
                        onResult(BillingResult.Failed(throwable.message ?: "شروع خرید ناموفق بود"))
                    }
                    purchaseSucceed { purchaseInfo ->
                        onResult(BillingResult.Success(productId, purchaseInfo.purchaseToken))
                    }
                    purchaseCanceled { onResult(BillingResult.Canceled) }
                    purchaseFailed { throwable ->
                        onResult(BillingResult.Failed(throwable.message ?: "خرید ناموفق بود"))
                    }
                }
            },
            onFailed = { onResult(BillingResult.Failed(it)) }
        )
    }

    /**
     * بازیابی خریدها — فهرستِ «productId به purchaseToken» از کافه‌بازار.
     * ViewModel آن SKUها را در دیتابیس owned می‌کند.
     */
    fun restore(
        onOwned: (List<Pair<String, String>>) -> Unit,
        onFailed: (String) -> Unit
    ) {
        connect(
            onReady = {
                payment?.getPurchasedProducts {
                    querySucceed { purchasedProducts ->
                        onOwned(purchasedProducts.map { it.productId to it.purchaseToken })
                    }
                    queryFailed { throwable ->
                        onFailed(throwable.message ?: "بازیابی خریدها ناموفق بود")
                    }
                }
            },
            onFailed = onFailed
        )
    }

    /** دیباگ/آزمون: نام منبعِ کاتالوگ برای ثبت در لاگ */
    fun catalogSourceLabel(): String = RemoteCatalog.CATALOG_PATH
}
