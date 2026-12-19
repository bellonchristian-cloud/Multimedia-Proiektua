package eus.christian.myapplication.feature.recovery

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import eus.christian.myapplication.domain.model.MuscleRecovery

/**
 * Escala continua de recuperación: fatigado (0 %) → parcial (50 %) → recuperado (100 %).
 *
 * La segunda mitad usa una curva cuadrática para que el verde pleno aparezca
 * solo al llegar prácticamente al 100 %; a 90 % el color sigue siendo
 * amarillo-oliva y se percibe claramente como recuperación incompleta.
 */
internal fun recoveryColorForPercent(
    recoveryPercent: Double,
    fatigued: Color,
    partial: Color,
    recovered: Color,
    empty: Color,
): Color {
    if (recoveryPercent.isNaN()) return empty
    val p = (recoveryPercent / 100.0).toFloat().coerceIn(0f, 1f)
    return if (p <= 0.5f) {
        val t = (p / 0.5f).coerceIn(0f, 1f)
        lerp(fatigued, partial, smoothStep(t))
    } else {
        val t = ((p - 0.5f) / 0.5f).coerceIn(0f, 1f)
        lerp(partial, recovered, t * t)
    }
}

internal fun recoveryColor(
    state: MuscleRecovery?,
    fatigued: Color,
    partial: Color,
    recovered: Color,
    empty: Color,
): Color {
    if (state == null) return empty
    return recoveryColorForPercent(state.recoveryPercent, fatigued, partial, recovered, empty)
}

private fun smoothStep(t: Float): Float = t * t * (3f - 2f * t)
