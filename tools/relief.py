"""Depth for block faces. A face is cut into quads that follow its picture, so its openings are sunk and its parts stand out.

A depth map is 16 rows of 16 numbers: how many sixteenths of a block each pixel lies behind the front of the block."""
from glow import LIT
from models import Box

PANEL, FLOOR, CELLS = .5, 2.5, (4, 7, 10)

class Depth:
    def __init__(self, base=0): self.p = [[base] * 16 for _ in range(16)]
    def rect(self, x, y, w, h, d):
        for j in range(y, y + h):
            for i in range(x, x + w): self.p[j][i] = d
        return self
    def rects(self, d, *all):
        for r in all: self.rect(*r, d)
        return self
    def frame(self, x, y, w, h, d): return self.rects(d, (x, y, w, 1), (x, y + h - 1, w, 1), (x, y, 1, h), (x + w - 1, y, 1, h))
    def cells(self, *rows): return self.rects(1, *((x, y, 2, 1) for x in CELLS for y in rows)).rects(1.5, *((x, y + 1, 2, 1) for x in CELLS for y in rows))

def casing(): return Depth().rect(2, 2, 12, 12, PANEL)
def machine():
    """The opening in its raised frame, and the lamp in its slot, as blocks.machine() draws them."""
    return casing().rect(2, 2, 12, 10, 0).rect(3, 3, 10, 8, FLOOR).rect(5, 12, 6, 1, 1.25).rect(6, 12, 4, 1, .25)
def framed(core=1.25): return machine().frame(4, 4, 8, 6, .75).rect(6, 6, 4, 2, core)
def vents(): return casing().rects(1.75, *((4, y, 8, 1) for y in (5, 7, 9))).rects(0, *((4, y, 8, 1) for y in (6, 8, 10)))
def hatch(): return casing().rect(4, 4, 8, 8, 1.5).rect(5, 5, 6, 6, 0)
def bars(d): return d.rects(.75, *((x, 4, 1, 7) for x in (4, 6, 9, 11)))
def gash():
    d = casing()
    for x, y in ((11, 2), (10, 3), (9, 4), (9, 5), (8, 6), (7, 7), (6, 8), (5, 9), (4, 10), (3, 11)): d.rect(x, y, 1, 1, 2)
    for x, y in ((10, 4), (8, 5), (7, 6), (6, 7), (5, 8)): d.rect(x, y, 1, 1, 1.25)
    return d

