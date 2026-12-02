package ca.cgagnier.wlednativeandroid.ui.theme.holiday

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ca.cgagnier.wlednativeandroid.domain.HolidayTheme
import ca.cgagnier.wlednativeandroid.ui.theme.LocalHolidayTheme
import ca.cgagnier.wlednativeandroid.ui.theme.currentIsDarkTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val HALF = 0.5f
private const val PI_F = PI.toFloat()
private const val TWO_PI = (2.0 * PI).toFloat()
private const val PIXEL_CELL_DP = 2.25f
private const val SNOW_PIXEL_CELL_DP = 1.75f
private const val DEFAULT_CARD_CORNER_DP = 12f
private const val WINTER_CARD_TOP_CLEARANCE_DP = 7.5f
private const val CELL_OVERLAP_PX = 0.4f

private const val SNOW_CREST_ALPHA_DARK = 0.94f
private const val SNOW_CREST_ALPHA_LIGHT = 0.98f
private const val SNOW_MID_ALPHA_DARK = 0.92f
private const val SNOW_MID_ALPHA_LIGHT = 0.96f
private const val SNOW_LIP_ALPHA_DARK = 0.88f
private const val SNOW_LIP_ALPHA_LIGHT = 0.94f
private const val SNOW_DARK_SHADOW_ALPHA = 0.38f
private const val SNOW_LIGHT_SHADOW_ALPHA = 0.22f
private const val SNOW_LIGHT_OUTLINE_ALPHA = 0.36f
private const val SNOW_LIGHT_OUTLINE_STROKE_DP = 0.75f
private const val SNOW_CORNER_INSET_RATIO = 0.42f
private const val SNOW_MIN_WIDTH_CELLS = 4f
private const val SNOW_MIN_COLS = 6
private const val SNOW_PHASE_COUNT = 4
private const val SNOW_PHASE_SCALLOP_IDX = 2
private const val SNOW_PHASE_LOBE_IDX = 3
private const val SNOW_EDGE_TAPER = 0.10f
private const val SNOW_MIN_ENVELOPE = 0.14f
private const val SNOW_DRIFT_SKEW_RANGE = 0.42f
private const val SNOW_HILL_CYCLES_1 = 1.4f
private const val SNOW_HILL_CYCLES_2 = 3.0f
private const val SNOW_HILL_BASE = 0.28f
private const val SNOW_HILL_WEIGHT_1 = 0.50f
private const val SNOW_HILL_WEIGHT_2 = 0.22f
private const val SNOW_RISE_BASE = 0.70f
private const val SNOW_RISE_SPAN = 3.10f
private const val SNOW_MAX_RISE_CELLS = 4
private const val SNOW_SCALLOP_CYCLES = 7.5f
private const val SNOW_LOBE_CYCLES = 2.2f
private const val SNOW_LOBE_BASE = 0.45f
private const val SNOW_LOBE_SPAN = 0.55f
private const val SNOW_DRAPE_BASE = 0.80f
private const val SNOW_DRAPE_SPAN = 3.00f
private const val SNOW_MAX_DRAPE_CELLS = 4
private const val SNOW_PARTIAL_PATCH_CHANCE = 0.50f
private const val SNOW_PATCH_1_START_BASE = 0.03f
private const val SNOW_PATCH_1_START_SPAN = 0.06f
private const val SNOW_PATCH_1_WIDTH_BASE = 0.24f
private const val SNOW_PATCH_1_WIDTH_SPAN = 0.12f
private const val SNOW_PATCH_2_START_BASE = 0.46f
private const val SNOW_PATCH_2_START_SPAN = 0.10f
private const val SNOW_PATCH_2_WIDTH_BASE = 0.26f
private const val SNOW_PATCH_2_WIDTH_SPAN = 0.12f
private const val SNOW_PATCH_3_GAP = 0.06f
private const val SNOW_PATCH_3_START_MIN = 0.84f
private const val SNOW_PATCH_3_WIDTH_BASE = 0.10f
private const val SNOW_PATCH_3_WIDTH_SPAN = 0.05f
private const val SNOW_PATCH_3_SKIP_CHANCE = 0.35f
private const val SNOW_PATCH_MIN_COLS = 5
private const val SNOW_PATCH_DOME_WEIGHT = 0.72f
private const val SNOW_PATCH_ENV_WEIGHT = 0.28f
private const val SNOW_PATCH_EDGE_TAPER = 0.18f
private const val SNOW_PATCH_RIPPLE_BASE = 0.78f
private const val SNOW_PATCH_RIPPLE_SPAN = 0.22f
private const val SNOW_PATCH_RIPPLE_CYCLES = 1.6f
private const val SNOW_PATCH_RISE_BASE = 2.4f
private const val SNOW_PATCH_RISE_SPAN = 1.3f
private const val SNOW_PATCH_SCALLOP_BASE = 0.52f
private const val SNOW_PATCH_SCALLOP_SPAN = 0.48f
private const val SNOW_PATCH_SCALLOP_CYCLES = 3.4f
private const val SNOW_PATCH_DRAPE_BASE = 1.9f
private const val SNOW_PATCH_DRAPE_SPAN = 1.5f
private const val SNOW_PATCH_MAX_DRAPE_CELLS = 3
private const val SNOW_SEED_PRIME = 7919
private const val SNOW_SEED_OFFSET = 42
private const val SNOW_LED_WHITE_MIX = 0.50f
private const val SNOW_LED_DARK_TINT = 0.34f
private const val SNOW_SHADOW_LED_TINT = 0.16f

