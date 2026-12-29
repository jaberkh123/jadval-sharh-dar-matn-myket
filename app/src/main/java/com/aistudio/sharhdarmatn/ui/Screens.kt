package com.aistudio.sharhdarmatn.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.aistudio.sharhdarmatn.data.MyketBilling
import com.aistudio.sharhdarmatn.data.RemotePuzzleEntity
import com.aistudio.sharhdarmatn.data.SharhPuzzle
import com.aistudio.sharhdarmatn.data.SharhPuzzleData
import com.aistudio.sharhdarmatn.data.SharhCellType
import com.aistudio.sharhdarmatn.data.VideoContent
import com.aistudio.sharhdarmatn.data.normalizePersianChar
import com.aistudio.sharhdarmatn.ui.theme.CoinBg
import com.aistudio.sharhdarmatn.ui.theme.CoinGold
import com.aistudio.sharhdarmatn.ui.theme.CoinGoldDark
import com.aistudio.sharhdarmatn.ui.theme.LocalDarkTheme
import com.aistudio.sharhdarmatn.ui.theme.PersianDisplayFontFamily
import com.aistudio.sharhdarmatn.ui.theme.PersianFontFamily
import com.aistudio.sharhdarmatn.ui.theme.RoyalIndigo
import com.aistudio.sharhdarmatn.ui.theme.SuccessBg
import com.aistudio.sharhdarmatn.ui.theme.SuccessGreen
import com.aistudio.sharhdarmatn.ui.theme.SuccessGreenDark
import com.aistudio.sharhdarmatn.ui.theme.WarmOrange
import com.aistudio.sharhdarmatn.ui.theme.WarmOrangeDark
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ───────────────────────── Helpers ─────────────────────────

fun String.toPersianDigits(): String =
    map { if (it in '0'..'9') ('۰' + (it - '0')) else it }.joinToString("")

fun formatTime(seconds: Long): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return String.format("%02d:%02d", mins, secs).toPersianDigits()
}

/** گرفتن painter عکس جدول از drawable با نام رشته‌ای */
@Composable
fun puzzlePhotoPainter(resName: String): androidx.compose.ui.graphics.painter.Painter? {
    if (resName.isEmpty()) return null
    val context = LocalContext.current
    val resId = remember(resName) {
        context.resources.getIdentifier(resName, "drawable", context.packageName)
    }
    return if (resId != 0) painterResource(resId) else null
}

/** v3.2 — عکسِ موضوعیِ جدول: اول منبعِ داخلی، بعد URL سروری (جدول‌های جدید) با Coil */
@Composable
fun puzzlePhotoPainterFor(puzzle: SharhPuzzle): androidx.compose.ui.graphics.painter.Painter? {
    puzzlePhotoPainter(puzzle.photoResName)?.let { return it }
    if (puzzle.photoUrl.isEmpty()) return null
    return rememberAsyncImagePainter(model = puzzle.photoUrl)
}

// ───────────────────────── ریشهٔ برنامه ─────────────────────────

@Composable
fun AppContent(viewModel: PuzzleViewModel) {
    val isDark = false
    val currentScreen = viewModel.currentScreen

    BackHandler(enabled = currentScreen != Screen.HOME) {
        viewModel.handleBackPress()
    }

    val density = LocalDensity.current
    val fontScale = minOf(density.fontScale, 1.15f)

    CompositionLocalProvider(
        LocalDarkTheme provides isDark,
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalDensity provides Density(density.density, fontScale = fontScale)
    ) {
        com.aistudio.sharhdarmatn.ui.theme.MyApplicationTheme(darkTheme = isDark) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // rec223 — اطلاع‌رسانی به کاربرِ «جدول بزرگسال»: هر جدولی که این‌جا
                    // باز شود به «چالش شرح در متن» اپ جدول بزرگسال هم اضافه می‌شود
                    // (+ اکانت/امتیاز مشترک). یک‌بار نمایش؛ فقط وقتی بزرگسال نصب است.
                    val noticeCtx = LocalContext.current
                    var showBozorgsalSyncNotice by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) {
                        val prefs = noticeCtx.getSharedPreferences("sharh_dm_prefs", android.content.Context.MODE_PRIVATE)
                        if (!prefs.getBoolean("bozorgsal_sync_notice_shown", false)) {
                            val bzInstalled = try {
                                noticeCtx.packageManager.getPackageInfo(
                                    "com.aistudio.crossword.persianx", 0) != null
                            } catch (_: Exception) { false }
                            if (bzInstalled) {
                                showBozorgsalSyncNotice = true
                                prefs.edit().putBoolean("bozorgsal_sync_notice_shown", true).apply()
                            }
                        }
                    }
                    if (showBozorgsalSyncNotice) {
                        AlertDialog(
                            onDismissRequest = { showBozorgsalSyncNotice = false },
                            title = { Text("🔗 متصل به جدول بزرگسال") },
                            text = {
                                Text("این اپ به اپ «جدول بزرگسال» شما متصل است:\n\n" +
                                    "• اکانت و امتیاز شما عیناً همین‌جا هم لود می‌شود و هر امتیازی که این‌جا کسب کنید به امتیاز جدول بزرگسال‌تان هم اضافه می‌شود.\n\n" +
                                    "• هر جدولی که این‌جا باز کنید (رایگان یا با خرید) به بخش «چالش شرح در متن» اپ جدول بزرگسال هم اضافه خواهد شد.")
                            },
                            confirmButton = {
                                TextButton(onClick = { showBozorgsalSyncNotice = false }) {
                                    Text("متوجه شدم")
                                }
                            }
                        )
                    }
                    AnimatedContent(
                        targetState = currentScreen,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
                        },
                        label = "ScreenTransition"
                    ) { screen ->
                        when (screen) {
                            Screen.HOME -> LandingScreen(viewModel)
                            Screen.PUZZLES -> HomeScreen(viewModel)
                            Screen.GAME -> GameScreen(viewModel)
                            Screen.SETTINGS -> SettingsScreen(viewModel)
                            Screen.HELP -> HelpScreen(viewModel)
                            Screen.UNLOCK -> UnlockScreen(viewModel)
                            Screen.ONLINE -> com.aistudio.sharhdarmatn.online.OnlineRoot(viewModel)
                            Screen.NEWS -> NewsListScreen(viewModel)
                            Screen.NEWS_DETAIL -> NewsDetailScreen(viewModel)
                            Screen.CHALLENGE_INTRO -> ChallengeIntroScreen(viewModel)
                            Screen.CHALLENGE_LADDER -> ChallengeLadderScreen(viewModel)
                            Screen.CHALLENGE_STAGE -> ChallengeStageScreen(viewModel)
                            // ── چالش روزانه تراویا (پورت جدول بزرگسال) ──
                            Screen.DAILY_INTRO -> DailyIntroScreen(viewModel)
                            Screen.DAILY_QUIZ -> DailyQuizScreen(viewModel)
                            Screen.DAILY_RESULT -> DailyResultScreen(viewModel)
                            Screen.TRIVIA_TOPS -> TriviaTopsScreen(viewModel)
                        }
                    }

                    if (viewModel.showRatingDialog) {
                        RatingDialog(viewModel)
                    }

                    // پیام هدفمند بخش (پنل ادمین — پورت جدول بزرگسال): با هر تغییر صفحه
                    // رویداد ورود به بخش متناظر به MessagesManager داده می‌شود.
                    LaunchedEffect(currentScreen) {
                        val keys = when (currentScreen) {
                            Screen.PUZZLES -> listOf("home")
                            Screen.GAME -> listOf("game")
                            Screen.NEWS, Screen.NEWS_DETAIL -> listOf("news")
                            Screen.CHALLENGE_INTRO, Screen.CHALLENGE_LADDER, Screen.CHALLENGE_STAGE -> listOf("challenge")
                            Screen.DAILY_INTRO, Screen.DAILY_QUIZ, Screen.DAILY_RESULT, Screen.TRIVIA_TOPS -> listOf("trivia")
                            else -> emptyList()
                        }
                        if (keys.isNotEmpty()) com.aistudio.sharhdarmatn.online.MessagesManager.onEnterSection(keys)
                    }
                    // پیام عمومی (sections=["general"]) — ۱۰ ثانیه پس از شروع اپ هم یک‌بار تلاش می‌شود
                    LaunchedEffect(Unit) {
                        kotlinx.coroutines.delay(10_000)
                        com.aistudio.sharhdarmatn.online.MessagesManager.surfaceGeneral()
                    }

                    if (com.aistudio.sharhdarmatn.online.DuelManager.adminMsg != null) {
                        com.aistudio.sharhdarmatn.online.DuelAdminMessageDialog()
                    } else {
                        // پنجرهٔ پیام هدفمند بخش — بالای همهٔ محتوا (فقط وقتی پنجرهٔ مدیر باز نیست)
                        com.aistudio.sharhdarmatn.online.MessagesManager.active?.let {
                            com.aistudio.sharhdarmatn.online.SectionMessageDialog(it)
                        }
                    }
                }
            }
        }
    }
}

