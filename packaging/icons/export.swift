// Run from the repository root on macOS: swift packaging/icons/export.swift
import AppKit

let root = URL(fileURLWithPath: FileManager.default.currentDirectoryPath)
let android = root.appendingPathComponent("app/src/main/res")
let desktop = root.appendingPathComponent("desktopApp/src/main/resources")
let temp = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".iconset")
try FileManager.default.createDirectory(at: temp, withIntermediateDirectories: true)
defer { try? FileManager.default.removeItem(at: temp) }
let logo = NSImage(contentsOf: android.appendingPathComponent("drawable-nodpi/bot_logo.png"))!
let background = 0x252832

func artwork(_ pixels: Int, _ rgb: Int = background, inset: CGFloat = 0.02, round: Bool = false) -> Data {
    let canvas = NSBitmapImageRep(bitmapDataPlanes: nil, pixelsWide: pixels, pixelsHigh: pixels,
                                  bitsPerSample: 8, samplesPerPixel: 4, hasAlpha: true, isPlanar: false,
                                  colorSpaceName: .deviceRGB, bytesPerRow: 0, bitsPerPixel: 32)!
    let ctx = NSGraphicsContext(bitmapImageRep: canvas)!
    NSGraphicsContext.saveGraphicsState()
    NSGraphicsContext.current = ctx
    let side = CGFloat(pixels)
    let frame = CGRect(x: 0, y: 0, width: side, height: side).insetBy(dx: inset * side, dy: inset * side)
    let radius = frame.width * (round ? 0.5 : 0.225)
    NSColor(srgbRed: CGFloat(rgb >> 16)/255, green: CGFloat((rgb >> 8) & 255)/255,
            blue: CGFloat(rgb & 255)/255, alpha: 1).setFill()
    NSBezierPath(roundedRect: frame, xRadius: radius, yRadius: radius).fill()
    let w = frame.width * (pixels <= 32 ? 0.80 : 0.72)
    let h = w * logo.size.height / logo.size.width
    ctx.imageInterpolation = .high
    logo.draw(in: CGRect(x: (side-w)/2, y: (side-h)/2, width: w, height: h), from: .zero, operation: .sourceOver, fraction: 1)
    NSGraphicsContext.restoreGraphicsState()
    return canvas.representation(using: .png, properties: [:])!
}

try artwork(256).write(to: desktop.appendingPathComponent("app_icon.png"))
for size in [16,32,128,256,512] {
    for scale in [1,2] {
        let name = "icon_\(size)x\(size)" + (scale == 2 ? "@2x" : "") + ".png"
        try artwork(size * scale, inset: 0.09).write(to: temp.appendingPathComponent(name))
    }
}
let iconutil = Process()
iconutil.executableURL = URL(fileURLWithPath: "/usr/bin/iconutil")
iconutil.arguments = ["-c", "icns", "-o", desktop.appendingPathComponent("AppIcon.icns").path, temp.path]
try iconutil.run()
iconutil.waitUntilExit()
precondition(iconutil.terminationStatus == 0)

// Each icon directory entry points at one complete PNG at its own resolution.
let sizes = [16, 20, 24, 32, 40, 48, 64, 128, 256]
var ico = Data([0,0,1,0,UInt8(sizes.count),0])
var payload = Data()
func uint32(_ value: Int) -> Data {
    withUnsafeBytes(of: UInt32(value).littleEndian) { Data($0) }
}
for size in sizes {
    let png = artwork(size)
    let dimension = UInt8(size % 256)
    ico.append(contentsOf: [dimension,dimension,0,0,1,0,32,0])
    ico.append(uint32(png.count))
    ico.append(uint32(6 + 16 * sizes.count + payload.count))
    payload.append(png)
}
ico.append(payload)
try ico.write(to: desktop.appendingPathComponent("app_icon.ico"))

let variants = ["default":background,"classic":0x4285F4,"monet":0x633B48,"neko":0x4F378B,"robot":0x253E6D,"newyear":0x0C0829]
for (variant, rgb) in variants {
    let preview = artwork(192, rgb)
    for type in ["preview_icon", "app_icon"] {
        try preview.write(to: android.appendingPathComponent("drawable/ic_\(type)_\(variant).png"))
    }
    for (density, size) in [("mdpi",48),("hdpi",72),("xhdpi",96),("xxhdpi",144),("xxxhdpi",192)] {
        for round in [false,true] {
            let png = artwork(size, rgb, round: round)
            let suffix = round ? "_round" : ""
            for key in variant == "default" ? ["", "_default"] : ["_" + variant] {
                let file = "mipmap-\(density)/ic_launcher\(key)\(suffix).png"
                try png.write(to: android.appendingPathComponent(file))
            }
        }
    }
}
