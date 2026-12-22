package com.aistudio.sharhdarmatn.online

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
import com.aistudio.sharhdarmatn.ui.theme.LocalDarkTheme



// ── رنگ‌های سلول از پالت خواهر (theme/Color.kt) ──
val LightBlock = Color(0xFF1E2225) // Soft Dark Cell Block
val DarkBlock = Color(0xFF08090A)  // Pitch Black Cell Block
val CorrectLight = Color(0xFFE6F4EA)
val CorrectDark = Color(0xFF163220)
val CellDarkBg = Color(0xFF26292D)
val IncorrectLight = Color(0xFFFFEBEE)
val IncorrectDark = Color(0xFF401C1F)
val CorrectTextLight = Color(0xFF137333)
val CorrectTextDark = Color(0xFF81C784)

@Composable
fun CrosswordCell(
    row: Int,
    col: Int,
    cellSize: Dp,
    isBlock: Boolean,
    userChar: Char,
    cellNumber: Int,
    isSelected: Boolean,
    isHighlighted: Boolean,
    showErrors: Boolean,
    isCorrect: Boolean,
    isWrong: Boolean,
    isMinimapMode: Boolean,
    isPartOfCorrectCompletedClue: Boolean,
    sharedInteractionSource: MutableInteractionSource,
    duelOwner: Boolean? = null,
    onClick: () -> Unit
) {
    val isDark = LocalDarkTheme.current

    // v2.02 — رقابت: خانهٔ حل‌شدهٔ من سبز روشن؛ حل‌شدهٔ حریف پس‌زمینهٔ قرمزِ
    // پررنگ‌تر از «اشتباه» + حاشیهٔ قرمز ضخیم تا کاربر اشتباه نگیرد
    val isOppCell = duelOwner == false
    val isMineCell = duelOwner == true

    // Determine colors based on correctness & selection
    val cellBg = when {
        isBlock -> if (isDark) DarkBlock else LightBlock
        isOppCell -> if (isDark) Color(0xFF4A1F22) else Color(0xFFFFD6D6) // حل حریف — قرمزِ مشخص
        isMineCell -> if (isDark) CorrectDark else CorrectLight // حل من — سبز روشن
        isSelected -> if (isDark) Color(0xFF1B5E20).copy(alpha = 0.5f) else Color(0xFFE8F5E9) // Soft Green Selection
        showErrors && isWrong -> if (isDark) IncorrectDark else IncorrectLight
        showErrors && isCorrect -> if (isDark) CorrectDark else CorrectLight
        isHighlighted -> if (isDark) Color(0xFF0D47A1).copy(alpha = 0.4f) else Color(0xFFE3F2FD) // Soft Blue Clue Highlight
        else -> if (isDark) CellDarkBg else MaterialTheme.colorScheme.surface
    }

    val textColor = when {
        isBlock -> Color.Transparent
        isOppCell -> if (isDark) Color(0xFFFF8A80) else Color(0xFFB71C1C) // حرف حل حریف — قرمز
        isMineCell -> if (isDark) CorrectTextDark else CorrectTextLight // حل من — سبز
        isWrong -> if (isDark) Color(0xFFE57373) else Color(0xFFD32F2F) // ALWAYS Red for wrong character
        isPartOfCorrectCompletedClue -> if (isDark) Color(0xFF81C784) else Color(0xFF2E7D32) // Green for correct completed word
        else -> MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = Modifier
            .size(cellSize)
            .background(cellBg)
            .border(
                width = when {
                    isOppCell -> 1.5.dp // حاشیهٔ قرمز خانهٔ حل حریف
                    isSelected -> 2.dp
                    isHighlighted -> 1.5.dp
                    else -> 0.5.dp
                },
                color = when {
                    isOppCell -> if (isDark) Color(0xFFFF5252) else Color(0xFFD63031)
                    isSelected -> if (isDark) Color(0xFF81C784) else Color(0xFF2E7D32) // Soft Green selected border
                    isHighlighted -> if (isDark) Color(0xFF64B5F6) else Color(0xFF1E88E5) // Soft Blue highlighted border
                    else -> if (isDark)
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                    else
                        MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f)
                }
            )
            .clickable(
                enabled = !isBlock,
                onClick = onClick,
                indication = null,
                interactionSource = sharedInteractionSource
            )
            .testTag("cell_${row}_${col}"),
        contentAlignment = Alignment.Center
    ) {
        // User entered character
        if (!isBlock && userChar != ' ') {
            val charFontSize = (cellSize.value * 0.58f).coerceAtMost(25f).sp
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = userChar.toString(),
                    fontSize = charFontSize,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                    textAlign = TextAlign.Center,
                    style = androidx.compose.ui.text.TextStyle(
                        platformStyle = androidx.compose.ui.text.PlatformTextStyle(
                            includeFontPadding = false
                        ),
                        textAlign = TextAlign.Center,
                        lineHeight = charFontSize
                    )
                )
            }
        }
    }
}


