"""Words for the sounds, the overlay and the settings screen."""
from lib import MOD, text

# ---------------------------------------------------------------- subtitles
SUBTITLES = {
    "fan_loop": "Fan whirrs", "server_loop": "Server fans roar", "drive_loop": "Hard drive spins",
    "cleanroom_loop": "Air filters hum", "cryostat_loop": "Cryostat pumps", "generator_loop": "Generator runs",
    "drive_seek": "Hard drive ticks", "drive_fail": "Hard drive fails",
    "drive_spin_up": "Hard drive spins up", "drive_spin_down": "Hard drive spins down", "tape": "Tape winds",
    "lithography": "Lithography machine steps", "power_on": "Power button clicks", "power_off": "Machine powers down",
    "boot": "Computer beeps and boots", "alert": "Alarm sounds", "plug": "Cable plugs in", "unplug": "Cable comes loose",
    "crimp": "Crimper squeezes", "type": "Key clicks", "door": "Clean door seals", "dish": "Dish motor turns",
    "quantum_link": "Entangled link connects", "detail_drive": "Hard drive clicks softly",
    "detail_relay": "Relay ticks", "detail_coil": "Coil hums", "quantum_loop": "Quantum computer hums",
    "compute_loop": "Computer murmurs", "qubit_loop": "Qubits chime softly", "power_loop": "Battery bank hums",
    "plate_data": "Port plate sends", "seat": "Part clicks into place", "beep": "Order accepted", "boop": "Order refused",
    "chime": "Order finished", "capacitor_loop": "Capacitor whines", "laser_loop": "Laser flashes", "scanner_loop": "Scanner sweeps",
    "replicator_loop": "Laser welds", "condenser_loop": "Condenser presses", "fabricator_loop": "Robot arms turn",
    "reader_loop": "Memory reader reads", "bench_loop": "Recovery bench tests", "loader_loop": "World loader resounds",
    "sensor_loop": "Quantum sensor pings", "link_loop": "Entangled link shimmers", "antenna_loop": "Dish antenna receives",
    "library_loop": "Tape reels turn", "switch_loop": "Switch bleeps", "nas_loop": "NAS hums",
}
for name, words in SUBTITLES.items():
    text(f"{MOD}.subtitle.{name}", words)

# ---------------------------------------------------------------- the overlay
for key, words in {
    "unknown_device": "An unknown device",
    "cable.coloured": "%s, %s",
    "cable.open": "Neither end is plugged in",
    "cable.one_end": "Plugged into %s at one end",
    "cable.ends": "Joins %s and %s",
    "cable.more_ends": "Joins %s, %s and %s more",
    "speed": "%s Gb",
    "more": "And %s more",
    "off": "Switched off",
    "running": "Running",
    "temperature": "Temperature %s °C",
    "nas.none": "No array made",
    "nas.healthy": "%s is healthy",
    "nas.degraded": "%s has lost a drive",
    "nas.rebuilding": "%s is rebuilding",
    "generator.fuel": "%s of the fuel left",
    "generator.idle": "Not burning fuel",
    "progress": "%s done",
    "qubits": "Qubits ready: %s",
    "socket.joined": "On the network and the power of the computer that runs this world",
    "socket.cable": "On the network of its cable",
    "socket.apart": "Not on a network. Store this world and run it, or connect a cable",
    "link.joined": "Joined to the other link",
    "link.join_waiting": "Waiting for the other link",
    "link.standing": "Standing in for %s",
    "link.stand_waiting": "Waiting for the target block",
}.items():
    text(f"{MOD}.overlay.{key}", words)
text(f"config.jade.plugin_{MOD}.lines", "Siliconics details")

