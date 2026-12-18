package com.example.data.remote

import android.graphics.Bitmap
import android.util.Log
import com.example.data.preferences.VoicePersona
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap

data class CloudStreamResult(
    val fullText: String,
    val modelUsed: String,
    val usedFallback: Boolean
)

/**
 * Hybrid Gemini cloud reasoning engine powered by Firebase AI Logic + App Check.
 * Uses gemini-4-hydrogen (ThinkingLevel.LOW) with split-timeout failover to
 * gemini-3.5-flash-lite (ThinkingLevel.MINIMAL) for transient errors only.
 */
class GeminiCloudEngine {
    companion object {
        private const val TAG = "GeminiCloudEngine"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_REGEX = Regex("""\b(?:429|503|504)\b""")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("""\b(?:400|401|403)\b""")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private data class ModelPair(
        val primary: GenerativeModel,
        val fallback: GenerativeModel
    )

    private val modelCache = ConcurrentHashMap<VoicePersona, ModelPair>()

    private fun getOrCreatePair(persona: VoicePersona): ModelPair {
        return modelCache.getOrPut(persona) {
            val systemPrompt = content {
                text(
                    buildString {
                        append("You are Ultron, a deeply personalized, local-first Android assistant. ")
                        append(persona.styleHint)
                        append(" If the user prompt contains the placeholder [CREATOR], address them naturally as [CREATOR] without altering that token. ")
                        append("Use grounded details from the supplied Codex context when relevant. ")
                        append("Avoid markdown bloat so responses sound graceful and natural when spoken aloud.")
                    }
                )
            }
            ModelPair(
                primary = Firebase.ai.generativeModel(
                    modelName = PRIMARY_MODEL,
                    generationConfig = generationConfig {
                        thinkingConfig = thinkingConfig {
                            thinkingLevel = ThinkingLevel.LOW
                        }
                    },
                    systemInstruction = systemPrompt
                ),
                fallback = Firebase.ai.generativeModel(
                    modelName = FALLBACK_MODEL,
                    generationConfig = generationConfig {
                        thinkingConfig = thinkingConfig {
                            thinkingLevel = ThinkingLevel.MINIMAL
                        }
                    },
                    systemInstruction = systemPrompt
                )
            )
        }
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { it in message }
        }
        return false
    }

    suspend fun streamReply(
        prompt: String,
        codexContext: String,
        history: List<Pair<String, String>>,
        imageBitmap: Bitmap?,
        persona: VoicePersona,
        onPartialText: (String) -> Unit
    ): CloudStreamResult {
        val pair = getOrCreatePair(persona)
        val composedPrompt = buildString {
            if (codexContext.isNotBlank()) {
                append("Local Codex Context:\n")
                append(codexContext)
                append("\n\n")
            }
            append(prompt)
        }

        val chatHistory: List<Content> = history.takeLast(8).map { (role, text) ->
            content(if (role == "user") "user" else "model") { text(text) }
        }

        val userTurnContent: Content = content("user") {
            if (imageBitmap != null) {
                image(imageBitmap)
            }
            text(composedPrompt)
        }

        try {
            val primaryText = withTimeout(PRIMARY_TIMEOUT_MS) {
                collectStream(pair.primary, chatHistory, userTurnContent, onPartialText)
            }
            return CloudStreamResult(
                fullText = primaryText,
                modelUsed = PRIMARY_MODEL,
                usedFallback = false
            )
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over to $FALLBACK_MODEL", e)
        }

        val fallbackText = withTimeout(FALLBACK_TIMEOUT_MS) {
            collectStream(pair.fallback, chatHistory, userTurnContent, onPartialText)
        }
        return CloudStreamResult(
            fullText = fallbackText,
            modelUsed = FALLBACK_MODEL,
            usedFallback = true
        )
    }

    private suspend fun collectStream(
        model: GenerativeModel,
        history: List<Content>,
        userTurn: Content,
        onPartialText: (String) -> Unit
    ): String {
        val buffer = StringBuilder()
        val chat = model.startChat(history = history)
        chat.sendMessageStream(userTurn).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
                onPartialText(buffer.toString())
            }
        }
        val result = buffer.toString().trim()
        if (result.isEmpty()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }
        return result
    }
}
