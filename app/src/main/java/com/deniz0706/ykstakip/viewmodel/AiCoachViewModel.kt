package com.deniz0706.ykstakip.viewmodel

import android.app.Application
import android.net.Uri
import com.deniz0706.ykstakip.data.AiImageEncoder
import com.deniz0706.ykstakip.data.AppSettings
import com.deniz0706.ykstakip.util.AiVisionCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.deniz0706.ykstakip.data.AiContextBuilder
import com.deniz0706.ykstakip.data.AiMemoryRepository
import com.deniz0706.ykstakip.data.NvidiaAiService
import com.deniz0706.ykstakip.data.AiSecretStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext

/** Ui state for the AI Coach screen. */
data class AiCoachUiState(
    val messages: List<CoachMessage> = emptyList(),
    val attachment: Uri? = null,
    val draft: String = "",
    val memories: List<AiMemoryRepository.Memory> = emptyList(),
    val isSending: Boolean = false,
    val hasApiKey: Boolean = false,
    val error: String? = null,
    val isStreaming: Boolean = false
) {
    /** A single coach conversation message. */
    data class CoachMessage(
        val id: String = java.util.UUID.randomUUID().toString(),
        val role: String, // "user" | "assistant" | "system"
        val content: String,
        val timestamp: Long = System.currentTimeMillis(),
        val isError: Boolean = false,
        val isStreaming: Boolean = false
    )
}

/** ViewModel for the AI Coach screen. Handles draft, send lifecycle, streaming, errors, history. */
class AiCoachViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val aiService = NvidiaAiService(context)
    private val memoryRepository = AiMemoryRepository(context)

    private val _uiState = MutableStateFlow(AiCoachUiState())
    val uiState: StateFlow<AiCoachUiState> = _uiState.asStateFlow()

    private var request: Job? = null

    fun refreshKey() {
        _uiState.value = uiState.value.copy(hasApiKey = AiSecretStore.hasApiKey(context))
    }

    val supportsImages get() = AiVisionCapabilities.supportsImages(AppSettings.getAiModel(context))

    fun selectImage(uri: Uri?) {
        if (!uiState.value.isSending && (uri == null || supportsImages)) {
            _uiState.value = uiState.value.copy(attachment = uri, error = null)
        }
    }

    fun onDraftChange(text: String) {
        _uiState.value = uiState.value.copy(draft = text, error = null)
    }

    fun cancel() = request?.cancel()

    fun clearError() {
        _uiState.value = uiState.value.copy(error = null)
    }

    fun loadMemories() = editMemory {}
    fun saveMemory(text: String) = editMemory { memoryRepository.remember(text) }
    fun deleteMemories(reviewed: List<AiMemoryRepository.Memory>) =
        editMemory { memoryRepository.removeReviewed(reviewed) }

    private fun editMemory(edit: () -> Unit) {
        viewModelScope.launch {
            try {
                val items = withContext(Dispatchers.IO) {
                    edit()
                    memoryRepository.all().also { check(!memoryRepository.hasUnreadableLegacyData()) }
                }
                _uiState.value = uiState.value.copy(memories = items, error = null)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.value = uiState.value.copy(error = "Hafıza işlemi tamamlanamadı. Kayıtları yeniden kontrol edin.")
            }
        }
    }

    /** Called only from the per-request confirmation. Consent is never persisted. */
    fun sendConfirmed(study: Boolean, memory: Boolean, history: Boolean) {
        val before = uiState.value
        val draft = before.draft.trim()
        if (draft.isEmpty() || before.isSending || !before.hasApiKey) return
        if (before.attachment != null && !supportsImages) {
            _uiState.value = before.copy(error = "Seçili model görsel desteklemiyor. Görseli kaldırın veya modeli değiştirin.")
            return
        }
        if (draft.length > 4000) {
            _uiState.value = before.copy(error = "Mesaj en fazla 4000 karakter olabilir.")
            return
        }
        val pending = before.messages + AiCoachUiState.CoachMessage(role = "user", content = draft)
        val reply = AiCoachUiState.CoachMessage(role = "assistant", content = "", isStreaming = true)
        _uiState.value = before.copy(messages = pending + reply, draft = "", isSending = true, isStreaming = true, error = null)
        fun restore(error: String?) {
            _uiState.value = uiState.value.copy(messages = before.messages, draft = draft,
                isSending = false, isStreaming = false, error = error)
        }
        request = viewModelScope.launch {
            try {
                val system = withContext(Dispatchers.IO) {
                    listOfNotNull(
                        "Türkçe yanıt veren bir YKS çalışma koçusun.",
                        if (study) AiContextBuilder.build(context) else null,
                        if (memory) memoryRepository.promptSnapshot() else null
                    ).joinToString("\n")
                }
                val image = before.attachment?.let { uri ->
                    withContext(Dispatchers.IO) { AiImageEncoder.encodeJpegDataUrl(context, uri) }
                }
                val messages = listOf(NvidiaAiService.Message("system", system)) +
                    (if (history) recentTurns(before.messages) else emptyList()) +
                    NvidiaAiService.Message("user", draft, listOfNotNull(image))
                val response = aiService.chat(messages) { partial ->
                    withContext(Dispatchers.Main.immediate) {
                        _uiState.value = uiState.value.copy(messages = pending + reply.copy(content = partial))
                    }
                }
                _uiState.value = uiState.value.copy(
                    messages = pending + reply.copy(content = response, isStreaming = false), attachment = null,
                    isSending = false, isStreaming = false
                )
            } catch (cancelled: CancellationException) {
                restore(null)
                throw cancelled
            } catch (_: java.io.FileNotFoundException) {
                restore("Görsele erişilemiyor. Lütfen yeniden seçin.")
            } catch (_: Exception) {
                restore("Yanıt alınamadı. Bağlantıyı ve anahtarınızı kontrol edip tekrar gönderin.")
            }
        }
    }
}

/** Up to four complete turns. Never forward an isolated answer or a partial stream. */
internal fun recentTurns(messages: List<AiCoachUiState.CoachMessage>): List<NvidiaAiService.Message> {
    var remaining = 8000
    val result = mutableListOf<NvidiaAiService.Message>()
    for (pair in messages.takeLast(8).chunked(2).asReversed()) {
        if (pair.size != 2 || pair[0].role != "user" || pair[1].role != "assistant" ||
            pair.any { it.isError || it.isStreaming }) break
        remaining -= pair.sumOf { it.content.length }
        if (remaining < 0) break
        result.addAll(0, pair.map { NvidiaAiService.Message(it.role, it.content) })
    }
    return result
}