# ---------------------------------------------------------------- the settings screen
SECTIONS = {
    "cards": ("Cards", "How much automation cards move and how often they run."),
    "tasks": ("Jobs", "The jobs of computers."),
    "cleanroom": ("Clean room", "Air cleaning, room checks and power use."),
    "computer": ("Computers", "Heat, speed and the work a computer does."),
    "crafting": ("Crafting", "How fast fabricators work."),
    "cryostat": ("Cryostat", "Power use and the time it takes to cool."),
    "display": ("Item displays", "Power use and how far away they are drawn."),
    "comms": ("Messages", "Mail and signals between computers: who may send them, how many, and the log."),
    "quantum": ("Quantum computer", "What it takes to start one and what it gives."),
    "pocket": ("Stored worlds", "The size of worlds on disks and what they cost."),
    "pad": ("Pads", "What the disks of a world loader do on a pad, and what it costs."),
    "jump": ("Jump pads", "Pads that send players to another pad."),
    "energy": ("Energy stores", "What battery banks and capacitors hold and how fast they fill."),
    "tank": ("Fluid tanks", "What fluid tanks hold and how fast the network fills them."),
    "generator": ("Generator", "Power made and stored."),
    "link": ("Entangled links", "Reach and speed of entangled links."),
    "guide": ("Guidebook", "Who gets the guidebook."),
    "lithography": ("Lithography", "Power drawn and stored."),
    "matter": ("Matter machines", "Costs of crushing, scanning and copying items."),
    "nas": ("Storage and backups", "NAS units, tape libraries and the recovery bench."),
    "network": ("Networks", "Link speed, the network map and server load."),
    "plate": ("Port plates", "What a port plate passes to its block."),
    "portable": ("Portable terminal", "Battery size, power use and charging."),
    "power": ("Power", "Watts drawn by machines and carried by cables."),
    "qpu": ("Quantum processors", "The cost of mending a damaged processor."),
    "rack": ("Server racks", "Rack batteries and fan units."),
    "radio": ("Radio links", "Weather and loaded chunks."),
    "security": ("Security", "Rights, block protection and break-ins."),
    "sensor": ("Quantum sensor", "How far it reaches, what it costs and what it shows."),
    "sound": ("Sound", "Volumes of the machines, beside the game's own block volume."),
    "storage": ("Drives", "Drive wear and failure."),
    "terminal": ("Terminals", "Power use, crafting limits and how the grid looks."),
    "updates": ("Updates", "Whether the mod asks CurseForge for newer versions."),
    "wifi": ("Wi-Fi", "Access point range and power use."),
}
for section, (title, about) in SECTIONS.items():
    text(f"{MOD}.configuration.{section}", title)
    text(f"{MOD}.configuration.{section}.tooltip", about)
text(f"{MOD}.configuration.title", "Siliconics settings")
for file, title in (("synced", "World settings"), ("client", "Your settings")):
    text(f"{MOD}.configuration.section.{MOD}.{file}.toml", title)
    text(f"{MOD}.configuration.section.{MOD}.{file}.toml.title", title)


def option(path, title, about):
    text(f"{MOD}.config.{path}", title)
    text(f"{MOD}.config.{path}.tooltip", about)


option("cards.itemsPerRun", "Items per run", "Items a card with four modules moves in one run. With fewer modules it moves 64, 32, 8 or 1 parts in 96 of that.")
option("cards.fluidPerRun", "Fluid per run", "Thousandths of a bucket a fluid card with four modules moves in one run. With fewer modules it moves 64, 32, 8 or 1 parts in 96 of that.")
option("tasks.itemsPerTick", "Items per tick", "Items a job moves in one tick at most.")
option("cards.fluidPerMove", "Fluid per move", "Thousandths of a bucket that jobs, world ports and machine cards move where they would move one item.")
option("cards.powerPerTick", "Power card limit", "FE a power card with four modules moves each tick. With fewer modules it moves 64, 32, 8 or 1 parts in 96 of that.")
option("cards.advancedPowerPerTick", "Advanced power card limit", "FE an advanced power card with four modules moves each tick. With fewer modules it moves 64, 32, 8 or 1 parts in 96 of that.")
option("cards.ticksPerSpeedModule", "Ticks per speed module", "Ticks each speed module takes off the wait between two runs of a busy world card or machine card.")
option("cards.busyTicks", "Busy card wait", "Ticks between two runs of a card that has work.")
option("cards.idleTicks", "Idle card wait", "Ticks between two runs of a card that has found no work for a while.")
option("plate.feedFePerTick", "Plate power feed", "FE per tick a port plate gives its block from a power cable.")

