"""Draw block faces exactly on the 16x16 grid, following the AI concept sheets in textures/raw."""
from pathlib import Path
from PIL import Image
from pixelize import PAL as RAMPS
OUT = Path(__file__).resolve().parent.parent / "textures" / "block"
S, C, G, N, B, R, P, W, T = 0, 10, 16, 21, 27, 32, 36, 40, 45   # ramp starts: steel copper gold green blue red purple brown teal
INK = len(RAMPS)                                  # the logo's outline, darker than any ramp
PAL = [*(tuple(int(v) for v in c) for c in RAMPS), (10, 11, 13)]

LAMPS = {N + 4, N + 5, B + 4, P + 3, G + 4, R + 3, S + 9, *range(T, T + 3)}   # lights and screens stay clean

def noise(x, y):
    """A fixed scatter of -1 to 1, the same on every run."""
    n = (x * 374761393 + y * 668265263) & 0xffffffff
    n = ((n ^ (n >> 13)) * 1274126177) & 0xffffffff
    return ((n ^ (n >> 16)) & 0xff) / 127.5 - 1

GRAIN = (-.11, -.05, 0, .05, .1)                  # the five close tones a flat area is made of
def grain(x, y):
    """Which of those tones a pixel gets: a scatter that clumps into small patches and goes on unbroken from block to block."""
    near = sum(noise((x + i) % 16, (y + j) % 16) for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1)))
    v = noise(x, y) * .8 + near * .35
    return GRAIN[sum(v > k for k in (-.75, -.25, .3, .8))]

def worn(c, x, y):
    """A palette colour with the mottled grain of cast metal, and a little less light lower down."""
    if c in LAMPS: return PAL[c]
    v = grain(x, y) + (7.5 - y) * .005
    return tuple(min(255, max(0, round(k + (k + 14) * v))) for k in PAL[c])

class Face:
    def __init__(self, base=S + 4): self.p = [[base] * 16 for _ in range(16)]
    def rect(self, x, y, w, h, c):
        for j in range(y, y + h):
            for i in range(x, x + w): self.p[j][i] = c
        return self
    def dots(self, c, *xy):
        for x, y in xy: self.p[y][x] = c
        return self
    def sunk(self, x, y, w, h, c):
        """Recess: dark along the top and left, a lit lip below."""
        self.rect(x, y, w, h, c).rect(x, y, w, 1, S)
        return self.rect(x, y + h, w, 1, S + 6) if y + h < 15 else self
    def save(self, name):
        im = Image.new("RGB", (16, 16)); im.putdata([worn(c, x, y) for y, row in enumerate(self.p) for x, c in enumerate(row)])
        OUT.mkdir(parents=True, exist_ok=True); im.save(OUT / f"{name}.png", optimize=True)

def casing():
    """The chassis of every machine: a steel plate with a dark, uneven rim, a bevel lit from the top left, and a rivet in each corner."""
    f = Face(S + 5)
    for i in range(16):
        for x, y in ((i, 0), (0, i), (i, 15), (15, i)): f.p[y][x] = S + (2 if noise(x + 7, y + 3) > -.3 else 1) + (noise(x, y + 50) > .6)
    f.rect(1, 1, 14, 1, S + 7).rect(1, 1, 1, 14, S + 7).rect(2, 14, 13, 1, S + 3).rect(14, 2, 1, 13, S + 3).dots(S + 5, (14, 1), (1, 14)).dots(S + 8, (1, 1))
    return f.dots(S + 8, *((x, y) for x in (2, 13) for y in (2, 13)))

COLS = (2, 5, 9, 12)                              # four across, the same from either side: drive trays and ports share it
def bay(f, x=3, y=3, w=10, h=8, c=S + 1):
    """The one opening every machine has: deep, black along the top and left where no light falls, with a lit lip on the right and below."""
    f.rect(x, y, w, h, c).rect(x, y, w, 1, INK).rect(x, y, 1, h, INK).rect(x, y + h, w, 1, S + 7)
    return f.rect(x + w, y, 1, h, S + 6) if x + w < 14 else f
def strip(f, lamp=N + 4):
    """The status bar under the opening, in the middle of every machine and in the colour of its family."""
    return f.rect(5, 12, 6, 1, S + 1).rect(6, 12, 4, 1, lamp)
def frame(f, x, y, w, h, c):
    """A square line lit from above. The machines are told apart by frames, bars and blocks on the same middle."""
    return f.rect(x, y, w, 1, c + 1).rect(x, y + h - 1, w, 1, c).rect(x, y + 1, 1, h - 2, c).rect(x + w - 1, y + 1, 1, h - 2, c)
