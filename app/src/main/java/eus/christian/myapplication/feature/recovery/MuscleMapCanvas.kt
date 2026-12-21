package eus.christian.myapplication.feature.recovery

import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.graphics.Region
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eus.christian.myapplication.R
import eus.christian.myapplication.core.designsystem.feedback.rememberFeedback
import eus.christian.myapplication.core.designsystem.feedback.UiSound
import eus.christian.myapplication.core.designsystem.theme.LocalExtendedColors
import eus.christian.myapplication.core.media.BodyViewBox
import eus.christian.myapplication.core.media.MuscleBodyAsset
import eus.christian.myapplication.domain.engine.RecoveryEngine
import eus.christian.myapplication.domain.model.MuscleRecovery
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private const val FAR_COORD = 10000f
private val SEPARATOR_COLOR = Color(0xFF0A0A0A)
private data class SplitLine(
    val path: Path,
    val clipPath: Path,
)

private data class BuiltMuscleMap(
    val pieces: List<MusclePiece>,
    val splitLines: List<SplitLine>,
)

private val builtMapCache = ConcurrentHashMap<String, BuiltMuscleMap>()

private fun assetCacheKey(asset: MuscleBodyAsset): String =
    "${asset.hashCode()}|${asset.parts.size}"

/** Partes que no forman parte del mapa recortado al cuerpo. */
private val HIDDEN_ON_MAP_SLUGS = setOf("head", "hair")

/** Piezas que se dibujan pero no se pueden seleccionar (no tienen seguimiento de recuperación). */
private val NON_INTERACTIVE_SLUGS = setOf("head", "hair", "hands", "feet", "knees", "ankles")

/** Subgrupos que se derivan de los trazados anatómicos existentes, nunca de formas inventadas. */
private val DERIVED_SUBGROUP_SLUGS = setOf(
    "upper-chest", "lower-chest", "inner-quad", "outer-quad", "upper-abs", "lower-abs",
    "front-deltoid", "rear-deltoid", "upper-trapezius", "middle-trapezius", "lower-trapezius",
    "gastrocnemius", "soleus",
)

private data class PathInfo(
    val path: Path,
    val androidPath: AndroidPath,
    val bounds: RectF,
)

private data class MusclePiece(
    val slug: String,
    val parentSlug: String,
    val path: Path,
    val region: Region?,
)

private data class SplitRegions(
    val first: AndroidPath,
    val second: AndroidPath,
    val cut: Path,
)

private fun parsePathInfo(data: String): PathInfo? = runCatching {
    pathInfoOf(PathParser().parsePathString(data).toPath())
}.getOrNull()

private fun pathInfoOf(path: Path): PathInfo? = runCatching {
    val androidPath = path.asAndroidPath()
    val bounds = RectF()
    androidPath.computeBounds(bounds, true)
    if (bounds.width() <= 0f || bounds.height() <= 0f) null else PathInfo(path, androidPath, bounds)
}.getOrNull()

private fun buildRegion(path: Path): Region? = runCatching {
    val androidPath = path.asAndroidPath()
    val bounds = RectF()
    androidPath.computeBounds(bounds, true)
    if (bounds.width() <= 0f || bounds.height() <= 0f) return null
    val clip = Region(
        bounds.left.toInt() - 1,
        bounds.top.toInt() - 1,
        bounds.right.toInt() + 1,
        bounds.bottom.toInt() + 1,
    )
    val region = Region()
    region.setPath(androidPath, clip)
    region
}.getOrNull()

private fun piece(slug: String, parentSlug: String, path: Path): MusclePiece =
    MusclePiece(
        slug = slug,
        parentSlug = parentSlug,
        path = path,
        region = buildRegion(path),
    )

private fun intersectPath(source: AndroidPath, clip: AndroidPath): Path? = runCatching {
    val result = AndroidPath()
    if (result.op(source, clip, AndroidPath.Op.INTERSECT) && !result.isEmpty) {
        result.asComposePath()
    } else {
        null
    }
}.getOrNull()

private fun lineYAt(x: Float, xa: Float, ya: Float, xb: Float, yb: Float): Float =
    ya + (yb - ya) * (x - xa) / (xb - xa)

/** Divide una pieza con una curva casi horizontal: [first] = zona superior, [second] = zona inferior. */
private fun horizontalSplit(
    bounds: RectF,
    centerX: Float,
    outerFraction: Float,
    innerFraction: Float,
    bowFraction: Float,
): SplitRegions {
    val leftSide = bounds.centerX() < centerX
    val outerX = if (leftSide) bounds.left else bounds.right
    val innerX = if (leftSide) bounds.right else bounds.left
    val outerY = bounds.top + outerFraction * bounds.height()
    val innerY = bounds.top + innerFraction * bounds.height()
    val pad = bounds.width() * 0.25f
    val xa = bounds.left - pad
    val xb = bounds.right + pad
    val ya = lineYAt(xa, outerX, outerY, innerX, innerY)
    val yb = lineYAt(xb, outerX, outerY, innerX, innerY)
    val midX = (xa + xb) / 2f
    val midY = (ya + yb) / 2f
    val controlY = midY + 2f * bowFraction * bounds.height()

    fun region(upper: Boolean): AndroidPath = AndroidPath().apply {
        moveTo(xa, ya)
        quadTo(midX, controlY, xb, yb)
        val farY = if (upper) -FAR_COORD else FAR_COORD
        lineTo(xb, farY)
        lineTo(xa, farY)
        close()
    }
    val cut = Path().apply {
        moveTo(xa, ya)
        quadraticTo(midX, controlY, xb, yb)
    }
    return SplitRegions(region(upper = true), region(upper = false), cut)
}

/** Divide una pieza con una curva casi vertical: [first] = zona interior (hacia el centro del cuerpo), [second] = zona exterior. */
private fun verticalSplit(
    bounds: RectF,
    centerX: Float,
    topFraction: Float,
    bottomFraction: Float,
    bowFraction: Float,
): SplitRegions {
    val leftSide = bounds.centerX() < centerX
    val topX = if (leftSide) {
        bounds.left + topFraction * bounds.width()
    } else {
        bounds.right - topFraction * bounds.width()
    }
    val bottomX = if (leftSide) {
        bounds.left + bottomFraction * bounds.width()
    } else {
        bounds.right - bottomFraction * bounds.width()
    }
    val pad = bounds.height() * 0.25f
    val ya = bounds.top - pad
    val yb = bounds.bottom + pad
    val xa = topX + (bottomX - topX) * (ya - bounds.top) / bounds.height()
    val xc = topX + (bottomX - topX) * (yb - bounds.top) / bounds.height()
    val midY = (ya + yb) / 2f
    val midX = (xa + xc) / 2f
    val inwardSign = if (leftSide) 1f else -1f
    val controlX = midX + inwardSign * 2f * bowFraction * bounds.width()

    fun region(inner: Boolean): AndroidPath = AndroidPath().apply {
        moveTo(xa, ya)
        quadTo(controlX, midY, xc, yb)
        val farX = if (inner == leftSide) FAR_COORD else -FAR_COORD
        lineTo(farX, yb)
        lineTo(farX, ya)
        close()
    }
    val cut = Path().apply {
        moveTo(xa, ya)
        quadraticTo(controlX, midY, xc, yb)
    }
    return SplitRegions(region(inner = true), region(inner = false), cut)
}

