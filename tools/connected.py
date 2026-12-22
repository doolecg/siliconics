"""The joined clean room blocks, the doors and controller that sit among them, and the dyed cable strands.

Runs after blocks_more.py and parts_more.py, whose strand it recolours and whose door and controller fittings it reframes.
"""
from PIL import Image
import blocks_more as B
from blocks import Face, S, C, P, B as BLUE, OUT

PART = OUT.parent / "part"
# File suffix, and whether the face joins beside, above or below, and diagonally. Mirrors core's Joined.
TILES = (("", False, False, False), ("_h", True, False, False), ("_v", False, True, False), ("_corner", True, True, False), ("_none", True, True, True))
FRAME, SHADE, WHITE = S + 6, S + 7, S + 8
GLINT = {(3, 4): S + 9, (4, 3): S + 9, (4, 4): S + 9, (5, 3): BLUE + 4, (3, 5): BLUE + 4, (11, 12): BLUE + 4, (12, 11): BLUE + 4}
LOUVRE = (S + 4, S + 8, S + 7, S + 6)
# Vanilla's dye colours, pulled a little towards grey to sit with the other strands.
DYES = dict(white=(222, 229, 229), orange=(218, 126, 50), magenta=(178, 86, 170), light_blue=(75, 162, 192), yellow=(232, 201, 75), lime=(124, 176, 52),
            pink=(218, 138, 163), gray=(72, 79, 82), light_gray=(150, 151, 146), cyan=(41, 138, 140), purple=(126, 62, 163), blue=(64, 72, 152),
            brown=(122, 84, 56), green=(91, 115, 41), red=(159, 55, 47), black=(36, 36, 41))


def edges(side, vertical, diagonal):
    """For each pixel of a tile: how far the nearest unjoined neighbour is (1, 2, 3 or more) and whether it is below or right."""
    def open_at(x, y):
        dx, dy = x // 16, y // 16
        if dx and dy: return not diagonal
        return bool(dx and not side) or bool(dy and not vertical)
    near = lambda x, y, lo, hi: any(open_at(x + i, y + j) for i in range(lo, hi + 1) for j in range(lo, hi + 1))
    out = {}
    for y in range(16):
        for x in range(16):
            reach = next((r for r in (1, 2, 3) if near(x, y, -r, r)), 4)
            out[x, y] = reach, near(x, y, -1, 2)
    return out


def wall(x, y, reach, low):
    if reach == 1: return FRAME
    if reach == 2: return S + 7 if low else S + 9
    # One faint line where two blocks meet, so a large wall still reads as panels.
    return SHADE if low or x == 0 or y == 0 else WHITE


def glass(x, y, reach, low):
    if reach == 1: return FRAME
    if reach == 2: return S + 6 if low else WHITE
    return GLINT.get((x, y))


def filter_bank(x, y, reach, low):
    if reach == 1: return FRAME
    if reach == 2: return SHADE if low else WHITE
    return S + 5 if reach == 3 else LOUVRE[y % 4]


def panel(lit):
    """The shell of a quantum computer: dark steel plates whose seams light up once it is whole."""
    seam, shade = (P + 3, P + 1) if lit else (S + 1, S)
    def paint(x, y, reach, low):
        if reach == 1: return S + 6
        if reach == 2: return S + 2 if low else S + 5
        if reach == 3: return S + 3
        if 7 <= x <= 8 and 7 <= y <= 8: return seam if lit else S + 5
        return shade if low or x == 0 or y == 0 else S + 3
    # A line runs on from block to block along the middle of a joined side.
    return lambda x, y, reach, low: seam if lit and reach > 2 and (x in (0, 15) and 6 <= y <= 9 or y in (0, 15) and 6 <= x <= 9) else paint(x, y, reach, low)


VIOLET = {(3, 4): P + 3, (4, 3): P + 3, (4, 4): S + 9, (5, 3): P + 2, (3, 5): P + 2, (11, 12): P + 2, (12, 11): P + 2}


