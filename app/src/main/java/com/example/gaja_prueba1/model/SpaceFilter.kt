package com.example.gaja_prueba1.model

import java.text.Normalizer

fun normalizeText(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        .lowercase()
        .trim()

fun filterSpaces(spaces: List<Space>, query: String, category: String? = null): List<Space> {
    val text = normalizeText(query)
    val type = category?.let(::normalizeText)
    return spaces.filter { space ->
        val spaceType = normalizeText(space.category)
        (type == null || spaceType == type) &&
            (text.isEmpty() || normalizeText(space.name).contains(text) ||
                spaceType.contains(text) || space.tags.any { normalizeText(it).contains(text) })
    }
}