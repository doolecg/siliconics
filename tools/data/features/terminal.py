"""Terminals, the job and warning monitors and the view filter card."""
import models as M
from lib import MOD, TURNS, block, blockstate, boxes, item, item_model, model, ref, self_loot, shaped, shapeless, tag, text

for name, label, screen in (("terminal", "Terminal", "screen_grid"), ("crafting_terminal", "Crafting Terminal", "screen_craft"), ("pattern_terminal", "Pattern Terminal", "screen_pattern")):
    block(name, label, M.monitor("dark"), on=M.monitor(screen), facing="horizontal", item_parts=M.monitor(screen))
block("job_monitor", "Job Monitor", M.monitor("dark"), on=M.monitor("screen_stats"), facing="horizontal", item_parts=M.monitor("screen_stats"))

# Its screen shows how bad things are, so it has a model for each.
text(f"block.{MOD}.warning_monitor", "Warning Monitor")
self_loot("warning_monitor")
tag("block", "minecraft:mineable/pickaxe", "warning_monitor")
variants = {}
model("block/warning_monitor", boxes(M.monitor("dark")))
for alarm, screen in (("none", "screen_calm"), ("warning", "screen_warning"), ("fault", "screen_fault")):
    model(f"block/warning_monitor_{alarm}", boxes(M.monitor(screen)))
    for side, turn in TURNS.items():
        variants[f"alarm={alarm},facing={side},lit=true"] = ref(f"block/warning_monitor_{alarm}", **turn)
        variants[f"alarm={alarm},facing={side},lit=false"] = ref("block/warning_monitor", **turn)
blockstate("warning_monitor", {"variants": variants})
item_model("warning_monitor", {"type": "minecraft:model", "model": f"{MOD}:block/warning_monitor_warning"})

# The wall forms are parts of a cable, so only their items need a model.
for name, label, screen in (("wall_terminal", "Wall Terminal", "terminal_panel"), ("crafting_wall_terminal", "Crafting Wall Terminal", "crafting_panel"),
                            ("pattern_wall_terminal", "Pattern Wall Terminal", "pattern_panel")):
    model(f"item/{name}", boxes([M.b(1, 15, 0, 2, {"north": screen, "*": "plate1"}, glow=("north",))]))
    item_model(name, {"type": "minecraft:model", "model": f"{MOD}:item/{name}"})
    text(f"item.{MOD}.{name}", label)

item("view_filter_card", "View Filter Card")
item("unknown_item", "Unknown Item")
# Drawn by the client from the chemical it stands for.
model("item/chemical", {"parent": "minecraft:builtin/entity", "gui_light": "front"})
item_model("chemical", {"type": "minecraft:model", "model": f"{MOD}:item/chemical"})
text(f"item.{MOD}.chemical", "Chemical")

# Desktop tier for the terminal, workstation tier for crafting and jobs. The wall and block forms change into each other.
shaped("terminal", ["igi", "dcd", "iwi"], {"i": "minecraft:iron_ingot", "g": "minecraft:glass_pane", "d": "minecraft:diamond", "c": "chip_basic", "w": "#c:wires/copper"})
shaped("crafting_terminal", ["gbg", "ata", "gwg"], {"g": "minecraft:gold_ingot", "b": "minecraft:crafting_table", "a": "chip_advanced", "t": "terminal", "w": "#c:wires/copper"})
shaped("pattern_terminal", ["grg", "ata", "gwg"], {"g": "minecraft:gold_ingot", "r": "recipe_stick", "a": "chip_advanced", "t": "terminal", "w": "#c:wires/copper"})
shaped("warning_monitor", ["ppp", "rar", " i "], {"p": "minecraft:glass_pane", "r": "minecraft:redstone_lamp", "a": "chip_basic", "i": "minecraft:iron_ingot"})
shaped("job_monitor", ["ppp", "gag", " i "], {"p": "minecraft:glass_pane", "g": "minecraft:gold_ingot", "a": "chip_advanced", "i": "minecraft:iron_ingot"})
for block_form, wall_form in (("terminal", "wall_terminal"), ("crafting_terminal", "crafting_wall_terminal"), ("pattern_terminal", "pattern_wall_terminal")):
    shapeless(wall_form, [block_form])
    shapeless(block_form, [wall_form], name=f"{block_form}_from_wall")
shapeless("view_filter_card", ["blank_card", "minecraft:paper"])

