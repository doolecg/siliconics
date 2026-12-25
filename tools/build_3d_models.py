"""
Siliconics — 3D Voxel Block Model Generator (v5)
- 22 Solid Full-Cube Machines: 100% watertight 6-face closed boxes + solid [0,0,0]..[16,1,16] floor seal
  (ZERO floor X-ray, ZERO missing inner faces).
- 6 AE2-Inscriber-Style Hollow Functional Machines (lithography, fabricator, recovery_bench,
  matter_condenser, scanner, replicator): Open C-frame / gantry / arch 3D silhouettes (paired with
  Shapes.block() + .noOcclusion() in Java and live 60 FPS HollowMachineRenderer animations!).
"""
import json
from pathlib import Path
from glow import LIT

MODELS_DIR = Path(__file__).resolve().parent.parent / "common" / "src" / "generated" / "resources" / "assets" / "siliconics" / "models" / "block"

def clamp_uv(uv):
    return [max(0.0, min(16.0, round(v, 3))) for v in uv]

def default_uv(fname, a, b):
    x0, y0, z0 = a
    x1, y1, z1 = b
    if fname == "north": return clamp_uv([16 - x1, 16 - y1, 16 - x0, 16 - y0])
    if fname == "south": return clamp_uv([x0, 16 - y1, x1, 16 - y0])
    if fname == "east":  return clamp_uv([16 - z1, 16 - y1, 16 - z0, 16 - y0])
    if fname == "west":  return clamp_uv([z0, 16 - y1, z1, 16 - y0])
    if fname == "up":    return clamp_uv([x0, z0, x1, z1])
    if fname == "down":  return clamp_uv([x0, 16 - z1, x1, 16 - z0])
    raise ValueError(fname)

def on_boundary(fname, a, b, max_y=16):
    x0, y0, z0 = a
    x1, y1, z1 = b
    return (
        (fname == "north" and z0 == 0) or
        (fname == "south" and z1 == 16) or
        (fname == "west"  and x0 == 0) or
        (fname == "east"  and x1 == 16) or
        (fname == "down"  and y0 == 0) or
        (fname == "up"    and y1 == max_y)
    )

def pixel_uv(fname, a, b):
    """Exact 1:1 texel-density UV centered in [0..16] — guarantees zero texture stretching for any box size <= 16."""
    x0, y0, z0 = a
    x1, y1, z1 = b
    dx, dy, dz = x1 - x0, y1 - y0, z1 - z0
    w, h = {
        "north": (dx, dy), "south": (dx, dy),
        "east": (dz, dy),  "west": (dz, dy),
        "up": (dx, dz),    "down": (dx, dz),
    }[fname]
    w = min(16.0, max(0.05, w))
    h = min(16.0, max(0.05, h))
    u0 = (16.0 - w) * 0.5
    v0 = (16.0 - h) * 0.5
    return clamp_uv([u0, v0, u0 + w, v0 + h])

def solid_box(name, a, b, tex_map, inner_tex="#top", uv_overrides=None, allow_cull=True, full_uv=False, pixel_map=False, light_emission=None):
    """100% closed 6-face Minecraft element box. Never leaves a face missing."""
    uv_overrides = uv_overrides or {}
    faces = {}
    for fname in ("north", "south", "east", "west", "up", "down"):
        tex = tex_map.get(fname, inner_tex)
        if fname in uv_overrides:
            uv = clamp_uv(uv_overrides[fname])
        elif full_uv:
            uv = [0, 0, 16, 16]
        elif pixel_map:
            uv = pixel_uv(fname, a, b)
        else:
            uv = default_uv(fname, a, b)
        f = {"uv": uv, "texture": tex}
        if allow_cull and on_boundary(fname, a, b):
            f["cullface"] = fname
        faces[fname] = f
    el = {"name": name, "from": list(a), "to": list(b), "faces": faces}
    if light_emission is not None:
        el["light_emission"] = light_emission
        el["shade"] = False
    return el

def all_faces(tex):
    return {f: tex for f in ("north", "south", "east", "west", "up", "down")}

