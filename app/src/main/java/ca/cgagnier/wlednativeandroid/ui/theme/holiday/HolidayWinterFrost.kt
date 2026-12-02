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
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ca.cgagnier.wlednativeandroid.domain.HolidayTheme
import ca.cgagnier.wlednativeandroid.ui.theme.LocalHolidayTheme
import ca.cgagnier.wlednativeandroid.ui.theme.currentIsDarkTheme
import kotlin.math.PI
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
private const val TWO_PI = (2.0 * PI).toFloat()
private const val PIXEL_CELL_DP = 2.25f
private const val DEFAULT_CARD_CORNER_DP = 12f
private const val DEFAULT_BUTTON_CORNER_DP = 20f
private const val DEFAULT_BUTTON_VISUAL_HEIGHT_DP = 40f
private const val WINTER_CARD_TOP_CLEARANCE_DP = 5f
private const val CELL_OVERLAP_PX = 0.4f

private const val SNOW_ALPHA = 0.76f
private const val SNOW_MID_ALPHA_RATIO = 0.94f
private const val SNOW_LIP_ALPHA_RATIO = 0.88f
private const val SNOW_DARK_SHADOW_ALPHA = 0.40f
private const val SNOW_LIGHT_SHADOW_ALPHA = 0.20f
private const val SNOW_LIGHT_OUTLINE_ALPHA = 0.44f
private const val SNOW_LIGHT_OUTLINE_STROKE_DP = 0.8f
private const val SNOW_CORNER_INSET_RATIO = 0.34f
private const val SNOW_MIN_WIDTH_CELLS = 4f
private const val SNOW_MIN_COLS = 4
private const val SNOW_PHASE_COUNT = 4
private const val SNOW_OVERHANG_PHASE_IDX = 3
private const val SNOW_EDGE_TAPER = 0.085f
private const val SNOW_MIN_ENVELOPE = 0.14f
private const val SNOW_DRIFT_SKEW_RANGE = 0.26f
private const val SNOW_FREQ_1 = 8.5f
private const val SNOW_FREQ_2 = 19.0f
private const val SNOW_FREQ_3 = 35.0f
private const val SNOW_WEIGHT_1 = 0.50f
private const val SNOW_WEIGHT_2 = 0.34f
private const val SNOW_WEIGHT_3 = 0.16f
private const val SNOW_RISE_BASE = 0.65f
private const val SNOW_RISE_SPAN = 1.50f
private const val SNOW_OVERHANG_FREQ_1 = 15.0f
private const val SNOW_OVERHANG_FREQ_2 = 31.0f
private const val SNOW_OVERHANG_BASE = 0.65f
private const val SNOW_OVERHANG_MOD = 0.35f
private const val SNOW_OVERHANG_MIN_ENV = 0.62f
private const val SNOW_OVERHANG_THRESHOLD = 0.62f
private const val SNOW_SEED_PRIME = 7919
private const val SNOW_SEED_OFFSET = 42
private const val SNOW_LED_WHITE_MIX = 0.42f
private const val SNOW_LED_DARK_TINT = 0.42f
private const val SNOW_LED_LIGHT_TINT = 0.26f
private const val SNOW_SHADOW_LED_TINT = 0.16f

private const val FROST_SEED_MULT = 31
private const val FROST_SEED_ADD = 7
private const val BUTTON_SEED_MULT = 17
private const val BUTTON_SEED_ADD = 3
private const val FROST_RNG_PRIME = 104729
private const val FROST_RNG_OFFSET = 37
private const val FROST_MIN_SIZE_CELLS = 3f
private const val FROST_RIM_INSET_DP = 0.45f
private const val FROST_RIM_STROKE_DP = 0.85f
private const val FROST_REACH_SCALE = 0.84f
private const val FROST_BUTTON_REACH_X_RATIO = 0.30f
private const val FROST_BUTTON_REACH_X_MAX_DP = 38f
private const val FROST_BUTTON_REACH_Y_RATIO = 0.82f
private const val FROST_BUTTON_REACH_Y_MAX_DP = 24f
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
private const val BUTTON_CORNER_TL_WEIGHT = 0.50f
private const val BUTTON_CORNER_TR_WEIGHT = 0.90f
private const val BUTTON_CORNER_BL_WEIGHT = 0.86f
private const val BUTTON_CORNER_BR_WEIGHT = 0.74f

