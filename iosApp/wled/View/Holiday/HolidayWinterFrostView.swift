import Shared
import SwiftUI
import UIKit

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

private struct FrostSplitMix64 {
    private var state: UInt64

    init(seed: Int) {
        state = UInt64(bitPattern: Int64(seed))
    }

    mutating func next() -> UInt64 {
        state &+= 0x9E37_79B9_7F4A_7C15
        var z = state
        z = (z ^ (z >> 30)) &* 0xBF58_476D_1CE4_E5B9
        z = (z ^ (z >> 27)) &* 0x94D0_49BB_1331_11EB
        return z ^ (z >> 31)
    }

    mutating func nextUnitFloat() -> Double {
        Double(next() >> 11) / Double(1 << 53)
    }

    mutating func nextInt(upperBound: Int) -> Int {
        guard upperBound > 0 else { return 0 }
        return Int(next() % UInt64(upperBound))
    }
}

private struct RGBA {
    let r: Double
    let g: Double
    let b: Double
    let a: Double

    init(r: Double, g: Double, b: Double, a: Double = 1.0) {
        self.r = r
        self.g = g
        self.b = b
        self.a = a
    }

    init(color: Color) {
        let uiColor = UIColor(color)
        var red: CGFloat = 0
        var green: CGFloat = 0
        var blue: CGFloat = 0
        var alpha: CGFloat = 0
        if uiColor.getRed(&red, green: &green, blue: &blue, alpha: &alpha) {
            r = Double(red)
            g = Double(green)
            b = Double(blue)
            a = Double(alpha)
        } else {
            var white: CGFloat = 1
            uiColor.getWhite(&white, alpha: &alpha)
            r = Double(white)
            g = Double(white)
            b = Double(white)
            a = Double(alpha)
        }
    }

    static let white = RGBA(r: 1, g: 1, b: 1)

    func lerp(to other: RGBA, fraction: Double) -> RGBA {
        let t = min(max(fraction, 0), 1)
        return RGBA(
            r: r + (other.r - r) * t,
            g: g + (other.g - g) * t,
            b: b + (other.b - b) * t,
            a: a + (other.a - a) * t
        )
    }

    func swiftUIColor(alpha: Double) -> Color {
        Color(red: r, green: g, blue: b, opacity: min(max(alpha, 0), 1))
    }
}

private enum WinterFrostConstants {
    static let cellSize: CGFloat = 2.25
    static let cellOverlap: CGFloat = 0.4
    static let cardTopClearance: CGFloat = 5.0

    static let snowAlpha = 0.76
    static let snowMidAlphaRatio = 0.94
    static let snowLipAlphaRatio = 0.88
    static let snowDarkShadowAlpha = 0.40
    static let snowLightShadowAlpha = 0.20
    static let snowLightOutlineAlpha = 0.44
    static let snowLightOutlineStroke: CGFloat = 0.8
    static let snowCornerInsetRatio: CGFloat = 0.34
    static let snowEdgeTaper = 0.085
    static let snowMinEnvelope = 0.14

    static let frostReachScale: CGFloat = 0.84
    static let cardReachXRatio: CGFloat = 0.22
    static let cardReachXMax: CGFloat = 56
    static let cardReachYRatio: CGFloat = 0.50
    static let cardReachYMax: CGFloat = 44
    static let buttonReachXRatio: CGFloat = 0.30
    static let buttonReachXMax: CGFloat = 38
    static let buttonReachYRatio: CGFloat = 0.82
    static let buttonReachYMax: CGFloat = 24
    static let rimInset: CGFloat = 0.45
    static let rimStroke: CGFloat = 0.85
    static let rimMultiplier = 0.52

    static let cardCornerWeights: [Double] = [0.08, 0.80, 0.88, 1.00]
    static let buttonCornerWeights: [Double] = [0.50, 0.90, 0.86, 0.74]

    static let tierAlphas: [Double] = [0.21, 0.155, 0.11, 0.068]
    static let tierTints: [Double] = [0.18, 0.45, 0.74, 0.88]

