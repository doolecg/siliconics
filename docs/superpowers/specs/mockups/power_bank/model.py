"""Power Bank multiblock model (Layouts A & B) and 16x16 connected texture pieces.

Design direction: calm dark netherite-steel casing with a Create-tank-style recessed glass
window (depth <= 2.5px). One unified calm dark-steel surface works identically across outer
walls and window-adjacent blocks (no clashing hatches), with quiet block seams, thin lighter
outer edges, one thin warm orange line under the top outer edge (cool iron edge on the
Advanced Battery Bank), subtle 1:1-pixel non-dithered glass corner highlights, and a calm
industrial green energy level with a brighter top meniscus row.

=============================================================================
EXACT 16x16 TEXTURE PIECES AND WHEN EACH IS USED
=============================================================================
Side steel casing (5 joined 16x16 pieces; evaluated per face quadrant using
Siliconics' Joined rule: side = horizontal neighbour, vertical = vertical
neighbour, diagonal = diagonal neighbour on the same outer plane):

  1. bank_side.png         (alone)  : !side and !vertical
                                      Outer edges on both axes + thin orange
                                      accent on the upper outer edge (y=1).
  2. bank_side_h.png       (beside) : side and !vertical
                                      Continuous horizontal top/bottom edge +
                                      thin orange accent on top (y=1), quiet
                                      vertical seam where neighbours meet.
  3. bank_side_v.png       (above)  : !side and vertical
                                      Continuous vertical outer edge, quiet
                                      horizontal seam where neighbours meet
                                      (no orange on interior vertical joins).
  4. bank_side_corner.png  (corner) : side and vertical and !diagonal
                                      Inner concave corner step (e.g. L-shape
                                      inside corners).
  5. bank_side_none.png    (inside) : side and vertical and diagonal
                                      Calm interior steel plate with subtle
                                      1px block-boundary seam.

Top & bottom steel casing (5 joined 16x16 pieces; same rule, plain steel, no orange):
  6.  bank_top.png         (alone)
  7.  bank_top_h.png       (beside)
  8.  bank_top_v.png       (above)
  9.  bank_top_corner.png  (corner)
  10. bank_top_none.png    (inside)

Window & level pieces (4 pieces):
  11. bank_window_frame.png : Recessed iron-steel bezel & inner side wall (depth 2.5px).
  12. bank_glass.png        : Clear glass pane at depth 1.0px with calm corner highlights.
  13. bank_level.png        : Repeating calm industrial green capacitor fill (depth 1.8px).
  14. bank_level_top.png    : Brighter top meniscus row drawn only at the level surface.

Advanced Battery Bank tier (differs in outer edge & window frame accent only):
  Uses cool Hopper Iron outer edge (#656C77 / #828A96) and iron bezel in place of
  standard dark steel rim + orange rail (adv_bank_side*.png, adv_bank_top*.png,
  adv_bank_window_frame.png).

=============================================================================
WINDOW SIZE LAYOUTS (both keep > 50% of every large wall calm steel)
=============================================================================
For any contiguous exposed flat wall of width n blocks (W = 16*n px) and
height m blocks (H = 16*m px), one centered recessed window spans y in [4, H-4]:
  - Layout A (Compact sight glass):  n=1 -> 6px,  n=2 -> 12px, n=3 -> 16px, n=5 -> 26px
                                     Formula: 6 if n == 1 else 2 * ((5 * n + 2) // 2)
                                     (~32%..38% of wall width; >= 62% stays steel)
  - Layout B (Wide window):          n=1 -> 8px,  n=2 -> 14px, n=3 -> 22px, n=5 -> 38px
                                     Formula: 8 if n == 1 else 8 * n - 2
                                     (~44%..48% of wall width; >= 52% stays steel)
"""
from pathlib import Path
import sys

_TOOLS = Path(__file__).resolve().parents[5] / "tools"
if str(_TOOLS) not in sys.path:
    sys.path.insert(0, str(_TOOLS))

from models import Box  # noqa: E402


# ---------------------------------------------------------------------------
# Official Siliconics Palette (docs/STYLE_LANGUAGE.md)
# ---------------------------------------------------------------------------
def _hex(h, a=255):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


