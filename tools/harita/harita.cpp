// OpenStreetMap .osm.pbf -> app/src/main/assets/harita.bin (internetsiz harita). Biçim: OfflineMap.kt
// Derleme: clang++ -O3 -std=c++20 harita.cpp -lz -o harita     Kullanım: harita turkey.osm.pbf harita.bin
#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <fcntl.h>
#include <map>
#include <mutex>
#include <string>
#include <sys/mman.h>
#include <sys/stat.h>
#include <thread>
#include <unordered_map>
#include <vector>
#include <zlib.h>
using namespace std; typedef uint8_t u8; typedef int64_t i64; typedef uint64_t u64;
const int Z = 13, EXT = 4096; const double SIDE = double(1 << Z) * EXT; // dünya kaç birim: ~0,93 m (39. enlemde)

struct Pb { const u8 *p, *e; int f = 0, w = 0; Pb(const u8* a, size_t n) : p(a), e(a + n) {} Pb(pair<const u8*, size_t> s) : Pb(s.first, s.second) {}
  u64 var() { u64 r = 0; int s = 0; while (p < e) { u8 b = *p++; r |= u64(b & 127) << s; if (!(b & 128)) break; s += 7; } return r; }
  i64 zig() { u64 v = var(); return i64(v >> 1) ^ -i64(v & 1); }
  bool next() { if (p >= e) return false; u64 t = var(); f = t >> 3; w = t & 7; return true; }
  pair<const u8*, size_t> bytes() { size_t n = var(); auto q = p; p += n; return {q, n}; }
  void skip() { if (w == 0) var(); else if (w == 2) bytes(); else p += w == 1 ? 8 : 4; } };
struct Blk { const u8* p; size_t n; };
vector<Blk> blks;
template <class F> void each(F f) { atomic<size_t> at{0}; vector<thread> t; for (unsigned k = 0; k < max(2u, thread::hardware_concurrency() - 2); k++) t.emplace_back([&] { vector<u8> buf; for (size_t i; (i = at++) < blks.size();) {
  Pb b(blks[i].p, blks[i].n); size_t raw = 0; pair<const u8*, size_t> z{0, 0}; while (b.next()) { if (b.f == 2 && b.w == 0) raw = b.var(); else if (b.f == 3) z = b.bytes(); else b.skip(); }
  if (!z.first) continue; buf.resize(raw); uLongf n = raw; if (uncompress(buf.data(), &n, z.first, z.second) != Z_OK) { fprintf(stderr, "bozuk blok %zu\n", i); exit(1); } f(buf.data(), n); } }); for (auto& x : t) x.join(); }
struct Block { vector<string_view> str; vector<pair<const u8*, size_t>> groups; i64 gran = 100, la = 0, lo = 0;
  Block(const u8* d, size_t n) { Pb b(d, n); while (b.next()) { if (b.f == 1) { Pb s(b.bytes()); while (s.next()) { auto x = s.bytes(); str.push_back({(const char*)x.first, x.second}); } } else if (b.f == 2) groups.push_back(b.bytes()); else if (b.f == 17) gran = b.var(); else if (b.f == 19) la = b.var(); else if (b.f == 20) lo = b.var(); else b.skip(); } } };
typedef unordered_map<string_view, string_view> Tags;

