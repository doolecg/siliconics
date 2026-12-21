"""Item icons traced by hand onto the 16x16 grid from the AI concept sheets. Runs after pixelize.py and replaces its muddier conversions."""
from PIL import Image
from blocks import INK, PAL, S, C, G, N, B, R, P, W, T, ring
from pixelize import PAL as RAMPS, PAL_LAB, RAMP, ROOT, darker, lab
import numpy as np
OUT = ROOT / "item"

def lighter(i): return i + 1 if i + 1 < len(RAMP) and RAMP[i + 1] == RAMP[i] else i

def _rim(ramp):
    """The darkest shade of a material, taken down to one even depth, so that an outline keeps the colour of what it goes round."""
    c = [int(v) for v in PAL[ramp]]; f = min(.9, 36 / (.3 * c[0] + .59 * c[1] + .11 * c[2]))
    return tuple(round(v * f) for v in c)
RIMS = {r: _rim(r) for r in sorted(set(RAMP))}; PALE = (36, 41, 52)      # bright steel takes a blue slate, dark steel near black
RAMP_OF = {tuple(int(v) for v in c): (RAMP[i], i) for i, c in enumerate(PAL[:len(RAMP)])}
def rim(rgb):
    if rgb not in RAMP_OF: return tuple(round(v * .25) for v in rgb)      # a tinted picture keeps its own tint
    ramp, i = RAMP_OF[rgb]
    return PALE if ramp == S and i >= S + 5 else RIMS[ramp]

def inked(im):
    """A dark line round the picture, in the colour of what it touches. Safe to run twice."""
    out = im.copy(); lines = {tuple(PAL[INK]), PALE, *RIMS.values()}
    solid = lambda x, y: 0 <= x < im.width and 0 <= y < im.height and im.getpixel((x, y))[3] and tuple(im.getpixel((x, y))[:3]) not in lines
    for y in range(im.height):
        for x in range(im.width):
            p = im.getpixel((x, y))
            if p[3] and tuple(p[:3]) not in lines: continue
            near = [tuple(im.getpixel((x + i, y + j))[:3]) for i, j in ((0, 1), (1, 0), (0, -1), (-1, 0)) if solid(x + i, y + j)]
            if near: out.putpixel((x, y), (*rim(near[0]), 255))
    return out

class Sprite:
    def __init__(self): self.p = [[None] * 16 for _ in range(16)]
    def rect(self, x, y, w, h, c):
        for j in range(max(0, y), min(16, y + h)):
            for i in range(max(0, x), min(16, x + w)): self.p[j][i] = c
        return self
    def dots(self, c, *xy):
        for x, y in xy: self.p[y][x] = c
        return self
    def bar(self, x, y, n, cols):
        """Diagonal bar rising to the right, one colour per step across its width."""
        for i in range(n):
            for k, c in enumerate(cols):
                u, v = x + i + (k + 1) // 2, y - i + k // 2
                if 0 <= u < 16 and 0 <= v < 16: self.p[v][u] = c
        return self
    def outline(self, steps=2):
        """A rim lit from the top left: one shade up on the open top and left, some shades down on the right and foot."""
        q = [r[:] for r in self.p]; on = lambda x, y: 0 <= x < 16 and 0 <= y < 16 and q[y][x] is not None
        for y in range(16):
            for x in range(16):
                if on(x, y) and not (on(x - 1, y) and on(x + 1, y) and on(x, y - 1) and on(x, y + 1)):
                    self.p[y][x] = darker(q[y][x], steps) if not on(x + 1, y) or not on(x, y + 1) else lighter(q[y][x])
        return self
    def save(self, name):
        im = Image.new("RGBA", (16, 16)); im.putdata([(0, 0, 0, 0) if c is None else (*map(int, PAL[c]), 255) for r in self.p for c in r]); inked(im).save(OUT / f"{name}.png", optimize=True)

# Pictures that no function here draws; they only take the outline.
PICTURES = ("conduit", "crimper", "rj45_plug")
def ink_pictures():
    for name in PICTURES: inked(Image.open(OUT / f"{name}.png").convert("RGBA")).save(OUT / f"{name}.png", optimize=True)

