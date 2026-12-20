package eus.christian.myapplication.core.util

object ExerciseNameFormatter {
    private val variantPattern = Regex("""(?i)\s*\(?\bv\.?\s*\d+\b\)?""")
    private val spacesPattern = Regex("\\s+")

    /** Elimina marcas de variante como "(v. 2)", "v.2" o "v3" del nombre visible. */
    fun withoutVariant(name: String): String =
        variantPattern.replace(name, " ").replace(spacesPattern, " ").trim()
}
