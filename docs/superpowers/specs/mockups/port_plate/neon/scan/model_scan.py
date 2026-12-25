"""Scan Port Plate model (block-facing glowing frosted-glass plate, soft pixel gradient to steel,
unbroken neon status tube, stepped metal connection box, plain 3-box cable gland).

Reads every texture directly from docs/superpowers/specs/mockups/port_plate/neon/scan/*.png
(all 64x64 opaque, 4 texels per 1/16th block; animated textures are vertical 64x(64*N) strips
with .png.mcmeta specifying interpolate=true).

Counts:
  - Plate: 11 axis-aligned boxes (limit: 14)
  - Plain gland: 3 axis-aligned boxes (limit: 3)
  - Max Z: 3.75 (never exceeds 3.75; z1 <= m for every box)
"""
import json
import math
import sys
import types
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[6]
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

_ANIM_STRIPS = {}


def load_scan_textures(anim_t=0.0):
    """Load all 64x64 static & animated textures from this folder into render._tex.

    For animated strips (with .png.mcmeta and interpolate=true), linearly blends between
    adjacent frames at fractional cycle position anim_t in [0, 1), matching Minecraft.
    """
    for p in sorted(HERE.glob("*.png")):
        if p.name in ("compare_scan.png",):
            continue
        im = Image.open(p).convert("RGBA")
        arr = np.asarray(im, dtype=float)
        assert arr.shape[1] == 64 and arr.shape[0] % 64 == 0, f"{p.name}: expected 64x(64*N), got {im.size}"
        assert (arr[..., 3] == 255).all(), f"{p.name}: must be fully opaque"
        n_frames = arr.shape[0] // 64
        if n_frames == 1:
            R._tex[p.stem] = arr
        else:
            meta_p = p.with_name(p.name + ".mcmeta")
            meta = json.loads(meta_p.read_text(encoding="utf-8")) if meta_p.exists() else {}
            frames = arr.reshape(n_frames, 64, 64, 4)
            _ANIM_STRIPS[p.stem] = (frames, meta)
            set_anim_time(p.stem, anim_t)


def set_anim_time(name, anim_t):
    """Set the blended frame of an animated texture at normalized cycle position anim_t in [0, 1)."""
    frames, meta = _ANIM_STRIPS[name]
    n = len(frames)
    pos = (anim_t % 1.0) * n
    i0 = int(math.floor(pos)) % n
    i1 = (i0 + 1) % n
    frac = pos - math.floor(pos)
    if meta.get("animation", {}).get("interpolate", False):
        R._tex[name] = frames[i0] * (1.0 - frac) + frames[i1] * frac
    else:
        R._tex[name] = frames[i0]


def set_all_anim_time(anim_t):
    for name in _ANIM_STRIPS:
        set_anim_time(name, anim_t)


def _side_wall_faces(x0, y0, z0, x1, y1, z1, north_tex, south_tex):
    """Map the four walls (up, west, down, east) of Parts 1 & 2 onto the four independent
    12-row strips of port_plate_side.png (rows 0..11 = z -1.0..2.0 at exact 4 texels/16th):
      - up:   strip 0 (UV v =  0.0 ..  3.0)
      - west: strip 1 (UV v =  4.0 ..  7.0)
      - down: strip 2 (UV v =  8.0 .. 11.0)
      - east: strip 3 (UV v = 12.0 .. 15.0)
    Because depth d_z = z + 1.0 maps linearly into UV v, Part 1 (z=-1..0.5 -> v+0..1.5) and
    Part 2 (z=0.5..2.0 -> v+1.5..3.0) form one seamless continuous wall with zero corner mirroring.
    """
    u_x0, u_x1 = x0, x1
    u_y0, u_y1 = 16.0 - y1, 16.0 - y0
    v_lo, v_hi = z0 + 1.0, z1 + 1.0
    return {
        "north": north_tex,
        "south": south_tex,
        "up":    ("port_plate_side", (u_x0, 0.0 + v_lo, u_x1, 0.0 + v_hi), 0),
        "west":  ("port_plate_side", (u_y0, 4.0 + v_hi, u_y1, 4.0 + v_lo), 90),
        "down":  ("port_plate_side", (u_x0, 8.0 + v_hi, u_x1, 8.0 + v_lo), 0),
        "east":  ("port_plate_side", (u_y0, 12.0 + v_lo, u_y1, 12.0 + v_hi), 90),
    }