# Netherite dark steel
N0 = _hex("#171619")
N1 = _hex("#232226")
N2 = _hex("#2F2D33")
N3 = _hex("#3D3B42")
N4 = _hex("#4D4A53")
N5 = _hex("#5F5C66")

# Hopper iron (window frame & Advanced Battery Bank edge)
H2 = _hex("#393E45")
H3 = _hex("#4D535C")
H4 = _hex("#656C77")
H5 = _hex("#828A96")

# Warm Nodeworks orange (thin top accent line on standard tier)
O1 = _hex("#A84E16")
O2 = _hex("#DA7420")
O3 = _hex("#F29E38")

# Calm industrial energy green (NOT neon; full bank stays calm)
G0 = _hex("#133D1C")  # subtle horizontal cell groove
G1 = _hex("#1D622B")  # main calm green body
G2 = _hex("#277D37")  # soft upper cell tone
G3 = _hex("#3CC44B")  # meniscus band
G4 = _hex("#7CE87B")  # 1px top highlight row

# Calm glass specular sheen (crisp muted cool-slate strokes on pure transparent glass, zero dithering)
CLEAR = (0, 0, 0, 0)
GLASS_SOFT = _hex("#7A8C9E")
GLASS_BRIGHT = _hex("#B8C8D8")


# ---------------------------------------------------------------------------
# Minimal 16x16 RGBA pixel-map helper
# ---------------------------------------------------------------------------
class _Map:
    def __init__(self, fill):
        self.p = [[fill for _ in range(16)] for _ in range(16)]

    def rect(self, x, y, w, h, c):
        for j in range(y, y + h):
            for i in range(x, x + w):
                if 0 <= j < 16 and 0 <= i < 16:
                    self.p[j][i] = c
        return self

    def dot(self, x, y, c):
        if 0 <= y < 16 and 0 <= x < 16:
            self.p[y][x] = c
        return self

    def dots(self, c, *pts):
        for x, y in pts:
            self.dot(x, y, c)
        return self

    def frame(self, x, y, w, h, c):
        return (
            self.rect(x, y, w, 1, c)
            .rect(x, y + h - 1, w, 1, c)
            .rect(x, y, 1, h, c)
            .rect(x + w - 1, y, 1, h, c)
        )


def _steel_joined_set(prefix, with_orange, advanced):
    """Build the 5 joined 16x16 steel textures (alone, _h, _v, _corner, _none)."""
    rim = H4 if advanced else N4
    cap = H5 if advanced else N5
    out = {}

    def orange_top(t, x0, x1):
        """One thin warm orange strip inset cleanly on row y=1 (standard tier only)."""
        if not with_orange or advanced:
            return
        t.rect(x0, 1, x1 - x0, 1, O2)
        if x1 - x0 >= 6:
            t.dot(x0, 1, O1).dot(x1 - 1, 1, O1)
            t.rect(x0 + 2, 1, x1 - x0 - 4, 1, O3)

    # 1. alone (!side, !vertical)
    t = _Map(N3)
    t.frame(0, 0, 16, 16, N2)
    t.frame(1, 1, 14, 14, rim)
    t.dots(cap, (1, 1), (14, 1), (1, 14), (14, 14))
    orange_top(t, 4, 12)
    out[prefix] = t.p

    # 2. beside (side, !vertical)
    t = _Map(N3)
    t.rect(0, 0, 16, 1, N2).rect(0, 15, 16, 1, N2)
    t.rect(0, 1, 16, 1, rim).rect(0, 14, 16, 1, rim)
    t.rect(0, 2, 1, 12, N2).rect(15, 2, 1, 12, N2)
    orange_top(t, 2, 14)
    out[f"{prefix}_h"] = t.p

    # 3. above/below (!side, vertical)
    t = _Map(N3)
    t.rect(0, 0, 1, 16, N2).rect(15, 0, 1, 16, N2)
    t.rect(1, 0, 1, 16, rim).rect(14, 0, 1, 16, rim)
    t.rect(2, 0, 12, 1, N2).rect(2, 15, 12, 1, N2)
    out[f"{prefix}_v"] = t.p

    # 4. corner (side, vertical, !diagonal)
    t = _Map(N3)
    t.frame(0, 0, 16, 16, N2)
    t.dots(rim, (1, 1), (14, 1), (1, 14), (14, 14))
    t.dots(cap, (0, 0), (15, 0), (0, 15), (15, 15))
    out[f"{prefix}_corner"] = t.p

    # 5. inside (side, vertical, diagonal)
    t = _Map(N3)
    t.frame(0, 0, 16, 16, N2)
    out[f"{prefix}_none"] = t.p

    return out


