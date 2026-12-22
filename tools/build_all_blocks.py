"""
Siliconics — Unified Block Texture Generator (Default Style Language v4)
Generates ALL 118 block textures (covering all 45 blocks + connected textures + states + animated generator flames)
using Python stdlib only (zero Pillow/numpy dependency).

Style Language (docs/STYLE_LANGUAGE.md):
- Exact 16x16 pixel grid (16x64 + .mcmeta for animated lit generator front)
- Zero baked directional shading (flat unshaded 4-way/left-right symmetrical faces)
- Very, very slight (+/-3 RGB) deliberate forged-metal tonal variation keeping exact patterns
- Netherite / Hopper dark metal chassis + Warm Nodeworks Orange + EnderIO Green accents
"""
import argparse, math, struct, zlib
from pathlib import Path

def hex_rgb(h):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16))

def nudge(rgb, d):
    return (
        max(0, min(255, rgb[0] + d)),
        max(0, min(255, rgb[1] + d)),
        max(0, min(255, rgb[2] + d)),
    )

# ---------------------------------------------------------------------------
# Official Siliconics Style Language Palette
# ---------------------------------------------------------------------------
# Netherite / Hopper dark metal
N0 = hex_rgb("#171619")  # deep cavity / void
N1 = hex_rgb("#232226")  # inner recess border / dark seam
N2 = hex_rgb("#2F2D33")  # outer block seam / matte dark panel
N3 = hex_rgb("#3D3B42")  # secondary bezel / inner wall
N4 = hex_rgb("#4D4A53")  # primary raised metal frame
N5 = hex_rgb("#5F5C66")  # corner cap / bolt / rivet
N6 = hex_rgb("#73707B")  # high-contrast metal detail

# Hopper iron (grates, pipes, socket bezels, rack hardware)
H1 = hex_rgb("#282B30")
H2 = hex_rgb("#393E45")
H3 = hex_rgb("#4D535C")
H4 = hex_rgb("#656C77")
H5 = hex_rgb("#828A96")

# Sterile pale-alloy ramp (Clean Room & Wall Socket)
A1 = hex_rgb("#7D838C")
A2 = hex_rgb("#9AA0A8")
A3 = hex_rgb("#B8BEC6")
A4 = hex_rgb("#D2D7DE")
A5 = hex_rgb("#E6EAEF")

# Warm Nodeworks-style orange accents
O0 = hex_rgb("#6E320F")
O1 = hex_rgb("#A84E16")
O2 = hex_rgb("#DA7420")
O3 = hex_rgb("#F29E38")

# EnderIO-style green status / power accents
G0 = hex_rgb("#16331B")
G1 = hex_rgb("#226E2E")
G2 = hex_rgb("#3CC44B")
G3 = hex_rgb("#8CFF86")

# Gold / Amber (contacts, coils, pins)
Y1 = hex_rgb("#7A5A1A")
Y2 = hex_rgb("#B88928")
Y3 = hex_rgb("#E2B84A")
Y4 = hex_rgb("#F5DA82")

# Copper (pipes, seals, coils)
C0 = hex_rgb("#542916")
C1 = hex_rgb("#854424")
C2 = hex_rgb("#B86538")
C3 = hex_rgb("#DF8D58")

# Tech Blue / Cyan (network, cooling, glass glints, cleanroom stripe)
B0 = hex_rgb("#192B42")
B1 = hex_rgb("#274C75")
B2 = hex_rgb("#3E77B0")
B3 = hex_rgb("#6BA8DC")
B4 = hex_rgb("#A4D2F2")

# Teal (recovery, server rack accent, glitched screen)
T1 = hex_rgb("#235256")
T2 = hex_rgb("#388286")
T3 = hex_rgb("#68B8B8")

# Quantum Purple / Violet
P0 = hex_rgb("#2B1C42")
P1 = hex_rgb("#4A2E75")
P2 = hex_rgb("#754BB0")
P3 = hex_rgb("#A97CE0")
P4 = hex_rgb("#D0B0F8")

# Red / Rust (warnings, intrusion, ruins)
R0 = hex_rgb("#4D1A1E")
R1 = hex_rgb("#852B2E")
R2 = hex_rgb("#C44542")
R3 = hex_rgb("#EB7870")
W1 = hex_rgb("#4F3A28")  # rust / weathered brown
W2 = hex_rgb("#73553A")

# Animated Furnace Fire
F0 = hex_rgb("#5E1C0A")
F1 = hex_rgb("#A83810")
F2 = hex_rgb("#DF6416")
F3 = hex_rgb("#F69924")
F4 = hex_rgb("#FDE054")
F5 = hex_rgb("#FFF8B8")

# ---------------------------------------------------------------------------
# Pure Python PNG Writer (RGB & RGBA)
# ---------------------------------------------------------------------------
def write_png(path, width, height, pixels):
    """pixels: list of rows; each pixel is (r,g,b) or (r,g,b,a) or None (transparent)."""
    has_alpha = any(px is None or len(px) == 4 for row in pixels for px in row)
    color_type = 6 if has_alpha else 2
    raw = bytearray()
    for row in pixels:
        raw.append(0)
        for px in row:
            if px is None:
                raw.extend((0, 0, 0, 0))
            elif has_alpha and len(px) == 3:
                raw.extend((px[0], px[1], px[2], 255))
            else:
                raw.extend(px)
    def chunk(tag, data):
        return struct.pack(">I4s", len(data), tag) + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
    ihdr = struct.pack(">IIBBBBB", width, height, 8, color_type, 0, 0, 0)
    data = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", zlib.compress(bytes(raw), 9)) + chunk(b"IEND", b"")
    Path(path).write_bytes(data)

