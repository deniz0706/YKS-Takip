package com.deniz0706.ykstakip.data

import com.deniz0706.ykstakip.domain.model.StudyPlanItem
import java.time.LocalDate
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyPlanCalendarExportTest {
    @Test
    fun exportsWeeklyRecurrenceWithCorrectDayAndEscapedText() {
        val item = StudyPlanItem(
            id = 42L, dayOfWeek = 2, startTime = "09:30", endTime = "10:45",
            subject = "Fizik, Elektrik; Manyetizma", topic = "Alanlar\nPotansiyel"
        )
        val ics = StudyPlanCalendarExport.buildIcs(listOf(item), LocalDate.parse("2026-11-30"))
        assertTrue(ics.contains("RRULE:FREQ=WEEKLY;BYDAY=MO"))
        assertTrue(ics.contains("DTSTART:20261130T093000"))
        assertTrue(ics.contains("DTEND:20261130T104500"))
        assertTrue(ics.contains("SUMMARY:Fizik\\, Elektrik\\; Manyetizma"))
        assertTrue(ics.contains("DESCRIPTION:Alanlar\\nPotansiyel"))
    }

    @Test
    fun ignoresInvalidTimeIntervalsAndUnsupportedWeekdays() {
        val invalid = StudyPlanItem(1L, 2, "10:00", "09:00", "Matematik")
        val unsupported = StudyPlanItem(2L, 8, "09:00", "10:00", "Kimya")
        val ics = StudyPlanCalendarExport.buildIcs(listOf(invalid, unsupported), LocalDate.parse("2026-11-30"))
        assertTrue(!ics.contains("BEGIN:VEVENT"))
        assertTrue(ics.endsWith("END:VCALENDAR\r\n"))
    }
}
