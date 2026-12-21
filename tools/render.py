"""Draw the models with Minecraft's face shading and no outside renderer. Usage: python render.py [scene ...]"""
import itertools, math, sys
from pathlib import Path
import numpy as np
from PIL import Image
import models as M
import models_extra as E
ROOT = Path(__file__).resolve().parent.parent; OUT = ROOT / "design" / "own"
FACES = {"west": (0, -1), "east": (0, 1), "down": (1, -1), "up": (1, 1), "north": (2, -1), "south": (2, 1)}
DIRS = {"north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}
# The way a face's texture runs, as the game lays it: the direction of increasing u, then of increasing v.
UV = {"down": ("east", "north"), "up": ("east", "south"), "north": ("west", "down"), "south": ("east", "down"), "west": ("south", "down"), "east": ("north", "down")}
SEE_THROUGH = {"clean_glass"}
OPPOSITE = {d: next(o for o, w in DIRS.items() if w == tuple(-x for x in v)) for d, v in DIRS.items()}
_tex = {}
def tex(name):
    if name not in _tex:
        f = next(p for p in (ROOT / "textures/part", ROOT / "textures/block", ROOT / "design/tex") if (p / f"{name}.png").exists())
        _tex[name] = np.asarray(Image.open(f / f"{name}.png").convert("RGBA"), float)
    return _tex[name]
def facing(d):
    """Rotation that turns a north-facing model toward d."""
    z = -np.array(DIRS[d], float); y = np.array((0, 1, 0) if d not in ("up", "down") else (0, 0, -1), float); return np.stack([np.cross(y, z), y, z], 1)
def turn(axis, deg):
    if axis == "xyz": return turn("x", 35.26) @ turn("z", 45)
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg)); i, j = {"x": (1, 2), "y": (2, 0), "z": (0, 1)}[axis]
    m = np.eye(3); m[i, i] = m[j, j] = c; m[i, j], m[j, i] = -s, s; return m

def joined_tile(side, vertical, diagonal):
    """The texture suffix for a quarter of a face; the same rule as core's Joined."""
    if side and vertical: return "_none" if diagonal else "_corner"
    return "_h" if side else "_v" if vertical else ""