# ---------------------------------------------------------------------------
# Canvas Helper (Unshaded, Symmetrical, Subtle Deliberate Variation)
# ---------------------------------------------------------------------------
class Tex:
    def __init__(self, fill=N3, w=16, h=16):
        self.w, self.h = w, h
        self.p = [[fill for _ in range(w)] for _ in range(h)]

    def rect(self, x, y, w, h, c):
        for j in range(y, y + h):
            for i in range(x, x + w):
                if 0 <= j < self.h and 0 <= i < self.w:
                    self.p[j][i] = c
        return self

    def dot(self, x, y, c):
        if 0 <= y < self.h and 0 <= x < self.w:
            self.p[y][x] = c
        return self

    def dots(self, c, *pts):
        for x, y in pts:
            self.dot(x, y, c)
        return self

    def wear(self, spots):
        """Very, very slight (+/-3..4 RGB) tonal nudge on specific (x, y, delta) pixels."""
        for x, y, d in spots:
            if 0 <= y < self.h and 0 <= x < self.w and self.p[y][x] is not None:
                px = self.p[y][x]
                self.p[y][x] = (*nudge(px[:3], d), px[3]) if len(px) == 4 else nudge(px, d)
        return self

    def ring(self, cx, cy, r, c, inner=0):
        for y in range(self.h):
            for x in range(self.w):
                d2 = (x + 0.5 - cx) ** 2 + (y + 0.5 - cy) ** 2
                if inner ** 2 < d2 <= r ** 2:
                    self.p[y][x] = c
        return self

    def frame(self, x, y, w, h, c):
        self.rect(x, y, w, 1, c).rect(x, y + h - 1, w, 1, c)
        self.rect(x, y, 1, h, c).rect(x + w - 1, y, 1, h, c)
        return self

    def orange_bar(self, x, y, w):
        """Symmetrical warm Nodeworks-orange bar (O1 -> O2 -> O3 -> O2 -> O1)."""
        if w <= 2:
            return self.rect(x, y, w, 1, O2)
        self.rect(x, y, w, 1, O2)
        self.dot(x, y, O1).dot(x + w - 1, y, O1)
        if w >= 6:
            mid = x + w // 2
            self.rect(mid - 2, y, 4, 1, O3)
            self.wear([(mid - 1, y, +3), (mid + 1, y, -3)])
        elif w >= 4:
            self.rect(x + 1, y, w - 2, 1, O3)
        return self

    def save(self, out_dir, name):
        write_png(out_dir / f"{name}.png", self.w, self.h, self.p)

# ---------------------------------------------------------------------------
# Core Reusable Primitives (Unshaded, 4-Way Symmetrical, Subtle Variation)
# ---------------------------------------------------------------------------
def sym_chassis(x0=0, y0=0, w=16, h=16, outer=N2, rim=N4, inner=N3, bolt=N5, fill=N3):
    """4-way symmetrical unshaded netherite chassis frame."""
    t = Tex(fill)
    x1, y1 = x0 + w - 1, y0 + h - 1
    t.rect(x0, y0, w, h, fill)
    t.frame(x0, y0, w, h, outer)
    t.frame(x0 + 1, y0 + 1, w - 2, h - 2, rim)
    t.dots(bolt, (x0 + 1, y0 + 1), (x1 - 1, y0 + 1), (x0 + 1, y1 - 1), (x1 - 1, y1 - 1))
    if w >= 6 and h >= 6:
        t.frame(x0 + 2, y0 + 2, w - 4, h - 4, inner)
        t.dots(bolt, (x0 + 2, y0 + 2), (x1 - 2, y0 + 2), (x0 + 2, y1 - 2), (x1 - 2, y1 - 2))
    # Very slight deliberate forged-metal variation (keeps symmetry)
    if w == 16 and h == 16:
        t.wear([(4, 1, +3), (11, 1, -3), (5, 14, -3), (10, 14, +3), (1, 5, +3), (1, 10, -3), (14, 6, -3), (14, 9, +3)])
    return t

def clean_chassis():
    """4-way symmetrical sterile pale-alloy Clean Room frame (unshaded)."""
    t = sym_chassis(0, 0, 16, 16, outer=A2, rim=A4, inner=A3, bolt=A2, fill=A4)
    t.rect(3, 3, 10, 10, A5)
    t.wear([(5, 4, -3), (10, 4, +3), (5, 11, +3), (10, 11, -3)])
    return t

def sym_bay(t, x=3, y=3, w=10, h=8, c=N0):
    """Unshaded symmetrical recessed bay (1px N1 border around flat N0/c cavity)."""
    t.frame(x - 1, y - 1, w + 2, h + 2, N1)
    t.rect(x, y, w, h, c)
    return t

def sym_strip(t, lamp=G2, y=12):
    """Symmetrical centered status bar below bay."""
    t.rect(5, y, 6, 1, N1).rect(6, y, 4, 1, lamp)
    return t

def sym_machine(lamp=G2, c=N0, orange_top=False):
    t = sym_chassis()
    if orange_top:
        t.orange_bar(4, 1, 8)
    return sym_strip(sym_bay(t, 3, 3, 10, 8, c), lamp)

def sym_tray(t, x, y, h, lamp=G2):
    """Symmetrical drive tray in a NAS bay."""
    t.rect(x, y, 2, h, H3).rect(x, y, 2, 1, H4).rect(x, y + h - 1, 2, 1, lamp)
    return t

def sym_cells(t, rows, top=H4, foot=Y3):
    for y in rows:
        for x in (4, 7, 10):
            t.rect(x, y, 2, 1, top).rect(x, y + 1, 2, 1, foot)
    return t

def sym_vents(t, x, y, w, n):
    """Symmetrical unshaded louvre vents."""
    for j in range(y, y + 2 * n, 2):
        t.rect(x, j, w, 1, N0).rect(x, j + 1, w, 1, N4)
    return t

def sym_rack_rails(t):
    """Symmetrical vertical rack uprights with bolt holes."""
    t.rect(0, 0, 16, 1, N4).rect(0, 15, 16, 1, N4)
    t.rect(0, 1, 2, 14, N4).rect(14, 1, 2, 14, N4)
    t.dots(N1, (0, 2), (0, 7), (0, 13), (15, 2), (15, 7), (15, 13))
    t.wear([(1, 4, +3), (1, 11, -3), (14, 5, -3), (14, 10, +3)])
    return t

