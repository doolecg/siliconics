"""Thinner port plate textures painted in Siliconics' own block style (machine_side, machine_top, switch_24).

Generates in docs/superpowers/specs/mockups/port_plate/neon/thin/:
  - port_plate.png (64x64): complete front with painted green neon band & 3x3 switch_24-style ports
  - port_plate_metal.png (64x64): rows 0..7 lower step walls, rows 8..15 upper step walls
  - front.png: 12x nearest-neighbour comparison beside machine_side and switch_24 at the same size

make_metal_steps() and make_player_front() are written to drop straight into tools/port_plate.py.
"""
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[6]
OUT = HERE
TMP = ROOT / "build/art/plates/neon"
TMP.mkdir(parents=True, exist_ok=True)

SIZE = 64  # 4 pixels per 1/16th block

# Official Siliconics palette (docs/STYLE_LANGUAGE.md, machine_side, machine_top, switch_24)
N0 = np.array([23, 22, 25], float)    # #171619 deep port cavity
N1 = np.array([35, 34, 38], float)    # #232226 inner recess / port divider
N2 = np.array([47, 45, 51], float)    # #2F2D33 outer border / seam
N3 = np.array([61, 59, 66], float)    # #3D3B42 calm steel panel (machine_top)
N4 = np.array([77, 74, 83], float)    # #4D4A53 primary raised frame rim
N5 = np.array([95, 92, 102], float)   # #5F5C66 corner caps & rivets
H3 = np.array([77, 83, 92], float)    # #4D535C hopper-iron shoulder
H4 = np.array([101, 108, 119], float) # #656C77 switch_24 iron port lip

# Warm Nodeworks orange accent (machine_side / switch_24)
O1 = np.array([168, 78, 22], float)   # #A84E16
O2 = np.array([218, 116, 32], float)  # #DA7420
O3 = np.array([242, 158, 56], float)  # #F29E38

# Switch_24 gold port contact pins (exact RGB from textures/block/switch_24.png)
AU1 = np.array([184, 137, 40], float) # #B88928
AU2 = np.array([226, 184, 74], float) # #E2B84A


def save_png(name, arr_rgb):
    h, w, _ = arr_rgb.shape
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = np.clip(np.round(arr_rgb), 0, 255).astype(np.uint8)
    out[..., 3] = 255
    Image.fromarray(out, "RGBA").save(OUT / f"{name}.png")


def _glass_color(val, hue):
    """Exact copy of tools/port_plate.py helper for the subtle 1px glass edge on the item icon."""
    val = float(np.clip(val, 0.0, 1.0))
    hue = float(np.clip(hue, 0.0, 1.0))
    deep_blue = np.array([62, 108, 150], float)
    mid_blue = np.array([86, 152, 206], float)
    pale_cyan = np.array([138, 210, 228], float)
    deep_teal = np.array([56, 128, 146], float)
    mid_teal = np.array([82, 174, 190], float)
    pale_aqua = np.array([144, 216, 218], float)
    if val < 0.5:
        t = val * 2.0
        c_blue = deep_blue * (1 - t) + mid_blue * t
        c_teal = deep_teal * (1 - t) + mid_teal * t
    else:
        t = (val - 0.5) * 2.0
        c_blue = mid_blue * (1 - t) + pale_cyan * t
        c_teal = mid_teal * (1 - t) + pale_aqua * t
    return c_blue * (1 - hue) + c_teal * hue


