"""Simplified Dish Antenna mockup models (A: eight-sided, B: flatter round) and 16x16 pixel maps.

Matches the restrained visual language of Siliconics' finished blocks (machine_side, port_plate,
case_front, battery_bank_side, generator, rack): plain dark steel with calm faces, a thin lighter
edge, orange in only two places (feed tip and one thin post band), and one small green link lamp.

Every model is <= 24 boxes total, two blocks high, with the upper head rotating cleanly about
(8, 8, 8) in 16 directions. Every texture is 16x16 with at most 5 shades and zero noise.
"""
from pathlib import Path
import sys

_TOOLS = Path(__file__).resolve().parents[5] / "tools"
if str(_TOOLS) not in sys.path:
    sys.path.insert(0, str(_TOOLS))

from models import Box  # noqa: E402


# ---------------------------------------------------------------------------
# Official Siliconics Style Language Palette (docs/STYLE_LANGUAGE.md)
# ---------------------------------------------------------------------------
def _hex(h):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16))


# Netherite dark steel
N1 = _hex("#232226")
N2 = _hex("#2F2D33")
N3 = _hex("#3D3B42")
N4 = _hex("#4D4A53")
N5 = _hex("#5F5C66")

# Hopper iron (smooth dish face)
H2 = _hex("#393E45")
H3 = _hex("#4D535C")
H4 = _hex("#656C77")
H5 = _hex("#7E8692")

# Warm Nodeworks orange (feed tip + one thin band on post)
O1 = _hex("#A84E16")
O2 = _hex("#DA7420")
O3 = _hex("#F29E38")

# EnderIO green status lamp
G0 = _hex("#16331B")
G1 = _hex("#226E2E")
G2 = _hex("#3CC44B")
G3 = _hex("#8CFF86")

# Amber waiting lamp
A1 = _hex("#9E5B14")
A2 = _hex("#E89220")
A3 = _hex("#FFD46B")


# ---------------------------------------------------------------------------
# Minimal 16x16 pixel-map builder (<= 5 shades per texture, zero noise)
# ---------------------------------------------------------------------------
class _Map:
    def __init__(self, fill):
        self.p = [[fill for _ in range(16)] for _ in range(16)]

    def rect(self, x, y, w, h, c):
        for j in range(y, y + h):
            for i in range(x, x + w):
                if 0 <= j < 16 and 0 <= i < 16:
                    self.p[j][i] = c
        return self

    def dot(self, x, y, c):
        if 0 <= y < 16 and 0 <= x < 16:
            self.p[y][x] = c
        return self

    def dots(self, c, *pts):
        for x, y in pts:
            self.dot(x, y, c)
        return self

    def frame(self, x, y, w, h, c):
        return (
            self.rect(x, y, w, 1, c)
            .rect(x, y + h - 1, w, 1, c)
            .rect(x, y, 1, h, c)
            .rect(x + w - 1, y, 1, h, c)
        )