private const val FROST_CRYSTAL_CARD_COUNT = 9
private const val FROST_CRYSTAL_BUTTON_COUNT = 5
private const val FROST_CRYSTAL_MAX_COUNT = 11
private const val FROST_CRYSTAL_T_POW = 1.55f
private const val FROST_CRYSTAL_START_SPAN = 0.85f
private const val FROST_CRYSTAL_SLOPES = 3
private const val FROST_CRYSTAL_CARD_STEPS = 10
private const val FROST_CRYSTAL_BUTTON_STEPS = 6
private const val FROST_CRYSTAL_STEP_T_FALLOFF = 0.68f
private const val FROST_CRYSTAL_STEP_MIN_RAND = 0.55f
private const val FROST_CRYSTAL_STEP_RAND_SPAN = 0.55f
private const val FROST_CRYSTAL_ALPHA_BASE = 0.24f
private const val FROST_CRYSTAL_ALPHA_FADE = 0.34f
private const val FROST_BARB_LONG_THRESHOLD = 0.52f
private const val FROST_BARB_ALPHA_SCALE = 0.52f
private const val FROST_BARB_EDGE_SCALE = 0.70f

private const val FROST_SURFACE_SCALE_DARK = 1.0f
private const val FROST_SURFACE_SCALE_LIGHT = 0.91f
private const val FROST_SURFACE_SCALE_BRIGHT_BUTTON = 1.28f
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

private const val FROST_RIM_ALPHA_BASE = 0.34f
private const val FROST_RIM_ALPHA_BRIGHT_BUTTON = 0.56f
private const val FROST_RIM_MULTIPLIER = 0.52f
private const val FROST_RIM_START_RATIO = 0.45f
private const val FROST_RIM_MID_RATIO = 0.14f
private const val FROST_RIM_STOP_1 = 0.35f
private const val FROST_RIM_STOP_2 = 0.65f

private const val LED_TINT_STRENGTH = 0.78f
private const val LED_DARK_WHITE_LIFT = 0.36f
private const val LED_LIGHT_NAVY_MIX = 0.18f
private const val SMOOTHSTEP_COEFF = 3f

private const val SNOW_MID_DARK_HEX = 0xFFE6F3FEL
private const val SNOW_MID_LIGHT_HEX = 0xFFF3F9FFL
private const val SNOW_LIP_DARK_HEX = 0xFFBFD9F0L
private const val SNOW_LIP_LIGHT_HEX = 0xFFC6DFF5L
private const val SNOW_SHADOW_DARK_HEX = 0xFF040B14L
private const val SNOW_SHADOW_LIGHT_HEX = 0xFF4A7398L
private const val SNOW_OUTLINE_LIGHT_HEX = 0xFF7FA9D1L
private const val FROST_ICE_DARK_HEX = 0xFFEAF6FFL
private const val FROST_ICE_LIGHT_HEX = 0xFF4F8ECAL
private const val FROST_INNER_DARK_HEX = 0xFFBFE2FFL
private const val FROST_INNER_LIGHT_HEX = 0xFF6BA6DCL
private const val FROST_BASE_ICE_DARK_HEX = 0xFFE6F4FFL
private const val FROST_BASE_ICE_LIGHT_HEX = 0xFF4D8BC7L
private const val FROST_NAVY_MIX_HEX = 0xFF1A3A5CL

