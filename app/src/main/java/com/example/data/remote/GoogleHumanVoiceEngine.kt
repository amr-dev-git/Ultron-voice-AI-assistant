package com.example.data.remote

import android.content.Context
import android.util.Base64
import android.util.Log
import com.example.data.preferences.GoogleVoiceModel
import com.example.data.preferences.VoicePersona
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

data class GoogleVoiceOption(
    val voiceId: String,
    val label: String,
    val style: String
)

data class GoogleVoiceConfig(
    val model: GoogleVoiceModel,
    val voiceName: String,
    val customModelId: String = "",
    val persona: VoicePersona = VoicePersona.HINDI_FEMALE_ROMANTIC
) {
    val effectiveModelId: String
        get() = customModelId.trim().ifBlank { model.id }
}

/**
 * Pure Open-Source Bring-Your-Own-Key (BYOK) Google Human Voice engine
 * using Gemini native TTS (`responseModalities: ["AUDIO"]`).
 * Delivers warm, natural Google Assistant-style speech without robotic device TTS.
 */
class GoogleHumanVoiceEngine(
    private val context: Context
) {
    companion object {
        private const val TAG = "GoogleHumanVoiceEngine"
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private val MODEL_ID_REGEX = Regex("""^[A-Za-z0-9._-]{4,80}$""")
        private val SAMPLE_RATE_REGEX = Regex("""rate=(\d+)""", RegexOption.IGNORE_CASE)

        val GOOGLE_VOICES: List<GoogleVoiceOption> = listOf(
            GoogleVoiceOption("Aoede", "Aoede", "Warm soulful female · Hindi & English"),
            GoogleVoiceOption("Kore", "Kore", "Classic Google Assistant female"),
            GoogleVoiceOption("Sulafat", "Sulafat", "Soft romantic & gentle female"),
            GoogleVoiceOption("Leda", "Leda", "Youthful expressive female"),
            GoogleVoiceOption("Zephyr", "Zephyr", "Bright friendly conversational"),
            GoogleVoiceOption("Charon", "Charon", "Calm thoughtful male")
        )

        fun isValidModelId(raw: String): Boolean = MODEL_ID_REGEX.matches(raw.trim())

        fun maskApiKey(raw: String): String {
            val clean = raw.trim()
            if (clean.isEmpty()) return "Not configured"
            if (clean.length <= 8) return "••••••••"
            return "${clean.take(4)}••••${clean.takeLast(4)}"
        }

        fun parseSampleRate(mimeType: String, defaultRate: Int = 24000): Int {
            val match = SAMPLE_RATE_REGEX.find(mimeType)
            return match?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 8000..96000 } ?: defaultRate
        }

        /**
         * Wraps raw little-endian PCM bytes into a standard 44-byte RIFF/WAVE container
         * so Android MediaPlayer plays studio-quality audio natively.
         */
        fun pcmToWav(
            pcmBytes: ByteArray,
            sampleRate: Int = 24000,
            channels: Int = 1,
            bitsPerSample: Int = 16
        ): ByteArray {
            val byteRate = sampleRate * channels * bitsPerSample / 8
            val blockAlign = (channels * bitsPerSample / 8).toShort()
            val totalDataLen = pcmBytes.size + 36

            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(totalDataLen)
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16) // PCM chunk size
                putShort(1.toShort()) // PCM audio format
                putShort(channels.toShort())
                putInt(sampleRate)
                putInt(byteRate)
                putShort(blockAlign)
                putShort(bitsPerSample.toShort())
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(pcmBytes.size)
            }.array()

            val out = ByteArrayOutputStream(44 + pcmBytes.size)
            out.write(header)
            out.write(pcmBytes)
            return out.toByteArray()
        }

        fun buildSynthesisPrompt(text: String, persona: VoicePersona): String {
            val direction = when (persona) {
                VoicePersona.HINDI_FEMALE_ROMANTIC ->
                    "Read aloud in a soft, soulful, warm, loving human voice like a close companion speaking natural Hindi/Hinglish and English. Never sound robotic."
                VoicePersona.ENGLISH_WARM_FEMALE ->
                    "Read aloud in a warm, natural, empathetic human Google Assistant style voice with smooth pacing and gentle expression."
                VoicePersona.CALM_COMPANION ->
                    "Read aloud in a calm, poised, friendly human assistant voice with clear natural articulation."
            }
            return "$direction\n\nSay exactly:\n$text"
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun synthesizeToTempFile(
        apiKey: String,
        text: String,
        config: GoogleVoiceConfig
    ): Result<File> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("Add your Google Voice API key in Privacy & Voice settings to enable human voice.")
            )
        }

        val modelId = config.effectiveModelId
        if (!isValidModelId(modelId)) {
            return@withContext Result.failure(
                IllegalArgumentException("Invalid Google TTS model ID format.")
            )
        }

        val cleanText = text
            .replace(Regex("""```[\s\S]*?```"""), " ")
            .replace(Regex("""[#*_`~>\[\]]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(1800)

        if (cleanText.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No speakable text provided."))
        }

        try {
            val bodyJson = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put("text", buildSynthesisPrompt(cleanText, config.persona))
                            )
                        )
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("responseModalities", JSONArray().put("AUDIO"))
                        put(
                            "speechConfig",
                            JSONObject().put(
                                "voiceConfig",
                                JSONObject().put(
                                    "prebuiltVoiceConfig",
                                    JSONObject().put("voiceName", config.voiceName.ifBlank { "Aoede" })
                                )
                            )
                        )
                    }
                )
            }

            val request = Request.Builder()
                .url("$BASE_URL/$modelId:generateContent")
                .addHeader("x-goog-api-key", cleanKey)
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toString().toRequestBody(JSON_MEDIA))
                .build()

            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val serverMsg = runCatching {
                        JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("")
                    val msg = when (response.code) {
                        400 -> "Google TTS rejected request (400): ${serverMsg.ifBlank { "Check model ID & voice name." }}"
                        401, 403 -> "Invalid or restricted Google Voice API key (${response.code})."
                        404 -> "Model \"$modelId\" not found (404). Try gemini-3.1-flash-tts-preview or gemini-3.8-flash-tts."
                        429 -> "Google Voice rate limit reached (429). Please wait a moment."
                        else -> "Google Voice request failed (HTTP ${response.code})."
                    }
                    Log.w(TAG, "Google TTS failed: HTTP ${response.code}")
                    return@withContext Result.failure(IllegalStateException(msg))
                }

                val root = JSONObject(rawBody)
                val parts = root.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")

                var inlineData: JSONObject? = null
                if (parts != null) {
                    for (i in 0 until parts.length()) {
                        val candidate = parts.optJSONObject(i)?.optJSONObject("inlineData")
                            ?: parts.optJSONObject(i)?.optJSONObject("inline_data")
                        if (candidate != null && candidate.optString("data").isNotBlank()) {
                            inlineData = candidate
                            break
                        }
                    }
                }

                if (inlineData == null) {
                    return@withContext Result.failure(
                        IllegalStateException("Google TTS model did not return audio data. Try a TTS model like gemini-3.8-flash-tts.")
                    )
                }

                val base64Audio = inlineData.optString("data")
                val mimeType = inlineData.optString("mimeType", inlineData.optString("mime_type", "audio/L16;codec=pcm;rate=24000"))
                val audioBytes = Base64.decode(base64Audio, Base64.DEFAULT)
                if (audioBytes.isEmpty()) {
                    return@withContext Result.failure(IllegalStateException("Google Voice returned empty audio."))
                }

                val (finalBytes, extension) = when {
                    mimeType.contains("mp3", ignoreCase = true) || mimeType.contains("mpeg", ignoreCase = true) ->
                        audioBytes to "mp3"
                    mimeType.contains("wav", ignoreCase = true) ->
                        audioBytes to "wav"
                    mimeType.contains("ogg", ignoreCase = true) ->
                        audioBytes to "ogg"
                    else -> {
                        val rate = parseSampleRate(mimeType, 24000)
                        pcmToWav(audioBytes, sampleRate = rate) to "wav"
                    }
                }

                val outFile = File(context.cacheDir, "ultron_gvoice_${System.currentTimeMillis()}.$extension")
                outFile.writeBytes(finalBytes)
                Result.success(outFile)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Google Human Voice synthesis error", e)
            Result.failure(e)
        }
    }
}
