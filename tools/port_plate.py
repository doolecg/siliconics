"""The port plate: moving frosted glass against the block, which turns into steel in soft pixels, a neon band on the back and a
stepped box for the cables. All pictures have four pixels to a sixteenth of a block. The moving ones are strips of frames."""
import json
import math
from pathlib import Path
import numpy as np
from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "textures" / "part"

SIZE = 64        # 4 texels per 1/16th block
N_FRAMES = 10    # 10 frames x 10 ticks = 100 ticks = 5.0 seconds per smooth loop

# Official Siliconics steel palette (docs/STYLE_LANGUAGE.md)
N0 = np.array([23, 22, 25], float)   # #171619 deep socket opening
N1 = np.array([35, 34, 38], float)   # #232226 groove / recess
N2 = np.array([47, 45, 51], float)   # #2F2D33 dark metal shadow
N3 = np.array([61, 59, 66], float)   # #3D3B42 calm plate back steel
N4 = np.array([77, 74, 83], float)   # #4D4A53 primary raised steel / lighter edge
N5 = np.array([95, 92, 102], float)  # #5F5C66 crisp top step edge highlight
O1 = np.array([168, 78, 22], float)   # #A84E16 the orange bar of the machines
O2 = np.array([218, 116, 32], float)  # #DA7420
O3 = np.array([242, 158, 56], float)  # #F29E38


def save_png(name, arr_rgb):
    h, w, _ = arr_rgb.shape
    out = np.zeros((h, w, 4), dtype=np.uint8)
    out[..., :3] = np.clip(np.round(arr_rgb), 0, 255).astype(np.uint8)
    out[..., 3] = 255
    Image.fromarray(out, "RGBA").save(OUT / f"{name}.png")


def save_mcmeta(name, frametime=10):
    data = {"animation": {"interpolate": True, "frametime": frametime}}
    (OUT / f"{name}.png.mcmeta").write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


# ---------------------------------------------------------------------------
# Frosted blue, teal and cyan
# ---------------------------------------------------------------------------
def _glass_color(val, hue):
    """Map brightness val in [0, 1] and hue in [0, 1] (0=cerulean blue, 0.5=cyan, 1=teal)
    to frosted, slightly pale & soft blue/teal/cyan tones."""
    val = float(np.clip(val, 0.0, 1.0))
    hue = float(np.clip(hue, 0.0, 1.0))
    # Slightly pale, as frosted glass is
    deep_blue  = np.array([62, 108, 150], float)
    mid_blue   = np.array([86, 152, 206], float)
    pale_cyan  = np.array([138, 210, 228], float)
    deep_teal  = np.array([56, 128, 146], float)
    mid_teal   = np.array([82, 174, 190], float)
    pale_aqua  = np.array([144, 216, 218], float)

    if val < 0.5:
        t = val * 2.0
        c_blue = deep_blue * (1 - t) + mid_blue * t
        c_teal = deep_teal * (1 - t) + mid_teal * t
    else:
        t = (val - 0.5) * 2.0
        c_blue = mid_blue * (1 - t) + pale_cyan * t
        c_teal = mid_teal * (1 - t) + pale_aqua * t
    return c_blue * (1 - hue) + c_teal * hue


