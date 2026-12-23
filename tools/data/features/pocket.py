"""The shell of the quantum computer, the world loader with its pad and disks, and the dimension stored worlds run in."""
import models as M
import models_extra as X
from build_all_blocks import TILES
from lib import MOD, block, blockstate, boxes, item, item_model, model, raw, rid, shaped, tag, text
from relief import lit_areas

SCRAP, NETHERITE, CHORUS, SHELL = "minecraft:netherite_scrap", "minecraft:netherite_ingot", "minecraft:popped_chorus_fruit", "minecraft:shulker_shell"
IRON, COPPER, GLASS, END_ROD = "minecraft:iron_ingot", "minecraft:copper_block", "minecraft:glass", "minecraft:end_rod"


def joined(name, depth, clear=False, suffix=""):
    sprite = f"{MOD}:block/{name}{suffix}"
    # Glass says so itself, or the game would draw its clear pixels as holes.
    glow = {tile.strip("_") or "base": lit_areas(name + suffix + tile) for tile, *_ in TILES}
    return {"type": f"{MOD}:connected", "texture": {"sprite": sprite, "force_translucent": True} if clear else sprite, "relief": [depth] * 16,
            **({"glow": glow} if any(glow.values()) else {})}


# ---------------------------------------------------------------- the quantum computer
for name, label, parts, depth, clear in (("quantum_casing", "Quantum Casing", X.quantum_casing(), .75, False), ("quantum_glass", "Quantum Glass", X.quantum_glass(), 1, True)):
    block(name, label)
    blockstate(name, {"variants": {f"formed={formed}": joined(name, depth, clear, on) for formed, on in (("false", ""), ("true", "_on"))}})
    model(f"block/{name}", boxes(parts))
    item_model(name, {"type": "minecraft:model", "model": f"{MOD}:block/{name}"})
block("quantum_port", "Quantum Port", X.quantum_port(), on=X.quantum_port(True), facing="horizontal")

# ---------------------------------------------------------------- pads and worlds
block("quantum_plate", "Quantum Plate")
blockstate("quantum_plate", {"variants": {"": joined("quantum_plate", .5)}})
model("block/quantum_plate", boxes(X.quantum_plate()))
item_model("quantum_plate", {"type": "minecraft:model", "model": f"{MOD}:block/quantum_plate"})
block("world_loader", "World Loader", X.world_loader(), on=X.world_loader(True), facing="horizontal")
# The port is a part of a cable block, so only its item needs a model. It is drawn in the middle and larger.
PORT = [M.b(1, 15, 0, 1.4, {"north": "world_socket", "*": "plate1"}), M.Box((1, 1, -.6), (15, 2, 0), "plate1"), M.Box((1, 14, -.6), (15, 15, 0), "plate1"),
        M.Box((1, 2, -.6), (2, 14, 0), "plate1"), M.Box((14, 2, -.6), (15, 14, 0), "plate1")]
model("item/world_socket", boxes(PORT, shift=(0, 0, 7), display={"gui": {"rotation": [30, 225, 0], "scale": [.85, .85, .85]}}))
item_model("world_socket", {"type": "minecraft:model", "model": f"{MOD}:item/world_socket"})
text(f"item.{MOD}.world_socket", "World Port")
text(f"item.{MOD}.world_socket.hint", "Use on a block in a world you are going to store. It brings things to that block or takes them away")
text(f"block.{MOD}.world_edge", "Edge of the World")
model("block/world_edge", boxes(X.world_edge()))
blockstate("world_edge", {"variants": {"": {"model": f"{MOD}:block/world_edge"}}})
item("world_disk", "World Disk")
item("ore_disk", "Ore Disk", hint="Use it on an ore to favour that ore. Sneak and use it in the air to clear it")
item("fluid_disk", "Fluid Disk")
# These three wear the picture of the ore disk until they have their own.
item("growth_disk", "Growth Disk", "ore_disk")
item("jump_disk", "Jump Disk", "ore_disk", hint="Use it on the World Loader of the pad to go to. Sneak and use it in the air to clear it")
item("mob_disk", "Mob Disk", "ore_disk")

tag("block", "not_storable", "minecraft:moving_piston", "minecraft:nether_portal", "minecraft:end_portal", "minecraft:end_gateway")
tag("fluid", "pad_fluids", "minecraft:water", "minecraft:lava")
tag("block", "grows_on_pad", "#minecraft:crops", "#minecraft:saplings", *(f"minecraft:{plant}" for plant in ("nether_wart", "sugar_cane", "cactus", "bamboo", "bamboo_sapling", "cocoa", "sweet_berry_bush", "kelp", "chorus_flower")))
tag("entity_type", "not_on_pad", "#c:bosses", "#c:capturing_not_supported", "minecraft:warden", "minecraft:villager", "minecraft:wandering_trader")

