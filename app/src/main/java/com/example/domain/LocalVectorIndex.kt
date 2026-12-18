package com.example.domain

import org.json.JSONArray
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Zero-dependency on-device hashed trigram + token vector index for fast semantic Codex recall.
 */
object LocalVectorIndex {
    private const val DIMENSIONS = 64

    fun embed(text: String): FloatArray {
        val vec = FloatArray(DIMENSIONS)
        val normalized = text.lowercase()
            .replace(Regex("""[^a-z0-9\u0900-\u097F\s]"""), " ")
            .trim()
        if (normalized.isEmpty()) return vec

        val tokens = normalized.split(Regex("""\s+""")).filter { it.length >= 2 }
        for (token in tokens) {
            addFeature(vec, "w:$token", 2.0f)
            if (token.length >= 3) {
                for (i in 0..token.length - 3) {
                    addFeature(vec, "g:${token.substring(i, i + 3)}", 1.0f)
                }
            }
        }

        val norm = sqrt(vec.sumOf { (it * it).toDouble() }.toFloat())
        if (norm > 0f) {
            for (i in vec.indices) vec[i] /= norm
        }
        return vec
    }

    private fun addFeature(vec: FloatArray, feature: String, weight: Float) {
        val hash = feature.hashCode()
        val idx = abs(hash) % DIMENSIONS
        val sign = if ((hash and 1) == 0) 1f else -1f
        vec[idx] += sign * weight
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return 0f
        var dot = 0f
        var normA = 0f
        var normB = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom == 0f) 0f else (dot / denom).coerceIn(0f, 1f)
    }

    fun serialize(vec: FloatArray): String {
        val arr = JSONArray()
        vec.forEach { arr.put(it.toDouble()) }
        return arr.toString()
    }

    fun deserialize(json: String): FloatArray {
        return runCatching {
            val arr = JSONArray(json)
            FloatArray(arr.length()) { i -> arr.optDouble(i, 0.0).toFloat() }
        }.getOrElse { FloatArray(DIMENSIONS) }
    }
}
