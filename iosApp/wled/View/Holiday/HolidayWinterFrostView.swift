import Shared
import SwiftUI

/// Deterministic string hash (FNV-1a 32-bit) for stable winter snow/frost seeds across launches.
enum WinterFrostSeed {
    static func from(_ text: String) -> Int {
        var hash: UInt32 = 2_166_136_261
        for byte in text.utf8 {
            hash ^= UInt32(byte)
            hash &*= 16_777_619
        }
        return Int(Int32(bitPattern: hash))
    }
}

/// Shared layout clearance for cards carrying a top pixel snowbank during Winter Holidays.
enum WinterFrostLayout {
    static let cardTopClearance: CGFloat = 7.5
    static let recommendedCardTopPadding: CGFloat = 8.5

    static func cardTopPadding(for theme: HolidayTheme?, baseTop: CGFloat = 0) -> CGFloat {
        theme == .winterHolidays ? max(baseTop, recommendedCardTopPadding) : baseTop
    }
}

private enum WinterFrostConstants {
    static let cellSize: CGFloat = 2.25
    static let snowCellSize: CGFloat = 1.75
    static let cellOverlap: CGFloat = 0.4

    static let snowCrestAlphaDark = 0.94
    static let snowCrestAlphaLight = 0.98
    static let snowMidAlphaDark = 0.92
    static let snowMidAlphaLight = 0.96
    static let snowLipAlphaDark = 0.88
    static let snowLipAlphaLight = 0.94
    static let snowDarkShadowAlpha = 0.38
    static let snowLightShadowAlpha = 0.22
    static let snowLightOutlineAlpha = 0.36
    static let snowLightOutlineStroke: CGFloat = 0.75
    static let snowCornerInsetRatio: CGFloat = 0.42
    static let snowEdgeTaper = 0.10
    static let snowMinEnvelope = 0.14
    static let snowPartialPatchChance = 0.50

    static let frostReachScale: CGFloat = 0.84
    static let cardReachXRatio: CGFloat = 0.22
    static let cardReachXMax: CGFloat = 56
    static let cardReachYRatio: CGFloat = 0.50
    static let cardReachYMax: CGFloat = 44
    static let rimInset: CGFloat = 0.45
    static let rimStroke: CGFloat = 0.85
    static let darkRimAlpha = 0.177

    static let cardCornerWeights: [Double] = [0.08, 0.80, 0.88, 1.00]
    static let tierAlphas: [Double] = [0.21, 0.155, 0.11, 0.068]
    static let tierTints: [Double] = [0.18, 0.45, 0.74, 0.88]

    static let lightTierColors: [Color] = [
        Color.white.opacity(0.86),
        Color(red: 0.851, green: 0.945, blue: 1.000, opacity: 0.68), // #D9F1FF
        Color(red: 0.702, green: 0.875, blue: 1.000, opacity: 0.45), // #B3DFFF
        Color(red: 0.612, green: 0.831, blue: 0.980, opacity: 0.26)  // #9CD4FA
    ]
    static let lightRimMidColor = Color(red: 0.745, green: 0.890, blue: 1.000) // #BEE3FF

    static let snowMidDark = Color(red: 0.925, green: 0.965, blue: 1.000)        // #ECF6FF
    static let snowMidLight = Color(red: 0.965, green: 0.984, blue: 1.000)       // #F6FBFF
    static let snowLipDark = Color(red: 0.773, green: 0.875, blue: 0.961)        // #C5DFF5
    static let snowLipLight = Color(red: 0.812, green: 0.918, blue: 1.000)       // #CFEAFF
    static let snowShadowDark = Color(red: 0.016, green: 0.043, blue: 0.078)     // #040B14
    static let snowShadowLight = Color(red: 0.431, green: 0.639, blue: 0.812)    // #6EA3CF
    static let snowOutlineLight = Color(red: 0.588, green: 0.792, blue: 0.949)   // #96CAF2

    static let frostIceDark = Color(red: 0.918, green: 0.965, blue: 1.000)       // #EAF6FF
    static let frostInnerDark = Color(red: 0.749, green: 0.886, blue: 1.000)     // #BFE2FF
    static let frostBaseIceDark = Color(red: 0.902, green: 0.957, blue: 1.000)   // #E6F4FF
}

private struct SnowDrawSpec {
    let cardSize: CGSize
    let topPadding: CGFloat
    let cornerRadius: CGFloat
    let seed: Int
    let isDark: Bool
    let ledAccentColor: Color?
}

