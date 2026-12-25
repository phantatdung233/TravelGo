package com.example.travelgo.domain

import java.text.Normalizer
import java.util.Locale

private val chunks = Regex("[0-9]+|[^0-9]+")
private val marks = Regex("\\p{M}+")
private val spaces = Regex("[\\s\\p{Z}]+")

fun naturalCompare(a: String, b: String): Int {
    val left = chunks.findAll(a).iterator()
    val right = chunks.findAll(b).iterator()
    while (left.hasNext() && right.hasNext()) {
        val x = left.next().value
        val y = right.next().value
        val comparison = if (x.first() in '0'..'9' && y.first() in '0'..'9') {
            val n = x.trimStart('0')
            val m = y.trimStart('0')
            if (n.length == m.length) n.compareTo(m) else n.length.compareTo(m.length)
        } else x.compareTo(y, ignoreCase = true)
        if (comparison != 0) return comparison
    }
    return left.hasNext().compareTo(right.hasNext())
}

fun normalizeQuery(input: String): String =
    Normalizer.normalize(input.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(marks, "").replace('đ', 'd').replace(spaces, " ").trim()

fun matchesWordPrefix(normalizedText: String, normalizedQuery: String): Boolean =
    normalizedText.startsWith(normalizedQuery) || normalizedText.contains(" " + normalizedQuery)
