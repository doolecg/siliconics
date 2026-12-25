"""Port plates, cards, modules, the fabricator, the memory reader, the config stick and the cable cover."""
import models_extra as E
from lib import MOD, block, boxes, item, item_model, model, shaped, shapeless, text
from relief import block as machine


item("port_plate", "Port Plate", hint="Cables make one where they meet a block. Use a card on it, or an empty hand to open it")
item("blank_card", "Blank Card")
for name, label, hint in (
        ("item_card", "Item Card", "Moves items between the block of a plate and the network"),
        ("fluid_card", "Fluid Card", "Moves fluids between the block of a plate and the network"),
        ("power_card", "Power Card", "Moves energy between blocks that have a power cable"),
        ("advanced_power_card", "Advanced Power Card", "Moves energy like a power card, but thirteen times as much"),
        ("redstone_card", "Redstone Card", "Sends a redstone signal to other plates with the same signal number"),
        ("machine_card", "Machine Card", "Holds recipe sticks and feeds the machine for craft jobs"),
        ("world_card", "World Card", "Breaks, places, uses or watches the block or liquid in front")):
    item(name, label, hint=hint)
item("speed_module", "Speed Module", hint="Goes in a card or a machine. It works faster")
item("efficiency_module", "Efficiency Module", hint="Goes in a machine. The same work costs a quarter less energy")
item("stack_module", "Stack Module", hint="Goes in a card. It moves more in one run")
item("fuzzy_module", "Fuzzy Module", hint="Goes in a card. Lets the filter ignore damage and names")
item("extra_filter_module", "Extra Filter Module", hint="Goes in a card. Adds nine filter slots, or room for nine more recipe sticks in a machine card")
item("list_filter", "List Filter", hint="Goes in an item, fluid or world card, or in a terminal. Names up to 27 things. Use it to set it up")
item("advanced_filter", "Advanced Filter", hint="Goes in an item, fluid or world card, or in a terminal. Names things, tags and whole mods. Use it to set it up")
item("card_holder", "Card Holder", hint="Carries cards, modules and recipe sticks. They show beside every plate you open")
item("config_stick", "Config Stick", hint="Sneak and use on a plate to copy it, then use on another plate")
text(f"item.{MOD}.cable_cover", "Cable Cover")
text(f"item.{MOD}.cable_cover.hint", "Place it in a wall or use it on a cable, then use a full block on it. Cables go through")
model("block/cable_cover", boxes(E.cable_cover()))
item_model("cable_cover", {"type": "minecraft:model", "model": f"{MOD}:block/cable_cover"})
block("fabricator", "Fabricator", machine("fabricator_front"), on=machine("fabricator_front"), facing="horizontal")
block("memory_reader", "Memory Reader", machine("memory_reader_front", side="memory_reader_side", top="memory_reader_top"),
      on=machine("memory_reader_front_on", side="memory_reader_side", top="memory_reader_top"), facing="horizontal")

# Workshop tier.
shaped("port_plate", ["iwi", " r "], {"i": "minecraft:iron_ingot", "w": "#c:wires/copper", "r": "rj45_plug"}, 4)
shaped("blank_card", [" n ", "iri"], {"n": "network_chip", "r": "rj45_plug", "i": "minecraft:iron_nugget"}, 2)
shapeless("item_card", ["blank_card", "minecraft:hopper"])
shapeless("fluid_card", ["blank_card", "minecraft:bucket"])
shapeless("power_card", ["blank_card", "minecraft:redstone_block", "minecraft:copper_ingot"])
shaped("advanced_power_card", ["cec", "rpr", "cnc"], {"c": "minecraft:copper_block", "e": "chip_elite", "r": "minecraft:redstone_block", "p": "power_card", "n": "minecraft:netherite_scrap"})
shapeless("redstone_card", ["blank_card", "minecraft:comparator"])
shapeless("world_card", ["blank_card", "minecraft:dispenser", "minecraft:iron_pickaxe"])
shaped("speed_module", ["rsr", " c "], {"r": "minecraft:redstone", "s": "minecraft:sugar", "c": "chip_basic"})
shaped("efficiency_module", ["rgr", " c "], {"r": "minecraft:redstone", "g": "minecraft:glowstone_dust", "c": "chip_basic"})
shaped("stack_module", ["qhq", " c "], {"q": "minecraft:quartz", "h": "minecraft:chest", "c": "chip_basic"})
shaped("fuzzy_module", ["qwq", " c "], {"q": "minecraft:quartz", "w": "#minecraft:wool", "c": "chip_basic"})
shaped("extra_filter_module", ["qpq", " c "], {"q": "minecraft:quartz", "p": "minecraft:paper", "c": "chip_basic"})
shaped("list_filter", ["pqp", "qeq", "pqp"], {"p": "minecraft:paper", "q": "minecraft:quartz", "e": "extra_filter_module"})
shaped("advanced_filter", [" n ", "cfc", " n "], {"n": "network_chip", "c": "chip_advanced", "f": "list_filter"})
shaped("config_stick", [" r", "c ", "w "], {"r": "minecraft:redstone", "c": "chip_basic", "w": "#c:wires/copper"})
shaped("card_holder", ["lil", "lbl", "lll"], {"l": "minecraft:leather", "i": "minecraft:iron_ingot", "b": "blank_card"})
shaped("cable_cover", ["n n", " s ", "n n"], {"n": "minecraft:iron_nugget", "s": "minecraft:stick"}, 8)