@Composable
fun CrosswordGrid(
    viewModel: PuzzleViewModel,
    isMinimapMode: Boolean,
    onMinimapModeChange: (Boolean) -> Unit,
    onCellClicked: (Int, Int) -> Unit
) {
    val puzzle = viewModel.activePuzzle ?: return
    val cellNumbers = remember(puzzle) { puzzle.getCellNumbers() }

    val rows = puzzle.rows
    val cols = puzzle.cols
    val isLargeGrid = cols > 10 || rows > 10

    val horizontalScrollState = rememberScrollState()
    val verticalScrollState = rememberScrollState()
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    // Direction tracking for scroll edge highlights (updated inside detectDragGestures to avoid rebuilds)
    var scrollDirectionX by remember { mutableStateOf(0) } // -1 for left, 1 for right, 0 for idle
    var scrollDirectionY by remember { mutableStateOf(0) } // -1 for up, 1 for down, 0 for idle

    // Pinch-to-zoom and pan gesture states
    var userScale by remember { mutableStateOf(1f) }
    var userOffsetX by remember { mutableStateOf(0f) }
    var userOffsetY by remember { mutableStateOf(0f) }

    val pingZoomWidget = remember { {} }

    // ---- Zoom reminder: flash the zoom buttons red if untouched for 10s (only once per grid) ----
    val zoomContext = LocalContext.current
    val zoomPrefs = remember(puzzle.id) {
        zoomContext.getSharedPreferences("crossword_prefs", android.content.Context.MODE_PRIVATE)
    }
    var zoomHintAlreadyShown by remember(puzzle.id) {
        mutableStateOf(zoomPrefs.getBoolean("zoom_hint_shown_${puzzle.id}", false))
    }
    var zoomFlashActive by remember(puzzle.id) { mutableStateOf(false) }
    // Incremented when the user presses a zoom button so the 10s idle countdown restarts.
    var zoomInteractionTick by remember(puzzle.id) { mutableStateOf(0) }

    fun stopZoomFlash() {
        zoomFlashActive = false
        zoomInteractionTick++
    }

    LaunchedEffect(puzzle.id, zoomInteractionTick) {
        if (zoomHintAlreadyShown) return@LaunchedEffect
        // If no zoom button was pressed within 10 seconds, start the red flash.
        delay(10_000)
        zoomHintAlreadyShown = true
        zoomPrefs.edit().putBoolean("zoom_hint_shown_${puzzle.id}", true).apply()
        zoomFlashActive = true
        // The flash lasts for 10 seconds (or until the user presses a zoom button).
        delay(10_000)
        zoomFlashActive = false
    }

    // Red pulsing alpha used to "flash" the zoom buttons and their border.
    val zoomFlashTransition = rememberInfiniteTransition(label = "zoomFlash")
    val zoomFlashAlpha by zoomFlashTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.15f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 450), RepeatMode.Reverse),
        label = "zoomFlashAlpha"
    )
    val zoomFlashColor = Color(0xFFFF3B30)
    val zoomFlashStroke =
        if (zoomFlashActive) BorderStroke(2.dp, zoomFlashColor.copy(alpha = 0.5f + 0.5f * zoomFlashAlpha))
        else BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))

    LaunchedEffect(isMinimapMode, puzzle) {
        userScale = 1f
        userOffsetX = 0f
        userOffsetY = 0f
    }

    val isScrollingX = horizontalScrollState.isScrollInProgress
    val isScrollingY = verticalScrollState.isScrollInProgress

    // Read edges in derivedStateOf to prevent parent recomposition on every pixel scroll
    val isAtLeftEdge by remember { derivedStateOf { horizontalScrollState.value == 0 } }
    val isAtRightEdge by remember { derivedStateOf { horizontalScrollState.value == horizontalScrollState.maxValue } }
    val isAtTopEdge by remember { derivedStateOf { verticalScrollState.value == 0 } }
    val isAtBottomEdge by remember { derivedStateOf { verticalScrollState.value == verticalScrollState.maxValue } }

    // Smoothly animate the alpha for each of the 4 glows
    val leftGlowAlpha by animateFloatAsState(
        targetValue = if (isScrollingX && (scrollDirectionX == -1 || isAtLeftEdge)) 0.8f else 0f,
        animationSpec = tween(300),
        label = "leftGlow"
    )

    val rightGlowAlpha by animateFloatAsState(
        targetValue = if (isScrollingX && (scrollDirectionX == 1 || isAtRightEdge)) 0.8f else 0f,
        animationSpec = tween(300),
        label = "rightGlow"
    )

    val topGlowAlpha by animateFloatAsState(
        targetValue = if (isScrollingY && (scrollDirectionY == -1 || isAtTopEdge)) 0.8f else 0f,
        animationSpec = tween(300),
        label = "topGlow"
    )

    val bottomGlowAlpha by animateFloatAsState(
        targetValue = if (isScrollingY && (scrollDirectionY == 1 || isAtBottomEdge)) 0.8f else 0f,
        animationSpec = tween(300),
        label = "bottomGlow"
    )

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Fixed Percentage Zoom Control Widget Bar (Top-Left above the grid - sleek vertical layout)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 1.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Surface(
                    modifier = Modifier
                        .shadow(2.dp, RoundedCornerShape(10.dp)),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                    tonalElevation = 2.dp,
                    border = zoomFlashStroke
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(1.dp),
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.dp)
                    ) {
                        IconButton(
                            onClick = {
                                stopZoomFlash()
                                // v3.2.2: سقفِ زوم ۳۰۰٪ (قاعدهٔ کاربر)
                                val nextScale = (userScale - 0.25f).coerceIn(1.0f, 3f)
                                userScale = nextScale
                                if (nextScale <= 1.02f) {
                                    userOffsetX = 0f
                                    userOffsetY = 0f
                                }
                            },
                            modifier = Modifier.size(24.dp),
                            enabled = userScale > 1.01f
                        ) {
                            Icon(
                                imageVector = Icons.Default.Remove,
                                contentDescription = "کاهش بزرگنمایی",
                                modifier = Modifier.size(14.dp),
                                tint = if (zoomFlashActive)
                                    zoomFlashColor.copy(alpha = 0.4f + 0.6f * zoomFlashAlpha)
                                else if (userScale > 1.01f) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            )
                        }

                        val pctValue = (userScale * 100).toInt()
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    userScale = if (userScale > 1.05f) 1.0f else 1.5f
                                    if (userScale == 1.0f) {
                                        userOffsetX = 0f
                                        userOffsetY = 0f
                                    }
                                }
                                .padding(horizontal = 4.dp, vertical = 0.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$pctValue%",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = if (userScale > 1.05f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }

                        IconButton(
                            onClick = {
                                stopZoomFlash()
                                // v3.2.2: سقفِ زوم ۳۰۰٪ (قاعدهٔ کاربر)
                                val nextScale = (userScale + 0.25f).coerceIn(1.0f, 3f)
                                userScale = nextScale
                            },
                            modifier = Modifier.size(24.dp),
                            enabled = userScale < 3f
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "افزایش بزرگنمایی",
                                modifier = Modifier.size(14.dp),
                                tint = if (zoomFlashActive)
                                    zoomFlashColor.copy(alpha = 0.4f + 0.6f * zoomFlashAlpha)
                                else if (userScale < 3f) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            )
                        }
                    }
                }
            }

            BoxWithConstraints(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxWidth()
                .background(Color.Transparent)
        ) {
            val maxBoxWidth = maxWidth
            val maxBoxHeight = maxHeight
            val rawSquareSize = if (maxBoxHeight > 0.dp && maxBoxHeight < maxBoxWidth) maxBoxHeight else maxBoxWidth
            val availableSquareSize = (rawSquareSize - 6.dp).coerceAtLeast(100.dp)
            val isScrollableActive = isLargeGrid && !isMinimapMode

            val maxGridDim = maxOf(rows, cols)
            val cellSize = if (isScrollableActive) maxOf(44.dp, availableSquareSize / 7) else availableSquareSize / maxGridDim
            val gridWidth = cellSize * cols
            val gridHeight = cellSize * rows

            val activeRow = viewModel.activeRow
            val activeCol = viewModel.activeCol

            // Requirement: Prevent jump/lag when zooming. Calculate bounds and animate together.
            val maxScrollX = with(density) { (gridWidth - maxBoxWidth).toPx().coerceAtLeast(0f) }
            val maxScrollY = with(density) { (gridHeight - maxBoxWidth).toPx().coerceAtLeast(0f) }

            // Auto-scroll to selected cell if grid is large and we are NOT in minimap mode
            if (isLargeGrid) {
                LaunchedEffect(activeRow, activeCol, isMinimapMode) {
                    if (activeRow != -1 && activeCol != -1 && !isMinimapMode) {
                        kotlinx.coroutines.delay(50)
                        val cellPx = with(density) { cellSize.toPx() }
                        val viewportWidthPx = with(density) { maxBoxWidth.toPx() }

                        val cellLeftPx = cellPx * activeCol
                        val cellTopPx = cellPx * activeRow

                        val targetScrollX = (cellLeftPx - (viewportWidthPx / 2f) + (cellPx / 2f))
                            .coerceIn(0f, maxScrollX)
                            .toInt()
                        val targetScrollY = (cellTopPx - (viewportWidthPx / 2f) + (cellPx / 2f))
                            .coerceIn(0f, maxScrollY)
                            .toInt()

                        // Animate horizontally and vertically simultaneously for beautiful diagonal motion (snappy 350ms)
                        launch {
                            horizontalScrollState.animateScrollTo(targetScrollX, animationSpec = tween(350, easing = FastOutSlowInEasing))
                        }
                        launch {
                            verticalScrollState.animateScrollTo(targetScrollY, animationSpec = tween(350, easing = FastOutSlowInEasing))
                        }
                    }
                }
            }

            // Tracking cell clicks to manage overlay fade timers
            var lastClickTime by remember { mutableStateOf(0L) }
            LaunchedEffect(activeRow, activeCol) {
                if (activeRow != -1 && activeCol != -1) {
                    lastClickTime = System.currentTimeMillis()
                }
            }

            // Cell clicked flash highlight overlay animation state
            val clickHighlightAlpha = remember { Animatable(0f) }
            LaunchedEffect(lastClickTime) {
                if (activeRow != -1 && activeCol != -1 && !isMinimapMode) {
                    clickHighlightAlpha.snapTo(0.85f)
                    clickHighlightAlpha.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(550, easing = FastOutSlowInEasing)
                    )
                }
            }

            // 1. Clipped Cell Grid Container (keeps grid cells inside elegant rounded border)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .padding(3.dp)
            ) {
                // Scrollable & transformable view port
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(isScrollableActive) {
                            detectTransformGestures { centroid, pan, zoom, rotation ->
                                pingZoomWidget()

                                 // v3.2.1: سقفِ زوم تا ۳۰۰٪ (قاعدهٔ کاربر — هم‌سو با جدول اصلی)
                                 val newScale = (userScale * zoom).coerceIn(1f, 3f)
                                userScale = newScale

                                val boxWidthPx = with(density) { maxBoxWidth.toPx() }

                                if (newScale > 1.02f) {
                                    val maxExtraX = (boxWidthPx * (newScale - 1f)) / 2f
                                    val maxExtraY = (boxWidthPx * (newScale - 1f)) / 2f
                                    userOffsetX = (userOffsetX + pan.x).coerceIn(-maxExtraX, maxExtraX)
                                    userOffsetY = (userOffsetY + pan.y).coerceIn(-maxExtraY, maxExtraY)
                                } else {
                                    userOffsetX = 0f
                                    userOffsetY = 0f
                                }

                                if (isScrollableActive && newScale <= 1.02f) {
                                    scrollDirectionX = if (pan.x > 0.5f) -1 else if (pan.x < -0.5f) 1 else scrollDirectionX
                                    scrollDirectionY = if (pan.y > 0.5f) -1 else if (pan.y < -0.5f) 1 else scrollDirectionY
                                    horizontalScrollState.dispatchRawDelta(-pan.x)
                                    verticalScrollState.dispatchRawDelta(-pan.y)
                                }
                            }
                        }
                        .then(
                            if (isScrollableActive && userScale <= 1.02f) {
                                Modifier
                                    .horizontalScroll(horizontalScrollState, enabled = false)
                                    .verticalScroll(verticalScrollState, enabled = false)
                            } else {
                                Modifier
                            }
                        )
                ) {
                    // v2.18 — فیکس ریشه‌ای «گرید آینه‌ای فارسی»: چیدمان سلول‌ها همیشه LTR.
                    // دادهٔ همهٔ دسته‌های فارسی با قرارداد «حرف iامِ across در startCol - i» ذخیره شده
                    // که فقط زیر چیدمان LTR درست دیده می‌شود (حرف اول در راست‌ترین خانهٔ کلمه،
                    // شمارهٔ ۱ در بالا-راست، تایپ به سمت چپ) — دقیقاً مثل v2.08 و قبل‌تر.
                    // provider شرطی v2.09 برای جدول فارسی RTL می‌گذاشت و کل گرید را آینه می‌کرد
                    // (بلوک‌ها + حروف + شماره‌ها) — علت اینکه «پایکوب» از چپ به راست دیده می‌شد.
                    // انگلیسی (rtl=false، قرارداد startCol + i) نیز زیر LTR درست است؛ شرط حذف شد.
                    CompositionLocalProvider(
                        LocalLayoutDirection provides LayoutDirection.Ltr
                    ) {
                    // Precompute highlighted cell indices to avoid expensive search in inner loop (reduces lookup from O(N*C) to O(1))
                    val activeClue = remember(activeRow, activeCol, viewModel.activeDirection, puzzle) {
                        viewModel.getActiveClue()
                    }
                    val highlightedCells = remember(activeClue, viewModel.activeDirection, cols) {
                        if (activeClue == null) {
                            emptySet<Int>()
                        } else {
                            val set = mutableSetOf<Int>()
                            for (i in 0 until activeClue.length) {
                                val r = if (viewModel.activeDirection == "across") activeClue.startRow else activeClue.startRow + i
                                val c = if (viewModel.activeDirection == "across")
                                    (if (puzzle.rtl) activeClue.startCol - i else activeClue.startCol + i)
                                else activeClue.startCol
                                set.add(r * cols + c)
                            }
                            set
                        }
                    }

                    // Shared interaction source to prevent creating 625 separate objects
                    val sharedInteractionSource = remember { MutableInteractionSource() }

                    // Outer column that has size of entire grid (gridWidth, gridHeight)
                    Column(
                        modifier = Modifier
                            .size(width = gridWidth, height = gridHeight)
                            .align(Alignment.Center)
                            .graphicsLayer {
                                scaleX = userScale
                                scaleY = userScale
                                translationX = userOffsetX
                                translationY = userOffsetY
                            }
                    ) {
                        for (row in 0 until rows) {
                            Row(modifier = Modifier.size(width = gridWidth, height = cellSize)) {
                                for (col in 0 until cols) {
                                    val index = row * cols + col
                                    val isBlock = puzzle.gridSolutions[index] == "■"
                                    val userChar = viewModel.userGridInputs.getOrNull(index) ?: ' '
                                    val solutionChar = puzzle.gridSolutions[index]
                                    val isSelected = activeRow == row && activeCol == col
                                    val isHighlighted = index in highlightedCells
                                    val cellNumber = cellNumbers.getOrNull(index) ?: 0

                                    val showErrors = viewModel.isInstantCheckEnabled || viewModel.manualCheckMode
                                    val isCorrect = userChar != ' ' && viewModel.normalizeCharForComparison(userChar) == viewModel.normalizeCharForComparison(solutionChar[0])
                                    val isWrong = userChar != ' ' && viewModel.normalizeCharForComparison(userChar) != viewModel.normalizeCharForComparison(solutionChar[0])

                                    // Check if the cell is part of a fully completed correct clue
                                    var isPartOfCorrectCompletedClue = false
                                    if (isCorrect) {
                                        val allClues = puzzle.acrossClues + puzzle.downClues
                                        for (clue in allClues) {
                                            val covers = if (clue.direction == "across") {
                                                if (puzzle.rtl) row == clue.startRow && col <= clue.startCol && col > clue.startCol - clue.length
                                                else row == clue.startRow && col >= clue.startCol && col < clue.startCol + clue.length
                                            } else {
                                                col == clue.startCol && row >= clue.startRow && row < clue.startRow + clue.length
                                            }
                                            
                                            if (covers) {
                                                var isClueCompleteAndCorrect = true
                                                for (i in 0 until clue.length) {
                                                    val r = if (clue.direction == "across") clue.startRow else clue.startRow + i
                                                    val c = if (clue.direction == "across") (if (puzzle.rtl) clue.startCol - i else clue.startCol + i) else clue.startCol
                                                    val idx = r * cols + c
                                                    val uChar = viewModel.userGridInputs.getOrNull(idx) ?: ' '
                                                    val sChar = puzzle.gridSolutions.getOrNull(idx) ?: "■"
                                                    if (uChar == ' ' || viewModel.normalizeCharForComparison(uChar) != viewModel.normalizeCharForComparison(sChar[0])) {
                                                        isClueCompleteAndCorrect = false
                                                        break
                                                    }
                                                }
                                                if (isClueCompleteAndCorrect) {
                                                    isPartOfCorrectCompletedClue = true
                                                    break
                                                }
                                            }
                                        }
                                    }

                                    key(index) {
                                        CrosswordCell(
                                            row = row,
                                            col = col,
                                            cellSize = cellSize,
                                            isBlock = isBlock,
                                            userChar = userChar,
                                            cellNumber = cellNumber,
                                            isSelected = isSelected,
                                            isHighlighted = isHighlighted,
                                            showErrors = showErrors,
                                            isCorrect = isCorrect,
                                            isWrong = isWrong,
                                            isMinimapMode = isMinimapMode,
                                            isPartOfCorrectCompletedClue = isPartOfCorrectCompletedClue,
                                            sharedInteractionSource = sharedInteractionSource,
                                            // v2.02 — در رقابت: حل من سبز، حل حریف قرمز (پس‌زمینه + حاشیه)
                                            duelOwner = if (viewModel.duelMode)
                                                com.aistudio.sharhdarmatn.online.DuelManager.duelCellOwner[index]
                                            else null,
                                            onClick = {
                                                onCellClicked(row, col)
                                                pingZoomWidget()
                                                lastClickTime = System.currentTimeMillis()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Active cell click highlight flash overlay moved outside the loops to avoid high-frequency recomposition of the full grid
                    if (activeRow != -1 && activeCol != -1 && !isMinimapMode && clickHighlightAlpha.value > 0.01f) {
                        val flashX = cellSize * activeCol
                        val flashY = cellSize * activeRow
                        Box(
                            modifier = Modifier
                                .offset(x = flashX, y = flashY)
                                .size(cellSize)
                                .background(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            Color(0xFFFF1744).copy(alpha = clickHighlightAlpha.value),
                                            Color(0xFFFF1744).copy(alpha = clickHighlightAlpha.value * 0.4f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                    }
                    } // پایان CompositionLocalProvider جهت گرید
                }

                // 3. Glowing Edge Indicator overlays for scrolling feedback
                if (isScrollableActive) {
                    // 3.1 Left edge glow overlay
                    if (leftGlowAlpha > 0f) {
                        val leftColor = if (horizontalScrollState.value == 0) Color(0xFFEF5350) else Color(0xFF66BB6A)
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(24.dp)
                                .align(Alignment.CenterStart)
                                .background(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(leftColor.copy(alpha = leftGlowAlpha * 0.45f), Color.Transparent)
                                    )
                                )
                        )
                    }

                    // 3.2 Right edge glow overlay
                    if (rightGlowAlpha > 0f) {
                        val rightColor = if (horizontalScrollState.value == horizontalScrollState.maxValue) Color(0xFFEF5350) else Color(0xFF66BB6A)
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(24.dp)
                                .align(Alignment.CenterEnd)
                                .background(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color.Transparent, rightColor.copy(alpha = rightGlowAlpha * 0.45f))
                                    )
                                )
                        )
                    }

                    // 3.3 Top edge glow overlay
                    if (topGlowAlpha > 0f) {
                        val topColor = if (verticalScrollState.value == 0) Color(0xFFEF5350) else Color(0xFF66BB6A)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(24.dp)
                                .align(Alignment.TopCenter)
                                .background(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(topColor.copy(alpha = topGlowAlpha * 0.45f), Color.Transparent)
                                    )
                                )
                        )
                    }

                    // 3.4 Bottom edge glow overlay
                    if (bottomGlowAlpha > 0f) {
                        val bottomColor = if (verticalScrollState.value == verticalScrollState.maxValue) Color(0xFFEF5350) else Color(0xFF66BB6A)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(24.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, bottomColor.copy(alpha = bottomGlowAlpha * 0.45f))
                                    )
                                )
                        )
                    }
                }
            }
        }
    }
}
}