COLS = (2, 5, 9, 12)
GRID = (4, 7, 10)

# ---------------------------------------------------------------------------
# 1. POWER FAMILY (Coal/Fuel Generator, Battery Bank, Capacitor, Power Injector)
# ---------------------------------------------------------------------------
def generator_front(lit=False, frame=0):
    t = sym_chassis()
    # Upper intake grate recess (x=2..13, y=3..6)
    t.rect(2, 3, 12, 4, N0)
    for bx in (4, 7, 8, 11):
        t.dot(bx, 3, H2).dot(bx, 4, H3).dot(bx, 5, H3).dot(bx, 6, H2)
    t.wear([(4, 4, +3), (7, 5, +3), (8, 4, -3), (11, 5, -3)])
    # Divider + symmetrical Nodeworks-orange bar (y=8)
    t.rect(2, 7, 12, 1, N4).dot(2, 7, N3).dot(13, 7, N3)
    t.dot(2, 8, O0).dot(13, 8, O0).orange_bar(3, 8, 10)
    # Symmetrical EnderIO-green corner LEDs
    for lx in (2, 13):
        t.dot(lx, 2, G3 if lit else G0).dot(lx, 1, G1 if lit else N4)
    # Lower firebox recess
    t.rect(2, 9, 12, 1, N3).rect(3, 10, 10, 4, N0)
    t.rect(3, 14, 10, 1, N4).rect(5, 15, 6, 1, N0)
    t.wear([(6, 14, +3), (9, 14, -3)])
    if lit:
        FLAMES = [
            ["..1...2...", ".121.2321.", "1232234321", "2344345432"],
            [".1...2..1.", "122.233221", "2332344332", "3443455432"],
            ["....1..2..", ".12122232.", "1233334431", "2344445432"],
            [".2....1...", "1321.1221.", "2432233321", "3454344332"],
        ]
        CMAP = {".": N0, "0": F0, "1": F1, "2": F2, "3": F3, "4": F4, "5": F5}
        pat = FLAMES[frame % 4]
        for fy in range(4):
            for fx in range(10):
                t.dot(3 + fx, 10 + fy, CMAP[pat[fy][fx]])
        t.rect(4, 14, 8, 1, O2).dot(3, 14, O1).dot(12, 14, O1)
        for idx, (c0, c1) in enumerate(((2, 3), (5, 6), (9, 10), (12, 13))):
            bright = ((idx + frame) % 2 == 0)
            t.dot(c0, 6, F2 if bright else F1).dot(c1, 6, F1 if bright else F2)
    return t

def generator_side(lit=False):
    t = sym_chassis()
    t.rect(3, 3, 10, 10, N2).frame(3, 3, 10, 10, N1)
    t.rect(4, 7, 8, 2, N3)
    t.wear([(4, 4, +3), (11, 4, -3), (4, 11, -3), (11, 11, +3)])
    t.orange_bar(4, 2, 8).orange_bar(4, 13, 8)
    t.rect(5, 5, 6, 6, H3).dots(H2, (5, 5), (10, 5), (5, 10), (10, 10))
    t.rect(6, 6, 4, 4, N0)
    if lit:
        t.rect(7, 7, 2, 2, G3).dots(G1, (7, 6), (8, 6), (7, 9), (8, 9), (6, 7), (6, 8), (9, 7), (9, 8))
    else:
        t.rect(7, 7, 2, 2, G0).wear([(7, 7, +4), (8, 8, -3)])
    return t

def generator_top():
    t = Tex(N3)
    t.frame(0, 0, 16, 16, N2)
    for rx_o, rx_g1, rx_g2, rx_i in ((1, 2, 3, 4), (14, 13, 12, 11)):
        t.rect(rx_o, 1, 1, 14, N4).rect(rx_i, 1, 1, 14, N4)
        for ry in (1, 14):
            t.dot(rx_o, ry, N5).dot(rx_g1, ry, N4).dot(rx_g2, ry, N4).dot(rx_i, ry, N5)
        for ry in range(2, 14):
            t.dot(rx_g1, ry, N2).dot(rx_g2, ry, N2)
        for ry in (2, 13):
            t.dot(rx_g1, ry, N1).dot(rx_g2, ry, N1)
        t.dot(rx_o, 2, N5).dot(rx_o, 13, N5)
    t.rect(5, 0, 6, 16, N1).rect(5, 0, 1, 16, N0).rect(10, 0, 1, 16, N0).rect(7, 0, 2, 16, N2)
    for py in (3, 10):
        for ey in (py, py + 2):
            t.dot(5, ey, H1).dot(10, ey, H1).rect(6, ey, 4, 1, H2)
        t.dot(5, py + 1, H2).dot(10, py + 1, H2).dot(6, py + 1, H3).dot(9, py + 1, H3).rect(7, py + 1, 2, 1, H4)
    t.wear([(1, 5, +3), (1, 10, -3), (14, 6, -3), (14, 9, +3), (4, 4, -3), (11, 5, +3), (2, 6, +3), (13, 7, -3), (7, 4, +3), (8, 11, -3)])
    return t

def generator_bottom():
    t = sym_chassis(fill=N2)
    t.rect(3, 3, 10, 10, N2).rect(7, 3, 2, 10, N1).rect(3, 7, 10, 2, N1)
    t.dots(N5, (4, 4), (11, 4), (4, 11), (11, 11))
    t.wear([(5, 5, +3), (10, 5, -3), (5, 10, -3), (10, 10, +3)])
    return t

def battery_bank(lit):
    t = sym_strip(sym_bay(sym_chassis(), 2, 3, 12, 8, N0), G3 if lit else N3)
    t.orange_bar(4, 1, 8)
    for i, x in enumerate(COLS):
        col = G2 if i < lit else N3
        hi = G3 if i < lit else N4
        t.rect(x, 4, 2, 1, O2).rect(x, 5, 2, 5, col).rect(x, 5, 2, 1, hi).rect(x, 10, 2, 1, H3)
    return t