def textures():
    """Return all 16x16 RGB pixel maps (each strictly <= 5 shades, calm & unshaded)."""
    out = {}

    # 1. Plain dark steel with thin lighter edge (base plate, top caps) — 4 shades
    t = _Map(N3)
    t.frame(0, 0, 16, 16, N2)
    t.frame(1, 1, 14, 14, N4)
    t.dots(N5, (1, 1), (14, 1), (1, 14), (14, 14))
    out["dish_steel"] = t.p

    # 2. Calm matte dark steel (dish back, short bracket, rear hub, feed arm) — 4 shades
    t = _Map(N2)
    t.frame(0, 0, 16, 16, N1)
    t.frame(1, 1, 14, 14, N3)
    t.dots(N4, (1, 1), (14, 1), (1, 14), (14, 14))
    out["dish_back"] = t.p

    # 3. Plain square post (vertical dark steel with thin lighter inner edge) — 3 shades
    t = _Map(N3)
    t.rect(0, 0, 2, 16, N2).rect(14, 0, 2, 16, N2)
    t.rect(0, 0, 16, 1, N2).rect(0, 15, 16, 1, N2)
    t.rect(2, 1, 1, 14, N4).rect(13, 1, 1, 14, N4)
    out["dish_post"] = t.p

    # 4. Plain neck collar with ONE thin warm orange band (Orange place #1) — 5 shades
    t = _Map(N3)
    t.frame(0, 0, 16, 16, N2)
    t.rect(1, 1, 14, 2, N4).rect(1, 13, 14, 2, N4)
    t.rect(2, 7, 12, 2, O2).rect(5, 7, 6, 2, O3)
    out["dish_collar"] = t.p

    # 5. Thin dark steel dish rim — 3 shades
    t = _Map(N3)
    t.frame(0, 0, 16, 16, N2)
    t.frame(1, 1, 14, 14, N4)
    out["dish_rim"] = t.p

    # 6. Smooth eight-sided dish face (calm concentric Hopper iron, no panels or rivets) — 5 shades
    t = _Map(H4)
    for y in range(16):
        for x in range(16):
            dx, dy = abs(x - 7.5), abs(y - 7.5)
            d_oct = max(dx, dy, (dx + dy) * 0.72)
            if d_oct <= 1.6:
                c = N2
            elif d_oct <= 3.6:
                c = H2
            elif d_oct <= 5.8:
                c = H3
            elif d_oct <= 7.2:
                c = H4
            else:
                c = H5
            t.p[y][x] = c
    out["dish_face_oct"] = t.p

    # 7. Smooth round dish face (calm circular Hopper iron, no panels or rivets) — 5 shades
    t = _Map(H4)
    for y in range(16):
        for x in range(16):
            r = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            if r <= 1.8:
                c = N2
            elif r <= 3.9:
                c = H2
            elif r <= 6.2:
                c = H3
            elif r <= 7.6:
                c = H4
            else:
                c = H5
            t.p[y][x] = c
    out["dish_face_round"] = t.p

    # 8. Small orange feed tip (Orange place #2) — 5 shades
    t = _Map(O2)
    t.frame(0, 0, 16, 16, N2)
    t.frame(1, 1, 14, 14, O1)
    t.rect(3, 3, 10, 10, O2)
    t.rect(5, 5, 6, 6, O3)
    t.dots(N3, (1, 1), (14, 1), (1, 14), (14, 14))
    out["dish_tip"] = t.p

    # 9-11. Small status lamp (off / amber / green) — 4 shades each
    t = _Map(G0)
    t.frame(0, 0, 16, 16, N1).frame(1, 1, 14, 14, N3)
    t.rect(3, 3, 2, 2, N4)
    out["dish_lamp_off"] = t.p

    t = _Map(A2)
    t.frame(0, 0, 16, 16, N1).frame(1, 1, 14, 14, A1)
    t.rect(4, 4, 8, 8, A3)
    out["dish_lamp_amber"] = t.p

    t = _Map(G2)
    t.frame(0, 0, 16, 16, N1).frame(1, 1, 14, 14, G1)
    t.rect(4, 4, 8, 8, G3)
    out["dish_lamp_green"] = t.p

    return out


# ---------------------------------------------------------------------------
# Shared Helpers & Parts (identical across A and B)
# ---------------------------------------------------------------------------
def _full(name):
    return (name, (0, 0, 16, 16), 0)


def _all_full(name):
    return {"*": _full(name)}


def _lamp_spec(lamp):
    if lamp == "green":
        return _all_full("dish_lamp_green"), ("*",)
    if lamp == "amber":
        return _all_full("dish_lamp_amber"), ("*",)
    return _all_full("dish_lamp_off"), ()


def _face_uv(x0, y0, x1, y1, cy, radius):
    """Map a dish face slab continuously into [0..16] UV space so crossed slabs read as one smooth face."""
    lo_x, hi_x = 8.0 - radius, 8.0 + radius
    lo_y, hi_y = cy - radius, cy + radius
    # North face u runs east->west (16-x), v runs top->bottom (16-y)
    u0 = max(0.0, min(16.0, (hi_x - x1) / (2.0 * radius) * 16.0))
    u1 = max(0.0, min(16.0, (hi_x - x0) / (2.0 * radius) * 16.0))
    v0 = max(0.0, min(16.0, (hi_y - y1) / (2.0 * radius) * 16.0))
    v1 = max(0.0, min(16.0, (hi_y - y0) / (2.0 * radius) * 16.0))
    return (round(u0, 3), round(v0, 3), round(u1, 3), round(v1, 3))


def _dish_slab(x0, y0, z0, x1, y1, z1, face_tex, cy, radius, turn):
    uv = _face_uv(x0, y0, x1, y1, cy, radius)
    return Box(
        (x0, y0, z0),
        (x1, y1, z1),
        {"north": (face_tex, uv, 0), "south": _full("dish_back"), "*": _full("dish_rim")},
        turn=turn,
    )


