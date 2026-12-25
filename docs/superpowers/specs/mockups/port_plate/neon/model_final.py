"""Final Port Plate model (Design C finish: frosted glass front, pixel-dissolve sides to black back).

Reads all textures directly from final/*.png (64x64 opaque, 4 texels per 1/16th block everywhere)
and defines the exact box list with per-face texture/UV specs matching ModelBox.java & render.py.

Counts:
  - Plate: 12 axis-aligned boxes (limit: 14)
  - Plain gland: 3 axis-aligned boxes (limit: 3)
"""
import math
import sys
import types
from pathlib import Path

HERE = Path(__file__).resolve().parent
FINAL_TEX = HERE / "final"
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


def load_final_textures():
    """Load all opaque 64x64 game textures from final/*.png into render._tex."""
    for p in sorted(FINAL_TEX.glob("*.png")):
        im = Image.open(p).convert("RGBA")
        assert im.size == (64, 64), f"{p.name}: expected 64x64, got {im.size}"
        arr = np.asarray(im, dtype=float)
        assert (arr[..., 3] == 255).all(), f"{p.name}: must be fully opaque"
        R._tex[p.stem] = arr


def _dissolve_box(x0, y0, z0, x1, y1, z1, front_tex, back_tex="port_plate_back"):
    """Build a box whose four side walls sample the continuous pixel-dissolve strips of
    port_plate_side.png at exact 1:1 world-to-UV scale (4 square texels per 1/16th).

    Each wall uses its own strip offset (up: v=0..3, west: v=4..7, down: v=8..11, east: v=12..15)
    so corners never visibly mirror, and z0..z1 maps directly into v_strip + z0..z1 so the
    dissolve flows continuously across the base (z=0..1) and raised glass ring (z=1..3).
    """
    u_x0, u_x1 = x0, x1
    u_y0, u_y1 = 16.0 - y1, 16.0 - y0
    tex = {
        "north": back_tex,
        "south": front_tex,
        # up:   g runs z0 -> z1, f runs x0 -> x1
        "up":    ("port_plate_side", (u_x0, 0.0 + z0, u_x1, 0.0 + z1), 0),
        # west: rot=90 swaps f,g -> g_new runs z1 -> z0, f_new runs 16-y1 -> 16-y0
        "west":  ("port_plate_side", (u_y0, 4.0 + z1, u_y1, 4.0 + z0), 90),
        # down: g runs z1 -> z0, f runs x0 -> x1
        "down":  ("port_plate_side", (u_x0, 8.0 + z1, u_x1, 8.0 + z0), 0),
        # east: rot=90 swaps f,g -> g_new runs z0 -> z1, f_new runs 16-y1 -> 16-y0
        "east":  ("port_plate_side", (u_y0, 12.0 + z0, u_y1, 12.0 + z1), 90),
    }
    return B((x0, y0, z0), (x1, y1, z1), tex)


def _socket_side_box(x0, y0, z0, x1, y1, z1, front_tex, back_tex="port_plate_back"):
    """Box whose four side walls sample the subtle dark socket dissolve band (UV v = 15..16)
    at exact 1:1 texel scale along the tangential axis."""
    u_x0, u_x1 = x0, x1
    u_y0, u_y1 = 16.0 - y1, 16.0 - y0
    v0, v1 = 15.0, 16.0
    tex = {
        "north": back_tex,
        "south": front_tex,
        "up":    ("port_plate_side", (u_x0, v0, u_x1, v1), 0),
        "west":  ("port_plate_side", (u_y0, v1, u_y1, v0), 90),
        "down":  ("port_plate_side", (u_x0, v1, u_x1, v0), 0),
        "east":  ("port_plate_side", (u_y0, v0, u_y1, v1), 90),
    }
    return B((x0, y0, z0), (x1, y1, z1), tex)


def _ring(m, n, z0, z1, make_box):
    a, b = 16.0 - m, 16.0 - n
    return [
        make_box(m, b, z0, a, a, z1),
        make_box(m, m, z0, a, n, z1),
        make_box(m, n, z0, n, b, z1),
        make_box(b, n, z0, a, b, z1),
    ]


