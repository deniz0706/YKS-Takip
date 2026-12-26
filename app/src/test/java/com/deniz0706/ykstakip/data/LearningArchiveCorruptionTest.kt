package com.deniz0706.ykstakip.data

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertThrows
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class LearningArchiveCorruptionTest {

    private lateinit var context: Context
    private lateinit var prefs: android.content.SharedPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = context.getSharedPreferences("yks_learning_journal", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        // Reset the process-wide repository guards against a valid empty store.
        val repository = LearningRepository.getInstance(context)
        repository.outcomes()
        repository.questions()
    }

    private fun verifyRefusal() {
        val destination = java.io.File.createTempFile("existing", ".zip", context.cacheDir)
        try {
            destination.writeText("original")
            val before = prefs.all.toMap()
            assertThrows(LearningArchiveManager.UnreadableLearningArchive::class.java) {
                LearningArchiveManager(context).exportTo(Uri.fromFile(destination))
            }
            assertEquals("original", destination.readText())
            assertEquals(before, prefs.all.toMap())
        } finally {
            destination.delete()
        }
    }

    @Test fun corruptOutcomesRefuseArchiveExport() {
        prefs.edit().putString("outcomes", """[{"id":""").commit()

        verifyRefusal()
    }

    @Test fun corruptQuestionsRefuseArchiveExport() {
        prefs.edit()
            .putString("outcomes", "[]")
            .putString("questions", """[{"id":""")
            .commit()

        verifyRefusal()
    }
}
