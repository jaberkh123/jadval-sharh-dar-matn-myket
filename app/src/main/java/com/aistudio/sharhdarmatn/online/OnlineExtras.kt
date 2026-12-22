package com.aistudio.sharhdarmatn.online

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.sharhdarmatn.BuildConfig
import com.aistudio.sharhdarmatn.ui.SoundManager
import com.aistudio.sharhdarmatn.ui.toPersianDigits

// پالت چهاررنگ بخش‌های اجتماعی — همان پالت بزرگسال (رکورد ۹۹) — عمومی برای
// استفاده در منوی DuelEntryScreen هم
val SocialGold = Color(0xFFC49A45)
val SocialBlue = Color(0xFF2A6B5C)
val SocialDeep = Color(0xFF123F36)

/** ردیف منوی صفحهٔ رقابت آنلاین — همان شکل ردیف‌های صفحهٔ اول بزرگسال */
@Composable
fun OnlineMenuRow(icon: String, title: String, subtitle: String, tint: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tint.copy(alpha = 0.10f))
            .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .clickable { SoundManager.playClick(); onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = icon, fontSize = 22.sp)
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                color = tint
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
        Text(text = "‹", fontSize = 26.sp, color = tint.copy(alpha = 0.6f))
    }
}

/**
 * پروفایل من در بخش رقابت آنلاین — پورت ProfileScreen بزرگسال:
 * هدر بازگشت‌دار + کارت آواتار/نام/بیو + پیام‌های من + قفسهٔ مدال +
 * ویترین افتخارات سرور + آمار رقابت + شناسهٔ دستگاه (v3.3.0).
 */