// ───────────────────────── صفحهٔ اول (Landing) ─────────────────────────

@Composable
fun LandingScreen(viewModel: PuzzleViewModel) {
    val progressMap by viewModel.allProgress.collectAsState()
    val context = LocalContext.current
    // v3.4.2 — اعلام باگ به صفحهٔ اول آمد (کنار اطلاعیه‌ها و خروج در یک سطر)
    var showBugDialog by remember { mutableStateOf(false) }

    val lastPlayed = progressMap.values.maxByOrNull { it.lastPlayedTime }
    val lastPuzzle = lastPlayed?.let {
        com.aistudio.sharhdarmatn.data.SharhPuzzleData.getPuzzleById(it.id)
    }
    val solvedCount = lastPuzzle?.let { solvedWordsFromProgress(it, lastPlayed?.userInput) } ?: 0
    val canContinue = lastPuzzle != null && lastPlayed?.isCompleted == false && solvedCount > 0
    val completedPuzzlesCount = remember(progressMap) { progressMap.values.count { it.isCompleted } }
    val totalCoins = viewModel.getTotalCoins()

    // انیمیشن بسیار لطیف تنفس روی لوگوی اصلی (فقط GPU)
    val logoFloat = rememberInfiniteTransition(label = "LogoBreath")
    val logoScale by logoFloat.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.032f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "LogoScale"
    )

    AppBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // نوار کوچک بالایی: سکه و نشان پیشرفت
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = null,
                            tint = SuccessGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${completedPuzzlesCount.toString().toPersianDigits()} جدول حل‌شده",
                            fontFamily = PersianFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                CoinBadge(
                    coins = totalCoins,
                    onClick = {
                        SoundManager.playClick()
                        viewModel.navigateTo(Screen.UNLOCK)
                    }
                )
            }

            // بخش مرکزی برند + ادامهٔ جدول
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Spacer(Modifier.height(10.dp))

                // قاب درخشان آیکون بازی
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = logoScale
                            scaleY = logoScale
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(134.dp)
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                        Color.Transparent
                                    )
                                ),
                                CircleShape
                            )
                    )
                    Surface(
                        shape = RoundedCornerShape(30.dp),
                        color = Color.White,
                        shadowElevation = 10.dp,
                        border = BorderStroke(3.dp, Color.White),
                        modifier = Modifier.size(116.dp)
                    ) {
                        Image(
                            painter = painterResource(com.aistudio.sharhdarmatn.R.drawable.ic_brand),
                            contentDescription = "آیکون شرح در متن مشاهیر",
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(27.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = "شرح در متن مشاهیر",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = PersianDisplayFontFamily,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 27.sp
                    )
                )

                Spacer(Modifier.height(6.dp))

                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                ) {
                    Text(
                        text = "شرحِ هر واژه، درون خودِ جدول است",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = PersianFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 12.sp
                        )
                    )
                }

                // کارت ادامهٔ جدول نیمه‌کاره
                if (canContinue && lastPuzzle != null) {
                    Spacer(Modifier.height(22.dp))
                    val totalWords = lastPuzzle.words.size.coerceAtLeast(1)
                    val frac = (solvedCount.toFloat() / totalWords).coerceIn(0f, 1f)
                    val interaction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = {
                            SoundManager.playClick()
                            viewModel.startPuzzle(lastPuzzle)
                        },
                        interactionSource = interaction,
                        shape = RoundedCornerShape(22.dp),
                        color = Color.Transparent,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressBounce(0.965f, interaction)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF0D9488), Color(0xFF0284C7))
                                    )
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(22.dp))
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(Color.White.copy(alpha = 0.22f), CircleShape)
                                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "ادامهٔ جدول",
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "ادامهٔ جدول نیمه‌کاره",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = PersianDisplayFontFamily,
                                            fontWeight = FontWeight.Black,
                                            color = Color.White,
                                            fontSize = 16.sp
                                        )
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "${solvedCount.toString().toPersianDigits()} از ${lastPuzzle.words.size.toString().toPersianDigits()} واژه حل شده",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = PersianFontFamily,
                                            color = Color.White.copy(alpha = 0.9f),
                                            fontSize = 12.sp
                                        )
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(Color.White.copy(alpha = 0.26f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(frac)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(50))
                                                .background(Color.White)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Default.ChevronLeft,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.9f),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            // ── دکمهٔ اصلی: ورود به حل جدول ──
            GameActionButton(
                text = "ورود به حل جدول",
                subtitle = "انتخاب جدول و شروع حل",
                trailingIcon = Icons.Default.PlayArrow,
                gradientColors = listOf(Color(0xFF0EA5E9), Color(0xFF0277BD)),
                lipColor = Color(0xFF014F86),
                height = 76.dp,
                cornerRadius = 22.dp,
                shimmer = true,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    SoundManager.playClick()
                    viewModel.navigateTo(Screen.PUZZLES)
                }
            )

            Spacer(Modifier.height(10.dp))

            // ── چالش روزانه تراویا + برترین‌های تراویا (پورت جدول بزرگسال) ──
            DailyHomeButton(viewModel)

            Spacer(Modifier.height(10.dp))

            // ── بنر چالش ماهانهٔ نردبان کلمات ──
            ChallengeHomeBanner(viewModel)

            Spacer(Modifier.height(10.dp))

            // ── دکمهٔ رقابت آنلاین — تمام‌عرض و بزرگ‌تر ──
            GameActionButton(
                text = "رقابت آنلاین",
                leadingIcon = Icons.Default.SportsEsports,
                gradientColors = listOf(Color(0xFFFB923C), WarmOrangeDark),
                lipColor = Color(0xFF9A3412),
                height = 76.dp,
                cornerRadius = 22.dp,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    SoundManager.playClick()
                    viewModel.navigateTo(Screen.ONLINE)
                }
            )

            Spacer(Modifier.height(10.dp))

            // ── ردیف پایین: خروج + اطلاعیه‌ها ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val exitInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = { (context as? android.app.Activity)?.finish() },
                    interactionSource = exitInteraction,
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .pressBounce(0.95f, exitInteraction)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "خروج",
                            fontFamily = PersianFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 13.sp
                        )
                    }
                }

                val unread = com.aistudio.sharhdarmatn.online.NewsManager.unreadCount
                val newsInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = {
                        SoundManager.playClick()
                        viewModel.navigateTo(Screen.NEWS)
                    },
                    interactionSource = newsInteraction,
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .pressBounce(0.95f, newsInteraction)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                            Text(
                                text = "اطلاعیه‌ها",
                                fontFamily = PersianDisplayFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (unread > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .background(Color(0xFFEF4444), RoundedCornerShape(50))
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = unread.toString().toPersianDigits(),
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = PersianFontFamily
                                )
                            }
                        }
                    }
                }

                // v3.4.2 — دکمهٔ اعلام باگ در همان ردیف (اطلاعیه‌ها / اعلام باگ / خروج)
                val bugInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = {
                        SoundManager.playClick()
                        showBugDialog = true
                    },
                    interactionSource = bugInteraction,
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, WarmOrangeDark.copy(alpha = 0.55f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .pressBounce(0.95f, bugInteraction)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.BugReport,
                            contentDescription = null,
                            tint = WarmOrangeDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "اعلام باگ",
                            fontFamily = PersianFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = WarmOrangeDark,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = "شرح در متن مشاهیر  •  نسخه ۳٫۰٫۲".toPersianDigits(),
                textAlign = TextAlign.Center,
                fontFamily = PersianFontFamily,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp
                )
            )
        }
    }

    // v3.4.2 — دیالوگ اعلام باگ (همان دیالوگ قبلی، حالا از صفحهٔ اول)
    if (showBugDialog) {
        com.aistudio.sharhdarmatn.online.BugReportDialog(onDismiss = { showBugDialog = false })
    }
}

