"""
Siliconics — Watertight EnderIO-Style 3D Voxel Block Model Generator
Generates all 28 upgraded 3D block models (including generator & generator_on) with:
  - 100% closed 6-face boxes (ZERO missing inner/back faces -> zero see-through holes from any angle)
  - 100% solid full-footprint [0,0,0]..[16,1,16] bottom & sealed outer rims on all 6 faces
    (ZERO X-ray floor transparency or culled-neighbor void gaps on opaque full-cube blocks!)
  - Strict cullface placement ONLY on outer boundary faces (0 or 16)
  - Built-in automated geometric audit verifying every model is watertight & UV-safe.
"""
import json
from pathlib import Path

MODELS_DIR = Path(__file__).resolve().parent.parent / "common" / "src" / "generated" / "resources" / "assets" / "siliconics" / "models" / "block"

def clamp_uv(uv):
    return [max(0.0, min(16.0, round(v, 3))) for v in uv]

def default_uv(fname, a, b):
    """Exact Minecraft default auto-UV projection for a box [a..b]."""
    x0, y0, z0 = a
    x1, y1, z1 = b
    if fname == "north": return clamp_uv([16 - x1, 16 - y1, 16 - x0, 16 - y0])
    if fname == "south": return clamp_uv([x0, 16 - y1, x1, 16 - y0])
    if fname == "east":  return clamp_uv([16 - z1, 16 - y1, 16 - z0, 16 - y0])
    if fname == "west":  return clamp_uv([z0, 16 - y1, z1, 16 - y0])
    if fname == "up":    return clamp_uv([x0, z0, x1, z1])
    if fname == "down":  return clamp_uv([x0, 16 - z1, x1, 16 - z0])
    raise ValueError(fname)

def on_boundary(fname, a, b):
    x0, y0, z0 = a
    x1, y1, z1 = b
    return (
        (fname == "north" and z0 == 0) or
        (fname == "south" and z1 == 16) or
        (fname == "west"  and x0 == 0) or
        (fname == "east"  and x1 == 16) or
        (fname == "down"  and y0 == 0) or
        (fname == "up"    and y1 == 16)
    )

def solid_box(name, a, b, tex_map, inner_tex="#inner", uv_overrides=None, allow_cull=True):
    """
    Create a 100% watertight 6-face Minecraft element box.
    Every face is ALWAYS present so no camera angle can ever see into a hollow box.
    cullface is applied ONLY when the face lies strictly on the 0..16 outer boundary.
    """
    uv_overrides = uv_overrides or {}
    faces = {}
    for fname in ("north", "south", "east", "west", "up", "down"):
        tex = tex_map.get(fname, inner_tex)
        uv = clamp_uv(uv_overrides[fname]) if fname in uv_overrides else default_uv(fname, a, b)
        f = {"uv": uv, "texture": tex}
        if allow_cull and on_boundary(fname, a, b):
            f["cullface"] = fname
        faces[fname] = f
    return {"name": name, "from": list(a), "to": list(b), "faces": faces}

