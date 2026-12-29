package com.taka.auravinyl.data

import kotlin.math.abs

/** Reader for the restricted scalar/list layout emitted by LRCLIB's lyricsfile serializer.
 * Never evaluate YAML tags, aliases, or embedded objects. Unsupported files use regular LRC. */
internal object LrclibWords {
    private const val MAX_FILE = 1_048_576
    private const val MAX_LINES = 2_000
    private const val MAX_WORDS = 16_000
    private const val MAX_TIME = 86_400_000L
    private val separators = Regex("""[\s\p{P}]+""")
    private val guestSuffix = Regex(
        """^(.+?)\s*[(（\[]\s*(?:with|feat(?:uring)?\.?|ft\.?)\s+([^()（）\[\]]+)\s*[)）\]]$""",
        RegexOption.IGNORE_CASE
    )
    private val version = Regex(
        """\b(?:live|acoustic|instrumental|remix|edit|remaster(?:ed)?|version|mix|karaoke|unplugged|cover)\b|现场|現場|伴奏|翻唱|混音""",
        RegexOption.IGNORE_CASE
    )
    private val creditSeparator = Regex(
        """\s*(?:[,，、·;/；／]|(?<=[a-zA-Z0-9]{2})&(?=[a-zA-Z0-9]{2})|\s+(?:feat(?:uring)?\.?|ft\.?|with|&|×)\s+)\s*""", RegexOption.IGNORE_CASE
    )
    // A bare slash usually separates artists, but short signed names like AC/DC
    // should be queried as written. Never match their first half alone.
    private val signedName = Regex("""(?<![\p{L}\p{N}])[A-Za-z]{2}/[A-Za-z]{2}(?![\p{L}\p{N}])""")
    private fun normalize(s: String) = s.lowercase().replace(separators, " ").trim()

    private fun splitCredits(value: String): List<String> {
        val locked = signedName.findAll(value).map { it.range }.toList()
        val parts = mutableListOf<String>()
        var next = 0
        for (boundary in creditSeparator.findAll(value)) {
            if (locked.any { boundary.range.first in it }) continue
            value.substring(next, boundary.range.first).trim().takeIf { it.isNotEmpty() }?.let(parts::add)
            next = boundary.range.last + 1
        }
        value.substring(next).trim().takeIf { it.isNotEmpty() }?.let(parts::add)
        return parts
    }
    private fun suffix(s: String) = guestSuffix.matchEntire(s.trim())
        ?.takeUnless { version.containsMatchIn(it.groupValues[2]) }

    fun credits(title:String, artist:String):Set<String> =
        (splitCredits(artist) + splitCredits(suffix(title)?.groupValues?.get(2).orEmpty())).toSet()
    fun primaryArtist(artist: String) = splitCredits(artist).firstOrNull().orEmpty()
    fun searchTitle(title: String) = (suffix(title)?.groupValues?.get(1) ?: title).trim()

    private data class Identity(val title: String, val primary: String, val guests: Set<String>)
    private fun identity(title: String, artist: String): Identity {
        val feature = suffix(title)
        val artists = splitCredits(artist)
        val guests = artists.drop(1) + splitCredits(feature?.groupValues?.get(2).orEmpty())
        return Identity(normalize(feature?.groupValues?.get(1) ?: title),
            normalize(artists.firstOrNull().orEmpty()), guests.map(::normalize).filter(String::isNotBlank).toSet())
    }

    // Only a trailing guest credit may move between title and performer. Distinct
    // named guests, other artists and alternate versions cannot lend a word clock.
    fun matches(title: String, artist: String, album: String, durationMs: Long,
                track: String, performer: String, record: String, seconds: Double): Boolean {
        val a = identity(title, artist)
        val b = identity(track, performer)
        if (a.title.isBlank() || a.title != b.title || a.primary.isBlank() || a.primary != b.primary) return false
        if (a.guests.isNotEmpty() && b.guests.isNotEmpty() && a.guests != b.guests) return false
        if (durationMs > 0 && seconds > 0) return abs(seconds * 1000 - durationMs) <= 2500
        return album.isNotBlank() && album.trim().equals(record.trim(), ignoreCase = true)
    }

    private class Entry(val text: String?) {
        var start: Long? = null
        var end: Long? = null
        val words = mutableListOf<Entry>()

        fun timing(field: String): Boolean {
            val time = field.substringAfter(':').trim().toLongOrNull() ?: -1L
            when {
                field.startsWith("start_ms:") && start == null -> start = time
                field.startsWith("end_ms:") && end == null -> end = time
                else -> return false
            }
            return true
        }

