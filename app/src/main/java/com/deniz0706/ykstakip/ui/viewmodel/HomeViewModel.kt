package com.deniz0706.ykstakip.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.domain.repository.ExamRepository
import com.deniz0706.ykstakip.domain.repository.LearningRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val exams: List<Exam> = emptyList(),
    val selectedType: ExamType = ExamType.TYT,
    val todayQuestions: Int = 0,
    val dailyGoal: Int? = null,
    val daysLeft: Long? = null,
    val daysLeftAyt: Long? = null,
    val learningDoneCount: Int = 0,
    val learningTotalCount: Int = 0,
    val aiCoachAdvice: String = "",
    val aiCoachDate: String = "",
    val targetTyt: Float? = null,
    val targetAyt: Float? = null,
    val latestNet: Double? = null,
    val netChange: Double? = null,
    val loading: Boolean = false
)

class HomeViewModel(
    application: Application,
    private val examRepository: ExamRepository,
    private val learningRepository: LearningRepository
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    // History stays live even when the learning archive cannot be loaded.
    val exams = examRepository.getAllExams()
        .catch { Log.e("HomeViewModel", "Denemeler okunamadı.", it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Keep selection in the reactive pipeline: changing TYT/AYT must immediately
    // re-filter the already-loaded exam list, even when repositories emit nothing.
    private val selectedType = MutableStateFlow(ExamType.TYT)

    init {
        viewModelScope.launch {
            try {
                combine(
                    exams,
                    learningRepository.getOutcomes(),
                    selectedType
                ) { exams, outcomes, type ->
                    Triple(exams, outcomes, type)
                }.collect { (allExams, outcomes, type) ->
                    val filtered = allExams
                        .filter { !it.isBranchExam && it.type == type }
                        .sortedBy { it.date }
                    val latest = filtered.lastOrNull()?.totalNet
                    val previous = filtered.getOrNull(filtered.lastIndex - 1)?.totalNet
                    val change = if (latest != null && previous != null) latest - previous else null

                    val today = java.time.LocalDate.now()
                    val daysUntilTyt = java.time.temporal.ChronoUnit.DAYS.between(
                        today, java.time.LocalDate.of(2027, 6, 19)
                    ).takeIf { it >= 0L }
                    val daysUntilAyt = java.time.temporal.ChronoUnit.DAYS.between(
                        today, java.time.LocalDate.of(2027, 6, 20)
                    ).takeIf { it >= 0L }

                    _uiState.value = _uiState.value.copy(
                        exams = allExams.sortedBy { it.date },
                        selectedType = type,
                        daysLeft = daysUntilTyt,
                        daysLeftAyt = daysUntilAyt,
                        latestNet = latest,
                        netChange = change,
                        learningDoneCount = outcomes.count { it.completed },
                        learningTotalCount = outcomes.size,
                        loading = false
                    )
                }
            } catch (error: Exception) {
                // A repository failure should leave the dashboard usable rather
                // than escaping viewModelScope and terminating the process.
                Log.e("HomeViewModel", "Dashboard data could not be loaded.", error)
                _uiState.value = _uiState.value.copy(loading = false)
            }
        }
    }

    fun selectExamType(type: ExamType) {
        selectedType.value = type
    }

    fun refresh() {
        _uiState.value = _uiState.value.copy(loading = true)
    }
}