// ───────────────────────── صفحهٔ انتخاب جدول ─────────────────────────

@Composable
fun HomeScreen(viewModel: PuzzleViewModel) {
    val progressMap by viewModel.allProgress.collectAsState()
    val puzzles = com.aistudio.sharhdarmatn.data.SharhPuzzleData.puzzles
    // v3.4.2 — جای اعلام باگ (به صفحهٔ اول رفت) دکمهٔ «روش عمودی کردن» نشست
    var showVerticalHelpDialog by remember { mutableStateOf(false) }

    val completedCount = remember(progressMap, puzzles) {
        puzzles.count { progressMap[it.id]?.isCompleted == true }
    }
    val totalCount = puzzles.size.coerceAtLeast(1)
    val overallProgress = completedCount.toFloat() / totalCount

    // قفل مرحله‌ای: درصد تکمیل جدول‌های رایگان (بر اساس حروفِ درست‌حل‌شده)
    // قیمت‌ها و دکمهٔ «همهٔ دسته‌ها» تا رسیدن به ۱۰۰٪ پنهان‌اند.
    val freePercent = remember(progressMap) { freeProgressPercent(progressMap) }
    val gateUnlocked = freePercent >= 100
    var showGateDialog by remember { mutableStateOf(false) }

    AppBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.statusBarsPadding())

            // سربرگ یکدست
            GameHeaderBar(
                title = "انتخاب جدول",
                subtitle = "شرحِ هر واژه، درون خودِ جدول است",
                onBack = { viewModel.handleBackPress() },
                trailing = {
                    CoinBadge(
                        coins = viewModel.getTotalCoins(),
                        onClick = {
                            SoundManager.playClick()
                            viewModel.navigateTo(Screen.UNLOCK)
                        }
                    )
                }
            )

            // کارت خلاصهٔ پیشرفت
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(
                                Brush.linearGradient(listOf(Color(0xFFE0F2FE), Color(0xFFBAE6FD))),
                                RoundedCornerShape(13.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.GridView,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "پیشرفت کلی شما",
                                fontFamily = PersianFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${completedCount.toString().toPersianDigits()} از ${totalCount.toString().toPersianDigits()} جدول",
                                fontFamily = PersianFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.height(7.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(overallProgress.coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color(0xFF0EA5E9), SuccessGreen)
                                        )
                                    )
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // سربرگ بخش جدول‌های رایگان
            SectionHeading(
                title = "جدول‌های رایگان",
                icon = Icons.Default.Star,
                tint = CoinGold
            )
            Spacer(Modifier.height(8.dp))

            // v3.3.4: جدول‌های رایگانِ بالای صفحه از چیدمان سروری (پنل کاتالوگ)
            val topFreeIds = viewModel.topFreeIds()
            puzzles.forEachIndexed { gi, puzzle ->
                if (puzzle.id in topFreeIds) {
                    HomePuzzleCard(viewModel, puzzle, progressMap[puzzle.id], number = gi + 1, index = gi)
                    Spacer(Modifier.height(12.dp))
                }
            }

            // نوار واضحِ پیشرفت زیر جدول‌های رایگان — هر حرفِ حل‌شده در درصد اثر دارد
            FreeProgressLine(percent = freePercent, unlocked = gateUnlocked)
            Spacer(Modifier.height(14.dp))

            Spacer(Modifier.height(4.dp))
            SectionHeading(
                title = "دسته‌بندی جدول‌ها",
                icon = Icons.Default.WorkspacePremium,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))

            // دسته‌های ده‌تایی (از چیدمان سروری) — قفل تا ۱۰۰٪ پیشرفت رایگان‌ها
            viewModel.activeBatches().forEach { batch ->
                PuzzleBatchCard(
                    viewModel = viewModel,
                    batch = batch,
                    puzzles = puzzles,
                    progressMap = progressMap,
                    gateUnlocked = gateUnlocked,
                    onLockedClick = { showGateDialog = true }
                )
                Spacer(Modifier.height(12.dp))
            }

            Spacer(Modifier.height(4.dp))
            if (gateUnlocked || viewModel.allBatchesOwned()) {
                UnlockAllCard(viewModel, gateUnlocked = gateUnlocked, percent = freePercent)
            }

            Spacer(Modifier.height(16.dp))

            // نوار ۳ دکمه‌ای ابزارها (تنظیمات / راهنما / روش عمودی کردن)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                UtilityTileButton(
                    title = "تنظیمات",
                    icon = Icons.Default.Settings,
                    tint = MaterialTheme.colorScheme.primary,
                    bg = Color(0xFFE0F2FE),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        SoundManager.playClick()
                        viewModel.navigateTo(Screen.SETTINGS)
                    }
                )
                UtilityTileButton(
                    title = "راهنما",
                    icon = Icons.AutoMirrored.Filled.HelpOutline,
                    tint = MaterialTheme.colorScheme.secondary,
                    bg = Color(0xFFCCFBF1),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        SoundManager.playClick()
                        viewModel.navigateTo(Screen.HELP)
                    }
                )
                UtilityTileButton(
                    title = "روش عمودی کردن",
                    icon = Icons.Default.SwapVert,
                    tint = WarmOrangeDark,
                    bg = Color(0xFFFFEDD5),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        SoundManager.playClick()
                        showVerticalHelpDialog = true
                    }
                )
            }

            Spacer(Modifier.height(20.dp))
            Spacer(modifier = Modifier.navigationBarsPadding())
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

    // v3.4.2 — دیالوگ «روش عمودی کردن» (جای دیالوگ اعلام باگ که به صفحهٔ اول رفت)
    if (showVerticalHelpDialog) {
        AlertDialog(
            onDismissRequest = { showVerticalHelpDialog = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "🔄 روش عمودی کردن",
                    fontFamily = PersianDisplayFontFamily,
                    fontWeight = FontWeight.Black
                )
            },
            text = {
                Text(
                    text = "برای عمودی کردن، دوبار روی خانهٔ سؤال کلیک کنید — بسیار ساده است!\n\n" +
                        "تصور کنید الان روی یک خانهٔ سؤال کلیک کرده‌اید و در لاینِ افقی قرار دارید؛ " +
                        "برای عمودی کردن، دوباره روی همان خانهٔ سؤال کلیک کنید. به همین راحتی!",
                    fontFamily = PersianFontFamily,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 22.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { showVerticalHelpDialog = false }) {
                    Text("فهمیدم", fontFamily = PersianFontFamily, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // پیام قفل: کلیک روی هر جدول/دستهٔ قفل‌شده قبل از ۱۰۰٪
    if (showGateDialog) {
        AlertDialog(
            onDismissRequest = { showGateDialog = false },
            title = {
                Text(
                    text = "🔒 جدول‌های قفل‌شده",
                    fontFamily = PersianFontFamily,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    text = "برای باز شدن جدول‌های قفل‌شده، حداقل سه جدول از جدول‌های رایگان را تا ۷۰ درصد حل کنید.\n\n" +
                        "پیشرفت فعلی شما: ${freePercent.toString().toPersianDigits()}٪\n" +
                        "برای رسیدن به ۱۰۰٪، باید حروفِ درست‌حل‌شده‌تان معادل سه جدول کامل شود؛ هر حرفی که در جدول‌های رایگان حل کنید در این درصد حساب می‌شود.",
                    fontFamily = PersianFontFamily,
                    fontWeight = FontWeight.Medium
                )
            },
            confirmButton = {
                TextButton(onClick = { showGateDialog = false }) {
                    Text("باشه", fontFamily = PersianFontFamily, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun SectionHeading(title: String, icon: ImageVector, tint: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(horizontal = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = title,
            fontFamily = PersianDisplayFontFamily,
            fontWeight = FontWeight.Black,
            fontSize = 16.sp,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
private fun UtilityTileButton(
    title: String,
    icon: ImageVector,
    tint: Color,
    bg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        shadowElevation = 2.dp,
        modifier = modifier.pressBounce(0.94f, interaction)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(bg, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = tint,
                    modifier = Modifier.size(21.dp)
                )
            }
            Text(
                text = title,
                fontFamily = PersianFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

/**
 * کارت یک دستهٔ جدول‌ها با پیش‌نمایشِ عکس‌های همپوشان و بازوبست روان.
 */
@Composable
private fun PuzzleBatchCard(
    viewModel: PuzzleViewModel,
    batch: MyketBilling.PuzzleBatch,
    puzzles: List<SharhPuzzle>,
    progressMap: Map<String, com.aistudio.sharhdarmatn.data.PuzzleProgressEntity>,
    gateUnlocked: Boolean,
    onLockedClick: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val isUnlocked = viewModel.isBatchUnlocked(batch)
    var expanded by remember { mutableStateOf(false) }
    val activity = LocalContext.current as? ComponentActivity
    val batchPuzzles = remember(batch) {
        batch.puzzleIds.mapNotNull { id -> puzzles.firstOrNull { it.id == id } }
    }
    val completedInBatch = remember(batchPuzzles, progressMap) {
        batchPuzzles.count { progressMap[it.id]?.isCompleted == true }
    }
    val cfg = viewModel.batchConfig(batch.productId)
    val allCfg = viewModel.unlockAllConfig()
    val price = cfg?.price?.takeIf { it > 0 }?.let { formatToman(it) }
        ?: viewModel.skuPrices[batch.productId] ?: "۱۵٬۰۰۰ تومان"
    val allPrice = allCfg.price.takeIf { it > 0 }?.let { formatToman(it) }
        ?: viewModel.skuPrices[allCfg.productId] ?: "۸۰٬۰۰۰ تومان"

    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = tween(220),
        label = "BatchChevron"
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(
            width = if (expanded) 1.5.dp else 1.dp,
            color = if (expanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            else Color(0xFFBAE0F5)
        ),
        shadowElevation = if (expanded) 5.dp else 3.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (isDark) Brush.verticalGradient(
                        listOf(
                            com.aistudio.sharhdarmatn.ui.theme.DarkPrimary.copy(alpha = 0.14f),
                            com.aistudio.sharhdarmatn.ui.theme.DarkPrimary.copy(alpha = 0.08f)
                        )
                    ) else Brush.verticalGradient(
                        listOf(Color(0xFFFFFFFF), Color(0xFFEDF7FE))
                    )
                )
        ) {
            // سرِ کارت: ۳ عکس صاف کنار هم (کاملاً واضح) + عنوان + وضعیت + بازوبست
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        SoundManager.playClick()
                        if (!isUnlocked && !gateUnlocked) {
                            // قبل از ۱۰۰٪ پیشرفت: باز نمی‌شود و قیمت هم نشان داده نمی‌شود
                            onLockedClick()
                        } else {
                            expanded = !expanded
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    batchPuzzles.take(3).forEach { p ->
                        val painter = puzzlePhotoPainterFor(p)
                        if (painter != null) {
                            Image(
                                painter = painter,
                                contentDescription = p.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 56.dp, height = 54.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, Color.White, RoundedCornerShape(12.dp))
                            )
                        }
                    }
                }

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = batch.title,
                        fontFamily = PersianDisplayFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${batch.size.toString().toPersianDigits()} جدول" +
                            if (isUnlocked) " — باز شده"
                            else if (!gateUnlocked) " — قفل"
                            else if (completedInBatch > 0) " (${completedInBatch.toString().toPersianDigits()} حل‌شده)"
                            else " — برای خرید باز کنید",
                        fontFamily = PersianFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isUnlocked) SuccessGreenDark
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isUnlocked) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "باز شده",
                        tint = SuccessGreen,
                        modifier = Modifier.size(21.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "قفل",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.ChevronLeft,
                    contentDescription = if (expanded) "بستن" else "باز کردن فهرست",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(22.dp)
                        .rotate(chevronRotation)
                )
            }

            // لیست بازشونده با انیمیشن نرم
            AnimatedVisibility(
                visible = expanded && (isUnlocked || gateUnlocked),
                enter = expandVertically(tween(240)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(150))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    if (!isUnlocked) {
                        if (cfg != null) {
                            DiscountBadge(cfg.price, cfg.originalPrice, cfg.discountPercent)
                            Spacer(Modifier.height(6.dp))
                        }
                        GameActionButton(
                            text = "باز کردن این دسته — ${price.toPersianDigits()}",
                            leadingIcon = Icons.Default.Lock,
                            gradientColors = listOf(Color(0xFF0EA5E9), Color(0xFF0277BD)),
                            lipColor = Color(0xFF014F86),
                            height = 50.dp,
                            cornerRadius = 14.dp,
                            enabled = !viewModel.purchaseInFlight,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                SoundManager.playClick()
                                if (activity != null && batch.productId != null) {
                                    viewModel.buyProduct(activity, batch.productId)
                                }
                            }
                        )
                        Spacer(Modifier.height(8.dp))
                        GameActionButton(
                            text = "همهٔ دسته‌ها (${viewModel.paidPuzzleCount().toString().toPersianDigits()} جدول) — ${allPrice.toPersianDigits()}",
                            gradientColors = listOf(Color(0xFF34D399), SuccessGreenDark),
                            lipColor = Color(0xFF065F46),
                            height = 48.dp,
                            cornerRadius = 14.dp,
                            enabled = !viewModel.purchaseInFlight,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                SoundManager.playClick()
                                if (activity != null) {
                                    viewModel.buyProduct(activity, allCfg.productId)
                                }
                            }
                        )
                        Spacer(Modifier.height(10.dp))
                    }

                    batchPuzzles.forEach { puzzle ->
                        val globalIndex = puzzles.indexOfFirst { it.id == puzzle.id }
                        val progress = progressMap[puzzle.id]
                        val isCompleted = progress?.isCompleted == true
                        val isStarted = progress != null && progress.userInput.any { it != ' ' }
                        val rowUnlocked = isUnlocked || puzzle.id in MyketBilling.FREE_PUZZLE_IDS || puzzle.id in viewModel.topFreeIds()

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .then(
                                    if (rowUnlocked) Modifier.clickable {
                                        SoundManager.playClick()
                                        viewModel.startPuzzle(puzzle)
                                    } else Modifier
                                )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                val painter = puzzlePhotoPainterFor(puzzle)
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    if (painter != null) {
                                        Image(
                                            painter = painter,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    if (isCompleted) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = SuccessGreen,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(2.dp)
                                                .size(16.dp)
                                                .background(Color.White, CircleShape)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "جدول ${(globalIndex + 1).toString().toPersianDigits()}",
                                        fontFamily = PersianFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (rowUnlocked && !isUnlocked) {
                                        StatusPill(
                                            text = "رایگان",
                                            bgColor = SuccessBg,
                                            textColor = SuccessGreenDark
                                        )
                                    }
                                }
                                if (rowUnlocked) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = when {
                                            isCompleted -> SuccessBg
                                            isStarted -> Color(0xFFFFF7E0)
                                            else -> MaterialTheme.colorScheme.primaryContainer
                                        }
                                    ) {
                                        Text(
                                            text = when {
                                                isCompleted -> "مرور"
                                                isStarted -> "ادامه"
                                                else -> "شروع"
                                            },
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            fontFamily = PersianFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.sp,
                                            color = when {
                                                isCompleted -> SuccessGreenDark
                                                isStarted -> CoinGoldDark
                                                else -> MaterialTheme.colorScheme.primary
                                            }
                                        )
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = "قفل",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** نشان تخفیف: «۵۰٪ تخفیف» درشت + قیمت اصلی خط‌خورده (v3.3.4) */
@Composable
internal fun DiscountBadge(price: Int, originalPrice: Int, discountPercent: Int, onDark: Boolean = false) {
    if (originalPrice > price && discountPercent > 0) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .background(Color(0xFFE53935), RoundedCornerShape(8.dp))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${discountPercent.toString().toPersianDigits()}٪ تخفیف",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                    fontFamily = PersianFontFamily
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatToman(originalPrice),
                style = MaterialTheme.typography.bodyMedium.copy(
                    textDecoration = TextDecoration.LineThrough,
                    fontWeight = FontWeight.Bold,
                    color = if (onDark) Color.White.copy(alpha = 0.85f)
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            )
        }
    }
}

/** کارت «باز کردن همهٔ دسته‌ها» — محصول haftad */
@Composable
fun UnlockAllCard(viewModel: PuzzleViewModel, gateUnlocked: Boolean = true, percent: Int = 100) {
    val allOwned = viewModel.allBatchesOwned()
    val activity = LocalContext.current as? ComponentActivity
    val allCfg = viewModel.unlockAllConfig()
    val price = allCfg.price.takeIf { it > 0 }?.let { formatToman(it) }
        ?: viewModel.skuPrices[allCfg.productId] ?: "۸۰٬۰۰۰ تومان"

    // تا کامل نشدن پیشرفت جدول‌های رایگان، قیمت و دکمهٔ خرید نمایش داده نمی‌شود
    if (!allOwned && !gateUnlocked) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = Color.Transparent,
            shadowElevation = 4.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.linearGradient(listOf(Color(0xFF0EA5E9), Color(0xFF0277BD))))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "باز کردن همهٔ دسته‌ها — ${percent.toString().toPersianDigits()}٪ پیشرفت",
                            fontFamily = PersianDisplayFontFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp,
                            color = Color.White
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "برای نمایش قیمت و خرید، جدول‌های رایگان را تا ۱۰۰٪ پیشرفت حل کنید.",
                        fontFamily = PersianFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }
            }
        }
        return
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        shadowElevation = 6.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF0284C7), RoyalIndigo)
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = null,
                            tint = Color(0xFFFDE047),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "باز کردن همهٔ دسته‌ها",
                            fontFamily = PersianDisplayFontFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = 17.sp,
                            color = Color.White
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "شامل ${viewModel.paidPuzzleCount().toString().toPersianDigits()} جدول — همیشه برای شما باز می‌ماند",
                            fontFamily = PersianFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                if (allOwned) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.2f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF86EFAC),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "همهٔ دسته‌ها برای شما باز است",
                                fontFamily = PersianFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color.White
                            )
                        }
                    }
                } else {
                    if (allCfg.originalPrice > allCfg.price && allCfg.discountPercent > 0) {
                        DiscountBadge(
                            price = allCfg.price,
                            originalPrice = allCfg.originalPrice,
                            discountPercent = allCfg.discountPercent,
                            onDark = true
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    GameActionButton(
                        text = "خرید همیشگی — ${price.toPersianDigits()}",
                        leadingIcon = Icons.Default.ShoppingCart,
                        gradientColors = listOf(Color(0xFFFDE047), CoinGold),
                        lipColor = CoinGoldDark,
                        contentColor = Color(0xFF451A03),
                        height = 54.dp,
                        cornerRadius = 15.dp,
                        shimmer = true,
                        enabled = !viewModel.purchaseInFlight,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            SoundManager.playClick()
                            if (activity != null) viewModel.buyProduct(activity, allCfg.productId)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun HomePuzzleCard(
    viewModel: PuzzleViewModel,
    puzzle: SharhPuzzle,
    progress: com.aistudio.sharhdarmatn.data.PuzzleProgressEntity?,
    number: Int,
    index: Int
) {
    val solvedCount = remember(progress?.userInput) {
        solvedWordsFromProgress(puzzle, progress?.userInput)
    }
    val totalWords = puzzle.words.size
    val isCompleted = progress?.isCompleted == true
    val isStarted = progress != null && progress.userInput.any { it != ' ' }
    val isLocked = viewModel.isPuzzleLocked(index)
    val interaction = remember { MutableInteractionSource() }

    Surface(
        onClick = {
            SoundManager.playClick()
            if (isLocked) {
                viewModel.navigateTo(Screen.PUZZLES)
            } else {
                viewModel.startPuzzle(puzzle)
            }
        },
        interactionSource = interaction,
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(
            1.dp,
            if (isCompleted) SuccessGreen.copy(alpha = 0.4f)
            else Color(0xFFBAE0F5)
        ),
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .pressBounce(0.975f, interaction)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFFFFFFFF), Color(0xFFECF7FE))
                    )
                )
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val context = LocalContext.current
            val painter = puzzlePhotoPainterFor(puzzle)
            // v3.5 — اولویت با ویدیوی پنل: "" یعنی حذف‌شده (نه عکس asset)، آدرس یعنی پخش آنلاین
            val serverVideo = viewModel.serverVideoFor(puzzle.id)
            val videoAsset = remember(puzzle.id, serverVideo) {
                if (serverVideo == null) VideoContent.videoAssetFor(context, puzzle.id) else null
            }
            val videoUrl = serverVideo?.takeIf { it.isNotBlank() }
            Box(
                modifier = Modifier
                    .size(width = 86.dp, height = 104.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF03045E).copy(alpha = 0.08f))
                    .border(1.dp, Color.White, RoundedCornerShape(12.dp))
            ) {
                if (videoAsset != null || videoUrl != null) {
                    var previewVideo by remember { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { previewVideo = true }
                            .background(Brush.verticalGradient(listOf(Color(0xFF0F2537), Color(0xFF0369A1)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "پخشِ ویدیو",
                            tint = Color.White,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                    if (previewVideo) {
                        val url = videoUrl
                        when {
                            url != null -> RemoteVideoPlayerDialog(url = url, onDismiss = { previewVideo = false }, cacheId = puzzle.id)
                            videoAsset != null -> VideoPlayerDialog(assetFileName = videoAsset) { previewVideo = false }
                        }
                    }
                } else if (painter != null) {
                    Image(
                        painter = painter,
                        contentDescription = "عکس جدول ${number.toString().toPersianDigits()}",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "عکس",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            fontFamily = PersianFontFamily,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                if (isCompleted) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "تکمیل شده",
                        tint = SuccessGreen,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(22.dp)
                            .background(Color.White, CircleShape)
                    )
                }
                if (isLocked) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "قفل — نیاز به خرید دسته",
                        tint = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .size(26.dp)
                            .background(Color(0xFF0F2537).copy(alpha = 0.55f), CircleShape)
                            .padding(5.dp)
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "جدول ${number.toString().toPersianDigits()}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = PersianDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${puzzle.cols.toString().toPersianDigits()} ستون × ${puzzle.rows.toString().toPersianDigits()} ردیف | ${totalWords.toString().toPersianDigits()} واژه",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = PersianFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(9.dp))

                val frac = if (totalWords == 0) 0f else (solvedCount.toFloat() / totalWords).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { frac },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(6.dp)),
                    color = if (isCompleted) SuccessGreen else Color(0xFF0EA5E9),
                    trackColor = Color(0xFFD2EAF7)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${solvedCount.toString().toPersianDigits()} از ${totalWords.toString().toPersianDigits()} واژه حل شده",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = PersianFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(8.dp))

            if (isLocked) {
                Button(
                    onClick = {
                        SoundManager.playClick()
                        viewModel.navigateTo(Screen.UNLOCK)
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "قفل",
                        fontWeight = FontWeight.Bold,
                        fontFamily = PersianFontFamily
                    )
                }
            } else {
                Button(
                    onClick = {
                        SoundManager.playClick()
                        viewModel.startPuzzle(puzzle)
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = when {
                            isCompleted -> SuccessGreen
                            isStarted -> CoinGold
                            else -> MaterialTheme.colorScheme.primary
                        },
                        contentColor = if (isStarted && !isCompleted) Color(0xFF451A03) else Color.White
                    ),
                    modifier = Modifier.pressBounce(0.94f)
                ) {
                    Text(
                        text = when {
                            isCompleted -> "مرور"
                            isStarted -> "ادامه"
                            else -> "شروع"
                        },
                        fontWeight = FontWeight.Bold,
                        fontFamily = PersianFontFamily
                    )
                }
            }
        }
    }
}

// ───────────────────────── قفل مرحله‌ای جدول‌های رایگان ─────────────────────────

/** جدول‌های رایگان (بالای صفحه + شانسی داخل دسته‌ها) — مبنای درصد پیشرفت */
internal val FREE_GATE_PUZZLES: List<SharhPuzzle> by lazy {
    val ids = MyketBilling.FREE_PUZZLE_IDS + MyketBilling.TOP_FREE_PUZZLE_IDS
    SharhPuzzleData.puzzles.filter { it.id in ids }
}

/** هدف حروف برای ۱۰۰٪: معادل سه جدول کامل — میانگین حروفِ جوابِ جدول‌های رایگان × ۳. */
internal val FREE_GATE_TARGET_LETTERS: Int by lazy {
    val list = FREE_GATE_PUZZLES
    if (list.isEmpty()) 1
    else ((list.sumOf { it.answerCellCount } / list.size) * 3).coerceAtLeast(1)
}

/** تعداد حروفِ درست‌حل‌شدهٔ یک جدول (فقط خانه‌های ANSWER با حرف مطابق جواب) */
internal fun solvedLettersFromProgress(puzzle: SharhPuzzle, userInput: String?): Int {
    if (userInput == null) return 0
    val inputs = userInput.padEnd(puzzle.rows * puzzle.cols, ' ')
    var count = 0
    for (r in 0 until puzzle.rows) {
        for (c in 0 until puzzle.cols) {
            val cell = puzzle.cellAt(r, c)
            if (cell.type != SharhCellType.ANSWER) continue
            val ch = inputs.getOrNull(r * puzzle.cols + c) ?: ' '
            if (ch != ' ' && normalizePersianChar(ch) == normalizePersianChar(cell.letter)) count++
        }
    }
    return count
}

/** درصد پیشرفت ۰ تا ۱۰۰ بر اساس مجموع حروفِ درست‌حل‌شده در جدول‌های رایگان */
internal fun freeProgressPercent(progressMap: Map<String, com.aistudio.sharhdarmatn.data.PuzzleProgressEntity>): Int {
    val solved = FREE_GATE_PUZZLES.sumOf { p -> solvedLettersFromProgress(p, progressMap[p.id]?.userInput) }
    return ((solved * 100L) / FREE_GATE_TARGET_LETTERS).toInt().coerceIn(0, 100)
}

/** نوار واضح پیشرفت زیر جدول‌های رایگان */
@Composable
private fun FreeProgressLine(percent: Int, unlocked: Boolean) {
    val isDark = LocalDarkTheme.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (unlocked) Color(0xFFE7F7EE)
            else if (isDark) com.aistudio.sharhdarmatn.ui.theme.DarkPrimary.copy(alpha = 0.12f)
            else Color(0xFFE8F6FB)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (unlocked) Icons.Default.CheckCircle else Icons.Default.Lock,
                    contentDescription = null,
                    tint = if (unlocked) Color(0xFF2E9E5B) else Color(0xFF0077B6),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "پیشرفت جدول‌های رایگان: ${percent.toString().toPersianDigits()}٪",
                    fontFamily = PersianFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    color = if (isDark) com.aistudio.sharhdarmatn.ui.theme.DarkOnPrimary
                    else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { percent / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(6.dp)),
                color = if (unlocked) Color(0xFF2E9E5B) else Color(0xFF00B4D8),
                trackColor = Color(0xFFD9EEF5)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (unlocked) "آفرین! جدول‌های قفل باز شدند و قیمت‌ها نمایش داده می‌شوند."
                else "برای باز شدن جدول‌های قفل و نمایش قیمت‌ها، حداقل سه جدول از جدول‌های رایگان را تا ۷۰ درصد حل کنید — تا رسیدن به ۱۰۰٪.",
                fontFamily = PersianFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (isDark) com.aistudio.sharhdarmatn.ui.theme.DarkOnPrimary.copy(alpha = 0.75f)
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )
        }
    }
}

