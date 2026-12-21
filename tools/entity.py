"""Humanoid clean-room armour textures (64x32 vanilla layout): clean_suit and clean_suit_leggings."""
from pathlib import Path
from PIL import Image
from blocks import S, B, T, N
from pixelize import PAL

OUT = Path(__file__).resolve().parent.parent / "textures" / "entity"


class Sheet:
    def __init__(self, w=64, h=32):
        self.w, self.h = w, h
        self.p = [[None] * w for _ in range(h)]

    def rect(self, x, y, w, h, c):
        for j in range(y, y + h):
            for i in range(x, x + w):
                self.p[j][i] = c
        return self

    def dot(self, x, y, c):
        self.p[y][x] = c
        return self

    def save(self, name):
        im = Image.new("RGBA", (self.w, self.h))
        im.putdata([(0, 0, 0, 0) if c is None else (*map(int, PAL[c]), 255) for r in self.p for c in r])
        OUT.mkdir(parents=True, exist_ok=True)
        im.save(OUT / f"{name}.png", optimize=True)


def clean_suit():
    """Layer 1 (helmet, chestplate, boots): sterile white cleanroom suit with blue piping & visor."""
    s = Sheet()

    # --- HELMET (8x8x8 box at 0,0) ---
    # Top (8,0 8x8) and bottom (16,0 8x8)
    s.rect(8, 0, 8, 8, S + 8).rect(9, 1, 6, 6, S + 9).rect(11, 0, 2, 8, B + 3)
    s.rect(16, 0, 8, 8, S + 4).rect(17, 1, 6, 6, S + 3)
    # Sides: right (0,8), front (8,8), left (16,8), back (24,8)
    s.rect(0, 8, 32, 8, S + 8)
    s.rect(0, 8, 32, 1, S + 9).rect(0, 15, 32, 1, S + 6)
    # Blue cleanroom stripe over crown/back & subtle ear seal pods on left/right
    s.rect(27, 8, 2, 6, B + 3)
    for ox in (2, 18):
        s.rect(ox, 10, 4, 4, S + 7).rect(ox + 1, 11, 2, 2, S + 4)
    # Front visor (8,8 8x8): wide panoramic pale-blue visor framing both eye positions (x=9..14)
    s.rect(8, 9, 8, 5, S + 3)
    s.rect(9, 10, 6, 3, B + 4).dot(9, 10, S + 9).dot(10, 10, S + 9).dot(14, 12, B + 3).dot(13, 12, B + 3)
    s.rect(10, 14, 4, 2, S + 4).rect(11, 14, 2, 1, S + 6)

    # --- BOOTS (4x12x4 leg box at 0,16; boots occupy lower 6px y=26..31 + sole at 8,16) ---
    s.rect(8, 16, 4, 4, S + 2).rect(9, 17, 2, 2, S + 3)  # anti-static sole
    s.rect(0, 26, 16, 6, S + 8).rect(0, 26, 16, 1, S + 9)
    # Pale-blue sterile ankle strap + dark rubber sole rim
    s.rect(0, 28, 16, 1, B + 3)
    s.rect(0, 30, 16, 2, S + 3).rect(0, 31, 16, 1, S + 2)
    # Toe highlight on front (4..7)
    s.rect(5, 29, 2, 1, S + 9)

    # --- CHESTPLATE BODY (8x12x4 box at 16,16) ---
    # Shoulders top (20,16 8x4) and waist bottom (28,16 8x4)
    s.rect(20, 16, 8, 4, S + 8).rect(20, 16, 8, 1, S + 9).rect(22, 17, 4, 2, S + 4)
    s.rect(28, 16, 8, 4, S + 6)
    # Torso sides: right (16,20 4x12), front (20,20 8x12), left (28,20 4x12), back (32,20 8x12)
    s.rect(16, 20, 24, 12, S + 8)
    s.rect(16, 20, 24, 1, S + 9).rect(16, 31, 24, 1, S + 5)
    # Front (20..27): blue chest stripe, vertical sealed zip, ID badge, pocket flap
    s.rect(20, 23, 8, 2, B + 3).rect(20, 23, 8, 1, B + 4)
    s.rect(23, 20, 1, 11, S + 6).rect(24, 20, 1, 11, S + 7)
    s.dot(25, 21, T + 2).dot(26, 21, T + 2).dot(25, 22, N + 4)
    # Back (32..39): cleanroom HEPA backpack/filter pack outline & blue stripe
    s.rect(32, 23, 8, 2, B + 3).rect(34, 21, 4, 6, S + 7).rect(35, 22, 2, 4, S + 4)
    # Waist seal band
    s.rect(16, 30, 24, 1, S + 4)

    # --- CHESTPLATE ARMS (4x12x4 box at 40,16) ---
    s.rect(44, 16, 4, 4, S + 9)  # shoulder cap
    s.rect(48, 16, 4, 4, S + 3)  # dark sealed glove cuff bottom
    s.rect(40, 20, 16, 12, S + 8)
    s.rect(40, 20, 16, 1, S + 9)
    # Blue upper-arm cleanroom band + elbow reinforcement + charcoal wrist cuff
    s.rect(40, 23, 16, 2, B + 3).rect(40, 23, 16, 1, B + 4)
    s.rect(40, 26, 16, 2, S + 7)
    s.rect(40, 29, 16, 3, S + 3).rect(40, 29, 16, 1, S + 5)

    return s


def clean_suit_leggings():
    """Layer 2 (waistband and legs): sterile white trousers with charcoal belt, blue side seams & knee pads."""
    s = Sheet()

    # --- LEGS (4x12x4 box at 0,16) ---
    s.rect(4, 16, 4, 4, S + 7)   # hip top
    s.rect(8, 16, 4, 4, S + 6)   # ankle bottom
    # Sides: right (0..3), front (4..7), left (8..11), back (12..15), full y=20..31 with dark ankle cuff
    s.rect(0, 20, 16, 12, S + 8)
    s.rect(0, 20, 16, 1, S + 4)  # belt overlap at hip
    # Blue side piping down outer & inner seams (x=1,2 on right/left sides)
    s.rect(1, 21, 2, 9, B + 3).rect(9, 21, 2, 9, B + 3)
    # Reinforced light-grey knee patches on front (x=5..6, y=24..26) + dark ankle cuffs
    s.rect(5, 24, 2, 3, S + 7).dot(5, 24, S + 9)
    s.rect(0, 30, 16, 2, S + 4).rect(0, 31, 16, 1, S + 3)

    # --- WAISTBAND / PELVIS (lower part of body box at 16,16, y=27..31) ---
    s.rect(28, 16, 8, 4, S + 7)
    s.rect(16, 27, 24, 5, S + 8)
    s.rect(16, 27, 24, 2, S + 3).rect(16, 27, 24, 1, S + 5)  # charcoal anti-static utility belt
    # Front silver & blue belt clasp (x=23..24, y=27..28)
    s.rect(23, 27, 2, 2, S + 8).dot(23, 27, S + 9).dot(24, 28, B + 3)
    # Side seam continuation
    s.rect(17, 29, 2, 3, B + 3).rect(29, 29, 2, 3, B + 3)

    return s


if __name__ == "__main__":
    clean_suit().save("clean_suit")
    clean_suit_leggings().save("clean_suit_leggings")