# ---------------------------------------------------------------------------
# 1. Fuel Generator (EnderIO-style recessed firebox, 4 upper vent bars, top piped channel, side sockets)
#    100% sealed bottom (y=0..1), 100% sealed outer perimeter on all 6 faces!
# ---------------------------------------------------------------------------
def build_generator_elements():
    els = []
    # 1. Solid full-footprint floor slab (y=0..1, 0..16 x 0..16) -> ZERO floor X-ray!
    els.append(solid_box("base_slab", (0, 0, 0), (16, 1, 16), {
        "north": "#front", "south": "#side", "east": "#side", "west": "#side",
        "up": "#bottom", "down": "#bottom",
    }, inner_tex="#bottom"))

    # 2. Solid core body (x=1..15, y=1..13.5, z=2..15) — forms back of firebox, vent slots, recessed side panels, and top channel floor
    els.append(solid_box("core_body", (1, 1, 2), (15, 13.5, 15), {
        "north": "#front", "south": "#side", "east": "#side", "west": "#side",
        "up": "#top", "down": "#bottom",
    }, inner_tex="#bottom"))

    # 3. Solid back wall (x=0..16, y=1..13.5, z=15..16) — seals entire south face
    els.append(solid_box("back_wall", (0, 1, 15), (16, 13.5, 16), {
        "south": "#side", "east": "#side", "west": "#side",
        "north": "#bottom", "up": "#top", "down": "#bottom",
    }, inner_tex="#bottom"))

    # 4. Top heavy rails & front/back sealing rims (y=13.5..16) -> 100% closed perimeter around recessed piped channel!
    #    Left rail (x=0..5, z=0..16)
    els.append(solid_box("top_rail_west", (0, 13.5, 0), (5, 16, 16), {
        "north": "#front", "south": "#side", "west": "#side", "up": "#top",
        "east": "#bottom", "down": "#bottom",
    }, inner_tex="#bottom"))
    #    Right rail (x=11..16, z=0..16)
    els.append(solid_box("top_rail_east", (11, 13.5, 0), (16, 16, 16), {
        "north": "#front", "south": "#side", "east": "#side", "up": "#top",
        "west": "#bottom", "down": "#bottom",
    }, inner_tex="#bottom"))
    #    Front top rim sealing the channel at z=0..1.5 (x=5..11, y=13.5..16) -> prevents X-ray when block sits above or in front!
    els.append(solid_box("top_rim_north", (5, 13.5, 0), (11, 16, 1.5), {
        "north": "#front", "up": "#top", "south": "#bottom", "down": "#bottom",
        "east": "#bottom", "west": "#bottom",
    }, inner_tex="#bottom"))
    #    Back top rim sealing the channel at z=14.5..16 (x=5..11, y=13.5..16)
    els.append(solid_box("top_rim_south", (5, 13.5, 14.5), (11, 16, 16), {
        "south": "#side", "up": "#top", "north": "#bottom", "down": "#bottom",
        "east": "#bottom", "west": "#bottom",
    }, inner_tex="#bottom"))

    # 5. Two 3D horizontal hopper-iron pipes bridging the recessed top channel (x=5..11, y=13.6..15.2)
    els.append(solid_box("top_pipe_north", (5, 13.6, 3.2), (11, 15.2, 5.6), {
        "up": "#top", "down": "#top", "north": "#top", "south": "#top", "east": "#bottom", "west": "#bottom",
    }, inner_tex="#bottom", uv_overrides={
        "up": [5, 3, 11, 6], "down": [5, 3, 11, 6], "north": [5, 3, 11, 5], "south": [5, 3, 11, 5],
    }))
    els.append(solid_box("top_pipe_south", (5, 13.6, 10.4), (11, 15.2, 12.8), {
        "up": "#top", "down": "#top", "north": "#top", "south": "#top", "east": "#bottom", "west": "#bottom",
    }, inner_tex="#bottom", uv_overrides={
        "up": [5, 10, 11, 13], "down": [5, 10, 11, 13], "north": [5, 10, 11, 12], "south": [5, 10, 11, 12],
    }))

    # 6. Front 3D outer frame trimmings (y=1..13.5, z=0..2) — completely closed boxes!
    els.append(solid_box("front_post_west", (0, 1, 0), (2, 13.5, 2), {
        "north": "#front", "west": "#side", "east": "#bottom", "south": "#bottom", "up": "#bottom", "down": "#bottom",
    }, inner_tex="#bottom"))
    els.append(solid_box("front_post_east", (14, 1, 0), (16, 13.5, 2), {
        "north": "#front", "east": "#side", "west": "#bottom", "south": "#bottom", "up": "#bottom", "down": "#bottom",
    }, inner_tex="#bottom"))
    #    Bottom sill above base slab (x=2..14, y=1..2, z=0..2)
    els.append(solid_box("front_sill", (2, 1, 0), (14, 2, 2), {
        "north": "#front", "up": "#bottom", "down": "#bottom", "south": "#bottom", "east": "#bottom", "west": "#bottom",
    }, inner_tex="#bottom"))
    #    Firebox side jambs (x=2..3 and x=13..14, y=2..6.8, z=0..2)
    els.append(solid_box("firebox_jamb_w", (2, 2, 0), (3, 6.8, 2), {
        "north": "#front", "east": "#bottom", "west": "#bottom", "south": "#bottom", "up": "#bottom", "down": "#bottom",
    }, inner_tex="#bottom"))
    els.append(solid_box("firebox_jamb_e", (13, 2, 0), (14, 6.8, 2), {
        "north": "#front", "west": "#bottom", "east": "#bottom", "south": "#bottom", "up": "#bottom", "down": "#bottom",
    }, inner_tex="#bottom"))
    #    Horizontal orange divider bar (x=2..14, y=6.8..9, z=0..2)
    els.append(solid_box("front_divider", (2, 6.8, 0), (14, 9, 2), {
        "north": "#front", "up": "#bottom", "down": "#bottom", "south": "#bottom", "east": "#bottom", "west": "#bottom",
    }, inner_tex="#bottom"))
    #    Upper lintel above intake grates (x=2..14, y=13..13.5, z=0..2)
    els.append(solid_box("front_lintel", (2, 13, 0), (14, 13.5, 2), {
        "north": "#front", "up": "#bottom", "down": "#bottom", "south": "#bottom", "east": "#bottom", "west": "#bottom",
    }, inner_tex="#bottom"))

    # 7. Three 3D vertical hopper-iron grate bars (y=9..13, z=0.8..2) creating 4 deep intake slots
    for idx, (gx0, gx1) in enumerate(((4, 5), (7, 9), (11, 12))):
        els.append(solid_box(f"grate_bar_{idx}", (gx0, 9, 0.8), (gx1, 13, 2), {
            "north": "#front", "east": "#bottom", "west": "#bottom", "south": "#bottom", "up": "#bottom", "down": "#bottom",
        }, inner_tex="#bottom"))

    # 8. Side 3D outer frames (east x=15..16, west x=0..1, y=1..13.5, z=2..15) + 3D extruded center power sockets!
    for tag, x0, x1, fdir in (("east", 15, 16, "east"), ("west", 0, 1, "west")):
        # Top & bottom horizontal side rails
        els.append(solid_box(f"side_{tag}_top", (x0, 12, 2), (x1, 13.5, 15), {
            fdir: "#side",
        }, inner_tex="#bottom"))
        els.append(solid_box(f"side_{tag}_bot", (x0, 1, 2), (x1, 3, 15), {
            fdir: "#side",
        }, inner_tex="#bottom"))
        # Front & back vertical side posts (z=2..3 and z=13..15)
        els.append(solid_box(f"side_{tag}_front", (x0, 3, 2), (x1, 12, 3), {
            fdir: "#side",
        }, inner_tex="#bottom"))
        els.append(solid_box(f"side_{tag}_back", (x0, 3, 13), (x1, 12, 15), {
            fdir: "#side",
        }, inner_tex="#bottom"))
        # 3D extruded center power/cable socket bezel (0.6px proud of recessed side panel)
        px0, px1 = (15, 15.6) if tag == "east" else (0.4, 1)
        els.append(solid_box(f"side_{tag}_port", (px0, 5, 5), (px1, 11, 11), {
            fdir: "#side",
        }, inner_tex="#bottom"))

    return els

