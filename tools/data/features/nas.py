"""NAS units, the tape library and tapes, the recovery bench, broken parts, and what the bench does with them."""
import models as M
import models_extra as E
import relief
from lib import MOD, block, blockstate, boxes, item, item_model, model, raw, rid, shaped, text, what

for bays, texture in ((4, "nas_front"), (8, "nas_front_8"), (12, "nas_front_12")):
    # The block shows the drives that are in it, so its look comes from its block entity. The item shows a full one.
    block(f"nas_{bays}", f"{bays}-Bay NAS")
    blockstate(f"nas_{bays}", {"variants": {"": {"type": "siliconics:boxes"}}})
    model(f"item/nas_{bays}", boxes(relief.block(texture)))
    item_model(f"nas_{bays}", {"type": "minecraft:model", "model": f"{MOD}:item/nas_{bays}"})
block("tape_library", "Tape Library", E.tape_library(), facing="horizontal")
block("recovery_bench", "Recovery Bench", E.recovery_bench(), facing="horizontal")

item("backup_tape", "Backup Tape")
for name, label in (("broken_cpu", "Broken CPU"), ("broken_ram", "Broken RAM"), ("broken_board", "Broken Motherboard"),
                    ("broken_psu", "Broken Power Supply"), ("broken_drive", "Broken Drive")):
    item(name, label)

basic, advanced, elite, network = ("chip_basic", "chip_advanced", "chip_elite", "network_chip")

# Workstation tier for the small NAS, datacentre tier for the large ones and for tape, desktop tier for the bench.
shaped("nas_4", ["ICI", "IHI", "INI"], {"I": "minecraft:iron_ingot", "C": advanced, "H": "minecraft:chest", "N": network})
shaped("nas_8", ["SCS", "IAI", "SNS"], {"I": "minecraft:iron_ingot", "C": elite, "A": "nas_4", "S": "minecraft:netherite_scrap", "N": network})
shaped("nas_12", ["SCS", "CAC", "SNS"], {"C": elite, "A": "nas_8", "S": "minecraft:netherite_scrap", "N": network})
shaped("tape_library", ["ICI", "SHS", "INI"], {"I": "minecraft:iron_block", "C": elite, "S": "minecraft:netherite_scrap", "H": "minecraft:chest", "N": network})
shaped("backup_tape", ["III", "KSK", "III"], {"I": "minecraft:iron_ingot", "K": "minecraft:dried_kelp", "S": "minecraft:netherite_scrap"})
shaped("recovery_bench", ["ICI", "ITI", "III"], {"I": "minecraft:iron_ingot", "C": basic, "T": "minecraft:crafting_table"})


def recovery(name, broken, materials, results=(), ticks=200):
    value = {"type": "siliconics:recovery", "input": what(broken), "materials": [{"item": what(f"minecraft:{m}"), "count": n} for m, n in materials], "ticks": ticks}
    if results: value["results"] = [{"item": rid(r), "weight": w} for r, w in results]
    raw(f"data/siliconics/recipe/recovery/{name}.json", value)


# A failed drive keeps its own model and, on the default setting, everything on it.
recovery("hdd", "hdd", [("iron_ingot", 2), ("redstone", 2)])
recovery("hdd_16", "hdd_16", [("iron_ingot", 3), ("redstone", 3)])
recovery("hdd_64", "hdd_64", [("iron_ingot", 4), ("redstone", 4)])
recovery("hdd_archive", "hdd_archive", [("iron_ingot", 6), ("redstone", 6), ("diamond", 1)])
recovery("ssd_16", "ssd_16", [("copper_ingot", 2), ("redstone", 2)])
recovery("ssd", "ssd", [("copper_ingot", 4), ("redstone", 4)])
recovery("nvme", "nvme", [("gold_ingot", 2), ("redstone", 6)])
recovery("ssd_enterprise", "ssd_enterprise", [("gold_ingot", 4), ("redstone", 6), ("diamond", 1)])

