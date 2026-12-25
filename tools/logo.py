"""Draw the mod's logos on a coarse pixel grid: CurseForge icon, wide title, in-game logo and the sheet of options."""
from pathlib import Path
from PIL import Image, ImageDraw
from pixelize import PAL

ROOT = Path(__file__).resolve().parent.parent
N = 50                      # icon grid; the 400 px icon is this scaled 8 times
SCALE = 8
S, C, G, NG, B, R, P, W, T = 0, 10, 16, 21, 27, 32, 36, 40, 45   # ramp starts, as in blocks.py
INK = (10, 11, 13, 255)
CLEAR = (0, 0, 0, 0)

def col(i): return (*(int(v) for v in PAL[i]), 255)

def canvas(w=N, h=N, fill=CLEAR): return Image.new("RGBA", (w, h), fill)

def put(im, x, y, c):
    if 0 <= x < im.width and 0 <= y < im.height: im.putpixel((x, y), col(c) if isinstance(c, int) else c)

def rect(im, x, y, w, h, c):
    for j in range(y, y + h):
        for i in range(x, x + w): put(im, i, j, c)

def outline(im, c=INK):
    """One cell of ink round everything opaque, so the subject separates from any background."""
    out = im.copy(); a = im.getchannel("A").load()
    for y in range(im.height):
        for x in range(im.width):
            if not a[x, y] and any(0 <= x + i < im.width and 0 <= y + j < im.height and a[x + i, y + j] for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1))): out.putpixel((x, y), c)
    return out

def backdrop(traces=()):
    """Dark board filling the square; traces are (colour, points) polylines running off it."""
    im = canvas(fill=col(S))
    for y in range(2, N, 4):
        for x in range(2, N, 4): put(im, x, y, S + 1)
    d = ImageDraw.Draw(im)
    for c, pts in traces:
        d.line(pts, fill=col(c))
        x, y = pts[-1]
        if 0 < x < N - 1 and 0 < y < N - 1: rect(im, x - 1, y - 1, 2, 2, col(c + 1))
    return im

def onto(bg, fg):
    out = bg.copy(); out.alpha_composite(fg); return out

# ---------------------------------------------------------------- isometric helpers

def face(w, h, fill):
    return [[fill] * w for _ in range(h)]

def fill(f, x, y, w, h, c):
    for j in range(y, y + h):
        for i in range(x, x + w): f[j][i] = c

def box(im, cx, top, a, h, ftop, fleft, fright):
    """2:1 isometric box: footprint a by a texels, h cells tall. (cx, top) is the back corner of the lid."""
    for y in range(N):
        for x in range(N):
            dx, dy = x + .5 - cx, y + .5 - top
            u, v = dy + dx / 2, dy - dx / 2
            if 0 <= u < a and 0 <= v < a: put(im, x, y, ftop[int(v)][int(u)]); continue
            if -a <= dx < 0:
                s = dx + a; t = dy - (a / 2 + s / 2)
                if 0 <= t < h: put(im, x, y, fleft[int(t)][int(s)])
            elif 0 <= dx < a:
                t = dy - (a - dx / 2)
                if 0 <= t < h: put(im, x, y, fright[int(t)][int(dx)])

# ---------------------------------------------------------------- idea 1: processor block

# The colours of the blocks' netherite steel, orange and violet, which the ramps of blocks.py do not hold.
def tone(h): return (*(int(h[i:i + 2], 16) for i in (0, 2, 4)), 255)
EDGE, *STEEL = map(tone, ("0b0c0e", "171619", "232226", "2f2d33", "3d3b42", "4d4a53", "5f5c66", "8a8794", "b4b2bd", "dcdbe3"))
ORANGE = [*map(tone, ("6e320f", "a84e16", "da7420", "f29e38", "ffcf7a"))]
VIOLET = [*map(tone, ("3f2b5c", "5d4482", "8a68b8", "b99be0", "f3eaff"))]
LIGHTS = [*map(tone, ("3cc44b", "f29e38", "5aa9e6"))]

def bolts(f, w, h, light, dark):
    for x in (0, w - 2):
        for y in (0, h - 2): fill(f, x, y, 2, 2, light); f[y + 1][x + 1] = dark