@Composable
fun ProfileScreenOnline(viewModel: PuzzleViewModel) {
    val am = AccountingManager
    val sm = SocialManager
    val dm = DuelManager
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        am.triggerSync()
        sm.refreshMySocial()
        dm.refreshStats()
        dm.fetchMyAvatar()
        sm.onProfileOpened()
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { sm.onProfileClosed() }
    }

    val myAvatarBitmap = remember(dm.myAvatarB64, dm.avatarTick) {
        dm.decodeAvatarB64(dm.myAvatarB64)
    }
    val avatarBmp = remember(myAvatarBitmap) { myAvatarBitmap?.asImageBitmap() }
    var showAvatarViewer by remember { mutableStateOf(false) }   // v3.3.0 — عکس تمام‌صفحه
    var showNickDialog by remember { mutableStateOf(false) }
    var showBioDialog by remember { mutableStateOf(false) }
    var nickInput by remember(showNickDialog) { mutableStateOf(am.nickname) }
    var bioInput by remember(showBioDialog) { mutableStateOf(sm.myBio) }
    var toastMsg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toastMsg) {
        toastMsg?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            toastMsg = null
        }
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            dm.uploadAvatar(context, uri) { okUp, msg ->
                toastMsg = msg.ifBlank { if (okUp) "✅ عکس پروفایل ذخیره شد" else "⚠️ ذخیرهٔ عکس ناموفق بود" }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        // هدر با بازگشت → خانهٔ بخش رقابت (همان الگوی بزرگسال)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    SoundManager.playClick()
                    viewModel.navigateTo(Screen.HOME)
                },
                modifier = Modifier
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.surface, shape = CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), CircleShape)
            ) {
                Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت")
            }
            Text(
                text = "پروفایل من",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold, color = SocialBlue
                )
            )
            Box(modifier = Modifier.size(48.dp))
        }
        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ── کارت آواتار + نام + بیو ──
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SocialBlue.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                    .border(1.dp, SocialBlue.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clickable {
                            SoundManager.playClick()
                            // v3.3.0 — با عکس: نمایشگر تمام‌صفحه؛ بدون عکس: انتخاب از گالری
                            if (avatarBmp != null) showAvatarViewer = true
                            else if (dm.isAvatarBusy) Toast.makeText(context, "لطفاً صبر کنید…", Toast.LENGTH_SHORT).show()
                            else pickImage.launch("image/*")
                        }
                ) {
                    if (avatarBmp != null) {
                        Image(
                            bitmap = avatarBmp,
                            contentDescription = "عکس پروفایل شما",
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .border(2.dp, SocialBlue, CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surface, CircleShape)
                                .border(1.5.dp, SocialBlue.copy(alpha = 0.5f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Text(text = "👤", fontSize = 30.sp) }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(24.dp)
                            .background(SocialBlue, CircleShape)
                            .border(1.5.dp, Color.White, CircleShape)
                            .clickable {
                                SoundManager.playClick()
                                if (dm.isAvatarBusy) Toast.makeText(context, "لطفاً صبر کنید…", Toast.LENGTH_SHORT).show()
                                else pickImage.launch("image/*")
                            },
                        contentAlignment = Alignment.Center
                    ) { Text(text = "📷", fontSize = 11.sp) }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "📷 برای تغییر عکس روی دوربین بزنید • با عکس، تپ = دیدن کامل",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = am.nickname,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                        modifier = Modifier.weight(1f),
                        maxLines = 1
                    )
                    TextButton(onClick = { showNickDialog = true }) {
                        Text(text = "ویرایش نام", color = SocialBlue, fontWeight = FontWeight.Bold)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = sm.myBio.ifBlank { "چیزی دربارهٔ خودتان بنویسید…" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (sm.myBio.isBlank()) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showBioDialog = true }) {
                        Text(text = "بیو", color = SocialBlue, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // ── v3.3.0 — ردیف «پیام‌های من» (مثل بزرگسال) ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SocialGold.copy(alpha = 0.10f))
                    .border(1.dp, SocialGold.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .clickable { SoundManager.playClick(); viewModel.navigateTo(Screen.MESSAGES) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "✉️", fontSize = 20.sp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "پیام‌های من",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black),
                        color = SocialGold
                    )
                    Text(
                        text = "پیام‌های دریافتی از بازیکنان و مدیر",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                Text(text = "‹", fontSize = 26.sp, color = SocialGold.copy(alpha = 0.6f))
            }

            // ── v3.3.0 — قفسهٔ مدال‌ها (موتور محلی پورت‌شده از بزرگسال) ──
            MedalShelfCard(
                progress = am.progressForMedals(),
                englishSolved = am.englishSolved(),
                puzzlesSolved = am.puzzlesSolved()
            )

            // ── v3.3.0 — ویترین افتخارات سرور (ماسک + مدال‌های ویژه) ──
            PublicMedalShowcase(
                mask = sm.myMedalsMask,
                rankName = sm.myRankName,
                serverMedals = sm.myCustomMedals,
                title = "مدال‌های من",
                isMine = true
            )

            // ── آمار رقابت ──
            val st = dm.stats
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SocialGold.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                SocialStatCell("🏅", "برد", st?.wins ?: 0, Color(0xFF2E7D32))
                SocialStatCell("💔", "باخت", st?.losses ?: 0, Color(0xFFC62828))
                SocialStatCell("🤝", "مساوی", st?.draws ?: 0, Color(0xFF616161))
            }

            // ── شناسهٔ دستگاه (برای پشتیبانی) ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .clickable {
                        val dev = AccountingManager.getDeviceId()
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("device_id", dev))
                        Toast.makeText(context, "شناسهٔ دستگاه کپی شد", Toast.LENGTH_SHORT).show()
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "🆔", fontSize = 18.sp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "تپ برای کپی شناسهٔ دستگاه",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    // دیالوگ ویرایش نام
    if (showNickDialog) {
        AlertDialog(
            onDismissRequest = { showNickDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            title = { Text("نام نمایشی", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = nickInput,
                    onValueChange = { nickInput = it.take(24) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("مثلاً استاد جدول") }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val n = nickInput.trim().ifBlank { "جدول‌باز" }
                        am.updateNickname(n)
                        nickInput = n
                        showNickDialog = false
                        toastMsg = "✅ نام ذخیره شد و در رتبه‌بندی هم عوض می‌شود"
                    }
                ) { Text("ذخیره", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showNickDialog = false }) { Text("انصراف") }
            }
        )
    }

    // دیالوگ بیو — همان جریان بزرگسال (SocialManager.setBio)
    if (showBioDialog) {
        AlertDialog(
            onDismissRequest = { showBioDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            title = { Text("دربارهٔ من", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = bioInput,
                    onValueChange = { bioInput = it.take(120) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                    placeholder = { Text("یک جملهٔ کوتاه دربارهٔ خودتان") }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        sm.setBio(bioInput.trim()) { okB, msgB ->
                            toastMsg = msgB.ifBlank { if (okB) "✅ بیو ذخیره شد" else "⚠️ ذخیرهٔ بیو ناموفق بود" }
                        }
                        showBioDialog = false
                    }
                ) { Text("ذخیره", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showBioDialog = false }) { Text("انصراف") }
            }
        )
    }

    // v3.3.0 — نمایشگر تمام‌صفحهٔ عکس پروفایل خودم (مثل بزرگسال)
    if (showAvatarViewer && avatarBmp != null) {
        AvatarViewerDialog(
            deviceId = AccountingManager.getDeviceId(),
            initial = myAvatarBitmap,
            onDismiss = { showAvatarViewer = false }
        )
    }
}

@Composable
private fun SocialStatCell(icon: String, label: String, value: Int, tint: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = icon, fontSize = 22.sp)
        Text(
            text = value.toString().toPersianDigits(),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
            color = tint
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
    }
}

/** دیالوگ اعلام باگ — POST /api/v1/bug روی کانتینر شرح (همان مسیر بزرگسال) */
@Composable
fun BugReportDialog(onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = "🐞 اعلام باگ",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column {
                Text(
                    text = "مشکل یا پیشنهادتان را بنویسید — مستقیم برای تیم توسعه ارسال می‌شود.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(500) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 6,
                    placeholder = { Text("مثلاً: دکمهٔ شروع بعد از قطع اینترنت کار نمی‌کند…") }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (busy) return@Button
                    busy = true
                    PollManager.sendBug(text, BuildConfig.VERSION_NAME) { ok, msg ->
                        busy = false
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        if (ok) onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SocialDeep)
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Text("ارسال", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { if (!busy) onDismiss() }) { Text("انصراف") }
        }
    )
}
