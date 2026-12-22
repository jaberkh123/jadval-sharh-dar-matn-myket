package com.aistudio.sharhdarmatn.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.sharhdarmatn.data.BazaarBilling
import com.aistudio.sharhdarmatn.ui.theme.PersianDisplayFontFamily
import com.aistudio.sharhdarmatn.ui.theme.PersianFontFamily
import com.aistudio.sharhdarmatn.ui.theme.SuccessBg
import com.aistudio.sharhdarmatn.ui.theme.SuccessGreen
import com.aistudio.sharhdarmatn.ui.theme.SuccessGreenDark
import com.aistudio.sharhdarmatn.ui.theme.WarmOrangeDark

@Composable
fun UnlockScreen(viewModel: PuzzleViewModel) {
    val activity = LocalContext.current as? ComponentActivity
    val progressMap by viewModel.allProgress.collectAsState()
    val freePercent = freeProgressPercent(progressMap)
    val gateUnlocked = freePercent >= 100

    AppBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            GameHeaderBar(
                title = "جدول‌های بیشتر",
                subtitle = "باز کردن همیشگی همهٔ دسته‌ها",
                onBack = { viewModel.navigateBack() }
            )

            Spacer(Modifier.height(6.dp))

            // وضعیت اتصال به بازار
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (viewModel.isBillingConnected) SuccessGreen.copy(alpha = 0.35f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                ),
                shadowElevation = 2.dp,
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when {
                        !viewModel.isBazaarAvailable -> {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(Color(0xFFFFEDD5), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Storefront,
                                    contentDescription = null,
                                    tint = WarmOrangeDark,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "برنامهٔ بازار روی این دستگاه نصب نیست؛ برای خرید، ابتدا بازار را نصب کنید.",
                                fontFamily = PersianFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                if (activity != null) {
                                    BazaarBilling.openBazaarPage(activity, activity.packageName)
                                }
                            }) {
                                Text(
                                    "نصب بازار",
                                    fontFamily = PersianFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                        viewModel.isBillingConnecting -> {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "در حال اتصال به بازار…",
                                fontFamily = PersianFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        viewModel.isBillingConnected -> {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(SuccessBg, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ShoppingBag,
                                    contentDescription = null,
                                    tint = SuccessGreenDark,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "پرداخت کافه‌بازار آماده است.",
                                fontFamily = PersianFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = SuccessGreenDark
                            )
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(MaterialTheme.colorScheme.errorContainer, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "اتصال به پرداخت بازار برقرار نشد. اینترنت را بررسی کنید.",
                                fontFamily = PersianFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.connectBilling() }) {
                                Text(
                                    "تلاش مجدد",
                                    fontFamily = PersianFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            UnlockAllCard(viewModel, gateUnlocked = gateUnlocked, percent = freePercent)

            Spacer(Modifier.height(16.dp))

            GameActionButton(
                text = "بازیابی خریدهای قبلی",
                leadingIcon = Icons.Filled.Refresh,
                gradientColors = listOf(Color(0xFFFFFFFF), Color(0xFFF0F7FC)),
                lipColor = Color(0xFFC4DCEC),
                contentColor = MaterialTheme.colorScheme.primary,
                height = 52.dp,
                cornerRadius = 16.dp,
                enabled = viewModel.isBillingConnected && !viewModel.purchaseInFlight,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    SoundManager.playClick()
                    viewModel.restorePurchases()
                }
            )

            Spacer(Modifier.height(14.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "برای باز کردن تک‌تک دسته‌ها به صفحهٔ جدول‌ها بروید. پرداخت از طریق برنامهٔ بازار انجام می‌شود و خریدها به حساب بازار شما متصل‌اند؛ بعد از نصب دوبارهٔ برنامه با «بازیابی خریدهای قبلی» برمی‌گردند.",
                    fontFamily = PersianFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (viewModel.showShopResultDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissShopResultDialog() },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = viewModel.shopDialogTitle,
                    fontFamily = PersianDisplayFontFamily,
                    fontWeight = FontWeight.Black
                )
            },
            text = {
                Text(
                    text = viewModel.shopDialogContent,
                    fontFamily = PersianFontFamily,
                    fontWeight = FontWeight.Medium
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.dismissShopResultDialog() },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("بستن", fontFamily = PersianFontFamily, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
