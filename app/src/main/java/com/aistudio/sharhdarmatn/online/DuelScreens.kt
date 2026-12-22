package com.aistudio.sharhdarmatn.online
import com.aistudio.sharhdarmatn.ui.SoundManager
import com.aistudio.sharhdarmatn.ui.theme.LocalDarkTheme
import com.aistudio.sharhdarmatn.ui.toPersianDigits

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.sharhdarmatn.online.DuelManager

// ═══════════════════════════ رنگ‌های رقابت ═══════════════════════════
// رکورد ۱۰۴ — تینت‌های روشنِ ثابت (DuelRedLight/DuelBlueLight/DuelPurpleLight)
// حذف شدند؛ همه‌جا تینتِ آلفای رنگ اصلی می‌آید تا در هر دو تم درست دیده شود.
private val DuelRed = Color(0xFFD63031)
private val DuelOrange = Color(0xFFE67E22)
private val DuelBlue = Color(0xFF0096C7)
private val DuelGreen = Color(0xFF27AE60)
private val DuelGray = Color(0xFF7F8C8D)
// رکورد ۸۹ — «تمایل به رقابت»: بنفشِ خواهان رقابت
private val DuelPurple = Color(0xFF8E44AD)

/** قالب mm:ss با رقم فارسی */
private fun duelClock(totalSec: Int): String {
    val s = totalSec.coerceAtLeast(0)
    val m = s / 60
    val r = s % 60
    return String.format("%02d:%02d", m, r).toPersianDigits()
}

// ═══════════════════════════ صفحهٔ ورود رقابت ═══════════════════════════

@Composable
fun DuelEntryScreen(viewModel: PuzzleViewModel, onExit: () -> Unit = {}) {
    val dm = DuelManager
    var nameInput by remember { mutableStateOf(com.aistudio.sharhdarmatn.online.AccountingManager.nickname) }
    var nameSavedTick by remember { mutableStateOf(0) }
    // v2.07 — قوانین از بدنهٔ صفحه حذف شد؛ با تپ روی دکمهٔ قرمز «قوانین» باز می‌شود
    var showRules by remember { mutableStateOf(false) }
    // v3.1.1 — پنجرهٔ اعلام باگ از منوی رقابت
    var showBugDialog by remember { mutableStateOf(false) }
    // v2.13 — گیت قوانین قبل از ورود به انتخاب حریف (با تیک «دیگر نشان نده»)
    var showRulesGate by remember { mutableStateOf(false) }
    val context = LocalContext.current

    // رکورد ۱۰۳ — پنجرهٔ «خواهان رقابت»: اگر تیک «تمایل به رقابت» نخورده باشد،
    // هر پنجمین ورود به صفحهٔ رقابت آنلاین پرسیده می‌شود
    var showWillingAsk by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (DuelManager.duelEntryVisitShouldAskWilling()) showWillingAsk = true
    }

    // انتخاب عکس پروفایل از گالری → برش مربعی → آپلود (پیام خطا دقیق: فرمت/شبکه/کد HTTP)
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            dm.uploadAvatar(context, uri) { ok, why ->
                Toast.makeText(
                    context,
                    if (ok) "✅ عکس پروفایل ذخیره شد" else "⚠️ آپلود عکس ناموفق بود — $why",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        // اگر نام خالی/پیش‌فرض قدیمی بود رندوم بساز و در فیلد نشان بده (v2.11.2)
        com.aistudio.sharhdarmatn.online.AccountingManager.ensureDefaultNickname()
        if (nameInput.isBlank()) nameInput = com.aistudio.sharhdarmatn.online.AccountingManager.nickname
        dm.refreshStats()
        dm.fetchMyAvatar()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        // نوار بالا
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    SoundManager.playClick()
                    onExit()
                },
                modifier = Modifier
                    .size(44.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "بازگشت",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "⚔️ رقابت آنلاین",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Black
                )
            )
            Spacer(modifier = Modifier.size(44.dp))
        }

        Spacer(modifier = Modifier.height(18.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ── کارت نام + آواتار ──
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DuelBlue.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                    .padding(14.dp)
            ) {
                Text(
                    text = "نام رقابت شما",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = DuelBlue
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // ── عکس پروفایل (روی دایره بزنید تا عکس انتخاب کنید) ──
                    val myBmp = remember(dm.myAvatarB64, dm.avatarTick) {
                        dm.decodeAvatarB64(dm.myAvatarB64)?.asImageBitmap()
                    }
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clickable {
                                SoundManager.playClick()
                                if (dm.isAvatarBusy) {
                                    Toast.makeText(context, "لطفاً صبر کنید…", Toast.LENGTH_SHORT).show()
                                } else {
                                    avatarPicker.launch("image/*")
                                }
                            }
                    ) {
                        if (myBmp != null) {
                            Image(
                                bitmap = myBmp,
                                contentDescription = "عکس پروفایل شما",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .border(2.dp, DuelBlue, CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surface, CircleShape)
                                    .border(1.5.dp, DuelBlue.copy(alpha = 0.5f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = "👤", fontSize = 26.sp)
                            }
                        }
                        // نشان دوربین
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(22.dp)
                                .background(DuelBlue, CircleShape)
                                .border(1.5.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "📷", fontSize = 10.sp)
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it.take(24) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        shape = RoundedCornerShape(12.dp),
                        placeholder = {
                            Text("مثلاً استاد جدول")
                        }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            SoundManager.playClick()
                            val name = nameInput.trim().ifBlank { "جدول‌باز" }
                            com.aistudio.sharhdarmatn.online.AccountingManager.updateNickname(name)
                            nameInput = name
                            nameSavedTick++
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DuelBlue)
                    ) {
                        Text(
                            text = "ثبت",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (nameSavedTick > 0) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "✅ نام ذخیره شد و در رتبه‌بندی هم عوض می‌شود",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = DuelGreen,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "📷 برای گذاشتن عکس پروفایل، روی دایره بزنید (در رقابت به حریف نشان داده می‌شود)",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = DuelBlue.copy(alpha = 0.75f)
                    )
                )
            }

            // ── دکمهٔ قرمز قوانین (v2.07) — متن قوانین دیگر در صفحه نیست؛
            //    با تپ، پنجرهٔ قوانین باز می‌شود ──
            Button(
                onClick = {
                    SoundManager.playClick()
                    showRules = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = DuelRed)
            ) {
                Text(
                    text = "📜 قوانین",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp
                )
            }

            // ── تبلیغ همسان (v2.24 تا v2.32 اینجا بود) — رکورد ۸۵: به صفحهٔ انتخاب
            //    حریف منتقل شد (موقعیت رندوم بالا/پایین فهرست آنلاین‌ها) ──

                        // ── v3.1.1 — منوی بخش‌های رقابت (الگوی صفحهٔ اول بزرگسال) ──
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DuelBlue.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OnlineMenuRow(
                    icon = "📋", title = "رقابت‌ها",
                    subtitle = "امروز، زنده و تاریخچهٔ دوئل‌ها",
                    tint = DuelGreen
                ) {
                    viewModel.navigateTo(Screen.DUELS_HISTORY)
                }
                OnlineMenuRow(
                    icon = "👥", title = "دوستان",
                    subtitle = "افزودن، درخواست‌ها و آنلاین بودن",
                    tint = DuelBlue
                ) {
                    viewModel.navigateTo(Screen.FRIENDS)
                }
                OnlineMenuRow(
                    icon = "👤", title = "پروفایل من",
                    subtitle = "عکس، نام، بیو و آمار رقابت",
                    tint = SocialBlue
                ) {
                    viewModel.navigateTo(Screen.PROFILE)
                }
                OnlineMenuRow(
                    icon = "🐞", title = "اعلام باگ",
                    subtitle = "مشکل را مستقیم برای تیم توسعه بفرستید",
                    tint = DuelOrange
                ) {
                    showBugDialog = true
                }
            }

            // ── کارت آمار رقابت ──
            val st = dm.stats
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DuelOrange.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                DuelStatCell("🏅", "برد", st?.wins ?: 0, DuelGreen)
                DuelStatCell("💔", "باخت", st?.losses ?: 0, DuelRed)
                DuelStatCell("🤝", "مساوی", st?.draws ?: 0, DuelGray)
            }

            // ── رکورد ۸۹ — تیک «تمایل به رقابت» (ماندگار) ──
            //    روشن = هر وقت آنلاین باشید در فهرست حریف‌ها بنفش و با نشان
            //    «خواهان رقابت» دیده می‌شوید؛ خاموش = مثل قبل، فقط آنلاین.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(DuelPurple.copy(alpha = 0.14f))
                    .border(1.dp, DuelPurple.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .clickable { SoundManager.playClick(); DuelManager.setDuelWilling(!DuelManager.duelWilling) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = DuelManager.duelWilling,
                    onCheckedChange = {
                        SoundManager.playClick()
                        DuelManager.setDuelWilling(it)
                    },
                    colors = CheckboxDefaults.colors(checkedColor = DuelPurple)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "تمایل به رقابت دارم",
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        color = DuelPurple
                    )
                    Text(
                        text = "هر وقت آنلاین باشید، در فهرست حریف‌ها بنفش و با نشان «خواهان رقابت» دیده می‌شوید",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                Text(text = "🟣", fontSize = 18.sp)
            }
        }

        // ── دکمهٔ واضح پیدا کردن رقیب (v2.13): اول پنجرهٔ قوانین (با تیک)،
        //    بعد صفحهٔ انتخاب حریف (لیست آنلاین‌ها + دعوت) — رکورد ۱۰۵: بدون رقیب تصادفی ──
        Button(
            onClick = {
                SoundManager.playClick()
                // اگر نام هنوز ثبت نشده، همینجا هم قبول کن
                val n = nameInput.trim().ifBlank { "جدول‌باز" }
                if (n != com.aistudio.sharhdarmatn.online.AccountingManager.nickname) {
                    com.aistudio.sharhdarmatn.online.AccountingManager.updateNickname(n)
                }
                if (DuelManager.rulesSuppressed()) {
                    viewModel.navigateTo(Screen.DUEL_PICKER)
                } else {
                    showRulesGate = true
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(top = 6.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = DuelRed)
        ) {
            Text(
                text = "🔍 پیدا کردن رقیب",
                fontSize = 21.sp,
                fontWeight = FontWeight.Black,
                color = Color.White
            )
        }
        if (dm.connectionError.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            // v2.01 — تپ روی پیام خطا = کپی شناسهٔ دستگاه (برای ثبت در پنل ریموت)
            Text(
                text = "⚠️ ${dm.connectionError}",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = DuelRed,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val dev = com.aistudio.sharhdarmatn.online.AccountingManager.getDeviceId()
                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("device_id", dev))
                        Toast.makeText(context, "شناسهٔ دستگاه کپی شد: $dev", Toast.LENGTH_LONG).show()
                    }
            )
        }
        // v2.23 — گیت نسخه: دکمهٔ به‌روزرسانی (باز شدن صفحهٔ اپ در مایکت — لینک در OnlineHelpers.openLink ترجمه می‌شود)
        if (dm.versionBlocked) {
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = {
                    SoundManager.playClick()
                    OnlineHelpers.openLink(
                        context,
                        "bazaar://details?id=${context.packageName}"
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00A647))
            ) {
                Text(
                    text = "🔄 به‌روزرسانی اپ",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White
                )
            }
        }
    }

    // ── پنجرهٔ قوانین رقابت (v2.07) — همان قوانین قبلی که از بدنهٔ صفحه حذف شد ──
    if (showRules) {
        AlertDialog(
            onDismissRequest = { showRules = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = "📜 قوانین رقابت",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DuelRuleRow("⏱", "۱۰ دقیقه وقت دارید")
                    DuelRuleRow("🏆", "برنده کسی است که حروف درست بیشتری زده باشد")
                    DuelRuleRow("🟥", "خانه‌هایی که حریف درست حل می‌کند با پس‌زمینهٔ قرمز و حاشیهٔ قرمز مشخص می‌شوند — با رنگ خانه‌های اشتباهِ خودتان اشتباه نگیرید")
                    DuelRuleRow("🚫", "دکمهٔ راهنمایی وجود ندارد — همه‌چیز به توان خودتان است")
                    DuelRuleRow("💬", "چت با حریف: بدون محدودیت زمانی، حداکثر ۲۰ کلمه")
                    DuelRuleRow("😀", "ایموجی: هر ۵ ثانیه یک‌بار")
                    DuelRuleRow("📶", "وسط رقابت قطع نشوید؛ ${DuelManager.DISCONNECT_GRACE_S.toString().toPersianDigits()} ثانیه بعد از قطعی، باخت حساب می‌شود")
                }
            },
            confirmButton = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Button(
                        onClick = {
                            SoundManager.playClick()
                            showRules = false
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DuelRed)
                    ) {
                        Text(
                            text = "فهمیدم",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        )
    }

    // ── پنجرهٔ گیت قوانین (v2.13) — هر بار قبل از ورود به رقابت نشان داده می‌شود
    //    مگر کاربر تیک «دیگر نشان نده» را زده باشد ──
    if (showRulesGate) {
        DuelRulesGateDialog(
            onProceed = {
                showRulesGate = false
                viewModel.navigateTo(Screen.DUEL_PICKER)
            },
            onDismiss = { showRulesGate = false }
        )
    }

    // ── رکورد ۱۰۳ — پنجرهٔ «خواهان رقابت»: با «بله» تیک «تمایل به رقابت» برای
    //    کاربر فعال می‌شود (ماندگار + ثبت روی سرور) و این پرسش دیگر نمایش داده
    //    نمی‌شود؛ «خیر» فقط می‌بندد و بعد از ۵ ورودِ بعدی دوباره پرسیده می‌شود ──
    if (showWillingAsk) {
        AlertDialog(
            onDismissRequest = { showWillingAsk = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = "🟣 خواهان رقابت",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black)
                )
            },
            text = {
                Text(
                    text = "آیا می‌خواهید هر زمان که آنلاین می‌شوید، خواهان رقابت باشید؟\nبا «بله» تیک «تمایل به رقابت» برای شما فعال می‌شود و در فهرست حریف‌ها بنفش و با نشان «خواهان رقابت» دیده می‌شوید؛ این پرسش هم دیگر نمایش داده نمی‌شود.",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showWillingAsk = false
                    SoundManager.playClick()
                    DuelManager.setDuelWilling(true)
                    Toast.makeText(context, "تمایل به رقابت فعال شد 🟣", Toast.LENGTH_SHORT).show()
                }) {
                    Text(text = "بله", fontWeight = FontWeight.Black, color = DuelPurple)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    SoundManager.playClick()
                    showWillingAsk = false
                }) {
                    Text(
                        text = "خیر",
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
        )
    }

    // اخطار ادمین — در همهٔ صفحات رقابت نمایش داده می‌شود
        // v3.1.1 — پنجرهٔ اعلام باگ
    if (showBugDialog) {
        BugReportDialog(onDismiss = { showBugDialog = false })
    }

    DuelAdminWarnDialog(dm)
}