option("cleanroom.required", "Cleanliness needed", "Cleanliness that quantum work needs, out of 100.")
option("cleanroom.risePerSecond", "Cleaning speed", "Cleanliness gained each second while the filters run and nothing is wrong.")
option("cleanroom.openSealPerSecond", "Loss through a gap", "Cleanliness lost each second while a wall is missing or a door is open.")
option("cleanroom.noPowerPerSecond", "Loss without power", "Cleanliness lost each second while the filters have too little power.")
option("cleanroom.unsuitedPerSecond", "Loss from unsuited players", "Cleanliness lost each second for each player inside without a clean suit.")
option("cleanroom.controllerWatts", "Controller power", "Watts the clean room controller draws.")
option("cleanroom.filterWatts", "Filter power", "Watts each filter block draws.")
option("cleanroom.checkTicks", "Ticks between checks", "Ticks between two checks of a room that has not changed.")
option("cleanroom.blocksPerTick", "Blocks checked per tick", "Blocks a clean room controller reads each tick while it checks a room.")

option("computer.operationsPerCoreGhz", "Operations per core and GHz", "CPU operations per tick for each core and GHz.")
option("computer.mbPerItemType", "RAM per item type", "RAM in MB for each different item in the network.")
option("computer.mbPerPlan", "RAM per craft job", "RAM in MB for each craft job.")
option("computer.mbPerPlanStep", "RAM per recipe", "RAM in MB for each different recipe in a craft job.")
option("computer.operationsPerCardMove", "Operations per card move", "CPU operations for each item a card moves.")
option("computer.operationsPerCraftStep", "Operations per craft step", "CPU operations for each recipe run.")
option("computer.boostMost", "Most speed from spare CPU", "How many times its normal speed a craft job may go on CPU time that nothing else needs.")
option("crafting.fabricatorTicks", "Ticks per craft", "Ticks a fabricator without speed modules takes for one craft. 0 crafts at once, as fast as the computers allow.")
option("quantum.craftOperationsPerQubit", "Crafting per free qubit", "Operations per tick that each free qubit of a running quantum computer adds to craft jobs.")
option("computer.caseCoolingWatts", "Case cooling", "Heat a case gives off without a cooler, in watts.")
option("computer.roomCelsius", "Room temperature", "Temperature of a computer that is off.")
option("computer.minimumSpeed", "Lowest speed", "Work never drops below this part of full speed.")
option("computer.noComputerSpeed", "Speed without a computer", "Speed of cards on a network without a computer.")
option("computer.throttleFromCelsius", "Throttling starts at", "A CPU slows down above this temperature.")
option("computer.throttleFullCelsius", "Throttling is full at", "A CPU is slowest at this temperature. It must be above the temperature where throttling starts.")
option("computer.throttledSpeed", "Throttled speed", "Speed of a CPU that is slowed as far as it goes.")
option("computer.operationsPerJob", "Operations per craft job", "CPU operations per tick that one craft job uses at full speed. A craft step costs 20.")

option("power.computerIdleShare", "Idle computer draw", "Part of its full power that a computer draws when it has nothing to do.")
option("power.switch8Watts", "8-port switch power", "Watts an 8-port switch draws.")
option("power.switch24Watts", "24-port switch power", "Watts a 24-port switch draws.")
option("power.switch48Watts", "48-port switch power", "Watts a 48-port switch draws.")
option("power.routerWatts", "Router power", "Watts a router draws.")
option("power.injectorWatts", "Power injector output", "Watts a power injector can add to copper cable.")
option("power.copperWatts", "Copper cable limit", "Watts one copper data run can carry.")
option("power.wattsPerFe", "Watts per FE", "Watts given by 1 FE per tick.")