# ---------------------------------------------------------------- the dimension: nothing but the plots
never = {"can_set_spawn": "never", "can_sleep": "never"}
raw(f"data/{MOD}/dimension_type/pocket.json", {
    "ambient_light": 0.1, "coordinate_scale": 1.0, "has_ceiling": False, "has_ender_dragon_fight": False, "has_fixed_time": True, "has_skylight": False,
    "height": 256, "logical_height": 256, "min_y": 0, "infiniburn": "#minecraft:infiniburn_overworld", "skybox": "none",
    "monster_spawn_block_light_limit": 0, "monster_spawn_light_level": 0,
    "attributes": {"minecraft:gameplay/bed_rule": never, "minecraft:gameplay/straw_bed_rule": never, "minecraft:gameplay/respawn_anchor_works": False,
                   "minecraft:visual/ambient_light_color": "#141414", "minecraft:visual/fog_color": "#0b0a10", "minecraft:visual/sky_color": "#000000"}})
raw(f"data/{MOD}/dimension/pocket.json", {"type": rid("pocket"), "generator": {"type": "minecraft:flat", "settings": {
    "biome": "minecraft:the_void", "features": False, "lakes": False, "layers": [], "structure_overrides": []}}})
raw(f"data/{MOD}/damage_type/world_stopped.json", {"exhaustion": 0.0, "message_id": f"{MOD}.world_stopped", "scaling": "never"})
for past in ("armor", "shield", "resistance", "invulnerability", "enchantments", "effects", "cooldown"): tag("damage_type", f"minecraft:bypasses_{past}", "world_stopped")
text(f"death.attack.{MOD}.world_stopped", "%1$s was in a world when it stopped")
text(f"death.attack.{MOD}.world_stopped.player", "%1$s was in a world when it stopped")

# ---------------------------------------------------------------- ores. The last one takes in every ore other mods add.
for name, target, weight in (("coal", "#minecraft:coal_ores", 20), ("copper", "#minecraft:copper_ores", 20), ("iron", "#minecraft:iron_ores", 24), ("gold", "#minecraft:gold_ores", 8),
                             ("redstone", "#minecraft:redstone_ores", 10), ("lapis", "#minecraft:lapis_ores", 6), ("diamond", "#minecraft:diamond_ores", 3), ("emerald", "#minecraft:emerald_ores", 1),
                             ("quartz", "minecraft:nether_quartz_ore", 8), ("debris", "minecraft:ancient_debris", 1), ("others", "#c:ores", 30)):
    raw(f"data/{MOD}/{MOD}/pad_ore/{name}.json", {"block": target, "weight": weight})

# ---------------------------------------------------------------- recipes, all at quantum tier
shaped("quantum_casing", ["isi", "cec", "isi"], {"i": IRON, "s": SCRAP, "c": CHORUS, "e": "chip_elite"}, 8)
shaped("quantum_glass", ["ggg", "gcg", "ggg"], {"g": GLASS, "c": "quantum_casing"}, 8)
shaped("quantum_port", ["coc", "hqh", "coc"], {"c": "quantum_casing", "o": COPPER, "h": "heavy_cable", "q": "chip_elite"}, 2)
shaped("quantum_plate", ["cpc", "sqs", "ccc"], {"c": "quantum_casing", "p": CHORUS, "s": "minecraft:amethyst_shard", "q": "chip_elite"}, 4)
shaped("world_loader", ["pep", "cqc", "nhn"], {"p": "quantum_plate", "e": "minecraft:ender_eye", "c": "quantum_casing", "q": "chip_quantum", "n": NETHERITE, "h": "heavy_cable"})
shaped("world_socket", ["cdc", "dqd", "chc"], {"c": "quantum_casing", "d": "cat6a_cable", "q": "chip_elite", "h": "heavy_cable"}, 4)
shaped("world_disk", ["cec", "sqs", "cec"], {"c": CHORUS, "e": "minecraft:ender_eye", "s": SHELL, "q": "ssd_enterprise"})
shaped("ore_disk", ["igi", "dwd", "ili"], {"i": "minecraft:iron_block", "g": "minecraft:gold_block", "d": "minecraft:diamond", "w": "world_disk", "l": "minecraft:lapis_block"})
shaped("fluid_disk", ["bwb"], {"b": "minecraft:bucket", "w": "world_disk"})
shaped("growth_disk", ["bhb", "gwg", "bmb"], {"b": "minecraft:bone_block", "h": "minecraft:hay_block", "g": "minecraft:golden_carrot", "w": "world_disk", "m": "minecraft:moss_block"})
shaped("jump_disk", ["pep", "ewe", "plp"], {"p": "minecraft:ender_pearl", "e": "minecraft:ender_eye", "w": "world_disk", "l": "entangled_link"})
shaped("mob_disk", ["bsb", "ewe", "brb"], {"b": "minecraft:bone_block", "s": "minecraft:wither_skeleton_skull", "e": "minecraft:echo_shard", "w": "world_disk", "r": "minecraft:rotten_flesh"})

