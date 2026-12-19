package eus.christian.myapplication

import eus.christian.myapplication.core.util.ExerciseNameFormatter
import eus.christian.myapplication.core.util.TextNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextNormalizerTest {
    @Test
    fun removesAccentsAndLowercases() {
        assertEquals("press banca", TextNormalizer.normalize("  Press Banca  "))
        assertEquals("biceps curl", TextNormalizer.normalize("BÍCEPS CURL"))
    }

    @Test
    fun normalizesBasqueAndSpanishCharacters() {
        assertEquals("sabelaldekoak", TextNormalizer.normalize("Sabelaldekoak"))
        assertEquals("extension", TextNormalizer.normalize("Extensión"))
    }

    @Test
    fun ignoresPunctuationAndExtraSpaces() {
        assertEquals("press de banca", TextNormalizer.normalize("  Press de banca…  "))
        assertEquals("curl de biceps", TextNormalizer.normalize("Curl-de-bíceps"))
        assertEquals("cable overhead triceps extension rope attachment", TextNormalizer.normalize("Cable Overhead Triceps Extension (Rope Attachment)"))
    }

    @Test
    fun stripsVariantMarkersFromDisplayNames() {
        assertEquals("barbell upright row", ExerciseNameFormatter.withoutVariant("barbell upright row v. 2"))
        assertEquals("Barbell Upright Row", ExerciseNameFormatter.withoutVariant("Barbell Upright Row (v. 3)"))
        assertEquals("Flexión (en pared)", ExerciseNameFormatter.withoutVariant("Flexión (en pared) (v. 2)"))
        assertEquals("Patadas de nadador (hombre)", ExerciseNameFormatter.withoutVariant("Patadas de nadador (v. 2) (hombre)"))
        assertEquals("Dominada", ExerciseNameFormatter.withoutVariant("Dominada"))
    }

    @Test
    fun matchesTokensAcrossLanguagesAndAccents() {
        assertTrue(TextNormalizer.matches("press banca", "Press de banca con barra"))
        assertTrue(TextNormalizer.matches("biceps", "Curl de bíceps con mancuerna"))
        assertTrue(TextNormalizer.matches("barbell bench", "Press de banca con barra Barbell Bench Press"))
        assertTrue(TextNormalizer.matches("  ", "cualquier cosa"))
        assertFalse(TextNormalizer.matches("press militar", "Press de banca con barra"))
    }
}
