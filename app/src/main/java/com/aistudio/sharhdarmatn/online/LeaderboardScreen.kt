package com.aistudio.sharhdarmatn.online
import com.aistudio.sharhdarmatn.ui.theme.PersianDisplayFontFamily
import com.aistudio.sharhdarmatn.ui.theme.PersianFontFamily

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.aistudio.sharhdarmatn.online.*
import java.util.Locale
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.launch
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import androidx.compose.foundation.BorderStroke
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.res.painterResource
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.aistudio.sharhdarmatn.ui.SoundManager
import com.aistudio.sharhdarmatn.ui.theme.LocalDarkTheme
import com.aistudio.sharhdarmatn.ui.toPersianDigits
import com.aistudio.sharhdarmatn.ui.BoardTab
import com.aistudio.sharhdarmatn.data.DailyChallengeManager as DCM
import com.aistudio.sharhdarmatn.ui.theme.PersianDisplayFontFamily


@Composable
fun LeaderboardScreen(
    viewModel: PuzzleViewModel,
    onExitToAppHome: (() -> Unit)? = null,
) {
    val gold = Color(0xFFF59E0B)
    val am = com.aistudio.sharhdarmatn.online.AccountingManager
    val sm = OnlineAvatars

    // 0=کلی 1=تراویا (جدول زندهٔ امروز) 2=رقابت — «کلی» دیفالت است
    // (v3.4.2 — تب «دیروز» جای خود را به «تراویا (امروز)» داد؛ همان BoardTab صفحهٔ تراویا)
    // رکورد ۱۱۵ — تب شروع از دکمهٔ زده‌شده در صفحهٔ اول می‌آید (جدول=۰، رقابت=۲)
    var tab by remember { mutableStateOf(viewModel.leaderboardStartTab) }

    LaunchedEffect(Unit) {
        // v2.07 — اول سینک سبک (نام/شمارنده‌ها به سرور برود) بعد لیدربرد تازه شود؛
        // تا نام تازه‌ویرایش‌شده در جدول رتبه‌ها بلافاصله دیده شود
        am.triggerSync()
        am.refreshLeaderboard()
    }
    LaunchedEffect(tab) {
        when (tab) {
            1 -> DCM.fetchDailyBoard()
            2 -> am.refreshTopsDuel()
        }
    }
    val refreshTops: () -> Unit = {
        when (tab) {
            0 -> am.refreshLeaderboard()
            1 -> DCM.fetchDailyBoard()
            2 -> am.refreshTopsDuel()
        }
    }
    val tabLoading = when (tab) {
        0 -> am.isLeaderboardLoading
        1 -> DCM.boardLoading
        else -> am.isTopsDuelLoading
    }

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
                    if (viewModel.leaderboardFromAppHome && onExitToAppHome != null) {
                        viewModel.leaveLeaderboard()
                        onExitToAppHome()
                    } else {
                        viewModel.navigateTo(Screen.HOME)
                    }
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
                text = "🏆 برترین‌ها",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = gold,
                    fontFamily = PersianFontFamily
                )
            )
            IconButton(
                onClick = {
                    SoundManager.playClick()
                    refreshTops()
                },
                modifier = Modifier
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.surface, shape = CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), CircleShape)
            ) {
                if (tabLoading) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.size(20.dp), strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "تازه‌سازی",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // ── تبلیغ همسان صفحهٔ «برترین‌ها» (placement جدول افتخارات — v2.12)
        OnlineNativeBanner()

        Spacer(modifier = Modifier.height(10.dp))

        // ── تب‌های برترین‌ها
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val tabs = listOf("کلی" to "🏆", "تراویا" to "🎁", "رقابت" to "⚔️")
            tabs.forEachIndexed { i, pair ->
                val (label, emoji) = pair
                val selected = tab == i
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) gold else MaterialTheme.colorScheme.surface)
                        .border(
                            1.dp,
                            gold.copy(alpha = if (selected) 0.9f else 0.35f),
                            RoundedCornerShape(14.dp)
                        )
                        .clickable {
                            if (tab != i) {
                                SoundManager.playClick()
                                tab = i
                            }
                        }
                        .padding(vertical = 9.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = emoji, fontSize = 13.sp)
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = label,
                        fontFamily = PersianFontFamily,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
                            fontSize = 12.sp,
                            color = if (selected) Color.White
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // ── محتوای تب جاری (رکورد ۸۷)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, gold.copy(alpha = 0.35f))
        ) {
            when (tab) {
                // تب ۰ — برترین‌های کلی (همان جدول افتخارات، ۲۰۰ نفر)
                0 -> {
                    val lb = am.leaderboard
                    if (lb.isEmpty()) {
                        TopsEmptyBox(
                            if (am.isLeaderboardLoading)
                                "در حال دریافت برترین‌های کلی…"
                            else
                                "هنوز رتبه‌ای ثبت نشده — بعد از اولین همگام‌سازی رتبهٔ شما اینجا می‌آید"
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = 10.dp, vertical = 8.dp
                            )
                        ) {
                            items(lb.size) { i ->
                                val entry = lb[i]
                                LeaderboardRowBig(
                                    entry = entry,
                                    onClick = {
                                        SoundManager.playClick()
                                        if (!entry.isMe && entry.uid.isNotBlank()) {
                                            viewModel.openPublicProfile(entry.uid, Screen.LEADERBOARD)
                                        } else if (entry.isMe) {
                                            viewModel.navigateTo(Screen.PROFILE)
                                        }
                                    }
                                )
                                if (i < lb.size - 1) TopsDivider()
                            }
                        }
                    }
                }
                // تب ۱ — برترین‌های تراویا (جدول زندهٔ امروز — همان BoardTab صفحهٔ تراویا؛ v3.4.2)
                1 -> {
                    BoardTab(DCM)
                }
                // تب ۲ — برترین‌های رقابت (تا ۵۰ نفر: امتیاز رقابت + تعداد برد)
                else -> {
                    val list = am.topsDuel
                    if (list.isEmpty()) {
                        TopsEmptyBox(
                            if (am.isTopsDuelLoading)
                                "در حال دریافت برترین‌های رقابت…"
                            else
                                "هنوز رقابتی برنده نداشته — با اولین رقابت اینجا پر می‌شود"
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = 10.dp, vertical = 8.dp
                            )
                        ) {
                            items(list.size) { i ->
                                val e = list[i]
                                TopsRowBig(
                                    rank = e.rank,
                                    uid = e.uid,
                                    nickname = e.nickname,
                                    avatarV = e.avatarV,
                                    subText = buildString {
                                        if (e.wins > 0) append("${e.wins}".toPersianDigits() + " برد")
                                        if (!e.rankName.isNullOrBlank()) {
                                            if (isNotEmpty()) append(" • ")
                                            append(e.rankName)
                                        }
                                    },
                                    isMe = e.isMe,
                                    statText = "${e.duelPoints}",
                                    statUnit = "امتیاز رقابت",
                                    onClick = {
                                        SoundManager.playClick()
                                        if (!e.isMe && e.uid.isNotBlank())
                                            viewModel.openPublicProfile(e.uid, Screen.LEADERBOARD)
                                        else if (e.isMe)
                                            viewModel.navigateTo(Screen.PROFILE)
                                    }
                                )
                                if (i < list.size - 1) TopsDivider()
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // امتیاز خود کاربر — همیشه پایین صفحه
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (isDarkThemeSafe()) Color(0xFF20303A) else Color(0xFFFFF6E0)
            ),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, gold.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = gold,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "امتیاز شما",
                        fontFamily = PersianFontFamily,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
                val r = am.serverRank
                val u = am.serverTotalUsers
                Text(
                    text = "${am.totalPoints}".toPersianDigits() + " امتیاز" +
                            (if (r != null && u != null) "  •  رتبهٔ " + "${r}".toPersianDigits() + " از " + "${u}".toPersianDigits() else ""),
                    fontFamily = PersianFontFamily,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold, color = gold
                    )
                )
            }
        }
    }
}