KEY = {c: i for i, c in enumerate("0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKL")}
def grid(text, x0=0, y0=0, onto=None):
    s = onto or Sprite()
    for y, row in enumerate(text.split()):
        for x, ch in enumerate(row):
            if ch != ".": s.p[y0 + y][x0 + x] = KEY[ch]
    return s

def cpu(): return grid(""".......m....... ......mom...... .....moiom..... ....mo787om.... ...mo78877om... ..mo7888777om.. .mo788877776om. mi78887777766im
 .ln777777766nl. ..ln7777766nl.. ...ln77766nl... ....ln766nl.... .....lninl..... ......lnl...... .......l.......""")
def ram(): return grid("mmmmmmmmmmmmmmmm mppppppppppppppm mo44o44oo44o44om mo32o32oo32o32om mn21n21nn21n21nm mnnnnnnnnnnnnnnm mjijijij.jijijim hhhhhhhh.hhhhhhh", 0, 4)
def gpu():
    s = Sprite().rect(2, 4, 14, 7, S + 4).rect(2, 4, 14, 1, S + 6).rect(2, 10, 14, 1, S + 2).rect(15, 4, 1, 7, S + 2).rect(3, 6, 2, 3, C + 3).rect(3, 8, 2, 1, C + 2)
    ring(s, 9.5, 7.5, 3, S)
    s.dots(S + 6, (9, 5), (9, 6), (11, 7), (10, 7), (9, 8), (9, 9), (7, 7), (8, 7)).dots(S + 8, (9, 7))
    return s.rect(13, 6, 1, 3, S + 2).rect(4, 11, 7, 1, G + 3).rect(4, 12, 7, 1, G + 1).rect(1, 2, 1, 12, S + 8).rect(0, 2, 1, 2, S + 8).rect(1, 13, 1, 1, S + 6).dots(S + 5, (1, 11), (0, 3))
def nic():
    s = Sprite().rect(2, 4, 12, 6, N + 3).rect(2, 4, 12, 1, N + 4).rect(2, 9, 12, 1, N + 1).rect(13, 4, 1, 6, N + 1).rect(8, 5, 4, 3, S + 2).rect(8, 5, 4, 1, S + 4)
    s.rect(2, 5, 4, 4, S + 8).rect(2, 8, 4, 1, S + 6).rect(3, 6, 2, 2, S)
    return s.rect(6, 10, 7, 1, G + 3).rect(6, 11, 7, 1, G + 1).rect(1, 2, 1, 12, S + 8).rect(0, 2, 1, 2, S + 8).dots(S + 6, (1, 13), (0, 3))
def nvme():
    s = Sprite().rect(0, 6, 16, 5, N + 3).rect(0, 6, 16, 1, N + 4).rect(0, 10, 16, 1, N + 1)
    return s.rect(0, 6, 2, 5, G + 3).rect(0, 10, 2, 1, G + 1).dots(G + 1, (0, 8)).rect(4, 7, 4, 3, S + 2).rect(4, 7, 4, 1, S + 4).rect(9, 7, 4, 3, S + 2).rect(9, 7, 4, 1, S + 4).dots(S + 8, (15, 8)).dots(N + 1, (15, 7), (15, 9))
def ssd():
    s = Sprite().rect(3, 1, 10, 13, S + 4).rect(4, 2, 8, 1, S + 6).rect(4, 3, 1, 10, S + 5).outline().rect(5, 4, 6, 5, C + 3).rect(5, 4, 6, 1, C + 4).rect(5, 8, 6, 1, C + 2)
    return s.rect(5, 14, 6, 1, G + 3).dots(G + 1, (6, 14), (8, 14), (10, 14)).dots(S + 7, (4, 11), (11, 11))