for key, value in {
    "device.terminal": "Terminal", "device.crafting_terminal": "Crafting Terminal", "device.pattern_terminal": "Pattern Terminal", "device.job_monitor": "Job Monitor", "device.warning_monitor": "Warning Monitor",
    "view_card.blank": "Holds no samples. Use it to set them",
    "terminal.title": "Terminal", "terminal.crafting": "Crafting Terminal", "terminal.search": "Search by name, @mod or #tag",
    "terminal.sort.name": "Sorted by name", "terminal.sort.count": "Sorted by count", "terminal.sort.mod": "Sorted by mod",
    "terminal.direction": "Change the sort direction", "terminal.view": "Change what is shown", "terminal.height": "Change the grid height",
    "terminal.view.all": "Showing all stored and craftable things", "terminal.view.stored": "Showing what is stored", "terminal.view.craftable": "Showing what can be crafted",
    "terminal.jei": "JEI", "terminal.jei.on": "The search box follows JEI", "terminal.jei.off": "The search box is separate from JEI",
    "terminal.clear_network": "Move the grid to storage", "terminal.clear_inventory": "Move the grid to your inventory",
    "terminal.pattern": "Pattern Terminal", "terminal.clear_draft": "Clear the recipe", "terminal.file": "File name",
    "terminal.write": "Save", "terminal.write.tip": "Saves this recipe as a file",
    "terminal.to.stick": "To: Stick", "terminal.to.drives": "To: Drives", "terminal.to.both": "To: Both",
    "terminal.to.tip": "Where the file goes. Fabricators and machine cards use files on drives without a stick",
    "terminal.note.saved": "Saved %s", "terminal.note.no_stick": "Put in a blank stick", "terminal.note.no_room": "No drive has room",
    "terminal.note.no_recipe": "That makes nothing", "terminal.note.no_maker": "Name the machine",
    "terminal.files": "Recipes on this network", "terminal.files.drives": "Network drives", "terminal.files.none": "No recipes yet. Save one in a pattern terminal",
    "terminal.files.open": "Open", "terminal.files.delete": "Delete", "terminal.files.sure": "Sure?",
    "terminal.place": "%s in %s",
    "terminal.down.no_computer": "No computer is running on this network", "terminal.down.no_network": "Connect a cable with power",
    "terminal.mode.craft": "Crafting", "terminal.mode.process": "Processing", "terminal.mode.tip": "Switch between crafting and processing recipes",
    "terminal.maker": "Machine name", "terminal.outputs": "Outputs", "terminal.craft_mark": "Craft", "terminal.stored": "Stored: %s", "terminal.can_craft": "Can be crafted",
    "terminal.disk": "%s of %s disk used", "terminal.disk.none": "There are no drives. What you see is in blocks with a Store card", "terminal.mem": "%s of %s memory in use", "terminal.speed": "Working at %s speed", "terminal.devices": "Devices: %s",
    "terminal.raid.none": "No RAID array", "terminal.raid.healthy": "RAID is healthy. Arrays: %s",
    "terminal.raid.degraded": "An array needs attention. Arrays: %s", "terminal.raid.offline": "An array is offline. Arrays: %s",
    "terminal.jobs": "Crafting jobs",
    "storage.fill": "Fill first: %s", "storage.take": "Empty first: %s",
    "storage.fill.tip": "New items go to the highest number first",
    "storage.take.tip": "Items are taken from the highest number first",
    "storage.other": "Click to change: %s",
    "warning.none": "Nothing is wrong", "warning.network": "The network", "warning.at": "%s at %s, %s, %s",
    "warning.no_power": "Has no power", "warning.low_power": "Gets too little power", "warning.no_drives": "There are no drives on the network",
    "warning.full": "The drives are %s full", "warning.job": "%s: %s", "warning.busy": "The link to %s is full",
    "warning.bay_worn": "The drive in bay %s is worn", "warning.bay_foreign": "The drive in bay %s belongs elsewhere",
    "light.mem": "Memory", "drawer.speed": "Speed",
    "craft.amount": "How many to craft", "craft.plan": "Crafting plan: %s x %s", "craft.working": "Working out the plan", "terminal.unknown_item": "Unknown item %s", "terminal.unknown_fluid": "Unknown fluid %s", "terminal.unknown_chemical": "Unknown chemical %s",
    "terminal.unknown_mod": "The mod \"%s\" is missing or no longer has this. It is kept, and comes back when the mod does.",
    "terminal.unknown_data": "Some of its data is from a mod that is missing. It is kept, and comes back when the mod does.",
    "unknown_item.back": "Put it into storage to get the item back.",
    "craft.failed": "Planning failed. See the server log.",
    "craft.stock_changed": "Stock changed, so this is a new plan", "craft.too_large": "This request is too large to plan",
    "craft.available": "Available", "craft.to_craft": "To craft", "craft.missing": "Missing", "craft.hardware": "%s of RAM, about %s s",
    "craft.ram": "Needs %s of RAM with %s free", "craft.cpu": "%s operations a tick", "craft.batch": "%s copies of a step at once",
    "craft.cancel": "Cancel", "craft.next": "Next", "craft.start": "Start",
    "jobs.none": "No jobs", "jobs.what": "%s x %s", "jobs.cancel": "Cancel", "jobs.close": "Close",
    "jobs.state.crafting": "Crafting with %2$s of RAM", "jobs.state.batching": "Crafting in batches with %2$s of RAM",
    "jobs.state.waiting_for_machine": "Waiting for %1$s", "jobs.state.storage_full": "Storage is full",
    "jobs.state.slow_cpu": "Slowed by the CPU", "jobs.state.slow_ram": "Slowed by memory", "jobs.state.no_fabricator": "There is no fabricator", "jobs.state.fabricators_busy": "All fabricators are busy",
    "problem.short_computer": "Add a computer", "problem.short_cpu": "Add a faster CPU", "problem.short_ram": "Add more memory",
    "problem.short_power": "Add more power", "problem.short_cooling": "Fit a better cooler",
    "jei.not_crafting": "Only crafting and pattern terminals take recipes", "jei.use_pattern": "Only a pattern terminal takes this recipe", "jei.missing": "Some items are missing",
}.items(): text(f"siliconics.{key}", value)
