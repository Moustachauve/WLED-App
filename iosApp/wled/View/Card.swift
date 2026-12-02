import Shared
import SwiftUI

enum CardStyle {
    case `default`
    case device(color: Color)
    case warning
}

enum CardBorder {
    case none
    case tint(lineWidth: CGFloat = 1.5)
    case color(Color, lineWidth: CGFloat = 1.5)
}

struct Card<Content: View>: View {
    @Environment(\.activeHolidayTheme) private var activeHolidayTheme
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    @Environment(\.colorScheme) private var colorScheme
    let style: CardStyle
    let border: CardBorder
    let winterSeed: Int
    let winterLedColor: Color?
    @ViewBuilder let content: () -> Content

    init(
        style: CardStyle = .default,
        border: CardBorder = .none,
        winterSeed: Int = 1,
        winterLedColor: Color? = nil,
        @ViewBuilder content: @escaping () -> Content
    ) {
        self.style = style
        self.border = border
        self.winterSeed = winterSeed
        self.winterLedColor = winterLedColor
        self.content = content
    }

    private var isHolidayDeviceCard: Bool {
        guard activeHolidayTheme != nil, case .device = style else { return false }
        return true
    }

    private var isWinterHolidays: Bool {
        activeHolidayTheme == .winterHolidays
    }

    private var resolvedBorder: CardBorder {
        if case .none = border, case .warning = style {
            return .color(.red.opacity(0.5), lineWidth: 1.5)
        }
        return border
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            content()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding()
        .background(backgroundView)
        .clipShape(RoundedRectangle(cornerRadius: 12))
        .overlay {
            if !isWinterHolidays {
                nonWinterBorderOverlay
            }
        }
        .overlay {
            if isWinterHolidays {
                WinterPixelCardDecorationOverlay(
                    seed: winterSeed,
                    cornerRadius: 12,
                    border: resolvedBorder,
                    ledAccentColor: winterLedColor
                )
            }
        }
    }

    @ViewBuilder
    private var nonWinterBorderOverlay: some View {
        switch resolvedBorder {
        case .tint(let lineWidth):
            RoundedRectangle(cornerRadius: 12)
                .strokeBorder(.tint, lineWidth: lineWidth)
        case .color(let color, let lineWidth):
            RoundedRectangle(cornerRadius: 12)
                .strokeBorder(color, lineWidth: lineWidth)
        case .none:
            if isHolidayDeviceCard {
                RoundedRectangle(cornerRadius: 12)
                    .strokeBorder(
                        Color.primary.opacity(colorScheme == .dark ? 0.14 : 0.08),
                        lineWidth: 0.75
                    )
            }
        }
    }

    @ViewBuilder
    private var backgroundView: some View {
        switch style {
        case .default:
            Color(UIColor.secondarySystemBackground)
        case .device(let color):
            if activeHolidayTheme != nil {
                ZStack {
                    Rectangle().fill(.ultraThinMaterial)
                    Rectangle().fill(color.opacity(colorScheme == .dark ? 0.30 : 0.24))
                }
                .opacity(reduceTransparency ? 1.0 : 0.78)
            } else {
                ZStack {
                    Rectangle().fill(color)
                    Rectangle().fill(.thickMaterial)
                }
            }
        case .warning:
            ZStack {
                Color(UIColor.secondarySystemBackground)
                Color.red.opacity(0.1)
            }
        }
    }
}

struct Card_Previews: PreviewProvider {
    static var previews: some View {
        VStack {
            Card {
                Text("Default Card")
            }
            Card(style: .device(color: .blue)) {
                Text("Device Card")
            }
            Card(style: .warning) {
                Text("Warning Card")
            }
        }
        .padding()
        .previewLayout(.sizeThatFits)
    }
}