def _metal_step_faces(x0, y0, z0, x1, y1, z1, v0, v1, south_tex="port_plate"):
    """Map the four side walls of a stepped metal box or gland onto a band [v0, v1] of port_plate_metal.png."""
    u_x0, u_x1 = x0, x1
    u_y0, u_y1 = 16.0 - y1, 16.0 - y0
    return {
        "north": "port_plate_metal",
        "south": south_tex,
        "up":    ("port_plate_metal", (u_x0, v0, u_x1, v1), 0),
        "west":  ("port_plate_metal", (u_y0, v1, u_y1, v0), 90),
        "down":  ("port_plate_metal", (u_x0, v1, u_x1, v0), 0),
        "east":  ("port_plate_metal", (u_y0, v0, u_y1, v1), 90),
    }


def _ring(m, n, z0, z1, tex, glow=()):
    a, b = 16.0 - m, 16.0 - n
    return [
        B((m, b, z0), (a, a, z1), tex, glow=glow),
        B((m, m, z0), (a, n, z1), tex, glow=glow),
        B((m, n, z0), (n, b, z1), tex, glow=glow),
        B((b, n, z0), (a, b, z1), tex, glow=glow),
    ]


# ---------------------------------------------------------------------------
# SCAN PORT PLATE — 11 axis-aligned boxes (limit: 14)
# ---------------------------------------------------------------------------
def port_plate(state="green"):
    """Return the 11 boxes of the block-facing glowing-glass port plate (state: green, amber, red)."""
    # Part 1: Glass slab against the block/chest (m=2.0, z=-1.0..0.5, full brightness) [1]
    glass = B(
        (2.0, 2.0, -1.0), (14.0, 14.0, 0.5),
        _side_wall_faces(2.0, 2.0, -1.0, 14.0, 14.0, 0.5, "port_plate_glass", "port_plate_glass"),
        glow=("*",),
    )

    # Part 2 & 3: Main plate body flush with glass (m=2.0, z=0.5..2.0, NOT fullbright) [1]
    #   Walls carry rows 6..11 of port_plate_side (soft gradient from glass colours -> steel);
    #   Back face (south, z=2.0) takes calm N3-N4 steel from port_plate.png.
    plate = B(
        (2.0, 2.0, 0.5), (14.0, 14.0, 2.0),
        _side_wall_faces(2.0, 2.0, 0.5, 14.0, 14.0, 2.0, "port_plate_metal", "port_plate"),
    )

    # Part 4: Unbroken neon status band on back of plate (m=2.75..3.50, z=2.0..2.35, fullbright) [4]
    neon = _ring(2.75, 3.50, 2.0, 2.35, f"port_plate_light_{state}", glow=("*",))

    # Part 5: Stepped metal connection box (z=2.0..3.4, opening 6.5..9.5 in port_plate.png) [5]
    #   Step 1 (m=4.5, z=2.0..2.5): corner-notched flange (3 strictly disjoint boxes)
    s1_mid = B((4.5, 5.25, 2.0),  (11.5, 10.75, 2.5), _metal_step_faces(4.5, 5.25, 2.0, 11.5, 10.75, 2.5, 0.0, 2.0))
    s1_bot = B((5.25, 4.5, 2.0),  (10.75, 5.25, 2.5), _metal_step_faces(5.25, 4.5, 2.0, 10.75, 5.25, 2.5, 0.0, 2.0))
    s1_top = B((5.25, 10.75, 2.0), (10.75, 11.5, 2.5), _metal_step_faces(5.25, 10.75, 2.0, 10.75, 11.5, 2.5, 0.0, 2.0))
    #   Step 2 (m=5.25, z=2.5..3.0): grooved middle tier
    s2 = B((5.25, 5.25, 2.5), (10.75, 10.75, 3.0), _metal_step_faces(5.25, 5.25, 2.5, 10.75, 10.75, 3.0, 2.0, 4.0))
    #   Step 3 (m=5.75, z=3.0..3.4): machined socket collar with dark 6.5..9.5 opening on south face
    s3 = B((5.75, 5.75, 3.0), (10.25, 10.25, 3.4), _metal_step_faces(5.75, 5.75, 3.0, 10.25, 10.25, 3.4, 4.0, 6.0))

    return [glass, plate] + neon + [s1_mid, s1_bot, s1_top, s2, s3]