private fun addPlain(paths: List<String>, slug: String, pieces: MutableList<MusclePiece>) {
    paths.mapNotNull { parsePathInfo(it) }.forEach { info ->
        pieces.add(piece(slug = slug, parentSlug = slug, path = info.path))
    }
}

/** Divide una pieza existente con una curva vertical y añade sus dos mitades. */
private fun addVerticalCarved(
    info: PathInfo,
    centerX: Float,
    outerFraction: Float,
    bottomFraction: Float,
    innerSlug: String,
    innerParent: String,
    outerSlug: String,
    outerParent: String,
    pieces: MutableList<MusclePiece>,
    splitLines: MutableList<SplitLine>,
    fallbackSlug: String,
) {
    val split = verticalSplit(
        bounds = info.bounds,
        centerX = centerX,
        topFraction = outerFraction,
        bottomFraction = bottomFraction,
        bowFraction = 0.02f,
    )
    val inner = intersectPath(info.androidPath, split.first)
    val outer = intersectPath(info.androidPath, split.second)
    if (inner != null && outer != null) {
        pieces.add(piece(innerSlug, innerParent, inner))
        pieces.add(piece(outerSlug, outerParent, outer))
        splitLines.add(SplitLine(split.cut, info.path))
    } else {
        val fallbackParent = if (fallbackSlug == innerSlug) innerParent else outerParent
        pieces.add(piece(fallbackSlug, fallbackParent, info.path))
    }
}

/** Divide una pieza existente con una curva horizontal y añade sus dos mitades. */
private fun addHorizontalCarved(
    info: PathInfo,
    centerX: Float,
    outerFraction: Float,
    innerFraction: Float,
    topSlug: String,
    topParent: String,
    bottomSlug: String,
    bottomParent: String,
    pieces: MutableList<MusclePiece>,
    splitLines: MutableList<SplitLine>,
    fallbackSlug: String,
) {
    val split = horizontalSplit(
        bounds = info.bounds,
        centerX = centerX,
        outerFraction = outerFraction,
        innerFraction = innerFraction,
        bowFraction = 0.02f,
    )
    val top = intersectPath(info.androidPath, split.first)
    val bottom = intersectPath(info.androidPath, split.second)
    if (top != null && bottom != null) {
        pieces.add(piece(topSlug, topParent, top))
        pieces.add(piece(bottomSlug, bottomParent, bottom))
        splitLines.add(SplitLine(split.cut, info.path))
    } else {
        val fallbackParent = if (fallbackSlug == topSlug) topParent else bottomParent
        pieces.add(piece(fallbackSlug, fallbackParent, info.path))
    }
}

/** Divide una pieza en tres franjas verticales (interior, central y exterior) con dos cortes. */
private fun addThreeVerticalParts(
    info: PathInfo,
    centerX: Float,
    parentSlug: String,
    innerSlug: String,
    middleSlug: String,
    outerSlug: String,
    pieces: MutableList<MusclePiece>,
    splitLines: MutableList<SplitLine>,
) {
    val first = verticalSplit(
        bounds = info.bounds,
        centerX = centerX,
        topFraction = 0.66f,
        bottomFraction = 0.64f,
        bowFraction = 0.02f,
    )
    val innerPath = intersectPath(info.androidPath, first.first)
    val restPath = intersectPath(info.androidPath, first.second)
    if (innerPath == null || restPath == null) {
        pieces.add(piece(parentSlug, parentSlug, info.path))
        return
    }
    pieces.add(piece(innerSlug, parentSlug, innerPath))
    splitLines.add(SplitLine(first.cut, info.path))
    val restInfo = pathInfoOf(restPath)
    if (restInfo == null) {
        pieces.add(piece(middleSlug, parentSlug, restPath))
        return
    }
    val second = verticalSplit(
        bounds = restInfo.bounds,
        centerX = centerX,
        topFraction = 0.5f,
        bottomFraction = 0.5f,
        bowFraction = 0.02f,
    )
    val middlePath = intersectPath(restInfo.androidPath, second.first)
    val outerPath = intersectPath(restInfo.androidPath, second.second)
    if (middlePath != null) pieces.add(piece(middleSlug, parentSlug, middlePath))
    if (outerPath != null) pieces.add(piece(outerSlug, parentSlug, outerPath))
    if (middlePath != null && outerPath != null) splitLines.add(SplitLine(second.cut, restPath))
    if (middlePath == null && outerPath == null) pieces.add(piece(middleSlug, parentSlug, restPath))
}

/** Bíceps braquial: cabeza corta hacia dentro (medial) y larga hacia fuera (lateral). */
private fun addBicepsSide(
    paths: List<String>,
    centerX: Float,
    pieces: MutableList<MusclePiece>,
    splitLines: MutableList<SplitLine>,
) {
    paths.mapNotNull { parsePathInfo(it) }.forEach { info ->
        val split = verticalSplit(
            bounds = info.bounds,
            centerX = centerX,
            topFraction = 0.50f,
            bottomFraction = 0.50f,
            bowFraction = 0.02f,
        )
        val inner = intersectPath(info.androidPath, split.first)
        val outer = intersectPath(info.androidPath, split.second)
        if (inner != null && outer != null) {
            splitLines.add(SplitLine(split.cut, info.path))
            val innerInfo = pathInfoOf(inner)
            if (innerInfo != null) {
                addHorizontalCarved(
                    info = innerInfo,
                    centerX = centerX,
                    outerFraction = 0.35f,
                    innerFraction = 0.35f,
                    topSlug = "coracobrachialis",
                    topParent = "biceps",
                    bottomSlug = "biceps-short-head",
                    bottomParent = "biceps",
                    pieces = pieces,
                    splitLines = splitLines,
                    fallbackSlug = "biceps-short-head",
                )
            } else {
                pieces.add(piece("biceps-short-head", "biceps", inner))
            }
            val outerInfo = pathInfoOf(outer)
            if (outerInfo != null) {
                addHorizontalCarved(
                    info = outerInfo,
                    centerX = centerX,
                    outerFraction = 0.66f,
                    innerFraction = 0.60f,
                    topSlug = "biceps-long-head",
                    topParent = "biceps",
                    bottomSlug = "brachialis",
                    bottomParent = "biceps",
                    pieces = pieces,
                    splitLines = splitLines,
                    fallbackSlug = "biceps-long-head",
                )
            } else {
                pieces.add(piece("biceps-long-head", "biceps", outer))
            }
        } else {
            pieces.add(piece("biceps", "biceps", info.path))
        }
    }
}

