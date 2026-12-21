# Siliconics build plan

**Goal:** build and release version 1.0 of Siliconics, complete, on eight builds.

**Architecture:** all rules and maths live in `core`, plain Java with no Minecraft code, so they are unit tested and never ported. `common` holds blocks, items, screens and rendering. `neoforge` and `fabric` hold only loader code behind one `Platform` interface.

**Spec:** `design/index.html` (the design page). Read it with this plan. If they disagree, stop and ask.

**How to use this plan:** do tasks in order. For each task: write the listed tests, see them fail, build, see them pass, tick the box. At the end of a stage, hand over a playable build and wait for the owner's test before starting the next stage. Before each stage, expand its tasks against the code as it then stands.

## Global constraints

- Mod id `siliconics`, Java package `dev.siliconics`, display name `Siliconics`.
- First target: Minecraft 26.4.1 on NeoForge. Ports, in order: Fabric 26.4.1, 26.2, 26.1.2, 1.21.1, each on both loaders.
- `core` compiles to Java 21 bytecode, because 1.21.1 runs on Java 21. All 26.x modules use Java 25.
- `core` must not import Minecraft or loader classes. `common` must not import loader classes. The build fails if either does.
- All rights reserved. Behaviour may be learned from AE2, Ender IO, LaserIO and Nodeworks. No code or art is copied from any of them.
- Vanilla textures in `design/tex` are for mockups only and never ship in the jar.
- No scripting. No ads, telemetry or network calls.
- Overload slows work down and never refuses it. Only a missing ingredient, full disk, missing right or lost power can stop work.
- Every balance number lives in the server config or a data file, with the value in this plan as its default.
- All player text goes through the language file, UK English.
- No commit, push or upload without the owner asking for it.

## Versions checked on 19 December 2026

| Thing | Version | Note |
|---|---|---|
| Minecraft | 26.4.1, 26.3, 26.2, 26.1.2, 1.21.1 | 26.3 added on 20 December 2026; see `docs/PORTS.md` |
| NeoForge | 26.4.1.3-beta, 26.3.0.119, 26.2.0.95, 26.1.2.130, 21.1.268 | 26.4.1 is beta: pin it and update on purpose |
| Fabric loader, API | 0.20.1, 0.170.0+26.4.1 | 1.21.1 uses API 0.116.19+1.21.1 |
| ModDevGradle, Loom | 2.0.151, 1.20.2 | Use the Gradle version the NeoForge template ships with |
| Stonecutter | 0.10.1 | Added in stage 11, not before |
| JEI, Jade | Available for 26.4, 26.2, 26.1.x, 1.21.1 | EMI: 1.21.1 only |
| Mekanism | 1.21.1 NeoForge only | So is the gas card |
| GuideME | NeoForge only on 26.x | We build our own guidebook |

NeoForge 26.4.1 moves things through `ResourceHandler<T>` and `EnergyHandler` inside a `Transaction`. NeoForge 1.21.1 uses `IItemHandler` and `IEnergyStorage` with a simulate flag. `Platform` hides the difference.

## Files

```
core/src/main/java/dev/siliconics/core/
  ResKey.java            what is stored: kind, size on disk
  cable/                 Places, Curve, Route: who sits where in a bundle
  net/                   NetGraph, Run, PortRef, Path: devices and links
  sim/                   Capacity, Demand, Load, Heat, CardClock: speed and timing
  storage/               Drive, RaidArray, StorageIndex, Snapshot
  craft/                 RecipeBook, Planner, Plan, Job
  radio/ clean/ quantum/ security/
common/src/main/java/dev/siliconics/
  platform/              Platform, ResourcePort, EnergyPort
  cable/ computer/ storage/ automation/ network/ quantum/ security/ world/ guide/
  client/                screens, models, sounds
  test/                  SharedGameTests, used by both loaders
neoforge/  fabric/       loader entry points and Platform implementations
tools/                   existing texture and render scripts, moved across unchanged
```

## Starting values

