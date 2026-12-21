package com.wifilink.app.net

import java.nio.charset.StandardCharsets
import java.util.Locale

sealed class QrFind {
    data class Usable(val spec: NetworkSpec) : QrFind()
    data class Damaged(val issue: Issue) : QrFind()
    data class Unsupported(val kind: Kind) : QrFind()

    enum class Issue {
        NOT_WIFI, BROKEN, NO_NAME, NAME_TOO_LONG,
        NO_SECRET, SECRET_TOO_SHORT, SECRET_TOO_LONG
    }

    enum class Kind { WEP, ENTERPRISE, UNKNOWN }
}

/**
 * Reads the common Wi-Fi QR format:
 * WIFI:T:WPA;S:name;P:password;H:true;;
 *
 * Implemented as a small field scanner: a backslash always protects the next
 * character, so escaped semicolons/colons inside a value stay inside that value.
 */
object QrInspector {

    private const val PREFIX = "WIFI:"
    private const val MAX_NAME_BYTES = 32

    fun inspect(raw: String?): QrFind {
        val text = raw?.trim()
        if (text.isNullOrEmpty() || !text.startsWith(PREFIX, ignoreCase = true)) {
            return QrFind.Damaged(QrFind.Issue.NOT_WIFI)
        }

        val fields = LinkedHashMap<String, String>()
        val key = StringBuilder()
        val value = StringBuilder()
        var inValue = false
        var i = PREFIX.length

        while (i < text.length) {
            val c = text[i]
            if (c == '\\') {
                if (i + 1 >= text.length) return QrFind.Damaged(QrFind.Issue.BROKEN)
                if (inValue) value.append(c).append(text[i + 1]) else key.append(c).append(text[i + 1])
                i += 2
                continue
            }
            if (!inValue) {
                when (c) {
                    ':' -> inValue = true
                    ';' -> if (key.isNotEmpty()) return QrFind.Damaged(QrFind.Issue.BROKEN)
                    else -> key.append(c)
                }
            } else if (c == ';') {
                store(fields, key, value)
                key.setLength(0)
                value.setLength(0)
                inValue = false
            } else {
                value.append(c)
            }
            i++
        }
        if (inValue) {
            store(fields, key, value)
        } else if (key.isNotBlank()) {
            return QrFind.Damaged(QrFind.Issue.BROKEN)
        }

        val name = unescape(fields["S"])
        if (name.isNullOrEmpty()) return QrFind.Damaged(QrFind.Issue.NO_NAME)
        if (name.toByteArray(StandardCharsets.UTF_8).size > MAX_NAME_BYTES) {
            return QrFind.Damaged(QrFind.Issue.NAME_TOO_LONG)
        }

        val secret = unescape(fields["P"])
        val concealed = unescape(fields["H"])?.trim()?.equals("true", ignoreCase = true) == true
        val type = unescape(fields["T"])?.trim()?.uppercase(Locale.ROOT).orEmpty()

        return when {
            type.contains("EAP") -> QrFind.Unsupported(QrFind.Kind.ENTERPRISE)
            type.startsWith("WEP") -> QrFind.Unsupported(QrFind.Kind.WEP)
            type == "NOPASS" || type == "NONE" || type == "OPEN" ->
                QrFind.Usable(NetworkSpec(name, null, Protection.NONE, concealed))

            // No T field: open when there is no password, otherwise the older WPA2 form.
            type.isEmpty() -> if (secret.isNullOrEmpty()) {
                QrFind.Usable(NetworkSpec(name, null, Protection.NONE, concealed))
            } else {
                checkSecret(name, secret, Protection.WPA2, concealed, byBytes = false)
            }

            type == "SAE" || type.startsWith("WPA3") ->
                checkSecret(name, secret, Protection.WPA3, concealed, byBytes = true)

            type.startsWith("WPA") ->
                checkSecret(name, secret, Protection.WPA2, concealed, byBytes = false)

            else -> QrFind.Unsupported(QrFind.Kind.UNKNOWN)
        }
    }

    private fun store(fields: MutableMap<String, String>, key: StringBuilder, value: StringBuilder) {
        val k = key.toString().trim().uppercase(Locale.ROOT)
        if (k.isNotEmpty() && !fields.containsKey(k)) fields[k] = value.toString()
    }

    private fun checkSecret(
        name: String,
        secret: String?,
        protection: Protection,
        concealed: Boolean,
        byBytes: Boolean
    ): QrFind {
        if (secret.isNullOrEmpty()) return QrFind.Damaged(QrFind.Issue.NO_SECRET)
        val oversized = if (byBytes) {
            secret.toByteArray(StandardCharsets.UTF_8).size > 63
        } else {
            secret.length > 63
        }
        if (oversized) return QrFind.Damaged(QrFind.Issue.SECRET_TOO_LONG)
        if (protection == Protection.WPA2 && secret.length < 8) {
            return QrFind.Damaged(QrFind.Issue.SECRET_TOO_SHORT)
        }
        return QrFind.Usable(NetworkSpec(name, secret, protection, concealed))
    }

    private fun unescape(raw: String?): String? {
        if (raw == null) return null
        var text = raw
        if (text.length >= 2 && text.first() == '"' && text.last() == '"') {
            // Only strip the quotes when the closing one is not itself escaped.
            var slashes = 0
            var p = text.length - 2
            while (p >= 0 && text[p] == '\\') { slashes++; p-- }
            if (slashes % 2 == 0) {
                text = text.substring(1, text.length - 1)
            }
        }
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            if (text[i] == '\\' && i + 1 < text.length) {
                out.append(text[i + 1])
                i += 2
            } else {
                out.append(text[i])
                i++
            }
        }
        return out.toString()
    }
}