/**
 * Tríceps: en el dorso las tres cabezas ya vienen separadas como piezas anatómicas
 * (la mayor es la larga, la más externa la lateral y la restante la medial). En el
 * frente, donde solo hay una silueta, se divide en tres franjas sin inventar formas.
 */
private fun addTricepsSide(
    paths: List<String>,
    centerX: Float,
    isBack: Boolean,
    pieces: MutableList<MusclePiece>,
    splitLines: MutableList<SplitLine>,
) {
    val infos = paths.mapNotNull { parsePathInfo(it) }
    if (isBack && infos.size >= 3) {
        val longHead = infos.maxByOrNull { it.bounds.width() * it.bounds.height() }
        val remaining = infos.filter { it !== longHead }
        val lateralHead = remaining.maxByOrNull { abs(it.bounds.centerX() - centerX) }
        infos.forEach { info ->
            val slug = when {
                info === longHead -> "triceps-long-head"
                info === lateralHead -> "triceps-lateral-head"
                else -> "triceps-medial-head"
            }
            pieces.add(piece(slug, "triceps", info.path))
        }
        return
    }
    infos.forEach { info ->
        addThreeVerticalParts(
            info = info,
            centerX = centerX,
            parentSlug = "triceps",
            innerSlug = "triceps-medial-head",
            middleSlug = "triceps-long-head",
            outerSlug = "triceps-lateral-head",
            pieces = pieces,
            splitLines = splitLines,
        )
    }
}

/**
 * Antebrazo: las piezas ya dibujadas se agrupan por compartimento. La más externa
 * corresponde al compartimento lateral (braquiorradial); las interiores al anterior
 * en la vista frontal y al posterior en la dorsal.
 */
private fun addForearmSide(
    paths: List<String>,
    centerX: Float,
    isBack: Boolean,
    pieces: MutableList<MusclePiece>,
    splitLines: MutableList<SplitLine>,
) {
    val infos = paths.mapNotNull { parsePathInfo(it) }
    if (infos.isEmpty()) return
    val innerSlug = if (isBack) "forearm-posterior" else "forearm-anterior"
    if (infos.size == 1) {
        val info = infos.first()
        val split = verticalSplit(
            bounds = info.bounds,
            centerX = centerX,
            topFraction = 0.62f,
            bottomFraction = 0.58f,
            bowFraction = 0.02f,
        )
        val inner = intersectPath(info.androidPath, split.first)
        val outer = intersectPath(info.androidPath, split.second)
        if (inner != null) pieces.add(piece(innerSlug, "forearm", inner))
        if (outer != null) pieces.add(piece("forearm-lateral", "forearm", outer))
        if (inner != null && outer != null) splitLines.add(SplitLine(split.cut, info.path))
        if (inner == null && outer == null) pieces.add(piece("forearm", "forearm", info.path))
        return
    }
    val lateral = infos.maxByOrNull { abs(it.bounds.centerX() - centerX) }
    infos.forEach { info ->
        val slug = if (info === lateral) "forearm-lateral" else innerSlug
        pieces.add(piece(slug, "forearm", info.path))
    }
}

/**
 * Isquiotibiales: las piezas interiores corresponden a semimembranoso y semitendinoso;
 * las exteriores al bíceps femoral. Si hay dos piezas exteriores se asignan a cabeza
 * larga (superior) y corta (inferior); si solo hay una se divide con un corte suave.
 */
private fun addHamstringSide(
    paths: List<String>,
    centerX: Float,
    pieces: MutableList<MusclePiece>,
    splitLines: MutableList<SplitLine>,
) {
    val infos = paths.mapNotNull { parsePathInfo(it) }
    if (infos.size < 3) {
        infos.forEach { pieces.add(piece("hamstring", "hamstring", it.path)) }
        return
    }
    val sorted = infos.sortedBy { abs(it.bounds.centerX() - centerX) }
    pieces.add(piece("semimembranosus", "hamstring", sorted[0].path))
    pieces.add(piece("semitendinosus", "hamstring", sorted[1].path))
    val outer = sorted.drop(2)
    if (outer.size >= 2) {
        val byY = outer.sortedBy { it.bounds.centerY() }
        val longCount = (byY.size + 1) / 2
        byY.forEachIndexed { index, info ->
            val slug = if (index < longCount) "biceps-femoris-long-head" else "biceps-femoris-short-head"
            pieces.add(piece(slug, "hamstring", info.path))
        }
    } else {
        val info = outer.first()
        val split = horizontalSplit(
            bounds = info.bounds,
            centerX = centerX,
            outerFraction = 0.42f,
            innerFraction = 0.58f,
            bowFraction = 0.02f,
        )
        val upper = intersectPath(info.androidPath, split.first)
        val lower = intersectPath(info.androidPath, split.second)
        if (upper != null) pieces.add(piece("biceps-femoris-long-head", "hamstring", upper))
        if (lower != null) pieces.add(piece("biceps-femoris-short-head", "hamstring", lower))
        if (upper != null && lower != null) splitLines.add(SplitLine(split.cut, info.path))
        if (upper == null && lower == null) pieces.add(piece("biceps-femoris-long-head", "hamstring", info.path))
    }
}

/** Glúteo: la pieza mayor es el mayor y la pequeña se divide en medio/menor con un corte. */
private fun addGlutealSide(
    paths: List<String>,
    centerX: Float,
    pieces: MutableList<MusclePiece>,
    splitLines: MutableList<SplitLine>,
) {
    val infos = paths.mapNotNull { parsePathInfo(it) }
    if (infos.size < 2) {
        infos.forEach { pieces.add(piece("gluteal", "gluteal", it.path)) }
        return
    }
    val maximus = infos.maxByOrNull { it.bounds.width() * it.bounds.height() }
    infos.forEach { info ->
        if (info === maximus) {
            pieces.add(piece("gluteus-maximus", "gluteal", info.path))
        } else {
            addHorizontalCarved(
                info = info,
                centerX = centerX,
                outerFraction = 0.55f,
                innerFraction = 0.50f,
                topSlug = "gluteus-medius",
                topParent = "gluteal",
                bottomSlug = "gluteus-minimus",
                bottomParent = "gluteal",
                pieces = pieces,
                splitLines = splitLines,
                fallbackSlug = "gluteus-medius",
            )
        }
    }
}