# Salvaged parts become working ones, most often the lowest tier.
recovery("broken_cpu", "broken_cpu", [("gold_ingot", 2), ("redstone", 4)], [("cpu_dual", 6), ("cpu_octo", 3), ("cpu_server", 1)])
recovery("broken_ram", "broken_ram", [("gold_ingot", 1), ("redstone", 2)], [("ram_4", 6), ("ram_16", 3), ("ram_64", 1)])
recovery("broken_board", "broken_board", [("copper_ingot", 4), ("redstone", 2), ("gold_ingot", 1)], [("motherboard", 6), ("motherboard_workstation", 3), ("motherboard_server", 1)])
recovery("broken_psu", "broken_psu", [("iron_ingot", 3), ("copper_ingot", 3)], [("psu", 6), ("psu_gold", 3), ("psu_server", 1)])
recovery("broken_drive", "broken_drive", [("iron_ingot", 2), ("redstone", 3)], [("hdd", 40), ("hdd_16", 24), ("ssd_16", 16), ("ssd", 10), ("hdd_64", 5), ("nvme", 4), ("ssd_enterprise", 1)])

for key, value in {
    "device.nas": "NAS", "device.tape_library": "Tape Library",
    "nas.tab.bays": "Bays", "nas.tab.array": "Array", "nas.tab.snaps": "Snaps",
    "nas.light.raid": "RAID", "nas.light.disk": "Storage", "nas.light.backup": "Backup",
    "nas.bay": "Bay %s", "nas.health": "Health: %s", "nas.eject": "Click to eject", "nas.empty_bay": "Put a data drive in this bay",
    "nas.drive.empty": "Empty bay", "nas.drive.healthy": "The drive is healthy", "nas.drive.worn": "The drive is worn", "nas.drive.failed": "The drive has failed",
    "nas.drive.rebuilding": "The drive is rebuilding", "nas.drive.foreign": "Belongs to an array or drive elsewhere",
    "nas.spare": "HS", "nas.spare.tip": "Hot spare bay: takes over when a drive fails",
    "nas.capacity": "%s of %s used", "nas.has_failed": "Bay %s has failed", "nas.array_offline": "An array is offline", "nas.off": "Connect a power cable",
    "nas.array.none": "No array", "nas.array.make": "Make Array", "nas.array.remove": "Remove Array", "nas.array.confirm": "Remove and Lose Access",
    "nas.array.confirm.tip": "The items move out of reach. Only a backup or the recovery bench can bring them back",
    "nas.array.survives": "Array survives %s more failures", "nas.array.survives_one": "Array survives 1 more failure", "nas.array.survives_none": "One more failure takes the array offline",
    "nas.array.offline": "Offline: repair or return its drives", "nas.array.rebuilding": "Rebuilding, %s left", "nas.array.after": "Failed drives it would survive: %s",
    "nas.level.raid0": "RAID 0", "nas.level.raid1": "RAID 1", "nas.level.raid5": "RAID 5", "nas.level.raid6": "RAID 6", "nas.level.raid10": "RAID 10",
    "nas.schedule.off": "Schedule: Off", "nas.schedule.hourly": "Schedule: Hourly", "nas.schedule.daily": "Schedule: Daily",
    "nas.target": "To: %s", "nas.target.none": "To: none", "nas.backup.now": "Back Up Now", "nas.backup.restore": "Restore",
    "nas.backup.restore.tip": "Brings back only what has been lost", "nas.backup.none": "No backups",
    "nas.backup.row": "%s, %s min ago", "nas.backup.working": "Tape in progress: %s",
    "nas.no_power": "There is no power", "nas.no_target": "Choose a target in this network", "nas.no_room": "The target has no room for it",
    "nas.busy": "A tape is still in progress", "nas.unreadable": "Some drives cannot be read, so no backup was made", "nas.nothing": "There is nothing to back up",
    "nas.no_backup": "That backup is not there", "nas.nothing_lost": "Nothing that is listed has been lost",
    "nas.level_not_here": "This NAS does not offer that level", "nas.need_drives": "That level needs a different number of drives",
    "nas.drive_unfit": "Only empty, working drives can be used", "nas.no_array": "Make an array first", "nas.not_empty": "Take the items out before removing the array",
    "nas.confirm": "Press again to remove the array",
    "nas.warn_drive": "The drive in bay %s of %s has failed", "nas.warn_array": "An array in %s has gone offline",
    "tape.backups": "Backups held: %s", "tape.capacity": "%s of %s used", "tape.off": "Connect a power cable",
    "bench.empty": "Put in a broken part", "bench.working": "Repairing", "bench.no_need": "This item needs no repair",
    "bench.materials": "Add the materials", "bench.blocked": "Take the finished item out", "bench.no_power": "Connect a power cable",
    "bench.needs": "Needs",
}.items():
    text(f"siliconics.{key}", value)