/** تعداد واژه‌های درست‌حل‌شده از روی رشتهٔ پیشرفت ذخیره‌شده */
internal fun solvedWordsFromProgress(puzzle: SharhPuzzle, userInput: String?): Int {
    if (userInput == null) return 0
    val inputs = userInput.padEnd(puzzle.rows * puzzle.cols, ' ')
    return puzzle.words.count { word ->
        word.cells.all { (r, c) ->
            val ch = inputs.getOrNull(r * puzzle.cols + c) ?: ' '
            ch != ' ' && normalizePersianChar(ch) == normalizePersianChar(puzzle.cellAt(r, c).letter)
        }
    }
}

// ───────────────────────── دیالوگ امتیازدهی ─────────────────────────

@Composable
fun RatingDialog(viewModel: PuzzleViewModel) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = { viewModel.dismissRatingDialog() },
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TrophyBurstBadge(
                    icon = Icons.Default.Star,
                    tint = CoinGold,
                    bgColor = CoinBg,
                    size = 64.dp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "حمایت از ما",
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Black,
                    fontFamily = PersianDisplayFontFamily
                )
            }
        },
        text = {
            Text(
                text = "برای حمایت از ما و بهبود بازی، لطفاً نظر و امتیاز خود را ثبت کنید.",
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                fontFamily = PersianFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = { viewModel.rateApp(context) },
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("ثبت نظر", fontFamily = PersianFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.dismissRatingDialog() }) {
                Text("بستن", fontFamily = PersianFontFamily)
            }
        },
        shape = RoundedCornerShape(24.dp)
    )
}

