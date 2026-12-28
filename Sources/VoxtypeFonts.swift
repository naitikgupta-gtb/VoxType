import AppKit
import CoreText
import SwiftUI

/// Voxtype's two typefaces, bundled under Resources/Fonts (SIL OFL 1.1):
/// Fraunces for headings, Nunito for everything else.
enum VoxtypeFonts {
    static func register() {
        guard let dir = Bundle.main.resourceURL?.appendingPathComponent("Fonts", isDirectory: true),
              let files = try? FileManager.default.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil) else {
            return
        }
        for url in files where url.pathExtension.lowercased() == "ttf" {
            CTFontManagerRegisterFontsForURL(url as CFURL, .process, nil)
        }
    }

    fileprivate static func available(_ postScriptName: String) -> Bool {
        NSFont(name: postScriptName, size: 12) != nil
    }
}

extension Font {
    /// Nunito at the given size and weight, falling back to the system font.
    static func voxtypeSans(_ size: CGFloat, _ weight: Font.Weight = .regular) -> Font {
        let name: String
        switch weight {
        case .medium: name = "Nunito-Medium"
        case .semibold: name = "Nunito-SemiBold"
        case .bold, .heavy, .black: name = "Nunito-Bold"
        case .light, .thin, .ultraLight: name = "Nunito-Light"
        default: name = "Nunito-Regular"
        }
        return VoxtypeFonts.available(name) ? .custom(name, size: size) : .system(size: size, weight: weight)
    }

    /// Fraunces at the given size, optionally italic, falling back to the system serif.
    static func voxtypeSerif(_ size: CGFloat, italic: Bool = false, weight: Font.Weight = .regular) -> Font {
        let base = "Fraunces-"
        let style: String
        switch (weight, italic) {
        case (.medium, false): style = "Medium"
        case (.medium, true): style = "MediumItalic"
        case (.semibold, false), (.bold, false): style = "SemiBold"
        case (.semibold, true), (.bold, true): style = "SemiBoldItalic"
        case (_, true): style = "Italic"
        default: style = "Regular"
        }
        let name = base + style
        if VoxtypeFonts.available(name) { return .custom(name, size: size) }
        let fallback = Font.system(size: size, weight: weight, design: .serif)
        return italic ? fallback.italic() : fallback
    }
}