@Composable
fun PersianOnScreenKeyboard(
    onCharTyped: (Char) -> Unit,
    onBackspace: () -> Unit,
    activeLetters: List<Char> = emptyList(),
    shuffleSeed: Int = 0
) {
    // 2-row keyboard: answer letters are always present but hidden among shuffled fillers.
    // Total = 15 letter keys (8 row1 + 7 row2) + backspace.
    val allLetters = listOf('ض', 'ص', 'ث', 'ق', 'ف', 'غ', 'ع', 'ه', 'خ', 'ح', 'ج', 'چ', 'ش', 'س', 'ی', 'ب', 'ل', 'ا', 'ت', 'ن', 'م', 'ک', 'گ', 'ظ', 'ط', 'ز', 'ر', 'ذ', 'د', 'پ', 'و', 'ژ')
    val keys: List<Char> = remember(activeLetters, shuffleSeed) {
        val unique = activeLetters.distinct().toMutableList()
        // Fill remaining slots with random Persian letters not already in the answer
        val pool = allLetters.toMutableList().apply { removeAll(unique) }
        pool.shuffle()
        while (unique.size < 15 && pool.isNotEmpty()) {
            @Suppress("ReplaceCallWithBinaryOperator")
            unique.add(pool.removeAt(0))  // removeAt(0) for Java 8 compat (removeFirst needs Java 21)
        }
        unique.shuffled()
    }

    val row1 = keys.take(8)
    val row2 = keys.drop(8).take(7) // 7 letters + backspace = 8 keys

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Row 1: 8 letter keys
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            for (char in row1) {
                KeyboardKey(char = char, onClick = { onCharTyped(char) }, modifier = Modifier.weight(1f))
            }
        }
        // Row 2: 7 letter keys + backspace
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            for (char in row2) {
                KeyboardKey(char = char, onClick = { onCharTyped(char) }, modifier = Modifier.weight(1f))
            }
            KeyboardIconKey(
                icon = Icons.Default.Backspace,
                contentDescription = "حذف حرف",
                onClick = onBackspace,
                modifier = Modifier.weight(1f),
                containerColor = Color(0xFFEF5350).copy(alpha = 0.22f),
                contentColor = Color(0xFFD32F2F)
            )
        }
    }
}


@Composable
fun KeyboardIconKey(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface
) {
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.88f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "KeyScale"
    )

    LaunchedEffect(isPressed) {
        if (isPressed) {
            kotlinx.coroutines.delay(65)
            isPressed = false
        }
    }

    Box(
        modifier = modifier
            .height(44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(6.dp))
            .background(containerColor)
            .border(0.5.dp, contentColor.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
            .clickable(
                onClick = {
                    isPressed = true
                    onClick()
                }
            )
            .testTag("key_backspace"),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = contentColor,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun KeyboardKey(char: Char, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.88f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "KeyScale"
    )

    LaunchedEffect(isPressed) {
        if (isPressed) {
            kotlinx.coroutines.delay(65)
            isPressed = false
        }
    }

    Box(
        modifier = modifier
            .height(44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(0.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
            .clickable(
                onClick = {
                    isPressed = true
                    onClick()
                }
            )
            .testTag("key_$char"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = char.toString(),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
    }
}