private val CardCornerWeights = floatArrayOf(
    CARD_CORNER_TL_WEIGHT,
    CARD_CORNER_TR_WEIGHT,
    CARD_CORNER_BL_WEIGHT,
    CARD_CORNER_BR_WEIGHT,
)

private val ButtonCornerWeights = floatArrayOf(
    BUTTON_CORNER_TL_WEIGHT,
    BUTTON_CORNER_TR_WEIGHT,
    BUTTON_CORNER_BL_WEIGHT,
    BUTTON_CORNER_BR_WEIGHT,
)

private data class CornerRadiiPx(
    val topStart: Float,
    val topEnd: Float,
    val bottomEnd: Float,
    val bottomStart: Float,
) {
    fun toRoundRect(rect: Rect): RoundRect = RoundRect(
        rect = rect,
        topLeft = CornerRadius(topStart, topStart),
        topRight = CornerRadius(topEnd, topEnd),
        bottomRight = CornerRadius(bottomEnd, bottomEnd),
        bottomLeft = CornerRadius(bottomStart, bottomStart),
    )

    fun insetBy(inset: Float): CornerRadiiPx = CornerRadiiPx(
        topStart = (topStart - inset).coerceAtLeast(0f),
        topEnd = (topEnd - inset).coerceAtLeast(0f),
        bottomEnd = (bottomEnd - inset).coerceAtLeast(0f),
        bottomStart = (bottomStart - inset).coerceAtLeast(0f),
    )
}

private data class PixelSnowSpec(
    val width: Float,
    val height: Float,
    val topStartR: Float,
    val topEndR: Float,
    val cellPx: Float,
    val seed: Int,
    val isDark: Boolean,
    val ledTint: Color?,
)

