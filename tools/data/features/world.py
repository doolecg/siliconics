"""Ruins, the salvage found in them and the advancements.

A pack can stop a kind of ruin from appearing by emptying its biome tag, for example with a file
data/siliconics/tags/worldgen/biome/has_structure/office.json holding {"replace": true, "values": []}.
The server config cannot do it, because structures are read with the world's data.

Loot and advancements name items of many features, so they are written last, when every item is known. A name the build
does not know is left out and printed, as the game would refuse the whole file."""
import lib
import models_extra as M
import ruins
from lib import MOD, block, raw, rid, tag, text

block("ruined_casing", "Ruined Casing", M.ruined_casing(), drops=None)
block("ruined_rack", "Ruined Rack", M.ruined_rack(), facing="horizontal", drops=None)
block("cracked_screen", "Cracked Screen", M.cracked_screen(), facing="horizontal", drops=None)
ruins.write()

# ---------------------------------------------------------------- where the ruins generate
FLAT = ["minecraft:plains", "minecraft:sunflower_plains", "minecraft:snowy_plains", "minecraft:meadow", "minecraft:desert",
        "#minecraft:is_forest", "#minecraft:is_savanna", "#minecraft:is_taiga"]
# spacing and separation are in chunks. A pillager outpost comes about once in 70 by 70 chunks of its biomes.
RUINS = {
    "office": dict(biomes=FLAT, spacing=64, separation=24, salt=1460281001),
    "server_room": dict(biomes=FLAT, spacing=64, separation=24, salt=1460281002),
    "radio_hut": dict(biomes=["#minecraft:is_hill", "minecraft:windswept_savanna"], spacing=48, separation=16, salt=1460281003),
    "buried_data_centre": dict(biomes=["#minecraft:is_overworld"], spacing=80, separation=32, salt=1460281004, buried=True),
}
for kind, v in RUINS.items():
    buried = v.get("buried", False)
    tag("worldgen/biome", f"has_structure/{kind}", *v["biomes"])
    structure = {"type": "minecraft:jigsaw", "biomes": f"#{MOD}:has_structure/{kind}", "spawn_overrides": {}, "start_pool": f"{MOD}:ruins/{kind}",
                 "size": 1, "max_distance_from_center": 80, "use_expansion_hack": False,
                 "step": "underground_structures" if buried else "surface_structures",
                 "terrain_adaptation": "bury" if buried else "beard_thin"}
    if buried:
        structure["start_height"] = {"type": "minecraft:uniform", "min_inclusive": {"absolute": -40}, "max_inclusive": {"absolute": -8}}
    else:
        structure["start_height"] = {"absolute": 0}
        structure["project_start_to_heightmap"] = "WORLD_SURFACE_WG"
    raw(f"data/{MOD}/worldgen/structure/{kind}.json", structure)
    raw(f"data/{MOD}/worldgen/structure_set/{kind}.json", {
        "placement": {"type": "minecraft:random_spread", "spacing": v["spacing"], "separation": v["separation"], "salt": v["salt"]},
        "structures": [{"structure": f"{MOD}:{kind}", "weight": 1}]})
    raw(f"data/{MOD}/worldgen/template_pool/ruins/{kind}.json", {"fallback": "minecraft:empty", "elements": [
        {"weight": 1, "element": {"element_type": "minecraft:single_pool_element", "location": f"{MOD}:ruins/{kind}_{i}", "processors": {"processors": []}, "projection": "rigid"}}
        for i in range(1, len(ruins.ALL[kind]) + 1)]})

# ---------------------------------------------------------------- loot
SILK = "minecraft:tool/can_silk_touch"
BROKEN = ("broken_cpu", "broken_ram", "broken_board", "broken_psu", "broken_drive")


def entry(name, weight=1, low=1, high=1, condition=None):
    out = {"type": "minecraft:item", "name": rid(name)}
    if weight != 1: out["weight"] = weight
    if (low, high) != (1, 1): out["modifier"] = {"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": low, "max": high}}
    if condition: out["condition"] = condition
    return out


