"""The power bank, which battery banks join up into, and the capacitor."""
import models_extra as X
from lib import MOD, TURNS, block, blockstate, boxes, item_model, model, recipe, ref, self_loot, shaped, tag, text, what
from models import Box

KEEP = {"type": "minecraft:copy_components", "source": "block_entity", "include": ["minecraft:custom_name", f"{MOD}:charge"]}


def bank_item(tier):
    """One block with its window, about two thirds full, for the hand. In the world the game puts the same pictures together."""
    side, frame = f"{tier}bank_side", (f"{tier}bank_window_frame", (7, 7, 9, 9), 0)
    out = [Box((0, y, 0), (16, y + 4, 16), {"*": side, "up": f"{tier}bank_top", "down": f"{tier}bank_top"}) for y in (0, 12)]
    out += [Box((x, 4, z), (x + 5, 12, z + 5), {"*": side, "up": None, "down": None}) for x in (0, 11) for z in (0, 11)]
    out.append(Box((2.5, 4, 2.5), (13.5, 12, 13.5), {"*": "bank_back", "up": None, "down": None}))
    for face in ("north", "south", "west", "east"):
        def slab(u0, u1, y0, y1, d0, d1, tex, glow=()):
            """A piece that lies between two depths behind one side."""
            a, b = {"north": ((u0, y0, d0), (u1, y1, d1)), "south": ((u0, y0, 16 - d1), (u1, y1, 16 - d0)),
                    "west": ((d0, y0, u0), (d1, y1, u1)), "east": ((16 - d1, y0, u0), (16 - d0, y1, u1))}[face]
            out.append(Box(a, b, {face: tex, "*": None}, glow=glow))
        for u0, u1, y0, y1 in ((4, 5, 3, 13), (11, 12, 3, 13), (5, 11, 3, 4), (5, 11, 12, 13)): slab(u0, u1, y0, y1, -.01, .1, frame)
        slab(5, 11, 4, 7, 1.8, 2, ("bank_level", (5, 9, 11, 12), 0), (face,))
        slab(5, 11, 7, 9, 1.8, 2, ("bank_level_top", (5, 0, 11, 2), 0), (face,))
        slab(5, 11, 6, 12, 1, 1.1, ("bank_glass", (0, 0, 6, 6), 0))
    return out


for name, label, tier in (("battery_bank", "Battery Bank", ""), ("advanced_battery_bank", "Advanced Battery Bank", "adv_")):
    block(name, label, drops=False)
    pictures = {"side": f"{tier}bank_side", "vent": f"{tier}bank_side_vent", "lid": f"{tier}bank_top", "frame": f"{tier}bank_window_frame", "recess": "bank_recess", "back": "bank_back", "glass": "bank_glass"}
    blockstate(name, {"variants": {"": {"type": f"{MOD}:power_bank", **{k: f"{MOD}:block/{v}" for k, v in pictures.items()}}}})
    model(f"block/{name}", boxes(bank_item(tier)))
    item_model(name, {"type": "minecraft:model", "model": f"{MOD}:block/{name}"})
    self_loot(name, KEEP)

block("capacitor", "Capacitor", drops=False)
for lit in range(5): model(f"block/capacitor_{lit}", boxes(X.capacitor(lit)))
blockstate("capacitor", {"variants": {f"facing={side},charge={lit}": ref(f"block/capacitor_{lit}", **turn) for side, turn in TURNS.items() for lit in range(5)}})
# The picture in the hand shows a few lit bars, so that it reads as a store of energy. The bar below it shows the charge.
item_model("capacitor", {"type": "minecraft:model", "model": f"{MOD}:block/capacitor_3"})
self_loot("capacitor", KEEP)

shaped("battery_bank", ["pcp", "rbr", "pcp"], {"p": "minecraft:iron_ingot", "c": "minecraft:copper_block", "r": "minecraft:redstone_block", "b": "chip_advanced"})
# The mod's own kind of recipe, which hands on what the item carries, so a charged bank keeps its charge.
recipe("advanced_battery_bank", {"type": f"{MOD}:upgrade", "category": "misc", "input": what("battery_bank"), "material": what("chip_elite"), "material_count": 4,
                                 "result": f"{MOD}:advanced_battery_bank"})
shaped("capacitor", ["c c", "geg", "ibi"], {"c": "minecraft:copper_ingot", "g": "minecraft:gold_ingot", "e": "chip_elite", "i": "minecraft:iron_ingot", "b": "battery_bank"})

for key, value in {
    "stored": "%s FE stored", "capacity": "Holds %s FE", "in": "In: %s FE a tick", "out": "Out: %s FE a tick",
    "full": "Full", "empty": "Empty", "steady": "Holding steady", "full_in": "Full in %s", "empty_in": "Empty in %s",
    "seconds": "%s seconds", "minutes": "%s minutes", "hours": "%s hours",
    "shared": "%s stores that touch work as one", "alone": "Stores that touch work as one",
    # The power bank's own window.
    "block": "%s block", "blocks": "%s blocks", "unit": "FE/t", "rate": "%s FE/t",
    "name.stored": "Stored", "name.in": "In", "name.out": "Out", "name.full_in": "Full in", "name.empty_in": "Empty in", "name.most": "Max rate",
    "time.seconds": "%ss", "time.minutes": "%sm %ss", "time.hours": "%sh %sm",
    "input": "Input", "output": "Output", "limit.tip": "FE each tick for the whole bank. It can move up to %s",
    "when.always": "Always", "when.signal": "With signal", "when.no_signal": "No signal", "when.never": "Never",
    "takes.always": "Takes energy whatever redstone says", "takes.signal": "Takes energy while any block of the bank has a redstone signal",
    "takes.no_signal": "Takes energy while no block of the bank has a redstone signal", "takes.never": "Takes no energy",
    "gives.always": "Gives energy whatever redstone says", "gives.signal": "Gives energy while any block of the bank has a redstone signal",
    "gives.no_signal": "Gives energy while no block of the bank has a redstone signal", "gives.never": "Gives no energy",
}.items(): text(f"siliconics.energy.{key}", value)