@Composable
fun DuelAdminWarnDialog(dm: DuelManager) {
    val msg = dm.adminWarn ?: return
    AlertDialog(
        onDismissRequest = { dm.dismissAdminWarn() },
        // رکورد ۱۰۴ — تم‌آگاه: در تم تاریک سطح استاندارد به‌جای زمینهٔ کرم ثابت
        containerColor = if (LocalDarkTheme.current) MaterialTheme.colorScheme.surface else Color(0xFFFFF6E5),
        title = {
            Text(
                text = "⚠️ اخطار مدیر",
                fontWeight = FontWeight.Black,
                color = if (LocalDarkTheme.current) Color(0xFFFFB74D) else Color(0xFFB3541E)
            )
        },
        text = {
            Text(
                text = msg,
                fontWeight = FontWeight.Medium
            )
        },
        confirmButton = {
            TextButton(onClick = { dm.dismissAdminWarn() }) {
                Text(
                    text = "متوجه شدم",
                    fontWeight = FontWeight.Black,
                    color = DuelOrange
                )
            }
        }
    )
}

/**
 * رکورد ۸۵ — دیالوگ «پیام مدیر»: پیام فردی/همگانی ارسالی از پنل ادمین.
 * سراسری در RemoteDialogHost رندر می‌شود (هر صفحه‌ای که کاربر در آن است).
 * «دریافت شد» = علامت دیده‌شده در حافظهٔ دستگاه + نمایش پیام بعدی صف.
 */
@Composable
fun DuelAdminMessageDialog() {
    val msg = DuelManager.adminMsg ?: return
    val replyState = DuelManager.adminReplyState
    var reply by remember(msg.id) { mutableStateOf("") }
    val sending = replyState == "sending"
    val sent = replyState == "sent"
    val errText = replyState?.takeIf { it != "sending" && it != "sent" }

    fun close() {
        DuelManager.resetAdminReplyState()
        DuelManager.consumeAdminMessage()
    }

    AlertDialog(
        onDismissRequest = { close() },
        // رکورد ۱۰۴ — تم‌آگاه: در تم تاریک سطح استاندارد به‌جای زمینهٔ آبی ثابت
        containerColor = if (LocalDarkTheme.current) MaterialTheme.colorScheme.surface else Color(0xFFEAF6FF),
        title = {
            Text(
                text = "💬 پیام مدیر",
                fontWeight = FontWeight.Black,
                color = if (LocalDarkTheme.current) Color(0xFF64B5F6) else Color(0xFF0B5394)
            )
        },
        text = {
            Column {
                Text(
                    text = msg.text,
                    fontWeight = FontWeight.Medium
                )
                // رکورد ۱۱۵ — پیام‌های «پاسخ‌پذیر» (تیک پنل) کادر پاسخ دارند
                if (msg.allowReply && !sent) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "✍️ پاسخ شما برای مدیر:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        color = if (LocalDarkTheme.current) Color(0xFF90CAF9) else Color(0xFF0B5394)
                    )
                    OutlinedTextField(
                        value = reply,
                        onValueChange = { if (it.length <= 400) reply = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        placeholder = { Text("پاسخ شما…", fontSize = 12.sp) },
                        textStyle = MaterialTheme.typography.bodyMedium,
                        minLines = 2,
                        maxLines = 4,
                        enabled = !sending
                    )
                    if (errText != null) {
                        Text(
                            text = errText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFC62828),
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
                if (sent) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "✅ پاسخ شما ثبت شد — مدیر آن را در پنل می‌بیند.",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF2E7D32)
                    )
                }
            }
        },
        confirmButton = {
            if (msg.allowReply && !sent) {
                TextButton(
                    onClick = { DuelManager.replyToAdminMessage(reply) },
                    enabled = !sending && reply.isNotBlank()
                ) {
                    Text(
                        text = if (sending) "در حال ارسال…" else "ارسال پاسخ",
                        fontWeight = FontWeight.Black,
                        color = DuelBlue
                    )
                }
            }
            TextButton(onClick = { close() }) {
                Text(
                    text = if (sent) "بستن" else "دریافت شد",
                    fontWeight = FontWeight.Black,
                    color = DuelBlue
                )
            }
        }
    )
}

