package com.aistudio.sharhdarmatn.online

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.sharhdarmatn.ui.SoundManager
import com.aistudio.sharhdarmatn.ui.theme.PersianDisplayFontFamily
import com.aistudio.sharhdarmatn.ui.theme.PersianFontFamily
import com.aistudio.sharhdarmatn.ui.toPersianDigits

/**
 * پروفایل عمومی بازیکن (پورت کامل از جدول بزرگسال — رکوردهای ۹۱/۹۲/۹۹/۱۰۱/۱۰۵/۱۲۹):
 * آواتار کادردار + نمایشگر تمام‌صفحه، آمار، دکمهٔ رقابت/پیام/دوستی، ویترین
 * افتخارات (PublicMedalShowcase)، بیو، لایک/دیسلایک و دیوار نظرها.
 * ورود از همهٔ ردیف‌های کلیک‌پذیر (لیدربرد/دوستان/پیام‌ها/افراد آنلاین/…) با
 * openPublicProfile(device, from) — بازگشت به همان صفحهٔ مبدأ.
 */
@Composable
fun PublicProfileScreen(viewModel: PuzzleViewModel) {
    val sm = SocialManager
    val context = LocalContext.current
    // پالت چهاررنگ پروفایل: ‎#123F36 • ‎#2A6B5C • ‎#C49A45 • ‎#E8DCC4 (رکورد ۹۹)
    val gold = Color(0xFFC49A45)
    val green = Color(0xFF2A6B5C)
    val red = gold   // «قرمز» بیرون از پالت حذف شد — پیام/دیسلایک با طلایی

    var toastMsg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(toastMsg) {
        toastMsg?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            toastMsg = null
        }
    }

    // حالت پاسخ به نظر
    var replyTo by remember { mutableStateOf<SocialManager.CommentItem?>(null) }
    var commentInput by remember { mutableStateOf("") }
    // تأیید حذف/گزارش
    var pendingDelete by remember { mutableStateOf<SocialManager.CommentItem?>(null) }
    var pendingReport by remember { mutableStateOf<SocialManager.CommentItem?>(null) }
    var showAvatarViewer by remember { mutableStateOf(false) }   // عکس تمام‌صفحه

    // پیام خصوصی به صاحب پروفایل (رکورد ۹۱)
    var showDmDialog by remember { mutableStateOf(false) }
    var dmText by remember { mutableStateOf("") }

    val pf = sm.publicProfile

    // وضعیت دوستی با این بازیکن + فهرست دوستانش (رکورد ۹۹/۱۰۵)
    LaunchedEffect(pf?.uid) { pf?.let {
        sm.loadFriendStatus(it.uid)
        sm.loadFriendsOf(it.uid)
    } }
    var showFriendsOfDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    SoundManager.playClick()
                    viewModel.closePublicProfile()
                },
                modifier = Modifier
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.surface, shape = CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "بازگشت"
                )
            }
            Text(
                text = if (pf != null && !sm.isPublicLoading) "پروفایل ${pf.nickname}"
                       else "پروفایل بازیکن",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            )
            Box(modifier = Modifier.size(48.dp))
        }

        if (sm.isPublicLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator()
            }
            return@Column
        }
        if (pf == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "این پروفایل پیدا نشد — شاید بازیکن هنوز همگام‌سازی نکرده باشد",
                    fontFamily = PersianDisplayFontFamily,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    )
                )
            }
            return@Column
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            // آواتار بزرگ — تپ = دیدن عکس کامل
            var avatarBmp by remember(pf.uid, sm.avatarTick) { mutableStateOf(sm.cachedAvatar(pf.uid)) }
            LaunchedEffect(pf.uid) {
                sm.loadAvatar(pf.uid) { loaded -> if (loaded != null) avatarBmp = loaded }
            }
            // آمار در راست، آواتار کادردار بزرگ در چپ (رکورد ۹۱)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // آمار — فرزند اول = سمت راست (چیدمان RTL)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    ProfileStatRow(
                        emoji = "🧩", label = "جدول حل‌شده",
                        value = "${pf.stEasy + pf.stMedium + pf.stHard + pf.stVeryHard}".toPersianDigits()
                    )
                    ProfileStatRow(
                        emoji = "✍️", label = "کلمهٔ درست",
                        value = "${pf.stWords}".toPersianDigits()
                    )
                    ProfileStatRow(
                        emoji = "⚔️", label = "رقابت",
                        value = if (pf.duelTotal > 0)
                            "${pf.duelWins}".toPersianDigits() + " برد از " + "${pf.duelTotal}".toPersianDigits()
                        else "بدون رقابت"
                    )
                    ProfileStatRow(
                        emoji = "⭐", label = "امتیاز کلی",
                        value = "${pf.totalPoints}".toPersianDigits()
                    )
                    ProfileStatRow(
                        emoji = "🏅", label = "رتبهٔ کلی",
                        value = "${pf.rank}".toPersianDigits() + " از " + "${pf.totalUsers}".toPersianDigits()
                    )
                }
                // آواتار — کادر طلایی + بزرگ‌تر (۱۱۶dp)، تپ = عکس کامل
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(gold.copy(alpha = 0.10f), RoundedCornerShape(20.dp))
                        .border(3.dp, gold, RoundedCornerShape(20.dp))
                        .clickable(enabled = avatarBmp != null) { showAvatarViewer = true },
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarBmp != null) {
                        Image(
                            bitmap = avatarBmp!!.asImageBitmap(),
                            contentDescription = "عکس پروفایل",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = gold,
                            modifier = Modifier.size(52.dp)
                        )
                    }
                }
            }
            // نمایشگر تمام‌صفحهٔ عکس پروفایل بازیکن دیگر
            if (showAvatarViewer && avatarBmp != null) {
                AvatarViewerDialog(
                    deviceId = pf.uid,
                    initial = avatarBmp,
                    onDismiss = { showAvatarViewer = false }
                )
            }

            // ── دکمهٔ «رقابت» پروفایل: فقط وقتی این بازیکن آنلاین است فعال است (رکورد ۱۲۹) ──
            if (!pf.isMe) {
                val duelAllowedHere = OnlineHelpers.isDuelAllowedHere(AccountingManager.getDeviceId())
                val canChallenge = pf.online && duelAllowedHere &&
                        DuelManager.lobbyPhase == DuelManager.LobbyPhase.IN_LOBBY
                Button(
                    onClick = {
                        SoundManager.playClick()
                        when {
                            !duelAllowedHere ->
                                toastMsg = "⚔️ رقابت برای نسخهٔ اپ شما فعال نیست"
                            !pf.online ->
                                toastMsg = "این بازیکن الان آنلاین نیست 🌙"
                            DuelManager.lobbyPhase != DuelManager.LobbyPhase.IN_LOBBY -> {
                                // لابی قطع/سرد شده — اتصال دوباره؛ کاربر چند لحظه بعد دوباره می‌زند
                                DuelManager.enterLobby()
                                toastMsg = "در حال اتصال به لابی رقابت… چند لحظه دیگر دوباره بزنید"
                            }
                            else -> {
                                // دعوت مستقیم از پروفایل + رفتن به لابی برای دیدن وضعیت انتظار
                                DuelManager.inviteSelected(
                                    pf.uid, viewModel.duelCandidateIds()
                                )
                                viewModel.navigateTo(Screen.DUEL_PICKER)
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    enabled = canChallenge,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = green,
                        disabledContainerColor = green.copy(alpha = 0.35f)
                    )
                ) {
                    Text(
                        if (canChallenge) "⚔️ رقابت با این بازیکن"
                        else if (pf.online) "⚔️ رقابت — در حال اتصال لابی…"
                        else "⚔️ رقابت — این بازیکن آنلاین نیست 🌙",
                        fontFamily = PersianDisplayFontFamily,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            color = if (canChallenge) Color.White
                                    else Color.White.copy(alpha = 0.8f)
                        )
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // ── دکمهٔ پیام، بالای ویترین افتخارات (رکورد ۹۲) ──
            if (!pf.isMe) {
                Button(
                    onClick = {
                        SoundManager.playClick()
                        if (AccountingManager.totalPoints < 3000) {
                            toastMsg = "شما هنوز ۳۰۰۰ امتیاز ندارید"
                        } else {
                            dmText = ""
                            showDmDialog = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = red)
                ) {
                    Text(
                        "✉️ پیام به این بازیکن",
                        fontFamily = PersianDisplayFontFamily,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp,
                            color = Color.White
                        )
                    )
                }
            }

            // ── دکمهٔ دوستی (وضعیت‌دار) + دکمهٔ «دوستان» با شمارنده (رکورد ۹۹/۱۰۵) ──
            if (!pf.isMe) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                when (sm.profileFriendStatus) {
                    "friends" -> {
                        var showUnfriend by remember { mutableStateOf(false) }
                        OutlinedButton(
                            onClick = {
                                SoundManager.playClick()
                                showUnfriend = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = Color(0xFFC49A45)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.PersonRemove,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "حذف از دوستان",
                                fontFamily = PersianDisplayFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (showUnfriend) {
                            AlertDialog(
                                onDismissRequest = { showUnfriend = false },
                                containerColor = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(22.dp),
                                title = {
                                    Text(
                                        "حذف دوست؟",
                                        fontWeight = FontWeight.Black,
                                        fontFamily = PersianDisplayFontFamily
                                    )
                                },
                                text = {
                                    Text(
                                        "${pf.nickname} از فهرست دوستان شما حذف می‌شود.",
                                        fontFamily = PersianDisplayFontFamily
                                    )
                                },
                                confirmButton = {
                                    TextButton(onClick = {
                                        showUnfriend = false
                                        sm.removeFriend(pf.uid) { _, msg -> toastMsg = msg }
                                    }) {
                                        Text("حذف", color = Color(0xFFC49A45), fontWeight = FontWeight.Black)
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showUnfriend = false }) { Text("انصراف") }
                                }
                            )
                        }
                    }
                    "in_pending" -> {
                        Button(
                            onClick = {
                                SoundManager.playClick()
                                sm.respondFriendRequest(pf.uid, true) { _, msg -> toastMsg = msg }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2A6B5C))
                        ) {
                            AutoFitText(
                                text = "پذیرش دوستی",
                                modifier = Modifier.weight(1f),
                                maxFontSize = 15.sp,
                                minFontSize = 9.sp
                            )
                        }
                    }
                    "out_pending" -> {
                        OutlinedButton(
                            onClick = { SoundManager.playClick() },
                            enabled = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            AutoFitText(
                                text = "درخواست دوستی فرستاده شد ✓",
                                modifier = Modifier.weight(1f),
                                fontWeight = FontWeight.Bold,
                                maxFontSize = 13.sp,
                                minFontSize = 8.sp
                            )
                        }
                    }
                    else -> {
                        Button(
                            onClick = {
                                SoundManager.playClick()
                                // گیت امتیاز: درخواست دوستی حداقل ۱۰۰۰ امتیاز (سرور هم چک می‌کند)
                                if (AccountingManager.totalPoints < 1000) {
                                    toastMsg = "برای ارسال درخواست دوستی حداقل ۱۰۰۰ امتیاز لازم است"
                                } else {
                                    sm.sendFriendRequest(pf.uid) { _, msg -> toastMsg = msg }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2A6B5C))
                        ) {
                            Icon(
                                imageVector = Icons.Default.PersonAdd,
                                contentDescription = null,
                                tint = Color(0xFFE8DCC4),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            AutoFitText(
                                text = "درخواست دوستی",
                                modifier = Modifier.weight(1f),
                                maxFontSize = 15.sp,
                                minFontSize = 9.sp
                            )
                        }
                    }
                }
                    }   // پایان Column دکمهٔ دوستی

                    // دکمهٔ «دوستان» با شمارندهٔ تعداد دوستانِ این بازیکن (رکورد ۱۰۵)
                    Column(modifier = Modifier.weight(1f)) {
                        Button(
                            onClick = {
                                SoundManager.playClick()
                                showFriendsOfDialog = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.People,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                "دوستان",
                                fontFamily = PersianDisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                            Text(
                                text = if (sm.isFriendsOfLoading) "…"
                                       else "(${sm.friendsOfCount.toString().toPersianDigits()})",
                                fontFamily = PersianDisplayFontFamily,
                                fontWeight = FontWeight.Black,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                        }
                    }
                }   // پایان Row لاین افقی

                // پنجرهٔ فهرست دوستانِ بازیکن (هر ردیف → پروفایل همان نفر)
                if (showFriendsOfDialog) {
                    AlertDialog(
                        onDismissRequest = { showFriendsOfDialog = false },
                        containerColor = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(22.dp),
                        title = {
                            Text(
                                "👥 دوستان «${pf.nickname}» (${sm.friendsOfCount.toString().toPersianDigits()})",
                                fontWeight = FontWeight.Black,
                                fontFamily = PersianDisplayFontFamily,
                                style = MaterialTheme.typography.titleMedium
                            )
                        },
                        text = {
                            if (sm.isFriendsOfLoading) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().height(80.dp),
                                    contentAlignment = Alignment.Center
                                ) { androidx.compose.material3.CircularProgressIndicator() }
                            } else if (sm.friendsOfList.isEmpty()) {
                                Text(
                                    "این بازیکن هنوز دوستی ندارد",
                                    fontFamily = PersianDisplayFontFamily
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .heightIn(max = 340.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    sm.friendsOfList.forEach { f ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(
                                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                                    RoundedCornerShape(12.dp)
                                                )
                                                .clickable {
                                                    SoundManager.playClick()
                                                    showFriendsOfDialog = false
                                                    viewModel.openPublicProfile(f.device, Screen.HOME)
                                                }
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            TopsAvatar(uid = f.device, avatarV = f.avatarV, size = 36.dp)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    f.nickname,
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    (if (f.online) "🟢 آنلاین • " else "") +
                                                            (f.rankName?.takeIf { it.isNotBlank() }
                                                                ?.let { "$it • " } ?: "") +
                                                            "${f.points.toString().toPersianDigits()} امتیاز",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showFriendsOfDialog = false }) {
                                Text("بستن", fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                }
            }

            // ── ویترین افتخارات (مدال‌ها) — ماسک سرور + مدال‌های سرورداری ──
            PublicMedalShowcase(
                mask = pf.medalsMask,
                rankName = pf.rankName,
                serverMedals = pf.customMedals
            )

            // بیو
            Text(
                text = pf.bio.ifBlank { "این بازیکن هنوز چیزی دربارهٔ خودش ننوشته است" },
                fontFamily = PersianDisplayFontFamily,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = if (pf.bio.isBlank()) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    else MaterialTheme.colorScheme.onSurface
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            // لایک / دیسلایک
            if (!pf.isMe) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {
                            SoundManager.playClick()
                            sm.vote(pf.uid, if (pf.myVote == 1) 0 else 1) { _, msg -> toastMsg = msg }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (pf.myVote == 1) green else green.copy(alpha = 0.14f)
                        )
                    ) {
                        Text(
                            "👍 ${pf.likes}".toPersianDigits(),
                            fontFamily = PersianDisplayFontFamily,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = if (pf.myVote == 1) Color.White else green
                            )
                        )
                    }
                    Button(
                        onClick = {
                            SoundManager.playClick()
                            sm.vote(pf.uid, if (pf.myVote == -1) 0 else -1) { _, msg -> toastMsg = msg }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (pf.myVote == -1) red else red.copy(alpha = 0.14f)
                        )
                    ) {
                        Text(
                            "👎 ${pf.dislikes}".toPersianDigits(),
                            fontFamily = PersianDisplayFontFamily,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                color = if (pf.myVote == -1) Color.White else red
                            )
                        )
                    }
                }
            } else {
                Text(
                    text = "این پروفایل خودتان است 👋",
                    fontFamily = PersianDisplayFontFamily,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                    )
                )
            }

            // نظرات
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "🗨️ نظرها (${sm.publicComments.size})".toPersianDigits(),
                    fontFamily = PersianDisplayFontFamily,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }

            if (sm.publicComments.isEmpty()) {
                Text(
                    text = "هنوز نظری ثبت نشده — اولین نفر باشید!",
                    fontFamily = PersianDisplayFontFamily,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                    ),
                    textAlign = TextAlign.Center
                )
            } else {
                for (c in sm.publicComments) {
                    CommentBubble(
                        c = c,
                        gold = gold,
                        onReply = { replyTo = c },
                        onReport = { pendingReport = c },
                        onDelete = { pendingDelete = c },
                        onAuthor = {
                            SoundManager.playClick()
                            // پروفایل نظردهنده همان‌جا باز می‌شود؛ «بازگشت» به صفحهٔ قبلِ اصلی می‌رسد
                            if (c.authorId.isNotBlank()) sm.loadPublicProfile(c.authorId)
                        }
                    )
                    for (rep in c.replies) {
                        CommentBubble(
                            c = rep,
                            gold = gold,
                            isReply = true,
                            onReply = { replyTo = rep },
                            onReport = { pendingReport = rep },
                            onDelete = { pendingDelete = rep },
                            onAuthor = {
                                SoundManager.playClick()
                                if (rep.authorId.isNotBlank()) sm.loadPublicProfile(rep.authorId)
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }

        // ورودی نظر (پایین ثابت)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                if (replyTo != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "↩︎ پاسخ به ${replyTo!!.authorName.ifBlank { "نظر #" + "${replyTo!!.id}".toPersianDigits() }}",
                            fontFamily = PersianDisplayFontFamily,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold, fontSize = 11.sp
                            )
                        )
                        TextButton(onClick = { replyTo = null }) {
                            Text("لغو", fontFamily = PersianDisplayFontFamily, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = commentInput,
                        onValueChange = { commentInput = it.take(sm.COMMENT_MAX) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = {
                            Text(
                                "نظر خود را بنویسید…",
                                fontFamily = PersianDisplayFontFamily,
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val text = commentInput.trim()
                            if (text.isEmpty()) {
                                toastMsg = "متن نظر خالی است"
                            } else {
                                val owner = pf.uid
                                val rid = replyTo?.id
                                replyTo = null
                                commentInput = ""
                                sm.addComment(owner, text, rid) { ok, msg ->
                                    toastMsg = msg
                                }
                            }
                        },
                        enabled = !sm.isActionBusy,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (sm.isActionBusy) {
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(16.dp), strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Text("ارسال", fontFamily = PersianDisplayFontFamily, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // دیالوگ حذف نظر
    pendingDelete?.let { target ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = {
                Text("حذف نظر", fontFamily = PersianDisplayFontFamily, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "این نظر حذف شود؟ (${target.authorName.ifBlank { "#" + target.id }})",
                    fontFamily = PersianDisplayFontFamily
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ownerUid = pf?.uid ?: ""
                        sm.deleteComment(target.id, ownerUid) { _, msg -> toastMsg = msg }
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = red)
                ) { Text("حذف", fontFamily = PersianDisplayFontFamily) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("انصراف", fontFamily = PersianDisplayFontFamily)
                }
            }
        )
    }

    // دیالوگ گزارش تخلف
    pendingReport?.let { target ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingReport = null },
            title = {
                Text("گزارش تخلف", fontFamily = PersianDisplayFontFamily, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "این نظر («${target.body.take(60)}») به مدیر گزارش شود؟",
                    fontFamily = PersianDisplayFontFamily
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        sm.reportComment(target.id) { _, msg -> toastMsg = msg }
                        pendingReport = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = gold)
                ) { Text("گزارش", fontFamily = PersianDisplayFontFamily) }
            },
            dismissButton = {
                TextButton(onClick = { pendingReport = null }) {
                    Text("انصراف", fontFamily = PersianDisplayFontFamily)
                }
            }
        )
    }

    // دیالوگ پیام خصوصی به صاحب پروفایل (رکورد ۹۱)
    if (showDmDialog && pf != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDmDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = "پیام به ${pf.nickname}",
                    fontFamily = PersianDisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = {
                Column {
                    Text(
                        text = "پیام خصوصی می‌فرستید — فقط گیرندهٔ آن (و مدیر) آن را می‌بیند.",
                        fontFamily = PersianDisplayFontFamily,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), fontSize = 11.sp
                        )
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = dmText,
                        onValueChange = { dmText = it.take(500) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        maxLines = 5,
                        placeholder = {
                            Text(
                                "متن پیام…",
                                fontFamily = PersianDisplayFontFamily,
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        shape = RoundedCornerShape(12.dp)
                    )
                    Text(
                        text = "${dmText.length}".toPersianDigits() + " / ۵۰۰",
                        fontFamily = PersianDisplayFontFamily,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.End
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val text = dmText.trim()
                        if (text.isEmpty()) {
                            toastMsg = "متن پیام خالی است"
                        } else {
                            sm.sendMessage(pf.uid, text) { ok, msg ->
                                toastMsg = msg
                                if (ok) showDmDialog = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = gold)
                ) { Text("فرستادن ✉️", fontFamily = PersianDisplayFontFamily, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDmDialog = false }) {
                    Text("انصراف", fontFamily = PersianDisplayFontFamily)
                }
            }
        )
    }
}

/** یک ردیف آمار پروفایل دیگران — برچسب راست، مقدار چپ (رکورد ۹۱) */
@Composable
private fun ProfileStatRow(emoji: String, label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = emoji, fontSize = 13.sp)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontFamily = PersianDisplayFontFamily,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Bold, fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
        )
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = value,
            fontFamily = PersianDisplayFontFamily,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.ExtraBold, fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary
            )
        )
    }
}