# ---------------------------------------------------------------- words
for key, value in {
    "frame.no_cryostat": "A quantum computer is built round a cryostat with a capacitor on top",
    "frame.missing_shell": "Casing, glass or a port is missing at %s, %s, %s",
    "frame.no_capacitor": "A capacitor has to stand on the cryostat, at %s, %s, %s",
    "frame.no_port": "The shell needs a quantum port, for instance at %s, %s, %s",
    "quantum.light": "Quantum computer", "quantum.capacitor": "Capacitor", "quantum.on": "On", "quantum.off": "Off",
    "quantum.broken": "The shell is open", "quantum.no_qpu": "Put in a QPU", "quantum.no_power": "Connect a heavy cable", "quantum.not_clean": "Needs a clean room", "quantum.running": "Running",
    "quantum.charging": "Charging to start: %s of %s FE", "quantum.qubits": "Qubits used: %s of %s",
    "quantum.used_by": "%s: %s qubits", "quantum.worlds": "Stored worlds", "quantum.never_lent": "One qubit always stays free",
    "quantum.remote": "Remote", "quantum.remote.tip": "Portable Terminals of this network work anywhere, for %s qubits each",
    "quantum.no_coolant": "Needs water as coolant", "quantum.low_coolant": "Is running out of cooling water", "quantum.coolant": "Coolant", "quantum.coolant_held": "%s of %s mB of water", "quantum.coolant_full": "The coolant tank has no room for that",
    "quantum.coolant_bucket": "Click with a water bucket, or pipe water into a port", "quantum.coolant_network": "Water stored on the network goes in by itself", "overlay.coolant": "Coolant: %s of %s mB",
    "world.empty": "Room for a world disk", "world.off": "Switched off", "world.running": "Running", "world.not_started": "The computer is not running",
    "world.no_qubits": "Too few free qubits", "world.no_ram": "Too little memory on the network", "world.no_power": "The capacitor is empty",
    "world.lost": "This world was taken out elsewhere", "world.elsewhere": "Another computer runs it",
    "world.size": "%s × %s, %s high", "world.size_people": "%s × %s, %s high, players: %s",
    "world_disk.blank": "Holds no world", "world_disk.holds": "A world of %s × %s, %s high, with %s blocks", "world_disk.needs": "Needs %s qubits, %s of memory and %s FE a tick", "world_disk.priority": "Priority %s",
    "world.priority": "Priority %s", "world.priority.tip": "The world with the highest number starts first and gets scarce items first",
    "port.mode.cables": "Cables", "port.mode.input": "Input", "port.mode.output": "Output", "port.label": "%s (%s)", "port.name": "Name", "port.name.hint": "ore",
    "port.cables.about": "Joins cables in this world to the computer that runs it",
    "port.input.about": "Puts these from storage into the block it is on",
    "port.input.empty": "Waits for a job or recipe with its name. Or set samples",
    "port.output.about": "Stores only these from the block it is on",
    "port.output.empty": "Stores all that the block it is on gives out",
    "port.card": "Room for a power card", "port.card.tip": "With one it gives energy to the block it is on", "port.gives": "Gives the block up to %s FE a tick",
    "port.side": "Side: %s", "port.side.tip": "The side of the block it works on", "port.side.tip.more": "A furnace takes ore at the top and fuel at a side, and gives ingots out at the bottom",
    "port.takes": "Takes", "port.only": "Only", "port.holds": "Holds", "port.recipes": "Recipes: %s",
    "ore_disk.tip": "Covers a pad of quantum plates with ore", "ore_disk.set": "Favours %s", "ore_disk.refused": "%s cannot be made on a pad", "ore_disk.cleared": "Favours no ore", "fluid_disk.blank": "Use it on a spring of water or lava to set it", "fluid_disk.holds": "Fills a pad with %s",
    "fluid_disk.set": "Set to %s", "fluid_disk.refused": "%s cannot be made on a pad",
    "pocket.inside": "You are in a stored world. It needs a running computer", "pocket.stopping": "This world has stopped. It ends in %s s",
    "loader.store": "Store", "loader.store.tip": "Takes all that stands on the pad on to the disk. Players on it go with it",
    "loader.load": "Load", "loader.load.tip": "Puts the world back on the pad and leaves the disk empty",
    "loader.pad": "%s × %s pad", "loader.pad_none": "No pad", "loader.world": "%s × %s world", "loader.height": "%s high", "loader.cost": "Costs %s FE",
    "loader.insert": "Put in a world disk or a disk for pads", "loader.ready_store": "Ready to store what is on the pad", "loader.ready_load": "Ready to load this world",
    "loader.qubits": "%s qubits", "loader.share": "%s %% of the pad", "loader.status.no_qubits": "Too few free qubits",
    "loader.no_energy": "Not enough energy yet. A heavy cable fills it faster",
    "loader.no_pad": "Lay quantum plates beside the loader", "loader.pad_big": "A pad is 16 × 16 plates at most", "loader.pad_holes": "The plates have to form a full rectangle",
    "loader.pad_small": "The pad is smaller than this world", "loader.too_high": "This reaches above the top of the world", "loader.nothing": "Nothing stands on the pad",
    "loader.no_dimension": "Another data pack has taken out the dimension for stored worlds",
    "loader.no_blank": "Put in an empty world disk", "loader.no_world": "The disk holds no world", "loader.lost": "This world was taken out elsewhere. The disk can be used again",
    "loader.fixed_block": "The block at %s, %s, %s cannot be moved", "loader.sticks_out": "The block at %s, %s, %s reaches over the edge", "loader.protected": "You may not change %s, %s, %s",
    "loader.in_the_way": "Something is in the way at %s, %s, %s", "loader.rim_open": "Fluid would run off at %s, %s, %s. Close the rim",
    "loader.stored": "Stored. Press Run to hand it to the quantum computer", "loader.loaded": "Loaded. The disk is empty again",
    "loader.no_computer": "Run a data cable from here to the network of a quantum computer", "loader.computer_off": "The quantum computer is not running",
    "loader.no_port": "Place a world port on the pad. Nothing gets in or out of a world without one",
    "loader.send": "Run", "loader.send.tip": "Hands the disk to the quantum computer, which runs the world", "loader.sent": "The quantum computer has the disk and runs the world",
    "loader.no_slot": "The quantum computer has no free slot for a world", "loader.not_yours": "You may not change the worlds of this computer",
    "loader.fetch": "Take back", "loader.fetch.none": "No world in this slot", "loader.fetch.tip": "Stops this world and brings its disk here",
    "loader.status.no_computer": "Needs a running quantum computer on its network",
    "loader.status.idle": "Nothing to do", "loader.status.off": "Switched off", "loader.status.charging": "Charging", "loader.status.cooling": "Waiting for the next filling",
    "loader.status.full": "The pad is full", "loader.status.no_fluid": "Use the disk on a spring of water or lava first", "loader.status.no_ores": "No data pack names any ore", "loader.status.pad": "There is a fault on the pad",
    "growth_disk.tip": "Makes plants on a pad grow faster", "loader.plants": "Plants", "loader.growth": "%s × the speed",
    "loader.status.no_plants": "Nothing on the pad can grow", "loader.status.ripe": "Everything is ripe", "loader.status.growing": "Growing",
    "loader.status.switched_off": "The server has switched this off",
    "jump_disk.set": "Leads to the loader at %s, %s, %s", "jump_disk.cleared": "Leads nowhere", "jump_disk.holds": "Leads to %s, %s, %s in %s", "jump.wait": "Jumping in %s",
    "loader.status.no_target": "Use the disk on the World Loader of another pad first", "loader.status.ready": "Ready. Stand on the pad to jump",
    "loader.jump_no_room": "There is no free place on the other pad", "loader.jump_far_off": "The other loader is switched off", "loader.jump_far_busy": "The other pad is used by another disk",
    "loader.jump_gone": "The loader or the pad at the other end is gone", "loader.jump_too_far": "The other pad is too far away, or in a dimension links may not reach",
    "loader.jump_no_right": "You need the right to look at the network at both ends", "loader.jump_in_world": "Jump pads do not lead into or out of a stored world",
    "mob_disk.blank": "Use it on a mob to choose which kind it makes", "mob_disk.holds": "Makes %s on a pad", "mob_disk.set": "Set to %s", "mob_disk.refused": "%s cannot be made on a pad",
    "loader.mobs": "%s every %s s", "loader.status.no_mob": "Use the disk on a mob first", "loader.status.peaceful": "This mob does not live on Peaceful",
    "loader.status.no_room": "This mob has no room on the pad. One that lives in water needs water", "loader.status.crowded": "Enough of its mobs are alive. It waits until there are fewer",
}.items(): text(f"siliconics.{key}", value)
# The game has no names for its dimensions.
for name, label in (("overworld", "Overworld"), ("the_nether", "The Nether"), ("the_end", "The End")): text(f"dimension.minecraft.{name}", label)
