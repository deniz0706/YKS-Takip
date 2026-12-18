package com.deniz0706.ykstakip.domain.model

import kotlinx.serialization.Serializable

/** Protected: per-subject exam configuration (question counts by subject). */
@Serializable
data class SubjectConfig(val name: String, val questionCount: Int)

/**
 * Shared exam subject catalog.
 *
 * Exam sections (e.g. Fen Bilimleri) and their optional child subjects are both
 * selectable. Results are stored against the selected subject name; identical
 * canonical subjects (e.g. Fizik) therefore share one analytics series regardless
 * of whether they came from a full mock or a branch mock.
 */
object SubjectConfigs {

    val TYT_SUBJECTS = listOf(
        SubjectConfig("Türkçe", 40),
        SubjectConfig("Sosyal Bilimler", 20),
        SubjectConfig("Matematik", 40),
        SubjectConfig("Fen Bilimleri", 20)
    )

    val AYT_SAYISAL = listOf(
        SubjectConfig("Matematik", 40),
        SubjectConfig("Fizik", 14),
        SubjectConfig("Kimya", 13),
        SubjectConfig("Biyoloji", 13)
    )

    val AYT_ESIT_AGIRLIK = listOf(
        SubjectConfig("Matematik", 40),
        SubjectConfig("Edebiyat", 24),
        SubjectConfig("Tarih-1", 10),
        SubjectConfig("Coğrafya-1", 6)
    )

    val AYT_SOZEL = listOf(
        SubjectConfig("Edebiyat", 24),
        SubjectConfig("Tarih-1", 10),
        SubjectConfig("Coğrafya-1", 6),
        SubjectConfig("Tarih-2", 11),
        SubjectConfig("Coğrafya-2", 11),
        SubjectConfig("Felsefe Grubu", 12),
        SubjectConfig("Din Kültürü / Ek Felsefe", 6)
    )

    /** Optional detail rows for composite TYT sections. */
    private val tytChildren = mapOf(
        "Fen Bilimleri" to listOf(
            SubjectConfig("Fizik", 7),
            SubjectConfig("Kimya", 7),
            SubjectConfig("Biyoloji", 6)
        ),
        "Sosyal Bilimler" to listOf(
            SubjectConfig("Tarih", 5),
            SubjectConfig("Coğrafya", 5),
            SubjectConfig("Felsefe", 5),
            SubjectConfig("Din Kültürü", 5)
        )
    )

    fun subjectsFor(type: ExamType): List<SubjectConfig> = when (type) {
        ExamType.TYT -> TYT_SUBJECTS
        ExamType.AYT -> allAytSubjects
    }

    fun subjectsFor(field: AytField): List<SubjectConfig> = when (field) {
        AytField.SAYISAL -> AYT_SAYISAL
        AytField.ESIT_AGIRLIK -> AYT_ESIT_AGIRLIK
        AytField.SOZEL -> AYT_SOZEL
    }

    /** Subjects selectable in branch mode: full sections plus their available details. */
    fun branchSubjectsFor(type: ExamType, field: AytField = AytField.SAYISAL): List<SubjectConfig> {
        val parents = if (type == ExamType.TYT) TYT_SUBJECTS else subjectsFor(field)
        if (type == ExamType.TYT) {
            return (parents + tytChildren.values.flatten()).distinctBy { it.name }
        }
        return parents
    }

    /** Child subjects for an optional breakdown of a composite section. */
    fun childrenOf(parentName: String, type: ExamType, field: AytField = AytField.SAYISAL): List<SubjectConfig> {
        if (type == ExamType.TYT) return tytChildren[parentName].orEmpty()
        return emptyList()
    }

    /** Stable analytics key; aliases can be added here without changing stored exams. */
    fun canonicalId(subjectName: String): String = when (subjectName.trim()) {
        "Fizik" -> "physics"
        "Kimya" -> "chemistry"
        "Biyoloji" -> "biology"
        "Matematik" -> "mathematics"
        "Türkçe" -> "turkish"
        "Fen Bilimleri" -> "science"
        "Sosyal Bilimler" -> "social"
        else -> subjectName.trim().lowercase()
            .replace('ı', 'i').replace('ğ', 'g').replace('ü', 'u')
            .replace('ş', 's').replace('ö', 'o').replace('ç', 'c')
            .replace(Regex("[^a-z0-9]+"), "_").trim('_')
    }

    private val allAytSubjects: List<SubjectConfig> by lazy {
        (AYT_SAYISAL + AYT_ESIT_AGIRLIK + AYT_SOZEL).distinctBy { it.name }
    }
}