def textures():
    """Return all 16x16 RGBA pixel maps for Standard and Advanced Battery Banks."""
    out = {}
    out.update(_steel_joined_set("bank_side", with_orange=True, advanced=False))
    out.update(_steel_joined_set("bank_top", with_orange=False, advanced=False))
    out.update(_steel_joined_set("adv_bank_side", with_orange=False, advanced=True))
    out.update(_steel_joined_set("adv_bank_top", with_orange=False, advanced=True))

    # Window frame bezel: smooth uniform Hopper iron so 1px strips render razor-clean
    t = _Map(H3)
    t.dots(H2, (0, 0), (15, 0), (0, 15), (15, 15))
    out["bank_window_frame"] = t.p

    t = _Map(H5)
    t.dots(H4, (0, 0), (15, 0), (0, 15), (15, 15))
    out["adv_bank_window_frame"] = t.p

    # Dark recessed interior behind empty portion of the window
    out["bank_back"] = _Map(N0).p
    # Recessed side wall inside the window opening (plain dark steel N1)
    out["bank_recess"] = _Map(N1).p

    # Calm glass pane (transparent everywhere except a clean smooth diagonal sheen, zero dithering)
    # Mapped at 1:1 texel scale in upper-left (0..6, 0..6) and lower-right (12..16, 12..16).
    t = _Map(CLEAR)
    # Smooth, continuous 3px diagonal highlight streak (no gaps or checkerboard pixels)
    t.dot(1, 3, GLASS_SOFT).dot(2, 2, GLASS_BRIGHT).dot(3, 1, GLASS_SOFT)
    t.dot(2, 3, GLASS_SOFT)
    # Lower-right quiet 2px balance tick
    t.dot(13, 14, GLASS_SOFT).dot(14, 13, GLASS_SOFT)
    out["bank_glass"] = t.p

    # Repeating calm industrial green energy level (4px horizontal capacitor cells, zero glare)
    t = _Map(G1)
    for y in range(16):
        if y % 4 == 3:
            t.rect(0, y, 16, 1, G0)
        elif y % 4 == 0:
            t.rect(0, y, 16, 1, G2)
    out["bank_level"] = t.p

    # Brighter top meniscus surface (used ONLY for the top row of the energy level)
    t = _Map(G3)
    t.rect(0, 0, 16, 1, G4)
    out["bank_level_top"] = t.p

    return out


# ---------------------------------------------------------------------------
# Multiblock geometry builder (works on ANY voxel set, including L-shapes)
# ---------------------------------------------------------------------------
DIRS = {
    "north": (0, 0, -1), "south": (0, 0, 1),
    "east": (1, 0, 0), "west": (-1, 0, 0),
    "up": (0, 1, 0), "down": (0, -1, 0),
}
UV_AXES = {
    "down": ("east", "north"), "up": ("east", "south"),
    "north": ("west", "down"), "south": ("east", "down"),
    "west": ("south", "down"), "east": ("north", "down"),
}
OPP = {"north": "south", "south": "north", "east": "west", "west": "east", "up": "down", "down": "up"}

# Window depth constants (strictly <= 3 pixels deep!)
DEPTH_GLASS = 1.0
DEPTH_LEVEL = 1.8
DEPTH_BACK = 2.5
FOOT = 4  # top & bottom steel margin in pixels


def joined_tile(side, vertical, diagonal):
    if side and vertical:
        return "_none" if diagonal else "_corner"
    return "_h" if side else "_v" if vertical else ""


