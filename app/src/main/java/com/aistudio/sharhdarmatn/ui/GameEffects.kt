package com.aistudio.sharhdarmatn.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.sharhdarmatn.ui.theme.CoinBg
import com.aistudio.sharhdarmatn.ui.theme.CoinBorder
import com.aistudio.sharhdarmatn.ui.theme.CoinGold
import com.aistudio.sharhdarmatn.ui.theme.CoinGoldDark
import com.aistudio.sharhdarmatn.ui.theme.LocalDarkTheme
import com.aistudio.sharhdarmatn.ui.theme.PersianDisplayFontFamily
import com.aistudio.sharhdarmatn.ui.theme.PersianFontFamily

/**
 * افکت فشردنِ سبک و لمسی روی دکمه‌ها و کارت‌ها (فقط GPU graphicsLayer — بدون ریلِی‌اوت).
 */
fun Modifier.pressBounce(
    pressedScale: Float = 0.96f,
    interactionSource: MutableInteractionSource? = null
): Modifier = composed {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "PressBounce"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * پس‌زمینهٔ مشترک و بسیار سبک بازی: گرادیان آسمانی-مرواریدی + الگوی استاتیک جدول کلمات در پس‌زمینه.
 * بدون انیمیشن سنگین و بدون تخصیص bitmap.
 */
@Composable
fun AppBackdrop(
    modifier: Modifier = Modifier,
    showCrosswordPattern: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = LocalDarkTheme.current
    val bgBrush = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(
                listOf(Color(0xFF04151F), Color(0xFF0A2431), Color(0xFF071B26))
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color(0xFFDDF1FC),
                    Color(0xFFF2F9FD),
                    Color(0xFFE7F4FC),
                    Color(0xFFD7ECFA)
                )
            )
        }
    }
    val glowTop = if (isDark) Color(0xFF0EA5E9).copy(alpha = 0.10f) else Color.White.copy(alpha = 0.70f)
    val glowCorner = if (isDark) Color(0xFFC44900).copy(alpha = 0.08f) else Color(0xFF7DD3FC).copy(alpha = 0.24f)
    val lineColor = if (isDark) Color.White.copy(alpha = 0.03f) else Color(0xFF0277BD).copy(alpha = 0.045f)
    val accentTile = if (isDark) Color.White.copy(alpha = 0.025f) else Color(0xFF0284C7).copy(alpha = 0.04f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgBrush)
            .drawBehind {
                // هاله‌های بسیار لطیف و ثابت
                drawCircle(
                    color = glowTop,
                    radius = size.width * 0.55f,
                    center = Offset(size.width * 0.2f, -size.width * 0.08f)
                )
                drawCircle(
                    color = glowCorner,
                    radius = size.width * 0.50f,
                    center = Offset(size.width * 0.92f, size.height * 0.88f)
                )

                if (showCrosswordPattern) {
                    val step = 44.dp.toPx()
                    var x = 0f
                    while (x <= size.width) {
                        drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                        x += step
                    }
                    var y = 0f
                    while (y <= size.height) {
                        drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                        y += step
                    }
                    // چند خانهٔ تزیینی کم‌رنگ شبیه جدول در گوشه‌ها
                    val tiles = listOf(0 to 1, 1 to 1, 1 to 2, 7 to 3, 6 to 3, 0 to 14, 1 to 14, 7 to 13)
                    val cols = (size.width / step).toInt().coerceAtLeast(1)
                    tiles.forEach { (tc, tr) ->
                        val c = if (tc > cols) cols - 1 else tc
                        drawRoundRect(
                            color = accentTile,
                            topLeft = Offset(c * step + 3f, tr * step + 3f),
                            size = Size(step - 6f, step - 6f),
                            cornerRadius = CornerRadius(6.dp.toPx())
                        )
                    }
                }
            },
        content = content
    )
}

/**
 * دکمهٔ بازی با گرادیان، لبهٔ سه‌بعدی پایین و افکت درخشش اختیاری بسیار سبک.
 */
