package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.PaymentMethod
import com.example.data.TransactionType
import com.example.ui.theme.LedgerTheme
import com.example.voice.ArabicVoiceParser
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

fun formatRelativeArabicDate(timestamp: Long): String {
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = timestamp }
    val timeFmt = SimpleDateFormat("HH:mm", Locale.US)
    val dateFmt = SimpleDateFormat("yyyy/MM/dd", Locale.US)

    val sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR)
    val dayDiff = now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR)

    return when {
        sameYear && dayDiff == 0 -> "اليوم ${timeFmt.format(Date(timestamp))}"
        sameYear && dayDiff == 1 -> "أمس ${timeFmt.format(Date(timestamp))}"
        else -> dateFmt.format(Date(timestamp))
    }
}

fun formatFullArabicDate(timestamp: Long): String {
    val fmt = SimpleDateFormat("yyyy/MM/dd — HH:mm", Locale.US)
    return fmt.format(Date(timestamp))
}

fun formatDateOnly(timestamp: Long): String {
    val fmt = SimpleDateFormat("yyyy/MM/dd", Locale.US)
    return fmt.format(Date(timestamp))
}

fun extractInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "؟"
        parts.size == 1 -> parts[0].take(1)
        else -> "${parts[0].take(1)}${parts[1].take(1)}"
    }
}

@Composable
fun CustomerAvatar(
    name: String,
    netBalance: Double,
    size: Dp = 48.dp,
) {
    val financial = LedgerTheme.financial
    val (bgColor, fgColor, borderColor) = when {
        netBalance > 0.005 -> Triple(financial.creditBg, financial.credit, financial.credit.copy(alpha = 0.25f))
        netBalance < -0.005 -> Triple(financial.debitBg, financial.debit, financial.debit.copy(alpha = 0.25f))
        else -> Triple(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, MaterialTheme.colorScheme.outline)
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor)
            .border(1.2.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = extractInitials(name),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = fgColor,
        )
    }
}

@Composable
fun BalanceBadge(
    netBalance: Double,
    currency: String,
    compact: Boolean = false,
) {
    val financial = LedgerTheme.financial
    val (label, bg, fg) = when {
        netBalance > 0.005 -> Triple(
            if (compact) "له" else "له ${ArabicVoiceParser.formatDisplayAmount(netBalance)} $currency",
            financial.creditBg,
            financial.credit,
        )
        netBalance < -0.005 -> Triple(
            if (compact) "عليه" else "عليه ${ArabicVoiceParser.formatDisplayAmount(-netBalance)} $currency",
            financial.debitBg,
            financial.debit,
        )
        else -> Triple(
            "متوازن",
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = fg,
        )
    }
}

@Composable
fun TransactionTypePill(type: TransactionType) {
    val financial = LedgerTheme.financial
    val isCredit = type == TransactionType.CREDIT
    val bg = if (isCredit) financial.creditBg else financial.debitBg
    val fg = if (isCredit) financial.credit else financial.debit
    val icon = if (isCredit) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = type.shortLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = fg,
        )
    }
}

@Composable
fun PaymentMethodPill(method: PaymentMethod) {
    val financial = LedgerTheme.financial
    val isCash = method == PaymentMethod.CASH
    val bg = if (isCash) financial.cashBg else financial.deferredBg
    val fg = if (isCash) financial.cash else financial.deferred
    val icon = if (isCash) Icons.Rounded.Payments else Icons.Rounded.Schedule

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = method.arabicLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
        )
    }
}

@Composable
fun VoiceTagPill() {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Mic,
            contentDescription = "إدخال صوتي",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = "صوتي",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