def die_lid():
    f = face(22, 22, STEEL[6])
    fill(f, 0, 0, 22, 1, STEEL[8]); fill(f, 0, 0, 1, 22, STEEL[8])             # lit back edges
    fill(f, 21, 1, 1, 21, STEEL[5]); fill(f, 1, 21, 21, 1, STEEL[5])
    bolts(f, 22, 22, STEEL[8], STEEL[6])
    fill(f, 2, 2, 18, 18, STEEL[1]); fill(f, 2, 2, 18, 1, STEEL[0]); fill(f, 2, 2, 1, 18, STEEL[0])
    for i in (5, 10, 15):                                                      # contacts from the package to the die
        for x, y, w, h in ((i, 3, 2, 3), (i, 16, 2, 3), (3, i, 3, 2), (16, i, 3, 2)): fill(f, x, y, w, h, ORANGE[2])
        fill(f, i, 3, 2, 1, ORANGE[3]); fill(f, 3, i, 1, 2, ORANGE[3])
    return f

def die_core():
    """The glowing die, standing proud of the package: flat rings, no soft glow."""
    f = face(10, 10, VIOLET[2])
    fill(f, 0, 0, 10, 1, VIOLET[3]); fill(f, 0, 0, 1, 10, VIOLET[3])
    fill(f, 2, 2, 6, 6, VIOLET[3]); fill(f, 3, 3, 4, 4, VIOLET[4])
    return f

def casing(light, body, dark, plate):
    """A machine's wall: a bolted steel frame round a darker plate. The orange strip at its top is the caller's."""
    f = face(22, 15, body)
    fill(f, 0, 0, 22, 1, light); fill(f, 0, 14, 22, 1, dark); fill(f, 0, 0, 1, 15, light)
    bolts(f, 22, 15, light, dark)
    fill(f, 2, 2, 18, 11, plate); fill(f, 2, 2, 18, 1, EDGE)
    return f

def left_side():
    f = casing(STEEL[7], STEEL[5], STEEL[3], STEEL[3])
    fill(f, 6, 0, 10, 1, ORANGE[2]); fill(f, 6, 1, 10, 1, ORANGE[1]); fill(f, 9, 0, 4, 1, ORANGE[4])
    for x, y, w, h in ((4, 3, 2, 3), (4, 5, 6, 2), (8, 5, 2, 5), (13, 3, 2, 4), (13, 6, 6, 2), (17, 6, 2, 4)): fill(f, x, y, w, h, ORANGE[2])
    for x, y in ((8, 10), (17, 10)): fill(f, x, y, 2, 2, ORANGE[4])
    return f

def right_side():
    f = casing(STEEL[5], STEEL[4], STEEL[2], STEEL[2])
    fill(f, 6, 0, 10, 1, ORANGE[1]); fill(f, 6, 1, 10, 1, ORANGE[0])
    for y in (3, 6, 9): fill(f, 3, y, 11, 2, EDGE); fill(f, 3, y + 2, 11, 1, STEEL[4])
    fill(f, 15, 3, 4, 9, STEEL[0])
    for y, c in zip((3, 6, 9), LIGHTS): fill(f, 16, y, 2, 2, c)
    return f

def pins(im, cx, top, a, h):
    """Three orange legs under each front edge, lit on the left face and shaded on the right."""
    for s in (3, 10, 17):
        for k in (0, 1):
            y = int(top + h + a / 2 + (s + k) / 2)
            x = cx - a + s + k
            rect(im, x, y, 1, 4, ORANGE[3 - k]); rect(im, x - 2, y + 3, 2, 2, ORANGE[3 - k])
            x = cx + a - 1 - s - k
            rect(im, x, y, 1, 4, ORANGE[2 - k]); rect(im, x + 1, y + 3, 2, 2, ORANGE[2 - k])