| Rule | Value |
|---|---|
| Disk use | 1 MB per item, 8 MB with extra data, 1 MB per bucket. 1 GB = 1,000 MB |
| RAM use | 1 MB per item type, plus 64 MB and 1 MB per step for each craft plan |
| Link speed | 1 Gb carries 16 items per tick |
| CPU supply | cores × GHz × 10 operations per tick |
| CPU cost | card move 1 operation, craft step 20 operations |
| Speed | `max(0.05, min(1, cpuHave/cpuNeed, ramHave/ramNeed))` |
| No computer | card moves only, at 0.10 speed |
| Heat | full speed to 85 °C, falling evenly to 0.25 at 100 °C and above |
| Card timing | 5 ticks when busy, doubling to 40 when idle |
| Copper power | 60 W per run |

## Review focus

These are the faults most likely to hurt a player. Each is pinned by a named test in the task shown.

1. Server stops halfway through a move: items must be in exactly one place (task 10.2).
2. A chunk with half the network unloads: work pauses, nothing is lost or doubled (task 2.7).
3. An item has huge or unusual data, such as a full shulker box: it stores and returns unchanged (task 2.6).
4. Two players take the last stack at the same moment: only one gets it (task 2.8).
5. A recipe loop, such as ingot to block to ingot: planning ends and reports what is missing (task 5.5).

---

## Stage 1. Scaffold

### 1.1 Project and modules
- [x] Create `settings.gradle.kts`, version catalogue, and modules `core`, `common`, `neoforge` in `D:\MINECRAFT MODS\silicon-age`.
- [x] Add a check task `checkImports` that fails if `core` or `common` imports a forbidden package.
- **Tests:** `./gradlew :core:test` runs one passing test. `checkImports` fails on a planted bad import, then passes when it is removed.
- **Done when:** `./gradlew build` makes a jar and the mod is listed in 26.4.1.

### 1.2 Platform interface
- [x] `Platform` in common, found with `ServiceLoader`: `register(...)`, `openScreen(...)`, `send(player, packet)`, `ResourcePort items(level, pos, side)`, `ResourcePort fluids(...)`, `EnergyPort energy(...)`, `boolean loadChunk(level, owner, chunk, on)`.
- [x] `ResourcePort`: `long insert(ResKey key, long amount, boolean commit)`, `long extract(ResKey key, long amount, boolean commit)`, `void each(BiConsumer<ResKey, Long> seen)`, `long move(ResourcePort to, Predicate<ResKey> filter, long max)`.
- [x] `move` runs inside one loader transaction, so it either fully happens or does not happen.
- **Tests (game):** `moveKeepsTotal`: 100 items from a chest to a chest with room for 30 leaves 70 and 30.

### 1.3 Game test setup
- [x] `SharedGameTests` in common, registered on NeoForge through `RegisterGameTestsEvent`. Add an empty 32-block test platform.
- **Done when:** `./gradlew :neoforge:runGameTestServer` runs, reports results and exits with an error if a test fails.

## Stage 2. First loop

### 2.1 Network graph (`core/net`)
- [x] `record PortRef(long device, int port)`, `record Run(int id, PortRef a, PortRef b, CableType type, int length, List<Long> taps)`.
- [x] `NetGraph`: `addDevice`, `removeDevice`, `addRun`, `removeRun`, `Optional<Path> path(long from, long to)`, `Set<Long> networkOf(long device)`. Paths are cached and cleared only for the network that changed.
- **Tests:** `runJoinsTwoPorts`, `cutSplitsNetwork`, `portTakesOneRun` (second run refused), `tapSharesRun`, `loopIsSafe`, `unrelatedNetworkKeepsCache`.

### 2.2 Cable places and bends (`core/cable`)
- [x] Port the nine places and the overlap check from `tools/models.py` and `tools/render.py`.
- [x] `int Places.pick(Route route, Occupancy taken)` returns 0 to 8, or -1 if no place is clear for the whole route.
- [x] `Curve.pieces(...)` gives straight pieces and three 22.5° pieces per corner, tighter where space is short.
- **Tests:** `neverOverlaps`: 10,000 random bundles, no two cables share space. `fullBlockRefusesTenth`. `noClearPlaceGivesMinusOne`.

### 2.3 Cable block
- [x] `CableBlock` and `CableBlockEntity`: up to nine cables, one part per face. Outline and click go to the exact cable or part. No ticking.
- [x] Save only ids, places, types and colours. The graph is world saved data.
- **Tests (game):** `nineCablesOneBlock`, `breakOneLeavesEight`, `reloadKeepsCables`.

