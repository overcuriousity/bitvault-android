package org.overcuriousity.bitvault.share

import okhttp3.HttpUrl

/**
 * Which typed text may go to `/api/v1/lookup`: only what bitvault itself would read as a paste
 * address (`words::link_words` and `words::parse_typed` in bitvault's `src/domain/words.rs`).
 * Anything else is never sent, so text meant for a Secret paste does not reach the server in
 * plain form; it goes straight to the share flow.
 */

/** The BIP39 English list, alphabetical; a Java resource so unit tests read it too. The path is absolute: R8 may rename this class. */
object Bip39 {
    val words: List<String> by lazy {
        val stream = Bip39::class.java.getResourceAsStream("/org/overcuriousity/bitvault/share/bip39-english.txt") ?: error("BIP39 word list missing")
        stream.bufferedReader(Charsets.UTF_8).useLines { lines -> lines.map { it.trim() }.filter { it.isNotEmpty() }.toList() }
    }
}

/** As in bitvault: a prefix must have at least this many letters. */
private const val PREFIX_LEN = 4

/** Three words of at most eight letters, with room for separators and spaces around them. */
private const val MAX_TYPED = 64

/** The longest text still read as a link to a paste. */
private const val MAX_LINK = 512

/**
 * The trimmed text to send to lookup, or null to skip lookup and create. `ownHosts` are this
 * server's hosts, each with its port when the address has one (see [hostKey]).
 */
fun lookupText(text: String, ownHosts: Set<String>): String? {
    val t = text.trim()
    if (t.isEmpty() || utf8(t) > MAX_LINK) return null
    val typed = linkWords(t, ownHosts) ?: t
    if (utf8(typed) > MAX_TYPED) return null
    return if (parseTyped(typed)) t else null
}

/** `host`, or `host:port` when the port is not the scheme's default; IPv6 in brackets. */
fun hostKey(url: HttpUrl): String {
    val host = if (':' in url.host) "[${url.host}]" else url.host
    return if (url.port == HttpUrl.defaultPort(url.scheme)) host else "$host:${url.port}"
}

private fun utf8(s: String) = s.toByteArray(Charsets.UTF_8).size

/** Mirrors `link_words`: the path segment of a link to one of `hosts`, if it is strict words. */
private fun linkWords(text: String, hosts: Set<String>): String? {
    if (text.any { it.isWhitespace() }) return null
    val scheme = listOf("https://", "http://").firstOrNull { text.startsWith(it, ignoreCase = true) }
    val rest = text.substring(scheme?.length ?: 0)
    val slash = rest.indexOf('/')
    if (slash <= 0) return null
    val host = rest.substring(0, slash)
    if (hosts.none { it.equals(host, ignoreCase = true) }) return null
    val path = rest.substring(slash + 1).split('?', '#').first()
    val segment = path.removeSuffix("/")
    val shaped = segment.all { it in 'a'..'z' || it in 'A'..'Z' || it == '-' }
    return if (shaped && parse(segment, joined = false)) segment else null
}

private fun parseTyped(input: String): Boolean = parse(input, joined = true)

/** Mirrors `parse_with`: three words, or (typed) one or two parts read as three joined words. */
private fun parse(input: String, joined: Boolean): Boolean {
    val parts = input.lowercase()
        .map { if (it.isWhitespace() || it == '-') ' ' else it }
        .joinToString("")
        .split(' ')
        .filter { it.isNotEmpty() }
    return when {
        parts.size == 3 -> parts.all { findIn(it) != null }
        joined && parts.size in 1..2 -> readings(parts, 0) > 0
        else -> false
    }
}

/**
 * How many ways `parts` read as exactly three words (each part one word, in full or as a prefix,
 * or two or three whole words run together). when more than one reading fits, the server
 * decides: through /lookup it answers 404 and the app creates a paste. Any reading is enough to ask.
 */
private fun readings(parts: List<String>, done: Int): Int {
    if (parts.isEmpty()) return if (done == 3) 1 else 0
    if (done >= 3) return 0
    val part = parts.first()
    val rest = parts.drop(1)
    var n = 0
    if (findIn(part) != null) n += readings(rest, done + 1)
    for (count in 2..(3 - done)) {
        n += wholeWords(part, count) * readings(rest, done + count)
    }
    return n
}

/** How many ways `s` reads as exactly `count` whole words (three to eight letters each). */
private fun wholeWords(s: String, count: Int): Int {
    if (count == 0) return if (s.isEmpty()) 1 else 0
    if (s.length < 3 * count || s.length > 8 * count) return 0
    var n = 0
    for (len in 3..minOf(8, s.length)) {
        if (Bip39.words.binarySearch(s.substring(0, len)) >= 0) n += wholeWords(s.substring(len), count - 1)
    }
    return n
}

/** Mirrors `find_in`: the index of the word `part` spells in full or uniquely begins. */
private fun findIn(part: String): Int? {
    val list = Bip39.words
    val exact = list.binarySearch(part)
    if (exact >= 0) return exact
    val start = -exact - 1
    val fits = list.subList(start, list.size).takeWhile { it.startsWith(part) }.size
    return if (fits == 1 && part.length >= PREFIX_LEN) start else null
}
