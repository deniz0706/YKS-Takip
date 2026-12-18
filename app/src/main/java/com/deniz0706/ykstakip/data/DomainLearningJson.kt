package com.deniz0706.ykstakip.data

import com.deniz0706.ykstakip.domain.model.LearningOutcome
import com.deniz0706.ykstakip.domain.model.QuestionCard
import com.deniz0706.ykstakip.domain.model.QuestionStatus
import com.deniz0706.ykstakip.domain.model.StudyDay
import org.json.JSONArray
import org.json.JSONObject

private fun JSONObject.stringField(name: String, default: String? = null): String {
    if (!has(name)) return requireNotNull(default) { "Eksik alan: $name" }
    return get(name) as? String ?: error("Geçersiz alan: $name")
}

private fun JSONObject.booleanField(name: String, default: Boolean = false): Boolean {
    if (!has(name)) return default
    return get(name) as? Boolean ?: error("Geçersiz alan: $name")
}

private fun JSONObject.intField(name: String, default: Int = 0): Int {
    if (!has(name)) return default
    val value = get(name)
    require(value is Number) { "Geçersiz alan: $name" }
    val numeric = value.toDouble()
    require(numeric.isFinite() && numeric % 1.0 == 0.0 &&
        numeric >= Int.MIN_VALUE && numeric <= Int.MAX_VALUE) { "Geçersiz alan: $name" }
    return value.toInt()
}

private fun JSONObject.stringListField(name: String, filterBlank: Boolean = false): List<String> {
    if (!has(name)) return emptyList()
    val array = get(name) as? JSONArray ?: error("Geçersiz alan: $name")
    val values = (0 until array.length()).map { index ->
        array.get(index) as? String ?: error("Geçersiz $name öğesi.")
    }
    if (!filterBlank) require(values.all { it.isNotBlank() }) { "Boş $name öğesi." }
    return if (filterBlank) values.filter { it.isNotBlank() }.distinct() else values
}

/** JSON serialization for domain LearningOutcome, preserving the legacy on-disk format exactly. */
fun LearningOutcome.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("examType", examType)
    put("subject", subject)
    put("topic", topic)
    put("title", title)
    put("completed", completed)
    put("completedDate", completedDate)
    put("reviewRequested", reviewRequested)
    put("wrongCount", wrongCount)
    put("acknowledgedWrongCount", acknowledgedWrongCount)
    put("nextReviewDate", nextReviewDate)
    put("reviewLevel", reviewLevel)
    put("lastReviewedDate", lastReviewedDate)
    put("custom", custom)
    put("completedSubtopics", JSONArray(completedSubtopics))
}

fun LearningOutcome.Companion.fromJson(json: JSONObject): LearningOutcome {
    val outcome = LearningOutcome(
        id = json.stringField("id"),
        examType = json.stringField("examType", "TYT"),
        subject = json.stringField("subject", ""),
        topic = json.stringField("topic", ""),
        title = json.stringField("title", ""),
        completed = json.booleanField("completed"),
        reviewRequested = json.booleanField("reviewRequested"),
        wrongCount = json.intField("wrongCount"),
        acknowledgedWrongCount = json.intField("acknowledgedWrongCount"),
        nextReviewDate = json.stringField("nextReviewDate", ""),
        reviewLevel = json.intField("reviewLevel"),
        lastReviewedDate = json.stringField("lastReviewedDate", ""),
        custom = json.booleanField("custom"),
        completedSubtopics = json.stringListField("completedSubtopics", filterBlank = true),
        completedDate = json.stringField("completedDate", "")
    )
    require(outcome.id.isNotBlank() && outcome.wrongCount >= 0 &&
        outcome.acknowledgedWrongCount >= 0 && outcome.reviewLevel >= 0) {
        "Geçersiz konu ilerlemesi."
    }
    return outcome
}

/** JSON serialization for domain QuestionCard, preserving the legacy on-disk format exactly. */
fun QuestionCard.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("outcomeId", outcomeId)
    put("title", title)
    put("notes", notes)
    put("status", status.name)
    put("createdAt", createdAt)
    put("dueDate", dueDate)
    put("reviewCount", reviewCount)
    put("photos", JSONArray(photos))
    put("errorReason", errorReason)
}

fun QuestionCard.Companion.fromJson(json: JSONObject): QuestionCard {
    val statusName = json.stringField("status", QuestionStatus.GERI_DON.name)
    val status = QuestionStatus.values().firstOrNull { it.name == statusName }
        ?: error("Geçersiz soru durumu.")
    val card = QuestionCard(
        id = json.stringField("id"),
        outcomeId = json.stringField("outcomeId", ""),
        title = json.stringField("title", ""),
        notes = json.stringField("notes", ""),
        status = status,
        createdAt = json.stringField("createdAt", ""),
        dueDate = json.stringField("dueDate", ""),
        reviewCount = json.intField("reviewCount"),
        photos = json.stringListField("photos"),
        errorReason = json.stringField("errorReason", "")
    )
    require(card.id.isNotBlank() && card.reviewCount >= 0) { "Geçersiz soru kaydı." }
    return card
}

/** JSON serialization for domain StudyDay, preserving the legacy on-disk format exactly. */
fun StudyDay.toJson(): JSONObject = JSONObject().apply {
    put("date", date)
    put("questionCount", questionCount)
    put("studyMinutes", studyMinutes)
    put("estimated", estimated)
}

fun StudyDay.Companion.fromJson(json: JSONObject): StudyDay = StudyDay(
    date = json.getString("date"),
    questionCount = json.getInt("questionCount"),
    studyMinutes = json.getInt("studyMinutes"),
    estimated = json.optBoolean("estimated", false)
)
