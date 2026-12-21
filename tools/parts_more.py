"""Additional part textures for cable blocks, rack units, status LEDs and conduit sleeves."""
from pathlib import Path
from PIL import Image
from blocks import S, C, G, N, B, R, P, W, T, Face, worn

OUT = Path(__file__).resolve().parent.parent / "textures" / "part"


def _save_rgb(name, pixels):
    im = Image.new("RGB", (16, 16))
    im.putdata(pixels)
    OUT.mkdir(parents=True, exist_ok=True)
    im.save(OUT / f"{name}.png", optimize=True)


def _save_face(name, f):
    _save_rgb(name, [worn(c, x, y) for y, row in enumerate(f.p) for x, c in enumerate(row)])


def strand_white():
    """Neutral bright cable jacket for runtime dye tinting, matching parts.strand()."""
    base = (232, 232, 232)
    hi = (255, 255, 255)
    lo = (212, 212, 212)
    rows = []
    for y in range(16):
        c = hi if y % 4 == 0 else (lo if y % 4 == 3 else base)
        rows.extend([c] * 16)
    _save_rgb("strand_white", rows)


def _unit_base():
    return Face(S + 4).rect(0, 0, 16, 1, S + 6).rect(0, 3, 16, 1, S + 1)


def unit_fan():
    """1U rack fan tray (top 4 rows): three dark openings with a hub in each. The game adds the lamp."""
    f = _unit_base()
    for x in (3, 7, 11): f.rect(x, 1, 3, 2, S).rect(x + 1, 1, 1, 2, S + 3)
    _save_face("unit_fan", f)


def unit_power_strip():
    """1U rack power strip (top 4 rows): three dark outlets and a red rocker switch."""
    f = _unit_base()
    for x in (3, 6, 9): f.rect(x, 1, 2, 2, S + 1)
    _save_face("unit_power_strip", f.rect(13, 1, 2, 1, R + 3).rect(13, 2, 2, 1, R + 1))


def unit_router():
    """1U rack router (top 4 rows): the ports of a switch and a copper WAN socket."""
    f = _unit_base()
    for x in range(3, 13, 2): f.dots(S, (x, 1)).dots(G + 2, (x, 2))
    _save_face("unit_router", f.rect(13, 1, 2, 2, C + 2).rect(13, 1, 1, 1, S))


def unit_empty():
    """1U blanking plate (top 4 rows): brushed dark steel with mounting screws."""
    f = Face(S + 4).rect(0, 0, 16, 1, S + 6).rect(0, 2, 16, 1, S + 3).rect(0, 3, 16, 1, S + 1)
    f.dots(S + 7, (1, 1), (14, 1))
    _save_face("unit_empty", f)


def _flat_led(name, rgb):
    """Flat, bright 16x16 colour tile for full-brightness LED boxes."""
    _save_rgb(name, [rgb] * 256)


def _blinking(name, rgb):
    """A lit and a dark picture, one above the other. tools/data/features/racks.py says when each is shown."""
    im = Image.new("RGB", (16, 32))
    im.putdata([rgb] * 256 + [tuple(v // 4 for v in rgb)] * 256)
    im.save(OUT / f"{name}.png", optimize=True)


def conduit_sleeve():
    """Steel explosion-proof conduit sleeve with copper collar bands along the ends."""
    f = Face(S + 4)
    # Cylindrical top-left lighting across horizontal run
    f.rect(0, 0, 16, 5, S + 6).rect(0, 0, 16, 2, S + 7).rect(0, 10, 16, 6, S + 3).rect(0, 14, 16, 2, S + 2)
    # Subtle steel reinforcement rib & rivets in centre
    f.rect(7, 1, 2, 14, S + 5).rect(7, 0, 2, 2, S + 7).rect(7, 14, 2, 2, S + 2)
    f.dots(S + 8, (4, 3), (11, 3)).dots(S + 2, (4, 12), (11, 12))
    # Copper collar rings at both ends
    for x in (0, 14):
        f.rect(x, 0, 2, 16, C + 2).rect(x, 0, 2, 4, C + 4).rect(x, 12, 2, 4, C + 1)
    _save_face("conduit_sleeve", f)


def build_all():
    strand_white()
    unit_fan()
    unit_power_strip()
    unit_router()
    unit_empty()
    # Flat bright LEDs matching design/index.html CSS (--g-ok, --g-warn, --g-bad, --g-link)
    _flat_led("led_off", (45, 49, 56))
    _flat_led("led_green", (95, 196, 138))
    _flat_led("led_amber", (226, 176, 74))
    _flat_led("led_red", (224, 96, 90))
    _flat_led("led_blue", (90, 169, 230))
    for i in range(4): _blinking(f"led_busy_{i}", (95, 196, 138))
    _blinking("led_amber_blink", (226, 176, 74))
    _blinking("led_red_blink", (224, 96, 90))
    conduit_sleeve()


if __name__ == "__main__":
    build_all()