private const val FROST_SEED_MULT = 31
private const val FROST_SEED_ADD = 7
private const val FROST_RNG_PRIME = 104729
private const val FROST_RNG_OFFSET = 37
private const val FROST_MIN_SIZE_CELLS = 3f
private const val FROST_RIM_INSET_DP = 0.45f
private const val FROST_RIM_STROKE_DP = 0.85f
private const val FROST_REACH_SCALE = 0.84f
private const val FROST_CARD_REACH_X_RATIO = 0.22f
private const val FROST_CARD_REACH_X_MAX_DP = 56f
private const val FROST_CARD_REACH_Y_RATIO = 0.50f
private const val FROST_CARD_REACH_Y_MAX_DP = 44f
private const val FROST_MIN_SPAN_CELLS = 3
private const val FROST_CORNER_WEIGHT_MIN = 0.14f
private const val FROST_CORNER_COUNT = 4
private const val BAYER_MASK = 3
private const val BAYER_SHIFT_HIGH = 3
private const val BAYER_DIVISOR = 16f
private const val FROST_EDGE_HUG_MIN_WEIGHT = 1.55f
private const val FROST_EDGE_HUG_MAX_WEIGHT = 0.45f
private const val FROST_FIELD_POW = 1.68f
private const val FROST_BAYER_SCALE = 0.86f
private const val FROST_BAYER_BIAS = 0.10f
private const val FROST_BAYER_ALPHA_BASE = 0.12f
private const val FROST_BAYER_ALPHA_SPAN = 0.36f
private const val FROST_BAYER_ALPHA_MIN = 0.08f
private const val FROST_BAYER_ALPHA_MAX = 0.44f

private const val CARD_CORNER_TL_WEIGHT = 0.08f
private const val CARD_CORNER_TR_WEIGHT = 0.80f
private const val CARD_CORNER_BL_WEIGHT = 0.88f
private const val CARD_CORNER_BR_WEIGHT = 1.00f

private const val FROST_CRYSTAL_COUNT = 9
private const val FROST_CRYSTAL_MAX_COUNT = 11
private const val FROST_CRYSTAL_T_POW = 1.55f
private const val FROST_CRYSTAL_START_SPAN = 0.85f
private const val FROST_CRYSTAL_SLOPES = 3
private const val FROST_CRYSTAL_STEPS = 10
private const val FROST_CRYSTAL_STEP_T_FALLOFF = 0.68f
private const val FROST_CRYSTAL_STEP_MIN_RAND = 0.55f
private const val FROST_CRYSTAL_STEP_RAND_SPAN = 0.55f
private const val FROST_CRYSTAL_ALPHA_BASE = 0.24f
private const val FROST_CRYSTAL_ALPHA_FADE = 0.34f
private const val FROST_BARB_LONG_THRESHOLD = 0.52f
private const val FROST_BARB_ALPHA_SCALE = 0.52f
private const val FROST_BARB_EDGE_SCALE = 0.70f

private const val FROST_TIER_COUNT = 4
private const val FROST_TIER_OUTER_BRIGHT_IDX = 0
private const val FROST_TIER_MID_COOL_IDX = 1
private const val FROST_TIER_INNER_LIT_IDX = 2
private const val FROST_TIER_FRINGE_IDX = 3
private const val FROST_TIER_OUTER_EDGE_MIN = 0.62f
private const val FROST_TIER_OUTER_ALPHA_MIN = 0.28f
private const val FROST_TIER_MID_EDGE_MIN = 0.36f
private const val FROST_TIER_INNER_ALPHA_MIN = 0.16f
private const val FROST_TIER_0_ALPHA = 0.21f
private const val FROST_TIER_1_ALPHA = 0.155f
private const val FROST_TIER_2_ALPHA = 0.11f
private const val FROST_TIER_3_ALPHA = 0.068f
private const val FROST_TIER_0_TINT = 0.18f
private const val FROST_TIER_1_TINT = 0.45f
private const val FROST_TIER_2_TINT = 0.74f
private const val FROST_TIER_3_TINT = 0.88f

private const val FROST_LIGHT_ALPHA_0 = 0.86f
private const val FROST_LIGHT_ALPHA_1 = 0.68f
private const val FROST_LIGHT_ALPHA_2 = 0.45f
private const val FROST_LIGHT_ALPHA_3 = 0.26f
private const val FROST_LIGHT_RIM_START_ALPHA = 0.35f
private const val FROST_LIGHT_RIM_MID_ALPHA = 0.38f
private const val FROST_LIGHT_RIM_END_ALPHA = 0.72f

private const val FROST_DARK_RIM_ALPHA = 0.177f
private const val FROST_RIM_START_RATIO = 0.45f
private const val FROST_RIM_MID_RATIO = 0.14f
private const val FROST_RIM_STOP_1 = 0.35f
private const val FROST_RIM_STOP_2 = 0.65f

private const val LED_TINT_STRENGTH = 0.78f
private const val LED_DARK_WHITE_LIFT = 0.36f
private const val SMOOTHSTEP_COEFF = 3f