def capacitor_shell():
    """Symmetrical rolled netherite cylinder with copper/orange bands."""
    t = Tex(N4)
    for x in range(16):
        d = abs(x - 7.5)
        c = N5 if d < 2.5 else (N4 if d < 5.0 else (N3 if d < 7.0 else N2))
        t.rect(x, 0, 1, 16, c)
    for y in (1, 13):
        t.rect(0, y, 16, 1, N5).rect(0, y + 1, 16, 1, N1)
    t.orange_bar(3, 7, 10).orange_bar(3, 8, 10)
    t.wear([(7, 4, +3), (8, 11, -3)])
    return t

def capacitor_end():
    t = Tex(N2).ring(8, 8, 6.2, N4).ring(8, 8, 5.0, N3)
    t.rect(7, 4, 2, 8, N2).rect(4, 7, 8, 2, N2).rect(7, 7, 2, 2, O2)
    t.wear([(5, 5, +3), (10, 10, -3)])
    return t

def capacitor_gauge(lit):
    t = Tex(N1)
    for i in range(4):
        y = 12 - i * 4
        t.rect(0, y, 16, 3, G2 if i < lit else N2)
        t.rect(2, y + 1, 12, 1, G3 if i < lit else N3)
    return t

def power_injector():
    t = sym_machine(G3, orange_top=True)
    t.frame(4, 4, 8, 6, O2).rect(6, 6, 4, 2, G3)
    return t

# ---------------------------------------------------------------------------
# 2. SHARED MACHINE CHASSIS (Side & Top — Unshaded Symmetrical Netherite)
# ---------------------------------------------------------------------------
def machine_side():
    t = sym_chassis()
    t.rect(3, 3, 10, 10, N2).frame(3, 3, 10, 10, N1)
    sym_vents(t, 4, 5, 8, 3)
    t.orange_bar(4, 2, 8).orange_bar(4, 13, 8)
    t.wear([(5, 4, +3), (10, 11, -3)])
    return t

def machine_top():
    t = sym_chassis()
    t.rect(3, 3, 10, 10, N2).frame(3, 3, 10, 10, N1)
    t.frame(4, 4, 8, 8, N4).rect(5, 5, 6, 6, N3)
    t.dots(N5, (5, 5), (10, 5), (5, 10), (10, 10))
    t.wear([(7, 5, +3), (8, 10, -3), (5, 8, -3), (10, 7, +3)])
    return t

# ---------------------------------------------------------------------------
# 3. COMPUTERS & STORAGE (Tower Case, Server Rack, NAS 4/8/12, Tape, Tank, Recovery)
# ---------------------------------------------------------------------------
def case_front():
    t = sym_chassis(3, 1, 10, 14)
    sym_bay(t, 5, 3, 6, 7, N0)
    for y in (5, 8):
        t.rect(6, y, 4, 1, H3)
    t.rect(5, 11, 6, 1, N1).rect(6, 11, 4, 1, G3)
    t.orange_bar(5, 1, 6)
    return t

def case_side():
    t = sym_chassis(1, 1, 14, 14)
    t.rect(3, 3, 10, 10, N2)
    sym_vents(t, 4, 5, 8, 3)
    t.orange_bar(4, 2, 8).orange_bar(4, 13, 8)
    return t

def case_side_window():
    t = sym_chassis(1, 1, 14, 14)
    t.rect(2, 2, 12, 12, N1).rect(3, 3, 10, 10, None)
    t.dots(A5, (4, 5), (5, 4)).dots(B3, (4, 6), (5, 5), (6, 4), (10, 11), (11, 10))
    return t

def case_top():
    t = sym_chassis(3, 1, 10, 14)
    t.frame(5, 4, 6, 8, N1).rect(6, 5, 4, 6, N2)
    t.wear([(7, 6, +3), (8, 9, -3)])
    return t

def case_back():
    t = sym_chassis(3, 1, 10, 14)
    sym_vents(t, 5, 4, 6, 3)
    t.rect(6, 11, 4, 1, N0).dot(7, 11, G2).dot(8, 11, O2)
    return t

def nas_front():
    t = sym_strip(sym_bay(sym_chassis(), 2, 3, 12, 8, N0), G3)
    t.orange_bar(4, 1, 8)
    for x in COLS:
        sym_tray(t, x, 4, 7, G2)
    return t

def nas_front_8():
    t = sym_strip(sym_bay(sym_chassis(), 2, 3, 12, 8, N0), G3)
    t.orange_bar(4, 1, 8)
    for y in (4, 8):
        for x in COLS:
            sym_tray(t, x, y, 3, G2)
    return t

def nas_front_12():
    t = sym_strip(sym_bay(sym_chassis(), 2, 2, 12, 9, N0), G3)
    for y in (3, 6, 9):
        for x in COLS:
            sym_tray(t, x, y, 2, G2)
    return t

def rack_front():
    t = sym_rack_rails(Tex(N0))
    for y in (1, 4, 7, 10, 13):
        t.rect(3, y, 10, 2, N3).rect(3, y, 10, 1, N4)
        t.rect(4, y + 1, 4, 1, N1).dot(11, y + 1, G3)
    return t

def rack_side():
    t = sym_chassis()
    t.rect(3, 3, 10, 10, N2).frame(3, 3, 10, 10, N1)
    for y in range(4, 12, 2):
        for x in range(4, 12, 2):
            t.dot(x, y, N0)
    t.orange_bar(4, 2, 8).orange_bar(4, 13, 8)
    return t

def nas_rack():
    t = sym_rack_rails(Tex(N0))
    for y in (2, 6, 10):
        for x in COLS:
            sym_tray(t, x, y, 3, G2)
    t.rect(2, 14, 12, 1, N3).dot(12, 14, G3)
    return t

def server_unit():
    t = sym_bay(sym_rack_rails(Tex(N3)), 3, 3, 10, 4, N0)
    for y in (9, 12):
        t.rect(3, y, 10, 2, H3).rect(11, y, 2, 2, G3)
    return t

