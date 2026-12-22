package com.aistudio.sharhdarmatn.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.sharhdarmatn.data.SharhWord
import com.aistudio.sharhdarmatn.data.normalizePersianChar
import com.aistudio.sharhdarmatn.ui.theme.PersianDisplayFontFamily

@Composable
fun PersianOnScreenKeyboard(
    word: SharhWord? = null,
    onCharTyped: (Char) -> Unit,
    onBackspace: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val allPersianChars = remember {
        listOf(
            'ا', 'ب', 'پ', 'ت', 'ث', 'ج', 'چ', 'ح', 'خ', 'د', 'ذ', 'ر', 'ز', 'ژ',
            'س', 'ش', 'ص', 'ض', 'ط', 'ظ', 'ع', 'غ', 'ف', 'ق', 'ک', 'گ', 'ل', 'م', 'ن', 'و', 'ه', 'ی'
        )
    }
    val specialAnswerChars = remember { setOf('ء', 'ّ', 'ً', ' ') }

    val answerChars = remember(word?.id, word?.word) {
        word?.word
            ?.map { char -> normalizePersianChar(char) }
            ?.filter { char -> char in allPersianChars || char in specialAnswerChars }
            ?.toSet() ?: emptySet()
    }

    val targetCount = maxOf(11, answerChars.size)
    val keyboardLetters = remember(word?.id, word?.word) {
        val list = mutableListOf<Char>()
        list.addAll(answerChars)

        val seed = (word?.word?.hashCode() ?: 42) + (word?.id ?: 0)
        val random = kotlin.random.Random(seed.toLong())

        val distractors = allPersianChars.filter { it !in list }.shuffled(random)
        for (char in distractors) {
            if (list.size >= targetCount) break
            list.add(char)
        }

        while (list.size < targetCount) {
            list.add(allPersianChars.random(random))
        }

        list.take(targetCount).shuffled(random)
    }

    Column(
        modifier = modifier.fillMaxSize(),
        // v3.5 — فاصلهٔ کمتر بین دکمه‌ها: حروفِ جا نمانده از فضای بین‌دکمه‌ای سود می‌برند
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        val rows = keyboardLetters.chunked(6)
        rows.forEachIndexed { index, rowChars ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                for (char in rowChars) {
                    KeyboardKey(char = char, onClick = { onCharTyped(char) }, modifier = Modifier.weight(1f))
                }
                if (index == rows.lastIndex) {
                    KeyboardActionKey(
                        icon = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = "حذف حرف",
                        onClick = onBackspace,
                        modifier = Modifier.weight(1f),
                        color = Color(0xFFFEE2E2),
                        lipColor = Color(0xFFFCA5A5),
                        tint = Color(0xFFDC2626)
                    )
                }
            }
        }
    }
}

@Composable
fun KeyboardKey(char: Char, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.91f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "KeyScale"
    )
    val dropY by animateFloatAsState(
        targetValue = if (pressed) 2.5f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "KeyDrop"
    )

    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = dropY
            }
            .clip(shape)
            .background(Color(0xFFB3CCE0))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 2.5.dp)
                .clip(shape)
                .background(if (pressed) Color(0xFFE0F2FE) else Color.White)
                .border(0.8.dp, Color(0xFFD6E6F2), shape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (char == ' ') "␣" else char.toString(),
                fontFamily = PersianDisplayFontFamily,
                fontSize = 21.sp,
                // v3.5 — ارتفاع سطر کنترل‌شده: خط پیش‌فرض فونت فارسی بلندتر از
                // باکس دکمه بود و حرف «جا نمی‌شد»/کلیپ می‌شد؛ حالا داخل جدول می‌نشیند
                // و با padding پایین، کمی بالاتر از وسط می‌آید
                lineHeight = 24.sp,
                modifier = Modifier.padding(bottom = 3.dp),
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun KeyboardActionKey(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    lipColor: Color = Color(0xFFB3CCE0),
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.91f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "ActionKeyScale"
    )
    val dropY by animateFloatAsState(
        targetValue = if (pressed) 2.5f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "ActionKeyDrop"
    )

    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = dropY
            }
            .clip(shape)
            .background(lipColor)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 2.5.dp)
                .clip(shape)
                .background(color)
                .border(0.8.dp, lipColor.copy(alpha = 0.6f), shape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
