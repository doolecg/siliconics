# Siliconics for pack makers

This page is for the Minecraft 1.12.2 version. Settings are in `config/siliconics.cfg`. Changes to parts, machine recipes, costs and tags go in `config/siliconics/data`. The settings marked Server are sent to every player who joins, and each player keeps their own for the ones marked Client.

## Expert preset

For a new instance, copy [the expert preset](presets/expert/siliconics.cfg) into `config/` before the game or server starts. On an existing server, change the same keys in the file that is there. Missing keys take their usual defaults.

The preset lowers the starter generator to 20 FE per tick and raises cryostat draw to 8,000 W, startup charge to 4,000,000 FE, coolant use to 10 mB per second, world RAM to 16 MB per block and QPU repairs to 256,000 FE. Keep capacitor capacity at least as high as startup charge. The preset leaves transfer and crafting rates at their usual values.

A running server notices a changed file within a few seconds. It then uses the new `network.itemsPerGb`, the simulation figures for computers and cards, and the settings for drive failure, salvage, worn health and RAID rebuilds. Capacity already built into a device may need the device to be loaded again or a restart. Files in `config/siliconics/data` are read when the game starts.

## Data files

Minecraft 1.12.2 has no data packs. Siliconics reads the `data` folder of one from `config/siliconics/data`, laid out as in newer versions. Give the same files to the server and to every player.

- The namespace and path of a file set its ID. `config/siliconics/data/example/siliconics/part/chips/edge_cpu.json` has the ID `example:chips/edge_cpu`.
- To change an entry of Siliconics, use its namespace and path, such as `config/siliconics/data/siliconics/siliconics/part/cpu_dual.json`.
- To take an entry out, let the file hold `{}`.
- A file that cannot be read is left out and named in the log.

| Path under `config/siliconics/data` | Fields |
|---|---|
| `<namespace>/siliconics/part/<item path>.json` | Required `type` and `stats`, with optional `tier` defaulting to 1. The file ID must match the registered item ID. Tier ranges from 0 to 100. Stats are numbers between 0 and 10¹⁵. |
| `<namespace>/siliconics/matter_cost/<name>.json` | Required `item` (item ID or `#namespace:tag`), `pellets` and `fe` for making one item. Use positive whole numbers for the costs. A direct item match wins over tags. Of matching tags, the highest FE cost wins. Items without an override use the settings for their rarity. |
| `<namespace>/siliconics/pad_ore/<name>.json` | Required `block` (block ID or `#namespace:tag`) and integer `weight` from 1 to 1,000,000. The ore disk chooses among entries by weight, then picks a member of a selected tag uniformly. Missing blocks and empty tags are skipped. |

### Part statistics

| Type | Stats used |
|---|---|
| `board` | `watts`, `slots.cpu`, `slots.ram`, `slots.cooler`, `slots.psu`, `slots.gpu`, `slots.nic`, `slots.radio`, `slots.drive` (SATA), `slots.m2`. GPU, NIC and radio cards share PCIe positions. |
| `cpu` | `cores`, `ghz`, `watts`. |
| `ram` | `gb` in decimal GB and `watts`. |
| `gpu` | `units` for parallel crafting, `watts`, `cooling` in watts. |
| `nic` | `ports`, `gbps`, `watts`. |
| `radio` | `range` in blocks, `link` in Gb per second, `watts`. |
| `psu` | `watts` is supply capacity. |
| `cooler` | `cooling` and `watts`. |
| `drive` | `gb`, `ops` (items per tick), `watts`, `hours` or `writes` for endurance. A positive `m2` selects an M.2 slot. A positive `cold` requires quantum cooling. Beside `stats`, `"source": {"fluid": "<id>"}` or `{"item": "<id>"}` makes a drive that stores nothing and gives that without end. |
| `qpu` | `qubits` is the rated qubit count. |

Parts must fit the board's slots and be at or below its tier. A drive with both endurance fields uses hours. A drive with neither does not wear.

### Example adding a CPU

1. Register an item named `example:edge_cpu` with a mod such as ContentTweaker, or in an addon. A part file describes an item that exists.
2. Save this as `config/siliconics/data/example/siliconics/part/edge_cpu.json`.

   ```json
   {
     "type": "cpu",
     "tier": 1,
     "stats": { "cores": 4, "ghz": 2.5, "watts": 50 }
   }
   ```

