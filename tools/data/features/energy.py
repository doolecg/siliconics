"""The battery bank and the capacitor."""
import models_extra as X
from lib import MOD, TURNS, block, blockstate, boxes, item_model, model, ref, self_loot, shaped, text

KEEP = {"type": "minecraft:copy_components", "source": "block_entity", "include": ["minecraft:custom_name", f"{MOD}:charge"]}

for name, label, parts in (("battery_bank", "Battery Bank", X.battery_bank), ("capacitor", "Capacitor", X.capacitor)):
    block(name, label, drops=False)
    for lit in range(5): model(f"block/{name}_{lit}", boxes(parts(lit)))
    blockstate(name, {"variants": {f"facing={side},charge={lit}": ref(f"block/{name}_{lit}", **turn) for side, turn in TURNS.items() for lit in range(5)}})
    # The picture in the hand shows a few lit bars, so that it reads as a store of energy. The bar below it shows the charge.
    item_model(name, {"type": "minecraft:model", "model": f"{MOD}:block/{name}_3"})
    self_loot(name, KEEP)

shaped("battery_bank", ["pcp", "rbr", "pcp"], {"p": "minecraft:iron_ingot", "c": "minecraft:copper_block", "r": "minecraft:redstone_block", "b": "chip_advanced"})
shaped("capacitor", ["c c", "geg", "ibi"], {"c": "minecraft:copper_ingot", "g": "minecraft:gold_ingot", "e": "chip_elite", "i": "minecraft:iron_ingot", "b": "battery_bank"})

for key, value in {
    "stored": "%s FE stored", "capacity": "Holds %s FE", "in": "In: %s FE a tick", "out": "Out: %s FE a tick",
    "full": "Full", "empty": "Empty", "steady": "Holding steady", "full_in": "Full in %s", "empty_in": "Empty in %s",
    "seconds": "%s seconds", "minutes": "%s minutes", "hours": "%s hours",
    "shared": "%s stores that touch work as one", "alone": "Stores that touch work as one",
}.items(): text(f"siliconics.energy.{key}", value)
