"""Turn raw item sheets into true 16x16 game textures: one grid, one shared palette, hard alpha, clean outline."""
import sys
from pathlib import Path
import numpy as np
from PIL import Image, ImageFilter

ROOT = Path(__file__).resolve().parent.parent / "textures"
PALETTE = """16181c 212429 2d3138 3b4048 4d535c 646b75 828a93 a3aab1 c4cacf e4e8ea
4a2416 6e3820 94502c b96b3c d68c57 eeb888  5c4318 8a6722 b98f34 dcb754 f3dc8c
17301f 22482e 30633f 468355 6ba777 9fcf9f  1b2c42 294766 3c688f 5f91b8 93bcd6
4a1a1e 7a2a2c aa4340 d0706a  33234a 513a73 7a5ca3 a98bc9
3a2b1f 5a4430 806448 a88a68 cdb493  2c5a5e 46898a 7cbcb6""".split()

def lab(rgb):
    """sRGB 0..255 to OKLab, so nearest colour matches what the eye sees."""
    c = np.asarray(rgb, float) / 255
    c = np.where(c <= .04045, c / 12.92, ((c + .055) / 1.055) ** 2.4)
    m = c @ np.array([[.4122214708, .2119034982, .0883024619], [.5363325363, .6806995451, .2817188376], [.0514459929, .1073969566, .6299787005]])
    return np.cbrt(m) @ np.array([[.2104542553, 1.9779984951, .0259040371], [.7936177850, -2.4285922050, .7827717662], [-.0040720468, .4505937099, -.8086757660]])

PAL = np.array([[int(h[i:i + 2], 16) for i in (0, 2, 4)] for h in PALETTE]); PAL_LAB = lab(PAL)

RAMP = []   # for each palette colour: (first index of its ramp, its index)
_i = 0
for size in (10, 6, 5, 6, 5, 4, 4, 5, 3):
    RAMP += [_i] * size; _i += size
assert _i == len(PAL)

def darker(i, steps): return max(RAMP[i], i - steps)

def votes(px): return np.bincount(((lab(px)[:, None] - PAL_LAB[None]) ** 2).sum(2).argmin(1), minlength=len(PAL))

def pixelize(im):
    """im: one 512px RGBA sprite. The model's own outline falls between grid lines, so drop it and draw a clean one."""
    a = np.asarray(im.getchannel("A")); rgb = np.asarray(im.convert("RGB")).astype(float)
    inner = np.asarray(im.getchannel("A").point(lambda v: 255 * (v > 127)).resize((256, 256), Image.NEAREST).filter(ImageFilter.MinFilter(21)).resize((512, 512), Image.NEAREST)) > 0
    cover = (a > 127).reshape(16, 32, 16, 32).mean((1, 3)); solid = cover >= .5
    idx = np.full((16, 16), -1)
    for y, x in zip(*np.nonzero(solid)):
        box = np.s_[y * 32:y * 32 + 32, x * 32:x * 32 + 32]
        keep = inner[box]
        if keep.sum() < 60:      # edge square: look one square further in for the material it belongs to
            box = np.s_[max(0, y * 32 - 20):y * 32 + 52, max(0, x * 32 - 20):x * 32 + 52]; keep = inner[box]
        if keep.sum() < 60: keep = a[box] > 127
        idx[y, x] = votes(rgb[box][keep][::3]).argmax()
    pad = np.pad(solid, 1); edge = solid & ~(pad[:-2, 1:-1] & pad[2:, 1:-1] & pad[1:-1, :-2] & pad[1:-1, 2:])
    out = np.zeros((16, 16, 4), np.uint8)
    for y, x in zip(*np.nonzero(solid)):
        i = idx[y, x]
        if edge[y, x]:
            lit = not pad[y, x + 1] or not pad[y + 1, x]      # open above or to the left: the light side
            i = darker(i, 2 if lit else 3)
        out[y, x] = (*PAL[i], 255)
    return Image.fromarray(out, "RGBA")

if __name__ == "__main__":
    from texture_specs import SHEETS
    for sheet in (sys.argv[1:] or SHEETS):
        kind, sprites = SHEETS[sheet]; src = ROOT / "raw" / f"{sheet}.png"
        if kind != "item" or not src.exists(): continue       # block faces are drawn in blocks.py
        im = Image.open(src).convert("RGBA"); (ROOT / "item").mkdir(exist_ok=True)
        for i, (name, _) in enumerate(sprites):
            pixelize(im.crop((i % 2 * 512, i // 2 * 512, i % 2 * 512 + 512, i // 2 * 512 + 512))).save(ROOT / "item" / f"{name}.png", optimize=True)
