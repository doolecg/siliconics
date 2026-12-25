"""Cables, the tools that work on them and the things they are made of."""
from lib import blockstate, item, raw, shaped, shapeless, tag, text

# The look of a cable block comes from its block entity, so the model only names the code that draws it.
blockstate("cable", {"variants": {"": {"type": "siliconics:boxes"}}})
text("block.siliconics.cable", "Cable")

for kind, name in (("cat5e", "Cat5e Cable"), ("cat6a", "Cat6a Cable"), ("fibre", "Fibre Cable"), ("power", "Power Cable"), ("heavy", "Heavy Cable")):
    item(f"{kind}_cable", name, f"{kind}_cable" if kind in ("power", "heavy") else f"cable_{kind}")
text("item.siliconics.dyed_cable", "%s %s")
text("item.siliconics.cable.speed", "%s Gb, up to %s blocks a run")
text("item.siliconics.cable.length", "Up to %s blocks a run. Carries power only")
for kind in ("cat5e", "cat6a", "fibre", "power", "heavy"): text(f"item.siliconics.{kind}_cable.hint", "Use on a port, then on another port. Use on plain blocks in between to choose the way")

item("crimper", "Crimper", hint="Use on a cable or a port plate to take it out whole")
item("conduit", "Conduit", hint="Use on a cable block to protect it from explosions")
item("copper_wire", "Copper Wire")
item("insulation", "Insulation")
item("rj45_plug", "RJ45 Plug")
item("glass_fibre", "Glass Fibre")

shaped("copper_wire", ["##"], {"#": "minecraft:copper_ingot"}, 6)
shaped("insulation", ["###"], {"#": "minecraft:dried_kelp"}, 6)
shaped("insulation", [" # ", "#c#", " # "], {"#": "#minecraft:wool", "c": "minecraft:coal"}, 8, "insulation_from_wool")
shaped("rj45_plug", ["g", "w"], {"g": "minecraft:glass_pane", "w": "#c:wires/copper"}, 4)
shaped("glass_fibre", ["gag"], {"g": "minecraft:glass", "a": "minecraft:amethyst_shard"}, 6)
shaped("cat5e_cable", ["iii", "www", "iii"], {"i": "insulation", "w": "#c:wires/copper"}, 16)
shaped("cat6a_cable", ["igi", "www", "igi"], {"i": "insulation", "g": "minecraft:gold_nugget", "w": "#c:wires/copper"}, 16)
shaped("fibre_cable", ["iii", "fff", "iii"], {"i": "insulation", "f": "glass_fibre"}, 16)
shaped("power_cable", ["iii", "ccc", "iii"], {"i": "insulation", "c": "minecraft:copper_ingot"}, 16)
shaped("heavy_cable", ["iii", "ccc", "iii"], {"i": "insulation", "c": "minecraft:copper_block"}, 8)
shaped("crimper", ["i i", " r ", "s s"], {"i": "minecraft:iron_ingot", "r": "minecraft:redstone", "s": "minecraft:stick"})
shaped("conduit", ["iii", "   ", "iii"], {"i": "minecraft:iron_ingot"}, 16)

for key, value in {
    "lay.length": "%s blocks of cable",
    "lay.no_port": "There is no port here", "lay.back": "The port is at the back. Leave a free block behind it",
    "lay.no_free_port": "%s: every port is in use",
    "lay.no_fibre_port": "%s: no free fibre port. Fit a transceiver or a 100 Gb or 800 Gb card",
    "lay.no_power_port": "%s: every power socket is in use",
    "lay.no_heavy_port": "%s has no socket for heavy cable. Use a power cable",
    "lay.blocked": "Something is in the way",
    "lay.too_long": "That is too far for this cable",
    "lay.too_short": "You do not have enough cable",
    "lay.full": "There is no clear place in the bundle the whole way",
    "lay.join": "Click to join this cable", "lay.join_unlike": "Only cables of the same kind and colour can be joined",
    "lay.join_apart": "Both ends are in one block. Join the cables from another block", "device.cable_joint": "Cable Joint",
    "lay.same": "Both ends are the same device",
    "lay.side_taken": "That side already has a cable or a part on it",
    "lay.protected": "You may not build there",
    "lay.refused": "That cable would not fit this network",
}.items(): text(f"siliconics.{key}", value)

for right, value in {"view": "look at", "insert": "put things in", "take": "take things from", "craft": "craft on", "rewire": "rewire", "manage": "manage"}.items():
    text(f"siliconics.refused.{right}", f"You do not have the right to {value} this network")