@Composable
private fun DuelRuleRow(icon: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(text = icon, fontSize = 17.sp)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Medium
            )
        )
    }
}

@Composable
private fun DuelStatCell(icon: String, label: String, value: Int, tint: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = icon, fontSize = 24.sp)
        Text(
            text = value.toString().toPersianDigits(),
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Black,
                color = tint
            )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        )
    }
}

// ═══════════════════════════ صفحهٔ پیدا کردن رقیب ═══════════════════════════

@Composable
fun DuelMatchmakingScreen(viewModel: PuzzleViewModel) {
    val dm = DuelManager
    val context = LocalContext.current

    // رقابت شروع شد → برو به صفحهٔ بازی رقابتی
    LaunchedEffect(dm.phase) {
        if (dm.phase == DuelManager.Phase.PLAYING) {
            dm.pendingPuzzle?.let { viewModel.startDuelGame(it) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        val infinite = rememberInfiniteTransition(label = "duelPulse")
        val pulse by infinite.animateFloat(
            initialValue = 0.7f,
            targetValue = 1.25f,
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
            label = "pulse"
        )
        val ringAlpha by infinite.animateFloat(
            initialValue = 0.55f,
            targetValue = 0.08f,
            animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Reverse),
            label = "ring"
        )

        Box(contentAlignment = Alignment.Center) {
            // حلقهٔ بیرونی
            Box(
                modifier = Modifier
                    .size(170.dp)
                    .scale(pulse * 1.12f)
                    .alpha(ringAlpha)
                    .background(DuelRed, CircleShape)
            )
            // حلقهٔ میانی
            Box(
                modifier = Modifier
                    .size(130.dp)
                    .scale(pulse)
                    .alpha(0.18f)
                    .background(DuelOrange, CircleShape)
            )
            Text(text = "⚔️", fontSize = 54.sp)
        }

        Spacer(modifier = Modifier.height(30.dp))

        val title = when (dm.phase) {
            DuelManager.Phase.MATCHED -> "حریف پیدا شد! 🎯"
            DuelManager.Phase.PLAYING -> "آماده‌سازی جدول…"
            else -> "در حال پیدا کردن رقیب…"
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Black,
            )
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (dm.phase == DuelManager.Phase.MATCHED) {
            Text(
                text = "حریف شما: ${dm.oppName}",
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = DuelOrange,
                    fontWeight = FontWeight.Bold,
                )
            )
        } else {
            Text(
                text = "${dm.queueSeconds.toString().toPersianDigits()} ثانیه در حال انتظار" +
                        if (dm.queuedCount > 0) " • ${dm.queuedCount.toString().toPersianDigits()} نفر در صف" else "",
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                )
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "شاید چند ثانیه طول بکشد؛ تا پیدا شدن حریف می‌توانید انصراف بدهید.",
            style = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                textAlign = TextAlign.Center
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(36.dp))

        OutlinedButton(
            onClick = {
                SoundManager.playClick()
                DuelManager.cancelQueue()
                viewModel.navigateTo(Screen.HOME)
            },
            modifier = Modifier
                .fillMaxWidth(0.7f)
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = DuelRed)
        ) {
            Text(
                text = "✕ انصراف",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        if (dm.connectionError.isNotBlank()) {
            Spacer(modifier = Modifier.height(14.dp))
            // v2.01 — تپ روی پیام خطا = کپی شناسهٔ دستگاه
            Text(
                text = "⚠️ ${dm.connectionError}",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = DuelRed,
                    fontWeight = FontWeight.Bold,
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val dev = com.aistudio.sharhdarmatn.online.AccountingManager.getDeviceId()
                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("device_id", dev))
                        Toast.makeText(context, "شناسهٔ دستگاه کپی شد: $dev", Toast.LENGTH_LONG).show()
                    }
            )
        }
        // v2.23 — گیت نسخه: دکمهٔ به‌روزرسانی (باز شدن صفحهٔ اپ در مایکت — لینک در OnlineHelpers.openLink ترجمه می‌شود)
        if (dm.versionBlocked) {
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = {
                    SoundManager.playClick()
                    OnlineHelpers.openLink(
                        context,
                        "bazaar://details?id=${context.packageName}"
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00A647))
            ) {
                Text(
                    text = "🔄 به‌روزرسانی اپ",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White
                )
            }
        }
    }

    // اخطار ادمین (مثلاً وقتی در صف هستیم تحویل داده شود)
    DuelAdminWarnDialog(dm)
}

// ═══════════════════════════ صفحهٔ بازی رقابت ═══════════════════════════