// Tür: 0-5 yol sınıfı (otoyol, bölünmüş, ana, ikincil, üçüncül, sokak), 6 nehir, 10 su, 11 yeşil, 12 yerleşim, 20 kıyı
int kind(const Tags& t, bool rel) {
  auto g = [&](const char* k) { auto i = t.find(k); return i == t.end() ? string_view() : i->second; };
  if (!rel) { auto h = g("highway"); if (!h.empty() && g("area") != "yes") { static const map<string_view, int> m = {{"motorway", 0}, {"trunk", 1}, {"primary", 2}, {"secondary", 3}, {"tertiary", 4}, {"motorway_link", 4}, {"trunk_link", 4}, {"primary_link", 4}, {"secondary_link", 5}, {"tertiary_link", 5}, {"unclassified", 5}, {"residential", 5}, {"living_street", 5}}; auto i = m.find(h); return i == m.end() ? -1 : i->second; }
    if (g("natural") == "coastline") return 20; auto w = g("waterway"); if ((w == "river" || w == "canal") && g("tunnel").empty()) return 6; }
  auto n = g("natural"), l = g("landuse"), e = g("leisure"); if (n == "water" || g("waterway") == "riverbank" || l == "reservoir") return 10;
  if (e == "park" || l == "forest" || n == "wood" || l == "recreation_ground") return 11; if (l == "residential") return 12; return -1; }
struct Way { i64 id; int k; string name; vector<i64> ref; }; struct Rel { int k; vector<i64> mem; }; struct Place { double x, y; int k; string name; };
typedef pair<double, double> P; typedef vector<P> L;
P merc(double lat, double lon) { double s = sin(lat * M_PI / 180); return {(lon + 180) / 360 * SIDE, (0.5 - log((1 + s) / (1 - s)) / (4 * M_PI)) * SIDE}; }
L thin(const L& a, double tol) { if (a.size() < 3) return a; vector<char> keep(a.size()); keep[0] = keep.back() = 1; vector<pair<int, int>> st{{0, int(a.size()) - 1}};
  while (!st.empty()) { auto [i, j] = st.back(); st.pop_back(); double dx = a[j].first - a[i].first, dy = a[j].second - a[i].second, n = dx * dx + dy * dy, m = tol * tol; int b = -1; for (int k = i + 1; k < j; k++) { double u = n > 0 ? clamp(((a[k].first - a[i].first) * dx + (a[k].second - a[i].second) * dy) / n, 0., 1.) : 0, x = a[k].first - a[i].first - u * dx, y = a[k].second - a[i].second - u * dy, d = x * x + y * y; if (d > m) { m = d; b = k; } }
    if (b > 0) { keep[b] = 1; st.push_back({i, b}); st.push_back({b, j}); } } L o; for (size_t i = 0; i < a.size(); i++) if (keep[i]) o.push_back(a[i]); return o; }
double area(const L& a) { double s = 0; for (size_t i = 0, j = a.size() - 1; i < a.size(); j = i++) s += a[j].first * a[i].second - a[i].first * a[j].second; return s / 2; }
/** Uçları birleşen parçaları zincirler. */
vector<vector<i64>> chain(const vector<const vector<i64>*>& w) { unordered_multimap<i64, size_t> head; vector<char> used(w.size()); for (size_t i = 0; i < w.size(); i++) { head.emplace(w[i]->front(), i); head.emplace(w[i]->back(), i); } vector<vector<i64>> o;
  for (size_t i = 0; i < w.size(); i++) if (!used[i]) { used[i] = 1; auto c = *w[i]; while (c.front() != c.back()) { bool ok = false; auto r = head.equal_range(c.back()); for (auto q = r.first; q != r.second; ++q) if (!used[q->second]) { auto& v = *w[q->second]; used[q->second] = 1; if (v.front() == c.back()) c.insert(c.end(), v.begin() + 1, v.end()); else c.insert(c.end(), v.rbegin() + 1, v.rend()); ok = true; break; } if (!ok) break; } o.push_back(c); } return o; }
struct Tile { vector<tuple<int, string, L>> lines; map<int, vector<L>> polys; vector<L> coast; vector<Place> places; int sea = -1; };
const double B = 24; // kare kenarında dikiş görünmesin
bool clipSeg(P& a, P& b, double lo, double hi) { double t0 = 0, t1 = 1, dx = b.first - a.first, dy = b.second - a.second; for (auto [p, q] : {P{-dx, a.first - lo}, P{dx, hi - a.first}, P{-dy, a.second - lo}, P{dy, hi - a.second}}) { if (p == 0) { if (q < 0) return false; continue; } double r = q / p; if (p < 0) t0 = max(t0, r); else t1 = min(t1, r); if (t0 > t1) return false; }
  P o = a; a = {o.first + t0 * dx, o.second + t0 * dy}; b = {o.first + t1 * dx, o.second + t1 * dy}; return true; }
