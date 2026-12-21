"""The fluid tank."""
import models_extra as X
from lib import MOD, block, blockstate, boxes, item_model, model, self_loot, shaped, text

block("fluid_tank", "Fluid Tank", drops=False)
# Cut out and not see-through, so that the fluid behind the panes is always drawn.
blockstate("fluid_tank", {"variants": {"": {"type": f"{MOD}:connected", "texture": f"{MOD}:block/fluid_tank", "relief": [1] * 16}}})
model("block/fluid_tank", boxes(X.fluid_tank()))
item_model("fluid_tank", {"type": "minecraft:model", "model": f"{MOD}:block/fluid_tank"})
self_loot("fluid_tank", {"type": "minecraft:copy_components", "source": "block_entity", "include": ["minecraft:custom_name", f"{MOD}:tank_fluid"]})
shaped("fluid_tank", ["cgc", "gbg", "cgc"], {"c": "minecraft:copper_ingot", "g": "minecraft:glass", "b": "minecraft:bucket"})

for key, value in {
    "empty": "Empty", "stored": "Buckets stored: %s", "holds": "Room for %s buckets", "held": "%s: %s of %s buckets", "empty_of": "Empty, with room for %s buckets",
    "joined": "%s tanks work as one", "alone": "Tanks that touch join up", "exact": "%s of %s mB",
}.items(): text(f"siliconics.tank.{key}", value)
