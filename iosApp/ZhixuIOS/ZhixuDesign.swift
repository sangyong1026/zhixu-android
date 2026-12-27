import SwiftUI
import UIKit
import ZhixuShared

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
    static let zhixuLiveGreenBorder = zhixuDynamic(light: 0xBDDAC9, dark: 0x2A5940)
    static let zhixuPausedAmber = zhixuDynamic(light: 0x8D4A10, dark: 0xE09F52)
    static let zhixuPausedAmberWash = zhixuDynamic(light: 0xFBF1E6, dark: 0x2B2116)
    static let zhixuPausedAmberBorder = zhixuDynamic(light: 0xE7C9A4, dark: 0x5C4324)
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

    @ViewBuilder
    func zhixuOnScrollOffsetY(_ onChange: @escaping (CGFloat) -> Void) -> some View {
        if #available(iOS 18.0, *) {
            self.onScrollGeometryChange(for: CGFloat.self) { geo in
                geo.contentOffset.y + geo.contentInsets.top
            } action: { _, newValue in
                onChange(newValue)
            }
        } else {
            self
        }
    }
}

struct ZhixuEditorialCard<Content: View>: View {
    var highlightBorder: Bool = false
    var borderColor: Color? = nil
    @ViewBuilder let content: () -> Content

    var body: some View {
        let resolvedBorder = borderColor ?? (highlightBorder ? Color.zhixuRedWashBorder : Color.zhixuHairline)
        let resolvedWidth: CGFloat = (borderColor != nil || highlightBorder) ? 1.0 : 0.7
        content()
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color.zhixuSheetWhite, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .stroke(resolvedBorder, lineWidth: resolvedWidth)
            )
            .shadow(color: Color.black.opacity(0.04), radius: 6, x: 0, y: 2)
    }
}

struct ZhixuPillBadge: View {
    let label: String
    var background: Color = .zhixuPanelBg
    var foreground: Color = .zhixuInkMuted
    var dotColor: Color? = nil
    var pulseDot: Bool = false

    var body: some View {
        HStack(spacing: 5) {
            if let dotColor {
                if pulseDot {
                    ZhixuLivePulseDot(color: dotColor, size: 6)
                } else {
                    Circle()
                        .fill(dotColor)
                        .frame(width: 6, height: 6)
                }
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

enum ZhixuHaptics {
    static func selection() {
        UISelectionFeedbackGenerator().selectionChanged()
    }
    static func light() {
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
    }
    static func medium() {
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
    }
    static func success() {
        UINotificationFeedbackGenerator().notificationOccurred(.success)
    }
}

struct ZhixuLivePulseDot: View {
    let color: Color
    var size: CGFloat = 7
    @State private var dimmed = false

    var body: some View {
        Circle()
            .fill(color)
            .frame(width: size, height: size)
            .opacity(dimmed ? 0.35 : 1.0)
            .onAppear {
                withAnimation(.easeInOut(duration: 1.0).repeatForever(autoreverses: true)) {
                    dimmed = true
                }
            }
    }
}

struct ZhixuReadingProgressBar: View {
    let progress: Double
    var height: CGFloat = 3
    var trackColor: Color = .zhixuPanelBg
    var fillColor: Color = .zhixuCinnabar

    var body: some View {
        let clamped = min(max(progress, 0), 1)
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule()
                    .fill(trackColor)
                if clamped > 0 {
                    Capsule()
                        .fill(fillColor)
                        .frame(width: max(geo.size.width * clamped, height))
                        .animation(.easeOut(duration: 0.25), value: clamped)
                }
            }
        }
        .frame(height: height)
    }
}

struct ZhixuCardButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.985 : 1.0)
            .animation(.spring(response: 0.24, dampingFraction: 0.8), value: configuration.isPressed)
    }
}

struct ZhixuInlineSearchBar: View {
    @Binding var text: String
    let placeholder: String
    var isFocused: FocusState<Bool>.Binding
    var onCancel: (() -> Void)? = nil

