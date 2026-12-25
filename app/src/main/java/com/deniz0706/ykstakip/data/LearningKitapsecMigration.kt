package com.deniz0706.ykstakip.data

import com.deniz0706.ykstakip.domain.model.LearningOutcome
import com.deniz0706.ykstakip.domain.model.QuestionCard
import java.text.Normalizer
import java.util.Locale

/**
 * Offline migration to Kitapsec's hierarchy.
 *
 * Uncertain matches remain ordinary custom topics under their original subject.
 * Question IDs and photo paths are retained without a separate archive bucket.
 */
object LearningKitapsecMigration {
    data class Result(
        val outcomes: List<LearningOutcome>,
        val questions: List<QuestionCard>
    )

    private data class Destination(val id: String, val child: String? = null)
    private val units by lazy { LearningKitapsecCatalog.starter }
    private val unitsById by lazy { units.associateBy { it.id } }
    private val previousById by lazy {
        (LearningSeedExpanded.starter + LearningSeed.legacyStarter).associateBy { it.id }
    }

    private fun norm(s: String): String = Normalizer.normalize(
        s.lowercase(Locale.forLanguageTag("tr")), Normalizer.Form.NFKC
    ).replace(Regex("[^\\p{L}\\p{N}]"), "")

    // Map only unambiguous older titles. Uncertain matches remain custom topics.
    private val aliases = mapOf(
        "TYT|Türkçe|Noktalama" to "Noktalama İşaretleri",
        "TYT|Türkçe|Sözcükte Yapı" to "Sözcükte Yapı/Ekler",
        "TYT|Türkçe|Zamir Zarf Edat" to "Sözcük Türleri",
        "TYT|Türkçe|Fiil ve Kip" to "Fiiller",
        "TYT|Türkçe|Fiilimsiler" to "Fiiller",
        "TYT|Türkçe|Ek Fiil" to "Fiiller",
        "TYT|Türkçe|Fiilde Çatı" to "Fiiller",
        "TYT|Türkçe|Anlatım Bozuklukları" to "Anlatım Bozukluğu",
        "TYT|Türkçe|İsim Sıfat Tamlamaları" to "Sözcük Türleri",
        "TYT|Matematik|Bölme Bölünebilme" to "Bölme ve Bölünebilme",
        "TYT|Matematik|EBOB EKOK" to "EBOB – EKOK",
        "TYT|Matematik|Oran Orantı" to "Oran Orantı",
        "TYT|Matematik|Denklemler" to "Denklem Çözme",
        "TYT|Matematik|Fonksiyon Temelleri" to "Fonksiyonlar",
        "TYT|Matematik|İstatistik" to "Veri – İstatistik",
        "TYT|Fizik|Fiziğin Doğası" to "Fizik Bilimine Giriş",
        "TYT|Fizik|İş Güç Enerji" to "İş, Güç ve Enerji",
        "TYT|Fizik|Isı Sıcaklık" to "Isı, Sıcaklık ve Genleşme",
        "TYT|Fizik|Elektrostatik" to "Elektrik",
        "TYT|Kimya|Kimyasal Türler" to "Kimyasal Türler Arası Etkileşimler",
        "TYT|Kimya|Mol Hesapları" to "Kimyasal Hesaplamalar",
        "TYT|Kimya|Asit Baz Tuz" to "Asit, Baz ve Tuz",
        "TYT|Biyoloji|Hücre" to "Hücre ve Organelleri",
        "TYT|Biyoloji|Sınıflandırma" to "Canlıların Sınıflandırılması",
        "TYT|Biyoloji|Ekoloji" to "Ekosistem Ekolojisi",
        "TYT|Tarih|Tarih Bilimi" to "Tarih ve Zaman",
        "TYT|Tarih|Millî Mücadele" to "Milli Mücadele",
        "TYT|Coğrafya|Dünya Hareketleri" to "Dünya’nın Şekli ve Hareketleri",
        "TYT|Coğrafya|İklim Bilgisi" to "İklimler",
        "TYT|Coğrafya|Yer Şekilleri" to "İç Kuvvetler / Dış Kuvvetler",
        "TYT|Coğrafya|Su ve Toprak" to "Su – Toprak ve Bitkiler",
        "TYT|Felsefe|Felsefeye Giriş" to "Felsefe’nin Konusu",
        "TYT|Din Kültürü|İnanç" to "Bilgi ve İnanç",
        "TYT|Din Kültürü|İbadet" to "İslam ve İbadet",
        "TYT|Din Kültürü|Hz. Muhammed" to "Hz. Muhammed (S.A.V.)",
        "AYT|Matematik|İkinci Dereceden Denklemler ve Parabol" to "İkinci Dereceden Denklem ve Fonksiyonlar",
        "AYT|Matematik|Sayma ve Binom" to "Sayma",
        "AYT|Matematik|Limit ve Süreklilik" to "Türev",
        "AYT|Matematik|Eşitsizlik Sistemleri" to "Denklem ve Eşitsizlik Sistemleri",
        "AYT|Matematik|Analitik Geometri" to "Analitik Geometri",
        "AYT|Geometri|Dönüşüm Geometrisi" to "Dönüşümler",
        "AYT|Geometri|Çemberin Analitiği" to "Dönüşümler",
        "AYT|Fizik|Dalga Mekaniği" to "Dalga Mekaniği",
        "AYT|Fizik|Modern Fizik" to "Modern Fizik",
        "AYT|Kimya|Organik Kimya" to "Organik Bileşikler",
        "AYT|Edebiyat|Söz Sanatları" to "Edebi Sanatlar",
        "AYT|Edebiyat|İslamiyet Öncesi Edebiyat" to
            "İslamiyet Öncesi Türk Edebiyatı ve Geçiş Dönemi",
        "AYT|Edebiyat|Geçiş Dönemi" to
            "İslamiyet Öncesi Türk Edebiyatı ve Geçiş Dönemi",
        "AYT|Edebiyat|Tanzimat" to "Tanzimat Edebiyatı",
        "AYT|Edebiyat|Servetifünun Fecriati" to
            "Servet-i Fünun ve Fecr-i Âti Edebiyatı",
        "AYT|Edebiyat|Millî Edebiyat" to "Milli Edebiyat",
        "AYT|Edebiyat|Edebî Akımlar" to "Batı Edebiyat Akımları",
        "AYT|Biyoloji|Komünite Ekolojisi" to "Komünite ve Popülasyon Ekolojisi",
        "AYT|Biyoloji|Enerji Dönüşümleri" to "Canlılarda Enerji Dönüşümleri",
        "AYT|Biyoloji|Evrim ve Adaptasyon" to "Canlılar ve Çevre",
        "AYT|Coğrafya-1|Nüfus Yerleşme" to "Beşeri Sistemler",
        "AYT|Coğrafya-2|Beşerî Sistemler" to "Beşeri Sistemler",
        "AYT|Coğrafya-2|Küresel Sistem" to "Küresel Ortam: Bölgeler ve Ülkeler"
    )

