"""The server rack and the units that go in it."""
import models as M
from lib import MOD, blockstate, boxes, item, item_model, model, raw, shaped, tag, text

# The look of a rack comes from its block entity, so the block model only names the code that draws it.
blockstate("server_rack", {"variants": {"": {"type": "siliconics:boxes"}}})
text("block.siliconics.server_rack", "Server Rack")
model("item/server_rack", boxes(M.rack(("server", "nas", "switch", "patch"), True, True)))
item_model("server_rack", {"type": "minecraft:model", "model": f"{MOD}:item/server_rack"})
tag("block", "minecraft:mineable/pickaxe", "server_rack")
# Only the lower half drops the rack, or breaking both would give two.
raw(f"data/{MOD}/loot_table/blocks/server_rack.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "condition": {"type": "minecraft:survives_explosion"}, "entries": [
    {"type": "minecraft:item", "name": f"{MOD}:server_rack", "condition": {"type": "minecraft:match_block", "blocks": f"{MOD}:server_rack", "state": {"half": "lower"}}}]}]})

# Units only go in a rack, so each is an item with the front it shows there, one or two rack units high.
for name, label, front, height in (("rack_server", "Rack Server", "unit_server", 2), ("patch_panel", "Patch Panel", "unit_patch", 1), ("power_strip", "Power Strip", "unit_power_strip", 1),
                           ("battery_backup", "Battery Backup", "unit_battery", 2), ("fan_unit", "Fan Unit", "unit_fan", 1)):
    model(f"item/{name}", boxes(M.rack_unit(front, height)))
    item_model(name, {"type": "minecraft:model", "model": f"{MOD}:item/{name}"})
    text(f"item.{MOD}.{name}", label)

for name, label in (("rack_lead", "Rack Lead"), ("fibre_rack_lead", "Fibre Rack Lead")):
    item(name, label, hint="Joins two units of one rack. Click the first unit, then the second")

ELITE, NETWORK = "chip_elite", "network_chip"
IRON, SCRAP, INGOT = "minecraft:iron_ingot", "minecraft:netherite_scrap", "minecraft:netherite_ingot"

# Datacentre tier.
shaped("server_rack", ["ixi", "i i", "ixi"], {"i": IRON, "x": INGOT})
shaped("rack_server", ["iei", "xtx", "ini"], {"i": IRON, "e": ELITE, "x": SCRAP, "t": "tower_case", "n": NETWORK})
shaped("rack_lead", ["pwp"], {"p": "rj45_plug", "w": "cat6a_cable"}, 4)
shaped("fibre_rack_lead", ["pwp"], {"p": "rj45_plug", "w": "fibre_cable"}, 4)
shaped("patch_panel", ["ppp", "ixi"], {"p": "rj45_plug", "i": IRON, "x": SCRAP})
shaped("power_strip", ["ccc", "ixi"], {"c": "minecraft:copper_ingot", "i": IRON, "x": SCRAP})
shaped("battery_backup", ["iei", "rxr", "iri"], {"i": IRON, "e": ELITE, "r": "minecraft:redstone_block", "x": INGOT})
shaped("fan_unit", ["igi", "gxg", "igi"], {"i": IRON, "g": "minecraft:iron_nugget", "x": SCRAP})

for key, value in {
    "device.rack_server": "Rack Server", "device.patch_panel": "Patch Panel", "device.power_strip": "Power Strip",
    "device.battery_backup": "Battery Backup", "device.fan_unit": "Fan Unit",
    "device.rack_socket": "Rack Network Socket", "lay.rack_unit": "This cable goes in the side of the rack. Join the units with a rack lead",
    "lay.no_strip": "Fit a power strip in the rack first", "lead.side": "A rack lead goes in the front or back of a unit", "lead.empty": "There is no unit here",
    "lead.no_ports": "This unit has no network port. The power strip feeds it by itself", "lead.panel": "Choose where its ports lead on the panel's own screen", "lead.to": "%s to %s",
    "rack.one_unit": "Fills 1 rack unit", "rack.units": "Fills %s rack units", "rack.holds": "Holds %s things, kept until it is fitted again",
    "rack.unit": "Unit %s: %s", "rack.free": "Free", "rack.no_room": "There is no room for it here", "rack.not_a_unit": "That does not go in a rack",
    "rack.nothing": "There is no unit here", "rack.back": "Rack", "rack.free_place": "This place is free", "rack.free_hint": "Use the rack with a unit in hand to fit it",
    "rack.open": "Click to open its screen", "rack.off": "It has no power", "rack.running": "It is running", "rack.fault": "Something in it needs attention",
    "rack.battery_full": "The battery is full or nearly so", "rack.battery_part": "The battery is partly charged", "rack.battery_empty": "The battery is empty",
    "rack.patch_empty": "No cable is plugged in", "rack.patch_through": "Every cable reaches its unit", "rack.patch_waiting": "A cable is waiting for a unit",
    "patch.none": "None", "patch.unit": "%s %s", "patch.port": "Port %s", "patch.through": "The cable reaches the unit",
    "patch.empty": "Nothing is plugged in here", "patch.unlinked": "Link the cable to a unit", "patch.waiting": "The unit has no free port for it",
    "patch.click": "Click for the next unit, right click for the last one",
}.items(): text(f"siliconics.{key}", value)

# How long each lamp is lit and dark, in ticks, in turn. Disk lamps flicker, each in its own time.
for name, times in {"led_busy_0": (9, 2, 3, 1, 14, 2, 2, 2), "led_busy_1": (4, 1, 17, 2, 6, 3), "led_busy_2": (21, 1, 2, 1, 2, 2, 8, 2), "led_busy_3": (12, 3, 5, 1, 2, 1, 9, 1),
                    "led_amber_blink": (10, 10), "led_red_blink": (5, 5)}.items():
    raw(f"assets/{MOD}/textures/block/part/{name}.png.mcmeta", {"animation": {"frames": [{"index": i % 2, "time": t} for i, t in enumerate(times)]}})