def hdd():
    s = Sprite().rect(3, 0, 10, 16, S + 7).outline(3).rect(4, 1, 8, 1, S + 8); ring(s, 8, 5.5, 4.1, S + 8); ring(s, 8, 5.5, 4.1, S + 6, 3.7)
    return s.dots(S + 9, (6, 3), (7, 3), (6, 4), (5, 5)).rect(7, 5, 2, 1, S + 5).rect(7, 6, 2, 1, S + 4).dots(S + 1, (5, 10), (5, 9), (6, 8), (6, 7)).rect(4, 11, 2, 1, S + 2).rect(4, 12, 8, 3, N + 2).rect(4, 12, 8, 1, N + 3).rect(8, 13, 3, 1, S + 1).dots(G + 3, (5, 13))
def cooler():
    s = Sprite().rect(1, 2, 14, 7, S + 2)
    for x in (1, 4, 7, 10, 13): s.rect(x, 1, 2, 9, S + 7).rect(x, 1, 1, 9, S + 8).rect(x, 1, 2, 1, S + 9).rect(x, 9, 2, 1, S + 5)
    return s.rect(3, 10, 2, 3, C + 3).rect(11, 10, 2, 3, C + 2).rect(4, 12, 8, 3, C + 3).rect(4, 12, 8, 1, C + 4).rect(4, 14, 8, 1, C + 1)
def motherboard():
    s = Sprite().rect(1, 1, 14, 14, N + 3).outline().rect(2, 2, 11, 1, N + 4)
    s.rect(1, 2, 3, 6, S + 4).rect(1, 2, 3, 1, S + 6).rect(1, 5, 3, 1, S + 2).rect(5, 3, 5, 5, S + 5).rect(6, 4, 3, 3, S + 8).dots(S + 9, (6, 4))
    return s.rect(11, 3, 1, 7, S + 1).rect(13, 3, 1, 7, S + 1).rect(3, 10, 7, 1, S + 1).rect(3, 12, 7, 1, S + 1).rect(3, 13, 7, 1, G + 2).rect(11, 12, 2, 2, S + 3).dots(G + 3, (5, 9), (9, 9), (12, 11))
def qpu():
    s = Sprite(); ring(s, 8, 8, 7.2, G + 2)
    for y in range(16):
        for x in range(16):
            if s.p[y][x] is not None and x + y < 11: s.p[y][x] = G + 3
    s.outline(1); s.rect(5, 5, 6, 6, S + 2).rect(6, 6, 4, 4, S + 4).rect(6, 6, 4, 1, S + 6)
    for x, y in ((7, 2), (7, 12), (2, 7), (12, 7)): s.rect(x, y, 2, 2, C + 3).dots(C + 4, (x, y)).dots(C + 1, (x + 1, y + 1))
    return s
def wafer():
    s = Sprite(); ring(s, 8, 8, 7.2, S + 6)
    for y in range(16):
        for x in range(16):
            if s.p[y][x] is not None:
                a, b = x // 2, y // 2; s.p[y][x] = (S + 8 if a + b in (5, 6) else S + 7) if (a + b) % 2 else (S + 7 if a + b in (5, 6) else S + 6)
    s.rect(0, 14, 16, 2, None); return s.outline(2)
def coil(r, hi, thick):
    s = Sprite()
    for y in range(16):
        for x in range(16):
            d = ((x + .5 - 7) ** 2 + (y + .5 - 7) ** 2) ** .5
            if 6.6 - thick < d <= 6.6:
                s.p[y][x] = r + hi - (d < 6.6 - thick / 2 and thick > 2) - (x + y > 15)
    s.outline(1)
    return s.rect(10, 11, 2, 2, r + hi - 1).rect(11, 11, 4, 4, S + 8).rect(11, 11, 4, 1, S + 9).rect(11, 14, 4, 1, S + 5).rect(12, 13, 3, 1, G + 3)