// ───────────────────────── Settings ─────────────────────────

@Composable
fun SettingsScreen(viewModel: PuzzleViewModel) {
    var confirmReset by remember { mutableStateOf(false) }

    AppBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.statusBarsPadding())
            GameHeaderBar(
                title = "تنظیمات",
                subtitle = "شخصی‌سازی تجربهٔ بازی",
                onBack = { viewModel.handleBackPress() }
            )

            Spacer(Modifier.height(8.dp))

            SettingsToggleItem(
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                iconTint = MaterialTheme.colorScheme.primary,
                iconBg = Color(0xFFE0F2FE),
                title = "افکت‌های صوتی",
                subtitle = "فعال یا غیرفعال کردن صدای کلیدها و جلوه‌های بازی",
                checked = viewModel.isSoundEnabled,
                onToggle = { viewModel.toggleSound() }
            )

            Spacer(Modifier.height(14.dp))

            Surface(
                onClick = { confirmReset = true },
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.28f)),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(13.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "بازنشانی کل پیشرفت",
                            fontFamily = PersianFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = "پاک کردن جدول‌های حل‌شده، زمان و سکه‌ها",
                            fontFamily = PersianFontFamily,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            Text(
                text = "شرح در متن مشاهیر  •  نسخه ۳٫۰٫۲",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                ),
                fontFamily = PersianFontFamily,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 20.dp)
            )
            Spacer(modifier = Modifier.navigationBarsPadding())
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("بازنشانی پیشرفت", fontFamily = PersianDisplayFontFamily, fontWeight = FontWeight.Black) },
            text = {
                Text(
                    "آیا مطمئن هستید؟ تمام پیشرفت، زمان و سکه‌های شما پاک می‌شود.",
                    fontFamily = PersianFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmReset = false
                        viewModel.resetAllProgress()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("بله، پاک کن", fontFamily = PersianFontFamily, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text("انصراف", fontFamily = PersianFontFamily) }
            },
            shape = RoundedCornerShape(24.dp)
        )
    }
}

