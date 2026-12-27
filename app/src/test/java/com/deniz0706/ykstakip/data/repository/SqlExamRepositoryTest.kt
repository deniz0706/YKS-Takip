package com.deniz0706.ykstakip.data.repository

import android.app.Application

import com.deniz0706.ykstakip.data.local.YksDatabase
import com.deniz0706.ykstakip.domain.model.Exam
import com.deniz0706.ykstakip.domain.model.ExamType
import com.deniz0706.ykstakip.domain.model.SubjectResult
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SqlExamRepositoryTest {

    @Test
    fun weakTopicsAndOrderSurviveUpdateAndFullReplacement() = runBlocking {
        val repo = SqlExamRepository.getInstance(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>())
        val subject = SubjectResult("Fizik", 4, 2, 1, 10, listOf("Işık", "Hız, ivme"))
        val exam = Exam(
            id = 56, title = "Branş", date = "2026-12-26", type = ExamType.TYT,
            subjects = listOf(subject), isBranchExam = true
        )
        repo.saveExam(exam)
        org.junit.Assert.assertEquals(exam, repo.getExamById(exam.id).first())
        val edited = exam.copy(subjects = listOf(subject.copy(subject = "Kimya"), subject))
        repo.saveExam(edited)
        val snapshot = repo.getAllExams().first()
        org.junit.Assert.assertEquals(edited, snapshot.single { it.id == exam.id })
        repo.replaceAll(snapshot)
        org.junit.Assert.assertEquals(edited, repo.getExamById(exam.id).first())
    }

    @Test
    fun repeatedJsonImportPreservesEditsAndRejectsDuplicateIdsBeforeWriting() = runBlocking {
        val repo = SqlExamRepository.getInstance(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>())
        val exam = Exam(id = 4041, title = "Yerel", date = "2026-12-26", type = ExamType.TYT, subjects = emptyList())
        repo.saveExam(exam)
        val other = exam.copy(id = 4042)
        val bad = runCatching { repo.importMissing(listOf(other, other)) }
        org.junit.Assert.assertTrue(bad.exceptionOrNull() is IllegalArgumentException)
        org.junit.Assert.assertNull(repo.getExamById(other.id).first())
        val batch = listOf(exam.copy(title = "Yedek"), other)
        org.junit.Assert.assertEquals(1, repo.importMissing(batch))
        org.junit.Assert.assertEquals(0, repo.importMissing(batch))
        org.junit.Assert.assertEquals(exam, repo.getExamById(exam.id).first())
    }

    @Test
    fun save_and_retrieve_exam() = runBlocking {
        val repo = SqlExamRepository.getInstance(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>())

        val exam = Exam(
            id = 42,
            title = "TYT Test",
            date = LocalDate.now().toString(),
            type = ExamType.TYT,
            subjects = listOf(
                SubjectResult("Türkçe", 30, 5, 5, 30)
            )
        )

        repo.saveExam(exam)
        val all = repo.getAllExams().first()
        val saved = all.find { it.id == 42L }
        assert(saved != null)
        assert(saved!!.title == "TYT Test")
        assert(saved!!.type == ExamType.TYT)
        assert(saved!!.totalCorrect == 30)

        val branch = Exam(
            id = 43,
            title = "TYT Matematik Branş",
            date = LocalDate.now().toString(),
            type = ExamType.TYT,
            subjects = listOf(SubjectResult("Matematik", 28, 4, 8, 35)),
            isBranchExam = true
        )
        repo.saveExam(branch)
        val savedBranch = repo.getAllExams().first().first { it.id == 43L }
        assert(savedBranch.isBranchExam)
        assert(savedBranch.type == ExamType.TYT)
    }
    @Test
    fun branch_exam_flag_survives_database_reload() = runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = SqlExamRepository.getInstance(context)
        val branch = Exam(
            id = 44,
            title = "AYT Fizik Branş",
            date = LocalDate.now().toString(),
            type = ExamType.AYT,
            subjects = listOf(SubjectResult("Fizik", 10, 2, 2, 20)),
            isBranchExam = true
        )
        repo.saveExam(branch)
        val restored = repo.getAllExams().first().first { it.id == 44L }
        assert(restored.isBranchExam)
        assert(restored.subjects.single().subject == "Fizik")
    }

    @Test
    fun getAllExams_emits_again_when_a_new_exam_is_saved() = runBlocking {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = SqlExamRepository.getInstance(context)
        val emissions = Channel<List<Exam>>(Channel.UNLIMITED)
        val collector = launch {
            repo.getAllExams().collect { emissions.send(it) }
        }

        try {
            // The first emission confirms callbackFlow has registered its SQLDelight
            // query listener before the write happens. Without this barrier, flowOn(IO)
            // can attach the listener after saveExam and make the test race.
            withTimeout(5_000) { emissions.receive() }

            val exam = Exam(
                id = System.currentTimeMillis(),
                title = "Reactive update test",
                date = LocalDate.now().toString(),
                type = ExamType.TYT,
                subjects = listOf(SubjectResult("Türkçe", 35, 2, 3, 35))
            )

            repo.saveExam(exam)

            val updated = withTimeout(5_000) { emissions.receive() }
            val saved = updated.firstOrNull { it.id == exam.id }
            org.junit.Assert.assertNotNull("Saved exam should appear in the next query emission", saved)
            org.junit.Assert.assertEquals("Reactive update test", saved!!.title)
            org.junit.Assert.assertEquals(35, saved.totalCorrect)
        } finally {
            collector.cancel()
            emissions.close()
        }
    }

}
