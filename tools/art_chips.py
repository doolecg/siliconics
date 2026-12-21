"""The 16 GB hard drive: the 4 GB drive's picture with a blue label and two gold bands, so the two differ at a glance.
Run from anywhere: python tools/art_chips.py"""
from pathlib import Path
from PIL import Image

ITEMS = Path(__file__).resolve().parents[1] / "textures/item"


def hdd_16():
    picture = Image.open(ITEMS / "hdd.png").convert("RGBA")
    px = picture.load()
    # The label sits in rows 12 to 14 of the drive. Its greens become blues of the same brightness.
    for y in range(12, 15):
        for x in range(16):
            r, g, b, a = px[x, y]
            if a and g > r and g >= b: px[x, y] = (r // 2, (r + g) // 2, min(255, g + 70), a)
    for y, gold in ((9, (232, 188, 74, 255)), (10, (168, 126, 40, 255))):
        for x in range(8, 12):
            if px[x, y][3]: px[x, y] = gold
    picture.save(ITEMS / "hdd_16.png", optimize=True)


if __name__ == "__main__":
    hdd_16()