option("radio.rainFactor", "Speed in rain", "Share of its speed that a radio link keeps while it rains at either dish.")
option("radio.thunderFactor", "Speed in a storm", "Share of its speed that a radio link keeps in a thunderstorm.")
option("radio.relaysPerPlayer", "Relays per player", "Relay computers that may keep chunks loaded for each player.")
option("link.maxDistance", "Longest link", "Largest distance in blocks between an entangled link or a jump pad and its target. 0 sets no limit.")
option("link.otherDimensions", "Links across dimensions", "Whether entangled links and jump pads may reach into other dimensions.")
option("link.gbPerQubit", "Speed per qubit", "Speed in Gb that each qubit gives to two networks joined by entangled links.")

option("comms.mode", "Who may send messages", "Who may send messages between computers. OPERATORS lets only them and their computers send, and everyone can still read. OFF hides the Comms program and stops all messages, and keeps mail and contacts.")
option("comms.signalsBetweenOwners", "Signals between owners", "Whether a computer may start jobs on a computer of another player. That player still has to allow it.")
option("comms.mailLength", "Longest mail", "Most characters in one mail.")
option("comms.inboxSize", "Inbox size", "Mails each computer keeps.")
option("comms.sendsPerMinute", "Messages per computer", "Messages one computer may send in a minute.")
option("comms.sendsPerMinuteOwner", "Messages per owner", "Messages all computers of one owner may send in a minute.")
option("comms.log", "Log of messages", "Whether the server writes every message to logs/siliconics-comms.log. The Comms program tells players when it does.")

option("network.mapBusyShare", "Slow link mark", "Share of its speed from which the network map marks a link as slow.")
option("network.itemsPerGb", "Items per Gb", "Items per tick that 1 Gb of link speed carries.")
option("network.tickBudgetMs", "Time budget per network", "Milliseconds per tick one network may use. Work beyond it waits for the next tick.")
option("network.totalBudgetMs", "Time budget for all networks", "Milliseconds per tick that all networks together may use. They share it equally, and work beyond it waits for the next tick.")

option("lithography.buffer", "Power stored", "FE the lithography machine holds.")
option("lithography.intake", "Power drawn", "Most FE each tick the lithography machine draws from a power cable.")
option("generator.output", "Power made", "FE the generator makes each tick while it burns fuel.")
option("generator.buffer", "Generator storage", "FE the generator holds.")

option("nas.watts", "NAS power", "Watts a NAS draws without its drives.")
option("nas.tapeLibraryWatts", "Tape library power", "Watts a tape library draws.")
option("nas.snapshotsKept", "Backups kept", "Backups of one NAS that a target keeps before it replaces the oldest.")
option("nas.hourlyTicks", "Hourly backup ticks", "Ticks between hourly backups. 1,000 is one hour of game time.")
option("nas.dailyTicks", "Daily backup ticks", "Ticks between daily backups. 24,000 is one day of game time.")
option("nas.tapeTerabytes", "Tape size", "Space on one backup tape, in TB.")
option("nas.tapeItemsPerTick", "Tape speed", "Items a tape library writes or reads each tick.")
option("nas.benchFePerTick", "Bench power use", "Energy a working recovery bench uses each tick.")
option("nas.benchFeIntake", "Bench power drawn", "Most energy a recovery bench draws from a power cable each tick.")

option("storage.driveFailure", "Drive failure", "OFF: drives never fail. RECOVERABLE: a failed drive keeps its items until it is repaired. PERMANENT: the items are lost, apart from a part the recovery bench can save.")
option("storage.salvageFraction", "Salvage share", "Part of each lost item type the recovery bench can save when failure is permanent.")
option("storage.wornBelow", "Worn below", "A drive shows as worn below this health.")
option("storage.rebuildStress", "Rebuild wear", "Extra wear on the other RAID 5 drives during a rebuild.")