# ---------------------------------------------------------------------------
# 1. Fuel Generator (Solid Watertight 3D EnderIO-Style Block)
# ---------------------------------------------------------------------------
def build_generator_elements():
    els = []
    els.append(solid_box("base_slab", (0, 0, 0), (16, 1, 16), {
        "north": "#front", "south": "#side", "east": "#side", "west": "#side",
        "up": "#bottom", "down": "#bottom",
    }, inner_tex="#bottom"))
    els.append(solid_box("core_body", (0.35, 1, 2), (15.65, 13.5, 15), {
        "north": "#front", "south": "#side", "east": "#side", "west": "#side",
        "up": "#top", "down": "#bottom",
    }, inner_tex="#bottom"))
    els.append(solid_box("back_wall", (0, 1, 15), (16, 13.5, 16), {
        "south": "#side", "east": "#side", "west": "#side",
        "north": "#bottom", "up": "#top", "down": "#bottom",
    }, inner_tex="#bottom"))
    els.append(solid_box("top_rail_west", (0, 13.5, 0), (5, 16, 16), {
        "north": "#front", "south": "#side", "west": "#side", "up": "#top",
    }, inner_tex="#bottom"))
    els.append(solid_box("top_rail_east", (11, 13.5, 0), (16, 16, 16), {
        "north": "#front", "south": "#side", "east": "#side", "up": "#top",
    }, inner_tex="#bottom"))
    els.append(solid_box("top_rim_north", (5, 13.5, 0), (11, 16, 1.5), {
        "north": "#front", "up": "#top",
    }, inner_tex="#bottom"))
    els.append(solid_box("top_rim_south", (5, 13.5, 14.5), (11, 16, 16), {
        "south": "#side", "up": "#top",
    }, inner_tex="#bottom"))
    els.append(solid_box("top_pipe_north", (5, 13.6, 3.2), (11, 15.2, 5.6), {
        "up": "#top", "down": "#top", "north": "#top", "south": "#top",
    }, inner_tex="#bottom", uv_overrides={
        "up": [5, 3, 11, 6], "down": [5, 3, 11, 6], "north": [5, 3, 11, 5], "south": [5, 3, 11, 5],
    }))
    els.append(solid_box("top_pipe_south", (5, 13.6, 10.4), (11, 15.2, 12.8), {
        "up": "#top", "down": "#top", "north": "#top", "south": "#top",
    }, inner_tex="#bottom", uv_overrides={
        "up": [5, 10, 11, 13], "down": [5, 10, 11, 13], "north": [5, 10, 11, 12], "south": [5, 10, 11, 12],
    }))
    els.append(solid_box("front_post_west", (0, 1, 0), (2, 13.5, 2), {"north": "#front", "west": "#side"}, inner_tex="#bottom"))
    els.append(solid_box("front_post_east", (14, 1, 0), (16, 13.5, 2), {"north": "#front", "east": "#side"}, inner_tex="#bottom"))
    els.append(solid_box("front_sill", (2, 1, 0), (14, 2, 2), {"north": "#front"}, inner_tex="#bottom"))
    els.append(solid_box("firebox_jamb_w", (2, 2, 0), (3, 6.8, 2), {"north": "#front"}, inner_tex="#bottom"))
    els.append(solid_box("firebox_jamb_e", (13, 2, 0), (14, 6.8, 2), {"north": "#front"}, inner_tex="#bottom"))
    els.append(solid_box("front_divider", (2, 6.8, 0), (14, 9, 2), {"north": "#front"}, inner_tex="#bottom"))
    els.append(solid_box("front_lintel", (2, 13, 0), (14, 13.5, 2), {"north": "#front"}, inner_tex="#bottom"))
    for idx, (gx0, gx1) in enumerate(((4, 5), (7, 9), (11, 12))):
        els.append(solid_box(f"grate_bar_{idx}", (gx0, 9, 0.8), (gx1, 13, 2), {"north": "#front"}, inner_tex="#bottom"))
    for tag, x0, x1, fdir in (("east", 15.65, 16, "east"), ("west", 0, 0.35, "west")):
        els.append(solid_box(f"side_{tag}_top", (x0, 12, 2), (x1, 13.5, 15), {fdir: "#side"}, inner_tex="#bottom"))
        els.append(solid_box(f"side_{tag}_bot", (x0, 1, 2), (x1, 3, 15), {fdir: "#side"}, inner_tex="#bottom"))
        els.append(solid_box(f"side_{tag}_front", (x0, 3, 2), (x1, 12, 3), {fdir: "#side"}, inner_tex="#bottom"))
        els.append(solid_box(f"side_{tag}_back", (x0, 3, 13), (x1, 12, 15), {fdir: "#side"}, inner_tex="#bottom"))
        px0, px1 = (15.65, 16.0) if tag == "east" else (0.0, 0.35)
        els.append(solid_box(f"side_{tag}_port", (px0, 5, 5), (px1, 11, 11), {fdir: "#side"}, inner_tex="#bottom"))
    return els

# ---------------------------------------------------------------------------
# 2. Shared Watertight Solid Machine Chassis
# ---------------------------------------------------------------------------
def watertight_chassis(bay_x=(3, 13), bay_y=(5, 13), bay_z=2.0):
    """Watertight 3D machine chassis with bold recessed front bay and near-flush (0.35px) top/side relief
    so cables plugged into Back, Top, Bottom, East, or West seat 100% flush with zero floating air gap."""
    bx0, bx1 = bay_x
    by0, by1 = bay_y
    els = []
    els.append(solid_box("base_slab", (0, 0, 0), (16, 1, 16), {
        "north": "#front", "south": "#side", "east": "#side", "west": "#side", "up": "#top", "down": "#top",
    }, inner_tex="#top"))
    els.append(solid_box("core_body", (0.35, 1, bay_z), (15.65, 15.65, 15), {
        "north": "#front", "south": "#side", "east": "#side", "west": "#side", "up": "#top", "down": "#top",
    }, inner_tex="#top"))
    els.append(solid_box("back_wall", (0, 1, 15), (16, 15.65, 16), {
        "south": "#side", "east": "#side", "west": "#side", "north": "#top", "up": "#top", "down": "#top",
    }, inner_tex="#top"))
    els.append(solid_box("front_post_west", (0, 1, 0), (bx0, 15.65, bay_z), {"north": "#front", "west": "#side"}, inner_tex="#top"))
    els.append(solid_box("front_post_east", (bx1, 1, 0), (16, 15.65, bay_z), {"north": "#front", "east": "#side"}, inner_tex="#top"))
    if by1 < 15.65:
        els.append(solid_box("front_top_lintel", (bx0, by1, 0), (bx1, 15.65, bay_z), {"north": "#front"}, inner_tex="#top"))
    if by0 > 1:
        els.append(solid_box("front_bottom_sill", (bx0, 1, 0), (bx1, by0, bay_z), {"north": "#front"}, inner_tex="#top"))
    els.append(solid_box("top_rail_west", (0, 15.65, 0), (3, 16, 16), {"north": "#front", "south": "#side", "west": "#side", "up": "#top"}, inner_tex="#top"))
    els.append(solid_box("top_rail_east", (13, 15.65, 0), (16, 16, 16), {"north": "#front", "south": "#side", "east": "#side", "up": "#top"}, inner_tex="#top"))
    els.append(solid_box("top_rail_north", (3, 15.65, 0), (13, 16, 3), {"north": "#front", "up": "#top"}, inner_tex="#top"))
    els.append(solid_box("top_rail_south", (3, 15.65, 13), (13, 16, 16), {"south": "#side", "up": "#top"}, inner_tex="#top"))
    for tag, x0, x1, fdir in (("east", 15.65, 16, "east"), ("west", 0, 0.35, "west")):
        els.append(solid_box(f"side_{tag}_top", (x0, 13, bay_z), (x1, 15.65, 15), {fdir: "#side"}, inner_tex="#top"))
        els.append(solid_box(f"side_{tag}_bot", (x0, 1, bay_z), (x1, 3, 15), {fdir: "#side"}, inner_tex="#top"))
        if bay_z < 3:
            els.append(solid_box(f"side_{tag}_front", (x0, 3, bay_z), (x1, 13, 3), {fdir: "#side"}, inner_tex="#top"))
        els.append(solid_box(f"side_{tag}_back", (x0, 3, 13), (x1, 13, 15), {fdir: "#side"}, inner_tex="#top"))
    return els