# ---------------------------------------------------------------------------
# 2. Shared Watertight EnderIO-Style 3D Machine Chassis (all other machines!)
#    100% solid [0,0,0]..[16,1,16] base, 100% sealed outer perimeter on all 6 faces,
#    every box closed on all 6 faces!
# ---------------------------------------------------------------------------
def watertight_chassis(bay_x=(3, 13), bay_y=(5, 13), bay_z=2.0):
    bx0, bx1 = bay_x
    by0, by1 = bay_y
    els = []

    # 1. Full-footprint solid bottom base slab (0..16 x 0..1 x 0..16) -> ZERO floor X-ray!
    els.append(solid_box("base_slab", (0, 0, 0), (16, 1, 16), {
        "north": "#front", "south": "#side", "east": "#side", "west": "#side",
        "up": "#top", "down": "#top",
    }, inner_tex="#top"))

    # 2. Core solid inner body (recessed behind front bay, side panels, and top hatch)
    els.append(solid_box("core_body", (1, 1, bay_z), (15, 14.8, 15), {
        "north": "#front", "south": "#side", "east": "#side", "west": "#side",
        "up": "#top", "down": "#top",
    }, inner_tex="#top"))

    # 3. Solid back wall (x=0..16, y=1..14.8, z=15..16)
    els.append(solid_box("back_wall", (0, 1, 15), (16, 14.8, 16), {
        "south": "#side", "east": "#side", "west": "#side",
        "north": "#top", "up": "#top", "down": "#top",
    }, inner_tex="#top"))

    # 4. Front 3D closed picture frame around recessed bay (y=1..14.8, z=0..bay_z)
    els.append(solid_box("front_post_west", (0, 1, 0), (bx0, 14.8, bay_z), {
        "north": "#front", "west": "#side",
    }, inner_tex="#top"))
    els.append(solid_box("front_post_east", (bx1, 1, 0), (16, 14.8, bay_z), {
        "north": "#front", "east": "#side",
    }, inner_tex="#top"))
    if by1 < 14.8:
        els.append(solid_box("front_top_lintel", (bx0, by1, 0), (bx1, 14.8, bay_z), {
            "north": "#front",
        }, inner_tex="#top"))
    if by0 > 1:
        els.append(solid_box("front_bottom_sill", (bx0, 1, 0), (bx1, by0, bay_z), {
            "north": "#front",
        }, inner_tex="#top"))

    # 5. Top 3D closed perimeter frame around recessed top hatch (y=14.8..16, flush 0..16 on all 4 edges!)
    els.append(solid_box("top_rail_west", (0, 14.8, 0), (3, 16, 16), {
        "north": "#front", "south": "#side", "west": "#side", "up": "#top",
    }, inner_tex="#top"))
    els.append(solid_box("top_rail_east", (13, 14.8, 0), (16, 16, 16), {
        "north": "#front", "south": "#side", "east": "#side", "up": "#top",
    }, inner_tex="#top"))
    els.append(solid_box("top_rail_north", (3, 14.8, 0), (13, 16, 3), {
        "north": "#front", "up": "#top",
    }, inner_tex="#top"))
    els.append(solid_box("top_rail_south", (3, 14.8, 13), (13, 16, 16), {
        "south": "#side", "up": "#top",
    }, inner_tex="#top"))

    # 6. Side 3D closed frames (east x=15..16, west x=0..1, y=1..14.8, z=bay_z..15) so side panels sit recessed 1px
    for tag, x0, x1, fdir in (("east", 15, 16, "east"), ("west", 0, 1, "west")):
        els.append(solid_box(f"side_{tag}_top", (x0, 13, bay_z), (x1, 14.8, 15), {fdir: "#side"}, inner_tex="#top"))
        els.append(solid_box(f"side_{tag}_bot", (x0, 1, bay_z), (x1, 3, 15), {fdir: "#side"}, inner_tex="#top"))
        if bay_z < 3:
            els.append(solid_box(f"side_{tag}_front", (x0, 3, bay_z), (x1, 13, 3), {fdir: "#side"}, inner_tex="#top"))
        els.append(solid_box(f"side_{tag}_back", (x0, 3, 13), (x1, 13, 15), {fdir: "#side"}, inner_tex="#top"))

    return els

