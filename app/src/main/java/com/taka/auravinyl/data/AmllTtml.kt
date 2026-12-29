package com.taka.auravinyl.data

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/** AMLL's absolute-time TTML subset. Only the visible lead vocal owns word ranges. */
internal object AmllTtml {
    private const val MAX_TIME = 86_400_000L
    private const val TTML = "http://www.w3.org/ns/ttml"
    private val clock = Regex("""(?:(?:(\d{1,2}):)?(\d{1,3}):)?(\d{1,5})(?:\.(\d{1,3}))?""")

    private fun time(value: String?): Long? {
        val s = value?.trim() ?: return null
        if (s.endsWith("ms")) {
            val ms = s.dropLast(2)
            return ms.takeIf { it.length in 1..8 && it.all { c -> c in '0'..'9' } }
                ?.toLong()?.takeIf { it <= MAX_TIME }
        }
        if (s.endsWith("s") && ':' in s) return null
        val (h, m, sec, fraction) = clock.matchEntire(s.removeSuffix("s"))?.destructured ?: return null
        val minutes = m.toLongOrNull() ?: 0L
        val seconds = sec.toLong()
        if ((h.isNotEmpty() && minutes >= 60) || (m.isNotEmpty() && seconds >= 60)) return null
        val total = ((h.toLongOrNull() ?: 0L) * 3600 + minutes * 60 + seconds) * 1000
        return (total + fraction.padEnd(3, '0').toInt()).takeIf { it <= MAX_TIME }
    }

    fun parse(raw: String, durationMs: Long): List<LyricLine> {
        if (raw.length !in 1..1_048_576 || raw.contains("<!DOCTYPE", ignoreCase = true) ||
            raw.contains("<!ENTITY", ignoreCase = true)) return emptyList()
        return try {
            val xml = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
            if (xml.getFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL)) return emptyList()
            xml.setInput(raw.reader())
            Reader(xml).read(durationMs)
        } catch (_: Exception) {
            // A broken remote file must not suppress the other source. Never log its text.
            emptyList()
        }
    }

    private class Reader(private val xml: XmlPullParser) {
        private var tags = 0
        private var paragraphs = 0
        private var spans = 0
        private val lines = mutableListOf<LyricLine>()

        private fun next(): Int {
            val event = xml.next()
            if (event == XmlPullParser.START_TAG) {
                require(++tags <= 50_000 && xml.depth <= 32 && xml.attributeCount <= 32)
                if (xml.name == "span") require(++spans <= 16_000)
            }
            return event
        }

        // The AMLL exporter may reset the default namespace on div. A role such
        // as x-bg, x-translation or x-roman applies to the entire subtree.
        private fun vocal(): Boolean {
            if (xml.namespace !in listOf("", TTML)) return false
            for (i in 0 until xml.attributeCount) {
                if (xml.getAttributeName(i) == "role" &&
                    xml.getAttributeValue(i) !in listOf("lyrics", "x-lyrics", "main")) return false
            }
            return true
        }

        private fun skip() {
            val depth = xml.depth
            while (true) {
                when (next()) {
                    XmlPullParser.END_TAG -> if (xml.depth == depth) return
                    XmlPullParser.END_DOCUMENT -> error("Incomplete TTML")
                }
            }
        }

        fun read(durationMs: Long): List<LyricLine> {
            require(next() == XmlPullParser.START_TAG && xml.name == "tt" && vocal())
            var body = false
            while (next() != XmlPullParser.END_TAG) {
                when (xml.eventType) {
                    XmlPullParser.START_TAG -> if (xml.name == "body" && vocal()) {
                        require(!body)
                        body = true
                        section()
                    } else skip()
                    XmlPullParser.END_DOCUMENT -> error("Incomplete TTML")
                }
            }
            require(next() == XmlPullParser.END_DOCUMENT)
            if (durationMs in 1..MAX_TIME && lines.any { (it.endMs ?: it.timeMs) > durationMs + 2500L })
                return emptyList()

            // Only one line can be shown. At a duet handoff, leave the outgoing
            // line intact but never count a word that cannot finish on screen.
            return lines.mapIndexed { i, line ->
                val next = lines.getOrNull(i + 1)?.timeMs ?: MAX_TIME
                if (line.words.isEmpty() || line.words.last().endMs <= next) line
                else line.copy(words = line.words.takeWhile { it.endMs <= next })
            }
        }

        private fun section() {
            while (next() != XmlPullParser.END_TAG) {
                when (xml.eventType) {
                    XmlPullParser.START_TAG -> when {
                        !vocal() -> skip()
                        xml.name == "div" -> section()
                        xml.name == "p" -> {
                            require(++paragraphs <= 2_000)
                            val start = time(xml.getAttributeValue("", "begin"))
                            val end = time(xml.getAttributeValue("", "end"))
                            if (start == null || end == null || end <= start) {
                                skip()
                                continue
                            }
                            val line = Paragraph(start, end).read() ?: continue
                            val prev = lines.lastOrNull()
                            require(prev == null || line.timeMs >= prev.timeMs)
                            if (prev?.timeMs != line.timeMs) lines += line
                        }
                        else -> skip()
                    }
                    XmlPullParser.END_DOCUMENT -> error("Incomplete TTML")
                }
            }
        }

        private inner class Paragraph(val start: Long, val end: Long) {
            private val text = StringBuilder()
            private val words = mutableListOf<TimedWord>()
            private var tokenCount = 0

            fun read(): LyricLine? {
                content()
                val left = text.indexOfFirst { !it.isWhitespace() }
                if (left < 0) return null
                val visible = text.substring(left).trimEnd()
                val aligned = if (left == 0) words else words.map {
                    it.copy(from = it.from - left, until = it.until - left)
                }
                return LyricLine(start, visible, words = aligned, endMs = end)
            }

            private fun content() {
                while (next() != XmlPullParser.END_TAG) {
                    when (xml.eventType) {
                        XmlPullParser.START_TAG -> when {
                            !vocal() -> skip()
                            xml.name == "span" -> span()
                            xml.name == "br" -> { text.append(' '); skip() }
                            else -> skip()
                        }
                        XmlPullParser.TEXT -> {
                            val value = xml.text
                            // Ignore XML pretty-print indentation between adjacent CJK spans.
                            if ('\n' !in value || value.isNotBlank()) text.append(value.replace('\n', ' '))
                        }
                        XmlPullParser.END_DOCUMENT -> error("Incomplete TTML")
                    }
                    require(text.length <= 4096)
                }
            }

            private fun span() {
                val begin = xml.getAttributeValue("", "begin")
                val finish = xml.getAttributeValue("", "end")
                if (begin == null && finish == null) return content()
                val id = ++tokenCount
                require(id <= 256)
                var from = text.length
                content()
                // Nested timing belongs only to the innermost explicit spans.
                if (id != tokenCount) return
                val a = time(begin) ?: return
                val b = time(finish) ?: return
                if (a < (words.lastOrNull()?.endMs ?: start) || b <= a || b > end) return
                var until = text.length
                while (from < until && text[from].isWhitespace()) from++
                while (until > from && text[until - 1].isWhitespace()) until--
                if (from < until) words += TimedWord(a, b, from, until)
            }
        }
    }
}
