package com.example.data.remote

import android.content.Context
import android.util.Log
import com.example.data.preferences.ElevenLabsModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ElevenLabsVoiceInfo(
    val voiceId: String,
    val name: String,
    val category: String,
    val accentHint: String
)

data class ElevenLabsConfig(
    val voiceOrAgentId: String,
    val model: ElevenLabsModel,
    val stability: Float,
    val similarityBoost: Float,
    val style: Float,
    val speed: Float
)

/**
 * Pure Open-Source Bring-Your-Own-Key (BYOK) ElevenLabs TTS & Agent Voice engine.
 * Accepts the user's API key at runtime (stored encrypted locally via AndroidKeyStore)
 * with zero bundled/hardcoded credentials.
 */
class ElevenLabsVoiceEngine(
    private val context: Context
) {
    companion object {
        private const val TAG = "ElevenLabsVoiceEngine"
        private const val BASE_URL = "https://api.elevenlabs.io"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private val ID_REGEX = Regex("""^[A-Za-z0-9_-]{8,80}$""")

        val CURATED_VOICES: List<ElevenLabsVoiceInfo> = listOf(
            ElevenLabsVoiceInfo(
                voiceId = "cgSgspJ2msm6clMCkdW9",
                name = "Jessica",
                category = "Soulful Female",
                accentHint = "Warm expressive · Multilingual Hindi"
            ),
            ElevenLabsVoiceInfo(
                voiceId = "EXAVITQu4vr4xnSDxMaL",
                name = "Sarah",
                category = "Soft Romantic",
                accentHint = "Gentle soothing tone"
            ),
            ElevenLabsVoiceInfo(
                voiceId = "FGY2WhTYpPnrIDTdsKH5",
                name = "Laura",
                category = "Vibrant Female",
                accentHint = "Clear natural cadence"
            ),
            ElevenLabsVoiceInfo(
                voiceId = "Xb7hH8MSUJpSbSDYk0k2",
                name = "Alice",
                category = "Calm Companion",
                accentHint = "Composed & articulate"
            ),
            ElevenLabsVoiceInfo(
                voiceId = "pNInz6obpgDQGcFmaJgB",
                name = "Adam",
                category = "Warm Male",
                accentHint = "Deep conversational"
            )
        )

        fun isValidVoiceOrAgentId(raw: String): Boolean = ID_REGEX.matches(raw.trim())

        fun maskApiKey(raw: String): String {
            val clean = raw.trim()
            if (clean.isEmpty()) return "Not configured"
            if (clean.length <= 8) return "••••••••"
            return "${clean.take(4)}••••${clean.takeLast(4)}"
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()

    private val agentVoiceCache = ConcurrentHashMap<String, String>()

    suspend fun synthesizeToTempFile(
        apiKey: String,
        text: String,
        config: ElevenLabsConfig
    ): Result<File> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("Add your own ElevenLabs API key in Privacy & Voice settings.")
            )
        }
        val cleanText = text
            .replace(Regex("""```[\s\S]*?```"""), " ")
            .replace(Regex("""[#*_`~>\[\]]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(1600)
        if (cleanText.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No speakable text provided."))
        }

        val targetId = config.voiceOrAgentId.trim()
        if (!isValidVoiceOrAgentId(targetId)) {
            return@withContext Result.failure(
                IllegalArgumentException("Invalid ElevenLabs Voice ID or Agent ID format.")
            )
        }

        try {
            val resolvedVoiceId = resolveVoiceId(cleanKey, targetId)
                .getOrElse { return@withContext Result.failure(it) }

            val payload = JSONObject().apply {
                put("text", cleanText)
                put("model_id", config.model.id)
                put(
                    "voice_settings",
                    JSONObject().apply {
                        put("stability", config.stability.coerceIn(0f, 1f).toDouble())
                        put("similarity_boost", config.similarityBoost.coerceIn(0f, 1f).toDouble())
                        put("style", config.style.coerceIn(0f, 1f).toDouble())
                        put("use_speaker_boost", true)
                        put("speed", config.speed.coerceIn(0.7f, 1.2f).toDouble())
                    }
                )
            }

            val request = Request.Builder()
                .url("$BASE_URL/v1/text-to-speech/$resolvedVoiceId?output_format=mp3_44100_128")
                .addHeader("xi-api-key", cleanKey)
                .addHeader("Accept", "audio/mpeg")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val code = response.code
                    val msg = when (code) {
                        401 -> "ElevenLabs rejected your API key (401). Check your key in Privacy & Voice."
                        402 -> "ElevenLabs quota reached (402). Check your account plan."
                        404 -> "Voice ID not found (404). Verify the ID or sync your voices."
                        429 -> "ElevenLabs rate limit hit (429). Falling back to device voice."
                        else -> "ElevenLabs request failed (HTTP $code)."
                    }
                    Log.w(TAG, "TTS failed with HTTP $code")
                    return@withContext Result.failure(IllegalStateException(msg))
                }

                val bytes = response.body?.bytes()
                if (bytes == null || bytes.isEmpty()) {
                    return@withContext Result.failure(IllegalStateException("ElevenLabs returned empty audio."))
                }

                val outFile = File(context.cacheDir, "ultron_voice_${System.currentTimeMillis()}.mp3")
                outFile.writeBytes(bytes)
                Result.success(outFile)
            }
        } catch (e: Exception) {
            Log.e(TAG, "ElevenLabs synthesis error", e)
            Result.failure(e)
        }
    }

    suspend fun fetchAccountVoices(apiKey: String): Result<List<ElevenLabsVoiceInfo>> =
        withContext(Dispatchers.IO) {
            val cleanKey = apiKey.trim()
            if (cleanKey.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("Enter your ElevenLabs API key first.")
                )
            }
            try {
                val request = Request.Builder()
                    .url("$BASE_URL/v1/voices")
                    .addHeader("xi-api-key", cleanKey)
                    .addHeader("Accept", "application/json")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val msg = if (response.code == 401) {
                            "Invalid ElevenLabs API key (401)."
                        } else {
                            "Could not load voices (HTTP ${response.code})."
                        }
                        return@withContext Result.failure(IllegalStateException(msg))
                    }
                    val bodyStr = response.body?.string().orEmpty()
                    val json = JSONObject(bodyStr)
                    val arr = json.optJSONArray("voices")
                    val voices = mutableListOf<ElevenLabsVoiceInfo>()
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val id = obj.optString("voice_id")
                            val name = obj.optString("name")
                            if (id.isNotBlank() && name.isNotBlank()) {
                                val category = obj.optString("category", "voice")
                                    .replaceFirstChar { it.uppercase() }
                                val labels = obj.optJSONObject("labels")
                                val accent = labels?.optString("accent").orEmpty()
                                val description = labels?.optString("description").orEmpty()
                                val hint = listOf(accent, description)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · ")
                                    .ifBlank { "Account voice" }
                                voices.add(ElevenLabsVoiceInfo(id, name, category, hint))
                            }
                        }
                    }
                    Result.success(voices)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fetch ElevenLabs voices", e)
                Result.failure(e)
            }
        }

    private fun resolveVoiceId(apiKey: String, voiceOrAgentId: String): Result<String> {
        if (!voiceOrAgentId.startsWith("agent_")) {
            return Result.success(voiceOrAgentId)
        }
        agentVoiceCache[voiceOrAgentId]?.let { return Result.success(it) }

        val request = Request.Builder()
            .url("$BASE_URL/v1/convai/agents/$voiceOrAgentId")
            .addHeader("xi-api-key", apiKey)
            .addHeader("Accept", "application/json")
            .get()
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                return@use Result.failure(
                    IllegalStateException("Could not resolve Agent ID (HTTP ${response.code}).")
                )
            }
            val bodyStr = response.body?.string().orEmpty()
            val root = JSONObject(bodyStr)
            val resolved = root
                .optJSONObject("conversation_config")
                ?.optJSONObject("tts")
                ?.optString("voice_id")
                ?.takeIf { it.isNotBlank() }
            if (resolved != null) {
                agentVoiceCache[voiceOrAgentId] = resolved
                Result.success(resolved)
            } else {
                Result.failure(
                    IllegalStateException("Agent configuration does not expose a TTS voice_id.")
                )
            }
        }
    }
}
