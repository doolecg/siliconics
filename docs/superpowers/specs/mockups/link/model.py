"""Simplified Entangled Link mockup models (A: turned cube, B: slimmer upright crystal) and 16x16 pixel maps.

Matches the restrained visual language of Siliconics' finished blocks (tower_case, generator, rack,
port_plate, quantum_casing, approved Dish A): calm dark steel, large quiet faces, thin lighter edges,
one thin violet band on the base and one on the top, one 2x1 link lamp on the front of the base
(dark / amber / green), and one glowing violet core held in the open middle.

Every model fits strictly inside 0..16, uses <= 16 boxes, has zero Z-fighting, and looks identical
from all four sides except for the front lamp. Every texture is 16x16 with at most 5 shades and no noise.
"""
from pathlib import Path
import sys

_TOOLS = Path(__file__).resolve().parents[5] / "tools"
if str(_TOOLS) not in sys.path:
    sys.path.insert(0, str(_TOOLS))

from models import Box  # noqa: E402


# ---------------------------------------------------------------------------
# Official Siliconics Palette (docs/STYLE_LANGUAGE.md + quantum_casing_on)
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

# Quantum violet (matches quantum_casing_on, quantum_sensor_front_on, world_loader_front_on)
V1 = _hex("#442670")
V2 = _hex("#7544BA")
V3 = _hex("#B382F2")
V4 = _hex("#E8D6FF")

# Status lamp (dark / amber / green — matches dish_a & STYLE_LANGUAGE)
G0 = _hex("#16331B")
G1 = _hex("#226E2E")
G2 = _hex("#3CC44B")
G3 = _hex("#8CFF86")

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

    # 1. Plain dark steel underside (base bottom) — 4 shades
    t = _Map(N3)
    t.frame(0, 0, 16, 16, N2)
    t.frame(1, 1, 14, 14, N4)
    t.dots(N5, (1, 1), (14, 1), (1, 14), (14, 14))
    out["link_steel"] = t.p

    # 2. Calm dark steel cap face (top of block + inner floor/ceiling of chamber) — 4 shades
    t = _Map(N2)
    t.frame(0, 0, 16, 16, N2)
    t.frame(1, 1, 14, 14, N4)
    t.frame(2, 2, 12, 12, N3)
    t.frame(3, 3, 10, 10, N1)
    out["link_cap"] = t.p

    # 3. Base slab side with ONE thin violet band near its upper edge (clear of lamp at y=1..2) — 5 shades
    t = _Map(N3)
    t.frame(0, 0, 16, 16, N2)
    t.rect(1, 1, 14, 1, N4)
    t.rect(1, 1, 1, 14, N4).rect(14, 1, 1, 14, N4)
    t.rect(2, 3, 12, 2, V2).rect(5, 3, 6, 2, V3)
    out["link_base_side"] = t.p

    # 4. Top slab side with ONE thin violet band near its lower edge (mirrors base) — 5 shades
    t = _Map(N3)
    t.frame(0, 0, 16, 16, N2)
    t.rect(1, 14, 14, 1, N4)
    t.rect(1, 1, 1, 14, N4).rect(14, 1, 1, 14, N4)
    t.rect(2, 11, 12, 2, V2).rect(5, 11, 6, 2, V3)
    out["link_top_side"] = t.p

    # 5. Plain dark steel corner post — 3 shades
    t = _Map(N3)
    t.rect(0, 0, 2, 16, N2).rect(14, 0, 2, 16, N2)
    t.rect(0, 0, 16, 1, N2).rect(0, 15, 16, 1, N2)
    t.rect(2, 1, 1, 14, N4).rect(13, 1, 1, 14, N4)
    out["link_post"] = t.p

    # 6. Plain thin dark steel core holder — 4 shades
    t = _Map(N2)
    t.frame(0, 0, 16, 16, N1)
    t.frame(1, 1, 14, 14, N3)
    t.frame(2, 2, 12, 12, N4)
    t.rect(4, 4, 8, 8, N1)
    out["link_holder"] = t.p

    # 7. Glowing violet core (Model A turned cube; the ONLY glowing surface) — 4 shades
    t = _Map(V3)
    t.frame(0, 0, 16, 16, V1)
    t.frame(1, 1, 14, 14, V2)
    t.rect(4, 4, 8, 8, V4)
    out["link_core"] = t.p

    # 8. Continuous upright violet crystal texture (Model B; UV-sliced vertically for seamless tips) — 4 shades
    t = _Map(V3)
    t.frame(0, 0, 16, 16, V1)
    t.rect(1, 1, 2, 14, V2).rect(13, 1, 2, 14, V2)
    t.rect(1, 1, 14, 1, V2).rect(1, 14, 14, 1, V2)
    t.rect(5, 2, 6, 12, V4)
    out["link_crystal"] = t.p

    # 9-11. Front base link lamp (2x1 box: dark / amber / green) — 4 shades each
    t = _Map(N1)
    t.frame(0, 0, 16, 16, N2)
    t.rect(2, 3, 12, 10, G0)
    t.rect(3, 4, 2, 2, N3)
    out["link_lamp_dark"] = t.p

    t = _Map(A2)
    t.frame(0, 0, 16, 16, N1)
    t.frame(1, 1, 14, 14, A1)
    t.rect(3, 3, 10, 10, A3)
    out["link_lamp_amber"] = t.p

    t = _Map(G2)
    t.frame(0, 0, 16, 16, N1)
    t.frame(1, 1, 14, 14, G1)
    t.rect(3, 3, 10, 10, G3)
    out["link_lamp_green"] = t.p

    return out