    var body: some View {
        HStack(spacing: 8) {
            HStack(spacing: 8) {
                Image(systemName: "magnifyingglass")
                    .font(.system(size: 14, weight: .medium))
                    .foregroundStyle(Color.zhixuInkMuted)
                TextField(placeholder, text: $text)
                    .font(.system(size: 14.5))
                    .foregroundStyle(Color.zhixuInkPrimary)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .submitLabel(.search)
                    .focused(isFocused)
                if !text.isEmpty {
                    Button {
                        text = ""
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .font(.system(size: 15))
                            .foregroundStyle(Color.zhixuInkSubtle)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("清除搜索")
                }
            }
            .padding(.horizontal, 12)
            .frame(height: 38)
            .background(Color.zhixuSheetWhite, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .stroke(Color.zhixuHairline, lineWidth: 0.7)
            )
            .shadow(color: Color.black.opacity(0.03), radius: 3, x: 0, y: 1)

            if isFocused.wrappedValue || onCancel != nil {
                Button("取消") {
                    text = ""
                    isFocused.wrappedValue = false
                    onCancel?()
                }
                .font(.system(size: 14, weight: .medium))
                .foregroundStyle(Color.zhixuCinnabar)
                .buttonStyle(.plain)
                .transition(.move(edge: .trailing).combined(with: .opacity))
            }
        }
        .animation(.easeInOut(duration: 0.18), value: isFocused.wrappedValue)
    }
}

private struct ZhixuSkeletonRect: View {
    let width: CGFloat?
    let height: CGFloat
    var cornerRadius: CGFloat = 8
    let pulse: Bool

    var body: some View {
        RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
            .fill(Color.zhixuPanelBg)
            .frame(maxWidth: width == nil ? .infinity : width, minHeight: height, maxHeight: height)
            .opacity(pulse ? 0.55 : 0.95)
    }
}

struct ZhixuHomeSkeletonView: View {
    @State private var pulse = false

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            ZhixuEditorialCard {
                VStack(alignment: .leading, spacing: 12) {
                    ZhixuSkeletonRect(width: 96, height: 14, cornerRadius: 7, pulse: pulse)
                    HStack(spacing: 12) {
                        ZhixuSkeletonRect(width: 62, height: 88, cornerRadius: 10, pulse: pulse)
                        VStack(alignment: .leading, spacing: 8) {
                            ZhixuSkeletonRect(width: nil, height: 16, pulse: pulse)
                            ZhixuSkeletonRect(width: 150, height: 14, pulse: pulse)
                            ZhixuSkeletonRect(width: 90, height: 18, cornerRadius: 6, pulse: pulse)
                        }
                    }
                }
            }
            ZhixuEditorialCard {
                VStack(alignment: .leading, spacing: 12) {
                    ForEach(0..<3, id: \.self) { _ in
                        VStack(alignment: .leading, spacing: 6) {
                            ZhixuSkeletonRect(width: nil, height: 14, pulse: pulse)
                            ZhixuSkeletonRect(width: 140, height: 11, pulse: pulse)
                        }
                    }
                }
            }
        }
        .onAppear {
            withAnimation(.easeInOut(duration: 0.9).repeatForever(autoreverses: true)) {
                pulse = true
            }
        }
    }
}

struct ZhixuLibrarySkeletonView: View {
    @State private var pulse = false

    var body: some View {
        VStack(spacing: 12) {
            ForEach(0..<5, id: \.self) { _ in
                ZhixuEditorialCard {
                    HStack(spacing: 12) {
                        ZhixuSkeletonRect(width: 44, height: 62, cornerRadius: 8, pulse: pulse)
                        VStack(alignment: .leading, spacing: 7) {
                            ZhixuSkeletonRect(width: nil, height: 15, pulse: pulse)
                            ZhixuSkeletonRect(width: 130, height: 12, pulse: pulse)
                            ZhixuSkeletonRect(width: nil, height: 3, cornerRadius: 2, pulse: pulse)
                        }
                    }
                }
                .padding(.horizontal, 16)
            }
        }
        .onAppear {
            withAnimation(.easeInOut(duration: 0.9).repeatForever(autoreverses: true)) {
                pulse = true
            }
        }
    }
}

struct ZhixuPresentationsSkeletonView: View {
    @State private var pulse = false