# ---------------------------------------------------------------------------
# FINAL PORT PLATE — 12 boxes
# ---------------------------------------------------------------------------
def port_plate(state="green"):
    """Return the 12 axis-aligned boxes of the final port plate (state: green, amber, red)."""
    # 1. Rear chest anchor: matte black, bridges 1px chest gap (2..14, z = -1..0) [1]
    rear = B((2.0, 2.0, -1.0), (14.0, 14.0, 0.0), "port_plate_back")

    # 2. Wide black base plate against the block (1..15, z = 0..1.0) [1]
    #    Side walls sample rows 0..3 (UV 0..1) of the continuous dissolve; front samples port_plate r=4..8.
    base = _dissolve_box(1.0, 1.0, 0.0, 15.0, 15.0, 1.0, "port_plate")

    # 3. Unbroken fullbright status light band all round (2.25..3.0, z = 1.0..1.50) [4]
    light_tex = f"port_plate_light_{state}"
    light_band = _ring(
        2.25, 3.0, 1.0, 1.50,
        lambda x0, y0, z0, x1, y1, z1: B((x0, y0, z0), (x1, y1, z1), light_tex, glow=("*",)),
    )

    # 4. Raised frosted-glass ring (3.0..5.0, z = 1.0..3.0) [4]
    #    Front samples frosted-glass pixels (12..19) of port_plate; sides continue the exact
    #    dissolve strip from z=1.0..3.0 (6 exposed rows above the light band!).
    glass_ring = _ring(
        3.0, 5.0, 1.0, 3.0,
        lambda x0, y0, z0, x1, y1, z1: _dissolve_box(x0, y0, z0, x1, y1, z1, "port_plate"),
    )

    # 5. Recessed dark well floor (5.0..11.0, z = 1.0..1.2) [1]
    well = B((5.0, 5.0, 1.0), (11.0, 11.0, 1.2), "port_plate_back")

    # 6. Centred dark socket box (5.5..10.5, z = 1.2..1.95) [1]
    #    Auto-UV on port_plate_socket matches exact 4-texels/sixteenth scale; sides have subtle dark dissolve.
    socket_box = _socket_side_box(5.5, 5.5, 1.2, 10.5, 10.5, 1.95, "port_plate_socket")

    return [rear, base, well, socket_box] + light_band + glass_ring


# ---------------------------------------------------------------------------
# PLAIN 3-BOX ROUND CABLE GLAND (z = 1.95..3.0, max 6.2..9.8)
# ---------------------------------------------------------------------------
def plain_gland():
    """Return the 3 plain axis-aligned boxes of the centred cable gland."""
    body_front = ("port_plate_socket", (5.5, 5.5, 6.25, 6.25), 0)
    collar_front = "port_plate_back"
    return [
        _socket_side_box(6.2, 6.8, 1.95, 9.8, 9.2, 2.65, body_front),
        _socket_side_box(6.8, 6.2, 1.97, 9.2, 9.8, 2.63, body_front),
        _socket_side_box(6.7, 6.7, 2.65, 9.3, 9.3, 3.0, collar_front),
    ]


# ---------------------------------------------------------------------------
# Smooth 32-Step Tangent-Aligned S-Curved Cables
# ---------------------------------------------------------------------------
def _curve_point(cx, cy, t, z0=2.85, z1=11.0):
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


def add_curved_cables(scene, places, pos=(0, 0, 0), d="north", z_end=13.5,
                      kinds=("cat6a", "yellow", "red", "green", "power", "purple", "white", "cat5e", "fibre")):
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
        assert z0 >= -1.0 - eps and z1 <= 3.0 + eps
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
        assert bx.a[0] >= 6.2 - eps and bx.b[0] <= 9.8 + eps
        assert bx.a[1] >= 6.2 - eps and bx.b[1] <= 9.8 + eps
        assert bx.a[2] >= 1.2 - eps and bx.b[2] <= 3.0 + eps

    return len(boxes), len(gland_boxes), dict(sorted(depth_by_edge.items()))


# ---------------------------------------------------------------------------
# Rendering: compare_final.png + diagnostic 64 px/block & corner checks
# ---------------------------------------------------------------------------
ONE_CABLE = [(8, 8)]
THREE_CABLES = [(5, 5), (11, 11), (5, 11)]


def _shot(name, state, cables, body, yaw, pitch, scale=24, ss=2):
    s = R.Scene().put(body, (0, 0, -1), "south")
    s.put(port_plate(state), (0, 0, 0))
    add_curved_cables(s, cables)
    s.draw(name, yaw=yaw, pitch=pitch, scale=scale, pad=0.5, ss=ss)
    return Image.open(TMP / f"{name}.png")