def battery_backup():
    t = sym_strip(sym_bay(sym_chassis(), 2, 3, 12, 8, N0), G3)
    for x in COLS:
        t.rect(x, 4, 2, 2, H4).rect(x, 6, 2, 5, G2)
    return t

def fan_unit():
    t = sym_chassis()
    t.ring(8, 8, 5.6, N0).ring(8, 8, 5.6, N2, 4.9)
    t.rect(7, 4, 2, 3, H3).rect(9, 7, 3, 2, H3).rect(7, 9, 2, 3, H3).rect(4, 7, 3, 2, H3)
    t.dots(H2, (9, 5), (10, 9), (6, 10), (5, 6)).rect(7, 7, 2, 2, H4)
    return t

def power_strip():
    t = sym_bay(sym_chassis(), 4, 2, 8, 12, N0)
    for y in (3, 7, 11):
        t.rect(5, y, 6, 3 if y < 11 else 2, H3).dots(N0, (6, y + 1), (9, y + 1))
    return t

def patch_panel():
    return sym_cells(sym_machine(O2, orange_top=True), (4, 8), H4, O2)

def tape_library():
    return sym_cells(sym_machine(G3, orange_top=True), (4, 8), H4, O2)

def tape_library_side():
    return machine_side()

def recovery_bench():
    t = sym_machine(O3, orange_top=True)
    t.frame(4, 4, 8, 6, O2).rect(6, 4, 4, 1, N1).rect(6, 9, 4, 1, N1).rect(6, 6, 4, 2, T3)
    return t

# ---------------------------------------------------------------------------
# 4. NETWORKING (Switches, Repeater, Router, Wall Socket, Dish, Entangled Link, WiFi)
# ---------------------------------------------------------------------------
def switch_8():
    return sym_cells(sym_machine(G3, orange_top=True), (6,), H4, Y3)

def switch_24():
    return sym_cells(sym_machine(G3, orange_top=True), (4, 8), H4, Y3)

def switch_48():
    t = sym_machine(B3, orange_top=True)
    for y in (4, 6, 8):
        for x in GRID:
            t.rect(x, y, 2, 1, Y3)
    return t

def router_front(lamps=(G1, O1, B1)):
    t = sym_cells(sym_machine(G3, orange_top=True), (8,), H4, Y3)
    for x, c in zip(GRID, lamps):
        t.rect(x, 4, 2, 2, c)
    return t

def router_front_on():
    return router_front((G3, O3, B3))

def repeater():
    t = sym_chassis()
    t.rect(1, 6, 14, 4, N1).rect(1, 7, 14, 2, O2)
    t.rect(5, 4, 6, 8, N4).frame(5, 4, 6, 8, N2)
    t.rect(7, 7, 2, 2, G3)
    return t

def wall_socket():
    t = sym_chassis(0, 0, 16, 16, outer=A2, rim=A4, inner=A3, bolt=A2, fill=A4)
    t.rect(4, 5, 8, 6, H3).rect(5, 6, 6, 4, N0).rect(5, 9, 6, 1, Y3)
    t.dots(Y1, (6, 9), (8, 9), (10, 9)).dot(11, 5, G3)
    t.rect(7, 2, 2, 1, A2).rect(7, 13, 2, 1, A2)
    return t

def conduit_block():
    t = sym_chassis()
    for y in (4, 10):
        t.orange_bar(2, y, 12).rect(2, y + 1, 12, 1, O1)
    return t

def cable_cover_block():
    t = sym_chassis()
    t.rect(4, 4, 8, 8, N4).frame(4, 4, 8, 8, N2)
    t.wear([(6, 6, +3), (9, 9, -3)])
    return t

def wifi_ap():
    t = Tex(A4).frame(0, 0, 16, 16, A2)
    t.ring(8, 8, 6.0, A3).ring(8, 8, 5.0, A5).ring(8, 8, 3.0, A4)
    t.rect(7, 7, 2, 2, G3)
    return t

def dish_antenna():
    t = Tex(N2).ring(8, 8, 7.6, H3).ring(8, 8, 6.6, H4).ring(8, 8, 4.4, H3)
    t.rect(7, 7, 2, 2, O3)
    t.dots(H2, (4, 4), (11, 4), (4, 11), (11, 11))
    return t

def entangled_link():
    t = sym_machine(P3, orange_top=False)
    for d, c in ((4, P1), (3, P2), (1.5, P3)):
        for y in range(3, 11):
            for x in range(3, 13):
                if abs(x - 7.5) + abs(y - 6.5) <= d:
                    t.dot(x, y, c)
    return t

# ---------------------------------------------------------------------------
# 5. TERMINALS, AUTOMATION, CHIPS (Fabricator, Lithography, Display, Intrusion)
# ---------------------------------------------------------------------------
def fabricator_front():
    t = sym_machine(O3, orange_top=True)
    for y in (4, 6, 8):
        for x in GRID:
            t.rect(x, y, 2, 1, O2)
    return t

def lithography_front(c=O2, core=B2, lamp=O3):
    t = sym_machine(lamp, orange_top=True)
    t.frame(4, 4, 8, 6, c).rect(6, 6, 4, 2, core)
    return t

def lithography_front_on():
    return lithography_front(O3, B4, O3)

def item_display():
    return sym_bay(sym_chassis(), 3, 3, 10, 9, N0)

def intrusion_kit_front():
    t = sym_machine(R3)
    t.frame(4, 4, 8, 6, R1).rect(6, 6, 4, 2, R3)
    return t

# ---------------------------------------------------------------------------
# 6. CLEAN ROOM (Wall, Glass, Filter, Controller, Door — Unshaded Symmetrical)
# ---------------------------------------------------------------------------
def clean_wall():
    t = clean_chassis()
    t.rect(3, 7, 10, 2, A4).dots(A2, (3, 3), (12, 3), (3, 12), (12, 12))
    return t

def clean_glass():
    t = Tex(None)
    t.frame(0, 0, 16, 16, A2).frame(1, 1, 14, 14, A4)
    t.dots(A5, (3, 4), (4, 3), (4, 4), (11, 12), (12, 11))
    t.dots(B4, (5, 3), (3, 5), (12, 10), (10, 12))
    return t