# ---------------------------------------------------------------------------
# Part 6: PLAIN 3-BOX CABLE GLAND (only with cables, z = 3.4..3.75, inside 6..10)
# ---------------------------------------------------------------------------
def plain_gland():
    """Return the 3 plain axis-aligned boxes of the centred gland (max z = 3.75)."""
    face_body = ("port_plate_metal", (0.0, 7.5, 2.0, 8.0), 0)
    face_tip  = ("port_plate_metal", (0.0, 6.0, 2.0, 6.5), 0)
    return [
        B((6.25, 6.75, 3.40), (9.75, 9.25, 3.65), _metal_step_faces(6.25, 6.75, 3.40, 9.75, 9.25, 3.65, 6.0, 8.0, face_body)),
        B((6.75, 6.25, 3.41), (9.25, 9.75, 3.64), _metal_step_faces(6.75, 6.25, 3.41, 9.25, 9.75, 3.64, 6.0, 8.0, face_body)),
        B((6.75, 6.75, 3.65), (9.25, 9.25, 3.75), _metal_step_faces(6.75, 6.75, 3.65, 9.25, 9.25, 3.75, 6.0, 7.5, face_tip)),
    ]


# ---------------------------------------------------------------------------
# Smooth 32-Step Tangent-Aligned S-Curved Cables (from gland z = 3.65 outward)
# ---------------------------------------------------------------------------
def _curve_point(cx, cy, t, z0=3.65, z1=11.5):
    ease = (0.5 - 0.5 * math.cos(math.pi * t)) ** 1.3
    u = 0.10 + 0.90 * ease
    return np.array([
        8.0 + (cx - 8.0) * u,
        8.0 + (cy - 8.0) * u,
        z0 + (z1 - z0) * t,
    ], dtype=float)


def _tangent_frame(tangent):
    tz = tangent / np.linalg.norm(tangent)
    ref = np.array([0.0, 1.0, 0.0]) if abs(tz[1]) < 0.9 else np.array([1.0, 0.0, 0.0])
    tx = np.cross(ref, tz)
    tx /= np.linalg.norm(tx)
    ty = np.cross(tz, tx)
    return np.stack([tx, ty, tz], axis=1)


def _local_jacket(length, r, kind, s0, s1):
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


def add_curved_cables(scene, places, pos=(0, 0, 0), d="north", z_end=13.8,
                      kinds=("cat6a", "yellow", "red", "green", "power", "purple", "white", "cat5e", "fibre")):
    if not places:
        return
    scene.put(plain_gland(), pos, d)

    R_sc = R.facing(d)
    t_sc = np.array(pos, float) * 16.0 + 8.0 - R_sc @ np.full(3, 8.0)

    steps = 32
    z_start, z_curve_end = 3.65, 11.5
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
            pad_len = seg_len + r * 0.22
            for bx in _local_jacket(pad_len, r, kind, arc, arc + seg_len):
                scene.items.append((bx, R_sc @ m_loc, t_sc + R_sc @ mid))
            arc += seg_len
        scene.put(M.jacket((float(cx), float(cy), 8.0), 2, z_curve_end - 0.12, z_end, kind), pos, d)


# ---------------------------------------------------------------------------
# Strict Geometry Validator
# ---------------------------------------------------------------------------
def validate(boxes, gland_boxes):
    assert len(boxes) <= 14, f"{len(boxes)} boxes exceeds 14"
    assert len(gland_boxes) <= 3, f"gland has {len(gland_boxes)} boxes (limit 3)"
    eps = 1e-6
    depth_by_edge = {}
    for i, bx in enumerate(boxes):
        assert bx.turn is None
        x0, y0, z0 = bx.a
        x1, y1, z1 = bx.b
        assert x0 < x1 and y0 < y1 and z0 < z1
        assert z0 >= -1.0 - eps and z1 <= 3.75 + eps
        d = min(x0, 16.0 - x1, y0, 16.0 - y1)
        if z1 > eps:
            assert z1 <= d + eps, f"box {i}: z1={z1} > edge distance d={d}"
            key = round(d, 2)
            depth_by_edge[key] = max(depth_by_edge.get(key, 0.0), round(z1, 2))
    for i in range(len(boxes)):
        a0, b0 = boxes[i].a, boxes[i].b
        for j in range(i + 1, len(boxes)):
            a1, b1 = boxes[j].a, boxes[j].b
            ov = [min(b0[k], b1[k]) - max(a0[k], a1[k]) for k in range(3)]
            assert not all(v > eps for v in ov), f"boxes {i} & {j} overlap in 3D"
            for ax in range(3):
                other = [k for k in range(3) if k != ax]
                if all(ov[k] > eps for k in other):
                    assert abs(a0[ax] - a1[ax]) > eps, f"coplanar low face ax={ax} on {i} & {j}"
                    assert abs(b0[ax] - b1[ax]) > eps, f"coplanar high face ax={ax} on {i} & {j}"
    xs = sorted({v for bx in boxes for v in (bx.a[0], bx.b[0], bx.a[1], bx.b[1])})
    mids = [(xs[i] + xs[i + 1]) / 2.0 for i in range(len(xs) - 1) if xs[i + 1] - xs[i] > eps]
    zs = sorted({v for bx in boxes for v in (bx.a[2], bx.b[2])})
    zmids = [(zs[i] + zs[i + 1]) / 2.0 for i in range(len(zs) - 1) if zs[i + 1] - zs[i] > eps]

    def occ(x, y, z):
        return any(bx.a[0] < x < bx.b[0] and bx.a[1] < y < bx.b[1] and bx.a[2] < z < bx.b[2] for bx in boxes)

    for z in zmids:
        for x in mids:
            for y in mids:
                assert occ(x, y, z) == occ(16.0 - y, x, z), "90-deg asymmetry"
                assert occ(x, y, z) == occ(y, x, z), "mirror asymmetry"

    for bx in gland_boxes:
        assert bx.a[0] >= 6.0 - eps and bx.b[0] <= 10.0 + eps
        assert bx.a[1] >= 6.0 - eps and bx.b[1] <= 10.0 + eps
        assert bx.a[2] >= 3.4 - eps and bx.b[2] <= 3.75 + eps

    return len(boxes), len(gland_boxes), dict(sorted(depth_by_edge.items()))


