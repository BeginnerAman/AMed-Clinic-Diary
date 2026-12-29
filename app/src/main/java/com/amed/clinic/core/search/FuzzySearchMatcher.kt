package com.amed.clinic.core.search

import kotlin.math.min

/**
 * Pure Kotlin typo-tolerant fuzzy matcher for patient names, medicines,
 * father/husband names, villages, and phone numbers.
 */
object FuzzySearchMatcher {

    fun normalize(input: String): String {
        return input.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Returns a relevance score (> 0 if matched, 0 if not matched).
     * Higher score = stronger match.
     */
    fun scoreMatch(queryRaw: String, vararg fieldsRaw: String?): Int {
        val query = normalize(queryRaw)
        if (query.isEmpty()) return 1

        val queryTokens = query.split(' ').filter { it.isNotEmpty() }
        var bestScore = 0

        for (field in fieldsRaw) {
            if (field.isNullOrBlank()) continue
            val normalizedField = normalize(field)
            if (normalizedField.isEmpty()) continue

            val score = when {
                normalizedField == query -> 100
                normalizedField.startsWith(query) -> 90
                normalizedField.contains(query) -> 75
                else -> tokenScore(queryTokens, normalizedField)
            }
            if (score > bestScore) bestScore = score
        }

        // Support multi-token matches spanning across different fields (e.g. "Ramesh Rampur").
        if (bestScore == 0 && queryTokens.size > 1) {
            val combined = normalize(fieldsRaw.filterNotNull().joinToString(" "))
            if (combined.isNotEmpty()) {
                bestScore = tokenScore(queryTokens, combined)
            }
        }

        return bestScore
    }

    fun matches(queryRaw: String, vararg fieldsRaw: String?): Boolean {
        return scoreMatch(queryRaw, *fieldsRaw) > 0
    }

    private fun tokenScore(queryTokens: List<String>, targetNormalized: String): Int {
        val targetTokens = targetNormalized.split(' ').filter { it.isNotEmpty() }
        if (targetTokens.isEmpty()) return 0

        var matchedCount = 0
        var totalQuality = 0

        for (qTok in queryTokens) {
            val maxAllowedDistance = when {
                qTok.length <= 3 -> 0
                qTok.length <= 5 -> 1
                else -> 2
            }

            var bestTokenMatch = 0
            for (tTok in targetTokens) {
                val quality = when {
                    tTok == qTok -> 60
                    tTok.startsWith(qTok) -> 55
                    tTok.contains(qTok) -> 45
                    maxAllowedDistance > 0 -> {
                        val dist = boundedLevenshtein(qTok, tTok, maxAllowedDistance)
                        when {
                            dist > maxAllowedDistance -> 0
                            dist == 1 -> 35
                            dist == 2 -> 25
                            else -> 0
                        }
                    }
                    else -> 0
                }
                if (quality > bestTokenMatch) bestTokenMatch = quality
                if (bestTokenMatch == 60) break
            }

            if (bestTokenMatch == 0) return 0
            matchedCount++
            totalQuality += bestTokenMatch
        }

        return if (matchedCount == queryTokens.size) totalQuality / matchedCount else 0
    }

    /**
     * Bounded Levenshtein distance returning `maxDistance + 1` early if exceeded.
     */
    internal fun boundedLevenshtein(a: String, b: String, maxDistance: Int): Int {
        if (a == b) return 0
        if (kotlin.math.abs(a.length - b.length) > maxDistance) return maxDistance + 1

        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)

        for (i in 1..a.length) {
            curr[0] = i
            var rowMin = curr[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
                if (curr[j] < rowMin) rowMin = curr[j]
            }
            if (rowMin > maxDistance) return maxDistance + 1
            System.arraycopy(curr, 0, prev, 0, prev.size)
        }
        return prev[b.length]
    }
}
