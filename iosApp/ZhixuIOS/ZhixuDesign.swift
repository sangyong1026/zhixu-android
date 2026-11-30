import SwiftUI
import UIKit

extension Color {
    init(hex: UInt32, alpha: Double = 1.0) {
        let r = Double((hex >> 16) & 0xFF) / 255.0
        let g = Double((hex >> 8) & 0xFF) / 255.0
        let b = Double(hex & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: alpha)
    }

    static func zhixuDynamic(light: UInt32, dark: UInt32, lightAlpha: CGFloat = 1, darkAlpha: CGFloat = 1) -> Color {
        Color(uiColor: UIColor { trait in
            let hex = trait.userInterfaceStyle == .dark ? dark : light
            let alpha = trait.userInterfaceStyle == .dark ? darkAlpha : lightAlpha
            let r = CGFloat((hex >> 16) & 0xFF) / 255.0
            let g = CGFloat((hex >> 8) & 0xFF) / 255.0
            let b = CGFloat(hex & 0xFF) / 255.0
            return UIColor(red: r, green: g, blue: b, alpha: alpha)
        })
    }

    static let zhixuPaperBg = zhixuDynamic(light: 0xFAF8F4, dark: 0x141312)
    static let zhixuPanelBg = zhixuDynamic(light: 0xF2EFE9, dark: 0x23201D)
    static let zhixuSheetWhite = zhixuDynamic(light: 0xFFFFFF, dark: 0x1E1C1A)
    static let zhixuInkPrimary = zhixuDynamic(light: 0x1C1917, dark: 0xEDE9E2)
    static let zhixuInkMuted = zhixuDynamic(light: 0x78716C, dark: 0xA8A198)
    static let zhixuInkSubtle = zhixuDynamic(light: 0xA8A29E, dark: 0x736D66)
    static let zhixuHairline = zhixuDynamic(light: 0x1C1917, dark: 0xF5EFE6, lightAlpha: 0.08, darkAlpha: 0.12)
    static let zhixuCinnabar = zhixuDynamic(light: 0xA63222, dark: 0xD95341)
    static let zhixuRedWash = zhixuDynamic(light: 0xF9ECE9, dark: 0x2F1D1B)
    static let zhixuRedWashBorder = zhixuDynamic(light: 0xE9C7C0, dark: 0x63322B)
    static let zhixuLiveGreen = zhixuDynamic(light: 0x2E6F4E, dark: 0x4CAF7D)
    static let zhixuLiveGreenWash = zhixuDynamic(light: 0xEAF3EE, dark: 0x172920)
    static let zhixuPausedAmber = zhixuDynamic(light: 0x8D4A10, dark: 0xE09F52)
    static let zhixuPausedAmberWash = zhixuDynamic(light: 0xFBF1E6, dark: 0x2B2116)
}

extension Font {
    static func zhixuSerif(_ size: CGFloat, weight: Font.Weight = .bold) -> Font {
        Font.custom("StudySerif", size: size).weight(weight)
    }
}

extension View {
    @ViewBuilder
    func zhixuLiquidGlass<S: Shape>(
        in shape: S,
        interactive: Bool = false,
        tint: Color? = nil
    ) -> some View {
        if #available(iOS 26.0, *) {
            let base: Glass = {
                var g = Glass.regular
                if let tint {
                    g = g.tint(tint)
                }
                if interactive {
                    g = g.interactive()
                }
                return g
            }()
            self.glassEffect(base, in: shape)
        } else {
            self
                .background(.ultraThinMaterial, in: shape)
                .overlay(shape.stroke(Color.zhixuHairline, lineWidth: 0.7))
        }
    }

    @ViewBuilder
    func zhixuMinimizeTabBarOnScroll() -> some View {
        if #available(iOS 26.0, *) {
            self.tabBarMinimizeBehavior(.onScrollDown)
        } else {
            self
        }
    }
}

struct ZhixuEditorialCard<Content: View>: View {
    var highlightBorder: Bool = false
    @ViewBuilder let content: () -> Content

    var body: some View {
        content()
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color.zhixuSheetWhite, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .stroke(highlightBorder ? Color.zhixuRedWashBorder : Color.zhixuHairline, lineWidth: highlightBorder ? 1.0 : 0.7)
            )
            .shadow(color: Color.black.opacity(0.04), radius: 6, x: 0, y: 2)
    }
}

struct ZhixuPillBadge: View {
    let label: String
    var background: Color = .zhixuPanelBg
    var foreground: Color = .zhixuInkMuted
    var dotColor: Color? = nil

    var body: some View {
        HStack(spacing: 5) {
            if let dotColor {
                Circle()
                    .fill(dotColor)
                    .frame(width: 6, height: 6)
            }
            Text(label)
                .font(.system(size: 11.5, weight: .semibold))
                .lineLimit(1)
        }
        .foregroundStyle(foreground)
        .padding(.horizontal, 9)
        .padding(.vertical, 4)
        .background(background, in: Capsule())
    }
}

struct ZhixuSectionLabel: View {
    let title: String

    var body: some View {
        Text(title)
            .font(.system(size: 12.5, weight: .semibold))
            .foregroundStyle(Color.zhixuInkMuted)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 4)
    }
}

struct ZhixuBrandBadge: View {
    var size: CGFloat = 34

    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: size * 0.24, style: .continuous)
                .fill(Color.zhixuSheetWhite)
                .overlay(
                    RoundedRectangle(cornerRadius: size * 0.24, style: .continuous)
                        .stroke(Color.zhixuHairline, lineWidth: 0.8)
                )
            HStack(spacing: -2) {
                Text("Z")
                    .font(.zhixuSerif(size * 0.52, weight: .bold))
                    .foregroundStyle(Color.zhixuInkPrimary)
                Text("X")
                    .font(.zhixuSerif(size * 0.52, weight: .bold))
                    .foregroundStyle(Color.zhixuCinnabar)
            }
        }
        .frame(width: size, height: size)
        .shadow(color: Color.black.opacity(0.06), radius: 4, x: 0, y: 1)
    }
}
