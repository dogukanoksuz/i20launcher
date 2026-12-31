// Araç fotoğrafından (düz zeminli) uygulamanın saydam resmini yapar. Kullanım: fotograf giriş.jpg çıktı.png on|arka sonuk|far [ölçek] [far.jpg]
// Derleme: swiftc -O -o fotograf main.swift yol.swift (bu dosya main.swift adıyla)
// Ekran hep koyu olduğu için sönük resim, [far.jpg] verilirse onun ışık tonuna getirilir; aradaki tek fark farlar olur.
import CoreImage
import CoreImage.CIFilterBuiltins
import Foundation
import ImageIO
import Vision
let a = CommandLine.arguments, back = a[3] == "arka", lit = a[4] == "far", z = a.count > 5 ? Double(a[5])! : 1
let sp = CGColorSpace(name: CGColorSpace.sRGB)!, ci = CIImage(contentsOf: URL(fileURLWithPath: a[1]))!, W = Int(ci.extent.width), H = Int(ci.extent.height)
let vh = VNImageRequestHandler(ciImage: ci), rq = VNGenerateForegroundInstanceMaskRequest(); try! vh.perform([rq]); let ob = rq.results!.first!
let cut = CIImage(cvPixelBuffer: try! ob.generateMaskedImage(ofInstances: ob.allInstances, from: vh, croppedToInstancesExtent: false))
var px = [UInt8](repeating: 0, count: W * H * 4), full = px
CIContext().render(cut, toBitmap: &px, rowBytes: W * 4, bounds: CGRect(x: 0, y: 0, width: W, height: H), format: .RGBA8, colorSpace: sp)
CIContext().render(ci, toBitmap: &full, rowBytes: W * 4, bounds: CGRect(x: 0, y: 0, width: W, height: H), format: .RGBA8, colorSpace: sp)
func step(_ a: Double, _ b: Double, _ v: Double) -> Double { let t = min(max((v - a) / (b - a), 0), 1); return t * t * (3 - 2 * t) }
// Kenardaki yarı saydam noktalar zeminin grisini taşır: rengi içerideki en yakın sağlam noktadan alınır
var al = [Double](repeating: 0, count: W * H), col = full // kesik kenarı tırtıklı gelir: bulandırıp yeniden keskinleştir
for y in 3..<H - 3 { for x in 3..<W - 3 { var v = 0.0, n = 0.0; for dy in -3...3 { for dx in -3...3 { let g = exp(-Double(dx * dx + dy * dy) / 4.5); v += g * Double(px[((y + dy) * W + x + dx) * 4 + 3]); n += g } }; al[y * W + x] = step(0.42, 0.86, v / n / 255) } }
for y in 4..<H - 4 { for x in 4..<W - 4 { let i = y * W + x; if al[i] <= 0 || al[i] >= 1 && px[i * 4 + 3] > 250 { continue }; var s = [0.0, 0.0, 0.0], n = 0.0
  for dy in -4...4 { for dx in -4...4 { let j = i + dy * W + dx; if px[j * 4 + 3] > 252 { let w = 1 / Double(dx * dx + dy * dy + 1); n += w; for c in 0..<3 { s[c] += Double(full[j * 4 + c]) * w } } } }
  if n > 0 { for c in 0..<3 { col[i * 4 + c] = UInt8(s[c] / n) } } } }
// Ton eşleme: sönük fotoğrafın parlaklık dağılımı, farı yanık olanınkine uydurulur
var tone = [[UInt8]](repeating: (0...255).map { UInt8($0) }, count: 3)
if a.count > 6 { let o = CIImage(contentsOf: URL(fileURLWithPath: a[6]))!, w2 = Int(o.extent.width), h2 = Int(o.extent.height), h = VNImageRequestHandler(ciImage: o), q = VNGenerateForegroundInstanceMaskRequest(); try! h.perform([q]); let b = q.results!.first!
  let m = CIImage(cvPixelBuffer: try! b.generateMaskedImage(ofInstances: b.allInstances, from: h, croppedToInstancesExtent: false)); var p2 = [UInt8](repeating: 0, count: w2 * h2 * 4); CIContext().render(m, toBitmap: &p2, rowBytes: w2 * 4, bounds: CGRect(x: 0, y: 0, width: w2, height: h2), format: .RGBA8, colorSpace: sp)
  for c in 0..<3 { func cdf(_ p: [UInt8], _ n: Int) -> [Double] { var g = [Double](repeating: 0, count: 256), t = 0.0; for i in 0..<n where p[i * 4 + 3] > 250 { g[Int(p[i * 4 + c])] += 1; t += 1 }; var s = 0.0; return g.map { s += $0 / t; return s } }
    let A = cdf(px, W * H), B = cdf(p2, w2 * h2); var j = 0; for v in 0...255 { while j < 255 && B[j] < A[v] { j += 1 }; tone[c][v] = UInt8(j) } }
  for c in 0..<3 { let t = tone[c]; for v in 0...255 { let l = max(0, v - 6), r = min(255, v + 6); tone[c][v] = UInt8((l...r).reduce(0) { $0 + Int(t[$1]) } / (r - l + 1)) } } } // basamaklar yumuşar