    private val aliasesToChild = mapOf(
        "TYT|Fizik|Elektrostatik" to "Elektrik Yükleri",
        "AYT|Matematik|Limit ve Süreklilik" to "Limit ve Süreklilik",
        "TYT|Türkçe|Ek Fiil" to "Ek Fiil",
        "TYT|Türkçe|Fiilde Çatı" to "Fiilde Çatı",
        "TYT|Türkçe|Fiilimsiler" to "Fiilimsi",
        "AYT|Biyoloji|Komünite Ekolojisi" to "Komünite Ekolojisi",
        "AYT|Biyoloji|Popülasyon Ekolojisi" to "Popülasyon Ekolojisi"
    )

    // A true whole-unit rename means the old completion tick still covers
    // the same scope; broad-to-narrow / narrow-to-broad matches must not
    // automatically claim 100% of unfamiliar new child topics.
    private val equivalentWholeUnitAliases = setOf(
        "TYT|Fizik|İş Güç Enerji",
        "TYT|Türkçe|Noktalama",
        "TYT|Türkçe|Anlatım Bozuklukları",
        "TYT|Matematik|Bölme Bölünebilme",
        "TYT|Matematik|EBOB EKOK",
        "TYT|Kimya|Kimyasal Türler",
        "TYT|Kimya|Asit Baz Tuz",
        "TYT|Coğrafya|Dünya Hareketleri",
        "TYT|Tarih|Millî Mücadele"
    )

    private fun destination(record: LearningOutcome): Destination? {
        if (record.custom) return null
        if (record.id in unitsById) return Destination(record.id)

        val subject = when (record.subject) {
            "Fen Bilimleri", "Sosyal Bilimler" -> record.topic
            else -> record.subject
        }
        val exam = record.examType
        val exact = units.filter { it.examType == exam && it.subject == subject }
            .singleOrNull { norm(it.title) == norm(record.title) }
        if (exact != null) return Destination(exact.id)

        val key = "$exam|$subject|${record.title}"
        val name = aliases[key] ?: return null
        val id = "unit|$exam|$subject|$name"
        if (id !in unitsById) return null
        val child = aliasesToChild[key]?.takeIf {
            it in LearningKitapsecCatalog.forOutcome(unitsById.getValue(id))
        }
        return Destination(id, child)
    }


