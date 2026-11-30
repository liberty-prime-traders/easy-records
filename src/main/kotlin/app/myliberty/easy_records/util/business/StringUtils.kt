package app.myliberty.easy_records.util.business

import app.myliberty.easy_records.util.exceptions.LibertyGenericException
import java.text.Normalizer
import java.util.Optional

object StringUtils {

    fun getValueOrNull(str: Optional<String>?): String? {
        return getValueOrNull(str?.orElse(null))
    }

    fun getValueOrNull(str: String?): String? {
        return if (hasValue(str)) {
            normalize(str!!)
        } else {
            null
        }
    }

    fun dropBlank(strings: Collection<String?>): List<String> {
        return strings.mapNotNull { getValueOrNull(it) }
    }

    fun requireHasValue(str: String?, exceptionMessage: String) {
        getValueOrException(str, exceptionMessage)
    }

    fun getValueOrException(str: String?, exceptionMessage: String): String {
        return getValueOrException(Optional.ofNullable(str), exceptionMessage)
    }

    fun getValueOrException(str: Optional<String>?, exceptionMessage: String): String {
        if (hasValue(str)) {
            return str!!.get().trim()
        }
        throw LibertyGenericException(exceptionMessage)
    }

    fun requireLetterOrDigit(str: String, exceptionMessage: String) {
        if (alphanumericKey(str).isEmpty()) {
            throw LibertyGenericException(exceptionMessage)
        }
    }

    fun hasValue(str: String?): Boolean {
        return hasValue(Optional.ofNullable(str))
    }

    fun hasValue(str: Optional<String>?): Boolean {
        return str != null && str.isPresent && str.get().isNotBlank()
    }

    fun isEquivalent(str1: String?, str2: String?): Boolean {
        if (str1.isNullOrBlank() && str2.isNullOrBlank()) {
            return true
        }
        if (str1.isNullOrBlank() && !str2.isNullOrBlank()) {
            return false
        }
        if (!str1.isNullOrBlank() && str2.isNullOrBlank()) {
            return false
        }
        val normalizedStr1 = normalizeForComparison(str1!!)
        val normalizedStr2 = normalizeForComparison(str2!!)
        return normalizedStr1 == normalizedStr2
    }

    fun normalize(str: String): String {
        return str.replace("\u00A0", " ")
            .trim()
            .replace("\\s+".toRegex(), " ")
    }

    // Free text such as sale notes: spaces collapse within a line, but the line breaks the user typed stay.
    fun normalizeMultiline(str: String): String {
        return str.replace("\u00A0", " ")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .lines()
            .joinToString("\n") { line -> line.trim().replace("[ \t]+".toRegex(), " ") }
            .trim()
    }

    fun getMultilineValueOrNull(str: String?): String? {
        return if (hasValue(str)) normalizeMultiline(str!!) else null
    }

    fun useMultilineIfProvided(optional: Optional<String>?, existing: String?): String? {
        if (optional == null) {
            return existing
        }
        return optional.map { getMultilineValueOrNull(it) }.orElse(null)
    }

    fun normalizeForComparison(str: String): String {
        return normalize(str)
            .replace("\\s+".toRegex(), "")
            .lowercase()
    }

    fun alphanumericKey(str: String): String {
        return Normalizer.normalize(str, Normalizer.Form.NFKC)
            .filter { it.isLetterOrDigit() }
            .lowercase()
    }

    // Two blank names are not equivalent: the caller must reject an empty key, never match it
    fun isEquivalentOnAlphanumerics(str1: String?, str2: String?): Boolean {
        if (str1.isNullOrBlank() || str2.isNullOrBlank()) {
            return false
        }
        val alphanumericKey1 = alphanumericKey(str1)
        return alphanumericKey1.isNotEmpty() && alphanumericKey1 == alphanumericKey(str2)
    }

    fun useIfProvided(optional: Optional<String>?, existing: String?): String? {
        if (optional == null) {
            return existing
        }
        return optional.map { getValueOrNull(it) }.orElse(null)
    }
}