def add_front_protrusion(els, name, x0, y0, x1, y1, z0=0.9, z1=2.0):
    dz = max(0.2, z1 - z0)
    els.append(solid_box(name, (x0, y0, z0), (x1, y1, z1), all_faces("#front"), inner_tex="#front", uv_overrides={
        "north": [16 - x1, 16 - y1, 16 - x0, 16 - y0],
        "south": [16 - x1, 16 - y1, 16 - x0, 16 - y0],
        "east":  [max(0, min(16 - dz, 16 - x1)), 16 - y1, min(16, max(dz, 16 - x1 + dz)), 16 - y0],
        "west":  [max(0, 16 - x0 - dz), 16 - y1, min(16, max(dz, 16 - x0)), 16 - y0],
        "up":    [16 - x1, max(0, min(16 - dz, 16 - y1)), 16 - x0, min(16, max(dz, 16 - y1 + dz))],
        "down":  [16 - x1, max(0, 16 - y0 - dz), 16 - x0, min(16, max(dz, 16 - y0))],
    }))

# The middles of the nine ports of a memory reader, and half the size of one. HollowMachineRenderer puts the sticks into them.
READER_PORTS = [(x, y) for y in (12.3, 9.55, 6.8) for x in (12.05, 8.38, 4.71)]
READER_PORT = (1.2, 0.75)

def memory_reader_els(lit):
    """A deep bay with nine steel ports, a lip under it, and the reading bar in the panel below."""
    steel, panel, above, ahead, dark = (0, 0), (0, 4), (0, 8), (0, 9), (0, 10)
    def part(name, a, b, at, **more):
        w, h, d = (b[i] - a[i] for i in range(3))
        def uv(du, dv, at=at): return [at[0], at[1], at[0] + du, at[1] + dv]
        sides = {"north": uv(w, h), "south": uv(w, h), "east": uv(d, h), "west": uv(d, h), "up": uv(w, d), "down": uv(w, d)}
        return solid_box(name, a, b, all_faces("#parts"), inner_tex="#parts", allow_cull=False, uv_overrides=sides | more.pop("uv", {}), **more)
    els = [el for el in watertight_chassis(bay_x=(2.5, 13.5), bay_y=(5, 14), bay_z=3.0) if el["name"] != "front_bottom_sill"]
    # What faces into the bay is as dark as its back.
    inside = {"front_post_west": ("east", [12, 0.35, 15, 15]), "front_post_east": ("west", [12, 0.35, 15, 15]), "front_top_lintel": ("down", [0, 10, 11, 13])}
    for el in els:
        if el["name"] in inside:
            face, uv = inside[el["name"]]
            el["faces"][face] = {"uv": uv, "texture": "#parts"}
    els.append(solid_box("sill", (2.5, 1, 0), (13.5, 2, 3), all_faces("#front"), inner_tex="#top"))
    els.append(part("panel", (2.5, 2, 0.9), (13.5, 4.6, 3), panel))
    els.append(part("lip", (2.5, 4.6, 0.15), (13.5, 5, 3), steel))
    els.append(part("reading_bar", (4, 3, 0.1), (12, 3.7, 0.9), ahead, light_emission=15 if lit else 7,
                    uv={"up": [*above, 8, 8.8], "down": [*ahead, 8, 9.8]}))
    w, h = READER_PORT
    for i, (x, y) in enumerate(READER_PORTS):
        for end, a, b, at in (("top", (x - w, y + 0.35, 2.55), (x + w, y + h, 3), steel), ("foot", (x - w, y - h, 2.55), (x + w, y - 0.35, 3), steel),
                              ("left", (x - w, y - 0.35, 2.55), (x - 0.8, y + 0.35, 3), steel), ("right", (x + 0.8, y - 0.35, 2.55), (x + w, y + 0.35, 3), steel)):
            els.append(part(f"port_{i}_{end}", tuple(round(v, 3) for v in a), tuple(round(v, 3) for v in b), at))
    return els

# ---------------------------------------------------------------------------
# 3. Six AE2-Inscriber-Style Hollow Functional Machines (Static Frame + Stage;
#    Animated moving carriages/pistons/lasers rendered smoothly by HollowMachineRenderer!)
# ---------------------------------------------------------------------------
HOLLOW_TEX_COMMON = {
    "top": "siliconics:block/machine_top",
    "side": "siliconics:block/machine_side",
    "orange": "siliconics:block/hollow_plate_orange",
    "pillar": "siliconics:block/hollow_pillar",
    "iron": "siliconics:block/hollow_iron",
    "copper": "siliconics:block/hollow_copper",
    "glow_green": "siliconics:block/part/glow_green",
    "glow_purple": "siliconics:block/part/glow_purple",
    "glow_blue": "siliconics:block/part/glow_blue",
}

def hollow_lithography_els(lit=False):
    els = [
        # Heavy bottom base & top optical turret (AE2 C-frame!)
        solid_box("base", (0, 0, 0), (16, 3.2, 16), {
            "up": "#top", "down": "#top", "north": "#orange", "south": "#orange", "east": "#orange", "west": "#orange",
        }, inner_tex="#top", uv_overrides={"north": [0, 13, 16, 16], "south": [0, 13, 16, 16], "east": [0, 13, 16, 16], "west": [0, 13, 16, 16]}),
        solid_box("top_cap", (0, 12.8, 0), (16, 16, 16), {
            "up": "#top", "down": "#top", "north": "#orange", "south": "#orange", "east": "#orange", "west": "#orange",
        }, inner_tex="#top", uv_overrides={"north": [0, 0, 16, 3.2], "south": [0, 0, 16, 3.2], "east": [0, 0, 16, 3.2], "west": [0, 0, 16, 3.2]}),
        # Rear structural spine wall (leaves front & sides open!)
        solid_box("back_spine", (0, 3.2, 12.5), (16, 12.8, 16), {
            "north": "#side", "south": "#side", "east": "#side", "west": "#side", "up": "#top", "down": "#top",
        }, inner_tex="#top"),
        # Slim front-west support rod (keeps front-east view wide open)
        solid_box("front_rod_w", (0.5, 3.2, 0.5), (2.2, 12.8, 2.2), all_faces("#pillar"), inner_tex="#pillar", pixel_map=True, allow_cull=False),
        # Wafer stage chuck + etched silicon wafer inside hollow cavity (1:1 pixel UVs on thin rim walls, full disc on top/bottom!)
        solid_box("wafer_chuck", (3.5, 3.2, 3.5), (12.5, 4.4, 12.5), all_faces("#iron"), inner_tex="#iron", pixel_map=True, allow_cull=False),
        solid_box("wafer_disk", (4.5, 4.4, 4.5), (11.5, 5.1, 11.5), all_faces("#wafer"), inner_tex="#wafer", pixel_map=True, allow_cull=False,
                  uv_overrides={"up": [0, 0, 16, 16], "down": [0, 0, 16, 16]}),
        # Detailed green/blue optical focus indicator lens on front base
        solid_box("status_led", (12.5, 1.0, 0.0), (14.5, 2.4, 0.6), all_faces("#glow_blue" if lit else "#glow_green"),
                  inner_tex="#top", pixel_map=True, allow_cull=False, uv_overrides={"north": [0, 0, 16, 16]}, light_emission=15 if lit else None),
    ]
    return els