private const val SNOW_MID_DARK_HEX = 0xFFECF6FFL
private const val SNOW_MID_LIGHT_HEX = 0xFFF6FBFFL
private const val SNOW_LIP_DARK_HEX = 0xFFC5DFF5L
private const val SNOW_LIP_LIGHT_HEX = 0xFFCFEAFFL
private const val SNOW_SHADOW_DARK_HEX = 0xFF040B14L
private const val SNOW_SHADOW_LIGHT_HEX = 0xFF6EA3CFL
private const val SNOW_OUTLINE_LIGHT_HEX = 0xFF96CAF2L
private const val FROST_ICE_DARK_HEX = 0xFFEAF6FFL
private const val FROST_INNER_DARK_HEX = 0xFFBFE2FFL
private const val FROST_BASE_ICE_DARK_HEX = 0xFFE6F4FFL
private const val FROST_LIGHT_T1_HEX = 0xFFD9F1FFL
private const val FROST_LIGHT_T2_HEX = 0xFFB3DFFFL
private const val FROST_LIGHT_T3_HEX = 0xFF9CD4FAL
private const val FROST_LIGHT_RIM_MID_HEX = 0xFFBEE3FFL

private val CardCornerWeights = floatArrayOf(
    CARD_CORNER_TL_WEIGHT,
    CARD_CORNER_TR_WEIGHT,
    CARD_CORNER_BL_WEIGHT,
    CARD_CORNER_BR_WEIGHT,
)

private data class PixelSnowSpec(
    val width: Float,
    val height: Float,
    val cornerRadiusPx: Float,
    val cellPx: Float,
    val seed: Int,
    val isDark: Boolean,
    val ledTint: Color?,
)

private data class PixelFrostSpec(
    val width: Float,
    val height: Float,
    val cornerRadiusPx: Float,
    val cellPx: Float,
    val seed: Int,
    val isDark: Boolean,
    val ledTint: Color?,
)

private data class PixelSnowPaths(
    val crest: Path = Path(),
    val mid: Path = Path(),
    val lip: Path = Path(),
    val shadow: Path = Path(),
    val topOutline: Path? = null,
)

private data class PixelSnowColors(
    val crest: Color,
    val mid: Color,
    val lip: Color,
    val shadow: Color,
    val topOutline: Color,
    val topOutlineStrokePx: Float,
)

private class PixelSnowDrawCache(val paths: PixelSnowPaths, val colors: PixelSnowColors)

private class PixelFrostDrawCache(
    val clipPath: Path,
    val tierPaths: Array<Path>,
    val tierColors: Array<Color>,
    val rimPath: Path,
    val rimBrush: Brush,
    val rimStrokePx: Float,
)

private class CornerScratchBuffer(val maxCols: Int, val maxRows: Int) {
    val alphas = FloatArray(maxCols * maxRows)
    val edgeProxs = FloatArray(maxCols * maxRows)
    var activeCols: Int = 0
        private set
    var activeRows: Int = 0
        private set

    fun reset(spanCols: Int, spanRows: Int) {
        activeCols = spanCols
        activeRows = spanRows
        for (dr in 0 until spanRows) {
            val rowOffset = dr * maxCols
            for (dc in 0 until spanCols) {
                alphas[rowOffset + dc] = 0f
                edgeProxs[rowOffset + dc] = 0f
            }
        }
    }

    fun record(dc: Int, dr: Int, alpha: Float, edgeProx: Float) {
        if (dc !in 0 until activeCols || dr !in 0 until activeRows) return
        val idx = dr * maxCols + dc
        if (alpha > alphas[idx]) {
            alphas[idx] = alpha
            edgeProxs[idx] = edgeProx
        }
    }
}

private data class FrostBuildContext(
    val spec: PixelFrostSpec,
    val cols: Int,
    val rows: Int,
    val reachCols: Int,
    val reachRows: Int,
    val scratch: CornerScratchBuffer,
    val rng: Random,
    val tierPaths: Array<Path>,
)

private data class CornerFrame(
    val isLeft: Boolean,
    val isTop: Boolean,
    val cols: Int,
    val rows: Int,
    val spanCols: Int,
    val spanRows: Int,
    val weight: Float,
)

private data class SnowSegmentState(
    val spec: PixelSnowSpec,
    val paths: PixelSnowPaths,
    var outlineStarted: Boolean = false,
    var prevTopY: Float = 0f,
)

private data class SnowSpan(
    val startCol: Int,
    val endCol: Int,
    val isFullDrift: Boolean,
    val riseScale: Float,
    val drapeScale: Float,
    val driftSkew: Float,
    val phases: FloatArray,
)

/**
 * Returns the extra top clearance needed when [HolidayTheme.WinterHolidays] is active so the
 * pixel snow cap sitting above a card's top border is not clipped by tight parent bounds.
 */
@Composable
fun winterHolidayCardTopPadding(baseTop: Dp = 0.dp): Dp =
    if (LocalHolidayTheme.current == HolidayTheme.WinterHolidays) {
        maxOf(baseTop, WINTER_CARD_TOP_CLEARANCE_DP.dp)
    } else {
        baseTop
    }

/**
 * Draws a procedural pixel-art snow cap (deterministically mixing full scalloped snowdrifts and
 * smaller partial snow patches per card) along the top edge and Bayer-dithered pixel frost in the
 * corners when [HolidayTheme.WinterHolidays] is active.
 *
 * Place this modifier outside `.clip(...)` so the snow cap can sit naturally above the top border.
 * All geometry is pre-merged into cached [Path] buckets in [drawWithCache] for minimal draw cost.
 */