@Composable
fun DuelGameScreen(viewModel: PuzzleViewModel) {
    val puzzle = viewModel.activePuzzle ?: return
    // رکورد ۸۵ — فیکس دارک‌مود: صفحهٔ رقابت با زمینهٔ سفید ثابت طراحی شده بود ولی
    // رنگ‌های تم‌آگاه (متن سؤال با colorScheme.onSurface و ...) در تم تاریکِ سیستم
    // روشن و نامرئی می‌شدند («سؤال‌ها دیده نمی‌شوند»). کل صفحه در تم روشن قفل شد تا
    // دقیقاً مثل حالت روشنِ سالم رندر شود.
    // رکورد ۱۰۴ — بازنویسی دارک‌مود: قفل تم روشن حذف شد؛ Scaffold، دکمه‌ها، تایمر،
    // بورد امتیاز و حباب‌ها تم‌آگاه شدند (الگوی LocalDarkTheme — همان الگوی Screens.kt)
    // تا صفحه در تم تاریک سیستم واقعاً تاریک باشد و سؤال‌ها (متن onSurface روی کارت
    // تم‌آگاه) در هر دو تم کامل دیده شوند.
    val dm = DuelManager
    val context = LocalContext.current
    var showChatDialog by remember { mutableStateOf(false) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    val isLargeGrid = puzzle.cols > 10 || puzzle.rows > 10
    var isMinimapMode by remember(puzzle) { mutableStateOf(isLargeGrid) }

    // اگر بازی به IDLE برگشت (مثلاً اکانت وسط بازی توسط ادمین مسدود شد) —
    // صفحهٔ مرده را ببند و به خانه برگرد (پیام در Toast نشان داده می‌شود)
    LaunchedEffect(dm.phase) {
        if (dm.phase == DuelManager.Phase.IDLE) {
            if (dm.connectionError.isNotBlank()) {
                Toast.makeText(context, dm.connectionError, Toast.LENGTH_LONG).show()
            }
            viewModel.exitDuel()
        }
    }

    // ── دیالوگ نتیجه ──
    if (dm.phase == DuelManager.Phase.ENDED) {
        DuelResultDialog(
            viewModel = viewModel,
            onRematch = {
                viewModel.exitDuel()
                DuelManager.requeue()
                viewModel.navigateTo(Screen.DUEL_MATCH)
            },
            onBack = {
                DuelManager.resetToIdle()
                viewModel.exitDuel()
            },
            // v2.63 — بند ۳: ادامهٔ همان جدول به‌صورت تک‌نفره بعد از لِفت/قطع/لغو
            onContinueSolo = { viewModel.continueSoloAfterDuel() }
        )
    }

    // ── تأیید خروج از رقابت ──
    if (viewModel.showDuelExitConfirm) {
        AlertDialog(
            onDismissRequest = { viewModel.showDuelExitConfirm = false },
            title = {
                Text(
                    text = "خروج از رقابت؟",
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Text(
                    text = "اگر همین حالا خارج شوید، رقابت را می‌بازید. مطمئنید؟",
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.showDuelExitConfirm = false
                        DuelManager.leave()
                        viewModel.exitDuel()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DuelRed),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("بله، خروج و باخت", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.showDuelExitConfirm = false }) {
                    Text("ادامهٔ رقابت")
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // ── دیالوگ چت ──
    // v2.05 — وضعیت باز بودن دیالوگ + صفر شدن بج ناخوانده هنگام باز کردن
    LaunchedEffect(showChatDialog) {
        dm.chatDialogOpen = showChatDialog
        if (showChatDialog) dm.markChatOpened()
    }
    if (showChatDialog) {
        DuelChatDialog(dm = dm, onDismiss = { showChatDialog = false })
    }

    // ── انتخاب ایموجی ──
    if (showEmojiPicker) {
        DuelEmojiPickerDialog(
            dm = dm,
            onDismiss = { showEmojiPicker = false }
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // خروج
                IconButton(
                    onClick = { viewModel.handleBackPress() },
                    modifier = Modifier
                        .size(44.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "خروج از رقابت",
                        tint = DuelRed
                    )
                }

                // تایمر — وسط (v2.04: بورد امتیاز به زیر دکمه‌های چت/ایموجی منتقل شد)
                val urgent = dm.remainingSec <= 60
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .background(
                                if (urgent) DuelRed.copy(alpha = 0.2f) else DuelBlue.copy(alpha = 0.2f),
                                RoundedCornerShape(16.dp)
                            )
                            .border(
                                1.5.dp,
                                if (urgent) DuelRed else Color(0xFF00B4D8),
                                RoundedCornerShape(16.dp)
                            )
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "⏱ ${duelClock(dm.remainingSec)}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Black,
                                color = if (urgent) DuelRed
                                else if (LocalDarkTheme.current) Color(0xFF90E0EF) else Color(0xFF0077B6)
                            )
                        )
                    }
                }

                // بالانس عرض دکمهٔ خروج تا تایمر واقعاً وسط بماند
                Spacer(modifier = Modifier.size(44.dp))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // ── دکمه‌های چت و ایموجی (به‌جای تبلیغ همسان) — v3.5: ارتفاع ۳۴ برای فضای بیشتر جدول ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // چت — v2.05: باکس والدهم برای بج قرمز ناخوانده گوشهٔ دکمه
                Box(modifier = Modifier.weight(1f)) {
                    Button(
                        onClick = {
                            SoundManager.playClick()
                            showChatDialog = true
                        },
                        enabled = !dm.isMuted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DuelBlue,
                            disabledContainerColor = DuelBlue.copy(alpha = 0.35f)
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = when {
                                dm.isMuted -> "🔇 چت محدود شده"
                                dm.chatOff -> "🔇 چت خاموش"
                                dm.chatCooldownLeft > 0 -> "💬 چت (${dm.chatCooldownLeft.toString().toPersianDigits()} ثانیه)"
                                else -> "💬 چت"
                            },
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    // بج قرمز تعداد پیام‌های ناخوانده — با باز کردن چت صفر می‌شود
                    if (dm.unreadChatCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .absoluteOffset(x = (-4).dp, y = (-4).dp)
                                .size(22.dp)
                                .background(DuelRed, CircleShape)
                                .border(2.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = (if (dm.unreadChatCount > 99) 99 else dm.unreadChatCount)
                                    .toString().toPersianDigits(),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        SoundManager.playClick()
                        showEmojiPicker = true
                    },
                    enabled = dm.emojiCooldownLeft <= 0,
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DuelOrange,
                        disabledContainerColor = DuelOrange.copy(alpha = 0.35f)
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = if (dm.emojiCooldownLeft > 0)
                            "😀 ایموجی (${dm.emojiCooldownLeft.toString().toPersianDigits()} ثانیه)"
                        else "😀 ایموجی",
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // ── بورد امتیاز (v2.04 — زیر دکمه‌های چت و ایموجی، بزرگ و واضح) ──
            // رکورد ۱۱۸ — امتیاز «من» هم از سرور می‌آید (progress/resumed/end) نه از
            // شمارش محلی duelCellOwner — سرور و اپ همیشه یک عدد نشان می‌دهند
            DuelScoreboard(
                myScore = dm.serverMyScore,
                myAvatar = remember(dm.myAvatarB64, dm.avatarTick) {
                    dm.decodeAvatarB64(dm.myAvatarB64)?.asImageBitmap()
                },
                oppName = dm.oppName.ifBlank { "حریف" },
                oppScore = dm.oppScore,
                oppAvatar = remember(dm.oppAvatarB64) {
                    dm.decodeAvatarB64(dm.oppAvatarB64)?.asImageBitmap()
                },
                oppPulseTick = dm.oppPulseTick,
                totalCells = dm.totalCells
            )

            // ── جدول + لایه‌های پیام/ایموجی ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                CrosswordGrid(
                    viewModel = viewModel,
                    isMinimapMode = isMinimapMode,
                    onMinimapModeChange = { isMinimapMode = it },
                    onCellClicked = { r, c -> viewModel.onCellClicked(r, c) }
                )

                // پیام‌های محوشونده روی جدول (۴ ثانیه)
                DuelChatOverlay(
                    bubbles = dm.bubbles,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                )

                // ایموجی‌های شناور از پایین به بالا
                DuelEmojiLayer(
                    flies = dm.emojiFlies,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(230.dp)
                )

                // v2.04 — اعلان «فلانی کلمهٔ فلان را حل کرد»؛ مثل ایموجی از پایین به بالا
                DuelWordFlyLayer(
                    flies = dm.wordFlies,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(260.dp)
                )
            }

            // ── پنل سرنخ فعال ──
            val activeClue = viewModel.getActiveClue()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.05f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    if (activeClue != null) {
                        // v3.5 — هر دو جهت همیشه کنار سرنخ (همان اندازهٔ برچسب قبلی):
                        // کلیک روی جهتِ دیگر، «لاینِ همان خانهٔ انتخاب‌شده» را می‌گیرد
                        // و سرنخِ آن جهت را نشان می‌دهد (و بالعکس) — اگر خانه در آن
                        // جهت کلمه‌ای نداشته باشد دکمه غیرفعال می‌ماند.
                        val selR = viewModel.activeRow
                        val selC = viewModel.activeCol
                        val acrossOk = selR != -1 && selC != -1 && viewModel.hasClueInDirection(selR, selC, "across")
                        val downOk = selR != -1 && selC != -1 && viewModel.hasClueInDirection(selR, selC, "down")
                        val acrossActive = viewModel.activeDirection == "across"
                        val downActive = viewModel.activeDirection == "down"
                        val acrossColor = DuelBlue
                        val downColor = if (LocalDarkTheme.current) Color(0xFF90E0EF) else Color(0xFF0077B6)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            // — افقی —
                            val aOn = acrossActive
                            val aBase = if (aOn) acrossColor else MaterialTheme.colorScheme.onSurface
                            Box(
                                modifier = Modifier
                                    .background(
                                        aBase.copy(alpha = if (aOn) 0.12f else 0.06f),
                                        RoundedCornerShape(6.dp)
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = aBase.copy(alpha = if (aOn) 0.55f else if (acrossOk) 0.25f else 0.08f),
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .clickable(enabled = acrossOk) { viewModel.selectDirection("across") }
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "افقی ⬅️",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = aBase.copy(alpha = if (aOn) 1f else if (acrossOk) 0.75f else 0.35f),
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                )
                            }
                            // — عمودی —
                            val dOn = downActive
                            val dBase = if (dOn) downColor else MaterialTheme.colorScheme.onSurface
                            Box(
                                modifier = Modifier
                                    .background(
                                        dBase.copy(alpha = if (dOn) 0.12f else 0.06f),
                                        RoundedCornerShape(6.dp)
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = dBase.copy(alpha = if (dOn) 0.55f else if (downOk) 0.25f else 0.08f),
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .clickable(enabled = downOk) { viewModel.selectDirection("down") }
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "عمودی ⬇️",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = dBase.copy(alpha = if (dOn) 1f else if (downOk) 0.75f else 0.35f),
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Text(
                        text = activeClue?.clueText
                            ?: "یک خانه سفید را انتخاب کنید و جهت آن (افقی/عمودی) را مشخص نمایید.",
                        // v3.5 — فونت تطبیقی: سرنخِ بلند دیگر جعبه را بزرگ نمی‌کند و
                        // جدول کوچک نمی‌شود؛ حداکثر ۲ سطر با ارتفاع سطر کنترل‌شده
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = when {
                                activeClue == null -> 19.sp
                                activeClue.clueText.length <= 60 -> 19.sp
                                activeClue.clueText.length <= 95 -> 16.sp
                                activeClue.clueText.length <= 135 -> 14.sp
                                else -> 12.sp
                            },
                            lineHeight = when {
                                activeClue == null -> 24.sp
                                activeClue.clueText.length <= 60 -> 24.sp
                                activeClue.clueText.length <= 95 -> 20.sp
                                activeClue.clueText.length <= 135 -> 17.sp
                                else -> 15.sp
                            },
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Right,
                            color = if (activeClue != null) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 2
                    )
                }
            }

            // ── کیبورد ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                    .padding(vertical = 8.dp)
            ) {
                PersianOnScreenKeyboard(
                    onCharTyped = { viewModel.onKeyPressed(it) },
                    onBackspace = { viewModel.onBackspacePressed() },
                    activeLetters = viewModel.getActiveWordLetters()
                )
            }
        }
    }

    // ── پردهٔ اتصال مجدد ──
    if (dm.isReconnecting) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black.copy(alpha = 0.55f)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                val spin = rememberInfiniteTransition(label = "reconn")
                val angle by spin.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Restart),
                    label = "angle"
                )
                Text(
                    text = "🔄",
                    fontSize = 44.sp,
                    modifier = Modifier.graphicsLayer { rotationZ = angle }
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "اتصال قطع شد…\nدر حال بازگشت به رقابت (تا ${DuelManager.DISCONNECT_GRACE_S.toString().toPersianDigits()} ثانیه)",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    fontSize = 16.sp
                )
            }
        }
    }

    // اخطار ادمین — حین رقابت هم می‌رسد
    DuelAdminWarnDialog(dm)
}

/**
 * v2.04 — بورد امتیاز رقابت (زیر دکمه‌های چت و ایموجی):
 * دو کارت آواتار‌دار «من» و «حریف» با عدد امتیاز درشت؛ حریف با هر کلمهٔ
 * کامل‌شده، ضربان بزرگ‌کوچیک می‌شود تا کاربر بفهمد حریفش چه کاری کرده.
 */
