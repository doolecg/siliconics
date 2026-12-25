"""Which pixels of a lit block picture give light: the ones that change when the block switches on. The models draw those at full brightness."""
from pathlib import Path
from PIL import Image

BLOCKS = Path(__file__).resolve().parent.parent / "textures" / "block"
# How a model element says that it is drawn at full brightness, the same from every side and without the dark corners beside other blocks.
LIGHT = {"light_emission": 15, "shade_direction_override": "up", "neoforge_data": {"ambient_occlusion": False}}


def _frames(name):
    image = Image.open(BLOCKS / f"{name}.png").convert("RGBA")
    return [[[image.getpixel((x, top + y)) for x in range(16)] for y in range(16)] for top in range(0, image.height, 16)]


def _pixels(on):
    """Openings that only grow darker behind the lights do not count."""
    off = _frames(on.replace("_on", ""))[0]
    return {(x, y) for y in range(16) for x in range(16) for t in _frames(on) if t[y][x] != off[y][x] and max(t[y][x][:3]) > 48}


LIT = {p.stem: _pixels(p.stem) for p in sorted(BLOCKS.glob("*_on*.png")) if (BLOCKS / p.name.replace("_on", "")).exists()}
