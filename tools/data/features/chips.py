"""The chip chain, the lithography machine, the generator and the recipes of the computer hardware."""
import models_extra as X
from lib import block, item, recipe, rid, shaped, smelt, text, what

for name, label in (("raw_silicon", "Raw Silicon"), ("silicon", "Silicon"), ("wafer", "Silicon Wafer"), ("chip_basic", "Basic Chip"),
                    ("chip_advanced", "Advanced Chip"), ("chip_elite", "Elite Chip"), ("chip_quantum", "Quantum Chip"), ("network_chip", "Network Chip"),
                    ("mask_basic", "Basic Mask"), ("mask_advanced", "Advanced Mask"), ("mask_elite", "Elite Mask"), ("mask_quantum", "Quantum Mask")):
    item(name, label)

block("lithography", "Lithography Machine", X.lithography(), on=X.lithography(True), facing="horizontal")
block("generator", "Flux Generator", X.generator(), on=X.generator(True), facing="horizontal")

for key, value in {
    "machine.energy": "%s of %s FE", "machine.needs_clean_room": "Needs a clean room", "machine.output_full": "Take out the results",
    "slot.wafer": "Wafer", "slot.material": "Material", "slot.mask": "Mask", "slot.result": "Result", "slot.fuel": "Fuel",
}.items(): text(f"siliconics.{key}", value)
text("jei.siliconics.lithography", "Lithography")
text("jei.siliconics.cost", "%s FE, %s seconds")
text("jei.siliconics.lithography.clean", "Needs a clean room")

IRON, COPPER, GOLD, DIAMOND = "minecraft:iron_ingot", "minecraft:copper_ingot", "minecraft:gold_ingot", "minecraft:diamond"
QUARTZ, REDSTONE, PANE = "minecraft:quartz", "minecraft:redstone", "minecraft:glass_pane"
NETHERITE, SCRAP = "minecraft:netherite_ingot", "minecraft:netherite_scrap"

# The chain.
shaped("raw_silicon", ["q", "c"], {"q": QUARTZ, "c": ["minecraft:coal", "minecraft:charcoal"]})
shaped("raw_silicon", ["q", "s"], {"q": QUARTZ, "s": "#minecraft:sand"}, name="raw_silicon_from_sand")
smelt("silicon", "raw_silicon")
shaped("wafer", ["sss"], {"s": "#c:silicon"}, 2)

# A finer mask is made from the one below it.
shaped("mask_basic", [" i ", "igi", " i "], {"i": IRON, "g": PANE})
shaped("mask_advanced", [" g ", "gmg", " g "], {"g": GOLD, "m": "mask_basic"})
shaped("mask_elite", [" d ", "nmn", " d "], {"d": DIAMOND, "n": SCRAP, "m": "mask_advanced"})
shaped("mask_quantum", [" s ", "cmc", " s "], {"s": "minecraft:shulker_shell", "c": "minecraft:popped_chorus_fruit", "m": "mask_elite"})


def chip(out, material, mask, energy, ticks, count=1):
    recipe(f"lithography/{out}", {"type": "siliconics:lithography", "input": {"item": what("wafer")}, "second": {"item": what(material)},
                                  "mask": rid(mask), "energy": energy, "ticks": ticks, "result": {"id": rid(out), **({"count": count} if count > 1 else {})}})


chip("chip_basic", REDSTONE, "mask_basic", 4_000, 200)
chip("network_chip", COPPER, "mask_basic", 4_000, 200)
chip("chip_advanced", GOLD, "mask_advanced", 8_000, 400)
# Four from one piece of scrap, or the netherite tier would mean days of digging for one server.
chip("chip_elite", SCRAP, "mask_elite", 24_000, 800, 4)
chip("chip_quantum", "minecraft:popped_chorus_fruit", "mask_quantum", 64_000, 1_600)

# Workshop: iron, copper, quartz.
shaped("generator", ["iii", "cfc", "iri"], {"i": IRON, "c": COPPER, "f": "minecraft:furnace", "r": REDSTONE})
shaped("lithography", ["igi", "qfq", "crc"], {"i": IRON, "g": PANE, "q": QUARTZ, "f": "minecraft:furnace", "c": COPPER, "r": REDSTONE})
shaped("nic", ["ini", "cpc"], {"i": IRON, "n": "network_chip", "c": COPPER, "p": "rj45_plug"})
shaped("cooler", ["iii", "iri", "ccc"], {"i": IRON, "r": REDSTONE, "c": COPPER})
shaped("psu", ["iii", "crc", "iwi"], {"i": IRON, "c": COPPER, "r": REDSTONE, "w": "#c:wires/copper"})

