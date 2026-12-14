package org.overcuriousity.bitvault.settings

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * The instance URL if the app may talk to it: https anywhere; http only with [allowHttp] and
 * only to loopback, RFC1918 or `.local` hosts. Trims, drops a trailing slash, keeps a path prefix.
 */
fun allowedBaseUrl(url: String, allowHttp: Boolean): HttpUrl? {
    val trimmed = url.trim().trimEnd('/')
    val parsed = trimmed.toHttpUrlOrNull() ?: return null
    if (parsed.query != null || parsed.fragment != null) return null
    return when (parsed.scheme) {
        "https" -> parsed
        "http" -> if (allowHttp && isLocalHost(parsed.host)) parsed else null
        else -> null
    }
}

private fun isLocalHost(host: String): Boolean {
    if (host == "localhost" || host == "::1" || host.endsWith(".local")) return true
    val parts = host.split('.')
    if (parts.size != 4) return false
    val n = parts.map { p -> p.toIntOrNull()?.takeIf { it in 0..255 && p.all(Char::isDigit) } ?: return false }
    return when (n[0]) {
        127, 10 -> true
        172 -> n[1] in 16..31
        192 -> n[1] == 168
        else -> false
    }
}
