package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ActionLogEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.UltronDatabase
import com.example.data.local.WorkflowEntity
import com.example.data.preferences.ElevenLabsModel
import com.example.data.preferences.GoogleVoiceModel
import com.example.data.preferences.ProcessingMode
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.preferences.VoiceEngineMode
import com.example.data.preferences.VoicePersona
import com.example.data.remote.ElevenLabsVoiceEngine
import com.example.data.remote.ElevenLabsVoiceInfo
import com.example.data.remote.GeminiCloudEngine
import com.example.data.remote.GoogleHumanVoiceEngine
import com.example.data.repository.DecryptedCodexEntry
import com.example.data.repository.UltronRepository
import com.example.domain.DeviceTelemetry
import com.example.domain.DeviceToolExecutor
import com.example.domain.OnDeviceAssistantEngine
import com.example.domain.PrivacyRedactor
import com.example.domain.QueryComplexityAnalyzer
import com.example.domain.RouteTarget
import com.example.domain.VoiceIoController
import com.example.ui.components.OrbVisualState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UltronUiState(
    val preferences: UserPreferences = UserPreferences(),
    val messages: List<ChatMessageEntity> = emptyList(),
    val codexEntries: List<DecryptedCodexEntry> = emptyList(),
    val workflows: List<WorkflowEntity> = emptyList(),
    val actionLogs: List<ActionLogEntity> = emptyList(),
    val telemetry: DeviceTelemetry = DeviceTelemetry(100, 31.0f, false, true, 0L, 1L),
    val orbState: OrbVisualState = OrbVisualState.IDLE,
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val isGenerating: Boolean = false,
    val isHardwareVaultActive: Boolean = false,
    val pendingImageUri: Uri? = null,
    val googleVoiceApiKeyMasked: String = "Not configured",
    val isGoogleVoiceKeyConfigured: Boolean = false,
    val isGoogleVoiceKeyPersistedEncrypted: Boolean = false,
    val elevenLabsApiKeyMasked: String = "Not configured",
    val isElevenLabsKeyConfigured: Boolean = false,
    val isElevenLabsKeyPersistedEncrypted: Boolean = false,
    val availableElevenVoices: List<ElevenLabsVoiceInfo> = ElevenLabsVoiceEngine.CURATED_VOICES,
    val isSyncingVoices: Boolean = false,
    val voiceStatusMessage: String? = null,
    val voiceErrorMessage: String? = null,
    val errorMessage: String? = null
)

class UltronViewModel(application: Application) : AndroidViewModel(application) {
    companion object {
        private const val TAG = "UltronViewModel"
    }

    private val db = UltronDatabase.getInstance(application)
    private val repository = UltronRepository(db)
    private val prefsRepo = UserPreferencesRepository(application)
    private val toolExecutor = DeviceToolExecutor(application)
    private val localEngine = OnDeviceAssistantEngine(toolExecutor)
    private val cloudEngine = GeminiCloudEngine()
    private val googleVoiceEngine = GoogleHumanVoiceEngine(application)
    private val elevenLabsEngine = ElevenLabsVoiceEngine(application)

    private var currentGoogleKey: String = ""
    private var currentElevenKey: String = ""

    private val voiceIo = VoiceIoController(
        context = application,
        googleVoiceEngine = googleVoiceEngine,
        elevenLabsEngine = elevenLabsEngine,
        onTranscript = { text -> sendPrompt(text) },
        onListeningChanged = { listening ->
            _uiState.update {
                it.copy(
                    isListening = listening,
                    orbState = computeOrbState(
                        isListening = listening,
                        isSpeaking = it.isSpeaking,
                        isGenerating = it.isGenerating,
                        hasError = it.errorMessage != null
                    )
                )
            }
        },
        onSpeakingChanged = { speaking ->
            _uiState.update {
                it.copy(
                    isSpeaking = speaking,
                    orbState = computeOrbState(
                        isListening = it.isListening,
                        isSpeaking = speaking,
                        isGenerating = it.isGenerating,
                        hasError = it.errorMessage != null
                    )
                )
            }
        },
        onVoiceError = { err ->
            _uiState.update { it.copy(voiceErrorMessage = err, voiceStatusMessage = null) }
        },
        onVoiceStatus = { status ->
            _uiState.update { it.copy(voiceStatusMessage = status) }
        }
    )

