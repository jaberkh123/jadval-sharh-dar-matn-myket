package com.aistudio.sharhdarmatn.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.sharhdarmatn.data.SharhWord
import com.aistudio.sharhdarmatn.ui.theme.CoinBg
import com.aistudio.sharhdarmatn.ui.theme.CoinGold
import com.aistudio.sharhdarmatn.ui.theme.CoinGoldDark
import com.aistudio.sharhdarmatn.ui.theme.PersianDisplayFontFamily
import com.aistudio.sharhdarmatn.ui.theme.PersianFontFamily
import com.aistudio.sharhdarmatn.ui.theme.SuccessBg
import com.aistudio.sharhdarmatn.ui.theme.SuccessGreen
import com.aistudio.sharhdarmatn.ui.theme.SuccessGreenDark
import com.aistudio.sharhdarmatn.ui.theme.WarmOrangeDark

@Composable
fun GameScreen(viewModel: PuzzleViewModel) {
    viewModel.activePuzzle ?: return
    val showHintMenuState = remember { mutableStateOf(false) }
    var showVideoPlayer by remember { mutableStateOf(false) }

    val entryAdContext = LocalContext.current
    LaunchedEffect(viewModel.shouldShowEntryInterstitial) {
        if (viewModel.shouldShowEntryInterstitial) {
            viewModel.consumeEntryInterstitialFlag()
            viewModel.showEntryInterstitialAd(entryAdContext)
        }
    }

    var suppressAutoScroll by remember { mutableStateOf(false) }
    val keyboardHeightPx = remember { mutableFloatStateOf(0f) }
    val questionBarHeightPx = remember { mutableFloatStateOf(0f) }
    val panelHeightDp = (LocalConfiguration.current.screenHeightDp / 10).dp

    AppBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // ─────────── نوار بالا ───────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 3.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                ) {
                    IconButton(
                        onClick = { viewModel.handleBackPress() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "بازگشت",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = viewModel.activePuzzleLabel(),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = PersianDisplayFontFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = 17.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "شرح در متن مشاهیر",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = PersianFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp
                        )
                    )
                }

                if (viewModel.activeVideoUrl().isNotEmpty()) {
                    val videoInteraction = remember { MutableInteractionSource() }
                    Surface(
                        onClick = {
                            viewModel.hideKeyboard()
                            showVideoPlayer = true
                        },
                        interactionSource = videoInteraction,
                        shape = RoundedCornerShape(50),
                        color = Color(0xFFFFEDD5),
                        border = BorderStroke(1.2.dp, WarmOrangeDark.copy(alpha = 0.35f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .height(42.dp)
                            .pressBounce(0.94f, videoInteraction)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "ویدیوی جدول",
                                tint = WarmOrangeDark,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "ویدیو",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    color = WarmOrangeDark
                                ),
                                fontFamily = PersianFontFamily
                            )
                        }
                    }
                }

                // دکمهٔ راهنمایی
                val hintInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = {
                        SoundManager.playClick()
                        showHintMenuState.value = true
                    },
                    interactionSource = hintInteraction,
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .height(42.dp)
                        .pressBounce(0.94f, hintInteraction)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lightbulb,
                            contentDescription = "راهنمایی",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = "راهنمایی",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.secondary
                            ),
                            fontFamily = PersianFontFamily
                        )
                    }
                }

                CoinBadge(
                    coins = viewModel.getTotalCoins(),
                    onClick = {
                        SoundManager.playClick()
                        viewModel.navigateTo(Screen.UNLOCK)
                    }
                )
            }

            // ─────────── جدول ───────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                SharhGrid(
                    viewModel = viewModel,
                    keyboardHeightPx = keyboardHeightPx,
                    questionBarHeightPx = questionBarHeightPx,
                    suppressAutoScroll = suppressAutoScroll,
                    onUserManualScroll = { suppressAutoScroll = true },
                    onCellInteracted = { suppressAutoScroll = false }
                )
            }

            // ─────────── اسلاتِ ثابتِ پایین ───────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(panelHeightDp)
            ) {
                NativeAdSlot(modifier = Modifier.fillMaxSize())

                androidx.compose.animation.AnimatedVisibility(
                    visible = viewModel.isQuestionBarVisible && viewModel.activeWord != null,
                    enter = expandVertically(animationSpec = tween(220)) + fadeIn(tween(220)),
                    exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(tween(180))
                ) {
                    QuestionBar(
                        word = viewModel.activeWord,
                        panelHeight = panelHeightDp,
                        onKeyboardToggle = { viewModel.showKeyboardFromQuestionBar() },
                        onHeightChanged = { questionBarHeightPx.floatValue = it.toFloat() }
                    )
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = viewModel.isKeyboardVisible && viewModel.activeWord != null,
                    enter = slideInVertically(animationSpec = tween(220)) { it } + fadeIn(tween(220)),
                    exit = slideOutVertically(animationSpec = tween(180)) { it } + fadeOut(tween(180))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(panelHeightDp)
                            .onSizeChanged { keyboardHeightPx.floatValue = it.height.toFloat() }
                            .shadow(14.dp, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                            .background(
                                brush = Brush.verticalGradient(
                                    listOf(Color(0xFFF0F7FC), Color(0xFFDCEBF5))
                                ),
                                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
                            )
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 5.dp)
                    ) {
                        PersianOnScreenKeyboard(
                            word = viewModel.activeWord,
                            onCharTyped = { viewModel.onKeyPressed(it) },
                            onBackspace = { viewModel.onBackspacePressed() },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.navigationBarsPadding())
        }
    }

    if (showHintMenuState.value) {
        HintMenuDialog(
            onRevealLetter = { viewModel.useHintRevealLetter(); showHintMenuState.value = false },
            onRevealWord = { viewModel.useHintRevealWord(); showHintMenuState.value = false },
            onClearWrong = { viewModel.useHintClearWrong(); showHintMenuState.value = false },
            onDismiss = { showHintMenuState.value = false }
        )
    }

    if (viewModel.showHintResultDialog) {
        HintResultDialog(viewModel)
    }

    if (viewModel.showCompletedDialog) {
        GameCompletionDialog(viewModel)
    }

    if (viewModel.showIncorrectCompletionDialog) {
        GameIncorrectCompletionDialog(viewModel)
    }

    if (viewModel.showOnboarding) {
        OnboardingDialog(viewModel)
    }

    if (showVideoPlayer) {
        RemoteVideoPlayerDialog(
            url = viewModel.activeVideoUrl(),
            onDismiss = { showVideoPlayer = false },
            cacheId = viewModel.activePuzzle?.id
        )
    }
}

