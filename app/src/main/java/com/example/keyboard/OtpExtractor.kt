package com.example.keyboard

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class OtpSource(val label: String) {
    CLIPBOARD("Clipboard"),
    NOTIFICATION("Notification")
}

@Immutable
data class DetectedOtp(
    val code: String,
    val source: OtpSource,
    val detectedAtMillis: Long,
    val expiresAtMillis: Long
)

/**
 * Lightweight, allocation-minimal OTP / verification code detector.
 * Detects 4–8 digit verification codes (e.g., `123456`, `G-123456`, or messages
 * containing keywords like OTP, TAC, verification, code, or kod) while rejecting
 * ordinary sentences, URLs, currency amounts, dates, and phone numbers.
 */
object OtpExtractor {

    private const val MAX_INPUT_LENGTH = 500

    // Standalone 4–8 digit token (optionally prefixed with "G-") copied directly
    private val STANDALONE_CODE_REGEX = Regex("""^\s*(?:G-)?(\d{4,8})\s*$""")

    // Google SMS Retriever / G-XXXXXX format anywhere in a short message
    private val G_PREFIX_CODE_REGEX = Regex("""(?:^|\s)G-(\d{4,8})(?=\s|[.,!?]|$)""")

    // Keyword signal (English + Malay/Indonesian common OTP terms)
    private val OTP_KEYWORD_REGEX = Regex(
        """\b(otp|tac|verification|verify|verifikasi|code|kod|passcode|pin|2fa|auth|authentication|security\s+code|one[- ]time|login\s+code|confirmation)\b""",
        RegexOption.IGNORE_CASE
    )

    // Code immediately adjacent to an OTP keyword (highest confidence)
    private val KEYWORD_ADJACENT_CODE_REGEX = Regex(
        """(?i)\b(?:otp|tac|verification(?:\s+code)?|verify|verifikasi|code|kod|passcode|pin|2fa|one[- ]time(?:\s+password|\s+passcode|\s+code)?)\b\s*(?:is|adalah|:|=|-|\s){0,4}\b(\d{4,8})\b"""
    )

    // Strip noisy numeric patterns before fallback scan
    private val URL_REGEX = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
    private val PHONE_LIKE_REGEX = Regex("""(?:\+\d[\d\s\-()]{6,}\d|\b0\d{2,3}[-\s]?\d{6,8}\b|\(\d{3}\)\s*\d{3}[-\s]?\d{4})""")
    private val ISO_DATE_REGEX = Regex("""\b\d{4}[-/]\d{1,2}[-/]\d{1,2}\b|\b\d{1,2}[-/]\d{1,2}[-/]\d{2,4}\b""")
    private val CURRENCY_REGEX = Regex("""(?:[$€£¥]|RM|USD|MYR|SGD)\s*\d+(?:[.,]\d+)?""", RegexOption.IGNORE_CASE)
    private val GENERIC_DIGIT_TOKEN_REGEX = Regex("""(?<![\d.,/\-])(\d{4,8})(?![\d.,/\-])""")
    private val YEAR_REGEX = Regex("""^(?:19|20)\d{2}$""")

    fun extract(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        if (rawText.length > MAX_INPUT_LENGTH) return null

        val trimmed = rawText.trim()

        // 1. Direct standalone code copied by user (4–8 digits or G-XXXXXX)
        STANDALONE_CODE_REGEX.matchEntire(trimmed)?.let { match ->
            return match.groupValues[1]
        }

        // 2. Explicit G-XXXXXX verification token inside a message
        G_PREFIX_CODE_REGEX.find(trimmed)?.let { match ->
            return match.groupValues[1]
        }

        // 3. Multi-word messages MUST contain an OTP/verification keyword
        if (!OTP_KEYWORD_REGEX.containsMatchIn(trimmed)) {
            return null
        }

        // Scrub URLs, phone numbers, dates, and currency values to avoid false matches
        val scrubbed = trimmed
            .let { URL_REGEX.replace(it, " ") }
            .let { PHONE_LIKE_REGEX.replace(it, " ") }
            .let { ISO_DATE_REGEX.replace(it, " ") }
            .let { CURRENCY_REGEX.replace(it, " ") }

        // 4. Prefer numeric token directly paired with an OTP keyword
        KEYWORD_ADJACENT_CODE_REGEX.find(scrubbed)?.let { match ->
            val candidate = match.groupValues[1]
            if (isPlausibleOtpCandidate(candidate)) {
                return candidate
            }
        }

        // 5. Fallback: pick first plausible 4–8 digit standalone token in scrubbed OTP message
        val candidates = GENERIC_DIGIT_TOKEN_REGEX.findAll(scrubbed)
            .map { it.groupValues[1] }
            .filter { isPlausibleOtpCandidate(it) }
            .toList()

        if (candidates.isEmpty()) return null
        // Prefer 5–8 digit or non-year 4-digit codes over year-like 4-digit numbers
        return candidates.firstOrNull { !YEAR_REGEX.matches(it) } ?: candidates.first()
    }

    private fun isPlausibleOtpCandidate(candidate: String): Boolean {
        if (candidate.length !in 4..8) return false
        return candidate.all { it.isDigit() }
    }
}

/**
 * Strictly in-memory store holding the currently active OTP code with automatic
 * 2-minute expiration. OTP codes are never persisted to disk, Room, or cloud storage.
 */
class OtpSessionStore(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val expirationMs: Long = DEFAULT_EXPIRATION_MS,
    private val timeProvider: () -> Long = System::currentTimeMillis
) {
    private val _activeOtp = MutableStateFlow<DetectedOtp?>(null)
    val activeOtp: StateFlow<DetectedOtp?> = _activeOtp.asStateFlow()

    private var expirationJob: Job? = null

    fun publishOtp(code: String, source: OtpSource) {
        val clean = code.trim()
        if (clean.isEmpty()) return

        val now = timeProvider()
        val entry = DetectedOtp(
            code = clean,
            source = source,
            detectedAtMillis = now,
            expiresAtMillis = now + expirationMs
        )
        _activeOtp.value = entry

        expirationJob?.cancel()
        expirationJob = scope.launch {
            delay(expirationMs)
            val current = _activeOtp.value
            if (current != null && current.detectedAtMillis == entry.detectedAtMillis) {
                _activeOtp.value = null
            }
        }
    }

    fun clearOtp() {
        expirationJob?.cancel()
        expirationJob = null
        _activeOtp.value = null
    }

    companion object {
        const val DEFAULT_EXPIRATION_MS = 120_000L // 2 minutes
    }
}

/**
 * Process-wide strictly in-memory bus connecting [KetomNotificationListenerService],
 * [KetomSyncImeService], and [KeyboardSandboxScreen] without disk persistence.
 */
object ProcessOtpBus {
    val shared: OtpSessionStore = OtpSessionStore()
}
