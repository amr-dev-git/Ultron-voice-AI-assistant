package com.example.domain

import java.util.regex.Pattern

data class RedactionResult(
    val sanitizedText: String,
    val redactedCount: Int,
    val categoriesMatched: List<String>
)

/**
 * Local zero-trust egress firewall that strips secrets, OTPs, payment numbers,
 * optional PII, and local creator identity before any prompt reaches cloud inference.
 */
object PrivacyRedactor {
    private val API_KEY_REGEX = Regex("""\b(?:sk-[A-Za-z0-9_-]{12,}|AIza[0-9A-Za-z_-]{20,}|ghp_[A-Za-z0-9]{20,}|Bearer\s+[A-Za-z0-9._-]{16,})\b""")
    private val JWT_REGEX = Regex("""\beyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\b""")
    private val OTP_REGEX = Regex("""(?i)\b(otp|code|pin|passcode)\s*(?:is|:|=)?\s*(\d{4,8})\b""")
    private val CARD_REGEX = Regex("""\b(?:\d{4}[ -]?){3}\d{4}\b""")
    private val EMAIL_REGEX = Regex("""\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b""")
    private val PHONE_REGEX = Regex("""(?<!\w)(?:\+?\d{1,3}[\s-]?)?(?:\(?\d{3}\)?[\s-]?)\d{3}[\s-]?\d{4}(?!\w)""")

    fun redactForCloud(
        input: String,
        redactSecrets: Boolean,
        strictPii: Boolean,
        creatorName: String
    ): RedactionResult {
        var text = input
        var count = 0
        val categories = linkedSetOf<String>()

        if (creatorName.isNotBlank()) {
            val escaped = Pattern.quote(creatorName.trim())
            val creatorRegex = Regex("""(?i)\b$escaped\b""")
            val matches = creatorRegex.findAll(text).count()
            if (matches > 0) {
                text = creatorRegex.replace(text, "[CREATOR]")
                count += matches
                categories.add("Creator Identity")
            }
        }

        if (redactSecrets) {
            val jwtMatches = JWT_REGEX.findAll(text).count()
            if (jwtMatches > 0) {
                text = JWT_REGEX.replace(text, "[REDACTED_JWT]")
                count += jwtMatches
                categories.add("JWT Token")
            }

            val keyMatches = API_KEY_REGEX.findAll(text).count()
            if (keyMatches > 0) {
                text = API_KEY_REGEX.replace(text, "[REDACTED_API_KEY]")
                count += keyMatches
                categories.add("API Key")
            }

            var otpHits = 0
            text = OTP_REGEX.replace(text) { m ->
                otpHits++
                "${m.groupValues[1]} is [REDACTED_OTP]"
            }
            if (otpHits > 0) {
                count += otpHits
                categories.add("OTP / PIN")
            }

            val cardMatches = CARD_REGEX.findAll(text).count()
            if (cardMatches > 0) {
                text = CARD_REGEX.replace(text, "[REDACTED_CARD]")
                count += cardMatches
                categories.add("Card Number")
            }
        }

        if (strictPii) {
            val emailMatches = EMAIL_REGEX.findAll(text).count()
            if (emailMatches > 0) {
                text = EMAIL_REGEX.replace(text, "[REDACTED_EMAIL]")
                count += emailMatches
                categories.add("Email")
            }

            val phoneMatches = PHONE_REGEX.findAll(text).count()
            if (phoneMatches > 0) {
                text = PHONE_REGEX.replace(text, "[REDACTED_PHONE]")
                count += phoneMatches
                categories.add("Phone")
            }
        }

        return RedactionResult(
            sanitizedText = text,
            redactedCount = count,
            categoriesMatched = categories.toList()
        )
    }

    fun restoreCreatorIdentity(responseText: String, creatorName: String): String {
        val cleanName = creatorName.trim()
        if (cleanName.isEmpty()) {
            return responseText.replace("[CREATOR]", "Operator")
        }
        return responseText.replace("[CREATOR]", cleanName)
    }
}