private struct SnowPathBuckets {
    var crest = Path()
    var mid = Path()
    var lip = Path()
    var shadow = Path()
    var outline = Path()
    var outlineStarted = false
    var prevTopY: CGFloat = 0
}

private struct SnowSpan {
    let startCol: Int
    let endCol: Int
    let isFullDrift: Bool
    let riseScale: Double
    let drapeScale: Double
    let driftSkew: Double
    let phases: [Double]
}

private enum WinterPixelSnowRenderer {
    static func draw(in context: inout GraphicsContext, spec: SnowDrawSpec) {
        let cell = WinterFrostConstants.snowCellSize
        guard spec.cardSize.width > cell * 4, spec.cardSize.height > cell * 2 else { return }

        let clampedRadius = min(spec.cornerRadius, min(spec.cardSize.width, spec.cardSize.height) * 0.5)
        let inset = clampedRadius * WinterFrostConstants.snowCornerInsetRatio
        let startCol = max(1, Int(ceil(inset / cell)))
        let maxCol = Int(spec.cardSize.width / cell) - 1
        let endCol = min(maxCol, Int(floor((spec.cardSize.width - inset) / cell)))
        guard endCol - startCol > 6 else { return }

        var rng = SplitMix64(seed: spec.seed &* 7919 &+ 42)
        let spans = buildSpans(colBounds: startCol...endCol, rng: &rng)
        var buckets = SnowPathBuckets()

        for span in spans {
            buckets.outlineStarted = false
            appendSpan(span, spec: spec, buckets: &buckets)
        }

        fillSnowPaths(in: &context, buckets: buckets, spec: spec)
    }

    private static func buildSpans(colBounds: ClosedRange<Int>, rng: inout SplitMix64) -> [SnowSpan] {
        let twoPi = 2.0 * Double.pi
        if rng.nextUnitDouble() >= WinterFrostConstants.snowPartialPatchChance {
            return [
                SnowSpan(
                    startCol: colBounds.lowerBound,
                    endCol: colBounds.upperBound,
                    isFullDrift: true,
                    riseScale: 1.0,
                    drapeScale: 1.0,
                    driftSkew: (rng.nextUnitDouble() - 0.5) * 0.42,
                    phases: (0..<4).map { _ in rng.nextUnitDouble() * twoPi }
                )
            ]
        }

        let p1Start = 0.03 + rng.nextUnitDouble() * 0.06
        let p1Width = 0.24 + rng.nextUnitDouble() * 0.12
        let p2Start = 0.46 + rng.nextUnitDouble() * 0.10
        let p2Width = 0.26 + rng.nextUnitDouble() * 0.12
        let p3Start = max(p2Start + p2Width + 0.06, 0.84)
        let p3Width = 0.10 + rng.nextUnitDouble() * 0.05

        var result: [SnowSpan] = []
        if let patch1 = makePatchSpan(bounds: colBounds, startFrac: p1Start, widthFrac: p1Width, rng: &rng) {
            result.append(patch1)
        }
        if let patch2 = makePatchSpan(bounds: colBounds, startFrac: p2Start, widthFrac: p2Width, rng: &rng) {
            result.append(patch2)
        }
        if rng.nextUnitDouble() >= 0.35,
           let patch3 = makePatchSpan(bounds: colBounds, startFrac: p3Start, widthFrac: p3Width, rng: &rng) {
            result.append(patch3)
        }
        return result
    }

    private static func makePatchSpan(
        bounds: ClosedRange<Int>,
        startFrac: Double,
        widthFrac: Double,
        rng: inout SplitMix64
    ) -> SnowSpan? {
        let span = Double(bounds.upperBound - bounds.lowerBound)
        let colStart = min(
            max(bounds.lowerBound + Int((startFrac * span).rounded()), bounds.lowerBound),
            bounds.upperBound
        )
        let colEnd = min(colStart + Int((widthFrac * span).rounded()), bounds.upperBound)
        guard colEnd - colStart >= 5 else { return nil }
        let twoPi = 2.0 * Double.pi
        return SnowSpan(
            startCol: colStart,
            endCol: colEnd,
            isFullDrift: false,
            riseScale: 2.4 + rng.nextUnitDouble() * 1.3,
            drapeScale: 1.9 + rng.nextUnitDouble() * 1.5,
            driftSkew: 0,
            phases: [rng.nextUnitDouble() * twoPi, rng.nextUnitDouble() * twoPi]
        )
    }

