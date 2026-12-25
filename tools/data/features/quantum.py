"""The clean room, the clean suit, the cryostat with its QPU, and the matter machines."""
import models as M
import models_extra as X
import relief
from lib import FILES, MOD, block, blockstate, boxes, flat, item, item_model, model, raw, recipe, ref, rid, shaped, tag, text

QUARTZ, IRON, PAPER, WOOL = "minecraft:quartz", "minecraft:iron_ingot", "minecraft:paper", "#minecraft:wool"
NETHERITE, SCRAP = "minecraft:netherite_ingot", "minecraft:netherite_scrap"
SHELL, CHORUS, END_ROD, END_CRYSTAL = "minecraft:shulker_shell", "minecraft:popped_chorus_fruit", "minecraft:end_rod", "minecraft:end_crystal"


ELITE, QUANTUM = "chip_elite", "chip_quantum"


def cube_item(name): item_model(name, {"type": "minecraft:model", "model": f"{MOD}:block/{name}"})


def tall_item(name, parts, particle=None):
    """A picture of a two-block model, shrunk to fit a slot."""
    display = {"gui": {"rotation": [30, 225, 0], "translation": [0, -3.2, 0], "scale": [.4, .4, .4]},
               "ground": {"translation": [0, 1, 0], "scale": [.2, .2, .2]}, "fixed": {"translation": [0, -3.6, 0], "scale": [.45, .45, .45]},
               "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 1, 0], "scale": [.25, .25, .25]},
               "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [.3, .3, .3]}}
    model(f"item/{name}", boxes(parts, particle, display=display))
    item_model(name, {"type": "minecraft:model", "model": f"{MOD}:item/{name}"})


# ---------------------------------------------------------------- clean room
for name, label, parts in (("clean_wall", "Clean Room Wall", X.clean_wall()), ("clean_glass", "Clean Room Glass", X.clean_glass()),
                           ("clean_filter", "Clean Room Filter", X.clean_filter())):
    block(name, label)
    texture = f"{MOD}:block/{name}"
    # Glass says so itself, or the game would draw its clear pixels as holes.
    blockstate(name, {"variants": {"": {"type": f"{MOD}:connected", "texture": {"sprite": texture, "force_translucent": True} if name == "clean_glass" else texture,
                                              "relief": relief.LOUVRES if name == "clean_filter" else [1 if name == "clean_glass" else .5] * 16}}})
    model(f"block/{name}", boxes(parts))
    cube_item(name)

block("clean_controller", "Clean Room Controller", X.clean_controller(), on=X.clean_controller(True), facing="horizontal")

block("clean_door", "Clean Room Door", drops=False)
for half, short in (("bottom", "lower"), ("top", "upper")):
    for hinge in ("left", "right"):
        for swung in ("", "_open"):
            model(f"block/clean_door_{half}_{hinge}{swung}", {"parent": f"minecraft:block/door_{half}_{hinge}{swung}",
                  "textures": {"bottom": f"{MOD}:block/clean_door_bottom", "top": f"{MOD}:block/clean_door_top"}})
variants = {}
for facing, turn in (("east", 0), ("south", 90), ("west", 180), ("north", 270)):
    for half, short in (("lower", "bottom"), ("upper", "top")):
        for hinge, swing in (("left", 90), ("right", 270)):
            for opened in (False, True):
                variants[f"facing={facing},half={half},hinge={hinge},open={'true' if opened else 'false'}"] = ref(
                    f"block/clean_door_{short}_{hinge}{'_open' if opened else ''}", y=(turn + (swing if opened else 0)) % 360)
blockstate("clean_door", {"variants": variants})
tall_item("clean_door", [M.Box((0, y, 6.5), (16, y + 16, 9.5), {"*": (t, (0, 0, 3, 16), 0), "north": (t, (0, 0, 16, 16), 0), "south": (t, (0, 0, 16, 16), 0), "up": (t, (0, 0, 16, 3), 0), "down": (t, (0, 13, 16, 16), 0)}) for y, t in ((0, "clean_door_bottom"), (16, "clean_door_top"))])

for name in ("clean_door", "cryostat"):
    raw(f"data/{MOD}/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "condition": {"type": "minecraft:survives_explosion"}, "entries": [
        {"type": "minecraft:item", "name": rid(name), "condition": {"type": "minecraft:match_block", "blocks": rid(name), "state": {"half": "lower"}}}]}]})

# ---------------------------------------------------------------- clean suit
for piece, label in (("helmet", "Clean Suit Hood"), ("chestplate", "Clean Suit Jacket"), ("leggings", "Clean Suit Trousers"), ("boots", "Clean Suit Boots")):
    item(f"clean_suit_{piece}", label)
