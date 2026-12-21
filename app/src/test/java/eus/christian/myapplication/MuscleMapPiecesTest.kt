package eus.christian.myapplication

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import eus.christian.myapplication.core.media.MuscleMapAssets
import eus.christian.myapplication.feature.recovery.MAP_HIDDEN_MUSCLE_IDS
import eus.christian.myapplication.feature.recovery.mapPieceSlugs
import eus.christian.myapplication.feature.recovery.muscleListSections
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MuscleMapPiecesTest {
    @Test
    fun superficialMusclesUseMapPiecesAndHiddenOnesAreOmitted() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val assets = MuscleMapAssets(context)
        val leafIds = muscleListSections.flatMap { section ->
            if (section.partIds.isNotEmpty()) section.partIds else listOf(section.id)
        }.toSet()
        assertTrue(
            "músculos ocultos que no están en la taxonomía: ${MAP_HIDDEN_MUSCLE_IDS - leafIds}",
            (MAP_HIDDEN_MUSCLE_IDS - leafIds).isEmpty(),
        )
        val expected = leafIds - MAP_HIDDEN_MUSCLE_IDS
        listOf("male", "female").forEach { gender ->
            val drawn = listOf("front", "back").flatMap { side ->
                mapPieceSlugs(assets.load(gender, side))
            }.toSet()
            val missing = expected - drawn
            val hiddenDrawn = drawn intersect MAP_HIDDEN_MUSCLE_IDS
            assertTrue("$gender: músculos superficiales sin pieza dibujada: $missing", missing.isEmpty())
            assertTrue("$gender: músculos ocultos o reasignados dibujados como pieza propia: $hiddenDrawn", hiddenDrawn.isEmpty())
            assertTrue("$gender: pies/tobillos deberían quedar fuera del mapa", "feet" !in drawn && "ankles" !in drawn)
        }
    }
}