    private static func appendSpan(_ span: SnowSpan, spec: SnowDrawSpec, buckets: inout SnowPathBuckets) {
        let totalCols = Double(span.endCol - span.startCol)
        for col in span.startCol...span.endCol {
            let u = Double(col - span.startCol) / totalCols
            guard let (riseCells, drapeCells) = sampleColumn(u: u, span: span) else { continue }
            appendColumn(col: col, topRow: -riseCells, bottomRow: drapeCells, spec: spec, buckets: &buckets)
        }
    }

    private static func sampleColumn(u: Double, span: SnowSpan) -> (Int, Int)? {
        let twoPi = 2.0 * Double.pi
        if span.isFullDrift {
            let env = smoothstep(0, WinterFrostConstants.snowEdgeTaper, u)
                * smoothstep(0, WinterFrostConstants.snowEdgeTaper, 1.0 - u)
            guard env > WinterFrostConstants.snowMinEnvelope else { return nil }
            let hill1 = 0.5 + 0.5 * sin(u * twoPi * 1.4 + span.phases[0])
            let hill2 = 0.5 + 0.5 * sin(u * twoPi * 3.0 + span.phases[1])
            let mound = min(max(0.28 + hill1 * 0.50 + hill2 * 0.22 + span.driftSkew * (u - 0.5), 0), 1)
            let rise = min(max(Int(((0.70 + mound * 3.10) * env).rounded()), 1), 4)
            let scallop = abs(sin(u * Double.pi * 7.5 + span.phases[2]))
            let lobe = 0.45 + 0.55 * (0.5 + 0.5 * sin(u * twoPi * 2.2 + span.phases[3]))
            let drape = min(max(Int(((0.80 + scallop * lobe * 3.00) * env).rounded()), 1), 4)
            return (rise, drape)
        }

        let dome = sin(u * Double.pi)
        let env = smoothstep(0, 0.18, u) * smoothstep(0, 0.18, 1.0 - u)
        let profile = dome * 0.72 + env * 0.28
        guard profile > WinterFrostConstants.snowMinEnvelope else { return nil }
        let ripple = 0.78 + 0.22 * sin(u * twoPi * 1.6 + span.phases[0])
        let rise = min(max(Int((span.riseScale * profile * ripple).rounded()), 1), 4)
        let scallop = 0.52 + 0.48 * abs(sin(u * Double.pi * 3.4 + span.phases[1]))
        let drape = min(max(Int((span.drapeScale * dome * scallop).rounded()), 1), 3)
        return (rise, drape)
    }

    private static func appendColumn(
        col: Int,
        topRow: Int,
        bottomRow: Int,
        spec: SnowDrawSpec,
        buckets: inout SnowPathBuckets
    ) {
        let cell = WinterFrostConstants.snowCellSize
        let drawSpan = cell + WinterFrostConstants.cellOverlap
        let x = CGFloat(col) * cell
        let anchorY = spec.topPadding

        if !spec.isDark {
            let topY = anchorY + CGFloat(topRow) * cell
            if !buckets.outlineStarted {
                buckets.outline.move(to: CGPoint(x: x, y: topY))
                buckets.outlineStarted = true
            } else if topY != buckets.prevTopY {
                buckets.outline.addLine(to: CGPoint(x: x, y: topY))
            }
            buckets.outline.addLine(to: CGPoint(x: x + cell, y: topY))
            buckets.prevTopY = topY
        }

        let totalHeight = bottomRow - topRow
        for row in topRow..<bottomRow {
            let rect = CGRect(x: x, y: anchorY + CGFloat(row) * cell, width: drawSpan, height: drawSpan)
            if row == topRow {
                buckets.crest.addRect(rect)
            } else if row == bottomRow - 1 && totalHeight >= 2 {
                buckets.lip.addRect(rect)
            } else {
                buckets.mid.addRect(rect)
            }
        }
        let shadowRect = CGRect(x: x, y: anchorY + CGFloat(bottomRow) * cell, width: drawSpan, height: drawSpan)
        buckets.shadow.addRect(shadowRect)
    }