### 2.4 Laying and cutting
- [x] Cat5e item: click a port, then another. A preview follows the route, and turns red if no place is clear or cable is short. Crimper removes the cable pointed at. Dye colours it.
- **Tests (game):** `layUsesExactCable`, `followsExistingBundle`, `creativeUsesNone`, `crimperReturnsCable`.

### 2.5 Cable rendering
- [x] NeoForge `DynamicBlockStateModel`, built from `Curve.pieces`, one cached mesh per block. Looking at a cable lights its whole run.
- **Done when:** the bundle and plate scenes from the design page look the same in game, with screenshots for the owner.

### 2.6 Drives and index (`core/storage`)
- [x] `Drive`: `long insert(ResKey, long, boolean commit)`, `long extract(ResKey, long, boolean commit)`, `long usedKb()`, `double health()`.
- [x] `StorageIndex`: `long count(ResKey)`, `int types()`, `void apply(ResKey, long delta)`, `Changes drain()`.
- [x] Contents are world saved data under the drive's UUID. The item holds the UUID and a summary.
- **Tests:** `fourGigabytesHoldsFourThousandItems`, `extraDataCostsEight`, `fullDriveRefusesRest`, `indexMatchesDrivesAfterRandomMoves`. **Game:** `fullShulkerReturnsUnchanged`.

### 2.7 Tower case and network ticking
- [x] `TowerCaseBlock` with fixed stats for now: 2 cores, 2.0 GHz, 4 GB RAM, one drive.
- [x] `NetworkManager` ticks each network once. Devices never tick themselves.
- **Tests (game):** `itemsSurviveRestart`, `unloadedHalfPausesSafely`, `idleNetworkDoesNoWork`.

### 2.8 Terminal
- [x] `TerminalMenu` and `TerminalScreen` to the design page layout: tall grid, search, sort, view, scroll, player inventory, four lights.
- [x] Send each item once with a short id, then only changed counts.
- **Tests (game):** `lastStackGoesToOnePlayer`, `shiftClickStores`, `closedScreenSendsNothing`. **Core:** `packetHoldsOnlyChanges`.
- **Stage done when:** items go in, survive a restart and come out.

## Stage 3. Components

### 3.1 Parts and machine stats
- [x] `PartSpec` loaded from data files: CPU, RAM, GPU, NIC, PSU, cooler, motherboard, drives. `MachineStats.of(List<PartSpec>)`.
- **Tests:** `statsAddUp`, `boardLimitsSlots`, `noCpuMeansOff`.

### 3.2 Shared load and heat (`core/sim`)
- [x] `double Load.speed(Capacity have, Demand need)` and `double Heat.factor(double celsius)`, using the starting values. Autocrafting and cards are the only CPU users.
- **Tests:** `enoughIsFullSpeed`, `halfCpuIsHalfSpeed`, `lowerOfCpuAndRamWins`, `neverBelowFivePercent`, `noComputerIsTenPercent`, `heatSlowsFrom85`.

### 3.3 Case screen
- [x] Motherboard screen with matching slots, lights, hover figures, power and reset.
- **Tests (game):** `wrongPartRefused`, `removingDriveKeepsContents`, `swapWhileRunningIsSafe`.

### 3.4 Power
- [x] Power cable in the bundle, PSU draw in FE, 60 W over copper. Short power slows the machine. No power turns it off.
- **Tests (game):** `shortPowerSlows`, `noPowerStops`, `copperGivesSixtyWatts`.

### 3.5 Chip chain
- [x] Quartz to silicon, silicon to wafer, wafer to chip. `LithographyBlock` with masks for tiers, also used to repair a QPU later.
- **Tests (game):** `chainMakesChip`, `wrongMaskDoesNothing`, `machineWorksWithHoppers`.

### 3.6 Generator
- [x] One fuel generator, 40 FE per tick, burns furnace fuel.
- **Tests (game):** `burnsCoalForExpectedEnergy`, `fullBufferSavesFuel`.

### 3.7 Diagnostics
- [x] `Optional<Advice> Diagnose.worst(...)` names the part holding the machine back and what to add.
- **Tests:** `namesCpuWhenCpuShort`, `namesRamWhenRamShort`, `silentWhenFine`.
- **Stage done when:** a survival player can make every part and build a PC.

## Stage 4. NAS