def cable_cat5e(): return coil(S, 7, 3.2)
def cable_cat6a(): return coil(B, 3, 3.2)
def cable_fibre(): return coil(T, 2, 2).rect(11, 11, 4, 4, B + 2).rect(11, 11, 4, 1, B + 3).rect(11, 14, 4, 1, B + 1).rect(13, 12, 2, 2, S + 8)
def rack_lead(): return coil(B, 4, 1.6).rect(0, 10, 4, 4, S + 8).rect(0, 10, 4, 1, S + 9).rect(0, 13, 4, 1, S + 5).rect(0, 12, 3, 1, G + 3)
def fibre_rack_lead(): return coil(T, 2, 1.3).rect(0, 10, 4, 4, B + 2).rect(0, 10, 4, 1, B + 3).rect(0, 13, 4, 1, B + 1).rect(11, 11, 4, 4, B + 2).rect(11, 11, 4, 1, B + 3).rect(11, 14, 4, 1, B + 1)
def power_cable():
    s = Sprite().bar(1, 13, 12, [S + 3, S + 4, S + 3, S + 2, S + 1])
    for i in (0, 1, 10, 11): s.bar(1 + i, 13 - i, 1, [C + 4, C + 5, C + 4, C + 3, C + 2])
    return [s.bar(1 + i, 13 - i, 1, [C + 3, C + 3, C + 3, C + 2, C + 1]) for i in (4, 7)][0]
def heavy_cable():
    s = Sprite().bar(1, 13, 12, [C + 4, C + 5, C + 4, C + 3, C + 2, C + 1])
    return s.rect(0, 11, 5, 5, S + 6).rect(0, 11, 5, 1, S + 8).rect(0, 15, 5, 1, S + 4).rect(1, 13, 2, 2, G + 3).rect(11, 0, 5, 5, S + 6).rect(11, 0, 5, 1, S + 8).rect(11, 4, 5, 1, S + 4).rect(13, 1, 2, 2, G + 3)
def sfp_transceiver():
    s = Sprite().rect(3, 5, 13, 6, S + 7).rect(3, 5, 13, 1, S + 9).outline().rect(4, 6, 8, 1, S + 8).rect(12, 7, 3, 2, S)
    return s.rect(0, 6, 3, 4, B + 3).rect(0, 6, 3, 1, B + 4).rect(0, 9, 3, 1, B + 1).rect(5, 11, 6, 1, G + 3).dots(G + 1, (6, 11), (8, 11), (10, 11))
def blank_card():
    s = Sprite().rect(3, 0, 10, 14, S + 3).dots(None, (12, 0), (11, 0), (12, 1)).rect(4, 1, 7, 1, S + 5).rect(4, 2, 1, 11, S + 4).outline(1).rect(5, 3, 6, 8, S + 6).rect(5, 3, 6, 1, S + 4)
    for x in (4, 6, 8, 10): s.rect(x, 13, 1, 2, G + 3).dots(G + 1, (x, 14))
    return s.rect(12, 13, 1, 1, S + 1)
def card(accent, glyph): return grid(glyph, 5, 4, blank_card().rect(5, 3, 6, 8, S + 1)).rect(4, 11, 8, 1, accent)
def item_card(): return card(C + 3, "...... GHHHHG GHHHHG EEiiEE GGiiGG GFFFFG EEEEEE")
def fluid_card(): return card(B + 3, "..uu.. ..uu.. .uutt. uvuttt uuttts ttttss .ssss.")
def gas_card(): return card(T + 2, "...... .LL... LLLLL. LLLKLL KLLKKK .KKK.. ......")
def power_card(): return card(G + 3, "...jj. ..jj.. .jj... jkkkk. ...jj. ..ii.. .ii...")
def redstone_card(): return card(R + 2, "..zz.. ..zy.. ..yy.. ..HG.. ..HG.. ..HG.. ..GF..")
def machine_card(): return card(C + 4, ".e..e. eddddd .d22c. .d22c. dccccb .b..b. ......".replace("eddddd", "eddddc"))
def world_card(): return card(N + 4, "...... pppppp oooopo GoGGoG GGHGGG GHGGHG FFFFFF")
def view_filter_card(): return card(P + 3, "...... 999998 .8887. ..87.. ..87.. ..87.. ......")
def module():
    s = Sprite().rect(2, 2, 12, 12, C + 3).rect(2, 2, 12, 1, C + 4).outline(1).rect(4, 4, 8, 8, S + 2).rect(4, 4, 8, 1, S + 1)
    for x in (0, 14):
        for y in (4, 10): s.rect(x, y, 2, 2, G + 3).rect(x, y + 1, 2, 1, G + 1)
    return s
