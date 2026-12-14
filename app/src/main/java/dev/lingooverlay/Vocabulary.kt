package dev.lingooverlay

import java.text.Normalizer

private val word = Regex("""[\p{L}\p{M}\p{N}]+(?:['’-][\p{L}\p{M}\p{N}]+)*""")
private val marks = Regex("\\p{M}+")
private fun sounds(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD)
    .replace(marks, "").replace("ph", "p").replace("f", "p").replace("v", "b")
    .replace("qu", "k").replace("ck", "k").replace("sh", "sy").replace("z", "s")

private fun similarity(a: String, b: String): Double {
    if (a == b) return 1.0
    val row = IntArray(b.length + 1) { it }
    a.forEachIndexed { i, x ->
        var diagonal = row[0]
        row[0] = i + 1
        b.forEachIndexed { j, y ->
            val above = row[j + 1]
            row[j + 1] = minOf(above + 1, row[j] + 1, diagonal + if (x == y) 0 else 1)
            diagonal = above
        }
    }
    return 1.0 - row.last().toDouble() / maxOf(a.length, b.length)
}

internal fun matchScore(a: String, b: String) =
    0.5 * similarity(a, b) + 0.5 * similarity(sounds(a), sounds(b))

/** An optional local spelling dictionary. Each entry can include an explicit heard form. */
class Vocabulary(input: String) {
    private data class Term(val preferred: String, val key: String, val alias: Boolean)
    private val groups = input.take(1500).split(',', '\n').take(40).flatMap { entry ->
        val forms = entry.split('=', limit = 2).map { it.trim() }
        if (forms.first().length !in 1..50) emptyList() else forms.mapIndexedNotNull { i, form ->
            if (form.length !in 1..50) null else Term(forms.first(), form.lowercase(), i > 0)
        }
    }.groupBy { it.key }.values.flatMap { entries ->
        // A spelling assigned to two names cannot be a reliable fuzzy candidate.
        if (entries.map { it.preferred }.distinct().size > 1) entries.map { it.copy(alias = true) }
        else entries
    }.groupBy { word.findAll(it.key).count() }.filterKeys { it in 1..5 }.toSortedMap(reverseOrder())

    private fun best(heard: String, terms: List<Term>): String? {
        val scores = terms.mapNotNull { term ->
            val score = when {
                heard == term.key -> 1.0
                term.alias -> return@mapNotNull null
                minOf(heard.length, term.key.length) < 5 -> return@mapNotNull null
                kotlin.math.abs(heard.length - term.key.length) > 2 -> return@mapNotNull null
                else -> matchScore(heard, term.key)
            }
            term.preferred to score
        }.groupBy({ it.first }, { it.second }).mapValues { it.value.max() }
        val winner = scores.maxByOrNull { it.value } ?: return null
        if (winner.value < 0.88) return null
        val margin = if (winner.value == 1.0) 0.0001 else 0.04
        if (scores.any { it.key != winner.key && winner.value - it.value < margin }) return null
        return winner.key
    }

    fun correct(text: String): String {
        if (groups.isEmpty()) return text
        val tokens = word.findAll(text).toList()
        val result = StringBuilder()
        var cursor = 0
        var i = 0
        while (i < tokens.size) {
            val start = tokens[i].range.first
            for ((count, terms) in groups) {
                if (i + count > tokens.size) continue
                val end = tokens[i + count - 1].range.last + 1
                if (end - start > 52) continue
                val heard = text.substring(start, end)
                if (heard.split(' ').any { !word.matches(it) }) continue
                val replacement = best(heard.lowercase(), terms) ?: continue
                result.append(text, cursor, start).append(replacement)
                cursor = end
                i += count - 1
                break
            }
            i++
        }
        return result.append(text, cursor, text.length).toString()
    }
}