    private static func fillSnowPaths(in context: inout GraphicsContext, buckets: SnowPathBuckets, spec: SnowDrawSpec) {
        let lipColor: Color = if spec.isDark {
            if let ledColor = spec.ledAccentColor {
                WinterFrostConstants.snowLipDark.mix(
                    with: ledColor.mix(with: .white, by: 0.50, in: .device),
                    by: 0.34,
                    in: .device
                )
            } else {
                WinterFrostConstants.snowLipDark
            }
        } else {
            WinterFrostConstants.snowLipLight
        }
        let shadowColor: Color = if spec.isDark {
            if let ledColor = spec.ledAccentColor {
                WinterFrostConstants.snowShadowDark.mix(with: ledColor, by: 0.16, in: .device)
            } else {
                WinterFrostConstants.snowShadowDark
            }
        } else {
            WinterFrostConstants.snowShadowLight
        }
        let shadowAlpha = spec.isDark ? WinterFrostConstants.snowDarkShadowAlpha : WinterFrostConstants.snowLightShadowAlpha
        let midColor = spec.isDark ? WinterFrostConstants.snowMidDark : WinterFrostConstants.snowMidLight
        let midAlpha = spec.isDark ? WinterFrostConstants.snowMidAlphaDark : WinterFrostConstants.snowMidAlphaLight
        let lipAlpha = spec.isDark ? WinterFrostConstants.snowLipAlphaDark : WinterFrostConstants.snowLipAlphaLight
        let crestAlpha = spec.isDark ? WinterFrostConstants.snowCrestAlphaDark : WinterFrostConstants.snowCrestAlphaLight

        context.fill(buckets.shadow, with: .color(shadowColor.opacity(shadowAlpha)))
        context.fill(buckets.lip, with: .color(lipColor.opacity(lipAlpha)))
        context.fill(buckets.mid, with: .color(midColor.opacity(midAlpha)))
        context.fill(buckets.crest, with: .color(Color.white.opacity(crestAlpha)))

        if !spec.isDark {
            let outlineColor = WinterFrostConstants.snowOutlineLight.opacity(WinterFrostConstants.snowLightOutlineAlpha)
            context.stroke(
                buckets.outline,
                with: .color(outlineColor),
                style: StrokeStyle(
                    lineWidth: WinterFrostConstants.snowLightOutlineStroke,
                    lineCap: .square,
                    lineJoin: .miter
                )
            )
        }
    }

    private static func smoothstep(_ edge0: Double, _ edge1: Double, _ x: Double) -> Double {
        let t = min(max((x - edge0) / (edge1 - edge0), 0), 1)
        return t * t * (3.0 - 2.0 * t)
    }
}

private struct FrostDrawSpec {
    let size: CGSize
    let cornerRadius: CGFloat
    let seed: Int
    let isDark: Bool
    let border: CardBorder
    let ledAccentColor: Color?
}

private struct FrostCornerSpec {
    let isLeft: Bool
    let isTop: Bool
    let cols: Int
    let rows: Int
    let spanCols: Int
    let spanRows: Int
    let weight: Double
}

private struct FrostScratchGrid {
    let maxCols: Int
    var alphas: [Double]
    var edgeProxs: [Double]
    var activeCols = 0
    var activeRows = 0

    init(maxCols: Int, maxRows: Int) {
        self.maxCols = maxCols
        self.alphas = Array(repeating: 0.0, count: maxCols * maxRows)
        self.edgeProxs = Array(repeating: 0.0, count: maxCols * maxRows)
    }

    mutating func reset(spanCols: Int, spanRows: Int) {
        activeCols = spanCols
        activeRows = spanRows
        for dr in 0..<spanRows {
            let offset = dr * maxCols
            for dc in 0..<spanCols {
                alphas[offset + dc] = 0
                edgeProxs[offset + dc] = 0
            }
        }
    }

    mutating func record(dc: Int, dr: Int, alpha: Double, edgeProx: Double) {
        guard dc >= 0, dc < activeCols, dr >= 0, dr < activeRows else { return }
        let idx = dr * maxCols + dc
        if alpha > alphas[idx] {
            alphas[idx] = alpha
            edgeProxs[idx] = edgeProx
        }
    }
}