@Composable
private fun SettingsToggleItem(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(iconBg, RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = PersianFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = PersianFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
            Switch(checked = checked, onCheckedChange = { onToggle() })
        }
    }
}

// ───────────────────────── Help ─────────────────────────

@Composable
fun HelpScreen(viewModel: PuzzleViewModel) {
    val items = remember {
        listOf(
            "برای عمودی کردن، دوبار روی خانهٔ سؤال کلیک کنید — بسیار ساده است! تصور کنید الان روی یک خانهٔ سؤال کلیک کرده‌اید و در لاینِ افقی قرار دارید؛ برای عمودی کردن، دوباره روی همان خانهٔ سؤال کلیک کنید. به همین راحتی!",
            "در جدول «شرح در متن»، شرحِ هر واژه درون خودِ شبکه نوشته شده است؛ نه در فهرست کنار جدول.",
            "خانه‌های آبیِ روشن خانهٔ سرنخ هستند: متن سؤال در آن‌ها نوشته شده و فلشی که بیرونِ خانه و چسبیده به دیوارهٔ آن قرار دارد، جهت و محل شروع واژه را نشان می‌دهد.",
            "فلش چپ‌رو (بیرونِ دیوارِ چپِ خانهٔ سرنخ) یعنی واژهٔ افقی است و اولین حرفش بلافاصله سمت چپِ خانهٔ سرنخ قرار می‌گیرد (راست‌به‌چپ خوانده می‌شود).",
            "فلش پایین‌رو (بیرونِ دیوارِ پایینِ خانهٔ سرنخ) یعنی واژهٔ عمودی است و اولین حرفش بلافاصله زیرِ خانهٔ سرنخ قرار می‌گیرد.",
            "خانه‌های آبیِ هاشوردار فقط جداکننده‌اند و حرف و سؤالی ندارند.",
            "روی خانه‌های آبیِ روشنِ دوسؤالی دو سرنخ قرار دارد: نیمهٔ بالایی سرنخِ افقی و نیمهٔ پایینی سرنخِ عمودی است که با خط‌چین از هم جدا شده‌اند.",
            "خانه‌ها و سؤال‌های نارنجیِ ملایم، همه سؤال‌های موضوعیِ فردِ داخلِ عکس‌اند؛ اگر آن لاین‌ها را درست حل کنی، تمام رازهای زندگیِ شخصِ عکس پیدا می‌شود.",
            "با کلیک روی خانهٔ سؤال، نوارِ سؤال در اسلاتِ پایینِ صفحه (جای تبلیغِ همسان) بالا می‌آید و سؤالِ همان لاین را نشان می‌دهد؛ با کلیک روی خانهٔ حرف‌دار (لاین)، کی‌بوردِ دوطبقه جای آن در همان اسلات می‌نشیند.",
            "روی خانهٔ سرنخ کلیک کنید تا لاینِ همان سؤال انتخاب شود؛ در خانه‌های دوسؤالی، کلیکِ اول سؤالِ افقی و کلیکِ دوباره سؤالِ عمودی را نشان می‌دهد.",
            "روی هر خانهٔ حرف‌دار کلیک کنید تا کی‌بوردِ دوطبقه در اسلاتِ پایین جای تبلیغ را بگیرد. کی‌بورد همیشه حروفِ همان لاین انتخاب‌شده را دارد.",
            "نوارِ سؤال، کی‌بورد و تبلیغِ همسان هر سه هم‌اندازه‌اند و در یک اسلاتِ ثابتِ پایین صفحه جابه‌جا می‌شوند؛ چون ارتفاعِ اسلات ثابت است، اندازهٔ جدول هیچ‌وقت تغییر نمی‌کند و فضای خالی هم بین جدول و اسلات باز نمی‌شود.",
            "با جابه‌جا کردن جدول، نوارِ سؤال و کی‌بورد محو می‌شوند و اسلات به حالت عادی (تبلیغِ همسان) برمی‌گردد؛ دکمهٔ «کیبورد» در گوشهٔ نوارِ سؤال هم کیبورد را جای همان نوار می‌نشاند.",
            "عکسِ بالای جدول بخشی از سرنخ‌های موضوعی است؛ به آن دقت کنید.",
            "با دکمه‌های بزرگ‌نمایی یا حرکت دو انگشت (پینچ) می‌توانید جدول را زوم کنید.",
            "حروف درست به رنگ آبی و حروف اشتباه به رنگ قرمز نمایش داده می‌شوند."
        )
    }

    AppBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.statusBarsPadding())
            GameHeaderBar(
                title = "راهنمای بازی",
                subtitle = "نحوهٔ حل جدول‌های شرح در متن",
                onBack = { viewModel.handleBackPress() }
            )

            Spacer(Modifier.height(6.dp))

            items.forEachIndexed { index, text ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .background(
                                    if (index == 7) Color(0xFFFFEDD5) else MaterialTheme.colorScheme.primaryContainer,
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = (index + 1).toString().toPersianDigits(),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = PersianDisplayFontFamily,
                                    fontWeight = FontWeight.Black,
                                    color = if (index == 7) WarmOrangeDark else MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        // v3.4.2 — آیتم اول (روش عمودی کردن): «عمودی کردن» بولد و با رنگ متمایز
                        val guideStyled: AnnotatedString = if (index == 0) {
                            buildAnnotatedString {
                                append(text)
                                val phrase = "عمودی کردن"
                                var pi = text.indexOf(phrase)
                                while (pi >= 0) {
                                    addStyle(
                                        SpanStyle(
                                            fontWeight = FontWeight.ExtraBold,
                                            color = WarmOrangeDark
                                        ),
                                        pi,
                                        pi + phrase.length
                                    )
                                    pi = text.indexOf(phrase, pi + phrase.length)
                                }
                            }
                        } else {
                            AnnotatedString(text)
                        }
                        Text(
                            text = guideStyled,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = PersianFontFamily,
                                lineHeight = 22.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Spacer(modifier = Modifier.navigationBarsPadding())
        }
    }
}

