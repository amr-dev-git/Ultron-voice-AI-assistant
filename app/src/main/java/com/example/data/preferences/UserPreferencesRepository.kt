package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.local.LocalCryptoVault
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

private val Context.ultronDataStore: DataStore<Preferences> by preferencesDataStore(name = "ultron_prefs")

enum class ProcessingMode(val label: String, val description: String) {
    HYBRID("Hybrid", "Local tools & Codex first; cloud Gemini for complex prompts"),
    LOCAL_STRICT("Local Only", "Strict offline mode — never sends prompts to cloud"),
    CLOUD_PRIORITY("Cloud First", "Prefers Gemini Cloud with local privacy redaction")
}

/**
 * Strictly human neural voice engines — robotic Android device TextToSpeech has been removed.
 */
enum class VoiceEngineMode(val label: String, val description: String) {
    GOOGLE_HUMAN_VOICE(
        "Google Voice AI",
        "Google Assistant-style human voice using your own Gemini API key & TTS model"
    ),
    ELEVENLABS_BYOK(
        "ElevenLabs AI",
        "Ultra-natural expressive human voice using your own ElevenLabs API key & Voice/Agent ID"
    )
}

enum class GoogleVoiceModel(val id: String, val label: String, val note: String) {
    GEMINI_38_FLASH_TTS("gemini-3.8-flash-tts", "Gemini 3.8 Flash TTS", "Natural Google Assistant studio voice"),
    GEMINI_38_FLASH_LITE_TTS("gemini-3.8-flash-lite-tts", "Gemini 3.8 Lite TTS", "Ultra-low latency human reply"),
    GEMINI_31_FLASH_TTS("gemini-3.1-flash-tts-preview", "Gemini 3.1 Flash TTS", "Expressive soulful Hindi/English"),
    GEMINI_25_FLASH_TTS("gemini-2.5-flash-preview-tts", "Gemini 2.5 Flash TTS", "Legacy preview TTS compatibility")
}

enum class ElevenLabsModel(val id: String, val label: String, val note: String) {
    MULTILINGUAL_V2("eleven_multilingual_v2", "Multilingual v2", "Warmest Hindi & soulful intonation"),
    FLASH_V2_5("eleven_flash_v2_5", "Flash v2.5", "Ultra-low latency bilingual Hindi/English"),
    TURBO_V2_5("eleven_turbo_v2_5", "Turbo v2.5", "Balanced expressiveness & speed")
}

enum class VoicePersona(
    val label: String,
    val subtitle: String,
    val languageTag: String,
    val defaultGoogleVoiceName: String,
    val defaultElevenVoiceId: String,
    val styleHint: String
) {
    HINDI_FEMALE_ROMANTIC(
        label = "Hindi Soulful",
        subtitle = "Warm, poetic, affectionate Hindi companion (Hinglish & Devanagari)",
        languageTag = "hi-IN",
        defaultGoogleVoiceName = "Aoede",
        defaultElevenVoiceId = "cgSgspJ2msm6clMCkdW9",
        styleHint = "Speak like a warm, deeply caring, soulful Hindi female companion with gentle romantic warmth and graceful Hindustani/Hinglish phrasing. Keep replies intimate, respectful, articulate, and naturally conversational — never robotic."
    ),
    ENGLISH_WARM_FEMALE(
        label = "Warm English",
        subtitle = "Soft, empathetic, articulate human tone",
        languageTag = "en-US",
        defaultGoogleVoiceName = "Kore",
        defaultElevenVoiceId = "EXAVITQu4vr4xnSDxMaL",
        styleHint = "Speak in a warm, empathetic, graceful human Google Assistant voice. Keep answers clear, poetic when fitting, and naturally conversational."
    ),
    CALM_COMPANION(
        label = "Calm Companion",
        subtitle = "Balanced, composed, crisp personal strategist",
        languageTag = "en-US",
        defaultGoogleVoiceName = "Charon",
        defaultElevenVoiceId = "pNInz6obpgDQGcFmaJgB",
        styleHint = "Speak calmly, clearly, and thoughtfully like a trusted personal strategist. Concise, grounded, and respectful."
    )
}

