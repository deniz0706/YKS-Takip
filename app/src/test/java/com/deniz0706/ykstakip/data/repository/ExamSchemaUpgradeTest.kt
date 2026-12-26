package com.deniz0706.ykstakip.data.repository

import com.deniz0706.ykstakip.data.local.YksDatabase
import com.squareup.sqldelight.sqlite.driver.JdbcSqliteDriver
import org.junit.Assert.assertEquals
import org.junit.Test

class ExamSchemaUpgradeTest {
    @Test
    fun upgradePreservesExistingResultsAndSupportsEmptyTopicLists() {
        for (version in 1..2) {
            val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
            try {
                val branch = if (version == 2) ", is_branch_exam INTEGER NOT NULL DEFAULT 0" else ""
                driver.execute(null, """
                    CREATE TABLE exams (
                        id INTEGER NOT NULL PRIMARY KEY, title TEXT NOT NULL, date TEXT NOT NULL,
                        type TEXT NOT NULL, ayt_field TEXT, notes TEXT, publisher TEXT $branch
                    )
                """.trimIndent(), 0)
                driver.execute(null, """
                    CREATE TABLE exam_subjects (
                        id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT, exam_id INTEGER NOT NULL,
                        subject TEXT NOT NULL, correct INTEGER NOT NULL, wrong INTEGER NOT NULL,
                        blank INTEGER NOT NULL, time_minutes INTEGER NOT NULL,
                        FOREIGN KEY (exam_id) REFERENCES exams(id) ON DELETE CASCADE
                    )
                """.trimIndent(), 0)
                driver.execute(null, "INSERT INTO exams (id,title,date,type) VALUES (8,'Eski','2025-05-05','TYT')", 0)
                if (version == 2) driver.execute(null, "UPDATE exams SET is_branch_exam=1", 0)
                driver.execute(null, "INSERT INTO exam_subjects VALUES (1,8,'Fizik',6,0,1,12)", 0)

                YksDatabase.Schema.migrate(driver, version, 3)
                val queries = YksDatabase(driver).examQueriesQueries
                assertEquals((version - 1).toLong(), queries.selectExamById(8).executeAsOne().is_branch_exam)
                val row = queries.selectSubjectsForExam(8).executeAsOne()
                assertEquals("Fizik", row.subject)
                assertEquals(6L, row.correct)
                assertEquals(12L, row.time_minutes)
                assertEquals("[]", row.weak_topics)
            } finally {
                driver.close()
            }
        }
    }
}