def idea_die():
    im = canvas()
    pins(im, 25, 4, 22, 15)
    box(im, 25, 4, 22, 15, die_lid(), left_side(), right_side())
    for y in range(26, 41): put(im, 25, y, STEEL[7])                           # front corner catches the light
    core = canvas()
    box(core, 25, 7, 10, 3, die_core(), face(10, 3, VIOLET[1]), face(10, 3, VIOLET[0]))
    im.alpha_composite(outline(core, EDGE))
    left = [(C + 2, [(4, 36), (4, 39), (1, 42), (1, 49)]), (G + 1, [(11, 40), (11, 42), (8, 45), (8, 49)]), (C + 2, [(18, 43), (18, 45), (16, 47), (16, 49)])]
    bg = backdrop(left + [(c, [(N - 1 - x, y) for x, y in pts]) for c, pts in left]
                  + [(B + 2, [(7, 12), (3, 10), (3, 0)]), (NG + 2, [(42, 12), (46, 10), (46, 0)])])
    return bg, outline(im, EDGE)

# ---------------------------------------------------------------- idea 2: crystal becoming a chip

def idea_crystal():
    im = canvas(); d = ImageDraw.Draw(im)
    facets = [([(25, 2), (13, 13), (19, 16)], S + 8), ([(25, 2), (19, 16), (31, 16)], S + 9), ([(25, 2), (31, 16), (37, 13)], B + 4),
              ([(13, 13), (19, 16), (19, 27), (13, 27)], S + 7), ([(19, 16), (31, 16), (31, 27), (19, 27)], B + 4), ([(31, 16), (37, 13), (37, 27), (31, 27)], B + 2)]
    for pts, c in facets: d.polygon(pts, fill=col(c))
    d.line([(20, 17), (20, 25)], fill=col(S + 9)); d.line([(25, 3), (20, 15)], fill=col(S + 9))
    for x, h in ((13, 3), (17, 1), (21, 4), (25, 2), (29, 4), (33, 1)): rect(im, x, 27, 4, h, S + 3)   # ragged change-over
    rect(im, 11, 29, 28, 15, S + 3); rect(im, 11, 29, 28, 1, S + 6); rect(im, 37, 30, 2, 14, S + 2); rect(im, 11, 42, 28, 2, S + 1)
    for x, h in ((13, 2), (21, 3), (29, 3)): rect(im, x, 29, 4, h, B + 2)
    rect(im, 17, 33, 16, 7, INK); rect(im, 19, 35, 12, 3, P + 2); rect(im, 22, 36, 6, 1, P + 3)
    for y in (31, 36, 41):
        rect(im, 6, y, 5, 2, G + 3); rect(im, 39, y, 5, 2, G + 2)
    for x in (14, 21, 28, 35): rect(im, x, 44, 2, 4, G + 2)
    return backdrop(), outline(im)

# ---------------------------------------------------------------- idea 3: rack monolith

def rack_front():
    f = face(17, 30, S + 3)
    fill(f, 0, 0, 17, 1, S + 7); fill(f, 0, 0, 1, 30, S + 6)
    for n, y in enumerate(range(2, 29, 4)):
        fill(f, 2, y, 13, 3, INK); fill(f, 2, y, 13, 1, S + 2)
        fill(f, 3, y + 1, 5, 1, S + 5)
        for i, x in enumerate((10, 12)): f[y + 1][x] = (NG + 4, G + 3, B + 4, P + 3)[(n * 3 + i) % 4]
    return f

def rack_side():
    f = face(17, 30, S + 2)
    for y in range(3, 27, 2): fill(f, 3, y, 11, 1, INK)
    fill(f, 0, 0, 17, 1, S + 5)
    return f

def idea_rack():
    im = canvas()
    lid = face(17, 17, S + 6); fill(lid, 0, 0, 17, 1, S + 8); fill(lid, 0, 0, 1, 17, S + 8); fill(lid, 4, 4, 9, 9, S + 3)
    box(im, 25, 2, 17, 30, lid, rack_front(), rack_side())
    d = ImageDraw.Draw(im)
    for c, pts in ((B + 3, [(13, 37), (8, 39), (8, 46), (0, 46)]), (G + 3, [(19, 40), (15, 43), (15, 49)]), (R + 2, [(38, 36), (43, 38), (43, 45), (49, 45)])):
        d.line(pts, fill=col(c), width=2)
    return backdrop(), outline(im)