@Composable
private fun DuelScoreboard(
    myScore: Int,
    myAvatar: ImageBitmap?,
    oppName: String,
    oppScore: Int,
    oppAvatar: ImageBitmap?,
    oppPulseTick: Int,
    totalCells: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
            .border(1.5.dp, DuelBlue.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // من — v2.05: هر دو سمت weight برابر دارند تا باکس‌ها کاملاً هم‌اندازه شوند
        DuelScoreSide(
            label = "من",
            score = myScore,
            avatar = myAvatar,
            content = DuelBlue,
            container = DuelBlue.copy(alpha = 0.16f),
            pulseTick = 0,
            modifier = Modifier.weight(1f)
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = "⚔️", fontSize = 17.sp)
            Text(
                text = if (totalCells > 0) "از ${totalCells.toString().toPersianDigits()} خانه" else "امتیاز",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = DuelGray
                )
            )
        }
        // حریف — با ضربان؛ هم‌اندازهٔ دقیق سمت «من»
        DuelScoreSide(
            label = oppName,
            score = oppScore,
            avatar = oppAvatar,
            content = DuelOrange,
            container = DuelOrange.copy(alpha = 0.16f),
            pulseTick = oppPulseTick,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * یک سمت بورد امتیاز — v2.05: عرض یکسان (weight از والد) + ارتفاع ثابت و محتوای وسط‌چین
 * تا باکس «من» و «حریف» کاملاً هم‌اندازه باشند؛ اگر pulseTick تغییر کند:
 * اول بزرگ (×۱٫۵) بعد آرام به حالت عادی
 * v2.06 — فیکس بیرون‌زدگی نوشته‌ها از باکس: ستون متن سقف عرض واقعی باکس می‌گیرد
 * (weight با fill=false) و هر دو متن (امتیاز و نام) با AutoFitText به‌اندازهٔ
 * عرضِ در دسترس کوچک می‌شوند تا «همهٔ» نوشته کامل داخل باکس دیده شود —
 * دیگر هیچ متنی از لبهٔ باکس بیرون نمی‌زند (قبلاً widthIn ثابت ۱۱۰dp بزرگ‌تر
 * از عرض واقعی باکس بود و نام کاربر نصفه بیرون می‌ماند).
 */
@Composable
private fun DuelScoreSide(
    label: String,
    score: Int,
    avatar: ImageBitmap?,
    content: Color,
    container: Color,
    pulseTick: Int,
    modifier: Modifier = Modifier
) {
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(pulseTick) {
        if (pulseTick > 0) {
            pulse.snapTo(1.5f)                                            // بزرگ می‌شود
            pulse.animateTo(1f, tween(550, easing = FastOutSlowInEasing)) // بعد کوچک تا عادی
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .height(52.dp)
            .graphicsLayer {
                scaleX = pulse.value
                scaleY = pulse.value
            }
            .background(container, RoundedCornerShape(14.dp))
            .border(1.5.dp, content.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp)
    ) {
        if (avatar != null) {
            Image(
                bitmap = avatar,
                contentDescription = "آواتار $label",
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .border(1.dp, content.copy(alpha = 0.6f), CircleShape),
                contentScale = ContentScale.Crop
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f, fill = false) // سقف عرض = فضای واقعی بعد از آواتار
        ) {
            AutoFitText(
                text = score.toString().toPersianDigits(),
                color = content,
                fontWeight = FontWeight.Black,
                maxFontSize = 23.sp,
                lineHeight = 25.sp
            )
            AutoFitText(
                text = label,
                color = content,
                fontWeight = FontWeight.Bold,
                maxFontSize = 11.sp
            )
        }
    }
}

/**
 * v2.06 — متنی که خودش را با عرضِ در دسترس وفق می‌دهد: اگر در سایز فعلی سرریز
 * کند، نیم‌سایز نیم‌سایز کوچک می‌شود (تا کف ۸sp) تا کامل و بدون بریدگی دیده شود.
 * جایگزین Ellipsis/بیرون‌زدگی در باکس‌های هم‌اندازه.
 */
@Composable
private fun AutoFitText(
    text: String,
    color: Color,
    fontWeight: FontWeight,
    maxFontSize: TextUnit,
    minFontSize: TextUnit = 8.sp,
    lineHeight: TextUnit? = null
) {
    var fontSize by remember(text) { mutableStateOf(maxFontSize.value) }
    Text(
        text = text,
        color = color,
        fontWeight = fontWeight,
        fontSize = fontSize.sp,
        lineHeight = lineHeight ?: lineHeightDefault(fontSize),
        maxLines = 1,
        softWrap = false,
        onTextLayout = { result ->
            if (result.hasVisualOverflow && fontSize > minFontSize.value) {
                fontSize = (fontSize - 0.5f).coerceAtLeast(minFontSize.value)
            }
        }
    )
}

private fun lineHeightDefault(size: Float): TextUnit = (size * 1.15f).sp

// ═══════════════════════════ لایه‌های روی جدول ═══════════════════════════

/** پیام‌های ورودی — محو روی جدول، ۴ ثانیه */
@Composable
private fun DuelChatOverlay(bubbles: List<DuelManager.Bubble>, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        bubbles.forEach { b ->
            var alpha by remember(b.id) { mutableStateOf(1f) }
            val alphaState by animateFloatAsState(
                targetValue = alpha,
                animationSpec = tween(600),
                label = "bubbleAlpha"
            )
            // v2.05 — ضربان بزرگ‌کوچیک مداوم برای جلب توجه کاربر
            val pulse = rememberInfiniteTransition(label = "bubblePulse")
            val bubbleScale by pulse.animateFloat(
                initialValue = 1f,
                targetValue = 1.15f,
                animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
                label = "bubbleScale"
            )
            LaunchedEffect(b.id) {
                kotlinx.coroutines.delay(3400) // ۳.۴ ثانیه کامل، بعد نیم‌ثانیه محو
                alpha = 0f
            }
            Box(
                modifier = Modifier
                    .alpha(alphaState)
                    .graphicsLayer {
                        scaleX = bubbleScale
                        scaleY = bubbleScale
                    }
                    .background(
                        if (b.mine) DuelBlue.copy(alpha = 0.92f)
                        else if (LocalDarkTheme.current) Color(0xFF4E5D6C).copy(alpha = 0.92f)
                        else Color(0xFF2D3436).copy(alpha = 0.92f),
                        RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = if (b.mine) "شما: ${b.text}" else b.text,
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp // v2.05 — بزرگ‌تر از قبل و بدون فونت دستنویس
                    )
                )
            }
        }
    }
}

/** ایموجی‌ها — از پایین جدول آرام به بالا، محوشونده */
@Composable
private fun DuelEmojiLayer(flies: List<DuelManager.EmojiFly>, modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        flies.forEachIndexed { i, fly ->
            DuelEmojiFlyItem(fly = fly, laneIndex = i)
        }
    }
}

@Composable
private fun DuelEmojiFlyItem(fly: DuelManager.EmojiFly, laneIndex: Int) {
    var progress by remember { mutableStateOf(0f) }
    val anim by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(4000, easing = LinearEasing),
        label = "flyUp"
    )
    LaunchedEffect(fly.id) {
        progress = 1f
    }
    if (anim < 1f) {
        val xOffsetFraction = when (laneIndex % 4) {
            0 -> 0.72f
            1 -> 0.30f
            2 -> 0.55f
            else -> 0.15f
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
        ) {
            Text(
                text = fly.code,
                fontSize = 40.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .graphicsLayer {
                        translationY = -(anim) * 620f
                        alpha = 1f - anim
                        scaleX = 0.7f + 0.5f * anim
                        scaleY = 0.7f + 0.5f * anim
                    }
                    .padding(
                        start = (xOffsetFraction * 240).dp
                    )
            )
        }
    }
}

/** v2.04 — اعلان «فلانی کلمهٔ فلان را حل کرد» — مثل ایموجی از پایین جدول به بالا می‌رود */
@Composable
private fun DuelWordFlyLayer(flies: List<DuelManager.WordFly>, modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        flies.forEachIndexed { i, fly ->
            DuelWordFlyItem(fly = fly, laneIndex = i)
        }
    }
}

@Composable
private fun DuelWordFlyItem(fly: DuelManager.WordFly, laneIndex: Int) {
    var progress by remember { mutableStateOf(0f) }
    val anim by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(4200, easing = LinearEasing),
        label = "wordFlyUp"
    )
    LaunchedEffect(fly.id) {
        progress = 1f
    }
    if (anim < 1f) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer {
                        translationY = -(anim) * 540f
                        alpha = if (anim < 0.75f) 1f else (1f - (anim - 0.75f) / 0.25f)
                        scaleX = 0.85f + 0.15f * anim
                        scaleY = 0.85f + 0.15f * anim
                    }
                    // اگر چند کلمه پشت‌هم کامل شد، کمی روی‌هم نیفتند
                    .padding(bottom = 32.dp * (laneIndex % 3))
                    .background(Color(0xFF2D3436).copy(alpha = 0.92f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = fly.text,
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp // v2.05 — دو سایز بزرگ‌تر و بدون فونت دستنویس
                    ),
                    maxLines = 2
                )
            }
        }
    }
}

// ═══════════════════════════ دیالوگ چت رقابت ═══════════════════════════