private enum WinterPixelFrostRenderer {
    static func draw(in context: inout GraphicsContext, spec: FrostDrawSpec) {
        let cell = WinterFrostConstants.cellSize
        guard spec.size.width > cell * 3, spec.size.height > cell * 3 else { return }

        let clampedR = min(spec.cornerRadius, min(spec.size.width, spec.size.height) * 0.5)
        let clipPath = Path(roundedRect: CGRect(origin: .zero, size: spec.size), cornerRadius: clampedR)
        let cols = Int(ceil(spec.size.width / cell))
        let rows = Int(ceil(spec.size.height / cell))

        let reachX = min(spec.size.width * WinterFrostConstants.cardReachXRatio, WinterFrostConstants.cardReachXMax)
            * WinterFrostConstants.frostReachScale
        let reachY = min(spec.size.height * WinterFrostConstants.cardReachYRatio, WinterFrostConstants.cardReachYMax)
            * WinterFrostConstants.frostReachScale
        let reachCols = max(3, Int(ceil(reachX / cell)))
        let reachRows = max(3, Int(ceil(reachY / cell)))

        var tierPaths = [Path(), Path(), Path(), Path()]
        var rng = SplitMix64(seed: spec.seed &* 104_729 &+ 37)
        var scratch = FrostScratchGrid(maxCols: reachCols, maxRows: reachRows)

        for cornerIdx in 0..<4 {
            let weight = WinterFrostConstants.cardCornerWeights[cornerIdx]
            guard weight >= 0.14 else { continue }
            let corner = FrostCornerSpec(
                isLeft: cornerIdx == 0 || cornerIdx == 2,
                isTop: cornerIdx == 0 || cornerIdx == 1,
                cols: cols,
                rows: rows,
                spanCols: min(max(Int(Double(reachCols) * weight), 2), reachCols),
                spanRows: min(max(Int(Double(reachRows) * weight), 2), reachRows),
                weight: weight
            )
            populateCorner(corner: corner, rng: &rng, scratch: &scratch, tierPaths: &tierPaths)
        }

        let tierColors = resolveTierColors(spec: spec)
        context.clip(to: clipPath)
        for tierIdx in stride(from: 3, through: 0, by: -1) {
            context.fill(tierPaths[tierIdx], with: .color(tierColors[tierIdx]))
        }
        strokeCardBorderOrRim(in: &context, spec: spec, cornerRadius: clampedR)
    }

    private static func resolveTierColors(spec: FrostDrawSpec) -> [Color] {
        guard spec.isDark else { return WinterFrostConstants.lightTierColors }
        let coldColor = WinterFrostConstants.frostIceDark
        let innerColor = resolveDarkInnerColor(ledAccentColor: spec.ledAccentColor)
        return (0..<4).map { idx in
            coldColor
                .mix(with: innerColor, by: WinterFrostConstants.tierTints[idx], in: .device)
                .opacity(WinterFrostConstants.tierAlphas[idx])
        }
    }

    private static func resolveDarkInnerColor(ledAccentColor: Color?) -> Color {
        guard let ledAccentColor else { return WinterFrostConstants.frostInnerDark }
        let refracted = ledAccentColor.mix(with: .white, by: 0.36, in: .device)
        return WinterFrostConstants.frostBaseIceDark.mix(with: refracted, by: 0.78, in: .device)
    }

    private static func populateCorner(
        corner: FrostCornerSpec,
        rng: inout SplitMix64,
        scratch: inout FrostScratchGrid,
        tierPaths: inout [Path]
    ) {
        scratch.reset(spanCols: corner.spanCols, spanRows: corner.spanRows)
        fillBayer(corner: corner, scratch: &scratch)
        fillCrystals(corner: corner, rng: &rng, scratch: &scratch)

        let cell = WinterFrostConstants.cellSize
        let drawSpan = cell + WinterFrostConstants.cellOverlap
        for dr in 0..<corner.spanRows {
            let offset = dr * scratch.maxCols
            let r = corner.isTop ? dr : corner.rows - 1 - dr
            let y = CGFloat(r) * cell
            for dc in 0..<corner.spanCols {
                let alpha = scratch.alphas[offset + dc]
                guard alpha > 0 else { continue }
                let tierIdx = selectTier(alpha: alpha, edgeProx: scratch.edgeProxs[offset + dc])
                let c = corner.isLeft ? dc : corner.cols - 1 - dc
                tierPaths[tierIdx].addRect(CGRect(x: CGFloat(c) * cell, y: y, width: drawSpan, height: drawSpan))
            }
        }
    }