def clean_filter():
    t = clean_chassis()
    t.rect(2, 2, 12, 12, A2)
    for y in range(2, 14, 2):
        t.rect(2, y, 12, 1, A4)
    for x in (5, 10):
        t.rect(x, 2, 1, 12, A3)
    t.dots(B3, (7, 1), (8, 1))
    return t

def clean_controller(c=N1, bar=A2, lamp=A2):
    t = clean_chassis()
    sym_bay(t, 3, 3, 10, 8, c)
    sym_strip(t, lamp)
    t.frame(4, 4, 8, 6, bar).rect(6, 6, 4, 2, bar)
    return t

def clean_controller_on():
    return clean_controller(N0, T2, G3).rect(6, 6, 4, 2, G3)

def clean_door_bottom():
    t = Tex(A5)
    t.rect(0, 0, 1, 16, A2).rect(15, 0, 1, 16, A2).rect(0, 15, 16, 1, A2)
    t.rect(1, 0, 1, 15, A4).rect(14, 0, 1, 15, A4)
    t.rect(2, 3, 12, 2, B3)
    t.rect(2, 10, 12, 5, A3).rect(2, 10, 12, 1, A2)
    t.rect(11, 0, 2, 3, H3)
    return t

def clean_door_top():
    t = Tex(A5)
    t.rect(0, 0, 1, 16, A2).rect(15, 0, 1, 16, A2).rect(0, 0, 16, 1, A2)
    t.rect(1, 1, 14, 1, A4).rect(1, 1, 1, 15, A4).rect(14, 1, 1, 15, A4)
    t.rect(6, 2, 4, 1, N2).dots(G3, (7, 2), (8, 2))
    t.rect(3, 4, 10, 8, H3).rect(4, 5, 8, 6, None)
    t.dots(A5, (5, 6), (6, 5)).dots(B4, (5, 7), (6, 6), (10, 9))
    t.rect(11, 13, 2, 3, H3)
    return t

# ---------------------------------------------------------------------------
# 7. QUANTUM FAMILY (Cryostat, Port, Condenser, Scanner, Replicator, World Loader/Ports/Edge)
# ---------------------------------------------------------------------------
def cryostat_side():
    t = sym_bay(sym_chassis(), 4, 3, 8, 10, N0)
    t.rect(5, 4, 6, 8, B2).rect(6, 5, 4, 6, B3)
    for y in (4, 11):
        t.rect(4, y, 8, 1, H3)
    return t

def matter_condenser_front():
    t = sym_machine(P3)
    for x in (4, 9):
        for y in (4, 8):
            t.rect(x, y, 3, 2, P2)
    return t.rect(6, 6, 4, 2, P4)

def scanner_front():
    t = sym_machine(P3)
    for y in (4, 9):
        t.rect(4, y, 8, 1, P2)
    return t.rect(4, 6, 8, 2, P4)

def replicator_front():
    t = sym_machine(P3)
    for x in (4, 10):
        t.rect(x, 4, 2, 6, P2)
    return t.rect(7, 4, 2, 6, P4)

def quantum_port(ringed=N1, pin=N2):
    t = sym_chassis(fill=N3)
    t.ring(8, 8, 5.4, O2).ring(8, 8, 4.4, O3).ring(8, 8, 3.5, N0).ring(8, 8, 2.0, O2)
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        t.rect(x, y, 2, 2, pin)
    return t.rect(7, 0, 2, 2, ringed).rect(7, 14, 2, 2, ringed).rect(0, 7, 2, 2, ringed).rect(14, 7, 2, 2, ringed)

def quantum_port_on():
    return quantum_port(P3, P3)

def world_loader_front(edge=P1, lamp=N4, pad=P2):
    t = sym_machine(lamp)
    for y in (4, 6, 8):
        for x in GRID:
            t.rect(x, y, 2, 1, pad)
    return t.rect(7, 4, 2, 6, edge)

def world_loader_front_on():
    return world_loader_front(P4, P3, P2)

def world_socket(lamp=N3, hoop=P2):
    t = sym_chassis()
    t.rect(4, 4, 8, 8, N1).rect(5, 5, 6, 6, N0)
    t.ring(8, 8, 2.8, hoop).ring(8, 8, 1.5, N0)
    return t.rect(5, 2, 6, 1, lamp).rect(5, 13, 6, 1, lamp)

def world_socket_on():
    return world_socket(P3, P4)

def world_port_in():
    return world_socket(B1, B2)

def world_port_in_on():
    return world_socket(B4, B3)

def world_port_out():
    return world_socket(O1, O2)

def world_port_out_on():
    return world_socket(O3, O3)

def world_edge():
    t = Tex(N0)
    t.dots(P1, (3, 2), (12, 5), (6, 9), (1, 13), (14, 12))
    t.dots(P2, (9, 13), (5, 5)).dot(11, 1, N4)
    return t

# ---------------------------------------------------------------------------
# 8. RUINS (Weathered Netherite Casing, Ruined Rack, Cracked Screen)
# ---------------------------------------------------------------------------
def ruined_casing():
    t = sym_chassis()
    t.rect(3, 3, 10, 10, N2)
    for x, y in ((2, 2), (3, 2), (2, 3), (11, 11), (12, 11), (12, 12), (11, 12)):
        t.dot(x, y, W1 if (x + y) % 2 else O0)
    for x, y in ((11, 2), (10, 3), (9, 4), (9, 5), (8, 6), (7, 7), (6, 8), (5, 9), (4, 10), (3, 11)):
        t.dot(x, y, N0)
    for x, y in ((10, 4), (8, 5), (7, 6), (6, 7), (5, 8)):
        t.dot(x, y, N1)
    t.dots(O2, (8, 7), (7, 8)).dots(N1, (13, 2), (2, 13))
    return t

