package site.sangyong.zhixu.core.util

import site.sangyong.zhixu.core.platform.platformCurrentEpochMillis
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

private const val MAX_SAFE_JSON_INT = 9007199254740991L
private val STRICT_JSON_NUMBER_REGEX = Regex("^[+-]?(?:\\d+(?:\\.\\d+)?|\\.\\d+)(?:[eE][+-]?\\d+)?$")

/**
 * Pure-Kotlin host extractor (KMP-safe replacement for java.net.URI(url).host).
 */
fun extractUrlHost(url: String): String {
    val trimmed = url.trim()
    val schemeIdx = trimmed.indexOf("://")
    if (schemeIdx < 0) return trimmed
    val afterScheme = trimmed.substring(schemeIdx + 3)
    if (afterScheme.isEmpty()) return trimmed
    val endIdx = afterScheme.indexOfAny(charArrayOf('/', '?', '#')).let { if (it < 0) afterScheme.length else it }
    val authority = afterScheme.substring(0, endIdx)
    val withoutUserInfo = authority.substringAfterLast('@')
    if (withoutUserInfo.isEmpty()) return trimmed
    return if (withoutUserInfo.startsWith("[")) {
        val close = withoutUserInfo.indexOf(']')
        if (close > 0) withoutUserInfo.substring(0, close + 1) else withoutUserInfo
    } else {
        withoutUserInfo.substringBefore(':').ifBlank { trimmed }
    }
}

/**
 * Pure-Kotlin UTF-16 code-point count (counts valid surrogate pairs as 1 scalar).
 */
fun unicodeCodePointLength(text: String): Int {
    var count = 0
    var i = 0
    while (i < text.length) {
        val ch = text[i]
        i += if (ch.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()) 2 else 1
        count++
    }
    return count
}

/**
 * Pure-Kotlin check for disallowed control chars, line/paragraph separators, and lone surrogates.
 * Valid surrogate pairs (e.g. emoji) are allowed.
 */
fun containsDisallowedUnicodeControl(text: String, allowNewline: Boolean = false): Boolean {
    var i = 0
    while (i < text.length) {
        val ch = text[i]
        val code = ch.code
        if (ch.isHighSurrogate()) {
            if (i + 1 < text.length && text[i + 1].isLowSurrogate()) {
                i += 2
                continue
            }
            return true
        }
        if (ch.isLowSurrogate()) return true
        val isCtrl = if (allowNewline) {
            code in 0x00..0x09 || code in 0x0B..0x1F || code in 0x7F..0x9F
        } else {
            code in 0x00..0x1F || code in 0x7F..0x9F
        }
        if (isCtrl || code == 0x2028 || code == 0x2029) return true
        i++
    }
    return false
}

/**
 * Pure-Kotlin exact safe-integer range parser replacing java.math.BigDecimal.
 * Validates that a raw JSON numeric literal is finite and within [-9007199254740991, 9007199254740991].
 */
fun parseStrictSafeJsonNumber(raw: String): Pair<Double, String>? {
    if (!STRICT_JSON_NUMBER_REGEX.matches(raw)) return null
    val d = raw.toDoubleOrNull() ?: return null
    if (!d.isFinite()) return null
    if (!isExactDecimalWithinSafeIntRange(raw)) return null
    return d to raw
}

private fun isExactDecimalWithinSafeIntRange(raw: String): Boolean {
    var s = raw
    if (s.startsWith("+") || s.startsWith("-")) s = s.substring(1)
    val eIdx = s.indexOfAny(charArrayOf('e', 'E'))
    val mantissa = if (eIdx >= 0) s.substring(0, eIdx) else s
    val exp = if (eIdx >= 0) s.substring(eIdx + 1).toLongOrNull() ?: return false else 0L

    val dotIdx = mantissa.indexOf('.')
    val digits = if (dotIdx >= 0) mantissa.removeRange(dotIdx, dotIdx + 1) else mantissa
    val fracLen = if (dotIdx >= 0) (mantissa.length - dotIdx - 1).toLong() else 0L

    val trimmedDigits = digits.trimStart('0')
    if (trimmedDigits.isEmpty()) return true // 0 is always in range

    val scale = exp - fracLen // value = trimmedDigits * 10^scale
    // Number of integer digits (floor(log10(value)) + 1)
    val intDigitCount = trimmedDigits.length.toLong() + scale
    if (intDigitCount <= 0L) return true // |value| < 1
    if (intDigitCount < 16L) return true // < 10^15 < 9007199254740991
    if (intDigitCount > 16L) return false // >= 10^16 > 9007199254740991

    // Exactly 16 integer digits: reconstruct integer part and check fractional part
    val intPartStr = if (scale >= 0) {
        trimmedDigits + "0".repeat(scale.toInt())
    } else {
        val cut = (trimmedDigits.length + scale).toInt()
        trimmedDigits.substring(0, cut)
    }
    val intPart = intPartStr.toLongOrNull() ?: return false
    if (intPart < MAX_SAFE_JSON_INT) return true
    if (intPart > MAX_SAFE_JSON_INT) return false
    // intPart == MAX_SAFE_JSON_INT: valid only if fractional digits are all zero
    val hasNonZeroFrac = if (scale < 0) {
        val cut = (trimmedDigits.length + scale).toInt()
        trimmedDigits.substring(cut).any { it != '0' }
    } else {
        false
    }
    return !hasNonZeroFrac
}

/**
 * Pure-Kotlin US-locale fixed-2-decimal formatter (strips trailing zeros & dot).
 */
fun formatFixed2Trimmed(value: Double): String {
    if (!value.isFinite()) return value.toString()
    val sign = if (value < 0.0) "-" else ""
    val scaled = (abs(value) * 100.0).roundToLong()
    if (scaled == 0L) return "0"
    val whole = scaled / 100L
    val frac = (scaled % 100L).toInt()
    return when {
        frac == 0 -> "$sign$whole"
        frac % 10 == 0 -> "$sign$whole.${frac / 10}"
        else -> "$sign$whole.${frac.toString().padStart(2, '0')}"
    }
}

/**
 * Pure-Kotlin scientific notation formatter matching "%.2e" (e.g. "1.25e+06").
 */
fun formatScientific2(value: Double): String {
    if (!value.isFinite()) return value.toString()
    if (value == 0.0) return "0.00e+00"
    val sign = if (value < 0.0) "-" else ""
    val absVal = abs(value)
    var exp = floor(log10(absVal)).toInt()
    var mantissa = absVal / 10.0.pow(exp)
    var scaled = (mantissa * 100.0).roundToLong()
    if (scaled >= 1000L) {
        scaled /= 10L
        exp += 1
    }
    val whole = scaled / 100L
    val frac = (scaled % 100L).toString().padStart(2, '0')
    val expSign = if (exp >= 0) "+" else "-"
    val expAbs = abs(exp).toString().padStart(2, '0')
    return "$sign$whole.${frac}e$expSign$expAbs"
}

/**
 * Temporary Phase 0 clock wrapper (replaced by expect/actual in Phase 1).
 */
fun currentEpochMillis(): Long = platformCurrentEpochMillis()