@Composable
private fun DuelChatDialog(dm: DuelManager, onDismiss: () -> Unit) {
    var input by remember { mutableStateOf("") }
    val wordCount = dm.countWords(input)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "💬 چت با ${dm.oppName.ifBlank { "حریف" }}",
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "هر ۳۰ ثانیه یک پیام می‌توانید بدهید و نهایتاً ۲۰ کلمه",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        )
                    )
                }
                // v2.24 — خاموش/روشن‌کردن چت به انتخاب کاربر
                TextButton(onClick = {
                    SoundManager.playClick()
                    dm.setChatOff(!dm.chatOff)
                }) {
                    Text(
                        text = if (dm.chatOff) "🔔 روشن کن" else "🔇 خاموش",
                        fontWeight = FontWeight.Bold,
                        color = if (dm.chatOff) DuelGreen else DuelOrange,
                    )
                }
            }
        },
        text = {
            Column(modifier = Modifier.height(300.dp)) {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(dm.chatLog) { m ->
                        val isMine = m.mine
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (isMine) Arrangement.Start else Arrangement.End
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(
                                        // رکورد ۱۰۴ — تم‌آگاه: در تم تاریک روی سطح دیالوگ
                                        if (isMine) DuelBlue.copy(alpha = 0.18f)
                                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Column(horizontalAlignment = if (isMine) Alignment.Start else Alignment.End) {
                                    Text(
                                        text = if (isMine) "شما" else m.from,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Black,
                                            color = if (isMine) DuelBlue else DuelGray
                                        )
                                    )
                                    Text(
                                        text = m.text,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = 16.sp // v2.05 — متن چت بزرگ‌تر
                                        )
                                    )
                                }
                            }
                        }
                    }
                    if (dm.chatLog.isEmpty()) {
                        item {
                            Text(
                                text = "هنوز پیامی رد و بدل نشده — سلام کنید! 👋",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                if (dm.chatOff) {
                    // v2.24 — چت خاموش: پیام حریف نمایش داده نمی‌شود و ارسال قفل است
                    Text(
                        text = "🔇 چت خاموش است — پیام‌های حریف نمایش داده نمی‌شود.\nبا دکمهٔ «🔔 روشن کن» دوباره فعالش کنید.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            fontWeight = FontWeight.Medium,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it.take(240) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        placeholder = {
                            Text("پیام شما…")
                        },
                        supportingText = {
                            Text(
                                text = "${wordCount.toString().toPersianDigits()}/۲۰ کلمه" +
                                        if (dm.chatCooldownLeft > 0)
                                            " • ${dm.chatCooldownLeft.toString().toPersianDigits()} ثانیه تا پیام بعدی"
                                        else "",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (wordCount > DuelManager.CHAT_MAX_WORDS) DuelRed
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                )
                            )
                        }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val canSend = dm.chatCooldownLeft <= 0 && input.isNotBlank() &&
                            wordCount <= DuelManager.CHAT_MAX_WORDS
                    Button(
                        onClick = {
                            if (DuelManager.sendChat(input)) {
                                input = ""
                            }
                        },
                        enabled = canSend,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = DuelBlue)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "ارسال",
                            tint = Color.White
                        )
                    }
                }
                }   // پایان elseِ چت‌خاموش (v2.24)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("بستن")
            }
        },
        shape = RoundedCornerShape(20.dp)
    )
}

// ═══════════════════════════ انتخاب ایموجی ═══════════════════════════

@Composable
private fun DuelEmojiPickerDialog(dm: DuelManager, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "😀 ارسال ایموجی",
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "هر ۵ ثانیه یک‌بار می‌توانید ایموجی بفرستید",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    )
                )
            }
        },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.height(220.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(DuelManager.EMOJIS) { emoji ->
                    val enabled = dm.emojiCooldownLeft <= 0
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .alpha(if (enabled) 1f else 0.35f)
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable(enabled = enabled) {
                                if (DuelManager.sendEmoji(emoji)) {
                                    onDismiss()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = emoji, fontSize = 28.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("بستن")
            }
        },
        shape = RoundedCornerShape(20.dp)
    )
}

// ═══════════════════════════ دیالوگ نتیجه رقابت ═══════════════════════════

