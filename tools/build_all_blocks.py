"""
Siliconics — Unified Block & Glow Part Texture Generator (Style Language v5)
Generates ALL block textures (excluding Clean Room & Quantum Plate unless --include-cleanroom),
upgraded detailed glowing areas (zero flat neon squares), sturdy Fluid Tank (3px bolted armor),
redesigned Armored Quantum Casing & Glass, hollow-machine interior detail textures,
and upgraded detailed glow/LED part textures in textures/part/.

Pure Python stdlib only (zero Pillow/numpy dependency).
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

# Sterile pale-alloy ramp (Wall Socket / glass highlights)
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
O4 = hex_rgb("#FFD27D")

# EnderIO-style green status / power accents
G0 = hex_rgb("#132E18")
G1 = hex_rgb("#1F632B")
G2 = hex_rgb("#35B544")
G3 = hex_rgb("#7CFF78")
G4 = hex_rgb("#D2FFD0")

# Gold / Amber (contacts, coils, pins)
Y1 = hex_rgb("#7A5A1A")
Y2 = hex_rgb("#B88928")
Y3 = hex_rgb("#E2B84A")
Y4 = hex_rgb("#FFF0A8")

# Copper (pipes, seals, coils)
C0 = hex_rgb("#542916")
C1 = hex_rgb("#854424")
C2 = hex_rgb("#B86538")
C3 = hex_rgb("#DF8D58")

# Tech Blue / Cyan (UV lithography, cooling, glass glints)
B0 = hex_rgb("#14263D")
B1 = hex_rgb("#224B78")
B2 = hex_rgb("#397EC2")
B3 = hex_rgb("#6EC2F5")
B4 = hex_rgb("#C9F0FF")

# Teal (recovery laser, diagnostic scan, glitched screen)
T0 = hex_rgb("#133336")
T1 = hex_rgb("#1F5D61")
T2 = hex_rgb("#369E9E")
T3 = hex_rgb("#7CE3DF")
T4 = hex_rgb("#D4FFFC")

# Quantum Purple / Violet
P0 = hex_rgb("#221438")
P1 = hex_rgb("#442670")
P2 = hex_rgb("#7544BA")
P3 = hex_rgb("#B382F2")
P4 = hex_rgb("#E8D6FF")

# Red / Rust (warnings, intrusion, ruins)
R0 = hex_rgb("#3D1418")
R1 = hex_rgb("#782428")
R2 = hex_rgb("#C23F3C")
R3 = hex_rgb("#F57A70")
R4 = hex_rgb("#FFD0CC")
W1 = hex_rgb("#4F3A28")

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
# Core Reusable Primitives (Unshaded, 4-Way Symmetrical, Detailed LEDs)
# ---------------------------------------------------------------------------
def sym_chassis(x0=0, y0=0, w=16, h=16, outer=N2, rim=N4, inner=N3, bolt=N5, fill=N3):
    t = Tex(fill)
    x1, y1 = x0 + w - 1, y0 + h - 1
    t.rect(x0, y0, w, h, fill)
    t.frame(x0, y0, w, h, outer)
    t.frame(x0 + 1, y0 + 1, w - 2, h - 2, rim)
    t.dots(bolt, (x0 + 1, y0 + 1), (x1 - 1, y0 + 1), (x0 + 1, y1 - 1), (x1 - 1, y1 - 1))
    if w >= 6 and h >= 6:
        t.frame(x0 + 2, y0 + 2, w - 4, h - 4, inner)
        t.dots(bolt, (x0 + 2, y0 + 2), (x1 - 2, y0 + 2), (x0 + 2, y1 - 2), (x1 - 2, y1 - 2))
    if w == 16 and h == 16:
        t.wear([(4, 1, +3), (11, 1, -3), (5, 14, -3), (10, 14, +3), (1, 5, +3), (1, 10, -3), (14, 6, -3), (14, 9, +3)])
    return t

def sym_bay(t, x=3, y=3, w=10, h=8, c=N0):
    t.frame(x - 1, y - 1, w + 2, h + 2, N1)
    t.rect(x, y, w, h, c)
    return t

def sym_strip(t, lamp_hi=G3, lamp_mid=None, y=12):
    """Segmented micro-LED status bezel ([bright][mid][sep][bright]) — never a flat neon bar!"""
    if lamp_mid is None:
        lamp_mid = {G3: G2, G2: G1, O3: O2, O2: O1, P3: P2, P4: P2, B3: B2, R3: R2, N3: N2, N4: N2}.get(lamp_hi, N2)
    t.rect(5, y, 6, 1, N1)
    t.dot(6, y, lamp_hi).dot(7, y, lamp_mid).dot(8, y, N2).dot(9, y, lamp_hi)
    return t

def sym_machine(lamp=G3, c=N0, orange_top=False):
    t = sym_chassis()
    if orange_top:
        t.orange_bar(4, 1, 8)
    return sym_strip(sym_bay(t, 3, 3, 10, 8, c), lamp)

def sym_tray(t, x, y, h, lamp=G2):
    t.rect(x, y, 2, h, H3).rect(x, y, 2, 1, H4)
    # Recessed micro-LED + dark drive latch instead of flat green stripe
    t.dot(x, y + h - 1, G3 if lamp == G2 else lamp).dot(x + 1, y + h - 1, N1)
    return t

def sym_cells(t, rows, top=H4, foot=Y3):
    for y in rows:
        for x in (4, 7, 10):
            t.rect(x, y, 2, 1, top).dot(x, y + 1, foot).dot(x + 1, y + 1, Y2 if foot == Y3 else O1)
    return t

def sym_vents(t, x, y, w, n):
    for j in range(y, y + 2 * n, 2):
        t.rect(x, j, w, 1, N0).rect(x, j + 1, w, 1, N4)
    return t

def sym_rack_rails(t):
    t.rect(0, 0, 16, 1, N4).rect(0, 15, 16, 1, N4)
    t.rect(0, 1, 2, 14, N4).rect(14, 1, 2, 14, N4)
    t.dots(N1, (0, 2), (0, 7), (0, 13), (15, 2), (15, 7), (15, 13))
    t.wear([(1, 4, +3), (1, 11, -3), (14, 5, -3), (14, 10, +3)])
    return t

COLS = (2, 5, 9, 12)
GRID = (4, 7, 10)

# ---------------------------------------------------------------------------
# 1. POWER FAMILY (Fuel Generator, Battery Bank, Capacitor, Power Injector)
# ---------------------------------------------------------------------------
def generator_front(lit=False, frame=0):
    t = sym_chassis()
    t.rect(2, 3, 12, 4, N0)
    for bx in (4, 7, 8, 11):
        t.dot(bx, 3, H2).dot(bx, 4, H3).dot(bx, 5, H3).dot(bx, 6, H2)
    t.wear([(4, 4, +3), (7, 5, +3), (8, 4, -3), (11, 5, -3)])
    t.rect(2, 7, 12, 1, N4).dot(2, 7, N3).dot(13, 7, N3)
    t.dot(2, 8, O0).dot(13, 8, O0).orange_bar(3, 8, 10)
    # Detailed framed corner status LEDs (bezel + bright core)
    for lx in (2, 13):
        t.dot(lx, 2, G4 if lit else G0).dot(lx, 1, G1 if lit else N4)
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
    # 4-prong stepped hopper-iron socket + faceted emerald optical iris (NOT a flat 2x2 square!)
    t.rect(5, 5, 6, 6, H3).dots(H2, (5, 5), (10, 5), (5, 10), (10, 10))
    t.rect(6, 6, 4, 4, N0).dots(H4, (6, 6), (9, 6), (6, 9), (9, 9))
    if lit:
        t.dots(G1, (7, 6), (8, 6), (7, 9), (8, 9), (6, 7), (6, 8), (9, 7), (9, 8))
        t.dot(7, 7, G4).dot(8, 7, G2).dot(7, 8, G2).dot(8, 8, G3)
    else:
        t.rect(7, 7, 2, 2, G0).dot(7, 7, H2)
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

def battery_bank_side(lit=False):
    """Matching Fuel Generator stepped 4-prong hopper-iron green power socket on Battery Bank sides & back."""
    t = sym_chassis()
    t.rect(3, 3, 10, 10, N2).frame(3, 3, 10, 10, N1)
    t.rect(4, 7, 8, 2, N3)
    t.wear([(4, 4, +3), (11, 4, -3), (4, 11, -3), (11, 11, +3)])
    t.orange_bar(4, 2, 8).orange_bar(4, 13, 8)
    # 4-prong stepped hopper-iron socket + faceted emerald optical iris (identical language to Fuel Generator!)
    t.rect(5, 5, 6, 6, H3).dots(H2, (5, 5), (10, 5), (5, 10), (10, 10))
    t.rect(6, 6, 4, 4, N0).dots(H4, (6, 6), (9, 6), (6, 9), (9, 9))
    if lit:
        t.dots(G1, (7, 6), (8, 6), (7, 9), (8, 9), (6, 7), (6, 8), (9, 7), (9, 8))
        t.dot(7, 7, G4).dot(8, 7, G2).dot(7, 8, G2).dot(8, 8, G3)
    else:
        t.rect(7, 7, 2, 2, G0).dot(7, 7, H2)
    return t

def battery_bank_top(lit=False):
    """Symmetrical Battery Bank top chassis with centered 4-prong hopper-iron green power socket."""
    t = sym_chassis()
    t.rect(3, 3, 10, 10, N2).frame(3, 3, 10, 10, N1)
    t.rect(7, 3, 2, 10, N3).rect(3, 7, 10, 2, N3)
    t.dots(N5, (4, 4), (11, 4), (4, 11), (11, 11))
    t.wear([(4, 6, +3), (11, 9, -3), (6, 4, -3), (9, 11, +3)])
    # Matching 4-prong stepped hopper-iron green power socket (5..11)
    t.rect(5, 5, 6, 6, H3).dots(H2, (5, 5), (10, 5), (5, 10), (10, 10))
    t.rect(6, 6, 4, 4, N0).dots(H4, (6, 6), (9, 6), (6, 9), (9, 9))
    if lit:
        t.dots(G1, (7, 6), (8, 6), (7, 9), (8, 9), (6, 7), (6, 8), (9, 7), (9, 8))
        t.dot(7, 7, G4).dot(8, 7, G2).dot(7, 8, G2).dot(8, 8, G3)
    else:
        t.rect(7, 7, 2, 2, G0).dot(7, 7, H2)
    return t

def battery_bank(lit):
    """Segmented dark-glass energy tubes with individual glowing charge ribs & specular edge!"""
    t = sym_strip(sym_bay(sym_chassis(), 2, 3, 12, 8, N0), G3 if lit else N3)
    t.orange_bar(4, 1, 8)
    for i, x in enumerate(COLS):
        t.rect(x, 3, 2, 1, H3).rect(x, 4, 2, 1, O2)
        if i < lit:
            t.rect(x, 5, 2, 5, G0)
            t.dot(x, 5, G3).dot(x + 1, 5, G2)
            t.dot(x, 6, G1).dot(x + 1, 6, G0)
            t.dot(x, 7, G4).dot(x + 1, 7, G3)
            t.dot(x, 8, G1).dot(x + 1, 8, G0)
            t.dot(x, 9, G3).dot(x + 1, 9, G2)
        else:
            t.rect(x, 5, 2, 5, N1)
            t.dot(x, 5, N3).dot(x, 7, N3).dot(x, 9, N3)
        t.rect(x, 10, 2, 1, H2)
    return t

def capacitor_shell():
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
    """Segmented dark-glass horizontal charge bars with cell tick dividers & bright core filament!"""
    t = Tex(N1)
    for i in range(4):
        y = 12 - i * 4
        if i < lit:
            t.rect(0, y, 16, 3, G0).rect(1, y, 14, 3, G1)
            t.rect(1, y + 1, 14, 1, G3)
            for sx in (3, 7, 8, 12):
                t.dot(sx, y + 1, G4)
            for dx in (5, 10):
                t.rect(dx, y, 1, 3, G0)  # segmented cell divider ribs
        else:
            t.rect(0, y, 16, 3, N1).rect(1, y + 1, 14, 1, N2)
            for dx in (5, 10):
                t.rect(dx, y, 1, 3, N0)
    return t

def power_injector():
    """Copper-clamped glass plasma conduit with bright inner filament (replaces flat green square!)."""
    t = sym_machine(G3, orange_top=True)
    t.frame(4, 4, 8, 6, O1).rect(5, 4, 6, 1, O3).rect(5, 9, 6, 1, O3)
    t.dots(H3, (4, 4), (11, 4), (4, 9), (11, 9))
    t.rect(5, 5, 6, 4, G0).rect(5, 6, 6, 2, G2)
    t.rect(6, 6, 4, 2, G3).dot(7, 6, G4).dot(8, 7, G4)
    t.dots(G1, (5, 6), (10, 6), (5, 7), (10, 7))
    return t

# ---------------------------------------------------------------------------
# 2. SHARED MACHINE CHASSIS & HOLLOW-BAY DETAIL TEXTURES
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

# Dedicated hollow-machine frame & interior textures
def hollow_plate_orange():
    return sym_chassis().orange_bar(4, 1, 8).orange_bar(4, 14, 8)

def hollow_pillar():
    t = Tex(N3).rect(0, 0, 16, 1, N2).rect(0, 15, 16, 1, N2).rect(0, 1, 16, 1, N4).rect(0, 14, 16, 1, N4)
    t.rect(1, 2, 2, 12, N4).rect(13, 2, 2, 12, N4).wear([(2, 5, +3), (13, 10, -3)])
    return t

def hollow_iron():
    return Tex(H3).frame(0, 0, 16, 16, H2).frame(1, 1, 14, 14, H4).rect(2, 2, 12, 12, H3).wear([(5, 5, +3), (10, 10, -3)])

def hollow_copper():
    return Tex(O2).frame(0, 0, 16, 16, O1).frame(1, 1, 14, 14, O3).rect(2, 2, 12, 12, O2).wear([(5, 5, +3), (10, 10, -3)])

def cryo_gold():
    """Unshaded symmetrical industrial gold manifold plate for Cryostat dilution refrigerator stages."""
    t = Tex(Y2).frame(0, 0, 16, 16, Y1).frame(1, 1, 14, 14, Y3).rect(2, 2, 12, 12, Y2)
    t.dots(Y4, (2, 2), (13, 2), (2, 13), (13, 13))
    t.rect(7, 2, 2, 12, Y1).rect(2, 7, 12, 2, Y1).rect(6, 6, 4, 4, Y3).rect(7, 7, 2, 2, Y4)
    t.wear([(4, 4, +3), (11, 4, -3), (4, 11, -3), (11, 11, +3)])
    return t

def hollow_wafer():
    """Detailed circular etched silicon wafer on dark chuck for Lithography hollow bay."""
    t = Tex(N2).frame(0, 0, 16, 16, N3)
    for y in range(16):
        for x in range(16):
            r2 = (x - 7.5) ** 2 + (y - 7.5) ** 2
            if r2 <= 6.2 ** 2: t.dot(x, y, H3)
            if r2 <= 5.2 ** 2: t.dot(x, y, B1)
    for y in range(4, 12, 2):
        for x in range(4, 12, 2):
            t.dot(x, y, B3 if (x + y) % 4 == 0 else B2)
    t.dots(B4, (7, 7), (8, 8))
    return t

def hollow_fab_grid(lit=False):
    """The hot plate of a fabricator: three by three panels between orange bars. At work the panels glow, and more towards the middle."""
    t = Tex(O2 if lit else O1)
    warm, hot = tuple(bytes.fromhex("ffc45e")), tuple(bytes.fromhex("ffe3a0"))
    for gy in range(3):
        for gx in range(3):
            x, y = 1 + 5 * gx, 1 + 5 * gy
            t.rect(x, y, 4, 4, O3 if lit else O2)
            t.rect(x + 1, y + 1, 2, 2, warm if lit else O3)
            if lit and gx == gy == 1:
                t.rect(x, y, 4, 4, warm).rect(x + 1, y + 1, 2, 2, hot)
    return t

def hollow_fab_edge():
    """The edge of that plate, one pixel high: lighter where a panel ends and darker at the bars."""
    t = Tex(O1)
    t.rect(1, 0, 3, 16, O2).rect(6, 0, 3, 16, O2).rect(11, 0, 3, 16, O2)
    return t

def hollow_pcb():
    """Detailed mounted drive platter / circuit board for Recovery Bench hollow bay."""
    t = Tex(N2).frame(0, 0, 16, 16, H2).rect(2, 2, 12, 12, G0)
    for y in range(3, 13, 2): t.rect(3, y, 10, 1, G1)
    t.rect(5, 5, 6, 6, H3).rect(6, 6, 4, 4, H4).rect(7, 7, 2, 2, T3)
    t.dots(O3, (3, 3), (12, 3), (3, 12), (12, 12))
    return t

def hollow_holo():
    """Detailed layered violet-cyan holographic reconstruction matrix."""
    t = Tex(P0).frame(0, 0, 16, 16, P3).frame(1, 1, 14, 14, P2)
    for y in range(3, 13, 2):
        t.rect(2, y, 12, 1, T3 if y in (7, 9) else P3)
    t.rect(6, 6, 4, 4, P4).dots(T4, (6, 6), (9, 6), (6, 9), (9, 9))
    return t

def hollow_beam_blue():
    """Layered cyan-blue UV photolithography laser beam (bright center filament + stepped aura)."""
    t = Tex(B0).rect(1, 0, 14, 16, B1).rect(3, 0, 10, 16, B2).rect(5, 0, 6, 16, B3).rect(7, 0, 2, 16, B4)
    for y in range(1, 16, 4): t.rect(2, y, 12, 1, B2).rect(6, y, 4, 1, B4)
    return t

def hollow_beam_amber():
    """Layered warm amber CNC weld laser beam."""
    t = Tex(O0).rect(1, 0, 14, 16, O1).rect(3, 0, 10, 16, O2).rect(5, 0, 6, 16, O3).rect(7, 0, 2, 16, O4)
    for y in range(1, 16, 4): t.rect(2, y, 12, 1, O2).rect(6, y, 4, 1, O4)
    return t

def hollow_white():
    """For parts that HollowMachineRenderer colours itself."""
    return Tex(tuple(bytes.fromhex("ffffff")))

def hollow_beam_teal():
    """Layered teal-cyan diagnostic/scanner laser curtain."""
    t = Tex(T0).rect(0, 2, 16, 12, T1).rect(0, 4, 16, 8, T2).rect(0, 6, 16, 4, T3).rect(0, 7, 16, 2, T4)
    for x in range(1, 16, 4): t.rect(x, 5, 1, 6, T4)
    return t

# ---------------------------------------------------------------------------
# 3. COMPUTERS & STORAGE
# ---------------------------------------------------------------------------
def case_front():
    t = sym_chassis(3, 1, 10, 14)
    sym_bay(t, 5, 3, 6, 7, N0)
    for y in (5, 8):
        t.rect(6, y, 4, 1, H3)
    t.rect(5, 11, 6, 1, N1).dot(6, 11, G3).dot(7, 11, G2).dot(8, 11, N2).dot(9, 11, G3)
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
    t.rect(6, 11, 4, 1, N0).dot(7, 11, G3).dot(8, 11, O3)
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
        t.rect(4, y + 1, 4, 1, N1).dot(11, y + 1, G3).dot(12, y + 1, G1)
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
        t.rect(3, y, 10, 2, H3).dot(11, y, G3).dot(12, y, G1).dot(11, y + 1, G1).dot(12, y + 1, N1)
    return t

def battery_backup():
    t = sym_strip(sym_bay(sym_chassis(), 2, 3, 12, 8, N0), G3)
    for x in COLS:
        t.rect(x, 4, 2, 2, H4).rect(x, 6, 2, 5, G0)
        t.dot(x, 6, G3).dot(x + 1, 6, G2).dot(x, 8, G4).dot(x + 1, 8, G2).dot(x, 10, G3).dot(x + 1, 10, G1)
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
    t = sym_machine(T3, orange_top=True)
    t.frame(4, 4, 8, 6, O2).rect(6, 4, 4, 1, N1).rect(6, 9, 4, 1, N1)
    t.rect(5, 5, 6, 4, T0).rect(6, 6, 4, 2, T2).dot(7, 6, T4).dot(8, 7, T3)
    return t

# ---------------------------------------------------------------------------
# 4. NETWORKING
# ---------------------------------------------------------------------------
def switch_8():
    return sym_cells(sym_machine(G3, orange_top=True), (6,), H4, Y3)

def switch_24():
    return sym_cells(sym_machine(G3, orange_top=True), (4, 8), H4, Y3)

def switch_48():
    t = sym_machine(B3, orange_top=True)
    for y in (4, 6, 8):
        for x in GRID:
            t.dot(x, y, Y3).dot(x + 1, y, Y2)
    return t

def router_front(lit=False):
    """Detailed framed 3-channel status lenses (no flat 2x2 squares!)."""
    t = sym_cells(sym_machine(G3 if lit else N3, orange_top=True), (8,), H4, Y3)
    specs = ((G4, G2, G0), (O4, O2, O0), (B4, B2, B0)) if lit else ((G1, G0, N1), (O1, O0, N1), (B1, B0, N1))
    for x, (hi, mid, lo) in zip(GRID, specs):
        t.dot(x, 4, hi).dot(x + 1, 4, mid).dot(x, 5, mid).dot(x + 1, 5, lo)
    return t

def router_front_on():
    return router_front(True)

def repeater():
    """Detailed optical iris repeater lens + copper rivets (replaces flat 2x2 square!)."""
    t = sym_chassis()
    t.rect(1, 6, 14, 4, N1).orange_bar(1, 7, 14).orange_bar(1, 8, 14)
    t.rect(5, 4, 6, 8, N4).frame(5, 4, 6, 8, N2)
    t.rect(6, 5, 4, 6, N1).rect(6, 6, 4, 4, G0)
    t.dot(7, 7, G4).dot(8, 7, G3).dot(7, 8, G3).dot(8, 8, G2)
    t.dots(G1, (7, 6), (8, 6), (7, 9), (8, 9), (6, 7), (6, 8), (9, 7), (9, 8))
    t.dots(O3, (6, 5), (9, 5), (6, 10), (9, 10))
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
    t.dot(7, 7, G4).dot(8, 7, G2).dot(7, 8, G2).dot(8, 8, G3)
    return t

def dish_antenna():
    t = Tex(N2).ring(8, 8, 7.6, H3).ring(8, 8, 6.6, H4).ring(8, 8, 4.4, H3)
    t.dot(7, 7, O4).dot(8, 7, O2).dot(7, 8, O2).dot(8, 8, O3)
    t.dots(H2, (4, 4), (11, 4), (4, 11), (11, 11))
    return t

def entangled_link():
    """Faceted crystalline violet orbital core with metallic brackets."""
    t = sym_machine(P3, orange_top=False)
    for y in range(3, 11):
        for x in range(3, 13):
            d = abs(x - 7.5) + abs(y - 6.5)
            if d <= 1.2: t.dot(x, y, P4)
            elif d <= 2.4: t.dot(x, y, P3)
            elif d <= 3.6: t.dot(x, y, P2)
            elif d <= 4.5: t.dot(x, y, P1)
    t.dots(H3, (4, 4), (11, 4), (4, 9), (11, 9))
    return t

# ---------------------------------------------------------------------------
# 5. TERMINALS, AUTOMATION, CHIPS
# ---------------------------------------------------------------------------
def fabricator_front():
    t = sym_machine(O3, orange_top=True)
    for y in (4, 6, 8):
        for x in GRID:
            t.dot(x, y, O3).dot(x + 1, y, O2)
    return t

# The memory reader is drawn pixel by pixel after its concept picture: nine ports over a bar that is lit while it reads.
MEMORY_READER_FRONT = """
N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2
N2 N5 N4 N4 O1 O2 O3 O3 O3 O3 O2 O1 N4 N4 N5 N2
N2 N4 N1 N0 N0 N0 N0 N0 N0 N0 N0 N0 N0 N1 N4 N2
N2 N4 N1 N0 N0 N0 N0 N0 N0 N0 N0 N0 N0 N1 N4 N2
N2 N4 N1 N0 N0 N0 N0 N0 N0 N0 N0 N0 N0 N1 N4 N2
N2 N4 N1 N0 N0 N0 N0 N0 N0 N0 N0 N0 N0 N1 N4 N2
N2 N4 N1 N0 N0 N0 N0 N0 N0 N0 N0 N0 N0 N1 N4 N2
N2 N4 N1 N0 N0 N0 N0 N0 N0 N0 N0 N0 N0 N1 N4 N2
N2 N4 N1 N0 N0 N0 N0 N0 N0 N0 N0 N0 N0 N1 N4 N2
N2 N4 N1 N0 N0 N0 N0 N0 N0 N0 N0 N0 N0 N1 N4 N2
N2 N4 N1 N0 N0 N0 N0 N0 N0 N0 N0 N0 N0 N1 N4 N2
N2 N4 N1 N1 N1 N1 N1 N1 N1 N1 N1 N1 N1 N1 N4 N2
N2 N4 N1 N1 T0 T1 T1 T1 T1 T1 T1 T0 N1 N1 N4 N2
N2 N4 N1 N1 N1 N1 N1 N1 N1 N1 N1 N1 N1 N1 N4 N2
N2 N5 N4 N4 N4 N4 N4 N4 N4 N4 N4 N4 N4 N4 N5 N2
N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2
"""
MEMORY_READER_SIDE = """
N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2
N2 N5 N4 N4 N4 N4 N4 N4 N4 N4 N4 N4 N4 N4 N5 N2
N2 N4 N5 N3 O1 O2 O3 O3 O3 O3 O2 O1 N3 N5 N4 N2
N2 N4 N3 N1 N1 N1 N1 N1 N1 N1 N1 N1 N1 N3 N4 N2
N2 N4 N3 N1 N0 N0 N0 N0 N0 N0 N0 N0 N1 N3 N4 N2
N2 N4 N3 N1 N3 N3 N3 N3 N3 N3 N3 N3 N1 N3 N4 N2
N2 N4 N3 N1 H2 H4 H3 H3 H3 H3 H4 H2 N1 N3 N4 N2
N2 N4 N3 N1 H2 N0 T0 T1 T1 T0 N0 H2 N1 N3 N4 N2
N2 N4 N3 N1 H2 N0 T0 T1 T1 T0 N0 H2 N1 N3 N4 N2
N2 N4 N3 N1 H2 H4 H3 H3 H3 H3 H4 H2 N1 N3 N4 N2
N2 N4 N3 N1 N3 N3 N3 N3 N3 N3 N3 N3 N1 N3 N4 N2
N2 N4 N3 N1 N0 N0 N0 N0 N0 N0 N0 N0 N1 N3 N4 N2
N2 N4 N3 N1 N1 N1 N1 N1 N1 N1 N1 N1 N1 N3 N4 N2
N2 N4 N5 N3 O1 O2 O3 O3 O3 O3 O2 O1 N3 N5 N4 N2
N2 N5 N4 N4 N4 N4 N4 N4 N4 N4 N4 N4 N4 N4 N5 N2
N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2
"""
MEMORY_READER_TOP = """
N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2
N2 N5 N4 N4 N4 N4 N4 N4 N4 N4 N4 N4 N4 N4 N5 N2
N2 N4 N5 N3 N3 N3 N3 N3 N3 N3 N3 N3 N3 N5 N4 N2
N2 N4 N3 N1 N1 N1 N1 N1 N1 N1 N1 N1 N1 N3 N4 N2
N2 N4 N3 N1 N5 N4 N4 N0 N0 N4 N4 N5 N1 N3 N4 N2
N2 N4 N3 N1 N4 H4 H2 H2 H2 H2 H4 N4 N1 N3 N4 N2
N2 N4 N3 N1 N4 H2 H3 H3 H3 H3 H2 N4 N1 N3 N4 N2
N2 N4 N3 N1 N0 H2 H3 T1 T1 H3 H2 N0 N1 N3 N4 N2
N2 N4 N3 N1 N0 H2 H3 T1 T1 H3 H2 N0 N1 N3 N4 N2
N2 N4 N3 N1 N4 H2 H3 H3 H3 H3 H2 N4 N1 N3 N4 N2
N2 N4 N3 N1 N4 H4 H2 H2 H2 H2 H4 N4 N1 N3 N4 N2
N2 N4 N3 N1 N5 N4 N4 N0 N0 N4 N4 N5 N1 N3 N4 N2
N2 N4 N3 N1 N1 N1 N1 N1 N1 N1 N1 N1 N1 N3 N4 N2
N2 N4 N5 N3 N3 N3 N3 N3 N3 N3 N3 N3 N3 N5 N4 N2
N2 N5 N4 N4 N4 N4 N4 N4 N4 N4 N4 N4 N4 N4 N5 N2
N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2 N2
"""

def pixels(rows):
    """A texture from the names of its colours."""
    t = Tex(N2)
    for y, row in enumerate(rows.split("\n")[1:-1]):
        for x, name in enumerate(row.split()):
            t.dot(x, y, globals()[name])
    return t

def memory_reader_front(lit=False):
    t = pixels(MEMORY_READER_FRONT)
    if lit:
        for x, tone in zip(range(4, 12), (T1, T2, T3, T4, T4, T3, T2, T1)):
            t.dot(x, 12, tone)
    return t

def memory_reader_parts(lit=False):
    """The colours of what is built into its bay: steel, the panel under it, the reading bar from above and from the front, and the dark."""
    t = Tex(N0)
    t.rect(0, 0, 11, 4, N4).rect(0, 4, 11, 4, N1)
    above, ahead = ("4fc4be 7fe0da b9f5f1 e2fffd", "2f9c98 3fb8b3 52d0ca 5edcd6") if lit else ("3c9a98 5bbdb8 8ddcd6 b5ebe8", "287474 2f8886 379594 379594")
    for y, tones in ((8, above), (9, ahead)):
        tones = tones.split()
        for x, tone in enumerate(tones + tones[::-1]):
            t.dot(x, y, tuple(bytes.fromhex(tone)))
    return t

def lithography_front(lit=False):
    t = sym_machine(B3 if lit else O3, orange_top=True)
    t.frame(4, 4, 8, 6, O3 if lit else O2).dots(H3, (4, 4), (11, 4), (4, 9), (11, 9))
    t.rect(5, 5, 6, 4, B0)
    if lit:
        t.rect(6, 6, 4, 2, B3).dot(7, 6, B4).dot(8, 7, B4).dots(B1, (5, 6), (10, 6), (5, 7), (10, 7))
    else:
        t.rect(6, 6, 4, 2, B1).dot(7, 6, B2)
    return t

def lithography_front_on():
    return lithography_front(True)

def item_display():
    return sym_bay(sym_chassis(), 3, 3, 10, 9, N0)

def intrusion_kit_front():
    t = sym_machine(R3)
    t.frame(4, 4, 8, 6, R1).dots(H3, (4, 4), (11, 4), (4, 9), (11, 9))
    t.rect(5, 5, 6, 4, R0).rect(6, 6, 4, 2, R2).dot(7, 6, R4).dot(8, 7, R3)
    return t

# ---------------------------------------------------------------------------
# 6. QUANTUM FAMILY (Detailed Glows — zero flat neon squares!)
# ---------------------------------------------------------------------------
def cryostat_side():
    """Detailed cryo sight-glass with frost lines & internal gold stage glimpses."""
    t = sym_bay(sym_chassis(), 4, 3, 8, 10, B0)
    t.rect(5, 4, 6, 8, B1)
    for y in (5, 8, 10):
        t.rect(6, y, 4, 1, Y3).dot(5, y, B3).dot(10, y, B3)
    t.dots(B4, (6, 4), (9, 4), (7, 6), (8, 9))
    for y in (4, 11):
        t.rect(4, y, 8, 1, H3)
    return t

def matter_condenser_front():
    t = sym_machine(P3)
    for x in (4, 9):
        for y in (4, 8):
            t.rect(x, y, 3, 2, H2).dot(x + 1, y, H4)
    t.rect(6, 5, 4, 4, P1).rect(7, 6, 2, 2, P4).dots(P3, (7, 5), (8, 5), (7, 8), (8, 8), (6, 6), (6, 7), (9, 6), (9, 7))
    return t

def scanner_front():
    t = sym_machine(T3)
    for y in (4, 9):
        t.rect(4, y, 8, 1, P2).dot(7, y, P4).dot(8, y, P4)
    t.rect(4, 6, 8, 2, T1).rect(5, 6, 6, 2, T3).rect(6, 7, 4, 1, T4)
    return t

def replicator_front():
    t = sym_machine(P3)
    for x in (4, 10):
        t.rect(x, 4, 2, 6, O2).dot(x, 5, O3).dot(x, 8, O3)
    t.rect(7, 4, 2, 6, P1).rect(7, 5, 2, 4, P3).dot(7, 6, P4).dot(8, 7, T4)
    return t

def quantum_port(lit=False):
    """Copper-orange stepped ring + faceted violet core + beveled micro-conduit pins!"""
    t = sym_chassis(fill=N3)
    for y in range(16):
        for x in range(16):
            r = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
            if r <= 5.5: t.dot(x, y, O1)
            if r <= 4.6: t.dot(x, y, O3)
            if r <= 3.6: t.dot(x, y, P0 if lit else N0)
            if lit and r <= 2.6: t.dot(x, y, P2)
            if lit and r <= 1.6: t.dot(x, y, P3)
    if lit:
        t.dot(7, 7, P4).dot(8, 8, P4)
    else:
        t.ring(8, 8, 1.8, H2)
    for x, y in ((2, 2), (12, 2), (2, 12), (12, 12)):
        if lit:
            t.rect(x, y, 2, 2, P1).dot(x + (1 if x == 2 else 0), y + (1 if y == 2 else 0), P4)
        else:
            t.rect(x, y, 2, 2, N1).dot(x + (1 if x == 2 else 0), y + (1 if y == 2 else 0), H2)
    for x, y in ((7, 0), (7, 14), (0, 7), (14, 7)):
        t.rect(x, y, 2, 2, P1 if lit else N1)
    if lit:
        t.dots(P3, (7, 1), (8, 1), (7, 14), (8, 14), (1, 7), (1, 8), (14, 7), (14, 8))
        t.dots(P4, (7, 0), (8, 15), (0, 8), (15, 7))
    return t

def quantum_port_on():
    return quantum_port(True)

def world_loader_front(lit=False):
    t = sym_machine(P3 if lit else N4)
    for y in (4, 6, 8):
        for x in GRID:
            t.dot(x, y, P3 if lit else P1).dot(x + 1, y, P2 if lit else P0)
    t.rect(7, 4, 2, 6, P2 if lit else P0)
    if lit:
        t.dot(7, 5, P4).dot(8, 6, P4).dot(7, 7, T4).dot(8, 8, P4)
    return t

def world_loader_front_on():
    return world_loader_front(True)

QUANTUM_SENSOR_BEAM = ((4, 7), (5, 6), (6, 6), (7, 5), (8, 5), (9, 4), (10, 4))

def quantum_sensor_front(lit=False):
    """A lens over layers of ground, with a beam that spreads through them while it works."""
    t = sym_machine(P3 if lit else N4)
    # Seams of ground, broken in the same places on both sides
    for y in (5, 7, 9):
        t.rect(3, y, 10, 1, N1).rect(3, y, 3, 1, H1).rect(10, y, 3, 1, H1)
        t.dot(4, y, H2).dot(11, y, H2)
    for y, x in QUANTUM_SENSOR_BEAM:
        wide = 16 - 2 * x
        t.rect(x, y, wide, 1, P1 if lit else N1)
        if lit and wide > 2:
            t.rect(x + 1, y, wide - 2, 1, P2)
        if lit:
            t.rect(7, y, 2, 1, P3 if y > 5 else P4)
    if lit:
        t.dots(P4, (5, 9), (10, 9))
    # Lens barrel
    t.rect(6, 3, 4, 1, H3).rect(7, 3, 2, 1, H4)
    return t

def quantum_sensor_front_on():
    return quantum_sensor_front(True)

def quantum_sensor_top(lit=False):
    """A round lens in a stepped iron bezel, let into the lid."""
    t = sym_chassis()
    t.rect(3, 3, 10, 10, N2)
    t.dots(N5, (3, 3), (12, 3), (3, 12), (12, 12))
    t.ring(8, 8, 5.1, H2).ring(8, 8, 4.3, H3).ring(8, 8, 3.7, N1)
    t.ring(8, 8, 3.2, P1 if lit else N0).ring(8, 8, 2.3, P2 if lit else N1).ring(8, 8, 1.5, P3 if lit else H1)
    # The same glint in every quarter, because the lid may face any way
    t.dots(P4 if lit else H2, (7, 7), (8, 7), (7, 8), (8, 8))
    t.dots(H4, (7, 3), (8, 3), (7, 12), (8, 12), (3, 7), (3, 8), (12, 7), (12, 8))
    return t

def quantum_sensor_top_on():
    return quantum_sensor_top(True)

def world_socket(c_hi, c_mid, c_lo, active=False):
    t = sym_chassis()
    t.rect(4, 4, 8, 8, N1).rect(5, 5, 6, 6, N0)
    t.ring(8, 8, 2.8, c_mid).ring(8, 8, 1.5, c_lo)
    if active:
        t.dot(7, 7, c_hi).dot(8, 8, c_hi)
    # Segmented top & bottom status bars
    for sy in (2, 13):
        t.rect(5, sy, 6, 1, N1)
        t.dot(6, sy, c_hi if active else c_mid).dot(7, sy, c_mid).dot(8, sy, N2).dot(9, sy, c_hi if active else c_mid)
    return t

def world_socket_off(): return world_socket(P3, P1, N0, False)
def world_socket_on(): return world_socket(P4, P2, P0, True)
def world_port_in(): return world_socket(B3, B1, N0, False)
def world_port_in_on(): return world_socket(B4, B2, B0, True)
def world_port_out(): return world_socket(O3, O1, N0, False)
def world_port_out_on(): return world_socket(O4, O2, O0, True)

def world_edge():
    t = Tex(N0)
    t.dots(P1, (3, 2), (12, 5), (6, 9), (1, 13), (14, 12))
    t.dots(P2, (9, 13), (5, 5)).dot(11, 1, N4)
    return t

# ---------------------------------------------------------------------------
# 7. RUINS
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
# 8. CONNECTED TEXTURES: Sturdy Fluid Tank + Redesigned Armored Quantum Shell
# ---------------------------------------------------------------------------
TILES = (
    ("", False, False, False),
    ("_h", True, False, False),
    ("_v", False, True, False),
    ("_corner", True, True, False),
    ("_none", True, True, True),
)

def edges_sym(side, vertical, diagonal):
    """Distance to nearest unjoined boundary (1..4 or 5) — 4-way symmetrical, unshaded."""
    def open_at(x, y):
        dx, dy = x // 16, y // 16
        if dx and dy:
            return not diagonal
        return bool(dx and not side) or bool(dy and not vertical)
    near = lambda x, y, r: any(open_at(x + i, y + j) for i in range(-r, r + 1) for j in range(-r, r + 1))
    out = {}
    for y in range(16):
        for x in range(16):
            out[x, y] = next((r for r in (1, 2, 3, 4) if near(x, y, r)), 5)
    return out

def build_tile(paint_fn, joins, base=N3):
    t = Tex(base)
    for (x, y), reach in edges_sym(*joins).items():
        t.dot(x, y, paint_fn(x, y, reach))
    return t

def ct_fluid_tank(any_join):
    """Sturdy industrial fluid tank: 3px heavy bolted netherite girder + copper-orange pressure seal + corner gussets -> reinforced 8x8 glass!"""
    def paint(x, y, reach):
        if reach == 1:
            if (x in (0, 15) and y in (3, 12)) or (y in (0, 15) and x in (3, 12)):
                return N1
            return N2
        if reach == 2:
            if (x in (1, 14) and y in (1, 14)) or (x in (1, 14) and y in (4, 11)) or (y in (1, 14) and x in (4, 11)):
                return N5
            return nudge(N4, +3 if (x + y) % 5 == 0 else (-3 if (x + y) % 7 == 0 else 0))
        if reach == 3:
            if (x <= 3 or x >= 12) and (y <= 3 or y >= 12):
                return N5 if (x in (2, 13) and y in (2, 13)) else N3
            if x in (2, 13) and 5 <= y <= 10:
                return O3 if 6 <= y <= 9 else O2
            if y in (2, 13) and 5 <= x <= 10:
                return O3 if 6 <= x <= 9 else O2
            return N3
        if reach == 4:
            if (x <= 4 or x >= 11) and (y <= 4 or y >= 11):
                return N2
            return N1
        if not any_join:
            if (x, y) in ((5, 6), (6, 5)): return A5
            if (x, y) in ((5, 7), (6, 6), (7, 5), (10, 10)): return B3
        elif (x in (0, 15) and y in (7, 8)) or (y in (0, 15) and x in (7, 8)):
            return H2
        return None
    return paint

def ct_quantum_casing(lit):
    """Armored netherite Quantum Casing + copper clamps + stepped recessed violet plasma bus + faceted diamond node!"""
    def paint(x, y, reach):
        if reach == 1:
            if (x in (0, 15) and y in (7, 8)) or (y in (0, 15) and x in (7, 8)):
                return P1 if lit else N1
            return N2
        if reach == 2:
            if x in (1, 14) and y in (1, 14): return N5
            if (x in (1, 14) and y in (4, 11)) or (y in (1, 14) and x in (4, 11)):
                return O2 if lit else H3
            if (x in (1, 14) and y in (7, 8)) or (y in (1, 14) and x in (7, 8)):
                return P2 if lit else N1
            return nudge(N4, +3 if (x == 5 or y == 5) else (-3 if (x == 10 or y == 10) else 0))
        if reach == 3:
            if x in (2, 13) and y in (2, 13): return N5
            if (x in (2, 13) and y in (7, 8)) or (y in (2, 13) and x in (7, 8)):
                return P2 if lit else P0
            return N1
        d = abs(x - 7.5) + abs(y - 7.5)
        if d <= 1.2: return P4 if lit else H3
        if d <= 2.2: return P3 if lit else P1
        if d <= 3.2: return P1 if lit else N1
        if x in (7, 8) or y in (7, 8):
            along = y if x in (7, 8) else x
            if lit:
                if along in (0, 15): return P1
                return P3 if along in (3, 4, 11, 12) else P2
            return N1
        if x in (6, 9) or y in (6, 9): return N2
        if x in (0, 15) or y in (0, 15): return N2
        if x in (4, 11) and y in (4, 11): return N4
        return nudge(N3, +3 if (x == 5 and y == 5) or (x == 10 and y == 10) else (-3 if (x == 10 and y == 5) or (x == 5 and y == 10) else 0))
    return paint

def ct_quantum_glass(lit, any_join):
    """Armored Quantum Glass with corner gussets & violet energy trim."""
    def paint(x, y, reach):
        if reach == 1: return N2
        if reach == 2:
            if x in (1, 14) and y in (1, 14): return N5
            if (x in (1, 14) and y in (7, 8)) or (y in (1, 14) and x in (7, 8)): return P3 if lit else H3
            return N4
        if reach == 3:
            if (x <= 3 or x >= 12) and (y <= 3 or y >= 12): return N3
            return P2 if lit else N1
        if reach == 4 and (x <= 4 or x >= 11) and (y <= 4 or y >= 11):
            return P3 if lit else N2
        if not any_join:
            if (x, y) in ((5, 6), (6, 5)): return P4 if lit else A5
            if (x, y) in ((5, 7), (6, 6), (7, 5), (10, 10)): return P3 if lit else P2
        return None
    return paint

def ct_quantum_plate():
    """
    Upgraded Armored Quantum Plate (matching Quantum Casing & Fuel Generator style):
    - Heavy bolted dark netherite outer frame with warm copper-orange anchor clamps
    - Recessed spatial-grid deck channels connecting seamlessly across merged multi-block pads
    - Layered violet-lavender spatial emitter nodes at grid intersections (zero flat squares!)
    """
    def paint(x, y, reach):
        if reach == 1:
            if (x in (0, 15) and y in (7, 8)) or (y in (0, 15) and x in (7, 8)):
                return P1
            return N2
        if reach == 2:
            if x in (1, 14) and y in (1, 14): return N5
            # Warm copper-orange anchor clamps along outer pad rim
            if (x in (1, 14) and y in (4, 5, 10, 11)) or (y in (1, 14) and x in (4, 5, 10, 11)):
                return O2
            if (x in (1, 14) and y in (7, 8)) or (y in (1, 14) and x in (7, 8)):
                return P2
            return nudge(N4, +3 if (x == 3 or y == 3) else (-3 if (x == 12 or y == 12) else 0))
        if reach == 3:
            if x in (2, 13) and y in (2, 13): return N5
            if (x in (2, 13) and y in (7, 8)) or (y in (2, 13) and x in (7, 8)):
                return P3
            return N1
        # Interior spatial deck plate (connects seamlessly across merged pads!)
        # 1) Central faceted violet spatial emitter node (6..9, 6..9)
        d = abs(x - 7.5) + abs(y - 7.5)
        if d <= 1.2: return P4
        if d <= 2.2: return P3
        if d <= 3.0: return P1
        # 2) Interlocking spatial-grid energy lines at x=7..8, y=7..8 and block edges x/y=0,15
        if x in (7, 8) or y in (7, 8):
            along = y if x in (7, 8) else x
            return P2 if along in (3, 4, 11, 12) else P1
        if x in (0, 15) or y in (0, 15):
            # Subtle corner intersection glow dots when joined in multi-block pads
            if x in (0, 15) and y in (0, 15): return P3
            return N1
        # 3) Recessed deck tread ribs & bolted quadrant pads
        if x in (4, 11) and y in (4, 11): return N4
        if x in (6, 9) or y in (6, 9): return N2
        return nudge(N3, +3 if (x == 5 and y == 5) or (x == 10 and y == 10) else (-3 if (x == 10 and y == 5) or (x == 5 and y == 10) else 0))
    return paint

# ---------------------------------------------------------------------------
# 9. DETAILED PART GLOW & LED TEXTURES (textures/part/) — Zero flat neon squares!
# ---------------------------------------------------------------------------
def part_glow_purple():
    """Faceted amethyst crystal core for Cryostat QPU & Entangled Link."""
    t = Tex(P0).frame(0, 0, 16, 16, P1)
    for y in range(16):
        for x in range(16):
            d = abs(x - 7.5) + abs(y - 7.5)
            if d <= 2.5: t.dot(x, y, P4)
            elif d <= 4.5: t.dot(x, y, P3)
            elif d <= 6.5: t.dot(x, y, P2)
            elif d <= 8.5: t.dot(x, y, P1)
    t.dots(N2, (0, 0), (1, 0), (0, 1), (15, 0), (14, 0), (15, 1), (0, 15), (1, 15), (0, 14), (15, 15), (14, 15), (15, 14))
    return t

def part_glow_blue():
    """Ribbed cyan-blue cryo-coolant emitter strip for Cryostat cooling rings."""
    t = Tex(B0).frame(0, 0, 16, 16, N2).rect(1, 1, 14, 14, B1)
    t.rect(2, 1, 12, 14, B2).rect(4, 1, 8, 14, B3).rect(6, 1, 4, 14, B4)
    for y in (3, 7, 11): t.rect(1, y, 14, 1, B1).dots(H3, (1, y), (14, y))
    return t

def part_glow_green():
    """Beveled emerald optical lens for Port Plates & active green indicators."""
    t = Tex(N1).frame(0, 0, 16, 16, N2).frame(1, 1, 14, 14, H2)
    t.rect(2, 2, 12, 12, G0).frame(3, 3, 10, 10, G1).rect(4, 4, 8, 8, G2)
    t.rect(5, 5, 6, 6, G3).rect(6, 6, 4, 4, G4)
    t.dots(G1, (4, 4), (11, 4), (4, 11), (11, 11))
    return t

def part_led_tile(dark, mid, hi, bright):
    """Crisp framed LED lens tile (replaces flat solid single-color squares!)."""
    t = Tex(dark).frame(0, 0, 16, 16, N1).frame(1, 1, 14, 14, dark)
    t.rect(2, 2, 12, 12, mid).rect(4, 4, 8, 8, hi).rect(6, 6, 4, 4, bright)
    t.dots(dark, (2, 2), (13, 2), (2, 13), (13, 13))
    return t

def save_blinking_led(part_dir, name, dark, mid, hi, bright):
    on_t = part_led_tile(dark, mid, hi, bright)
    off_t = part_led_tile(N0, N1, dark, mid)
    write_png(part_dir / f"{name}.png", 16, 32, on_t.p + off_t.p)

# ---------------------------------------------------------------------------
# Generate Everything
def part_pure_strand(edge, core):
    """V3 ultra-clean unshaded 2-tone symmetrical 4px repeating cable jacket (zero stripes, zero seam flip at curves)."""
    t = Tex(core)
    for y in range(16):
        if y % 4 in (0, 3):
            for x in range(16):
                t.dot(x, y, edge)
    return t

def part_boot():
    """Minimal matte dark hopper-iron plug boot (unshaded symmetrical)."""
    return Tex(hex_rgb("#454B54")).frame(0, 0, 16, 16, hex_rgb("#353A41"))

def part_rubber():
    """Minimal matte dark netherite bundle strap (unshaded symmetrical)."""
    return Tex(hex_rgb("#2E2C33")).frame(0, 0, 16, 16, hex_rgb("#222126"))

def part_port_plate():
    """Port plate in dark metal. The visible face is 2..13: a raised frame with orange bars round a sunken panel.
    The live LED sits in the gap in the top bar."""
    t = Tex(N2).rect(2, 2, 12, 12, N4).rect(3, 3, 10, 10, N1).rect(4, 4, 8, 8, N3)
    t.dots(N5, (2, 2), (13, 2), (2, 13), (13, 13)).dots(N4, (4, 4), (11, 4), (4, 11), (11, 11))
    t.dots(nudge(N3, 3), (5, 5), (10, 10)).dots(nudge(N3, -3), (10, 5), (5, 10))
    for y in (2, 13):
        t.rect(4, y, 8, 1, O3).dots(O2, (5, y), (10, y)).dots(O1, (4, y), (11, y))
    t.rect(7, 2, 2, 1, N1)
    return t

def bar_colours(hi, mid, lo):
    """A bar of eight pixels, brightest in the middle, as on the fronts of the machines."""
    return (lo, mid, hi, hi, hi, hi, mid, lo)

def part_rack_frame():
    """The steel of a rack. The game takes the pixels that lie over each piece, so the outer rows are the edges of the lid and
    the floor, and the outer columns are the posts."""
    t = sym_chassis(outer=N4, rim=N2, inner=N3, bolt=N5)
    t.dots(N5, (0, 0), (15, 0), (0, 15), (15, 15)).dots(N1, (0, 4), (0, 11), (15, 4), (15, 11))
    for y in (0, 15):
        for i, c in enumerate(bar_colours(O3, O2, O1)): t.dot(4 + i, y, c)
    return t

def part_rack_foot():
    """The panel under the lowest unit: rows 12 to 14, with a grille. The plain rows above cover the bodies of the units."""
    t = Tex(N3).rect(0, 12, 16, 1, N4).rect(0, 14, 16, 2, N2).rect(2, 13, 12, 1, N1)
    for x in range(3, 13, 2): t.dot(x, 13, H3)
    return t

def part_rack_entry():
    """Where cables go into the side of a rack: the port plate without its bars, round a grille."""
    t = Tex(N2).rect(2, 2, 12, 12, N4).rect(3, 3, 10, 10, N1).rect(4, 4, 8, 8, N2)
    t.dots(N5, (2, 2), (13, 2), (2, 13), (13, 13))
    for y in (5, 7, 8, 10):
        for x in (5, 7, 8, 10): t.dot(x, y, N0)
    return t

def part_bar(hi, mid, lo):
    t = Tex(lo)
    for i, c in enumerate(bar_colours(hi, mid, lo)): t.rect(4 + i, 0, 1, 16, c)
    return t

def part_drive_tray():
    """One drive in a rack unit. It is stretched over trays of many shapes, so it has only broad parts."""
    t = Tex(H3).rect(0, 0, 16, 2, H4).rect(0, 13, 16, 3, H2).rect(3, 5, 10, 3, N1)
    return t

RACK_WIDE = 26
RACK_ROWS = {1: 4, 2: 8, 3: 13}

def part_unit(kind, height):
    """The front of a rack unit. The rack shows the upper left corner, 26 pixels wide and 4, 8 or 13 tall. RackLook puts the lamps
    and the drives on it. The unit as an item shows the 16 pixels wide picture from row 16 on, which has them painted in."""
    t = Tex(N3, 32, 32)
    rows = RACK_ROWS[height]
    unit_plate(t, 0, 0, RACK_WIDE, rows)
    inner = rows - 2
    ports = range(6, 24, 3)
    if kind in ("switch", "router"):
        t.rect(5, 1, 19, 2, N1)
        for x in ports: t.rect(x, 1, 2, 1, N0).dot(x, 2, Y3).dot(x + 1, 2, Y2)
        if kind == "router": t.rect(21, 1, 2, 1, O2).rect(21, 2, 2, 1, O1)
    elif kind == "patch":
        t.rect(5, 1, 19, 2, N1)
        for x in ports: t.rect(x, 0, 2, 1, A2).rect(x, 1, 2, 1, N0).dot(x, 2, Y3).dot(x + 1, 2, Y2)
    elif kind == "power_strip":
        for i, c in enumerate(bar_colours(O3, O2, O1)): t.dot(8 + i, 0, c)
        for x in (6, 10, 14): t.rect(x, 1, 3, 2, H4).rect(x + 1, 1, 1, 2, N0).dots(H3, (x, 2), (x + 2, 2))
        t.rect(20, 1, 3, 2, N0).rect(21, 1, 2, 1, R3).rect(21, 2, 2, 1, R1)
    elif kind == "fan":
        for x in (6, 12, 18): t.rect(x, 1, 5, 2, N0).dots(H3, (x + 1, 1), (x + 3, 1), (x + 1, 2), (x + 3, 2)).rect(x + 2, 1, 1, 2, H4)
    else:
        unit_bar(t, 9, 0)
        if kind == "server":
            t.rect(4, 3, 7, 4, N1)
            for y in (3, 5): t.rect(4, y, 7, 1, H2)
            t.rect(11, 1, 1, inner, N2).rect(12, 1, 12, inner, N0)
        elif kind == "nas": t.rect(4, 1, 20, inner, N0)
        elif kind == "battery":
            t.rect(4, 2, 9, 4, N1)
            for x in (14, 19): t.rect(x, 1, 5, 6, N1).rect(x, 1, 4, 1, H4).rect(x, 2, 4, 4, H3).rect(x + 1, 3, 2, 2, Y2).dot(x + 1, 3, Y3).rect(x, 6, 4, 1, H1)
    if height < 3: unit_item(t, kind, 16, 4 * height)
    return t

def unit_plate(t, x, y, w, h):
    """The plate that a unit is screwed to the posts with. Its lower edge is dark, to tell it from the unit below."""
    t.rect(x, y, w, h, N3).rect(x, y, w, 1, N4).rect(x, y, 2, h, N4).rect(x + w - 2, y, 2, h, N4)
    t.rect(x + 2, y + 1, 1, h - 2, N2).rect(x + w - 3, y + 1, 1, h - 2, N2).rect(x, y + h - 1, w, 1, N1)
    for v in (y + 1,) if h < 8 else (y + 1, y + h - 2): t.dots(N6, (x, v), (x + w - 1, v))

def unit_bar(t, x, y):
    for i, c in enumerate(bar_colours(O3, O2, O1)): t.dot(x + i, y, c)

def unit_item(t, kind, y, h):
    t.rect(0, y, 16, h, N3).rect(0, y, 16, 1, N4).rect(0, y, 1, h, N4).rect(15, y, 1, h, N4).rect(0, y + h - 1, 16, 1, N1)
    t.dots(N6, (0, y + 1), (15, y + 1))
    if kind in ("switch", "router", "patch"):
        t.rect(3, y + 1, 12, 2, N1)
        for i, x in enumerate(range(4, 14, 2)):
            t.dot(x, y + 1, N0).dot(x, y + 2, Y3)
            if kind == "patch": t.dot(x, y, A2)
        if kind == "router": t.dot(14, y + 1, O3).dot(14, y + 2, O1)
        if kind != "patch": t.dot(1, y + 1, G3)
    elif kind == "power_strip":
        unit_bar(t, 4, y)
        for x in (3, 6, 9): t.rect(x, y + 1, 2, 2, N0).dot(x, y + 2, H3)
        t.rect(12, y + 1, 2, 1, R3).rect(12, y + 2, 2, 1, R1).dot(1, y + 1, G3)
    elif kind == "fan":
        for x in (3, 7, 11): t.rect(x, y + 1, 3, 2, N0).rect(x + 1, y + 1, 1, 2, H4)
        t.dot(1, y + 1, G3)
    else:
        unit_bar(t, 4, y)
        if kind == "nas":
            t.rect(3, y + 1, 11, h - 2, N0)
            for x in (3, 6, 9, 12): sym_tray(t, x, y + 1, h - 2)
        elif kind == "server":
            t.rect(3, y + 3, 4, 1, N1).rect(3, y + 5, 4, 1, N1).rect(8, y + 1, 7, h - 2, N0)
            for x in (8, 10, 12): t.rect(x, y + 1, 1, h - 3, H3).dot(x, y + 1, H4).dot(x, y + h - 3, G3)
        elif kind == "battery":
            t.rect(2, y + 2, 5, 3, N1).dots(G3, (2, y + 3), (4, y + 3), (6, y + 3))
            for x in (8, 12): t.rect(x, y + 1, 3, h - 2, H3).rect(x, y + 1, 3, 1, H4).dot(x + 1, y + 3, Y3).dot(x + 1, y + 4, Y2)
        if kind != "battery": t.rect(1, y + 1, 1, 2, G3)

CABLE_DYES = {
    "white":      (222, 229, 229),
    "orange":     (216, 120, 38),
    "magenta":    (184, 86, 174),
    "light_blue": (72, 164, 198),
    "yellow":     (223, 176, 60),
    "lime":       (60, 188, 78),
    "pink":       (218, 136, 164),
    "gray":       (78, 84, 90),
    "light_gray": (156, 158, 154),
    "cyan":       (54, 156, 158),
    "purple":     (142, 82, 194),
    "blue":       (66, 106, 186),
    "brown":      (132, 90, 58),
    "green":      (78, 124, 52),
    "red":        (202, 72, 68),
    "black":      (46, 46, 52),
}

# ---------------------------------------------------------------------------
def generate_all(block_dir: Path, part_dir: Path = None, sheet_path: Path = None):
    block_dir.mkdir(parents=True, exist_ok=True)
    generated = []

    def emit(name, tex_obj):
        tex_obj.save(block_dir, name)
        generated.append((name, tex_obj))

    STATIC = [
        ("generator_front", generator_front(False)),
        ("generator_side", generator_side(False)),
        ("generator_side_on", generator_side(True)),
        ("generator_top", generator_top()),
        ("generator_bottom", generator_bottom()),
        ("battery_bank_side", battery_bank_side(False)),
        ("battery_bank_side_on", battery_bank_side(True)),
        ("battery_bank_top", battery_bank_top(False)),
        ("battery_bank_top_on", battery_bank_top(True)),
        ("machine_side", machine_side()),
        ("machine_top", machine_top()),
        ("hollow_plate_orange", hollow_plate_orange()),
        ("hollow_pillar", hollow_pillar()),
        ("hollow_iron", hollow_iron()),
        ("hollow_copper", hollow_copper()),
        ("cryo_gold", cryo_gold()),
        ("hollow_wafer", hollow_wafer()),
        ("hollow_fab_grid", hollow_fab_grid()),
        ("hollow_fab_grid_on", hollow_fab_grid(True)),
        ("hollow_fab_edge", hollow_fab_edge()),
        ("hollow_pcb", hollow_pcb()),
        ("hollow_holo", hollow_holo()),
        ("hollow_beam_blue", hollow_beam_blue()),
        ("hollow_beam_amber", hollow_beam_amber()),
        ("hollow_white", hollow_white()),
        ("hollow_beam_teal", hollow_beam_teal()),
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
        ("router_front", router_front(False)),
        ("router_front_on", router_front_on()),
        ("repeater", repeater()),
        ("wall_socket", wall_socket()),
        ("conduit_block", conduit_block()),
        ("cable_cover_block", cable_cover_block()),
        ("wifi_ap", wifi_ap()),
        ("dish_antenna", dish_antenna()),
        ("entangled_link", entangled_link()),
        ("fabricator_front", fabricator_front()),
        ("memory_reader_front", memory_reader_front()),
        ("memory_reader_front_on", memory_reader_front(True)),
        ("memory_reader_parts", memory_reader_parts()),
        ("memory_reader_parts_on", memory_reader_parts(True)),
        ("memory_reader_side", pixels(MEMORY_READER_SIDE)),
        ("memory_reader_top", pixels(MEMORY_READER_TOP)),
        ("lithography_front", lithography_front(False)),
        ("lithography_front_on", lithography_front_on()),
        ("item_display", item_display()),
        ("intrusion_kit_front", intrusion_kit_front()),
        ("cryostat_side", cryostat_side()),
        ("matter_condenser_front", matter_condenser_front()),
        ("scanner_front", scanner_front()),
        ("replicator_front", replicator_front()),
        ("quantum_port", quantum_port(False)),
        ("quantum_port_on", quantum_port_on()),
        ("world_loader_front", world_loader_front(False)),
        ("world_loader_front_on", world_loader_front_on()),
        ("quantum_sensor_front", quantum_sensor_front()),
        ("quantum_sensor_front_on", quantum_sensor_front_on()),
        ("quantum_sensor_top", quantum_sensor_top()),
        ("quantum_sensor_top_on", quantum_sensor_top_on()),
        ("world_socket", world_socket_off()),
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
    write_png(block_dir / "generator_front_on.png", 16, 64, [row for fr in frames for row in fr.p])
    (block_dir / "generator_front_on.png.mcmeta").write_text(
        '{\n  "animation": {\n    "frametime": 4,\n    "frames": [0, 1, 2, 3, 2, 1]\n  }\n}\n',
        encoding="utf-8",
    )
    generated.append(("generator_front_on", frames[0]))

    # Multi-level Battery Bank & Capacitor Gauge (0..4)
    for lvl in range(5):
        emit(f"battery_bank_{lvl}", battery_bank(lvl))
        emit(f"capacitor_gauge_{lvl}", capacitor_gauge(lvl))

    # Connected Textures: Sturdy Fluid Tank + Redesigned Armored Quantum Casing, Glass & Plate
    # (Clean Room clean_* remain untouched!)
    for suffix, *joins in TILES:
        for on in ("", "_on"):
            emit(f"quantum_casing{on}{suffix}", build_tile(ct_quantum_casing(bool(on)), joins, N3))
            emit(f"quantum_glass{on}{suffix}", build_tile(ct_quantum_glass(bool(on), any(joins)), joins, None))
        emit(f"quantum_plate{suffix}", build_tile(ct_quantum_plate(), joins, N3))
        emit(f"fluid_tank{suffix}", build_tile(ct_fluid_tank(any(joins)), joins, None))

    # Detailed Glow & LED Part Textures (textures/part/)
    part_count = 0
    if part_dir:
        part_dir.mkdir(parents=True, exist_ok=True)
        part_glow_purple().save(part_dir, "glow_purple")
        part_glow_blue().save(part_dir, "glow_blue")
        part_glow_green().save(part_dir, "glow_green")
        part_led_tile(N0, N1, N2, N3).save(part_dir, "led_off")
        part_led_tile(G0, G1, G2, G4).save(part_dir, "led_green")
        part_led_tile(O0, O1, O3, O4).save(part_dir, "led_amber")
        part_led_tile(R0, R1, R2, R4).save(part_dir, "led_red")
        part_led_tile(B0, B1, B3, B4).save(part_dir, "led_blue")
        for i in range(4):
            save_blinking_led(part_dir, f"led_busy_{i}", G0, G1, G2, G4)
        save_blinking_led(part_dir, "led_amber_blink", O0, O1, O3, O4)
        save_blinking_led(part_dir, "led_red_blink", R0, R1, R2, R4)
        part_count = 14

        # V3 Ultra-Clean Unshaded Cable Jackets & Minimal Hardware
        CABLE_SPECS = {
            "strand_cat5e":  (hex_rgb("#AAB0B8"), hex_rgb("#D6DBE2")),
            "strand_cat6a":  (hex_rgb("#2C5D94"), hex_rgb("#4282C6")),
            "strand_fibre":  (hex_rgb("#246C70"), hex_rgb("#40B6B6")),
            "strand_power":  (hex_rgb("#222126"), hex_rgb("#3C3A42")),
            "strand_heavy":  (hex_rgb("#A85219"), hex_rgb("#D87826")),
            "strand_green":  (hex_rgb("#267A34"), hex_rgb("#3CBC4E")),
            "strand_yellow": (hex_rgb("#A87F26"), hex_rgb("#DFB03C")),
            "strand_red":    (hex_rgb("#8F2E2C"), hex_rgb("#CA4844")),
            "strand_purple": (hex_rgb("#64358A"), hex_rgb("#8E52C2")),
            "strand_white":  ((204, 204, 204),    (236, 236, 236)),
        }
        for cname, (edge, core) in CABLE_SPECS.items():
            part_pure_strand(edge, core).save(part_dir, cname)
            part_count += 1
        for dname, core in CABLE_DYES.items():
            edge = tuple(max(16, int(c * 0.74)) for c in core)
            part_pure_strand(edge, core).save(part_dir, f"strand_dyed_{dname}")
            part_count += 1
        part_boot().save(part_dir, "boot")
        part_rubber().save(part_dir, "rubber")
        part_port_plate().save(part_dir, "port_plate")
        part_count += 3
        for name, tex in (("rack_frame", part_rack_frame()), ("rack_foot", part_rack_foot()), ("rack_entry", part_rack_entry()),
                          ("bar_orange", part_bar(O3, O2, O1)), ("bar_teal", part_bar(T2, T1, T0)), ("drive_tray", part_drive_tray())):
            tex.save(part_dir, name)
        for kind, height in (("switch", 1), ("router", 1), ("patch", 1), ("power_strip", 1), ("fan", 1), ("server", 2), ("nas", 2), ("battery", 2)):
            part_unit(kind, height).save(part_dir, f"unit_{kind}")
        part_unit("nas", 3).save(part_dir, "unit_nas_12")
        part_count += 15

    print(f"Generated {len(generated)} block textures (+ .mcmeta) in {block_dir} and {part_count} part textures in {part_dir}")

if __name__ == "__main__":
    root = Path(__file__).resolve().parent.parent
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default=str(root / "textures" / "block"))
    ap.add_argument("--parts", default=str(root / "textures" / "part"))
    args = ap.parse_args()
    generate_all(Path(args.out), Path(args.parts))
