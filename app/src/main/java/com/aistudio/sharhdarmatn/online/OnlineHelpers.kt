package com.aistudio.sharhdarmatn.online

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.view.LayoutInflater
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.aistudio.sharhdarmatn.R
import com.adivery.sdk.AdiveryAdListener
import com.adivery.sdk.AdiveryNativeAdView

/**
 * هلپرهای کوچک لایهٔ آنلاین شرح — به‌جای RemoteManager/FullNativeAdBanner خواهر.
 */
object OnlineHelpers {

    /**
     * پلاسمنت‌های ادیوری برای مسیرهای ویدئویی VM.
     * شرح جایگاه «پاداش» ندارد → رشتهٔ خالی یعنی هرگز لود نیست و مسیر
     * onAdNotLoaded اجرا می‌شود (رفتار ملایم). اینتراستیشال از پلاسمنت خود شرح.
     */
    const val ADIVERY_REWARD_PLACEMENT = ""
    const val ADIVERY_TRIVIA_INTERSTITIAL_PLACEMENT = "825320d1-68e4-4c44-9157-4fec8b490d47"

    /** فلگ «تبلیغ تمام‌صفحه در حال نمایش» — جای companion خواهر */
    var isShowingFullscreenAd = false
    private const val TAG = "OnlineHelpers"

    /**
     * گیت اجازهٔ رقابت — در نسخهٔ تست شرح همیشه باز است (نظارت سمت سرور با
     * gate.json آرنا برقرار است). بعداً می‌توان به فلگ پنل وصلش کرد.
     */
    fun isDuelAllowedHere(deviceId: String): Boolean = true

    /** باز کردن لینک (بازار/وب) — شکست بی‌صدا؛ هیچ مسیری اپ را نمی‌بندد */
    fun openLink(context: Context, link: String?) {
        val l = link?.trim()?.takeIf { it.isNotBlank() } ?: return
        // نسخهٔ مایکت: لینک‌های bazaar:// به معادل مایکت ترجمه و با اپ مایکت باز می‌شوند
        val myketUri = l.replaceFirst("bazaar://details?id=", "market://details?id=")
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(myketUri))
                    .setPackage("ir.mservices.market")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.recoverCatching {
            val web = l.replaceFirst("bazaar://details?id=", "https://myket.ir/app/")
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(web))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure { Log.d(TAG, "openLink failed: ${it.message}") }
    }
}

/** بنر تبلیغ بومی ادیوری برای صفحات آنلاین — همان layout همسان خود اپ شرح */
@Composable
fun OnlineNativeBanner(modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { context ->
            val adView = LayoutInflater.from(context).inflate(
                R.layout.native_ad_container, null
            ) as AdiveryNativeAdView
            adView.setListener(object : AdiveryAdListener() {
                override fun onAdLoaded() { Log.d("OnlineNative", "loaded") }
                override fun onError(reason: String) { Log.e("OnlineNative", "error: $reason") }
            })
            adView.loadAd()
            adView
        }
    )
}
