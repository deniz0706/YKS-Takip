package com.deniz0706.ykstakip.ui.study

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deniz0706.ykstakip.domain.model.StudyDay
import com.deniz0706.ykstakip.ui.components.DashboardPanel
import java.time.DayOfWeek
import java.time.LocalDate

private data class DayCell(val day: LocalDate, val questionCount: Int)

/**
 * A 35-day activity bar chart. Each bar is tappable to edit that day's record.
 */
@Composable
fun StudyActivityHeatmap(
    days: List<StudyDay>,
    onEditDay: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val today = LocalDate.now()
    val cells = remember(days, today) {
        val records = days.associateBy { it.date }
        val start = today.minusWeeks(4).with(DayOfWeek.MONDAY)
        List(35) { index ->
            val date = start.plusDays(index.toLong())
            DayCell(date, records[date.toString()]?.questionCount ?: 0)
        }
    }
    val maximum = cells.maxOfOrNull { it.questionCount }?.coerceAtLeast(1) ?: 1
    val eligible = cells.filter { it.day <= today }
    val total = eligible.sumOf { it.questionCount }
    val active = eligible.count { it.questionCount > 0 }
    val paint = remember(colors.onSurface, colors.onPrimary) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        }
    }
    val normalText = colors.onSurface.toArgb()
    val activeText = colors.onPrimary.toArgb()
    val futureText = colors.onSurfaceVariant.toArgb()
    DashboardPanel(modifier) {
        Text("GÜNLÜK SORU GRAFİĞİ", color = colors.secondary,
            style = MaterialTheme.typography.labelSmall, letterSpacing = 1.2.sp)
        Spacer(Modifier.height(6.dp))
        Text("Son 35 gün", color = colors.onSurface,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold)
        Text("Her sütun bir günü gösterir. Bir güne dokunarak kaydını aç.",
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(15.dp))
        Canvas(
            Modifier.fillMaxWidth().height(176.dp)
                .pointerInput(cells) {
                    detectTapGestures { tap ->
                        if (size.width <= 0 || cells.isEmpty()) return@detectTapGestures
                        val index = (tap.x / size.width * cells.size)
                            .toInt().coerceIn(0, cells.lastIndex)
                        val day = cells[index].day
                        if (!day.isAfter(LocalDate.now())) onEditDay(day.toString())
                    }
                }
        ) {
            val side = 5.dp.toPx()
            val top = 8.dp.toPx()
            val labelSpace = 22.dp.toPx()
            val chartBottom = size.height - labelSpace
            val chartHeight = (chartBottom - top).coerceAtLeast(1f)
            val slotW = (size.width - side * 2f) / cells.size
            paint.textSize = 10.sp.toPx()
            paint.textAlign = android.graphics.Paint.Align.CENTER
            paint.color = colors.onSurfaceVariant.toArgb()
            paint.alpha = 220

            repeat(4) { index ->
                val y = top + chartHeight * index / 3f
                drawLine(
                    color = colors.outlineVariant.copy(alpha = .45f),
                    start = Offset(side, y),
                    end = Offset(size.width - side, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            cells.forEachIndexed { index, cell ->
                val future = cell.day.isAfter(today)
                val intensity = (cell.questionCount.toFloat() / maximum).coerceIn(0f, 1f)
                val barWidth = (slotW * .58f).coerceAtLeast(2.dp.toPx())
                val barHeight = if (cell.questionCount > 0) {
                    (chartHeight * intensity).coerceAtLeast(3.dp.toPx())
                } else 2.dp.toPx()
                val x = side + index * slotW + (slotW - barWidth) / 2f
                val y = chartBottom - barHeight
                val barColor = when {
                    future -> colors.surfaceVariant.copy(alpha = .35f)
                    cell.questionCount > 0 -> colors.primary.copy(alpha = .42f + .58f * intensity)
                    else -> colors.surfaceVariant
                }
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barHeight),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f)
                )
                if (cell.day == today) {
                    drawLine(
                        color = colors.secondary,
                        start = Offset(x - 1.dp.toPx(), top),
                        end = Offset(x - 1.dp.toPx(), chartBottom),
                        strokeWidth = 1.5.dp.toPx()
                    )
                }
            }

            val weekLabels = listOf("5 hf", "4 hf", "3 hf", "2 hf", "Bu hafta")
            weekLabels.forEachIndexed { week, label ->
                val x = side + (week * 7 + 3.5f) * slotW
                drawContext.canvas.nativeCanvas.drawText(
                    label, x, size.height - 3.dp.toPx(), paint
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("$active aktif gün", color = colors.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold)
                Text("$total soru · gösterilen dönem", color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
            Text("Az       Çok",
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall)
        }
    }
}