def hollow_fabricator_els(lit=False):
    return [
        solid_box("base", (0, 0, 0), (16, 3.0, 16), {
            "up": "#top", "down": "#top", "north": "#orange", "south": "#orange", "east": "#orange", "west": "#orange",
        }, inner_tex="#top", uv_overrides={"north": [0, 13, 16, 16], "south": [0, 13, 16, 16], "east": [0, 13, 16, 16], "west": [0, 13, 16, 16]}),
        solid_box("top_cap", (0, 13.4, 0), (16, 16, 16), {
            "up": "#top", "down": "#top", "north": "#orange", "south": "#orange", "east": "#orange", "west": "#orange",
        }, inner_tex="#top", uv_overrides={"north": [0, 0, 16, 2.6], "south": [0, 0, 16, 2.6], "east": [0, 0, 16, 2.6], "west": [0, 0, 16, 2.6]}),
        # Twin rear columns + recessed rear bridge (open front & sides!)
        solid_box("rear_col_w", (0, 3.0, 12.4), (3.2, 13.4, 16), all_faces("#side"), inner_tex="#top"),
        solid_box("rear_col_e", (12.8, 3.0, 12.4), (16, 13.4, 16), all_faces("#side"), inner_tex="#top"),
        solid_box("rear_bridge", (3.2, 3.0, 13.8), (12.8, 13.4, 16), all_faces("#side"), inner_tex="#top"),
        solid_box("front_rod_w", (0.5, 3.0, 0.5), (2.1, 13.4, 2.1), all_faces("#pillar"), inner_tex="#pillar", pixel_map=True, allow_cull=False),
        # A hot plate, dim while nothing is made
        solid_box("build_grid", (2.8, 3.0, 2.8), (13.2, 4.0, 13.2), all_faces("#fab_edge") | {"up": "#fab_grid"}, inner_tex="#fab_edge", allow_cull=False,
                  uv_overrides={"up": [0, 0, 16, 16]} | {f: [2.8, 0, 13.2, 1] for f in ("north", "south", "east", "west")}, light_emission=15 if lit else 3),
    ]

def hollow_recovery_bench_els():
    return [
        solid_box("bench_base", (0, 0, 0), (16, 4.2, 16), {
            "up": "#top", "down": "#top", "north": "#orange", "south": "#orange", "east": "#orange", "west": "#orange",
        }, inner_tex="#top", uv_overrides={"north": [0, 12, 16, 16], "south": [0, 12, 16, 16], "east": [0, 12, 16, 16], "west": [0, 12, 16, 16]}),
        # Rear diagnostic backboard + cantilevered overhead canopy!
        solid_box("backboard", (0, 4.2, 11.6), (16, 16, 16), all_faces("#side"), inner_tex="#top"),
        solid_box("canopy", (0, 13.0, 2.0), (16, 16, 11.6), {
            "up": "#top", "down": "#top", "north": "#orange", "south": "#orange", "east": "#orange", "west": "#orange",
        }, inner_tex="#top", uv_overrides={"north": [0, 0, 16, 3], "east": [2, 0, 11.6, 3], "west": [2, 0, 11.6, 3]}),
        # Warm copper-orange clamp rails + mounted green PCB/drive platter (1:1 side walls, full PCB top!)
        solid_box("clamp_w", (2.5, 4.2, 2.5), (4.0, 5.8, 10.5), all_faces("#copper"), inner_tex="#copper", pixel_map=True, allow_cull=False),
        solid_box("clamp_e", (12.0, 4.2, 2.5), (13.5, 5.8, 10.5), all_faces("#copper"), inner_tex="#copper", pixel_map=True, allow_cull=False),
        solid_box("pcb_platter", (4.0, 4.2, 3.0), (12.0, 5.3, 10.2), all_faces("#pcb"), inner_tex="#pcb", pixel_map=True, allow_cull=False,
                  uv_overrides={"up": [0, 0, 16, 16], "down": [0, 0, 16, 16]}),
        solid_box("status_led", (6.5, 1.3, 0.0), (9.5, 2.7, 0.5), all_faces("#glow_green"), inner_tex="#top", pixel_map=True, allow_cull=False,
                  uv_overrides={"north": [2, 5, 14, 11]}, light_emission=12),
    ]

def hollow_matter_condenser_els():
    return [
        # Heavy AE2-Inscriber-style C-frame (base + top + sturdy rear spine)
        solid_box("base", (0, 0, 0), (16, 2.6, 16), {
            "up": "#top", "down": "#top", "north": "#orange", "south": "#orange", "east": "#orange", "west": "#orange",
        }, inner_tex="#top", uv_overrides={"north": [0, 13.4, 16, 16], "south": [0, 13.4, 16, 16], "east": [0, 13.4, 16, 16], "west": [0, 13.4, 16, 16]}),
        solid_box("top_cap", (0, 13.4, 0), (16, 16, 16), {
            "up": "#top", "down": "#top", "north": "#orange", "south": "#orange", "east": "#orange", "west": "#orange",
        }, inner_tex="#top", uv_overrides={"north": [0, 0, 16, 2.6], "south": [0, 0, 16, 2.6], "east": [0, 0, 16, 2.6], "west": [0, 0, 16, 2.6]}),
        solid_box("back_spine", (0, 2.6, 12.4), (16, 13.4, 16), all_faces("#side"), inner_tex="#top"),
        # Recessed base & top actuator sleeves (moving pistons + pulsing violet core drawn by HollowMachineRenderer!)
        solid_box("sleeve_bot", (4.0, 2.6, 4.0), (12.0, 3.3, 12.0), all_faces("#pillar"), inner_tex="#pillar", pixel_map=True, allow_cull=False),
        solid_box("sleeve_top", (4.0, 12.7, 4.0), (12.0, 13.4, 12.0), all_faces("#pillar"), inner_tex="#pillar", pixel_map=True, allow_cull=False),
    ]