def _shared_base(lamp="off"):
    """Lower half (4 boxes): square base plate, square post, plain orange-banded collar, 1 small link lamp."""
    l_tex, l_glow = _lamp_spec(lamp)
    return [
        Box((3.0, 0.0, 3.0), (13.0, 2.0, 13.0), _all_full("dish_steel")),
        Box((6.2, 2.0, 6.2), (9.8, 13.8, 9.8), _all_full("dish_post")),
        Box((5.4, 13.8, 5.4), (10.6, 16.0, 10.6), {
            "up": _full("dish_steel"), "down": _full("dish_steel"), "*": _full("dish_collar"),
        }),
        # One small link lamp seated cleanly on front & back of the post just beneath the collar
        Box((7.1, 12.1, 6.05), (8.9, 13.2, 9.95), l_tex, glow=l_glow),
    ]


def _shared_head_mount(cy, z_face, z_back, z_tip, turn):
    """Upper support & feed (4 boxes): one short bracket, one rear hub, straight arm + orange tip."""
    return [
        # Short dark steel bracket seated cleanly on lower collar, rising into rear hub
        Box((6.2, 0.0, 6.6), (9.8, 8.6, 10.2), _all_full("dish_back")),
        # One plain dark steel box on the back where the bracket joins the dish
        Box((6.0, cy - 2.2, z_back), (10.0, cy + 2.2, z_back + 1.8), _all_full("dish_back"), turn=turn),
        # One straight feed arm from bowl center forward to the orange tip
        Box((7.4, cy - 0.6, z_tip + 1.4), (8.6, cy + 0.6, z_face + 0.2), _all_full("dish_back"), turn=turn),
        # Small warm orange feed tip (Orange place #2)
        Box((7.0, cy - 1.0, z_tip), (9.0, cy + 1.0, z_tip + 1.4), {
            "south": _full("dish_back"), "*": _full("dish_tip"),
        }, turn=turn),
    ]


# ===========================================================================
# MODEL A — Eight-Sided Dish (19 boxes total: 4 lower + 15 upper)
# ===========================================================================
def dish_a_base(lamp="off"):
    return _shared_base(lamp)


def dish_a_head(lamp="off"):
    cy = 10.2
    t = ("x", 18, (8, 8, 8))
    r_uv = 9.4
    out = _shared_head_mount(cy=cy, z_face=5.2, z_back=7.4, z_tip=-1.2, turn=t)

    # Smooth eight-sided face (3 crossed slabs forming one continuous face + clean tapered back)
    out += [
        _dish_slab(8 - 8.6, cy - 5.32, 5.2, 8 + 8.6, cy + 5.32, 6.5, "dish_face_oct", cy, r_uv, t),
        _dish_slab(8 - 5.32, cy - 8.6, 5.24, 8 + 5.32, cy + 8.6, 6.46, "dish_face_oct", cy, r_uv, t),
        _dish_slab(8 - 6.9, cy - 6.9, 5.28, 8 + 6.9, cy + 6.9, 7.4, "dish_face_oct", cy, r_uv, t),
    ]

    # One thin eight-sided rim (8 slim bars protruding 2.0px forward to form a crisp hollow bowl)
    rim = _all_full("dish_rim")
    z0, z1 = 3.2, 5.3
    out += [
        # Top & Bottom
        Box((8 - 5.4, cy + 8.1, z0), (8 + 5.4, cy + 9.6, z1), rim, turn=t),
        Box((8 - 5.4, cy - 9.6, z0), (8 + 5.4, cy - 8.1, z1), rim, turn=t),
        # Left & Right (inset 0.04 in Z)
        Box((8 - 9.6, cy - 5.4, z0 + 0.04), (8 - 8.1, cy + 5.4, z1 - 0.04), rim, turn=t),
        Box((8 + 8.1, cy - 5.4, z0 + 0.04), (8 + 9.6, cy + 5.4, z1 - 0.04), rim, turn=t),
        # 4 diagonal octagon corners (clean tight bevels, inset 0.08 in Z)
        Box((8 - 7.95, cy + 5.35, z0 + 0.08), (8 - 5.35, cy + 7.95, z1 - 0.08), rim, turn=t),
        Box((8 + 5.35, cy + 5.35, z0 + 0.08), (8 + 7.95, cy + 7.95, z1 - 0.08), rim, turn=t),
        Box((8 - 7.95, cy - 7.95, z0 + 0.08), (8 - 5.35, cy - 5.35, z1 - 0.08), rim, turn=t),
        Box((8 + 5.35, cy - 7.95, z0 + 0.08), (8 + 7.95, cy - 5.35, z1 - 0.08), rim, turn=t),
    ]
    return out