def _hash(ix, iy, seed):
    n = (ix * 374761393 + iy * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def _patch_field(w, h, phase, seed, patch_scales=(6, 4, 3)):
    """Layered overlapping square pixel patches
    that drift & breathe smoothly in a seamless 2*pi periodic loop."""
    val = np.full((h, w), 0.50, float)
    hue = np.full((h, w), 0.45, float)

    # Layer overlapping square patch grids at multiple sizes
    weights = (0.30, 0.22, 0.14)
    for k, (ps, wt) in enumerate(zip(patch_scales, weights)):
        # Offset each grid slightly so squares overlap cleanly rather than aligning on one grid
        ox = (k * 2) % ps
        oy = (k * 3) % ps
        for y in range(h):
            gy = (y + oy) // ps
            for x in range(w):
                gx = (x + ox) // ps
                p0 = _hash(gx, gy, seed + k * 31) * 2.0 * math.pi
                p1 = _hash(gx, gy, seed + k * 31 + 17) * 2.0 * math.pi
                # Smooth periodic drift in time (integer harmonics = exact loop)
                v_wave = math.sin(phase + p0) * 0.65 + math.sin(2 * phase + p1) * 0.35
                h_wave = math.cos(phase + p1)
                val[y, x] += wt * v_wave
                hue[y, x] += wt * 0.75 * h_wave

    # Add a gentle drifting large-scale spatial swell across the face so patches feel alive
    yy, xx = np.mgrid[0:h, 0:w]
    ang_x = 2.0 * math.pi * xx / w
    ang_y = 2.0 * math.pi * yy / h
    val += 0.14 * np.sin(ang_x + phase + seed * 0.3) * np.cos(ang_y - phase + seed * 0.5)
    hue += 0.22 * np.cos(ang_x - phase + seed * 0.7) + 0.14 * np.sin(ang_y + seed * 0.2)

    return np.clip(val, 0.05, 0.95), np.clip(hue, 0.05, 0.95)


def make_glass_frames():
    """Build port_plate_glass.png (64 x 640, 10 seamlessly looping frames) — frosted blue/teal/cyan patches."""
    strip = np.zeros((SIZE * N_FRAMES, SIZE, 3), float)
    for f in range(N_FRAMES):
        phase = 2.0 * math.pi * f / N_FRAMES
        val, hue = _patch_field(SIZE, SIZE, phase, seed=41, patch_scales=(10, 6, 4))
        frame = np.zeros((SIZE, SIZE, 3), float)
        for y in range(SIZE):
            for x in range(SIZE):
                # Subtle frosted brightening very slightly near the perimeter of the glass plate (m=2 -> 8..56)
                d_edge = min(x - 8, 55 - x, y - 8, 55 - y)
                edge_lift = 0.05 if 0 <= d_edge <= 2 else 0.0
                frame[y, x] = _glass_color(val[y, x] + edge_lift, hue[y, x])
        strip[f * SIZE:(f + 1) * SIZE] = frame
    save_png("port_plate_glass", strip)
    save_mcmeta("port_plate_glass", frametime=10)
    return strip


def make_side_frames():
    """Build port_plate_side.png (64 x 640, 10 seamlessly looping frames).

    Four independent strips per frame (starting at rows 0, 16, 32, 48 -> up, west, down, east)
    so nothing visibly mirrors at any corner:
      - Rows 0..3 (z = -1.0 .. 0.0): moving frosted glass, seen only beside a block that is narrower than a whole one
      - Rows 4..8 (z =  0.0 .. 1.25): a soft pixel gradient from the glass into steel, in which the colour drifts across as well
        as along. The motion fades with the glass.
    Rows 0..7 are drawn lit and row 8 is not. The lit rows end in a darker steel, so that the step is hardly seen, by night either.
    """
    strip = np.zeros((SIZE * N_FRAMES, SIZE, 3), float)

    # Steel target tones at the back of the plate (row 8)
    steel_body = N3  # #3D3B42
    steel_lip  = N4  # #4D4A53
    steel_lit  = N1 * 0.4 + N2 * 0.6  # what unlit steel comes to on most walls

    # Pre-generate 4 independent static horizontal hue/value drift curves for rows 6..8
    # so the soft pixel gradient drifts across as well as along
    seeds = (101, 211, 307, 409)
    offsets = (0, 16, 32, 48)

    for f in range(N_FRAMES):
        phase = 2.0 * math.pi * f / N_FRAMES
        frame = np.zeros((SIZE, SIZE, 3), float)
        frame[:, :] = steel_body

        for s_idx, (row_off, seed) in enumerate(zip(offsets, seeds)):
            # 1. Animated noise patch field for this wall's 6 glass rows + faint bleed into gradient
            #    Use 2-texel & 4-texel overlapping square patches for crisp readable pixel blocks
            v_anim, h_anim = _patch_field(SIZE, 12, phase, seed=seed, patch_scales=(4, 3, 2))

            # 2. Static calm spatial drift (for rows 6..8, where the motion fades out)
            v_stat, h_stat = _patch_field(SIZE, 12, 0.0, seed=seed + 77, patch_scales=(6, 4, 2))

            # Horizontal gentle wave so colour drifts smoothly across blue -> cyan -> teal along the wall
            xs = np.arange(SIZE)
            ang = 2.0 * math.pi * xs / SIZE
            across_hue = 0.48 + 0.34 * np.sin(ang + seed * 0.4) + 0.14 * np.cos(2 * ang + seed * 0.9)
            across_val = 0.52 + 0.14 * np.cos(ang - seed * 0.6) + 0.08 * np.sin(3 * ang + seed * 0.2)

            # Rows 0..5: moving glass, with the first of the steel in the last two
            for dy in range(6):
                for x in range(SIZE):
                    # Blend patch field with gentle across-wall drift so row 5 flows seamlessly into row 6
                    v = 0.62 * v_anim[dy, x] + 0.38 * across_val[x]
                    h = 0.58 * h_anim[dy, x] + 0.42 * across_hue[x]
                    share = {4: 0.06, 5: 0.27}.get(dy, 0.0)  # the first of the steel
                    frame[row_off + dy, x] = _glass_color(v, h) * (1 - share) + steel_lit * share

            # Rows 6..8: on from the last row of moving glass
            # (share of steel, share of motion, brighter by)
            grad_curve = [
                (0.54, 0.50, 0.00),  # row 6
                (0.82, 0.20, 0.00),  # row 7
                (1.00, 0.00, 0.00),  # row 8
            ]
            for g_i, (t_steel, w_anim, v_boost) in enumerate(grad_curve):
                dy = 6 + g_i
                for x in range(SIZE):
                    # Sample row 5's animated value with decaying motion + smooth static across-wall drift
                    v_base = w_anim * v_anim[5, x] + (1.0 - w_anim) * (0.55 * across_val[x] + 0.45 * v_stat[dy, x])
                    h_base = w_anim * h_anim[5, x] + (1.0 - w_anim) * (0.68 * across_hue[x] + 0.32 * h_stat[dy, x])

                    # Soft pixel-grid stepping across x (each pixel differs only gently from its neighbour)
                    px_step = (_hash(x // 2, dy, seed + 503) - 0.5) * 0.07
                    c_glass = _glass_color(v_base + v_boost + px_step, h_base)

                    # Steel with a lighter rim in the last row
                    if dy == 8:
                        steel_px = steel_body * 0.45 + steel_lip * 0.55 + (_hash(x // 2, dy, seed) - 0.5) * 4.0
                    else:
                        steel_px = steel_lit + (_hash(x // 2, dy, seed) - 0.5) * 5.0

                    frame[row_off + dy, x] = c_glass * (1.0 - t_steel) + steel_px * t_steel

        strip[f * SIZE:(f + 1) * SIZE] = frame

    save_png("port_plate_side", strip)
    save_mcmeta("port_plate_side", frametime=10)
    return strip


def make_neon_lights():
    """Build port_plate_light_{green,amber,red}.png (64x64, fullbright neon tube).

    The ring lies 8 and 9 pixels from the edge: a deeper outer edge and a bright core.
    """
    palettes = {
        # (deeper tube edge, mid glow, bright neon core)
        "green": (np.array([34, 152, 52], float),  np.array([62, 212, 80], float),  np.array([154, 255, 148], float)),
        "amber": (np.array([186, 102, 18], float), np.array([238, 150, 34], float), np.array([255, 224, 128], float)),
        "red":   (np.array([164, 34, 34], float),  np.array([226, 62, 58], float),  np.array([255, 154, 148], float)),
    }
    for state, (edge, mid, core) in palettes.items():
        arr = np.zeros((SIZE, SIZE, 3), float)
        for y in range(SIZE):
            for x in range(SIZE):
                mx, my = min(x, SIZE - 1 - x), min(y, SIZE - 1 - y)
                rr = min(mx, my)
                # The walls of the tube take their pixels from further out.
                arr[y, x] = core if rr == 9 else edge if rr == 8 else mid
        save_png(f"port_plate_light_{state}", arr)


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


def make_metal():
    """Build port_plate_metal.png: the walls of the panel, dark at the body and light at the front, as the frames of the machines."""
    arr = np.full((SIZE, SIZE, 3), N3, float)
    for x in range(SIZE):
        corner = min(x, SIZE - 1 - x) in (12, 13)
        arr[0, x] = N2
        arr[1:3, x] = N4 if corner else N3
        arr[3, x] = N5 if corner else N4
    save_png("port_plate_metal", arr)


def make_player_front():
    """Build port_plate.png (64x64), the plate as the player sees it, which is also the picture of the item.

    rr is the distance from the edge in pixels, four to a sixteenth of a block:
      - 0..6 the dark border of the item, 7 a hint of glass, so that the item reads clearly
      - 8..9 the neon band, 10..11 a dark seat round the panel
      - 12 and on: the panel, laid out as machine_top with the orange bars of machine_side. The game draws a socket on it
        round the plugs.
    """
    arr = np.full((SIZE, SIZE, 3), N3, float)
    neon_edge = np.array([34, 152, 52], float)
    neon_core = np.array([154, 255, 148], float)
    for y in range(SIZE):
        for x in range(SIZE):
            mx, my = min(x, SIZE - 1 - x), min(y, SIZE - 1 - y)
            rr = min(mx, my)
            nudge = _steel_nudge(x, y)
            if rr < 7:
                arr[y, x] = N2
            elif rr == 7:
                arr[y, x] = _glass_color(0.55, 0.45)
            elif rr in (8, 9):
                arr[y, x] = neon_core if rr == 9 else neon_edge
            elif rr < 12:
                arr[y, x] = N1
            elif rr < 14:
                arr[y, x] = N5 if max(mx, my) < 14 else N4 + nudge
            elif rr < 16:
                arr[y, x] = N5 if max(mx, my) < 16 else N3 + nudge
            elif rr < 19:
                arr[y, x] = N1
            elif rr < 21:
                arr[y, x] = N5 if max(mx, my) < 21 else N4 + nudge
            else:
                arr[y, x] = N3 + nudge
    # The orange bars, above and below, in the step inside the frame
    for i, col in enumerate((O1, O1, O2, O2, O3, O3, O3, O3, O3, O3, O2, O2, O1, O1)):
        arr[14:16, 25 + i] = arr[48:50, 25 + i] = col
    save_png("port_plate", arr)


def make_all(out=None):
    global OUT
    OUT = Path(out or OUT)
    make_glass_frames()
    make_side_frames()
    make_neon_lights()
    make_metal()
    make_player_front()


if __name__ == "__main__":
    make_all()