@Composable
fun QuestionBar(
    word: SharhWord?,
    panelHeight: Dp,
    onKeyboardToggle: () -> Unit,
    onHeightChanged: (Int) -> Unit
) {
    if (word == null) return
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(panelHeight)
            .onSizeChanged { onHeightChanged(it.height) }
            .shadow(14.dp, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            .background(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
            )
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
            )
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight(0.68f)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50))
            )
            Spacer(Modifier.width(10.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = word.clue,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 16.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        fontFamily = PersianFontFamily
                    )
                }
            }

            Spacer(Modifier.width(10.dp))

            val kbInteraction = remember { MutableInteractionSource() }
            Surface(
                onClick = {
                    SoundManager.playClick()
                    onKeyboardToggle()
                },
                interactionSource = kbInteraction,
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 3.dp,
                modifier = Modifier
                    .height(42.dp)
                    .pressBounce(0.93f, kbInteraction)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Keyboard,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "کیبورد",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = Color.White
                        ),
                        fontFamily = PersianFontFamily
                    )
                }
            }
        }
    }
}

@Composable
private fun HintOptionRow(
    title: String,
    costText: String,
    icon: ImageVector,
    tint: Color,
    bg: Color,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        shape = RoundedCornerShape(16.dp),
        color = bg,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .pressBounce(0.96f, interaction)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = title,
                fontFamily = PersianFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            StatusPill(text = costText, bgColor = CoinBg, textColor = CoinGoldDark)
        }
    }
}

@Composable
fun HintMenuDialog(
    onRevealLetter: () -> Unit,
    onRevealWord: () -> Unit,
    onClearWrong: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Lightbulb,
                    contentDescription = null,
                    tint = CoinGold,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "انتخاب نوع راهنمایی",
                    fontWeight = FontWeight.Black,
                    fontFamily = PersianDisplayFontFamily
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HintOptionRow(
                    title = "آشکار کردن حرف فعال",
                    costText = "۳۰ سکه",
                    icon = Icons.Default.TextFields,
                    tint = MaterialTheme.colorScheme.primary,
                    bg = Color(0xFFE0F2FE),
                    onClick = onRevealLetter
                )
                HintOptionRow(
                    title = "آشکار کردن کل کلمه",
                    costText = "۱۰۰ سکه",
                    icon = Icons.Default.Psychology,
                    tint = MaterialTheme.colorScheme.secondary,
                    bg = Color(0xFFCCFBF1),
                    onClick = onRevealWord
                )
                HintOptionRow(
                    title = "حذف تمام حروف غلط",
                    costText = "۳۰ سکه",
                    icon = Icons.Default.Delete,
                    tint = MaterialTheme.colorScheme.error,
                    bg = Color(0xFFFEE2E2),
                    onClick = onClearWrong
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("انصراف", fontFamily = PersianFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        shape = RoundedCornerShape(24.dp)
    )
}

@Composable
fun HintResultDialog(viewModel: PuzzleViewModel) {
    AlertDialog(
        onDismissRequest = { viewModel.dismissHintResultDialog() },
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = viewModel.hintDialogTitle,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                fontWeight = FontWeight.Black,
                fontFamily = PersianDisplayFontFamily
            )
        },
        text = {
            Text(
                text = viewModel.hintDialogContent,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                fontFamily = PersianFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            GameActionButton(
                text = "متوجه شدم",
                height = 48.dp,
                cornerRadius = 14.dp,
                modifier = Modifier.fillMaxWidth(),
                onClick = { viewModel.dismissHintResultDialog() }
            )
        },
        shape = RoundedCornerShape(24.dp)
    )
}