def violet(lit):
    """Its windows: the same frame round a pane with a violet glint."""
    def paint(x, y, reach, low):
        if reach == 1: return S + 6
        if reach == 2: return (P + 1 if low else P + 2) if lit else (S + 2 if low else S + 5)
        return VIOLET.get((x, y))
    return paint


def vat(x, y, reach, low):
    """A fluid tank: steel edges with a copper seal round clear glass."""
    if reach == 1: return S + 3 if low else S + 5
    if reach == 2: return C + 1 if low else C + 3
    return {(3, 4): S + 9, (4, 3): S + 9, (4, 4): S + 9, (5, 3): S + 7, (3, 5): S + 7, (11, 12): S + 7, (12, 11): S + 7}.get((x, y))


def clear(x, y, reach, low):
    """The same where tanks join. A large tank only glints in its corners, or the glints would read as a pattern."""
    return vat(x, y, reach, low) if reach < 3 else None


def plate(x, y, reach, low):
    """A quantum plate: one large pad with a fine grid, however many lie side by side."""
    if reach == 1: return S + 5
    if reach == 2: return P + 2
    if (x % 8 in (0, 7)) and (y % 8 in (0, 7)): return P + 2
    return S + 2 if x % 8 == 0 or y % 8 == 0 else S + 3


def tile(paint, joins, face=Face):
    f = face()
    for (x, y), (reach, low) in edges(*joins).items(): f.p[y][x] = paint(x, y, reach, low)
    return f


def controller(old):
    f = tile(wall, (False, False, False))
    for y in range(2, 14):
        for x in range(2, 14):
            if old.p[y][x] not in (S + 8, S + 6): f.p[y][x] = old.p[y][x]
    return f


def door(f, sill):
    """Swap the dark gasket for the wall's frame and lift the leaf to the wall's white; sill is the row on the outer edge."""
    for y in range(16):
        for x in range(16):
            c = f.p[y][x]
            if c is None: continue
            if (x in (0, 15) or y == sill) and c in (S + 2, S + 3): c = FRAME
            elif c == S + 8: c = WHITE
            elif x == 14 and c == S + 6: c = SHADE
            f.p[y][x] = c
    return f


def dyed():
    white = Image.open(PART / "strand_white.png").convert("L")
    shades = [white.getpixel((x, y)) for y in range(white.height) for x in range(white.width)]
    for name, rgb in DYES.items():
        im = Image.new("RGB", white.size)
        # Added, not multiplied, so black and grey keep the same visible shading as the pale colours.
        im.putdata([tuple(min(255, max(0, c + v - 232)) for c in rgb) for v in shades])
        im.save(PART / f"strand_dyed_{name}.png", optimize=True)


def main():
    for suffix, *joins in TILES:
        tile(wall, joins).save(f"clean_wall{suffix}")
        tile(glass, joins, B.AlphaFace).save(f"clean_glass{suffix}")
        tile(filter_bank, joins).save(f"clean_filter{suffix}")
        for on in ("", "_on"):
            tile(panel(bool(on)), joins).save(f"quantum_casing{on}{suffix}")
            tile(violet(bool(on)), joins, B.AlphaFace).save(f"quantum_glass{on}{suffix}")
        tile(clear if any(joins) else vat, joins, B.AlphaFace).save(f"fluid_tank{suffix}")
        tile(plate, joins).save(f"quantum_plate{suffix}")
    for on in (B.clean_controller, B.clean_controller_on): controller(on()).save(on.__name__)
    door(B.clean_door_bottom(), 15).save("clean_door_bottom")
    door(B.clean_door_top(), 0).save("clean_door_top")
    dyed()


if __name__ == "__main__":
    main()
    # Last, because these pictures take the place of some of the ones above.
    import build_all_blocks
    build_all_blocks.generate_all(OUT)