vector<L> clipLine(const L& a, double lo, double hi) { vector<L> o; L c; for (size_t i = 0; i + 1 < a.size(); i++) { P p = a[i], q = a[i + 1]; if (!clipSeg(p, q, lo, hi)) { if (c.size() > 1) o.push_back(c); c.clear(); continue; } if (c.empty()) c.push_back(p); else if (hypot(c.back().first - p.first, c.back().second - p.second) > 1e-6) { if (c.size() > 1) o.push_back(c); c = {p}; } if (p != q) c.push_back(q); } if (c.size() > 1) o.push_back(c); return o; }
L clipPoly(L a, double lo, double hi) { for (int s = 0; s < 4 && !a.empty(); s++) { L o; auto in = [&](P p) { return s == 0 ? p.first >= lo : s == 1 ? p.first <= hi : s == 2 ? p.second >= lo : p.second <= hi; }; for (size_t i = 0, j = a.size() - 1; i < a.size(); j = i++) { P p = a[j], q = a[i]; if (in(p) != in(q)) { double v = s % 2 ? hi : lo, t = s < 2 ? (v - p.first) / (q.first - p.first) : (v - p.second) / (q.second - p.second); o.push_back({p.first + (q.first - p.first) * t, p.second + (q.second - p.second) * t}); } if (in(q)) o.push_back(q); } a = o; } return a; }
bool inside(P p, const vector<L>& r) { bool c = false; for (auto& l : r) for (size_t i = 0, j = l.size() - 1; i < l.size(); j = i++) if ((l[i].second > p.second) != (l[j].second > p.second) && p.first < (l[j].first - l[i].first) * (p.second - l[i].second) / (l[j].second - l[i].second) + l[i].first) c = !c; return c; }
/** Kıyı çizgisinde kara solda, deniz sağdadır. Çizginin karedeki parçalarını kenar boyunca birleştirip denizi kapatır. */
vector<L> sea(const vector<L>& coast, bool& any) { const double lo = -B, hi = EXT + B, S = hi - lo; vector<L> piece, ring; any = false;
  auto edge = [&](P p) { double e = 1e-3; return p.first < lo + e || p.first > hi - e || p.second < lo + e || p.second > hi - e; };
  auto pos = [&](P p) { double e = 1e-3; if (p.second < lo + e) return p.first - lo; if (p.first > hi - e) return S + p.second - lo; if (p.second > hi - e) return 2 * S + hi - p.first; return 3 * S + hi - p.second; }; // ekranda saat yönünde (y aşağı)
  auto at = [&](double t) -> P { t = fmod(t, 4 * S); if (t < S) return {lo + t, lo}; if (t < 2 * S) return {hi, lo + t - S}; if (t < 3 * S) return {hi - (t - 2 * S), hi}; return {lo, hi - (t - 3 * S)}; };
  for (auto& c : coast) { auto v = clipLine(c, lo, hi); bool closed = hypot(c.front().first - c.back().first, c.front().second - c.back().second) < 1e-6; if (closed && v.size() > 1 && !edge(v[0].front()) && !edge(v.back().back())) { auto l = v.back(); l.insert(l.end(), v[0].begin() + 1, v[0].end()); v[0] = l; v.pop_back(); }
    for (auto& l : v) if (closed && v.size() == 1 && !edge(l.front())) ring.push_back(l); else if (edge(l.front()) && edge(l.back())) piece.push_back(l); }
  vector<L> out; vector<char> used(piece.size()); any = !piece.empty() || !ring.empty();
  for (size_t i = 0; i < piece.size(); i++) if (!used[i]) { L r; size_t k = i; for (;;) { used[k] = 1; r.insert(r.end(), piece[k].begin(), piece[k].end()); double t = pos(piece[k].back()), best = 1e18; size_t n = i; for (size_t j = 0; j < piece.size(); j++) if (!used[j] || j == i) { double d = fmod(pos(piece[j].front()) - t + 8 * S, 4 * S); if (d < best) { best = d; n = j; } }
      for (double q = (floor(t / S) + 1) * S; q < t + best; q += S) r.push_back(at(q)); if (n == i) break; k = n; } out.push_back(r); }
  if (piece.empty() && !ring.empty()) { double big = 0; for (auto& r : ring) if (fabs(area(r)) > fabs(big)) big = area(r); if (big < 0) out.push_back({{lo, lo}, {hi, lo}, {hi, hi}, {lo, hi}}); } // ada: çevresi deniz (y aşağı olduğundan işaret ters)
  for (auto& r : ring) out.push_back(r); return out; }