data class UserPreferences(
    val creatorName: String = "",
    val processingMode: ProcessingMode = ProcessingMode.HYBRID,
    val redactSecrets: Boolean = true,
    val strictPiiRedaction: Boolean = false,
    val thermalGuardEnabled: Boolean = true,
    val thermalLimitCelsius: Float = 40f,
    val voiceOutputEnabled: Boolean = true,
    val voiceEngineMode: VoiceEngineMode = VoiceEngineMode.GOOGLE_HUMAN_VOICE,
    val voicePersona: VoicePersona = VoicePersona.HINDI_FEMALE_ROMANTIC,
    val googleVoiceModel: GoogleVoiceModel = GoogleVoiceModel.GEMINI_38_FLASH_TTS,
    val googleCustomModelId: String = "",
    val googleVoiceName: String = VoicePersona.HINDI_FEMALE_ROMANTIC.defaultGoogleVoiceName,
    val elevenLabsModel: ElevenLabsModel = ElevenLabsModel.MULTILINGUAL_V2,
    val elevenLabsVoiceOrAgentId: String = VoicePersona.HINDI_FEMALE_ROMANTIC.defaultElevenVoiceId,
    val voiceStability: Float = 0.42f,
    val voiceWarmth: Float = 0.78f,
    val voiceStyle: Float = 0.45f,
    val voiceSpeechRate: Float = 0.95f
)

