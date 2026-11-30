package com.deniz0706.ykstakip.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.deniz0706.ykstakip.domain.model.StudyPlanItem
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Exports the repeating weekly study timetable as an iCalendar file. */
object StudyPlanCalendarExport {
    private val dayCodes = mapOf(2 to "MO", 3 to "TU", 4 to "WE", 5 to "TH", 6 to "FR", 7 to "SA", 1 to "SU")

    fun buildIcs(items: List<StudyPlanItem>, from: LocalDate = LocalDate.now()): String {
        val monday = from.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val events = items.mapNotNull { item ->
            val code = dayCodes[item.dayOfWeek] ?: return@mapNotNull null
            val start = runCatching { java.time.LocalTime.parse(item.startTime) }.getOrNull() ?: return@mapNotNull null
            val end = runCatching { java.time.LocalTime.parse(item.endTime) }.getOrNull() ?: return@mapNotNull null
            if (!end.isAfter(start)) return@mapNotNull null
            val date = monday.plusDays(((item.dayOfWeek + 5) % 7).toLong())
            val format = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
            listOf(
                "BEGIN:VEVENT",
                "UID:ykstakip-${item.id}@local",
                "DTSTART:${date.atTime(start).format(format)}",
                "DTEND:${date.atTime(end).format(format)}",
                "RRULE:FREQ=WEEKLY;BYDAY=${code}",
                "SUMMARY:${escape(item.subject)}",
                "DESCRIPTION:${escape(item.topic)}",
                "END:VEVENT"
            ).joinToString("\r\n")
        }
        return (listOf("BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//YKS-Takip//Weekly Study Plan//TR", "CALSCALE:GREGORIAN") + events + "END:VCALENDAR").joinToString("\r\n", postfix = "\r\n")
    }

    fun share(context: Context, items: List<StudyPlanItem>) {
        require(items.isNotEmpty()) { "Takvim aktarımı için önce haftalık plan oluştur." }
        val directory = File(context.cacheDir, "study_calendar").apply { mkdirs() }
        val file = File(directory, "yks-takip-haftalik-plan.ics")
        file.writeText(buildIcs(items), Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/calendar"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Haftalık planı takvime aktar").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun escape(value: String): String = value.replace("\\", "\\\\")
        .replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n").replace("\r", "")
}