@Composable
fun GameCompletionDialog(viewModel: PuzzleViewModel) {
    AlertDialog(
        onDismissRequest = { viewModel.closeCompletedDialog() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(26.dp),
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TrophyBurstBadge(
                    icon = Icons.Default.EmojiEvents,
                    tint = CoinGold,
                    bgColor = CoinBg,
                    size = 76.dp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "آفرین! جدول حل شد",
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Black,
                    fontFamily = PersianDisplayFontFamily,
                    fontSize = 22.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatMiniBox("زمان", formatTime(viewModel.timerSeconds), Modifier.weight(1f))
                    StatMiniBox("واژه‌ها", viewModel.countSolvedWords().toString().toPersianDigits(), Modifier.weight(1f))
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SuccessBg,
                    border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "۱۰۰ سکه جایزه گرفتی!",
                        modifier = Modifier.padding(vertical = 10.dp),
                        textAlign = TextAlign.Center,
                        fontFamily = PersianDisplayFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = SuccessGreenDark
                    )
                }
            }
        },
        confirmButton = {
            GameActionButton(
                text = "ادامه",
                gradientColors = listOf(Color(0xFF34D399), SuccessGreenDark),
                lipColor = Color(0xFF065F46),
                height = 50.dp,
                cornerRadius = 15.dp,
                shimmer = true,
                modifier = Modifier.fillMaxWidth(),
                onClick = { viewModel.closeCompletedDialog() }
            )
        }
    )
}

@Composable
private fun StatMiniBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                fontFamily = PersianFontFamily,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                fontFamily = PersianDisplayFontFamily,
                fontWeight = FontWeight.Black,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun GameIncorrectCompletionDialog(viewModel: PuzzleViewModel) {
    AlertDialog(
        onDismissRequest = { viewModel.closeIncorrectCompletionDialog() },
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .background(MaterialTheme.colorScheme.errorContainer, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "چند جا هنوز اشتباه است",
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Black,
                    fontFamily = PersianDisplayFontFamily
                )
            }
        },
        text = {
            Text(
                text = "همهٔ خانه‌ها پر شده‌اند ولی بعضی حروف درست نیستند. حروف قرمز را بازبینی کن.",
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                fontFamily = PersianFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            GameActionButton(
                text = "بررسی می‌کنم",
                height = 48.dp,
                cornerRadius = 14.dp,
                modifier = Modifier.fillMaxWidth(),
                onClick = { viewModel.closeIncorrectCompletionDialog() }
            )
        },
        shape = RoundedCornerShape(24.dp)
    )
}

@Composable
fun OnboardingDialog(viewModel: PuzzleViewModel) {
    val tips = remember {
        listOf(
            "شرحِ هر واژه درون خودِ جدول نوشته شده و فلشِ کنار آن، جهت و محل شروع واژه را نشان می‌دهد.",
            "روی خانهٔ سرنخ (آبی یا نارنجی) کلیک کنی، نوارِ سؤال در پایین صفحه بالا می‌آید؛ با دکمهٔ «کیبورد» یا کلیک روی خانه‌های حرف‌دار، کیبوردِ دوطبقه باز می‌شود.",
            "کیبوردِ دوطبقه حروفِ همان لاین انتخاب‌شده را دارد و با جابه‌جا کردن جدول محو می‌شود.",
            "عکس بالای جدول بخشی از سؤال‌های موضوعی است."
        )
    }
    AlertDialog(
        onDismissRequest = { viewModel.dismissOnboarding() },
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "راهنمای کوتاه بازی",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = PersianDisplayFontFamily,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                ),
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                tips.forEachIndexed { idx, tip ->
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = (idx + 1).toString().toPersianDigits(),
                                fontFamily = PersianDisplayFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = tip,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = PersianFontFamily,
                                lineHeight = 20.sp
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            GameActionButton(
                text = "بسیار خب، شروع بازی!",
                height = 50.dp,
                cornerRadius = 15.dp,
                modifier = Modifier.fillMaxWidth(),
                onClick = { viewModel.dismissOnboarding() }
            )
        },
        shape = RoundedCornerShape(24.dp)
    )
}