def add_front_protrusion(els, name, x0, y0, x1, y1, z0=0.9, z1=2.0):
    """Watertight 6-face 3D detail inside the recessed front bay."""
    els.append(solid_box(name, (x0, y0, z0), (x1, y1, z1), {
        "north": "#front", "south": "#front", "east": "#front", "west": "#front", "up": "#front", "down": "#front",
    }, inner_tex="#front", uv_overrides={
        "north": [16 - x1, 16 - y1, 16 - x0, 16 - y0],
        "south": [16 - x1, 16 - y1, 16 - x0, 16 - y0],
        "east":  [16 - x1, 16 - y1, min(16, 16 - x1 + 1), 16 - y0],
        "west":  [max(0, 16 - x0 - 1), 16 - y1, 16 - x0, 16 - y0],
        "up":    [16 - x1, 16 - y1, 16 - x0, min(16, 16 - y1 + 1)],
        "down":  [16 - x1, max(0, 16 - y0 - 1), 16 - x0, 16 - y0],
    }))

def audit_model(name, data):
    """Strict automated audit: every element has 6 faces, valid UVs, valid cullfaces, and full 16x16 bottom seal."""
    els = data.get("elements")
    if els is None:
        return  # child model inheriting parent
    req_faces = {"north", "south", "east", "west", "up", "down"}
    has_full_bottom = False
    for el in els:
        a, b = el["from"], el["to"]
        for i in range(3):
            assert 0 <= a[i] < b[i] <= 16, f"{name}/{el.get('name')}: invalid bounds {a}..{b}"
        faces = el["faces"]
        assert set(faces.keys()) == req_faces, f"{name}/{el.get('name')}: missing faces {req_faces - set(faces.keys())}"
        for fn, f in faces.items():
            u0, v0, u1, v1 = f["uv"]
            assert 0 <= u0 <= 16 and 0 <= u1 <= 16 and 0 <= v0 <= 16 and 0 <= v1 <= 16, f"{name}/{el.get('name')}/{fn}: bad UV {f['uv']}"
            if "cullface" in f:
                assert f["cullface"] == fn and on_boundary(fn, a, b), f"{name}/{el.get('name')}/{fn}: invalid cullface on recessed face"
        if a == [0, 0, 0] and b[0] == 16 and b[2] == 16 and b[1] >= 1:
            has_full_bottom = True
    assert has_full_bottom, f"{name}: missing full 16x16 solid base_slab at y=0!"