option("cryostat.watts", "Cryostat power", "Watts a cryostat draws while it holds a QPU or a quantum drive.")
option("cryostat.coolSeconds", "Seconds to cool", "Seconds a cryostat takes to cool from room temperature.")
option("cryostat.warmSeconds", "Seconds to warm", "Seconds a cryostat takes to warm up again.")
option("cryostat.coldKelvin", "Working temperature", "The cryostat works at this temperature in kelvin and below.")
option("qpu.repairFe", "Repair power", "FE the lithography machine uses to mend a damaged QPU.")
option("qpu.repairTicks", "Repair time", "Ticks a QPU repair takes with enough power.")

option("matter.itemsPerPellet", "Items per pellet", "Items the matter condenser crushes into one pellet.")
option("matter.scanItems", "Items per scan", "Items a scanner uses up to write one scan chip.")
for rarity, words in (("common", "Common"), ("uncommon", "Uncommon"), ("rare", "Rare"), ("epic", "Epic")):
    some = "an " if rarity in ("uncommon", "epic") else "a "
    option(f"matter.{rarity}Pellets", f"{words} item pellets", f"Pellets to make {some}{rarity} item.")
    option(f"matter.{rarity}Fe", f"{words} item power", f"FE to make {some}{rarity} item.")
option("matter.condenserFePerItem", "Condenser power", "FE the matter condenser uses for each item.")
option("matter.scannerFe", "Scan power", "FE a scanner uses to write one chip.")
option("matter.scannerFePerTick", "Scanner intake", "FE a scanner can use each tick.")
option("matter.replicatorFePerTick", "Replicator intake", "FE a replicator can use each tick.")

option("security.operatorsMayManage", "Operators may manage", "Server operators may open and change the rights screen of any network.")
option("security.protectBlocks", "Protect blocks", "Only players with the right to rewire may break cables and devices of a network that has an owner.")
option("security.hacking", "Allow break-ins", "Players may break into each other's networks with an intrusion kit.")
option("security.hackSeconds", "Break-in time", "Seconds a break-in takes before it connects.")
option("security.hackSecondsPerFirewallTier", "Time per firewall tier", "Extra seconds a break-in takes for each firewall tier of the network.")
option("security.takeSeconds", "Seconds between takes", "Seconds between two stacks taken from one network.")
option("security.slowSeconds", "Slowdown length", "Seconds a slowdown lasts.")
option("security.slowWaitSeconds", "Slowdown pause", "Seconds after a slowdown before the same network can be slowed again.")
option("security.slowFactor", "Slowdown speed", "The share of its speed a slowed network keeps.")
option("security.onlyWhileOwnerOnline", "Only while owner online", "A network can be broken into only while its owner or a member of their team is online.")
option("security.hackRange", "Break-in range", "Blocks a player may be from the kit or access point before the break-in ends.")

option("sound.fans", "Fan volume", "Volume of fans in computers, switches and storage.")
option("sound.drives", "Drive volume", "Volume of hard drives and tapes.")
option("sound.machines", "Machine volume", "Volume of generators, factory machines and dishes.")
option("sound.alerts", "Alert volume", "Volume of alarms about failed drives and lost cooling.")
option("sound.interface", "Interface volume", "Volume of buttons and keys in screens.")
option("sound.loops", "Hums heard at once", "Most different hums that are heard at once. Blocks with the same hum are heard as one, from the nearest of them.")
option("sound.silent", "Silence", "Play none of the sounds of this mod.")
text("key.siliconics.silence", "Silence the machines")

option("updates.check", "Tell me about updates", "Ask CurseForge for a newer version when the game starts, and say so in chat when you join a world.")
option("updates.server", "Server update check", "Ask CurseForge for a newer version when a dedicated server starts, and say so in its log.")
text(f"{MOD}.update.out", "Siliconics %s is out. You have %s.")
text(f"{MOD}.update.get", "Get it on CurseForge")
for key, words in {"sound": "Sound", "sound.on": "Machine sounds are on", "sound.off": "Machine sounds are off", "sound.tip": "Click to switch. Other players hear no change"}.items():
    text(f"{MOD}.{key}", words)