    var body: some View {
        VStack(spacing: 14) {
            ForEach(0..<3, id: \.self) { _ in
                ZhixuEditorialCard {
                    VStack(alignment: .leading, spacing: 10) {
                        RoundedRectangle(cornerRadius: 14, style: .continuous)
                            .fill(Color.zhixuPanelBg)
                            .aspectRatio(16.0 / 9.0, contentMode: .fit)
                            .opacity(pulse ? 0.55 : 0.95)
                        ZhixuSkeletonRect(width: nil, height: 16, pulse: pulse)
                        ZhixuSkeletonRect(width: 120, height: 12, pulse: pulse)
                    }
                }
            }
        }
        .onAppear {
            withAnimation(.easeInOut(duration: 0.9).repeatForever(autoreverses: true)) {
                pulse = true
            }
        }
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

/// Authentic official Zhixu vector brand mark ported 1:1 from reader-logo.svg / ic_launcher_zhixu.xml.
struct ZhixuBrandBadge: View {
    var width: CGFloat = 30
    @Environment(\.colorScheme) private var colorScheme

    private var height: CGFloat { width * (704.0 / 1092.0) }

    var body: some View {
        Canvas { ctx, size in
            let sx = size.width / 1092.0
            let sy = size.height / 704.0
            ctx.scaleBy(x: sx, y: sy)
            ctx.translateBy(x: -88.0, y: -272.0)

            let inkColor = colorScheme == .dark ? Color(hex: 0xFFFDF8) : Color(hex: 0x181818)
            let redColor = Color(hex: 0xD93845)

            // Upper ink glyph (even-odd)
            var p1 = Path()
            p1.move(to: CGPoint(x: 207, y: 282))
            p1.addLine(to: CGPoint(x: 665, y: 282))
            p1.addQuadCurve(to: CGPoint(x: 688, y: 294), control: CGPoint(x: 678, y: 282))
            p1.addLine(to: CGPoint(x: 811, y: 419))
            p1.addQuadCurve(to: CGPoint(x: 810, y: 470), control: CGPoint(x: 837, y: 445))
            p1.addLine(to: CGPoint(x: 716, y: 561))
            p1.addLine(to: CGPoint(x: 659, y: 506))
            p1.addQuadCurve(to: CGPoint(x: 632, y: 494), control: CGPoint(x: 648, y: 494))
            p1.addLine(to: CGPoint(x: 206, y: 494))
            p1.addCurve(to: CGPoint(x: 98, y: 393), control1: CGPoint(x: 146, y: 494), control2: CGPoint(x: 98, y: 450))
            p1.addCurve(to: CGPoint(x: 207, y: 282), control1: CGPoint(x: 98, y: 336), control2: CGPoint(x: 146, y: 282))
            p1.closeSubpath()
            // Inner triangle cutout 1
            p1.move(to: CGPoint(x: 671, y: 302))
            p1.addLine(to: CGPoint(x: 671, y: 419))
            p1.addQuadCurve(to: CGPoint(x: 679, y: 427), control: CGPoint(x: 671, y: 427))
            p1.addLine(to: CGPoint(x: 795, y: 427))
            p1.closeSubpath()
            ctx.fill(p1, with: .color(inkColor), style: FillStyle(eoFill: true))

            // Lower ink glyph (even-odd)
            var p2 = Path()
            p2.move(to: CGPoint(x: 410, y: 516))
            p2.addLine(to: CGPoint(x: 550, y: 516))
            p2.addQuadCurve(to: CGPoint(x: 572, y: 526), control: CGPoint(x: 562, y: 516))
            p2.addLine(to: CGPoint(x: 616, y: 570))
            p2.addLine(to: CGPoint(x: 374, y: 773))
            p2.addLine(to: CGPoint(x: 730, y: 773))
            p2.addQuadCurve(to: CGPoint(x: 754, y: 784), control: CGPoint(x: 743, y: 773))
            p2.addLine(to: CGPoint(x: 854, y: 889))
            p2.addCurve(to: CGPoint(x: 811, y: 966), control1: CGPoint(x: 885, y: 921), control2: CGPoint(x: 855, y: 966))
            p2.addLine(to: CGPoint(x: 177, y: 966))
            p2.addCurve(to: CGPoint(x: 121, y: 911), control1: CGPoint(x: 144, y: 966), control2: CGPoint(x: 121, y: 944))
            p2.addLine(to: CGPoint(x: 121, y: 783))
            p2.addQuadCurve(to: CGPoint(x: 142, y: 739), control: CGPoint(x: 121, y: 757))
            p2.closeSubpath()
            // Inner triangle cutout 2
            p2.move(to: CGPoint(x: 738, y: 793))
            p2.addLine(to: CGPoint(x: 738, y: 902))
            p2.addQuadCurve(to: CGPoint(x: 746, y: 910), control: CGPoint(x: 738, y: 910))
            p2.addLine(to: CGPoint(x: 851, y: 910))
            p2.closeSubpath()
            ctx.fill(p2, with: .color(inkColor), style: FillStyle(eoFill: true))

            // Cinnabar red strokes (3 pieces)
            var r1 = Path()
            r1.move(to: CGPoint(x: 827, y: 527))
            r1.addLine(to: CGPoint(x: 966, y: 399))
            r1.addQuadCurve(to: CGPoint(x: 990, y: 390), control: CGPoint(x: 976, y: 390))
            r1.addLine(to: CGPoint(x: 1143, y: 390))
            r1.addCurve(to: CGPoint(x: 1159, y: 435), control1: CGPoint(x: 1168, y: 390), control2: CGPoint(x: 1179, y: 417))
            r1.addLine(to: CGPoint(x: 940, y: 632))
            r1.closeSubpath()
            ctx.fill(r1, with: .color(redColor))

            var r2 = Path()
            r2.move(to: CGPoint(x: 706, y: 604))
            r2.addLine(to: CGPoint(x: 794, y: 523))
            r2.addLine(to: CGPoint(x: 1137, y: 840))
            r2.addCurve(to: CGPoint(x: 1127, y: 884), control1: CGPoint(x: 1155, y: 856), control2: CGPoint(x: 1148, y: 884))
            r2.addLine(to: CGPoint(x: 997, y: 884))
            r2.addQuadCurve(to: CGPoint(x: 975, y: 874), control: CGPoint(x: 985, y: 884))
            r2.closeSubpath()
            ctx.fill(r2, with: .color(redColor))

            var r3 = Path()
            r3.move(to: CGPoint(x: 537, y: 752))
            r3.addLine(to: CGPoint(x: 691, y: 617))
            r3.addLine(to: CGPoint(x: 783, y: 710))
            r3.addLine(to: CGPoint(x: 744, y: 745))
            r3.addQuadCurve(to: CGPoint(x: 727, y: 752), control: CGPoint(x: 737, y: 752))
            r3.closeSubpath()
            ctx.fill(r3, with: .color(redColor))
        }
        .frame(width: width, height: height)
        .accessibilityLabel("知序标志")
    }
}

// MARK: - Authenticated Image Cache & Loader (Ktor Cookie-backed)

private final class ZhixuMemoryImageCache {
    static let shared = ZhixuMemoryImageCache()
    private let cache = NSCache<NSString, UIImage>()

    private init() {
        cache.countLimit = 120
        cache.totalCostLimit = 64 * 1024 * 1024
    }

    func image(for key: String) -> UIImage? {
        cache.object(forKey: key as NSString)
    }

    func set(_ image: UIImage, for key: String) {
        let cost = image.cgImage.map { $0.bytesPerRow * $0.height } ?? 0
        cache.setObject(image, forKey: key as NSString, cost: cost)
    }
}

struct ZhixuAuthImage<Placeholder: View>: View {
    let bridge: ZhixuIosBridge
    let url: String
    @ViewBuilder let placeholder: () -> Placeholder

    @State private var loadedImage: UIImage? = nil
    @State private var loadedKey: String = ""

    var body: some View {
        Color.clear
            .overlay {
                if let img = loadedImage ?? ZhixuMemoryImageCache.shared.image(for: url) {
                    Image(uiImage: img)
                        .resizable()
                        .scaledToFill()
                } else {
                    placeholder()
                }
            }
            .clipped()
            .onAppear { loadIfNeeded() }
            .onChange(of: url) { _, _ in
                loadedImage = nil
                loadedKey = ""
                loadIfNeeded()
            }
    }

    private func loadIfNeeded() {
        let trimmed = url.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, loadedKey != trimmed else { return }
        if let cached = ZhixuMemoryImageCache.shared.image(for: trimmed) {
            loadedImage = cached
            loadedKey = trimmed
            return
        }
        loadedKey = trimmed
        bridge.loadAuthImagePathAsync(
            rawUrl: trimmed,
            onSuccess: { path in
                DispatchQueue.global(qos: .userInitiated).async {
                    guard let rawImg = UIImage(contentsOfFile: path) else { return }
                    let decoded = rawImg.preparingForDisplay() ?? rawImg
                    ZhixuMemoryImageCache.shared.set(decoded, for: trimmed)
                    DispatchQueue.main.async {
                        if self.loadedKey == trimmed {
                            self.loadedImage = decoded
                        }
                    }
                }
            },
            onError: {}
        )
    }
}

struct ZhixuPaperThumbnail: View {
    let bridge: ZhixuIosBridge
    let thumbnailUrl: String
    let pages: Int32
    var width: CGFloat = 62

    var body: some View {
        let height = width * (136.0 / 96.0)
        ZStack {
            Color.white
            Text("\(pages)P")
                .font(.system(size: 11, weight: .bold))
                .foregroundStyle(Color.zhixuInkSubtle)
            if !thumbnailUrl.isEmpty {
                ZhixuAuthImage(bridge: bridge, url: thumbnailUrl) {
                    Color.clear
                }
            }
        }
        .frame(width: width, height: height)
        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 10, style: .continuous)
                .stroke(Color.zhixuHairline, lineWidth: 0.7)
        )
        .shadow(color: Color.black.opacity(0.06), radius: 3, x: 0, y: 1.5)
    }
}