def machine(lamp=N + 4, c=S + 1): return strip(bay(casing(), c=c), lamp)
def tray(f, x, y, h, lamp=N + 4):
    """A drive in its bay: one steel block with its light along the foot."""
    return f.rect(x, y, 1, h - 1, S + 7).rect(x + 1, y, 1, h - 1, S + 5).rect(x, y, 2, 1, S + 8).rect(x, y + h - 1, 2, 1, lamp)
GRID = (4, 7, 10)                                 # three across, set in from the edge of the opening
def cells(f, rows, top, foot):
    """Rows of three blocks, each two pixels wide: a top and a foot."""
    for y in rows:
        for x in GRID: f.rect(x, y, 2, 1, top).rect(x, y + 1, 2, 1, foot)
    return f

def case_front():
    f = machine()
    for y in (5, 8): f.rect(4, y, 8, 1, S + 5)
    return f
def nas_front():
    f = strip(bay(casing(), 2, 3, 12, 8, S))
    for x in COLS: tray(f, x, 4, 7)
    return f
def switch_8(): return cells(machine(), (6,), S + 6, G + 3)
def fabricator_front():
    """A three by three forming bed."""
    f = machine(C + 3)
    for y in (4, 6, 8):
        for x in GRID: f.rect(x, y, 2, 1, C + 2)
    return f
def ring(f, cx, cy, r, c, inner=0):
    for y in range(16):
        for x in range(16):
            if inner ** 2 < (x + .5 - cx) ** 2 + (y + .5 - cy) ** 2 <= r ** 2: f.p[y][x] = c
    return f

def machine_side():
    """Three pressed louvres."""
    return vents(casing(), 4, 5, 8, 3)
def machine_top():
    """One square hatch."""
    return casing().rect(4, 4, 8, 8, S + 7).rect(4, 4, 8, 1, INK).rect(4, 4, 1, 8, INK).rect(5, 5, 6, 6, S + 4).rect(5, 5, 6, 1, S + 6).rect(5, 5, 1, 6, S + 6).rect(5, 10, 6, 1, S + 2).rect(10, 6, 1, 5, S + 2)
def vents(f, x, y, w, n):
    """Pressed louvres: a dark slot under a lit lip."""
    for j in range(y, y + 2 * n, 2): f.rect(x, j, w, 1, S).rect(x, j + 1, w, 1, S + 6).dots(S + 4, (x + w - 1, j + 1))
    return f
def switch_24(): return cells(machine(), (4, 8), S + 6, G + 3)
def switch_48():
    """Too many rows for lips, so only the sockets show."""
    f = machine(B + 3)
    for y in (4, 6, 8):
        for x in GRID: f.rect(x, y, 2, 1, G + 3)
    return f
def router_front(lamps=(N + 1, G + 1, B + 1)):
    f = cells(machine(), (8,), S + 6, G + 3)
    for x, c in zip(GRID, lamps): f.rect(x, 4, 2, 2, c)
    return f
def power_injector(): return frame(machine(G + 3), 4, 4, 8, 6, G + 1).rect(6, 6, 4, 2, G + 3)
def repeater():
    f = casing().rect(0, 6, 16, 4, S + 1).rect(0, 7, 16, 2, B + 2).rect(0, 7, 16, 1, B + 3)
    return f.rect(5, 4, 6, 8, S + 5).rect(5, 4, 6, 1, S + 7).rect(5, 11, 6, 1, S + 3).rect(7, 7, 2, 2, N + 4).dots(N + 5, (7, 7))
def rails(f):
    """The two uprights of a rack, with the holes its gear bolts to."""
    f.rect(0, 0, 16, 1, S + 6).rect(0, 1, 2, 14, S + 5).rect(14, 1, 2, 14, S + 4).rect(0, 15, 16, 1, S + 3)
    return f.dots(S + 1, *((x, y) for x in (0, 15) for y in (2, 7, 13)))
def rack_front():
    f = rails(Face(S))
    for y in (1, 4, 7, 10, 13): f.rect(3, y, 10, 2, S + 4).rect(3, y, 10, 1, S + 6).dots(N + 4, (11, y + 1)).rect(4, y + 1, 4, 1, S + 1)
    return f
