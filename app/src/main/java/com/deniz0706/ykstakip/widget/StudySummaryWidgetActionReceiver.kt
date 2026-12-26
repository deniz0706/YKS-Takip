package com.deniz0706.ykstakip.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.deniz0706.ykstakip.data.StudyRepository
import com.deniz0706.ykstakip.domain.model.StudyDay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Private receiver for the widget's state-changing shortcuts. */
internal object StudySummaryWidgetActions {
    const val ADD_10 = "com.deniz0706.ykstakip.widget.ADD_10"
    const val ADD_25 = "com.deniz0706.ykstakip.widget.ADD_25"
}

class StudySummaryWidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val increment = when (intent.action) {
            StudySummaryWidgetActions.ADD_10 -> 10
            StudySummaryWidgetActions.ADD_25 -> 25
            else -> return
        }
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val repository = StudyRepository(context)
        val saved = runCatching {
            val current = repository.get(today)
            check(!repository.hasUnreadableLegacyData()) {
                "Çalışma geçmişi okunamadı; widget sayacı güvenli biçimde durduruldu."
            }
            repository.save(
                StudyDay(
                    date = today,
                    questionCount = (current?.questionCount ?: 0) + increment,
                    studyMinutes = current?.studyMinutes ?: 0
                )
            )
        }.isSuccess
        if (saved) {
            runCatching { StudySummaryWidgetProvider.updateAll(context) }
        }
    }
}
