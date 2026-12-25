"""Generate textures/gui/widgets.png with widgets.json, and textures/gui/wallpaper.png, in the style of docs/STYLE_LANGUAGE.md: dark netherite casings, hopper iron, warm orange and green lights."""
import json
import math
from pathlib import Path
from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "textures" / "gui"


def rgba(hex_str, a=255):
    h = hex_str.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


# The palette of docs/STYLE_LANGUAGE.md, and the few tones only screens need
INK = rgba("#0b0c0e")
N0, N1, N2, N3, N4, N5, N6 = map(rgba, ("#171619", "#232226", "#2f2d33", "#3d3b42", "#4d4a53", "#5f5c66", "#73707b"))
H1, H2, H3, H4 = map(rgba, ("#282b30", "#393e45", "#4d535c", "#656c77"))
O0, O1, O2, O3 = map(rgba, ("#6e320f", "#a84e16", "#da7420", "#f29e38"))
G0, G1, G2, G3 = map(rgba, ("#16331b", "#226e2e", "#3cc44b", "#8cff86"))
Q0, Q1, Q2, Q3 = map(rgba, ("#3f2b5c", "#7a5ca3", "#b99be0", "#d5c0f2"))
RED_D, RED_L, RED, RED_H = map(rgba, ("#4a2322", "#8e2c28", "#e0605a", "#eb8f8a"))
CYAN_L, CYAN, CYAN_H = map(rgba, ("#3878ab", "#5aa9e6", "#8cc5f0"))
FIRE = list(map(rgba, ("#5e1c0a", "#a83810", "#df6416", "#f69924", "#fde054", "#fff8b8")))
TEXT, DIM = map(rgba, ("#eceff1", "#a9b1b9"))
GOLD_H, GOLD, GOLD_L = map(rgba, ("#f3dc8c", "#dcb754", "#b98f34"))
PCB_D, PCB_0, PCB_1, PCB_2, SILK = map(rgba, ("#0d1d16", "#122e21", "#163526", "#1d4331", "#9fd0b5"))
TEAL = rgba("#7cbcb6")