/** حباب نظر در دیوار نظرهای پروفایل — نام نظردهنده کلیک‌پذیر → پروفایل او */
@Composable
private fun CommentBubble(
    c: SocialManager.CommentItem,
    gold: Color,
    isReply: Boolean = false,
    onReply: (() -> Unit)?,
    onReport: () -> Unit,
    onDelete: () -> Unit,
    onAuthor: (() -> Unit)? = null,
) {
    val sm = SocialManager
    var bmp by remember(c.authorId, sm.avatarTick) { mutableStateOf(sm.cachedAvatar(c.authorId)) }
    LaunchedEffect(c.authorId) {
        if (bmp == null && c.authorId.isNotBlank()) {
            sm.loadAvatar(c.authorId) { loaded -> if (loaded != null) bmp = loaded }
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (isReply) 28.dp else 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp!!.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .size(if (isReply) 26.dp else 32.dp)
                        .clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(if (isReply) 26.dp else 32.dp)
                        .background(gold.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = gold.copy(alpha = 0.7f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = c.authorName.ifBlank { "جدول‌باز" },
                        fontFamily = PersianFontFamily,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Bold,
                            // نامِ نظردهنده لینک است (طلایی) — کلیک → پروفایل او
                            color = if (c.authorId.isNotBlank() && onAuthor != null) gold
                                    else Color.Unspecified
                        ),
                        modifier = if (c.authorId.isNotBlank() && onAuthor != null)
                            Modifier.clickable { onAuthor?.invoke() } else Modifier
                    )
                    Text(
                        text = c.createdAt.replace("T", " ").take(16),
                        fontFamily = PersianFontFamily,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                        )
                    )
                    if (c.flagged) Text("🚩", fontSize = 10.sp)
                }
                // نشانِ «پاسخ به فلانی» برای ریپلایِ ریپلای
                if (!c.replyToName.isNullOrBlank()) {
                    Text(
                        text = "↩ پاسخ به " + c.replyToName,
                        fontFamily = PersianFontFamily,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
                Text(
                    text = c.body,
                    fontFamily = PersianFontFamily,
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (onReply != null) {
                        androidx.compose.material3.Text(
                            text = "پاسخ",
                            fontFamily = PersianFontFamily,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier
                                .clickable { onReply() }
                                .padding(vertical = 2.dp)
                        )
                    }
                    androidx.compose.material3.Text(
                        text = "گزارش",
                        fontFamily = PersianFontFamily,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .clickable { onReport() }
                            .padding(vertical = 2.dp)
                    )
                    if (c.canDelete) {
                        androidx.compose.material3.Text(
                            text = "حذف",
                            fontFamily = PersianFontFamily,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color(0xFFC49A45), fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier
                                .clickable { onDelete() }
                                .padding(vertical = 2.dp)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

/**
 * متن تک‌خطی با فونت خودتنظیم — تا در عرض دکمه بدون بریدگی جا شود.
 */
@Composable
private fun AutoFitText(
    text: String,
    modifier: Modifier = Modifier,
    maxFontSize: androidx.compose.ui.unit.TextUnit = 15.sp,
    minFontSize: androidx.compose.ui.unit.TextUnit = 9.sp,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight = FontWeight.ExtraBold,
    fontFamily: androidx.compose.ui.text.font.FontFamily? = null,
) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier) {
        val available = constraints.maxWidth
        val ruler = MaterialTheme.typography.titleMedium
        var size = maxFontSize
        while (size > minFontSize) {
            val m = measurer.measure(
                text = androidx.compose.ui.text.AnnotatedString(text),
                style = ruler.copy(fontSize = size, fontWeight = fontWeight, fontFamily = fontFamily),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                constraints = androidx.compose.ui.unit.Constraints(maxWidth = Int.MAX_VALUE)
            )
            if (m.size.width <= available) break
            size = (size.value - 0.5f).sp
        }
        Text(
            text = text,
            style = ruler.copy(fontSize = size, fontWeight = fontWeight, fontFamily = fontFamily),
            color = color,
            maxLines = 1,
            softWrap = false
        )
    }
}