@Composable
fun Modifier.winterHolidayCardDecoration(
    seed: Int = 1,
    cornerRadius: Dp = DEFAULT_CARD_CORNER_DP.dp,
    ledAccentColor: Color? = null,
): Modifier {
    if (LocalHolidayTheme.current != HolidayTheme.WinterHolidays) return this
    val isDark = currentIsDarkTheme()
    val effectiveLedTint = if (isDark) ledAccentColor else null

    return drawWithCache {
        val radiusPx = cornerRadius.toPx().coerceAtMost(min(size.width, size.height) * HALF)
        val snowCache = buildPixelSnowCache(
            PixelSnowSpec(
                width = size.width,
                height = size.height,
                cornerRadiusPx = radiusPx,
                cellPx = SNOW_PIXEL_CELL_DP.dp.toPx(),
                seed = seed,
                isDark = isDark,
                ledTint = effectiveLedTint,
            ),
        )
        val frostCache = buildPixelFrostCache(
            PixelFrostSpec(
                width = size.width,
                height = size.height,
                cornerRadiusPx = radiusPx,
                cellPx = PIXEL_CELL_DP.dp.toPx(),
                seed = seed * FROST_SEED_MULT + FROST_SEED_ADD,
                isDark = isDark,
                ledTint = effectiveLedTint,
            ),
        )

        onDrawWithContent {
            drawContent()
            drawPixelFrost(frostCache)
            drawPixelSnow(snowCache)
        }
    }
}

private fun CacheDrawScope.buildPixelSnowCache(spec: PixelSnowSpec): PixelSnowDrawCache? {
    if (spec.width <= spec.cellPx * SNOW_MIN_WIDTH_CELLS || spec.height <= spec.cellPx * 2f) return null

    val insetPx = spec.cornerRadiusPx * SNOW_CORNER_INSET_RATIO
    val startCol = ceil(insetPx / spec.cellPx).toInt().coerceAtLeast(1)
    val maxCol = (spec.width / spec.cellPx).toInt() - 1
    val endCol = floor((spec.width - insetPx) / spec.cellPx).toInt().coerceAtMost(maxCol)
    if (endCol - startCol <= SNOW_MIN_COLS) return null

    val rng = Random(spec.seed * SNOW_SEED_PRIME + SNOW_SEED_OFFSET)
    val spans = buildSnowSpans(startCol = startCol, endCol = endCol, rng = rng)
    val state = SnowSegmentState(
        spec = spec,
        paths = PixelSnowPaths(topOutline = if (!spec.isDark) Path() else null),
    )

    for (span in spans) {
        state.outlineStarted = false
        appendSnowSpan(span = span, state = state)
    }

    return PixelSnowDrawCache(paths = state.paths, colors = buildSnowColors(spec))
}

private fun buildSnowSpans(startCol: Int, endCol: Int, rng: Random): List<SnowSpan> {
    if (rng.nextFloat() >= SNOW_PARTIAL_PATCH_CHANCE) {
        return listOf(
            SnowSpan(
                startCol = startCol,
                endCol = endCol,
                isFullDrift = true,
                riseScale = 1f,
                drapeScale = 1f,
                driftSkew = (rng.nextFloat() - HALF) * SNOW_DRIFT_SKEW_RANGE,
                phases = FloatArray(SNOW_PHASE_COUNT) { rng.nextFloat() * TWO_PI },
            ),
        )
    }

    val p1Start = SNOW_PATCH_1_START_BASE + rng.nextFloat() * SNOW_PATCH_1_START_SPAN
    val p1Width = SNOW_PATCH_1_WIDTH_BASE + rng.nextFloat() * SNOW_PATCH_1_WIDTH_SPAN
    val p2Start = SNOW_PATCH_2_START_BASE + rng.nextFloat() * SNOW_PATCH_2_START_SPAN
    val p2Width = SNOW_PATCH_2_WIDTH_BASE + rng.nextFloat() * SNOW_PATCH_2_WIDTH_SPAN
    val p3Start = max(p2Start + p2Width + SNOW_PATCH_3_GAP, SNOW_PATCH_3_START_MIN)
    val p3Width = SNOW_PATCH_3_WIDTH_BASE + rng.nextFloat() * SNOW_PATCH_3_WIDTH_SPAN

    return buildList {
        createPatchSpan(startCol, endCol, p1Start, p1Width, rng)?.let(::add)
        createPatchSpan(startCol, endCol, p2Start, p2Width, rng)?.let(::add)
        if (rng.nextFloat() >= SNOW_PATCH_3_SKIP_CHANCE) {
            createPatchSpan(startCol, endCol, p3Start, p3Width, rng)?.let(::add)
        }
    }
}

private fun createPatchSpan(
    usableStart: Int,
    usableEnd: Int,
    startFrac: Float,
    widthFrac: Float,
    rng: Random,
): SnowSpan? {
    val usableSpan = usableEnd - usableStart
    val colStart = (usableStart + (startFrac * usableSpan).roundToInt()).coerceIn(usableStart, usableEnd)
    val colEnd = (colStart + (widthFrac * usableSpan).roundToInt()).coerceAtMost(usableEnd)
    if (colEnd - colStart < SNOW_PATCH_MIN_COLS) return null
    return SnowSpan(
        startCol = colStart,
        endCol = colEnd,
        isFullDrift = false,
        riseScale = SNOW_PATCH_RISE_BASE + rng.nextFloat() * SNOW_PATCH_RISE_SPAN,
        drapeScale = SNOW_PATCH_DRAPE_BASE + rng.nextFloat() * SNOW_PATCH_DRAPE_SPAN,
        driftSkew = 0f,
        phases = floatArrayOf(rng.nextFloat() * TWO_PI, rng.nextFloat() * TWO_PI),
    )
}