def hollow_scanner_els():
    return [
        solid_box("base", (0, 0, 0), (16, 3.0, 16), {
            "up": "#top", "down": "#top", "north": "#orange", "south": "#orange", "east": "#orange", "west": "#orange",
        }, inner_tex="#top", uv_overrides={"north": [0, 13, 16, 16], "south": [0, 13, 16, 16], "east": [0, 13, 16, 16], "west": [0, 13, 16, 16]}),
        solid_box("top_cap", (0, 13.4, 0), (16, 16, 16), {
            "up": "#top", "down": "#top", "north": "#orange", "south": "#orange", "east": "#orange", "west": "#orange",
        }, inner_tex="#top", uv_overrides={"north": [0, 0, 16, 2.6], "south": [0, 0, 16, 2.6], "east": [0, 0, 16, 2.6], "west": [0, 0, 16, 2.6]}),
        # Twin heavy optical emitter pillars on west & east + solid full rear power/conduit spine (front stays wide open!)
        solid_box("pillar_w", (0, 3.0, 4.5), (3.0, 13.4, 13.0), all_faces("#side"), inner_tex="#top"),
        solid_box("pillar_e", (13.0, 3.0, 4.5), (16, 13.4, 13.0), all_faces("#side"), inner_tex="#top"),
        solid_box("back_spine", (0, 3.0, 13.0), (16, 13.4, 16), all_faces("#side"), inner_tex="#top"),
        # Detailed inlaid violet emitter optics inside both pillars (1:1 crisp pixel mapping!)
        solid_box("optic_w", (2.8, 4.0, 6.8), (3.3, 12.4, 9.2), all_faces("#glow_purple"), inner_tex="#glow_purple", pixel_map=True, allow_cull=False, light_emission=15),
        solid_box("optic_e", (12.7, 4.0, 6.8), (13.2, 12.4, 9.2), all_faces("#glow_purple"), inner_tex="#glow_purple", pixel_map=True, allow_cull=False, light_emission=15),
        # Central specimen pedestal (sweeping teal laser + holo specimen rendered by HollowMachineRenderer!)
        solid_box("pedestal", (5.0, 3.0, 5.0), (11.0, 4.0, 11.0), all_faces("#iron"), inner_tex="#iron", pixel_map=True, allow_cull=False),
    ]

def hollow_replicator_els():
    return [
        solid_box("base", (0, 0, 0), (16, 2.8, 16), {
            "up": "#top", "down": "#top", "north": "#orange", "south": "#orange", "east": "#orange", "west": "#orange",
        }, inner_tex="#top", uv_overrides={"north": [0, 13.2, 16, 16], "south": [0, 13.2, 16, 16], "east": [0, 13.2, 16, 16], "west": [0, 13.2, 16, 16]}),
        solid_box("top_cap", (0, 13.2, 0), (16, 16, 16), {
            "up": "#top", "down": "#top", "north": "#orange", "south": "#orange", "east": "#orange", "west": "#orange",
        }, inner_tex="#top", uv_overrides={"north": [0, 0, 16, 2.8], "south": [0, 0, 16, 2.8], "east": [0, 0, 16, 2.8], "west": [0, 0, 16, 2.8]}),
        # Full solid rear power/conduit spine + slim front-west strut (keeps front & sides wide open, full back flush for cables!)
        solid_box("back_spine", (0, 2.8, 12.8), (16, 13.2, 16), all_faces("#side"), inner_tex="#top"),
        solid_box("col_nw", (0.4, 2.8, 0.4), (2.2, 13.2, 2.2), all_faces("#pillar"), inner_tex="#pillar", pixel_map=True, allow_cull=False),
        # Top & bottom copper focal synthesis rings (energy column + rising hologram rendered by HollowMachineRenderer!)
        solid_box("ring_bot", (4.8, 2.8, 4.8), (11.2, 3.9, 11.2), all_faces("#copper"), inner_tex="#copper", pixel_map=True, allow_cull=False),
        solid_box("ring_top", (4.8, 12.1, 4.8), (11.2, 13.2, 11.2), all_faces("#copper"), inner_tex="#copper", pixel_map=True, allow_cull=False),
    ]