/** Abdomen: filas existentes para superior; la inferior se divide en abdomen inferior y transverso. */
private fun addAbsSide(
    paths: List<String>,
    centerX: Float,
    pieces: MutableList<MusclePiece>,
    splitLines: MutableList<SplitLine>,
) {
    val infos = paths.mapNotNull { parsePathInfo(it) }
    if (infos.size < 2) {
        infos.forEach { pieces.add(piece("abs", "abs", it.path)) }
        return
    }
    val lower = infos.maxByOrNull { it.bounds.height() }
    infos.forEach { info ->
        if (info === lower) {
            addHorizontalCarved(
                info = info,
                centerX = centerX,
                outerFraction = 0.62f,
                innerFraction = 0.56f,
                topSlug = "lower-abs",
                topParent = "abs",
                bottomSlug = "transverse-abdominis",
                bottomParent = "abs",
                pieces = pieces,
                splitLines = splitLines,
                fallbackSlug = "lower-abs",
            )
        } else {
            pieces.add(piece("upper-abs", "abs", info.path))
        }
    }
}

/** Cuádriceps: piezas existentes para central/interno/externo; de interno y externo se recortan sartorio y tensor. */
private fun addQuadricepsSide(
    paths: List<String>,
    centerX: Float,
    pieces: MutableList<MusclePiece>,
    splitLines: MutableList<SplitLine>,
) {
    val infos = paths.mapNotNull { parsePathInfo(it) }
    if (infos.size < 3) {
        infos.forEach { pieces.add(piece("quadriceps", "quadriceps", it.path)) }
        return
    }
    val main = infos.maxByOrNull { it.bounds.width() * it.bounds.height() }
    val others = infos.filter { it !== main }.sortedBy { abs(it.bounds.centerX() - centerX) }
    infos.forEach { info ->
        when {
            info === main -> pieces.add(piece("central-quad", "quadriceps", info.path))
            info === others.firstOrNull() -> {
                val split = verticalSplit(
                    bounds = info.bounds,
                    centerX = centerX,
                    topFraction = 0.70f,
                    bottomFraction = 0.68f,
                    bowFraction = 0.02f,
                )
                val sartorius = intersectPath(info.androidPath, split.first)
                val innerQuad = intersectPath(info.androidPath, split.second)
                if (sartorius != null && innerQuad != null) {
                    pieces.add(piece("sartorius", "sartorius", sartorius))
                    pieces.add(piece("inner-quad", "quadriceps", innerQuad))
                    splitLines.add(SplitLine(split.cut, info.path))
                } else {
                    pieces.add(piece("inner-quad", "quadriceps", info.path))
                }
            }
            else -> {
                val split = verticalSplit(
                    bounds = info.bounds,
                    centerX = centerX,
                    topFraction = 0.30f,
                    bottomFraction = 0.28f,
                    bowFraction = 0.02f,
                )
                val outerQuad = intersectPath(info.androidPath, split.first)
                val tensor = intersectPath(info.androidPath, split.second)
                if (outerQuad != null && tensor != null) {
                    pieces.add(piece("outer-quad", "quadriceps", outerQuad))
                    pieces.add(piece("tensor-fasciae-latae", "tensor-fasciae-latae", tensor))
                    splitLines.add(SplitLine(split.cut, info.path))
                } else {
                    pieces.add(piece("outer-quad", "quadriceps", info.path))
                }
            }
        }
    }
}

/** Aductores: una pieza ya dibujada o un corte medial para el grácil; el resto queda como aductores. */
private fun addAdductorsSide(
    paths: List<String>,
    centerX: Float,
    pieces: MutableList<MusclePiece>,
    splitLines: MutableList<SplitLine>,
) {
    val infos = paths.mapNotNull { parsePathInfo(it) }
    if (infos.isEmpty()) return
    if (infos.size >= 2) {
        val gracilis = infos.maxByOrNull { info ->
            info.bounds.height() / max(info.bounds.width(), 1f)
        }
        infos.forEach { info ->
            if (info === gracilis) {
                pieces.add(piece("gracilis", "gracilis", info.path))
            } else {
                pieces.add(piece("adductors", "adductors", info.path))
            }
        }
        return
    }
    val info = infos.first()
    val split = verticalSplit(
        bounds = info.bounds,
        centerX = centerX,
        topFraction = 0.70f,
        bottomFraction = 0.68f,
        bowFraction = 0.02f,
    )
    val gracilis = intersectPath(info.androidPath, split.first)
    val adductors = intersectPath(info.androidPath, split.second)
    if (gracilis != null && adductors != null) {
        pieces.add(piece("gracilis", "gracilis", gracilis))
        pieces.add(piece("adductors", "adductors", adductors))
        splitLines.add(SplitLine(split.cut, info.path))
    } else {
        pieces.add(piece("adductors", "adductors", info.path))
    }
}

/** Pecho: se parte el pectoral con una línea curva y del superior se recorta el pectoral menor. */
private fun addChestSide(
    paths: List<String>,
    centerX: Float,
    pieces: MutableList<MusclePiece>,
    splitLines: MutableList<SplitLine>,
) {
    paths.mapNotNull { parsePathInfo(it) }.forEach { info ->
        val split = horizontalSplit(
            bounds = info.bounds,
            centerX = centerX,
            outerFraction = 0.34f,
            innerFraction = 0.44f,
            bowFraction = 0.03f,
        )
        val upper = intersectPath(info.androidPath, split.first)
        val lower = intersectPath(info.androidPath, split.second)
        if (upper != null && lower != null) {
            splitLines.add(SplitLine(split.cut, info.path))
            val upperInfo = pathInfoOf(upper)
            if (upperInfo != null) {
                addVerticalCarved(
                    info = upperInfo,
                    centerX = centerX,
                    outerFraction = 0.32f,
                    bottomFraction = 0.30f,
                    innerSlug = "upper-chest",
                    innerParent = "chest",
                    outerSlug = "pectoralis-minor",
                    outerParent = "chest",
                    pieces = pieces,
                    splitLines = splitLines,
                    fallbackSlug = "upper-chest",
                )
            } else {
                pieces.add(piece("upper-chest", "chest", upper))
            }
            pieces.add(piece("lower-chest", "chest", lower))
        } else if (upper == null && lower == null) {
            pieces.add(piece("chest", "chest", info.path))
        } else {
            if (upper != null) pieces.add(piece("upper-chest", "chest", upper))
            if (lower != null) pieces.add(piece("lower-chest", "chest", lower))
        }
    }
}

/** Hombros: si el dibujo ya separa piezas se usa la interior; si es una sola pieza se divide con línea negra. */
private fun addDeltoidSide(
    paths: List<String>,
    centerX: Float,
    isBack: Boolean,
    pieces: MutableList<MusclePiece>,
    splitLines: MutableList<SplitLine>,
) {
    val infos = paths.mapNotNull { parsePathInfo(it) }
    if (infos.isEmpty()) return
    val childSlug = if (isBack) "rear-deltoid" else "front-deltoid"
    if (infos.size > 1) {
        val inner = infos.minByOrNull { abs(it.bounds.centerX() - centerX) }
        infos.forEach { info ->
            val slug = if (info === inner) childSlug else "lateral-deltoid"
            pieces.add(piece(slug, "deltoids", info.path))
        }
        return
    }
    val info = infos.first()
    val split = verticalSplit(
        bounds = info.bounds,
        centerX = centerX,
        topFraction = 0.50f,
        bottomFraction = 0.40f,
        bowFraction = 0.02f,
    )
    val inner = intersectPath(info.androidPath, split.first)
    val outer = intersectPath(info.androidPath, split.second)
    if (inner != null) pieces.add(piece(childSlug, "deltoids", inner))
    if (outer != null) pieces.add(piece("lateral-deltoid", "deltoids", outer))
    if (inner != null && outer != null) splitLines.add(SplitLine(split.cut, info.path))
    if (inner == null && outer == null) pieces.add(piece("deltoids", "deltoids", info.path))
}