class Scene:
    def __init__(self): self.items = []; self.lines = []; self.parts = {}; self.blocks = {}; self.cubes = set()
    def join(self, name, *cells):
        """Blocks with joined textures. They are laid out when the picture is drawn, once every neighbour is known."""
        self.blocks.update((tuple(c), name) for c in cells); return self
    def _lay_joined(self):
        for c, name in self.blocks.items():
            same = lambda *steps: self.blocks.get(tuple(map(sum, zip(c, *(DIRS[d] for d in steps))))) == name
            for face, (right, down) in UV.items():
                n = tuple(np.add(c, DIRS[face])); other = self.blocks.get(n)
                if n in self.cubes or other == name or (other and other not in SEE_THROUGH): continue
                for i, j in itertools.product((0, 1), repeat=2):
                    side = right if i else OPPOSITE[right]; vert = down if j else OPPOSITE[down]
                    joins = lambda *steps: same(*steps) and not same(*steps, face)
                    a, b = [0, 0, 0], [16, 16, 16]
                    for d in (side, vert):
                        ax = int(np.abs(DIRS[d]).argmax()); a[ax], b[ax] = (8, 16) if sum(DIRS[d]) > 0 else (0, 8)
                    self.put([M.Box(tuple(a), tuple(b), {face: name + joined_tile(joins(side), joins(vert), joins(side, vert))})], c)
        self.blocks = {}
    def put(self, boxes, pos=(0, 0, 0), d="north"):
        R = facing(d); t = np.array(pos, float) * 16 + 8 - R @ np.full(3, 8.0)
        for bx in boxes:
            if tuple(bx.a) == (0, 0, 0) and tuple(bx.b) == (16, 16, 16): self.cubes.add(tuple(pos))
            m, off = R, t
            if bx.turn: q = turn(*bx.turn[:2]); o = np.array(bx.turn[2], float); m, off = R @ q, t + R @ (o - q @ o)
            self.items.append((bx, m, off))
        return self
    def line(self, kind, place, cells, *ends):
        """One cable: preferred place, the blocks it passes through, then (block, side) for every device it plugs into."""
        self.lines.append((kind, place, [tuple(c) for c in cells], ends)); return self
    def part(self, pos, d, name): self.parts[pos, d] = name; return self
    def route(self, line, place):
        """Every piece of one cable in a given place, as (block, box, low corner, high corner). Corners are curved."""
        kind, _, cells, ends = line; p, r = np.array(M.PLACE[place]), M.THICK.get(kind, 1.2); out = []
        def straight(c, d, lo, hi, width=r, tex=None):
            ax = int(np.abs(DIRS[d]).argmax()); a, b = p - width, p + width; a[ax], b[ax] = lo, hi
            out.extend((c, bx, a, b) for bx in ([M.sleeve(p, ax, lo, hi, width, tex)] if tex else M.jacket(p, ax, lo, hi, kind)))
        for i, c in enumerate(cells):
            near = lambda n: [d for d, v in DIRS.items() if n == tuple(np.add(c, v))]; plugs = [d for e, d in ends if e == c]
            ways = list(dict.fromkeys((near(cells[i - 1]) if i else []) + plugs[:0 if i else 1] + (near(cells[i + 1]) if i + 1 < len(cells) else []) + plugs)); edge, reach = {}, {}
            for d in ways:
                ax = int(np.abs(DIRS[d]).argmax()); up = sum(DIRS[d]) > 0; stop = M.PART[self.parts[c, d]][0].b[2] if (c, d) in self.parts else 0; edge[d] = 16 - stop if up else stop
                if d in plugs: straight(c, d, *sorted((edge[d], edge[d] + (-M.PLUG if up else M.PLUG))), r + M.BOOT, "boot")
                reach[d] = abs(edge[d] - p[ax]) - (M.PLUG if d in plugs else 0)
            def leg(d, start):
                ax = int(np.abs(DIRS[d]).argmax()); straight(c, d, *sorted((p[ax] + start * sum(DIRS[d]), edge[d])))
            first, rest = ways[0], ways[1:]; trims = []
            for d in rest:
                if np.dot(DIRS[d], DIRS[first]) < 0: leg(d, 0); trims.append(0); continue
                t = min(M.BEND, reach[first], reach[d]); trims.append(t); leg(d, t); u, v = np.array(DIRS[first], float), np.array(DIRS[d], float)
                at = p + u * t; ang = np.radians((22.5, 45, 67.5)); step = t / np.cos(ang).sum(); iu = int(np.abs(u).argmax()); ax = 3 - iu - int(np.abs(v).argmax()); g = (ax + 1) % 3, (ax + 2) % 3
                for q in ang:   # three pieces, each turned 22.5 degrees further, the step Minecraft models use
                    h = -u * math.cos(q) + v * math.sin(q); mid = at + h * step / 2; at = at + h * step; half = step / 2 + r * math.tan(math.radians(11.25))
                    for bx in M.jacket(mid, g[0], mid[g[0]] - half, mid[g[0]] + half, kind):
                        bx.turn = ("xyz"[ax], math.degrees(math.atan2(h[g[1]], h[g[0]])), tuple(mid)); w = r + np.abs(h) * step / 2; w[ax] = r; out.append((c, bx, mid - w, mid + w))
            leg(first, min(trims, default=0))
        return out
    def settle(self):
        """Give every cable a place that stays clear of the other cables and of parts along its whole route."""
        def solid(line, place): return np.array([(a + np.array(c) * 16, b + np.array(c) * 16) for c, _, a, b in self.route(line, place)])
        hit = lambda A, B: len(A) and len(B) and bool(((A[:, None, 0] < B[None, :, 1] - 1e-3) & (B[None, :, 0] < A[:, None, 1] - 1e-3)).all(-1).any())
        def part_boxes(skip):
            out = []
            for (c, d), n in self.parts.items():
                if (c, d) in skip: continue
                R = facing(d); t = np.array(c) * 16 + 8 - R @ np.full(3, 8.0)
                for bx in M.PART[n]: q = np.stack([R @ np.array(bx.a, float) + t, R @ np.array(bx.b, float) + t]); out.append((q.min(0), q.max(0)))
            return np.array(out)
        n = len(self.lines); sol = [[solid(l, k) for k in range(9)] for l in self.lines]; clear = [part_boxes(set(l[3])) for l in self.lines]
        free = [[k for k in sorted(range(9), key=lambda k: (k != l[1], k)) if not hit(sol[i][k], clear[i])] for i, l in enumerate(self.lines)]
        order = sorted(range(n), key=lambda i: len(free[i])); got = {}
        def step(j):
            if j == n: return True
            i = order[j]
            for k in free[i]:
                if not any(hit(sol[i][k], sol[o][got[o]]) for o in got):
                    got[i] = k
                    if step(j + 1): return True
                    del got[i]
            return False
        if not step(0): raise SystemExit("No arrangement keeps these cables apart. Change a route.")
        return [got[i] for i in range(n)]
    def wire(self):
        inside = {}; places = self.settle()
        for line, place in zip(self.lines, places):
            cells = line[2]
            for i, c in enumerate(cells): inside.setdefault(c, []).append((M.PLACE[place], {d for d, v in DIRS.items() if tuple(np.add(c, v)) in cells[max(0, i - 1):i] + cells[i + 1:i + 2]} | {d for e, d in line[3] if e == c}))
            for c, bx, _, _ in self.route(line, place): self.put([bx], c)
        for c, runs in inside.items():
            pair = next((q for q in range(3) if all(w == set(M.SIDES[q]) for _, w in runs)), None)
            if pair is not None and len(runs) > 1 and sum(c) % 2 == 0: self.put(M.strap([p for p, _ in runs], pair, 1.5), c)
        for (c, d), n in self.parts.items(): self.put(M.PART[n], c, d)
        if places: print("places", places, "no overlaps")
        self.lines, self.parts = [], {}; return self

    def draw(self, name, yaw=-28, pitch=24, scale=6, pad=6, ss=3, marks=None):
        self.wire(); self._lay_joined(); a, p = math.radians(yaw), math.radians(pitch)
        c = np.array([math.sin(a) * math.cos(p), math.sin(p), math.cos(a) * math.cos(p)]); r = np.array([math.cos(a), 0, -math.sin(a)]); u = np.cross(c, r)
        corners = [np.array(list(itertools.product(*zip(b.a, b.b)))) @ m.T + t for b, m, t in self.items]; allp = np.concatenate(corners)
        x0, x1, y0, y1 = (allp @ r).min() - pad, (allp @ r).max() + pad, (allp @ u).min() - pad, (allp @ u).max() + pad
        k = scale * ss; w, h = math.ceil((x1 - x0) * scale) * ss, math.ceil((y1 - y0) * scale) * ss
        rgba = np.zeros((h, w, 4)); depth = np.full((h, w), -1e9)
        for (bx, m, t), pts in zip(self.items, corners):
            sx, sy = pts @ r, pts @ u
            i0, i1 = max(0, int((sx.min() - x0) * k) - 1), min(w, int((sx.max() - x0) * k) + 2); j0, j1 = max(0, int((y1 - sy.max()) * k) - 1), min(h, int((y1 - sy.min()) * k) + 2)
            X = x0 + (np.arange(i0, i1) + .5) / k; Y = y1 - (np.arange(j0, j1) + .5) / k
            o = (X[None, :, None] * r + Y[:, None, None] * u - t) @ m; view = c @ m   # ray through each pixel, in the box's own space
            for face, (ax, sg) in FACES.items():
                if view[ax] * sg <= 1e-6: continue
                n = ((bx.b if sg > 0 else bx.a)[ax] - o[..., ax]) / view[ax]; hit = o + n[..., None] * view
                ok = n > depth[j0:j1, i0:i1] + 1e-7
                for q in range(3):
                    if q != ax: ok &= (hit[..., q] >= bx.a[q]) & (hit[..., q] < bx.b[q])
                if not ok.any(): continue
                spec = bx.tex if isinstance(bx.tex, str) else bx.tex.get(face, bx.tex.get("*"))
                if spec is None: continue
                hx, hy, hz = (hit[..., q][ok] for q in range(3)); (ax0, ay0, az0), (ax1, ay1, az1) = bx.a, bx.b
                U, V, box = {"north": (16 - hx, 16 - hy, (16 - ax1, 16 - ay1, 16 - ax0, 16 - ay0)), "south": (hx, 16 - hy, (ax0, 16 - ay1, ax1, 16 - ay0)), "west": (hz, 16 - hy, (az0, 16 - ay1, az1, 16 - ay0)),
                             "east": (16 - hz, 16 - hy, (16 - az1, 16 - ay1, 16 - az0, 16 - ay0)), "up": (hx, hz, (ax0, az0, ax1, az1)), "down": (hx, 16 - hz, (ax0, 16 - az1, ax1, 16 - az0))}[face]
                if not isinstance(spec, str):
                    spec, uv, rot = spec; f, g = (U - box[0]) / (box[2] - box[0]), (V - box[1]) / (box[3] - box[1])
                    if rot == 90: f, g = g, 1 - f
                    U, V = uv[0] + f * (uv[2] - uv[0]), uv[1] + g * (uv[3] - uv[1])
                im = tex(spec); z = im.shape[1] / 16; col = im[np.floor(V * z).astype(int) % im.shape[0], np.floor(U * z).astype(int) % im.shape[1]].copy()
                nrm = m[:, ax] * sg; light = 1.0 if face in bx.glow or "*" in bx.glow else (nrm ** 2) @ np.array([.62, 1.0 if nrm[1] > 0 else .5, .84])
                col[:, :3] *= light; keep = col[:, 3] > 10; jj, ii = np.nonzero(ok); jj, ii = jj[keep] + j0, ii[keep] + i0; rgba[jj, ii] = col[keep]; depth[jj, ii] = n[ok][keep]
        rgba[..., :3] *= rgba[..., 3:] / 255; q = rgba.reshape(h // ss, ss, w // ss, ss, 4).mean((1, 3)); al = q[..., 3:]; q[..., :3] = np.where(al > 0, q[..., :3] * 255 / np.maximum(al, 1e-6), 0)
        OUT.mkdir(parents=True, exist_ok=True); Image.fromarray(q.round().clip(0, 255).astype("uint8"), "RGBA").save(OUT / f"{name}.png", optimize=True)
        for key, pt in (marks or {}).items():   # where a point lands, as a percentage of the picture
            pt = np.array(pt, float) * 16; print(name, key, round(100 * (pt @ r - x0) / (x1 - x0), 1), round(100 * (y1 - pt @ u) / (y1 - y0), 1))
        print(name, w // ss, h // ss)

FURNACE = M.cube("furnace_front_on", "furnace_side", "furnace_top")
BLAST = M.cube("blast_furnace_front_on", "blast_furnace_side", "blast_furnace_top"); BARREL = M.cube("barrel_side", "barrel_side", "barrel_top"); LAMP = M.cube(*["redstone_lamp_on"] * 3, glow=("*",))
def clean_room(s):
    """Joined on to the machine room, cut open at the front and east, with two runs from the rack coming in through wall sockets."""
    for x in range(2, 11):
        for z in range(2, 12): s.put([M.Box((0, 8, 0), (16, 16, 16), "smooth_stone")], (x, -1, z))
    s.join("clean_wall", *((x, 0, z) for x in range(2, 9) for z in range(7, 11)))
    for x in range(2, 9):
        for y in (1, 2):
            if (x, y) == (5, 1): s.put(E.clean_controller(True), (x, y, 6))
            elif x >= 7: s.join("clean_glass", (x, y, 6))
            else: s.join("clean_filter" if y == 2 and x > 2 else "clean_wall", (x, y, 6))
    s.join("clean_wall", *((2, y, z) for y in (1, 2) for z in (7, 9, 10)), (8, 1, 9), (8, 1, 10))
    s.put(E.clean_door("bottom"), (2, 1, 8), "east").put(E.clean_door("top"), (2, 2, 8), "east")
    for z in (7, 8): s.put(E.wall_socket(("east", "west")), (8, 1, z))
    s.put(M.cryostat(), (4, 1, 8), "south").put(E.lithography(True), (6, 1, 8), "south")
    south = lambda x, a, b: [(x, 0, z) for z in range(a, b + 1)]
    s.line("power", 0, [(6, 0, 0), (6, 0, 1), (7, 0, 1), (8, 0, 1)] + south(9, 1, 7) + [(9, 1, 7)], ((6, 0, 0), "west"), ((9, 1, 7), "west"))
    s.line("fibre", 1, [(6, 1, 0), (7, 1, 0)] + south(7, 0, 2) + [(8, 0, 2)] + south(9, 2, 8) + [(9, 1, 8)], ((6, 1, 0), "west"), ((9, 1, 8), "west"))
    s.line("power", 0, [(7, 1, 7), (6, 1, 7), (5, 1, 7), (5, 1, 8)], ((7, 1, 7), "east"), ((6, 1, 7), "south"), ((5, 1, 8), "west"))
    s.line("fibre", 1, [(7, 1, 8), (7, 1, 9), (6, 1, 9), (5, 1, 9), (5, 1, 8)], ((7, 1, 8), "east"), ((7, 1, 8), "west"), ((5, 1, 8), "west"))

def showcase():
    """A machine room on a stone floor: one trunk of separate runs leaves the rack, and each run goes to its own device."""
    s = Scene(); floor = [M.Box((0, 8, 0), (16, 16, 16), "smooth_stone")]
    for x in range(-1, 17):
        for z in range(-1, 2 if x < 13 else 3): s.put(floor, (x, -1, z))
    for x in (0, 1, 2): s.put(FURNACE, (x, 0, 0), "south").part((x, 1, 0), "down", "plate")
    s.put(M.cube("switch_8"), (3, 0, 0), "south").line("cat5e", 0, [(3, 1, 0), (2, 1, 0), (1, 1, 0), (0, 1, 0)], ((3, 1, 0), "down"), *(((x, 1, 0), "down") for x in (0, 1, 2)))
    s.put(M.mast_base(), (0, 0, -1)); [s.put(M.mast(), (0, y, -1)) for y in (1, 2)]; s.put(M.dish(), (0, 3, -1), "south")
    for x, lo, hi in ((4, ("nas", "nas", "nas", "battery"), ("switch", "patch", "server", "server")), (5, ("nas", "nas", "battery", "battery"), ("server", "server", "server", "nas"))):
        s.put(M.rack(lo, False, True), (x, 0, 0), "south").put(M.rack(hi, True, False), (x, 1, 0), "south")
    clean_room(s); rise = [(4, 2, 0), (4, 3, 0)]; top = lambda n: rise + [(x, 3, 0) for x in range(5, n + 1)]; rack = ((4, 2, 0), "down")
    drop = [(15, 2, 0), (15, 1, 0), (15, 0, 0), (15, 0, 1)]
    for kind, p in (("power", 0), ("cat6a", 1)): s.line(kind, p, top(15) + drop, rack, ((15, 0, 1), "south"))
    s.line("yellow", 3, top(8) + [(8, 2, 0)], rack, ((8, 2, 0), "down")).line("cat5e", 5, rise, rack, ((4, 3, 0), "up")).part((4, 3, 0), "up", "wifi")
    s.line("red", 6, top(12), rack, ((12, 3, 0), "up")).part((12, 3, 0), "up", "plate").put(LAMP, (12, 4, 0))
    s.put(M.cube("switch_24"), (8, 1, 0), "south").put(M.cube("router_front"), (8, 0, 0), "south")
    for x in (9, 10, 11): s.put(M.chest(), (x, 0, 0), "south").part((x, 1, 0), "down", "plate")
    row = [(x, 1, 0) for x in (9, 10, 11)]; s.line("cat6a", 7, row, (row[0], "west"), *((c, "down") for c in row))
    s.line("green", 2, row + [(12, 1, 0)], (row[0], "west"), ((12, 1, 0), "down"), ((12, 1, 0), "east")).part((12, 1, 0), "down", "plate").part((12, 1, 0), "east", "plate")
    s.put(BLAST, (12, 0, 0), "south").put(BARREL, (13, 0, 0)).put(M.cube("fabricator_front"), (13, 1, 0), "south")
    s.put(M.tower_case(), (15, 0, 2), "south")
    for x in (13, 14, 15): s.put(M.desk(x == 13, x == 15), (x, 0, 2))
    s.put(M.monitor("screen_grid"), (13, 1, 2), "south").put(M.monitor("screen_stats"), (14, 1, 2), "south").put(M.entangled(), (15, 1, 2), "south")
    s.draw("showcase", yaw=24, pitch=40, scale=5)

def outline(s, pos):
    t = .25
    for u, v in itertools.product((0, 16 - t), repeat=2): s.put([M.Box((0, u, v), (16, u + t, v + t), "dark"), M.Box((u, 0, v), (u + t, 16, v + t), "dark"), M.Box((u, v, 0), (u + t, v + t, 16), "dark")], pos)
def bundle():
    """Five runs leave a switch. One feeds a chest, one turns up, the rest go on."""
    s = Scene(); sw, a, m, e, up = (-2, 0, 0), (-1, 0, 0), (0, 0, 0), (1, 0, 0), (1, 1, 0)
    s.put(M.cube("switch_8"), sw, "south").put(M.chest(), (0, -1, 0), "south").part(m, "down", "plate"); start = (a, "west")
    s.line("cat6a", 1, [a, m], start, (m, "down")).line("yellow", 2, [a, m, e, up], start)
    for k, p in (("power", 0), ("red", 3), ("green", 6)): s.line(k, p, [a, m, e, (2, 0, 0)], start)
    s.draw("bundle", scale=11)
def plate():
    """One run feeds two machines from the same block, through a plate on each."""
    m = (0, 0, 0); s = Scene().put(M.chest(), (0, -1, 0), "south").put(FURNACE, (1, 0, 0), "south").part(m, "down", "plate").part(m, "east", "plate")
    s.line("cat6a", 0, [(-2, 0, 0), (-1, 0, 0), m], (m, "down"), (m, "east")).draw("plate", scale=12)
def icons():
    for name in M.PART:
        s = Scene().part((0, 0, 0), "north" if name == "plate" else "south", name)
        if name == "plate": s.line("cat6a", 0, [(0, 0, 0)], ((0, 0, 0), "north"))
        s.draw(f"part_{name}", yaw=-35, pitch=25, scale=8, pad=1)
    for f in ("switch_8", "switch_24", "switch_48", "router_front", "power_injector", "repeater", "patch_panel", "power_strip", "battery_backup", "fan_unit", "fabricator_front"):
        Scene().put(M.cube(f), (0, 0, 0), "south").draw(f"part_{f}", yaw=-20, pitch=20, scale=6, pad=.5)
    for name, boxes in dict(dish=M.dish(), entangled_link=M.entangled(), cryostat=M.cryostat(), tower_case=M.tower_case(), rack=M.rack(("server", "nas", "nas", "battery"), True, True), monitor=M.monitor("screen_grid")).items():
        Scene().put(boxes, (0, 0, 0), "south").draw(f"part_{name}", yaw=-35, pitch=25, scale=6, pad=1)
if __name__ == "__main__":
    for n in sys.argv[1:] or ["showcase", "bundle", "plate", "icons"]: globals()[n]()
