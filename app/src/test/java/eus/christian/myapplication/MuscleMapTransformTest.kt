package eus.christian.myapplication

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import eus.christian.myapplication.core.media.BodyViewBox
import eus.christian.myapplication.feature.recovery.MuscleMapTransform
import eus.christian.myapplication.feature.recovery.muscleMapHeight
import org.junit.Assert.assertEquals
import org.junit.Test

class MuscleMapTransformTest {
    @Test
    fun transformKeepsMapWithinViewportBounds() {
        val clamped = MuscleMapTransform.clampPan(
            pan = Offset(500f, -500f),
            zoom = 2f,
            viewportWidth = 200f,
            viewportHeight = 200f,
            contentWidth = 200f,
            contentHeight = 100f,
        )
        assertEquals(100f, clamped.x, 0.001f)
        assertEquals(0f, clamped.y, 0.001f)

        val atFit = MuscleMapTransform.clampPan(
            pan = Offset(40f, 40f),
            zoom = 1f,
            viewportWidth = 200f,
            viewportHeight = 200f,
            contentWidth = 200f,
            contentHeight = 100f,
        )
        assertEquals(Offset.Zero, atFit)
    }

    @Test
    fun pinchZoomStaysInRangeAndKeepsCentroidStable() {
        val (zoom, pan) = MuscleMapTransform.updateTransform(
            zoom = 1f,
            pan = Offset.Zero,
            zoomChange = 10f,
            panChange = Offset.Zero,
            centroid = Offset(100f, 100f),
            viewportWidth = 200f,
            viewportHeight = 200f,
            contentWidth = 100f,
            contentHeight = 100f,
        )
        assertEquals(MuscleMapTransform.MAX_ZOOM, zoom, 0.001f)
        assertEquals(Offset.Zero, pan)

        // Con zoom en el borde, el foco se mantiene dentro de los límites del mapa.
        val (edgeZoom, edgePan) = MuscleMapTransform.updateTransform(
            zoom = 1f,
            pan = Offset.Zero,
            zoomChange = 4f,
            panChange = Offset.Zero,
            centroid = Offset(50f, 50f),
            viewportWidth = 200f,
            viewportHeight = 200f,
            contentWidth = 100f,
            contentHeight = 100f,
        )
        assertEquals(MuscleMapTransform.MAX_ZOOM, edgeZoom, 0.001f)
        assertEquals(100f, edgePan.x, 0.001f)
        assertEquals(100f, edgePan.y, 0.001f)
        val center = Offset(100f, 100f)
        val projected = center + (Offset(50f, 50f) - center) * edgeZoom + edgePan
        assertEquals(0f, projected.x, 0.01f)
        assertEquals(0f, projected.y, 0.01f)

        val (minZoom, zeroPan) = MuscleMapTransform.updateTransform(
            zoom = 2f,
            pan = Offset(80f, 80f),
            zoomChange = 0.01f,
            panChange = Offset.Zero,
            centroid = Offset(100f, 100f),
            viewportWidth = 200f,
            viewportHeight = 200f,
            contentWidth = 100f,
            contentHeight = 100f,
        )
        assertEquals(MuscleMapTransform.MIN_ZOOM, minZoom, 0.001f)
        assertEquals(Offset.Zero, zeroPan)
    }

    @Test
    fun screenToViewBoxRoundTripsThroughPanAndZoom() {
        val viewBoxPoint = MuscleMapTransform.screenToViewBox(
            screenPoint = Offset(140f, 70f),
            zoom = 2f,
            pan = Offset(20f, -10f),
            viewportWidth = 200f,
            viewportHeight = 200f,
            baseScale = 1f,
            baseOffsetX = 0f,
            baseOffsetY = 50f,
            originX = 0.0,
            originY = 0.0,
        )
        // Reversión: screen = centro + (base - centro) * zoom + pan.
        val center = Offset(100f, 100f)
        val base = Offset(viewBoxPoint.x, viewBoxPoint.y + 50f)
        val screen = center + (base - center) * 2f + Offset(20f, -10f)
        assertEquals(140f, screen.x, 0.01f)
        assertEquals(70f, screen.y, 0.01f)
    }

    @Test
    fun mapHeightUsesTheSameRecoveryProportionsInPlansAndSessions() {
        val front = BodyViewBox(originX = 44.0, originY = 231.0, width = 640.0, height = 1118.0)
        val proportional = muscleMapHeight(maxWidth = 300.dp, viewBox = front)
        assertEquals(300f / (640f / 1118f), proportional.value, 0.01f)

        val capped = muscleMapHeight(maxWidth = 600.dp, viewBox = front)
        assertEquals(680f, capped.value, 0.01f)
    }
}