MAPS = {
    "machine_side": vents(), "tape_library_side": vents(), "machine_top": hatch(),
    "switch_8": machine().cells(6), "switch_24": machine().cells(4, 8), "tape_library": machine().cells(4, 8),
    "router_front": machine().cells(8).rects(1, *((x, 4, 2, 2) for x in CELLS)),
    "fabricator_front": machine().rects(1.25, *((x, y, 2, 1) for x in CELLS for y in (4, 6, 8))),
    "generator_front": bars(machine()), "generator_front_on": bars(machine().rect(4, 7, 8, 4, 2).rect(5, 8, 6, 3, 1.5)),
    "lithography_front": framed(), "lithography_front_on": framed(), "power_injector": framed(),
    "clean_controller": framed(), "clean_controller_on": framed(),
    "recovery_bench": framed().rects(FLOOR, (6, 4, 4, 1), (6, 9, 4, 1)),
    "matter_condenser_front": machine().rects(.75, *((x, y, 3, 2) for x in (4, 9) for y in (4, 8))).rect(6, 6, 4, 2, 1.25),
    "scanner_front": machine().rects(.75, (4, 4, 8, 1), (4, 9, 8, 1)).rect(4, 6, 8, 2, 1.5),
    "replicator_front": machine().rects(.75, (4, 4, 2, 6), (10, 4, 2, 6)).rect(7, 4, 2, 6, 1.5),
    "repeater": casing().rect(1, 6, 14, 4, 1.75).rect(1, 7, 14, 2, .75).rect(5, 4, 6, 8, 0).rect(7, 7, 2, 2, .5),
    "case_front": Depth().rect(5, 3, 6, 10, PANEL).rect(5, 10, 6, 1, 0).rect(5, 3, 6, 7, FLOOR).rects(.75, (6, 5, 4, 1), (6, 8, 4, 1)).rect(5, 11, 6, 1, 1.25).rect(6, 11, 4, 1, .25),
    "case_side": Depth().rect(3, 3, 10, 10, PANEL).rects(1.75, *((4, y, 8, 1) for y in (5, 7, 9))).rects(0, *((4, y, 8, 1) for y in (6, 8, 10))),
    "case_top": Depth().rect(5, 3, 6, 10, PANEL).rect(5, 4, 6, 8, 1.5).rect(6, 5, 4, 6, 0),
    "case_back": Depth().rect(5, 3, 6, 10, PANEL).rects(1.75, *((5, y, 6, 1) for y in (4, 6, 8))).rects(0, *((5, y, 6, 1) for y in (5, 7, 9))).rect(6, 11, 4, 1, 1.5),
    "cracked_screen": casing().rect(2, 2, 12, 10, 0).rect(3, 3, 10, 8, 1.25),
    "ruined_casing": gash(),
    "ruined_rack": Depth().rect(2, 1, 12, 14, 3).rects(.75, (3, 1, 9, 2), (3, 13, 10, 2)).rect(4, 7, 10, 2, 0),
    "nas_front": casing().rect(2, 3, 12, 8, 1.5).rects(.3, *((x, 4, 2, 7) for x in (2, 5, 9, 12))),
    "nas_front_8": casing().rect(2, 3, 12, 8, 1.5).rects(.3, *((x, y, 2, 3) for x in (2, 5, 9, 12) for y in (4, 8))),
    "nas_front_12": casing().rect(2, 2, 12, 9, 1.5).rects(.3, *((x, y, 2, 2) for x in (2, 5, 9, 12) for y in (3, 6, 9))),
    "wall_socket": Depth().rect(1, 1, 14, 14, .25).rect(3, 4, 10, 8, 0).rect(5, 6, 6, 4, 2).rect(5, 9, 6, 1, 1.25),
    "clean_wall": Depth().rect(2, 2, 12, 12, .5), "clean_glass": Depth().rect(2, 2, 12, 12, 1),
}
MAPS["router_front_on"] = MAPS["router_front"]
MAPS["memory_reader_front"] = MAPS["memory_reader_front_on"] = casing().rect(3, 2, 10, 11, 2).rects(1.2, *((x, y, 2, 2) for x in (4, 7, 10) for y in (3, 6, 9))).rect(4, 12, 8, 1, .8)
MAPS["quantum_sensor_front"] = MAPS["quantum_sensor_front_on"] = machine().rect(6, 3, 4, 1, .75)
MAPS["quantum_sensor_top"] = MAPS["quantum_sensor_top_on"] = Depth().rect(4, 4, 8, 8, 2.5).rect(5, 5, 6, 6, 1.4)
MAPS["memory_reader_side"], MAPS["memory_reader_top"] = Depth().rect(4, 4, 8, 8, .35), Depth().rect(3, 3, 10, 10, .35)
for _n in range(5): MAPS[f"battery_bank_{_n}"] = casing().rect(2, 3, 12, 8, 1.75).rects(.5, *((x, 4, 2, 7) for x in (2, 5, 9, 12))).rect(5, 12, 6, 1, 1.25).rect(6, 12, 4, 1, .25)
# The louvres of a clean room filter slope: each of their four rows lies a little further out than the one below.
def port():
    d = Depth().rect(2, 2, 12, 12, 1)
    for y in range(16):
        for x in range(16):
            r = (x - 7.5) ** 2 + (y - 7.5) ** 2
            if r <= 5.4 ** 2: d.p[y][x] = 0
            if r <= 3.6 ** 2: d.p[y][x] = 2
            if r <= 2.1 ** 2: d.p[y][x] = .75
    return d
MAPS["quantum_casing"] = Depth().rect(2, 2, 12, 12, .75)
MAPS["quantum_glass"] = Depth().rect(2, 2, 12, 12, 1)
MAPS["fluid_tank"] = Depth().rect(2, 2, 12, 12, 1)
MAPS["quantum_plate"] = Depth().rect(2, 2, 12, 12, .5)
MAPS["quantum_port"] = MAPS["quantum_port_on"] = port()
MAPS["world_loader_front"] = MAPS["world_loader_front_on"] = machine().rects(1.25, *((x, y, 2, 1) for x in CELLS for y in (4, 6, 8))).rect(7, 4, 2, 6, .75)
LOUVRES = [(1.25, .25, .5, .75)[y % 4] for y in range(16)]
MAPS["clean_filter"] = Depth().rect(2, 2, 12, 12, 1)
for _y in range(2, 14): MAPS["clean_filter"].rect(2, _y, 12, 1, LOUVRES[_y])