# ---------------------------------------------------------------- idea 4: the element as a chip

def idea_element():
    im = canvas()
    for i in range(13, 37, 6):
        rect(im, i, 2, 3, 6, G + 3); rect(im, i, 42, 3, 6, G + 2); rect(im, 2, i, 6, 3, G + 3); rect(im, 42, i, 6, 3, G + 2)
    rect(im, 7, 7, 36, 36, S + 4); rect(im, 7, 7, 36, 2, S + 7); rect(im, 7, 7, 2, 36, S + 6); rect(im, 41, 9, 2, 34, S + 2); rect(im, 9, 41, 34, 2, S + 2)
    rect(im, 11, 11, 28, 28, INK)
    for y, row in enumerate(("0111110..00", "1111111..11", "1100000..11", "1100000....", "1111110..11", "0111111..11", "0000011..11", "0000011..11", "1111111..11", "0111110..11")):
        for x, ch in enumerate(row):
            if ch == "1": rect(im, 14 + x * 2, 15 + y * 2, 2, 2, P + 3 if y < 5 else P + 2)
    rect(im, 12, 12, 2, 2, NG + 4)
    return backdrop(), outline(im)

IDEAS = {"processor block": idea_die, "crystal to chip": idea_crystal, "rack monolith": idea_rack, "element chip": idea_element}
CHOSEN = idea_die

# ---------------------------------------------------------------- title lettering

H = 18

def glyph(width, bars, cuts=()):
    g = [[False] * width for _ in range(H)]
    for x, y, w, h in bars:
        for j in range(y, y + h):
            for i in range(x, x + w): g[j][i] = True
    for x, y in cuts: g[y][x] = False
    return g

def corner(x, y, sx, sy):
    """A two-cell chamfer whose outermost cell is at (x, y)."""
    return ((x, y), (x + sx, y), (x, y + sy))

LETTERS = {
    "S": glyph(11, [(0, 0, 11, 4), (0, 0, 4, 11), (0, 7, 11, 4), (7, 7, 4, 11), (0, 14, 11, 4)], corner(0, 0, 1, 1) + corner(0, 10, 1, -1) + corner(10, 7, -1, 1) + corner(10, 17, -1, -1) + ((0, 17), (10, 0))),
    "I": glyph(5, [(0, 0, 5, 18)]),
    "L": glyph(10, [(0, 0, 4, 18), (0, 14, 10, 4)], ((9, 14),)),
    "C": glyph(11, [(0, 0, 11, 4), (0, 0, 4, 18), (0, 14, 11, 4), (7, 0, 4, 5), (7, 13, 4, 5)], corner(0, 0, 1, 1) + corner(0, 17, 1, -1) + corner(10, 0, -1, 1) + corner(10, 17, -1, -1)),
    "O": glyph(12, [(0, 0, 12, 4), (0, 0, 4, 18), (8, 0, 4, 18), (0, 14, 12, 4)], corner(0, 0, 1, 1) + corner(0, 17, 1, -1) + corner(11, 0, -1, 1) + corner(11, 17, -1, -1)),
    "N": glyph(12, [(0, 0, 4, 18), (8, 0, 4, 18)] + [(3 + i, 2 + i * 2, 3, 5) for i in range(4)]),
    "A": glyph(12, [(0, 0, 12, 4), (0, 0, 4, 18), (8, 0, 4, 18), (0, 9, 12, 4)], corner(0, 0, 1, 1) + corner(11, 0, -1, 1)),
    "G": glyph(12, [(0, 0, 12, 4), (0, 0, 4, 18), (0, 14, 12, 4), (8, 8, 4, 10), (6, 8, 6, 4), (8, 0, 4, 5)], corner(0, 0, 1, 1) + corner(0, 17, 1, -1) + corner(11, 0, -1, 1) + corner(11, 17, -1, -1)),
    "E": glyph(10, [(0, 0, 10, 4), (0, 0, 4, 18), (0, 7, 8, 4), (0, 14, 10, 4)]),
    "R": glyph(12, [(0, 0, 12, 4), (0, 0, 4, 18), (8, 0, 4, 11), (0, 8, 12, 4), (8, 11, 4, 7)], corner(11, 0, -1, 1) + ((11, 10),)),
}