# ---------------------------------------------------------------------------
# Renders: compare_scan.png + scan.gif + diagnostic checks
# ---------------------------------------------------------------------------
THREE_CABLES = [(5, 5), (11, 11), (5, 11)]


def _shot(name, state, cables, body, yaw, pitch, scale=24, ss=2):
    s = R.Scene()
    if body is not None:
        s.put(body, (0, 0, -1), "south")
    s.put(port_plate(state), (0, 0, 0))
    add_curved_cables(s, cables)
    s.draw(name, yaw=yaw, pitch=pitch, scale=scale, pad=0.5, ss=ss)
    return Image.open(TMP / f"{name}.png")


def render_compare_scan():
    """Large comparison sheet:
      Top row (wide): exact side view on chest (chest left, cables right),
      Middle/bottom grid: chest angled (empty), machine (3 cables), straight player side, glass front alone.
    """
    set_all_anim_time(0.0)
    font_lbl = ImageFont.truetype("arial.ttf", 22)

    chest = M.chest()
    machine = M.cube("machine_side", "machine_side", "machine_top")

    # 1. Exact side view on chest: chest on the left (-Z), cables on the right (+Z) -> yaw = -90, pitch = 0
    im_side = _shot("sc_side", "green", THREE_CABLES, chest, -90, 0, scale=26, ss=2)
    # 2. Chest without cables at an angle showing glass rim & gradient clearly
    im_chest = _shot("sc_chest", "green", [], chest, -46, 20, scale=24, ss=2)
    # 3. Dark Siliconics machine with 3 smooth S-curved cables
    im_mach = _shot("sc_mach", "green", THREE_CABLES, machine, 38, 22, scale=24, ss=2)
    # 4. Straight from the player's side (green neon, stepped box, dark opening)
    im_back = _shot("sc_back", "green", [], machine, 0, 0, scale=24, ss=2)
    # 5. Block-facing glass front alone (yaw=180, pitch=0)
    im_glass = _shot("sc_glass", "green", [], None, 180, 0, scale=24, ss=2)

    pad_x, pad_y = 32, 34
    lbl_h = 38

    row1 = [("Side view — chest left, glass -> gradient -> neon -> stepped box -> cables right", im_side)]
    row2 = [
        ("Chest, empty", im_chest),
        ("Machine, 3 cables", im_mach),
        ("Player side", im_back),
        ("Glass front (towards block)", im_glass),
    ]

    w1 = sum(im.width for _, im in row1) + pad_x * 2
    h1 = max(im.height for _, im in row1)
    w2 = sum(im.width for _, im in row2) + pad_x * (len(row2) + 1)
    h2 = max(im.height for _, im in row2)

    total_w = max(w1, w2)
    total_h = pad_y + h1 + lbl_h + pad_y + h2 + lbl_h + pad_y

    canvas = Image.new("RGB", (total_w, total_h), (34, 37, 43))
    d = ImageDraw.Draw(canvas)

    # Row 1: exact side view centred large at top
    lbl, im = row1[0]
    x1 = (total_w - im.width) // 2
    canvas.paste(im, (x1, pad_y), im)
    tw = d.textlength(lbl, font=font_lbl)
    d.text(((total_w - tw) / 2, pad_y + h1 + 10), lbl, (205, 211, 220), font_lbl)

    # Row 2: 4 views side by side
    y2 = pad_y + h1 + lbl_h + pad_y
    x = (total_w - w2) // 2 + pad_x
    for lbl, im in row2:
        py = y2 + (h2 - im.height) // 2
        canvas.paste(im, (x, py), im)
        tw = d.textlength(lbl, font=font_lbl)
        d.text((x + (im.width - tw) / 2, y2 + h2 + 10), lbl, (195, 201, 210), font_lbl)
        x += im.width + pad_x

    canvas.save(HERE / "compare_scan.png")
    print("Saved compare_scan.png:", canvas.size)


