"""Switches, the router, cable fittings, the network map and the cable tester."""
import models as M
import models_extra as E
import relief
from lib import MOD, block, boxes, item, item_model, model, raw, rid, shaped, tag, text

for name, label in (("switch_8", "8-Port Switch"), ("switch_24", "24-Port Switch")):
    block(name, label, relief.block(name), facing="horizontal")
block("router", "Router", relief.block("router_front"), on=relief.block("router_front_on"), facing="horizontal")
block("power_injector", "Power Injector", relief.block("power_injector"), facing="horizontal")
block("repeater", "Repeater", relief.block("repeater"), facing="horizontal")
block("wall_socket", "Wall Socket", E.wall_socket(), facing="horizontal")
tag("block", "clean_wall", "wall_socket")

# The 48-port switch only goes in a rack, so it is an item like the units in racks.py.
model("item/switch_48", boxes(M.rack_unit("unit_switch", 1)))
item_model("switch_48", {"type": "minecraft:model", "model": f"{MOD}:item/switch_48"})
text("item.siliconics.switch_48", "48-Port Switch")

item("sfp_transceiver", "SFP Transceiver", hint="Goes in a fibre port of a switch. 100 Gb")
item("qsfp_transceiver", "800 Gb Transceiver", hint="Goes in a fibre port of a switch. 800 Gb")
item("firewall_module", "Firewall Module")
item("cable_tester", "Cable Tester", hint="Use on a cable to read it. Sneak and use it to see the network map")


ELITE, NETWORK = "chip_elite", "network_chip"

# 8-port switch: workshop tier. The rest need netherite, and only the two big switches need a whole ingot.
shaped("switch_8", ["iii", "pnp", "ccc"], {"i": "minecraft:iron_ingot", "p": "rj45_plug", "n": NETWORK, "c": "minecraft:copper_ingot"})
shaped("switch_24", ["pnp", "ese", "ixi"], {"p": "rj45_plug", "n": NETWORK, "e": ELITE, "s": "switch_8", "i": "minecraft:iron_ingot", "x": "minecraft:netherite_ingot"})
shaped("switch_48", ["ppp", "sxs", "ppp"], {"p": "rj45_plug", "s": "switch_24", "x": "minecraft:netherite_ingot"})
shaped("router", ["pnp", "nen", "ixi"], {"p": "rj45_plug", "n": NETWORK, "e": ELITE, "i": "minecraft:iron_ingot", "x": "minecraft:netherite_scrap"})
shaped("power_injector", ["iri", "pxp", "ccc"], {"i": "minecraft:iron_ingot", "r": "minecraft:redstone_block", "p": "rj45_plug", "x": "minecraft:netherite_scrap", "c": "minecraft:copper_ingot"})
shaped("repeater", ["iii", "pnp", "ixi"], {"i": "minecraft:iron_ingot", "p": "rj45_plug", "n": NETWORK, "x": "minecraft:netherite_scrap"})
shaped("wall_socket", ["sps", "sxs", "sps"], {"s": "minecraft:smooth_stone", "p": "rj45_plug", "x": "minecraft:netherite_scrap"}, 4)
shaped("sfp_transceiver", ["ixi", "geg"], {"i": "minecraft:iron_ingot", "x": "minecraft:netherite_scrap", "g": "glass_fibre", "e": ELITE}, 4)
shaped("qsfp_transceiver", ["sxs", "geg"], {"s": "sfp_transceiver", "x": "minecraft:netherite_ingot", "g": "glass_fibre", "e": ELITE}, 2)
shaped("firewall_module", ["iri", "ene", "ixi"], {"i": "minecraft:iron_ingot", "r": "minecraft:redstone", "e": ELITE, "n": NETWORK, "x": "minecraft:netherite_scrap"})
shaped("cable_tester", ["ipi", "iei", " x "], {"i": "minecraft:iron_ingot", "p": "rj45_plug", "e": ELITE, "x": "minecraft:netherite_scrap"})

for key, value in {
    "device.switch_8": "8-Port Switch", "device.switch_24": "24-Port Switch", "device.switch_48": "48-Port Switch", "device.router": "Router",
    "device.power_injector": "Power Injector", "device.repeater": "Repeater", "device.wall_socket": "Wall Socket",
    "lay.no_tap": "That block takes cables into its ports and cannot be passed on the way",
    "switch.map": "Map", "switch.access": "Access", "switch.on": "The switch is running", "switch.off": "Connect a power cable to run it",
    "switch.port": "Port %s", "switch.fibre": "Fibre port %s", "switch.any": "Any VLAN", "switch.any.short": "Any", "switch.pick": "Click a port to set its VLAN", "switch.vlan": "VLAN %s",
    "switch.label": "Label", "switch.empty": "Nothing is plugged in here", "switch.speed": "%s Gb, %s used",
    "switch.joins_all": "VLANs: all", "switch.joins": "VLANs",
    "map.title": "Network", "map.count": "%s devices", "map.slow": "%s slow links", "map.faults": "%s failed parts", "map.unknown": "Unknown device",
    "map.link": "%s to %s", "map.use": "%s Gb, %s used", "map.history": "Use over the last minute", "map.off": "Switched off or not loaded", "map.open": "Click to open its screen",
    "map.hint.cat6a": "Upgrade to Cat6a for 10 Gb", "map.hint.fibre": "Upgrade to fibre for 100 Gb, or 800 Gb with faster optics",
    "map.hint.port": "A faster port on %s would help", "map.hint.bond": "A second cable would add speed",
    "tester.empty": "There is no cable here to read", "tester.power": "This cable carries only power", "tester.idle": "%s Gb, with nothing able to use it",
    "tester.reading": "%s Gb, %s used. Slowest hop: %s to %s at %s Gb",
}.items(): text(f"siliconics.{key}", value)
