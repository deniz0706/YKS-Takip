package com.deniz0706.ykstakip.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import com.deniz0706.ykstakip.domain.model.LearningOutcome
import com.deniz0706.ykstakip.domain.model.QuestionCard
import com.deniz0706.ykstakip.domain.model.QuestionStatus
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.UUID

/** All entries live offline. Captured/imported photos are private app files. */
class LearningRepository(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("yks_learning_journal", Context.MODE_PRIVATE)
    private val photoDir = File(app.filesDir, "review_photos").apply { mkdirs() }
    private val maxPhotoBytes = 20_000_000L
    private val outcomesWriteGuard = OUTCOMES_WRITE_GUARD
    private val questionsWriteGuard = QUESTIONS_WRITE_GUARD

    init {
        validateStoredLearningData()
        if (!hasUnreadableData()) {
            migrateOldSkillsOnce()
            migrateMebVerifiedUnitsOnce()
            migrateMebUnitNamesV2Once()
            migrateKitapsecOnce()
            migrateSuppliedCurriculumOnce()
            restoreLegacyArchiveRowsOnce()
        }
    }

    /** Detect corrupt stores before constructor migrations can write snapshots or flags. */
    private fun validateStoredLearningData() {
        try {
            val array = JSONArray(prefs.getString("outcomes", "[]") ?: "[]")
            for (index in 0 until array.length()) {
                LearningOutcome.fromJson(array.getJSONObject(index))
            }
            outcomesWriteGuard.markReadable()
        } catch (_: Exception) {
            outcomesWriteGuard.markUnreadable()
        }
        try {
            val array = JSONArray(prefs.getString("questions", "[]") ?: "[]")
            for (index in 0 until array.length()) {
                QuestionCard.fromJson(array.getJSONObject(index))
            }
            questionsWriteGuard.markReadable()
        } catch (_: Exception) {
            questionsWriteGuard.markUnreadable()
        }
    }


    /** One-time, transactional change of curriculum without deleting linked photos. */
    private fun migrateKitapsecOnce() {
        if (prefs.getBoolean("learning_kitapsec_v1", false)) return
        val oldRawOutcomes = prefs.getString("outcomes", "[]") ?: "[]"
        val oldRawQuestions = prefs.getString("questions", "[]") ?: "[]"
        val recorded = try {
            val arr = JSONArray(oldRawOutcomes)
            (0 until arr.length()).map { LearningOutcome.fromJson(arr.getJSONObject(it)) }
        } catch (_: Exception) { return }
        val linked = try {
            val arr = JSONArray(oldRawQuestions)
            (0 until arr.length()).map { QuestionCard.fromJson(arr.getJSONObject(it)) }
        } catch (_: Exception) { return }

        val migrated = LearningKitapsecMigration.convert(recorded, linked)
        val defaults = LearningSeed.starter.associateBy { it.id }
        val saved = migrated.outcomes.filter { defaults[it.id] != it }
        prefs.edit()
            // Raw snapshots are retained for recovery, separately from JSON/ZIP exports.
            .putString("before_kitapsec_outcomes_v1", oldRawOutcomes)
            .putString("before_kitapsec_questions_v1", oldRawQuestions)
            .putString("outcomes", JSONArray(saved.map { it.toJson() }).toString())
            .putString("questions", JSONArray(migrated.questions.map { it.toJson() }).toString())
            .putBoolean("learning_kitapsec_v1", true)
            .commit()
    }

    /** Second official unit-name review. Runs also on devices that completed v1. */
    private fun migrateMebUnitNamesV2Once() {
        if (prefs.getBoolean("learning_meb_units_v2", false)) return
        val savedOutcomes = try {
            val arr = JSONArray(prefs.getString("outcomes", "[]") ?: "[]")
            (0 until arr.length()).map { LearningOutcome.fromJson(arr.getJSONObject(it)) }
        } catch (_: Exception) { return }
        val savedQuestions = try {
            val arr = JSONArray(prefs.getString("questions", "[]") ?: "[]")
            (0 until arr.length()).map { QuestionCard.fromJson(arr.getJSONObject(it)) }
        } catch (_: Exception) { return }
        val migrated = LearningSeed.mergeLegacyProgress(savedOutcomes)
        val remapped = savedQuestions.map { card ->
            card.copy(outcomeId = LearningSeed.topicIdFor(card.outcomeId))
        }
        val defaults = LearningSeed.starter.associateBy { it.id }
        val changed = migrated.filter { defaults[it.id] != it }
        prefs.edit()
            .putString("outcomes", JSONArray(changed.map { it.toJson() }).toString())
            .putString("questions", JSONArray(remapped.map { it.toJson() }).toString())
            .putBoolean("learning_meb_units_v2", true)
            .commit()
    }

    /** Apply post-2026-MEB-audit unit renames without losing photo references. */
    private fun migrateMebVerifiedUnitsOnce() {
        if (prefs.getBoolean("learning_meb_units_v1", false)) return
        val savedOutcomes = try {
            val arr = JSONArray(prefs.getString("outcomes", "[]") ?: "[]")
            (0 until arr.length()).map { LearningOutcome.fromJson(arr.getJSONObject(it)) }
        } catch (_: Exception) { return }
        val savedQuestions = try {
            val arr = JSONArray(prefs.getString("questions", "[]") ?: "[]")
            (0 until arr.length()).map { QuestionCard.fromJson(arr.getJSONObject(it)) }
        } catch (_: Exception) { return }
        val migrated = LearningSeed.mergeLegacyProgress(savedOutcomes)
        val remapped = savedQuestions.map { card ->
            card.copy(outcomeId = LearningSeed.topicIdFor(card.outcomeId))
        }
        val defaults = LearningSeed.starter.associateBy { it.id }
        val changes = migrated.filter { defaults[it.id] != it }
        prefs.edit()
            .putString("outcomes", JSONArray(changes.map { it.toJson() }).toString())
            .putString("questions", JSONArray(remapped.map { it.toJson() }).toString())
            .putBoolean("learning_meb_units_v1", true)
            .commit()
    }

    /**
     * Migrate before displaying any rows: otherwise historical skill IDs
     * appear as user-defined topics and attached photos become orphaned.
     * A single committed preferences transaction preserves the links.
     */
    private fun migrateOldSkillsOnce() {
        if (prefs.getBoolean("learning_topics_v1", false)) return
        val storedOutcomes = try {
            val arr = JSONArray(prefs.getString("outcomes", "[]") ?: "[]")
            (0 until arr.length()).map { LearningOutcome.fromJson(arr.getJSONObject(it)) }
        } catch (_: Exception) { return }
        val storedQuestions = try {
            val arr = JSONArray(prefs.getString("questions", "[]") ?: "[]")
            (0 until arr.length()).map { QuestionCard.fromJson(arr.getJSONObject(it)) }
        } catch (_: Exception) { return }
        val migrated = LearningSeed.mergeLegacyProgress(storedOutcomes)
        val linked = storedQuestions.map {
            it.copy(outcomeId = LearningSeed.topicIdFor(it.outcomeId))
        }
        val defaults = LearningSeed.starter.associateBy { it.id }
        val changed = migrated.filter { defaults[it.id] != it }
        prefs.edit()
            .putString("outcomes", JSONArray(changed.map { it.toJson() }).toString())
            .putString("questions", JSONArray(linked.map { it.toJson() }).toString())
            .putBoolean("learning_topics_v1", true)
            .commit()
    }


    /** Apply the user's curriculum once, preserving old progress and question links. */
    private fun migrateSuppliedCurriculumOnce() {
        if (prefs.getBoolean("learning_supplied_curriculum_v1", false)) return

        val oldOutcomes = prefs.getString("outcomes", "[]") ?: "[]"
        val oldQuestions = prefs.getString("questions", "[]") ?: "[]"
        val recorded = try {
            val array = JSONArray(oldOutcomes)
            (0 until array.length()).map { LearningOutcome.fromJson(array.getJSONObject(it)) }
        } catch (_: Exception) {
            return
        }
        val linked = try {
            val array = JSONArray(oldQuestions)
            (0 until array.length()).map { QuestionCard.fromJson(array.getJSONObject(it)) }
        } catch (_: Exception) {
            return
        }

        val migrated = LearningCurriculumMigration.convert(recorded, linked)
        val defaults = LearningSeed.starter.associateBy { it.id }
        val changed = migrated.outcomes.filter { defaults[it.id] != it }

        check(
            prefs.edit()
                .putString("before_supplied_curriculum_outcomes_v1", oldOutcomes)
                .putString("before_supplied_curriculum_questions_v1", oldQuestions)
                .putString("outcomes", JSONArray(changed.map { it.toJson() }).toString())
                .putString("questions", JSONArray(migrated.questions.map { it.toJson() }).toString())
                .putBoolean("learning_supplied_curriculum_v1", true)
                .commit()
        ) { "Müfredat geçişi kaydedilemedi." }
    }


    /**
     * One-time cleanup of the obsolete "Eski Kayıtlar" bucket.
     * Stable legacy IDs recover the original subject/title. Records that cannot
     * be mapped remain intact rather than being deleted; linked question IDs
     * and photo paths are not changed.
     */
    private fun restoreLegacyArchiveRowsOnce() {
        if (prefs.getBoolean("learning_legacy_bucket_removed_v1", false)) return
        val raw = prefs.getString("outcomes", "[]") ?: "[]"
        val recorded = try {
            val array = JSONArray(raw)
            (0 until array.length()).map { LearningOutcome.fromJson(array.getJSONObject(it)) }
        } catch (_: Exception) {
            return
        }
        var changed = false
        val restored = recorded.map { item ->
            if (item.subject != "Eski Kayıtlar") return@map item
            val parts = item.id.split('|')
            val validId = parts.size >= 3 &&
                (parts[0] in setOf("unit", "expanded") &&
                    (parts.getOrNull(1) == "TYT" || parts.getOrNull(1) == "AYT") ||
                    parts[0] == "TYT" || parts[0] == "AYT")
            val titleFromId = if (validId) {
                when (parts[0]) {
                    "expanded" -> parts.getOrNull(3).orEmpty()
                    "unit" -> parts.drop(3).joinToString("|")
                    else -> parts.getOrNull(2).orEmpty()
                }
            } else ""
            val subjectFromId = if (validId) {
                if (parts[0] in setOf("unit", "expanded")) parts.getOrNull(2).orEmpty()
                else parts.getOrNull(1).orEmpty()
            } else ""
            val titleParts = item.title.split(":", limit = 2)
            val subjectFromTitle = titleParts.firstOrNull()?.trim().orEmpty()
            val titleFromText = titleParts.getOrNull(1)?.trim().orEmpty()
            val subject = subjectFromId.ifBlank {
                subjectFromTitle.takeIf { it in setOf(
                    "Türkçe", "Matematik", "Geometri", "Fizik", "Kimya", "Biyoloji",
                    "Tarih", "Coğrafya", "Felsefe", "Din Kültürü", "Edebiyat",
                    "Tarih-1", "Tarih-2", "Coğrafya-1", "Coğrafya-2"
                ) }.orEmpty()
            }
            val restoredSubject = subject.ifBlank { "Diğer" }
            changed = true
            item.copy(
                subject = restoredSubject,
                topic = restoredSubject,
                title = titleFromId.ifBlank { titleFromText.ifBlank { item.title } },
                custom = true
            )
        }
        val edit = prefs.edit().putBoolean("learning_legacy_bucket_removed_v1", true)
        if (changed) edit.putString("outcomes", JSONArray(restored.map { it.toJson() }).toString())
        check(edit.commit()) { "Eski konu kayıtları dönüştürülemedi." }
    }

    private fun isValidImage(file: File): Boolean {
        if (!file.isFile || file.length() !in 1L..maxPhotoBytes) return false
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        return try {
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            bounds.outWidth > 0 && bounds.outHeight > 0
        } catch (_: Exception) {
            false
        }
    }

    fun outcomes(): List<LearningOutcome> {
        val raw = prefs.getString("outcomes", null)
        val recorded = try {
            val a = JSONArray(raw ?: "[]")
            (0 until a.length()).map { LearningOutcome.fromJson(a.getJSONObject(it)) }
                .also { outcomesWriteGuard.markReadable() }
        } catch (_: Exception) {
            outcomesWriteGuard.markUnreadable()
            emptyList()
        }
        return withStarterOutcomes(recorded)
    }

    private fun withStarterOutcomes(recorded: List<LearningOutcome>): List<LearningOutcome> {
        val byId = recorded.associateBy { it.id }
        val seeded = LearningSeed.starter.map { byId[it.id] ?: it }
        val custom = recorded.filter { it.id !in LearningSeed.starterIds }
        return seeded + custom
    }

    /** Decode both sections from one preferences snapshot, without UI fallbacks. */
    internal fun archiveSnapshot(): Pair<List<LearningOutcome>, List<QuestionCard>> {
        val values = prefs.all
        fun rows(key: String) = JSONArray((values[key] ?: "[]") as String)
        val outcomes = rows("outcomes")
        val questions = rows("questions")
        val progress = List(outcomes.length()) { LearningOutcome.fromJson(outcomes.getJSONObject(it)) }
        val cards = List(questions.length()) { QuestionCard.fromJson(questions.getJSONObject(it)) }
        return withStarterOutcomes(progress) to cards.sortedByDescending { it.createdAt }
    }

    fun questions(): List<QuestionCard> {
        val raw = prefs.getString("questions", null) ?: run {
            questionsWriteGuard.markReadable()
            return emptyList()
        }
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).map { QuestionCard.fromJson(a.getJSONObject(it)) }
                .sortedByDescending { it.createdAt }
                .also { questionsWriteGuard.markReadable() }
        } catch (_: Exception) {
            questionsWriteGuard.markUnreadable()
            emptyList()
        }
    }

    private fun saveOutcomes(outcomes: List<LearningOutcome>) {
        outcomesWriteGuard.requireWritable()
        // The catalog now has hundreds of default items. Only persist modified
        // seeded items plus custom entries, not 800+ untouched JSON objects after
        // each checkbox tap. The defaults are reconstructed from stable IDs.
        val defaults = LearningSeed.starter.associateBy { it.id }
        val changed = outcomes.filter { outcome ->
            val base = defaults[outcome.id]
            base == null || base != outcome
        }
        check(
            prefs.edit().putString(
                "outcomes", JSONArray(changed.map { it.toJson() }).toString()
            ).commit()
        ) { "Konu ilerlemesi kaydedilemedi." }
    }
    private fun saveQuestions(cards: List<QuestionCard>) {
        questionsWriteGuard.requireWritable()
        // Question metadata must be committed before any linked photo is deleted.
        check(
            prefs.edit().putString(
                "questions", JSONArray(cards.map { it.toJson() }).toString()
            ).commit()
        ) { "Soru kayıtları kaydedilemedi." }
    }

    /** Persist a verified archive merge in one preferences transaction. */
    fun persistRestoredSnapshot(outcomes: List<LearningOutcome>, cards: List<QuestionCard>): Boolean {
        val defaults = LearningSeed.starter.associateBy { it.id }
        val changed = outcomes.filter { defaults[it.id] != it }
        val saved = prefs.edit()
            .putString("outcomes", JSONArray(changed.map { it.toJson() }).toString())
            .putString("questions", JSONArray(cards.map { it.toJson() }).toString())
            .commit()
        if (saved) {
            outcomesWriteGuard.markReadable()
            questionsWriteGuard.markReadable()
        }
        return saved
    }

    fun addOutcome(examType: String, subject: String, topic: String, title: String): LearningOutcome {
        require(examType in setOf("TYT","AYT") && subject.isNotBlank() && title.isNotBlank())
        val item = LearningOutcome(
            id = UUID.randomUUID().toString(), examType = examType,
            subject = subject.trim(), topic = topic.trim().ifBlank { "Diğer" },
            title = title.trim(), custom = true
        )
        saveOutcomes(outcomes() + item)
        return item
    }

    fun updateOutcome(id: String, transform: (LearningOutcome) -> LearningOutcome) {
        val updated = outcomes().map { if (it.id == id) transform(it) else it }
        saveOutcomes(updated)
    }

    fun setCompleted(id: String, checked: Boolean) {
        updateOutcome(id) { unit ->
            unit.copy(completed = checked,
                completedDate = if (checked) LocalDate.now().toString() else "",
                reviewRequested = if (checked) false else unit.reviewRequested,
                nextReviewDate = if (checked) "" else unit.nextReviewDate,
                completedSubtopics = if (checked) LearningSubtopics.forOutcome(unit) else emptyList())
        }
    }

    fun setSubtopicCompleted(id: String, subtopic: String, checked: Boolean) {
        updateOutcome(id) { unit ->
            val all = LearningSubtopics.forOutcome(unit)
            if (subtopic !in all) unit else {
                val previous = if (unit.completed && unit.completedSubtopics.isEmpty())
                    all.toSet() else unit.completedSubtopics.toSet()
                val selected = if (checked) previous + subtopic else previous - subtopic
                val done = all.filter { it in selected }
                val isCompleted = done.size == all.size
                unit.copy(completedSubtopics = done, completed = isCompleted,
                    completedDate = if (isCompleted) unit.completedDate.ifBlank { LocalDate.now().toString() } else "")
            }
        }
    }
    fun markWrong(id: String) {
        updateOutcome(id) { it.copy(
            completed = false, completedDate = "", wrongCount = it.wrongCount + 1,
            reviewRequested = false,
            nextReviewDate = LocalDate.now().plusDays(1).toString(), reviewLevel = 0
        ) }
    }

    /** Idempotent wrong-outcome update used by replayable exam-save operations. */
    fun markWrong(id: String, operationId: String): Boolean =
        synchronized(WRONG_OPERATION_LOCK) { markWrongOperationLocked(id, operationId) }

    private fun markWrongOperationLocked(id: String, operationId: String): Boolean {
        require(id.isNotBlank() && operationId.isNotBlank())
        // Validate the source before calling outcomes(), whose legacy read
        // behavior intentionally falls back to the seeded catalog.
        try {
            val raw = prefs.getString("outcomes", "[]") ?: "[]"
            val array = JSONArray(raw)
            for (index in 0 until array.length()) {
                LearningOutcome.fromJson(array.getJSONObject(index))
            }
        } catch (_: Exception) {
            outcomesWriteGuard.markUnreadable()
            return false
        }
        val key = "$operationId:$id"
        val applied = try {
            val array = JSONArray(prefs.getString("applied_wrong_operations", "[]") ?: "[]")
            (0 until array.length()).map { array.getString(it) }.toMutableSet()
        } catch (_: Exception) {
            return false
        }
        if (key in applied) return true
        val current = outcomes()
        val existing = current.firstOrNull { it.id == id } ?: return true
        val updated = existing.copy(
            completed = false,
            completedDate = "",
            wrongCount = existing.wrongCount + 1,
            reviewRequested = false,
            nextReviewDate = LocalDate.now().plusDays(1).toString(),
            reviewLevel = 0
        )
        val next = current.map { if (it.id == id) updated else it }
        applied.add(key)
        val defaults = LearningSeed.starter.associateBy { it.id }
        val changed = next.filter { defaults[it.id] != it }
        val saved = prefs.edit()
            .putString("outcomes", JSONArray(changed.map { it.toJson() }).toString())
            .putString("applied_wrong_operations", JSONArray().apply {
                applied.forEach { put(it) }
            }.toString())
            .commit()
        // The durable outcome + operation ledger commit is authoritative.
        return saved
    }
    fun requestReview(id: String) {
        updateOutcome(id) { it.copy(reviewRequested = true, nextReviewDate = LocalDate.now().toString()) }
    }
    fun postponeReview(id: String) {
        updateOutcome(id) {
            it.copy(completed = false, reviewRequested = false, reviewLevel = 0,
                lastReviewedDate = LocalDate.now().toString(),
                nextReviewDate = LocalDate.now().plusDays(1).toString())
        }
    }

    fun reviewOutcome(id: String) {
        updateOutcome(id) {
            // A successful review advances the 1–3–7–21 day schedule.
            val days = com.deniz0706.ykstakip.util.SpacedRepetitionSchedule.intervalDays(it.reviewLevel)
            val nextLevel = com.deniz0706.ykstakip.util.SpacedRepetitionSchedule.nextLevel(it.reviewLevel)
            it.copy(completed = true,
                completedSubtopics = LearningSubtopics.forOutcome(it),
                reviewRequested = false,
                acknowledgedWrongCount = it.wrongCount,
                reviewLevel = nextLevel, lastReviewedDate = LocalDate.now().toString(),
                nextReviewDate = LocalDate.now().plusDays(days).toString())
        }
    }
    fun deleteCustomOutcome(id: String) {
        val item = outcomes().find { it.id == id } ?: return
        if (!item.custom || questions().any { it.outcomeId == id }) return
        saveOutcomes(outcomes().filterNot { it.id == id })
    }

    fun addQuestion(outcomeId: String, title: String, notes: String,
                    status: QuestionStatus, errorReason: String = ""): QuestionCard {
        require(outcomes().any { it.id == outcomeId }) { "Konu bulunamadı" }
        val today = LocalDate.now().toString()
        val card = QuestionCard(UUID.randomUUID().toString(), outcomeId, title.trim(),
            notes.trim(), status, today, LocalDate.now().plusDays(1).toString(),
            errorReason = errorReason.trim())
        saveQuestions(questions() + card)
        return card
    }
    fun updateQuestion(id: String, transform: (QuestionCard) -> QuestionCard) {
        saveQuestions(questions().map { if (it.id == id) transform(it) else it })
    }
    fun reviewQuestion(id: String, solved: Boolean, intervalDays: Int? = null) {
        require(intervalDays == null || intervalDays in 1..30) { "Tekrar aralığı 1-30 gün olmalı." }
        updateQuestion(id) {
            val newCount = it.reviewCount + 1
            val nextDate = when {
                !solved -> LocalDate.now().plusDays(1).toString()
                intervalDays != null -> LocalDate.now().plusDays(intervalDays.toLong()).toString()
                else -> ""
            }
            it.copy(
                status = if (solved && intervalDays == null) QuestionStatus.COZULDU
                    else QuestionStatus.GERI_DON,
                reviewCount = newCount,
                // Quiz answers use a selectable spaced-repetition interval.
                // Ordinary "solved" actions keep their original archive behavior.
                dueDate = nextDate
            )
        }
    }
    fun markQuestionUnsolved(id: String) {
        updateQuestion(id) { it.copy(status = QuestionStatus.COZULEMEDI,
            dueDate = LocalDate.now().plusDays(1).toString()) }
    }
    fun deleteQuestion(id: String) {
        val existing = questions()
        val q = existing.find { it.id == id } ?: return
        val remaining = existing.filterNot { it.id == id }
        saveQuestions(remaining)
        LearningPhotoOwnership.unreferenced(q.photos, remaining).forEach { photo(it).delete() }
    }

    /** Exposed to backup code so unreadable fallbacks are never exported as complete data. */
    fun hasUnreadableData(): Boolean =
        outcomesWriteGuard.isBlocked || questionsWriteGuard.isBlocked

    fun photo(name: String): File = File(photoDir, File(name).name)
    fun newCameraPhoto(): Pair<String, File> {
        val name = UUID.randomUUID().toString() + ".jpg"
        val file = photo(name)
        // FileProvider needs a real writable target before the camera starts.
        file.parentFile?.mkdirs()
        file.createNewFile()
        return name to file
    }
    fun discardCameraPhoto(name: String) { photo(name).delete() }

    fun attachCapturedPhoto(id: String, filename: String): Boolean {
        if (!isValidImage(photo(filename))) {
            discardCameraPhoto(filename)
            return false
        }
        if (questions().none { it.id == id }) {
            discardCameraPhoto(filename)
            return false
        }
        updateQuestion(id) { it.copy(photos = it.photos + filename) }
        return true
    }

    fun attachGalleryPhoto(id: String, uri: Uri): Boolean {
        if (questions().none { it.id == id }) return false
        var pending: File? = null
        var success = false
        try {
            val (name, target) = newCameraPhoto()
            pending = target
            // Do not copy an unbounded gallery stream into the private app folder.
            val input = app.contentResolver.openInputStream(uri) ?: return false
            input.use { source ->
                target.outputStream().use { destination ->
                    val buffer = ByteArray(16 * 1024)
                    var copied = 0L
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        copied += count
                        if (copied > maxPhotoBytes) throw IOException("Image is too large")
                        destination.write(buffer, 0, count)
                    }
                }
            }
            // A URI advertised as image/* might contain an invalid or unsupported file.
            if (!isValidImage(target)) return false
            if (questions().none { it.id == id }) return false
            updateQuestion(id) { it.copy(photos = it.photos + name) }
            success = true
        } catch (_: Exception) {
            success = false
        } finally {
            if (!success) pending?.delete()
        }
        return success
    }

    fun removePhoto(id: String, filename: String) {
        val existing = questions()
        if (existing.none { it.id == id && filename in it.photos }) return
        val remaining = existing.map { card ->
            if (card.id == id) card.copy(photos = card.photos.filterNot { it == filename })
            else card
        }
        saveQuestions(remaining)
        LearningPhotoOwnership.unreferenced(listOf(filename), remaining)
            .forEach { photo(it).delete() }
    }
    companion object {
        private val OUTCOMES_WRITE_GUARD = LegacyDataWriteGuard("Konu ilerlemesi")
        private val QUESTIONS_WRITE_GUARD = LegacyDataWriteGuard("Soru arşivi")
        private val WRONG_OPERATION_LOCK = Any()
        @Volatile private var instance: LearningRepository? = null

        /** Reuse the migrated repository across screens; create it on Dispatchers.IO. */
        fun getInstance(context: Context): LearningRepository {
            val app = context.applicationContext
            return instance?.takeIf { it.app === app } ?: synchronized(this) {
                instance?.takeIf { it.app === app } ?: LearningRepository(app).also { instance = it }
            }
        }
    }
}