// ───────────────────────── v3.2 — جدول‌های سروری (کاتالوگ پنل) ─────────────────────────

/** قیمت به تومان با جداکنندهٔ هزارگان فارسی — صفر یعنی رایگان */
internal fun formatToman(price: Int): String {
    if (price <= 0) return "رایگان"
    val grouped = price.toString().reversed().chunked(3).joinToString("٬").reversed()
    return grouped.toPersianDigits() + " تومان"
}

/** یکدست‌سازی قیمتِ برگشتیِ استور به تومان */
internal fun storePriceToToman(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val isRial = raw.contains("ریال")
    val isToman = raw.contains("تومان")
    if (!isRial && !isToman) return null
    val latin = StringBuilder()
    for (ch in raw) {
        when {
            ch in '۰'..'۹' -> latin.append(ch - '۰')
            ch in '٠'..'٩' -> latin.append(ch - '٠')
            ch in '0'..'9' -> latin.append(ch)
            ch == '٬' || ch == '،' || ch == ',' || ch == ' ' || ch == '٫' -> {}
        }
    }
    val value = latin.toString().toLongOrNull() ?: return null
    val toman = if (isRial) value / 10 else value
    return formatToman(toman.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt())
}

@Composable
private fun RemotePuzzlesSection(
    viewModel: PuzzleViewModel,
    progressMap: Map<String, com.aistudio.sharhdarmatn.data.PuzzleProgressEntity>,
    gateUnlocked: Boolean,
    onLockedClick: () -> Unit
) {
    val remoteList by viewModel.remotePuzzles.collectAsState()
    val syncState = viewModel.catalogSyncState
    val syncMessage = viewModel.catalogSyncMessage
    val context = LocalContext.current

    viewModel.showBuyDialogFor?.let { entity ->
        BuyPuzzleDialog(
            viewModel = viewModel,
            entity = entity,
            activity = context as? ComponentActivity
        )
    }

    val timeText = remember(viewModel.lastCatalogSyncTime) {
        if (viewModel.lastCatalogSyncTime == 0L) ""
        else SimpleDateFormat("HH:mm", Locale.US)
            .format(Date(viewModel.lastCatalogSyncTime))
            .toPersianDigits()
    }

    val spinAngle = if (syncState == "loading") {
        val transition = rememberInfiniteTransition(label = "SyncSpin")
        val a by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
            label = "SpinAngle"
        )
        a
    } else 0f

    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                SectionHeading(
                    title = "جدول‌های جدید آنلاین",
                    icon = Icons.Default.CloudDownload,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = when {
                        syncState == "loading" -> "در حال دریافت از سرور..."
                        syncMessage.isNotEmpty() -> syncMessage
                        remoteList.isEmpty() -> "با آنلاین شدن، جدول‌های تازه خودکار نمایش داده می‌شوند"
                        else -> "آخرین همگام‌سازی ساعت $timeText"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = PersianFontFamily,
                        color = if (syncState == "error") MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 2.dp
            ) {
                IconButton(
                    onClick = { viewModel.syncCatalog(manual = true) },
                    enabled = syncState != "loading",
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "تازه‌سازی جدول‌های جدید",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(22.dp)
                            .rotate(spinAngle)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (remoteList.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Campaign,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Text(
                        text = "هنوز جدول آنلاینی منتشر نشده؛ به‌محض انتشار، همین‌جا قرار می‌گیرد.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = PersianFontFamily
                        ),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            remoteList.forEachIndexed { index, entity ->
                RemotePuzzleCard(
                    viewModel = viewModel,
                    entity = entity,
                    progress = progressMap[entity.id],
                    number = index + 1,
                    gateUnlocked = gateUnlocked,
                    onLockedClick = onLockedClick
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun RemotePuzzleCard(
    viewModel: PuzzleViewModel,
    entity: RemotePuzzleEntity,
    progress: com.aistudio.sharhdarmatn.data.PuzzleProgressEntity?,
    number: Int,
    gateUnlocked: Boolean = true,
    onLockedClick: () -> Unit = {}
) {
    val unlocked = viewModel.isRemoteUnlocked(entity)
    // تا ۱۰۰٪ نشدن پیشرفت جدول‌های رایگان، قیمتِ جدول پولی نمایش داده نمی‌شود
    val needsGate = !unlocked && entity.price > 0 && !gateUnlocked
    val solvedCount = remember(progress?.userInput, entity.id) {
        val puzzle = viewModel.getPuzzleByIdAny(entity.id)
        if (puzzle == null) 0 else solvedWordsFromProgress(puzzle, progress?.userInput)
    }
    val totalWords = remember(entity.id) {
        viewModel.getPuzzleByIdAny(entity.id)?.words?.size ?: 0
    }
    val isCompleted = progress?.isCompleted == true
    val isStarted = progress != null && progress.userInput.any { it != ' ' }
    val interaction = remember { MutableInteractionSource() }

    Surface(
        onClick = {
            if (unlocked) viewModel.startRemotePuzzle(entity)
            else if (needsGate) onLockedClick()
            else viewModel.requestPurchase(entity)
        },
        interactionSource = interaction,
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, Color(0xFFBAE0F5)),
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .pressBounce(0.975f, interaction)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFFFFFFFF), Color(0xFFECF7FE))
                    )
                )
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 86.dp, height = 104.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF03045E).copy(alpha = 0.08f))
                    .border(1.dp, Color.White, RoundedCornerShape(12.dp))
            ) {
                val thumbUrl = entity.thumbUrl.ifEmpty { entity.imageUrl }
                if (thumbUrl.isNotEmpty()) {
                    Image(
                        painter = rememberAsyncImagePainter(model = thumbUrl),
                        contentDescription = "عکس جدول سروری ${entity.title}",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "عکس",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            fontFamily = PersianFontFamily,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                if (isCompleted) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "تکمیل شده",
                        tint = SuccessGreen,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(22.dp)
                            .background(Color.White, CircleShape)
                    )
                }
                if (!unlocked) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF0F2537).copy(alpha = 0.38f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "قفل",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "جدول ${number.toString().toPersianDigits()}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = PersianDisplayFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (totalWords > 0)
                        "${totalWords.toString().toPersianDigits()} واژه"
                    else entity.title,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = PersianFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (needsGate) "🔒 با تکمیل جدول‌های رایگان باز می‌شود" else formatToman(entity.price),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = PersianFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        color = when {
                            needsGate -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            entity.price == 0 || unlocked -> SuccessGreenDark
                            else -> WarmOrangeDark
                        }
                    )
                )
                val hasDiscount = entity.originalPrice > entity.price && entity.discountPercent > 0
                if (!needsGate && hasDiscount) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .background(Color(0xFFE53935), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "${entity.discountPercent.toString().toPersianDigits()}٪ تخفیف",
                                color = Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 13.sp,
                                fontFamily = PersianFontFamily
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = formatToman(entity.originalPrice),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = PersianFontFamily,
                                fontSize = 12.sp,
                                textDecoration = TextDecoration.LineThrough,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        )
                    }
                }
                if (totalWords > 0) {
                    Spacer(Modifier.height(6.dp))
                    val frac = (solvedCount.toFloat() / totalWords).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { frac },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        color = if (isCompleted) SuccessGreen else Color(0xFF0EA5E9),
                        trackColor = Color(0xFFD2EAF7)
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = "${solvedCount.toString().toPersianDigits()} از ${totalWords.toString().toPersianDigits()} واژه حل شده",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = PersianFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            Button(
                onClick = {
                    if (unlocked) viewModel.startRemotePuzzle(entity)
                    else if (needsGate) onLockedClick()
                    else viewModel.requestPurchase(entity)
                },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = when {
                        needsGate -> MaterialTheme.colorScheme.onSurfaceVariant
                        !unlocked -> WarmOrange
                        isCompleted -> SuccessGreen
                        isStarted -> CoinGold
                        else -> MaterialTheme.colorScheme.primary
                    },
                    contentColor = if (isStarted && !isCompleted && unlocked) Color(0xFF451A03) else Color.White
                ),
                modifier = Modifier.pressBounce(0.94f)
            ) {
                Text(
                    text = when {
                        needsGate -> "قفل"
                        !unlocked -> "خرید"
                        isCompleted -> "مرور"
                        isStarted -> "ادامه"
                        else -> "شروع"
                    },
                    fontWeight = FontWeight.Bold,
                    fontFamily = PersianFontFamily
                )
            }
        }
    }
}

