package com.aistudio.sharhdarmatn.billing

import android.content.Context
import androidx.activity.ComponentActivity
import com.aistudio.sharhdarmatn.data.RemoteCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * v3.5.2 — پرداخت درون‌برنامه‌ای مایکت برای جدول‌های کاتالوگِ پنل (IAB نسخهٔ ۳
 * روی سرویس ir.mservices.market — استاندارد گوگل‌پلی).
 *
 * نقش: باز کردن قفلِ جدول‌های پولی که SKU آن‌ها در کاتالوگِ پنل تعریف شده.
 *  • purchase: با activityResultRegistry اکتیویتی اجرا می‌شود — دیالوگِ پرداخت
 *    را خودِ اپِ مایکت باز می‌کند.
 *  • restore: getPurchases برای «بازیابی خریدها» بعد از نصبِ دوباره.
 *  • امضای رسید با کلید RSA عمومیِ پنل مایکت ([MyketIab.BASE_64_PUBLIC_KEY])
 *    به‌صورت محلی راستی‌آزمایی می‌شود.
 *
 * SKUهای مایکت: فقط حروف کوچک لاتین، رقم، «_» و «.» — همان شناسه‌های پنل بازار.
 */
object CatalogBilling {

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

    private var connecting: Boolean = false
    private var storedContext: Context? = null

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    /**
     * آماده‌سازی پرداخت — کانتکست ذخیره می‌شود (کلید RSA ثابتِ پنل مایکت در
     * [MyketIab] تعریف شده، پس دیگر نیازی به کلیدِ سرگشته نیست).
     */
    fun ensureConfigured(context: Context) {
        storedContext = context.applicationContext
        connecting = false
        if (_connectionState.value is ConnectionState.Failed) {
            _connectionState.value = ConnectionState.Idle
        }
    }

    private fun connect(
        onReady: () -> Unit,
        onFailed: (String) -> Unit
    ) {
        if (_connectionState.value == ConnectionState.Connected) {
            onReady()
            return
        }
        val ctx = storedContext
        if (ctx == null) {
            onFailed("پرداخت هنوز راه‌اندازی نشده است")
            return
        }
        if (connecting) {
            onFailed("در حال اتصال به مایکت... چند لحظه بعد دوباره امتحان کنید")
            return
        }
        connecting = true
        _connectionState.value = ConnectionState.Connecting
        MyketIab.connect(
            ctx,
            MyketIab.ConnectCallbacks(
                onConnected = {
                    connecting = false
                    _connectionState.value = ConnectionState.Connected
                    onReady()
                },
                onFailed = { message ->
                    connecting = false
                    _connectionState.value = ConnectionState.Failed(message)
                    onFailed(message)
                },
                onDisconnected = {
                    if (_connectionState.value == ConnectionState.Connected) {
                        _connectionState.value = ConnectionState.Idle
                    }
                }
            )
        )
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
                MyketIab.launchPurchaseFlow(
                    activity = activity,
                    sku = productId,
                    payload = payload
                ) { result ->
                    when (result) {
                        is MyketIab.PurchaseResult.Success ->
                            onResult(BillingResult.Success(result.purchase.productId, result.purchase.purchaseToken))
                        is MyketIab.PurchaseResult.Canceled -> onResult(BillingResult.Canceled)
                        is MyketIab.PurchaseResult.Failed ->
                            onResult(BillingResult.Failed(result.message))
                    }
                }
            },
            onFailed = { onResult(BillingResult.Failed(it)) }
        )
    }

    /**
     * بازیابی خریدها — فهرستِ «productId به purchaseToken» از مایکت.
     * ViewModel آن SKUها را در دیتابیس owned می‌کند.
     */
    fun restore(
        onOwned: (List<Pair<String, String>>) -> Unit,
        onFailed: (String) -> Unit
    ) {
        connect(
            onReady = {
                MyketIab.getPurchases(
                    onResult = { purchases ->
                        onOwned(purchases.map { it.productId to it.purchaseToken })
                    },
                    onFailed = { onFailed(it) }
                )
            },
            onFailed = onFailed
        )
    }

    /** دیباگ/آزمون: نام منبعِ کاتالوگ برای ثبت در لاگ */
    fun catalogSourceLabel(): String = RemoteCatalog.CATALOG_PATH
}