def ruined_rack():
    t = Tex(N1).frame(0, 0, 16, 16, N2).rect(1, 1, 1, 14, N4).rect(14, 1, 1, 14, N4).rect(2, 1, 12, 14, N0)
    t.dots(O0, (1, 4), (1, 11), (14, 6), (14, 12))
    t.rect(3, 1, 9, 2, N3).rect(3, 1, 9, 1, N4).dot(11, 2, N2)
    t.dots(O2, (5, 4), (5, 5), (6, 6)).dots(B2, (9, 4), (10, 5), (10, 6))
    t.rect(4, 7, 10, 2, N3).rect(4, 7, 7, 1, N4).dot(12, 8, R2)
    t.dots(R2, (4, 10), (5, 11), (5, 12)).dots(G2, (11, 10), (11, 11))
    t.rect(3, 13, 10, 2, N3).rect(3, 13, 5, 1, N4).dots(W1, (9, 13), (10, 14))
    return t

def cracked_screen():
    t = sym_bay(sym_chassis(), 3, 3, 10, 8, N0)
    t.dot(6, 6, A5)
    for x, y in ((5, 5), (4, 4), (3, 3), (7, 5), (8, 4), (10, 3), (5, 7), (4, 8), (3, 9), (7, 7), (8, 8), (9, 8), (10, 9), (11, 10), (6, 8), (6, 9)):
        t.dot(x, y, H4 if (x + y) % 2 else H2)
    t.dots(T2, (9, 5), (10, 5), (4, 10)).dots(T1, (8, 6), (9, 6))
    t.rect(5, 12, 6, 1, N1).dot(12, 12, N2).dots(W1, (13, 13), (2, 13))
    return t

# ---------------------------------------------------------------------------
# 9. CONNECTED TEXTURES (4-Way Symmetrical, Unshaded — Zero Directional Shading!)
# ---------------------------------------------------------------------------
TILES = (
    ("", False, False, False),
    ("_h", True, False, False),
    ("_v", False, True, False),
    ("_corner", True, True, False),
    ("_none", True, True, True),
)

def edges_sym(side, vertical, diagonal):
    """Distance to nearest unjoined boundary (1, 2, 3, or 4) — purely symmetrical, NO directional 'low' shade."""
    def open_at(x, y):
        dx, dy = x // 16, y // 16
        if dx and dy:
            return not diagonal
        return bool(dx and not side) or bool(dy and not vertical)
    near = lambda x, y, lo, hi: any(open_at(x + i, y + j) for i in range(lo, hi + 1) for j in range(lo, hi + 1))
    out = {}
    for y in range(16):
        for x in range(16):
            out[x, y] = next((r for r in (1, 2, 3) if near(x, y, -r, r)), 4)
    return out

def build_tile(paint_fn, joins, base=N3):
    t = Tex(base)
    for (x, y), reach in edges_sym(*joins).items():
        t.dot(x, y, paint_fn(x, y, reach))
    return t

def ct_clean_wall(x, y, reach):
    if reach == 1: return A2
    if reach == 2: return A4
    return A4 if (x == 0 or y == 0) else A5

GLINT_CLEAN = {(3, 4): A5, (4, 3): A5, (4, 4): A5, (5, 3): B4, (3, 5): B4, (11, 12): B4, (12, 11): B4}
def ct_clean_glass(x, y, reach):
    if reach == 1: return A2
    if reach == 2: return A4
    return GLINT_CLEAN.get((x, y))

LOUVRE_CLEAN = (A2, A4, A3, A4)
def ct_clean_filter(x, y, reach):
    if reach == 1: return A2
    if reach == 2: return A4
    return A3 if reach == 3 else LOUVRE_CLEAN[y % 4]

def ct_quantum_casing(lit):
    seam = P3 if lit else N1
    def paint(x, y, reach):
        if reach == 1: return N4
        if reach == 2: return N2
        if reach == 3: return N3
        if lit and (x in (0, 15) and 6 <= y <= 9 or y in (0, 15) and 6 <= x <= 9):
            return P3
        if 7 <= x <= 8 and 7 <= y <= 8:
            return P3 if lit else N4
        return seam if (x == 0 or y == 0) else N3
    return paint

GLINT_Q = {(3, 4): P3, (4, 3): P3, (4, 4): A5, (5, 3): P2, (3, 5): P2, (11, 12): P2, (12, 11): P2}
def ct_quantum_glass(lit):
    def paint(x, y, reach):
        if reach == 1: return N4
        if reach == 2: return P2 if lit else N3
        return GLINT_Q.get((x, y))
    return paint

GLINT_TANK = {(3, 4): A5, (4, 3): A5, (4, 4): A5, (5, 3): A3, (3, 5): A3, (11, 12): A3, (12, 11): A3}
def ct_fluid_tank(any_join):
    def paint(x, y, reach):
        if reach == 1: return N4
        if reach == 2: return O2
        return None if any_join else GLINT_TANK.get((x, y))
    return paint

def ct_quantum_plate(x, y, reach):
    if reach == 1: return N4
    if reach == 2: return P2
    if (x % 8 in (0, 7)) and (y % 8 in (0, 7)):
        return P2
    return N2 if (x % 8 == 0 or y % 8 == 0) else N3