@Composable
private fun DuelResultDialog(
    viewModel: PuzzleViewModel,
    onRematch: () -> Unit,
    onBack: () -> Unit,
    onContinueSolo: () -> Unit = {}
) {
    val dm = DuelManager
    val result = dm.result ?: return
    // رکورد ۹۵ — تکمیل جدول (finish/complete) دیگر برد/باخت نیست: جشن مشترکِ
    // «آفرین! جدول تکمیل شد — هردوی شما ۱۰۰ امتیاز اضافه گرفتید» برای هر دو بازیکن.
    val tableCompleted = dm.endReason == "finish" || dm.endReason == "complete"
    // v2.63 — بند ۳: پایانِ «لغو» (لِفت/قطعِ طرفِ جلو، بازیِ زیر ۲ دقیقه یا قطعِ هردو)
    val cancelled = dm.endReason == "cancel"
    val (emoji, title, tint) = when {
        cancelled -> Triple("🚩", "رقابت لغو شد", DuelGray)
        tableCompleted -> Triple("🎉", "آفرین! جدول تکمیل شد", DuelGreen)
        // v2.63 — بند ۳: پیام صریح به‌جای «رقیب تسلیم شد» — دقیقاً بگو چه اتفاقی افتاده
        result == DuelManager.EndResult.WIN && dm.endReason == "leave" ->
            Triple("🎉", "حریف لِفت داد — شما برنده شدید!", DuelGreen)
        result == DuelManager.EndResult.WIN && dm.endReason == "disconnect" ->
            Triple("🎉", "حریف قطع شد — شما برنده شدید!", DuelGreen)
        result == DuelManager.EndResult.WIN ->
            Triple("🏆", "آفرین! بردید", DuelGreen)
        result == DuelManager.EndResult.LOSE -> Triple("😔", "این‌بار باختید", DuelRed)
        else -> Triple("🤝", "مساوی شدید", DuelGray)
    }
    val reasonText = when (dm.endReason) {
        "finish" -> "جدول کامل شد!"
        "complete" -> "کل جدول حل شد!"
        "time" -> "زمان ۱۰ دقیقه تمام شد"
        // v2.63 — بند ۳: متن صریح «لِفت/قطع شد، شما برنده شدید» (فقط برای طرفِ مانده)
        "leave" -> if (result == DuelManager.EndResult.WIN)
            "حریف رقابت را ترک کرد (لِفت) و طبق قوانین بازی، شما برنده شدید"
        else "شما رقابت را ترک کردید"
        "disconnect" -> if (result == DuelManager.EndResult.WIN)
            "اتصال حریف قطع شد و طبق قوانین بازی، شما برنده شدید"
        else "اتصال شما قطع شد"
        "cancel" -> "بازی لغو شد و هیچ امتیازی برای هردو ثبت نشد " +
            "(لِفت/قطعِ طرفِ جلو، بازیِ زیر ۲ دقیقه، یا قطعِ هر دو طرف)"
        else -> ""
    }

    AlertDialog(
        onDismissRequest = { /* باید دکمه بزند */ },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(text = emoji, fontSize = 46.sp)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Black,
                        color = tint,
                    )
                )
            }
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // رکورد ۹۵ — چیپ‌های امتیاز: عدد درشت + برچسب؛ برنده با حاشیهٔ پررنگ
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DuelScoreChip(
                        label = "شما",
                        value = dm.serverMyScore,
                        color = DuelBlue,
                        winner = !tableCompleted && result == DuelManager.EndResult.WIN
                    )
                    Text(
                        text = "—",
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    )
                    DuelScoreChip(
                        label = "حریف (${dm.oppName})",
                        value = dm.oppScore,
                        color = DuelOrange,
                        winner = !tableCompleted && result == DuelManager.EndResult.LOSE
                    )
                }
                if (tableCompleted && dm.pointsAwarded > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "⭐ هردوی شما ${dm.pointsAwarded.toString().toPersianDigits()} امتیاز اضافه گرفتید",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Black,
                            color = DuelGreen,
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "پاداش تکمیل جدول در رقابت آنلاین — برای هر دو بازیکن",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (result == DuelManager.EndResult.WIN && dm.pointsAwarded > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "🎉 شما ${dm.pointsAwarded.toString().toPersianDigits()} امتیاز گرفتید!",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Black,
                            color = DuelGreen,
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "طبق محاسبهٔ سرور: دوبرابر حروف درست + پاداش برد",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (result == DuelManager.EndResult.LOSE && dm.pointsAwarded > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${dm.pointsAwarded.toString().toPersianDigits()} امتیاز برای حروف درست شما ثبت شد",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "طبق محاسبهٔ سرور",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (result == DuelManager.EndResult.DRAW && dm.pointsAwarded > 0) {
                    // رکورد ۱۱۸ — مساوی هم امتیاز حروف درست دارد (سرور به هر دو می‌دهد)
                    // قبلاً این شاخه اصلاً وجود نداشت و جایزه فقط ثبت نمی‌شد/نمایش داده نمی‌شد
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "🤝 ${dm.pointsAwarded.toString().toPersianDigits()} امتیاز برای حروف درست شما ثبت شد",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "طبق محاسبهٔ سرور",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (reasonText.isNotBlank()) {
                    Text(
                        text = reasonText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        )
                    )
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // v2.63 — بند ۳: «ادامه به تنهایی» — بعد از لِفت/قطع/لغو، همان جدول را
                // بدون حریف به‌صورت عادی ادامه بده (به‌جای خروج کامل از بازی)
                if (dm.endReason in listOf("leave", "disconnect", "cancel")) {
                    OutlinedButton(
                        onClick = onContinueSolo,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("🎲 ادامه به تنهایی", fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    onClick = onRematch,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DuelRed)
                ) {
                    Text(
                        "⚔️ رقابت دوباره",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("بازگشت")
            }
        },
        shape = RoundedCornerShape(22.dp)
    )
}

/** رکورد ۹۵ — چیپ امتیاز در پنجرهٔ نتیجه: عدد درشت + برچسب؛ برنده با حاشیهٔ پررنگ */
@Composable
private fun DuelScoreChip(label: String, value: Int, color: Color, winner: Boolean) {
    Row(
        modifier = Modifier
            .background(
                color.copy(alpha = if (winner) 0.22f else 0.12f),
                RoundedCornerShape(14.dp)
            )
            .border(
                if (winner) 2.dp else 1.dp,
                color.copy(alpha = if (winner) 1f else 0.5f),
                RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = value.toString().toPersianDigits(),
            fontSize = 22.sp,
            fontWeight = FontWeight.Black,
            color = color
        )
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = color.copy(alpha = 0.85f)
        )
    }
}

// ═══════════════════════════ گیت قوانین (v2.13) ═══════════════════════════

/**
 * پنجرهٔ قوانین قبل از ورود به رقابت — هر بار نمایش داده می‌شود مگر کاربر
 * تیک «دیگر نشان نده» را بزند (در prefs با کلید rules_suppressed_v1).
 */
@Composable
fun DuelRulesGateDialog(onProceed: () -> Unit, onDismiss: () -> Unit) {
    var dontShow by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = "📜 قوانین رقابت",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DuelRuleRow("⏱", "۱۰ دقیقه وقت دارید")
                DuelRuleRow("🏆", "برنده کسی است که حروف درست بیشتری زده باشد")
                DuelRuleRow("🎯", "امتیاز: برنده دوبرابر حروف درست + ۳۰ برد • تکمیل جدول: هر دو ۱۰۰ امتیاز")
                DuelRuleRow("🟥", "خانه‌هایی که حریف درست حل می‌کند با پس‌زمینهٔ قرمز مشخص می‌شوند — با خانه‌های اشتباهِ خودتان اشتباه نگیرید")
                DuelRuleRow("🚫", "دکمهٔ راهنمایی وجود ندارد — همه‌چیز به توان خودتان است")
                DuelRuleRow("💬", "چت با حریف: هر ۳۰ ثانیه یک پیام، حداکثر ۲۰ کلمه")
                DuelRuleRow("😀", "ایموجی: هر ۵ ثانیه یک‌بار")
                DuelRuleRow("📶", "وسط رقابت قطع نشوید؛ ${DuelManager.DISCONNECT_GRACE_S.toString().toPersianDigits()} ثانیه بعد از قطعی، باخت حساب می‌شود")
                DuelRuleRow("📨", "می‌توانید از فهرست آنلاین‌ها حریف را دعوت کنید؛ اگر دعوت کسی را رد کنید، تا پایان امروز از فهرست دعوت خارج می‌شوید")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = dontShow, onCheckedChange = { dontShow = it })
                    Text(
                        text = "دیگر نشان نده",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        },
        confirmButton = {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Button(
                    onClick = {
                        SoundManager.playClick()
                        if (dontShow) DuelManager.suppressRules()
                        onProceed()
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DuelRed)
                ) {
                    Text(
                        text = "بزن بریم! ⚔️",
                        color = Color.White,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }
    )
}

// ═══════════════════════════ صفحهٔ انتخاب حریف (v2.13) ═══════════════════════════

/**
 * لابی رقابت: فهرست کاربران آنلاین با عکس پروفایل + گزینهٔ «دعوت کنید»
 * (دعوت فقط با انتخاب یک نفر از لیست فعال می‌شود؛ رکورد ۱۰۵ — بدون رقیب تصادفی). دعوت به‌صورت
 * پنجرهٔ نوتیفیکیشن برای کاربر مقابل می‌آید؛ پذیرش → رقابت، رد → فرستنده باخبر
 * می‌شود و کاربرِ ردکننده تا پایان امروز از فهرست‌ها حذف می‌شود (سمت سرور).
 */
@Composable
fun DuelPickerScreen(viewModel: PuzzleViewModel) {
    val dm = DuelManager
    var selectedDevice by remember { mutableStateOf<String?>(null) }

    // عمر لابی = عمر این صفحه (جز وقتی بازی دعوتی در جریان است)
    DisposableEffect(Unit) {
        dm.enterLobby()
        onDispose { dm.onLeftPicker() }
    }

    // دعوت پذیرفته شد و پل آماده شد → ناوبری سراسری در AppContent انجام می‌شود (v2.24)
    // کاربرِ انتخاب‌شده از لیست رفت (خروج/در رقابت) → انتخاب باطل
    LaunchedEffect(dm.lobbyUsers) {
        val sel = selectedDevice
        if (sel != null && dm.lobbyUsers.none { it.device == sel }) selectedDevice = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        // نوار بالا
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    SoundManager.playClick()
                    viewModel.navigateTo(Screen.DUEL_ENTRY)
                },
                modifier = Modifier
                    .size(44.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "بازگشت",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "🎯 انتخاب حریف",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black)
            )
            Spacer(modifier = Modifier.size(44.dp))
        }

        Spacer(modifier = Modifier.height(14.dp))

        // نوار وضعیت لابی
        val statusText = when (dm.lobbyPhase) {
            DuelManager.LobbyPhase.CONNECTING -> "🔄 در حال اتصال به لابی…"
            DuelManager.LobbyPhase.IDLE ->
                if (dm.lobbyNote.isNotBlank()) "⚠️ ${dm.lobbyNote}" else "🔄 در حال اتصال…"
            // v2.61 — وضعیت جستجوی خودکار («تلاش ۲ از ۵…»)
            DuelManager.LobbyPhase.AUTO_SEARCHING ->
                dm.autoStatus.ifBlank { "🔍 در حال جستجوی خودکار حریف…" }
            else -> "👥 ${(dm.lobbyUsers.size + 1).toString().toPersianDigits()} نفر آنلاین — از لیست انتخاب کنید و دعوت بدهید"
        }
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                color = if (dm.lobbyPhase == DuelManager.LobbyPhase.IDLE) DuelRed else DuelBlue
            ),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        // رکورد ۸۵ — تبلیغ همسان از صفحهٔ ورود رقابت به اینجا منتقل شد؛ موقعیتش
        // هر بار رندوم است (یک‌دفعه بالای فهرست، یک‌دفعه پایین آن) و چون فقط
        // عنصری مستقل بین بلوک‌هاست، انتخاب حریف را هیچ‌وقت به‌هم نمی‌زند.
        val adOnTop = remember { kotlin.random.Random.nextBoolean() }
        if (adOnTop) {
            OnlineNativeBanner()
            Spacer(modifier = Modifier.height(10.dp))
        }

        // فهرست آنلاین‌ها
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f), RoundedCornerShape(16.dp)),
            contentPadding = PaddingValues(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (dm.lobbyPhase == DuelManager.LobbyPhase.IN_LOBBY && dm.lobbyUsers.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 42.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(text = "🌙", fontSize = 40.sp)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "فعلاً کسی در لابی نیست",
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "از فهرست حریف‌ها یکی را انتخاب و «دعوت کنید» را بزنید؛\nیا بعداً برگردید تا آنلاین‌ها را ببینید.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            ),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            items(dm.lobbyUsers, key = { it.device }) { u ->
                LobbyUserRow(
                    user = u,
                    selected = selectedDevice == u.device,
                    onClick = {
                        SoundManager.playClick()
                        // v2.24 — کاربر در رقابت قابل انتخاب نیست
                        if (!u.busy) {
                            selectedDevice = if (selectedDevice == u.device) null else u.device
                        }
                    }
                )
            }
        }

        // بازخورد دعوت خروجی
        if (dm.inviteFeedback.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = dm.inviteFeedback,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = DuelOrange
                ),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        }

        // رکورد ۸۵ — موقعیت پایینِ تبلیغ (نیمهٔ رندوم)
        if (!adOnTop) {
            Spacer(modifier = Modifier.height(10.dp))
            OnlineNativeBanner()
            Spacer(modifier = Modifier.height(10.dp))
        }

        when {
            // v2.61 — جستجوی خودکار در جریان: وضعیت + توقف
            dm.lobbyPhase == DuelManager.LobbyPhase.AUTO_SEARCHING -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = dm.autoStatus.ifBlank { "🔍 در حال جستجوی حریف… تلاش ۱ از ۵" },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            SoundManager.playClick()
                            dm.stopAutoMatch(silent = true)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DuelRed)
                    ) {
                        Text(text = "⏹ توقف جستجوی خودکار", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            dm.lobbyPhase == DuelManager.LobbyPhase.INVITING -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "⏳ در انتظار پاسخ…",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            SoundManager.playClick()
                            dm.cancelInvite()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DuelRed)
                    ) {
                        Text(text = "✕ لغو درخواست", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            else -> {
                // v2.61 — ستون: ردیف دعوت/پروفایل + دکمهٔ «انتخاب خودکار» زیرش
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // رکورد ۱۰۵ — دکمهٔ «رقیب تصادفی» به‌طور کامل حذف شد (درخواست کاربر):
                    // مسیر رقابت فقط انتخاب حریف از لیست + دعوت است.
                    // دعوت کنید — فقط با انتخاب یک نفر از لیست فعال می‌شود
                    val sel = selectedDevice
                    Button(
                        onClick = {
                            SoundManager.playClick()
                            sel?.let { dm.inviteSelected(it, viewModel.duelCandidateIds()) }
                        },
                        enabled = sel != null && dm.lobbyPhase == DuelManager.LobbyPhase.IN_LOBBY,
                        modifier = Modifier
                            .weight(1f)
                            .height(60.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DuelBlue,
                            disabledContainerColor = DuelBlue.copy(alpha = 0.35f)
                        )
                    ) {
                        Text(
                            text = if (sel == null) "📨 دعوت کنید"
                            else "📨 دعوت «${dm.lobbyUsers.firstOrNull { it.device == sel }?.name ?: "حریف"}»",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }
                    // ③ رکورد ۱۰۲ — مشاهدهٔ پروفایل: تا وقتی بازیکنی از لیست انتخاب نشده
                    // غیرفعال است؛ با بازکردن پروفایل، دکمهٔ «بازگشت» (اپ یا بک گوشی)
                    // به همین لیست رقابت آنلاین برمی‌گردد (from = DUEL_PICKER)
                    Button(
                        onClick = {
                            SoundManager.playClick()
                            sel?.let { viewModel.openPublicProfile(it, Screen.DUEL_PICKER) }
                        },
                        enabled = sel != null,
                        modifier = Modifier
                            .weight(1f)
                            .height(60.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DuelPurple,
                            disabledContainerColor = DuelPurple.copy(alpha = 0.35f)
                        )
                    ) {
                        Text(
                            text = if (sel == null) "👁 مشاهدهٔ پروفایل"
                            else "👁 پروفایل «${dm.lobbyUsers.firstOrNull { it.device == sel }?.name ?: "حریف"}»",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                // v2.61 — «انتخاب خودکار»: سرور بین برترین‌های زیاد-قبول-کنندهٔ آنلاین رندومِ
                // وزنی انتخاب می‌کند و دعوت می‌فرستد (تا ۵ تلاش؛ بدون مزاحمت برای یک نفر)
                OutlinedButton(
                    onClick = {
                        SoundManager.playClick()
                        selectedDevice = null
                        dm.startAutoMatch(viewModel.duelCandidateIds())
                    },
                    enabled = dm.lobbyPhase == DuelManager.LobbyPhase.IN_LOBBY,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DuelPurple)
                ) {
                    Text(
                        text = "⚡ انتخاب خودکار — بهترین حریفِ آنلاین پیدا می‌شود",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                }
            }
        }
    }

    // دیالوگ‌های یک‌بارهٔ انتخاب خودکار (v2.61)
    if (dm.autoEvent.isNotBlank()) {
        val ev = dm.autoEvent
        val pair = when (ev) {
            "finished" -> "🔍 حریفی پیدا نشد" to "فعلاً کسی پیدا نشد.\nدوباره جستجو کنم؟"
            "low_online" -> "👥 افراد آنلاین کم است" to
                    "تعداد افراد آنلاین خیلی کم است — ممکن است حریفی پیدا نشود."
            "unsupported" -> "⚡ هنوز فعال نیست" to
                    "انتخاب خودکار بعد از به‌روزرسانی سرور فعال می‌شود؛\nفعلاً می‌توانید از دعوتِ دستی استفاده کنید."
            else -> "⏹ جستجو متوقف شد" to "جستجوی خودکار ناتمام ماند."
        }
        AlertDialog(
            onDismissRequest = { dm.clearAutoEvent() },
            title = { Text(text = pair.first, fontWeight = FontWeight.Black) },
            text = {
                Text(
                    text = pair.second,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    SoundManager.playClick()
                    dm.clearAutoEvent()
                    if (ev == "finished") dm.continueAutoMatch()
                }) {
                    Text(
                        text = if (ev == "finished") "🔁 ادامهٔ جستجو" else "باشه",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                if (ev == "finished") {
                    TextButton(onClick = {
                        SoundManager.playClick()
                        dm.clearAutoEvent()
                    }) { Text(text = "فعلاً نه") }
                }
            }
        )
    }

    // پنجرهٔ نوتیفیکیشن دعوت ورودی — v2.24 به‌صورت سراسری در AppContent رندر می‌شود
    // (دعوت هر جای اپ می‌رسد، نه فقط داخل صفحهٔ انتخاب حریف)
    DuelAdminWarnDialog(dm)
}

@Composable
private fun LobbyUserRow(
    user: DuelManager.LobbyUser,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bmp = remember(user.avatarB64) {
        DuelManager.decodeAvatarB64(user.avatarB64)?.asImageBitmap()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                when {
                    // رکورد ۱۰۴ — تم‌آگاه: در تم تاریک تینت آلفای رنگی به‌جای تینت روشن ثابت
                    selected -> DuelBlue.copy(alpha = 0.2f)
                    user.busy -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    // رکورد ۸۹ — خواهان رقابت: زمینهٔ بنفش
                    user.willing -> DuelPurple.copy(alpha = 0.16f)
                    else -> MaterialTheme.colorScheme.surface
                }
            )
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = when {
                    selected -> DuelBlue
                    // رکورد ۸۹ — قاب بنفش برای خواهان رقابت
                    user.willing -> DuelPurple.copy(alpha = 0.7f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                shape = RoundedCornerShape(14.dp)
            )
            .clickable { if (!user.busy) onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = "عکس ${user.name}",
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .border(
                        1.5.dp,
                        if (user.willing) DuelPurple.copy(alpha = 0.6f) else DuelBlue.copy(alpha = 0.6f),
                        CircleShape
                    ),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "👤", fontSize = 20.sp)
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = user.name,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = when {
                    // v2.63 — بند ۴: کاربرِ در جستجو کمرنگ نمی‌شود (فقط واقعاً در رقابت)
                    user.busy && !user.searching -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    // رکورد ۸۹ — نام بنفش برای خواهان رقابت
                    user.willing -> DuelPurple
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
            // v2.24 — وضعیت واقعی: در رقابت (تصادفی/دعوتی) یا آماده — رکورد ۸۹: خواهان رقابت
            // v2.63 — بند ۴: اولویت با «در جستجوی رقیب» (صف/جستجوی خودکار) تا کسی که
            // فقط دارد دنبال حریف می‌گردد «در رقابت» نشان داده نشود
            Text(
                text = when {
                    user.searching -> "🔍 در جستجوی رقیب"
                    user.busy -> "⚔️ الان در رقابت است"
                    user.willing -> "🟣 خواهان رقابت — آنلاین"
                    else -> "🟢 آنلاین — آمادهٔ رقابت"
                },
                fontSize = 12.sp,
                color = when {
                    user.searching -> DuelBlue
                    user.busy -> DuelOrange
                    user.willing -> DuelPurple
                    else -> DuelGreen
                },
                fontWeight = FontWeight.Bold
            )
        }
        if (selected) {
            Text(
                text = "✔ انتخاب شد",
                color = DuelBlue,
                fontWeight = FontWeight.Black,
                fontSize = 12.sp
            )
        }
    }
}

// ═══════════════════════════ پنجرهٔ دعوت ورودی (v2.13) ═══════════════════════════

/**
 * «نوتیفیکیشن» دعوت رقابت — پنجرهٔ ۳۰ ثانیه‌ای با عکس و نام فرستنده.
 * رکورد ۱۱۱ — قبول → رقابت؛ ردِ ساده → فقط همین دعوت بسته می‌شود (بدون هیچ
 * محرومیت — دیگر حذف از فهرست دعوت دیگران ندارد)؛ گزینهٔ قرمزِ «امروز تمایلی
 * به رقابت با این کاربر رو ندارم» → فقط همان دعوت‌کننده تا پایان امروز بلاک
 * می‌شود (مسدودسازی جفتی سمت سرور).
 */
@Composable
fun DuelIncomingInviteDialog(dm: DuelManager, onAcceptIds: () -> List<String>) {
    val inv = dm.incomingInvite ?: return
    var secondsLeft by remember(inv.id) { mutableStateOf(30) }

    // شمارش معکوس محلی — سرور هم در ۳۰ ثانیه invite_gone می‌فرستد
    LaunchedEffect(inv.id) {
        while (secondsLeft > 0) {
            kotlinx.coroutines.delay(1000)
            secondsLeft--
        }
        if (dm.incomingInvite?.id == inv.id) dm.dismissIncomingInvite()
    }

    val bmp = remember(inv.avatarB64) {
        dm.decodeAvatarB64(inv.avatarB64)?.asImageBitmap()
    }

    AlertDialog(
        onDismissRequest = { dm.dismissIncomingInvite() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = "⚔️ دعوت به رقابت!",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = "عکس ${inv.fromName}",
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .border(2.dp, DuelOrange, CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = "👤", fontSize = 30.sp)
                    }
                }
                Text(
                    text = "«${inv.fromName}» به رقابت دعوتتان کرد!",
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "⌛ ${secondsLeft.toString().toPersianDigits()} ثانیه",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = DuelRed,
                        fontWeight = FontWeight.Bold
                    )
                )
                // رکورد ۱۱۱ — توضیح جدید: ردِ ساده فقط همین دعوت را می‌بندد و در فهرست
                // حریف‌ها می‌مانید؛ گزینهٔ قرمز فقط همین کاربر را برای امروز بلاک می‌کند
                Text(
                    text = "با «امروز تمایلی به رقابت ندارم» فقط همین دعوت بسته می‌شود و در فهرست حریف‌ها می‌مانید؛ با گزینهٔ قرمز، این کاربر تا پایان امروز نمی‌تواند دوباره به شما دعوت بفرستد.",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    ),
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            SoundManager.playClick()
                            dm.acceptIncomingInvite(onAcceptIds())
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DuelGreen)
                    ) {
                        Text(text = "✅ قبول", color = Color.White, fontWeight = FontWeight.Black)
                    }
                    // رکورد ۱۱۱ — ردِ ساده: فقط همین دعوت؛ دیگر حذف از فهرست دعوت دیگران ندارد
                    Button(
                        onClick = {
                            SoundManager.playClick()
                            dm.rejectIncomingInvite()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Text(
                            text = "امروز تمایلی به رقابت ندارم",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                // رکورد ۱۱۱ — ردِ این کاربر خاص: قرمز و درشت؛ فقط همین دعوت‌کننده تا پایان
                // امروز بلاک می‌شود (بقیهٔ کاربران همچنان می‌توانند دعوت بدهند)
                Button(
                    onClick = {
                        SoundManager.playClick()
                        dm.rejectIncomingInvite(blockUser = true)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DuelRed.copy(alpha = 0.14f),
                        contentColor = DuelRed
                    )
                ) {
                    Text(
                        text = "امروز تمایلی به رقابت با این کاربر رو ندارم",
                        color = DuelRed,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    )
}