/** Trapecio: superior/medio/inferior y recortes mediales para elevador de la escápula y romboides con líneas sobre el trazado. */
private fun addTrapeziusSide(
    paths: List<String>,
    centerX: Float,
    isBack: Boolean,
    pieces: MutableList<MusclePiece>,
    splitLines: MutableList<SplitLine>,
) {
    val infos = paths.mapNotNull { parsePathInfo(it) }
    infos.forEach { info ->
        if (!isBack) {
            pieces.add(piece("upper-trapezius", "trapezius", info.path))
            return@forEach
        }
        val first = horizontalSplit(
            bounds = info.bounds,
            centerX = centerX,
            outerFraction = 0.40f,
            innerFraction = 0.46f,
            bowFraction = 0.02f,
        )
        val upper = intersectPath(info.androidPath, first.first)
        val rest = intersectPath(info.androidPath, first.second)
        if (upper == null && rest == null) {
            pieces.add(piece("trapezius", "trapezius", info.path))
            return@forEach
        }
        if (upper != null) {
            val upperInfo = pathInfoOf(upper)
            if (upperInfo != null) {
                addVerticalCarved(
                    info = upperInfo,
                    centerX = centerX,
                    outerFraction = 0.70f,
                    bottomFraction = 0.68f,
                    innerSlug = "levator-scapulae",
                    innerParent = "levator-scapulae",
                    outerSlug = "upper-trapezius",
                    outerParent = "trapezius",
                    pieces = pieces,
                    splitLines = splitLines,
                    fallbackSlug = "upper-trapezius",
                )
            } else {
                pieces.add(piece("upper-trapezius", "trapezius", upper))
            }
        }
        if (rest == null) return@forEach
        splitLines.add(SplitLine(first.cut, info.path))
        val restInfo = pathInfoOf(rest)
        if (restInfo == null) {
            pieces.add(piece("lower-trapezius", "trapezius", rest))
            return@forEach
        }
        val second = horizontalSplit(
            bounds = restInfo.bounds,
            centerX = centerX,
            outerFraction = 0.50f,
            innerFraction = 0.56f,
            bowFraction = 0.02f,
        )
        val middle = intersectPath(restInfo.androidPath, second.first)
        val lower = intersectPath(restInfo.androidPath, second.second)
        if (middle != null) {
            val middleInfo = pathInfoOf(middle)
            if (middleInfo != null) {
                addVerticalCarved(
                    info = middleInfo,
                    centerX = centerX,
                    outerFraction = 0.68f,
                    bottomFraction = 0.66f,
                    innerSlug = "rhomboid-minor",
                    innerParent = "rhomboids",
                    outerSlug = "middle-trapezius",
                    outerParent = "trapezius",
                    pieces = pieces,
                    splitLines = splitLines,
                    fallbackSlug = "middle-trapezius",
                )
            } else {
                pieces.add(piece("middle-trapezius", "trapezius", middle))
            }
        }
        if (lower != null) {
            val lowerInfo = pathInfoOf(lower)
            if (lowerInfo != null) {
                addVerticalCarved(
                    info = lowerInfo,
                    centerX = centerX,
                    outerFraction = 0.66f,
                    bottomFraction = 0.64f,
                    innerSlug = "rhomboid-major",
                    innerParent = "rhomboids",
                    outerSlug = "lower-trapezius",
                    outerParent = "trapezius",
                    pieces = pieces,
                    splitLines = splitLines,
                    fallbackSlug = "lower-trapezius",
                )
            } else {
                pieces.add(piece("lower-trapezius", "trapezius", lower))
            }
        }
        if (middle != null && lower != null) splitLines.add(SplitLine(second.cut, rest))
        if (middle == null && lower == null) pieces.add(piece("trapezius", "trapezius", rest))
    }
}

/** Gemelos: las piezas superiores del trazado existente son gastrocnemio y las inferiores sóleo. */
private fun addCalvesSide(
    paths: List<String>,
    centerX: Float,
    pieces: MutableList<MusclePiece>,
    splitLines: MutableList<SplitLine>,
) {
    val infos = paths.mapNotNull { parsePathInfo(it) }
    if (infos.isEmpty()) return
    if (infos.size >= 2) {
        val sorted = infos.sortedBy { it.bounds.centerY() }
        val gastrocnemiusCount = (sorted.size + 1) / 2
        sorted.take(gastrocnemiusCount).forEach {
            pieces.add(piece("gastrocnemius", "calves", it.path))
        }
        sorted.drop(gastrocnemiusCount).forEach {
            pieces.add(piece("soleus", "calves", it.path))
        }
        return
    }
    val info = infos.first()
    val split = horizontalSplit(
        bounds = info.bounds,
        centerX = centerX,
        outerFraction = 0.48f,
        innerFraction = 0.52f,
        bowFraction = 0.02f,
    )
    val upper = intersectPath(info.androidPath, split.first)
    val lower = intersectPath(info.androidPath, split.second)
    if (upper != null) pieces.add(piece("gastrocnemius", "calves", upper))
    if (lower != null) pieces.add(piece("soleus", "calves", lower))
    if (upper != null && lower != null) splitLines.add(SplitLine(split.cut, info.path))
    if (upper == null && lower == null) pieces.add(piece("calves", "calves", info.path))
}

/** Espalda alta: dorsal ancho, redondo mayor y redondo menor; del menor se recorta el manguito rotador. */
private fun addUpperBackSide(
    paths: List<String>,
    centerX: Float,
    pieces: MutableList<MusclePiece>,
    splitLines: MutableList<SplitLine>,
) {
    val infos = paths.mapNotNull { parsePathInfo(it) }
    if (infos.size < 2) {
        infos.forEach { pieces.add(piece("upper-back", "upper-back", it.path)) }
        return
    }
    val latissimus = infos.maxByOrNull { it.bounds.width() * it.bounds.height() }
    pieces.add(piece("latissimus-dorsi", "upper-back", latissimus!!.path))
    val rest = infos.filter { it !== latissimus }
    if (rest.size == 1) {
        val info = rest.first()
        val split = horizontalSplit(
            bounds = info.bounds,
            centerX = centerX,
            outerFraction = 0.46f,
            innerFraction = 0.54f,
            bowFraction = 0.02f,
        )
        val minor = intersectPath(info.androidPath, split.first)
        val major = intersectPath(info.androidPath, split.second)
        if (minor != null) {
            addTeresMinorPieces(minor, centerX, pieces, splitLines)
        }
        if (major != null) pieces.add(piece("teres-major", "upper-back", major))
        if (minor != null && major != null) splitLines.add(SplitLine(split.cut, info.path))
        if (minor == null && major == null) pieces.add(piece("teres-major", "upper-back", info.path))
        return
    }
    val byY = rest.sortedBy { it.bounds.centerY() }
    addTeresMinorPieces(byY.first().path, centerX, pieces, splitLines)
    byY.drop(1).forEach { pieces.add(piece("teres-major", "upper-back", it.path)) }
}