private fun appendSnowSpan(span: SnowSpan, state: SnowSegmentState) {
    val totalCols = (span.endCol - span.startCol).toFloat()
    for (col in span.startCol..span.endCol) {
        val u = (col - span.startCol).toFloat() / totalCols
        val riseAndDrape = sampleSnowSpanColumn(u = u, span = span) ?: continue
        appendSnowColumnRects(
            col = col,
            topRow = -riseAndDrape.first,
            bottomRow = riseAndDrape.second,
            state = state,
        )
    }
}

private fun sampleSnowSpanColumn(u: Float, span: SnowSpan): Pair<Int, Int>? {
    if (span.isFullDrift) {
        val env = smoothstep(0f, SNOW_EDGE_TAPER, u) * smoothstep(0f, SNOW_EDGE_TAPER, 1f - u)
        if (env <= SNOW_MIN_ENVELOPE) return null
        val hill1 = HALF + HALF * sin(u * TWO_PI * SNOW_HILL_CYCLES_1 + span.phases[0])
        val hill2 = HALF + HALF * sin(u * TWO_PI * SNOW_HILL_CYCLES_2 + span.phases[1])
        val mound = (
            SNOW_HILL_BASE + hill1 * SNOW_HILL_WEIGHT_1 + hill2 * SNOW_HILL_WEIGHT_2 + span.driftSkew * (u - HALF)
            ).coerceIn(0f, 1f)
        val rise = ((SNOW_RISE_BASE + mound * SNOW_RISE_SPAN) * env).roundToInt().coerceIn(1, SNOW_MAX_RISE_CELLS)
        val scallop = abs(sin(u * PI_F * SNOW_SCALLOP_CYCLES + span.phases[SNOW_PHASE_SCALLOP_IDX]))
        val lobe = SNOW_LOBE_BASE +
            SNOW_LOBE_SPAN * (HALF + HALF * sin(u * TWO_PI * SNOW_LOBE_CYCLES + span.phases[SNOW_PHASE_LOBE_IDX]))
        val drape = ((SNOW_DRAPE_BASE + scallop * lobe * SNOW_DRAPE_SPAN) * env)
            .roundToInt()
            .coerceIn(1, SNOW_MAX_DRAPE_CELLS)
        return rise to drape
    }

    val dome = sin(u * PI_F)
    val env = smoothstep(0f, SNOW_PATCH_EDGE_TAPER, u) * smoothstep(0f, SNOW_PATCH_EDGE_TAPER, 1f - u)
    val profile = dome * SNOW_PATCH_DOME_WEIGHT + env * SNOW_PATCH_ENV_WEIGHT
    if (profile <= SNOW_MIN_ENVELOPE) return null

    val ripple = SNOW_PATCH_RIPPLE_BASE +
        SNOW_PATCH_RIPPLE_SPAN * sin(u * TWO_PI * SNOW_PATCH_RIPPLE_CYCLES + span.phases[0])
    val rise = (span.riseScale * profile * ripple).roundToInt().coerceIn(1, SNOW_MAX_RISE_CELLS)
    val scallop = SNOW_PATCH_SCALLOP_BASE +
        SNOW_PATCH_SCALLOP_SPAN * abs(sin(u * PI_F * SNOW_PATCH_SCALLOP_CYCLES + span.phases[1]))
    val drape = (span.drapeScale * dome * scallop).roundToInt().coerceIn(1, SNOW_PATCH_MAX_DRAPE_CELLS)
    return rise to drape
}

private fun appendSnowColumnRects(col: Int, topRow: Int, bottomRow: Int, state: SnowSegmentState) {
    val spec = state.spec
    val x = col * spec.cellPx
    val cornerY = cornerTopYOffset(x + spec.cellPx * HALF, spec.width, spec.cornerRadiusPx)
    val anchorY = if (cornerY < spec.cellPx * HALF) 0f else floor(cornerY / spec.cellPx) * spec.cellPx
    val drawSpan = spec.cellPx + CELL_OVERLAP_PX

    appendSnowOutlineStep(state, x, anchorY + topRow * spec.cellPx)

    val totalHeight = bottomRow - topRow
    for (row in topRow until bottomRow) {
        val targetPath = when {
            row == topRow -> state.paths.crest
            row == bottomRow - 1 && totalHeight >= 2 -> state.paths.lip
            else -> state.paths.mid
        }
        val y = anchorY + row * spec.cellPx
        targetPath.addRect(Rect(x, y, x + drawSpan, y + drawSpan))
    }
    val shadowY = anchorY + bottomRow * spec.cellPx
    state.paths.shadow.addRect(Rect(x, shadowY, x + drawSpan, shadowY + drawSpan))
}

private fun appendSnowOutlineStep(state: SnowSegmentState, x: Float, topY: Float) {
    val outline = state.paths.topOutline ?: return
    if (!state.outlineStarted) {
        outline.moveTo(x, topY)
        state.outlineStarted = true
    } else if (topY != state.prevTopY) {
        outline.lineTo(x, topY)
    }
    outline.lineTo(x + state.spec.cellPx, topY)
    state.prevTopY = topY
}