def pool(entries, low=1, high=1, chance=None, condition=None):
    out = {"rolls": low if low == high else {"type": "minecraft:uniform", "min": low, "max": high}, "entries": entries}
    if chance is not None: out["condition"] = {"type": "minecraft:random_chance", "chance": chance}
    if condition: out["condition"] = condition
    return out


def ruin_block(name, *scrap):
    """Silk touch lifts the block whole. Anything else breaks it into scrap."""
    broken_up = {"type": "minecraft:inverted", "term": SILK}
    pools = [pool([entry(name, condition=SILK)])]
    for entries, low, high, chance in scrap:
        condition = broken_up if chance is None else {"type": "minecraft:all_of", "terms": [broken_up, {"type": "minecraft:random_chance", "chance": chance}]}
        pools.append(pool(entries, low, high, condition=condition))
    return f"blocks/{name}", {"type": "minecraft:block", "pools": pools}


def chest(kind, salvage, rolls, materials, working, chance, starter=()):
    return f"chests/{kind}", {"type": "minecraft:chest", "pools": [
        pool([entry(n, w) for n, w in zip(BROKEN, salvage)], *rolls),
        pool([entry(n, w, low, high) for n, w, low, high in materials], 2, 5),
        pool([entry(n, w) for n, w in working], chance=chance),
        *(pool([entry(part)]) for part in starter)]}


IRON, WIRE = ("minecraft:iron_nugget", 1, 1, 4), ("copper_wire", 1, 1, 3)
DESKTOP = [("motherboard", 2), ("cpu_dual", 2), ("ram_4", 3), ("hdd", 3), ("psu", 2), ("cooler", 2), ("nic", 2)]
OFFICE_STARTER = ("motherboard", "cpu_dual", "ram_4", "hdd", "psu", "cooler")
# Salvage weights are in the order of BROKEN: CPU, RAM, board, PSU, drive.
TABLES = [
    ruin_block("ruined_casing", ([entry(IRON[0], low=1, high=3)], 1, 1, None), ([entry("copper_wire", low=1, high=2)], 1, 1, 0.5),
               ([entry("broken_psu"), entry("broken_board")], 1, 1, 0.08)),
    ruin_block("ruined_rack", ([entry(IRON[0], low=2, high=4)], 1, 1, None), ([entry("copper_wire", low=1, high=3)], 1, 1, 0.7),
               ([entry(n) for n in BROKEN], 1, 1, 0.15)),
    ruin_block("cracked_screen", ([entry(IRON[0], low=1, high=2)], 1, 1, None), ([entry("copper_wire", low=1, high=2)], 1, 1, 0.5),
               ([entry("broken_board")], 1, 1, 0.08)),
    chest("office", (6, 12, 10, 6, 10), (2, 3), [
        ("minecraft:paper", 10, 2, 8), ("minecraft:iron_ingot", 8, 1, 3), ("minecraft:copper_ingot", 8, 1, 4), ("minecraft:redstone", 6, 1, 4),
        ("minecraft:book", 4, 1, 2), ("minecraft:bread", 4, 1, 2), ("copper_wire", 6, 2, 8), ("blank_card", 3, 1, 2), ("rj45_plug", 5, 1, 4),
        ("cat5e_cable", 4, 2, 8)], DESKTOP, 0.15, starter=OFFICE_STARTER),
    chest("server_room", (12, 8, 6, 10, 12), (2, 4), [
        ("minecraft:iron_ingot", 8, 2, 4), ("minecraft:copper_ingot", 8, 2, 5), ("minecraft:redstone", 8, 2, 6), ("minecraft:quartz", 6, 2, 6),
        ("minecraft:gold_nugget", 5, 2, 6), ("copper_wire", 8, 3, 10), ("cat5e_cable", 8, 4, 12), ("insulation", 4, 2, 6), ("silicon", 4, 1, 3),
        ("switch_8", 1, 1, 1)], DESKTOP, 0.2),
    chest("radio_hut", (5, 6, 12, 12, 5), (1, 3), [
        ("minecraft:iron_ingot", 8, 1, 3), ("minecraft:copper_ingot", 10, 2, 5), ("minecraft:redstone", 8, 2, 5), ("minecraft:glass_pane", 4, 2, 6),
        ("minecraft:lightning_rod", 2, 1, 1), ("minecraft:coal", 5, 2, 6), ("copper_wire", 8, 3, 8), ("power_cable", 4, 2, 8),
        ("generator", 1, 1, 1)], DESKTOP, 0.12),
    # The deepest and rarest ruin, and the only one with the odd workstation part.
    chest("buried_data_centre", (10, 10, 10, 10, 10), (3, 6), [
        ("minecraft:iron_ingot", 8, 2, 6), ("minecraft:gold_ingot", 5, 1, 4), ("minecraft:redstone", 8, 3, 8), ("minecraft:quartz", 6, 3, 8),
        ("minecraft:diamond", 2, 1, 2), ("raw_silicon", 6, 2, 6), ("silicon", 6, 1, 4), ("wafer", 3, 1, 2), ("chip_basic", 4, 1, 3),
        ("glass_fibre", 3, 2, 6)], [(n, w * 3) for n, w in DESKTOP] + [("ssd", 2), ("ram_16", 2), ("cpu_octo", 1)], 0.35),
    # Added to dungeon, mineshaft and stronghold chests by the loader.
    ("chests/broken_parts", {"type": "minecraft:chest", "pools": [pool([entry(n) for n in BROKEN], 1, 2, chance=0.5)]}),
]

