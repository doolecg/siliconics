"""Mock-ups of a heavier port plate: today's, then three ways to give it weight, light and a wide foot against the block.

Every step obeys one rule: no part of the plate is deeper than its distance from the edge of the block, so that two plates in
one cable block, on a wall and on the floor, never cut into each other.
"""
import sys, types
from pathlib import Path
HERE = Path(__file__).resolve().parent; ROOT = HERE.parents[4]
sys.path.insert(0, str(ROOT / "tools")); sys.modules["glow"] = types.SimpleNamespace(LIT={}, LIGHT={})
import numpy as np
from PIL import Image, ImageDraw, ImageFont
import render as R, models as M
R.OUT = ROOT / "build/art/plates"; R.OUT.mkdir(parents=True, exist_ok=True)
B = M.Box
H = lambda h: tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))
N0, N1, N2, N3, N4, N5, N6 = map(H, "#171619 #232226 #2F2D33 #3D3B42 #4D4A53 #5F5C66 #73707B".split())
O1, O2, O3 = map(H, "#A84E16 #DA7420 #F29E38".split())
LIGHTS = {"green": tuple(map(H, "#226E2E #3CC44B #8CFF86".split())), "amber": tuple(map(H, "#9E5B14 #E89220 #FFD46B".split())), "red": tuple(map(H, "#6E1F1C #E0605A #FFA8A0".split()))}
r = lambda x, y: min(x, 15 - x, y, 15 - y)
def tile(name, f):
    a = np.zeros((16, 16, 4)); a[..., 3] = 255
    for y in range(16):
        for x in range(16): a[y, x, :3] = f(x, y)
    R._tex[name] = a
mark = lambda x, y, at: O3 if r(x, y) == at and (x in (7, 8) or y in (7, 8)) else None     # a short orange pointer in the middle of each side
tile("flange", lambda x, y: N4 if r(x, y) <= 1 else N1)
tile("lug", lambda x, y: N6 if {x, y} <= {2, 13} else N5 if r(x, y) <= 1 else N4)
tile("collar", lambda x, y: mark(x, y, 3) or (N4 if r(x, y) <= 3 else N1))
tile("well", lambda x, y: N1 if r(x, y) < 4 else N2 if r(x, y) == 4 else N1)
tile("armour", lambda x, y: N5 if r(x, y) == 1 else N3 if (x in (4, 11)) != (y in (4, 11)) and r(x, y) < 4 else N4)
tile("armour_top", lambda x, y: O2 if {x, y} <= {2, 13} else N4 if r(x, y) == 2 else N3)
tile("n1", lambda x, y: N1); tile("n2", lambda x, y: N2); tile("n3", lambda x, y: N3); tile("h3", lambda x, y: H("#4D535C"))
for c, (lo, on, hi) in LIGHTS.items():
    # Three cells to a side, as on the scanner, brightest in the middle.
    def cells(x, y, on=on, hi=hi):
        v = x if y in (2, 13) else y
        return N1 if v in (6, 9) else hi if v in (7, 8) else on
    tile(f"cells_{c}", cells)
    tile(f"band_{c}", lambda x, y, on=on, hi=hi: on if r(x, y) <= 2 else hi)
    tile(f"line_{c}", lambda x, y, on=on: on); tile(f"bar_{c}", lambda x, y, on=on, hi=hi: hi if r(x, y) == 2 and (x in (7, 8) or y in (7, 8)) else on)

def ring(m, n, z0, z1, tex, glow=()):
    """Four bars between two distances from the edge."""
    a, b = 16 - m, 16 - n
    return [B((m, b, z0), (a, a, z1), tex, glow=glow), B((m, m, z0), (a, n, z1), tex, glow=glow), B((m, n, z0), (n, b, z1), tex, glow=glow), B((b, n, z0), (a, b, z1), tex, glow=glow)]
slab = lambda m, z0, z1, tex, glow=(): B((m, m, z0), (16 - m, 16 - m, z1), tex, glow=glow)
GRIP = lambda c: [slab(2, -1, 0, f"line_{c}", ("*",))]     # reaches back to a chest, whose walls stand a pixel in from the edge
def today(c): return [slab(2, 0, 1.2, "port_plate")] + ring(2, 3, 1.2, 1.7, "port_plate") + [B((7, 13, 1.7), (9, 14, 1.72), {"south": (f"led_{c}", (0, 0, 16, 16), 0)}, glow=("*",))]
def corners(m, n, z0, z1, tex):
    a, b = 16 - m, 16 - n
    return [B((x0, y0, z0), (x1, y1, z1), tex) for x0, x1 in ((m, n), (b, a)) for y0, y1 in ((m, n), (b, a))]
def scanner(c):
    """A flange with a bolted lug on each corner, a ring of lit cells sunk into it, and a raised collar that the plugs go into."""
    return GRIP(c) + [slab(2, 0, .3, "n1"), slab(3.5, 0, 1.2, "well")] + ring(1, 2, 0, .7, "flange") + corners(1, 3.6, 0, 1, "lug") + ring(2, 3, 0, .5, f"cells_{c}", ("south",)) \
        + [B((4, 12, 0), (12, 13, 2.2), "collar"), B((4, 3, 0), (12, 4, 2.2), "collar"), B((3, 4, 0), (4, 12, 2.2), "collar"), B((12, 4, 0), (13, 12, 2.2), "collar")]
