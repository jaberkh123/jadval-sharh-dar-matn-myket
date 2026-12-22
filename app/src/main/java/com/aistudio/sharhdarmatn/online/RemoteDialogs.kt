package com.aistudio.sharhdarmatn.online

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * پنجرهٔ پیام هدفمند بخش (slugهای «msg_*» پنل) — پورت جدول بزرگسال.
 * نمایش/بستن و فیلتر بخش/نسخه/تکرار را MessagesManager انجام می‌دهد.
 * در AppContent بالای همهٔ صفحه‌ها رندر می‌شود.
 */
@Composable
fun SectionMessageDialog(msg: SectionMessage) {
    val context = LocalContext.current
    androidx.compose.ui.window.Dialog(onDismissRequest = { MessagesManager.dismiss() }) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!msg.title.isNullOrBlank()) {
                    Text(
                        text = msg.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center
                    )
                }
                if (msg.body.isNotBlank()) {
                    Text(
                        text = msg.body,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                if (!msg.link.isNullOrBlank()) {
                    Button(
                        onClick = {
                            MessagesManager.dismiss()
                            RemoteManager.openLink(context, msg.link)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = msg.button ?: "مشاهده",
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
                TextButton(
                    onClick = { MessagesManager.dismiss() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "بستن",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}