def dish_a(lamp="off"):
    return dish_a_base(lamp), dish_a_head(lamp)


# ===========================================================================
# MODEL B — Flatter Round Dish (23 boxes total: 4 lower + 19 upper)
# ===========================================================================
def dish_b_base(lamp="off"):
    return _shared_base(lamp)


def dish_b_head(lamp="off"):
    cy = 10.2
    t = ("x", 18, (8, 8, 8))
    r_uv = 10.2
    out = _shared_head_mount(cy=cy, z_face=5.5, z_back=7.3, z_tip=-0.8, turn=t)

    # Smooth flatter round face (3 crossed slabs forming one continuous round surface)
    out += [
        _dish_slab(8 - 9.4, cy - 5.32, 5.5, 8 + 9.4, cy + 5.32, 6.5, "dish_face_round", cy, r_uv, t),
        _dish_slab(8 - 5.32, cy - 9.4, 5.54, 8 + 5.32, cy + 9.4, 6.46, "dish_face_round", cy, r_uv, t),
        _dish_slab(8 - 7.55, cy - 7.55, 5.58, 8 + 7.55, cy + 7.55, 7.3, "dish_face_round", cy, r_uv, t),
    ]

    # One thin 12-segment round rim (flatter 1.1px lip protruding cleanly around the smooth face)
    rim = _all_full("dish_rim")
    z0, z1 = 4.4, 5.6
    out += [
        # Top & Bottom cardinals
        Box((8 - 4.3, cy + 9.2, z0), (8 + 4.3, cy + 10.5, z1), rim, turn=t),
        Box((8 - 4.3, cy - 10.5, z0), (8 + 4.3, cy - 9.2, z1), rim, turn=t),
        # Left & Right cardinals (inset 0.04 in Z)
        Box((8 - 10.5, cy - 4.3, z0 + 0.04), (8 - 9.2, cy + 4.3, z1 - 0.04), rim, turn=t),
        Box((8 + 9.2, cy - 4.3, z0 + 0.04), (8 + 10.5, cy + 4.3, z1 - 0.04), rim, turn=t),
        # 4 upper/lower arc steps (inset 0.08 in Z)
        Box((8 - 7.5, cy + 7.5, z0 + 0.08), (8 - 4.1, cy + 9.3, z1 - 0.08), rim, turn=t),
        Box((8 + 4.1, cy + 7.5, z0 + 0.08), (8 + 7.5, cy + 9.3, z1 - 0.08), rim, turn=t),
        Box((8 - 7.5, cy - 9.3, z0 + 0.08), (8 - 4.1, cy - 7.5, z1 - 0.08), rim, turn=t),
        Box((8 + 4.1, cy - 9.3, z0 + 0.08), (8 + 7.5, cy - 7.5, z1 - 0.08), rim, turn=t),
        # 4 side arc steps (inset 0.12 in Z)
        Box((8 - 9.3, cy + 4.1, z0 + 0.12), (8 - 7.3, cy + 7.7, z1 - 0.12), rim, turn=t),
        Box((8 + 7.3, cy + 4.1, z0 + 0.12), (8 + 9.3, cy + 7.7, z1 - 0.12), rim, turn=t),
        Box((8 - 9.3, cy - 7.7, z0 + 0.12), (8 - 7.3, cy - 4.1, z1 - 0.12), rim, turn=t),
        Box((8 + 7.3, cy - 7.7, z0 + 0.12), (8 + 9.3, cy - 4.1, z1 - 0.12), rim, turn=t),
    ]
    return out


def dish_b(lamp="off"):
    return dish_b_base(lamp), dish_b_head(lamp)


MODELS = {
    "A": (dish_a_base, dish_a_head),
    "B": (dish_b_base, dish_b_head),
}


if __name__ == "__main__":
    for letter, (bfn, hfn) in MODELS.items():
        nb, nh = len(bfn("off")), len(hfn("off"))
        print(f"Dish {letter}: {nb} base + {nh} head = {nb + nh} boxes")