def lamp(c):
    """A solid frame of light on a backplate, capped with steel on its corners, round the collar for the plugs."""
    return GRIP(c) + [slab(1, 0, .8, "flange"), slab(3.6, .8, 1.2, "well")] + ring(2, 3.2, .8, 1.7, f"band_{c}", ("*",)) + corners(1.8, 4, .8, 1.8, "lug") + ring(3.2, 3.9, .8, 2.1, "collar")
def armour(c):
    """Four armour plates on the corners, with a bar of light in the gap at the middle of each side."""
    out = GRIP(c) + [slab(1.2, 0, .3, "n1"), slab(4, .3, 1.2, "well")]
    for x0, x1, x2 in ((1, 3.8, 6), (15, 12.2, 10)):
        for y0, y1, y2 in ((1, 3.8, 6), (15, 12.2, 10)):
            bar = lambda xa, xb, ya, yb, z0, z1, t: B((min(xa, xb), min(ya, yb), z0), (max(xa, xb), max(ya, yb), z1), t)
            q = lambda v, d: v + d if v < 8 else v - d
            out += [bar(x0, x2, y0, y1, 0, 1, "armour"), bar(x0, x1, y1, y2, 0, 1, "armour"),
                    bar(q(x0, 1), q(x2, -.6), q(y0, 1), y1, 1, 2, "armour_top"), bar(q(x0, 1), x1, y1, q(y2, -.6), 1, 2, "armour_top")]
    t = f"bar_{c}"; g = ("*",)
    return out + [B((6.8, 12, .3), (9.2, 15, .9), t, glow=g), B((6.8, 1, .3), (9.2, 4, .9), t, glow=g), B((1, 6.8, .3), (4, 9.2, .9), t, glow=g), B((12, 6.8, .3), (15, 9.2, .9), t, glow=g)]
OPTIONS = (("Today", today, 1.2), ("A  Scanner ring", scanner, 1.2), ("B  Light frame", lamp, 1.2), ("C  Armour", armour, 1.2))

def socket(p, z):
    x, y = p; lo, hi = lambda v: max(v - 2.5, 3), lambda v: min(v + 2.5, 13)
    return [B((lo(x), lo(y), z), (hi(x), hi(y), z + .4), "h3"), B((x - 2, y - 2, z + .4), (x + 2, y + 2, z + .42), {"south": ("dark", (4, 4, 8, 8), 0)}),
            B((x - 1.5, y - 1.85, z + .42), (x + 1.5, y - 1.45, z + .44), {"south": ("gold", (0, 0, 2, 2), 0)}), B((x - 1.32, y - 1.32, z), (x + 1.32, y + 1.32, z + 1.2), "boot")]
def shot(name, boxes, z, cables, body, yaw, pitch, kinds=("cat6a", "yellow", "red", "green", "power")):
    s = R.Scene().put(body, (0, 0, -1), "south"); boxes = list(boxes)
    for i, c in enumerate(cables): boxes += socket(c, z) + M.jacket((*c, 8), 2, z + 1.2, 12, kinds[i % len(kinds)])
    s.put(boxes, (0, 0, 0)).draw(name, yaw=yaw, pitch=pitch, scale=16, pad=.5, ss=2)
    return Image.open(R.OUT / f"{name}.png")

def sheet():
    font = ImageFont.truetype("arial.ttf", 26); small = ImageFont.truetype("arial.ttf", 18)
    furnace = M.cube("furnace_side", "furnace_side", "furnace_top"); rows = []
    for name, make, z in OPTIONS:
        k = name[0]
        rows.append((name, [shot(k + "1", make("green"), z, [], M.chest(), -32, 20), shot(k + "2", make("green"), z, [(8, 8)], furnace, -32, 20),
                            shot(k + "3", make("amber"), z, [(5, 5), (11, 11), (5, 11)], furnace, 28, 26), shot(k + "4", make("red"), z, [], furnace, 0, 0)]))
    w = [max(p[i].width for _, p in rows) for i in range(4)]; h = [max(i.height for i in p) for _, p in rows]
    out = Image.new("RGB", (sum(w) + 24 * 5, sum(h) + 64 * len(rows) + 50), (38, 41, 46)); d = ImageDraw.Draw(out); x = 24
    for i, t in enumerate(("On a chest", "Working", "Waiting, three cables", "Not connected, from the front")): d.text((x, 14), t, (190, 196, 204), small); x += w[i] + 24
    y = 46
    for (name, p), hh in zip(rows, h):
        d.text((24, y + 6), name, (240, 240, 240), font); x = 24
        for i, im in enumerate(p): out.paste(im, (x + (w[i] - im.width) // 2, y + 44 + (hh - im.height) // 2), im); x += w[i] + 24
        y += hh + 64
    out.save(HERE / "compare.png"); print(out.size)
if __name__ == "__main__": sheet()