private fun addTeresMinorPieces(
    minorPath: Path,
    centerX: Float,
    pieces: MutableList<MusclePiece>,
    splitLines: MutableList<SplitLine>,
) {
    val info = pathInfoOf(minorPath)
    if (info == null) {
        pieces.add(piece("teres-minor", "upper-back", minorPath))
        return
    }
    addHorizontalCarved(
        info = info,
        centerX = centerX,
        outerFraction = 0.46f,
        innerFraction = 0.42f,
        topSlug = "rotator-cuff",
        topParent = "rotator-cuff",
        bottomSlug = "teres-minor",
        bottomParent = "upper-back",
        pieces = pieces,
        splitLines = splitLines,
        fallbackSlug = "teres-minor",
    )
}

/** Espalda baja: erector y cuadrado lumbar recortados con multifidos y psoas mayor. */
private fun addLowerBackSide(
    paths: List<String>,
    centerX: Float,
    pieces: MutableList<MusclePiece>,
    splitLines: MutableList<SplitLine>,
) {
    val infos = paths.mapNotNull { parsePathInfo(it) }
    if (infos.size < 2) {
        infos.forEach { pieces.add(piece("lower-back", "lower-back", it.path)) }
        return
    }
    val erector = infos.maxByOrNull { it.bounds.width() * it.bounds.height() }!!
    addVerticalCarved(
        info = erector,
        centerX = centerX,
        outerFraction = 0.72f,
        bottomFraction = 0.70f,
        innerSlug = "multifidus",
        innerParent = "lower-back",
        outerSlug = "erector-spinae",
        outerParent = "lower-back",
        pieces = pieces,
        splitLines = splitLines,
        fallbackSlug = "erector-spinae",
    )
    infos.filter { it !== erector }.forEachIndexed { index, info ->
        if (index == 0) {
            addVerticalCarved(
                info = info,
                centerX = centerX,
                outerFraction = 0.72f,
                bottomFraction = 0.70f,
                innerSlug = "psoas-major",
                innerParent = "lower-back",
                outerSlug = "quadratus-lumborum",
                outerParent = "lower-back",
                pieces = pieces,
                splitLines = splitLines,
                fallbackSlug = "quadratus-lumborum",
            )
        } else {
            pieces.add(piece("quadratus-lumborum", "lower-back", info.path))
        }
    }
}

private fun buildMap(asset: MuscleBodyAsset): BuiltMuscleMap {
    val centerX = (asset.viewBox.originX + asset.viewBox.width / 2.0).toFloat()
    val isBack = asset.parts.any { it.slug == "gluteal" }
    val pieces = mutableListOf<MusclePiece>()
    val splitLines = mutableListOf<SplitLine>()
    asset.parts.forEach { part ->
        if (part.slug in DERIVED_SUBGROUP_SLUGS || part.slug in HIDDEN_ON_MAP_SLUGS) return@forEach
        when (part.slug) {
            "abs" -> {
                addAbsSide(part.left, centerX, pieces, splitLines)
                addAbsSide(part.right, centerX, pieces, splitLines)
                addPlain(part.common, "abs", pieces)
            }
            "quadriceps" -> {
                addQuadricepsSide(part.left, centerX, pieces, splitLines)
                addQuadricepsSide(part.right, centerX, pieces, splitLines)
                addPlain(part.common, "quadriceps", pieces)
            }
            "chest" -> {
                addChestSide(part.left, centerX, pieces, splitLines)
                addChestSide(part.right, centerX, pieces, splitLines)
                addPlain(part.common, "chest", pieces)
            }
            "deltoids" -> {
                addDeltoidSide(part.left, centerX, isBack, pieces, splitLines)
                addDeltoidSide(part.right, centerX, isBack, pieces, splitLines)
                addPlain(part.common, "deltoids", pieces)
            }
            "trapezius" -> {
                addPlain(part.common, "trapezius", pieces)
                addTrapeziusSide(part.left, centerX, isBack, pieces, splitLines)
                addTrapeziusSide(part.right, centerX, isBack, pieces, splitLines)
            }
            "calves" -> {
                addPlain(part.common, "calves", pieces)
                addCalvesSide(part.left, centerX, pieces, splitLines)
                addCalvesSide(part.right, centerX, pieces, splitLines)
            }
            "biceps" -> {
                addPlain(part.common, "biceps", pieces)
                addBicepsSide(part.left, centerX, pieces, splitLines)
                addBicepsSide(part.right, centerX, pieces, splitLines)
            }
            "triceps" -> {
                addPlain(part.common, "triceps", pieces)
                addTricepsSide(part.left, centerX, isBack, pieces, splitLines)
                addTricepsSide(part.right, centerX, isBack, pieces, splitLines)
            }
            "forearm" -> {
                addPlain(part.common, "forearm", pieces)
                addForearmSide(part.left, centerX, isBack, pieces, splitLines)
                addForearmSide(part.right, centerX, isBack, pieces, splitLines)
            }
            "hamstring" -> {
                addPlain(part.common, "hamstring", pieces)
                addHamstringSide(part.left, centerX, pieces, splitLines)
                addHamstringSide(part.right, centerX, pieces, splitLines)
            }
            "gluteal" -> {
                addPlain(part.common, "gluteal", pieces)
                addGlutealSide(part.left, centerX, pieces, splitLines)
                addGlutealSide(part.right, centerX, pieces, splitLines)
            }
            "adductors" -> {
                addPlain(part.common, "adductors", pieces)
                addAdductorsSide(part.left, centerX, pieces, splitLines)
                addAdductorsSide(part.right, centerX, pieces, splitLines)
            }
            "upper-back" -> {
                addPlain(part.common, "upper-back", pieces)
                addUpperBackSide(part.left, centerX, pieces, splitLines)
                addUpperBackSide(part.right, centerX, pieces, splitLines)
            }
            "lower-back" -> {
                addPlain(part.common, "lower-back", pieces)
                addLowerBackSide(part.left, centerX, pieces, splitLines)
                addLowerBackSide(part.right, centerX, pieces, splitLines)
            }
            else -> {
                addPlain(part.common, part.slug, pieces)
                addPlain(part.left, part.slug, pieces)
                addPlain(part.right, part.slug, pieces)
            }
        }
    }
    return BuiltMuscleMap(pieces = pieces, splitLines = splitLines)
}

