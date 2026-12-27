package com.deniz0706.ykstakip.data

import com.deniz0706.ykstakip.domain.model.StudyDay
import com.deniz0706.ykstakip.domain.StudyDay as SharedDay
import com.deniz0706.ykstakip.domain.StudyTimeAddition as SharedAddition

/** Add real minutes without resetting previous questions or study metadata. */
internal object StudyTimeAddition {
    const val DAILY_LIMIT = SharedAddition.DAILY_LIMIT

    fun add(previous: StudyDay?, date: String, minutes: Int): StudyDay? {
        val shared = previous?.let { SharedDay(it.date, it.questionCount, it.studyMinutes, it.estimated) }
        val result = SharedAddition.add(shared, date, minutes) ?: return null
        return StudyDay(result.date, result.questionCount, result.studyMinutes, result.estimated)
    }
}
