package com.deniz0706.ykstakip.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LearningCurriculumScopeTest {
    @Test fun aytScienceCatalogDoesNotDuplicateIntroductoryTytUnits() {
        val units = LearningKitapsecCatalog.starter
        val introductory = mapOf(
            "Fizik" to setOf("Fizik Bilimine Giriş", "Madde ve Özellikleri", "Enerji",
                "Isı ve Sıcaklık", "Basınç ve Kaldırma Kuvveti", "Dalgalar", "Optik"),
            "Kimya" to setOf("Kimya Bilimi", "Atom ve Periyodik Sistem",
                "Kimyasal Türler Arası Etkileşimler", "Maddenin Halleri", "Karışımlar",
                "Asitler, Bazlar ve Tuzlar", "Kimya Her Yerde"),
            "Biyoloji" to setOf("Yaşam Bilimi ve Biyoloji", "Canlılar Dünyası",
                "Güncel Çevre Sorunları", "Üreme", "Kalıtımın Genel İlkeleri", "Dünyamız")
        )
        for ((subject, titles) in introductory) {
            val ayt = units.filter { it.examType == "AYT" && it.subject == subject }
                .map { it.title }.toSet()
            assertTrue("Unexpected introductory AYT units for $subject: ${ayt.intersect(titles)}",
                ayt.intersect(titles).isEmpty())
        }
        assertEquals(29, units.count { it.examType == "AYT" && it.subject == "Fizik" })
        assertEquals(21, units.count { it.examType == "AYT" && it.subject == "Kimya" })
        assertEquals(21, units.count { it.examType == "AYT" && it.subject == "Biyoloji" })
    }
}