# ---------------------------------------------------------------- advancements
ADVANCEMENTS = []


def advancement(name, parent, icon, spare, title, description, criteria, items=(), frame="task", **display):
    """items: the items the criteria cannot do without. spare: a vanilla icon until the real one exists."""
    ADVANCEMENTS.append(dict(name=name, parent=parent, icon=icon, spare=spare, criteria=criteria, items=list(items), frame=frame, display=display))
    text(f"advancements.{MOD}.{name}.title", title)
    text(f"advancements.{MOD}.{name}.description", description)


def has(*items): return {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": [rid(i) for i in items]}]}}
def placed(name): return {"trigger": "minecraft:placed_block", "conditions": {"location": {"type": "minecraft:match_block", "blocks": rid(name)}}}
def event(name): return {"trigger": f"{MOD}:event", "conditions": {"id": name}}


advancement("root", None, "chip_basic", "minecraft:quartz", "Siliconics", "Turn sand and metal into computers that work for you.",
            {"joined": {"trigger": "minecraft:tick"}}, background="minecraft:gui/advancements/backgrounds/stone", show_toast=False, announce_to_chat=False)
advancement("first_chip", "root", "chip_basic", "minecraft:quartz", "First Chip", "Make a basic chip in a lithography machine.",
            {"chip": has("chip_basic")}, ["chip_basic"])
advancement("first_computer", "first_chip", "tower_case", "minecraft:iron_block", "First Computer", "Set down a tower case and fit it with parts.",
            {"tower": placed("tower_case")}, ["tower_case"])
advancement("first_cable", "first_computer", "cat5e_cable", "minecraft:string", "First Cable", "Make a cable to join your machines.",
            {"cable": has("cat5e_cable", "cat6a_cable", "fibre_cable", "power_cable")}, ["cat5e_cable"])
advancement("first_terminal", "first_cable", "terminal", "minecraft:glass_pane", "First Terminal", "Make a terminal and see everything you have stored.",
            {"terminal": has("terminal", "crafting_terminal", "pattern_terminal")}, ["terminal"])
advancement("advanced_chip", "first_terminal", "chip_advanced", "minecraft:gold_ingot", "Better Masks", "Make an advanced chip.",
            {"chip": has("chip_advanced")}, ["chip_advanced"])
advancement("raid_survived", "advanced_chip", "nas_4", "minecraft:chest", "Nothing Lost", "Keep every item when a drive in a RAID array fails.",
            {"survived": event("raid_survived")})
advancement("elite_chip", "advanced_chip", "chip_elite", "minecraft:netherite_scrap", "Datacentre Grade", "Make an elite chip.",
            {"chip": has("chip_elite")}, ["chip_elite"])
advancement("relay", "elite_chip", "radio_card_basic", "minecraft:lightning_rod", "Over the Hills", "Join two networks by radio with relay computers.",
            {"joined": event("relay")})
advancement("entangled_link", "elite_chip", "entangled_link", "minecraft:ender_pearl", "Here and There", "Bind an entangled link to something far away.",
            {"bound": event("entangled_link")})
advancement("clean_room", "elite_chip", "clean_controller", "minecraft:glass", "Clean Air", "Raise a clean room to 90%% cleanliness.",
            {"clean": event("clean_room")})
advancement("quantum_chip", "elite_chip", "chip_quantum", "minecraft:end_crystal", "Quantum Chip", "Make a chip for the quantum age.",
            {"chip": has("chip_quantum")}, ["chip_quantum"], "goal")
advancement("first_qpu", "quantum_chip", "qpu", "minecraft:nether_star", "First Qubits", "Make a processor for cheaper craft plans, faster jobs, 64 TB drives and worlds on disks.",
            {"qpu": has("qpu")}, ["qpu"], "challenge")
advancement("ruins_found", "root", "ruined_rack", "minecraft:cobweb", "Left Behind", "Find the ruins of people who worked here before.",
            {"found": {"trigger": "minecraft:location", "conditions": {"player": {"type": "minecraft:entity_properties", "entity": "this",
             "predicate": {"minecraft:location": {"structures": [f"{MOD}:{kind}" for kind in RUINS]}}}}}})


def late():
    """Writes the files that name items, leaving out the names no feature has made."""
    items = f"assets/{MOD}/models/item/"
    known = {p[len(items):-len(".json")] for p in lib.FILES if p.startswith(items)}
    missing = set()

    def there(name):
        space, path = rid(name).split(":")
        if space != MOD or path in known: return True
        missing.add(path)
        return False

    for path, table in TABLES:
        pools = []
        for p in table["pools"]:
            entries = [e for e in p["entries"] if there(e["name"])]
            if entries: pools.append({**p, "entries": entries})
        raw(f"data/{MOD}/loot_table/{path}.json", {**table, "pools": pools})

    written, left_out = {}, {}
    for a in ADVANCEMENTS:
        # A missing advancement hands its children to the one above it. Parents are listed before their children.
        parent = a["parent"]
        while parent in left_out: parent = left_out[parent]
        if not all([there(i) for i in a["items"]]):
            left_out[a["name"]] = parent
            continue
        criteria = {}
        for key, c in a["criteria"].items():
            if c["trigger"] == "minecraft:inventory_changed":
                wanted = [i for i in c["conditions"]["items"][0]["items"] if there(i)]
                c = {**c, "conditions": {"items": [{"items": wanted}]}}
            criteria[key] = c
        display = {"icon": {"id": rid(a["icon"] if there(a["icon"]) else a["spare"])},
                   "title": {"translate": f"advancements.{MOD}.{a['name']}.title"},
                   "description": {"translate": f"advancements.{MOD}.{a['name']}.description"}, **a["display"]}
        if a["frame"] != "task": display["frame"] = a["frame"]
        written[a["name"]] = {**({"parent": f"{MOD}:{parent}"} if parent else {}), "display": display, "criteria": criteria}
    for name, value in written.items(): raw(f"data/{MOD}/advancement/{name}.json", value)
    if missing: print(f"world: left out until these items exist: {' '.join(sorted(missing))}")
    if left_out: print(f"world: advancements left out: {' '.join(left_out)}")


def write_all(write=lib.write):
    late()
    write()


lib.write = write_all