for slot, piece in (("head_armor", "helmet"), ("chest_armor", "chestplate"), ("leg_armor", "leggings"), ("foot_armor", "boots")):
    tag("item", f"minecraft:{slot}", f"clean_suit_{piece}")
raw(f"assets/{MOD}/equipment/clean_suit.json", {"layers": {layer: [{"texture": rid("clean_suit")}] for layer in ("humanoid", "humanoid_leggings")}})

# ---------------------------------------------------------------- cryostat and QPU
block("cryostat", "Cryostat", drops=False)
cryostat = boxes(M.cryostat())
for element in cryostat["elements"]:
    # The upper half stands in another block, so a neighbour of the lower block must not hide it.
    if element["to"][1] > 16:
        for face in element["faces"].values(): face.pop("cullface", None)
model("block/cryostat", cryostat)
model("block/cryostat_upper", {"textures": {"particle": cryostat["textures"]["particle"]}})
turns = {"north": 0, "east": 90, "south": 180, "west": 270}
blockstate("cryostat", {"variants": {f"facing={side},half={half}": ref(f"block/cryostat{'_upper' if half == 'upper' else ''}", y=turn)
                                     for side, turn in turns.items() for half in ("lower", "upper")}})
tall_item("cryostat", M.cryostat())

item("qpu", "Quantum Processor")
item("cryostat_core", "Cryostat Core")
raw(f"data/{MOD}/{MOD}/part/qpu.json", {"type": "qpu", "tier": 4, "stats": {"qubits": 128.0}})

# ---------------------------------------------------------------- matter
item("matter_pellet", "Matter Pellet")
item("scan_chip", "Scan Chip")
block("matter_condenser", "Matter Condenser", X.matter_condenser(), facing="horizontal")
block("scanner", "Scanner", X.scanner(), facing="horizontal")
block("replicator", "Replicator", X.replicator(), facing="horizontal")
raw(f"data/{MOD}/{MOD}/matter_cost/nether_star.json", {"item": "minecraft:nether_star", "pellets": 128, "fe": 32_000_000})
raw(f"data/{MOD}/{MOD}/matter_cost/elytra.json", {"item": "minecraft:elytra", "pellets": 96, "fe": 24_000_000})

# ---------------------------------------------------------------- tags
tag("block", "clean_wall", "clean_wall")
tag("block", "dirty", "#minecraft:dirt", *(f"minecraft:{n}" for n in (
    "furnace", "blast_furnace", "smoker", "campfire", "soul_campfire", "fire", "soul_fire", "brewing_stand", "composter",
    "sand", "red_sand", "gravel", "soul_sand", "soul_soil")), "generator")
tag("item", "not_makeable", "matter_pellet", "scan_chip", "unknown_item", *(f"minecraft:{n}" for n in (
    "dragon_egg", "spawner", "trial_spawner", "vault", "bedrock", "end_portal_frame", "reinforced_deepslate", "budding_amethyst",
    "command_block", "chain_command_block", "repeating_command_block", "command_block_minecart", "structure_block", "jigsaw",
    "barrier", "light", "debug_stick", "knowledge_book")))
tag("item", "repairs_clean_suit", WOOL)
tag("item", "repairs_qpu", ELITE)

# ---------------------------------------------------------------- recipes: the clean room at datacentre tier
shaped("clean_wall", ["iqi", "qsq", "iqi"], {"i": IRON, "q": QUARTZ, "s": SCRAP}, 16)
shaped("clean_glass", ["ggg", "gsg", "ggg"], {"g": "minecraft:glass", "s": SCRAP}, 8)
shaped("clean_filter", ["ipi", "pep", "ipi"], {"i": IRON, "p": PAPER, "e": ELITE}, 4)
shaped("clean_door", ["ww", "wg", "ww"], {"w": "clean_wall", "g": "clean_glass"})
shaped("clean_controller", ["wnw", "ere", "www"], {"w": "clean_wall", "n": NETHERITE, "e": ELITE, "r": "minecraft:redstone"})
shaped("clean_suit_helmet", ["wsw", "wgw"], {"w": WOOL, "s": SCRAP, "g": "minecraft:glass_pane"})
shaped("clean_suit_chestplate", ["w w", "wsw", "www"], {"w": WOOL, "s": SCRAP})
shaped("clean_suit_leggings", ["wsw", "w w", "w w"], {"w": WOOL, "s": SCRAP})
shaped("clean_suit_boots", ["w w", "s s"], {"w": WOOL, "s": SCRAP})

