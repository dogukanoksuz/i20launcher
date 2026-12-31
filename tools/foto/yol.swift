// Sürüş görünümünün yolu: asfalt, şeritler, bariyerler, sis ve far hüzmesi. Her nokta için kameradan yere (ya da bariyere) ışın atılır.
// Ölçüler metre; kamera aracın arkasında. 420x640'lık panel içindir, z büyütme oranıdır. fotograf.swift ile birlikte derlenir.
import Foundation
struct Road {
  static let horizon = 212.0, tyre = 522.0, scale = 97.0 // ufuk, arka tekerin bastığı satır, oradaki piksel/metre
  static let H = (tyre - horizon) / scale, F = 600.0, near = F / scale // kamera yüksekliği, odak, aracın arkasına uzaklık
  static func smooth(_ a: Double, _ b: Double, _ v: Double) -> Double { let t = min(max((v - a) / (b - a), 0), 1); return t * t * (3 - 2 * t) }
  static func hash(_ x: Int, _ y: Int) -> Double { var n = UInt64(bitPattern: Int64(x &* 374761393 &+ y &* 668265263)); n = (n ^ (n >> 13)) &* 1274126177; return Double((n ^ (n >> 16)) & 0xffff) / 65535 }
  static func noise(_ x: Double, _ y: Double) -> Double { let i = Int(floor(x)), j = Int(floor(y)), u = smooth(0, 1, x - floor(x)), v = smooth(0, 1, y - floor(y))
    return (hash(i, j) * (1 - u) + hash(i + 1, j) * u) * (1 - v) + (hash(i, j + 1) * (1 - u) + hash(i + 1, j + 1) * u) * v }
  /// Kısa farın yerdeki (ya da [h] yüksekliğindeki) aydınlığı
  static func beam(_ X: Double, _ Z: Double, _ h: Double) -> Double {
    var s = 0.0
    for lx in [-0.62, 0.62] { let dz = Z - near - 3.4; if dz <= 0.05 { continue }
      let a = atan2(X - lx * 0.9, dz), core = exp(-pow(a / 0.19, 2)), wide = exp(-pow(a / 0.42, 2)) * 0.42
      let reach = smooth(-0.6, 3.2, dz) * (dz < 7 ? 1 : exp(-(dz - 7) / 23)) * 0.9, cut = exp(-pow(max(0, h - 0.35) / 0.55, 2))
      s += (core + wide) * reach * cut }
    return s }
  static func shade(_ x: Double, _ y: Double, _ lit: Bool) -> (Double, Double, Double) {
    // gökyüzü: üstte sayfa rengi, ufka doğru hafif mavimsi sis
    let page = (18.0, 19.0, 22.0), mist = lit ? (47.0, 54.0, 64.0) : (44.0, 50.0, 59.0)
    let up = smooth(0, horizon, y); let k = pow(up, 2.2) * (1 - 0.35 * pow(abs(x - 210) / 210, 2))
    var c = (page.0 + (mist.0 - page.0) * k, page.1 + (mist.1 - page.1) * k, page.2 + (mist.2 - page.2) * k)
    let dx = x - 210, dy = y - horizon
    var Z = dy > 0.2 ? F * H / dy : 1e9, X = dx * Z / F, wall = false, hgt = 0.0
    let edge = 5.0, tall = 0.82
    if abs(dx) > 0.5 { let zw = F * edge / abs(dx), hh = H - dy * zw / F; if zw < Z, hh > 0, hh < tall { wall = true; Z = zw; X = dx > 0 ? edge : -edge; hgt = hh } }
    if Z < 400 {
      var g = (0.0, 0.0, 0.0), paint = 0.0
      if wall { let rail = smooth(0.30, 0.36, hgt) * (1 - smooth(0.70, 0.78, hgt)), rib = 0.5 + 0.5 * cos((hgt - 0.36) / 0.34 * 4 * Double.pi), post = Z.truncatingRemainder(dividingBy: 4) < 0.16 ? 1.0 : 0.0
        let v = 25 + rail * (30 + 17 * rib) + (1 - rail) * post * 14; g = (v, v * 1.03, v * 1.09); paint = rail * 0.6 }
      else {
        let fade = 1 / (1 + Z / 14), n = (noise(X * 34, Z * 15) - 0.5) * 6 * fade + (noise(X * 0.7, Z * 0.16) - 0.5) * 3.5
        let track = [-0.78, 0.78].reduce(0.0) { $0 + exp(-pow((X - $1) / 0.24, 2)) } * 3.0 // teker izleri
        var v = 32 + n - track; if abs(X) > 4.45 { v -= 5 }
        g = (v, v * 1.02, v * 1.07)
        let w = 0.065, soft = 0.01 + Z / F * 0.6; func line(_ at: Double) -> Double { 1 - smooth(w - soft * 0.5, w + soft, abs(abs(X) - at)) }
        let m = (Z + 1.9).truncatingRemainder(dividingBy: 7.5)
        if m < 3.4 { paint = line(1.42) * min(1, 2.2 * w / (w + soft)) * 0.92 }; paint = max(paint, line(4.3) * 0.5)
        let p = 205.0; g = (g.0 + (p - g.0) * paint, g.1 + (p - g.1) * paint, g.2 + (p + 3 - g.2) * paint) }
      let day = 0.66 + 0.34 * smooth(60, 6, Z); g = (g.0 * day, g.1 * day, g.2 * day)
      if lit { let b = beam(X, Z, hgt); let gain = wall ? 1.5 : 2.35 - paint * 1.55, add = wall ? 8.0 : 21.0
        g = (g.0 * (1 + b * gain) + add * b, g.1 * (1 + b * gain * 0.96) + add * b * 0.93, g.2 * (1 + b * gain * 0.86) + add * b * 0.78)
        let r = exp(-pow(X / 0.95, 2)) * exp(-pow((near - Z) / 0.9, 2)) * smooth(near + 0.1, near - 0.35, Z); g.0 += 22 * r; g.1 += 3 * r; g.2 += 2 * r } // stopların yere vuran kızıllığı
      let f = exp(-max(0, Z - 8) / 42); c = (c.0 + (g.0 - c.0) * f, c.1 + (g.1 - c.1) * f, c.2 + (g.2 - c.2) * f) }
    if lit { let hy = (y - horizon - 6) / 62, hx = dx / 105, q = exp(-hx * hx - hy * hy) * 13; c = (c.0 + q, c.1 + q * 0.95, c.2 + q * 0.84) } // havada asılı ışık
    func roll(_ v: Double) -> Double { v < 150 ? v : 150 + 95 * (1 - exp(-(v - 150) / 95)) }
    return (roll(c.0), roll(c.1), roll(c.2)) }
  static func render(_ z: Double, _ lit: Bool) -> (Int, Int, [UInt8]) {
    let w = Int(420 * z), h = Int(640 * z), n = 4; var out = [UInt8](repeating: 255, count: w * h * 4)
    for y in 0..<h { for x in 0..<w { var s = (0.0, 0.0, 0.0)
      for j in 0..<n { for i in 0..<n { let c = shade((Double(x) + (Double(i) + 0.5) / Double(n)) / z, (Double(y) + (Double(j) + 0.5) / Double(n)) / z, lit); s.0 += c.0; s.1 += c.1; s.2 += c.2 } }
      let q = Double(n * n), d = hash(x &* 7 + 3, y &* 13 + 5) - 0.5, o = (y * w + x) * 4 // titretme: koyu geçişler basamaklanmasın
      out[o] = UInt8(min(max(s.0 / q + d + 0.5, 0), 255)); out[o + 1] = UInt8(min(max(s.1 / q + d + 0.5, 0), 255)); out[o + 2] = UInt8(min(max(s.2 / q + d + 0.5, 0), 255)) } }
    return (w, h, out) }
}