3. Give it a recipe with CraftTweaker, or another way to get it.

   ```zenscript
   recipes.addShapeless("edge_cpu", <example:edge_cpu>, [<siliconics:cpu_dual>, <siliconics:chip_advanced>]);
   ```

4. Start the game and fit the CPU in a starter motherboard. At the default simulation rate, it provides 100 raw operations per tick before power and temperature modifiers. With the starter cooler and the other starter parts it stays within their power and cooling budgets.

## Recipes

Crafting and smelting recipes are the game's own. Change them with CraftTweaker. Recipes for machines of Siliconics are files at `config/siliconics/data/<namespace>/recipe/<path>.json`. Those in the mod are at `data/siliconics/recipe/` in its jar.

| Type | Fields |
|---|---|
| `siliconics:lithography` | Required `input`, optionally `second`, each with `item` (an ingredient) and optional `count` from 1 to 64, default 1. `mask` is a registered item ID. `energy` is non-negative FE, `ticks` is positive, and `result` names the item, such as `{"id":"example:edge_cpu"}`. Set `clean: true` to require a clean room. |
| `siliconics:recovery` | Required `input` (an ingredient) and `materials` (up to three entries with `item` and optional `count` from 1 to 64, default 1). `ticks` defaults to 200 and ranges from 1 to 1,000,000. `results` lists item IDs as `item` and optional `weight` from 1 to 1,000,000, default 1. The bench picks one weighted result. An empty or omitted list repairs the input drive. |

An ingredient is written as in recipe files of the game: `{"item": "minecraft:gold_ingot"}`, or `{"type": "forge:ore_dict", "ore": "ingotCopper"}` for a name of the ore dictionary.

## Copper and refined alloy

Minecraft 1.12.2 has neither copper nor netherite.

- Recipes take any `ingotCopper` of the ore dictionary. Siliconics has an ore, an ingot and a block of its own. The ore generates only when no other mod registers `oreCopper`.
- Where newer versions use netherite, recipes take Refined Alloy. It is made from Alloy Scrap and gold, and the scrap from obsidian, blaze powder and gold.
- The same goes for other things that came later: a netherite block is a diamond block in a recipe, sculk is soul sand, a sculk shrieker is a note block and a sculk sensor a daylight detector.

## Scripts

CraftTweaker scripts can listen to a network.

```zenscript
mods.siliconics.Events.onJobFinished(function(e as mods.siliconics.Job) {
    print(e.amount ~ " " ~ e.resource);
});
```

| Event | What it passes |
|---|---|
| `onJobStarted`, `onJobFinished` | `mods.siliconics.Job` with `network`, `id`, `resource`, `amount` and `cancelled` |
| `onDriveFailed` | `mods.siliconics.Drive` with `network`, `dimension`, `x`, `y` and `z` |
| `onNetworkFaulted` | `mods.siliconics.Fault` with `network` and `what` |

## Other data

- **Loot.** The chests of ruins use the loot tables `siliconics:chests/office`, `server_room`, `radio_hut` and `buried_data_centre`. `siliconics:chests/broken_parts` adds salvage to some chests of the game. A world overrides them in its folder `data/loot_tables/siliconics/chests/`.
- **Ruins.** `config/siliconics/data/siliconics/ruins.json` changes where ruins generate. Copy an entry from `data/siliconics/ruins.json` in the jar. `biomes` holds biome IDs and names of Forge's biome types, and an empty list allows every biome. `spacing` and `separation` are in chunks. `{}` in place of an entry stops new ruins of that type.
- **Stored worlds** run in a dimension of their own, whose number is the setting `pocket.dimension`.

## Tags

Put tags at `config/siliconics/data/<namespace>/tags/<registry>/<path>.json`. Add members with `values`. Use `replace: true` to discard what the jar has.

Every name of the ore dictionary is also an item tag in the namespace `c`. `#c:ingotiron` is `ingotIron`, `#c:ingots/iron` is the same, and `#c:ingots` is every ingot. The families are `ingots`, `nuggets`, `ores`, `dusts`, `gems`, `plates`, `gears`, `rods`, `storage_blocks`, `dyes`, `logs` and `planks`.