def rack_side():
    f = casing()
    for y in range(3, 13, 2):
        for x in range(3 + (y // 2) % 2, 13, 2): f.dots(S, (x, y))
    return f
def patch_panel(): return cells(machine(S + 4), (4, 8), S + 6, C + 2)
def battery_backup():
    f = strip(bay(casing(), 2, 3, 12, 8, S))
    for x in COLS: f.rect(x, 4, 2, 2, S + 6).rect(x, 6, 2, 5, N + 2)
    return f
def fan_unit():
    f = ring(casing(), 8, 8, 5.6, S); ring(f, 8, 8, 5.6, S + 2, 4.9)
    f.rect(7, 4, 2, 3, S + 5).rect(9, 7, 3, 2, S + 4).rect(7, 9, 2, 3, S + 4).rect(4, 7, 3, 2, S + 5).dots(S + 4, (9, 5), (10, 9), (6, 10), (5, 6))
    return f.rect(7, 7, 2, 2, S + 6)
def power_strip():
    f = bay(casing(), 4, 2, 8, 12)
    for y in (3, 7, 11): f.rect(5, y, 6, 3 if y < 11 else 2, S + 6).rect(5, y, 6, 1, S + 7).dots(S, (6, y + 1), (9, y + 1))
    return f
def item_display(): return bay(casing(), 3, 3, 10, 9)
def entangled_link():
    f = machine(P + 3)
    for d, c in ((4, P + 1), (3, P + 2)):
        for y in range(3, 11):
            for x in range(3, 13):
                if abs(x - 7.5) + abs(y - 6.5) <= d: f.p[y][x] = c
    return f.dots(P + 3, (7, 4), (6, 5), (7, 5), (5, 6))
def cryostat_side():
    f = bay(casing(), 4, 3, 8, 10).rect(5, 5, 6, 8, B + 2).rect(5, 5, 6, 1, B + 4).rect(5, 6, 1, 7, B + 3)
    for y in (4, 9): f.rect(4, y, 8, 1, S + 5)
    return f
def lithography_front(c=C + 2, core=B + 2, lamp=C + 3): return frame(machine(lamp), 4, 4, 8, 6, c).rect(6, 6, 4, 2, core)
def tape_library(): return cells(machine(), (4, 8), S + 6, C + 2)
def recovery_bench(): return frame(machine(C + 3), 4, 4, 8, 6, C + 2).rect(6, 4, 4, 1, S + 1).rect(6, 9, 4, 1, S + 1).rect(6, 6, 4, 2, T + 1)
def battery_bank(lit):
    """Four cells side by side. They light from the left as the bank fills."""
    f = strip(bay(casing(), 2, 3, 12, 8, S), N + 4 if lit else S + 3)
    for i, x in enumerate(COLS):
        c = N + 3 if i < lit else S + 3
        f.rect(x, 4, 2, 1, C + 3).rect(x, 5, 1, 5, c + 1).rect(x + 1, 5, 1, 5, c).rect(x, 10, 2, 1, S + 5)
    return f
def capacitor_shell():
    """Rolled steel with a band at either end."""
    f = Face(S + 5)
    for x in range(16): f.rect(x, 0, 1, 16, S + (7 if x < 6 else 6 if x < 10 else 5 if x < 13 else 4))
    for y in (1, 13): f.rect(0, y, 16, 1, S + 8).rect(0, y + 1, 16, 1, S + 2)
    return f
def capacitor_end():
    f = ring(Face(S + 3), 8, 8, 6, S + 6); ring(f, 8, 8, 5, S + 5)
    return f.rect(7, 4, 2, 8, S + 3).rect(4, 7, 8, 2, S + 3)
def capacitor_gauge(lit):
    f = Face(S + 1)
    for i in range(4): f.rect(0, 12 - i * 4, 16, 3, B + 3 if i < lit else S + 2).rect(0, 12 - i * 4, 16, 1, B + 4 if i < lit else S + 3)
    return f
def wifi_ap():
    f = Face(S + 8).rect(0, 15, 16, 1, S + 6).rect(15, 0, 1, 16, S + 6).rect(0, 0, 16, 1, S + 9)
    ring(f, 8, 8, 6, S + 6); ring(f, 8, 8, 5, S + 9); ring(f, 8, 8, 3, S + 7)
    return f.rect(7, 7, 2, 2, N + 4)
def dish_antenna():
    f = ring(Face(S + 2), 8, 8, 7.6, S + 5); ring(f, 8, 8, 6.6, S + 8); ring(f, 8, 8, 4.4, S + 7)
    return f.dots(S + 9, (4, 4), (5, 3), (3, 5)).rect(7, 7, 2, 2, C + 3).dots(C + 4, (7, 7)).dots(S + 4, (9, 9), (10, 10), (11, 11), (6, 9), (5, 10), (4, 11), (8, 6), (8, 5), (8, 4))
FACES = [case_front, nas_front, switch_8, switch_24, switch_48, router_front, power_injector, repeater, fabricator_front, lithography_front, rack_front, rack_side, patch_panel,
  battery_backup, fan_unit, power_strip, item_display, entangled_link, cryostat_side, tape_library, recovery_bench, wifi_ap, dish_antenna,
  machine_side, machine_top, capacitor_shell, capacitor_end]
LEVELS = [battery_bank, capacitor_gauge]           # drawn once for each number of lit bars
if __name__ == "__main__":
    for fn in FACES: fn().save(fn.__name__)
    for fn in LEVELS:
        for lit in range(5): fn(lit).save(f"{fn.__name__}_{lit}")