    private fun retainAsCustomTopic(source: LearningOutcome): LearningOutcome {
        if (source.subject != "Eski Kayıtlar") return source.copy(custom = true)
        val parts = source.id.split('|')
        val hasStructuredId = parts.size >= 3 &&
            (parts[0] in setOf("unit", "expanded") &&
                (parts.getOrNull(1) == "TYT" || parts.getOrNull(1) == "AYT") ||
                parts[0] == "TYT" || parts[0] == "AYT")
        val subjectFromId = if (hasStructuredId) {
            if (parts[0] in setOf("unit", "expanded")) parts.getOrNull(2).orEmpty()
            else parts.getOrNull(1).orEmpty()
        } else ""
        val titleFromId = if (hasStructuredId) {
            when (parts[0]) {
                "unit" -> parts.drop(3).joinToString("|")
                "expanded" -> parts.getOrNull(3).orEmpty()
                else -> parts.getOrNull(2).orEmpty()
            }
        } else ""
        val titleParts = source.title.split(':', limit = 2)
        val knownSubjects = setOf("Türkçe", "Matematik", "Geometri", "Fizik", "Kimya",
            "Biyoloji", "Tarih", "Coğrafya", "Felsefe", "Din Kültürü", "Edebiyat",
            "Tarih-1", "Tarih-2", "Coğrafya-1", "Coğrafya-2")
        val subject = subjectFromId.ifBlank {
            titleParts.firstOrNull()?.trim()?.takeIf { it in knownSubjects } ?: "Diğer"
        }
        return source.copy(
            subject = subject,
            topic = subject,
            title = titleFromId.ifBlank { titleParts.getOrNull(1)?.trim().orEmpty() }
                .ifBlank { source.title },
            custom = true
        )
    }

    fun convert(recorded: List<LearningOutcome>, linked: List<QuestionCard>): Result {
        val saved = linkedMapOf<String, LearningOutcome>()
        val conversions = linkedMapOf<String, String>()
        val previous = (previousById + recorded.associateBy { it.id })

        // Process each persisted progress entry only once. Retain unknown entries.
        for (old in recorded) {
            if (old.custom) {
                saved[old.id] = retainAsCustomTopic(old)
                continue
            }
            val dest = destination(old)
            if (dest == null) {
                saved[old.id] = retainAsCustomTopic(old)
                continue
            }
            conversions[old.id] = dest.id
            val reference = unitsById.getValue(dest.id)
            val base = saved[dest.id] ?: reference
            val available = LearningKitapsecCatalog.forOutcome(reference)
            val oldSubtopics = old.completedSubtopics.mapNotNull { previousTitle ->
                available.singleOrNull { norm(it) == norm(previousTitle) }
            }
            val oldKey = "${old.examType}|${old.subject}|${old.title}"
            val equivalent = norm(old.title) == norm(reference.title) ||
                oldKey in equivalentWholeUnitAliases
            val entireUnitFinished = old.completed && equivalent && dest.child == null
            val selected = (base.completedSubtopics + oldSubtopics +
                when {
                    old.completed && dest.child != null -> listOf(dest.child)
                    entireUnitFinished -> available
                    else -> emptyList()
                }
            ).distinct()
            val updated = base.copy(
                completedSubtopics = selected,
                completed = if (available.isNotEmpty()) selected.size == available.size
                    else base.completed || entireUnitFinished,
                wrongCount = base.wrongCount + old.wrongCount,
                acknowledgedWrongCount = base.acknowledgedWrongCount + old.acknowledgedWrongCount,
                reviewRequested = base.reviewRequested || old.reviewRequested,
                nextReviewDate = (listOf(base.nextReviewDate, old.nextReviewDate))
                    .filter { it.isNotBlank() }.minOrNull().orEmpty(),
                reviewLevel = if (base == reference) old.reviewLevel
                    else minOf(base.reviewLevel, old.reviewLevel),
                lastReviewedDate = listOf(base.lastReviewedDate, old.lastReviewedDate)
                    .filter { it.isNotBlank() }.maxOrNull().orEmpty()
            )
            saved[dest.id] = updated
            // The user's original completed status is retained separately if
            // the replacement covers a different syllabus scope. This avoids
            // both data loss and a falsely completed replacement unit.
            if (old.completed && !equivalent && dest.child == null) {
                saved[old.id] = retainAsCustomTopic(old)
            }
        }

        val convertedCards = linked.map { card ->
            val target = conversions[card.outcomeId] ?: if (card.outcomeId in unitsById)
                card.outcomeId else {
                val old = previous[card.outcomeId]
                val dest = old?.let { destination(it) }
                if (dest != null) dest.id else {
                    // Keep question-only legacy topics as ordinary custom
                    // topics. Their IDs and photo references remain unchanged.
                    if (card.outcomeId !in saved) {
                        val parts = card.outcomeId.split('|')
                        val guessed = old ?: LearningOutcome(
                            id = card.outcomeId,
                            examType = parts.getOrNull(1)
                                ?.takeIf { it in setOf("TYT", "AYT") } ?: "TYT",
                            subject = parts.getOrNull(2)?.takeIf { it.isNotBlank() } ?: "Diğer",
                            topic = parts.getOrNull(2)?.takeIf { it.isNotBlank() } ?: "Diğer",
                            title = parts.drop(3).joinToString("|").ifBlank { "Kişisel konu" },
                            custom = true
                        )
                        saved[card.outcomeId] = retainAsCustomTopic(guessed)
                    }
                    card.outcomeId
                }
            }
            card.copy(outcomeId = target)
        }
        return Result(saved.values.toList(), convertedCards)
    }
}