def word(text, bands, side, foot, gap=2):
    """Bevelled letters. bands: colours for highlight, upper face, lower face, shaded edge. side and foot: the depth below."""
    w = sum(len(LETTERS[c][0]) for c in text) + gap * (len(text) - 1)
    im = canvas(w + 2, H + 5); x0 = 1
    for ch in text:
        g = LETTERS[ch]; gw = len(g[0])
        on = lambda i, j: 0 <= i < gw and 0 <= j < H and g[j][i]
        for d in (3, 2, 1):
            for j in range(H):
                for i in range(gw):
                    if g[j][i]: put(im, x0 + i, 1 + j + d, side if d < 3 else foot)
        for j in range(H):
            for i in range(gw):
                if not g[j][i]: continue
                c = bands[1] if j < 9 else bands[2]
                if not on(i, j - 1) or not on(i - 1, j): c = bands[0]
                elif not on(i, j + 1) or not on(i + 1, j): c = bands[3]
                put(im, x0 + i, 1 + j, c)
        x0 += gw + gap
    return outline(im, EDGE)

def run(im, x0, x1, y, tones):
    """A cable between two steel plugs."""
    for i, c in enumerate(tones): rect(im, x0, y + i, x1 - x0, 1, c)
    for x in (x0, x1 - 4): rect(im, x, y - 1, 4, 5, STEEL[5]); rect(im, x, y - 1, 4, 1, STEEL[7]); rect(im, x, y + 3, 4, 1, STEEL[3])

def wide():
    """Emblem beside SILICONICS on one line, steel then orange, with a cable above and below. 170 by 50 cells."""
    im = canvas(170, N)
    steel = word("SILICON", (STEEL[8], STEEL[7], tone("9a98a6"), STEEL[6]), STEEL[4], STEEL[3])
    orange = word("ICS", (ORANGE[4], ORANGE[3], ORANGE[2], tone("c4631a")), ORANGE[1], ORANGE[0])
    tx, top = 54, 13
    right = tx + steel.width + orange.width
    runs = canvas(170, N)
    run(runs, tx + 1, right - 1, 5, VIOLET[3:0:-1]); run(runs, tx + 1, right - 1, 41, ORANGE[3:0:-1])
    im.alpha_composite(outline(runs, EDGE))
    im.alpha_composite(steel, (tx, top)); im.alpha_composite(orange, (tx + steel.width, top))
    _, emblem = CHOSEN()
    im.alpha_composite(emblem, (1, 0))
    return im

# ---------------------------------------------------------------- outputs

def up(im, k=SCALE): return im.resize((im.width * k, im.height * k), Image.NEAREST)

def save(im, path):
    path = ROOT / path; path.parent.mkdir(parents=True, exist_ok=True); im.save(path, optimize=True)
    print(f"{path.relative_to(ROOT).as_posix()}: {im.width} x {im.height}, {path.stat().st_size} bytes")

def options():
    pad = 24; cell = N * SCALE
    sheet = Image.new("RGB", (pad + len(IDEAS) * (cell + pad), cell + 64 + pad * 4), (110, 114, 122))
    d = ImageDraw.Draw(sheet)
    for n, (name, fn) in enumerate(IDEAS.items()):
        icon = up(onto(*fn())); x = pad + n * (cell + pad)
        sheet.paste(icon, (x, pad))
        sheet.paste(icon.resize((64, 64), Image.LANCZOS), (x, cell + pad * 2))
        d.text((x + 76, cell + pad * 2 + 26), f"{n + 1}. {name}", fill=(255, 255, 255))
    return sheet

if __name__ == "__main__":
    save(up(CHOSEN()[1]), "docs/store/logo.png")           # the emblem alone, as it stands in the title
    title = wide()
    save(up(title), "docs/store/logo_wide.png")
    save(title, "textures/gui/logo.png")
    save(options(), "docs/store/logo_options.png")