# ---------------------------------------------------------------------------
# Shared Helpers & Frame (identical across A and B)
# ---------------------------------------------------------------------------
def _full(name):
    return (name, (0, 0, 16, 16), 0)


def _all_full(name):
    return {"*": _full(name)}


def _lamp_tex(lamp):
    if lamp == "green":
        return _all_full("link_lamp_green")
    if lamp == "amber":
        return _all_full("link_lamp_amber")
    return _all_full("link_lamp_dark")


def _shared_frame(lamp="dark"):
    """Shared chassis (7 boxes): dark steel base, matching top, 4 flush corner posts, 1 front lamp."""
    out = [
        # Dark steel base with one thin violet band on all 4 sides
        Box((1.0, 0.0, 1.0), (15.0, 3.0, 15.0), {
            "up": _full("link_cap"),
            "down": _full("link_steel"),
            "*": _full("link_base_side"),
        }),
        # Matching dark steel top with one thin violet band on all 4 sides
        Box((1.0, 13.0, 1.0), (15.0, 16.0, 15.0), {
            "up": _full("link_cap"),
            "down": _full("link_cap"),
            "*": _full("link_top_side"),
        }),
    ]
    # Four plain dark steel corner posts seated flush with the 1..15 slab corners (like rack())
    for x in (1.0, 13.5):
        for z in (1.0, 13.5):
            out.append(Box((x, 3.0, z), (x + 1.5, 13.0, z + 1.5), _all_full("link_post")))

    # One link lamp on the front of the base, 2x1 pixels at (7, 1)..(9, 2), separate box for state swaps
    out.append(Box((7.0, 1.0, 0.94), (9.0, 2.0, 1.0), _lamp_tex(lamp)))
    return out


# ===========================================================================
# MODEL A — Turned Cube Core (10 boxes total: 7 frame + 2 holders + 1 core)
# ===========================================================================
def link_a(lamp="dark"):
    out = _shared_frame(lamp)
    # One plain thin holder below and above the core
    out += [
        Box((6.0, 3.0, 6.0), (10.0, 3.8, 10.0), _all_full("link_holder")),
        Box((6.0, 12.2, 6.0), (10.0, 13.0, 10.0), _all_full("link_holder")),
        # One glowing violet turned cube held in the middle (the only glowing element)
        Box(
            (5.9, 5.9, 5.9),
            (10.1, 10.1, 10.1),
            _all_full("link_core"),
            glow=("*",),
            turn=("xyz", 45, (8, 8, 8)),
        ),
    ]
    return out


# ===========================================================================
# MODEL B — Slimmer Upright Crystal (12 boxes total: 7 frame + 2 holders + 3 crystal)
# ===========================================================================
def link_b(lamp="dark"):
    out = _shared_frame(lamp)
    t = ("y", 45, (8, 8, 8))
    # One slimmer plain thin holder below and above the crystal
    out += [
        Box((6.5, 3.0, 6.5), (9.5, 3.7, 9.5), _all_full("link_holder")),
        Box((6.5, 12.3, 6.5), (9.5, 13.0, 9.5), _all_full("link_holder")),
        # One glowing violet slimmer upright crystal (continuous UV-mapped shaft + tapered upper & lower tips)
        Box((6.65, 5.6, 6.65), (9.35, 10.4, 9.35), {
            "up": ("link_crystal", (3, 3, 13, 13), 0),
            "down": ("link_crystal", (3, 3, 13, 13), 0),
            "*": ("link_crystal", (0, 3, 16, 13), 0),
        }, glow=("*",), turn=t),
        Box((7.25, 10.4, 7.25), (8.75, 11.7, 8.75), {
            "up": ("link_crystal", (3, 3, 13, 13), 0),
            "*": ("link_crystal", (0, 0, 16, 4), 0),
        }, glow=("*",), turn=t),
        Box((7.25, 4.3, 7.25), (8.75, 5.6, 8.75), {
            "down": ("link_crystal", (3, 3, 13, 13), 0),
            "*": ("link_crystal", (0, 12, 16, 16), 0),
        }, glow=("*",), turn=t),
    ]
    return out


MODELS = {
    "A": link_a,
    "B": link_b,
}


if __name__ == "__main__":
    for letter, fn in MODELS.items():
        boxes = fn("dark")
        glowing = sum(1 for bx in boxes if bx.glow)
        print(f"Entangled Link {letter}: {len(boxes)} boxes total ({glowing} glowing core box(es))")