@Composable
private fun BuyPuzzleDialog(
    viewModel: PuzzleViewModel,
    entity: RemotePuzzleEntity,
    activity: ComponentActivity?
) {
    AlertDialog(
        onDismissRequest = { viewModel.dismissBuyDialog() },
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "خرید جدول",
                fontWeight = FontWeight.Black,
                fontFamily = PersianDisplayFontFamily
            )
        },
        text = {
            Column {
                Text(
                    text = entity.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = PersianFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(Modifier.height(8.dp))
                val hasDiscount = entity.originalPrice > entity.price && entity.discountPercent > 0
                if (hasDiscount) {
                    Box(
                        modifier = Modifier
                            .background(Color(0xFFE53935), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${entity.discountPercent.toString().toPersianDigits()}٪ تخفیف",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp,
                            fontFamily = PersianFontFamily
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "قیمت: ${formatToman(entity.price)}",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFE8590C)
                        )
                    )
                    if (hasDiscount) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = formatToman(entity.originalPrice),
                            style = MaterialTheme.typography.bodySmall.copy(
                                textDecoration = TextDecoration.LineThrough,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "پرداخت در صفحهٔ مایکت انجام می‌شود. بعد از خرید، این جدول همیشه باز می‌ماند؛ با نصبِ دوبارهٔ اپ هم با «بازیابی خریدها» برمی‌گردد.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = PersianFontFamily
                    )
                )
                if (entity.sku.isBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "این جدول هنوز شناسهٔ خرید (SKU) ندارد — در پنل مدیریت مقدار sku را تنظیم کنید.",
                        style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.error),
                        fontFamily = PersianFontFamily
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (activity != null && entity.sku.isNotBlank()) {
                        viewModel.confirmPurchase(entity, activity)
                    } else {
                        viewModel.dismissBuyDialog()
                    }
                },
                enabled = entity.sku.isNotBlank(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = "خرید از مایکت",
                    fontFamily = PersianFontFamily,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = {
                viewModel.dismissBuyDialog()
                viewModel.restorePurchases()
            }) {
                Text(
                    text = "بازیابی خریدها",
                    fontFamily = PersianFontFamily
                )
            }
        }
    )
}
