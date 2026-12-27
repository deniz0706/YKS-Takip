package com.deniz0706.ykstakip.domain.usecase

import com.deniz0706.ykstakip.domain.model.AytField
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.domain.model.SubjectResult
import com.deniz0706.ykstakip.domain.usecase.CalculateRankingUseCase
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculateRankingUseCasePlacementTest {
    private val useCase = CalculateRankingUseCase()

    private val tyt = Exam(
        id = 1L,
        title = "TYT",
        date = "2026-06-20",
        type = ExamType.TYT,
        subjects = listOf(
            SubjectResult("Türkçe", 35, 3, 2, 40),
            SubjectResult("Sosyal Bilimler", 11, 5, 4, 20),
            SubjectResult("Matematik", 33, 1, 6, 70),
            SubjectResult("Fen Bilimleri", 19, 1, 0, 25)
        )
    )

    private val ayt = Exam(
        id = 2L,
        title = "AYT",
        date = "2026-06-20",
        type = ExamType.AYT,
        aytField = AytField.SAYISAL,
        subjects = listOf(
            SubjectResult("Matematik", 29, 3, 8, 70),
            SubjectResult("Fizik", 12, 2, 0, 25),
            SubjectResult("Kimya", 11, 2, 0, 20),
            SubjectResult("Biyoloji", 11, 2, 0, 20)
        )
    )

    @Test
    fun tytUseCaseUsesHalfObpContributionWhenPreviouslyPlaced() {
        val normal = useCase.calculateTyt(listOf(tyt), 88.2).single().estimate
        val previouslyPlaced = useCase.calculateTyt(
            listOf(tyt), 88.2, previouslyPlaced = true
        ).single().estimate

        assertTrue(previouslyPlaced.center > normal.center)
    }

    @Test
    fun portableRankingCalculatorUsesPreviousPlacementForBothExamTypes() {
        val tytNormal = YksRankingCalculator.calculateTyt(listOf(tyt), 88.2).single().estimate
        val tytPlaced = YksRankingCalculator.calculateTyt(
            listOf(tyt), 88.2, previouslyPlaced = true
        ).single().estimate
        val exams = listOf(tyt, ayt)
        val aytNormal = YksRankingCalculator.calculateAyt(exams, 88.2, AytField.SAYISAL).single().estimate
        val aytPlaced = YksRankingCalculator.calculateAyt(
            exams, 88.2, AytField.SAYISAL, previouslyPlaced = true
        ).single().estimate

        assertTrue(tytPlaced.center > tytNormal.center)
        assertTrue(aytPlaced.center > aytNormal.center)
    }

    @Test
    fun aytUseCaseUsesHalfObpContributionWhenPreviouslyPlaced() {
        val exams = listOf(tyt, ayt)
        val normal = useCase.calculateAyt(exams, 88.2, AytField.SAYISAL).single().estimate
        val previouslyPlaced = useCase.calculateAyt(
            exams, 88.2, AytField.SAYISAL, previouslyPlaced = true
        ).single().estimate

        assertTrue(previouslyPlaced.center > normal.center)
    }
}
