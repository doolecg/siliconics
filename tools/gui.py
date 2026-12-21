"""Generate textures/gui/widgets.png (256x768) and textures/gui/widgets.json in the style of the logo: ink outline, silver rim, stepped steel and gold."""
import json
import math
from pathlib import Path
from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "textures" / "gui"

# Exact palette from design/index.html :root CSS
def rgba(hex_str, a=255):
    h = hex_str.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)

C_PANEL = rgba("#3b4048")
C_EDGE  = rgba("#16181c")
C_DEEP  = rgba("#0b0c0e")
C_HI    = rgba("#646b75")
C_LO    = rgba("#2d3138")
C_SLOT  = rgba("#212429")
C_MID   = rgba("#4d535c")
C_ALU   = rgba("#a3aab1")
C_ALU_H = rgba("#c4cacf")
C_ALU_L = rgba("#828a93")
C_TEXT  = rgba("#eceff1")
C_DIM   = rgba("#a9b1b9")
C_OK    = rgba("#5fc48a")
C_OK_H  = rgba("#87d3a7")
C_OK_L  = rgba("#3f9464")
C_WARN  = rgba("#e2b04a")
C_WARN_H= rgba("#eed083")
C_WARN_L= rgba("#a87d28")
C_BAD   = rgba("#e0605a")
C_BAD_H = rgba("#eb8f8a")
C_BAD_L = rgba("#a43c38")
C_LINK  = rgba("#5aa9e6")
C_LINK_H= rgba("#8cc5f0")
C_LINK_L= rgba("#3878ab")
C_Q     = rgba("#b99be0")
# Gold of the logo's lettering, from its lit edge down to the copper foot
C_GOLD_H = rgba("#f3dc8c")
C_GOLD   = rgba("#dcb754")
C_GOLD_L = rgba("#b98f34")
C_GOLD_D = rgba("#8a6722")
C_FOOT   = rgba("#94502c")
C_WHITE  = rgba("#e4e8ea")
C_INK    = rgba("#0a0b0d")
C_ITEM  = rgba("#d68c57")
C_ITEM_H= rgba("#eeb888")
C_ITEM_L= rgba("#94502c")
C_VIOLET = rgba("#7a5ca3")
C_TEAL_H = rgba("#7cbcb6")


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

    def box(self, x, y, w, h, fill, edge, hi, lo):
        self.rect(x, y, w, h, edge)
        self.rect(x + 1, y + 1, w - 2, h - 2, fill)
        self.frame(x + 1, y + 1, w - 2, h - 2, hi, lo)

    def reg(self, name, x, y, w, h, border=None):
        entry = {"x": x, "y": y, "w": w, "h": h}
        if border is not None:
            entry["border"] = border
        self.regions[name] = entry

    def raised(self, x, y, w, h, rim, face, foot):
        """A raised plate: ink edge, lit rim along the top and left, a flat face and a two pixel foot, like the logo's letters."""
        self.rect(x, y, w, h, C_INK)
        self.rect(x + 1, y + 1, w - 2, h - 2, face)
        self.rect(x + 1, y + 1, w - 2, 1, rim)
        self.rect(x + 1, y + 1, 1, h - 4, rim)
        self.rect(x + 1, y + h - 3, w - 2, 2, foot)

    def pressed(self, x, y, w, h, line):
        """A plate pushed into the casing. The line round it tells a chosen button from one held down."""
        self.rect(x, y, w, h, C_INK)
        self.rect(x + 1, y + 1, w - 2, h - 2, line)
        self.rect(x + 2, y + 2, w - 4, h - 4, C_SLOT)
        self.rect(x + 2, y + 2, w - 4, 1, C_DEEP)

    def draw_icon(self, name, x0, y0, rows, palette):
        assert len(rows) == 12 and all(len(r) == 12 for r in rows), f"{name}: must be 12x12"
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch != ".":
                    self.px[x0 + i, y0 + j] = palette[ch]
                elif any(0 <= i + a < 12 and 0 <= j + b < 12 and rows[j + b][i + a] not in ".K" for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    self.px[x0 + i, y0 + j] = C_INK
        self.reg(name, x0, y0, 12, 12)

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
                c.raised(x0 + x, y0 + y, bw, bh, rim, face, foot)

            def line(*points, hot=(C_GOLD, C_GOLD_L)):
                """A channel cut in the casing, two pixels wide inside an ink edge."""
                runs = [(min(a[0], b[0]), min(a[1], b[1]), abs(a[0] - b[0]) + 2, abs(a[1] - b[1]) + 2) for a, b in zip(points, points[1:])]
                for x, y, bw, bh in runs:
                    box(max(0, x - 1), max(0, y - 1), min(w, x + bw + 1) - max(0, x - 1), min(h, y + bh + 1) - max(0, y - 1), C_INK)
                for x, y, bw, bh in runs:
                    box(x, y, bw, bh, hot[0] if lit else C_MID)
                    if bh == 2:
                        box(x, y + 1, bw, 1, hot[1] if lit else C_LO)

            paint(box, plate, line, lit)
            c.reg(name + state, x0, y0, w, h)

    def disc(box, cx, cy, r, col, inner=0):
        for y in range(int(cy - r), int(cy + r) + 1):
            for x in range(int(cx - r), int(cx + r) + 1):
                if inner ** 2 < (x + .5 - cx) ** 2 + (y + .5 - cy) ** 2 <= r ** 2:
                    box(x, y, 1, 1, col)

    def tank(box, plate, line, lit):
        box(0, 0, 12, 54, C_INK)
        box(1, 1, 10, 52, C_LINK if lit else C_SLOT)
        box(1, 1, 2, 52, C_LINK_H if lit else C_DEEP)
        box(9, 1, 2, 52, C_LINK_L if lit else C_SLOT)
        for y in range(7, 53, 6):
            box(7, y, 4, 1, C_LINK_L if lit else C_MID)

    def water_tank(box, plate, line, lit):
        # A glass pipe between two steel caps. The screen draws the game's own water in it, and the lit picture over that: its marks and shine.
        if not lit:
            box(0, 0, 12, 54, C_INK)
            box(1, 3, 10, 48, C_SLOT)
            box(2, 3, 2, 48, C_DEEP)
            for y in (1, 51):
                box(1, y, 10, 2, C_ALU_L)
                box(1, y, 10, 1, C_ALU_H)
        for y in range(13, 50, 6):
            box(8, y, 3, 1, C_INK if lit else C_MID)

    def litho(box, plate, line, lit):
        line((0, 10), (12, 10), (12, 45))
        line((0, 45), (32, 45))
        line((61, 45), (101, 45))
        # Column under the mask, then the light spreading down on to the wafer
        plate(37, 18, 19, 8, C_ITEM_H, C_ITEM, C_ITEM_L)
        for y in range(26, 41):
            r = 3 + (y - 26) // 2
            box(46 - r, y, 2 * r + 1, 1, C_LO if not lit else C_Q if y % 4 < 2 else C_VIOLET)
            if lit:
                box(45, y, 3, 1, C_WHITE)
        plate(31, 41, 31, 11, C_ALU_H, C_ALU, C_HI)
        for x in range(35, 59, 4):
            box(x, 43, 3, 2, C_GOLD if lit else C_HI)
            box(x, 46, 3, 2, C_GOLD_L if lit else C_HI)

    def generator(box, plate, line, lit):
        blue = (C_LINK_H, C_LINK)
        line((30, 8), (62, 8), (62, 22), hot=(C_WHITE, C_ALU_H))
        line((74, 33), (119, 33))
        # Boiler over the fire
        plate(0, 0, 31, 17, C_ALU_H, C_ALU, C_HI)
        box(4, 4, 22, 8, C_INK)
        box(5, 7 if lit else 9, 20, 4 if lit else 2, blue[1] if lit else C_LINK_L)
        for x, y in ((8, 5), (14, 6), (19, 5)):
            box(x, y, 2, 1, C_WHITE if lit else C_INK)
        # Turbine
        disc(box, 63, 34, 13, C_INK)
        disc(box, 63, 34, 12, C_ALU, 10)
        disc(box, 63, 34, 10, C_SLOT)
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
                    box(cx + x, cy + y, 1, 1, C_GOLD if lit else C_MID)
                elif r > 3.4 and at < 30:
                    box(cx + x, cy + y, 1, 1, (C_WHITE if at < 10 else C_ALU) if lit else C_HI)

    def bench(box, plate, line, lit):
        line((0, 15), (34, 15))
        line((58, 15), (106, 15))
        line((26, 29), (26, 22), (36, 22))
        line((66, 29), (66, 22), (56, 22))
        # An open drive on the mat, with its arm
        disc(box, 47, 15.5, 14, C_INK)
        disc(box, 47, 15.5, 13, C_ALU_H if lit else C_HI)
        disc(box, 47, 15.5, 10, C_ALU if lit else C_MID, 6)
        disc(box, 47, 15.5, 4, C_INK)
        disc(box, 47, 15.5, 3, C_GOLD if lit else C_ALU_L)
        for i in range(8):
            box(58 - i, 4 + i, 3, 2, C_ITEM if lit else C_ITEM_L)

    def condenser(box, plate, line, lit):
        line((0, 19), (36, 19))
        line((54, 19), (89, 19))
        box(34, 12, 23, 16, C_INK)
        if lit:
            box(40, 15, 11, 10, C_VIOLET)
            box(41, 16, 8, 7, C_Q)
            box(43, 17, 4, 4, C_WHITE)
        else:
            for x, y in ((37, 15), (43, 23), (52, 16), (47, 18), (39, 21), (53, 23)):
                box(x, y, 2, 2, C_HI)

    def scanner(box, plate, line, lit):
        line((0, 19), (20, 19))
        line((50, 19), (70, 19))
        plate(17, 0, 38, 7, C_ALU_H, C_ALU, C_HI)
        box(19, 7, 34, 22, C_INK)
        plate(17, 28, 38, 6, C_ALU_L, C_MID, C_LO)
        # The sample: a plain shape when cold, read as rows of data when scanned
        for j, n in enumerate((6, 12, 16, 16, 16, 12, 6)):
            for i in range(0, n, 2):
                box(36 - n // 2 + i, 8 + j * 3, 1 if lit else 2, 2, (C_TEAL_H if (i + j * 3) % 5 else C_WHITE) if lit else C_LO)

    def replicator(box, plate, line, lit):
        line((0, 19), (20, 19))
        line((50, 19), (70, 19))
        box(22, 4, 28, 27, C_INK)
        plate(18, 0, 36, 7, C_GOLD_H, C_GOLD, C_GOLD_D)
        plate(18, 28, 36, 6, C_GOLD, C_GOLD_L, C_GOLD_D)
        if lit:
            for x in (25, 46):
                box(x, 7, 1, 21, C_VIOLET)
            # A block, built from the bottom up
            box(29, 12, 14, 15, C_Q)
            box(29, 12, 14, 4, C_WHITE)
            box(36, 16, 7, 11, C_VIOLET)
        else:
            for x, y, bw, bh in ((29, 12, 14, 1), (29, 26, 14, 1), (29, 12, 1, 15), (42, 12, 1, 15), (29, 16, 14, 1), (36, 16, 1, 10)):
                box(x, y, bw, bh, C_LO)

    def coil(box, plate, line, lit):
        # Coolant winding past the stages of the cryostat
        points = [(0, 1)]
        for i in range(8):
            x = 6 + i * 20
            points += [(x, 1), (x, 9), (x + 10, 9), (x + 10, 1)]
        line(*points, (158, 1), hot=(C_LINK_H, C_LINK))

    pair("tank", ((208, 192), (222, 192)), 12, 54, tank)
    pair("water_tank", ((162, 418), (176, 418)), 12, 54, water_tank)
    pair("litho", ((0, 192), (104, 192)), 103, 54, litho)
    pair("generator", ((0, 248), (122, 248)), 121, 54, generator)
    pair("bench", ((0, 304), (110, 304)), 108, 31, bench)
    pair("condenser", ((0, 337), (92, 337)), 91, 34, condenser)
    pair("scanner", ((0, 373), (74, 373)), 72, 34, scanner)
    pair("replicator", ((0, 409), (74, 409)), 72, 34, replicator)
    pair("coil", ((0, 445), (0, 458)), 160, 12, coil)

    # The turbine turning. The screen lays these over the lit picture one after another.
    for i in range(6):
        x0, y0 = 150 + i % 3 * 22, 374 + i // 3 * 22
        cut = lambda x, y, w, h, col: c.rect(x0 + x, y0 + y, w, h, col)
        disc(cut, 10, 10, 10, C_SLOT)
        wheel(cut, 10, 10, i / 6, True)
        c.reg(f"rotor_{i}", x0, y0, 20, 20)

    # The condenser's two jaws, which close on the matter
    for y0, name, step in ((337, "jaw_top", 1), (349, "jaw_bottom", -1)):
        for j in range(10):
            inset = max(0, j - 5) if step > 0 else max(0, 4 - j)
            c.rect(190 + inset, y0 + j, 21 - 2 * inset, 1, C_INK)
            if 0 < j < 9:
                c.rect(191 + inset, y0 + j, 19 - 2 * inset, 1, (C_ALU_H if j < 3 else C_ALU if j < 6 else C_HI))
        c.reg(name, 190, y0, 21, 10)


def motherboard(c):
    """The board of a computer and what is soldered to it. The screen lays the sockets a board has over it, and draws the traces."""
    pcb, plane, dark, light, silk, via = map(rgba, ("#17402f", "#1c4a37", "#0c2118", "#2a6048", "#9fd0b5", "#7f8f4a"))
    black, black_h, black_l = rgba("#1a1c20"), rgba("#3a3e46"), rgba("#101114")
    x0, y0, w, h = 0, 480, 196, 116
    r = lambda x, y, bw, bh, col: c.rect(x0 + x, y0 + y, bw, bh, col)

    def chip(x, y, bw, bh):
        for i in range(x + 1, x + bw - 1, 2):
            r(i, y - 1, 1, bh + 2, C_ALU_L)
        r(x, y, bw, bh, black)
        r(x, y, bw, 1, black_h)
        r(x + 1, y + bh - 2, 1, 1, silk)

    r(0, 0, w, h, dark)
    r(1, 1, w - 2, h - 2, pcb)
    r(1, 1, w - 2, 1, light)
    r(1, 1, 1, h - 2, light)
    # Copper planes under the lacquer, with a stepped corner
    for x, y, bw, bh in ((4, 13, 23, 33), (70, 12, 94, 36), (28, 54, 42, 58), (78, 56, 72, 40), (152, 56, 42, 40)):
        r(x + 2, y, bw - 4, bh, plane)
        r(x, y + 2, bw, bh - 4, plane)
    for x, y in ((6, 15), (22, 43), (71, 50), (74, 44), (90, 52), (124, 51), (148, 53), (79, 62), (79, 90), (96, 60), (96, 92), (70, 112), (136, 108), (160, 114), (190, 48), (166, 13), (29, 50), (36, 112)):
        r(x, y, 2, 2, via)
        r(x, y, 1, 1, C_GOLD_H)
    # Screw holes
    for x, y in ((3, 3), (188, 3), (3, 108)):
        r(x, y, 5, 5, C_ALU_L)
        r(x + 1, y + 1, 3, 3, C_INK)
        r(x, y, 5, 1, C_ALU_H)
    # Power stage: chokes and capacitors beside the socket
    for x in (61, 67, 73):
        r(x, 3, 5, 6, C_MID)
        r(x, 3, 5, 1, C_ALU)
        r(x + 1, 5, 3, 2, black)
    for x in (9, 15, 21):
        r(x, 41, 4, 5, C_INK)
        r(x, 41, 4, 4, C_ALU)
        r(x, 41, 4, 1, C_WHITE)
        r(x, 42, 2, 3, C_ALU_H)
    # Clock battery
    for y in range(14):
        for x in range(14):
            d = math.hypot(x - 6.5, y - 6.5)
            if d <= 7:
                r(80 + x, 68 + y, 1, 1, C_INK if d > 6 else C_ALU_H if x + y < 11 else C_ALU)
    r(84, 74, 5, 1, C_HI)
    r(86, 72, 1, 5, C_HI)
    # Chipset under a finned block
    r(99, 96, 33, 19, C_INK)
    r(100, 97, 31, 17, C_HI)
    for x in range(101, 131, 4):
        r(x, 97, 2, 17, C_ALU)
        r(x, 97, 2, 1, C_WHITE)
        r(x, 112, 2, 2, C_ALU_L)
    chip(80, 99, 12, 9)
    for x, y in ((80, 90), (84, 90), (88, 90), (30, 53), (34, 53), (134, 112), (138, 112), (168, 43), (172, 43)):
        r(x, y, 3, 2, C_ALU_L)
        r(x + 1, y, 1, 2, rgba("#8a6a4a"))
    c.reg("mb_board", x0, y0, w, h)

    def part(name, x, y, bw, bh):
        nonlocal x0, y0
        x0, y0 = x, y
        c.reg(name, x, y, bw, bh)

    # Processor socket: a steel frame with its lever, and the contacts round the slot
    part("mb_cpu", 198, 480, 36, 36)
    r(0, 0, 36, 36, C_INK)
    r(1, 1, 34, 34, C_ALU)
    r(1, 1, 34, 1, C_WHITE)
    r(1, 1, 1, 34, C_ALU_H)
    r(1, 33, 34, 2, C_HI)
    r(4, 4, 28, 28, black)
    for y in range(5, 31, 2):
        for x in range(5, 31, 2):
            r(x, y, 1, 1, C_GOLD_L)
    r(33, 5, 1, 24, C_WHITE)
    r(32, 28, 3, 3, C_HI)
    # Memory slot with its two latches
    part("mb_dimm", 236, 480, 18, 35)
    r(4, 0, 10, 35, C_INK)
    r(5, 1, 8, 33, black)
    r(5, 1, 1, 33, black_h)
    r(8, 3, 2, 29, C_GOLD_L)
    for y in (0, 31):
        r(3, y, 12, 4, C_INK)
        r(4, y + 1, 10, 2, C_ALU_H)
    # Card slot: the long edge connector runs on from the slot
    part("mb_pcie", 0, 600, 42, 11)
    r(0, 0, 42, 11, C_INK)
    r(0, 1, 41, 9, black)
    r(0, 1, 41, 1, black_h)
    r(0, 4, 37, 3, black_l)
    for x in range(1, 36, 2):
        if x not in (11, 13):
            r(x, 5, 1, 1, C_GOLD)
    r(37, 2, 3, 7, C_ALU_L)
    # M.2: a bare drive's outline and the screw that holds its end
    part("mb_m2", 44, 600, 24, 12)
    r(0, 1, 20, 10, silk)
    r(0, 2, 19, 8, dark)
    for y in range(3, 9, 2):
        r(0, y, 2, 1, C_GOLD)
    r(18, 3, 6, 6, C_INK)
    r(19, 4, 4, 4, C_ALU)
    r(19, 4, 4, 1, C_WHITE)
    r(20, 6, 2, 1, C_HI)
    # Supply connector: the pins beside the slot
    part("mb_psu", 70, 600, 26, 36)
    r(0, 0, 26, 36, C_INK)
    r(1, 1, 24, 34, black)
    r(1, 1, 24, 1, black_h)
    r(1, 1, 1, 34, black_h)
    for y in range(3, 33, 3):
        r(21, y, 3, 2, C_GOLD)
        r(22, y, 1, 1, C_INK)
    # Fan header and the plate the cooler bolts to
    part("mb_cooler", 98, 600, 22, 22)
    r(0, 0, 22, 22, C_INK)
    r(1, 1, 20, 20, C_HI)
    r(1, 1, 20, 1, C_ALU_H)
    r(1, 1, 1, 20, C_ALU)
    # Drive port
    part("mb_sata", 122, 600, 20, 20)
    r(0, 0, 20, 20, C_INK)
    r(1, 1, 18, 18, rgba("#5e2f2c"))
    r(1, 1, 18, 1, rgba("#a8544c"))
    # The empty case, before a board is in
    part("mb_tray", 0, 640, w, h)
    r(0, 0, w, h, C_INK)
    r(1, 1, w - 2, h - 2, C_LO)
    r(1, 1, w - 2, 1, C_EDGE)
    r(1, h - 2, w - 2, 1, C_MID)
    for x in (10, 98, 184):
        for y in (10, 100):
            r(x - 3, y - 3, 7, 7, C_EDGE)
            r(x - 2, y - 2, 5, 5, C_GOLD_L)
            r(x - 2, y - 2, 5, 1, C_GOLD_H)
            r(x - 1, y - 1, 3, 3, C_INK)
    for x in range(40, 160, 6):
        for y in (80, 86, 92):
            r(x, y, 3, 3, C_EDGE)


def build():
    c = Canvas(256, 768)

    # --- 1. Main steel panel with a silver title bar (nine-slice) ---
    def panel(x, y, w, h):
        """Ink edge, a two step rim that is bright on the top and left, and a flat face for text."""
        c.rect(x, y, w, h, C_INK)
        c.rect(x + 1, y + 1, w - 2, h - 2, C_PANEL)
        c.frame(x + 1, y + 1, w - 2, h - 2, C_ALU_H, C_MID)
        c.frame(x + 2, y + 2, w - 4, h - 4, C_ALU_L, C_LO)
        c.px[x + 1, y + 1] = C_WHITE

    px, py, pw, ph = 0, 0, 64, 48
    panel(px, py, pw, ph)
    # Title bar, shaded down in steps like the logo's silver letters
    for y, h, col in ((1, 1, C_WHITE), (2, 8, C_ALU_H), (10, 5, C_ALU), (15, 2, C_ALU_L), (17, 1, C_HI), (18, 1, C_INK), (19, 1, C_LO)):
        c.rect(px + 1, py + y, pw - 2, h, col)
    c.rect(px + 1, py + 1, 1, 15, C_WHITE)
    c.reg("panel", px, py, pw, ph, border={"left": 14, "top": 20, "right": 14, "bottom": 6})

    # Plain steel panel (no title bar, for drawers/tooltips)
    panel(68, 0, 32, 32)
    c.reg("panel_plain", 68, 0, 32, 32, border=4)

    # Dark recessed inset (nine-slice)
    c.rect(104, 0, 32, 32, C_SLOT)
    c.frame(104, 0, 32, 32, C_INK, C_ALU_L)
    c.frame(105, 1, 30, 30, C_DEEP, C_LO)
    c.reg("inset", 104, 0, 32, 32, border=3)

    # --- 2. Slot (18x18), slot highlight, slot selected ---
    c.rect(140, 0, 18, 18, C_SLOT)
    # An opening in the casing: ink where the light cannot reach, a lit lip on the right and below
    c.frame(140, 0, 18, 18, C_INK, C_HI)
    c.rect(141, 1, 16, 1, C_EDGE)
    c.rect(141, 1, 1, 16, C_EDGE)
    c.px[140, 17] = C_MID
    c.px[157, 0] = C_MID
    c.reg("slot", 140, 0, 18, 18)

    c.rect(163, 1, 16, 16, (255, 255, 255, 72))
    c.reg("slot_highlight", 162, 0, 18, 18)

    c.frame(184, 0, 18, 18, C_TEXT, C_TEXT)
    c.reg("slot_selected", 184, 0, 18, 18)

    # --- 3. LEDs: off, green, amber, red, blue (6x6 each) ---
    leds = [
        ("led_off",   C_LO,   C_MID,    C_SLOT),
        ("led_green", C_OK,   C_OK_H,   C_OK_L),
        ("led_amber", C_WARN, C_WARN_H, C_WARN_L),
        ("led_red",   C_BAD,  C_BAD_H,  C_BAD_L),
        ("led_blue",  C_LINK, C_LINK_H, C_LINK_L),
    ]
    for idx, (name, base, hi, lo) in enumerate(leds):
        lx, ly = 140 + idx * 8, 22
        c.rect(lx, ly, 6, 6, C_INK)
        c.rect(lx + 1, ly + 1, 4, 4, base)
        c.px[lx + 1, ly + 1] = hi
        c.px[lx + 2, ly + 1] = hi
        c.px[lx + 1, ly + 2] = hi
        c.px[lx + 4, ly + 4] = lo
        c.reg(name, lx, ly, 6, 6)

    # --- 4. Buttons (nine-slices: normal, hover, pressed, disabled, active) ---
    # Rim, face and foot of a raised plate, or the one line colour of a pressed one
    STYLES = {
        "normal":   (C_ALU_L, C_MID, C_LO),
        "hover":    (C_ALU_H, C_HI, C_PANEL),
        "pressed":  C_HI,
        "disabled": (C_MID, C_PANEL, C_LO),
        "active":   C_GOLD_L,
    }
    for idx, (state, style) in enumerate(STYLES.items()):
        # Small square buttons (16x16, fits 12x12 icon with 2px frame+bevel)
        small = "small_button" if state == "normal" else "small_button_" + state
        for name, x, y, w, h in (("button_" + state, idx * 44, 52, 40, 20), (small, idx * 20, 76, 16, 16)):
            c.raised(x, y, w, h, *style) if len(style) == 3 else c.pressed(x, y, w, h, style)
            c.reg(name, x, y, w, h, border=3)

    # --- 5. Left-side tabs (unselected and selected, matching .tabs in design/index.html) ---
    # Open on right edge (joins into main panel border)
    def draw_tab(tx, ty, rim, face, foot):
        w, h = 24, 22
        c.rect(tx, ty, w, h, C_INK)
        c.rect(tx + 1, ty + 1, w - 1, h - 2, face)
        c.rect(tx + 1, ty + 1, w - 1, 1, rim)
        c.rect(tx + 1, ty + 1, 1, h - 2, rim)
        c.rect(tx + 1, ty + h - 2, w - 1, 1, foot)

    draw_tab(104, 76, C_MID, C_LO, C_SLOT)
    c.reg("tab_unselected", 104, 76, 24, 22, border={"left": 4, "top": 4, "right": 2, "bottom": 4})
    draw_tab(132, 76, C_GOLD, C_PANEL, C_LO)
    c.reg("tab_selected", 132, 76, 24, 22, border={"left": 4, "top": 4, "right": 2, "bottom": 4})

    # --- 6. Scrollbar track and thumbs (normal & disabled) ---
    c.rect(0, 104, 12, 32, C_DEEP)
    c.frame(0, 104, 12, 32, C_INK, C_ALU_L)
    c.reg("scrollbar_track", 0, 104, 12, 32, border=2)

    c.raised(16, 104, 8, 16, C_WHITE, C_ALU, C_HI)
    for gy in (109, 111, 113):
        c.rect(18, gy, 4, 1, C_MID)
    c.reg("scrollbar_thumb", 16, 104, 8, 16, border=2)

    c.raised(28, 104, 8, 16, *STYLES["disabled"])
    c.reg("scrollbar_thumb_disabled", 28, 104, 8, 16, border=2)

    # --- 7. Search box (nine-slice) ---
    c.rect(44, 104, 80, 16, C_SLOT)
    c.frame(44, 104, 80, 16, C_INK, C_ALU_L)
    c.frame(45, 105, 78, 14, C_DEEP, C_LO)
    c.reg("search_box", 44, 104, 80, 16, border=3)

    # --- 8. Progress bars (empty, full, warn, bad) ---
    c.rect(44, 124, 80, 8, C_SLOT)
    c.frame(44, 124, 80, 8, C_INK, C_HI)
    c.rect(45, 125, 78, 1, C_DEEP)
    c.reg("progress_empty", 44, 124, 80, 8, border=2)

    def draw_bar(bx, by, base, hi, lo):
        c.rect(bx, by, 80, 8, C_INK)
        c.rect(bx + 1, by + 1, 78, 6, base)
        c.rect(bx + 1, by + 1, 78, 2, hi)
        c.rect(bx + 1, by + 6, 78, 1, lo)

    draw_bar(44, 134, C_OK, C_OK_H, C_OK_L)
    c.reg("progress_full", 44, 134, 80, 8, border=2)

    draw_bar(128, 124, C_WARN, C_WARN_H, C_WARN_L)
    c.reg("progress_warn", 128, 124, 80, 8, border=2)

    draw_bar(128, 134, C_BAD, C_BAD_H, C_BAD_L)
    c.reg("progress_bad", 128, 134, 80, 8, border=2)

    draw_bar(44, 144, C_LINK, C_LINK_H, C_LINK_L)
    c.reg("progress_link", 44, 144, 80, 8, border=2)

    # Fire for the generator: the lit picture is uncovered from the bottom as fuel burns
    FLAME = ["......o.......", ".....oo..o....", "..o..ooo.oo...", "..oo.oooo.o...", ".ooo.oooooo...", ".oooooyoooo.o.", ".oooyyyyoooooo", "oooyyyyyyooooo",
             "oooywwyyyyoooo", "ooyywwwyyyoooo", "oyywwwwwyyyooo", ".yywwwwwwyyoo.", "..yywwwwyyyo..", "....yyyyyy...."]
    for x0, name, inks in ((208, "flame_empty", dict(o=C_LO, y=C_LO, w=C_LO)), (224, "flame_full", dict(o=C_ITEM_L, y=C_WARN, w=C_GOLD_H))):
        for j, row in enumerate(FLAME):
            for i, ch in enumerate(row):
                if ch != ".":
                    c.px[x0 + i, j] = inks[ch]
        c.reg(name, x0, 0, 14, 14)

    # --- 9. Thirty-one 12x12 icons ---
    P = {
        "W": C_TEXT,    # bright foreground
        "D": C_DIM,     # shaded silver/grey
        "S": C_HI,      # darker steel
        "K": C_INK,     # crisp dark detail/cutout
        "G": C_OK,      # green
        "g": C_OK_H,
        "A": C_WARN,    # amber / gold
        "a": C_WARN_H,
        "R": C_BAD,     # red
        "r": C_BAD_L,
        "B": C_LINK,    # blue
        "b": C_LINK_H,
        "C": C_ITEM,    # copper / item box
        "c": C_ITEM_H,
        "k": C_ITEM_L,
        "Q": C_Q,       # purple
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
    c.save()


if __name__ == "__main__":
    build()