private fun CacheDrawScope.buildSnowColors(spec: PixelSnowSpec): PixelSnowColors {
    val lipColor = if (spec.isDark) {
        val baseLip = Color(SNOW_LIP_DARK_HEX)
        if (spec.ledTint != null) {
            lerp(baseLip, lerp(spec.ledTint, Color.White, SNOW_LED_WHITE_MIX), SNOW_LED_DARK_TINT)
        } else {
            baseLip
        }
    } else {
        Color(SNOW_LIP_LIGHT_HEX)
    }
    val shadowBase = if (spec.isDark) {
        val darkShadow = Color(SNOW_SHADOW_DARK_HEX)
        if (spec.ledTint != null) lerp(darkShadow, spec.ledTint, SNOW_SHADOW_LED_TINT) else darkShadow
    } else {
        Color(SNOW_SHADOW_LIGHT_HEX)
    }

    return PixelSnowColors(
        crest = Color.White.copy(alpha = if (spec.isDark) SNOW_CREST_ALPHA_DARK else SNOW_CREST_ALPHA_LIGHT),
        mid = Color(if (spec.isDark) SNOW_MID_DARK_HEX else SNOW_MID_LIGHT_HEX)
            .copy(alpha = if (spec.isDark) SNOW_MID_ALPHA_DARK else SNOW_MID_ALPHA_LIGHT),
        lip = lipColor.copy(alpha = if (spec.isDark) SNOW_LIP_ALPHA_DARK else SNOW_LIP_ALPHA_LIGHT),
        shadow = shadowBase.copy(alpha = if (spec.isDark) SNOW_DARK_SHADOW_ALPHA else SNOW_LIGHT_SHADOW_ALPHA),
        topOutline = Color(SNOW_OUTLINE_LIGHT_HEX).copy(alpha = SNOW_LIGHT_OUTLINE_ALPHA),
        topOutlineStrokePx = SNOW_LIGHT_OUTLINE_STROKE_DP.dp.toPx(),
    )
}

private fun CacheDrawScope.buildPixelFrostCache(spec: PixelFrostSpec): PixelFrostDrawCache? {
    if (spec.width <= spec.cellPx * FROST_MIN_SIZE_CELLS || spec.height <= spec.cellPx * FROST_MIN_SIZE_CELLS) {
        return null
    }

    val radius = CornerRadius(spec.cornerRadiusPx, spec.cornerRadiusPx)
    val clipPath = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, Size(spec.width, spec.height)), radius)) }
    val rimInset = FROST_RIM_INSET_DP.dp.toPx()
    val rimRadius = (spec.cornerRadiusPx - rimInset).coerceAtLeast(0f)
    val rimRect = Rect(
        left = rimInset,
        top = rimInset,
        right = (spec.width - rimInset).coerceAtLeast(rimInset),
        bottom = (spec.height - rimInset).coerceAtLeast(rimInset),
    )
    val rimPath = Path().apply { addRoundRect(RoundRect(rimRect, CornerRadius(rimRadius, rimRadius))) }

    val reachX = min(spec.width * FROST_CARD_REACH_X_RATIO, FROST_CARD_REACH_X_MAX_DP.dp.toPx()) * FROST_REACH_SCALE
    val reachY = min(spec.height * FROST_CARD_REACH_Y_RATIO, FROST_CARD_REACH_Y_MAX_DP.dp.toPx()) * FROST_REACH_SCALE
    val reachCols = ceil(reachX / spec.cellPx).toInt().coerceAtLeast(FROST_MIN_SPAN_CELLS)
    val reachRows = ceil(reachY / spec.cellPx).toInt().coerceAtLeast(FROST_MIN_SPAN_CELLS)
    val tierPaths = Array(FROST_TIER_COUNT) { Path() }
    val buildContext = FrostBuildContext(
        spec = spec,
        cols = ceil(spec.width / spec.cellPx).toInt(),
        rows = ceil(spec.height / spec.cellPx).toInt(),
        reachCols = reachCols,
        reachRows = reachRows,
        scratch = CornerScratchBuffer(reachCols, reachRows),
        rng = Random(spec.seed * FROST_RNG_PRIME + FROST_RNG_OFFSET),
        tierPaths = tierPaths,
    )

    for (cornerIdx in 0 until FROST_CORNER_COUNT) {
        val weight = CardCornerWeights[cornerIdx]
        if (weight < FROST_CORNER_WEIGHT_MIN) continue
        populateCornerIntoPaths(cornerIdx = cornerIdx, weight = weight, context = buildContext)
    }

    return PixelFrostDrawCache(
        clipPath = clipPath,
        tierPaths = tierPaths,
        tierColors = buildFrostTierColors(spec),
        rimPath = rimPath,
        rimBrush = buildFrostRimBrush(spec),
        rimStrokePx = FROST_RIM_STROKE_DP.dp.toPx(),
    )
}

private fun populateCornerIntoPaths(cornerIdx: Int, weight: Float, context: FrostBuildContext) {
    val spanCols = (context.reachCols * weight).toInt().coerceIn(2, context.scratch.maxCols)
    val spanRows = (context.reachRows * weight).toInt().coerceIn(2, context.scratch.maxRows)
    val frame = CornerFrame(
        isLeft = cornerIdx == 0 || cornerIdx == 2,
        isTop = cornerIdx == 0 || cornerIdx == 1,
        cols = context.cols,
        rows = context.rows,
        spanCols = spanCols,
        spanRows = spanRows,
        weight = weight,
    )
    context.scratch.reset(spanCols, spanRows)
    fillBayerCorner(frame, context.scratch)
    fillCornerCrystals(frame, context.rng, context.scratch)
    flushScratchToTierPaths(frame, context.spec.cellPx, context.scratch, context.tierPaths)
}