| Registry | Tags |
|---|---|
| `block` | `siliconics:clean_wall` accepts blocks as clean-room boundaries, `siliconics:dirty` flags dirty room contents, `siliconics:not_linkable` prevents entangled links binding to blocks, `siliconics:not_storable` prevents moving blocks into pocket worlds, `siliconics:grows_on_pad` names the plants that a growth pad speeds up and `siliconics:not_sensed` hides ores from quantum sensors. |
| `entity_type` | `siliconics:not_on_pad` names mobs that no mob disk takes. |
| `worldgen/structure` | `siliconics:sensed` chooses the structures a quantum sensor shows. |
| `item` | `siliconics:not_makeable` excludes an item from matter processing. `siliconics:repairs_clean_suit` and `siliconics:repairs_qpu` define repair ingredients. |
| `fluid` | `siliconics:pad_fluids` controls the fluids available to fluid disks. |

Siliconics registers `wireCopper`, `itemSilicon`, `circuitBasic`, `circuitAdvanced`, `circuitElite`, `ingotCopper`, `oreCopper` and `blockCopper` in the ore dictionary.

## Settings reference

| Key | Setting | Side | Default | What it changes |
|---|---|---|---|---|
| `cards.advancedPowerPerTick` | Advanced power card limit | Server | `2000000` | FE an advanced power card with four modules moves each tick. With fewer modules it moves 64, 32, 8 or 1 parts in 96 of that. |
| `cards.busyTicks` | Busy card wait | Server | `5` | Ticks between two runs of a card that has work. |
| `cards.fluidPerMove` | Fluid per move | Server | `250` | Thousandths of a bucket that jobs, world ports and machine cards move where they would move one item. |
| `cards.fluidPerRun` | Fluid per run | Server | `12000` | Thousandths of a bucket a fluid card with four modules moves in one run. With fewer modules it moves 64, 32, 8 or 1 parts in 96 of that. |
| `cards.idleTicks` | Idle card wait | Server | `40` | Ticks between two runs of a card that has found no work for a while. |
| `cards.itemsPerRun` | Items per run | Server | `96` | Items a card with four modules moves in one run. With fewer modules it moves 64, 32, 8 or 1 parts in 96 of that. |
| `cards.powerPerTick` | Power card limit | Server | `153600` | FE a power card with four modules moves each tick. With fewer modules it moves 64, 32, 8 or 1 parts in 96 of that. |
| `cards.ticksPerSpeedModule` | Ticks per speed module | Server | `1` | Ticks each speed module takes off the wait between two runs of a busy world card or machine card. |
| `cleanroom.blocksPerTick` | Blocks checked per tick | Server | `512` | Blocks a clean room controller reads each tick while it checks a room. |
| `cleanroom.checkTicks` | Ticks between checks | Server | `100` | Ticks between two checks of a room that has not changed. |
| `cleanroom.controllerWatts` | Controller power | Server | `10` | Watts the clean room controller draws. |
| `cleanroom.filterWatts` | Filter power | Server | `20` | Watts each filter block draws. |
| `cleanroom.noPowerPerSecond` | Loss without power | Server | `2` | Cleanliness lost each second while the filters have too little power. |
| `cleanroom.openSealPerSecond` | Loss through a gap | Server | `5` | Cleanliness lost each second while a wall is missing or a door is open. |
| `cleanroom.required` | Cleanliness needed | Server | `90` | Cleanliness that quantum work needs, out of 100. |
| `cleanroom.risePerSecond` | Cleaning speed | Server | `1` | Cleanliness gained each second while the filters run and nothing is wrong. |
| `cleanroom.unsuitedPerSecond` | Loss from unsuited players | Server | `1` | Cleanliness lost each second for each player inside without a clean suit. |
| `comms.inboxSize` | Inbox size | Server | `100` | Mails each computer keeps. |
| `comms.log` | Log of messages | Server | `false` | Whether the server writes every message to logs/siliconics-comms.log. The Comms program tells players when it does. |
| `comms.mailLength` | Longest mail | Server | `256` | Most characters in one mail. |
| `comms.mode` | Who may send messages | Server | `EVERYONE` | Who may send messages between computers. OPERATORS lets only them and their computers send, and everyone can still read. OFF hides the Comms program and stops all messages, and keeps mail and contacts. |
| `comms.sendsPerMinute` | Messages per computer | Server | `60` | Messages one computer may send in a minute. |
| `comms.sendsPerMinuteOwner` | Messages per owner | Server | `240` | Messages all computers of one owner may send in a minute. |
| `comms.signalsBetweenOwners` | Signals between owners | Server | `true` | Whether a computer may start jobs on a computer of another player. That player still has to allow it. |
| `computer.boostMost` | Most speed from spare CPU | Server | `8.0` | How many times its normal speed a craft job may go on CPU time that nothing else needs. |
| `computer.caseCoolingWatts` | Case cooling | Server | `40.0` | Heat a case gives off without a cooler, in watts. |
| `computer.mbPerItemType` | RAM per item type | Server | `1` | RAM in MB for each different item in the network. |
| `computer.mbPerPlan` | RAM per craft job | Server | `64` | RAM in MB for each craft job. |
| `computer.mbPerPlanStep` | RAM per recipe | Server | `1` | RAM in MB for each different recipe in a craft job. |
| `computer.minimumSpeed` | Lowest speed | Server | `0.05` | Work never drops below this part of full speed. |
| `computer.noComputerSpeed` | Speed without a computer | Server | `0.10` | Speed of cards on a network without a computer. |
| `computer.operationsPerCardMove` | Operations per card move | Server | `1` | CPU operations for each item a card moves. |
| `computer.operationsPerCoreGhz` | Operations per core and GHz | Server | `10` | CPU operations per tick for each core and GHz. |
| `computer.operationsPerCraftStep` | Operations per craft step | Server | `20` | CPU operations for each recipe run. |
| `computer.operationsPerJob` | Operations per craft job | Server | `40.0` | CPU operations per tick that one craft job uses at full speed. A craft step costs 20. |
| `computer.roomCelsius` | Room temperature | Server | `21.0` | Temperature of a computer that is off. |
| `computer.throttleFromCelsius` | Throttling starts at | Server | `85` | A CPU slows down above this temperature. |
| `computer.throttleFullCelsius` | Throttling is full at | Server | `100` | A CPU is slowest at this temperature. It must be above the temperature where throttling starts. |
| `computer.throttledSpeed` | Throttled speed | Server | `0.25` | Speed of a CPU that is slowed as far as it goes. |
| `crafting.fabricatorTicks` | Ticks per craft | Server | `10` | Ticks a fabricator without speed modules takes for one craft. 0 crafts at once, as fast as the computers allow. |
| `cryostat.coldKelvin` | Working temperature | Server | `1.0` | The cryostat works at this temperature in kelvin and below. |
| `cryostat.coolSeconds` | Seconds to cool | Server | `60.0` | Seconds a cryostat takes to cool from room temperature. |
| `cryostat.warmSeconds` | Seconds to warm | Server | `120.0` | Seconds a cryostat takes to warm up again. |
| `cryostat.watts` | Cryostat power | Server | `2000.0` | Watts a cryostat draws while it holds a QPU or a quantum drive. |
| `display.distance` | Item display distance | Client | `24` | Blocks up to which item displays are drawn. |
| `display.watts` | Item display power | Server | `1.0` | Watts that an item display draws. |
| `energy.advancedBankBlockFePerTick` | Advanced battery bank rate | Server | `160000` | FE one advanced battery bank takes in and gives out each tick at most. Banks that join add theirs up. |
| `energy.advancedBankFe` | Advanced battery bank capacity | Server | `160000000` | FE one advanced battery bank holds. |
| `energy.bankBlockFePerTick` | Battery bank rate | Server | `20000` | FE one battery bank takes in and gives out each tick at most. Banks that join add theirs up. |
| `energy.bankFe` | Battery bank capacity | Server | `20000000` | FE one battery bank holds. |
| `energy.capacitorFe` | Capacitor capacity | Server | `4000000` | FE one capacitor holds. |
| `energy.capacitorFePerTick` | Capacitor charging rate | Server | `40000` | FE a capacitor takes from a power cable each tick. It can give all it holds at once. |
| `generator.buffer` | Generator storage | Server | `20000` | FE the generator holds. |
| `generator.output` | Power made | Server | `40` | FE the generator makes each tick while it burns fuel. |
| `guide.giveOnJoin` | Guidebook for new players | Server | `false` | Give every new player a guidebook the first time they join. |
| `jump.fe` | Energy per jump | Server | `100000` | FE for each jump from a pad. |
| `jump.glass` | Jump pads need glass | Server | `true` | Whether a jump pad needs Jump Glass all round it. |
| `jump.on` | Jump pads | Server | `true` | Whether jump pads work. |
| `jump.qubits` | Jump pad qubits | Server | `16` | Qubits a jump pad holds while it is ready. |
| `jump.waitTicks` | Time on a jump pad | Server | `40` | Ticks a player has to stand on a jump pad. |
| `link.gbPerQubit` | Speed per qubit | Server | `1.0` | Speed in Gb that each qubit gives to two networks joined by entangled links. |
| `link.maxDistance` | Longest link | Server | `0` | Largest distance in blocks between an entangled link or a jump pad and its target. 0 sets no limit. |
| `link.otherDimensions` | Links across dimensions | Server | `true` | Whether entangled links and jump pads may reach into other dimensions. |
| `lithography.buffer` | Power stored | Server | `10000` | FE the lithography machine holds. |
| `lithography.intake` | Power drawn | Server | `40` | Most FE each tick the lithography machine draws from a power cable. |
| `matter.commonFe` | Common item power | Server | `1000000` | FE to make a common item. |
| `matter.commonPellets` | Common item pellets | Server | `4` | Pellets to make a common item. |
| `matter.condenserFePerItem` | Condenser power | Server | `200` | FE the matter condenser uses for each item. |
| `matter.epicFe` | Epic item power | Server | `64000000` | FE to make an epic item. |
| `matter.epicPellets` | Epic item pellets | Server | `256` | Pellets to make an epic item. |
| `matter.itemsPerPellet` | Items per pellet | Server | `256` | Items the matter condenser crushes into one pellet. |
| `matter.rareFe` | Rare item power | Server | `16000000` | FE to make a rare item. |
| `matter.rarePellets` | Rare item pellets | Server | `64` | Pellets to make a rare item. |
| `matter.replicatorFePerTick` | Replicator intake | Server | `50000` | FE a replicator can use each tick. |
| `matter.scanItems` | Items per scan | Server | `64` | Items a scanner uses up to write one scan chip. |
| `matter.scannerFe` | Scan power | Server | `500000` | FE a scanner uses to write one chip. |
| `matter.scannerFePerTick` | Scanner intake | Server | `20000` | FE a scanner can use each tick. |
| `matter.uncommonFe` | Uncommon item power | Server | `4000000` | FE to make an uncommon item. |
| `matter.uncommonPellets` | Uncommon item pellets | Server | `16` | Pellets to make an uncommon item. |
| `nas.benchFeIntake` | Bench power drawn | Server | `40` | Most energy a recovery bench draws from a power cable each tick. |
| `nas.benchFePerTick` | Bench power use | Server | `4` | Energy a working recovery bench uses each tick. |
| `nas.dailyTicks` | Daily backup ticks | Server | `24000` | Ticks between daily backups. 24,000 is one day of game time. |
| `nas.hourlyTicks` | Hourly backup ticks | Server | `1000` | Ticks between hourly backups. 1,000 is one hour of game time. |
| `nas.snapshotsKept` | Backups kept | Server | `3` | Backups of one NAS that a target keeps before it replaces the oldest. |
| `nas.tapeItemsPerTick` | Tape speed | Server | `2` | Items a tape library writes or reads each tick. |
| `nas.tapeLibraryWatts` | Tape library power | Server | `30.0` | Watts a tape library draws. |
| `nas.tapeTerabytes` | Tape size | Server | `20.0` | Space on one backup tape, in TB. |
| `nas.watts` | NAS power | Server | `20.0` | Watts a NAS draws without its drives. |
| `network.itemsPerGb` | Items per Gb | Server | `16.0` | Items per tick that 1 Gb of link speed carries. |
| `network.mapBusyShare` | Slow link mark | Server | `0.8` | Share of its speed from which the network map marks a link as slow. |
| `network.tickBudgetMs` | Time budget per network | Server | `2.0` | Milliseconds per tick one network may use. Work beyond it waits for the next tick. |
| `network.totalBudgetMs` | Time budget for all networks | Server | `20.0` | Milliseconds per tick that all networks together may use. They share it equally, and work beyond it waits for the next tick. |
| `pad.fluidFe` | Energy per bucket | Server | `10000` | FE a world loader spends on each bucket of fluid. |
| `pad.growthFe` | Energy per growth turn | Server | `1000` | FE a world loader spends on each extra growth turn of a plant. |
| `pad.mobFePerHealth` | Energy per mob health | Server | `2000` | FE a world loader spends on a mob for each point of its health. |
| `pad.mostMobs` | Most mobs alive | Server | `32` | Living mobs of one world loader, which makes no more until there are fewer. 0 turns mob pads off. |
| `pad.mostQubits` | Most qubits of a disk | Server | `128` | Most qubits one disk for a pad can be set to. |
| `pad.oreFe` | Energy per ore | Server | `20000` | FE a world loader spends on each block of ore. |
| `pad.qubitsPerGrowth` | Qubits per growing speed | Server | `8` | Qubits that add the usual growing speed once more. |
| `pad.qubitsPerMob` | Qubits per mob | Server | `16` | Qubits for each mob a mob pad makes in one round. |
| `pad.qubitsPerWeight` | Qubits per ore weight | Server | `16` | Qubits that add the own weight of a favoured ore once more. |
| `pad.seconds` | Seconds between fillings | Server | `10` | Least seconds between two fillings of a pad. |
| `plate.feedFePerTick` | Plate power feed | Server | `1000` | FE per tick a port plate gives its block from a power cable. |
| `pocket.baseFe` | Energy per move | Server | `100000` | FE it takes to store a world or to load it again, whatever its size. |
| `pocket.blocksPerQubit` | Blocks per qubit | Server | `16` | Blocks of space one qubit can run. |
| `pocket.dimension` | Dimension number | Server | `4720` | The number of the dimension stored worlds run in. Change it only before a world is stored, and only if another mod has the same number. |
| `pocket.fePerBlock` | Energy per moved block | Server | `200` | FE more for each block in it. |
| `pocket.keepLoaded` | Keep the computer loaded | Server | `true` | A quantum computer that runs a world keeps its own chunk and the eight around it loaded. |
| `pocket.loaderFe` | Loader capacity | Server | `10000000` | FE a world loader holds. |
| `pocket.loaderFePerTick` | Loader charging rate | Server | `40000` | FE a world loader takes from a cable each tick. |
| `pocket.maxHeight` | Greatest height | Server | `16` | Most blocks a stored world is tall. |
| `pocket.portItemsPerTick` | World port speed | Server | `64` | Items a world port moves in one tick at most. For fluids it is this many times the amount a fluid card moves. |
| `pocket.ramMbPerBlock` | Memory per block | Server | `4.0` | MB of memory each block of space takes from the network while its world runs. |
| `pocket.runFePerBlock` | Running energy | Server | `2` | FE each block of space takes every tick while its world runs. |
| `pocket.stopSeconds` | Seconds after a stop | Server | `20` | Seconds a player inside a world has left once it stops. |
| `portable.capacity` | Portable terminal capacity | Server | `100000` | FE that a portable terminal holds. |
| `portable.chargePerTick` | Charging over Wi-Fi | Server | `1` | FE that a powered access point gives a portable terminal in its range each tick. |
| `portable.energyPerTick` | Portable terminal use | Server | `5` | FE that a portable terminal uses each tick while its screen is open. |
| `portable.remoteKeepLoaded` | Keep the quantum computer loaded | Server | `true` | A quantum computer that portable terminals reach from anywhere keeps its own chunk and the eight around it loaded. |
| `portable.remoteQubits` | Qubits out of range | Server | `8` | Qubits an open portable terminal out of Wi-Fi range holds. |
| `power.computerIdleShare` | Idle computer draw | Server | `0.4` | Part of its full power that a computer draws when it has nothing to do. |
| `power.copperWatts` | Copper cable limit | Server | `60.0` | Watts one copper data run can carry. |
| `power.fanUnitWatts` | Fan unit power | Server | `15.0` | Watts a fan unit draws. |
| `power.injectorWatts` | Power injector output | Server | `60.0` | Watts a power injector can add to copper cable. |
| `power.powerStripWatts` | Power strip power | Server | `1.0` | Watts a power strip draws. |
| `power.routerWatts` | Router power | Server | `20.0` | Watts a router draws. |
| `power.switch24Watts` | 24-port switch power | Server | `30.0` | Watts a 24-port switch draws. |
| `power.switch48Watts` | 48-port switch power | Server | `60.0` | Watts a 48-port switch draws. |
| `power.switch8Watts` | 8-port switch power | Server | `5.0` | Watts an 8-port switch draws. |
| `power.wattsPerFe` | Watts per FE | Server | `10.0` | Watts given by 1 FE per tick. |
| `practice.titleButton` | Guide button | Client | `true` | Show the button for the guide world on the title screen. |
| `qpu.repairFe` | Repair power | Server | `64000` | FE the lithography machine uses to mend a damaged QPU. |
| `qpu.repairTicks` | Repair time | Server | `1600` | Ticks a QPU repair takes with enough power. |
| `quantum.coolantPerSecond` | Coolant while cold | Server | `1.0` | Water a quantum computer uses each second to stay cold, in thousandths of a bucket. |
| `quantum.coolantTank` | Coolant tank | Server | `8000` | Water a quantum computer holds as its coolant, in thousandths of a bucket. |
| `quantum.coolantToCool` | Coolant to cool down | Server | `2000.0` | Water a quantum computer uses to cool down from room temperature, in thousandths of a bucket. |
| `quantum.craftOperationsPerQubit` | Crafting per free qubit | Server | `40.0` | Operations per tick that each free qubit of a running quantum computer adds to craft jobs. |
| `quantum.qubitFactor` | Qubit factor | Server | `2` | How many times the qubits of its QPU a running quantum computer gives. |
| `quantum.startFe` | Starting burst | Server | `2000000` | FE a quantum computer takes from its capacitor in one burst to start. |
| `rack.batteryChargeWatts` | Rack battery charging | Server | `1000.0` | Watts a rack battery takes while it charges. |
| `rack.batteryFe` | Rack battery capacity | Server | `720000` | Energy a rack battery holds, in FE. The standard value runs a rack that draws 6,000 W for about a minute. |
| `rack.fanCoolingWatts` | Fan unit cooling | Server | `300.0` | Heat each running fan unit takes from every computer in the rack, in watts. |
| `radio.rainFactor` | Speed in rain | Server | `0.5` | Share of its speed that a radio link keeps while it rains at either dish. |
| `radio.relaysPerPlayer` | Relays per player | Server | `4` | Relay computers that may keep chunks loaded for each player. |
| `radio.thunderFactor` | Speed in a storm | Server | `0.1` | Share of its speed that a radio link keeps in a thunderstorm. |
| `reactor.cellFe` | Energy in a cell | Server | `1440000000` | FE a reactor cell gives before it is spent. |
| `reactor.fePerTick` | Arc Reactor output | Server | `20000` | Most FE an Arc Reactor makes each tick. It only makes what is drawn from it. |
| `security.hackRange` | Break-in range | Server | `32` | Blocks a player may be from the kit or access point before the break-in ends. |
| `security.hackSeconds` | Break-in time | Server | `30` | Seconds a break-in takes before it connects. |
| `security.hackSecondsPerFirewallTier` | Time per firewall tier | Server | `30` | Extra seconds a break-in takes for each firewall tier of the network. |
| `security.hacking` | Allow break-ins | Server | `false` | Players may break into each other's networks with an intrusion kit. |
| `security.onlyWhileOwnerOnline` | Only while owner online | Server | `true` | A network can be broken into only while its owner or a member of their team is online. |
| `security.operatorsMayManage` | Operators may manage | Server | `true` | Server operators may open and change the rights screen of any network. |
| `security.protectBlocks` | Protect blocks | Server | `true` | Only players with the right to rewire may break cables and devices of a network that has an owner. |
| `security.slowFactor` | Slowdown speed | Server | `0.5` | The share of its speed a slowed network keeps. |
| `security.slowSeconds` | Slowdown length | Server | `60` | Seconds a slowdown lasts. |
| `security.slowWaitSeconds` | Slowdown pause | Server | `600` | Seconds after a slowdown before the same network can be slowed again. |
| `security.takeSeconds` | Seconds between takes | Server | `10` | Seconds between two stacks taken from one network. |
| `sensor.fePerChunk` | Energy per chunk | Server | `40000` | FE a quantum sensor spends on each chunk it reads. |
| `sensor.mostChunks` | Greatest range | Server | `8` | Chunks a quantum sensor reaches in every direction at most. 0 turns it off. |
| `sensor.openSpace` | Show open space | Server | `true` | Whether a quantum sensor shows open space, among it rooms that players have dug. |
| `sensor.qubitsPerChunk` | Qubits per chunk of range | Server | `16` | Qubits a quantum sensor holds for each chunk of its range while it scans. |
| `sensor.slicesPerTick` | Scanning speed | Server | `1` | Parts of a chunk, 16 blocks high each, that a quantum sensor reads in one tick. |
| `sound.alerts` | Alert volume | Client | `1.0` | Volume of alarms about failed drives and lost cooling. |
| `sound.drives` | Drive volume | Client | `1.0` | Volume of hard drives and tapes. |
| `sound.fans` | Fan volume | Client | `1.0` | Volume of fans in computers, switches and storage. |
| `sound.interface` | Interface volume | Client | `1.0` | Volume of buttons and keys in screens. |
| `sound.loops` | Hums heard at once | Client | `8` | Most different hums that are heard at once. Blocks with the same hum are heard as one, from the nearest of them. |
| `sound.machines` | Machine volume | Client | `1.0` | Volume of generators, factory machines and dishes. |
| `sound.silent` | Silence | Client | `false` | Play none of the sounds of this mod. |
| `storage.driveFailure` | Drive failure | Server | `RECOVERABLE` | OFF: drives never fail. RECOVERABLE: a failed drive keeps its items until it is repaired. PERMANENT: the items are lost, apart from a part the recovery bench can save. |
| `storage.journal` | Journal of moves | Server | `true` | Write every move between a drive and a block of the world to a journal in the same tick, so that a server that is killed comes back with drives that match its chests. |
| `storage.rebuildStress` | Rebuild wear | Server | `1` | Extra wear on the other RAID 5 drives during a rebuild. |
| `storage.salvageFraction` | Salvage share | Server | `0.5` | Part of each lost item type the recovery bench can save when failure is permanent. |
| `storage.saveSeconds` | Seconds between saves | Server | `10` | Seconds between writes of drives that changed, so that a crash loses no more than it does of chests. |
| `storage.wornBelow` | Worn below | Server | `0.25` | A drive shows as worn below this health. |
| `tank.bucketsPerTick` | Tank speed | Server | `64` | Buckets the network moves into or out of a set of joined tanks each tick. |
| `tank.capacity` | Tank capacity | Server | `64000` | Thousandths of a bucket one tank holds. |
| `tasks.itemsPerTick` | Items per tick | Server | `64` | Items a job moves in one tick at most. |
| `terminal.craftToast` | Tell me what was crafted | Client | `true` | Show a message in the corner when something you ordered has been crafted. |
| `terminal.descending` | Reverse order | Client | `0` | 1 to sort the terminal from last to first. |
| `terminal.height` | Grid height | Client | `1` | Height of the terminal grid: 0 short, 1 tall, 2 full. |
| `terminal.jeiSync` | Share the JEI search | Client | `false` | Keep the terminal search box and the JEI search box the same. |
| `terminal.maxCraftAmount` | Largest craft request | Server | `1000000` | Most of one item that a player can ask to have crafted at once. |
| `terminal.needsComputer` | Terminals need a computer | Server | `true` | Whether a terminal only works while a computer runs on its network. |
| `terminal.sort` | Sort order | Client | `0` | Terminal sort order: 0 name, 1 count, 2 mod. |
| `terminal.view` | Items shown | Client | `0` | Terminal view: 0 all, 1 stored, 2 craftable. |
| `terminal.watts` | Terminal power | Server | `5.0` | Watts that a terminal or a job monitor draws. |
| `tunnel.fePerTick` | Tunnel power | Server | `200` | FE each end of a Quantum Tunnel uses each tick while it is linked. |
| `tunnel.gb` | Tunnel speed | Server | `1000.0` | Speed in Gb between the networks at the two ends of a Quantum Tunnel. |
| `tunnel.keepLoaded` | Keep tunnels loaded | Server | `true` | Whether both ends of a Quantum Tunnel, and the quantum computer that runs it, keep their own chunk and the 8 around it loaded. |
| `tunnel.qubits` | Qubits per Receiver | Server | `16` | Qubits that a Quantum Tunnel holds for each Receiver. |
| `updates.check` | Tell me about updates | Client | `true` | Ask CurseForge for a newer version when the game starts, and say so in chat when you join a world. |
| `updates.server` | Server update check | Server | `true` | Ask CurseForge for a newer version when a dedicated server starts, and say so in its log. |
| `wifi.modules` | Range modules | Server | `4` | Range modules that one access point takes. |
| `wifi.range` | Access point range | Server | `16` | Blocks an access point reaches in every direction. |
| `wifi.rangePerModule` | Range per module | Server | `8` | Blocks of range that each range module adds. |
| `wifi.watts` | Access point power | Server | `3.0` | Watts that an access point draws. |
