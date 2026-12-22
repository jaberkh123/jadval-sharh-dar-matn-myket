package com.android.vending.billing;

import android.os.Bundle;

/**
 * IInAppBillingService.aidl — سرویس خرید درون‌برنامه‌ای نسخهٔ ۳ (استاندارد گوگل‌پلی)
 * برای اتصال به مایکت. اتصال با اکشن «ir.mservices.market.InAppBillingService.BIND»
 * روی پکیج «ir.mservices.market» برقرار می‌شود.
 */
interface IInAppBillingService {
    int isBillingSupported(int apiVersion, String packageName, String type);
    Bundle getSkuDetails(int apiVersion, String packageName, String type, in Bundle skusBundle);
    Bundle getBuyIntent(int apiVersion, String packageName, String sku, String type, String developerPayload);
    Bundle getPurchases(int apiVersion, String packageName, String type, String continuationToken);
    int consumePurchase(int apiVersion, String packageName, String purchaseToken);
}