def build_cryostat_els():
    """
    Upgraded 2-block-tall Cryostat (y=0..32) with exact 1:1 unstretched UVs on every single box!
    """
    els = [
        # Bottom cryo-sump & Top cryogenic manifold (0..3 and 29..32)
        solid_box("base_sump", (0, 0, 0), (16, 3, 16), {
            "up": "#top", "down": "#top", "north": "#orange", "south": "#orange", "east": "#orange", "west": "#orange",
        }, inner_tex="#top", allow_cull=False, uv_overrides={"north": [0, 13, 16, 16], "south": [0, 13, 16, 16], "east": [0, 13, 16, 16], "west": [0, 13, 16, 16]}),
        solid_box("top_manifold", (0, 29, 0), (16, 32, 16), {
            "up": "#top", "down": "#top", "north": "#orange", "south": "#orange", "east": "#orange", "west": "#orange",
        }, inner_tex="#top", allow_cull=False, uv_overrides={"north": [0, 0, 16, 3], "south": [0, 0, 16, 3], "east": [0, 0, 16, 3], "west": [0, 0, 16, 3]}),
        # Lower QPU pedestal base
        solid_box("qpu_pedestal", (4.5, 3, 4.5), (11.5, 4.2, 11.5), all_faces("#iron"), inner_tex="#iron", pixel_map=True, allow_cull=False),
    ]
    # 4 heavy dark netherite corner columns split cleanly at the mid-height copper clamp (h=12.2 each -> 1:1 UV, zero stretch!)
    for x in (0, 14.2):
        for z in (0, 14.2):
            els.append(solid_box(f"col_lo_{int(x)}_{int(z)}", (x, 3, z), (x + 1.8, 15.2, z + 1.8),
                                 all_faces("#pillar"), inner_tex="#pillar", pixel_map=True, allow_cull=False))
            els.append(solid_box(f"col_hi_{int(x)}_{int(z)}", (x, 16.8, z), (x + 1.8, 29, z + 1.8),
                                 all_faces("#pillar"), inner_tex="#pillar", pixel_map=True, allow_cull=False))
            els.append(solid_box(f"clamp_{int(x)}_{int(z)}", (max(0, x - 0.1), 15.2, max(0, z - 0.1)), (min(16, x + 1.9), 16.8, min(16, z + 1.9)),
                                 all_faces("#copper"), inner_tex="#copper", pixel_map=True, allow_cull=False))
    # Ribbed fullbright cyan-blue cryo-coolant emitters wrapping all 4 upper sides (y=27.2..29, 1:1 UV!)
    els.append(solid_box("cryo_ring_n", (1.8, 27.2, 0.3), (14.2, 29.0, 1.0), all_faces("#glow_blue"), inner_tex="#glow_blue", pixel_map=True, allow_cull=False, light_emission=15))
    els.append(solid_box("cryo_ring_s", (1.8, 27.2, 15.0), (14.2, 29.0, 15.7), all_faces("#glow_blue"), inner_tex="#glow_blue", pixel_map=True, allow_cull=False, light_emission=15))
    els.append(solid_box("cryo_ring_w", (0.3, 27.2, 1.8), (1.0, 29.0, 14.2), all_faces("#glow_blue"), inner_tex="#glow_blue", pixel_map=True, allow_cull=False, light_emission=15))
    els.append(solid_box("cryo_ring_e", (15.0, 27.2, 1.8), (15.7, 29.0, 14.2), all_faces("#glow_blue"), inner_tex="#glow_blue", pixel_map=True, allow_cull=False, light_emission=15))
    # 4 stepped octagonal golden dilution refrigerator stages + copper capillary tubes (all 1:1 pixel UVs!)
    for idx, (y, r) in enumerate(((25.0, 6.4), (20.2, 5.4), (15.8, 4.4), (11.6, 3.4))):
        els.append(solid_box(f"stage_a_{idx}", (8 - r, y, 8 - r * 0.62), (8 + r, y + 1.2, 8 + r * 0.62), all_faces("#gold"), inner_tex="#gold", pixel_map=True, allow_cull=False))
        els.append(solid_box(f"stage_b_{idx}", (8 - r * 0.62, y + 0.02, 8 - r), (8 + r * 0.62, y + 1.18, 8 + r), all_faces("#gold"), inner_tex="#gold", pixel_map=True, allow_cull=False))
        for dx in (-r * 0.56, r * 0.56 - 0.85):
            for dz in (-r * 0.46, r * 0.46 - 0.85):
                els.append(solid_box(f"tube_{idx}_{int(dx+10)}_{int(dz+10)}", (8 + dx, y - 4.4, 8 + dz), (8 + dx + 0.85, y, 8 + dz + 0.85),
                                     all_faces("#copper"), inner_tex="#copper", pixel_map=True, allow_cull=False))
    # Central dark vacuum spindle split at y=19.6 (9.4px each -> exact 1:1 UV!) + golden QPU cradle ring
    els.append(solid_box("spindle_lo", (7.2, 10.2, 7.2), (8.8, 19.6, 8.8), all_faces("#iron"), inner_tex="#iron", pixel_map=True, allow_cull=False))
    els.append(solid_box("spindle_hi", (7.2, 19.6, 7.2), (8.8, 29.0, 8.8), all_faces("#iron"), inner_tex="#iron", pixel_map=True, allow_cull=False))
    els.append(solid_box("qpu_cradle_top", (4.8, 9.2, 4.8), (11.2, 10.4, 11.2), all_faces("#gold"), inner_tex="#gold", pixel_map=True, allow_cull=False))
    return els

def lights(elements, textures):
    """The lit pixels of a block that is on, as faces just before the ones they belong to, at full brightness."""
    out = []
    for e in elements:
        a, b = e["from"], e["to"]
        for fname, f in e["faces"].items():
            lit = LIT.get(textures[f["texture"][1:]].split("/")[-1], ())
            axis, ahead = {"north": (2, -1), "south": (2, 1), "west": (0, -1), "east": (0, 1), "down": (1, -1), "up": (1, 1)}[fname]
            across, down = {"north": ((0, -1), (1, -1)), "south": ((0, 1), (1, -1)), "west": ((2, 1), (1, -1)), "east": ((2, -1), (1, -1)),
                            "up": ((0, 1), (2, 1)), "down": ((0, 1), (2, -1))}[fname]
            u0, v0, u1, v1 = f["uv"]

            def place(way, low, high, at):
                k, sign = way
                t = (at - low) / (high - low) * (b[k] - a[k])
                return a[k] + t if sign > 0 else b[k] - t
            for y in range(16):
                x = 0
                while x < 16:
                    end = x
                    while (end, y) in lit: end += 1
                    if end == x:
                        x += 1
                        continue
                    left, right, top, bottom = max(x, u0), min(end, u1), max(y, v0), min(y + 1, v1)
                    x = end
                    if right - left < 0.05 or bottom - top < 0.05: continue
                    lo, hi = [0, 0, 0], [0, 0, 0]
                    for way, low, high, one, two in ((across, u0, u1, left, right), (down, v0, v1, top, bottom)):
                        lo[way[0]], hi[way[0]] = sorted(round(place(way, low, high, at), 3) for at in (one, two))
                    lo[axis] = hi[axis] = round((b if ahead > 0 else a)[axis] + 0.01 * ahead, 3)
                    middle = [(p + q) / 2 for p, q in zip(lo, hi)]
                    if any(o is not e and all(o["from"][k] <= middle[k] <= o["to"][k] for k in range(3)) for o in elements): continue
                    out.append({"name": "light", "from": lo, "to": hi, "faces": {fname: {"uv": clamp_uv((left, top, right, bottom)), "texture": f["texture"]}},
                                "light_emission": 15, "shade": False})
    return out