# Desktop: diamond. The first tower PC takes six of them.
shaped("tower_case", ["igi", "i i", "iri"], {"i": IRON, "g": PANE, "r": REDSTONE})
shaped("motherboard", ["dbd", "wqw", "iii"], {"d": DIAMOND, "b": "chip_basic", "w": "#c:wires/copper", "q": QUARTZ, "i": IRON})
shaped("cpu_dual", ["qdq", "cbc", "qdq"], {"q": QUARTZ, "d": DIAMOND, "c": COPPER, "b": "chip_basic"})
shaped("ram_4", ["bdb", "www"], {"b": "chip_basic", "d": DIAMOND, "w": "#c:wires/copper"})
shaped("hdd", ["iqi", "idi", "ibi"], {"i": IRON, "q": QUARTZ, "d": DIAMOND, "b": "chip_basic"})
shaped("ssd_16", ["cqc", "bdb", "cqc"], {"c": COPPER, "q": QUARTZ, "d": DIAMOND, "b": "chip_basic"})

# Workstation: gold and the finer mask.
shaped("motherboard_workstation", ["gag", "bmb", "ggg"], {"g": GOLD, "a": "chip_advanced", "b": "chip_basic", "m": "motherboard"})
shaped("cpu_octo", ["gag", "gcg", "gag"], {"g": GOLD, "a": "chip_advanced", "c": "cpu_dual"})
shaped("cooler_liquid", ["gpg", "pcp", "gpg"], {"g": GOLD, "p": PANE, "c": "cooler"})
shaped("psu_gold", ["ggg", "gpg", "gag"], {"g": GOLD, "p": "psu", "a": "chip_advanced"})
shaped("ram_16", ["gag", "r r"], {"g": GOLD, "a": "chip_advanced", "r": "ram_4"})
shaped("hdd_16", ["gag", "h h"], {"g": GOLD, "a": "chip_advanced", "h": "hdd"})
shaped("hdd_64", ["iai", "hdh", "iii"], {"i": IRON, "a": "chip_advanced", "h": "hdd_16", "d": DIAMOND})
shaped("ssd", ["gqg", "aqa", "gqg"], {"g": GOLD, "q": QUARTZ, "a": "chip_advanced"})

# Datacentre: netherite.
shaped("motherboard_server", ["geg", "nmn", "geg"], {"g": GOLD, "e": "chip_elite", "n": NETHERITE, "m": "motherboard_workstation"})
shaped("cpu_server", ["ene", "cec", "ggg"], {"e": "chip_elite", "n": SCRAP, "c": "cpu_octo", "g": GOLD})
shaped("ram_64", ["ese", "rrr"], {"e": "chip_elite", "s": SCRAP, "r": "ram_16"})
shaped("psu_server", ["ene", "pgp", "iii"], {"e": "chip_elite", "n": SCRAP, "p": "psu_gold", "g": GOLD, "i": IRON})
shaped("gpu", ["iii", "aea", "ggg"], {"i": IRON, "a": "chip_advanced", "e": "chip_elite", "g": GOLD})
shaped("gpu_server", ["ene", "gcg", "ddd"], {"e": "chip_elite", "n": SCRAP, "g": GOLD, "c": "gpu", "d": DIAMOND})
shaped("nic_10g", ["gkg", "pcp", " e "], {"g": GOLD, "k": "network_chip", "p": "rj45_plug", "c": "nic", "e": "chip_elite"})
shaped("nic_100g", ["ene", "fcf", "ggg"], {"e": "chip_elite", "n": SCRAP, "f": "glass_fibre", "c": "nic_10g", "g": GOLD})
shaped("nic_800g", ["eqe", "qcq", "ggg"], {"e": "chip_elite", "q": "qsfp_transceiver", "c": "nic_100g", "g": GOLD})
shaped("nvme", ["geg", "ese", "geg"], {"g": GOLD, "e": "chip_elite", "s": "ssd"})
shaped("hdd_archive", ["ene", "hhh", "iii"], {"e": "chip_elite", "n": SCRAP, "h": "hdd_64", "i": "minecraft:iron_block"})
shaped("ssd_enterprise", ["ene", "vsv", "ggg"], {"e": "chip_elite", "n": SCRAP, "v": "nvme", "s": "ssd", "g": GOLD})
