"""Port plates, cards, modules, the fabricator, the config stick and the cable cover."""
from lib import MOD, block, item, shaped, shapeless, text
from relief import block as machine


item("port_plate", "Port Plate", hint="Cables make one where they meet a block. Use a card on it, or an empty hand to open it")
item("blank_card", "Blank Card")
for name, label, hint in (
        ("item_card", "Item Card", "Moves items between the block of a plate and the network"),
        ("fluid_card", "Fluid Card", "Moves fluids between the block of a plate and the network"),
        ("power_card", "Power Card", "Moves energy between blocks that have a power cable"),
        ("redstone_card", "Redstone Card", "Sends a redstone signal to other plates with the same signal number"),
        ("machine_card", "Machine Card", "Holds recipe sticks and feeds the machine for craft jobs"),
        ("world_card", "World Card", "Breaks, places, uses or watches the block or liquid in front")):
    item(name, label, hint=hint)
item("speed_module", "Speed Module", hint="Goes in a card. A busy card runs more often")
item("stack_module", "Stack Module", hint="Goes in a card. It moves more in one run")
item("fuzzy_module", "Fuzzy Module", hint="Goes in a card. Lets the filter ignore damage and names")
item("extra_filter_module", "Extra Filter Module", hint="Goes in a card. Adds nine filter slots, or room for nine more recipe sticks in a machine card")
item("card_holder", "Card Holder", hint="Carries cards, modules and recipe sticks. They show beside every plate you open")
item("config_stick", "Config Stick", hint="Sneak and use on a plate to copy it, then use on another plate")
item("cable_cover", "Cable Cover", hint="Hold a full block in the other hand and use on a cable to hide it")
block("fabricator", "Fabricator", machine("fabricator_front"), facing="horizontal")

# Workshop tier.
shaped("port_plate", ["iwi", " r "], {"i": "minecraft:iron_ingot", "w": "copper_wire", "r": "rj45_plug"}, 4)
shaped("blank_card", [" n ", "iri"], {"n": "network_chip", "r": "rj45_plug", "i": "minecraft:iron_nugget"}, 2)
shapeless("item_card", ["blank_card", "minecraft:hopper"])
shapeless("fluid_card", ["blank_card", "minecraft:bucket"])
shapeless("power_card", ["blank_card", "minecraft:redstone_block", "minecraft:copper_ingot"])
shapeless("redstone_card", ["blank_card", "minecraft:comparator"])
shapeless("world_card", ["blank_card", "minecraft:dispenser", "minecraft:iron_pickaxe"])
shaped("speed_module", ["rsr", " c "], {"r": "minecraft:redstone", "s": "minecraft:sugar", "c": "chip_basic"})
shaped("stack_module", ["qhq", " c "], {"q": "minecraft:quartz", "h": "minecraft:chest", "c": "chip_basic"})
shaped("fuzzy_module", ["qwq", " c "], {"q": "minecraft:quartz", "w": "#minecraft:wool", "c": "chip_basic"})
shaped("extra_filter_module", ["qpq", " c "], {"q": "minecraft:quartz", "p": "minecraft:paper", "c": "chip_basic"})
shaped("config_stick", [" r", "c ", "w "], {"r": "minecraft:redstone", "c": "chip_basic", "w": "copper_wire"})
shaped("card_holder", ["lil", "lbl", "lll"], {"l": "minecraft:leather", "i": "minecraft:iron_ingot", "b": "blank_card"})
shaped("cable_cover", ["n n", " s ", "n n"], {"n": "minecraft:iron_nugget", "s": "minecraft:stick"}, 8)

# Workstation tier.
shapeless("machine_card", ["blank_card", "minecraft:crafting_table", "chip_advanced"])
shaped("fabricator", ["igi", "ctc", "igi"], {"i": "minecraft:iron_ingot", "g": "minecraft:gold_ingot", "c": "chip_advanced", "t": "minecraft:crafting_table"})

for mode, words in {"import": "Import", "export": "Export", "stock": "Stock", "store": "Store", "sense": "Sense",
                    "send": "Send", "receive": "Receive", "break": "Break", "place": "Place", "use": "Use",
                    "access": "Access"}.items():
    text(f"siliconics.mode.{mode}", words)

for key, value in {
    "card.channel": "Signal %s",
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
    "machine.eject": "Eject: %s",
    "machine.eject.off": "Off",
    "machine.eject.tip": "Pushes finished items into the block on this side. Click for the next side",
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
    "config_stick.copied": "Settings copied",
    "config_stick.pasted": "Settings applied",
    "config_stick.blank": "There is nothing copied for this yet",
    "config_stick.one_card": "Hold a single card to set it up",
    "config_stick.missing": "You are missing some cards, modules or sticks",
    "cover.needs_block": "Hold a full block in your other hand",
    "cover.taken": "This cable is already covered",
}.items():
    text(f"siliconics.{key}", value)