### 4.1 RAID rules (`core/storage/RaidArray`)
- [x] Levels 0, 1, 5, 6, 10. `long capacityKb()`, `State state()`: healthy, degraded, rebuilding, offline. Contents are kept once per array. RAID decides whether they can be reached.
- [x] Wear by items written or hours powered. Failure setting: off, recoverable, permanent. Hot spares. Rebuild at drive speed.
- **Tests:** one capacity test and one survival test per level against the table on the design page. `recoverableNeverLosesItems`, `secondFailureInRebuildTakesRaid5Offline`.

### 4.2 NAS block and screen
- [x] 4, 8 and 12 bays. Tabs: bays, array, snaps.
- **Tests (game):** `ejectedArrayMovesToNewNas`, `halfAnArrayCannotDuplicate`.

### 4.3 Backup
- [x] Scheduled snapshots to a second NAS or tape library. Restoring returns only what is missing, so a restore never doubles items that still exist.
- **Tests:** `restoreAfterLossReturnsAll`, `restoreNeverDuplicates`.

### 4.4 Recovery bench
- [x] Repairs failed drives and salvaged parts, for materials.
- **Tests (game):** `repairedDriveKeepsContents`, `permanentModeGivesPartialReturn`.
- **Stage done when:** every RAID level survives exactly what it should, in game.

## Stage 5. Automation

### 5.1 Port plate
- [x] One plate per face, made when a cable meets a machine. Four card slots, status light, screen from the design page. All cables on that face share it.
- **Tests (game):** `sixPlatesPerBlock`, `crimperKeepsCards`, `hoverListsCards`, `twoCablesOnePlate`.

### 5.2 Cards (`core/sim/CardClock`)
- [x] Item, fluid, power, redstone cards. Modes: import, export, stock, store, sense. Filter, priority, side, VLAN, modules.
- [x] `int CardClock.next(int last, boolean moved)`: 5 when it moved, otherwise double, up to 40. Cards cache the block they touch.
- **Tests:** `idleCardSlowsToForty`, `movingCardReturnsToFive`. **Game:** one test per mode, `storeCardShowsChestInTerminal`, `redstoneStopsCard`.

### 5.3 8-port switch without a computer
- [x] Basic moves at 0.10 speed. Adding a PC raises them to full speed at once.
- **Tests (game):** `switchMovesSlowly`, `addingPcSpeedsUp`, `directMoveSkipsStorage`.

### 5.4 Recipe sticks, fabricator, machine card
- [x] Recipe stick holds one recipe, written in the crafting terminal. The fabricator makes crafting table recipes. A machine card holds nine sticks and collects results.
- **Tests (game):** `fabricatorKeepsBuckets`, `machineCardSmelts`, `fullMachineWaits`.

### 5.5 Planner (`core/craft`)
- [x] `Plan Planner.plan(ResKey want, long amount, Stock stock, RecipeBook book)`. Runs on a snapshot in the background. Reports used, crafted and missing.
- **Tests:** `pistonPlanMatchesDesignPage`, `usesStockFirst`, `recipeLoopEnds`, `missingIsListed`, `tenThousandStepPlanUnderOneSecond`.

### 5.6 Jobs
- [x] `Job` runs steps at `Load.speed`. GPU batches equal steps. Jobs never wait in a queue for hardware. Cancel returns everything held.
- **Tests:** `overloadedJobsAllProgress`, `gpuBatchesSameRecipe`. **Game:** `cancelReturnsItems`, `jobSurvivesRestart`.

### 5.7 Crafting terminal and job monitor
- [x] 3 × 3 grid, amount screen, plan screen, job monitor. Each slow job names the short part.
- **Tests (game):** `startBlockedOnlyByMissingItems`, `gridRefillsFromNetwork`.

### 5.8 Tools and integrations
- [x] Config stick, view filter card, cable cover. JEI recipe transfer, Jade tooltips. Each loads only when its mod is present.
- **Tests (game):** `coverHidesBundle`. **Done when:** the game starts with and without JEI and Jade.
- **Stage done when:** a 64-piston request finishes, and slows when a second job takes the CPU.

## Stage 6. Network depth

