package eus.christian.myapplication

import eus.christian.myapplication.core.database.CatalogFile
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogModelsTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun decodesCatalogWithMusclesAndTranslations() {
        val payload = """
            {
              "schemaVersion": 1,
              "catalogVersion": 2,
              "generatedAt": "2026-12-18T00:00:00Z",
              "exercises": [
                {
                  "id": "0025",
                  "nameOriginal": "barbell bench press",
                  "category": "chest",
                  "bodyPart": "chest",
                  "equipment": "barbell",
                  "target": "pectorals",
                  "muscleGroup": "triceps",
                  "secondaryMuscles": ["triceps", "deltoids"],
                  "isCardio": false,
                  "imageAsset": "exercises/images/0025-EIeI8Vf.jpg",
                  "gifAsset": "exercises/videos/0025-EIeI8Vf.gif",
                  "mediaId": "EIeI8Vf",
                  "attribution": "© Gym visual — https://gymvisual.com/",
                  "muscles": [{"muscleId": "chest", "role": "PRIMARY", "coefficient": 1.0}],
                  "translations": {
                    "es": {"name": "Press banca con barra", "instructions": "Instrucciones", "steps": ["Paso 1"], "source": "DATASET"}
                  }
                }
              ]
            }
        """.trimIndent()
        val catalog = json.decodeFromString(CatalogFile.serializer(), payload)
        assertEquals(2, catalog.catalogVersion)
        assertEquals(1, catalog.exercises.size)
        val exercise = catalog.exercises.single()
        assertEquals("0025", exercise.id)
        assertFalse(exercise.isCardio)
        assertFalse(exercise.isStretch)
        assertFalse(exercise.isIsometric)
        assertEquals("chest", exercise.muscles.single().muscleId)
        assertTrue(exercise.translations.containsKey("es"))
        assertEquals("Press banca con barra", exercise.translations.getValue("es").name)
    }
}