private data class PixelFrostSpec(
    val width: Float,
    val height: Float,
    val radii: CornerRadiiPx,
    val cellPx: Float,
    val seed: Int,
    val isDarkSurface: Boolean,
    val isButton: Boolean,
    val isBrightAccentButton: Boolean = false,
    val ledTint: Color? = null,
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

private data class SnowColumnState(
    val spec: PixelSnowSpec,
    val phases: FloatArray,
    val driftSkew: Float,
    val paths: PixelSnowPaths,
    var outlineStarted: Boolean = false,
    var prevTopY: Float = 0f,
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
 * Draws a subtle procedural pixel-art snow cap along the top edge and Bayer-dithered pixel frost
 * in the corners when [HolidayTheme.WinterHolidays] is active.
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

    return drawWithCache {
        val radiusPx = cornerRadius.toPx().coerceAtMost(min(size.width, size.height) * HALF)
        val cellPx = PIXEL_CELL_DP.dp.toPx()
        val snowCache = buildPixelSnowCache(
            PixelSnowSpec(
                width = size.width,
                height = size.height,
                topStartR = radiusPx,
                topEndR = radiusPx,
                cellPx = cellPx,
                seed = seed,
                isDark = isDark,
                ledTint = ledAccentColor,
            ),
        )
        val frostCache = buildPixelFrostCache(
            PixelFrostSpec(
                width = size.width,
                height = size.height,
                radii = CornerRadiiPx(radiusPx, radiusPx, radiusPx, radiusPx),
                cellPx = cellPx,
                seed = seed * FROST_SEED_MULT + FROST_SEED_ADD,
                isDarkSurface = isDark,
                isButton = false,
                ledTint = ledAccentColor,
            ),
        )

        onDrawWithContent {
            drawContent()
            drawPixelFrost(frostCache)
            drawPixelSnow(snowCache)
        }
    }
}

/**
 * Draws subtle Bayer-dithered pixel frost inside the visual pill/rounded bounds of Material 3
 * buttons and toggle controls when [HolidayTheme.WinterHolidays] is active.
 *
 * Centers the frost strictly onto [visualHeight] (40dp) inside the 48dp touch target so there is
 * no floating outline above or below the rendered button surface.
 */
@Composable
fun Modifier.winterHolidayButtonDecoration(
    seed: Int = 1,
    startCornerRadius: Dp = DEFAULT_BUTTON_CORNER_DP.dp,
    endCornerRadius: Dp = DEFAULT_BUTTON_CORNER_DP.dp,
    isFilledPrimary: Boolean = false,
    visualHeight: Dp = DEFAULT_BUTTON_VISUAL_HEIGHT_DP.dp,
): Modifier {
    if (LocalHolidayTheme.current != HolidayTheme.WinterHolidays) return this
    val isDark = currentIsDarkTheme()
    val isDarkButtonSurface = if (isFilledPrimary) !isDark else isDark
    val isBrightAccentButton = isFilledPrimary && isDark

    return drawWithCache {
        val targetH = visualHeight.toPx().coerceAtMost(size.height)
        val insetY = ((size.height - targetH) * HALF).coerceAtLeast(0f)
        val maxR = min(size.width, targetH) * HALF
        val startR = startCornerRadius.toPx().coerceAtMost(maxR)
        val endR = endCornerRadius.toPx().coerceAtMost(maxR)
        val frostCache = buildPixelFrostCache(
            PixelFrostSpec(
                width = size.width,
                height = targetH,
                radii = CornerRadiiPx(startR, endR, endR, startR),
                cellPx = PIXEL_CELL_DP.dp.toPx(),
                seed = seed * BUTTON_SEED_MULT + BUTTON_SEED_ADD,
                isDarkSurface = isDarkButtonSurface,
                isButton = true,
                isBrightAccentButton = isBrightAccentButton,
            ),
        )

        onDrawWithContent {
            drawContent()
            translate(left = 0f, top = insetY) {
                drawPixelFrost(frostCache)
            }
        }
    }
}

private fun CacheDrawScope.buildPixelSnowCache(spec: PixelSnowSpec): PixelSnowDrawCache? {
    if (spec.width <= spec.cellPx * SNOW_MIN_WIDTH_CELLS || spec.height <= spec.cellPx * 2f) return null

    val startCol = ceil(spec.topStartR * SNOW_CORNER_INSET_RATIO / spec.cellPx).toInt().coerceAtLeast(1)
    val maxCol = (spec.width / spec.cellPx).toInt() - 1
    val endCol = floor((spec.width - spec.topEndR * SNOW_CORNER_INSET_RATIO) / spec.cellPx)
        .toInt()
        .coerceAtMost(maxCol)
    val totalCols = endCol - startCol
    if (totalCols <= SNOW_MIN_COLS) return null

    val rng = Random(spec.seed * SNOW_SEED_PRIME + SNOW_SEED_OFFSET)
    val state = SnowColumnState(
        spec = spec,
        phases = FloatArray(SNOW_PHASE_COUNT) { rng.nextFloat() * TWO_PI },
        driftSkew = (rng.nextFloat() - HALF) * SNOW_DRIFT_SKEW_RANGE,
        paths = PixelSnowPaths(topOutline = if (!spec.isDark) Path() else null),
    )

    for (col in startCol..endCol) {
        val u = (col - startCol).toFloat() / totalCols.toFloat()
        appendSnowColumn(col = col, u = u, state = state)
    }

    return PixelSnowDrawCache(paths = state.paths, colors = buildSnowColors(spec))
}

private fun appendSnowColumn(col: Int, u: Float, state: SnowColumnState) {
    val env = smoothstep(0f, SNOW_EDGE_TAPER, u) * smoothstep(0f, SNOW_EDGE_TAPER, 1f - u)
    if (env <= SNOW_MIN_ENVELOPE) return

    val spec = state.spec
    val x = col * spec.cellPx
    val cornerY = asymCornerTopYOffset(x + spec.cellPx * HALF, spec.width, spec.topStartR, spec.topEndR)
    val anchorY = if (cornerY < spec.cellPx * HALF) 0f else floor(cornerY / spec.cellPx) * spec.cellPx
    val topRow = -sampleSnowRiseCells(u, env, state.phases, state.driftSkew)
    val bottomRow = if (sampleSnowOverhang(u, env, state.phases)) 1 else 0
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

private fun appendSnowOutlineStep(state: SnowColumnState, x: Float, topY: Float) {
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

private fun sampleSnowRiseCells(u: Float, env: Float, phases: FloatArray, driftSkew: Float): Int {
    val n1 = HALF + HALF * sin(u * SNOW_FREQ_1 + phases[0])
    val n2 = HALF + HALF * sin(u * SNOW_FREQ_2 + phases[1])
    val n3 = HALF + HALF * sin(u * SNOW_FREQ_3 + phases[2])
    val combined = (n1 * SNOW_WEIGHT_1 + n2 * SNOW_WEIGHT_2 + n3 * SNOW_WEIGHT_3 + driftSkew * (u - HALF))
        .coerceIn(0f, 1f)
    return ((SNOW_RISE_BASE + combined * SNOW_RISE_SPAN) * env).roundToInt().coerceIn(1, 2)
}

private fun sampleSnowOverhang(u: Float, env: Float, phases: FloatArray): Boolean {
    if (env <= SNOW_OVERHANG_MIN_ENV) return false
    val wave = HALF + HALF * sin(u * SNOW_OVERHANG_FREQ_1 + phases[SNOW_OVERHANG_PHASE_IDX]) *
        (SNOW_OVERHANG_BASE + SNOW_OVERHANG_MOD * sin(u * SNOW_OVERHANG_FREQ_2 + phases[1]))
    return wave > SNOW_OVERHANG_THRESHOLD
}

private fun CacheDrawScope.buildSnowColors(spec: PixelSnowSpec): PixelSnowColors {
    val baseLip = Color(if (spec.isDark) SNOW_LIP_DARK_HEX else SNOW_LIP_LIGHT_HEX)
    val lipTint = if (spec.ledTint != null) {
        val lifted = lerp(spec.ledTint, Color.White, SNOW_LED_WHITE_MIX)
        lerp(baseLip, lifted, if (spec.isDark) SNOW_LED_DARK_TINT else SNOW_LED_LIGHT_TINT)
    } else {
        baseLip
    }
    val shadowBase = if (spec.isDark) {
        val darkShadow = Color(SNOW_SHADOW_DARK_HEX)
        if (spec.ledTint != null) lerp(darkShadow, spec.ledTint, SNOW_SHADOW_LED_TINT) else darkShadow
    } else {
        Color(SNOW_SHADOW_LIGHT_HEX)
    }
    val shadowAlpha = (if (spec.isDark) SNOW_DARK_SHADOW_ALPHA else SNOW_LIGHT_SHADOW_ALPHA) * SNOW_ALPHA

    return PixelSnowColors(
        crest = Color.White.copy(alpha = SNOW_ALPHA),
        mid = Color(if (spec.isDark) SNOW_MID_DARK_HEX else SNOW_MID_LIGHT_HEX)
            .copy(alpha = SNOW_ALPHA * SNOW_MID_ALPHA_RATIO),
        lip = lipTint.copy(alpha = SNOW_ALPHA * SNOW_LIP_ALPHA_RATIO),
        shadow = shadowBase.copy(alpha = shadowAlpha),
        topOutline = Color(SNOW_OUTLINE_LIGHT_HEX).copy(alpha = SNOW_LIGHT_OUTLINE_ALPHA * SNOW_ALPHA),
        topOutlineStrokePx = SNOW_LIGHT_OUTLINE_STROKE_DP.dp.toPx(),
    )
}

private fun CacheDrawScope.buildPixelFrostCache(spec: PixelFrostSpec): PixelFrostDrawCache? {
    if (spec.width <= spec.cellPx * FROST_MIN_SIZE_CELLS || spec.height <= spec.cellPx * FROST_MIN_SIZE_CELLS) {
        return null
    }

    val rect = Rect(Offset.Zero, Size(spec.width, spec.height))
    val clipPath = Path().apply { addRoundRect(spec.radii.toRoundRect(rect)) }
    val rimInset = FROST_RIM_INSET_DP.dp.toPx()
    val rimRect = Rect(
        left = rimInset,
        top = rimInset,
        right = (spec.width - rimInset).coerceAtLeast(rimInset),
        bottom = (spec.height - rimInset).coerceAtLeast(rimInset),
    )
    val rimPath = Path().apply { addRoundRect(spec.radii.insetBy(rimInset).toRoundRect(rimRect)) }

    val reachCols = ceil(computeFrostReachX(spec) / spec.cellPx).toInt().coerceAtLeast(FROST_MIN_SPAN_CELLS)
    val reachRows = ceil(computeFrostReachY(spec) / spec.cellPx).toInt().coerceAtLeast(FROST_MIN_SPAN_CELLS)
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
    val weights = if (spec.isButton) ButtonCornerWeights else CardCornerWeights

    for (cornerIdx in 0 until FROST_CORNER_COUNT) {
        val weight = weights[cornerIdx]
        if (weight < FROST_CORNER_WEIGHT_MIN) continue
        populateCornerIntoPaths(cornerIdx = cornerIdx, weight = weight, context = buildContext)
    }

    val coldColor = resolveColdFrostColor(spec)
    val innerColor = resolveInnerFrostColor(spec)
    return PixelFrostDrawCache(
        clipPath = clipPath,
        tierPaths = tierPaths,
        tierColors = buildFrostTierColors(spec, coldColor, innerColor),
        rimPath = rimPath,
        rimBrush = buildFrostRimBrush(spec, coldColor, innerColor),
        rimStrokePx = FROST_RIM_STROKE_DP.dp.toPx(),
    )
}

private fun CacheDrawScope.computeFrostReachX(spec: PixelFrostSpec): Float {
    val raw = if (spec.isButton) {
        min(spec.width * FROST_BUTTON_REACH_X_RATIO, FROST_BUTTON_REACH_X_MAX_DP.dp.toPx())
    } else {
        min(spec.width * FROST_CARD_REACH_X_RATIO, FROST_CARD_REACH_X_MAX_DP.dp.toPx())
    }
    return raw * FROST_REACH_SCALE
}

private fun CacheDrawScope.computeFrostReachY(spec: PixelFrostSpec): Float {
    val raw = if (spec.isButton) {
        min(spec.height * FROST_BUTTON_REACH_Y_RATIO, FROST_BUTTON_REACH_Y_MAX_DP.dp.toPx())
    } else {
        min(spec.height * FROST_CARD_REACH_Y_RATIO, FROST_CARD_REACH_Y_MAX_DP.dp.toPx())
    }
    return raw * FROST_REACH_SCALE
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
    fillCornerCrystals(frame, context.spec.isButton, context.rng, context.scratch)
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

private fun fillCornerCrystals(frame: CornerFrame, isButton: Boolean, rng: Random, scratch: CornerScratchBuffer) {
    val baseCount = if (isButton) FROST_CRYSTAL_BUTTON_COUNT else FROST_CRYSTAL_CARD_COUNT
    val crystalCount = (baseCount * frame.weight).toInt().coerceIn(2, FROST_CRYSTAL_MAX_COUNT)
    val baseSteps = if (isButton) FROST_CRYSTAL_BUTTON_STEPS else FROST_CRYSTAL_CARD_STEPS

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
            baseSteps * frame.weight * FROST_REACH_SCALE *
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
            val edgeProx = scratch.edgeProxs[rowOffset + dc]
            val tierIdx = selectFrostTier(alpha, edgeProx)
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

private fun resolveColdFrostColor(spec: PixelFrostSpec): Color = when {
    spec.isBrightAccentButton -> Color.White
    spec.isDarkSurface -> Color(FROST_ICE_DARK_HEX)
    else -> Color(FROST_ICE_LIGHT_HEX)
}

private fun resolveInnerFrostColor(spec: PixelFrostSpec): Color = when {
    spec.isBrightAccentButton -> Color.White
    spec.ledTint != null -> ledFrostTint(spec.ledTint, spec.isDarkSurface)
    spec.isDarkSurface -> Color(FROST_INNER_DARK_HEX)
    else -> Color(FROST_INNER_LIGHT_HEX)
}

private fun ledFrostTint(ledColor: Color, isDarkSurface: Boolean): Color {
    val baseIce = Color(if (isDarkSurface) FROST_BASE_ICE_DARK_HEX else FROST_BASE_ICE_LIGHT_HEX)
    val refracted = if (isDarkSurface) {
        lerp(ledColor.copy(alpha = 1f), Color.White, LED_DARK_WHITE_LIFT)
    } else {
        lerp(ledColor.copy(alpha = 1f), Color(FROST_NAVY_MIX_HEX), LED_LIGHT_NAVY_MIX)
    }
    return lerp(baseIce, refracted, LED_TINT_STRENGTH)
}

private fun buildFrostTierColors(spec: PixelFrostSpec, coldColor: Color, innerColor: Color): Array<Color> {
    val surfaceScale = when {
        spec.isBrightAccentButton -> FROST_SURFACE_SCALE_BRIGHT_BUTTON
        spec.isDarkSurface -> FROST_SURFACE_SCALE_DARK
        else -> FROST_SURFACE_SCALE_LIGHT
    }
    return arrayOf(
        lerp(coldColor, innerColor, FROST_TIER_0_TINT)
            .copy(alpha = (FROST_TIER_0_ALPHA * surfaceScale).coerceAtMost(1f)),
        lerp(coldColor, innerColor, FROST_TIER_1_TINT)
            .copy(alpha = (FROST_TIER_1_ALPHA * surfaceScale).coerceAtMost(1f)),
        lerp(coldColor, innerColor, FROST_TIER_2_TINT)
            .copy(alpha = (FROST_TIER_2_ALPHA * surfaceScale).coerceAtMost(1f)),
        lerp(coldColor, innerColor, FROST_TIER_3_TINT)
            .copy(alpha = (FROST_TIER_3_ALPHA * surfaceScale).coerceAtMost(1f)),
    )
}

private fun buildFrostRimBrush(spec: PixelFrostSpec, coldColor: Color, innerColor: Color): Brush {
    val rimAlpha = (if (spec.isBrightAccentButton) FROST_RIM_ALPHA_BRIGHT_BUTTON else FROST_RIM_ALPHA_BASE) *
        FROST_RIM_MULTIPLIER
    return Brush.linearGradient(
        colorStops = arrayOf(
            0f to coldColor.copy(alpha = rimAlpha * FROST_RIM_START_RATIO),
            FROST_RIM_STOP_1 to innerColor.copy(alpha = rimAlpha * FROST_RIM_MID_RATIO),
            FROST_RIM_STOP_2 to innerColor.copy(alpha = rimAlpha * FROST_RIM_MID_RATIO),
            1f to coldColor.copy(alpha = rimAlpha),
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

private fun asymCornerTopYOffset(x: Float, width: Float, leftRadius: Float, rightRadius: Float): Float = when {
    leftRadius > 0f && x < leftRadius -> {
        val dx = (leftRadius - x).coerceAtMost(leftRadius)
        leftRadius - sqrt((leftRadius * leftRadius - dx * dx).coerceAtLeast(0f))
    }

    rightRadius > 0f && x > width - rightRadius -> {
        val dx = (x - (width - rightRadius)).coerceAtMost(rightRadius)
        rightRadius - sqrt((rightRadius * rightRadius - dx * dx).coerceAtLeast(0f))
    }

    else -> 0f
}

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (SMOOTHSTEP_COEFF - 2f * t)
}