### 6.1 Speed, bonding, VLANs, spare paths (`core/net`)
- [x] Cat6a 10 Gb, fibre 100 Gb. A full link queues and slows. Bonded runs add up. Slower loops wait on standby. VLANs 1 to 16.
- **Tests:** `fullLinkSlowsNotDrops`, `twoRunsBond`, `cutUsesSparePath`, `vlansStaySeparate`, `routerJoinsVlans`.

### 6.2 Switches, router and cable fittings
- [x] 24 and 48-port switches, router with rules, power injector, repeater, SFP transceiver, wall socket, conduit.
- **Tests (game):** `fibreNeedsTransceiver`, `repeaterRestartsLength`, `conduitSurvivesExplosion`.

### 6.3 Racks
- [x] Two-block rack with 12 units: servers, NAS, switches, patch panel, power strip, battery, fans.
- **Tests (game):** `breakingRackDropsUnitsIntact`, `batteryCoversPowerCut`.

### 6.4 Wi-Fi and screens
- [x] Access point, portable terminal, item display, wall terminal.
- **Tests (game):** `outOfRangeDisconnects`, `displayClickTakesItem`.

### 6.5 Relay computer (`core/radio`)
- [x] Radio card in a PC, wired to a dish. `long Radio.mbps(CardTier card, double blocks, Weather a, Weather b)`.
- [x] Basic: 2,000 blocks, 1 Gb. Advanced: 10,000 blocks, 10 Gb. Rain 0.5, thunder 0.1, worst end counts. Terrain is ignored. One dimension only.
- [x] A powered relay loads its own chunk through `Platform.loadChunk`, limit 4 per player.
- **Tests:** `rainHalves`, `thunderCutsToTenth`, `dryBiomeIgnoresRain`, `outOfRangeIsZero`. **Game:** `twoRelaysJoinBases`, `relaysChain`, `fifthRelayDoesNotLoad`, `unpoweredRelayUnloads`.

### 6.6 Entangled link
- [x] Bound to one block: passes items, fluids and power both ways, across dimensions. Goes amber when the far chunk is unloaded. Cannot bind to another bound link.
- **Tests (game):** `passesAcrossDimensions`, `unloadedFarSideMovesNothing`, `chainRefused`, `brokenTargetUnbinds`.

### 6.7 Network map, cable tester, world card
- [x] Map screen from the design page, showing only names, shapes and slow links.
- **Tests (game):** `mapShowsSlowestLink`, `worldCardRespectsProtection`.
- **Stage done when:** two bases 5,000 blocks apart act as one network.

## Stage 7. Quantum

### 7.1 Clean room (`core/clean`)
- [x] Controller in the ceiling centre, 5 × 5 × 5 to 15 × 15 × 15. Cleanliness 0 to 100, needs 90. Rises 1 per second with power. Open seal -5, no power -2, player without suit -1 per second. Dirty machines stop it.
- **Tests:** `risesWithPower`, `openDoorLowers`, `noSuitLowers`, `needsNinety`. **Game:** `findsMissingWall`, `namesDirtyBlock`, `everySizeForms`.

### 7.2 Cryostat and QPU
- [x] Both are made and run only in a clean room at 90 or more. Losing seal, power or cooling during work stops it and removes 10% of qubits, at most once per fault. Repair in the lithography machine.
- **Tests:** `oneFaultOneLoss`, `idleFaultCostsNothing`. **Game:** `batteryPreventsLoss`.

### 7.3 Planning, drives and joined networks
- [x] Plans finish in one tick and pick the cheapest route. 64 TB quantum drives go offline when warm and keep their contents. Two bound links join networks, with speed from qubits.
- **Tests:** `picksCheapestRecipe`. **Game:** `warmDriveKeepsItems`, `joinedNetworksShareStorage`, `brokenPairSplitsCleanly`.

### 7.4 Matter and making items
- [x] Matter condenser: 256 items make one pellet. Scanner uses up 64 of an item. Making costs pellets by rarity (4, 16, 64, 256) and at least 1,000,000 FE times the same steps (1, 4, 16, 64).
- [x] Pack data sets costs, and tag `siliconics:not_makeable` bans items. Anything holding items or custom data is always banned.
- **Tests:** `costFollowsRarity`, `packCostWins`. **Game:** `bannedItemRefused`, `filledShulkerRefused`, `matterLoopLosesValue`.
- **Stage done when:** the full end game works in survival, including its failures.

## Stage 8. Security