struct Out { vector<u8> b; void var(u64 v) { while (v > 127) { b.push_back(v & 127 | 128); v >>= 7; } b.push_back(v); } void zig(i64 v) { var(u64(v << 1) ^ u64(v >> 63)); } void str(const string& s) { var(s.size()); b.insert(b.end(), s.begin(), s.end()); }
  bool pts(const L& a, bool ring) { vector<pair<int, int>> q; for (auto& p : a) { pair<int, int> v{lround(p.first), lround(p.second)}; if (q.empty() || q.back() != v) q.push_back(v); } if (ring && q.size() > 1 && q.front() == q.back()) q.pop_back(); if (q.size() < (ring ? 3 : 2)) return false; var(q.size()); int x = 0, y = 0; for (auto [a, b] : q) { zig(a - x); zig(b - y); x = a; y = b; } return true; } };

int main(int c, char** v) {
  int fd = open(v[1], O_RDONLY); struct stat st; fstat(fd, &st); auto d = (const u8*)mmap(0, st.st_size, PROT_READ, MAP_PRIVATE, fd, 0);
  for (size_t i = 0; i < size_t(st.st_size);) { uint32_t n = d[i] << 24 | d[i + 1] << 16 | d[i + 2] << 8 | d[i + 3]; Pb h(d + i + 4, n); string t; size_t s = 0; while (h.next()) { if (h.f == 1) { auto x = h.bytes(); t.assign((const char*)x.first, x.second); } else if (h.f == 3) s = h.var(); else h.skip(); } i += 4 + n; if (t == "OSMData") blks.push_back({d + i, s}); i += s; }
  mutex mu; vector<Rel> rels;
  each([&](const u8* p, size_t n) { Block b(p, n); for (auto g : b.groups) { Pb q(g); while (q.next()) { if (q.f != 4) { q.skip(); continue; } Pb r(q.bytes()); vector<u64> k, w, role; vector<i64> mem; vector<u64> ty; while (r.next()) { auto list = [&](auto& o, bool z) { Pb s(r.bytes()); i64 a = 0; while (s.p < s.e) if (z) o.push_back(a += s.zig()); else o.push_back(s.var()); }; if (r.f == 2) list(k, false); else if (r.f == 3) list(w, false); else if (r.f == 8) list(role, false); else if (r.f == 9) list(mem, true); else if (r.f == 10) list(ty, false); else r.skip(); }
    Tags t; for (size_t i = 0; i < k.size(); i++) t[b.str[k[i]]] = b.str[w[i]]; auto m = t.find("type"); if (m == t.end() || m->second != "multipolygon") continue; int kd = kind(t, true); if (kd < 0) continue; Rel o{kd, {}}; for (size_t i = 0; i < mem.size(); i++) if (ty[i] == 1) o.mem.push_back(mem[i]); lock_guard<mutex> l(mu); rels.push_back(o); } } });
  vector<i64> want; for (auto& r : rels) want.insert(want.end(), r.mem.begin(), r.mem.end()); sort(want.begin(), want.end());
  vector<Way> ways; each([&](const u8* p, size_t n) { Block b(p, n); vector<Way> mine; for (auto g : b.groups) { Pb q(g); while (q.next()) { if (q.f != 3) { q.skip(); continue; } Pb r(q.bytes()); i64 id = 0; vector<u64> k, w; pair<const u8*, size_t> rf{0, 0}; while (r.next()) { auto list = [&](auto& o) { Pb s(r.bytes()); while (s.p < s.e) o.push_back(s.var()); }; if (r.f == 1) id = r.var(); else if (r.f == 2) list(k); else if (r.f == 3) list(w); else if (r.f == 8) rf = r.bytes(); else r.skip(); }
    Tags t; for (size_t i = 0; i < k.size(); i++) t[b.str[k[i]]] = b.str[w[i]]; int kd = kind(t, false); if (kd < 0 && !binary_search(want.begin(), want.end(), id)) continue; Way o{id, kd, "", {}}; if (kd >= 0 && kd < 6) { auto a = t.find("name"), e = t.find("ref"); if (a != t.end()) o.name = a->second; else if (e != t.end()) o.name = e->second; }
    Pb s(rf); i64 a = 0; while (s.p < s.e) o.ref.push_back(a += s.zig()); if (o.ref.size() > 1) mine.push_back(move(o)); } } lock_guard<mutex> l(mu); for (auto& x : mine) ways.push_back(move(x)); });
  fprintf(stderr, "yol/alan %zu, ilişki %zu\n", ways.size(), rels.size());
  vector<i64> ids; { size_t n = 0; for (auto& w : ways) n += w.ref.size(); ids.reserve(n); for (auto& w : ways) ids.insert(ids.end(), w.ref.begin(), w.ref.end()); sort(ids.begin(), ids.end()); ids.erase(unique(ids.begin(), ids.end()), ids.end()); }
  vector<P> xy(ids.size(), {-1, -1}); vector<Place> places;
  each([&](const u8* p, size_t n) { Block b(p, n); vector<Place> mine; static const map<string_view, int> pk = {{"city", 0}, {"town", 1}, {"suburb", 2}, {"village", 3}, {"quarter", 4}, {"neighbourhood", 4}};
    auto put = [&](i64 id, double la, double lo) { auto i = lower_bound(ids.begin(), ids.end(), id); if (i != ids.end() && *i == id) xy[i - ids.begin()] = merc(la, lo); };
    for (auto g : b.groups) { Pb q(g); while (q.next()) { if (q.f != 2) { q.skip(); continue; } Pb r(q.bytes()); pair<const u8*, size_t> f[11] = {}; while (r.next()) { if (r.w == 2 && r.f < 11) f[r.f] = r.bytes(); else r.skip(); } Pb a(f[1]), y(f[8]), x(f[9]), kv(f[10]); i64 id = 0, la = 0, lo = 0;
      while (a.p < a.e) { id += a.zig(); la += y.zig(); lo += x.zig(); double La = 1e-9 * (b.la + b.gran * la), Lo = 1e-9 * (b.lo + b.gran * lo); put(id, La, Lo); string_view pl, nm; while (kv.p < kv.e) { u64 k = kv.var(); if (!k) break; u64 w = kv.var(); if (b.str[k] == "place") pl = b.str[w]; else if (b.str[k] == "name") nm = b.str[w]; } auto i = pk.find(pl); if (i != pk.end() && !nm.empty()) { P m = merc(La, Lo); mine.push_back({m.first, m.second, i->second, string(nm)}); } } } } lock_guard<mutex> l(mu); for (auto& x : mine) places.push_back(move(x)); });
  fprintf(stderr, "nokta %zu, yer adı %zu\n", ids.size(), places.size());
  auto line = [&](const vector<i64>& r) { L o; for (i64 id : r) { P q = xy[lower_bound(ids.begin(), ids.end(), id) - ids.begin()]; if (q.first >= 0) o.push_back(q); } return o; };
  P a = merc(42.4, 25.5), e = merc(35.7, 45.0); int X0 = a.first / EXT, Y0 = a.second / EXT, NX = int(e.first / EXT) - X0 + 1, NY = int(e.second / EXT) - Y0 + 1; vector<Tile> tl(size_t(NX) * NY);
// Çizgi: yalnızca değdiği karelere, kesintisiz parçalar halinde dağıtılır
  auto cover = [&](const L& l, auto f) { unordered_map<int, vector<pair<int, int>>> run; for (int i = 0; i + 1 < int(l.size()); i++) { P p = l[i], q = l[i + 1]; int x0 = floor((min(p.first, q.first) - B) / EXT), x1 = floor((max(p.first, q.first) + B) / EXT), y0 = floor((min(p.second, q.second) - B) / EXT), y1 = floor((max(p.second, q.second) + B) / EXT);
      for (int y = max(0, y0 - Y0); y <= min(NY - 1, y1 - Y0); y++) for (int x = max(0, x0 - X0); x <= min(NX - 1, x1 - X0); x++) { auto& r = run[y * NX + x]; if (!r.empty() && r.back().second == i) r.back().second = i + 1; else r.push_back({i, i + 1}); } }
    bool closed = l.front() == l.back(); for (auto& [t, r] : run) { int x = t % NX, y = t / NX; vector<L> o; for (auto [a, b] : r) o.push_back(L(l.begin() + a, l.begin() + b + 1)); if (closed && o.size() > 1 && r.front().first == 0 && r.back().second == int(l.size()) - 1) { o.back().insert(o.back().end(), o[0].begin() + 1, o[0].end()); o.erase(o.begin()); }
      for (auto& q : o) { for (auto& p : q) { p.first -= double(x + X0) * EXT; p.second -= double(y + Y0) * EXT; } f(tl[t], q); } } };
  // Alan: kutuyu ikiye böle böle kırpar
  auto split = [&](auto&& self, const L& l, int x0, int y0, int x1, int y1, vector<L>* out, int k) -> void { if (x0 > x1 || y0 > y1 || l.size() < 3) return; double ax = 1e18, bx = -1e18, ay = 1e18, by = -1e18; for (auto& p : l) { ax = min(ax, p.first); bx = max(bx, p.first); ay = min(ay, p.second); by = max(by, p.second); }
    x0 = max(x0, int(floor((ax - B) / EXT)) - X0); x1 = min(x1, int(floor((bx + B) / EXT)) - X0); y0 = max(y0, int(floor((ay - B) / EXT)) - Y0); y1 = min(y1, int(floor((by + B) / EXT)) - Y0); if (x0 > x1 || y0 > y1) return;
    if (x0 == x1 && y0 == y1) { L q = l; for (auto& p : q) { p.first -= double(x0 + X0) * EXT; p.second -= double(y0 + Y0) * EXT; } q = clipPoly(q, -B, EXT + B); if (q.size() > 2) tl[size_t(y0) * NX + x0].polys[k].push_back(q); return; }
    bool h = x1 - x0 >= y1 - y0; int m = h ? (x0 + x1) / 2 : (y0 + y1) / 2; double v = double(m + 1 + (h ? X0 : Y0)) * EXT; auto half = [&](bool low) { L o; double e = low ? v + 2 * B : v - 2 * B; auto c = [&](P p) { return h ? p.first : p.second; }; auto in = [&](P p) { return low ? c(p) <= e : c(p) >= e; }; for (size_t i = 0, j = l.size() - 1; i < l.size(); j = i++) { P p = l[j], q = l[i]; if (in(p) != in(q)) { double t = (e - c(p)) / (c(q) - c(p)); o.push_back({p.first + (q.first - p.first) * t, p.second + (q.second - p.second) * t}); } if (in(q)) o.push_back(q); } return o; };
    if (h) { self(self, half(true), x0, y0, m, y1, out, k); self(self, half(false), m + 1, y0, x1, y1, out, k); } else { self(self, half(true), x0, y0, x1, m, out, k); self(self, half(false), x0, m + 1, x1, y1, out, k); } };
  unordered_map<i64, size_t> byId; for (size_t i = 0; i < ways.size(); i++) byId[ways[i].id] = i;
  auto poly = [&](int k, vector<L> r) { double s = 0; for (auto& l : r) s = max(s, fabs(area(l))); if (s < (k == 10 ? 3500 : k == 11 ? 12000 : 60000)) return; for (auto& l : r) { if (fabs(area(l)) < 1500) continue; split(split, thin(l, k == 10 ? 5 : 9), 0, 0, NX - 1, NY - 1, nullptr, k); } };
  vector<const vector<i64>*> coast;
  // Aynı ad ve sınıftaki uç uca yolları birleştir: daha az parça, daha küçük dosya
  { map<pair<int, string>, vector<const vector<i64>*>> g; for (auto& w : ways) if (w.k >= 0 && w.k <= 6) g[{w.k, w.name}].push_back(&w.ref);
    for (auto& [key, w] : g) { if (key.second.empty() || w.size() > 200000) { for (auto r : w) { auto l = thin(line(*r), key.first == 6 ? 8 : 3); if (l.size() > 1) cover(l, [&](Tile& t, const L& q) { for (auto& o : clipLine(q, -B, EXT + B)) t.lines.push_back({key.first, key.second, o}); }); } }
      else for (auto& r : chain(w)) { auto l = thin(line(r), 3); if (l.size() > 1) cover(l, [&](Tile& t, const L& q) { for (auto& o : clipLine(q, -B, EXT + B)) t.lines.push_back({key.first, key.second, o}); }); } } }
  for (auto& w : ways) { if (w.k == 20) coast.push_back(&w.ref); else if (w.k >= 10 && w.ref.front() == w.ref.back()) poly(w.k, {line(w.ref)}); }
  for (auto& r : rels) { vector<const vector<i64>*> m; for (i64 id : r.mem) { auto i = byId.find(id); if (i != byId.end()) m.push_back(&ways[i->second].ref); } vector<L> o; for (auto& q : chain(m)) if (q.front() == q.back()) o.push_back(line(q)); if (!o.empty()) poly(r.k, o); }
  // kıyı: yalnız aynı yönde birleştir
  { unordered_map<i64, size_t> head; vector<char> used(coast.size()), tail(coast.size()); for (size_t i = 0; i < coast.size(); i++) head[coast[i]->front()] = i; for (auto w : coast) { auto i = head.find(w->back()); if (i != head.end()) tail[i->second] = 1; }
    for (int pass = 0; pass < 2; pass++) for (size_t i = 0; i < coast.size(); i++) if (!used[i] && (pass || !tail[i])) { used[i] = 1; auto q = *coast[i]; for (;;) { auto n = head.find(q.back()); if (n == head.end() || used[n->second]) break; used[n->second] = 1; q.insert(q.end(), coast[n->second]->begin() + 1, coast[n->second]->end()); } auto l = thin(line(q), 5); if (l.size() > 1) cover(l, [&](Tile& t, const L& z) { t.coast.push_back(z); }); } }
  vector<int> depth(tl.size(), 0), queue; for (size_t i = 0; i < tl.size(); i++) { auto& t = tl[i]; if (t.coast.empty()) continue; bool any; auto s = sea(t.coast, any); if (!any) continue; for (auto& r : s) t.polys[13].push_back(r); t.sea = 2; queue.push_back(i); }
  for (size_t h = 0; h < queue.size(); h++) { int i = queue[h], x = i % NX, y = i / NX; auto& t = tl[i]; const double m = EXT / 2.; struct { int dx, dy; P a[3]; } side[4] = {{-1, 0, {{0, 1}, {0, m}, {0, EXT - 1}}}, {1, 0, {{EXT, 1}, {EXT, m}, {EXT, EXT - 1}}}, {0, -1, {{1, 0}, {m, 0}, {EXT - 1, 0}}}, {0, 1, {{1, EXT}, {m, EXT}, {EXT - 1, EXT}}}};
    for (auto& s : side) { int nx = x + s.dx, ny = y + s.dy; if (nx < 0 || ny < 0 || nx >= NX || ny >= NY) continue; auto& u = tl[size_t(ny) * NX + nx]; if (u.sea >= 0) continue; int w = 0; if (t.sea == 2) for (auto& p : s.a) w += inside(p, t.polys[13]); else w = 3 * t.sea; if (w != 0 && w != 3) continue; if (depth[i] > 12) continue; u.sea = w == 3; depth[size_t(ny) * NX + nx] = depth[i] + 1; queue.push_back(ny * NX + nx); } }
  for (auto& p : places) { int x = int(p.x / EXT) - X0, y = int(p.y / EXT) - Y0; if (x < 0 || y < 0 || x >= NX || y >= NY) continue; auto q = p; q.x -= double(x + X0) * EXT; q.y -= double(y + Y0) * EXT; tl[size_t(y) * NX + x].places.push_back(q); }
  // Yazım: "I20H", z, x0, y0, nx, ny, (nx*ny+1) konum, sıkıştırılmış kareler
  vector<vector<u8>> bin(tl.size()); { atomic<size_t> at{0}; vector<thread> th; for (int k = 0; k < 10; k++) th.emplace_back([&] { for (size_t i; (i = at++) < tl.size();) { auto& t = tl[i]; if (t.lines.empty() && t.polys.empty() && t.places.empty() && t.sea != 1) continue; Out o; o.b.push_back(t.sea == 1);
      map<string, int> si; vector<string> ss{""}; si[""] = 0; stable_sort(t.lines.begin(), t.lines.end(), [](auto& a, auto& b) { return get<0>(a) > get<0>(b); }); for (auto& l : t.lines) if (si.emplace(get<1>(l), ss.size()).second) ss.push_back(get<1>(l)); o.var(ss.size() - 1); for (size_t j = 1; j < ss.size(); j++) o.str(ss[j]);
      for (int k : {12, 11, 10, 13}) { Out q; int n = 0; for (auto& r : t.polys[k]) n += q.pts(r, true); o.var(n); o.b.insert(o.b.end(), q.b.begin(), q.b.end()); }
      Out q; int n = 0; for (auto& [k, s, l] : t.lines) { Out w; if (!w.pts(l, false)) continue; q.b.push_back(k); q.var(si[s]); q.b.insert(q.b.end(), w.b.begin(), w.b.end()); n++; } o.var(n); o.b.insert(o.b.end(), q.b.begin(), q.b.end());
      o.var(t.places.size()); for (auto& p : t.places) { o.b.push_back(p.k); o.var(max(0., p.x)); o.var(max(0., p.y)); o.str(p.name); }
      uLongf z = compressBound(o.b.size()); bin[i].resize(z + 4); u8* w = bin[i].data(); compress2(w + 4, &z, o.b.data(), o.b.size(), 9); bin[i].resize(z + 4); uint32_t r = o.b.size(); memcpy(w, &r, 4); } }); for (auto& x : th) x.join(); }
  FILE* f = fopen(v[2], "wb"); fwrite("I20H", 1, 4, f); int32_t hd[5] = {Z, X0, Y0, NX, NY}; fwrite(hd, 4, 5, f); uint32_t off = 24 + 4 * (tl.size() + 1); size_t full = 0, seas = 0; for (size_t i = 0; i <= tl.size(); i++) { fwrite(&off, 4, 1, f); if (i < tl.size()) { off += bin[i].size(); full += !bin[i].empty(); seas += tl[i].sea == 1; } } for (auto& b : bin) fwrite(b.data(), 1, b.size(), f); fclose(f);
  printf("%d x %d kare, dolu %zu, deniz %zu, %.1f MB\n", NX, NY, full, seas, off / 1048576.); }