def audit_model(name, data, require_solid_bottom=True, max_y=16):
    els = data.get("elements")
    if els is None:
        return
    req_faces = {"north", "south", "east", "west", "up", "down"}
    has_full_bottom = False
    for el in els:
        a, b = el["from"], el["to"]
        assert 0 <= a[0] < b[0] <= 16 and 0 <= a[1] < b[1] <= max_y and 0 <= a[2] < b[2] <= 16, f"{name}/{el.get('name')}: invalid bounds {a}..{b}"
        faces = el["faces"]
        assert set(faces.keys()) == req_faces, f"{name}/{el.get('name')}: missing faces {req_faces - set(faces.keys())}"
        dx, dy, dz = b[0] - a[0], b[1] - a[1], b[2] - a[2]
        dims = {"north": (dx, dy), "south": (dx, dy), "east": (dz, dy), "west": (dz, dy), "up": (dx, dz), "down": (dx, dz)}
        for fn, f in faces.items():
            u0, v0, u1, v1 = f["uv"]
            assert 0 <= u0 <= 16 and 0 <= u1 <= 16 and 0 <= v0 <= 16 and 0 <= v1 <= 16, f"{name}/{el.get('name')}/{fn}: bad UV {f['uv']}"
            w, h = dims[fn]
            du, dv = abs(u1 - u0), abs(v1 - v0)
            if w > 0.05 and h > 0.05 and du > 0.05 and dv > 0.05:
                aspect = max((du / w) / (dv / h), (dv / h) / (du / w))
                assert aspect <= 1.55, f"{name}/{el.get('name')}/{fn}: stretched UV ({aspect:.2f}x) geom=({w:.2f},{h:.2f}) uv=({du:.2f},{dv:.2f})"
            if "cullface" in f:
                assert f["cullface"] == fn and on_boundary(fn, a, b, max_y=max_y), f"{name}/{el.get('name')}/{fn}: invalid cullface"
        if a == [0, 0, 0] and b[0] == 16 and b[2] == 16 and b[1] >= 1:
            has_full_bottom = True
    if require_solid_bottom:
        assert has_full_bottom, f"{name}: missing full 16x16 solid base_slab at y=0!"

def write_model(name, textures, elements=None, parent="minecraft:block/block", require_solid_bottom=True, max_y=16, lit=False):
    data = {"parent": parent, "textures": textures}
    if elements is not None:
        data["elements"] = elements
    audit_model(name, data, require_solid_bottom=require_solid_bottom, max_y=max_y)
    if lit:
        elements.extend(lights(elements, textures))
    if elements is not None:
        # 1.21.1 knows no light_emission. The loader has a field of its own for it.
        for e in elements:
            light = e.pop("light_emission", None)
            if light is not None: e["neoforge_data"] = {"block_light": light, "sky_light": light}
    (MODELS_DIR / f"{name}.json").write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")

