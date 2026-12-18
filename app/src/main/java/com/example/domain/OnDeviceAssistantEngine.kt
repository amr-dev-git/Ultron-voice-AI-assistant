package com.example.domain

import com.example.data.preferences.VoicePersona
import com.example.data.repository.DecryptedCodexEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LocalAssistantReply(
    val text: String,
    val engineLabel: String,
    val pendingTool: PendingToolAction? = null,
    val codexNoteToSave: Pair<String, String>? = null
)

/**
 * Deterministic on-device engine that handles instant device actions, math,
 * date/time, memory capture, and offline Codex recall with soulful persona tone.
 */
class OnDeviceAssistantEngine(
    private val toolExecutor: DeviceToolExecutor? = null
) {
    private val mathRegex = Regex("""(?i)^(?:calculate|compute)?\s*([\d\s+\-*/().]+)$""")
    private val alarmTimeRegex = Regex("""\b(\d{1,2})(?::(\d{2}))?\s*(am|pm)?\b""", RegexOption.IGNORE_CASE)
    private val rememberRegex = Regex("""(?i)^(?:remember|save to codex|note that|yaad rakhna)\s*[:,-]?\s*(.+)$""")
    private val launchRegex = Regex("""(?i)^(?:open|launch|start)\s+(.+)$""")

    fun respond(
        prompt: String,
        codexMatches: List<Pair<DecryptedCodexEntry, Float>>,
        telemetry: DeviceTelemetry?,
        creatorName: String,
        persona: VoicePersona
    ): LocalAssistantReply {
        val trimmed = prompt.trim()
        val lower = trimmed.lowercase()
        val address = creatorName.trim().ifBlank { if (persona == VoicePersona.HINDI_FEMALE_ROMANTIC) "jaan" else "Operator" }
        val isHindiSoulful = persona == VoicePersona.HINDI_FEMALE_ROMANTIC

        rememberRegex.matchEntire(trimmed)?.let { match ->
            val note = match.groupValues[1].trim()
            val title = note.split(Regex("""\s+""")).take(4).joinToString(" ")
            val reply = if (isHindiSoulful) {
                "Ji $address, maine yeh baat apne encrypted Codex mein pyaar se save kar li hai: \"$note\"."
            } else {
                "Saved securely to your encrypted Codex, $address: \"$note\"."
            }
            return LocalAssistantReply(
                text = reply,
                engineLabel = "ON-DEVICE CODEX",
                codexNoteToSave = title to note
            )
        }

        if (lower.contains("diagnostic") || lower.contains("system status") || lower.contains("battery") || lower.contains("thermal")) {
            val t = telemetry ?: toolExecutor?.readTelemetry()
            val text = if (t != null) {
                if (isHindiSoulful) {
                    "Abhi device bilkul theek chal raha hai, $address. Battery ${t.batteryPercent}%${if (t.isCharging) " (charging)" else ""}, temperature ${"%.1f".format(t.batteryTempCelsius)}°C (${t.thermalStatusLabel}), RAM ${t.ramUsedMb}/${t.ramTotalMb} MB, aur network ${if (t.isOnline) "online" else "offline"} hai."
                } else {
                    "System status: Battery ${t.batteryPercent}%${if (t.isCharging) " (charging)" else ""}, thermal ${"%.1f".format(t.batteryTempCelsius)}°C (${t.thermalStatusLabel}), RAM ${t.ramUsedMb}/${t.ramTotalMb} MB, network ${if (t.isOnline) "online" else "offline"}."
                }
            } else {
                "Device telemetry is unavailable right now."
            }
            return LocalAssistantReply(text = text, engineLabel = "LOCAL TELEMETRY")
        }

        if (lower.contains("what time") || lower.contains("current time") || lower.contains("time is it") || lower.contains("kitne baje") || lower.contains("samay")) {
            val nowTime = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            val reply = if (isHindiSoulful) {
                "Abhi samay $nowTime ho raha hai, $address."
            } else {
                "It is currently $nowTime."
            }
            return LocalAssistantReply(text = reply, engineLabel = "LOCAL CLOCK")
        }

        if (lower.contains("what date") || lower.contains("today's date") || lower.contains("aaj ki tarikh")) {
            val nowDate = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.getDefault()).format(Date())
            val reply = if (isHindiSoulful) {
                "Aaj $nowDate hai, $address."
            } else {
                "Today is $nowDate."
            }
            return LocalAssistantReply(text = reply, engineLabel = "LOCAL CLOCK")
        }

        if (lower.contains("flashlight") || lower.contains("torch")) {
            val desired = when {
                lower.contains("off") -> "off"
                lower.contains("on") -> "on"
                else -> "on"
            }
            val result = toolExecutor?.toggleFlashlight(desired == "on")
            val text = result?.message ?: "Flashlight toggle requested ($desired)."
            return LocalAssistantReply(text = text, engineLabel = "DEVICE TOOL")
        }

        if (lower.contains("volume") || lower.contains("mute") || lower.contains("unmute")) {
            val action = when {
                lower.contains("unmute") -> "unmute"
                lower.contains("mute") -> "mute"
                lower.contains("up") || lower.contains("increase") -> "up"
                else -> "down"
            }
            val result = toolExecutor?.adjustVolume(action)
            val text = result?.message ?: "Volume action prepared: $action."
            return LocalAssistantReply(text = text, engineLabel = "DEVICE TOOL")
        }

        if (lower.contains("alarm") || lower.contains("timer")) {
            val m = alarmTimeRegex.find(lower)
            var hour = m?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 7
            val minute = m?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 30
            val amPm = m?.groupValues?.getOrNull(3)?.lowercase().orEmpty()
            if (amPm == "pm" && hour < 12) hour += 12
            if (amPm == "am" && hour == 12) hour = 0
            val formatted = "%02d:%02d".format(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
            val reply = if (isHindiSoulful) {
                "Ji $address, main $formatted ka alarm set karne ke liye taiyaar hoon. Bas neeche confirm kar dijiye."
            } else {
                "I prepared an alarm for $formatted. Confirm below to launch your clock app."
            }
            return LocalAssistantReply(
                text = reply,
                engineLabel = "TOOL CONFIRM",
                pendingTool = PendingToolAction("alarm", "Set Alarm for $formatted", formatted)
            )
        }

        launchRegex.matchEntire(trimmed)?.let { match ->
            val appName = match.groupValues[1].trim()
            val reply = if (isHindiSoulful) {
                "$appName kholne ki permission confirm kar dijiye, $address."
            } else {
                "Confirm below to open $appName."
            }
            return LocalAssistantReply(
                text = reply,
                engineLabel = "TOOL CONFIRM",
                pendingTool = PendingToolAction("launch_app", "Open $appName", appName)
            )
        }

        mathRegex.matchEntire(trimmed)?.let { match ->
            val expr = match.groupValues[1].trim()
            if (expr.any { it in "+-*/" }) {
                val value = evaluateSimpleExpression(expr)
                if (value != null) {
                    val pretty = if (value % 1.0 == 0.0) value.toLong().toString() else "%.4f".format(value).trimEnd('0').trimEnd('.')
                    val reply = if (isHindiSoulful) {
                        "Iska jawab $pretty hai, $address."
                    } else {
                        "That equals $pretty."
                    }
                    return LocalAssistantReply(text = reply, engineLabel = "LOCAL MATH")
                }
            }
        }

        if (codexMatches.isNotEmpty()) {
            val topSummary = codexMatches.joinToString("\n") { (entry, _) ->
                "• ${entry.title}: ${entry.content}"
            }
            val reply = if (isHindiSoulful) {
                "Apni yaadon aur Codex se mujhe yeh mila, $address:\n$topSummary"
            } else {
                "From your encrypted Codex:\n$topSummary"
            }
            return LocalAssistantReply(text = reply, engineLabel = "CODEX RECALL")
        }

        val fallback = if (isHindiSoulful) {
            "Main yahin hoon $address — bas aapke saath offline Codex mode mein. Mujhse koi device command, system check, ya memory save karne ko keh sakte hain."
        } else {
            "I'm ready offline in Local Codex mode, $address. Try asking for diagnostics, math, saving a Codex note, or switch to Hybrid mode for cloud reasoning."
        }
        return LocalAssistantReply(text = fallback, engineLabel = "LOCAL CODEX")
    }

    private fun evaluateSimpleExpression(expr: String): Double? {
        return runCatching {
            val tokens = Regex("""\d+(?:\.\d+)?|[+\-*/()]""").findAll(expr).map { it.value }.toList()
            if (tokens.isEmpty()) return null

            val parser = object {
                var pos = 0

                fun parseExpression(): Double {
                    var result = parseTerm()
                    while (pos < tokens.size && (tokens[pos] == "+" || tokens[pos] == "-")) {
                        val op = tokens[pos++]
                        val rhs = parseTerm()
                        result = if (op == "+") result + rhs else result - rhs
                    }
                    return result
                }

                fun parseTerm(): Double {
                    var result = parseFactor()
                    while (pos < tokens.size && (tokens[pos] == "*" || tokens[pos] == "/")) {
                        val op = tokens[pos++]
                        val rhs = parseFactor()
                        result = if (op == "*") result * rhs else {
                            if (rhs == 0.0) throw ArithmeticException("Division by zero")
                            result / rhs
                        }
                    }
                    return result
                }

                fun parseFactor(): Double {
                    val tok = tokens[pos]
                    return when {
                        tok == "(" -> {
                            pos++
                            val v = parseExpression()
                            if (pos < tokens.size && tokens[pos] == ")") pos++
                            v
                        }
                        tok == "-" -> {
                            pos++
                            -parseFactor()
                        }
                        else -> {
                            pos++
                            tok.toDouble()
                        }
                    }
                }
            }

            val value = parser.parseExpression()
            if (parser.pos == tokens.size && value.isFinite()) value else null
        }.getOrNull()
    }
}