    private static func fillBayer(corner: FrostCornerSpec, scratch: inout FrostScratchGrid) {
        for dr in 0..<corner.spanRows {
            let r = corner.isTop ? dr : corner.rows - 1 - dr
            let ny = Double(dr) / Double(corner.spanRows)
            for dc in 0..<corner.spanCols {
                let c = corner.isLeft ? dc : corner.cols - 1 - dc
                let nx = Double(dc) / Double(corner.spanCols)
                let cornerDist = hypot(nx, ny)
                let edgeHug = min(nx, ny) * 1.55 + max(nx, ny) * 0.45
                let field = min(max(1.0 - (cornerDist * 0.5 + edgeHug * 0.5), 0), 1)
                let shaped = pow(field, 1.68) * corner.weight
                if shaped > bayerThreshold(col: c, row: r) * 0.86 + 0.10 {
                    let alpha = min(max(0.12 + shaped * 0.36, 0.08), 0.44)
                    scratch.record(dc: dc, dr: dr, alpha: alpha, edgeProx: min(max(1.0 - cornerDist, 0), 1))
                }
            }
        }
    }

    private static func fillCrystals(
        corner: FrostCornerSpec,
        rng: inout SplitMix64,
        scratch: inout FrostScratchGrid
    ) {
        let crystalCount = min(max(Int(9.0 * corner.weight), 2), 11)
        for k in 0..<crystalCount {
            let alongX = k.isMultiple(of: 2)
            let t = pow(rng.nextUnitDouble(), 1.55)
            let startDc = alongX ? Int((t * Double(corner.spanCols) * 0.85).rounded()) : 0
            let startDr = alongX ? 0 : Int((t * Double(corner.spanRows) * 0.85).rounded())
            let slope = rng.nextInt(upperBound: 3)
            let stepX = slope == 2 ? 0.5 : 1.0
            let stepY = slope == 1 ? 0.5 : 1.0
            let randScale = 0.55 + 0.55 * rng.nextUnitDouble()
            let maxSteps = min(
                max(
                    Int((10.0 * corner.weight * Double(WinterFrostConstants.frostReachScale)
                        * (1.0 - t * 0.68) * randScale).rounded()),
                    2
                ),
                11
            )

            for step in 0...maxSteps {
                let dc = startDc + Int((Double(step) * stepX).rounded())
                let dr = startDr + Int((Double(step) * stepY).rounded())
                let fade = 1.0 - Double(step) / Double(maxSteps + 1)
                let alpha = (0.24 + 0.34 * fade) * corner.weight
                scratch.record(dc: dc, dr: dr, alpha: alpha, edgeProx: fade)

                if step >= 2 && step < maxSteps - 1 && step.isMultiple(of: 2) {
                    let barbLen = fade > 0.52 ? 2 : 1
                    for b in 1...barbLen {
                        scratch.record(dc: dc + b, dr: dr, alpha: alpha * 0.52, edgeProx: fade * 0.7)
                        scratch.record(dc: dc, dr: dr + b, alpha: alpha * 0.52, edgeProx: fade * 0.7)
                    }
                }
            }
        }
    }

    private static func bayerThreshold(col: Int, row: Int) -> Double {
        let x = col & 3
        let y = row & 3
        let xor = x ^ y
        let value = ((xor & 1) << 3) | ((y & 1) << 2) | (((xor >> 1) & 1) << 1) | ((y >> 1) & 1)
        return Double(value) / 16.0
    }

    private static func selectTier(alpha: Double, edgeProx: Double) -> Int {
        if edgeProx >= 0.62 && alpha >= 0.28 { return 0 }
        if edgeProx >= 0.36 && alpha >= 0.16 { return 1 }
        if alpha >= 0.16 { return 2 }
        return 3
    }

    private static func strokeCardBorderOrRim(
        in context: inout GraphicsContext,
        spec: FrostDrawSpec,
        cornerRadius: CGFloat
    ) {
        switch spec.border {
        case .tint(let lineWidth):
            strokeInsetBorder(in: &context, size: spec.size, cornerRadius: cornerRadius, lineWidth: lineWidth, shading: .style(.tint))
        case .color(let color, let lineWidth):
            strokeInsetBorder(in: &context, size: spec.size, cornerRadius: cornerRadius, lineWidth: lineWidth, shading: .color(color))
        case .none:
            strokeFrostRim(in: &context, spec: spec, cornerRadius: cornerRadius)
        }
    }

