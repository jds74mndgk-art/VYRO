package com.nuvio.tv.data.search

import java.text.Normalizer

/** How well a typed text fits a title. Forgives typos, accents, punctuation and missing spaces. */
internal object SearchText {
    const val EXACT = 1.0
    const val STARTS = 0.85
    const val WORDS = 0.75
    const val CONTAINS = 0.65
    private const val TYPO = 0.55
    private const val TYPO_STEP = 0.05
    private const val WITHOUT_ARTICLE = 0.95

    private val marks = Regex("\\p{Mn}+")
    private val apostrophes = Regex("['’`]")
    private val separators = Regex("[^\\p{L}\\p{N}]+")
    private val articles = setOf("the", "a", "an", "de", "het", "een")

    /** Lower case without accents or punctuation, words split by one space. */
    fun normalize(text: String): String = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        .replace(marks, "")
        .replace(apostrophes, "")
        .replace("&", " and ")
        .replace(separators, " ")
        .trim()

    fun isExact(query: String, title: String): Boolean {
        val typed = normalize(query)
        val name = normalize(title)
        return typed.isNotEmpty() && (typed == name || typed.compact() == name.compact())
    }

    /** 0 when the title does not fit at all. */
    fun score(query: String, title: String): Double {
        val typed = normalize(query)
        val name = normalize(title)
        if (typed.isEmpty() || name.isEmpty()) return 0.0
        if (isExact(typed, name)) return EXACT
        val words = name.split(' ')
        val bare = if (words.size > 1 && words.first() in articles) name.substringAfter(' ') else name
        if (typed == bare) return WITHOUT_ARTICLE
        val compact = typed.compact()
        if (name.compact().startsWith(compact) || bare.compact().startsWith(compact)) return STARTS
        val typedWords = typed.split(' ')
        if (typedWords.all { part -> words.any { it.startsWith(part) } }) return WORDS
        if (compact.length >= 3 && name.compact().contains(compact)) return CONTAINS

        val perWord = typedWords.map { part -> words.minOf { edits(part, it) } to allowed(part) }
        val byWord = perWord.takeIf { all -> all.all { (found, most) -> found <= most } }?.sumOf { it.first }
        val joined = minOf(edits(compact, name.compact()), edits(compact, bare.compact()))
            .takeIf { it <= allowed(compact) }
        val typos = listOfNotNull(byWord, joined).minOrNull() ?: return 0.0
        return TYPO - TYPO_STEP * typos
    }

    private fun String.compact() = replace(" ", "")

    private fun allowed(word: String) = when {
        word.length <= 3 -> 0
        word.length <= 6 -> 1
        else -> 2
    }

    /**
     * Changes needed to turn [typed] into the start of [word], since the user may still be typing.
     * Two swapped letters count as one change.
     */
    private fun edits(typed: String, word: String): Int {
        val width = minOf(word.length, typed.length + 2)
        var older = IntArray(width + 1)
        var previous = IntArray(width + 1) { it }
        for (i in 1..typed.length) {
            val current = IntArray(width + 1)
            current[0] = i
            for (j in 1..width) {
                val cost = if (typed[i - 1] == word[j - 1]) 0 else 1
                var best = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
                if (i > 1 && j > 1 && typed[i - 1] == word[j - 2] && typed[i - 2] == word[j - 1]) {
                    best = minOf(best, older[j - 2] + 1)
                }
                current[j] = best
            }
            older = previous
            previous = current
        }
        return previous.min()
    }
}