private fun fillBayerCorner(frame: CornerFrame, scratch: CornerScratchBuffer) {
    for (dr in 0 until frame.spanRows) {
        val r = if (frame.isTop) dr else frame.rows - 1 - dr
        val ny = dr.toFloat() / frame.spanRows.toFloat()
        for (dc in 0 until frame.spanCols) {
            val c = if (frame.isLeft) dc else frame.cols - 1 - dc
            val nx = dc.toFloat() / frame.spanCols.toFloat()
            val cornerDist = hypot(nx, ny)
            val edgeHug = min(nx, ny) * FROST_EDGE_HUG_MIN_WEIGHT + max(nx, ny) * FROST_EDGE_HUG_MAX_WEIGHT
            val field = (1f - (cornerDist * HALF + edgeHug * HALF)).coerceIn(0f, 1f)
            val shaped = field.pow(FROST_FIELD_POW) * frame.weight
            if (shaped > bayerThreshold4x4(c, r) * FROST_BAYER_SCALE + FROST_BAYER_BIAS) {
                val alpha = (FROST_BAYER_ALPHA_BASE + shaped * FROST_BAYER_ALPHA_SPAN)
                    .coerceIn(FROST_BAYER_ALPHA_MIN, FROST_BAYER_ALPHA_MAX)
                scratch.record(dc, dr, alpha, (1f - cornerDist).coerceIn(0f, 1f))
            }
        }
    }
}

private fun bayerThreshold4x4(col: Int, row: Int): Float {
    val x = col and BAYER_MASK
    val y = row and BAYER_MASK
    val xor = x xor y
    val bit3 = (xor and 1) shl BAYER_SHIFT_HIGH
    val bit2 = (y and 1) shl 2
    val bit1 = ((xor shr 1) and 1) shl 1
    val bit0 = (y shr 1) and 1
    return (bit3 or bit2 or bit1 or bit0) / BAYER_DIVISOR
}

private fun fillCornerCrystals(frame: CornerFrame, rng: Random, scratch: CornerScratchBuffer) {
    val crystalCount = (FROST_CRYSTAL_COUNT * frame.weight).toInt().coerceIn(2, FROST_CRYSTAL_MAX_COUNT)
    for (k in 0 until crystalCount) {
        val alongX = k % 2 == 0
        val t = rng.nextFloat().pow(FROST_CRYSTAL_T_POW)
        val startDc = if (alongX) (t * frame.spanCols * FROST_CRYSTAL_START_SPAN).roundToInt() else 0
        val startDr = if (alongX) 0 else (t * frame.spanRows * FROST_CRYSTAL_START_SPAN).roundToInt()
        val slope = rng.nextInt(FROST_CRYSTAL_SLOPES)
        val stepX = if (slope == 2) HALF else 1f
        val stepY = if (slope == 1) HALF else 1f
        val randScale = FROST_CRYSTAL_STEP_MIN_RAND + FROST_CRYSTAL_STEP_RAND_SPAN * rng.nextFloat()
        val maxSteps = (
            FROST_CRYSTAL_STEPS * frame.weight * FROST_REACH_SCALE *
                (1f - t * FROST_CRYSTAL_STEP_T_FALLOFF) * randScale
            ).roundToInt().coerceIn(2, FROST_CRYSTAL_MAX_COUNT)

        for (step in 0..maxSteps) {
            val dc = startDc + (step * stepX).roundToInt()
            val dr = startDr + (step * stepY).roundToInt()
            val fade = 1f - step.toFloat() / (maxSteps + 1)
            val alpha = (FROST_CRYSTAL_ALPHA_BASE + FROST_CRYSTAL_ALPHA_FADE * fade) * frame.weight
            scratch.record(dc, dr, alpha, fade)
            if (step >= 2 && step < maxSteps - 1 && step % 2 == 0) {
                stampCrystalBarbs(dc, dr, alpha, fade, scratch)
            }
        }
    }
}

private fun stampCrystalBarbs(dc: Int, dr: Int, alpha: Float, fade: Float, scratch: CornerScratchBuffer) {
    val barbLen = if (fade > FROST_BARB_LONG_THRESHOLD) 2 else 1
    val barbAlpha = alpha * FROST_BARB_ALPHA_SCALE
    val barbEdge = fade * FROST_BARB_EDGE_SCALE
    for (b in 1..barbLen) {
        scratch.record(dc + b, dr, barbAlpha, barbEdge)
        scratch.record(dc, dr + b, barbAlpha, barbEdge)
    }
}

private fun flushScratchToTierPaths(
    frame: CornerFrame,
    cellPx: Float,
    scratch: CornerScratchBuffer,
    tierPaths: Array<Path>,
) {
    val drawSpan = cellPx + CELL_OVERLAP_PX
    for (dr in 0 until frame.spanRows) {
        val rowOffset = dr * scratch.maxCols
        val r = if (frame.isTop) dr else frame.rows - 1 - dr
        val y = r * cellPx
        for (dc in 0 until frame.spanCols) {
            val alpha = scratch.alphas[rowOffset + dc]
            if (alpha <= 0f) continue
            val tierIdx = selectFrostTier(alpha, scratch.edgeProxs[rowOffset + dc])
            val c = if (frame.isLeft) dc else frame.cols - 1 - dc
            val x = c * cellPx
            tierPaths[tierIdx].addRect(Rect(x, y, x + drawSpan, y + drawSpan))
        }
    }
}