option("terminal.watts", "Terminal power", "Watts that a terminal or a job monitor draws.")
option("terminal.maxCraftAmount", "Largest craft request", "Most of one item that a player can ask to have crafted at once.")
option("terminal.height", "Grid height", "Height of the terminal grid: 0 short, 1 tall, 2 full.")
option("terminal.sort", "Sort order", "Terminal sort order: 0 name, 1 count, 2 mod.")
option("terminal.descending", "Reverse order", "1 to sort the terminal from last to first.")
option("terminal.view", "Items shown", "Terminal view: 0 all, 1 stored, 2 craftable.")
option("terminal.jeiSync", "Share the JEI search", "Keep the terminal search box and the JEI search box the same.")

option("storage.saveSeconds", "Seconds between saves", "Seconds between writes of drives that changed, so that a crash loses no more than it does of chests.")
option("storage.journal", "Journal of moves", "Write every move between a drive and a block of the world to a journal in the same tick, so that a server that is killed comes back with drives that match its chests.")
option("quantum.startFe", "Starting burst", "FE a quantum computer takes from its capacitor in one burst to start.")
option("quantum.qubitFactor", "Qubit factor", "How many times the qubits of its QPU a running quantum computer gives.")
option("quantum.coolantTank", "Coolant tank", "Water a quantum computer holds as its coolant, in thousandths of a bucket.")
option("quantum.coolantToCool", "Coolant to cool down", "Water a quantum computer uses to cool down from room temperature, in thousandths of a bucket.")
option("quantum.coolantPerSecond", "Coolant while cold", "Water a quantum computer uses each second to stay cold, in thousandths of a bucket.")
option("pocket.portItemsPerTick", "World port speed", "Items a world port moves in one tick at most. For fluids it is this many times the amount a fluid card moves.")
option("pocket.maxHeight", "Greatest height", "Most blocks a stored world is tall.")
option("pocket.blocksPerQubit", "Blocks per qubit", "Blocks of space one qubit can run.")
option("pocket.ramMbPerBlock", "Memory per block", "MB of memory each block of space takes from the network while its world runs.")
option("pocket.stopSeconds", "Seconds after a stop", "Seconds a player inside a world has left once it stops.")
option("pocket.keepLoaded", "Keep the computer loaded", "A quantum computer that runs a world keeps its own chunk and the eight around it loaded.")
option("pocket.baseFe", "Energy per move", "FE it takes to store a world or to load it again, whatever its size.")
option("pocket.fePerBlock", "Energy per moved block", "FE more for each block in it.")
option("pocket.runFePerBlock", "Running energy", "FE each block of space takes every tick while its world runs.")
option("pocket.loaderFe", "Loader capacity", "FE a world loader holds.")
option("pocket.loaderFePerTick", "Loader charging rate", "FE a world loader takes from a cable each tick.")
option("pad.oreFe", "Energy per ore", "FE a world loader spends on each block of ore.")
option("pad.fluidFe", "Energy per bucket", "FE a world loader spends on each bucket of fluid.")
option("pad.seconds", "Seconds between fillings", "Least seconds between two fillings of a pad.")
option("pad.mostQubits", "Most qubits of a disk", "Most qubits one disk for a pad can be set to.")
option("pad.qubitsPerGrowth", "Qubits per growing speed", "Qubits that add the usual growing speed once more.")
option("pad.growthFe", "Energy per growth turn", "FE a world loader spends on each extra growth turn of a plant.")
option("pad.qubitsPerMob", "Qubits per mob", "Qubits for each mob a mob pad makes in one round.")
option("pad.mobFePerHealth", "Energy per mob health", "FE a world loader spends on a mob for each point of its health.")
option("pad.mostMobs", "Most mobs alive", "Living mobs of one world loader, which makes no more until there are fewer. 0 turns mob pads off.")
option("jump.on", "Jump pads", "Whether jump pads work.")
option("jump.qubits", "Jump pad qubits", "Qubits a jump pad holds while it is ready.")
option("jump.fe", "Energy per jump", "FE for each jump from a pad.")
option("jump.waitTicks", "Time on a jump pad", "Ticks a player has to stand on a jump pad.")
option("pad.qubitsPerWeight", "Qubits per ore weight", "Qubits that add the own weight of a favoured ore once more.")
option("sensor.mostChunks", "Greatest range", "Chunks a quantum sensor reaches in every direction at most. 0 turns it off.")
option("sensor.qubitsPerChunk", "Qubits per chunk of range", "Qubits a quantum sensor holds for each chunk of its range while it scans.")
option("sensor.fePerChunk", "Energy per chunk", "FE a quantum sensor spends on each chunk it reads.")
option("sensor.slicesPerTick", "Scanning speed", "Parts of a chunk, 16 blocks high each, that a quantum sensor reads in one tick.")
option("sensor.openSpace", "Show open space", "Whether a quantum sensor shows open space, among it rooms that players have dug.")
option("energy.bankFe", "Battery bank capacity", "FE one battery bank holds.")
option("energy.bankBlockFePerTick", "Battery bank rate", "FE one battery bank takes in and gives out each tick at most. Banks that join add theirs up.")
option("energy.advancedBankFe", "Advanced battery bank capacity", "FE one advanced battery bank holds.")
option("energy.advancedBankBlockFePerTick", "Advanced battery bank rate", "FE one advanced battery bank takes in and gives out each tick at most. Banks that join add theirs up.")
option("energy.capacitorFe", "Capacitor capacity", "FE one capacitor holds.")
option("tank.capacity", "Tank capacity", "Thousandths of a bucket one tank holds.")
option("tank.bucketsPerTick", "Tank speed", "Buckets the network moves into or out of a set of joined tanks each tick.")
option("energy.capacitorFePerTick", "Capacitor charging rate", "FE a capacitor takes from a power cable each tick. It can give all it holds at once.")
option("rack.batteryFe", "Rack battery capacity", "Energy a rack battery holds, in FE. The standard value runs a rack that draws 6,000 W for about a minute.")
option("rack.batteryChargeWatts", "Rack battery charging", "Watts a rack battery takes while it charges.")
option("rack.fanCoolingWatts", "Fan unit cooling", "Heat each running fan unit takes from every computer in the rack, in watts.")
option("power.fanUnitWatts", "Fan unit power", "Watts a fan unit draws.")
option("power.powerStripWatts", "Power strip power", "Watts a power strip draws.")
option("wifi.range", "Access point range", "Blocks an access point reaches in every direction.")
option("wifi.rangePerModule", "Range per module", "Blocks of range that each range module adds.")
option("wifi.modules", "Range modules", "Range modules that one access point takes.")
option("wifi.watts", "Access point power", "Watts that an access point draws.")
option("display.watts", "Item display power", "Watts that an item display draws.")
option("display.distance", "Item display distance", "Blocks up to which item displays are drawn.")
option("terminal.needsComputer", "Terminals need a computer", "Whether a terminal only works while a computer runs on its network.")
option("portable.capacity", "Portable terminal capacity", "FE that a portable terminal holds.")
option("portable.energyPerTick", "Portable terminal use", "FE that a portable terminal uses each tick while its screen is open.")
option("portable.chargePerTick", "Charging over Wi-Fi", "FE that a powered access point gives a portable terminal in its range each tick.")
option("portable.remoteQubits", "Qubits out of range", "Qubits an open portable terminal out of Wi-Fi range holds.")
option("portable.remoteKeepLoaded", "Keep the quantum computer loaded", "A quantum computer that portable terminals reach from anywhere keeps its own chunk and the eight around it loaded.")
option("guide.giveOnJoin", "Guidebook for new players", "Give every new player a guidebook the first time they join.")
option("practice.titleButton", "Guide button", "Show the button for the guide world on the title screen.")