# ---------------------------------------------------------------- recipes: quantum tier
shaped("cryostat", ["ses", "nkn", "sqs"], {"s": SHELL, "e": END_ROD, "n": NETHERITE, "k": "cryostat_core", "q": QUANTUM})
shaped("matter_condenser", ["ncn", "epe", "nqn"], {"n": NETHERITE, "c": QUANTUM, "e": CHORUS, "p": "minecraft:piston", "q": QUARTZ})
shaped("scanner", ["ngn", "rqr", "nsn"], {"n": NETHERITE, "g": "clean_glass", "r": END_ROD, "q": QUANTUM, "s": SHELL})
shaped("replicator", ["nen", "qsq", "nen"], {"n": NETHERITE, "e": END_CRYSTAL, "q": QUANTUM, "s": "minecraft:nether_star"})
shaped("scan_chip", ["e", "p"], {"e": ELITE, "p": CHORUS}, 2)


def lithography(out, source, second, energy):
    # The machine draws 40 FE a tick at most, so the time follows from the energy.
    recipe(f"lithography/{out}", {"type": f"{MOD}:lithography", "input": {"item": source}, "second": {"item": second},
                                  "mask": rid("mask_quantum"), "energy": energy, "ticks": energy // 40, "clean": True, "result": {"id": rid(out)}})


lithography("qpu", rid("chip_quantum"), END_CRYSTAL, 256_000)
lithography("quantum_drive", rid("ssd_enterprise"), SHELL, 128_000)
lithography("quantum_drive_256", rid("quantum_drive"), SHELL, 256_000)
lithography("quantum_drive_1p", rid("quantum_drive_256"), END_CRYSTAL, 384_000)
lithography("quantum_drive_4p", rid("quantum_drive_1p"), "minecraft:echo_shard", 512_000)
lithography("quantum_drive_16p", rid("quantum_drive_4p"), "minecraft:nether_star", 768_000)
lithography("cryostat_core", rid("chip_elite"), CHORUS, 64_000)

# ---------------------------------------------------------------- words
for key, value in {
    "cleanroom.fault.no_controller": "The controller is not in the ceiling, at %s, %s, %s",
    "cleanroom.fault.missing_shell": "The wall has a gap at %s, %s, %s",
    "cleanroom.fault.missing_filter": "A ceiling filter is missing at %s, %s, %s",
    "cleanroom.fault.open_door": "A door is open at %s, %s, %s",
    "cleanroom.fault.extra_controller": "There is a second controller at %s, %s, %s",
    "cleanroom.fault.dirty_block": "A dirty block stands at %s, %s, %s",
    "cleanroom.fault.not_allowed": "Something does not belong at %s, %s, %s",
    "cleanroom.clean": "The room is clean enough to work",
    "cleanroom.cleaning": "The filters are cleaning the air",
    "cleanroom.checking": "The room is being checked",
    "cleanroom.no_power": "The filters need more power",
    "cleanroom.unsuited": "Players inside without a clean suit: %s",
    "cleanroom.level": "Cleanliness %s of 100",
    "cleanroom.needed": "Quantum work needs %s",
    "cleanroom.outline": "Show the Fault",
    "qpu.qubits": "%s of %s qubits",
    "qpu.damaged": "Damaged by losing its cooling",
    "scan_chip.blank": "Nothing is written on it",
    "scan_chip.holds": "Holds %s",
    "cryostat.kelvin": "%s K",
    "cryostat.no_shell": "Works only as the core of a quantum computer",
    "cryostat.cold": "Cold and working",
    "cryostat.cooling": "Cooling down",
    "cryostat.warming": "Losing its cooling",
    "cryostat.empty": "Put in a QPU or a drive",
    "cryostat.slot_qpu": "QPU",
    "cryostat.slot_drives": "Drives",
    "cryostat.no_power": "Connect a power cable",
    "cryostat.not_clean": "It only cools inside a clean room",
    "matter.status.idle": "Nothing to do", "matter.wants.items": "Put in items", "matter.wants.item": "Put in an item", "matter.wants.blank": "Needs a blank chip",
    "matter.slot.junk": "Items to crush into pellets", "matter.slot.item": "The item to scan. The scan uses it up", "matter.slot.blank": "A blank scan chip",
    "matter.slot.chip": "A written scan chip. It says what to make", "matter.slot.pellets": "Matter pellets from a condenser",
    "matter.condensing": "Condensing",
    "matter.scanning": "Scanning",
    "matter.replicating": "Replicating",
    "matter.status.no_power": "No power cable",
    "matter.status.no_pellets": "Needs pellets",
    "matter.status.full": "Output is full",
    "matter.status.not_clean": "Needs clean room",
    "matter.status.no_chip": "Needs a scan chip",
    "matter.status.refused": "Cannot be copied",
    "matter.items": "%s of %s items",
    "matter.pellets": "%s of %s pellets",
    "matter.eject": "Eject",
}.items(): text(f"siliconics.{key}", value)