def _steel_nudge(x, y):
    """Very slight +/-3 deterministic tonal nudge matching machine_top / machine_side (no noise)."""
    # Sparse symmetrical 2x2-block nudges placed sparsely like machine_top (n3-/n3+, n4-/n4+)
    mx, my = min(x, SIZE - 1 - x), min(y, SIZE - 1 - y)
    k = (mx // 2) * 7 + (my // 2) * 13
    if k % 11 == 0:
        return 3.0
    if k % 11 == 5:
        return -3.0
    return 0.0


def make_metal_steps():
    """Build port_plate_metal.png (64x64) in Siliconics' machine_side frame language.

    Layout (row 0 towards the block, increasing row away from the block):
      - Rows 0..7:  lower step walls (m = 4.0, z = 1.25..1.6; horizontal span x = 16..47)
                    N2 base seam -> calm N3 body with N4 corners -> N4 front rim with N5 corners
      - Rows 8..15: upper step walls (m = 4.5, z = 1.6..2.0; horizontal span x = 18..45)
                    N1/N2 step seam -> N4 frame body with N5 corners -> crisp N4/N5 front rim
    """
    arr = np.full((SIZE, SIZE, 3), N3, float)

    # Lower step walls (rows 0..7, corners at x = 16..17 and 46..47)
    for dy in range(8):
        for x in range(SIZE):
            mx = min(x, SIZE - 1 - x)
            nudge = _steel_nudge(x, dy)
            is_corner = (16 <= mx <= 17)
            if dy <= 1:
                arr[dy, x] = N2
            elif dy <= 5:
                if is_corner:
                    arr[dy, x] = N4 + nudge
                else:
                    arr[dy, x] = N3 + nudge
            else:
                arr[dy, x] = N5 if is_corner else (N4 + nudge)

    # Upper step walls (rows 8..15, corners at x = 18..19 and 44..45)
    for dy in range(8):
        for x in range(SIZE):
            mx = min(x, SIZE - 1 - x)
            nudge = _steel_nudge(x, dy + 8)
            is_corner = (18 <= mx <= 19)
            if dy == 0:
                arr[8 + dy, x] = N1
            elif dy == 1:
                arr[8 + dy, x] = N2
            elif dy <= 5:
                arr[8 + dy, x] = N5 if is_corner else (N4 + nudge)
            else:
                arr[8 + dy, x] = N5 if is_corner else (N4 + nudge)

    save_png("port_plate_metal", arr)


def make_player_front():
    """Build port_plate.png (64x64) — complete player-facing front & inventory item icon.

    Matches the thinner plate geometry (4 px per 1/16th):
      - rr = 0..6   (0..1.75):   item icon dark border (N2)
      - rr = 7      (1.75..2.0): subtle 1px frosted glass rim peek for item readability
      - rr = 8..10  (2.0..2.75): outer steel back rim (machine_top style: N2 seam, N4 rim + N5 corners, N3 step)
      - rr = 11..13 (2.75..3.5): painted green neon band (core + deeper edges, matching port_plate_light_green)
      - rr = 14..15 (3.5..4.0):  calm machine_top steel between neon band and lower socket step
      - rr = 16..17 (4.0..4.5):  lower socket step (2px plain square rim: N4 frame, N5 corners, restrained
                                 O1 O2 O3 O3 O2 O1 orange bar centred on top & bottom edges)
      - 18..45      (4.5..11.5): upper socket step front:
                                 - row/col 18 & 45: N4 frame with N5 corner caps
                                 - rows/cols 27 & 36: N1 dividers between the 3x3 ports
                                 - 9 holes (19..26, 28..35, 37..44): switch_24-style RJ45 ports
                                   (N0 dark cavity, H4/H3 grey iron lip on top, AU2/AU1 gold contacts at foot)
    """
    arr = np.full((SIZE, SIZE, 3), N3, float)
    neon_edge = np.array([34, 152, 52], float)
    neon_core = np.array([154, 255, 148], float)

    # Subtle machine_side / switch_24 orange accent bar (O1 O2 O3 O3 O2 O1, 2 px per token = 12 px wide)
    orange_bar = [O1, O1, O2, O2, O3, O3, O3, O3, O2, O2, O1, O1]

    # 1. Base back plate + neon band + lower step + upper step outer frame
    for y in range(SIZE):
        for x in range(SIZE):
            mx, my = min(x, SIZE - 1 - x), min(y, SIZE - 1 - y)
            rr = min(mx, my)
            nudge = _steel_nudge(x, y)

            if rr < 7:
                arr[y, x] = N2
            elif rr == 7:
                arr[y, x] = _glass_color(0.55, 0.45)
            elif rr == 8:
                # Crisp lighter outer edge of the steel back (m = 2.0), N5 corner caps
                arr[y, x] = N5 if (mx == 8 and my == 8) else (N4 + nudge)
            elif rr < 11:
                # Calm machine_top steel back outside the neon band (rr = 9..10)
                arr[y, x] = N3 + nudge
            elif rr == 11 or rr == 13:
                arr[y, x] = neon_edge
            elif rr == 12:
                arr[y, x] = neon_core
            elif rr < 16:
                # Calm machine_top steel back between neon band and lower socket step (rr = 14..15)
                arr[y, x] = N3 + nudge
            elif rr == 16:
                # Lower step outer rim (m = 4.0..4.5): machine_side N4 frame with N5 corners
                arr[y, x] = N5 if (mx == 16 and my == 16) else (N4 + nudge)
            elif rr == 17:
                # Lower step inner rim: calm N3 step (separates lower N4/N5 rim cleanly from upper step)
                arr[y, x] = N3 + nudge
            elif rr == 18:
                # Upper step outer frame (pixels 18..45): N4 rim with N5 corner caps
                arr[y, x] = N5 if (mx == 18 and my == 18) else (N4 + nudge)
            else:
                # Interior of upper step (19..44): N1 dividers between the 9 ports
                arr[y, x] = N1

    # 2. Restrained warm orange accent bar centred on top & bottom of the lower step (rr = 16..17)
    #    12 px wide (O1 O2 O3 O3 O2 O1 doubled) x 2 px tall across the lower step rim (x = 26..37),
    #    matching switch_24 / machine_side while keeping the plate calm and the neon band dominant.
    bar_x0 = 26  # 26..37 = 12 pixels centred on 31.5
    for i, col in enumerate(orange_bar):
        x = bar_x0 + i
        arr[16:18, x] = col
        arr[46:48, x] = col

    # 3. Paint the 3x3 switch_24-style cable port holes (rows/cols 19..26, 28..35, 37..44)
    #    Each 8x8 hole (lx, ly in 0..7):
    #      - N0 pitch-dark cavity
    #      - H4 grey iron lip with H3 shoulders along the top (ly = 1, lx = 1..6)
    #      - AU2 / AU1 gold contacts along the foot (ly = 5..6), exact switch_24 colours
    starts = (19, 28, 37)
    for hy0 in starts:
        for hx0 in starts:
            # Fill entire 8x8 hole with deep N0 dark cavity
            arr[hy0:hy0 + 8, hx0:hx0 + 8] = N0
            # Grey iron lip on top (ly = 1, lx = 1..6; H4 centre, H3 shoulders)
            arr[hy0 + 1, hx0 + 1] = H3
            arr[hy0 + 1, hx0 + 2:hx0 + 6] = H4
            arr[hy0 + 1, hx0 + 6] = H3
            # Gold contact pins at the foot (ly = 5..6, symmetrical 4-pin comb in AU2 & AU1)
            # Row ly=5: subtle AU1 upper contact tips at lx = 1, 3, 4, 6
            for lx in (1, 3, 4, 6):
                arr[hy0 + 5, hx0 + lx] = AU1
            # Row ly=6: crisp bright AU2 teeth with AU1 base shoulders (matches switch_24 G2/G1 look)
            arr[hy0 + 6, hx0 + 1] = AU2
            arr[hy0 + 6, hx0 + 2] = AU1
            arr[hy0 + 6, hx0 + 3] = AU2
            arr[hy0 + 6, hx0 + 4] = AU2
            arr[hy0 + 6, hx0 + 5] = AU1
            arr[hy0 + 6, hx0 + 6] = AU2

    save_png("port_plate", arr)


def make_front_compare():
    """Create front.png: port_plate.png enlarged 12x beside machine_side and switch_24 at the same size."""
    sz = 64 * 12  # 768x768
    im_plate = Image.open(OUT / "port_plate.png").convert("RGBA").resize((sz, sz), Image.NEAREST)
    im_side = Image.open(ROOT / "textures/block/machine_side.png").convert("RGBA").resize((sz, sz), Image.NEAREST)
    im_sw24 = Image.open(ROOT / "textures/block/switch_24.png").convert("RGBA").resize((sz, sz), Image.NEAREST)

    pad = 36
    lbl_h = 46
    w = sz * 3 + pad * 4
    h = sz + pad * 2 + lbl_h
    canvas = Image.new("RGB", (w, h), (34, 37, 43))
    d = ImageDraw.Draw(canvas)
    font = ImageFont.truetype("arial.ttf", 26)

    for i, (lbl, im) in enumerate((("port_plate (12x)", im_plate), ("machine_side", im_side), ("switch_24", im_sw24))):
        x = pad + i * (sz + pad)
        canvas.paste(im, (x, pad), im)
        tw = d.textlength(lbl, font=font)
        d.text((x + (sz - tw) / 2, pad + sz + 12), lbl, (205, 211, 220), font)

    canvas.save(OUT / "front.png")
    print("Saved front.png:", canvas.size)

    # Diagnostic preview of port_plate_metal.png (rows 0..15 zoomed) in TMP
    im_m = Image.open(OUT / "port_plate_metal.png").convert("RGBA").crop((0, 0, 64, 16)).resize((64 * 12, 16 * 12), Image.NEAREST)
    im_m.save(TMP / "thin_metal_preview.png")


if __name__ == "__main__":
    make_metal_steps()
    make_player_front()
    make_front_compare()
    print("Generated port_plate.png, port_plate_metal.png, and front.png in", OUT)
