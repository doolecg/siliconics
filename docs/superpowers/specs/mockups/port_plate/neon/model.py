"""Port plate redesign mock-ups (Design A: Stepped Scanner, Design B: Clamped Diffuser).

Both designs emphasize a heavy, stepped mounting foot widest against the block/chest,
a glowing scanner-style ring around the central well, one centred socket at z = 1.2
that looks finished empty, and one fixed-size round cable gland (z = 1.2..3.0) where
up to nine S-curved cables converge cleanly.

Recommendation: Design A (Stepped Scanner) — closest match to the bolted four-lug
scanner ring, boldest stepped-disc weight toward the block, and calmest readout across
large walls of machines.
"""
import math
import sys
import types
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[5]
sys.path.insert(0, str(ROOT / "tools"))
sys.modules["glow"] = types.SimpleNamespace(LIT={}, LIGHT={})

import numpy as np
from PIL import Image, ImageDraw, ImageFont
import render as R
import models as M

TMP = ROOT / "build/art/plates/neon"
TMP.mkdir(parents=True, exist_ok=True)
R.OUT = TMP

B = M.Box


def _hex(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


# Official Siliconics palette (docs/STYLE_LANGUAGE.md)
N0, N1, N2, N3, N4, N5, N6 = map(
    _hex, "#171619 #232226 #2F2D33 #3D3B42 #4D4A53 #5F5C66 #73707B".split()
)
H1, H2, H3, H4 = map(_hex, "#282B30 #393E45 #4D535C #656C77".split())
O0, O1, O2, O3 = map(_hex, "#6E320F #A84E16 #DA7420 #F29E38".split())

# Status light palettes: (deep flute, mid flute, steady on, bright highlight)
LIGHTS = {
    "green": (_hex("#1E5F29"), _hex("#2B943B"), _hex("#3CC44B"), _hex("#8CFF86")),
    "amber": (_hex("#7D4410"), _hex("#B86A16"), _hex("#E89220"), _hex("#FFD46B")),
    "red":   (_hex("#6B1818"), _hex("#AB2929"), _hex("#E03D3D"), _hex("#FF827A")),
}

# Warm metallic contact pins inside the empty central socket
AU1, AU2 = _hex("#7E5E22"), _hex("#C79A3E")


def _r(x, y):
    return min(x, 15 - x, y, 15 - y)


def _tile(name, fn):
    arr = np.zeros((16, 16, 4), dtype=float)
    arr[..., 3] = 255.0
    for y in range(16):
        for x in range(16):
            arr[y, x, :3] = fn(x, y)
    R._tex[name] = arr
    return arr


def _strip_save(name, frames):
    """Save a 16x(16*n) vertical animation strip PNG in TMP."""
    n = len(frames)
    img = np.zeros((16 * n, 16, 4), dtype=np.uint8)
    for i, f in enumerate(frames):
        img[i * 16:(i + 1) * 16] = np.clip(np.round(f), 0, 255).astype(np.uint8)
    Image.fromarray(img, "RGBA").save(TMP / f"{name}.png")


def build_textures():
    """Create all 16x16 pixel maps (flat-lit, zero noise, 4-way symmetrical)."""
    # Rear chest-grip sleeve: plain dark netherite with subtle recessed seam
    _tile("pp_grip", lambda x, y: N1 if _r(x, y) <= 1 else N2)

    # Central well floor (4..12) with centred dark socket cavity (5.6..10.4) & gold contacts
    def well_tex(x, y):
        dx = abs(x - 7.5)
        dy = abs(y - 7.5)
        d = max(dx, dy)
        # Deep socket cavity inside 6..10 (pixels 6..9)
        if d <= 1.6:
            if (x in (6, 9)) and (y in (6, 9)):
                return AU2  # 4 symmetrical recessed gold contact pins
            if (x in (7, 8)) and (y in (7, 8)):
                return N0   # deep central keyway
            return N1
        if d <= 2.6:
            if (x in (7, 8)) or (y in (7, 8)):
                return AU1 if d <= 2.1 else N1
            return N0
        # Recessed well surround (pixels 4..11): clean dark bay with subtle cardinal channels
        if (x in (7, 8)) or (y in (7, 8)):
            return N2
        if (x in (4, 11)) and (y in (4, 11)):
            return N2
        return N1

    _tile("pp_well", well_tex)

    # Central socket rim (5..11 outer, 5.6..10.4 inner): machined hopper iron
    def socket_rim(x, y):
        dx, dy = abs(x - 7.5), abs(y - 7.5)
        if dx >= 2.1 and dy >= 2.1:
            return H2
        if max(dx, dy) >= 2.2:
            return H4 if (x in (7, 8) or y in (7, 8)) else H3
        return H2

    _tile("pp_socket_rim", socket_rim)

    # Central cable gland textures (rubber boot, machined hopper-iron nut, strain-relief ferrule)
    _tile("pp_gland_boot", lambda x, y: N1 if _r(x, y) <= 1 else N2)
    def gland_nut(x, y):
        if x in (6, 9) and y in (6, 9):
            return H1
        if x in (7, 8) or y in (7, 8):
            return H4
        return H3
    _tile("pp_gland_nut", gland_nut)
    _tile("pp_gland_tip", lambda x, y: N3 if (x in (7, 8) or y in (7, 8)) else N2)

    # --- Design A (Stepped Scanner) steel textures ---
    # Wide cardinal base flange (m = 1.2..2.0): heavy machined dark steel disc with crisp steel key tab
    def a_flange(x, y):
        rr = _r(x, y)
        if rr == 0:
            return N2
        if rr == 1 and (x in (7, 8) or y in (7, 8)):
            return H4
        if x in (4, 11) or y in (4, 11):
            return N3
        return N4

    _tile("pp_a_flange", a_flange)

    # Bolted corner lug base (1..4): bright machined screw head at exposed corner (1, 1)
    def a_lug(x, y):
        mx, my = min(x, 15 - x), min(y, 15 - y)
        if mx == 1 and my == 1:
            return N6  # visible bolted fastener on each projecting corner lug (1_scanner.png)
        if (mx == 1 and my == 2) or (mx == 2 and my == 1):
            return N4
        if mx == 1 or my == 1:
            return N3
        if mx == 0 or my == 0:
            return N2
        return N3

    _tile("pp_a_lug", a_lug)

    # Upper corner lug retainer cap (2..4): crisp stepped shoulder framing the glowing cells
    def a_lug_cap(x, y):
        mx, my = min(x, 15 - x), min(y, 15 - y)
        if mx == 2 and my == 2:
            return N5
        if mx == 3 and my == 3:
            return N2
        if mx <= 1 or my <= 1:
            return N3
        return N4

    _tile("pp_a_lug_cap", a_lug_cap)

    # Tier-2 dark backing bed behind the scanner cells
    _tile("pp_a_bed", lambda x, y: N2 if _r(x, y) <= 1 else N3)

    # Tier-3 raised inner aperture collar (3..4): dark netherite with crisp hopper-iron cardinal index
    def a_collar(x, y):
        rr = _r(x, y)
        if rr <= 2:
            return N3
        if rr == 3:
            if x in (7, 8) or y in (7, 8):
                return H4
            return N4
        return N2

    _tile("pp_a_collar", a_collar)

    # --- Design B (Clamped Diffuser) steel textures ---
    # Wide chamfered-octagon mounting backplate (z = 0..0.9)
    def b_base(x, y):
        rr = _r(x, y)
        mx, my = min(x, 15 - x), min(y, 15 - y)
        if rr == 0:
            return N2
        if mx == 2 and my == 2:
            return N5  # corner base chamfer fastener
        if rr == 1:
            return N4
        return N3

    _tile("pp_b_base", b_base)

    # Cardinal steel clamp feet & bridges locking the diffuser ring down (3_brown_plates_teal_channels.png)
    def b_clamp(x, y):
        rr = _r(x, y)
        if rr == 1 and (x in (7, 8) or y in (7, 8)):
            return N6  # bolt head on cardinal clamp foot
        if rr == 2 and (x in (7, 8) or y in (7, 8)):
            return H4  # steel rib on clamp bridge over diffuser
        if x in (6, 9) or y in (6, 9):
            return N3
        return N4

    _tile("pp_b_clamp", b_clamp)

    # Inner dark backing wall behind diffuser ring
    _tile("pp_b_inner", lambda x, y: N2)

    # Front octagonal aperture shroud (m = 2.8..4.0)
    def b_shroud(x, y):
        mx, my = min(x, 15 - x), min(y, 15 - y)
        if mx == 3 and my == 3:
            return N5
        if _r(x, y) == 3:
            return H4 if (x in (7, 8) or y in (7, 8)) else N4
        return N3

    _tile("pp_b_shroud", b_shroud)

    # --- Status Light Textures (Green / Amber / Red) ---
    for state, (lo, mid, on, hi) in LIGHTS.items():
        # Design A: 12 discrete scanner cells (3 per side: 4..5, 7..8, 10..11; dark dividers at 6, 9)
        def make_cells(highlight_cell=1, lo=lo, mid=mid, on=on, hi=hi):
            def f(x, y):
                if 4 <= x <= 11 and (y <= 3 or y >= 12):
                    v, side_edge = x, (y in (0, 1, 14, 15))
                elif 4 <= y <= 11 and (x <= 3 or x >= 12):
                    v, side_edge = y, (x in (0, 1, 14, 15))
                else:
                    return N1
                if v in (6, 9):
                    return N1
                cell = 0 if v <= 5 else 1 if v <= 8 else 2
                # Orient clockwise on opposite sides for smooth 4-fold rotational sweep
                if (y >= 12 and 4 <= x <= 11) or (x <= 3 and 4 <= y <= 11):
                    cell = 2 - cell
                if side_edge:
                    return on if cell == highlight_cell else mid
                return hi if cell == highlight_cell else on
            return f

        _tile(f"pp_a_cells_{state}", make_cells(highlight_cell=1))

        # Design B: Calm ribbed glass diffuser (smooth fluted optical shading, no checkerboard harshness)
        def make_diffuser(phase=0, lo=lo, mid=mid, on=on, hi=hi):
            def f(x, y):
                horiz = min(y, 15 - y) <= min(x, 15 - x)
                v = x if horiz else y
                depth_px = min(y, 15 - y) if horiz else min(x, 15 - x)
                side_edge = depth_px <= 1
                # Subtle dark bevel under the 4 cardinal steel clamps (v in 6..9 -> shadow at 7..8)
                if v in (7, 8):
                    return lo if side_edge else mid
                # Fine alternating glass flutes: calm mid/on rhythm with gentle highlight traveling along corner arcs
                rib = v % 2
                # Distance from corner along each side: 0 at outer corner (2,13), 1 at (3,12), 2 at (4,11), 3 at (5,10)
                k = min(v, 15 - v) - 2
                is_pulse = (k == phase)
                if side_edge:
                    return on if is_pulse else (mid if rib == 0 else lo)
                if is_pulse:
                    return hi
                return on if rib == 0 else mid
            return f

        _tile(f"pp_b_diffuser_{state}", make_diffuser(phase=0))

        # Generate and save 4-frame green animation strips (16x64)
        if state == "green":
            a_frames = [
                _tile(f"_tmp_a_f{i}", make_cells(highlight_cell=hc))
                for i, hc in enumerate((0, 1, 2, -1))
            ]
            _strip_save("scanner_cells_green_anim", a_frames)

            b_frames = [
                _tile(f"_tmp_b_f{i}", make_diffuser(phase=p))
                for i, p in enumerate((0, 1, 2, 3))
            ]
            _strip_save("diffuser_ring_green_anim", b_frames)


def _ring(m, n, z0, z1, tex, glow=()):
    """Four strictly disjoint bars forming a square ring between m and n from the block edge."""
    a, b = 16.0 - m, 16.0 - n
    return [
        B((m, b, z0), (a, a, z1), tex, glow=glow),
        B((m, m, z0), (a, n, z1), tex, glow=glow),
        B((m, n, z0), (n, b, z1), tex, glow=glow),
        B((b, n, z0), (a, b, z1), tex, glow=glow),
    ]


def _cardinals(lo, hi, m, n, z0, z1, tex, glow=()):
    """Four strictly disjoint cardinal bars spanning [lo, hi] along each side, [m, n] from edge."""
    a, b = 16.0 - m, 16.0 - n
    return [
        B((lo, b, z0), (hi, a, z1), tex, glow=glow),
        B((lo, m, z0), (hi, n, z1), tex, glow=glow),
        B((m, lo, z0), (n, hi, z1), tex, glow=glow),
        B((b, lo, z0), (a, hi, z1), tex, glow=glow),
    ]


def _corners(m, n, z0, z1, tex, glow=()):
    """Four strictly disjoint corner blocks between m and n from each corner."""
    a, b = 16.0 - m, 16.0 - n
    return [
        B((x0, y0, z0), (x1, y1, z1), tex, glow=glow)
        for x0, x1 in ((m, n), (b, a))
        for y0, y1 in ((m, n), (b, a))
    ]


def _slab(m, z0, z1, tex, glow=()):
    return B((m, m, z0), (16.0 - m, 16.0 - m, z1), tex, glow=glow)


# ---------------------------------------------------------------------------
# Today's plate (from PortPlate.java)
# ---------------------------------------------------------------------------
def today(state="green"):
    return (
        [_slab(2, 0, 1.2, "port_plate")]
        + _ring(2, 3, 1.2, 1.7, "port_plate")
        + [B((7, 13, 1.7), (9, 14, 1.72), {"south": (f"led_{state}", (0, 0, 16, 16), 0)}, glow=("*",))]
    )


# ---------------------------------------------------------------------------
# DESIGN A — Stepped Scanner (RECOMMENDED) — 30 boxes
# ---------------------------------------------------------------------------
def design_a(state="green"):
    """Three-tier stepped mounting foot with 4 bolted corner lugs, 12 glowing scanner cells,
    raised inner collar, and centred hopper-iron socket."""
    boxes = []
    # 1. Rear chest-grip anchor (z = -1..0, 2..14 fits cleanly on chest 1..15 x 0..14) [1]
    boxes.append(_slab(2.0, -1.0, 0.0, "pp_grip"))
    # 2. Central open well floor (flat at z = 1.2) + dark contact socket face [1]
    boxes.append(_slab(4.0, 0.0, 1.2, "pp_well"))
    # 3. Centred socket rim (5.0..11.0 outer, 5.6..10.4 opening) [4]
    boxes += _ring(5.0, 5.6, 1.2, 1.75, "pp_socket_rim")
    # 4. Tier 1: Four wide bolted corner lug bases (m = 1.0, z = 0..1.0) [4]
    boxes += _corners(1.0, 4.0, 0.0, 1.0, "pp_a_lug")
    # 5. Tier 1: Four wide cardinal mounting flanges (m = 1.2..2.0, z = 0..0.8) [4]
    boxes += _cardinals(4.0, 12.0, 1.2, 2.0, 0.0, 0.8, "pp_a_flange")
    # 6. Tier 2: Four stepped corner lug retainer caps (m = 2.0..4.0, z = 1.0..2.0) [4]
    boxes += _corners(2.0, 4.0, 1.0, 2.0, "pp_a_lug_cap")
    # 7. Tier 2: Four cardinal stepped backing beds behind the scanner cells (m = 2.0..3.0, z = 0..1.4) [4]
    boxes += _cardinals(4.0, 12.0, 2.0, 3.0, 0.0, 1.4, "pp_a_bed")
    # 8. Tier 2: Four glowing 3-cell scanner strips (12 cells total, m = 2.1..3.0, z = 1.4..1.95) [4]
    boxes += _cardinals(4.0, 12.0, 2.1, 3.0, 1.4, 1.95, f"pp_a_cells_{state}", glow=("*",))
    # 9. Tier 3: Four raised inner aperture collar rails (m = 3.0..4.0, z = 0..2.65) [4]
    boxes += _cardinals(4.0, 12.0, 3.0, 4.0, 0.0, 2.65, "pp_a_collar")
    return boxes


# ---------------------------------------------------------------------------
# DESIGN B — Clamped Diffuser — 31 boxes
# ---------------------------------------------------------------------------
def design_b(state="green"):
    """Heavy chamfered-octagon backplate, ribbed glowing glass diffuser ring bridged by
    four stepped cardinal steel clamps (creating 4 luminous corner arcs), raised dark
    front shroud, and centred hopper-iron socket."""
    boxes = []
    # 1. Rear chest-grip anchor (z = -1..0, 2..14) [1]
    boxes.append(_slab(2.0, -1.0, 0.0, "pp_grip"))
    # 2. Tier 1: Wide chamfered-octagon mounting backplate core (1.8..14.2, z = 0..0.9) [1]
    boxes.append(_slab(1.8, 0.0, 0.9, "pp_b_base"))
    # 3. Tier 1: Four wide cardinal mounting skirts (4..12, m = 1.0..1.8, z = 0..0.9) [4]
    boxes += _cardinals(4.0, 12.0, 1.0, 1.8, 0.0, 0.9, "pp_b_base")
    # 4. Central open well floor (flat at z = 1.2) + dark contact socket face [1]
    boxes.append(_slab(4.0, 0.9, 1.2, "pp_well"))
    # 5. Centred socket rim (5.0..11.0 outer, 5.6..10.4 opening) [4]
    boxes += _ring(5.0, 5.6, 1.2, 1.75, "pp_socket_rim")
    # 6. Tier 2: Ribbed glowing glass diffuser ring (m = 2.0..3.0, z = 0.9..1.85) [4]
    boxes += _ring(2.0, 3.0, 0.9, 1.85, f"pp_b_diffuser_{state}", glow=("*",))
    # 7. Tier 2: Inner dark backing ring behind diffuser (m = 3.0..4.0, z = 0.9..1.85) [4]
    boxes += _ring(3.0, 4.0, 0.9, 1.85, "pp_b_inner")
    # 8. Tier 2: Four bolted cardinal clamp feet (6.4..9.6, m = 1.2..2.0, z = 0.9..1.2) [4]
    boxes += _cardinals(6.4, 9.6, 1.2, 2.0, 0.9, 1.2, "pp_b_clamp")
    # 9. Tier 2.5: Four cardinal steel clamp straps bridging OVER the diffuser (6.4..9.6, m = 2.0..2.8, z = 1.85..2.0) [4]
    boxes += _cardinals(6.4, 9.6, 2.0, 2.8, 1.85, 2.0, "pp_b_clamp")
    # 10. Tier 3: Raised dark steel front aperture shroud (m = 2.8..4.0, z = 1.85..2.65) [4]
    boxes += _ring(2.8, 4.0, 1.85, 2.65, "pp_b_shroud")
    return boxes


# ---------------------------------------------------------------------------
# Centred Round Cable Gland (z = 1.2..3.0, max 6.2..9.8) & Smooth S-Curved Cables
# ---------------------------------------------------------------------------
def _oct_col(r_wide, r_narrow, z0, z1, tex):
    """Two crossed axis-aligned boxes forming an octagonal cylinder, inset 0.02 in Z to avoid flicker."""
    return [
        B((8.0 - r_wide, 8.0 - r_narrow, z0), (8.0 + r_wide, 8.0 + r_narrow, z1), tex),
        B((8.0 - r_narrow, 8.0 - r_wide, z0 + 0.02), (8.0 + r_narrow, 8.0 + r_wide, z1 - 0.02), tex),
    ]


def central_gland():
    """Fixed-size round cable gland plugging into the central socket (z = 1.2..3.0, <= 6.2..9.8)."""
    return (
        _oct_col(1.55, 1.12, 1.2, 1.9, "pp_gland_boot")     # rubber boot seated cleanly inside 5.6..10.4
        + _oct_col(1.8, 1.26, 1.9, 2.55, "pp_gland_nut")    # machined hopper-iron compression nut (6.2..9.8)
        + _oct_col(1.4, 0.96, 2.55, 3.0, "pp_gland_tip")    # tapered dark strain-relief ferrule
    )


def curved_cables(places, z_end=13.4, kinds=("cat6a", "yellow", "red", "green", "power", "purple", "white", "cat5e", "fibre")):
    """Render each cable as a smooth S-curve of fine octagonal boxes from the central gland (z=2.9)
    out to its grid lane (cx, cy in {5, 8, 11}) at z=11.0, then straight to z_end."""
    if not places:
        return []
    out = central_gland()
    steps = 40
    z_start, z_curve_end = 2.9, 11.0
    dz = (z_curve_end - z_start) / steps
    for idx, (cx, cy) in enumerate(places):
        kind = kinds[idx % len(kinds)]
        if cx == 8 and cy == 8:
            out += M.jacket((8.0, 8.0, 8.0), 2, z_start, z_end, kind)
            continue
        for s in range(steps):
            za = z_start + s * dz
            zb = za + dz
            t = (s + 0.5) / steps
            # Smooth S-curve staying bunched right out of the gland, fanning into parallel lanes by z=11
            ease = (0.5 - 0.5 * math.cos(math.pi * t)) ** 1.3
            px = 8.0 + (cx - 8.0) * ease
            py = 8.0 + (cy - 8.0) * ease
            out += M.jacket((px, py, 8.0), 2, za, zb, kind)
        out += M.jacket((float(cx), float(cy), 8.0), 2, z_curve_end, z_end, kind)
    return out


def old_sockets_and_cables(places, z=1.2, z_end=13.4, kinds=("cat6a", "yellow", "red", "green", "power", "purple", "white", "cat5e", "fibre")):
    """Old per-cable sockets used for the 'Today' comparison row."""
    out = []
    for idx, (x, y) in enumerate(places):
        lo = lambda v: max(v - 2.5, 3.0)
        hi = lambda v: min(v + 2.5, 13.0)
        kind = kinds[idx % len(kinds)]
        out += [
            B((lo(x), lo(y), z), (hi(x), hi(y), z + 0.4), "steel"),
            B((x - 2, y - 2, z + 0.4), (x + 2, y + 2, z + 0.42), {"south": ("dark", (4, 4, 8, 8), 0)}),
            B((x - 1.5, y - 1.85, z + 0.42), (x + 1.5, y - 1.45, z + 0.44), {"south": ("gold", (0, 0, 2, 2), 0)}),
            B((x - 1.32, y - 1.32, z), (x + 1.32, y + 1.32, z + 1.2), "boot"),
        ] + M.jacket((x, y, 8), 2, z + 1.2, z_end, kind)
    return out


# ---------------------------------------------------------------------------
# Automated Geometry Validator
# ---------------------------------------------------------------------------
def validate(name, boxes):
    assert len(boxes) <= 32, f"{name}: {len(boxes)} boxes exceeds 32"
    eps = 1e-6
    depth_by_edge = {}
    for i, bx in enumerate(boxes):
        assert bx.turn is None, f"{name}: box {i} has rotation"
        x0, y0, z0 = bx.a
        x1, y1, z1 = bx.b
        assert x0 < x1 and y0 < y1 and z0 < z1, f"{name}: degenerate box {i}: {bx.a}..{bx.b}"
        assert z0 >= -1.0 - eps, f"{name}: box {i} reaches behind z=-1 ({z0})"
        assert z1 <= 3.0 + eps, f"{name}: box {i} exceeds z=3 ({z1})"
        d = min(x0, 16.0 - x1, y0, 16.0 - y1)
        if z1 > eps:
            assert z1 <= d + eps, f"{name}: box {i} {bx.a}..{bx.b} has z1={z1} > edge distance d={d}"
            key = round(d, 2)
            depth_by_edge[key] = max(depth_by_edge.get(key, 0.0), round(z1, 2))
        # Check well clearance (nothing outside socket 5..11 rises above z=1.2 inside 4..12)
        if z1 > 1.2 + eps:
            ix0, ix1 = max(x0, 4.0), min(x1, 12.0)
            iy0, iy1 = max(y0, 4.0), min(y1, 12.0)
            if ix1 - ix0 > eps and iy1 - iy0 > eps:
                assert x0 >= 5.0 - eps and x1 <= 11.0 + eps and y0 >= 5.0 - eps and y1 <= 11.0 + eps, (
                    f"{name}: box {i} intrudes into well outside 5..11 socket: {bx.a}..{bx.b}"
                )
    # Pairwise 3D volume overlap & coplanar same-normal face check
    for i in range(len(boxes)):
        a0, b0 = boxes[i].a, boxes[i].b
        for j in range(i + 1, len(boxes)):
            a1, b1 = boxes[j].a, boxes[j].b
            ov = [min(b0[k], b1[k]) - max(a0[k], a1[k]) for k in range(3)]
            assert not all(v > eps for v in ov), f"{name}: boxes {i} and {j} overlap in 3D: {a0}..{b0} vs {a1}..{b1}"
            for ax in range(3):
                other = [k for k in range(3) if k != ax]
                if all(ov[k] > eps for k in other):
                    assert abs(a0[ax] - a1[ax]) > eps, f"{name}: coplanar low face ax={ax} on {i} & {j}"
                    assert abs(b0[ax] - b1[ax]) > eps, f"{name}: coplanar high face ax={ax} on {i} & {j}"
    # Exact D4 symmetry check (90-deg rotation + mirror) over box union
    xs = sorted({v for bx in boxes for v in (bx.a[0], bx.b[0], bx.a[1], bx.b[1])})
    mids = [(xs[i] + xs[i + 1]) / 2.0 for i in range(len(xs) - 1) if xs[i + 1] - xs[i] > eps]
    zs = sorted({v for bx in boxes for v in (bx.a[2], bx.b[2])})
    zmids = [(zs[i] + zs[i + 1]) / 2.0 for i in range(len(zs) - 1) if zs[i + 1] - zs[i] > eps]

    def occ(x, y, z):
        return any(bx.a[0] < x < bx.b[0] and bx.a[1] < y < bx.b[1] and bx.a[2] < z < bx.b[2] for bx in boxes)

    for z in zmids:
        for x in mids:
            for y in mids:
                assert occ(x, y, z) == occ(16.0 - y, x, z), f"{name}: 90-deg asymmetry at ({x}, {y}, {z})"
                assert occ(x, y, z) == occ(y, x, z), f"{name}: mirror asymmetry at ({x}, {y}, {z})"
    return len(boxes), dict(sorted(depth_by_edge.items()))


# ---------------------------------------------------------------------------
# Rendering Helpers
# ---------------------------------------------------------------------------
ALL_NINE = [(x, y) for y in (5, 8, 11) for x in (5, 8, 11)]
THREE_CABLES = [(5, 5), (11, 11), (5, 11)]
ONE_CABLE = [(8, 8)]


def _shot(name, plate_boxes, cable_boxes, body, yaw, pitch, scale=14, ss=2):
    s = R.Scene().put(body, (0, 0, -1), "south")
    s.put(list(plate_boxes) + list(cable_boxes), (0, 0, 0))
    s.draw(name, yaw=yaw, pitch=pitch, scale=scale, pad=0.5, ss=ss)
    return Image.open(TMP / f"{name}.png")


def render_compare():
    """Build compare.png: Today vs Design A vs Design B across 6 columns."""
    font = ImageFont.truetype("arial.ttf", 24)
    small = ImageFont.truetype("arial.ttf", 16)

    chest = M.chest()
    furnace = M.cube("furnace_side", "furnace_side", "furnace_top")
    machine = M.cube("machine_side", "machine_side", "machine_top")

    specs = [
        ("Today (6 boxes)", today, old_sockets_and_cables),
        ("A — Stepped Scanner (30 boxes, recommended)", design_a, curved_cables),
        ("B — Clamped Diffuser (31 boxes)", design_b, curved_cables),
    ]
    col_titles = [
        "Chest — empty (working)",
        "Furnace — 1 cable",
        "Machine — 3 cables",
        "Machine — 9 cables",
        "Front — waiting (amber)",
        "Front — cut (red)",
    ]

    rows = []
    for idx, (label, make, wire_fn) in enumerate(specs):
        tag = f"r{idx}"
        imgs = [
            _shot(f"{tag}_c0", make("green"), [], chest, -32, 20),
            _shot(f"{tag}_c1", make("green"), wire_fn(ONE_CABLE), furnace, -32, 20),
            _shot(f"{tag}_c2", make("green"), wire_fn(THREE_CABLES), machine, 38, 22),
            _shot(f"{tag}_c3", make("green"), wire_fn(ALL_NINE), machine, -44, 22),
            _shot(f"{tag}_c4", make("amber"), [], machine, 0, 0),
            _shot(f"{tag}_c5", make("red"), [], machine, 0, 0),
        ]
        rows.append((label, imgs))

    pad_x, pad_y = 20, 18
    col_w = [max(im[c].width for _, im in rows) for c in range(len(col_titles))]
    row_h = [max(im.height for im in imgs) for _, imgs in rows]

    total_w = sum(col_w) + pad_x * (len(col_titles) + 1)
    header_h = 84
    row_head = 38
    total_h = header_h + sum(h + row_head + pad_y for h in row_h) + 16

    canvas = Image.new("RGB", (total_w, total_h), (34, 37, 43))
    d = ImageDraw.Draw(canvas)
    d.text((pad_x, 14), "PORT PLATE REDESIGN — STEPPED FOOT, GLOWING RING & SINGLE CENTRAL SOCKET", (240, 242, 245), font)
    d.rectangle([(0, 48), (total_w, 51)], fill=(218, 116, 32))

    x = pad_x
    for c, title in enumerate(col_titles):
        d.text((x, 60), title, (190, 196, 204), small)
        x += col_w[c] + pad_x

    y = header_h
    for (label, imgs), hh in zip(rows, row_h):
        d.rectangle([(pad_x - 6, y), (total_w - pad_x + 6, y + row_head + hh + 6)], fill=(42, 46, 54), outline=(66, 71, 82))
        d.text((pad_x + 4, y + 8), label, (242, 244, 248), small)
        x = pad_x
        for c, im in enumerate(imgs):
            px = x + (col_w[c] - im.width) // 2
            py = y + row_head + (hh - im.height) // 2
            canvas.paste(im, (px, py), im)
            x += col_w[c] + pad_x
        y += row_head + hh + pad_y

    canvas.save(HERE / "compare.png")
    print("Saved compare.png:", canvas.size)


def render_small():
    """Build small.png: recommended design (A) at ~48 px/block, 12 plates on a wall in mixed states."""
    s = R.Scene()
    machine = M.cube("machine_side", "machine_side", "machine_top")
    furnace = M.cube("furnace_side", "furnace_side", "furnace_top")
    chest = M.chest()

    # 4 wide x 3 tall wall of mixed blocks with 12 plates in mixed working / waiting / cut states
    layout = [
        (0, 2, machine, "green", ONE_CABLE),
        (1, 2, machine, "green", THREE_CABLES),
        (2, 2, furnace, "amber", ONE_CABLE),
        (3, 2, machine, "green", ALL_NINE),
        (0, 1, furnace, "green", ONE_CABLE),
        (1, 1, machine, "red", []),
        (2, 1, machine, "green", THREE_CABLES),
        (3, 1, furnace, "green", ONE_CABLE),
        (0, 0, chest,   "green", ONE_CABLE),
        (1, 0, chest,   "amber", []),
        (2, 0, chest,   "green", THREE_CABLES),
        (3, 0, machine, "red", []),
    ]
    for bx, by, body, state, cables in layout:
        s.put(body, (bx, by, -1), "south")
        parts = design_a(state) + (curved_cables(cables, z_end=10.0) if cables else [])
        s.put(parts, (bx, by, 0))

    floor = [B((0, 12, 0), (16, 16, 16), "smooth_stone")]
    for fx in range(-1, 5):
        for fz in (-1, 0):
            s.put(floor, (fx, -1, fz))

    # scale=3 -> 16 units * 3 = 48 pixels per block
    s.draw("wall_small", yaw=-18, pitch=10, scale=3, pad=4, ss=2)
    raw = Image.open(TMP / "wall_small.png")

    font_title = ImageFont.truetype("arial.ttf", 14)
    font_sub = ImageFont.truetype("arial.ttf", 12)
    pad = 16
    w = max(raw.width + pad * 2, 400)
    h = raw.height + pad * 2 + 40
    out = Image.new("RGB", (w, h), (34, 37, 43))
    d = ImageDraw.Draw(out)
    d.text((pad, 10), "Design A (Stepped Scanner) — 12 plates at ~48 px/block", (235, 238, 244), font_title)
    d.text((pad, 28), "Mixed green (working), amber (waiting), red (cut); 0, 1, 3 & 9 cables", (175, 182, 192), font_sub)
    out.paste(raw, ((w - raw.width) // 2, 48), raw)
    out.save(HERE / "small.png")
    print("Saved small.png:", out.size)


def render_corner_clearance_check():
    """Diagnostic render in TMP: two plates sharing one cable block (wall + floor) to prove zero overlap."""
    for tag, make in (("a", design_a), ("b", design_b)):
        s = R.Scene()
        machine = M.cube("machine_side", "machine_side", "machine_top")
        s.put(machine, (0, 0, -1), "south")
        s.put(machine, (0, -1, 0), "south")
        s.put(make("green"), (0, 0, 0), "north")
        s.put(make("amber"), (0, 0, 0), "down")
        s.draw(f"corner_check_{tag}", yaw=-35, pitch=25, scale=14, pad=1, ss=2)


if __name__ == "__main__":
    build_textures()
    for name, make in (("Design A (Stepped Scanner)", design_a), ("Design B (Clamped Diffuser)", design_b)):
        cnt, depths = validate(name, make("green"))
        print(f"OK {name}: {cnt} boxes, max depth by edge distance: {depths}")
    render_compare()
    render_small()
    render_corner_clearance_check()
