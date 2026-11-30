package com.deniz0706.ykstakip.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.content.FileProvider
import com.deniz0706.ykstakip.domain.model.StudyDay
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Creates an offline, shareable weekly recap image from the local study journal. */
object WeeklySummaryShare {
    fun share(context: Context, days: List<StudyDay>) {
        val today = LocalDate.now()
        val week = (6L downTo 0L).map { today.minusDays(it) }
        val byDate = days.associateBy { it.date }
        val weekDays = week.map { date -> byDate[date.toString()] }
        val questions = weekDays.sumOf { it?.questionCount?.coerceAtLeast(0) ?: 0 }
        val minutes = weekDays.sumOf { it?.studyMinutes?.coerceAtLeast(0) ?: 0 }
        val activeDays = weekDays.count { (it?.questionCount ?: 0) > 0 || (it?.studyMinutes ?: 0) > 0 }
        val bestDay = weekDays.maxByOrNull { (it?.questionCount ?: 0) + (it?.studyMinutes ?: 0) }
        val bestLabel = bestDay?.date?.let { runCatching { LocalDate.parse(it).format(DateTimeFormatter.ofPattern("dd MMM", Locale("tr", "TR"))) }.getOrNull() } ?: "—"

        val bitmap = Bitmap.createBitmap(1080, 1350, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(android.graphics.Color.rgb(13, 22, 34))
        paint.color = android.graphics.Color.rgb(25, 43, 61)
        canvas.drawRoundRect(RectF(54f, 54f, 1026f, 1296f), 44f, 44f, paint)
        paint.color = android.graphics.Color.rgb(87, 214, 193)
        paint.textSize = 34f
        paint.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        canvas.drawText("YKS-TAKİP  /  HAFTALIK RAPOR", 104f, 150f, paint)
        paint.color = android.graphics.Color.WHITE
        paint.textSize = 72f
        paint.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        canvas.drawText("Bu hafta neler yaptın?", 104f, 270f, paint)
        paint.color = android.graphics.Color.rgb(166, 188, 205)
        paint.textSize = 30f
        canvas.drawText("${week.first().format(DateTimeFormatter.ofPattern("dd.MM"))} — ${today.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))}", 104f, 330f, paint)

        val metrics = listOf(
            "ÇÖZÜLEN SORU" to questions.toString(),
            "ÇALIŞMA SÜRESİ" to "${minutes / 60} sa ${minutes % 60} dk",
            "AKTİF GÜN" to "${activeDays} / 7",
            "EN VERİMLİ GÜN" to bestLabel
        )
        metrics.forEachIndexed { index, item ->
            val top = 410f + index * 190f
            paint.color = android.graphics.Color.rgb(37, 58, 78)
            canvas.drawRoundRect(RectF(104f, top, 976f, top + 150f), 26f, 26f, paint)
            paint.color = android.graphics.Color.rgb(166, 188, 205)
            paint.textSize = 27f
            paint.typeface = android.graphics.Typeface.create("sans-serif-medium", 0)
            canvas.drawText(item.first, 142f, top + 54f, paint)
            paint.color = android.graphics.Color.WHITE
            paint.textSize = 54f
            paint.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
            canvas.drawText(item.second, 142f, top + 116f, paint)
        }
        paint.color = android.graphics.Color.rgb(87, 214, 193)
        paint.textSize = 25f
        paint.typeface = android.graphics.Typeface.create("sans-serif", 0)
        canvas.drawText("Küçük adımlar birikir. Gelecek haftaya devam.", 104f, 1238f, paint)

        val directory = File(context.cacheDir, "weekly_summaries").apply { mkdirs() }
        val output = File(directory, "weekly-summary.png")
        FileOutputStream(output).use { stream -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream) }
        bitmap.recycle()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.reviewphotos", output)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = android.content.ClipData.newUri(context.contentResolver, "YKS haftalık özet", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Haftalık özeti paylaş"))
    }
}