def speed_module(): return grid("j..j.. jj.jj. .jj.jj jj.jj. j..j..".replace("jj. j..j..", "ii. i..i.."), 5, 6, module())
def stack_module(): return grid("8888.. 7777.. .8888. .7777. ..8888 ..7777", 5, 5, module())
def fuzzy_module(): return grid(".DD..D D..DD. ...... .CC..C C..CC.", 5, 6, module())
def filter_module(): return grid("999998 .8887. ..87.. ..87.. ..87..", 5, 6, module())
def network_chip():
    s = Sprite().rect(4, 4, 9, 9, S + 2).rect(4, 4, 9, 1, S + 4).rect(4, 5, 1, 8, S + 3).rect(12, 4, 1, 9, S + 1).rect(4, 12, 9, 1, S).rect(6, 6, 2, 2, C + 3)
    for k in (5, 8, 11): s.rect(k, 2, 1, 2, S + 8).rect(k, 13, 1, 2, S + 6).rect(2, k, 2, 1, S + 8).rect(13, k, 2, 1, S + 6)
    return s
def copper_wire():
    s = Sprite().rect(4, 4, 8, 9, C + 3)
    for i, c in enumerate((5, 4, 2, 4, 3, 2, 4, 3, 1)): s.rect(4, 4 + i, 8, 1, C + c)
    for x in (1, 12): s.rect(x, 2, 3, 13, W + 2).rect(x, 2, 3, 1, W + 3).rect(x, 2, 1, 13, W + 3).rect(x + 2, 3, 1, 12, W).rect(x, 14, 3, 1, W)
    return s
def insulation():
    s = Sprite().bar(3, 11, 9, [S + 5, S + 4, S + 3, S + 2]).bar(1, 13, 9, [S + 5, S + 4, S + 3, S + 2]).bar(5, 13, 9, [S + 5, S + 4, S + 3, S + 1])
    return s.rect(2, 11, 2, 2, S + 6).dots(S, (3, 12)).rect(1, 13, 2, 2, S + 6).dots(S, (2, 14)).rect(5, 13, 2, 2, S + 6).dots(S, (6, 14))
def glass_fibre():
    s = Sprite().bar(1, 12, 11, [T + 1, T + 2, S + 9, S + 9, T + 2, T + 1, T + 1, T])
    for i in (4, 5): s.bar(1 + i, 12 - i, 1, [C + 4, C + 4, C + 4, C + 3, C + 3, C + 2, C + 2, C + 1])
    return s
def psu():
    s = Sprite().rect(1, 2, 14, 12, S + 4).rect(1, 2, 14, 1, S + 6).outline()
    ring(s, 6, 8, 4.2, S); ring(s, 6, 8, 4.2, S + 2, 3.3)
    s.rect(5, 4, 2, 8, S + 5).rect(2, 7, 8, 2, S + 5).rect(5, 7, 2, 2, S + 8)
    return s.rect(11, 4, 3, 3, S + 1).dots(G + 3, (11, 5), (13, 5)).rect(11, 9, 3, 2, R + 2).rect(11, 9, 3, 1, R + 3)
def link_tool():
    s = Sprite().bar(1, 13, 6, [S + 5, S + 4, S + 3, S + 2]).bar(6, 8, 2, [C + 4, C + 4, C + 3, C + 2])
    s.rect(9, 1, 2, 5, S + 7).rect(9, 5, 5, 2, S + 6).rect(9, 1, 1, 5, S + 8).rect(13, 5, 2, 2, S + 5)
    return s.rect(12, 1, 3, 3, P + 2).dots(P + 3, (12, 1), (13, 1), (12, 2)).dots(P, (14, 3)).dots(S + 5, (11, 4))
