"""The stick a recipe is written on."""
from lib import MOD, flat, item, item_model, shaped, text

text(f"item.{MOD}.recipe_stick", "Recipe Stick")
item("recipe_file", "Recipe File")
# The stick lights its screen once there is a file on it.
item_model("recipe_stick", {"type": "minecraft:condition", "property": "minecraft:has_component", "component": f"{MOD}:recipe",
                            "on_true": flat("recipe_stick_written"), "on_false": flat("recipe_stick")})
text("siliconics.recipe_stick.blank", "Write a recipe on it in a pattern terminal")
text("siliconics.recipe_stick.crafting", "Crafting recipe")
text("siliconics.recipe_stick.processing", "For the machine %s")
text("siliconics.recipe_stick.wipe", "Sneak and use to wipe it")
text("siliconics.recipe_stick.makes", "Makes %s %s")
text("siliconics.recipe_stick.takes", "%s %s")
shaped("recipe_stick", [" p ", "pcp", " r "], {"p": "minecraft:paper", "c": "#c:wires/copper", "r": "minecraft:redstone"}, 4)
