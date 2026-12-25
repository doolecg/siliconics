"""Wi-Fi access point, range module, portable terminal and item display."""
import models as M
from lib import MOD, boxes, item, item_model, model, shaped, text

# The access point and the display are parts of a cable, so only their items need a model.
POINT = [M.b(3, 13, 0, 2, {"north": ("wifi_ap", (0, 0, 16, 16)), "south": ("wifi_ap", (0, 0, 16, 16)), "*": "wifi_ap"}, glow=("north",))]
DISPLAY = [M.b(2, 14, 0, 2, {"north": "display_front", "*": "plate2"}, glow=("north",))]
for name, label, parts, hint in (
        ("wifi_ap", "Wi-Fi Access Point", POINT, "Use on a cable block. Portable terminals work within its range"),
        ("item_display", "Item Display", DISPLAY, "Use on a cable block, then use an item on it to choose what it shows")):
    # The plate sits on one side of its block. Its picture is moved to the middle and made large enough to tell apart.
    model(f"item/{name}", boxes(parts, shift=(0, 0, 7), display={"gui": {"rotation": [30, 225, 0], "scale": [.85, .85, .85]}}))
    item_model(name, {"type": "minecraft:model", "model": f"{MOD}:item/{name}"})
    text(f"item.{MOD}.{name}", label)
    text(f"item.{MOD}.{name}.hint", hint)

item("range_module", "Range Module", hint="Use on an access point to reach further")
item("portable_terminal", "Portable Terminal", hint="Use on an access point or a terminal to link it, then use it to open")

# Datacentre tier for everything that uses the air, workshop tier for the display.
IRON, SCRAP = "minecraft:iron_ingot", "minecraft:netherite_scrap"
shaped("wifi_ap", [" w ", "ene", "ixi"], {"w": "#c:wires/copper", "e": "chip_elite", "n": "network_chip", "i": IRON, "x": SCRAP})
shaped("range_module", [" a ", "cec", " x "], {"a": "minecraft:amethyst_shard", "c": "#c:wires/copper", "e": "chip_elite", "x": SCRAP})
shaped("portable_terminal", ["iei", "ntn", "ixi"], {"i": IRON, "e": "chip_elite", "n": "network_chip", "t": "crafting_terminal", "x": SCRAP})
shaped("item_display", ["ggg", "qwq", "iii"], {"g": "minecraft:glass_pane", "q": "minecraft:quartz", "w": "#c:wires/copper", "i": IRON})

for key, value in {
    "device.wifi_ap": "Wi-Fi access point", "device.item_display": "Item display",
    "wifi.linked": "The terminal is linked to this network", "wifi.range": "Range: %s blocks. Modules: %s of %s",
    "wifi.full": "This access point takes no more modules",
    "portable.not_linked": "Use this on an access point or a terminal to link it",
    "portable.no_signal": "No signal from its network", "portable.flat": "The battery is flat",
    "portable.computer_off": "The quantum computer at home is not running", "portable.no_qubits": "The quantum computer has too few free qubits",
    "portable.charge": "Battery at %s", "portable.linked": "Linked to a network", "portable.none": "You carry no portable terminal",
    "display.off": "The display has no power", "display.blank": "Use an item on the display to choose what it shows",
    "display.fluid": "Use a bucket or a tank to move this fluid",
}.items(): text(f"siliconics.{key}", value)
text(f"key.{MOD}.portable_terminal", "Open portable terminal")
text(f"key.category.{MOD}.main", "Siliconics")