/** تم تاریک؟ (LocalDarkTheme در Screens تعریف شده) */
@Composable
private fun isDarkThemeSafe(): Boolean = LocalDarkTheme.current

/** ردیف لیدربرد با عکس — کلیک = پروفایل عمومی */
@Composable
fun LeaderboardRowBig(entry: com.aistudio.sharhdarmatn.online.AccountingManager.LbEntry, onClick: () -> Unit) {
    val gold = Color(0xFFF59E0B)
    val sm = OnlineAvatars
    val medal = when (entry.rank) {
        1 -> "🥇"; 2 -> "🥈"; 3 -> "🥉"; else -> null
    }
    // v2.23 — مدال درجهٔ هر بازیکن اول از rank_name ذخیره‌شدهٔ سرور (درست برای هر مدی)،
    // وگرنه فال‌بک: مد کلمه‌محور ← کلمات درست، مد جدول‌محور ← جدول‌های حل‌شده
    // (بازیکنان نسخه‌های خیلی قدیمی — شرط‌های جانبی خداجدول اینجا قابل تشخیص نیستند)
    val medalOrder = entry.rankName?.let { OnlineMedals.orderOfName(it) }
        ?: if (OnlineMedals.isWordsMode)
            OnlineMedals.topOrderForWords(entry.words)
        else
            OnlineMedals.topOrderForWords(entry.puzzlesTotal)
    // آواتار: از کش یا لود از سرور (فقط اگر سرور عکس دارد)
    var bmp by remember(entry.uid, entry.avatarV, sm.avatarTick) {
        mutableStateOf(sm.cachedAvatar(entry.uid))
    }
    LaunchedEffect(entry.uid, entry.avatarV) {
        if (bmp == null && entry.avatarV != null && entry.uid.isNotBlank()) {
            sm.loadAvatar(entry.uid) { loaded ->
                if (loaded != null) bmp = loaded
            }
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (entry.isMe) gold.copy(alpha = 0.14f) else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(modifier = Modifier.width(30.dp), contentAlignment = Alignment.Center) {
                if (medal != null) Text(text = medal, fontSize = 20.sp)
                else Text(
                    text = entry.rank.toString().toPersianDigits(),
                    fontFamily = PersianFontFamily,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                )
            }
            // عکس پروفایل
            if (bmp != null) {
                Image(
                    bitmap = bmp!!.asImageBitmap(),
                    contentDescription = "عکس ${entry.nickname}",
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, gold.copy(alpha = 0.6f), CircleShape),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(gold.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = gold.copy(alpha = 0.7f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            // نام + مدال درجهٔ نظامی + عنوان درجه (v2.09 — مدال‌ها مثل شهر جدول)
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (medalOrder >= 1) {
                        Image(
                            painter = painterResource(OnlineMedals.medalRes(medalOrder)),
                            contentDescription = OnlineMedals.nameOf(medalOrder),
                            modifier = Modifier
                                .width(13.dp)
                                .aspectRatio(OnlineMedals.MEDAL_ASPECT)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                    }
                    Text(
                        text = if (entry.isMe) "${entry.nickname} (شما)" else entry.nickname,
                        fontFamily = PersianFontFamily,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (entry.isMe) FontWeight.ExtraBold else FontWeight.Bold,
                            color = if (entry.isMe) gold else MaterialTheme.colorScheme.onSurface
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = OnlineMedals.nameOf(medalOrder),
                    fontFamily = PersianFontFamily,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        color = if (medalOrder >= 1) gold.copy(alpha = 0.85f)
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "${entry.points}".toPersianDigits(),
                fontFamily = PersianFontFamily,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = gold
                )
            )
            Text(
                text = "امتیاز",
                fontFamily = PersianFontFamily,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                )
            )
            Icon(
                imageVector = Icons.Default.ChevronLeft,
                contentDescription = "باز کردن پروفایل",
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

// ═══════ رکورد ۸۷ — کامپوزبل‌های صفحهٔ «برترین‌ها» ═══════

/** جداکنندهٔ ردیف‌ها در لیست برترین‌ها */
@Composable
private fun TopsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
    )
}

/** حالت خالی/لودینگ یکسان برای همهٔ تب‌ها */
@Composable
private fun TopsEmptyBox(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            fontFamily = PersianFontFamily,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(24.dp)
        )
    }
}

/** آواتار سروری با کش (SocialManager) — فال‌بک: آیکون شخص در دایرهٔ طلایی */
@Composable
fun TopsAvatar(uid: String, avatarV: String?, size: androidx.compose.ui.unit.Dp = 40.dp) {
    val gold = Color(0xFFF59E0B)
    val sm = OnlineAvatars
    var bmp by remember(uid, avatarV, sm.avatarTick) { mutableStateOf(sm.cachedAvatar(uid)) }
    LaunchedEffect(uid, avatarV) {
        if (bmp == null && avatarV != null && uid.isNotBlank()) {
            sm.loadAvatar(uid) { loaded ->
                if (loaded != null) bmp = loaded
            }
        }
    }
    if (bmp != null && uid.isNotBlank()) {
        Image(
            bitmap = bmp!!.asImageBitmap(),
            contentDescription = "عکس پروفایل",
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .border(1.5.dp, gold.copy(alpha = 0.6f), CircleShape),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .background(gold.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = gold.copy(alpha = 0.7f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** ردیف عمومی برترین‌ها (تب دیروز/رقابت) — کلیک = پروفایل عمومی */
@Composable
fun TopsRowBig(
    rank: Int,
    uid: String,
    nickname: String,
    avatarV: String?,
    subText: String,
    isMe: Boolean,
    statText: String,
    statUnit: String,
    onClick: () -> Unit
) {
    val gold = Color(0xFFF59E0B)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isMe) gold.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(enabled = uid.isNotBlank()) { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(modifier = Modifier.width(30.dp), contentAlignment = Alignment.Center) {
                val medal = when (rank) {
                    1 -> "🥇"; 2 -> "🥈"; 3 -> "🥉"; else -> null
                }
                if (medal != null) Text(text = medal, fontSize = 20.sp)
                else Text(
                    text = rank.toString().toPersianDigits(),
                    fontFamily = PersianFontFamily,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                )
            }
            TopsAvatar(uid = uid, avatarV = avatarV)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isMe) "$nickname (شما)" else nickname,
                    fontFamily = PersianFontFamily,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (isMe) FontWeight.ExtraBold else FontWeight.Bold,
                        color = if (isMe) gold else MaterialTheme.colorScheme.onSurface
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subText.isNotBlank()) {
                    Text(
                        text = subText,
                        fontFamily = PersianFontFamily,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            color = gold.copy(alpha = 0.85f)
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = statText.toPersianDigits(),
                fontFamily = PersianFontFamily,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = gold
                )
            )
            Text(
                text = statUnit,
                fontFamily = PersianFontFamily,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                )
            )
            if (uid.isNotBlank()) {
                Icon(
                    imageVector = Icons.Default.ChevronLeft,
                    contentDescription = "باز کردن پروفایل",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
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

/**
 * ویترین افتخارات پروفایل بازیکن دیگر (رکورد ۹۱) — مدال‌ها از `medals_mask` سرور
 * (بیت ۰..۹ = درجه‌ها، بیت ۱۰ = هفته، بیت ۱۱ = ماه). ارتفاع ثابت ندارد؛ هرقدر
 * مدال باشد ردیف‌های ۴تایی می‌سازد و کارد کش می‌آید.
 */
@Composable
fun PublicMedalShowcase(
    mask: Int,
    rankName: String?,
    serverMedals: List<SocialManager.CustomMedal> = emptyList(),
    title: String = "ویترین افتخارات",
    isMine: Boolean = false,
) {
    val gold = Color(0xFFC49A45)   // رکورد ۹۹ — طلایی پالت پروفایل
    val curOrder = remember(rankName) { OnlineMedals.orderOfName(rankName) ?: -1 }
    val medals = remember(mask) {
        buildList {
            for (o in 1..OnlineMedals.TOP_ORDER) {
                if (mask and (1 shl (o - 1)) != 0) add(o)
            }
        }
    }
    val weekMedal = mask and (1 shl 10) != 0
    val monthMedal = mask and (1 shl 11) != 0

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, gold.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = null,
                        tint = gold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = title,
                        fontFamily = PersianDisplayFontFamily,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
                Text(
                    text = "${medals.size}".toPersianDigits() + " مدال" +
                            (rankName?.takeIf { it.isNotBlank() }?.let { " • درجه: $it" } ?: ""),
                    fontFamily = PersianDisplayFontFamily,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Bold, color = gold, fontSize = 11.sp
                    )
                )
            }

            if (medals.isEmpty() && !weekMedal && !monthMedal && serverMedals.isEmpty()) {
                Text(
                    text = if (isMine)
                        "هنوز مدالی نگرفته‌اید — با حل جدول و رقابت، اولین مدال شما اینجا می‌آید 🏅"
                    else
                        "این بازیکن هنوز مدالی نگرفته است — با حل جدول و رقابت، مدال می‌گیرد 🏅",
                    fontFamily = PersianDisplayFontFamily,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )
            } else {
                medals.chunked(4).forEach { rowOrders ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowOrders.forEach { o ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp)),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    // رکورد ۱۱۶ — تصویر/گیف مدال از سرور (اگر مدیر گذاشته باشد)
                                    Image(
                                        painter = painterResource(OnlineMedals.medalRes(o)),
                                        contentDescription = OnlineMedals.nameOf(o),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(OnlineMedals.MEDAL_ASPECT)
                                    )
                                    if (o == curOrder) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .border(2.dp, gold, CircleShape)
                                        )
                                    }
                                }
                                Text(
                                    text = OnlineMedals.nameOf(o),
                                    fontFamily = PersianDisplayFontFamily,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp, lineHeight = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                                    ),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2
                                )
                            }
                        }
                        repeat(4 - rowOrders.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
                // مدال‌های ویژهٔ هفته/ماه — چیپ
                if (weekMedal || monthMedal) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                    ) {
                        if (weekMedal) PublicMedalChip(emoji = "🗓️", label = "بهترین هفته")
                        if (monthMedal) PublicMedalChip(emoji = "📅", label = "بهترین ماه")
                    }
                }

                // ─── رکورد ۹۲ — مدال‌های ویژهٔ سرور (عکس/گیف از سرور) ───
                if (serverMedals.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(gold.copy(alpha = 0.25f))
                    )
                    Text(
                        text = "🎖️ مدال‌های ویژهٔ سرور (" + "${serverMedals.size}".toPersianDigits() + ")",
                        fontFamily = PersianDisplayFontFamily,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold, fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    serverMedals.chunked(4).forEach { rowMedals ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowMedals.forEach { m ->
                                ServerMedalCell(medal = m, modifier = Modifier.weight(1f))
                            }
                            repeat(4 - rowMedals.size) { Spacer(modifier = Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

/** خانهٔ یک مدال سرورداری — تصویر/گیف از سرور؛ گیف با ImageView خودکار متحرک می‌ماند (رکورد ۹۲) */
@Composable
private fun ServerMedalCell(
    medal: SocialManager.CustomMedal,
    modifier: Modifier = Modifier
) {
    val sm = OnlineAvatars
    var drawable by remember(medal.id) { mutableStateOf(sm.cachedMedalMedia(medal.id)) }
    LaunchedEffect(medal.id) {
        if (drawable == null) sm.loadMedalMedia(medal.id) { d -> drawable = d }
    }
    val gold = Color(0xFFC49A45)   // رکورد ۹۹ — طلایی پالت پروفایل
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(76.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(gold.copy(alpha = 0.10f))
                .border(1.dp, gold.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (drawable != null) {
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { ctx ->
                        android.widget.ImageView(ctx).apply {
                            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                            setImageDrawable(drawable)
                        }
                    },
                    update = { it.setImageDrawable(drawable) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                )
            } else {
                androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = gold
                )
            }
        }
        Text(
            text = medal.title,
            fontFamily = PersianDisplayFontFamily,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp, lineHeight = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
            ),
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.padding(top = 3.dp)
        )
    }
}

/** چیپ مدال ویژه (هفته/ماه) در ویترین (رکورد ۹۱) */
@Composable
private fun PublicMedalChip(emoji: String, label: String) {
    val gold = Color(0xFFC49A45)   // رکورد ۹۹ — طلایی پالت پروفایل
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(gold.copy(alpha = 0.14f))
            .border(1.dp, gold.copy(alpha = 0.5f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = emoji, fontSize = 12.sp)
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            fontFamily = PersianDisplayFontFamily,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold, color = gold, fontSize = 11.sp
            )
        )
    }
}

/**
 * متن تک‌خطی با فونت خودتنظیم — تا در عرض دکمه (اندازهٔ صفحهٔ گوشی و مقیاس فونت
 * کاربر) بدون بریدگی جا شود (رکورد ۱۱۴).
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