        // Consume exactly the visible original, in order. Only whitespace can be
        // omitted between word tokens. Never search ahead for a repeated word.
        fun ranges(original: String, lineStart: Long, lineEnd: Long?): List<TimedWord> {
            var cursor = 0
            val result = ArrayList<TimedWord>(words.size)
            for ((i, word) in words.withIndex()) {
                val token = word.text?.trim() ?: return emptyList()
                val begin = word.start ?: return emptyList()
                val limit = if (i < words.lastIndex) words[i + 1].start ?: return emptyList() else lineEnd
                val finish = word.end ?: limit ?: return emptyList()
                if (begin < lineStart || begin >= finish || finish > (limit ?: MAX_TIME) ||
                    finish > (lineEnd ?: MAX_TIME)) return emptyList()
                while (cursor < original.length && original[cursor].isWhitespace()) cursor++
                if (token.isEmpty() || !original.startsWith(token, cursor)) return emptyList()
                val until = cursor + token.length
                if (until < original.length && original[until].isLowSurrogate()) return emptyList()
                result += TimedWord(begin, finish, cursor, until)
                cursor = until
            }
            return if (cursor == original.length) result else emptyList()
        }
    }

    fun parse(raw: String, durationMs: Long = 0L, sanitize: (String) -> String = { it.trim() }): List<LyricLine> {
        if (raw.length !in 1..MAX_FILE) return emptyList()
        val lines = mutableListOf<LyricLine>()
        var indent: Int? = null
        var current: Entry? = null
        var inWords = false
        var count = 0
        fun emit(): Boolean {
            val line = current ?: return true
            val text = sanitize(line.text ?: return false)
            if (text.isEmpty()) return true
            val start = line.start ?: return false
            if (start !in 0L..MAX_TIME || start < (lines.lastOrNull()?.timeMs ?: 0L) ||
                (durationMs > 0 && start > durationMs + 2500) || lines.size >= MAX_LINES) return false
            val end = line.end
            if (end != null && (end <= start || end > MAX_TIME)) return false
            val original = text.substringBefore('\n').trim()
            val words = line.ranges(original, start, end)
            lines += LyricLine(start, text, words = words, endMs = end ?: words.lastOrNull()?.endMs)
            return true
        }

        for (row in raw.lineSequence().dropWhile { it.trimEnd() != "lines:" }.drop(1)) {
            if (row.isBlank()) continue
            val field = row.trimStart()
            val spaces = row.length - field.length
            if (spaces == 0 && !field.startsWith("- ")) break
            if (row.length > 4096 || spaces > 8) return emptyList()
            val base = indent ?: spaces.also { indent = it }
            when {
                spaces == base && field.startsWith("- text:") -> {
                    if (!emit()) return emptyList()
                    current = Entry(scalar(field.substringAfter(':')))
                    inWords = false
                }
                current == null -> return emptyList()
                spaces == base + 2 && field.trimEnd() == "words:" -> inWords = true
                spaces == base + 2 && !field.startsWith("- ") -> {
                    if (field != "words: []" && !current.timing(field)) return emptyList()
                }
                inWords && spaces in listOf(base + 2, base + 4) && field.startsWith("- text:") -> {
                    if (++count > MAX_WORDS || current.words.size >= 256) return emptyList()
                    current.words += Entry(scalar(field.substringAfter(':')))
                }
                inWords && (spaces == base + 4 || spaces == base + 6) -> {
                    if (current.words.lastOrNull()?.timing(field) != true) return emptyList()
                }
                else -> return emptyList()
            }
        }
        if (!emit() || lines.none { it.words.isNotEmpty() }) return emptyList()
        return lines
    }

    private fun scalar(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return ""
        return when (value.first()) {
            '\'' -> if (value.length >= 2 && value.endsWith('\''))
                value.substring(1, value.lastIndex).replace("''", "'") else null
            '"' -> unquote(value)
            '&', '*', '!', '|', '>', '[', '{', '#' -> null
            else -> value
        }?.takeUnless { s -> s.any { it == '\n' || it == '\r' || it == '\u0000' } }
    }

    private fun unquote(value: String): String? {
        if (value.length < 2 || !value.endsWith('"')) return null
        val result = StringBuilder()
        var i = 1
        while (i < value.lastIndex) {
            val c = value[i++]
            if (c != '\\') {
                if (c == '"') return null
                result.append(c)
                continue
            }
            if (i >= value.lastIndex) return null
            when (val escaped = value[i++]) {
                '"', '\\', '/', ' ' -> result.append(escaped)
                't' -> result.append('\t')
                'x', 'u', 'U' -> {
                    val size = when (escaped) { 'x' -> 2; 'u' -> 4; else -> 8 }
                    if (i + size > value.lastIndex) return null
                    val point = value.substring(i, i + size).toIntOrNull(16) ?: return null
                    if (!Character.isValidCodePoint(point)) return null
                    result.appendCodePoint(point)
                    i += size
                }
                else -> return null
            }
        }
        return result.toString()
    }
}