def render_compare_final():
    """One large row (chest empty, furnace 1 cable, machine 3 cables, front amber)
    + one very large angled close-up below showing a side wall large enough to judge the dissolve."""
    font_lbl = ImageFont.truetype("arial.ttf", 22)

    chest = M.chest()
    furnace = M.cube("furnace_side", "furnace_side", "furnace_top")
    machine = M.cube("machine_side", "machine_side", "machine_top")

    row_specs = [
        ("f_chest",   "green", [],           chest,   -34, 20, "Chest, empty"),
        ("f_furnace", "green", ONE_CABLE,    furnace, -34, 20, "Furnace, 1 cable"),
        ("f_machine", "green", THREE_CABLES, machine,  38, 22, "Machine, 3 cables"),
        ("f_amber",   "amber", [],           machine,   0,  0, "Front, amber"),
    ]
    top_imgs = []
    for tag, st, cab, body, yaw, pitch, lbl in row_specs:
        top_imgs.append((lbl, _shot(tag, st, cab, body, yaw, pitch, scale=24, ss=2)))

    # Very large angled close-up showing one side wall large enough to judge the pixel dissolve clearly
    s_close = R.Scene()
    s_close.put(
        [B((0, 0, -3), (16, 16, 0), {"north": "machine_side", "south": "machine_side", "up": "machine_top", "down": "machine_top", "*": "machine_side"})],
        (0, 0, 0),
    )
    s_close.put(port_plate("green"), (0, 0, 0))
    # Steep yaw (-54 deg) makes the left side wall huge while still clearly showing the frosted front & socket
    s_close.draw("f_closeup", yaw=-54, pitch=20, scale=58, pad=0.6, ss=2)
    closeup = Image.open(TMP / "f_closeup.png")

    pad_x, pad_y = 32, 34
    lbl_h = 38
    top_w = sum(im.width for _, im in top_imgs) + pad_x * (len(top_imgs) + 1)
    top_h = max(im.height for _, im in top_imgs)

    total_w = max(top_w, closeup.width + pad_x * 2)
    total_h = pad_y + top_h + lbl_h + pad_y + closeup.height + lbl_h + pad_y

    canvas = Image.new("RGB", (total_w, total_h), (34, 37, 43))
    d = ImageDraw.Draw(canvas)

    x = (total_w - top_w) // 2 + pad_x
    for lbl, im in top_imgs:
        py = pad_y + (top_h - im.height) // 2
        canvas.paste(im, (x, py), im)
        tw = d.textlength(lbl, font=font_lbl)
        d.text((x + (im.width - tw) / 2, pad_y + top_h + 10), lbl, (195, 201, 210), font_lbl)
        x += im.width + pad_x

    cy = pad_y + top_h + lbl_h + pad_y
    cx = (total_w - closeup.width) // 2
    canvas.paste(closeup, (cx, cy), closeup)
    lbl_c = "Close-up — frosted glass front and side pixel dissolve to black back"
    tw = d.textlength(lbl_c, font=font_lbl)
    d.text(((total_w - tw) / 2, cy + closeup.height + 10), lbl_c, (195, 201, 210), font_lbl)

    canvas.save(HERE / "compare_final.png")
    print("Saved compare_final.png:", canvas.size)


def render_checks():
    """64 px/block wall check (green, amber, red) + 90-degree corner check + upscaled texture sheet."""
    machine = M.cube("machine_side", "machine_side", "machine_top")
    furnace = M.cube("furnace_side", "furnace_side", "furnace_top")
    chest = M.chest()
    floor = [B((0, 12, 0), (16, 16, 16), "smooth_stone")]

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
        s.put(port_plate(state), (bx, by, 0))
        add_curved_cables(s, cables, pos=(bx, by, 0), z_end=10.5)
    for fx in range(-1, 5):
        for fz in (-1, 0):
            s.put(floor, (fx, -1, fz))
    s.draw("final_64px", yaw=-18, pitch=10, scale=4, pad=4, ss=2)

    sc = R.Scene()
    sc.put(machine, (0, 0, -1), "south")
    sc.put(machine, (0, -1, 0), "south")
    sc.put(port_plate("green"), (0, 0, 0), "north")
    sc.put(port_plate("red"), (0, 0, 0), "down")
    sc.draw("final_corner", yaw=-35, pitch=25, scale=16, pad=1, ss=2)

    names = ["port_plate", "port_plate_side", "port_plate_back", "port_plate_socket",
             "port_plate_light_green", "port_plate_light_amber", "port_plate_light_red"]
    sheet = Image.new("RGB", (len(names) * 144 + 16, 180), (34, 37, 43))
    d = ImageDraw.Draw(sheet)
    f = ImageFont.truetype("arial.ttf", 12)
    for i, nm in enumerate(names):
        im = Image.open(FINAL_TEX / f"{nm}.png").resize((128, 128), Image.NEAREST)
        sheet.paste(im, (16 + i * 144, 16))
        d.text((16 + i * 144, 152), nm.replace("port_plate_", ""), (205, 210, 218), f)
    sheet.save(TMP / "final_tex_preview.png")


if __name__ == "__main__":
    load_final_textures()
    cnt, gcnt, depths = validate(port_plate("green"), plain_gland())
    print(f"OK Final Port Plate: {cnt} plate boxes, {gcnt} gland boxes, max depth by edge: {depths}")
    render_compare_final()
    render_checks()
