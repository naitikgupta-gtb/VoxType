import AppKit
import SwiftUI

/// Voxtype brand palette: ember accent, roast ink, warm paper.
extension Color {
    /// Primary accent: buttons, links, selection.
    static let voxtype = Color(nsColor: NSColor(name: nil) { appearance in
        appearance.bestMatch(from: [.darkAqua, .aqua]) == .darkAqua
            ? NSColor(srgbRed: 0xFF / 255, green: 0xA4 / 255, blue: 0x5E / 255, alpha: 1)
            : NSColor(srgbRed: 0xD9 / 255, green: 0x48 / 255, blue: 0x0F / 255, alpha: 1)
    })
    /// Deep roast used for headings and strong UI.
    static let voxtypePlum = Color(red: 0x40 / 255, green: 0x27 / 255, blue: 0x18 / 255)
    /// Warm paper used for the waveform and soft fills.
    static let voxtypeCream = Color(red: 0xFA / 255, green: 0xF1 / 255, blue: 0xE3 / 255)
    /// Golden highlight.
    static let voxtypeAmber = Color(red: 0xE8 / 255, green: 0xA3 / 255, blue: 0x3D / 255)
    /// Warm blush tint for subtle backgrounds.
    static let voxtypeBlush = Color(red: 0xF7 / 255, green: 0xE2 / 255, blue: 0xC4 / 255)
}

extension LinearGradient {
    /// Waveform fill.
    /// Solid warm paper for the live waveform (kept as a gradient type for call sites).
    static let voxtypeWave = LinearGradient(
        colors: [Color(red: 0xFA / 255, green: 0xF1 / 255, blue: 0xE3 / 255), Color(red: 0xFA / 255, green: 0xF1 / 255, blue: 0xE3 / 255)],
        startPoint: .top,
        endPoint: .bottom
    )
}