# ---------------------------------------------------------------------------
# Generate Everything + Optional Contact Sheet
# ---------------------------------------------------------------------------
def generate_all(out_dir: Path, sheet_path: Path = None, include_cleanroom: bool = False):
    out_dir.mkdir(parents=True, exist_ok=True)
    generated = []

    def emit(name, tex_obj):
        if not include_cleanroom and (name.startswith("clean_") or name.startswith("quantum_plate")):
            return
        tex_obj.save(out_dir, name)
        generated.append((name, tex_obj))

    # Static 16x16 blocks
    STATIC = [
        ("generator_front", generator_front(False)),
        ("generator_side", generator_side(False)),
        ("generator_side_on", generator_side(True)),
        ("generator_top", generator_top()),
        ("generator_bottom", generator_bottom()),
        ("machine_side", machine_side()),
        ("machine_top", machine_top()),
        ("power_injector", power_injector()),
        ("capacitor_shell", capacitor_shell()),
        ("capacitor_end", capacitor_end()),
        ("case_front", case_front()),
        ("case_side", case_side()),
        ("case_side_window", case_side_window()),
        ("case_top", case_top()),
        ("case_back", case_back()),
        ("nas_front", nas_front()),
        ("nas_front_8", nas_front_8()),
        ("nas_front_12", nas_front_12()),
        ("nas_rack", nas_rack()),
        ("rack_front", rack_front()),
        ("rack_side", rack_side()),
        ("server_unit", server_unit()),
        ("battery_backup", battery_backup()),
        ("fan_unit", fan_unit()),
        ("power_strip", power_strip()),
        ("patch_panel", patch_panel()),
        ("tape_library", tape_library()),
        ("tape_library_side", tape_library_side()),
        ("recovery_bench", recovery_bench()),
        ("switch_8", switch_8()),
        ("switch_24", switch_24()),
        ("switch_48", switch_48()),
        ("router_front", router_front()),
        ("router_front_on", router_front_on()),
        ("repeater", repeater()),
        ("wall_socket", wall_socket()),
        ("conduit_block", conduit_block()),
        ("cable_cover_block", cable_cover_block()),
        ("wifi_ap", wifi_ap()),
        ("dish_antenna", dish_antenna()),
        ("entangled_link", entangled_link()),
        ("fabricator_front", fabricator_front()),
        ("lithography_front", lithography_front()),
        ("lithography_front_on", lithography_front_on()),
        ("item_display", item_display()),
        ("intrusion_kit_front", intrusion_kit_front()),
        ("clean_controller", clean_controller()),
        ("clean_controller_on", clean_controller_on()),
        ("clean_door_bottom", clean_door_bottom()),
        ("clean_door_top", clean_door_top()),
        ("cryostat_side", cryostat_side()),
        ("matter_condenser_front", matter_condenser_front()),
        ("scanner_front", scanner_front()),
        ("replicator_front", replicator_front()),
        ("quantum_port", quantum_port()),
        ("quantum_port_on", quantum_port_on()),
        ("world_loader_front", world_loader_front()),
        ("world_loader_front_on", world_loader_front_on()),
        ("world_socket", world_socket()),
        ("world_socket_on", world_socket_on()),
        ("world_port_in", world_port_in()),
        ("world_port_in_on", world_port_in_on()),
        ("world_port_out", world_port_out()),
        ("world_port_out_on", world_port_out_on()),
        ("world_edge", world_edge()),
        ("ruined_casing", ruined_casing()),
        ("ruined_rack", ruined_rack()),
        ("cracked_screen", cracked_screen()),
    ]
    for name, tex in STATIC:
        emit(name, tex)

    # Animated 4-frame Coal Generator lit front (16x64 + .mcmeta)
    frames = [generator_front(True, i) for i in range(4)]
    write_png(out_dir / "generator_front_on.png", 16, 64, [row for fr in frames for row in fr.p])
    (out_dir / "generator_front_on.png.mcmeta").write_text(
        '{\n  "animation": {\n    "frametime": 4,\n    "frames": [0, 1, 2, 3, 2, 1]\n  }\n}\n',
        encoding="utf-8",
    )
    generated.append(("generator_front_on", frames[0]))

    # Multi-level Battery Bank & Capacitor Gauge (0..4)
    for lvl in range(5):
        emit(f"battery_bank_{lvl}", battery_bank(lvl))
        emit(f"capacitor_gauge_{lvl}", capacitor_gauge(lvl))

    # Connected Textures (base + _h, _v, _corner, _none)
    for suffix, *joins in TILES:
        emit(f"clean_wall{suffix}", build_tile(ct_clean_wall, joins, A5))
        emit(f"clean_glass{suffix}", build_tile(ct_clean_glass, joins, None))
        emit(f"clean_filter{suffix}", build_tile(ct_clean_filter, joins, A4))
        for on in ("", "_on"):
            emit(f"quantum_casing{on}{suffix}", build_tile(ct_quantum_casing(bool(on)), joins, N3))
            emit(f"quantum_glass{on}{suffix}", build_tile(ct_quantum_glass(bool(on)), joins, None))
        emit(f"fluid_tank{suffix}", build_tile(ct_fluid_tank(any(joins)), joins, None))
        emit(f"quantum_plate{suffix}", build_tile(ct_quantum_plate, joins, N3))

    if sheet_path:
        # Render a crisp contact sheet of all key non-duplicate base textures (exclude _h/_v/_corner/_none suffixes to keep sheet readable)
        showcase = [(n, t) for n, t in generated if not any(n.endswith(s) for s in ("_h", "_v", "_corner", "_none"))]
        cols = 11
        rows = math.ceil(len(showcase) / cols)
        sc = 4  # 64x64 per tile
        pad = 12
        w = cols * (16 * sc + pad) + pad
        h = rows * (16 * sc + pad) + pad
        bg = (24, 26, 31)
        canvas = [[bg for _ in range(w)] for _ in range(h)]
        for idx, (name, tex) in enumerate(showcase):
            r, c = divmod(idx, cols)
            ox = pad + c * (16 * sc + pad)
            oy = pad + r * (16 * sc + pad)
            # Subtle checkerboard behind transparent pixels
            for ty in range(16):
                for tx in range(16):
                    px = tex.p[ty][tx]
                    col = px[:3] if px is not None else ((36, 39, 46) if (tx + ty) % 2 == 0 else (30, 33, 39))
                    for sy in range(sc):
                        for sx in range(sc):
                            canvas[oy + ty * sc + sy][ox + tx * sc + sx] = col
        write_png(sheet_path, w, h, canvas)

    print(f"Generated {len(generated)} block textures (+ generator_front_on.png.mcmeta) in {out_dir}")

if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default=str(Path(__file__).resolve().parent.parent / "textures" / "block"))
    ap.add_argument("--sheet", default=None)
    ap.add_argument("--include-cleanroom", action="store_true")
    args = ap.parse_args()
    generate_all(Path(args.out), Path(args.sheet) if args.sheet else None, include_cleanroom=args.include_cleanroom)