shaped("memory_reader", ["ini", "rcr", "iii"], {"i": "minecraft:iron_ingot", "n": "network_chip", "r": "minecraft:redstone", "c": "chip_basic"})

# Workstation tier.
shapeless("machine_card", ["blank_card", "minecraft:crafting_table", "chip_advanced"])
shaped("fabricator", ["igi", "ctc", "igi"], {"i": "minecraft:iron_ingot", "g": "minecraft:gold_ingot", "c": "chip_advanced", "t": "minecraft:crafting_table"})

for mode, words in {"import": "Import", "export": "Export", "stock": "Stock", "store": "Store", "sense": "Sense",
                    "send": "Send", "receive": "Receive", "break": "Break", "place": "Place", "use": "Use",
                    "access": "Access"}.items():
    text(f"siliconics.mode.{mode}", words)

for key, value in {
    "card.channel": "Signal %s",
    "card.power": "Moves up to %s FE a tick",
    "card.configure": "Use it in the air or sneak and use it to set it up",
    "plate.sight.block": "Sees: block", "plate.sight.block.tip": "Full signal while there is a block or liquid that the filter lets through",
    "plate.sight.level": "Sees: comparator", "plate.sight.level.tip": "Gives what a comparator would read from the block",
    "plate.sight.grown": "Sees: full grown", "plate.sight.grown.tip": "Full signal while the crop in front is ripe",
    "plate.sight.change": "Sees: change", "plate.sight.change.tip": "A short pulse each time the block changes",
    "plate.sight.creatures": "Sees: creatures", "plate.sight.creatures.tip": "One step of signal for each creature in front, up to 15",
    "plate.sight.players": "Sees: players", "plate.sight.players.tip": "One step of signal for each player in front, up to 15",
    "plate.sight.items": "Sees: dropped items", "plate.sight.items.tip": "One step of signal for each item lying in front, up to 15",
    "plate.line": "%s: %s",
    "plate.full": "There is no free card slot",
    "plate.fit_card": "Put a card in a slot",
    "plate.allow": "Only these",
    "plate.deny": "All but these",
    "plate.kind_only": "Kind only",
    "plate.set_filter": "Set up filter", "plate.set_filter.one": "Filter %s",
    "filter.kind_only.tip": "Ignore damage and names", "filter.hint": "Item, #tag or @mod", "filter.add": "Add", "filter.allow": "Allow", "filter.not": "Not",
    "filter.allow.tip": "Lets this through", "filter.not.tip": "Keeps this out, whatever the other lines say", "filter.remove": "Take this line out",
    "filter.rule": "Not wins over Allow", "filter.unknown": "There is no such thing", "filter.count": "%s of %s", "filter.items": "%s items", "filter.fluids": "%s fluids", "filter.item": "item", "filter.fluid": "fluid", "filter.chemical": "chemical", "filter.tag": "tag", "filter.mod": "mod",
    "filter.this_item": "this item", "filter.this_fluid": "the fluid in it", "filter.this_chemical": "the chemical in it", "filter.example": "Click with an item to choose from its name, its tags and its mod",
    "filter.empty": "Put an item in the slot, or type a name. #c:ingots stands for a tag and @minecraft for a whole mod.", "filter.not_line": "Not %s", "filter.more": "and %s more",
    "plate.kind_only.tip": "Ignore damage and names. Needs a fuzzy module",
    "plate.page": "Page %s/%s",
    "plate.maker": "Machine group",
    "plate.blocking.off": "No blocking",
    "plate.blocking.off.tip": "Sends as much as the machine has room for",
    "plate.blocking.ingredients": "Block: inputs",
    "plate.blocking.ingredients.tip": "Sends only when the machine holds none of its ingredients",
    "plate.blocking.empty": "Block: empty",
    "plate.blocking.empty.tip": "Sends only when the coloured sides hold nothing at all",
    "plate.blocking.results": "Block: results",
    "plate.blocking.results.tip": "Sends one set, then waits until its results are back",
    "plate.blocking.pulse": "Block: pulse",
    "plate.blocking.pulse.tip": "Sends one set each time a redstone signal comes on",
    "plate.push": "Push in: on",
    "plate.push.tip": "The card puts ingredients in at the blue sides",
    "plate.push.off": "Push in: off",
    "plate.push.off.tip": "The card only handles results. Another card has to send the ingredients",
    "plate.pull.jobs": "Pull out: jobs",
    "plate.pull.jobs.tip": "Takes results from the orange sides when a craft job waits for them",
    "plate.pull.always": "Pull out: all",
    "plate.pull.always.tip": "Takes everything finished from the orange sides, also without a job",
    "plate.pull.never": "Pull out: off",
    "plate.pull.never.tip": "The machine has to push its results into this plate. Turn on its auto eject for the side the plate is on",
    "plate.use.off": "Not used",
    "plate.use.in": "Blue: goes into the block",
    "plate.use.out": "Orange: comes out of the block",
    "plate.use.both": "Purple: in and out",
    "plate.side.here": "The plate is on this side",
    "plate.host": "Name for jobs", "plate.host.hint": "furnace1",
    "plate.letter.up": "T",
    "plate.letter.down": "B",
    "plate.letter.north": "N",
    "plate.letter.south": "S",
    "plate.letter.west": "W",
    "plate.letter.east": "E",
    "plate.more": "More",
    "plate.back": "Back",
    "plate.filter.tip": "Click with an item to set a sample",
    "plate.amount.items": "%s items",
    "plate.amount.fluid": "%s mB",
    "plate.amount.power": "%s FE",
    "plate.priority": "Priority %s",
    "plate.order": "Order",
    "plate.order.first": "First one",
    "plate.order.first.tip": "Stays with the first sample or block until it can move no more there",
    "plate.order.round": "In turn",
    "plate.order.round.tip": "Goes round all samples, and round all blocks of the same priority",
    "plate.order.random": "Random",
    "plate.order.random.tip": "Picks a sample, or a block of the same priority, by chance",
    "card_holder.title": "Holder",
    "card_holder.holds": "Holds %s things",
    "sides": "Sides", "sides.tip": "What the machine does with items at each of its sides", "sides.side": "%s: %s",
    "sides.top": "Top", "sides.bottom": "Bottom", "sides.front": "Front", "sides.back": "Back", "sides.left": "Left", "sides.right": "Right",
    "sides.mode.none": "None", "sides.mode.none.tip": "Does nothing by itself. Pipes, hoppers and cards may use this side",
    "sides.mode.in": "In", "sides.mode.in.tip": "Takes what it can use from the block there. Nothing goes out",
    "sides.mode.out": "Out", "sides.mode.out.tip": "Puts what it has made into the block there. Nothing goes in",
    "sides.mode.both": "In and out", "sides.mode.both.tip": "Takes what it can use and puts back what it has made",
    "sides.click": "Click for the next, right-click for the one before", "sides.reset": "Shift-click sets every side to none",
    "plate.side": "Block side",
    "plate.side.own": "Plate side",
    "plate.side.down": "Bottom",
    "plate.side.up": "Top",
    "plate.side.north": "North",
    "plate.side.south": "South",
    "plate.side.west": "West",
    "plate.side.east": "East",
    "plate.redstone": "Redstone",
    "plate.redstone.ignored": "Ignored",
    "plate.redstone.needs": "Runs with signal",
    "plate.redstone.stops": "Stops with signal",
    "plate.channel.label": "Channel",
    "plate.channel": "Channel: %s",
    "plate.channel.any": "All",
    "plate.channel.any.tip": "Works with every channel",
    "plate.channel.tip": "Only meets cards and switch ports of the same channel. It is VLAN %s",
    "plate.tab.all": "All",
    "plate.tab.all.tip": "Cards here use every cable",
    "plate.tab": "%s to %s",
    "plate.tab.tip": "Cards here only use this cable",
    "plate.tab.cut": "Removed cable",
    "plate.tab.cut.tip": "Its cards wait here until you take them out",
    "plate.tab.far": "a place that is not loaded",
    "plate.tab.empty": "No card in this slot",
    "plate.in_hand": "Set up in hand",
    "plate.in_hand.more": "Sets up %s cards at once",
    "plate.modules": "Modules",
    "plate.modules.one": "Hold a single card to fit modules",
    "plate.sticks.one": "Hold a single card to fit sticks",
    "plate.light.ok": "Working",
    "plate.light.waiting": "Waiting for something to move",
    "plate.light.cut": "No cable reaches this plate",
    "light.card": "Card",
    "notice.drive": "While you were away, a drive failed in %s at %s %s %s (%s).",
    "notice.bay": "While you were away, the drive in bay %s of %s at %s %s %s (%s) failed.",
    "notice.array": "While you were away, an array of %s at %s %s %s (%s) went offline.",
    "plate.line.why": "%s: %s",
    "plate.why.worked": "Working",
    "plate.why.nothing": "Nothing to move",
    "plate.why.filter": "Its filter lets nothing through",
    "plate.why.target_full": "Nowhere to put it: the target is full",
    "plate.why.link_full": "The cable between is full",
    "plate.why.no_route": "No cable joins the two",
    "plate.why.no_block": "No block it can use in front of the plate",
    "plate.why.no_right": "The owner may not do this here",
    "plate.why.no_power": "No energy to take, or no room for it",
    "plate.why.slow": "The network is too slow, so it skipped a turn",
    "plate.why.paused": "Held off by its redstone setting",
    "fabricator.sticks": "Recipes",
    "fabricator.current": "Current", "fabricator.done": "%s of %s", "fabricator.order": "For order: %s %s", "fabricator.times": "%s for each",
    "fabricator.state.working": "Crafting", "fabricator.state.idle": "Waiting for an order", "fabricator.state.no_network": "It is not on a network",
    "fabricator.old_sticks": "%s recipe sticks from before the update are inside. They move to storage once a drive has room",
    "fabricator.amount": "Amount", "fabricator.start": "Start", "fabricator.stop": "Stop", "fabricator.step.tip": "One craft more or less. With shift, 16",
    "fabricator.stick.tip": "Put in a stick with a crafting recipe", "fabricator.no_stick": "No stick", "fabricator.makes": "Makes",
    "fabricator.planning": "Planning", "fabricator.running": "In work", "fabricator.changed": "Try again", "fabricator.failed": "No way found", "fabricator.short": "Not enough",
    "fabricator.missing": "Missing", "fabricator.missing.line": "%s %s", "fabricator.missing.rest": "and %s more",
    "fabricator.missing.more": "Put these in storage, or install a recipe for them",
    "memory_reader.install": "Install", "memory_reader.install.tip": "Copies the recipes to the drives of the network. You keep the sticks",
    "memory_reader.installed": "Installed recipes", "memory_reader.machine": "%s, %s", "memory_reader.connected": "Connected",
    "memory_reader.new": "Ready to install: %s", "memory_reader.all": "All of them are installed", "memory_reader.empty": "Put in written sticks",
    "memory_reader.no_room": "The drives have no room", "memory_reader.no_drive": "The network has no drive",
    "memory_reader.search": "Search by name", "memory_reader.none": "No recipes yet", "memory_reader.not_found": "Nothing found", "memory_reader.remove": "Remove from the drives", "memory_reader.sure": "Click again to remove",
    "upgrades": "Module slots", "upgrades.takes": "Speed and efficiency modules", "upgrades.takes_speed": "Speed modules",
    "upgrades.speed": "Speed: %s times", "upgrades.energy": "Energy for the same work: %s",
    "config_stick.copied": "Settings copied",
    "config_stick.pasted": "Settings applied",
    "config_stick.blank": "There is nothing copied for this yet",
    "config_stick.one_card": "Hold a single card to set it up",
    "config_stick.missing": "You are missing some cards, modules or sticks",
    "cover.taken": "Take the conduit off this cable first",
}.items():
    text(f"siliconics.{key}", value)
