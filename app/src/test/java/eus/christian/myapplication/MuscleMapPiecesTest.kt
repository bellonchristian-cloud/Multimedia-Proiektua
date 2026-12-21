package eus.christian.myapplication

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import eus.christian.myapplication.core.media.MuscleMapAssets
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
    fun everyLeafMuscleHasItsOwnDrawnPieceUsingExistingPaths() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val assets = MuscleMapAssets(context)
        val leafIds = muscleListSections.flatMap { section ->
            if (section.partIds.isNotEmpty()) section.partIds else listOf(section.id)
        }.toSet()
        listOf("male", "female").forEach { gender ->
            val drawn = listOf("front", "back").flatMap { side ->
                mapPieceSlugs(assets.load(gender, side))
            }.toSet()
            val missing = leafIds - drawn
            assertTrue("$gender: músculos sin pieza dibujada: $missing", missing.isEmpty())
        }
    }
}
