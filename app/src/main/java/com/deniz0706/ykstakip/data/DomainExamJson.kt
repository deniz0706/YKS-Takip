package com.deniz0706.ykstakip.data

import com.deniz0706.ykstakip.domain.model.AytField
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.domain.model.SubjectResult
import org.json.JSONArray
import org.json.JSONObject

/** JSON serialization for domain Exam, preserving the legacy on-disk format exactly. */
fun Exam.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("title", title)
    put("date", date)
    put("type", type.name)
    put("aytField", aytField?.name)
    put("notes", notes)
    put("publisher", publisher)
    put("isBranchExam", isBranchExam)
    put("subjects", JSONArray(subjects.map { it.toJson() }))
}

fun Exam.Companion.fromJson(json: JSONObject): Exam {
    val arr = json.getJSONArray("subjects")
    val subjects = (0 until arr.length()).map { SubjectResult.Companion.fromJson(arr.getJSONObject(it)) }
    return Exam(
        id = json.getLong("id"),
        title = json.getString("title"),
        date = json.getString("date"),
        type = ExamType.valueOf(json.getString("type")),
        aytField = json.optString("aytField", "").takeIf { it.isNotEmpty() }?.let { AytField.valueOf(it) },
        subjects = subjects,
        notes = json.optString("notes", ""),
        publisher = json.optString("publisher", ""),
        isBranchExam = json.optBoolean("isBranchExam", false)
    )
}

/** JSON serialization for domain SubjectResult, preserving the legacy on-disk format exactly. */
fun SubjectResult.toJson(): JSONObject = JSONObject().apply {
    put("subject", subject)
    put("questionCount", questionCount)
    put("correct", correct)
    put("wrong", wrong)
    put("timeMinutes", timeMinutes)
    put("weakTopics", JSONArray(weakTopics))
}

fun SubjectResult.Companion.fromJson(json: JSONObject): SubjectResult {
    val correct = json.getInt("correct")
    val wrong = json.getInt("wrong")
    val blank = if (json.has("questionCount")) {
        val count = json.getInt("questionCount")
        require(count.toLong() >= correct.toLong() + wrong)
        count - correct - wrong
    } else json.getInt("blank")
    require(correct >= 0 && wrong >= 0 && blank >= 0)
    if (json.has("blank")) require(json.getInt("blank") == blank)
    val topics = mutableListOf<String>()
    if (json.has("weakTopics")) {
        val arr = json.getJSONArray("weakTopics")
        for (i in 0 until arr.length()) topics.add(arr.get(i) as String)
    }
    return SubjectResult(
        subject = json.getString("subject"),
        correct = correct,
        wrong = wrong,
        blank = blank,
        timeMinutes = json.optInt("timeMinutes", 0),
        weakTopics = topics
    )
}