def render_scan_gif():
    """Render scan.gif: chest from an angle where the glowing glass rim & side gradient are well seen,
    blended across the 10 animated keyframes (30 frames @ 167 ms = 5.0 s seamless loop), <= 3 MB."""
    chest = M.chest()
    n_gif = 30
    bg = (34, 37, 43)
    frames_p = []
    for k in range(n_gif):
        set_all_anim_time(k / n_gif)
        im = _shot(f"gif_{k:02d}", "green", [], chest, -48, 20, scale=20, ss=2)
        comp = Image.new("RGB", (im.width + 24, im.height + 24), bg)
        comp.paste(im, (12, 12), im)
        frames_p.append(comp.quantize(colors=256, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE))

    gif_path = HERE / "scan.gif"
    frames_p[0].save(
        gif_path,
        save_all=True,
        append_images=frames_p[1:],
        duration=167,
        loop=0,
        optimize=True,
    )
    sz_kb = gif_path.stat().st_size / 1024.0
    assert sz_kb <= 3072.0, f"scan.gif too large: {sz_kb:.1f} KB"
    print(f"Saved scan.gif: {frames_p[0].size}, {n_gif} frames, {sz_kb:.1f} KB")
    set_all_anim_time(0.0)


def render_checks():
    """Diagnostic checks in TMP: amber & red states + 64 px/block wall + 90-degree corner clearance."""
    set_all_anim_time(0.0)
    machine = M.cube("machine_side", "machine_side", "machine_top")
    chest = M.chest()
    furnace = M.cube("furnace_side", "furnace_side", "furnace_top")
    floor = [B((0, 12, 0), (16, 16, 16), "smooth_stone")]

    # 64 px/block wall in mixed green / amber / red
    s = R.Scene()
    layout = [
        (0, 1, machine, "green", [(8, 8)]),
        (1, 1, machine, "green", THREE_CABLES),
        (2, 1, furnace, "amber", [(8, 8)]),
        (3, 1, machine, "red",   []),
        (0, 0, chest,   "green", []),
        (1, 0, chest,   "amber", [(8, 8)]),
        (2, 0, furnace, "green", THREE_CABLES),
        (3, 0, machine, "green", [(8, 8)]),
    ]
    for bx, by, body, state, cables in layout:
        s.put(body, (bx, by, -1), "south")
        s.put(port_plate(state), (bx, by, 0))
        add_curved_cables(s, cables, pos=(bx, by, 0), z_end=10.5)
    for fx in range(-1, 5):
        for fz in (-1, 0):
            s.put(floor, (fx, -1, fz))
    s.draw("scan_64px", yaw=-22, pitch=12, scale=4, pad=4, ss=2)

    # 90-degree corner check (wall + floor in same block)
    sc = R.Scene()
    sc.put(machine, (0, 0, -1), "south")
    sc.put(machine, (0, -1, 0), "south")
    sc.put(port_plate("green"), (0, 0, 0), "north")
    sc.put(port_plate("amber"), (0, 0, 0), "down")
    sc.draw("scan_corner", yaw=-35, pitch=25, scale=16, pad=1, ss=2)

    # Large side-wall close-up (pure plate on chest) to verify soft gradient & no seam
    _shot("scan_side_zoom", "green", [], chest, -62, 18, scale=46, ss=2)


if __name__ == "__main__":
    load_scan_textures(0.0)
    cnt, gcnt, depths = validate(port_plate("green"), plain_gland())
    print(f"OK Scan Port Plate: {cnt} plate boxes, {gcnt} gland boxes, max depth by edge: {depths}")
    render_compare_scan()
    render_scan_gif()
    render_checks()
