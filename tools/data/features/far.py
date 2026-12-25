"""Radio cards, the dish antenna, the entangled link and its tool. Card figures are data files that packs can change."""
import models as M
from lib import MOD, TURNS, block, blockstate, boxes, item, item_model, model, raw, ref, shaped, tag, text


def card(name, label, tier, **stats):
    item(name, label)
    raw(f"data/{MOD}/{MOD}/part/{name}.json", {"type": "radio", "tier": tier, "stats": {k: float(v) for k, v in stats.items()}})


# range is in blocks and link in Gb. A link between two cards uses the lower range and the lower speed.
card("radio_card_basic", "Basic Radio Card", 2, range=2000, link=1, watts=10)
card("radio_card_advanced", "Advanced Radio Card", 3, range=10000, link=10, watts=20)
shaped("radio_card_basic", ["r g", "cbc"], {"r": "minecraft:redstone", "g": "minecraft:gold_ingot", "c": "#c:wires/copper", "b": "blank_card"})
shaped("radio_card_advanced", ["ene", "cbc"], {"e": "minecraft:ender_pearl", "n": "minecraft:netherite_scrap", "c": "chip_advanced", "b": "radio_card_basic"})


# The head turns about the middle of the block. Models cover the first quarter turn and the block state adds the rest.
def head(degrees):
    made = boxes(M.dish())
    for element in made["elements"]:
        old = element.get("rotation")
        tilt = old["angle"] if old else 0
        if tilt or degrees:
            element["rotation"] = {"origin": [8, 8, 8], "x": tilt, "y": -degrees, "z": 0}
            for face in element["faces"].values(): face.pop("cullface", None)
    return made


text(f"block.{MOD}.dish", "Dish Antenna")
for lamp in ("off", "green"): model(f"block/dish_base_{lamp}", boxes(M.dish_base(lamp)))
for i in range(4): model(f"block/dish_head_{i}", head(22.5 * i))
variants = {}
for turn in range(16):
    for lit in ("false", "true"):
        variants[f"half=lower,lit={lit},turn={turn}"] = ref("block/dish_base_" + ("green" if lit == "true" else "off"))
        variants[f"half=upper,lit={lit},turn={turn}"] = ref(f"block/dish_head_{turn % 4}", y=90 * (turn // 4))
blockstate("dish", {"variants": variants})
item_model("dish", {"type": "minecraft:model", "model": f"{MOD}:block/dish_head_0"})
raw(f"data/{MOD}/loot_table/blocks/dish.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "condition": {"type": "minecraft:survives_explosion"},
    "entries": [{"type": "minecraft:item", "name": f"{MOD}:dish", "condition": {"type": "minecraft:match_block", "blocks": f"{MOD}:dish", "state": {"half": "lower"}}}]}]})
tag("block", "minecraft:mineable/pickaxe", "dish")
shaped("dish", [" i ", "ini", " c "], {"i": "minecraft:iron_ingot", "n": "minecraft:netherite_scrap", "c": "chip_advanced"})

# A small lamp on the front of the lower plate: dark while unbound, amber while waiting, green while working.
block("entangled_link", "Entangled Link", drops=True)
looks = {"idle": "dark", "join_waiting": "amber", "joined": "green", "stand_waiting": "amber", "standing": "green"}
for lamp in sorted(set(looks.values())):
    model(f"block/entangled_link_{lamp}", boxes(M.entangled(lamp), particle="machine_side"))
blockstate("entangled_link", {"variants": {f"facing={side},state={state}": ref(f"block/entangled_link_{lamp}", **turn) for side, turn in TURNS.items() for state, lamp in looks.items()}})
item_model("entangled_link", {"type": "minecraft:model", "model": f"{MOD}:block/entangled_link_dark"})
shaped("entangled_link", ["gpg", "cec", "gpg"], {"g": "minecraft:gold_ingot", "p": "minecraft:ender_pearl", "c": "chip_advanced", "e": "minecraft:netherite_scrap"})

item("link_tool", "Link Tool", parent="minecraft:item/handheld", hint="Use on a block, then on an entangled link. Sneak and use on a link to unbind it")
shaped("link_tool", [" p ", " ic", "i  "], {"p": "minecraft:ender_pearl", "c": "chip_advanced", "i": "minecraft:iron_ingot"})

# Server owners and packs may add to this list.
tag("block", "not_linkable", "minecraft:bedrock", "minecraft:barrier", "minecraft:command_block", "minecraft:chain_command_block",
    "minecraft:repeating_command_block", "minecraft:structure_block", "minecraft:jigsaw")

for key, value in {
    "device.dish": "Dish Antenna", "device.link": "Entangled Link",
    "dish.unnamed": "Dish at %s, %s, %s", "dish.name": "Name", "dish.unpair": "Unpair", "dish.pair_with": "Pair with a dish",
    "dish.none": "No other dish is in range", "dish.distance": "%s blocks away", "dish.speed": "%s Gb", "dish.partner": "Paired with %s",
    "dish.weather.clear": "The sky is clear", "dish.weather.rain": "Rain halves the speed", "dish.weather.thunder": "A storm cuts the speed to a tenth",
    "dish.status.not_wired": "Not wired to a relay computer", "dish.status.no_card": "The computer has no radio card",
    "dish.status.no_power": "The relay computer has no power", "dish.status.no_spare_card": "Every radio card is in use",
    "dish.status.unpaired": "This dish is not paired", "dish.status.partner_away": "The other dish is not loaded", "dish.status.partner_not_ready": "The other relay is not ready",
    "dish.status.out_of_range": "Out of range", "dish.status.linked": "The link is working",
    "dish.this": "This dish: %s", "dish.messages": "For messages only", "dish.messages.hint": "Address", "dish.ask": "Ask",
    "dish.messages.tip": "Links to a dish of another player, for messages between computers only. Type its address, and its owner can accept",
    "dish.messages.tip2": "Nothing happens if no free dish in range has that address, and you are not told",
    "dish.asked": "Asked %s", "dish.take_back": "Take back", "dish.stranger": "Dish of %s", "dish.owner_address": "%s, %s", "dish.messages_only": "Carries messages only",
    "dish.limit": "This relay will unload: you already have %s that stay loaded",
    "dish.gone": "That dish is gone", "dish.taken": "That dish is already paired", "dish.dimension": "Radio stays in one dimension", "dish.far": "Out of range",
    "link.saved": "The target is saved. Use the tool on a link", "link.bound": "The link is bound", "link.unbound": "The link is unbound", "link.self": "A link cannot bind to itself",
    "link.chain": "That link is already in use", "link.banned": "This block cannot be linked", "link.gone": "That world is gone",
    "link.changed": "The target block has changed", "link.too_far": "Too far away",
    "link.dimension": "Links cannot cross dimensions on this server", "link.protected": "That place is protected",
    "link.cabled": "Take the cable off this link first", "link.tool_target": "Target: %s at %s, %s, %s",
    "light.link": "Link",
}.items(): text(f"siliconics.{key}", value)