    static let snowMidDark = RGBA(r: 0.902, g: 0.953, b: 0.996)        // #E6F3FE
    static let snowMidLight = RGBA(r: 0.953, g: 0.976, b: 1.000)       // #F3F9FF
    static let snowLipDark = RGBA(r: 0.749, g: 0.851, b: 0.941)        // #BFD9F0
    static let snowLipLight = RGBA(r: 0.776, g: 0.875, b: 0.961)       // #C6DFF5
    static let snowShadowDark = RGBA(r: 0.016, g: 0.043, b: 0.078)     // #040B14
    static let snowShadowLight = RGBA(r: 0.290, g: 0.451, b: 0.596)    // #4A7398
    static let snowOutlineLight = RGBA(r: 0.498, g: 0.663, b: 0.820)   // #7FA9D1

    static let frostIceDark = RGBA(r: 0.918, g: 0.965, b: 1.000)       // #EAF6FF
    static let frostIceLight = RGBA(r: 0.310, g: 0.557, b: 0.792)      // #4F8ECA
    static let frostInnerDark = RGBA(r: 0.749, g: 0.886, b: 1.000)     // #BFE2FF
    static let frostInnerLight = RGBA(r: 0.420, g: 0.651, b: 0.863)    // #6BA6DC
    static let frostBaseIceDark = RGBA(r: 0.902, g: 0.957, b: 1.000)   // #E6F4FF
    static let frostBaseIceLight = RGBA(r: 0.302, g: 0.545, b: 0.780)  // #4D8BC7
    static let frostNavyMix = RGBA(r: 0.102, g: 0.227, b: 0.361)       // #1A3A5C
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
}