def backup_tape():
    s = Sprite().rect(1, 3, 14, 10, S + 3).rect(1, 3, 14, 1, S + 5).outline().rect(3, 4, 10, 2, W + 4).rect(3, 5, 10, 1, W + 3).rect(3, 7, 10, 4, S + 1)
    for x in (4, 9): s.rect(x, 7, 3, 4, W + 1).rect(x + 1, 8, 1, 2, S + 8)
    return s.rect(3, 11, 10, 1, C + 3)
def cable_tester():
    s = Sprite().rect(4, 0, 8, 13, S + 4).rect(5, 1, 6, 1, S + 6).outline().rect(5, 2, 6, 4, S + 1).rect(5, 3, 6, 3, N + 4).rect(6, 4, 3, 1, N + 2)
    return s.rect(6, 7, 4, 4, C + 3).rect(6, 7, 3, 1, C + 4).rect(7, 10, 3, 1, C + 1).dots(S + 4, (6, 7), (9, 7), (6, 10), (9, 10)).dots(S + 9, (8, 8)).rect(5, 13, 1, 3, R + 1).rect(10, 13, 1, 3, S + 1)
def portable_terminal():
    s = Sprite().rect(3, 0, 10, 16, S + 4).rect(4, 1, 8, 1, S + 6).outline().rect(4, 2, 8, 9, INK).rect(5, 3, 6, 7, S)
    s.rect(5, 3, 6, 1, T + 1).rect(5, 3, 2, 1, T + 2)
    s.rect(5, 5, 2, 2, T + 2).rect(8, 5, 2, 2, S + 9).rect(5, 8, 2, 2, B + 4).rect(8, 8, 2, 2, T + 2)
    return s.rect(7, 12, 2, 2, C + 3).rect(7, 12, 2, 1, C + 4).dots(N + 4, (5, 13))
def cable_cover(): return Sprite().rect(1, 1, 14, 14, S + 4).outline().rect(3, 3, 10, 10, S + 7).rect(3, 3, 10, 1, S + 8).rect(3, 12, 10, 1, S + 5).dots(S + 6, (6, 6), (9, 8), (5, 10), (10, 5)).dots(S + 9, (2, 2), (13, 2), (2, 13), (13, 13))
def card_holder():
    """A dark case with the tops of three cards standing in it and a copper clasp."""
    s = Sprite()
    for x, c in ((3, C + 3), (7, B + 3), (11, N + 3)): s.rect(x, 1, 3, 6, S + 7).rect(x, 1, 3, 1, S + 9).rect(x, 3, 3, 1, c)
    s.rect(1, 6, 14, 9, S + 3).rect(1, 6, 14, 1, S + 5).rect(1, 7, 1, 7, S + 4).rect(14, 7, 1, 8, S + 1).rect(2, 14, 13, 1, S + 1).rect(2, 9, 12, 1, S + 2)
    return s.rect(6, 8, 4, 4, C + 2).rect(6, 8, 4, 1, C + 4).rect(6, 11, 4, 1, C + 1).rect(7, 9, 2, 1, S + 1).dots(S + 5, (3, 12), (12, 12))
def stick(band):
    """A USB stick standing on its end: steel plug, dark body with a coloured band, and a small screen."""
    s = Sprite().rect(5, 1, 6, 4, S + 7).rect(5, 1, 6, 1, S + 9).rect(10, 2, 1, 3, S + 5).dots(S + 1, (6, 3), (9, 3))
    s.rect(4, 5, 8, 10, S + 3).rect(4, 5, 8, 1, S + 5).rect(4, 6, 1, 9, S + 4).rect(11, 6, 1, 9, S + 1).rect(5, 14, 7, 1, S + 1)
    return s.rect(4, 6, 8, 1, band + 1).rect(4, 7, 8, 1, band - 1).rect(5, 9, 6, 4, S)