    private static func strokeInsetBorder(
        in context: inout GraphicsContext,
        size: CGSize,
        cornerRadius: CGFloat,
        lineWidth: CGFloat,
        shading: GraphicsContext.Shading
    ) {
        guard lineWidth > 0 else { return }
        let inset = lineWidth * 0.5
        let rect = CGRect(
            x: inset,
            y: inset,
            width: max(size.width - lineWidth, 0),
            height: max(size.height - lineWidth, 0)
        )
        let path = Path(roundedRect: rect, cornerRadius: max(cornerRadius - inset, 0))
        context.stroke(path, with: shading, lineWidth: lineWidth)
    }

    private static func strokeFrostRim(
        in context: inout GraphicsContext,
        spec: FrostDrawSpec,
        cornerRadius: CGFloat
    ) {
        let inset = WinterFrostConstants.rimInset
        let rimRect = CGRect(
            x: inset,
            y: inset,
            width: max(spec.size.width - inset * 2, 0),
            height: max(spec.size.height - inset * 2, 0)
        )
        let rimPath = Path(roundedRect: rimRect, cornerRadius: max(cornerRadius - inset, 0))
        let gradient: Gradient
        if !spec.isDark {
            gradient = Gradient(stops: [
                .init(color: Color.white.opacity(0.35), location: 0.0),
                .init(color: WinterFrostConstants.lightRimMidColor.opacity(0.38), location: 0.5),
                .init(color: Color.white.opacity(0.72), location: 1.0)
            ])
        } else {
            let coldColor = WinterFrostConstants.frostIceDark
            let innerColor = resolveDarkInnerColor(ledAccentColor: spec.ledAccentColor)
            let rimAlpha = WinterFrostConstants.darkRimAlpha
            gradient = Gradient(stops: [
                .init(color: coldColor.opacity(rimAlpha * 0.45), location: 0.0),
                .init(color: innerColor.opacity(rimAlpha * 0.14), location: 0.35),
                .init(color: innerColor.opacity(rimAlpha * 0.14), location: 0.65),
                .init(color: coldColor.opacity(rimAlpha), location: 1.0)
            ])
        }
        context.stroke(
            rimPath,
            with: .linearGradient(gradient, startPoint: .zero, endPoint: CGPoint(x: spec.size.width, y: spec.size.height)),
            lineWidth: WinterFrostConstants.rimStroke
        )
    }
}

/// Single non-interactive Canvas overlay drawing corner pixel frost, card border, and top snowbank.
struct WinterPixelCardDecorationOverlay: View {
    @Environment(\.colorScheme) private var colorScheme
    let seed: Int
    let cornerRadius: CGFloat
    var border: CardBorder = .none
    let ledAccentColor: Color?

    var body: some View {
        let topPad = WinterFrostLayout.cardTopClearance
        let isDark = colorScheme == .dark
        let effectiveLedColor = isDark ? ledAccentColor : nil

        Canvas { context, size in
            let cardSize = CGSize(width: size.width, height: max(size.height - topPad, 0))

            var frostContext = context
            frostContext.translateBy(x: 0, y: topPad)
            WinterPixelFrostRenderer.draw(
                in: &frostContext,
                spec: FrostDrawSpec(
                    size: cardSize,
                    cornerRadius: cornerRadius,
                    seed: seed &* 31 &+ 7,
                    isDark: isDark,
                    border: border,
                    ledAccentColor: effectiveLedColor
                )
            )

            WinterPixelSnowRenderer.draw(
                in: &context,
                spec: SnowDrawSpec(
                    cardSize: cardSize,
                    topPadding: topPad,
                    cornerRadius: cornerRadius,
                    seed: seed,
                    isDark: isDark,
                    ledAccentColor: effectiveLedColor
                )
            )
        }
        .padding(.top, -topPad)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

private struct WinterHolidayCardTopPaddingModifier: ViewModifier {
    @Environment(\.activeHolidayTheme) private var activeHolidayTheme
    let baseTop: CGFloat

    func body(content: Content) -> some View {
        content.padding(.top, WinterFrostLayout.cardTopPadding(for: activeHolidayTheme, baseTop: baseTop))
    }
}

extension View {
    /// Ensures top clearance above a `Card` so its Winter Holidays snowbank is not clipped.
    func winterHolidayCardTopPadding(_ baseTop: CGFloat = 0) -> some View {
        modifier(WinterHolidayCardTopPaddingModifier(baseTop: baseTop))
    }
}