private enum WinterPixelSnowRenderer {
    static func draw(in context: inout GraphicsContext, spec: SnowDrawSpec) {
        let cell = WinterFrostConstants.cellSize
        guard spec.cardSize.width > cell * 4, spec.cardSize.height > cell * 2 else { return }

        let clampedRadius = min(spec.cornerRadius, min(spec.cardSize.width, spec.cardSize.height) * 0.5)
        let startCol = max(1, Int(ceil(clampedRadius * WinterFrostConstants.snowCornerInsetRatio / cell)))
        let maxCol = Int(spec.cardSize.width / cell) - 1
        let endCol = min(maxCol, Int(floor((spec.cardSize.width - clampedRadius * WinterFrostConstants.snowCornerInsetRatio) / cell)))
        let totalCols = endCol - startCol
        guard totalCols > 4 else { return }

        var rng = FrostSplitMix64(seed: spec.seed &* 7919 &+ 42)
        let twoPi = 2.0 * Double.pi
        let phases = (0..<4).map { _ in rng.nextUnitFloat() * twoPi }
        let driftSkew = (rng.nextUnitFloat() - 0.5) * 0.26

        var buckets = SnowPathBuckets()
        var outlineStarted = false
        var prevTopY: CGFloat = 0
        let drawSpan = cell + WinterFrostConstants.cellOverlap

        for col in startCol...endCol {
            let u = Double(col - startCol) / Double(totalCols)
            let env = smoothstep(0, WinterFrostConstants.snowEdgeTaper, u)
                * smoothstep(0, WinterFrostConstants.snowEdgeTaper, 1.0 - u)
            if env <= WinterFrostConstants.snowMinEnvelope { continue }

            let x = CGFloat(col) * cell
            let cornerY = cornerTopYOffset(x: x + cell * 0.5, width: spec.cardSize.width, radius: clampedRadius)
            let anchorY = spec.topPadding + (cornerY < cell * 0.5 ? 0 : floor(cornerY / cell) * cell)
            let topRow = -sampleRiseCells(u: u, env: env, phases: phases, driftSkew: driftSkew)
            let bottomRow = sampleOverhang(u: u, env: env, phases: phases) ? 1 : 0

            if !spec.isDark {
                let topY = anchorY + CGFloat(topRow) * cell
                if !outlineStarted {
                    buckets.outline.move(to: CGPoint(x: x, y: topY))
                    outlineStarted = true
                } else if topY != prevTopY {
                    buckets.outline.addLine(to: CGPoint(x: x, y: topY))
                }
                buckets.outline.addLine(to: CGPoint(x: x + cell, y: topY))
                prevTopY = topY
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

        fillSnowPaths(in: &context, buckets: buckets, spec: spec)
    }

    private static func fillSnowPaths(in context: inout GraphicsContext, buckets: SnowPathBuckets, spec: SnowDrawSpec) {
        let alpha = WinterFrostConstants.snowAlpha
        let ledRGBA = spec.ledAccentColor.map(RGBA.init(color:))
        let baseLip = spec.isDark ? WinterFrostConstants.snowLipDark : WinterFrostConstants.snowLipLight
        let lipRGBA: RGBA = if let ledRGBA {
            baseLip.lerp(to: ledRGBA.lerp(to: .white, fraction: 0.42), fraction: spec.isDark ? 0.42 : 0.26)
        } else {
            baseLip
        }
        let shadowRGBA: RGBA = if spec.isDark {
            if let ledRGBA {
                WinterFrostConstants.snowShadowDark.lerp(to: ledRGBA, fraction: 0.16)
            } else {
                WinterFrostConstants.snowShadowDark
            }
        } else {
            WinterFrostConstants.snowShadowLight
        }
        let shadowAlpha = (spec.isDark ? WinterFrostConstants.snowDarkShadowAlpha : WinterFrostConstants.snowLightShadowAlpha) * alpha
        let midRGBA = spec.isDark ? WinterFrostConstants.snowMidDark : WinterFrostConstants.snowMidLight

        context.fill(buckets.shadow, with: .color(shadowRGBA.swiftUIColor(alpha: shadowAlpha)))
        context.fill(buckets.lip, with: .color(lipRGBA.swiftUIColor(alpha: alpha * WinterFrostConstants.snowLipAlphaRatio)))
        context.fill(buckets.mid, with: .color(midRGBA.swiftUIColor(alpha: alpha * WinterFrostConstants.snowMidAlphaRatio)))
        context.fill(buckets.crest, with: .color(Color.white.opacity(alpha)))

        if !spec.isDark {
            let outlineColor = WinterFrostConstants.snowOutlineLight
                .swiftUIColor(alpha: WinterFrostConstants.snowLightOutlineAlpha * alpha)
            context.stroke(
                buckets.outline,
                with: .color(outlineColor),
                style: StrokeStyle(lineWidth: WinterFrostConstants.snowLightOutlineStroke, lineCap: .square, lineJoin: .miter)
            )
        }
    }

    private static func sampleRiseCells(u: Double, env: Double, phases: [Double], driftSkew: Double) -> Int {
        let n1 = 0.5 + 0.5 * sin(u * 8.5 + phases[0])
        let n2 = 0.5 + 0.5 * sin(u * 19.0 + phases[1])
        let n3 = 0.5 + 0.5 * sin(u * 35.0 + phases[2])
        let combined = min(max(n1 * 0.50 + n2 * 0.34 + n3 * 0.16 + driftSkew * (u - 0.5), 0), 1)
        return min(max(Int(((0.65 + combined * 1.50) * env).rounded()), 1), 2)
    }

    private static func sampleOverhang(u: Double, env: Double, phases: [Double]) -> Bool {
        guard env > 0.62 else { return false }
        let wave = 0.5 + 0.5 * sin(u * 15.0 + phases[3]) * (0.65 + 0.35 * sin(u * 31.0 + phases[1]))
        return wave > 0.62
    }

    private static func cornerTopYOffset(x: CGFloat, width: CGFloat, radius: CGFloat) -> CGFloat {
        guard radius > 0 else { return 0 }
        let dx: CGFloat
        if x < radius {
            dx = min(radius - x, radius)
        } else if x > width - radius {
            dx = min(x - (width - radius), radius)
        } else {
            return 0
        }
        return radius - sqrt(max(radius * radius - dx * dx, 0))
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
    let isDarkSurface: Bool
    let isButton: Bool
    let isBrightAccentButton: Bool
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

        let reachX = (spec.isButton
            ? min(spec.size.width * WinterFrostConstants.buttonReachXRatio, WinterFrostConstants.buttonReachXMax)
            : min(spec.size.width * WinterFrostConstants.cardReachXRatio, WinterFrostConstants.cardReachXMax))
            * WinterFrostConstants.frostReachScale
        let reachY = (spec.isButton
            ? min(spec.size.height * WinterFrostConstants.buttonReachYRatio, WinterFrostConstants.buttonReachYMax)
            : min(spec.size.height * WinterFrostConstants.cardReachYRatio, WinterFrostConstants.cardReachYMax))
            * WinterFrostConstants.frostReachScale
        let reachCols = max(3, Int(ceil(reachX / cell)))
        let reachRows = max(3, Int(ceil(reachY / cell)))

        var tierPaths = [Path(), Path(), Path(), Path()]
        var rng = FrostSplitMix64(seed: spec.seed &* 104_729 &+ 37)
        let weights = spec.isButton ? WinterFrostConstants.buttonCornerWeights : WinterFrostConstants.cardCornerWeights
        var scratch = FrostScratchGrid(maxCols: reachCols, maxRows: reachRows)

        for cornerIdx in 0..<4 {
            let weight = weights[cornerIdx]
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
            populateCorner(corner: corner, isButton: spec.isButton, rng: &rng, scratch: &scratch, tierPaths: &tierPaths)
        }

        let coldRGBA = resolveColdRGBA(spec: spec)
        let innerRGBA = resolveInnerRGBA(spec: spec)
        let surfaceScale = spec.isBrightAccentButton ? 1.28 : (spec.isDarkSurface ? 1.0 : 0.91)

        context.drawLayer { layerCtx in
            layerCtx.clip(to: clipPath)
            for tierIdx in stride(from: 3, through: 0, by: -1) {
                let tint = WinterFrostConstants.tierTints[tierIdx]
                let alpha = WinterFrostConstants.tierAlphas[tierIdx] * surfaceScale
                let color = coldRGBA.lerp(to: innerRGBA, fraction: tint).swiftUIColor(alpha: alpha)
                layerCtx.fill(tierPaths[tierIdx], with: .color(color))
            }
            strokeFrostRim(in: &layerCtx, spec: spec, cornerRadius: clampedR, coldRGBA: coldRGBA, innerRGBA: innerRGBA)
        }
    }

    private static func populateCorner(
        corner: FrostCornerSpec,
        isButton: Bool,
        rng: inout FrostSplitMix64,
        scratch: inout FrostScratchGrid,
        tierPaths: inout [Path]
    ) {
        scratch.reset(spanCols: corner.spanCols, spanRows: corner.spanRows)
        fillBayer(corner: corner, scratch: &scratch)
        fillCrystals(corner: corner, isButton: isButton, rng: &rng, scratch: &scratch)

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
        isButton: Bool,
        rng: inout FrostSplitMix64,
        scratch: inout FrostScratchGrid
    ) {
        let baseCount = isButton ? 5.0 : 9.0
        let crystalCount = min(max(Int(baseCount * corner.weight), 2), 11)
        let baseSteps = isButton ? 6.0 : 10.0

        for k in 0..<crystalCount {
            let alongX = k.isMultiple(of: 2)
            let t = pow(rng.nextUnitFloat(), 1.55)
            let startDc = alongX ? Int((t * Double(corner.spanCols) * 0.85).rounded()) : 0
            let startDr = alongX ? 0 : Int((t * Double(corner.spanRows) * 0.85).rounded())
            let slope = rng.nextInt(upperBound: 3)
            let stepX = slope == 2 ? 0.5 : 1.0
            let stepY = slope == 1 ? 0.5 : 1.0
            let randScale = 0.55 + 0.55 * rng.nextUnitFloat()
            let maxSteps = min(
                max(Int((baseSteps * corner.weight * Double(WinterFrostConstants.frostReachScale) * (1.0 - t * 0.68) * randScale).rounded()), 2),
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

    private static func resolveColdRGBA(spec: FrostDrawSpec) -> RGBA {
        if spec.isBrightAccentButton { return .white }
        return spec.isDarkSurface ? WinterFrostConstants.frostIceDark : WinterFrostConstants.frostIceLight
    }

    private static func resolveInnerRGBA(spec: FrostDrawSpec) -> RGBA {
        if spec.isBrightAccentButton { return .white }
        if let ledAccentColor = spec.ledAccentColor {
            let baseIce = spec.isDarkSurface ? WinterFrostConstants.frostBaseIceDark : WinterFrostConstants.frostBaseIceLight
            let ledRGBA = RGBA(color: ledAccentColor)
            let refracted = spec.isDarkSurface
                ? ledRGBA.lerp(to: .white, fraction: 0.36)
                : ledRGBA.lerp(to: WinterFrostConstants.frostNavyMix, fraction: 0.18)
            return baseIce.lerp(to: refracted, fraction: 0.78)
        }
        return spec.isDarkSurface ? WinterFrostConstants.frostInnerDark : WinterFrostConstants.frostInnerLight
    }

    private static func strokeFrostRim(
        in context: inout GraphicsContext,
        spec: FrostDrawSpec,
        cornerRadius: CGFloat,
        coldRGBA: RGBA,
        innerRGBA: RGBA
    ) {
        let inset = WinterFrostConstants.rimInset
        let rimRect = CGRect(
            x: inset,
            y: inset,
            width: max(spec.size.width - inset * 2, 0),
            height: max(spec.size.height - inset * 2, 0)
        )
        let rimPath = Path(roundedRect: rimRect, cornerRadius: max(cornerRadius - inset, 0))
        let rimAlpha = (spec.isBrightAccentButton ? 0.56 : 0.34) * WinterFrostConstants.rimMultiplier
        let gradient = Gradient(stops: [
            .init(color: coldRGBA.swiftUIColor(alpha: rimAlpha * 0.45), location: 0.0),
            .init(color: innerRGBA.swiftUIColor(alpha: rimAlpha * 0.14), location: 0.35),
            .init(color: innerRGBA.swiftUIColor(alpha: rimAlpha * 0.14), location: 0.65),
            .init(color: coldRGBA.swiftUIColor(alpha: rimAlpha), location: 1.0)
        ])
        context.stroke(
            rimPath,
            with: .linearGradient(gradient, startPoint: .zero, endPoint: CGPoint(x: spec.size.width, y: spec.size.height)),
            lineWidth: WinterFrostConstants.rimStroke
        )
    }
}

/// Non-interactive corner pixel frost overlay clipped inside a card or button.
struct WinterPixelFrostOverlay: View {
    @Environment(\.colorScheme) private var colorScheme
    let seed: Int
    let cornerRadius: CGFloat
    let isButton: Bool
    let isFilledPrimary: Bool
    let ledAccentColor: Color?

    var body: some View {
        let isDark = colorScheme == .dark
        let isDarkSurface = isButton && isFilledPrimary ? !isDark : isDark
        let isBrightAccentButton = isButton && isFilledPrimary && isDark

        Canvas { context, size in
            WinterPixelFrostRenderer.draw(
                in: &context,
                spec: FrostDrawSpec(
                    size: size,
                    cornerRadius: cornerRadius,
                    seed: isButton ? seed &* 17 &+ 3 : seed &* 31 &+ 7,
                    isDarkSurface: isDarkSurface,
                    isButton: isButton,
                    isBrightAccentButton: isBrightAccentButton,
                    ledAccentColor: ledAccentColor
                )
            )
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

/// Non-interactive pixel snowbank overlay resting along the top edge of a card.
struct WinterPixelSnowCapOverlay: View {
    @Environment(\.colorScheme) private var colorScheme
    let seed: Int
    let cornerRadius: CGFloat
    let ledAccentColor: Color?

    var body: some View {
        let topPad = WinterFrostConstants.cardTopClearance
        let isDark = colorScheme == .dark

        Canvas { context, size in
            let cardSize = CGSize(width: size.width, height: max(size.height - topPad, 0))
            WinterPixelSnowRenderer.draw(
                in: &context,
                spec: SnowDrawSpec(
                    cardSize: cardSize,
                    topPadding: topPad,
                    cornerRadius: cornerRadius,
                    seed: seed,
                    isDark: isDark,
                    ledAccentColor: ledAccentColor
                )
            )
        }
        .padding(.top, -topPad)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

private struct WinterHolidayButtonFrostModifier: ViewModifier {
    @Environment(\.activeHolidayTheme) private var activeHolidayTheme
    let seed: Int
    let cornerRadius: CGFloat
    let isFilledPrimary: Bool

    func body(content: Content) -> some View {
        content
            .overlay {
                if activeHolidayTheme == .winterHolidays {
                    WinterPixelFrostOverlay(
                        seed: seed,
                        cornerRadius: cornerRadius,
                        isButton: true,
                        isFilledPrimary: isFilledPrimary,
                        ledAccentColor: nil
                    )
                }
            }
    }
}

extension View {
    /// Adds subtle Bayer-dithered pixel frost inside a button when the Winter Holidays theme is active.
    func winterHolidayButtonDecoration(
        seed: Int = 1,
        cornerRadius: CGFloat = 20,
        isFilledPrimary: Bool = false
    ) -> some View {
        modifier(
            WinterHolidayButtonFrostModifier(
                seed: seed,
                cornerRadius: cornerRadius,
                isFilledPrimary: isFilledPrimary
            )
        )
    }
}