### 8.1 Rights (`core/security`)
- [x] View, insert, take, craft, rewire, manage, for players and teams. Checked on the server for every action.
- **Tests:** one refusal test per right. **Game:** `forgedPacketRefused`, `ownerCannotLockSelfOut`.

### 8.2 Hacking
- [x] Off by default. Intrusion kit on a cable, port or in Wi-Fi range. 30 seconds plus 30 per firewall tier. Results: view, take one stack per 10 seconds, or half speed for 60 seconds with a 10-minute wait. Owner is alerted with the position. Only while the owner or team is online, unless the server changes it.
- **Tests (game):** `offByDefault`, `firewallAddsTime`, `cuttingCableEndsHack`, `theftRateCapped`, `offlineOwnerSafe`.
- **Stage done when:** two players cannot get past any right in a live test.

## Stage 9. World and guide

### 9.1 Salvage and ruins
- [x] Broken parts with repair recipes. Common ones in dungeon, mineshaft and stronghold chests. Four ruin types: office, server room, radio hut, buried data centre.
- **Tests (game):** `lootTablesLoad`, `ruinsPlaceWithoutErrors`, `brokenPartRepairs`.

### 9.2 Guidebook and moving scenes
- [x] Own book screen in common: pages as Markdown files, search, recipes, links. Scene player for small block scenes with steps and captions. Scenes: first cable, bundle, port plate, first PC, RAID failure, VLAN, relay, clean room, quantum.
- **Tests:** `everyLinkWorks`, `everyRecipeExists`, `everyBlockHasAPage`.

### 9.3 Advancements, recipes and config
- [x] Path from first chip to quantum. Every recipe follows the progression table. Server and client config screens.
- **Tests:** `everyItemObtainable`: walks all recipes and loot from vanilla items and reaches every Siliconics item.

### 9.4 Art and sound
- [x] Finish textures not yet drawn: radio card, intrusion kit, clean room set, cryostat parts, matter machines, quantum drive, generator, salvage parts. Hand draw them in `tools/`, with no paid image calls.
- [x] Fan hum by load, drive clicks, port lights. One volume setting each.
- **Tests:** `noMissingTexturesOrNames`.
- **Stage done when:** a new player can reach quantum using only the guide.

## Stage 10. Hardening

### 10.1 Benchmark
- [x] World with 1,000 port plates, 4,000 cards and 10,000 item types. Command `/siliconics profile` lists cost per network.
- **Done when:** average cost is under 2 ms per tick on the owner's PC, with the figures recorded. If it is not met, fix it before moving on.

### 10.2 No lost or doubled items
- [x] Random test: 100,000 mixed moves, crafts, cuts, unloads and restarts, checking totals after each batch. Kill the server during moves and compare.
- **Tests:** `totalsNeverChange`, `killedServerKeepsTotals`.

### 10.3 Modpack test and balance
- [ ] Run in a pack with AE2, JEI and Jade. Owner plays from start to quantum. Balance changes go in config defaults.
- **Done when:** no open crash, loss or duplication bug remains.

## Stage 11. Ports

### 11.1 Fabric 26.4.1
- [ ] `fabric` module: `Platform` over the Fabric Transfer API, energy through Team Reborn Energy 5.0.0, models through Fabric's renderer. Check that the energy library supports 26.4.1 before starting. If not, ship Fabric with our generator only until it does.
- **Done when:** every shared game test passes.

### 11.2 26.2 and 26.1.2
- [ ] Add Stonecutter. Version differences stay in `common/platform` and `client` where possible.
- **Done when:** all tests pass on both versions and loaders.

### 11.3 1.21.1
- [ ] Java 21, old transfer and energy interfaces, old screen and model code. Add EMI, and the gas card through Mekanism on NeoForge.
- [ ] Create, Create Aeronautics and Sable only exist for this version. Test a moved network in each, and use the companion API of Sable for wireless range between a ship and the ground.
- **Tests:** all shared tests, plus `gasRoundTrip` on NeoForge.
- **Done when:** all eight builds pass from one command.

## Stage 12. Release

- [ ] Licence file: all rights reserved, with modpack use allowed. Check the licence of every bundled library.
- [ ] Store pages, pictures taken in game, change log, issue page.
- [ ] Clean install test of each of the eight jars.
- [ ] Hand everything to the owner. Upload only after the owner says yes.
