package eus.christian.myapplication

import eus.christian.myapplication.domain.model.MuscleRecovery
import eus.christian.myapplication.domain.model.RecoveryStatus
import eus.christian.myapplication.feature.recovery.MuscleMapZones
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MuscleMapZonesTest {
    @Test
    fun extendedMusclesMapToExistingMapZones() {
        assertEquals(
            mapOf(
                "pectoralis-minor" to "upper-chest",
                "transverse-abdominis" to "lower-abs",
                "gracilis" to "adductors",
                "sartorius" to "inner-quad",
                "tensor-fasciae-latae" to "outer-quad",
                "levator-scapulae" to "upper-trapezius",
                "brachialis" to "biceps-long-head",
                "coracobrachialis" to "biceps-short-head",
                "rhomboid-major" to "lower-trapezius",
                "rhomboid-minor" to "middle-trapezius",
                "rotator-cuff" to "teres-minor",
                "gluteus-minimus" to "gluteus-medius",
                "multifidus" to "erector-spinae",
                "psoas-major" to "quadratus-lumborum",
            ),
            MuscleMapZones.zoneByMuscle,
        )
        assertTrue(MuscleMapZones.zoneByMuscle.keys.none { it in MuscleMapZones.zoneByMuscle.values })
        assertEquals("upper-chest", MuscleMapZones.zoneFor("pectoralis-minor"))
        assertEquals("quadriceps", MuscleMapZones.zoneFor("quadriceps"))
        assertEquals("serratus", MuscleMapZones.zoneFor("serratus"))
        assertEquals("hip-flexors", MuscleMapZones.zoneFor("hip-flexors"))
        assertEquals(listOf("gracilis"), MuscleMapZones.musclesInZone("adductors"))
    }

    @Test
    fun stimulusIsSummedIntoExistingZone() {
        val merged = MuscleMapZones.mergeStimulus(
            mapOf(
                "adductors" to 2.0,
                "gracilis" to 1.5,
                "outer-quad" to 0.5,
                "tensor-fasciae-latae" to 2.5,
                "hip-flexors" to 3.0,
            ),
        )
        assertEquals(3.5, merged.getValue("adductors"), 0.0001)
        assertEquals(3.0, merged.getValue("outer-quad"), 0.0001)
        assertEquals(3.0, merged.getValue("hip-flexors"), 0.0001)
        assertFalse(merged.containsKey("gracilis"))
        assertFalse(merged.containsKey("tensor-fasciae-latae"))
        assertTrue(MuscleMapZones.mergeStimulus(emptyMap()).isEmpty())
    }

    @Test
    fun recoveryCombinesZoneAndMappedMuscleUsingWorstState() {
        val now = Instant.parse("2026-12-21T12:00:00Z")
        val later = Instant.parse("2026-12-21T14:00:00Z")
        val zoneState = MuscleRecovery(
            muscleId = "outer-quad",
            recoveryPercent = 90.0,
            fatigue = 10.0,
            status = RecoveryStatus.PARTIAL,
            lastTrainedAt = now,
        )
        val mappedState = MuscleRecovery(
            muscleId = "tensor-fasciae-latae",
            recoveryPercent = 45.0,
            fatigue = 55.0,
            status = RecoveryStatus.FATIGUED,
            lastTrainedAt = later,
        )
        val merged = MuscleMapZones.mergedRecovery(
            "outer-quad",
            mapOf("outer-quad" to zoneState, "tensor-fasciae-latae" to mappedState),
        )!!
        assertEquals("outer-quad", merged.muscleId)
        assertEquals(45.0, merged.recoveryPercent, 0.0001)
        assertEquals(RecoveryStatus.FATIGUED, merged.status)
        assertEquals(later, merged.lastTrainedAt)

        // Un músculo mapeado recuperado al 100 % no diluye la fatiga de la zona principal.
        val recoveredMapped = mappedState.copy(recoveryPercent = 100.0, fatigue = 0.0, status = RecoveryStatus.RECOVERED)
        val keepZone = MuscleMapZones.mergedRecovery(
            "outer-quad",
            mapOf("outer-quad" to zoneState, "tensor-fasciae-latae" to recoveredMapped),
        )!!
        assertEquals(90.0, keepZone.recoveryPercent, 0.0001)

        assertNull(MuscleMapZones.mergedRecovery("outer-quad", emptyMap()))
    }
}