def window_width(n_blocks, layout="A"):
    """Width of the centered glass window (in pixels) for a contiguous wall n_blocks wide."""
    if layout == "A":
        return 6 if n_blocks == 1 else 2 * ((5 * n_blocks + 2) // 2)  # 6, 12, 16, 22, 26
    if layout == "B":
        return 8 if n_blocks == 1 else 8 * n_blocks - 2               # 8, 14, 22, 30, 38
    raise ValueError(f"Unknown layout: {layout}")


def box_cells(w, h, d):
    return [(x, y, z) for x in range(w) for y in range(h) for z in range(d)]


def l_shape_cells(height=2):
    """L-shape (3 wide x 3 deep, 2 high = 10 blocks): two 3-block arms meeting at (0, y, 0)."""
    footprint = [(0, 0), (1, 0), (2, 0), (0, 1), (0, 2)]
    return [(x, y, z) for (x, z) in footprint for y in range(height)]


def _quadrant_uv(i, j):
    u0, u1 = (8, 16) if i else (0, 8)
    v0, v1 = (8, 16) if j else (0, 8)
    return (u0, v0, u1, v1)


def _find_wall_runs(cell_set, side):
    dx, dy, dz = DIRS[side]
    exposed = [c for c in cell_set if (c[0] + dx, c[1] + dy, c[2] + dz) not in cell_set]
    by_plane = {}
    for x, y, z in exposed:
        plane = z if side in ("north", "south") else x
        u = x if side in ("north", "south") else z
        by_plane.setdefault(plane, set()).add((u, y))

    runs = []
    for plane, pts in sorted(by_plane.items()):
        remaining = set(pts)
        while remaining:
            seed = min(remaining)
            comp = set()
            stack = [seed]
            while stack:
                p = stack.pop()
                if p not in remaining:
                    continue
                remaining.remove(p)
                comp.add(p)
                for du, dyy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                    nb = (p[0] + du, p[1] + dyy)
                    if nb in remaining:
                        stack.append(nb)
            us = [u for u, _ in comp]
            ys = [y for _, y in comp]
            runs.append(dict(plane=plane, u_lo=min(us), u_hi=max(us), y_lo=min(ys), y_hi=max(ys), comp=comp))
    return runs


def _wall_box(side, plane_px, u0, u1, y0, y1, d0, d1, tex_map):
    if side == "south":
        a = (u0, y0, plane_px - d1)
        b = (u1, y1, plane_px - d0)
    elif side == "north":
        a = (u0, y0, plane_px + d0)
        b = (u1, y1, plane_px + d1)
    elif side == "east":
        a = (plane_px - d1, y0, u0)
        b = (plane_px - d0, y1, u1)
    elif side == "west":
        a = (plane_px + d0, y0, u0)
        b = (plane_px + d1, y1, u1)
    else:
        raise ValueError(side)
    return Box(a, b, tex_map)


def bank_boxes(cells, fill, layout="A", advanced=False):
    """Build exact Minecraft-style boxes for any multiblock Power Bank shape."""
    cell_set = set(cells)
    if not cell_set:
        return []

    side_prefix = "adv_bank_side" if advanced else "bank_side"
    top_prefix = "adv_bank_top" if advanced else "bank_top"
    frame_tex = "adv_bank_window_frame" if advanced else "bank_window_frame"

    y_min_blk = min(y for _, y, _ in cell_set)
    y_max_blk = max(y for _, y, _ in cell_set)
    total_h_px = (y_max_blk - y_min_blk + 1) * 16
    inner_h_px = total_h_px - 2 * FOOT
    level_px = y_min_blk * 16 + FOOT + round(max(0.0, min(1.0, fill)) * inner_h_px)

    windows_by_side_plane = {}
    all_windows = []
    for side in ("north", "south", "west", "east"):
        for run in _find_wall_runs(cell_set, side):
            n_blk = run["u_hi"] - run["u_lo"] + 1
            m_blk = run["y_hi"] - run["y_lo"] + 1
            win_w = window_width(n_blk, layout)
            u_center = (run["u_lo"] + run["u_hi"] + 1) * 8.0
            win_u0 = u_center - win_w / 2.0
            win_u1 = u_center + win_w / 2.0
            win_y0 = run["y_lo"] * 16 + FOOT
            win_y1 = (run["y_hi"] + 1) * 16 - FOOT
            plane_px = (run["plane"] + 1) * 16 if side in ("south", "east") else run["plane"] * 16
            wrec = dict(
                side=side, plane=run["plane"], plane_px=plane_px,
                u0=win_u0, u1=win_u1, y0=win_y0, y1=win_y1,
                n_blk=n_blk, m_blk=m_blk,
            )
            windows_by_side_plane.setdefault((side, run["plane"]), []).append(wrec)
            all_windows.append(wrec)

    out = []

    def has(c, *steps):
        x, y, z = c
        for d in steps:
            dx, dy, dz = DIRS[d]
            x += dx; y += dy; z += dz
        return (x, y, z) in cell_set

    STEEL_THICK = 0.25
    for c in sorted(cell_set):
        bx, by, bz = c
        for face in ("up", "down", "north", "south", "west", "east"):
            if has(c, face):
                continue
            right_d, down_d = UV_AXES[face]
            is_top = face in ("up", "down")
            prefix = top_prefix if is_top else side_prefix
            plane = bz if face in ("north", "south") else bx
            wlist = [] if is_top else windows_by_side_plane.get((face, plane), [])

            for qi in (0, 1):
                for qj in (0, 1):
                    side_d = right_d if qi else OPP[right_d]
                    vert_d = down_d if qj else OPP[down_d]
                    s_join = has(c, side_d) and not has(c, side_d, face)
                    v_join = has(c, vert_d) and not has(c, vert_d, face)
                    d_join = has(c, side_d, vert_d) and not has(c, side_d, vert_d, face)
                    tname = prefix + joined_tile(s_join, v_join, d_join)

                    if is_top:
                        x0 = bx * 16 + (8 if qi else 0)
                        x1 = x0 + 8
                        z0 = bz * 16 + (8 if (qj if face == "up" else 1 - qj) else 0)
                        z1 = z0 + 8
                        y0, y1 = ((by + 1) * 16 - STEEL_THICK, (by + 1) * 16) if face == "up" else (by * 16, by * 16 + STEEL_THICK)
                        uv = _quadrant_uv(qi, qj)
                        out.append(Box((x0, y0, z0), (x1, y1, z1), {face: (tname, uv, 0)}))
                        continue

                    u_base = (bx if face in ("north", "south") else bz) * 16
                    u_dir_pos = face in ("south", "west")
                    if u_dir_pos:
                        qu0 = u_base + (8 if qi else 0)
                        qu1 = qu0 + 8
                    else:
                        qu0 = u_base + (0 if qi else 8)
                        qu1 = qu0 + 8
                    qy1 = by * 16 + (8 if qj else 16)
                    qy0 = qy1 - 8

                    rects = [(qu0, qy0, qu1, qy1)]
                    for w in wlist:
                        hx0, hy0, hx1, hy1 = w["u0"] - 1.0, w["y0"] - 1.0, w["u1"] + 1.0, w["y1"] + 1.0
                        nxt = []
                        for r0, s0, r1, s1 in rects:
                            ix0, iy0 = max(r0, hx0), max(s0, hy0)
                            ix1, iy1 = min(r1, hx1), min(s1, hy1)
                            if ix0 >= ix1 or iy0 >= iy1:
                                nxt.append((r0, s0, r1, s1))
                                continue
                            if r0 < ix0: nxt.append((r0, s0, ix0, s1))
                            if ix1 < r1: nxt.append((ix1, s0, r1, s1))
                            if s0 < iy0: nxt.append((ix0, s0, ix1, iy0))
                            if iy1 < s1: nxt.append((ix0, iy1, ix1, s1))
                        rects = nxt

                    plane_px = (plane + 1) * 16 if face in ("south", "east") else plane * 16
                    for r0, s0, r1, s1 in rects:
                        if r1 - r0 < 1e-3 or s1 - s0 < 1e-3:
                            continue
                        if u_dir_pos:
                            tu0, tu1 = r0 - u_base, r1 - u_base
                        else:
                            tu0, tu1 = 16 - (r1 - u_base), 16 - (r0 - u_base)
                        tv0, tv1 = (by + 1) * 16 - s1, (by + 1) * 16 - s0
                        out.append(_wall_box(face, plane_px, r0, r1, s0, s1, 0.0, STEEL_THICK, {
                            face: (tname, (tu0, tv0, tu1, tv1), 0),
                        }))

    # Recessed windows (1px iron frame + dark interior + calm green level + 1:1 pixel glass sheen)
    for w in all_windows:
        side = w["side"]
        px = w["plane_px"]
        u0, u1, y0, y1 = w["u0"], w["u1"], w["y0"], w["y1"]

        # 4-piece recessed window frame bezel (0.0 .. DEPTH_BACK = 2.5px deep)
        f_look = {side: (frame_tex, (2, 2, 14, 14), 0), "*": ("bank_recess", (0, 0, 16, 16), 0)}
        out.append(_wall_box(side, px, u0 - 1.0, u0, y0 - 1.0, y1 + 1.0, 0.0, DEPTH_BACK, f_look))
        out.append(_wall_box(side, px, u1, u1 + 1.0, y0 - 1.0, y1 + 1.0, 0.0, DEPTH_BACK, f_look))
        out.append(_wall_box(side, px, u0, u1, y0 - 1.0, y0, 0.0, DEPTH_BACK, f_look))
        out.append(_wall_box(side, px, u0, u1, y1, y1 + 1.0, 0.0, DEPTH_BACK, f_look))

        # Dark backing plate behind the window at DEPTH_BACK (2.5px)
        out.append(_wall_box(side, px, u0, u1, y0, y1, DEPTH_BACK, DEPTH_BACK + 0.25, {
            side: ("bank_back", (0, 0, 16, 16), 0),
        }))

        # Calm green energy level inside [y0 .. min(y1, level_px)] at DEPTH_LEVEL (1.8px)
        fill_top = min(y1, level_px)
        if fill_top > y0 + 0.05:
            body_top = max(y0, fill_top - 1.5)
            if body_top > y0 + 0.05:
                cur = y0
                while cur < body_top - 1e-3:
                    nxt = min(body_top, (int(cur // 16) + 1) * 16)
                    v_h = nxt - cur
                    out.append(_wall_box(side, px, u0, u1, cur, nxt, DEPTH_LEVEL, DEPTH_BACK - 0.02, {
                        side: ("bank_level", (0, 16 - v_h, 16, 16), 0),
                    }))
                    cur = nxt
            men_lo = max(y0, fill_top - 1.5)
            out.append(_wall_box(side, px, u0, u1, men_lo, fill_top, DEPTH_LEVEL, DEPTH_BACK - 0.02, {
                side: ("bank_level_top", (0, 0, 16, 4), 0),
                "up": ("bank_level_top", (0, 0, 16, 16), 0),
            }))

        # Calm 1:1-pixel glass corner sheen at DEPTH_GLASS (1.0px) — never stretches or occludes level!
        u_dir_pos = side in ("south", "west")
        gw = min(6.0, u1 - u0)
        gh = min(6.0, y1 - y0)
        if u_dir_pos:
            # Upper-left corner of window
            out.append(_wall_box(side, px, u0, u0 + gw, y1 - gh, y1, DEPTH_GLASS, DEPTH_GLASS + 0.04, {
                side: ("bank_glass", (0, 0, gw, gh), 0),
            }))
            # Lower-right subtle tick (on windows >= 8px wide)
            if u1 - u0 >= 8.0 and y1 - y0 >= 10.0:
                out.append(_wall_box(side, px, u1 - 4.0, u1, y0, y0 + 4.0, DEPTH_GLASS, DEPTH_GLASS + 0.04, {
                    side: ("bank_glass", (12, 12, 16, 16), 0),
                }))
        else:
            # For east/north faces, screen-left is u1!
            out.append(_wall_box(side, px, u1 - gw, u1, y1 - gh, y1, DEPTH_GLASS, DEPTH_GLASS + 0.04, {
                side: ("bank_glass", (0, 0, gw, gh), 0),
            }))
            if u1 - u0 >= 8.0 and y1 - y0 >= 10.0:
                out.append(_wall_box(side, px, u0, u0 + 4.0, y0, y0 + 4.0, DEPTH_GLASS, DEPTH_GLASS + 0.04, {
                    side: ("bank_glass", (12, 12, 16, 16), 0),
                }))

    return out


if __name__ == "__main__":
    tex_maps = textures()
    print(f"Power Bank 16x16 texture pieces ({len(tex_maps)} total):")
    for k in sorted(tex_maps):
        shades = {px for row in tex_maps[k] for px in row if px[3] > 0}
        print(f"  {k:24s} ({len(shades)} visible shade(s))")
    for layout in ("A", "B"):
        widths = {n: window_width(n, layout) for n in (1, 2, 3, 5)}
        pcts = {n: f"{widths[n] / (16 * n) * 100:.0f}%" for n in (1, 2, 3, 5)}
        print(f"Layout {layout} window widths (px): {widths}  share of wall width: {pcts}")