class Canvas:
    def __init__(self, w=256, h=256):
        self.w, self.h = w, h
        self.im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        self.px = self.im.load()
        self.regions = {}

    def rect(self, x, y, w, h, col):
        for j in range(y, y + h):
            for i in range(x, x + w):
                self.px[i, j] = col

    def frame(self, x, y, w, h, top_left, bot_right):
        self.rect(x, y, w, 1, top_left)
        self.rect(x, y, 1, h, top_left)
        self.rect(x, y + h - 1, w, 1, bot_right)
        self.rect(x + w - 1, y, 1, h, bot_right)

    def reg(self, name, x, y, w, h, border=None):
        entry = {"x": x, "y": y, "w": w, "h": h}
        if border is not None:
            entry["border"] = border
        for other, r in self.regions.items():
            assert x >= r["x"] + r["w"] or r["x"] >= x + w or y >= r["y"] + r["h"] or r["y"] >= y + h, f"{name} lies over {other}"
        self.regions[name] = entry

    def raised(self, x, y, w, h, rim, face, foot, edge=N0):
        """A raised plate: dark edge, lit rim along the top and left, a flat face and a two pixel foot."""
        self.rect(x, y, w, h, edge)
        self.rect(x + 1, y + 1, w - 2, h - 2, face)
        self.rect(x + w - 2, y + 1, 1, h - 2, foot)
        self.rect(x + 1, y + h - 3, w - 2, 2, foot)
        self.rect(x + 1, y + 1, w - 2, 1, rim)
        self.rect(x + 1, y + 1, 1, h - 3, rim)

    def pressed(self, x, y, w, h, line):
        """A plate pushed into the casing. The line round it tells a chosen button from one held down."""
        self.rect(x, y, w, h, N0)
        self.frame(x + 1, y + 1, w - 2, h - 2, line, line)

    def draw_icon(self, name, x0, y0, rows, palette, size=12):
        assert len(rows) == size and all(len(r) == size for r in rows), f"{name}: must be {size}x{size}"
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch != ".":
                    self.px[x0 + i, y0 + j] = palette[ch]
                elif any(0 <= i + a < size and 0 <= j + b < size and rows[j + b][i + a] not in ".K" for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    self.px[x0 + i, y0 + j] = INK
        self.reg(name, x0, y0, size, size)

    def save(self):
        OUT.mkdir(parents=True, exist_ok=True)
        self.im.save(OUT / "widgets.png", optimize=True)
        meta = {"texture": "siliconics:textures/gui/widgets.png", "width": self.w, "height": self.h, "regions": self.regions}
        (OUT / "widgets.json").write_text(json.dumps(meta, indent=2) + "\n", encoding="utf-8")


def diagrams(c):
    """The machines at work. Each picture is drawn twice, cold and lit, and the screen uncovers the lit one as the work goes on."""
    def pair(name, places, w, h, paint):
        for (x0, y0), state in zip(places, ("_empty", "_full")):
            lit = state == "_full"

            def box(x, y, bw, bh, col):
                c.rect(x0 + x, y0 + y, bw, bh, col)

            def plate(x, y, bw, bh, rim, face, foot):
                c.raised(x0 + x, y0 + y, bw, bh, rim, face, foot, INK)

            def line(*points, hot=(O2, O1)):
                """A channel cut in the casing, two pixels wide inside an ink edge."""
                runs = [(min(a[0], b[0]), min(a[1], b[1]), abs(a[0] - b[0]) + 2, abs(a[1] - b[1]) + 2) for a, b in zip(points, points[1:])]
                for x, y, bw, bh in runs:
                    box(max(0, x - 1), max(0, y - 1), min(w, x + bw + 1) - max(0, x - 1), min(h, y + bh + 1) - max(0, y - 1), INK)
                for x, y, bw, bh in runs:
                    box(x, y, bw, bh, hot[0] if lit else N3)
                    if bh == 2:
                        box(x, y + 1, bw, 1, hot[1] if lit else N1)

            paint(box, plate, line, lit)
            c.reg(name + state, x0, y0, w, h)

    violet = (Q2, Q1)

    def disc(box, cx, cy, r, col, inner=0):
        for y in range(int(cy - r), int(cy + r) + 1):
            for x in range(int(cx - r), int(cx + r) + 1):
                if inner ** 2 < (x + .5 - cx) ** 2 + (y + .5 - cy) ** 2 <= r ** 2:
                    box(x, y, 1, 1, col)

    def caps(box):
        for y in (1, 51):
            box(1, y, 10, 1, H4)
            box(1, y + 1, 10, 1, H3)

    def tank(box, plate, line, lit):
        # Cells of six pixels between two iron caps, like the sockets of the battery blocks
        box(0, 0, 12, 54, INK)
        box(1, 1, 10, 52, G2 if lit else N0)
        if lit:
            box(1, 1, 2, 52, G3)
            box(9, 1, 2, 52, G1)
            for y in range(3, 51, 6):
                box(1, y, 10, 1, G0)
        for y in range(7, 51, 6):
            box(8 if lit else 7, y, 3 if lit else 4, 1, G0 if lit else H2)
        caps(box)

    def water_tank(box, plate, line, lit):
        # A glass pipe between two iron caps. The screen draws the game's own water in it, and the lit picture over that: its marks.
        if not lit:
            box(0, 0, 12, 54, INK)
            box(1, 3, 10, 48, N0)
            caps(box)
        for y in range(7, 50, 6):
            box(8, y, 3, 1, INK if lit else H2)

    def litho(box, plate, line, lit):
        line((0, 10), (12, 10), (12, 45))
        line((0, 45), (32, 45))
        line((61, 45), (101, 45))
        # Column under the mask, then the light spreading down on to the wafer
        plate(37, 18, 19, 8, O3, O2, O1)
        for y in range(26, 41):
            r = 3 + (y - 26) // 2
            box(46 - r, y, 2 * r + 1, 1, N3 if not lit else Q2 if y % 4 < 2 else Q1)
            if lit:
                box(45, y, 3, 1, Q3)
        plate(31, 41, 31, 11, H4, H3, H1)
        for x in range(35, 59, 4):
            box(x, 43, 3, 2, O3 if lit else N2)
            box(x, 46, 3, 2, O2 if lit else N2)

    def generator(box, plate, line, lit):
        line((30, 8), (62, 8), (62, 22), hot=(H4, H3))
        line((74, 33), (119, 33))
        # Boiler over the fire: a riveted casing with a glass to see the water through
        plate(0, 0, 31, 17, N5, N4, N2)
        for x, y in ((2, 2), (27, 2), (2, 12), (27, 12)):
            box(x, y, 1, 1, N6)
        box(4, 4, 23, 9, INK)
        box(5, 8 if lit else 10, 21, 4 if lit else 2, CYAN if lit else CYAN_L)
        if lit:
            box(5, 8, 21, 1, CYAN_H)
        # Turbine
        disc(box, 63, 34, 13, INK)
        disc(box, 63, 34, 12, N5 if lit else N4, 10)
        disc(box, 63, 34, 10, N0)
        wheel(box, 63, 34, 0, lit)

    def wheel(box, cx, cy, turned, lit):
        """Six swept blades on a hub, turned by a share of the way to the next blade."""
        for y in range(-10, 10):
            for x in range(-10, 10):
                px, py = x + .5, y + .5
                r = math.hypot(px, py)
                if r > 9.4:
                    continue
                at = (math.degrees(math.atan2(py, px)) + r * 5 - turned * 60) % 60
                if r <= 2.6:
                    box(cx + x, cy + y, 1, 1, (O3 if r < 1.6 else O2) if lit else N4)
                elif r > 3.4 and at < 30:
                    box(cx + x, cy + y, 1, 1, (TEXT if at < 10 else H4 if at < 20 else H3) if lit else H3)

    def platter(box, cx, cy, turned, lit):
        """An open drive's disc. The light on it stays opposite itself and moves round as the disc spins."""
        disc(box, cx, cy, 14, INK)
        disc(box, cx, cy, 13, H3)
        disc(box, cx, cy, 10, H2, 6)
        if lit:
            for y in range(int(cy - 13), int(cy + 13)):
                for x in range(int(cx - 13), int(cx + 13)):
                    px, py = x + .5 - cx, y + .5 - cy
                    r = math.hypot(px, py)
                    at = (math.degrees(math.atan2(py, px)) + 72 - turned * 180) % 180
                    if 5 < r <= 12.4 and at < 28:
                        box(x, y, 1, 1, TEXT if at < 18 and r > 8 else H4)
        disc(box, cx, cy, 4, INK)
        disc(box, cx, cy, 3, O3 if lit else N5)

    def arm(box, x, y, lean, lit):
        """The arm over the disc, from its pivot at the upper right. Lean 0 to 2 moves its head towards the rim."""
        for i in range(9):
            ax, ay = x + 8 - i + lean * i // 8, y + i - lean * i // 12
            box(ax, ay, 3, 2, O2 if lit else O0)
            if lit:
                box(ax, ay, 2, 1, O3)

    def bench(box, plate, line, lit):
        line((0, 15), (34, 15))
        line((58, 15), (106, 15))
        line((26, 29), (26, 22), (36, 22))
        line((66, 29), (66, 22), (56, 22))
        platter(box, 47, 16, 0, lit)
        arm(box, 51, 3, 0, lit)

    def core(box, x, y, heat):
        """The matter between the jaws, 11 by 10. Heat 0 to 3 whitens it from the middle."""
        tones = [Q1, Q2, Q3, TEXT, TEXT]
        box(x, y, 11, 10, Q0 if heat == 0 else Q1)
        box(x + 1, y + 1, 9, 8, tones[heat])
        box(x + 3, y + 3, 5, 4, tones[heat + 1])
        box(x + 4, y + 4, 3, 2, TEXT)

    def condenser(box, plate, line, lit):
        line((0, 19), (36, 19), hot=violet)
        line((54, 19), (89, 19), hot=violet)
        box(34, 12, 23, 16, INK)
        if lit:
            core(box, 40, 15, 1)
        else:
            for x, y in ((37, 15), (43, 23), (52, 16), (47, 18), (39, 21), (53, 23)):
                box(x, y, 2, 2, H3)

    def scanner(box, plate, line, lit):
        line((0, 19), (20, 19), hot=violet)
        line((50, 19), (70, 19), hot=violet)
        plate(17, 0, 38, 7, H4, H3, H1)
        box(19, 7, 34, 22, INK)
        plate(17, 28, 38, 6, N5, N3, N1)
        # The sample: a plain shape when cold, read as rows of data when scanned
        for j, n in enumerate((6, 12, 16, 16, 16, 12, 6)):
            for i in range(0, n, 2):
                box(36 - n // 2 + i, 8 + j * 3, 1 if lit else 2, 2, (TEAL if (i + j * 3) % 5 else TEXT) if lit else N3)

    def replicator(box, plate, line, lit):
        line((0, 19), (20, 19))
        line((50, 19), (70, 19), hot=violet)
        box(22, 4, 28, 27, INK)
        plate(18, 0, 36, 7, O3, O2, O1)
        plate(18, 28, 36, 6, O2, O1, O0)
        for x in (25, 46):
            box(x, 7, 1, 21, Q1 if lit else Q0)
        if lit:
            # A block, built from the bottom up
            box(29, 12, 14, 15, Q2)
            box(36, 12, 7, 15, Q1)
        else:
            for x, y, bw, bh in ((29, 12, 14, 1), (29, 26, 14, 1), (29, 12, 1, 15), (42, 12, 1, 15), (36, 13, 1, 13)):
                box(x, y, bw, bh, N3)

    def coil(box, plate, line, lit):
        # Coolant winding past the stages of the cryostat
        points = [(0, 1)]
        for i in range(8):
            x = 6 + i * 20
            points += [(x, 1), (x, 9), (x + 10, 9), (x + 10, 1)]
        line(*points, (158, 1), hot=(CYAN_H, CYAN))

    pair("tank", ((208, 192), (222, 192)), 12, 54, tank)
    pair("water_tank", ((162, 418), (176, 418)), 12, 54, water_tank)
    pair("litho", ((0, 192), (104, 192)), 103, 54, litho)
    pair("generator", ((0, 248), (122, 248)), 121, 54, generator)
    pair("bench", ((0, 304), (110, 304)), 108, 31, bench)
    pair("condenser", ((0, 337), (92, 337)), 91, 34, condenser)
    pair("scanner", ((0, 373), (74, 373)), 72, 34, scanner)
    pair("replicator", ((0, 409), (74, 409)), 72, 34, replicator)
    pair("coil", ((0, 445), (0, 458)), 160, 12, coil)

    def frame(name, x0, y0, w, h, paint):
        """One step of a movement. The screen lays it over the lit picture."""
        paint(lambda x, y, bw, bh, col: c.rect(x0 + x, y0 + y, bw, bh, col))
        c.reg(name, x0, y0, w, h)

    def rotor(box, i):
        disc(box, 10, 10, 10, N0)
        wheel(box, 10, 10, i / 6, True)

    for i in range(6):
        frame(f"rotor_{i}", 150 + i % 3 * 22, 374 + i // 3 * 22, 20, 20, lambda box, i=i: rotor(box, i))
    for i in range(4):
        frame(f"platter_{i}", 196 + i % 2 * 30, 418 + i // 2 * 30, 28, 28, lambda box, i=i: platter(box, 14, 14, i / 4, True))
        frame(f"core_{i}", 220 + i % 2 * 13, 337 + i // 2 * 12, 11, 10, lambda box, i=i: core(box, 0, 0, i))
    for i in range(3):
        frame(f"arm_{i}", 216 + i * 13, 374, 12, 11, lambda box, i=i: arm(box, 0, 0, i, True))

    # The condenser's two jaws, which close on the matter
    for y0, name, step in ((337, "jaw_top", 1), (349, "jaw_bottom", -1)):
        for j in range(10):
            inset = max(0, j - 5) if step > 0 else max(0, 4 - j)
            c.rect(190 + inset, y0 + j, 21 - 2 * inset, 1, INK)
            if 0 < j < 9:
                c.rect(191 + inset, y0 + j, 19 - 2 * inset, 1, H4 if j < 3 else H3 if j < 6 else N4)
        c.reg(name, 190, y0, 21, 10)


def motherboard(c):
    """The board of a computer and what is soldered to it. The screen lays the sockets a board has over it, and draws the traces."""
    x0, y0, w, h = 0, 480, 196, 116
    r = lambda x, y, bw, bh, col: c.rect(x0 + x, y0 + y, bw, bh, col)
    FIN_H, FIN, FIN_L, GAP = map(rgba, ("#5c5a66", "#45434c", "#312f37", "#1d1c20"))
    ST_H, ST, ST_L, ST_D = map(rgba, ("#b4bcc6", "#8f97a3", "#6d7380", "#4a4f5a"))
    BLUE_H, BLUE, BLUE_L = map(rgba, ("#90b0d5", "#355a86", "#22384f"))

    def pixels(x, y, rows, tones):
        """Small parts drawn pixel by pixel, with a dark outline round them."""
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch != ".":
                    r(x + i, y + j, 1, 1, tones[ch])
                    for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                        if not (0 <= j + b < len(rows) and 0 <= i + a < len(row)) or rows[j + b][i + a] == ".":
                            r(x + i + a, y + j + b, 1, 1, N0)

    def bay(x, y):
        """A slot as a part of the board: a dark frame with a deeper hole in it and light on its lower lip."""
        r(x, y, 18, 18, N0)
        r(x + 1, y + 1, 16, 16, H1)
        r(x + 1, y + 1, 16, 1, INK)
        r(x + 1, y + 1, 1, 16, INK)
        r(x + 3, y + 3, 12, 12, N0)
        r(x + 3, y + 3, 12, 1, INK)
        r(x + 3, y + 14, 12, 1, H2)
        r(x + 14, y + 4, 1, 10, N1)

    # --- The bare board ---
    r(0, 0, w, h, N0)
    r(1, 1, w - 2, h - 2, PCB_D)
    r(2, 2, w - 4, h - 4, PCB_0)
    r(1, 1, w - 2, 1, PCB_2)
    r(1, 1, 1, h - 2, PCB_2)
    # Copper under the lacquer: planes, and buses that run on from the traces one can see
    for x, y, bw, bh in ((4, 9, 27, 37), (82, 9, 80, 38), (5, 57, 68, 54), (99, 57, 46, 36)):
        r(x, y, bw, bh, PCB_1)
    for x, y, bw, bh in ((82, 21, 81, 1), (82, 23, 81, 1), (82, 43, 81, 1), (61, 48, 1, 63), (63, 48, 1, 63), (106, 57, 1, 36), (124, 57, 1, 36), (126, 57, 1, 36), (135, 57, 1, 36),
                         (28, 111, 46, 1), (28, 113, 90, 1), (140, 97, 7, 1), (152, 99, 20, 1), (150, 113, 22, 1), (148, 50, 1, 42), (150, 50, 1, 40)):
        r(x, y, bw, bh, PCB_2)
    for i in range(9):
        r(84 + i, 50 + i, 1, 1, PCB_2)
        r(87 + i, 50 + i, 1, 1, PCB_2)
    # Brass screws in the corners
    for x, y in ((3, 3), (188, 3), (3, 108)):
        pixels(x, y, (".hhh.", "hgdgl", "hdkdl", "ggdgl", ".lll."), {"h": GOLD_H, "g": GOLD, "l": GOLD_L, "d": O0, "k": N0})
    # Solder dots
    for x, y in ((73, 44), (79, 50), (91, 53), (95, 61), (83, 64), (38, 112), (72, 112), (134, 51), (149, 47), (190, 49), (172, 115 - 3), (30, 50), (34, 95), (34, 76)):
        r(x, y, 2, 2, GOLD_L)
        r(x, y, 1, 1, GOLD)
    # Capacitors under the cooler, and three chips of the power stage beside the processor
    for x in (9, 15, 21):
        r(x, 41, 5, 5, N0)
        r(x, 41, 4, 4, ST)
        r(x, 41, 4, 1, ST_H)
        r(x + 1, 42, 2, 2, ST_D)
    for x in (63, 69, 75):
        r(x, 2, 5, 6, N0)
        r(x, 2, 5, 5, ST_D)
        r(x, 2, 5, 1, H4)
        r(x + 1, 4, 3, 2, N0)
    # Resistors in a row below the battery
    for x in (85, 89, 93):
        r(x, 83, 3, 2, ST_L)
        r(x + 1, 83, 1, 2, O1)
    # Clock battery
    pixels(85, 67, ("....hhhhh....", "..hhsssssss..", ".hhssssssssl.", ".hssssdssssl.", "hsssssdsssssl", "hssssgdgssssl", "hssdddddddssl", "hsssssdsssssl", "hsssssdssssll",
                    ".ssssssssslL.", ".lsssssssllL.", "..lllllllLL..", "....LLLLL...."), {"h": ST_H, "s": ST, "l": ST_L, "L": ST_D, "d": H2, "g": ST})
    # Chipset under fins, with a bent copper pipe
    r(74, 95, 29, 18, N0)
    for i, x in enumerate(range(75, 102, 3)):
        r(x, 96, 1, 16, FIN_H)
        r(x + 1, 96, 1, 16, FIN)
        r(x + 2, 96, 1, 16, GAP)
    r(75, 96, 27, 1, FIN_H)
    r(75, 107, 27, 5, FIN_L)
    pipe = {**{i: 104 for i in range(0, 5)}, 5: 105, 6: 106, 7: 107, **{i: 108 for i in range(8, 19)}, 19: 107, 20: 106, 21: 105, **{i: 104 for i in range(22, 27)}}
    for i, y in pipe.items():
        r(75 + i, y - 1, 1, 5, N0)
        r(75 + i, y, 1, 1, O3)
        r(75 + i, y + 1, 1, 1, O2)
        r(75 + i, y + 2, 1, 1, O1)
    # The light that shows the board has power
    r(104, 105, 4, 4, N0)
    r(105, 106, 2, 2, G2)
    r(105, 106, 1, 1, G3)
    c.reg("mb_board", x0, y0, w, h)

    def part(name, x, y, bw, bh):
        nonlocal x0, y0
        x0, y0 = x, y
        c.reg(name, x, y, bw, bh)

    # --- Processor: a silver socket between two banks of cooling fins. The slot is at 14, 13 ---
    part("mb_cpu", 0, 780, 38, 37)
    r(9, 0, 29, 9, N0)
    for x in range(10, 36, 3):
        r(x, 1, 2, 7, FIN)
        r(x, 1, 1, 7, FIN_H)
        r(x, 6, 2, 2, FIN_L)
    r(4, 4, 6, 5, N0)
    r(5, 5, 4, 3, FIN)
    r(5, 5, 4, 1, FIN_H)
    r(0, 8, 9, 29, N0)
    for y in range(9, 35, 3):
        r(1, y, 7, 2, FIN)
        r(1, y, 7, 1, FIN_H)
        r(6, y, 2, 2, FIN_L)
    r(9, 8, 29, 29, N0)
    r(10, 9, 27, 27, ST)
    r(10, 9, 27, 1, ST_H)
    r(10, 9, 1, 27, ST_H)
    r(10, 35, 27, 1, ST_D)
    r(36, 9, 1, 27, ST_L)
    r(13, 12, 21, 21, ST_L)
    for x, y in ((11, 10), (35, 10), (11, 34), (35, 34)):
        r(x, y, 1, 1, H2)
    r(14, 13, 19, 19, N0)
    for x, y in ((14, 13), (31, 13), (14, 30), (31, 30)):
        r(x, y, 2, 2, ST_L)
    r(15, 14, 17, 17, PCB_1)
    r(15, 14, 17, 1, PCB_2)
    r(17, 16, 13, 13, N0)
    for y in range(17, 29, 2):
        for x in range(18, 30, 2):
            r(x, y, 1, 1, GOLD_L)
    # --- The bracket for the cooler, in its outline ---
    part("mb_cooler", 40, 780, 22, 22)
    r(0, 0, 22, 22, SILK)
    r(1, 1, 20, 20, N0)
    r(2, 2, 18, 18, N1)
    r(19, 2, 1, 18, ST_L)
    r(2, 19, 18, 1, ST_L)
    for x, y in ((4, 4), (15, 4), (4, 15), (15, 15)):
        r(x, y, 3, 3, INK)
        r(x, y, 2, 2, ST_L)
    r(8, 7, 6, 8, INK)
    r(7, 8, 8, 6, INK)
    r(9, 9, 4, 4, N3)
    r(10, 10, 2, 2, N5)
    # --- Memory: two sockets one above the other, held by a latch at each end. The slot is at 0, 8 ---
    part("mb_dimm", 64, 780, 18, 34)
    for y, top in ((0, True), (26, False)):
        r(3, y, 12, 8, N0)
        r(4, y + 1, 10, 7 if top else 6, H2)
        r(4, y + (1 if top else 6), 10, 1, ST_L)
        r(4, y + 1, 1, 6, ST_L)
        r(13, y + 1, 1, 6, ST_D)
        r(6, y + (3 if top else 0), 6, 5, N0)
        r(8, y + (3 if top else 0), 2, 5, GOLD)
        r(9, y + (3 if top else 0), 1, 5, O2)
    r(0, 8, 18, 18, INK)
    for y in (9, 17):
        r(1, y, 16, 8, H1)
        r(1, y, 16, 1, H3)
        r(1, y + 6, 16, 1, H2)
        r(2, y + 3, 14, 2, N0)
        for x in (3, 14):
            r(x, y + 2, 1, 1, GOLD_L)
            r(x, y + 5, 1, 1, GOLD_L)
        r(8, y + 3, 2, 2, GOLD_L)
    r(1, 24, 16, 1, N0)
    # --- An armoured card slot with its clip. The slot is at 0, 0 ---
    part("mb_pcie", 84, 780, 66, 18)
    bay(0, 0)
    r(18, 3, 37, 12, N0)
    r(19, 4, 35, 10, ST_L)
    r(19, 4, 35, 1, ST)
    r(19, 12, 35, 2, ST_D)
    r(21, 6, 31, 5, INK)
    r(21, 6, 31, 1, H2)
    for x in range(22, 51, 2):
        if x not in (32,):
            r(x, 8, 1, 2, H3)
    pixels(55, 4, ("....ooo..", "...oOOOo.", "..oOOOo..", "oooOOo...", "dddOo....", "dddOo....", "oooOOo...", "..oOOOo..", "...oOOOo.", "....ooo.."), {"o": O2, "O": O3, "d": O1})
    # --- M.2: a plug with gold contacts, the outline of a bare drive and the stud that holds its end. The slot is at 0, 0 ---
    part("mb_m2", 0, 820, 46, 18)
    r(19, 3, 23, 12, SILK)
    r(19, 4, 22, 10, PCB_D)
    bay(0, 0)
    r(18, 2, 3, 14, N0)
    for y in range(3, 15, 2):
        r(18, y, 3, 1, GOLD)
    for y in (5, 7, 9, 11):
        r(21, y, 10 - y % 4, 1, GOLD_L)
    pixels(39, 6, (".hh..", "hssl.", "hsds.", "slll.", ".ll.."), {"h": ST_H, "s": ST, "l": ST_L, "d": N0})
    # --- Supply: a socket and the pins of its cable. The slot is at 0, 11 ---
    part("mb_psu", 48, 820, 29, 38)
    r(0, 11, 18, 18, N0)
    r(1, 12, 16, 16, ST_D)
    r(1, 12, 16, 1, ST_L)
    r(1, 12, 1, 16, ST_L)
    r(3, 14, 12, 12, INK)
    r(6, 25, 6, 1, ST_D)
    r(5, 16, 8, 8, N1)
    r(19, 0, 10, 38, N0)
    r(20, 1, 8, 36, H1)
    r(20, 1, 8, 1, H3)
    r(20, 1, 1, 36, H3)
    r(21, 2, 6, 34, INK)
    for y in range(3, 35, 3):
        for x in (22, 25):
            r(x, y, 1, 2, GOLD_L)
            r(x, y, 1, 1, GOLD)
    # --- Drive bays, with a plug at the foot of each ---
    part("mb_sata", 80, 820, 18, 18)
    bay(0, 0)
    r(5, 11, 8, 2, H2)
    for x in range(6, 12, 2):
        r(x, 11, 1, 1, GOLD_L)
    # The bay of the system drive, which holds no items
    part("mb_os", 100, 820, 20, 20)
    r(0, 0, 20, 20, O2)
    r(0, 0, 20, 1, O3)
    r(0, 0, 1, 20, O3)
    r(0, 19, 20, 1, O1)
    bay(1, 1)
    r(6, 12, 8, 2, H2)
    for x in range(7, 13, 2):
        r(x, 12, 1, 1, GOLD_L)
    # The place the board itself goes in
    part("mb_brd", 122, 820, 20, 20)
    r(0, 0, 20, 20, N0)
    r(0, 0, 20, 20, BLUE)
    r(0, 0, 20, 1, BLUE_H)
    r(0, 19, 20, 1, BLUE_L)
    r(19, 0, 1, 20, BLUE_L)
    bay(1, 1)
    # The empty case, before a board is in
    part("mb_tray", 0, 640, w, h)
    r(0, 0, w, h, INK)
    r(1, 1, w - 2, h - 2, N1)
    r(1, 1, w - 2, 1, N0)
    r(1, h - 2, w - 2, 1, N3)
    for x in (10, 98, 184):
        for y in (10, 100):
            r(x - 3, y - 3, 7, 7, N0)
            r(x - 2, y - 2, 5, 5, GOLD_L)
            r(x - 2, y - 2, 5, 1, GOLD_H)
            r(x - 1, y - 1, 3, 3, INK)
    for x in range(40, 160, 6):
        for y in (80, 86, 92):
            r(x, y, 3, 3, N0)


def computer(c):
    """The switches on the side of a computer's case, and the programs of its desktop."""
    # Two switches in a housing that is bolted to the left edge of the window. Its corners and those of the keys are cut
    def plate(x, y, w, h, rim, side, face, foot, deep):
        """A plate with cut corners, light on its upper and left edge and a lower edge so many pixels deep."""
        c.rect(x + 1, y, w - 2, h, N0)
        c.rect(x, y + 1, w, h - 2, N0)
        c.rect(x + 1, y + 1, w - 2, h - 2, face)
        c.rect(x + 2, y + 1, w - 4, 1, rim)
        c.rect(x + 1, y + 2, 1, h - 3 - deep, side)
        c.rect(x + w - 2, y + 2, 1, h - 3 - deep, foot)
        c.rect(x + 1, y + h - 1 - deep, w - 2, deep, foot)

    x, y = 0, 862
    c.rect(x, y + 1, 30, 54, N0)
    c.rect(x + 1, y, 29, 56, N0)
    c.rect(x + 1, y + 1, 29, 54, N3)
    c.rect(x + 2, y + 1, 28, 1, N6)
    c.rect(x + 1, y + 2, 1, 51, N5)
    c.rect(x + 1, y + 53, 29, 2, N2)
    c.px[x + 1, y + 1] = N5
    c.reg("pc_housing", x, y, 30, 56)
    for i, (name, rim, side, face, foot) in enumerate((("key", N6, N5, N4, N2), ("key_hover", rgba("#8b8894"), N6, N5, N3), ("key_disabled", N4, N3, N3, N2))):
        plate(32 + i * 23, 862, 22, 22, rim, side, face, foot, 3)
        c.reg(name, 32 + i * 23, 862, 22, 22)
    # A key held down: a dark well with light on its lower lip
    x = 101
    c.rect(x + 1, 862, 20, 22, N0)
    c.rect(x, 863, 22, 20, N0)
    c.rect(x + 2, 864, 18, 17, N1)
    c.rect(x + 2, 864, 18, 1, INK)
    c.rect(x + 2, 865, 1, 16, INK)
    c.rect(x + 2, 881, 18, 1, N4)
    c.rect(x + 19, 865, 1, 16, N3)
    c.reg("key_active", x, 862, 22, 22)
    c.rect(125, 862, 2, 18, O2)
    c.rect(125, 864, 2, 14, O3)
    c.rect(125, 862, 1, 18, O2)
    c.reg("key_bar", 125, 862, 2, 18)
    # The lamp in the corner of the power switch
    for x, core, hi, glow in ((129, G2, G3, G1), (135, RED, RED_H, RED_L)):
        c.rect(x, 863, 4, 2, glow)
        c.rect(x + 1, 862, 2, 4, glow)
        c.rect(x + 1, 863, 2, 2, core)
        c.px[x + 1, 863] = hi
        c.reg("pip_on" if core == G2 else "pip_fault", x, 862, 4, 4)

    KEYS = {
        "pc_power": [
            ".....aa.....",
            "..a..aa..a..",
            ".a...aa...a.",
            "a....bb....a",
            "b....bb....b",
            "b....bb....b",
            "b..........b",
            "b..........b",
            ".b........b.",
            "..c......c..",
            "...cccccc...",
        ],
        "pc_reset": [
            "....aaaaa...",
            "...a.....a..",
            "..a.......b.",
            "..a.......b.",
            "bbbbb.....b.",
            ".bbb......b.",
            "..b.......c.",
            ".........c..",
            "........c...",
            "....cccc....",
        ],
        "pc_desktop": [
            ".aaaaaaaaaaaa.",
            "akkkkkkkkkkkka",
            "akssssssssssKa",
            "akssssssssssKa",
            "akssssssssssKa",
            "akssssssssssKa",
            "akssssssssssKa",
            "aKKKKKKKKKKKKa",
            ".bbbbbbbbbbbb.",
            "......bb......",
            "......bb......",
            "...bbbbbbbb...",
        ],
        "pc_hardware": [
            "...a..a..a...",
            "...a..a..a...",
            "..aaaaaaaaa..",
            "aaakkkkkkkaaa",
            "..aksssssKa..",
            "..aksssssKa..",
            "bbbksssssKbbb",
            "..bksssssKb..",
            "..bksssssKb..",
            "bbbKKKKKKKbbb",
            "..bbbbbbbbb..",
            "...b..b..b...",
            "...b..b..b...",
        ],
    }
    # Each symbol at rest, lit and out of use. A lit one glows on the metal round it.
    REST = {"a": rgba("#aeb5bf"), "b": rgba("#929aa6"), "c": rgba("#7d8591"), "s": rgba("#8f98a4"), "k": N2, "K": N2}
    OUT_OF_USE = {k: N6 for k in "abc"} | {"s": N5, "k": N2, "K": N2}
    LIT = {"pc_power": {"a": G3, "b": G2, "c": rgba("#2f9c3c")}, "pc_reset": {"a": rgba("#ffd9a0"), "b": O3, "c": O2}}
    HOT = {"a": rgba("#fff0dc"), "b": rgba("#ffcf94"), "s": rgba("#fff8ee"), "k": O1, "K": O0}
    for i, (name, rows) in enumerate(KEYS.items()):
        for k, (state, tones) in enumerate((("", REST), ("_on", LIT.get(name, HOT)), ("_off", OUT_OF_USE))):
            x0, y0 = 32 + (i * 3 + k) * 18, 886
            dx, dy = x0 + (18 - len(rows[0])) // 2, y0 + (18 - len(rows)) // 2
            spots = {(dx + n, dy + j): tones[ch] for j, row in enumerate(rows) for n, ch in enumerate(row) if ch != "."}
            if tones is HOT:
                near = lambda q, d: any(abs(q[0] - m) + abs(q[1] - n) <= d for m, n in spots)
                for q in ((m, n) for m in range(x0, x0 + 18) for n in range(y0, y0 + 18)):
                    if q not in spots and near(q, 2):
                        c.px[q] = rgba("#6b3413") if near(q, 1) else rgba("#38221a")
            for q, tone in spots.items():
                c.px[q] = tone
            c.reg(name + state, x0, y0, 18, 18)

    # A program's window: a title bar over an orange line, and the cross that closes it
    x, y = 144, 622
    c.rect(x, y, 24, 18, N0)
    c.frame(x + 1, y + 1, 22, 16, H4, H2)
    c.rect(x + 2, y + 2, 20, 11, N1)
    c.rect(x + 2, y + 13, 20, 1, O2)
    c.rect(x + 2, y + 14, 20, 2, N2)
    c.reg("app", x, y, 24, 18, border={"left": 3, "top": 14, "right": 3, "bottom": 3})
    CROSS = ["X.....X", ".X...X.", "..X.X..", "...X...", "..X.X..", ".X...X.", "X.....X"]
    for x, name, face, ink in ((170, "close", RED_L, RED_H), (180, "close_hover", RED, TEXT)):
        c.rect(x, 624, 9, 9, face)
        for j, row in enumerate(CROSS):
            for i, ch in enumerate(row):
                if ch == "X":
                    c.px[x + 1 + i, 625 + j] = ink
        c.reg(name, x, 624, 9, 9)

    speaker(c)
    programs(c)


def speaker(c):
    """The speaker in the title bar of every window: with waves while the mod makes sounds, and with a red cross while it is silent."""
    CONE = [".....a......", "....aa......", "...aaa......", "ddaaaa......", "ddaaaa......", "ddaaaa......", "ddaaaa......", "...aaa......", "....aa......", ".....a......"]
    WAVES = ["............", ".........b..", "..........b.", ".......b..b.", "........b..b", "........b..b", ".......b..b.", "..........b.", ".........b..", "............"]
    CROSSED = ["............", "............", ".......x...x", "........x.x.", ".........x..", "........x.x.", ".......x...x", "............", "............", "............"]
    at = (196, 560)
    for name, mark, tones in (("speaker", WAVES, {"a": DIM, "d": rgba("#7d8591"), "b": O3}), ("speaker_hover", WAVES, {"a": rgba("#ffffff"), "d": DIM, "b": rgba("#ffcf94")}),
                              ("speaker_off", CROSSED, {"a": N6, "d": N5, "x": RED}), ("speaker_off_hover", CROSSED, {"a": DIM, "d": rgba("#7d8591"), "x": RED_H})):
        for rows in (CONE, mark):
            for j, row in enumerate(rows):
                for i, ch in enumerate(row):
                    if ch != ".":
                        c.px[at[0] + i, at[1] + j] = tones[ch]
        c.reg(name, *at, 12, 10)
        at = (at[0] + 14, at[1])


def programs(c):
    """The pictures of the programs, 24 by 24. Light comes from the upper left on all of them."""
    def paint(name, i, draw):
        px = {}
        def put(x, y, w, h, col):
            for m in range(x, x + w):
                for n in range(y, y + h):
                    if 0 <= m < 24 and 0 <= n < 24:
                        px[m, n] = col
        draw(put, px)
        x0, y0 = 152 + i * 26, 780
        for (m, n), col in px.items():
            c.px[x0 + m, y0 + n] = col
        c.reg(name, x0, y0, 24, 24)

    def rows(px, x, y, lines, tones):
        for j, line in enumerate(lines):
            for i, ch in enumerate(line):
                if ch != ".":
                    px[x + i, y + j] = tones[ch]

    def card(put, x, y, w, h):
        put(x, y, w, h, O1)
        put(x + 1, y + 1, w - 2, h - 2, rgba("#ffd9a0"))
        put(x + 1, y + 1, w - 2, 1, rgba("#fff0dc"))
        put(x + w - 2, y + 2, 1, h - 3, rgba("#f5bd78"))

    def jobs(put, px):
        # A wheel with eight teeth behind a list of things to do
        for y in range(18):
            for x in range(18):
                dx, dy = x - 8.5, y - 8.5
                d = math.hypot(dx, dy)
                turn = (math.degrees(math.atan2(dy, dx)) + 22.5) % 45 - 22.5
                if 3.4 < d <= 6.6 or 6.6 < d <= 9.0 and abs(d * math.sin(math.radians(turn))) <= 1.6:
                    px[x, y] = O3 if dx + dy < -5 else O2 if dx + dy < 5 else O1
        put(9, 10, 15, 14, N0)
        card(put, 10, 11, 13, 13)
        for y in (13, 16, 19):
            rows(px, 12, y, ("x.x", ".x."), {"x": O1})
            put(17, y, 4, 1, O1)

    def comms(put, px):
        # A letter, and the waves it goes out on
        MINT, MINT_L, MINT_D, SEAM = map(rgba, ("#6fe3a5", "#a4f3c6", "#49b98a", "#2b4f83"))
        put(1, 10, 17, 12, SEAM)
        put(2, 11, 15, 10, MINT)
        put(2, 11, 15, 1, MINT_L)
        put(2, 17, 15, 4, MINT_D)
        for i in range(7):
            put(2 + i, 11 + i, 1, 1, SEAM)
            put(16 - i, 11 + i, 1, 1, SEAM)
            put(3 + i, 11 + i, 13 - 2 * i, 1, MINT if i else MINT_L)
        put(8, 17, 3, 1, SEAM)
        for i in range(4):
            put(2 + i, 20 - i, 1, 1, SEAM)
            put(16 - i, 20 - i, 1, 1, SEAM)
        for radius, col in ((4, G3), (7, G2), (10, G1)):
            for y in range(10):
                for x in range(13, 24):
                    if abs(math.hypot(x - 13, 10 - y) - radius) < 0.5:
                        px[x, y] = col

    def storage(put, px):
        # A crate seen from a corner, with a cube of goods before it
        for x in range(1, 20):
            up = abs(x - 10) // 2
            for y in range(2 + up, 11 - up):
                px[x, y] = N1 if x < 10 else H1
            for y in range(11 - up, 20 - up):
                px[x, y] = H3 if x < 10 else H2
        for x in range(1, 20):
            up = abs(x - 10) // 2
            px[x, 2 + up] = H4
            px[x, 10 - up] = rgba("#828a96")
            px[x, 19 - up] = N1
        for x in range(3, 9):
            for y in (13, 16):
                px[x, y - (10 - x) // 2] = N1
        for y in range(11, 19):
            px[10, y] = N1
        for x in range(12, 23):
            up = abs(x - 17) // 2
            for y in range(12 + up, 17 - up + 1):
                px[x, y] = G3 if x + y < 31 else rgba("#5fdc62")
            for y in range(17 - up + 1, 24 - up):
                px[x, y] = G2 if x < 17 else G1
        for y in range(18, 24):
            px[17, y] = rgba("#164a1f")

    def settings(put, px):
        # A spanner beside two sliders
        rows(px, 1, 2, ("h..ss..l".replace("ss", ".."), "hs....sl", "hs....sl", "hss..ssl", "hssssssl", ".hssssl.", "..hssl..", "..hssl..", "..hssl..", "..hssl..", "..hssl..", "..hssl..", "..hssl..", "..hssl..",
                        "..hssl..", "..hssl..", "..hddl..", "..hddl..", "..hssl..", "...ll..."), {"h": TEXT, "s": rgba("#b9c0c9"), "l": rgba("#7d8591"), "d": N0})
        for x, knob in ((13, 7), (20, 13)):
            put(x - 1, 2, 3, 20, N0)
            put(x, 2, 1, 20, N6)
            put(x - 3, knob - 1, 7, 6, N0)
            put(x - 2, knob, 5, 4, O2)
            put(x - 2, knob, 5, 1, O3)
            put(x - 2, knob + 3, 5, 1, O1)

    for i, (name, draw) in enumerate((("app_jobs", jobs), ("app_comms", comms), ("app_storage", storage), ("app_settings", settings))):
        paint(name, i, draw)


def welder(c):
    """The arm of a fabricator, for its window: the rail it runs on, the head with its nozzle, and the bed."""
    COP_H, COP, COP_L = map(rgba, ("#e08a55", "#b8683a", "#6e3a1e"))
    x, y = 208, 640
    c.reg("weld_rail", x, y, 48, 14, border=7)
    for left in (0, 41):
        c.rect(x + left, y, 7, 14, N0)
        c.rect(x + left + 1, y + 1, 5, 12, H3)
        c.rect(x + left + 1, y + 1, 5, 1, H4)
        c.rect(x + left + 1, y + 12, 5, 1, H1)
        c.rect(x + left + 3, y + 3, 1, 1, N0)
        c.rect(x + left + 3, y + 10, 1, 1, N0)
    for top in (2, 8):
        c.rect(x + 6, y + top, 36, 4, N0)
        c.rect(x + 6, y + top + 1, 36, 1, H4)
        c.rect(x + 6, y + top + 2, 36, 1, H2)

    y = 656
    c.reg("weld_head", x, y, 18, 24)
    c.rect(x + 1, y, 16, 14, N0)
    c.rect(x + 2, y + 1, 14, 12, N4)
    c.rect(x + 2, y + 1, 14, 1, N6)
    c.rect(x + 2, y + 1, 1, 12, N6)
    c.rect(x + 15, y + 2, 1, 11, N2)
    c.rect(x + 2, y + 12, 14, 1, N2)
    for dx, dy in ((3, 3), (14, 3), (3, 10), (14, 10)):
        c.rect(x + dx, y + dy, 1, 1, N1)
    c.rect(x + 6, y + 4, 6, 5, N0)
    c.rect(x + 7, y + 5, 4, 3, O2)
    c.rect(x + 7, y + 5, 4, 1, O3)
    c.rect(x + 4, y + 14, 10, 5, N0)
    c.rect(x + 5, y + 14, 8, 4, COP)
    c.rect(x + 5, y + 14, 2, 4, COP_H)
    c.rect(x + 11, y + 14, 2, 4, COP_L)
    c.rect(x + 6, y + 18, 6, 6, N0)
    c.rect(x + 7, y + 18, 4, 5, COP)
    c.rect(x + 7, y + 18, 1, 5, COP_H)
    c.rect(x + 10, y + 18, 1, 5, COP_L)

    y = 682
    c.reg("weld_bed", x, y, 48, 8, border=4)
    c.rect(x, y, 48, 8, N0)
    c.rect(x + 1, y + 1, 46, 3, O2)
    c.rect(x + 1, y + 1, 46, 1, O3)
    c.rect(x + 1, y + 3, 46, 1, O1)
    c.rect(x + 1, y + 4, 46, 3, N4)
    c.rect(x + 1, y + 4, 46, 1, N5)
    c.rect(x + 1, y + 6, 46, 1, N2)


def wallpaper():
    """The desktop behind the programs: dark slate falling off towards the lower right in flat bands, whose edges are dithered."""
    w, h, bands = 400, 225, 9
    light, dark = (0x1c, 0x28, 0x30), (0x0c, 0x12, 0x17)
    bayer = ((0, 8, 2, 10), (12, 4, 14, 6), (3, 11, 1, 9), (15, 7, 13, 5))
    im = Image.new("RGB", (w, h))
    for y in range(h):
        for x in range(w):
            at = (0.35 * x / w + 0.65 * y / h) * (bands - 1)
            step = int(at)
            # Only the last third of a band mixes with the next one.
            step += (at - step - 0.66) / 0.34 > (bayer[y % 4][x % 4] + 0.5) / 16
            wobble = ((x * 73 + y * 151 + x * y * 7) % 11 == 0) - ((x * 37 + y * 97) % 13 == 0)
            im.putpixel((x, y), tuple(round(a + (b - a) * step / (bands - 1)) + wobble for a, b in zip(light, dark)))
    im.save(OUT / "wallpaper.png", optimize=True)


def build():
    c = Canvas(256, 920)

    # --- 1. The window: a raised rail with riveted corners, and a dark title bar (nine-slice) ---
    def panel(x, y, w, h, title):
        c.rect(x, y, w, h, N0)
        c.rect(x + 1, y + 1, w - 2, h - 2, N4)
        c.frame(x + 1, y + 1, w - 2, h - 2, N5, N3)
        c.rect(x + 3, y + 3, w - 6, h - 6, N0)
        c.rect(x + 4, y + 4, w - 8, h - 8, N2)
        if title:
            c.rect(x + 4, y + 4, w - 8, 15, N1)
            c.rect(x + 4, y + 4, w - 8, 1, N3)
            c.rect(x + 4, y + 19, w - 8, 1, N0)
            c.rect(x + 4, y + 20, w - 8, 1, N3)
        for cx, cy in ((x, y), (x + w - 6, y), (x, y + h - 6), (x + w - 6, y + h - 6)):
            c.rect(cx, cy, 6, 6, N0)
            c.rect(cx + 1, cy + 1, 4, 4, N3)
            c.rect(cx + 1, cy + 1, 3, 3, N4)
            c.rect(cx + 1, cy + 1, 3, 1, N6)
            c.rect(cx + 1, cy + 1, 1, 3, N6)
            c.px[cx + 2, cy + 2] = N6
            c.px[cx + 3, cy + 3] = N2

    panel(0, 0, 64, 48, True)
    c.reg("panel", 0, 0, 64, 48, border={"left": 6, "top": 21, "right": 6, "bottom": 6})
    # The same without a title bar, for drawers
    panel(68, 0, 32, 32, False)
    c.reg("panel_plain", 68, 0, 32, 32, border=6)

    # Dark recessed inset (nine-slice)
    c.rect(104, 0, 32, 32, N1)
    c.frame(104, 0, 32, 32, INK, H3)
    c.rect(105, 1, 30, 1, N0)
    c.reg("inset", 104, 0, 32, 32, border=3)

    # --- 2. Slot (18x18), slot highlight, slot selected ---
    c.rect(140, 0, 18, 18, N0)
    c.frame(140, 0, 18, 18, INK, N3)
    c.rect(141, 1, 16, 1, N1)
    c.rect(141, 1, 1, 16, N1)
    c.reg("slot", 140, 0, 18, 18)

    c.rect(163, 1, 16, 16, (255, 255, 255, 72))
    c.reg("slot_highlight", 162, 0, 18, 18)

    c.frame(184, 0, 18, 18, TEXT, TEXT)
    c.reg("slot_selected", 184, 0, 18, 18)

    # --- 3. Lights (6x6 each), and the recess they sit in ---
    leds = [
        ("led_off",     G0,   N2,     N0),
        ("led_green",   G2,   G3,     G1),
        ("led_amber",   O2,   O3,     O1),
        ("led_red",     RED,  RED_H,  RED_L),
        ("led_blue",    CYAN, CYAN_H, CYAN_L),
        ("led_quantum", Q2,   Q3,     Q1),
    ]
    for idx, (name, base, hi, lo) in enumerate(leds):
        lx, ly = 140 + idx * 8, 22
        c.rect(lx, ly, 6, 6, N0)
        c.rect(lx + 1, ly + 1, 4, 4, base)
        c.px[lx + 1, ly + 1] = hi
        c.px[lx + 2, ly + 1] = hi
        c.px[lx + 1, ly + 2] = hi
        c.px[lx + 4, ly + 4] = lo
        c.reg(name, lx, ly, 6, 6)
    c.rect(140, 30, 12, 10, N0)
    c.frame(141, 31, 10, 8, H2, H3)
    c.reg("led_bezel", 140, 30, 12, 10, border=2)

    # --- 4. Buttons (nine-slices: normal, hover, pressed, disabled, active, danger) ---
    # Rim, face and foot of a raised plate, or the one line colour of a pressed one
    STYLES = {
        "normal":       (H4, H2, N1),
        "hover":        (N6, H3, H1),
        "pressed":      H3,
        "disabled":     (N3, N2, N1),
        "active":       O2,
        "danger":       (RED, RED_D, RED_L),
        "danger_hover": (RED_H, RED_L, RED_D),
    }
    for idx, (state, style) in enumerate(STYLES.items()):
        # Small square buttons (16x16, fits 12x12 icon with 2px frame+bevel)
        small = "small_button" if state == "normal" else "small_button_" + state
        for name, x, y, w, h in (("button_" + state, idx * 34, 52, 32, 20), (small, idx * 18, 76, 16, 16)):
            if name.startswith("small_button_danger"):
                continue
            c.raised(x, y, w, h, *style) if len(style) == 3 else c.pressed(x, y, w, h, style)
            c.reg(name, x, y, w, h, border=3)

    # --- 5. Left-side tabs. Open on the right edge, where they join the window ---
    def draw_tab(tx, ty, rim, face, foot):
        w, h = 24, 22
        c.rect(tx, ty, w, h, N0)
        c.rect(tx + 1, ty + 1, w - 1, h - 2, face)
        c.rect(tx + 1, ty + 1, w - 1, 1, rim)
        c.rect(tx + 1, ty + 1, 1, h - 2, rim)
        c.rect(tx + 1, ty + h - 2, w - 1, 1, foot)

    draw_tab(104, 76, N3, N1, N0)
    c.reg("tab_unselected", 104, 76, 24, 22, border={"left": 4, "top": 4, "right": 2, "bottom": 4})
    draw_tab(132, 76, N5, N3, N1)
    c.rect(133, 78, 2, 18, O2)
    c.rect(133, 80, 2, 14, O3)
    c.reg("tab_selected", 132, 76, 24, 22, border={"left": 4, "top": 4, "right": 2, "bottom": 4})

    # --- 6. Scrollbar track and thumbs (normal & disabled) ---
    c.rect(0, 104, 12, 32, N0)
    c.frame(0, 104, 12, 32, INK, H3)
    c.reg("scrollbar_track", 0, 104, 12, 32, border=2)

    c.raised(16, 104, 8, 16, H4, H3, H1)
    for gy in (108, 110, 112):
        c.rect(18, gy, 4, 1, H1)
    c.reg("scrollbar_thumb", 16, 104, 8, 16, border=2)

    c.raised(28, 104, 8, 16, *STYLES["disabled"])
    c.reg("scrollbar_thumb_disabled", 28, 104, 8, 16, border=2)

    # --- 7. Search box (nine-slice) ---
    c.rect(44, 104, 80, 16, N0)
    c.frame(44, 104, 80, 16, N0, H3)
    c.rect(45, 105, 78, 1, INK)
    c.rect(45, 105, 1, 14, INK)
    c.reg("search_box", 44, 104, 80, 16, border=3)

    # --- 8. Progress bars: the trough, and ten cells of each colour, which the screen lays end to end ---
    c.rect(44, 124, 80, 8, N0)
    c.frame(44, 124, 80, 8, INK, H2)
    c.reg("progress_empty", 44, 124, 80, 8, border=2)
    BARS = {"full": (G3, G2, G1), "warn": (O3, O2, O1), "bad": (RED_H, RED, RED_L), "link": (CYAN_H, CYAN, CYAN_L), "quantum": (Q3, Q2, Q1)}
    for idx, (name, (hi, base, lo)) in enumerate(BARS.items()):
        bx, by = 44 + idx // 3 * 64, 134 + idx % 3 * 7
        for i in range(10):
            c.rect(bx + i * 6, by, 5, 6, base)
            c.rect(bx + i * 6, by, 5, 1, hi)
            c.rect(bx + i * 6, by + 5, 5, 1, lo)
            c.rect(bx + i * 6 + 5, by, 1, 6, N0)
        c.reg("progress_" + name, bx, by, 60, 6)

    # Fire for the generator: the lit picture is uncovered from the bottom as fuel burns, and flickers between three shapes
    FLAMES = [
        ["......1.......", ".....11..1....", "..1..1112.1...", "..11.1222.1...", ".111.122221...", ".1112123221.1.", ".1122233222111", "11223333322211", "11233443332221", "12234444433221", "12344544443321", ".1344555443321", "..34455544332.", "....3444433..."],
        ["........1.....", "...1...11.....", "...11.1121....", ".1.112.122..1.", ".1.1221222.11.", ".11122232211..", ".1122333222111", "11223343322211", "11233444332221", "12334444433221", "12344554443321", ".1344555443321", "..34455443332.", "....3444433..."],
        [".....1........", ".....11...1...", "..1.1121.11...", ".11.1221.1....", ".11112222.1...", ".1112223211.1.", ".1122332221111", "11223333322211", "11233443332211", "12234444332221", "12344544443321", ".1344554443321", "..34455444332.", "....3444433..."],
    ]
    for n, (name, x0, y0) in enumerate((("flame_0", 224, 0), ("flame_1", 208, 16), ("flame_2", 224, 16), ("flame_empty", 208, 0))):
        for j, row in enumerate(FLAMES[n % 3]):
            assert len(row) == 14
            for i, ch in enumerate(row):
                if ch != ".":
                    c.px[x0 + i, y0 + j] = N3 if n == 3 else FIRE[int(ch)]
        c.reg(name, x0, y0, 14, 14)

    # --- 9. Thirty-one 12x12 icons ---
    P = {
        "W": TEXT,    # bright foreground
        "D": DIM,     # shaded silver/grey
        "S": H4,      # darker steel
        "K": INK,     # crisp dark detail/cutout
        "G": G2,      # green
        "g": G3,
        "A": O3,      # amber
        "a": GOLD_H,
        "R": RED,     # red
        "r": RED_L,
        "B": CYAN,    # blue
        "b": CYAN_H,
        "C": O2,      # copper / item box
        "c": O3,
        "k": O1,
        "Q": Q2,      # purple
    }

    ICONS = [
        # Row 1 (y = 156)
        ("icon_sort_name", [
            "............",
            "..WW....AAAA",
            ".W..W......A",
            ".W..W.....A.",
            ".WWWW....A..",
            ".W..W...A...",
            ".W..W..AAAA.",
            "............",
            "..DDDDDDDD..",
            "....DDDD....",
            ".....DD.....",
            "............",
        ]),
        ("icon_sort_count", [
            "............",
            ".WWWWWWWWWW.",
            ".WWWWWWWWWW.",
            "............",
            ".DDDDDDDD...",
            ".DDDDDDDD...",
            "............",
            ".AAAAAA.....",
            ".AAAAAA.....",
            "............",
            ".AAA........",
            "............",
        ]),
        ("icon_sort_mod", [
            "............",
            "....cccc....",
            "..ccCCCCcc..",
            ".cCCCCCCCCc.",
            ".WWCCCCCCDD.",
            ".WWWCCCCDDD.",
            ".WWWWKKDDDD.",
            ".WWWWKKDDDD.",
            "..WWWKKDDD..",
            "...WWKKDD...",
            ".....KK.....",
            "............",
        ]),
        ("icon_ascending", [
            "............",
            ".....WW.....",
            "....WWWW....",
            "...WWWWWW...",
            "..WWWWWWWW..",
            ".WW.WWWW.WW.",
            "....WWWW....",
            "....WWWW....",
            "....DDDD....",
            "....DDDD....",
            "....DDDD....",
            "............",
        ]),
        ("icon_descending", [
            "............",
            "....DDDD....",
            "....DDDD....",
            "....DDDD....",
            "....WWWW....",
            "....WWWW....",
            ".WW.WWWW.WW.",
            "..WWWWWWWW..",
            "...WWWWWW...",
            "....WWWW....",
            ".....WW.....",
            "............",
        ]),
        ("icon_view_all", [
            "............",
            ".WWWW..BBBB.",
            ".WDDW..BbbB.",
            ".WDDW..BbbB.",
            ".WWWW..BBBB.",
            "............",
            ".GGGG..CCCC.",
            ".GggG..CccC.",
            ".GggG..CccC.",
            ".GGGG..CCCC.",
            "............",
            "............",
        ]),
        ("icon_view_stored", [
            "............",
            ".WWWWWWWWWW.",
            ".WDDDDDDDDW.",
            ".WDDWWWWDDW.",
            ".WWWWWWWWWW.",
            ".WDDDDDDDDW.",
            ".WDDGGGGDDW.",
            ".WDDDDDDDDW.",
            ".WDDDDDDDDW.",
            ".WWWWWWWWWW.",
            "............",
            "............",
        ]),
        ("icon_view_craftable", [
            "............",
            ".CCCCCCCCCC.",
            ".CccccccccC.",
            ".CccCccCccC.",
            ".CCCCCCCCCC.",
            ".CccCccCccC.",
            ".CccCccCccC.",
            ".CCCCCCCCCC.",
            ".CkkCkkCkkC.",
            ".CkkCkkCkkC.",
            ".CCCCCCCCCC.",
            "............",
        ]),
        ("icon_height_short", [
            "............",
            "............",
            "............",
            ".WWWWWWWWWW.",
            ".W........W.",
            ".W.BBBBBB.W.",
            ".W........W.",
            ".WWWWWWWWWW.",
            "............",
            "............",
            "............",
            "............",
        ]),
        ("icon_height_tall", [
            "............",
            "............",
            ".WWWWWWWWWW.",
            ".W........W.",
            ".W.BBBBBB.W.",
            ".W........W.",
            ".W.BBBBBB.W.",
            ".W........W.",
            ".W.DDDDDD.W.",
            ".WWWWWWWWWW.",
            "............",
            "............",
        ]),
        ("icon_height_full", [
            ".WWWWWWWWWW.",
            ".W........W.",
            ".W.BBBBBB.W.",
            ".W........W.",
            ".W.BBBBBB.W.",
            ".W........W.",
            ".W.BBBBBB.W.",
            ".W........W.",
            ".W.DDDDDD.W.",
            ".W........W.",
            ".WWWWWWWWWW.",
            "............",
        ]),
        ("icon_clear_network", [
            "............",
            ".BBBBBBBBBB.",
            ".B.G.B....B.",
            ".BBBBBBBBBB.",
            "............",
            ".....WW.....",
            "....WWWW....",
            "...WWWWWW...",
            ".....WW.....",
            ".....DD.....",
            ".....DD.....",
            "............",
        ]),
        ("icon_clear_inventory", [
            "............",
            ".....DD.....",
            ".....DD.....",
            ".....WW.....",
            "...WWWWWW...",
            "....WWWW....",
            ".....WW.....",
            "............",
            ".WWWWWWWWWW.",
            ".W.D.W.D.WW.",
            ".WWWWWWWWWW.",
            "............",
        ]),
        ("icon_import", [
            "............",
            ".DD.........",
            ".DD...GG....",
            ".DD..GGG....",
            ".DD.GGGGGGG.",
            ".DDGGGGGGGG.",
            ".DDGGGGGGGG.",
            ".DD.GGGGGGG.",
            ".DD..GGG....",
            ".DD...GG....",
            ".DD.........",
            "............",
        ]),
        ("icon_export", [
            "............",
            ".........DD.",
            "....CC...DD.",
            "....CCC..DD.",
            ".CCCCCCC.DD.",
            ".CCCCCCCCDD.",
            ".CCCCCCCCDD.",
            ".CCCCCCC.DD.",
            "....CCC..DD.",
            "....CC...DD.",
            ".........DD.",
            "............",
        ]),
        ("icon_stock", [
            "............",
            ".....WW.....",
            "....WWWW....",
            "...WW..WW...",
            "............",
            ".AAAAAAAAAA.",
            ".AAAAAAAAAA.",
            "............",
            "...WW..WW...",
            "....WWWW....",
            ".....WW.....",
            "............",
        ]),
        # Row 2 (y = 172)
        ("icon_store", [
            "............",
            "..BBBBBBBB..",
            ".BbbbbbbbbB.",
            "..BBBBBBBB..",
            ".BDDDDDDDDB.",
            ".B..GGGG..B.",
            "..BBBBBBBB..",
            ".BDDDDDDDDB.",
            ".B..GGGG..B.",
            "..BBBBBBBB..",
            "............",
            "............",
        ]),
        ("icon_sense", [
            "............",
            "............",
            "...WWWWWW...",
            "..W......W..",
            ".W..RRRR..W.",
            "W..RRaaRR..W",
            "W..RRaaRR..W",
            ".W..RRRR..W.",
            "..W......W..",
            "...WWWWWW...",
            "............",
            "............",
        ]),
        ("icon_fluid", [
            "............",
            ".....BB.....",
            "....BBBB....",
            "....BbbB....",
            "...BBbbBB...",
            "..BBbBBBB...",
            "..BBbBBBBB..",
            "..BBBBBBBB..",
            "..BBBBBBBB..",
            "...BBBBBB...",
            "....BBBB....",
            "............",
        ]),
        ("icon_item", [
            "............",
            "..cccccccc..",
            ".cCCCCCCCCc.",
            ".cCCaaaaCCc.",
            ".cCCa..aCCc.",
            ".cCCCCCCCCc.",
            ".cCCkkkkCCc.",
            ".cCCCCCCCCc.",
            ".cCCCCCCCCc.",
            ".kKKKKKKKKk.",
            "..kkkkkkkk..",
            "............",
        ]),
        ("icon_power", [
            "............",
            "......AAA...",
            ".....AAA....",
            "....AAa.....",
            "...AAa......",
            "..AAAAAAA...",
            "..aaaaAAA...",
            ".....AAA....",
            "....AAA.....",
            "...AA.......",
            "..AA........",
            "............",
        ]),
        ("icon_redstone", [
            "............",
            "....RRRR....",
            "...RRaaRR...",
            "...RRaaRR...",
            "....RRRR....",
            "..r..CC..r..",
            ".....CC.....",
            ".....CC.....",
            ".....Ck.....",
            ".....Ck.....",
            ".....kk.....",
            "............",
        ]),
        ("icon_gear", [
            "............",
            "....WWWW....",
            ".WW.WWWW.WW.",
            ".WWWWWWWWWW.",
            "..WWKKKKWW..",
            ".WWWKKKKWWW.",
            ".WWWKKKKWWW.",
            "..WWKKKKWW..",
            ".DDDDDDDDDD.",
            ".DD.DDDD.DD.",
            "....DDDD....",
            "............",
        ]),
        ("icon_jobs", [
            "............",
            ".GG..WWWWWW.",
            ".GG..WWWWWW.",
            "............",
            ".GG..BBBBBB.",
            ".GG..BBBBBB.",
            "............",
            ".AA..DDDDDD.",
            ".AA..DDDDDD.",
            "............",
            "............",
            "............",
        ]),
        ("icon_files", [
            "............",
            ".WWWWWW.....",
            ".WbbbbWW....",
            ".WWWWWWW....",
            ".WbbbWDDDD..",
            ".WWWWWDDDD..",
            ".WbbWAAAAAA.",
            ".WWWWADDDDA.",
            ".WWWWADGGDA.",
            ".....ADDDDA.",
            ".....AAAAAA.",
            "............",
        ]),
        ("icon_lock", [
            "............",
            "...DDDDDD...",
            "..DD....DD..",
            "..DD....DD..",
            "..DD....DD..",
            ".AAAAAAAAAA.",
            ".AaaaaaaaaA.",
            ".AAAAKKAAAA.",
            ".AAAAKKAAAA.",
            ".AAAAAAAAAA.",
            ".AAAAAAAAAA.",
            "............",
        ]),
        ("icon_warning", [
            "............",
            ".....AA.....",
            "....AAAA....",
            "....AaaA....",
            "...AAKKAA...",
            "..AAAKKAAA..",
            "..AAAKKAAA..",
            ".AAAAKKAAAA.",
            ".AAAAAAAAAA.",
            ".AAAAKKAAAA.",
            ".AAAAAAAAAA.",
            "............",
        ]),
        ("icon_play", [
            "............",
            "..GG........",
            "..GGGG......",
            "..GgggGG....",
            "..GgggggGG..",
            "..GGGGGGGG..",
            "..GGGGGGGG..",
            "..GGGGGG....",
            "..GGGG......",
            "..GG........",
            "............",
            "............",
        ]),
        ("icon_stop", [
            "............",
            "............",
            "..RRRRRRRR..",
            "..RrrrrrrR..",
            "..RRRRRRRR..",
            "..RRRRRRRR..",
            "..RRRRRRRR..",
            "..RRRRRRRR..",
            "..RrrrrrrR..",
            "..RRRRRRRR..",
            "............",
            "............",
        ]),
        ("icon_map", [
            "............",
            "....BBBB....",
            "....BbbB....",
            ".....DD.....",
            "..DDDDDDDD..",
            "..DD....DD..",
            ".WWWW..GGGG.",
            ".WDDW..GggG.",
            ".WWWW..GGGG.",
            "....D.......",
            "....DDDDAA..",
            "........AA..",
        ]),
        ("icon_snapshot", [
            "............",
            "....WWWW....",
            ".WWWWWWWWWW.",
            ".WDDDDDDDDW.",
            ".WDDbbbbDDW.",
            ".WDbBBBBbDW.",
            ".WDbBWWBbDW.",
            ".WDDbbbbDDW.",
            ".WDDDDDDDDW.",
            ".WWWWWWWWWW.",
            "............",
            "............",
        ]),
        ("icon_eject", [
            "............",
            ".....WW.....",
            "....WWWW....",
            "...WWWWWW...",
            "..WWWWWWWW..",
            ".WWWWWWWWWW.",
            "............",
            "............",
            ".DDDDDDDDDD.",
            ".WWWWWWWWWW.",
            "............",
            "............",
        ]),
    ]

    for idx, (name, rows) in enumerate(ICONS):
        col, row = idx % 16, idx // 16
        c.draw_icon(name, col * 16, 156 + row * 16, rows, P)

    diagrams(c)
    motherboard(c)
    computer(c)
    welder(c)
    c.save()
    wallpaper()


if __name__ == "__main__":
    build()
