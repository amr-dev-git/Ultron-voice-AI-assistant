package com.example.domain

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.data.preferences.ElevenLabsModel
import com.example.data.preferences.GoogleVoiceModel
import com.example.data.preferences.VoiceEngineMode
import com.example.data.preferences.VoicePersona
import com.example.data.remote.ElevenLabsConfig
import com.example.data.remote.ElevenLabsVoiceEngine
import com.example.data.remote.GoogleHumanVoiceEngine
import com.example.data.remote.GoogleVoiceConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

/**
 * Unified Voice I/O controller for natural human speech only.
 * Robotic Android TextToSpeech has been completely removed:
 * speech plays exclusively via Google Voice AI (Gemini TTS) or ElevenLabs BYOK.
 */
class VoiceIoController(
    private val context: Context,
    private val googleVoiceEngine: GoogleHumanVoiceEngine,
    private val elevenLabsEngine: ElevenLabsVoiceEngine,
    private val onTranscript: (String) -> Unit,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onVoiceError: (String) -> Unit,
    private val onVoiceStatus: (String) -> Unit
) {
    companion object {
        private const val TAG = "VoiceIoController"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var recognizer: SpeechRecognizer? = null
    private var mediaPlayer: MediaPlayer? = null
    private var currentAudioFile: File? = null
    private var activeSpeakJob: Job? = null

    @Volatile
    private var googleApiKey: String = ""

    @Volatile
    private var elevenLabsApiKey: String = ""

    private var currentEngineMode: VoiceEngineMode = VoiceEngineMode.GOOGLE_HUMAN_VOICE
    private var currentPersona: VoicePersona = VoicePersona.HINDI_FEMALE_ROMANTIC
    private var currentGoogleModel: GoogleVoiceModel = GoogleVoiceModel.GEMINI_38_FLASH_TTS
    private var currentGoogleCustomModel: String = ""
    private var currentGoogleVoiceName: String = VoicePersona.HINDI_FEMALE_ROMANTIC.defaultGoogleVoiceName
    private var currentElevenModel: ElevenLabsModel = ElevenLabsModel.MULTILINGUAL_V2
    private var currentVoiceOrAgentId: String = VoicePersona.HINDI_FEMALE_ROMANTIC.defaultElevenVoiceId
    private var currentStability: Float = 0.42f
    private var currentWarmth: Float = 0.78f
    private var currentStyle: Float = 0.45f
    private var currentSpeechRate: Float = 0.95f

    fun updateGoogleVoiceApiKey(apiKey: String) {
        googleApiKey = apiKey.trim()
    }

    fun updateElevenLabsApiKey(apiKey: String) {
        elevenLabsApiKey = apiKey.trim()
    }

    fun updateVoiceSettings(
        engineMode: VoiceEngineMode,
        persona: VoicePersona,
        googleModel: GoogleVoiceModel,
        googleCustomModel: String,
        googleVoiceName: String,
        elevenModel: ElevenLabsModel,
        voiceOrAgentId: String,
        stability: Float,
        warmth: Float,
        style: Float,
        speechRate: Float
    ) {
        currentEngineMode = engineMode
        currentPersona = persona
        currentGoogleModel = googleModel
        currentGoogleCustomModel = googleCustomModel.trim()
        currentGoogleVoiceName = googleVoiceName.trim().ifBlank { persona.defaultGoogleVoiceName }
        currentElevenModel = elevenModel
        currentVoiceOrAgentId = voiceOrAgentId.trim().ifBlank { persona.defaultElevenVoiceId }
        currentStability = stability
        currentWarmth = warmth
        currentStyle = style
        currentSpeechRate = speechRate
    }

    fun startListening() {
        stopSpeaking()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onVoiceError("On-device speech recognition is unavailable on this device.")
            return
        }
        try {
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) = onListeningChanged(true)
                    override fun onBeginningOfSpeech() = onListeningChanged(true)
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = onListeningChanged(false)
                    override fun onError(error: Int) {
                        onListeningChanged(false)
                        if (error != SpeechRecognizer.ERROR_CLIENT && error != SpeechRecognizer.ERROR_NO_MATCH) {
                            onVoiceError("Voice input ended (code $error). Try again.")
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        onListeningChanged(false)
                        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (!text.isNullOrBlank()) {
                            onTranscript(text)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) = Unit
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentPersona.languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start SpeechRecognizer", e)
            onListeningChanged(false)
            onVoiceError("Could not start microphone listening.")
        }
    }

    fun stopListening() {
        runCatching { recognizer?.stopListening() }
        onListeningChanged(false)
    }

    fun speak(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        stopSpeaking()

        when (currentEngineMode) {
            VoiceEngineMode.GOOGLE_HUMAN_VOICE -> {
                if (googleApiKey.isBlank()) {
                    onVoiceStatus("Human voice paused — add your Google Voice API key in Privacy & Voice.")
                    return
                }
                activeSpeakJob = scope.launch {
                    val cfg = GoogleVoiceConfig(
                        model = currentGoogleModel,
                        voiceName = currentGoogleVoiceName,
                        customModelId = currentGoogleCustomModel,
                        persona = currentPersona
                    )
                    onVoiceStatus("Generating Google Voice (${cfg.effectiveModelId})…")
                    val result = googleVoiceEngine.synthesizeToTempFile(
                        apiKey = googleApiKey,
                        text = clean,
                        config = cfg
                    )
                    result.onSuccess { audioFile ->
                        onVoiceStatus("Speaking · ${cfg.voiceName} (${cfg.effectiveModelId})")
                        playAudioFile(audioFile)
                    }.onFailure { err ->
                        onVoiceError(err.message ?: "Google Human Voice failed.")
                    }
                }
            }

            VoiceEngineMode.ELEVENLABS_BYOK -> {
                if (elevenLabsApiKey.isBlank()) {
                    onVoiceStatus("Human voice paused — add your ElevenLabs API key in Privacy & Voice.")
                    return
                }
                activeSpeakJob = scope.launch {
                    onVoiceStatus("Generating ElevenLabs human voice…")
                    val result = elevenLabsEngine.synthesizeToTempFile(
                        apiKey = elevenLabsApiKey,
                        text = clean,
                        config = ElevenLabsConfig(
                            voiceOrAgentId = currentVoiceOrAgentId,
                            model = currentElevenModel,
                            stability = currentStability,
                            similarityBoost = currentWarmth,
                            style = currentStyle,
                            speed = currentSpeechRate
                        )
                    )
                    result.onSuccess { audioFile ->
                        onVoiceStatus("Speaking · ElevenLabs (${currentElevenModel.label})")
                        playAudioFile(audioFile)
                    }.onFailure { err ->
                        onVoiceError(err.message ?: "ElevenLabs human voice failed.")
                    }
                }
            }
        }
    }

    private fun playAudioFile(file: File) {
        releasePlayer()
        currentAudioFile = file
        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnPreparedListener {
                    onSpeakingChanged(true)
                    it.start()
                }
                setOnCompletionListener {
                    onSpeakingChanged(false)
                    releasePlayer()
                }
                setOnErrorListener { _, what, extra ->
                    Log.w(TAG, "MediaPlayer playback error what=$what extra=$extra")
                    onSpeakingChanged(false)
                    onVoiceError("Audio playback failed (code $what).")
                    releasePlayer()
                    true
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Audio playback failed", e)
            onSpeakingChanged(false)
            onVoiceError("Could not play human voice audio.")
            releasePlayer()
        }
    }

    fun stopSpeaking() {
        activeSpeakJob?.cancel()
        activeSpeakJob = null
        releasePlayer()
        onSpeakingChanged(false)
    }

    private fun releasePlayer() {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        val toDelete = currentAudioFile
        currentAudioFile = null
        if (toDelete != null) {
            scope.launch(Dispatchers.IO) {
                runCatching { toDelete.delete() }
            }
        }
    }

    fun release() {
        stopSpeaking()
        runCatching { recognizer?.destroy() }
        recognizer = null
        scope.cancel()
    }
}