def _rects(p):
    """Areas of one value, as few and as large as a simple sweep finds."""
    done = [[False] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            if done[y][x]: continue
            d, w, h = p[y][x], 1, 1
            while x + w < 16 and not done[y][x + w] and p[y][x + w] == d: w += 1
            while y + h < 16 and all(not done[y + h][i] and p[y + h][i] == d for i in range(x, x + w)): h += 1
            for j in range(y, y + h):
                for i in range(x, x + w): done[j][i] = True
            yield x, y, x + w, y + h, d

def _walls(p):
    """Where a pixel stands out from the one beside it: (edge, line, from, to, near, far, lit), one for every stretch that stays the same."""
    for upright in (True, False):
        for line in range(1, 16):
            run = None
            for i in range(17):
                a, b = (None, None) if i == 16 else (p[i][line - 1], p[i][line]) if upright else (p[line - 1][i], p[line][i])
                now = None if a is None or a[0] == b[0] else (a[0], b[0], min(a, b)[1])
                if run and run[0] != now:
                    (one, two, lit), start = run
                    edge = ("right" if upright else "down") if one < two else ("left" if upright else "up")
                    yield edge, line, start, i, min(one, two), max(one, two), lit
                    run = None
                if now and not run: run = (now, i)

def inset(uv):
    """A part of a picture without its outermost edge, where the unlit pixels beside it would show as dark dots."""
    return tuple(round(v + d, 3) for v, d in zip(uv, (.05, .05, -.05, -.05)))

def lit_areas(tex):
    """The parts of a picture that give light, as (left, top, right, bottom)."""
    lit = LIT.get(tex, ())
    return [r[:4] for r in _rects([[(x, y) in lit for x in range(16)] for y in range(16)]) if r[4]]

# For each face: the way its picture runs, as (axis, sign) of increasing u and of increasing v, and the axis and sign it looks along.
AXES = {"north": ((0, -1), (1, -1), (2, -1)), "south": ((0, 1), (1, -1), (2, 1)), "west": ((2, 1), (1, -1), (0, -1)), "east": ((2, -1), (1, -1), (0, 1)),
        "up": ((0, 1), (2, 1), (1, 1)), "down": ((0, 1), (2, -1), (1, -1))}
NAMES = {(axis, sign): face for face, (_, _, (axis, sign)) in AXES.items()}

def cut(face, tex, a=(0, 0, 0), b=(16, 16, 16), uv=None):
    """The quads of one side of the box from a to b. uv is the part of the picture that covers it, by default the part that lies over it."""
    (ua, us), (va, vs), (na, ns) = AXES[face]
    if uv is None: uv = (a[ua] if us > 0 else 16 - b[ua], a[va] if vs > 0 else 16 - b[va], b[ua] if us > 0 else 16 - a[ua], b[va] if vs > 0 else 16 - a[va])
    lit = LIT.get(tex, ())
    p = [[(MAPS[tex].p[y][x], (x, y) in lit) for x in range(16)] for y in range(16)]
    def along(axis, sign, lo, hi, v):
        t = (v - lo) / (hi - lo) * (b[axis] - a[axis]); return a[axis] + t if sign > 0 else b[axis] - t
    U = lambda u: along(ua, us, uv[0], uv[2], u)
    V = lambda v: along(va, vs, uv[1], uv[3], v)
    N = lambda d: b[na] - d if ns > 0 else a[na] + d
    cu, cv = (lambda u: min(max(u, uv[0]), uv[2])), (lambda v: min(max(v, uv[1]), uv[3]))
    def quad(side, u0, u1, v0, v1, d0, d1, strip, turned, glow):
        lo, hi = [0] * 3, [0] * 3
        for axis, one, two in ((ua, U(u0), U(u1)), (va, V(v0), V(v1)), (na, N(d0), N(d1))): lo[axis], hi[axis] = round(min(one, two), 4), round(max(one, two), 4)
        if glow: strip = inset(strip)
        return Box(tuple(lo), tuple(hi), {side: (tex, strip, turned)}, glow=("*",) if glow else (), cull=face)
    out = []
    for x0, y0, x1, y1, (d, glow) in _rects(p):
        x0, x1, y0, y1 = cu(x0), cu(x1), cv(y0), cv(y1)
        if x1 > x0 and y1 > y0: out.append(quad(face, x0, x1, y0, y1, d, d, (x0, y0, x1, y1), 0, glow))
    for edge, line, start, end, near, far, glow in _walls(p):
        upright = edge in ("left", "right")
        lo, hi = (cv(start), cv(end)) if upright else (cu(start), cu(end))
        if hi <= lo or not (uv[0] < line < uv[2] if upright else uv[1] < line < uv[3]): continue
        # The wall shows the pixels of the part that stands out, which lies before the line on its right and lower edges.
        t = line - 1 if edge in ("right", "down") else line
        axis, sign = (ua, us) if upright else (va, vs)
        side = NAMES[axis, sign if edge in ("right", "down") else -sign]
        strip = (t, lo, t + 1, hi) if upright else (lo, t, hi, t + 1)
        # The picture of a wall runs along its long side. On some sides that is across the way the game lays pictures.
        long = va if upright else ua
        turned = 0 if (AXES[side][1][0] == long) == upright else 90
        out.append(quad(side, *((line, line, lo, hi) if upright else (lo, hi, line, line)), near, far, strip, turned, glow))
    return out

def block(front, side="machine_side", top="machine_top", a=(0, 0, 0), b=(16, 16, 16), front_uv=None, back=None):
    """A whole block with depth on every side. The front faces north."""
    out = cut("north", front, a, b, front_uv) + cut("south", back or side, a, b)
    for face in ("west", "east"): out += cut(face, side, a, b)
    return out + cut("up", top, a, b) + cut("down", top, a, b)