private fun selectFrostTier(alpha: Float, edgeProx: Float): Int = when {
    edgeProx >= FROST_TIER_OUTER_EDGE_MIN && alpha >= FROST_TIER_OUTER_ALPHA_MIN -> FROST_TIER_OUTER_BRIGHT_IDX
    edgeProx >= FROST_TIER_MID_EDGE_MIN && alpha >= FROST_TIER_INNER_ALPHA_MIN -> FROST_TIER_MID_COOL_IDX
    alpha >= FROST_TIER_INNER_ALPHA_MIN -> FROST_TIER_INNER_LIT_IDX
    else -> FROST_TIER_FRINGE_IDX
}

private fun resolveDarkInnerColor(ledTint: Color?): Color {
    if (ledTint == null) return Color(FROST_INNER_DARK_HEX)
    val refracted = lerp(ledTint.copy(alpha = 1f), Color.White, LED_DARK_WHITE_LIFT)
    return lerp(Color(FROST_BASE_ICE_DARK_HEX), refracted, LED_TINT_STRENGTH)
}

private fun buildFrostTierColors(spec: PixelFrostSpec): Array<Color> {
    if (!spec.isDark) {
        return arrayOf(
            Color.White.copy(alpha = FROST_LIGHT_ALPHA_0),
            Color(FROST_LIGHT_T1_HEX).copy(alpha = FROST_LIGHT_ALPHA_1),
            Color(FROST_LIGHT_T2_HEX).copy(alpha = FROST_LIGHT_ALPHA_2),
            Color(FROST_LIGHT_T3_HEX).copy(alpha = FROST_LIGHT_ALPHA_3),
        )
    }
    val coldColor = Color(FROST_ICE_DARK_HEX)
    val innerColor = resolveDarkInnerColor(spec.ledTint)
    return arrayOf(
        lerp(coldColor, innerColor, FROST_TIER_0_TINT).copy(alpha = FROST_TIER_0_ALPHA),
        lerp(coldColor, innerColor, FROST_TIER_1_TINT).copy(alpha = FROST_TIER_1_ALPHA),
        lerp(coldColor, innerColor, FROST_TIER_2_TINT).copy(alpha = FROST_TIER_2_ALPHA),
        lerp(coldColor, innerColor, FROST_TIER_3_TINT).copy(alpha = FROST_TIER_3_ALPHA),
    )
}

private fun buildFrostRimBrush(spec: PixelFrostSpec): Brush {
    if (!spec.isDark) {
        return Brush.linearGradient(
            colorStops = arrayOf(
                0f to Color.White.copy(alpha = FROST_LIGHT_RIM_START_ALPHA),
                HALF to Color(FROST_LIGHT_RIM_MID_HEX).copy(alpha = FROST_LIGHT_RIM_MID_ALPHA),
                1f to Color.White.copy(alpha = FROST_LIGHT_RIM_END_ALPHA),
            ),
            start = Offset.Zero,
            end = Offset(spec.width, spec.height),
        )
    }
    val coldColor = Color(FROST_ICE_DARK_HEX)
    val innerColor = resolveDarkInnerColor(spec.ledTint)
    return Brush.linearGradient(
        colorStops = arrayOf(
            0f to coldColor.copy(alpha = FROST_DARK_RIM_ALPHA * FROST_RIM_START_RATIO),
            FROST_RIM_STOP_1 to innerColor.copy(alpha = FROST_DARK_RIM_ALPHA * FROST_RIM_MID_RATIO),
            FROST_RIM_STOP_2 to innerColor.copy(alpha = FROST_DARK_RIM_ALPHA * FROST_RIM_MID_RATIO),
            1f to coldColor.copy(alpha = FROST_DARK_RIM_ALPHA),
        ),
        start = Offset.Zero,
        end = Offset(spec.width, spec.height),
    )
}

private fun DrawScope.drawPixelSnow(cache: PixelSnowDrawCache?) {
    cache ?: return
    drawPath(cache.paths.shadow, color = cache.colors.shadow)
    drawPath(cache.paths.lip, color = cache.colors.lip)
    drawPath(cache.paths.mid, color = cache.colors.mid)
    drawPath(cache.paths.crest, color = cache.colors.crest)
    cache.paths.topOutline?.let { path ->
        drawPath(
            path = path,
            color = cache.colors.topOutline,
            style = Stroke(width = cache.colors.topOutlineStrokePx, cap = StrokeCap.Square, join = StrokeJoin.Miter),
        )
    }
}

private fun DrawScope.drawPixelFrost(cache: PixelFrostDrawCache?) {
    cache ?: return
    clipPath(cache.clipPath) {
        for (i in cache.tierPaths.lastIndex downTo 0) {
            drawPath(cache.tierPaths[i], color = cache.tierColors[i])
        }
        drawPath(cache.rimPath, brush = cache.rimBrush, style = Stroke(width = cache.rimStrokePx))
    }
}

private fun cornerTopYOffset(x: Float, width: Float, radius: Float): Float {
    val edgeDist = min(x, width - x)
    if (radius <= 0f || edgeDist >= radius) return 0f
    val dx = (radius - edgeDist).coerceAtMost(radius)
    return radius - sqrt((radius * radius - dx * dx).coerceAtLeast(0f))
}

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (SMOOTHSTEP_COEFF - 2f * t)
}
