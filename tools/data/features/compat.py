"""What other mods read: common tags, the Curios slot, the tag Sable looks at, and the texts of the JEI pages."""
from lib import MOD, raw, tag, text

# Common tags, so that other mods take these parts in their recipes. Wafers take any mod's silicon in turn.
tag("item", "c:silicon", "silicon")
tag("item", "c:wires/copper", "copper_wire")
tag("item", "c:wires", "#c:wires/copper")
for tier in ("basic", "advanced", "elite"):
    tag("item", f"c:circuits/{tier}", f"chip_{tier}")
    tag("item", "c:circuits", f"#c:circuits/{tier}")

# Curios: the portable terminal and the card holder go on the belt. The slot only exists if some mod asks for it.
tag("item", "curios:belt", "portable_terminal", "card_holder")
raw(f"data/{MOD}/curios/entities/portable_terminal.json", {"entities": ["player"], "slots": ["belt"]})

# Sable, which moves the ships of Create Aeronautics, takes the data out of these before it removes them. Without this each
# machine would drop its contents at the old place as well as carry them to the new one. A game test keeps the list complete.
HOLDS = ("cable", "server_rack", "dish", "entangled_link", "cryostat", "fabricator", "memory_reader", "tower_case", "lithography", "generator", "nas_4", "nas_8", "nas_12",
             "tape_library", "recovery_bench", "clean_controller", "matter_condenser", "scanner", "replicator", "terminal", "crafting_terminal", "pattern_terminal", "job_monitor", "warning_monitor",
             "switch_8", "switch_24", "router", "repeater", "power_injector", "wall_socket", "battery_bank", "capacitor", "fluid_tank", "quantum_port", "world_loader", "quantum_sensor", "advanced_battery_bank")
tag("block", "sable:silent_assembly_removal", *HOLDS)
# Pipe Connector digs its pipes round these instead of through them. A hole in a clean room or in a quantum computer stops it.
tag("block", "pipe_connector:unbreakable_blocks", *HOLDS, "clean_wall", "clean_glass", "clean_door", "clean_filter", "quantum_casing", "quantum_glass", "quantum_plate", "world_edge")
raw(f"data/{MOD}/tags/block/cover_with_data.json", {"values": [
    {"id": block, "required": False}
    for block in ("framedblocks:framed_cube", "enderio:painted_glowstone", "enderio:painted_redstone_block", "enderio:painted_crafting_table", "enderio:painted_sand", "copycats:copycat_block")
]})

# Cable Facades puts its facades only on what is named here.
tag("block", "cable_facades:supports_facade", "cable")

for key, value in {
    "recovery": "Recovery", "recovery.chance": "%s%% chance",
    "info.generator": "Burns any furnace fuel and gives FE to power cables and to machines that touch it.",
    "info.matter_condenser": "Breaks items down into matter pellets, which the replicator builds from.",
    "info.scanner": "Reads an item and writes what it is made of to a scan chip.",
    "info.replicator": "Builds the item on a scan chip from matter pellets and FE. It has to stand in a clean room.",
    "info.world_loader": "Takes what stands on a pad of quantum plates on to a world disk, and puts it back. A quantum computer runs the world while it is on the disk.",
    "info.ore_disk": "In a world loader it covers the pad with ore again and again. Each block of ore costs FE.",
    "info.fluid_disk": "Use it on a spring of water or lava to set it. In a world loader it fills the lowest layer of the pad with that fluid.",
    "info.quantum_sensor": "Maps ores, open space and ruins in the land round it, with qubits of a quantum computer on its network.",
    "info.growth_disk": "In a world loader it makes the plants on the pad grow faster. Each extra growth turn costs FE.",
    "info.jump_disk": "Use it on the world loader of another pad to set it. In a world loader it sends players who stand on the pad to that other pad.",
    "info.mob_disk": "Use it on a mob to set it. In a world loader it makes mobs of that kind on the pad, even with nobody near.",
}.items(): text(f"jei.siliconics.{key}", value)

for key, value in {
    "rate": "This computer has used its Siliconics calls for this tick.",
    "unavailable": "The Siliconics network is offline or the placer cannot view it.",
    "permission": "The placer lacks the required network right.",
    "count": "The count must be positive.",
    "pending": "This computer already has four Siliconics craft requests waiting.",
    "page": "The page must be a positive number within range.",
    "resource": "Expected a resource ID such as minecraft:stone or fluid:minecraft:water.",
    "target": "The target must be a connected inventory or tank of the matching kind.",
    "help": "There is no help for that Siliconics method.",
    "help.methods": "getNetwork, listDevices, getLinkLoad, list, count, getCapacity, pushTo, pullFrom, craftable, plan, craft, jobs, cancel, help",
    "help.getNetwork": "getNetwork() gives the network ID and device count.",
    "help.listDevices": "listDevices([page]) lists device IDs, kinds and roles.",
    "help.getLinkLoad": "getLinkLoad([page]) gives the recent load of the data links at this device.",
    "help.list": "list([filter], [page]) lists indexed resources whose IDs contain the filter.",
    "help.count": "count(name) counts a resource with no extra data.",
    "help.getCapacity": "getCapacity() gives used and total KB and the number of indexed resource types.",
    "help.pushTo": "pushTo(target, name, count) sends items or fluid to a connected peripheral.",
    "help.pullFrom": "pullFrom(target, name, count) takes items or fluid from a connected peripheral.",
    "help.craftable": "craftable([filter], [page]) lists resources with recipes.",
    "help.plan": "plan(name, count) asks for a craft plan and returns a request ID.",
    "help.craft": "craft(name, count) asks for a plan and starts it if possible. It returns a request ID.",
    "help.jobs": "jobs([page]) lists running craft jobs.",
    "help.cancel": "cancel(id) cancels a craft job by ID.",
    "help.help": "help([method]) shows the list of methods or the syntax for one method.",
}.items(): text(f"siliconics.cc.{key}", value)
