package eus.christian.myapplication.feature.recovery

import androidx.compose.ui.geometry.Offset
import kotlin.math.max
import kotlin.math.min

/**
 * Transformaciones de zoom/desplazamiento del mapa con límites para que el cuerpo
 * nunca pueda salirse de la vista ni desplazarse más allá de sus bordes.
 */
internal object MuscleMapTransform {
    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 4f

    fun clampPan(
        pan: Offset,
        zoom: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        contentWidth: Float,
        contentHeight: Float,
    ): Offset {
        val safeZoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val maxX = max(0f, (contentWidth * safeZoom - viewportWidth) / 2f)
        val maxY = max(0f, (contentHeight * safeZoom - viewportHeight) / 2f)
        return Offset(
            x = pan.x.coerceIn(-maxX, maxX),
            y = pan.y.coerceIn(-maxY, maxY),
        )
    }

    /**
     * Aplica zoom y desplazamiento manteniendo fijo el punto del mapa bajo el
     * centro del gesto (punto medio de los dedos).
     */
    fun updateTransform(
        zoom: Float,
        pan: Offset,
        zoomChange: Float,
        panChange: Offset,
        centroid: Offset,
        viewportWidth: Float,
        viewportHeight: Float,
        contentWidth: Float,
        contentHeight: Float,
    ): Pair<Float, Offset> {
        val oldZoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val newZoom = (oldZoom * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val center = Offset(viewportWidth / 2f, viewportHeight / 2f)
        val basePoint = center + (centroid - pan - center) / oldZoom
        val newPan = centroid + panChange - center - (basePoint - center) * newZoom
        return newZoom to clampPan(
            pan = newPan,
            zoom = newZoom,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            contentWidth = contentWidth,
            contentHeight = contentHeight,
        )
    }

    fun fitScale(viewportWidth: Float, viewportHeight: Float, viewBoxWidth: Float, viewBoxHeight: Float): Float =
        min(viewportWidth / viewBoxWidth, viewportHeight / viewBoxHeight)

    fun screenToViewBox(
        screenPoint: Offset,
        zoom: Float,
        pan: Offset,
        viewportWidth: Float,
        viewportHeight: Float,
        baseScale: Float,
        baseOffsetX: Float,
        baseOffsetY: Float,
        originX: Double,
        originY: Double,
    ): Offset {
        val safeZoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val center = Offset(viewportWidth / 2f, viewportHeight / 2f)
        val basePoint = center + (screenPoint - pan - center) / safeZoom
        return Offset(
            x = (((basePoint.x - baseOffsetX) / baseScale) + originX).toFloat(),
            y = (((basePoint.y - baseOffsetY) / baseScale) + originY).toFloat(),
        )
    }
}