def build_all():
    count = 0

    # 0. Fuel Generator (off & on)
    write_model("generator", {
        "particle": "siliconics:block/generator_front",
        "front": "siliconics:block/generator_front",
        "side": "siliconics:block/generator_side",
        "top": "siliconics:block/generator_top",
        "bottom": "siliconics:block/generator_bottom",
    }, elements=build_generator_elements())
    write_model("generator_on", {
        "particle": "siliconics:block/generator_front_on",
        "front": "siliconics:block/generator_front_on",
        "side": "siliconics:block/generator_side_on",
        "top": "siliconics:block/generator_top",
        "bottom": "siliconics:block/generator_bottom",
    }, elements=build_generator_elements(), lit=True)
    count += 2

    def machine_textures(front, side="siliconics:block/machine_side", top="siliconics:block/machine_top"):
        return {"particle": front, "front": front, "side": side, "top": top}

    # 2. Power Injector (solid watertight)
    els = watertight_chassis(bay_x=(3, 13), bay_y=(5, 13), bay_z=2.0)
    add_front_protrusion(els, "collar_top", 4, 11, 12, 12, z0=1.0, z1=2.0)
    add_front_protrusion(els, "collar_bot", 4, 6, 12, 7, z0=1.0, z1=2.0)
    add_front_protrusion(els, "collar_w", 4, 7, 5, 11, z0=1.0, z1=2.0)
    add_front_protrusion(els, "collar_e", 11, 7, 12, 11, z0=1.0, z1=2.0)
    write_model("power_injector", machine_textures("siliconics:block/power_injector"), elements=els)
    count += 1

    # 3. Networking & Tape Library (solid watertight)
    for name, ftex, side_tex, rows in (
        ("switch_8", "siliconics:block/switch_8", "siliconics:block/machine_side", (8,)),
        ("switch_24", "siliconics:block/switch_24", "siliconics:block/machine_side", (6, 10)),
        ("router", "siliconics:block/router_front", "siliconics:block/machine_side", (6, 10)),
        ("router_on", "siliconics:block/router_front_on", "siliconics:block/machine_side", (6, 10)),
        ("tape_library", "siliconics:block/tape_library", "siliconics:block/tape_library_side", (6, 10)),
    ):
        els = watertight_chassis(bay_x=(3, 13), bay_y=(5, 13), bay_z=2.0)
        for ry in rows:
            for cx in (4, 7, 10):
                add_front_protrusion(els, f"mod_{cx}_{ry}", cx, ry, cx + 2, ry + 2, z0=1.1, z1=2.0)
        write_model(name, machine_textures(ftex, side=side_tex), elements=els, lit=name.endswith("_on"))
        count += 1

    # Memory reader: nine ports that stand out in the bay, over a reading bar in its own slot
    for on in ("", "_on"):
        textures = machine_textures(f"siliconics:block/memory_reader_front{on}", side="siliconics:block/memory_reader_side", top="siliconics:block/memory_reader_top")
        write_model(f"memory_reader{on}", textures | {"parts": f"siliconics:block/memory_reader_parts{on}"}, elements=memory_reader_els(on == "_on"))
        count += 1

    # 4. Repeater (solid watertight)
    els = watertight_chassis(bay_x=(2, 14), bay_y=(5, 11), bay_z=1.8)
    add_front_protrusion(els, "relay_hub", 5, 4, 11, 12, z0=0.0, z1=1.8)
    write_model("repeater", machine_textures("siliconics:block/repeater"), elements=els)
    count += 1

    # 5. World Loader & Quantum Port (solid watertight)
    for name, ftex in (("world_loader", "siliconics:block/world_loader_front"), ("world_loader_on", "siliconics:block/world_loader_front_on")):
        els = watertight_chassis(bay_x=(3, 13), bay_y=(5, 13), bay_z=2.0)
        add_front_protrusion(els, "qpart_0", 7, 6, 9, 12, z0=0.9, z1=2.0)
        write_model(name, machine_textures(ftex), elements=els, lit=name.endswith("_on"))
        count += 1

    # Quantum sensor: a lens in a well in the lid, and its barrel over the ground it reads
    for name in ("quantum_sensor", "quantum_sensor_on"):
        lit = name.endswith("_on")
        els = [e for e in watertight_chassis(bay_x=(3, 13), bay_y=(5, 13), bay_z=2.0) if e["name"] != "core_body"]
        els.append(solid_box("core_body", (0.35, 1, 2.0), (15.65, 13.5, 15), {
            "north": "#front", "south": "#side", "east": "#side", "west": "#side", "up": "#top", "down": "#top",
        }, inner_tex="#top"))
        for tag, a, b in (("west", (0.35, 2.0), (4, 15)), ("east", (12, 2.0), (15.65, 15)), ("north", (4, 2.0), (12, 4)), ("south", (4, 12), (12, 15))):
            els.append(solid_box(f"lid_{tag}", (a[0], 13.5, a[1]), (b[0], 15.65, b[1]), {
                "south": "#side", "east": "#side", "west": "#side", "up": "#top", "down": "#top", "north": "#top",
            }, inner_tex="#top"))
        els.append(solid_box("lens", (5, 13.5, 5), (11, 14.6, 11), all_faces("#top"), inner_tex="#top", allow_cull=False,
                             uv_overrides={f: [5, 3, 11, 4] for f in ("north", "south", "east", "west")}, light_emission=15 if lit else None))
        add_front_protrusion(els, "barrel", 6, 12, 10, 13, z0=0.9, z1=2.0)
        tail = "_on" if lit else ""
        write_model(name, machine_textures(f"siliconics:block/quantum_sensor_front{tail}", top=f"siliconics:block/quantum_sensor_top{tail}"), elements=els)
        count += 1

    for name, ftex, ctex in (
        ("quantum_port", "siliconics:block/quantum_port", "siliconics:block/quantum_casing"),
        ("quantum_port_on", "siliconics:block/quantum_port_on", "siliconics:block/quantum_casing_on"),
    ):
        els = watertight_chassis(bay_x=(3, 13), bay_y=(3, 13), bay_z=1.8)
        add_front_protrusion(els, "port_ring", 5, 5, 11, 11, z0=0.7, z1=1.8)
        write_model(name, machine_textures(ftex, side=ctex, top=ctex), elements=els, lit=name.endswith("_on"))
        count += 1

    # 6. Ruins (solid watertight)
    write_model("cracked_screen", machine_textures("siliconics:block/cracked_screen"), elements=watertight_chassis(bay_x=(3, 13), bay_y=(5, 13), bay_z=2.0))
    write_model("ruined_casing", machine_textures("siliconics:block/ruined_casing", side="siliconics:block/ruined_casing", top="siliconics:block/ruined_casing"),
                elements=watertight_chassis(bay_x=(3, 13), bay_y=(3, 13), bay_z=1.5))
    els = watertight_chassis(bay_x=(2, 14), bay_y=(1, 14.8), bay_z=2.5)
    add_front_protrusion(els, "blade_top", 3, 12.8, 12, 14.8, z0=0.8, z1=2.5)
    add_front_protrusion(els, "blade_mid", 4, 7, 14, 9, z0=0.3, z1=2.5)
    add_front_protrusion(els, "blade_bot", 3, 1, 13, 3, z0=0.9, z1=2.5)
    write_model("ruined_rack", machine_textures("siliconics:block/ruined_rack", side="siliconics:block/rack_side", top="siliconics:block/machine_top"), elements=els)
    count += 3

    # 7. SIX AE2-INSCRIBER-STYLE HOLLOW FUNCTIONAL MACHINES (with noOcclusion() + live BER animations!)
    write_model("lithography", {**HOLLOW_TEX_COMMON, "particle": "siliconics:block/lithography_front", "wafer": "siliconics:block/hollow_wafer"},
                elements=hollow_lithography_els(False))
    write_model("lithography_on", {**HOLLOW_TEX_COMMON, "particle": "siliconics:block/lithography_front_on", "wafer": "siliconics:block/hollow_wafer"},
                elements=hollow_lithography_els(True))
    for on in ("", "_on"):
        write_model(f"fabricator{on}", {**HOLLOW_TEX_COMMON, "particle": "siliconics:block/fabricator_front", "fab_grid": f"siliconics:block/hollow_fab_grid{on}", "fab_edge": "siliconics:block/hollow_fab_edge"},
                    elements=hollow_fabricator_els(on == "_on"))
    write_model("recovery_bench", {**HOLLOW_TEX_COMMON, "particle": "siliconics:block/recovery_bench", "pcb": "siliconics:block/hollow_pcb"},
                elements=hollow_recovery_bench_els())
    write_model("matter_condenser", {**HOLLOW_TEX_COMMON, "particle": "siliconics:block/matter_condenser_front"},
                elements=hollow_matter_condenser_els())
    write_model("scanner", {**HOLLOW_TEX_COMMON, "particle": "siliconics:block/scanner_front"},
                elements=hollow_scanner_els())
    write_model("replicator", {**HOLLOW_TEX_COMMON, "particle": "siliconics:block/replicator_front"},
                elements=hollow_replicator_els())
    # 8. Upgraded 2-block-tall Cryostat (y=0..32) with dark netherite exoskeleton + industrial gold stages + live QPU animation!
    write_model("cryostat", {**HOLLOW_TEX_COMMON, "particle": "siliconics:block/hollow_plate_orange", "gold": "siliconics:block/cryo_gold"},
                elements=build_cryostat_els(), max_y=32)
    count += 8

    print(f"Generated & audited {count} 3D block models (21 solid watertight + 7 hollow + 2-block cryostat) in {MODELS_DIR}")

if __name__ == "__main__":
    build_all()
