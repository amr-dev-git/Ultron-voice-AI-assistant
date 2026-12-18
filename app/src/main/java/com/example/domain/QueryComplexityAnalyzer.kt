package com.example.domain

import com.example.data.preferences.ProcessingMode

enum class RouteTarget {
    ON_DEVICE_TOOL,
    ON_DEVICE_CODEX,
    CLOUD_GEMINI
}

data class RoutingDecision(
    val target: RouteTarget,
    val complexityScore: Float,
    val thermalThrottled: Boolean,
    val reason: String
)

object QueryComplexityAnalyzer {
    private val DEVICE_TOOL_PATTERNS = listOf(
        Regex("""(?i)\b(flashlight|torch|volume|mute|unmute|alarm|timer|battery|thermal|temperature|ram|diagnostics|system status)\b"""),
        Regex("""(?i)^(?:open|launch|start)\s+.+"""),
        Regex("""(?i)^(?:remember|save to codex|note that|yaad rakhna)\s+.+"""),
        Regex("""(?i)\b(what time|current time|time is it|what date|today'?s date|kitne baje|samay|aaj ki tarikh)\b"""),
        Regex("""(?i)^(?:calculate|compute)?\s*[\d\s+\-*/().%^]+$""")
    )

    private val COMPLEX_REASONING_HINTS = listOf(
        "architect", "design", "compare", "trade-off", "explain", "analyze", "plan",
        "strategy", "write", "debug", "refactor", "summarize", "translate", "brief",
        "essay", "code", "kotlin", "algorithm", "roadmap", "story", "poem"
    )

    fun analyze(
        prompt: String,
        hasImageAttachment: Boolean,
        isOnline: Boolean,
        batteryTempCelsius: Float,
        batteryPercent: Int,
        thermalGuardEnabled: Boolean,
        thermalLimitCelsius: Float,
        mode: ProcessingMode
    ): RoutingDecision {
        val trimmed = prompt.trim()
        val lower = trimmed.lowercase()
        val thermalThrottled = thermalGuardEnabled &&
            (batteryTempCelsius >= thermalLimitCelsius || batteryPercent < 15)

        val isToolCommand = !hasImageAttachment &&
            DEVICE_TOOL_PATTERNS.any { it.containsMatchIn(trimmed) }

        val hintScore = COMPLEX_REASONING_HINTS.count { it in lower } * 0.22f
        val lengthScore = (trimmed.length / 180f).coerceIn(0f, 0.45f)
        val imageBonus = if (hasImageAttachment) 0.55f else 0f
        val complexity = (hintScore + lengthScore + imageBonus).coerceIn(0f, 1f)

        if (isToolCommand) {
            return RoutingDecision(
                target = RouteTarget.ON_DEVICE_TOOL,
                complexityScore = complexity.coerceAtMost(0.25f),
                thermalThrottled = thermalThrottled,
                reason = "INSTANT TOOL"
            )
        }

        if (mode == ProcessingMode.LOCAL_STRICT) {
            return RoutingDecision(
                target = RouteTarget.ON_DEVICE_CODEX,
                complexityScore = complexity,
                thermalThrottled = thermalThrottled,
                reason = "LOCAL STRICT"
            )
        }

        if (!isOnline) {
            return RoutingDecision(
                target = RouteTarget.ON_DEVICE_CODEX,
                complexityScore = complexity,
                thermalThrottled = thermalThrottled,
                reason = "OFFLINE CODEX"
            )
        }

        if (mode == ProcessingMode.CLOUD_PRIORITY || hasImageAttachment) {
            return RoutingDecision(
                target = RouteTarget.CLOUD_GEMINI,
                complexityScore = complexity.coerceAtLeast(0.6f),
                thermalThrottled = thermalThrottled,
                reason = if (hasImageAttachment) "VISION CLOUD" else "GEMINI PRIORITY"
            )
        }

        return if (complexity >= 0.30f || trimmed.split(Regex("""\s+""")).size >= 6 || lower.contains("?")) {
            RoutingDecision(
                target = RouteTarget.CLOUD_GEMINI,
                complexityScore = complexity,
                thermalThrottled = thermalThrottled,
                reason = if (thermalThrottled) "THERMAL ECO CLOUD" else "HYBRID CLOUD"
            )
        } else {
            RoutingDecision(
                target = RouteTarget.ON_DEVICE_CODEX,
                complexityScore = complexity,
                thermalThrottled = thermalThrottled,
                reason = "CODEX RECALL"
            )
        }
    }
}