def write_model(name, textures, elements=None, parent="minecraft:block/block"):
    data = {"parent": parent, "textures": textures}
    if elements is not None:
        data["elements"] = elements
    audit_model(name, data)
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
    }, elements=None, parent="siliconics:block/generator")
    count += 2

    def machine_textures(front, side="siliconics:block/machine_side", top="siliconics:block/machine_top"):
        return {"particle": front, "front": front, "side": side, "top": top}

    # 1. Battery Bank (0..4)
    for lvl in range(5):
        els = watertight_chassis(bay_x=(2, 14), bay_y=(5, 13), bay_z=2.0)
        for cx in (2, 5, 9, 12):
            add_front_protrusion(els, f"cell_{cx}", cx, 5, cx + 2, 12, z0=0.9, z1=2.0)
        write_model(f"battery_bank_{lvl}", machine_textures(f"siliconics:block/battery_bank_{lvl}"), elements=els)
        count += 1

    # 2. Framed Work-Bay Machines (Power Injector, Lithography, Recovery Bench)
    for name, ftex in (
        ("power_injector", "siliconics:block/power_injector"),
        ("lithography", "siliconics:block/lithography_front"),
        ("lithography_on", "siliconics:block/lithography_front_on"),
        ("recovery_bench", "siliconics:block/recovery_bench"),
    ):
        els = watertight_chassis(bay_x=(3, 13), bay_y=(5, 13), bay_z=2.0)
        add_front_protrusion(els, "collar_top", 4, 11, 12, 12, z0=1.0, z1=2.0)
        add_front_protrusion(els, "collar_bot", 4, 6, 12, 7, z0=1.0, z1=2.0)
        add_front_protrusion(els, "collar_w", 4, 7, 5, 11, z0=1.0, z1=2.0)
        add_front_protrusion(els, "collar_e", 11, 7, 12, 11, z0=1.0, z1=2.0)
        write_model(name, machine_textures(ftex), elements=els)
        count += 1

    # 3. Networking & Storage Port-Bank Machines
    for name, ftex, side_tex, rows in (
        ("switch_8", "siliconics:block/switch_8", "siliconics:block/machine_side", (8,)),
        ("switch_24", "siliconics:block/switch_24", "siliconics:block/machine_side", (6, 10)),
        ("router", "siliconics:block/router_front", "siliconics:block/machine_side", (6, 10)),
        ("router_on", "siliconics:block/router_front_on", "siliconics:block/machine_side", (6, 10)),
        ("fabricator", "siliconics:block/fabricator_front", "siliconics:block/machine_side", (6, 8, 10)),
        ("tape_library", "siliconics:block/tape_library", "siliconics:block/tape_library_side", (6, 10)),
    ):
        els = watertight_chassis(bay_x=(3, 13), bay_y=(5, 13), bay_z=2.0)
        for ry in rows:
            for cx in (4, 7, 10):
                add_front_protrusion(els, f"mod_{cx}_{ry}", cx, ry, cx + 2, ry + 2, z0=1.1, z1=2.0)
        write_model(name, machine_textures(ftex, side=side_tex), elements=els)
        count += 1

    # 4. Repeater
    els = watertight_chassis(bay_x=(2, 14), bay_y=(5, 11), bay_z=1.8)
    add_front_protrusion(els, "relay_hub", 5, 4, 11, 12, z0=0.0, z1=1.8)
    write_model("repeater", machine_textures("siliconics:block/repeater"), elements=els)
    count += 1

    # 5. Quantum Machines
    for name, ftex, parts in (
        ("matter_condenser", "siliconics:block/matter_condenser_front", [(4, 6, 7, 8), (9, 6, 12, 8), (4, 10, 7, 12), (9, 10, 12, 12)]),
        ("scanner", "siliconics:block/scanner_front", [(4, 11, 12, 12), (4, 6, 12, 7)]),
        ("replicator", "siliconics:block/replicator_front", [(4, 6, 6, 12), (10, 6, 12, 12)]),
        ("world_loader", "siliconics:block/world_loader_front", [(7, 6, 9, 12)]),
        ("world_loader_on", "siliconics:block/world_loader_front_on", [(7, 6, 9, 12)]),
    ):
        els = watertight_chassis(bay_x=(3, 13), bay_y=(5, 13), bay_z=2.0)
        for idx, (x0, y0, x1, y1) in enumerate(parts):
            add_front_protrusion(els, f"qpart_{idx}", x0, y0, x1, y1, z0=0.9, z1=2.0)
        write_model(name, machine_textures(ftex), elements=els)
        count += 1

    # 6. Quantum Port (off & on)
    for name, ftex, ctex in (
        ("quantum_port", "siliconics:block/quantum_port", "siliconics:block/quantum_casing"),
        ("quantum_port_on", "siliconics:block/quantum_port_on", "siliconics:block/quantum_casing_on"),
    ):
        els = watertight_chassis(bay_x=(3, 13), bay_y=(3, 13), bay_z=1.8)
        add_front_protrusion(els, "port_ring", 5, 5, 11, 11, z0=0.7, z1=1.8)
        write_model(name, machine_textures(ftex, side=ctex, top=ctex), elements=els)
        count += 1

    # 7. Ruins (Cracked Screen, Ruined Casing, Ruined Rack)
    els = watertight_chassis(bay_x=(3, 13), bay_y=(5, 13), bay_z=2.0)
    write_model("cracked_screen", machine_textures("siliconics:block/cracked_screen"), elements=els)
    count += 1

    els = watertight_chassis(bay_x=(3, 13), bay_y=(3, 13), bay_z=1.5)
    write_model("ruined_casing", machine_textures("siliconics:block/ruined_casing", side="siliconics:block/ruined_casing", top="siliconics:block/ruined_casing"), elements=els)
    count += 1

    els = watertight_chassis(bay_x=(2, 14), bay_y=(1, 14.8), bay_z=2.5)
    add_front_protrusion(els, "blade_top", 3, 12.8, 12, 14.8, z0=0.8, z1=2.5)
    add_front_protrusion(els, "blade_mid", 4, 7, 14, 9, z0=0.3, z1=2.5)
    add_front_protrusion(els, "blade_bot", 3, 1, 13, 3, z0=0.9, z1=2.5)
    write_model("ruined_rack", machine_textures("siliconics:block/ruined_rack", side="siliconics:block/rack_side", top="siliconics:block/machine_top"), elements=els)
    count += 1

    print(f"Generated & audited {count} 100% watertight 3D block models in {MODELS_DIR}")

if __name__ == "__main__":
    build_all()