    private val _uiState = MutableStateFlow(
        UltronUiState(
            telemetry = toolExecutor.readTelemetry(),
            isHardwareVaultActive = repository.isHardwareVaultActive
        )
    )
    val uiState: StateFlow<UltronUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.seedDefaultsIfEmpty()
        }
        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                voiceIo.updateVoiceSettings(
                    engineMode = prefs.voiceEngineMode,
                    persona = prefs.voicePersona,
                    googleModel = prefs.googleVoiceModel,
                    googleCustomModel = prefs.googleCustomModelId,
                    googleVoiceName = prefs.googleVoiceName,
                    elevenModel = prefs.elevenLabsModel,
                    voiceOrAgentId = prefs.elevenLabsVoiceOrAgentId,
                    stability = prefs.voiceStability,
                    warmth = prefs.voiceWarmth,
                    style = prefs.voiceStyle,
                    speechRate = prefs.voiceSpeechRate
                )
                _uiState.update { it.copy(preferences = prefs) }
            }
        }
        viewModelScope.launch {
            combine(
                prefsRepo.googleVoiceApiKeyFlow,
                prefsRepo.isGoogleKeyPersistedEncryptedFlow
            ) { key, persisted -> key to persisted }.collect { (key, persisted) ->
                currentGoogleKey = key
                voiceIo.updateGoogleVoiceApiKey(key)
                _uiState.update {
                    it.copy(
                        googleVoiceApiKeyMasked = GoogleHumanVoiceEngine.maskApiKey(key),
                        isGoogleVoiceKeyConfigured = key.isNotBlank(),
                        isGoogleVoiceKeyPersistedEncrypted = persisted
                    )
                }
            }
        }
        viewModelScope.launch {
            combine(
                prefsRepo.elevenLabsApiKeyFlow,
                prefsRepo.isApiKeyPersistedEncryptedFlow
            ) { key, persisted -> key to persisted }.collect { (key, persisted) ->
                currentElevenKey = key
                voiceIo.updateElevenLabsApiKey(key)
                _uiState.update {
                    it.copy(
                        elevenLabsApiKeyMasked = ElevenLabsVoiceEngine.maskApiKey(key),
                        isElevenLabsKeyConfigured = key.isNotBlank(),
                        isElevenLabsKeyPersistedEncrypted = persisted
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.messagesFlow.collect { msgs ->
                _uiState.update { it.copy(messages = msgs) }
            }
        }
        viewModelScope.launch {
            repository.codexEntriesFlow.collect { entries ->
                _uiState.update { it.copy(codexEntries = entries) }
            }
        }
        viewModelScope.launch {
            repository.workflowsFlow.collect { workflows ->
                _uiState.update { it.copy(workflows = workflows) }
            }
        }
        viewModelScope.launch {
            repository.actionLogsFlow.collect { logs ->
                _uiState.update { it.copy(actionLogs = logs) }
            }
        }
    }

    private fun computeOrbState(
        isListening: Boolean,
        isSpeaking: Boolean,
        isGenerating: Boolean,
        hasError: Boolean
    ): OrbVisualState = when {
        isListening -> OrbVisualState.LISTENING
        isSpeaking -> OrbVisualState.SPEAKING
        isGenerating -> OrbVisualState.THINKING_CLOUD
        hasError -> OrbVisualState.ERROR
        else -> OrbVisualState.IDLE
    }

    fun attachImage(uri: Uri?) {
        _uiState.update { it.copy(pendingImageUri = uri) }
    }

    fun refreshTelemetry() {
        _uiState.update { it.copy(telemetry = toolExecutor.readTelemetry()) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null, orbState = OrbVisualState.IDLE) }
    }

    fun dismissVoiceMessages() {
        _uiState.update { it.copy(voiceStatusMessage = null, voiceErrorMessage = null) }
    }

    fun toggleListening() {
        if (_uiState.value.isListening) {
            voiceIo.stopListening()
        } else {
            _uiState.update { it.copy(voiceErrorMessage = null) }
            voiceIo.startListening()
        }
    }

    fun stopSpeaking() {
        voiceIo.stopSpeaking()
    }

    fun speakMessage(text: String) {
        _uiState.update { it.copy(voiceErrorMessage = null) }
        voiceIo.speak(text)
    }

    fun testHumanVoice() {
        val prefs = _uiState.value.preferences
        val sample = when (prefs.voicePersona) {
            VoicePersona.HINDI_FEMALE_ROMANTIC ->
                "Namaste, main Ultron hoon — bilkul asli human voice ke saath, aapke liye hamesha taiyaar."
            VoicePersona.ENGLISH_WARM_FEMALE ->
                "Hello, I am Ultron. Your natural human voice engine is ready whenever you need me."
            VoicePersona.CALM_COMPANION ->
                "Systems nominal. Ultron natural voice channel is active and ready."
        }
        _uiState.update { it.copy(voiceErrorMessage = null) }
        voiceIo.speak(sample)
    }

    fun sendPrompt(rawText: String) {
        val prompt = rawText.trim()
        val imageUri = _uiState.value.pendingImageUri
        if (prompt.isEmpty() && imageUri == null) return
        if (_uiState.value.isGenerating) return

        val effectivePrompt = prompt.ifEmpty { "Analyze this image." }
        _uiState.update {
            it.copy(
                pendingImageUri = null,
                errorMessage = null,
                voiceErrorMessage = null,
                isGenerating = true
            )
        }

        viewModelScope.launch {
            val startMs = System.currentTimeMillis()
            val prefs = _uiState.value.preferences
            val telemetry = toolExecutor.readTelemetry()
            _uiState.update { it.copy(telemetry = telemetry) }

            val redaction = PrivacyRedactor.redactForCloud(
                input = effectivePrompt,
                redactSecrets = prefs.redactSecrets,
                strictPii = prefs.strictPiiRedaction,
                creatorName = prefs.creatorName
            )

            repository.insertMessage(
                ChatMessageEntity(
                    role = "user",
                    content = effectivePrompt,
                    engineLabel = "YOU",
                    redactedCount = redaction.redactedCount,
                    imageUri = imageUri?.toString()
                )
            )

            val decision = QueryComplexityAnalyzer.analyze(
                prompt = effectivePrompt,
                hasImageAttachment = imageUri != null,
                isOnline = telemetry.isOnline,
                batteryTempCelsius = telemetry.batteryTempCelsius,
                batteryPercent = telemetry.batteryPercent,
                thermalGuardEnabled = prefs.thermalGuardEnabled,
                thermalLimitCelsius = prefs.thermalLimitCelsius,
                mode = prefs.processingMode
            )

            val codexMatches = repository.searchCodex(effectivePrompt, limit = 4)

            if (decision.target != RouteTarget.CLOUD_GEMINI) {
                _uiState.update { it.copy(orbState = OrbVisualState.THINKING_LOCAL) }
                val localReply = localEngine.respond(
                    prompt = effectivePrompt,
                    codexMatches = codexMatches,
                    telemetry = telemetry,
                    creatorName = prefs.creatorName,
                    persona = prefs.voicePersona
                )
                localReply.codexNoteToSave?.let { (title, note) ->
                    repository.addCodexEntry(title, note, "Memory", "voice,quick", importance = 4)
                }
                val latency = System.currentTimeMillis() - startMs
                repository.insertMessage(
                    ChatMessageEntity(
                        role = "assistant",
                        content = localReply.text,
                        engineLabel = localReply.engineLabel,
                        latencyMs = latency,
                        complexityScore = decision.complexityScore,
                        pendingToolId = localReply.pendingTool?.toolId,
                        pendingToolTitle = localReply.pendingTool?.title,
                        pendingToolPayload = localReply.pendingTool?.payload,
                        toolStatus = if (localReply.pendingTool != null) "PENDING" else null
                    )
                )
                repository.logAction(
                    toolName = localReply.engineLabel,
                    summary = effectivePrompt.take(80),
                    engineSource = "ON-DEVICE",
                    status = "OK"
                )
                _uiState.update { it.copy(isGenerating = false, orbState = OrbVisualState.IDLE) }
                if (prefs.voiceOutputEnabled) {
                    voiceIo.speak(localReply.text)
                }
                return@launch
            }

            _uiState.update { it.copy(orbState = OrbVisualState.THINKING_CLOUD) }
            val placeholderId = repository.insertMessage(
                ChatMessageEntity(
                    role = "assistant",
                    content = "…",
                    engineLabel = "GEMINI CLOUD",
                    complexityScore = decision.complexityScore
                )
            )

            try {
                val bitmap = imageUri?.let { loadScaledBitmap(it) }
                val codexContext = codexMatches.joinToString("\n") { (entry, _) ->
                    "- ${entry.title} (${entry.category}): ${entry.content}"
                }
                val historyPairs = _uiState.value.messages
                    .filter { it.role == "user" || (it.role == "assistant" && it.content != "…") }
                    .takeLast(8)
                    .map { it.role to it.content }

                val streamResult = cloudEngine.streamReply(
                    prompt = redaction.sanitizedText,
                    codexContext = codexContext,
                    history = historyPairs,
                    imageBitmap = bitmap,
                    persona = prefs.voicePersona,
                    onPartialText = { partial ->
                        val restored = PrivacyRedactor.restoreCreatorIdentity(partial, prefs.creatorName)
                        viewModelScope.launch {
                            repository.updateMessage(
                                id = placeholderId,
                                content = restored,
                                engineLabel = "STREAMING…",
                                latencyMs = System.currentTimeMillis() - startMs,
                                complexityScore = decision.complexityScore
                            )
                        }
                    }
                )

                val finalReply = PrivacyRedactor.restoreCreatorIdentity(streamResult.fullText, prefs.creatorName)
                val latency = System.currentTimeMillis() - startMs
                val badge = if (streamResult.usedFallback) "GEMINI LITE" else "GEMINI 4"
                repository.updateMessage(
                    id = placeholderId,
                    content = finalReply,
                    engineLabel = badge,
                    latencyMs = latency,
                    complexityScore = decision.complexityScore
                )
                repository.logAction(
                    toolName = "Cloud Reasoning",
                    summary = "${streamResult.modelUsed} · ${effectivePrompt.take(64)}",
                    engineSource = "CLOUD",
                    status = "OK"
                )
                _uiState.update { it.copy(isGenerating = false, orbState = OrbVisualState.IDLE) }
                if (prefs.voiceOutputEnabled) {
                    voiceIo.speak(finalReply)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cloud reasoning failed", e)
                val errText = e.localizedMessage ?: "Cloud request failed. Check network or App Check."
                repository.updateMessage(
                    id = placeholderId,
                    content = "Could not reach Gemini Cloud: $errText",
                    engineLabel = "CLOUD ERROR",
                    latencyMs = System.currentTimeMillis() - startMs,
                    complexityScore = decision.complexityScore
                )
                repository.logAction("Cloud Reasoning", errText.take(80), "CLOUD", "ERROR")
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        errorMessage = errText,
                        orbState = OrbVisualState.ERROR
                    )
                }
            }
        }
    }

    fun approveTool(message: ChatMessageEntity) {
        val toolId = message.pendingToolId ?: return
        val payload = message.pendingToolPayload.orEmpty()
        viewModelScope.launch {
            _uiState.update { it.copy(orbState = OrbVisualState.EXECUTING_TOOL) }
            val result = toolExecutor.executePending(toolId, payload)
            repository.updateToolStatus(message.id, if (result.success) "APPROVED" else "FAILED")
            repository.logAction(
                toolName = result.toolName,
                summary = result.message,
                engineSource = "DEVICE TOOL",
                status = if (result.success) "OK" else "FAILED"
            )
            _uiState.update { it.copy(orbState = OrbVisualState.IDLE) }
            if (_uiState.value.preferences.voiceOutputEnabled) {
                voiceIo.speak(result.message)
            }
        }
    }

    fun declineTool(message: ChatMessageEntity) {
        viewModelScope.launch {
            repository.updateToolStatus(message.id, "DECLINED")
            repository.logAction(
                toolName = message.pendingToolTitle ?: "Tool",
                summary = "Declined by operator",
                engineSource = "USER",
                status = "CANCELLED"
            )
        }
    }

    fun runDirectTool(action: String) {
        viewModelScope.launch {
            val result = when (action) {
                "flashlight_on" -> toolExecutor.toggleFlashlight(true)
                "flashlight_off" -> toolExecutor.toggleFlashlight(false)
                "volume_up" -> toolExecutor.adjustVolume("up")
                "volume_down" -> toolExecutor.adjustVolume("down")
                "volume_mute" -> toolExecutor.adjustVolume("mute")
                "alarm_730" -> toolExecutor.setAlarm(7, 30)
                else -> return@launch
            }
            refreshTelemetry()
            repository.logAction(result.toolName, result.message, "DIRECT TOOL", if (result.success) "OK" else "FAILED")
            _uiState.update { it.copy(voiceStatusMessage = result.message) }
        }
    }

    fun runWorkflow(workflow: WorkflowEntity) {
        viewModelScope.launch {
            repository.markWorkflowExecuted(workflow.id)
            sendPrompt(workflow.promptTemplate)
        }
    }

    fun addWorkflow(name: String, description: String, promptTemplate: String, isOffline: Boolean) {
        if (name.isBlank() || promptTemplate.isBlank()) return
        viewModelScope.launch {
            repository.addWorkflow(name, description, promptTemplate, isOffline)
        }
    }

    fun deleteWorkflow(id: Long) {
        viewModelScope.launch { repository.deleteWorkflow(id) }
    }

    fun addCodexEntry(title: String, content: String, category: String, tags: String, importance: Int) {
        if (title.isBlank() || content.isBlank()) return
        viewModelScope.launch {
            repository.addCodexEntry(title, content, category, tags, importance)
        }
    }

    fun deleteCodexEntry(id: Long) {
        viewModelScope.launch { repository.deleteCodexEntry(id) }
    }

    fun clearConversation() {
        viewModelScope.launch { repository.clearConversation() }
    }

    fun clearLogs() {
        viewModelScope.launch { repository.clearLogs() }
    }

    // --- Voice & Preferences Actions ---
    fun setCreatorName(name: String) = viewModelScope.launch { prefsRepo.setCreatorName(name) }
    fun setProcessingMode(mode: ProcessingMode) = viewModelScope.launch { prefsRepo.setProcessingMode(mode) }
    fun setRedactSecrets(enabled: Boolean) = viewModelScope.launch { prefsRepo.setRedactSecrets(enabled) }
    fun setStrictPii(enabled: Boolean) = viewModelScope.launch { prefsRepo.setStrictPiiRedaction(enabled) }
    fun setThermalGuard(enabled: Boolean) = viewModelScope.launch { prefsRepo.setThermalGuardEnabled(enabled) }
    fun setThermalLimit(limit: Float) = viewModelScope.launch { prefsRepo.setThermalLimitCelsius(limit) }
    fun setVoiceOutputEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setVoiceOutputEnabled(enabled) }
    fun setVoiceEngineMode(mode: VoiceEngineMode) = viewModelScope.launch { prefsRepo.setVoiceEngineMode(mode) }
    fun setVoicePersona(persona: VoicePersona) = viewModelScope.launch { prefsRepo.setVoicePersona(persona) }
    fun setGoogleVoiceModel(model: GoogleVoiceModel) = viewModelScope.launch { prefsRepo.setGoogleVoiceModel(model) }
    fun setGoogleCustomModelId(modelId: String) = viewModelScope.launch { prefsRepo.setGoogleCustomModelId(modelId) }
    fun setGoogleVoiceName(name: String) = viewModelScope.launch { prefsRepo.setGoogleVoiceName(name) }
    fun setElevenLabsModel(model: ElevenLabsModel) = viewModelScope.launch { prefsRepo.setElevenLabsModel(model) }
    fun setElevenLabsVoiceOrAgentId(id: String) = viewModelScope.launch { prefsRepo.setElevenLabsVoiceOrAgentId(id) }
    fun setVoiceStability(value: Float) = viewModelScope.launch { prefsRepo.setVoiceStability(value) }
    fun setVoiceWarmth(value: Float) = viewModelScope.launch { prefsRepo.setVoiceWarmth(value) }
    fun setVoiceStyle(value: Float) = viewModelScope.launch { prefsRepo.setVoiceStyle(value) }
    fun setVoiceSpeechRate(value: Float) = viewModelScope.launch { prefsRepo.setVoiceSpeechRate(value) }

    fun saveGoogleVoiceApiKey(rawKey: String) {
        viewModelScope.launch {
            val encrypted = prefsRepo.saveGoogleVoiceApiKey(rawKey)
            val status = if (rawKey.isBlank()) {
                "Google Voice API key removed."
            } else if (encrypted) {
                "Google Voice API key encrypted & saved on device."
            } else {
                "Google Voice API key stored in RAM for this session (Keystore unavailable)."
            }
            _uiState.update { it.copy(voiceStatusMessage = status, voiceErrorMessage = null) }
        }
    }

    fun clearGoogleVoiceApiKey() {
        viewModelScope.launch {
            prefsRepo.clearGoogleVoiceApiKey()
            _uiState.update { it.copy(voiceStatusMessage = "Google Voice API key removed.", voiceErrorMessage = null) }
        }
    }

    fun saveElevenLabsApiKey(rawKey: String) {
        viewModelScope.launch {
            val encrypted = prefsRepo.saveElevenLabsApiKey(rawKey)
            val status = if (rawKey.isBlank()) {
                "ElevenLabs API key removed."
            } else if (encrypted) {
                "ElevenLabs API key encrypted & saved on device."
            } else {
                "ElevenLabs API key stored in RAM for this session (Keystore unavailable)."
            }
            _uiState.update { it.copy(voiceStatusMessage = status, voiceErrorMessage = null) }
        }
    }

    fun clearElevenLabsApiKey() {
        viewModelScope.launch {
            prefsRepo.clearElevenLabsApiKey()
            _uiState.update { it.copy(voiceStatusMessage = "ElevenLabs API key removed.", voiceErrorMessage = null) }
        }
    }

    fun syncElevenLabsVoices() {
        val key = currentElevenKey
        if (key.isBlank()) {
            _uiState.update { it.copy(voiceErrorMessage = "Save your ElevenLabs API key first to sync voices.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingVoices = true, voiceErrorMessage = null) }
            val result = elevenLabsEngine.fetchAccountVoices(key)
            result.onSuccess { voices ->
                _uiState.update {
                    it.copy(
                        isSyncingVoices = false,
                        availableElevenVoices = if (voices.isNotEmpty()) voices else ElevenLabsVoiceEngine.CURATED_VOICES,
                        voiceStatusMessage = "Synced ${voices.size} voices from your ElevenLabs account."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSyncingVoices = false,
                        voiceErrorMessage = err.message ?: "Failed to sync ElevenLabs voices."
                    )
                }
            }
        }
    }

    private suspend fun loadScaledBitmap(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = getApplication<Application>().contentResolver
            resolver.openInputStream(uri)?.use { stream ->
                val raw = BitmapFactory.decodeStream(stream) ?: return@withContext null
                val maxSide = 1280
                if (raw.width <= maxSide && raw.height <= maxSide) return@withContext raw
                val scale = maxSide.toFloat() / maxOf(raw.width, raw.height).toFloat()
                Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            }
        }.getOrNull()
    }

    override fun onCleared() {
        voiceIo.release()
        super.onCleared()
    }
}
