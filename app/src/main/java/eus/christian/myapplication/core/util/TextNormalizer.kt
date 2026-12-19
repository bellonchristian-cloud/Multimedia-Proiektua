package eus.christian.myapplication.core.util

import java.text.Normalizer
import java.util.Locale

object TextNormalizer {
    private val diacritics = Regex("\\p{M}+")
    private val separators = Regex("[^a-z0-9]+")

    fun normalize(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        val plain = decomposed.replace(diacritics, "").lowercase(Locale.ROOT)
        return separators.replace(plain, " ").trim()
    }

    /** Devuelve true si todos los términos de la búsqueda aparecen en el texto, sin distinguir tildes ni puntuación. */
    fun matches(query: String, searchable: String): Boolean {
        val terms = normalize(query).split(' ').filter { it.isNotBlank() }
        if (terms.isEmpty()) return true
        val haystack = normalize(searchable)
        return terms.all { haystack.contains(it) }
    }
}