@Composable
fun GameActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    gradientColors: List<Color> = listOf(Color(0xFF0EA5E9), Color(0xFF0277BD)),
    lipColor: Color = Color(0xFF014F86),
    contentColor: Color = Color.White,
    height: Dp = 64.dp,
    cornerRadius: Dp = 20.dp,
    shimmer: Boolean = false,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.965f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "HeroBtnScale"
    )
    val pressOffset by animateFloatAsState(
        targetValue = if (pressed && enabled) 3f else 0f,
        animationSpec = tween(70),
        label = "HeroBtnPress"
    )

    val shimmerOffset = if (shimmer && enabled) {
        val transition = rememberInfiniteTransition(label = "BtnShimmer")
        val value by transition.animateFloat(
            initialValue = -0.6f,
            targetValue = 1.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "ShimmerX"
        )
        value
    } else null

    val shape = RoundedCornerShape(cornerRadius)
    val lipHeight = 4.dp

    Box(
        modifier = modifier
            .height(height)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.55f
            }
            .shadow(
                elevation = if (pressed) 2.dp else 7.dp,
                shape = shape,
                ambientColor = lipColor.copy(alpha = 0.35f),
                spotColor = lipColor.copy(alpha = 0.45f)
            )
            .clip(shape)
            .background(lipColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = (lipHeight.value - pressOffset).coerceAtLeast(1f).dp)
                .clip(shape)
                .background(Brush.verticalGradient(gradientColors))
                .drawWithContent {
                    drawContent()
                    // خط هایلایت لطیف بالای دکمه (جلوهٔ لعابی سبک)
                    drawLine(
                        color = Color.White.copy(alpha = 0.32f),
                        start = Offset(cornerRadius.toPx() * 0.7f, 1.5.dp.toPx()),
                        end = Offset(size.width - cornerRadius.toPx() * 0.7f, 1.5.dp.toPx()),
                        strokeWidth = 2.dp.toPx()
                    )
                    // درخشش ملایم مورب فقط روی دکمهٔ اصلی
                    if (shimmerOffset != null && shimmerOffset in -0.5f..1.5f) {
                        val sx = size.width * shimmerOffset
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.22f),
                                    Color.Transparent
                                ),
                                start = Offset(sx - 60f, 0f),
                                end = Offset(sx + 60f, size.height)
                            )
                        )
                    }
                }
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = if (trailingIcon != null) Modifier.fillMaxWidth() else Modifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (leadingIcon != null) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(Color.White.copy(alpha = 0.22f), CircleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = leadingIcon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                }
                Column(
                    modifier = if (trailingIcon != null) Modifier.weight(1f) else Modifier,
                    horizontalAlignment = if (trailingIcon != null) Alignment.Start else Alignment.CenterHorizontally
                ) {
                    Text(
                        text = text,
                        fontFamily = PersianDisplayFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = if (subtitle != null) 16.sp else 18.sp,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            fontFamily = PersianFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            color = contentColor.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (trailingIcon != null) {
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(Color.White.copy(alpha = 0.18f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = trailingIcon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * نشانِ سکهٔ طلایی و خوش‌ساخت بازی.
 */
@Composable
fun CoinBadge(
    coins: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(50),
        color = CoinBg,
        border = BorderStroke(1.5.dp, CoinBorder),
        shadowElevation = 3.dp,
        modifier = modifier
            .height(42.dp)
            .pressBounce(0.93f, interactionSource)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(
                        Brush.verticalGradient(listOf(Color(0xFFFBBF24), CoinGold)),
                        CircleShape
                    )
                    .border(1.dp, CoinGoldDark.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.MonetizationOn,
                    contentDescription = "سکه",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = coins.toString().toPersianDigits(),
                fontFamily = PersianDisplayFontFamily,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                color = CoinGoldDark,
                maxLines = 1
            )
        }
    }
}

/**
 * نوار سربرگ یکدست و مرتب با دکمهٔ بازگشت دایره‌ای سفید ۴۸dp.
 */
@Composable
fun GameHeaderBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 3.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "بازگشت",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = PersianDisplayFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 19.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = PersianFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = trailing
        )
    }
}

/**
 * برچسب کوچک وضعیت (رایگان، تکمیل‌شده، جدید، قفل).
 */
@Composable
fun StatusPill(
    text: String,
    bgColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(12.dp)
            )
        }
        Text(
            text = text,
            fontFamily = PersianFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = textColor,
            maxLines = 1
        )
    }
}

/**
 * هالهٔ دایره‌ای ملایم و سبک برای پشت کاپ یا نشان موفقیت در دیالوگ‌ها.
 */
@Composable
fun TrophyBurstBadge(
    icon: ImageVector,
    tint: Color,
    bgColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 76.dp,
) {
    val transition = rememberInfiniteTransition(label = "TrophyPulse")
    val ringScale by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "RingScale"
    )
    Box(modifier = modifier.size(size + 22.dp), contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = ringScale
                    scaleY = ringScale
                }
        ) {
            drawCircle(
                color = tint.copy(alpha = 0.14f),
                radius = this.size.minDimension / 2f
            )
            drawCircle(
                color = tint.copy(alpha = 0.25f),
                radius = this.size.minDimension / 2f,
                style = Stroke(width = 2.dp.toPx())
            )
        }
        Box(
            modifier = Modifier
                .size(size)
                .shadow(6.dp, CircleShape, ambientColor = tint.copy(alpha = 0.3f))
                .background(bgColor, CircleShape)
                .border(2.5.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(size * 0.56f)
            )
        }
    }
}
