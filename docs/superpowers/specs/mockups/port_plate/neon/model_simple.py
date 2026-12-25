"""Simpler port plate mock-ups (Design C: Unbroken Line, Design D: Four Short Bars).

Minimal four-element silhouette matching the owner's sketch:
  1. Wide flat dark base (1..15, z = 0..1.0) with rear chest anchor (2..14, z = -1..0)
  2. Status light (C: thin unbroken line all round; D: four centred short bars)
  3. Plain raised ring (3..4, z = 1.0..2.75)
  4. Plain dark centred socket (5..11, z = 1.2..1.6) + plain 3-box round gland (z = 1.6..3.0)

Strict constraints satisfied:
  - 12 axis-aligned boxes for each plate (limit: 14), 3 boxes for the gland (limit: 3)
  - 3 steel tones total (N0, N2, N4); every steel face is flat with at most a 1px edge
  - 1 status colour per state with at most 1 brighter tone
  - z1 <= min(edge distance, 3.0), flat well floor at z = 1.2, exact 4-way symmetry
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


# Strictly three tones of steel across the whole plate (docs/STYLE_LANGUAGE.md)
N0 = _hex("#171619")  # dark socket opening & subtle outer base seam
N2 = _hex("#2F2D33")  # matte dark steel (base, well, side walls, rear anchor, socket body)
N4 = _hex("#4D4A53")  # raised ring face & crisp rim

# Status light palettes: (steady colour, one brighter tone)
LIGHTS = {
    "green": (_hex("#3CC44B"), _hex("#8CFF86")),
    "amber": (_hex("#E89220"), _hex("#FFD46B")),
    "red":   (_hex("#DC3A3A"), _hex("#FF827A")),
}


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
    n = len(frames)
    img = np.zeros((16 * n, 16, 4), dtype=np.uint8)
    for i, f in enumerate(frames):
        img[i * 16:(i + 1) * 16] = np.clip(np.round(f), 0, 255).astype(np.uint8)
    Image.fromarray(img, "RGBA").save(TMP / f"{name}.png")


def build_textures():
    """Create minimal 16x16 pixel maps: flat tones with at most a 1px edge, zero noise."""
    _tile("sp_n0", lambda x, y: N0)
    _tile("sp_n2", lambda x, y: N2)
    _tile("sp_n4", lambda x, y: N4)

    # Raised ring front (3..4): flat N4 face with clean dark inner edge? Pure flat N4 is cleanest!
    # Wide base front (1..15): calm flat N2 body (zero extra bright frame competing with raised ring)
    # Centred plain dark socket front (5..11): plain N2 rim (5..11) around pitch-dark N0 opening (6..10)
    def socket_front(x, y):
        if 6 <= x <= 9 and 6 <= y <= 9:
            return N0
        return N2

    _tile("sp_socket_front", socket_front)

    # Status lights: one colour + at most one brighter tone
    for state, (on, hi) in LIGHTS.items():
        _tile(f"sp_light_{state}", lambda x, y, on=on: on)
        _tile(f"sp_light_hi_{state}", lambda x, y, hi=hi: hi)

        # Design D front of each 4px bar (6..10): steady on with brighter 2px centre (7..8)
        def bar_front(x, y, on=on, hi=hi):
            if (x in (7, 8)) or (y in (7, 8)):
                return hi
            return on

        _tile(f"sp_bar_{state}", bar_front)

        # Calm 2-frame green animation strips (16x32)
        if state == "green":
            _strip_save("simple_c_green_anim", [R._tex["sp_light_green"], R._tex["sp_light_hi_green"]])
            _strip_save("simple_d_green_anim", [R._tex["sp_light_green"], R._tex["sp_bar_green"]])


def _ring(m, n, z0, z1, tex, glow=()):
    a, b = 16.0 - m, 16.0 - n
    return [
        B((m, b, z0), (a, a, z1), tex, glow=glow),
        B((m, m, z0), (a, n, z1), tex, glow=glow),
        B((m, n, z0), (n, b, z1), tex, glow=glow),
        B((b, n, z0), (a, b, z1), tex, glow=glow),
    ]


def _cardinals(lo, hi, m, n, z0, z1, tex, glow=()):
    a, b = 16.0 - m, 16.0 - n
    return [
        B((lo, b, z0), (hi, a, z1), tex, glow=glow),
        B((lo, m, z0), (hi, n, z1), tex, glow=glow),
        B((m, lo, z0), (n, hi, z1), tex, glow=glow),
        B((b, lo, z0), (a, hi, z1), tex, glow=glow),
    ]


def _slab(m, z0, z1, tex, glow=()):
    return B((m, m, z0), (16.0 - m, 16.0 - m, z1), tex, glow=glow)


def _shared_shell():
    """Shared 8 boxes: rear chest grip, wide solid base, flat well floor, plain dark socket, raised ring."""
    socket_tex = {"south": "sp_socket_front", "*": "sp_n4"}
    ring_tex = {"south": "sp_n4", "*": "sp_n2"}
    return [
        # 1. Rear chest anchor (z = -1..0, 2..14 fits inside chest 1..15 x 0..14) [1]
        _slab(2.0, -1.0, 0.0, "sp_n2"),
        # 2. Wide solid base against the block (1..15, z = 0..1.0), pure flat N2 [1]
        _slab(1.0, 0.0, 1.0, "sp_n2"),
        # 3. Flat well floor (4..12, z = 1.0..1.2), pure flat N2 [1]
        _slab(4.0, 1.0, 1.2, "sp_n2"),
        # 4. Centred plain dark socket (5..11 outer, 6..10 N0 dark opening, z = 1.2..1.6) [1]
        _slab(5.0, 1.2, 1.6, socket_tex),
    ] + _ring(3.0, 4.0, 1.0, 2.75, ring_tex)  # 5. Plain raised ring (z = 1.0..2.75) [4]


# ---------------------------------------------------------------------------
# DESIGN C — Thin Unbroken Light Line (12 boxes)
# ---------------------------------------------------------------------------
def design_c(state="green"):
    """Wide flat base, one thin unbroken glowing line all round (m = 2.4..3.0, z = 1.0..1.65),
    plain raised ring, plain dark centred socket."""
    return _shared_shell() + _ring(2.4, 3.0, 1.0, 1.65, f"sp_light_{state}", glow=("*",))


# ---------------------------------------------------------------------------
# DESIGN D — Four Short Centred Light Bars (12 boxes)
# ---------------------------------------------------------------------------
def design_d(state="green"):
    """Wide flat base, four short glowing bars centred on each side (6..10, m = 2.0..3.0, z = 1.0..1.85),
    plain raised ring, plain dark centred socket."""
    bar_tex = {"south": f"sp_bar_{state}", "*": f"sp_light_{state}"}
    return _shared_shell() + _cardinals(6.0, 10.0, 2.0, 3.0, 1.0, 1.85, bar_tex, glow=("*",))


# ---------------------------------------------------------------------------
# Plain 3-Box Round Cable Gland (z = 1.6..3.0, max 6.2..9.8)
# ---------------------------------------------------------------------------
def plain_gland():
    """One plain round-looking cable gland in 3 boxes (z = 1.6..3.0, <= 6.2..9.8)."""
    body_tex = {"south": "sp_n4", "*": "sp_n2"}
    return [
        # Two crossed boxes forming a plain octagonal plug body (6.2..9.8)
        B((6.2, 6.8, 1.6), (9.8, 9.2, 2.6), body_tex),
        B((6.8, 6.2, 1.62), (9.2, 9.8, 2.58), body_tex),
        # Plain dark strain-relief collar where the cables enter (6.7..9.3, z = 2.6..3.0)
        B((6.7, 6.7, 2.6), (9.3, 9.3, 3.0), "sp_n2"),
    ]


# ---------------------------------------------------------------------------
# Smooth 3D Tangent-Aligned S-Curved Cables (32 steps, zero comb edges)
# ---------------------------------------------------------------------------
def _curve_point(cx, cy, t, z0=2.85, z1=11.0):
    ease = (0.5 - 0.5 * math.cos(math.pi * t)) ** 1.3
    # Tiny pre-offset inside the gland (0.10) keeps multiple cables cleanly separated as they emerge
    u = 0.10 + 0.90 * ease
    return np.array([
        8.0 + (cx - 8.0) * u,
        8.0 + (cy - 8.0) * u,
        z0 + (z1 - z0) * t,
    ], dtype=float)


def _tangent_frame(tangent):
    """Right-handed orthonormal 3x3 matrix whose local +Z axis follows tangent."""
    tz = tangent / np.linalg.norm(tangent)
    ref = np.array([0.0, 1.0, 0.0]) if abs(tz[1]) < 0.9 else np.array([1.0, 0.0, 0.0])
    tx = np.cross(ref, tz)
    tx /= np.linalg.norm(tx)
    ty = np.cross(tz, tx)
    return np.stack([tx, ty, tz], axis=1)


def _local_jacket(length, r, kind, s0, s1):
    """Two crossed boxes centred at (0, 0, 0) along local Z with smooth continuous UV."""
    e = r * 0.42
    half = length * 0.5
    out = []
    for wide_ax in (0, 1):
        hx = r if wide_ax == 0 else r - e
        hy = r if wide_ax == 1 else r - e
        hz = half - (0.005 if wide_ax == 1 else 0.0)
        tex = {
            "west":  (f"strand_{kind}", (s0, 0, s1, 4), 0),
            "east":  (f"strand_{kind}", (s0, 0, s1, 4), 0),
            "up":    (f"strand_{kind}", (s0, 0, s1, 4), 90),
            "down":  (f"strand_{kind}", (s0, 0, s1, 4), 90),
            "north": f"strand_{kind}",
            "south": f"strand_{kind}",
        }
        out.append(B((-hx, -hy, -hz), (hx, hy, hz), tex))
    return out


def add_curved_cables(scene, places, pos=(0, 0, 0), d="north", z_end=13.5,
                      kinds=("cat6a", "yellow", "red", "green", "power", "purple", "white", "cat5e", "fibre")):
    """Add the plain 3-box gland and smooth 32-step tangent-aligned S-curved cables to a Scene."""
    if not places:
        return
    scene.put(plain_gland(), pos, d)

    R_sc = R.facing(d)
    t_sc = np.array(pos, float) * 16.0 + 8.0 - R_sc @ np.full(3, 8.0)

    steps = 32
    z_start, z_curve_end = 2.85, 11.0
    for idx, (cx, cy) in enumerate(places):
        kind = kinds[idx % len(kinds)]
        r = M.THICK.get(kind, 1.2)
        if cx == 8 and cy == 8:
            scene.put(M.jacket((8.0, 8.0, 8.0), 2, z_start, z_end, kind), pos, d)
            continue

        pts = [_curve_point(cx, cy, i / steps, z_start, z_curve_end) for i in range(steps + 1)]
        arc = 0.0
        for i in range(steps):
            p0, p1 = pts[i], pts[i + 1]
            seg = p1 - p0
            seg_len = float(np.linalg.norm(seg))
            mid = 0.5 * (p0 + p1)
            m_loc = _tangent_frame(seg)
            # Slight length overlap closes mitre joints cleanly with zero gaps or comb steps
            pad_len = seg_len + r * 0.22
            for bx in _local_jacket(pad_len, r, kind, arc, arc + seg_len):
                scene.items.append((bx, R_sc @ m_loc, t_sc + R_sc @ mid))
            arc += seg_len

        scene.put(M.jacket((float(cx), float(cy), 8.0), 2, z_curve_end - 0.12, z_end, kind), pos, d)


# ---------------------------------------------------------------------------
# Automated Strict Validator
# ---------------------------------------------------------------------------
def validate(name, boxes, gland_boxes):
    assert len(boxes) <= 14, f"{name}: {len(boxes)} boxes exceeds 14"
    assert len(gland_boxes) <= 3, f"{name}: gland has {len(gland_boxes)} boxes (limit 3)"
    eps = 1e-6
    depth_by_edge = {}
    for i, bx in enumerate(boxes):
        assert bx.turn is None, f"{name}: box {i} has rotation"
        x0, y0, z0 = bx.a
        x1, y1, z1 = bx.b
        assert x0 < x1 and y0 < y1 and z0 < z1, f"{name}: degenerate box {i}"
        assert z0 >= -1.0 - eps, f"{name}: box {i} behind z=-1"
        assert z1 <= 3.0 + eps, f"{name}: box {i} exceeds z=3"
        d = min(x0, 16.0 - x1, y0, 16.0 - y1)
        if z1 > eps:
            assert z1 <= d + eps, f"{name}: box {i} z1={z1} > edge distance d={d}"
            key = round(d, 2)
            depth_by_edge[key] = max(depth_by_edge.get(key, 0.0), round(z1, 2))
        if z1 > 1.2 + eps:
            ix0, ix1 = max(x0, 4.0), min(x1, 12.0)
            iy0, iy1 = max(y0, 4.0), min(y1, 12.0)
            if ix1 - ix0 > eps and iy1 - iy0 > eps:
                assert x0 >= 5.0 - eps and x1 <= 11.0 + eps and y0 >= 5.0 - eps and y1 <= 11.0 + eps, (
                    f"{name}: box {i} intrudes into well outside 5..11 socket"
                )
    for i in range(len(boxes)):
        a0, b0 = boxes[i].a, boxes[i].b
        for j in range(i + 1, len(boxes)):
            a1, b1 = boxes[j].a, boxes[j].b
            ov = [min(b0[k], b1[k]) - max(a0[k], a1[k]) for k in range(3)]
            assert not all(v > eps for v in ov), f"{name}: boxes {i} & {j} overlap in 3D"
            for ax in range(3):
                other = [k for k in range(3) if k != ax]
                if all(ov[k] > eps for k in other):
                    assert abs(a0[ax] - a1[ax]) > eps, f"{name}: coplanar low face ax={ax} on {i} & {j}"
                    assert abs(b0[ax] - b1[ax]) > eps, f"{name}: coplanar high face ax={ax} on {i} & {j}"
    xs = sorted({v for bx in boxes for v in (bx.a[0], bx.b[0], bx.a[1], bx.b[1])})
    mids = [(xs[i] + xs[i + 1]) / 2.0 for i in range(len(xs) - 1) if xs[i + 1] - xs[i] > eps]
    zs = sorted({v for bx in boxes for v in (bx.a[2], bx.b[2])})
    zmids = [(zs[i] + zs[i + 1]) / 2.0 for i in range(len(zs) - 1) if zs[i + 1] - zs[i] > eps]

    def occ(x, y, z):
        return any(bx.a[0] < x < bx.b[0] and bx.a[1] < y < bx.b[1] and bx.a[2] < z < bx.b[2] for bx in boxes)

    for z in zmids:
        for x in mids:
            for y in mids:
                assert occ(x, y, z) == occ(16.0 - y, x, z), f"{name}: 90-deg asymmetry"
                assert occ(x, y, z) == occ(y, x, z), f"{name}: mirror asymmetry"

    for bx in gland_boxes:
        assert bx.a[0] >= 6.2 - eps and bx.b[0] <= 9.8 + eps
        assert bx.a[1] >= 6.2 - eps and bx.b[1] <= 9.8 + eps
        assert bx.a[2] >= 1.2 - eps and bx.b[2] <= 3.0 + eps

    return len(boxes), len(gland_boxes), dict(sorted(depth_by_edge.items()))


# ---------------------------------------------------------------------------
# Renders: compare_simple.png (>= 26 px / 1/16th block) + 64 px/block check
# ---------------------------------------------------------------------------
ONE_CABLE = [(8, 8)]
THREE_CABLES = [(5, 5), (11, 11), (5, 11)]


def _shot(name, plate_boxes, cables, body, yaw, pitch, scale=26, ss=2):
    s = R.Scene().put(body, (0, 0, -1), "south")
    s.put(plate_boxes, (0, 0, 0))
    add_curved_cables(s, cables)
    s.draw(name, yaw=yaw, pitch=pitch, scale=scale, pad=0.5, ss=ss)
    return Image.open(TMP / f"{name}.png")


def render_compare_simple():
    """Rows C and D only, 26 px per 1/16th block, 4 pictures per row, clean minimal labels."""
    font_row = ImageFont.truetype("arial.ttf", 44)
    font_lbl = ImageFont.truetype("arial.ttf", 22)

    chest = M.chest()
    furnace = M.cube("furnace_side", "furnace_side", "furnace_top")
    machine = M.cube("machine_side", "machine_side", "machine_top")

    col_labels = ["Chest, empty", "Furnace, 1 cable", "Machine, 3 cables", "Front, amber"]
    rows = []
    for letter, make in (("C", design_c), ("D", design_d)):
        imgs = [
            _shot(f"s_{letter}0", make("green"), [], chest, -32, 20, scale=26, ss=2),
            _shot(f"s_{letter}1", make("green"), ONE_CABLE, furnace, -32, 20, scale=26, ss=2),
            _shot(f"s_{letter}2", make("green"), THREE_CABLES, machine, 38, 22, scale=26, ss=2),
            _shot(f"s_{letter}3", make("amber"), [], machine, 0, 0, scale=26, ss=2),
        ]
        rows.append((letter, imgs))

    pad_x, pad_y = 32, 36
    left_gutter = 76
    lbl_h = 40
    col_w = [max(im[c].width for _, im in rows) for c in range(4)]
    row_h = [max(im.height for im in imgs) for _, imgs in rows]

    total_w = left_gutter + sum(col_w) + pad_x * 5
    total_h = pad_y + sum(h + lbl_h + pad_y for h in row_h)

    canvas = Image.new("RGB", (total_w, total_h), (34, 37, 43))
    d = ImageDraw.Draw(canvas)

    y = pad_y
    for (letter, imgs), hh in zip(rows, row_h):
        d.text((24, y + hh // 2 - 24), letter, (242, 244, 248), font_row)
        x = left_gutter + pad_x
        for c, im in enumerate(imgs):
            px = x + (col_w[c] - im.width) // 2
            py = y + (hh - im.height) // 2
            canvas.paste(im, (px, py), im)
            lbl = col_labels[c]
            tw = d.textlength(lbl, font=font_lbl)
            d.text((x + (col_w[c] - tw) / 2, y + hh + 10), lbl, (195, 201, 210), font_lbl)
            x += col_w[c] + pad_x
        y += hh + lbl_h + pad_y

    canvas.save(HERE / "compare_simple.png")
    print("Saved compare_simple.png:", canvas.size)


def render_checks():
    """Diagnostic renders in TMP: 64 px/block wall check (C & D in green/amber/red) + 90-deg corner check."""
    machine = M.cube("machine_side", "machine_side", "machine_top")
    furnace = M.cube("furnace_side", "furnace_side", "furnace_top")
    chest = M.chest()
    floor = [B((0, 12, 0), (16, 16, 16), "smooth_stone")]

    for letter, make in (("C", design_c), ("D", design_d)):
        s = R.Scene()
        layout = [
            (0, 1, machine, "green", ONE_CABLE),
            (1, 1, machine, "green", THREE_CABLES),
            (2, 1, furnace, "amber", ONE_CABLE),
            (3, 1, machine, "red",   []),
            (0, 0, chest,   "green", []),
            (1, 0, chest,   "amber", ONE_CABLE),
            (2, 0, furnace, "green", THREE_CABLES),
            (3, 0, machine, "green", ONE_CABLE),
        ]
        for bx, by, body, state, cables in layout:
            s.put(body, (bx, by, -1), "south")
            s.put(make(state), (bx, by, 0))
            add_curved_cables(s, cables, pos=(bx, by, 0), z_end=10.5)
        for fx in range(-1, 5):
            for fz in (-1, 0):
                s.put(floor, (fx, -1, fz))
        s.draw(f"check_64px_{letter}", yaw=-18, pitch=10, scale=4, pad=4, ss=2)

    for letter, make in (("C", design_c), ("D", design_d)):
        s = R.Scene()
        s.put(machine, (0, 0, -1), "south")
        s.put(machine, (0, -1, 0), "south")
        s.put(make("green"), (0, 0, 0), "north")
        s.put(make("red"), (0, 0, 0), "down")
        s.draw(f"corner_simple_{letter}", yaw=-35, pitch=25, scale=14, pad=1, ss=2)


if __name__ == "__main__":
    build_textures()
    gland = plain_gland()
    for name, make in (("Design C (Unbroken Line)", design_c), ("Design D (Four Short Bars)", design_d)):
        cnt, gcnt, depths = validate(name, make("green"), gland)
        print(f"OK {name}: {cnt} plate boxes, {gcnt} gland boxes, max depth by edge distance: {depths}")
    render_compare_simple()
    render_checks()