internal fun mapPieceSlugs(asset: MuscleBodyAsset): Set<String> =
    buildMap(asset).pieces.mapTo(mutableSetOf()) { it.slug }

/** Altura proporcional al cuerpo del mapa, igual en Recuperación, planes y sesiones. */
internal fun muscleMapHeight(
    maxWidth: Dp,
    viewBox: BodyViewBox,
    maxHeight: Dp = 680.dp,
): Dp {
    val mapRatio = (viewBox.width / viewBox.height)
        .toFloat()
        .coerceIn(0.30f, 0.85f)
    return (maxWidth / mapRatio).coerceAtMost(maxHeight)
}

@Composable
fun MuscleMapCanvas(
    asset: MuscleBodyAsset,
    recovery: Map<String, MuscleRecovery>,
    selectedMuscleId: String?,
    onMuscleClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    colorsOverride: Map<String, Color>? = null,
    interactive: Boolean = true,
    mapDescriptionOverride: String? = null,
) {
    val colors = LocalExtendedColors.current
    val feedback = rememberFeedback()
    val currentFeedback by rememberUpdatedState(feedback)
    val mapDescription = mapDescriptionOverride ?: stringResource(R.string.recovery_map_description)
    val builtMap = remember(asset) {
        val key = assetCacheKey(asset)
        builtMapCache[key] ?: buildMap(asset).also { builtMapCache[key] = it }
    }
    val pieces = builtMap.pieces
    val splitLines = builtMap.splitLines
    val currentSelectedId by rememberUpdatedState(selectedMuscleId)
    val currentOnMuscleClick by rememberUpdatedState(onMuscleClick)
    val currentColorsOverride by rememberUpdatedState(colorsOverride)
    val highlightedPieces = remember(pieces, selectedMuscleId) {
        selectedMuscleId?.let { selected ->
            val ownPieces = pieces.filter { it.slug == selected }
            ownPieces.ifEmpty {
                val groupId = RecoveryEngine.groupIdFor(selected) ?: selected
                pieces.filter { parsed ->
                    parsed.parentSlug == groupId || RecoveryEngine.groupIdFor(parsed.slug) == groupId
                }
            }
        }.orEmpty()
    }

    fun colorFor(slug: String): Color {
        val customColors = colorsOverride
        if (customColors != null) {
            val effectiveSlug = if (slug in customColors) {
                slug
            } else {
                pieces.firstOrNull { it.slug == slug }?.parentSlug ?: slug
            }
            return customColors[effectiveSlug]
                ?: customColors[slug]
                ?: if (slug == "hair") colors.bgRaised2 else colors.mutedFill
        }
        val effectiveSlug = if (recovery.containsKey(slug)) {
            slug
        } else {
            pieces.firstOrNull { it.slug == slug }?.parentSlug ?: slug
        }
        val state = recovery[effectiveSlug] ?: return if (slug == "hair") colors.bgRaised2 else colors.mutedFill
        return recoveryColorForPercent(
            state.recoveryPercent,
            colors.danger,
            colors.warn,
            colors.sage,
            colors.mutedFill,
        )
    }

    val coloredPieces = remember(pieces, recovery, colors, colorsOverride) {
        pieces.map { it to colorFor(it.slug) }
    }
    val highlightFill = colors.ember.copy(alpha = 0.16f)
    val highlightStrokeColor = colors.ember.copy(alpha = 0.95f)
    val zoomState = remember(asset) { mutableFloatStateOf(MuscleMapTransform.MIN_ZOOM) }
    val panState = remember(asset) { mutableStateOf(Offset.Zero) }
    val currentZoom = zoomState.floatValue
    val currentPan = panState.value
    val interactionModifier = if (interactive) {
        Modifier.pointerInput(pieces, asset.viewBox, zoomState, panState) {
            val vb = asset.viewBox
            val vbWidth = vb.width.toFloat()
            val vbHeight = vb.height.toFloat()
            fun fitMetrics(): FloatArray {
                val baseScale = MuscleMapTransform.fitScale(
                    viewportWidth = size.width.toFloat(),
                    viewportHeight = size.height.toFloat(),
                    viewBoxWidth = vbWidth,
                    viewBoxHeight = vbHeight,
                )
                val contentWidth = vbWidth * baseScale
                val contentHeight = vbHeight * baseScale
                return floatArrayOf(
                    baseScale,
                    contentWidth,
                    contentHeight,
                    (size.width - contentWidth) / 2f,
                    (size.height - contentHeight) / 2f,
                )
            }
            fun hitAt(tap: Offset): MusclePiece? {
                val metrics = fitMetrics()
                val baseScale = metrics[0]
                val baseOffsetX = metrics[3]
                val baseOffsetY = metrics[4]
                val pan = MuscleMapTransform.clampPan(
                    pan = panState.value,
                    zoom = zoomState.floatValue,
                    viewportWidth = size.width.toFloat(),
                    viewportHeight = size.height.toFloat(),
                    contentWidth = metrics[1],
                    contentHeight = metrics[2],
                )
                val viewBoxPoint = MuscleMapTransform.screenToViewBox(
                    screenPoint = tap,
                    zoom = zoomState.floatValue,
                    pan = pan,
                    viewportWidth = size.width.toFloat(),
                    viewportHeight = size.height.toFloat(),
                    baseScale = baseScale,
                    baseOffsetX = baseOffsetX,
                    baseOffsetY = baseOffsetY,
                    originX = vb.originX,
                    originY = vb.originY,
                )
                val vx = viewBoxPoint.x.toInt()
                val vy = viewBoxPoint.y.toInt()
                return pieces.asReversed().firstOrNull { parsed ->
                    parsed.region?.contains(vx, vy) == true
                }
            }
            var lastTapSlug: String? = null
            var lastTapDownTime = 0L
            var lastTapPreSelected: String? = null
            var lastEmptyTapDownTime: Long? = null
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var transformed = false
                var canceledTap = false
                var multiTouch = false
                var pastTouchSlop = false
                var accumulatedPan = Offset.Zero
                var accumulatedZoom = 1f
                var activePointerCount = 1
                var upPosition: Offset? = null
                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) {
                        upPosition = event.changes.firstOrNull()?.position
                        break
                    }
                    val pressedCount = pressed.size
                    if (pressedCount > 1) multiTouch = true
                    if (pressedCount != activePointerCount) {
                        activePointerCount = pressedCount
                        accumulatedPan = Offset.Zero
                        accumulatedZoom = 1f
                        continue
                    }
                    val zoomChange = event.calculateZoom()
                    val panChange = event.calculatePan()
                    val centroid = event.calculateCentroid(useCurrent = false)
                    val metrics = fitMetrics()
                    val atFitScale = zoomState.floatValue <= MuscleMapTransform.MIN_ZOOM + 0.001f
                    if (pressedCount == 1 && atFitScale) {
                        // Sin zoom no hay desplazamiento posible dentro de los límites:
                        // no consumimos para permitir el scroll vertical de la pantalla.
                        accumulatedPan += panChange
                        if (accumulatedPan.getDistance() > viewConfiguration.touchSlop) {
                            canceledTap = true
                        }
                    } else if (!pastTouchSlop) {
                        accumulatedPan += panChange
                        accumulatedZoom *= zoomChange
                        val zoomMotion = abs(1f - accumulatedZoom) *
                            min(size.width.toFloat(), size.height.toFloat())
                        if (zoomMotion > viewConfiguration.touchSlop ||
                            accumulatedPan.getDistance() > viewConfiguration.touchSlop
                        ) {
                            pastTouchSlop = true
                            val (newZoom, newPan) = MuscleMapTransform.updateTransform(
                                zoom = zoomState.floatValue,
                                pan = panState.value,
                                zoomChange = accumulatedZoom,
                                panChange = accumulatedPan,
                                centroid = centroid,
                                viewportWidth = size.width.toFloat(),
                                viewportHeight = size.height.toFloat(),
                                contentWidth = metrics[1],
                                contentHeight = metrics[2],
                            )
                            zoomState.floatValue = newZoom
                            panState.value = newPan
                            transformed = true
                        }
                    } else if (zoomChange != 1f || panChange != Offset.Zero) {
                        val (newZoom, newPan) = MuscleMapTransform.updateTransform(
                            zoom = zoomState.floatValue,
                            pan = panState.value,
                            zoomChange = zoomChange,
                            panChange = panChange,
                            centroid = centroid,
                            viewportWidth = size.width.toFloat(),
                            viewportHeight = size.height.toFloat(),
                            contentWidth = metrics[1],
                            contentHeight = metrics[2],
                        )
                        zoomState.floatValue = newZoom
                        panState.value = newPan
                        transformed = true
                    }
                    if (pastTouchSlop) {
                        event.changes.forEach { change ->
                            if (change.position != change.previousPosition) change.consume()
                        }
                    }
                    upPosition = pressed.first().position
                }
                if (!transformed && !canceledTap && !multiTouch) {
                    val up = upPosition ?: return@awaitEachGesture
                    val hit = hitAt(up)?.takeUnless { it.slug in NON_INTERACTIVE_SLUGS }
                    val timeout = viewConfiguration.doubleTapTimeoutMillis
                    val tapTime = down.uptimeMillis
                    if (hit == null) {
                        val previousEmptyTap = lastEmptyTapDownTime
                        lastTapSlug = null
                        lastTapPreSelected = null
                        if (previousEmptyTap != null && tapTime - previousEmptyTap <= timeout) {
                            lastEmptyTapDownTime = null
                            zoomState.floatValue = MuscleMapTransform.MIN_ZOOM
                            panState.value = Offset.Zero
                        } else {
                            lastEmptyTapDownTime = tapTime
                        }
                        return@awaitEachGesture
                    }
                    lastEmptyTapDownTime = null
                    val samePiece = lastTapSlug == hit.slug && tapTime - lastTapDownTime <= timeout
                    if (samePiece) {
                        val preSelected = lastTapPreSelected
                        lastTapSlug = null
                        lastTapDownTime = 0L
                        lastTapPreSelected = null
                        val groupId = RecoveryEngine.groupIdFor(hit.slug)
                        val target = if (groupId != null && preSelected != groupId) groupId else hit.slug
                        currentFeedback(UiSound.SELECTION)
                        currentOnMuscleClick(target)
                    } else {
                        lastTapSlug = hit.slug
                        lastTapDownTime = tapTime
                        lastTapPreSelected = currentSelectedId
                        currentFeedback(UiSound.SELECTION)
                        currentOnMuscleClick(hit.slug)
                    }
                }
            }
        }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .semantics { contentDescription = mapDescription }
            .then(interactionModifier),
    ) {
        val vb = asset.viewBox
        val vbWidth = vb.width.toFloat()
        val vbHeight = vb.height.toFloat()
        val scaleValue = MuscleMapTransform.fitScale(
            viewportWidth = size.width,
            viewportHeight = size.height,
            viewBoxWidth = vbWidth,
            viewBoxHeight = vbHeight,
        )
        val contentWidth = vbWidth * scaleValue
        val contentHeight = vbHeight * scaleValue
        val offsetX = (size.width - contentWidth) / 2f
        val offsetY = (size.height - contentHeight) / 2f
        val zoom = currentZoom.coerceIn(MuscleMapTransform.MIN_ZOOM, MuscleMapTransform.MAX_ZOOM)
        val pan = MuscleMapTransform.clampPan(
            pan = currentPan,
            zoom = zoom,
            viewportWidth = size.width,
            viewportHeight = size.height,
            contentWidth = contentWidth,
            contentHeight = contentHeight,
        )
        val viewportCenter = Offset(size.width / 2f, size.height / 2f)
        val strokeScale = (scaleValue * zoom).coerceAtLeast(0.0001f)
        clipRect {
            withTransform({
                translate(left = pan.x, top = pan.y)
                scale(scaleX = zoom, scaleY = zoom, pivot = viewportCenter)
            }) {
                translate(left = offsetX - vb.originX.toFloat() * scaleValue, top = offsetY - vb.originY.toFloat() * scaleValue) {
                    scale(scaleX = scaleValue, scaleY = scaleValue, pivot = Offset.Zero) {
                        val separatorStroke = Stroke(
                            width = 1.1.dp.toPx() / strokeScale,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        )
                        val splitStroke = Stroke(
                            width = 1.7.dp.toPx() / strokeScale,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        )
                        val highlightStroke = Stroke(
                            width = 1.9.dp.toPx() / strokeScale,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        )
                        coloredPieces.forEach { (parsed, color) ->
                            drawPath(path = parsed.path, color = color)
                        }
                        // Líneas negras entre músculos y subpartes existentes (incluidas las curvas de división).
                        coloredPieces.forEach { (parsed, _) ->
                            if (parsed.slug != "hair") {
                                drawPath(path = parsed.path, color = SEPARATOR_COLOR, style = separatorStroke)
                            }
                        }
                        // Las curvas de división de pecho, hombro y trapecio van algo más marcadas.
                        splitLines.forEach { split ->
                            clipPath(split.clipPath) {
                                drawPath(path = split.path, color = SEPARATOR_COLOR, style = splitStroke)
                            }
                        }
                        highlightedPieces.forEach { parsed ->
                            drawPath(path = parsed.path, color = highlightFill)
                            drawPath(path = parsed.path, color = highlightStrokeColor, style = highlightStroke)
                        }
                    }
                }
            }
        }
    }
}