class UserPreferencesRepository(
    private val context: Context,
    private val cryptoVault: LocalCryptoVault = LocalCryptoVault()
) {
    private object Keys {
        val CREATOR_NAME = stringPreferencesKey("creator_name")
        val PROCESSING_MODE = stringPreferencesKey("processing_mode")
        val REDACT_SECRETS = booleanPreferencesKey("redact_secrets")
        val STRICT_PII = booleanPreferencesKey("strict_pii")
        val THERMAL_GUARD = booleanPreferencesKey("thermal_guard")
        val THERMAL_LIMIT = floatPreferencesKey("thermal_limit_c")
        val VOICE_OUTPUT = booleanPreferencesKey("voice_output")
        val VOICE_ENGINE_MODE = stringPreferencesKey("voice_engine_mode")
        val VOICE_PERSONA = stringPreferencesKey("voice_persona")
        val GOOGLE_VOICE_MODEL = stringPreferencesKey("google_voice_model_id")
        val GOOGLE_CUSTOM_MODEL = stringPreferencesKey("google_custom_model_id")
        val GOOGLE_VOICE_NAME = stringPreferencesKey("google_voice_name")
        val GOOGLE_VOICE_API_KEY_ENCRYPTED = stringPreferencesKey("google_voice_api_key_encrypted")
        val ELEVEN_MODEL = stringPreferencesKey("eleven_model_id")
        val ELEVEN_VOICE_OR_AGENT = stringPreferencesKey("eleven_voice_or_agent_id")
        val ELEVEN_API_KEY_ENCRYPTED = stringPreferencesKey("eleven_api_key_encrypted")
        val VOICE_STABILITY = floatPreferencesKey("voice_stability")
        val VOICE_WARMTH = floatPreferencesKey("voice_warmth")
        val VOICE_STYLE = floatPreferencesKey("voice_style")
        val VOICE_SPEECH_RATE = floatPreferencesKey("voice_speech_rate")
    }

    /** In-memory fallbacks used only when AndroidKeyStore cannot encrypt keys to disk. */
    private val sessionOnlyGoogleVoiceKey = MutableStateFlow("")
    private val sessionOnlyElevenLabsKey = MutableStateFlow("")

    val preferencesFlow: Flow<UserPreferences> = context.ultronDataStore.data.map { prefs ->
        val persona = runCatching {
            VoicePersona.valueOf(prefs[Keys.VOICE_PERSONA] ?: VoicePersona.HINDI_FEMALE_ROMANTIC.name)
        }.getOrDefault(VoicePersona.HINDI_FEMALE_ROMANTIC)

        val processingMode = runCatching {
            ProcessingMode.valueOf(prefs[Keys.PROCESSING_MODE] ?: ProcessingMode.HYBRID.name)
        }.getOrDefault(ProcessingMode.HYBRID)

        val engineMode = runCatching {
            VoiceEngineMode.valueOf(prefs[Keys.VOICE_ENGINE_MODE] ?: VoiceEngineMode.GOOGLE_HUMAN_VOICE.name)
        }.getOrDefault(VoiceEngineMode.GOOGLE_HUMAN_VOICE)

        val googleModel = GoogleVoiceModel.entries.firstOrNull { it.id == prefs[Keys.GOOGLE_VOICE_MODEL] }
            ?: GoogleVoiceModel.GEMINI_38_FLASH_TTS

        val elevenModel = ElevenLabsModel.entries.firstOrNull { it.id == prefs[Keys.ELEVEN_MODEL] }
            ?: ElevenLabsModel.MULTILINGUAL_V2

        UserPreferences(
            creatorName = prefs[Keys.CREATOR_NAME].orEmpty(),
            processingMode = processingMode,
            redactSecrets = prefs[Keys.REDACT_SECRETS] ?: true,
            strictPiiRedaction = prefs[Keys.STRICT_PII] ?: false,
            thermalGuardEnabled = prefs[Keys.THERMAL_GUARD] ?: true,
            thermalLimitCelsius = (prefs[Keys.THERMAL_LIMIT] ?: 40f).coerceIn(34f, 48f),
            voiceOutputEnabled = prefs[Keys.VOICE_OUTPUT] ?: true,
            voiceEngineMode = engineMode,
            voicePersona = persona,
            googleVoiceModel = googleModel,
            googleCustomModelId = prefs[Keys.GOOGLE_CUSTOM_MODEL].orEmpty(),
            googleVoiceName = prefs[Keys.GOOGLE_VOICE_NAME]
                ?.takeIf { it.isNotBlank() }
                ?: persona.defaultGoogleVoiceName,
            elevenLabsModel = elevenModel,
            elevenLabsVoiceOrAgentId = prefs[Keys.ELEVEN_VOICE_OR_AGENT]
                ?.takeIf { it.isNotBlank() }
                ?: persona.defaultElevenVoiceId,
            voiceStability = (prefs[Keys.VOICE_STABILITY] ?: 0.42f).coerceIn(0f, 1f),
            voiceWarmth = (prefs[Keys.VOICE_WARMTH] ?: 0.78f).coerceIn(0f, 1f),
            voiceStyle = (prefs[Keys.VOICE_STYLE] ?: 0.45f).coerceIn(0f, 1f),
            voiceSpeechRate = (prefs[Keys.VOICE_SPEECH_RATE] ?: 0.95f).coerceIn(0.7f, 1.2f)
        )
    }

    val googleVoiceApiKeyFlow: Flow<String> = combine(
        context.ultronDataStore.data.map { prefs ->
            decryptStoredKey(prefs[Keys.GOOGLE_VOICE_API_KEY_ENCRYPTED])
        },
        sessionOnlyGoogleVoiceKey
    ) { persisted, sessionKey ->
        persisted.ifBlank { sessionKey }
    }

    val isGoogleKeyPersistedEncryptedFlow: Flow<Boolean> = context.ultronDataStore.data.map { prefs ->
        !prefs[Keys.GOOGLE_VOICE_API_KEY_ENCRYPTED].isNullOrBlank()
    }

    val elevenLabsApiKeyFlow: Flow<String> = combine(
        context.ultronDataStore.data.map { prefs ->
            decryptStoredKey(prefs[Keys.ELEVEN_API_KEY_ENCRYPTED])
        },
        sessionOnlyElevenLabsKey
    ) { persisted, sessionKey ->
        persisted.ifBlank { sessionKey }
    }

    val isApiKeyPersistedEncryptedFlow: Flow<Boolean> = context.ultronDataStore.data.map { prefs ->
        !prefs[Keys.ELEVEN_API_KEY_ENCRYPTED].isNullOrBlank()
    }

    private fun decryptStoredKey(stored: String?): String {
        if (stored.isNullOrBlank()) return ""
        val decrypted = cryptoVault.decrypt(stored)
        return if (decrypted == "[Encrypted Entry Unavailable]") "" else decrypted
    }

    suspend fun saveGoogleVoiceApiKey(rawKey: String): Boolean {
        val clean = rawKey.trim()
        if (clean.isEmpty()) {
            clearGoogleVoiceApiKey()
            return false
        }
        val (ciphertext, isEncrypted) = cryptoVault.encrypt(clean)
        return if (isEncrypted) {
            sessionOnlyGoogleVoiceKey.value = ""
            context.ultronDataStore.edit { it[Keys.GOOGLE_VOICE_API_KEY_ENCRYPTED] = ciphertext }
            true
        } else {
            context.ultronDataStore.edit { it.remove(Keys.GOOGLE_VOICE_API_KEY_ENCRYPTED) }
            sessionOnlyGoogleVoiceKey.value = clean
            false
        }
    }

    suspend fun clearGoogleVoiceApiKey() {
        sessionOnlyGoogleVoiceKey.value = ""
        context.ultronDataStore.edit { it.remove(Keys.GOOGLE_VOICE_API_KEY_ENCRYPTED) }
    }

    suspend fun saveElevenLabsApiKey(rawKey: String): Boolean {
        val clean = rawKey.trim()
        if (clean.isEmpty()) {
            clearElevenLabsApiKey()
            return false
        }
        val (ciphertext, isEncrypted) = cryptoVault.encrypt(clean)
        return if (isEncrypted) {
            sessionOnlyElevenLabsKey.value = ""
            context.ultronDataStore.edit { it[Keys.ELEVEN_API_KEY_ENCRYPTED] = ciphertext }
            true
        } else {
            context.ultronDataStore.edit { it.remove(Keys.ELEVEN_API_KEY_ENCRYPTED) }
            sessionOnlyElevenLabsKey.value = clean
            false
        }
    }

    suspend fun clearElevenLabsApiKey() {
        sessionOnlyElevenLabsKey.value = ""
        context.ultronDataStore.edit { it.remove(Keys.ELEVEN_API_KEY_ENCRYPTED) }
    }

    suspend fun setCreatorName(name: String) {
        context.ultronDataStore.edit { it[Keys.CREATOR_NAME] = name.trim() }
    }

    suspend fun setProcessingMode(mode: ProcessingMode) {
        context.ultronDataStore.edit { it[Keys.PROCESSING_MODE] = mode.name }
    }

    suspend fun setRedactSecrets(enabled: Boolean) {
        context.ultronDataStore.edit { it[Keys.REDACT_SECRETS] = enabled }
    }

    suspend fun setStrictPiiRedaction(enabled: Boolean) {
        context.ultronDataStore.edit { it[Keys.STRICT_PII] = enabled }
    }

    suspend fun setThermalGuardEnabled(enabled: Boolean) {
        context.ultronDataStore.edit { it[Keys.THERMAL_GUARD] = enabled }
    }

    suspend fun setThermalLimitCelsius(limit: Float) {
        context.ultronDataStore.edit { it[Keys.THERMAL_LIMIT] = limit.coerceIn(34f, 48f) }
    }

    suspend fun setVoiceOutputEnabled(enabled: Boolean) {
        context.ultronDataStore.edit { it[Keys.VOICE_OUTPUT] = enabled }
    }

    suspend fun setVoiceEngineMode(mode: VoiceEngineMode) {
        context.ultronDataStore.edit { it[Keys.VOICE_ENGINE_MODE] = mode.name }
    }

    suspend fun setVoicePersona(persona: VoicePersona) {
        context.ultronDataStore.edit {
            it[Keys.VOICE_PERSONA] = persona.name
            it[Keys.GOOGLE_VOICE_NAME] = persona.defaultGoogleVoiceName
            it[Keys.ELEVEN_VOICE_OR_AGENT] = persona.defaultElevenVoiceId
        }
    }

    suspend fun setGoogleVoiceModel(model: GoogleVoiceModel) {
        context.ultronDataStore.edit {
            it[Keys.GOOGLE_VOICE_MODEL] = model.id
            it[Keys.GOOGLE_CUSTOM_MODEL] = ""
        }
    }

    suspend fun setGoogleCustomModelId(modelId: String) {
        context.ultronDataStore.edit { it[Keys.GOOGLE_CUSTOM_MODEL] = modelId.trim() }
    }

    suspend fun setGoogleVoiceName(voiceName: String) {
        context.ultronDataStore.edit { it[Keys.GOOGLE_VOICE_NAME] = voiceName.trim() }
    }

    suspend fun setElevenLabsModel(model: ElevenLabsModel) {
        context.ultronDataStore.edit { it[Keys.ELEVEN_MODEL] = model.id }
    }

    suspend fun setElevenLabsVoiceOrAgentId(id: String) {
        context.ultronDataStore.edit { it[Keys.ELEVEN_VOICE_OR_AGENT] = id.trim() }
    }

    suspend fun setVoiceStability(value: Float) {
        context.ultronDataStore.edit { it[Keys.VOICE_STABILITY] = value.coerceIn(0f, 1f) }
    }

    suspend fun setVoiceWarmth(value: Float) {
        context.ultronDataStore.edit { it[Keys.VOICE_WARMTH] = value.coerceIn(0f, 1f) }
    }

    suspend fun setVoiceStyle(value: Float) {
        context.ultronDataStore.edit { it[Keys.VOICE_STYLE] = value.coerceIn(0f, 1f) }
    }

    suspend fun setVoiceSpeechRate(value: Float) {
        context.ultronDataStore.edit { it[Keys.VOICE_SPEECH_RATE] = value.coerceIn(0.7f, 1.2f) }
    }
}