for i in 0..<W * H { for c in 0..<3 { px[i * 4 + c] = UInt8(Double(tone[c][Int(col[i * 4 + c])]) * al[i] + 0.5) }; px[i * 4 + 3] = UInt8(al[i] * 255 + 0.5) }
let car = CGContext(data: &px, width: W, height: H, bitsPerComponent: 8, bytesPerRow: W * 4, space: sp, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!.makeImage()!
var x0 = W, x1 = 0, y0 = H, y1 = 0; for y in 0..<H { for x in 0..<W where al[y * W + x] > 0.6 { x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y) } }
print("araç:", x0, y0, x1, y1)
let w = 420.0 * z, h = (back ? 640 : 350) * z
let t = CGContext(data: nil, width: Int(w), height: Int(h), bitsPerComponent: 8, bytesPerRow: 0, space: sp, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!; t.interpolationQuality = .high
t.translateBy(x: 0, y: h); t.scaleBy(x: z, y: -z) // buradan sonra 420 genişliğinde, y aşağı
func gray(_ v: Double, _ a: Double) -> CGColor { CGColor(gray: v, alpha: a) }
func poly(_ p: [CGPoint], _ c: CGColor) { t.setFillColor(c); t.beginPath(); t.addLines(between: p); t.closePath(); t.fillPath() }
func soft(_ p: [CGPoint], _ blur: Double, _ v: Double) { t.saveGState(); t.setShadow(offset: CGSize(width: 3000 * z, height: 0), blur: blur * z, color: gray(0, v)); poly(p.map { CGPoint(x: $0.x - 3000, y: $0.y) }, gray(0, 1)); t.restoreGState() }
func glow(_ c: CGPoint, _ r: Double, _ rgb: (Double, Double, Double), _ s: [(Double, Double)]) { let g = CGGradient(colorSpace: sp, colorComponents: s.flatMap { [rgb.0, rgb.1, rgb.2, $0.1] }.map { CGFloat($0) }, locations: s.map { CGFloat($0.0) }, count: s.count)!; t.drawRadialGradient(g, startCenter: c, startRadius: 0, endCenter: c, endRadius: r, options: []) }
// Gece ve gündüz fotoğrafları üst üste binsin diye yerleşim plakaya ve sabit ölçülere göre
let pl: [(Double, Double)] = back ? (lit ? [(382, 710.5), (641.5, 710.5), (641.5, 763), (382, 763)] : [(397, 715.5), (626.5, 715.5), (626.5, 762.3), (397, 762.3)]) : [(823.7, 636.2), (966.7, 616.8), (966.7, 652.6), (823.9, 675.4)]
let k = back ? 54.5 / (pl[1].0 - pl[0].0) : 398 / 880, ox = back ? 210 - (pl[0].0 + pl[1].0) / 2 * k : 210 - 582 * k, oy = back ? 483 - pl[0].1 * k : 300 - 796 * k
func at(_ x: Double, _ y: Double) -> CGPoint { CGPoint(x: x * k + ox, y: y * k + oy) }
if back { // yol sahnesi, aracın altında
  var (rw, rh, road) = Road.render(z, lit); let img = CGContext(data: &road, width: rw, height: rh, bitsPerComponent: 8, bytesPerRow: rw * 4, space: sp, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!.makeImage()!
  t.saveGState(); t.translateBy(x: 0, y: 640); t.scaleBy(x: 1, y: -1); t.draw(img, in: CGRect(x: 0, y: 0, width: 420, height: 640)); t.restoreGState()
  let b = Double(y1), l = Double(x0), r = Double(x1), wd = r - l
  soft([at(l + wd * 0.02, b - 20), at(r - wd * 0.02, b - 20), at(r - wd * 0.03, b + 14), at(l + wd * 0.03, b + 14)], 16, 0.9); soft([at(l + wd * 0.05, b - 12), at(r - wd * 0.05, b - 12), at(r - wd * 0.06, b + 3), at(l + wd * 0.06, b + 3)], 4, 0.9)
} else { // tekerlerin bastığı yerler: ön 1152x864'lük karede
  soft([at(150, 655), at(420, 800), at(600, 806), at(1010, 742), at(1030, 700), at(800, 640), at(300, 600)], 26, 0.85); soft([at(168, 640), at(225, 652), at(440, 776), at(520, 798), at(590, 788), at(985, 728), at(960, 700), at(560, 700), at(240, 610)], 6, 0.95) }
if !back { t.setStrokeColor(gray(0.24, 1)); t.setLineCap(.round); t.setLineWidth(1.3); t.move(to: at(363, 296)); t.addLine(to: at(353, 261)); t.strokePath() } // ince anten kesikte kayboluyor
t.saveGState(); t.translateBy(x: ox, y: oy); t.scaleBy(x: k, y: k); t.translateBy(x: 0, y: Double(H)); t.scaleBy(x: 1, y: -1); t.draw(car, in: CGRect(x: 0, y: 0, width: W, height: H)); t.restoreGState()
if lit { if back { for x in [245.0, 780] { glow(at(x < 500 ? x - 45 : x + 50, 485), 32, (1, 0.12, 0.06), [(0, 0.34), (0.35, 0.13), (1, 0)]) } } else { glow(at(619, 565), 54, (1, 0.98, 0.93), [(0, 0.85), (0.10, 0.55), (0.3, 0.18), (1, 0)]); glow(at(1000, 540), 26, (1, 0.98, 0.93), [(0, 0.7), (0.15, 0.35), (0.4, 0.12), (1, 0)]); glow(at(161, 408), 20, (1, 0.12, 0.08), [(0, 0.5), (0.4, 0.18), (1, 0)]) } }
let out = CGImageDestinationCreateWithURL(URL(fileURLWithPath: a[2]) as CFURL, "public.png" as CFString, 1, nil)!; CGImageDestinationAddImage(out, t.makeImage()!, nil); CGImageDestinationFinalize(out)
print("plaka:", pl.map { let v = at($0.0, $0.1); return String(format: "%.5ff, %.5ff", v.x / 420, v.y / (h / z)) }.joined(separator: ", "))
if !back { for (x, y) in [(619.0, 565.0), (1000, 540)] { let v = at(x, y); print(String(format: "far: %.4ff, %.4ff", v.x / 420, v.y / 350)) } }
