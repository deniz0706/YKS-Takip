package com.deniz0706.ykstakip.data

import android.content.Context
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AiMemoryBackupManagerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("ai_coach_long_term_memory", Context.MODE_PRIVATE).edit().clear().apply()
    }

    @Test fun exportsOnlyConsentedMemories() {
        val prefs = context.getSharedPreferences("ai_coach_long_term_memory", Context.MODE_PRIVATE)
        val array = """[
            {"id":"m1","category":"Hedef","content":"Matematiğe odaklan","createdAt":1000,"updatedAt":2000,"source":"user_explicit"},
            {"id":"m2","category":"Not","content":"Otomatik yakalanan","createdAt":3000,"updatedAt":4000,"source":"auto_capture"},
            {"id":"m3","category":"İsim","content":"Benim adım Deniz","createdAt":5000,"updatedAt":6000,"source":"explicit_self_description"}
        ]"""
        prefs.edit().putString("memories_v1", array).apply()

        // Export: only user_explicit memory should appear
        val exportedJson = AiMemoryBackupManager.exportJson(context)

        // Clear store, then import exported data to verify round-trip
        prefs.edit().putString("memories_v1", "[]").apply()
        val parsed = AiMemoryBackupManager.importJson(context, exportedJson)

        assertEquals(1, parsed.memories.size)
        assertEquals("m1", parsed.memories[0].id)
        assertEquals("Hedef", parsed.memories[0].category)
        assertEquals("Matematiğe odaklan", parsed.memories[0].content)
    }

    @Test fun emptyMemoryStoreExportsAsEmpty() {
        val json = AiMemoryBackupManager.exportJson(context)
        val parsed = AiMemoryBackupManager.importJson(context, json)
        assertTrue(parsed.memories.isEmpty())
    }

    @Test fun importAddsNewMemoriesAndSkipsDuplicates() {
        val json = """{"schema":"yks_takip_ai_memory_backup","version":1,"memories":[
            {"id":"n1","category":"Hedef","content":"YKS'ye hazırlan","createdAt":1000,"updatedAt":2000,"source":"restored"},
            {"id":"n2","category":"Kaynak","content":"Deneme kağıdı çöz","createdAt":3000,"updatedAt":4000,"source":"restored"}
        ]}"""
        val parsed = AiMemoryBackupManager.importJson(context, json)
        assertEquals(2, parsed.memories.size)

        // Re-importing same data should add nothing new
        val parsed2 = AiMemoryBackupManager.importJson(context, json)
        assertEquals(0, parsed2.memories.size)
    }

    @Test fun exportRefusesToHideCorruptExistingMemoryData() {
        val prefs = context.getSharedPreferences("ai_coach_long_term_memory", Context.MODE_PRIVATE)
        val original = """[{"id":"broken","content":17}]"""
        prefs.edit().putString("memories_v1", original).commit()

        assertThrows(IllegalStateException::class.java) {
            AiMemoryBackupManager.exportJson(context)
        }
        assertEquals(original, prefs.getString("memories_v1", null))
    }

    @Test fun importDoesNotReplaceCorruptExistingMemoryStore() {
        val prefs = context.getSharedPreferences("ai_coach_long_term_memory", Context.MODE_PRIVATE)
        val original = "{corrupt-local-memory"
        prefs.edit().putString("memories_v1", original).commit()
        val backup = """{"schema":"yks_takip_ai_memory_backup","version":1,"memories":[
            {"id":"new-memory","category":"Hedef","content":"YKS","createdAt":1000,"updatedAt":2000}
        ]}"""

        assertThrows(IllegalStateException::class.java) {
            AiMemoryBackupManager.importJson(context, backup)
        }
        assertEquals(original, prefs.getString("memories_v1", null))
    }

    @Test fun malformedMemoryRowBlocksNormalWritesWithoutDroppingRow() {
        val prefs = context.getSharedPreferences("ai_coach_long_term_memory", Context.MODE_PRIVATE)
        val original = """[{"id":"broken","category":"Not","content":17}]"""
        prefs.edit().putString("memories_v1", original).commit()
        val repository = AiMemoryRepository(context)

        assertTrue(repository.all().isEmpty())
        assertThrows(IllegalStateException::class.java) {
            repository.remember("Bu kayıt eklenmemeli")
        }
        assertEquals(original, prefs.getString("memories_v1", null))
    }

    @Test fun legacyMemoryWithoutIdKeepsItsContentAndReceivesAnId() {
        val prefs = context.getSharedPreferences("ai_coach_long_term_memory", Context.MODE_PRIVATE)
        prefs.edit().putString("memories_v1", """[{"content":"Eski biçimde kaydedilmiş not"}]""").commit()

        val memory = AiMemoryRepository(context).all().single()

        assertTrue(memory.id.isNotBlank())
        assertEquals("Eski biçimde kaydedilmiş not", memory.content)
    }

    @Test fun missingSchemaIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            AiMemoryBackupManager.importJson(context, """{"version":1,"memories":[]}""")
        }
    }

    @Test fun unknownVersionIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            AiMemoryBackupManager.importJson(context,
                """{"schema":"yks_takip_ai_memory_backup","version":99,"memories":[]}""")
        }
    }

    @Test fun readingDoesNotEraseLegacyFactsOrSendThemInPrompts() {
        val prefs = context.getSharedPreferences("ai_coach_long_term_memory", Context.MODE_PRIVATE)
        val raw = """[{"content":"eski","source":"explicit_self_description"}]"""
        prefs.edit().putString("memories_v1", raw).commit()
        val repo = AiMemoryRepository(context)
        val old = repo.all()
        assertEquals("", repo.promptSnapshot())
        assertEquals(raw, prefs.getString("memories_v1", null))
        AiMemoryRepository(context).remember("yeni kayıt")
        repo.removeReviewed(old)
        assertEquals("yeni kayıt", repo.all().single().content)
        repo.removeReviewed(repo.all())
        assertTrue(repo.promptSnapshot().isEmpty())
    }

    @Test fun streamingPublishesDeltasBeforeDoneAndRejectsTruncation() = kotlinx.coroutines.runBlocking {
        val service = NvidiaAiService(context)
        fun event(value: String) = """data: {"choices":[{"delta":{"content":"$value"}}]}""" + "\n"
        val events = event("Mer") + event("haba")
        val partial = mutableListOf<String>()
        val response = service.readEvents((events + "data: [DONE]\n").reader().buffered()) { partial.add(it) }
        assertEquals(listOf("Mer", "Merhaba"), partial)
        assertEquals("Merhaba", response.first)
        val failure = runCatching { service.readEvents(events.reader().buffered()) {} }.exceptionOrNull()
        assertTrue(failure is java.io.IOException)
    }

    @Test fun streamDoesNotCommitMalformedOrEmptyResponses() = kotlinx.coroutines.runBlocking {
        val service = NvidiaAiService(context)
        val prefix = """data: {"choices":[{"delta":{"content":"ilk"}}]}""" + "\n"
        for (data in listOf("", prefix + "data: {invalid", prefix + """data: {"error":{}}""")) {
            val reader = (data + "\ndata: [DONE]\n").reader().buffered()
            val failure = runCatching { service.readEvents(reader) {} }.exceptionOrNull()
            assertTrue(failure is java.io.IOException)
        }
    }

    @Test fun cancellingAfterFirstDeltaStopsTheStream() = kotlinx.coroutines.runBlocking {
        val service = NvidiaAiService(context)
        val event = """data: {"choices":[{"delta":{"content":"a"}}]}""" + "\n"
        val deltas = mutableListOf<String>()
        val job = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
            service.readEvents((event + event + "data: [DONE]\n").reader().buffered()) {
                deltas.add(it)
                kotlinx.coroutines.awaitCancellation()
            }
        }
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertEquals(listOf("a"), deltas)
    }

    @Test fun chatHistoryOnlyIncludesCompleteBoundedTurns() {
        fun message(role: String, text: String) =
            com.deniz0706.ykstakip.viewmodel.AiCoachUiState.CoachMessage(role = role, content = text)
        val history = (1..6).flatMap { listOf(message("user", "$it"), message("assistant", "yanıt")) }
        val recent = com.deniz0706.ykstakip.viewmodel.recentTurns(history)
        assertEquals(8, recent.size)
        assertEquals("3", recent.first().content)
        assertTrue(com.deniz0706.ykstakip.viewmodel.recentTurns(
            listOf(message("user", "soru"), message("assistant", "x".repeat(8000)))
        ).isEmpty())
    }

    @Test fun removingTheLocalCredentialLeavesMemoryAndSettingsUntouched() {
        val prefs = context.getSharedPreferences("ai_secret_store", Context.MODE_PRIVATE)
        prefs.edit().putString("provider_api_key", "unreadable-test-fixture").commit()
        val memory = AiMemoryRepository(context)
        memory.remember("Sözel hedefim")
        AppSettings.setObp(context, 90f)
        AiSecretStore.saveApiKey(context, "")
        assertNull(AiSecretStore.readApiKey(context))
        assertEquals("Sözel hedefim", memory.all().single().content)
        assertEquals(90f, AppSettings.getObp(context)!!, 0.001f)
    }
}