def recipe_stick(): return stick(C + 3).rect(5, 13, 6, 1, S + 2)
def recipe_stick_written():
    """The same with a lit screen: a small grid and what it makes."""
    s = stick(C + 3).rect(5, 9, 6, 4, T)
    return s.dots(T + 2, (6, 10), (7, 10), (6, 11), (7, 11)).rect(9, 10, 1, 2, G + 4).dots(N + 4, (10, 13))
def config_stick(): return stick(B + 3).dots(S + 6, (6, 10), (8, 10), (9, 10)).dots(B + 4, (7, 10), (9, 11)).dots(S + 6, (6, 11), (7, 11), (8, 11))
def recipe_file():
    """A page with a folded corner and a recipe on it."""
    s = Sprite().rect(3, 1, 10, 14, S + 8).rect(3, 1, 7, 1, S + 9).rect(3, 14, 10, 1, S + 6).rect(10, 1, 3, 3, None).dots(S + 6, (10, 1), (10, 2), (11, 2), (10, 3), (11, 3), (12, 3))
    for y in (5, 7, 9):
        for x in (4, 6, 8): s.dots(C + 3, (x, y))
    return s.rect(10, 6, 2, 3, G + 3).rect(4, 11, 8, 1, B + 2).rect(4, 13, 5, 1, B + 2)
def wall_plate(): return Sprite().rect(2, 1, 12, 14, S + 8).rect(3, 2, 10, 1, S + 9).outline().rect(4, 5, 8, 6, S + 4).rect(5, 6, 6, 4, S).rect(5, 9, 6, 1, G + 3).dots(G + 1, (6, 9), (8, 9), (10, 9)).rect(7, 3, 2, 1, S + 5).rect(7, 12, 2, 1, S + 5)

def disk(window, foot):
    """A quantum disk: a steel cartridge with a round window on to what it holds."""
    s = Sprite().rect(1, 1, 14, 14, S + 4).rect(1, 13, 2, 2, None).outline().rect(2, 2, 12, 1, S + 6)
    ring(s, 8, 7, 5, S + 1); ring(s, 8, 7, 4.3, window)
    return s.rect(5, 13, 6, 1, foot)
def world_disk(): return disk(INK, P + 3).rect(5, 8, 6, 2, N + 2).rect(6, 10, 4, 1, W + 2).rect(5, 7, 2, 1, N + 3).rect(9, 6, 2, 2, N + 3).rect(7, 7, 2, 1, N + 3).dots(G + 4, (6, 4)).dots(P + 3, (10, 4), (8, 5))
def ore_disk(): return disk(S + 3, C + 3).dots(S + 4, (5, 5), (9, 4), (11, 7), (6, 9)).rect(5, 6, 2, 2, C + 3).dots(C + 4, (5, 6)).rect(9, 5, 2, 1, G + 3).dots(G + 4, (9, 5)).rect(8, 8, 2, 2, B + 3).dots(B + 4, (8, 8)).dots(G + 2, (10, 6))
def fluid_disk(): return disk(S + 1, B + 3).rect(8, 3, 1, 1, B + 4).rect(7, 4, 2, 2, B + 4).rect(6, 6, 4, 4, B + 3).rect(6, 6, 1, 3, B + 4).rect(7, 10, 2, 1, B + 2).rect(9, 7, 1, 3, B + 2)
HAND = [cpu, ram, gpu, nic, nvme, ssd, hdd, cooler, motherboard, qpu, wafer, cable_cat5e, cable_cat6a, cable_fibre, rack_lead, fibre_rack_lead, power_cable, heavy_cable, sfp_transceiver, blank_card, item_card, fluid_card, gas_card,
  power_card, redstone_card, machine_card, world_card, view_filter_card, module, speed_module, stack_module, fuzzy_module, filter_module, network_chip, copper_wire, insulation, glass_fibre,
  psu, link_tool, backup_tape, cable_tester, portable_terminal, card_holder, cable_cover, wall_plate,
  recipe_stick, recipe_stick_written, config_stick, recipe_file, world_disk, ore_disk, fluid_disk]

if __name__ == "__main__":
    for fn in HAND: fn().save(fn.__name__)
    ink_pictures()
