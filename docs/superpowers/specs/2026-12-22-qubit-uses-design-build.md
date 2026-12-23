# More uses for qubits: design and build

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to build part 2 task by task. Steps use checkbox (`- [ ]`) syntax for tracking.

Status: all six features were chosen by the owner on 2026-12-22. All six are built on `port/26.4.1`, uncommitted, and wait for review.
Target: `port/26.4.1` first, then copied by hand to the other `port/*` branches.
Related: [UI design](./2026-12-22-ui-and-os-design.md), [STYLE_LANGUAGE.md](../../STYLE_LANGUAGE.md), [BUILD_PLAN.md](../../BUILD_PLAN.md).

**What it adds:** qubits stop being something you only pass a limit with and become something you spend. A pad can favour an ore, grow crops, send players to another pad or make mobs. A Portable Terminal reaches home from anywhere. A Quantum Sensor maps the ground.

Points marked **(call)** were not discussed. They are proposals and can be changed.

- [Part 1: Design](#part-1-design)
- [Part 2: Build](#part-2-build)

---

## Part 1: Design

### Why

Only stored worlds reserve qubits today. Crafting and joined links both use whatever is free, at full value, so there is nothing to weigh up. New uses that hold qubits make players choose, and give them a reason to build a second quantum computer. The motive is inferred. The owner asked for more uses and picked from two lists.

### Goals

- A new block, the Quantum Sensor, maps ores, open space and ruins underground. More qubits give more range.
- An Ore Disk can favour one ore. More qubits give a stronger bias, never a guarantee.
- A Portable Terminal works at any distance and in any dimension for 8 qubits.
- Crops and saplings on a pad grow faster. More qubits give more speed.
- A player who steps on a pad jumps to another pad, near or far.
- A pad makes mobs of a chosen kind, with nobody near and inside stored worlds too.
- The quantum computer shows who holds its qubits.

### Non-goals

- Splitting one request between two quantum computers.
- Priorities between the new uses. Worlds keep theirs.
- Loading or generating chunks for the sensor.
- Error correction, links that stay awake and the other ideas from the same talk.
- Sending items or loose mobs over jump pads. Joined links already carry items.
- Killing mobs or collecting what they drop. Players build that part.
- Spawners that work in stored worlds with nobody inside. Mob pads meet that need without changing the game's own spawner.

### What would make it a failure

- Qubits stay taken by something that was broken, unloaded or closed.
- A terminal or sensor stops a stored world, which kills the players in it.
- A sensor slows the server or makes it generate land.
- A pad spends its energy on the plain mix when the player asked for a favoured ore.
- Mobs pile up without end where nobody sees them. The game never removes mobs from a dimension without players.
- A jump puts a player into a wall, into lava, back and forth for ever, or out of a stored world.
- A pad speeds up machines of other mods.

### How things work today

| Part | Today | Where |
|---|---|---|
| Qubits | A QPU has 128, doubled to 256 once the computer has started. Running worlds take 1 for each 16 blocks. The rest is offered to the network. | `quantum/Cryostat`, `pocket/WorldBay` |
| Free qubits | Each adds 40 operations a tick to craft jobs and 1 Gb to a joined link. At 0 the link is cut and plans no longer look for the cheapest way. | `network/Network`, `far/Links`, `network/CraftRunner` |
| Ore pads | Each place picks an ore by weight. Of 131, diamond has 3, iron 24 and "any ore" 30. A block costs 20,000 FE. | `pocket/PadOre`, `pocket/WorldLoader` |
| Growth | The game picks 3 blocks in each 16 × 16 × 16 section every tick. A plant gets its turn about once in 68 seconds. | Minecraft, game rule `random_tick_speed` |
| Travel | Nothing in the mod moves a player, apart from going into and out of stored worlds. | `pocket/Pockets` |
| Mobs | A World Card can see creatures. Nothing makes them. A spawner needs a living player near it. | Minecraft, `BaseSpawner` |
| Portable Terminal | Needs a powered access point of its network within 16 blocks, or 48 with four modules. | `wifi/PortableAccess`, `wifi/Coverage` |
| Loaded chunks | A quantum computer that runs a world keeps its own chunk and the eight round it loaded. | `Cryostat.keep` |

### Approaches considered

**How qubits are held**

1. **Loans that end by themselves unless asked for again. Picked.** Nothing is saved and nothing can leak. A broken block, a closed screen or a restart needs no clean-up.
2. **Reservations that are saved and handed back.** They survive a restart, but every way a holder can vanish needs its own clean-up, and one that is missed locks qubits for ever.

**How the terminal reaches home**

1. **A Remote switch on the quantum computer. Picked.** Every terminal already linked to that network gains the range, with no new item or linking step.
2. **A second link made at the quantum computer.** Clearer to see on the item, but one more thing to do for each terminal.

**How the sensor reads the ground**

1. **Only chunks that are loaded, a slice each tick. Picked.** It cannot generate land or load the server. Far edges may be missing until somebody has been near.
2. **Load what it needs.** The map is always whole, but 289 chunks for one click is the kind of cost that gets a mod removed from a server.

**How crops grow faster**

1. **Extra growth turns, the same the game gives. Picked.** Light, water, spacing and the protection of other mods all still count.
2. **Bone meal.** It skips stages, does nothing for nether wart or sugar cane, and some mods turn it off.

**How two pads are joined**

1. **A Jump Disk that holds the address of another loader. Picked.** It uses the World Loader there is, and nothing has to be saved about pairs. Players swap disks to go elsewhere, and many pads can lead to one.
2. **A new gate block, paired with the Link Tool.** Easier to spot, but one more block, screen and list of pairs to keep right.

**What to do with mobs**

1. **A Mob Disk for pads. Picked.** It joins the ore, fluid and grow disks: same machine, same screen, same way to spend qubits.
2. **Stored worlds that count as lived in,** so spawners and dark rooms work with nobody there. Closer to the game, but it changes how the game spawns mobs, and the mobs never go away by themselves.
3. **Jump pads that carry mobs.** Cheap once jump pads exist, but it only moves mobs and gives no use for them.

### The design

#### Loans

- A started quantum computer lends qubits. Each loan has a holder, a name for the screen and an amount.
- A loan lasts 40 ticks from the last time its holder asked. **(call)**
- Worlds come first, because players may be inside. If a world starts or the QPU is damaged and too few qubits are left, the newest loans end until the rest fit.
- The last free qubit is never lent, so a loan cannot cut a joined link or stop cheapest plans. **(call)**
- A network with several quantum computers uses the one that already lends to this holder, and otherwise the first with enough free.
- Lent qubits count as work: a power or cooling fault damages the QPU as it does with a running world.
- The screen of the quantum computer lists the holders when you point at the qubit count. A pad is listed by the name of its disk, so a disk renamed on an anvil can be told apart.

![The quantum computer, with the Remote button and the list of holders](./mockups/mockup_10_qubits_lent.png)

#### Quantum Sensor

- A machine block with a screen. It needs a power cable and a data cable to a network with a started quantum computer.
- The player sets a range of 1 to 8 chunks and presses Scan. It takes 16 qubits for each chunk of range, and holds them only while it scans. **(call)**

| Range | Qubits | Area |
|---|---|---|
| 1 | 16 | 48 × 48 |
| 4 | 64 | 144 × 144 |
| 8 | 128 | 272 × 272 |

- It reads outward from itself, one 16-block slice of a chunk each tick, and costs 40,000 FE a chunk. The widest scan is 289 chunks and takes two to six minutes, depending on how high the land is. **(call)**
- It skips chunks that are not loaded and says how many it left out.
- If its qubits or power run short it waits and goes on from the same place.
- **What it finds.** Every ore, with stone and deepslate kinds counted as one. Open space underground. Ruins and other structures named by a tag: the four ruins of this mod, mineshafts, strongholds, trial chambers, ancient cities and trail ruins. **(call)**
- **The map** is seen from above, north at the top, in squares of 4 × 4 blocks. A list at the left shows each thing found and how many. Click one to see where it is; stronger colour means more. Pointing at a square gives the number and the exact place of the highest one. Hatched squares are chunks that were not loaded, and the orange cross is the sensor.

![The sensor at work with range 4, and done with range 8](./mockups/mockup_09_quantum_sensor.png)

- The result stays until the next scan and survives a restart, unless it is larger than 512 KB. Then the sensor says to scan again. **(call)**
- **Server settings.** `sensor.mostChunks` (8, and 0 turns the block off), `sensor.qubitsPerChunk` (16), `sensor.fePerChunk` (40,000), `sensor.slicesPerTick` (1), `sensor.openSpace` (on). A block tag `not_sensed` hides blocks, and the structure tag `sensed` names what counts as a ruin.
- **Fair play.** Open space also shows rooms that players dug, so it can give away a hidden base. Servers with raiding can turn `sensor.openSpace` off. The guide's page for server owners says so.

#### All pads

The World Loader keeps its block, its screen and its power. The disk in it decides what the pad does, as today. Every disk that uses qubits shows the same rows in the same places: the size of the pad, what the disk is set to, the qubits, and what they bring.

![The loader with an ore, a growth, a jump and a mob disk](./mockups/mockup_08_pads.png)

The four disks share one picture here. Their own pictures come in Task 11.

#### Tuned ore pads

- Use an Ore Disk on an ore block to choose that ore, as a Fluid Disk is set on a spring. Sneak and use it in the air to clear it. An ore that no pad can make is refused with a message.
- With a chosen ore, the loader's screen gets a minus and a plus for qubits: 0 to 128 in steps of 16. The setting stays on the disk.
- Each 16 qubits add the ore's own weight once more. Rare ores gain a lot and stay rare. **(call)**

| Ore, with the standard weights | 0 | 32 | 64 | 128 |
|---|---|---|---|---|
| Iron | 10 % | 26 % | 37 % | 51 % |
| Diamond | 2 % | 7 % | 11 % | 18 % |
| Ancient debris | 2 % | 6 % | 9 % | 15 % |

The figures are for the exact block chosen, without ores of other mods, which change them a little. Its deepslate kind still comes at its usual rate. The screen shows the real share.

- The loader holds its qubits while it is on and its pad is whole. With too few free it waits and says so, and spends nothing.
- Settings: `pad.qubitsPerWeight` (16) and `pad.mostQubits` (128). The second also holds for grow and mob pads.

#### Grow pads

- Put a **Growth Disk** in a World Loader. Lay soil on the plates and plant on it.
- Every plant on the pad gets extra growth turns, up to 16 blocks above the plates (`pocket.maxHeight`). Each 8 qubits add the game's own speed once more. **(call)**

| Qubits | Speed | Wheat in rows on wet farmland |
|---|---|---|
| none | 1 × | 24 minutes |
| 16 | 3 × | 8 minutes |
| 32 | 5 × | 5 minutes |
| 64 | 9 × | 3 minutes |
| 128 | 17 × | 1.4 minutes |

The times are averages worked out from the game's rules, not measured.

- Each extra turn costs 1,000 FE. A full pad at 128 qubits takes about 3,000 FE a tick. **(call)**
- When everything is ripe, the pad gives its qubits back until something is planted again.
- A block tag, `grows_on_pad`, says what grows: crops, saplings, nether wart, sugar cane, cactus, bamboo, cocoa, sweet berries, kelp and chorus flowers. Packs can add to it. Nothing outside the tag is touched, so machines of other mods are not sped up.
- The game rule `random_tick_speed` counts. At 0 nothing grows.
- It works inside stored worlds, where the walls give enough light.
- Settings: `pad.qubitsPerGrowth` (8) and `pad.growthFe` (1,000).

#### Jump pads

- Use a **Jump Disk** on the World Loader of the pad to go to, then put it in the loader of the pad to leave from. For the way back, do the same the other way round.
- Stand on the pad for two seconds and you arrive on the other pad, at the same place if it is free and otherwise at the nearest free one. Step off first to cancel. **(call)**
- After arriving you must step off the pad before it takes you again, so nobody bounces.
- What you ride comes along.
- The pad holds 16 qubits while it is ready, and each jump costs 100,000 FE. Both are the same for any distance. **(call)**
- The far chunk is loaded while you stand and wait. The far pad needs no quantum computer to receive.
- **Who may jump:** players with the right to look at the network at both ends. To set a disk you need the right to manage the far loader.
- **Safe to arrive:** the far loader must be on, and its slot empty or with a Jump Disk in it. So nobody lands in lava, ore or a herd of mobs that a pad has made.
- **Stored worlds** have their own ways in and out. A jump pad inside one does not work, and no disk can be set on a loader inside one.
- Distance and other dimensions follow the settings of entangled links, `link.maxDistance` and `link.otherDimensions`. Settings of its own: `jump.qubits` (16), `jump.fe` (100,000), `jump.waitTicks` (40) and `jump.on` (on).

#### Mob pads

- Use a **Mob Disk** on a mob to set its kind. Only the kind is kept, not its gear, name or trades. Put the disk in a World Loader.
- Every 10 seconds the pad makes one mob for each 16 qubits, up to 8. **(call)**
- A mob costs 2,000 FE for each point of its health: 40,000 for a zombie, 80,000 for an enderman. **(call)**
- It needs no player near and no darkness. A mob that lives in water needs water on the pad.
- **A limit:** one loader makes no more while 32 of its mobs are alive. It is kept over a restart. **(call)**
- An entity tag, `not_on_pad`, says what cannot be copied: bosses, the warden, villagers and wandering traders, and whatever other mods mark as not to be captured. **(call)**
- The pad makes no hostile mobs on Peaceful, and none at all while the game rule `spawner_blocks_work` is off. Mobs count as coming from a spawner, so other mods can treat them that way.
- In a stored world it gives a whole mob farm on one disk.
- Settings: `pad.qubitsPerMob` (16), `pad.mobFePerHealth` (2,000) and `pad.mostMobs` (32, and 0 turns mob pads off).

#### Terminal anywhere

- The quantum computer gets a **Remote** button, off at first. Changing it needs the right to manage.
- While it is on, a Portable Terminal linked to that network opens anywhere, in every dimension and inside stored worlds.
- An access point in range is used first and costs no qubits.
- Out of range, an open terminal holds 8 qubits. It gives them back within two seconds of closing.
- Rights are those of the network, checked for every action as now. The battery drains as now and charges only near an access point.
- While Remote is on and the computer has started, its own chunk and the eight round it stay loaded, as with a running world. What stands further away is only there while somebody is near. **(call)**
- If qubits run short the screen closes, and what is on the pointer goes back to the player.
- Settings: `portable.remoteQubits` (8) and `portable.remoteKeepLoaded` (on).

### Everything new at a glance

| Thing | Made from | Set by | Qubits | Energy |
|---|---|---|---|---|
| Quantum Sensor (block) | Quantum glass and casing, sculk sensor, quantum chip, netherite, heavy cable | Its screen | 16 for each chunk of range, while it scans | 40,000 FE a chunk |
| Ore Disk (there now) | As now | Use on an ore | 0 to 128 | 20,000 FE a block, as now |
| Growth Disk | World Disk, bone blocks, hay, golden carrots, moss | Nothing to set | 16 to 128 | 1,000 FE a turn |
| Jump Disk | World Disk, ender pearls, ender eyes, Entangled Link | Use on the far World Loader | 16 | 100,000 FE a jump |
| Mob Disk | World Disk, bone blocks, wither skeleton skull, echo shards, rotten flesh | Use on a mob | 16 to 128 | 2,000 FE for each point of health |
| Remote (button) | Nothing | On the quantum computer | 8 for each open terminal out of range | The terminal's own battery, as now |

A started quantum computer has 256 qubits and lends at most 255. That is, for example, a full ore pad (128), a grow pad at 64, two jump pads (32) and three players with terminals (24), with 7 to spare and no stored world.

| Setting | Standard | What it does |
|---|---|---|
| `pad.mostQubits` | 128 | Most qubits one disk can be set to |
| `pad.qubitsPerWeight` | 16 | Qubits that add the ore's own weight once more |
| `pad.qubitsPerGrowth` | 8 | Qubits that add the usual growing speed once more |
| `pad.growthFe` | 1,000 | FE for each extra growth turn |
| `pad.qubitsPerMob` | 16 | Qubits for each mob in a round |
| `pad.mobFePerHealth` | 2,000 | FE for each point of a mob's health |
| `pad.mostMobs` | 32 | Living mobs of one loader. 0 turns mob pads off |
| `jump.on` | on | Whether jump pads work |
| `jump.qubits` | 16 | Qubits a ready jump pad holds |
| `jump.fe` | 100,000 | FE for each jump |
| `jump.waitTicks` | 40 | How long to stand on the pad |
| `portable.remoteQubits` | 8 | Qubits an open terminal out of range holds |
| `portable.remoteKeepLoaded` | on | Remote keeps the computer's nine chunks loaded |
| `sensor.mostChunks` | 8 | Greatest range. 0 turns the sensor off |
| `sensor.qubitsPerChunk` | 16 | Qubits for each chunk of range |
| `sensor.fePerChunk` | 40,000 | FE for each chunk read |
| `sensor.slicesPerTick` | 1 | How fast it reads |
| `sensor.openSpace` | on | Whether it shows open space |

Packs also get the block tags `grows_on_pad` and `not_sensed`, the entity tag `not_on_pad` and the structure tag `sensed`.

### Edge cases

| Case | What happens |
|---|---|
| A world starts while a sensor scans | The world gets its qubits. The scan waits and goes on when there is room. |
| All qubits are used by worlds | The terminal says there are too few free qubits. No world stops. |
| The disk is taken out or the loader is switched off | Its loan ends within two seconds. |
| Two loaders and one computer | Each has its own loan. The second waits if there is no room. |
| Pack removes the chosen ore or mob | An Ore Disk works as a plain one and a Mob Disk waits. Neither holds qubits. |
| A tree grows on a grow pad | It grows as anywhere else and may reach over the edge. |
| A plant has no room, light or water | It gets its turns and does not grow, as in the game. The energy is spent. |
| The far loader is broken or moved | The jump pad says so when somebody stands on it. Nothing is spent. |
| The far pad has no free place | Nobody jumps, and the pad says so. |
| Several players stand on the pad | Each has their own two seconds and pays for their own jump. |
| Right taken away after a disk was set | That player no longer jumps. |
| Mobs are led away from a mob pad | They count against the limit while they are alive and loaded in that dimension. In unloaded land they do not. |
| Slimes split, or a mob arrives with a rider | The extra mobs do not count against the limit. |
| Sensor in the Nether or the End | In the Nether all space under the roof counts as open. In the End the void under an island does not. |
| Terminal out of range, base not loaded | "No signal", as now. |

### Art

- The sensor block is drawn in `tools/build_all_blocks.py` and `tools/build_3d_models.py`, in the style of `docs/STYLE_LANGUAGE.md`. A mock-up goes to the owner before it goes in.
- Grow, jump and mob pads use the World Loader as it is. Each disk needs one item picture, in the style of the Ore Disk. The owner sees them first.
- Screens use the widgets and colours there are now.

### Left to the builder

- How the reading is packed for saving, as long as the size limit holds.

---

## Part 2: Build

**Architecture:** A small class in `core` (`QubitLoans`) lends out what a quantum computer has left after its worlds. A loan ends by itself unless its holder asks again, so nothing is saved or cleaned up. Every feature asks for a loan through `Lending`. The pads are all work of the World Loader: one disk and one small class for each kind. The sensor's map is a plain `core` class (`Survey`) that a block entity fills a slice at a time.

**Tech Stack:** Java, Minecraft 26.4.1, NeoForge, JUnit in `core`, the mod's own game tests, Python data and art scripts.

### Global Constraints

- Branch `port/26.4.1` only. The other `port/*` branches get a hand copy later.
- Never stage, commit, branch or stash. Leave all work uncommitted for the owner's review. No AI attribution anywhere.
- **The tree holds other work that is not committed:** the new screens from the UI design and the OS drives. Both touch files this build changes: `LoaderMenu`, `LoaderScreen`, `QuantumMenu`, `QuantumScreen`, `polish.py`, `SharedGameTests`. This plan is written against the new screens. Do not start until the owner says that work is settled, never undo or overwrite any of it, and read each of those files again before changing it.
- New screens follow section 1 of the UI design: only pictures of the widget sheet, colours of `Theme`, sizes of `menu/Layout`, and `quantum()` true for the violet strip.
- "A loan lasts 40 ticks from the last time its holder asked."
- "Worlds come first, because players may be inside." No loan may ever stop a world.
- "The last free qubit is never lent."
- The sensor never loads or generates a chunk.
- "Nothing outside the tag is touched, so machines of other mods are not sped up."
- "One loader makes no more while 32 of its mobs are alive."
- No jump may lead into or out of a stored world.
- Rights are checked on the server for every action: `MANAGE` to change a setting or start a scan, `VIEW` to look.
- Text is UK English and lives in `tools/data/features/*.py` through `text(...)`. Every new setting also gets an `option(...)` line in `polish.py`, and the new sections `jump` and `sensor` a name in the list at its top. The words for `pad` there name only ore and fluid disks and have to change. Never edit `common/src/generated` by hand; run `python tools/data/build.py`.
- Comments explain why. Match the surrounding style.

**Test commands**

- Core: `sh tools/coretest.sh quantum` or `sh tools/coretest.sh sensor`, which print a tree and end with `0 tests failed`.
- Game tests: `./gradlew :neoforge:runGameTestServer`, which exits 0 and logs that all required tests passed. It runs the whole suite, so run it only where a step says so.
- Tests in `common` do not compile until the code of their task exists. That is their failing state; do not run the server to see it.

### Review Focus

1. **A fault while qubits are only lent.** With every free qubit lent and no job or world, a power cut must still damage the QPU. Today that check looks at free qubits and worlds only. (Task 1, `lentQubitsCountAsWork`)
2. **Redstone ore.** It reacts to a click itself, so an ordinary item never gets its turn. Choosing it with an Ore Disk must work. (Task 2, `oreDiskIsSetOnOre`)
3. **Two jump pads that point at each other.** A player who arrives and stands still must stay. (Task 4, `jumpDoesNotBounce`)
4. **A far pad that is not loaded.** The server must not stop to load it, and nobody may arrive before it is there. (Task 4, `jumpWaitsForTheFarChunk`)
5. **Mobs that react to a click themselves,** such as horses, villagers and tamed wolves. A Mob Disk must act first. (Task 5, `mobDiskIsSetOnAMob`)
6. **A restart with a full mob pad.** It must not make 32 more. (Task 5, `mobLimitSurvivesASave`)
7. **A stranger's terminal.** One whose owner lost the right to look must not open, and must not take qubits by trying. (Task 6, `remoteTerminalNeedsTheRight`)
8. **The sensor's chunk unloads in mid-scan.** It goes on where it was and keeps what it had read. (Task 8, `scanSurvivesASave`)
9. **A scan at the edge of the loaded land.** Missing chunks are counted and left out, and nothing is generated. (Task 8, `scanLoadsNothing`)

### Files

| File | Responsibility |
|---|---|
| `core/.../core/quantum/QubitLoans.java` (new) | Who holds how many qubits, and when that ends |
| `core/.../core/quantum/OreMix.java` (new) | Picks ores by weight, with one of them favoured |
| `core/.../core/sensor/Survey.java` (new) | What a sensor has read, and its bytes |
| `common/.../quantum/Lending.java` (new) | Finds a computer on a network that can lend |
| `common/.../quantum/{Cryostat,QuantumMenu}.java`, `client/quantum/QuantumScreen.java` | Lends, lists loans, Remote button |
| `common/.../pocket/{Pockets,PadOre,Disks,WorldLoader,LoaderMenu}.java`, `client/pocket/LoaderScreen.java` | The favoured ore, and what all pads share: qubits on the disk, the loan, the screen |
| `common/.../pocket/{PadGrowth,PadJump,PadMobs}.java` (new) | One kind of pad each |
| `common/.../wifi/{Wifi,PortableAccess}.java` | The terminal out of range |
| `common/.../sensor/{Sensing,QuantumSensor,GroundReader,SensorMenu}.java` (new) | The block, reading a slice, the menu |
| `common/.../client/sensor/{SensorClient,SensorScreen}.java` (new) | The map |
| `common/.../test/{LendingTests,SensorTests,PadTests}.java` (new), `PocketTests`, `WifiTests` | Game tests |
| `tools/data/features/sensor.py` (new), `pocket.py`, `quantum.py`, `wifi.py`, `polish.py` | Text, recipe, tags, models, settings |

`...` stands for `src/main/java/dev/siliconics`.

### Stages

At the end of each stage the owner gets a playable build and tries it before the next one starts, as `docs/BUILD_PLAN.md` asks.

| Stage | Tasks | What the owner can try |
|---|---|---|
| 1. Qubits that are held | 1, 2 | Set an Ore Disk on diamond ore, give it qubits, and see the ore's share and the list on the quantum computer |
| 2. The new pads | 3, 4, 5 | Grow a wheat field, jump to the Nether and back, run a mob farm inside a stored world |
| 3. The terminal | 6 | Open the base's storage from the Nether |
| 4. The sensor | 7, 8, 9, 10 | Scan the ground and dig where the map says |
| 5. Pictures and the last check | 11 | Everything, with its own pictures |

Stage 1 comes first, because everything asks for a loan. Stages 2, 3 and 4 do not depend on each other and can be swapped or left for later. Within stage 2 the three pads can come in any order. `PadTests` is made by whichever comes first.

### Stage 1: qubits that are held

#### Task 1: Lending qubits

**Files:**
- Create: `core/.../core/quantum/QubitLoans.java`, `common/.../quantum/Lending.java`, `common/.../test/LendingTests.java`
- Modify: `common/.../quantum/Cryostat.java`, `common/.../quantum/QuantumMenu.java`, `common/.../client/quantum/QuantumScreen.java`, `common/.../pocket/Pockets.java` (`Keeper`), `common/.../test/SharedGameTests.java`, `tools/data/features/pocket.py`
- Test: `core/src/test/java/dev/siliconics/core/quantum/QubitLoansTest.java`

**Interfaces:**
- Produces:

```java
/** U is what the screen calls the use. */
public final class QubitLoans<U> {
    public static final int TICKS = 40;
    public record Loan<U>(Object holder, U use, int qubits, long since, long until) {}
    /** Gives, renews or changes a loan. {@code free} is what the worlds leave. False, with the old loan ended, if there is no room. */
    public boolean ask(Object holder, U use, int qubits, int free, long now);
    /** Ends what nobody asked for in time, then the newest until the rest fit. */
    public void settle(int free, long now);
    public boolean holds(Object holder);
    public int lent();
    public List<Loan<U>> all(); // oldest first
    public void clear();
}
// in Pockets.Keeper
boolean lend(Object holder, Component use, int qubits); // false unless started
boolean lendsTo(Object holder);
// quantum/Lending
public static Pockets.@Nullable Keeper lend(@Nullable Network n, Object holder, Component use, int qubits);
```

`free` is always `total - worlds.qubits() - 1`, never below 0. The `1` is the qubit that is never lent.

- [ ] **Step 1: Write the core test**

```java
private final QubitLoans<String> loans = new QubitLoans<>();

@Test void endsUnlessAskedForAgain() {
    assertTrue(loans.ask("a", "x", 10, 100, 0));
    loans.settle(100, 40); assertEquals(10, loans.lent());
    loans.settle(100, 41); assertEquals(0, loans.lent());
}
@Test void renewingKeepsItsPlace() {
    loans.ask("a", "x", 10, 100, 0); loans.ask("b", "x", 10, 100, 1); loans.ask("a", "x", 10, 100, 30);
    assertEquals(List.of("a", "b"), loans.all().stream().map(QubitLoans.Loan::holder).toList());
}
@Test void newestEndsFirst() {
    loans.ask("a", "x", 60, 100, 0); loans.ask("b", "x", 40, 100, 1);
    loans.settle(70, 2);
    assertTrue(loans.holds("a")); assertFalse(loans.holds("b"));
}
@Test void noRoomGivesNothing() {
    loans.ask("a", "x", 60, 100, 0);
    assertFalse(loans.ask("b", "x", 41, 100, 0)); assertEquals(60, loans.lent());
}
@Test void changedAmountCountsOnce() {
    loans.ask("a", "x", 60, 100, 0);
    assertTrue(loans.ask("a", "x", 100, 100, 1)); assertEquals(100, loans.lent());
}
```

- [ ] **Step 2:** Run `sh tools/coretest.sh quantum`. Expected: does not compile, `QubitLoans` is missing.
- [ ] **Step 3: Implement `QubitLoans`** with a `LinkedHashMap` by holder. Run the tests again. Expected: pass.
- [ ] **Step 4: Write the game tests** in `LendingTests`, with the `computer(Bench)` helper of `PocketTests` made package-private.
  - `loanLeavesOneQubit`: on a started computer `lend` of 256 is false and of 255 is true. After two ticks `qubits()` is 1.
  - `loanEndsByItself`: 45 ticks after the last `lend`, `qubits()` is 256 again.
  - `worldComesBeforeLoans`: with 200 lent, a disk whose world needs 64 is put in. Within 45 ticks its status is `RUNNING` and `lendsTo` is false, though the holder asks every tick.
  - `lentQubitsCountAsWork`: lend 255, ask every tick, then take the power away until it stops. The QPU has 115 qubits. The same without a loan leaves 128.
  - `notStartedLendsNothing`: with an empty capacitor `lend` is false.
- [ ] **Step 5: Implement in `Cryostat`.** Time is `server.getTickCount()`, because holders are in other dimensions. In `serverTick`, after `worlds.tick`, call `loans.settle(...)` and set `offering = total - worlds.qubits() - loans.lent()`. The three places that test `offering > 0 || worlds.qubits() > 0` also test `loans.lent() > 0`, and `busy()` is true while anything is lent. `unform` and an empty QPU slot clear the loans. `Lending.lend` first asks the seat that `lendsTo` the holder, then the others in the order of `n.all(Pockets.Seat.class)`.
- [ ] **Step 6: Show it.** `QuantumMenu` writes the loans as name and amount, at most 12, and the number of qubits the worlds use. Pointing at the qubit count in `QuantumScreen` gives the list of `mockup_10`: `quantum.used_by` = `%s: %s qubits`, `quantum.worlds` = `Stored worlds`, `quantum.never_lent` = `One qubit always stays free`.
- [ ] **Step 7:** Run `python tools/data/build.py`, then `./gradlew :neoforge:runGameTestServer`. Expected: all pass.

#### Task 2: Tuned ore pads

**Files:**
- Create: `core/.../core/quantum/OreMix.java`
- Modify: `common/.../pocket/{PadOre,Pockets,Disks,WorldLoader,LoaderMenu}.java`, `common/.../client/pocket/LoaderScreen.java`, `tools/data/features/{pocket,polish}.py`, `guide/en_gb/pads.md`
- Test: `core/src/test/java/dev/siliconics/core/quantum/OreMixTest.java`, `common/.../test/PocketTests.java`

**Interfaces:**
- Consumes: `Lending.lend` from Task 1.
- Produces, where `PAD_QUBITS`, `borrow`, `Status.good` and the action `QUBITS` are for Tasks 3 to 5 as well:

```java
public final class OreMix<T> {
    public void add(List<T> kinds, int weight);      // the kinds share the weight; a kind may be added more than once
    public boolean has(T kind);
    public void favour(T kind, double factor);       // multiplies its weight; replaces an earlier favour
    public double share(T kind);                     // 0 to 1
    public @Nullable T pick(DoubleSupplier random);  // null if empty
}
// Pockets
Reg.Entry<DataComponentType<Identifier>> ORE;         // component "pad_ore", as FLUID is made
Reg.Entry<DataComponentType<Integer>> PAD_QUBITS;     // component "pad_qubits"
PAD_QUBITS_PER_WEIGHT = "pad.qubitsPerWeight" 16 (1 to 1_000_000), PAD_MOST_QUBITS = "pad.mostQubits" 128 (0 to 1_000_000)
// PadOre
static OreMix<Block> mix(RegistryAccess registries);
// WorldLoader
int qubits();                 // PAD_QUBITS of the disk, held to 0 to PAD_MOST_QUBITS
void qubits(int wanted);      // sets it on the disk
boolean borrow(int qubits);   // Lending.lend(feed.network(), feed.id(), disk().getHoverName(), qubits) != null
enum Status { ...; final boolean good; }
```

`PadOre.pick` goes; `WorldLoader.fill` picks from the mix. The factor is `1 + qubits / PAD_QUBITS_PER_WEIGHT`, as a double.

- [ ] **Step 1: Write the core test**

```java
@Test void favourRaisesTheShareAndNeverFillsThePad() {
    OreMix<String> m = new OreMix<>();
    m.add(List.of("iron", "deep_iron"), 24); m.add(List.of("diamond"), 8);
    assertEquals(.25, m.share("diamond"), 1e-9);
    m.favour("diamond", 3);
    assertEquals(.5, m.share("diamond"), 1e-9);
    m.favour("diamond", 1_000_000);
    assertTrue(m.share("diamond") < 1);
}
@Test void kindInTwoListsAddsUp() {
    OreMix<String> m = new OreMix<>();
    m.add(List.of("iron"), 10); m.add(List.of("iron", "zinc"), 20);
    assertEquals(20 / 30., m.share("iron"), 1e-9);
}
@Test void picksFollowTheShares()  // 10_000 picks from new Random(1): each kind within .02 of share()
@Test void emptyPicksNothing()     // pick gives null, share gives 0
```

- [ ] **Step 2:** Run `sh tools/coretest.sh quantum`, see it fail to compile, implement `OreMix`, and run it again. Expected: pass.
- [ ] **Step 3: Write the game tests**
  - `oreDiskIsSetOnOre`: clicking `redstone_ore`, then `iron_ore`, sets each in turn. Clicking `stone` changes nothing and gives the message `siliconics.ore_disk.refused`. Sneak and use in the air removes the component. The qubits stay when only the ore changes.
  - `tunedPadHoldsQubits`: a disk with `iron_ore` and 128 on a pad served by a started computer. While it runs `qubits()` is 128. After `toggle()` and 45 ticks it is 256.
  - `tunedPadWaitsForQubits`: with 200 lent to another holder, the status is `NO_QUBITS`, the pad is empty and the loader's energy is unchanged.
  - `unknownChoiceIsPlain`: a disk naming `gone:ore` fills the pad and `qubits()` stays 256.
  - `strangerCannotTune`: `QUBITS` from a player without `MANAGE` changes nothing.
- [ ] **Step 4: Set the disk.** `Disks.Ore` becomes a `HandTool`, so it acts before the block reacts, and needs the text `item.siliconics.ore_disk.hint` = `Use it on an ore to favour that ore. Sneak and use it in the air to clear it`. The tooltip shows the ore and its qubits.
- [ ] **Step 5: Run the loader.** In `fill`, once the pad is known to be whole, a disk with a known ore and more than 0 qubits calls `borrow`. False gives the new `Status.NO_QUBITS`. `LoaderScreen.fine` tests `status.ordinal() <= 4` today, which breaks once states are added, so `Status` gets the flag `good`: true for `IDLE` to `FULL`. The loader looks every 20 ticks, which keeps a 40-tick loan alive.
- [ ] **Step 6: The screen.** `LoaderMenu` gets action `QUBITS = 6` with a `varInt`, which calls `loader.qubits(...)`, and sends the share. Build the rows of `mockup_08`, for all pads at once: at `HEIGHT_Y` what the disk is set to, in `Theme.QUANTUM`; at a new `QUBITS_Y = TOP + Layout.SLOT + Layout.GAP` the text `loader.qubits` = `%s qubits` from `LEFT + 1` and two buttons of `STEP` at the right end of `WIDE`, in steps of 16; at `ABOVE` what the qubits bring, here `loader.share` = `%s %% of the pad`. The qubits need a row of their own, because next to the slot there are only 44 pixels and "128 qubits" is wider. An Ore Disk without an ore shows only the size of the pad, as now. Other text: `loader.status.no_qubits` = `Too few free qubits`, `ore_disk.set` = `Favours %s`, `ore_disk.refused` = `%s cannot be made on a pad`, `ore_disk.cleared` = `Favours no ore`.
- [ ] **Step 7:** Add three lines to `pads.md` under Ore. Run `python tools/data/build.py`, then `./gradlew :neoforge:runGameTestServer`. Expected: all pass.

### Stage 2: the new pads

#### Task 3: Grow pads

**Files:**
- Create: `common/.../pocket/PadGrowth.java`, `common/.../test/PadTests.java`
- Modify: `common/.../pocket/{Pockets,Disks,WorldLoader}.java`, `common/.../client/pocket/LoaderScreen.java`, `common/.../test/SharedGameTests.java`, `tools/data/features/{pocket,polish}.py`, `guide/en_gb/pads.md`

**Interfaces:**
- Consumes: `borrow`, `qubits`, `Status.good` and `LoaderMenu.QUBITS` from Task 2.
- Produces:

```java
// Pockets
GROWTH_DISK = Reg.item("growth_disk", Disks.Growth::new);
TagKey<Block> GROWS = siliconics:grows_on_pad;
PAD_QUBITS_PER_GROWTH = "pad.qubitsPerGrowth" 8 (1 to 1_000_000), GROWTH_FE = "pad.growthFe" 1_000
// PadGrowth: called every 20 ticks with a whole pad
static WorldLoader.Status run(WorldLoader loader, ServerLevel level, Pad pad);
/** Extra turns for one plant at each look. */
static double turns(int qubits, int randomTickSpeed); // qubits / PAD_QUBITS_PER_GROWTH * randomTickSpeed * 20 / 4096
// Status: NO_PLANTS (not good), RIPE (good), GROWING (good)
```

- [ ] **Step 1: Write the game tests** in `PadTests`, each with a started computer and wet farmland on the plates. Tests run side by side in one level, so none of them changes a game rule. They set `pad.qubitsPerGrowth` to 1 instead and wait until it happens, for at most 1,200 ticks.
  - `growthFollowsTheRule`: `turns(128, 3)` is 0.234 to three places with the standard setting, and `turns(128, 0)` is 0.
  - `growPadGrowsWheat`: with 128 qubits every plant on the pad gets ripe, and `qubits()` was 128 on the way.
  - `growPadGivesQubitsBack`: with only ripe wheat the status is `RIPE`, and after 45 ticks `qubits()` is 256 and the energy no longer falls.
  - `growPadLeavesTheRest`: a budding amethyst and a copper block on the pad stay as they are for 200 ticks, and the status is `NO_PLANTS`.
  - `growPadGrowsATree`: an oak sapling with room becomes a log.
  - `growPadWaitsForEnergy`: with an empty store the status is `CHARGING` and nothing grows.
- [ ] **Step 2: Implement `PadGrowth`.** Go over `Mover.box(pad.low(), pad.space(Pockets.MAX_HEIGHT.get()))` and collect states that are in `GROWS` and `isRandomlyTicking()`. None in the tag gives `NO_PLANTS`, none that still tick gives `RIPE`; both return before `borrow`. The wanted turns for each plant come from `turns`: do the whole part, then one more by chance. Read the state again before every turn, because the last one may have changed it, and stop once it no longer ticks. Call `state.randomTick(level, pos, level.getRandom())` and take `GROWTH_FE` for each turn. Too little for one turn gives `CHARGING`.
- [ ] **Step 3: Take the disk.** `WorldLoader.canPlaceItem` and the test for fill disks in `serverTick` accept it. `fill` first looks for the computer and the pad as now, then hands over to `PadGrowth.run`. A new disk starts at 16 qubits, and the screen steps from 16 to `PAD_MOST_QUBITS`. The rows are those of Task 2: `loader.plants` = `Plants`, the qubits, and `loader.growth`.
- [ ] **Step 4: Data.** Recipe `shaped("growth_disk", ["bhb", "gwg", "bmb"], {"b": "minecraft:bone_block", "h": "minecraft:hay_block", "g": "minecraft:golden_carrot", "w": "world_disk", "m": "minecraft:moss_block"})`. Tag `grows_on_pad`: `#minecraft:crops`, `#minecraft:saplings`, `nether_wart`, `sugar_cane`, `cactus`, `bamboo`, `bamboo_sapling`, `cocoa`, `sweet_berry_bush`, `kelp`, `chorus_flower`. Text: `growth_disk.tip` = `Makes plants on a pad grow faster`, `loader.status.no_plants` = `Nothing on the pad can grow`, `loader.status.ripe` = `Everything is ripe`, `loader.status.growing` = `Growing`, `loader.growth` = `%s × the speed`. Until Task 11 the item uses the picture of the Ore Disk.
- [ ] **Step 5:** `pads.md` gets a section "Crops and saplings", the new title "Pads", the disk in its `items:` line and its recipe at the end. Run `python tools/data/build.py`, then `./gradlew :neoforge:runGameTestServer`. Expected: all pass.

#### Task 4: Jump pads

**Files:**
- Create: `common/.../pocket/PadJump.java`, `guide/en_gb/jump_pads.md`
- Modify: `common/.../pocket/{Pockets,Disks,WorldLoader,LoaderMenu}.java`, `common/.../far/Links.java` (`outOfReach` becomes public), `common/.../client/pocket/LoaderScreen.java`, `tools/data/features/{pocket,polish}.py`, `guide/en_gb/server_settings.md`
- Test: `common/.../test/PadTests.java`

**Interfaces:**
- Consumes: `borrow` and `Status.good` from Task 2, `Links.outOfReach(GlobalPos, GlobalPos)`.
- Produces:

```java
// Pockets
JUMP_DISK = Reg.item("jump_disk", Disks.Jump::new);
Reg.Entry<DataComponentType<GlobalPos>> JUMP;   // component "pad_jump": the far loader
JUMP_ON = "jump.on" true, JUMP_QUBITS = "jump.qubits" 16 (0 to 1_000_000), JUMP_FE = "jump.fe" 100_000, JUMP_WAIT = "jump.waitTicks" 40 (0 to 1_200)
// PadJump: one for each loader, not saved
final class PadJump {
    /** Every 5 ticks, with the pad that was found at the last look. */
    void tick(WorldLoader loader, ServerLevel level, Pad pad, GlobalPos to);
    /** Marks somebody who has just arrived here. They have to step off before the pad takes them. */
    void arrived(UUID who);
}
// Status: NO_TARGET, SWITCHED_OFF (not good), READY (good)
```

- [ ] **Step 1: Write the game tests.** Two pads of 3 × 3 with a loader each, 20 blocks apart, and one started computer.
  - `jumpMovesAPlayer`: after 45 ticks on the pad the player stands on the other one, at the same place in it. The loader has 100,000 FE less and `qubits()` is 240.
  - `jumpDoesNotBounce`: with disks both ways, the player stays on the second pad for 200 ticks. After a step off and on again they go back.
  - `jumpIsCancelledByLeaving`: off after 30 ticks, nothing happens and nothing is spent.
  - `jumpFindsAFreePlace`: with a block at the same place on the far pad the player arrives beside it. With the far pad full up to the build height that `PadJump` looks at, nobody jumps and the note is `jump_no_room`.
  - `jumpBringsTheMount`: a player on a horse arrives still riding it, and one jump is paid.
  - `jumpNeedsTheRight`: without `VIEW` at the near end, and then at the far end, the player stays. `Disks.Jump` used on a loader by a player without `MANAGE` sets nothing.
  - `jumpAvoidsWorkingPads`: with a Fluid Disk in the far loader, or the far loader switched off, nobody jumps.
  - `jumpStaysOutOfWorlds`: the disk is refused on a loader in the pocket dimension, and a loader there with a set disk moves nobody.
  - `jumpWaitsForTheFarChunk`: with a target 2,000 blocks away in unloaded land and a loader placed there beforehand, the level's `getChunkNow` is null at the first tick and the player arrives once it is not.
- [ ] **Step 2: Set the disk.** `Disks.Jump` is a `HandTool`, so the loader's screen does not open. On a `WorldLoader` it checks, in this order: the pocket dimension, `player.mayInteract`, `loader.allows(player, Right.MANAGE)`. Sneak and use in the air clears it. A disk that points at the loader it lies in gives `NO_TARGET`.
- [ ] **Step 3: Implement `PadJump`.** Keep a `Map<UUID, Long>` of when each player stepped on. Drop whoever is no longer on the pad, and give an arrival the value `Long.MAX_VALUE`. On the first tick of a wait, ask for the far land with `addTicketWithRadius(TicketType.PORTAL, chunk, 3)` and never call anything that loads a chunk at once. When the wait is over and the far loader's chunk is there, check the far end: a `WorldLoader`, on, its slot empty or with a Jump Disk, a whole pad, `Links.outOfReach`, and `VIEW` at both ends. The place is the offset from `low`, held to the size of the far pad, then outwards by distance; in each column go up from the plates to 16 blocks and take the first where `noCollision` holds for the box of what travels and it holds no fluid.
- [ ] **Step 4: Move.** Mark the arrival on the far loader first. The mount is `player.getRootVehicle()`; move that with `teleport(new TeleportTransition(...))`, which brings its riders, and keep the way they look. Take `JUMP_FE` only if it returned something, because another mod may stop it. Every player on the mount is marked, but one jump is paid. Play `Sounds.QUANTUM_LINK` at both ends. While waiting, the player sees `jump.wait` = `Jumping in %s`.
- [ ] **Step 5: Run it.** While a set Jump Disk lies in the loader and the pad is whole, it calls `borrow(JUMP_QUBITS)` at every 20-tick look. `PadJump.tick` runs every 5 ticks only while the status is `READY`. With `jump.on` off the status is `SWITCHED_OFF`. The rows are those of Task 2, without the two buttons: the dimension, the qubits it holds, and the place. The dimension's name is `Component.translatableWithFallback("dimension.<namespace>.<path>", path)`; `pocket.py` supplies the three of the game.
- [ ] **Step 6: Data.** Recipe `shaped("jump_disk", ["pep", "ewe", "plp"], {"p": "minecraft:ender_pearl", "e": "minecraft:ender_eye", "w": "world_disk", "l": "entangled_link"})`. Notes appear under `loader.` and are also shown to the player on the pad: `loader.jump_no_room`, `loader.jump_far_off`, `loader.jump_far_busy`, `loader.jump_gone`, `loader.jump_no_right`, `loader.jump_in_world`. Other text: `loader.status.ready` = `Ready. Stand on the pad to jump`, `jump_disk.set`, `jump_disk.cleared`, `jump_disk.holds`, `loader.status.no_target` and `loader.status.switched_off`. `server_settings.md` says that `link.maxDistance` and `link.otherDimensions` hold for jump pads too.
- [ ] **Step 7:** Write `jump_pads.md` in category `quantum`, with `items: jump_disk` and its recipe. Run `python tools/data/build.py`, then `./gradlew :neoforge:runGameTestServer`. Expected: all pass.
- [ ] **Step 8: Try it.** Run `./gradlew :neoforge:runClient`. Jump within the Overworld and to the Nether and back, on foot and on a horse. The view stays the way the player looked and nobody falls through the pad.

#### Task 5: Mob pads

**Files:**
- Create: `common/.../pocket/PadMobs.java`
- Modify: `common/.../Hooks.java`, `common/.../pocket/{Pockets,Disks,WorldLoader}.java`, `common/.../client/pocket/LoaderScreen.java`, `neoforge/.../SiliconicsNeoForge.java`, `tools/data/features/{pocket,polish}.py`, `guide/en_gb/pads.md`
- Test: `common/.../test/PadTests.java`

**Interfaces:**
- Consumes: `borrow`, `qubits` and `LoaderMenu.QUBITS` from Task 2.
- Produces:

```java
// Hooks: a player clicks an entity, before the entity reacts. The first that is not PASS counts.
public interface EntityUse { InteractionResult use(Player player, Entity entity, InteractionHand hand); }
public static final List<EntityUse> ENTITY_USED;
// Pockets
MOB_DISK = Reg.item("mob_disk", Disks.Mob::new);
Reg.Entry<DataComponentType<Identifier>> MOB;   // component "pad_mob"
TagKey<EntityType<?>> NOT_ON_PAD = siliconics:not_on_pad;
PAD_QUBITS_PER_MOB = "pad.qubitsPerMob" 16 (1 to 1_000_000), MOB_FE = "pad.mobFePerHealth" 2_000, MOST_MOBS = "pad.mostMobs" 32 (0 to 1_000)
// PadMobs: one for each loader. The ids of its mobs are saved with the loader.
final class PadMobs { WorldLoader.Status run(WorldLoader loader, ServerLevel level, Pad pad, EntityType<?> kind); void save(ValueOutput out); void load(ValueInput in); }
// Status: NO_MOB, PEACEFUL, NO_ROOM (not good), CROWDED (good). SWITCHED_OFF is there from the jump pads
```

- [ ] **Step 1: Write the game tests**
  - `mobDiskIsSetOnAMob`: used on a cow, a horse and a villager. The first two set it and nobody mounts the horse. The villager gives `mob_disk.refused` and no trading screen opens.
  - `mobPadMakesMobs`: a zombie disk with 32 qubits makes 2 zombies on the pad, in full daylight, and takes 80,000 FE. `qubits()` is 224.
  - `mobPadStopsAtItsLimit`: with `pad.mostMobs` 4 and 128 qubits there are 4 after three rounds and the status is `CROWDED`. After one is killed there are 4 again.
  - `mobLimitSurvivesASave`: save and load the loader with 4 of 4 alive. No fifth comes.
  - `mobPadRespectsPeaceful`: set Peaceful, call `PadMobs.run` and set the difficulty back, all in one tick, because the other tests share it. On Peaceful a zombie disk gives `PEACEFUL` and spends nothing. A cow disk works.
  - `mobPadNeedsRoom`: an iron golem disk on a pad with a ceiling two blocks high gives `NO_ROOM` and spends nothing.
- [ ] **Step 2: The click.** Pass `PlayerInteractEvent.EntityInteract` on to `ENTITY_USED`, and cancel it with the result if that is not `PASS`. Only a Mob Disk in the hand answers. A kind may be set if the entity is a `Mob`, `canSummon()` is true, and its type is not in `not_on_pad`.
- [ ] **Step 3: Implement `PadMobs`.** Drop ids whose entity `level.getEntity(uuid)` does not find or that is dead, but not in the first 100 ticks after loading, because entities load after the block. Health comes from one `kind.create(level, SPAWNER)` that is never added to the level, asked once for each kind. The number is the least of `qubits / PAD_QUBITS_PER_MOB`, what is left of the limit, and what the store can pay. Places are random ones on the pad where `noCollision(kind.getSpawnAABB(...))` holds, and which hold water for the categories that live in it. Make them with `kind.spawn(level, pos, EntitySpawnReason.SPAWNER)`; null means another mod said no, and is not paid. Rounds follow `PAD_SECONDS`, and `pad.mayBuild` is asked first, as for ore.
- [ ] **Step 4: Data.** Recipe `shaped("mob_disk", ["bsb", "ewe", "brb"], {"b": "minecraft:bone_block", "s": "minecraft:wither_skeleton_skull", "e": "minecraft:echo_shard", "w": "world_disk", "r": "minecraft:rotten_flesh"})`. Tag `not_on_pad`: `#c:bosses`, `#c:capturing_not_supported`, `warden`, `villager`, `wandering_trader`. Text for `mob_disk.blank`, `mob_disk.holds`, `mob_disk.set`, `mob_disk.refused` and the states, with `loader.status.crowded` = `Enough of its mobs are alive. It waits until there are fewer`. The rows are those of Task 2: the kind, the qubits, and `loader.mobs` = `%s every %s s`.
- [ ] **Step 5:** `pads.md` gets the disk in its `items:` line, its recipe, and a section "Mobs", which says that nobody has to be near, how many can be alive, and that a mob farm fits on a world disk. `server_settings.md` gets the tag and `pad.mostMobs`. Run `python tools/data/build.py`, then `./gradlew :neoforge:runGameTestServer`. Expected: all pass.

### Stage 3: the terminal

#### Task 6: Terminal anywhere

**Files:**
- Modify: `common/.../wifi/{Wifi,PortableAccess}.java`, `common/.../quantum/{Cryostat,QuantumMenu}.java`, `common/.../client/quantum/QuantumScreen.java`, `common/.../pocket/Pockets.java` (`Keeper`), `tools/data/features/{wifi,pocket,polish}.py`, `guide/en_gb/{wifi,quantum_computer}.md`
- Test: `common/.../test/WifiTests.java`

**Interfaces:**
- Consumes: `Keeper.lend` from Task 1.
- Produces: `boolean Keeper.remote()`; `QuantumMenu.REMOTE`, a new action after `PRIORITY`; settings `portable.remoteQubits` (8, 0 to 1,000,000) and `portable.remoteKeepLoaded` (true).

- [ ] **Step 1: Write the game tests.** Each has a started computer with a storage drive on its network, a linked and charged terminal, and the player 200 blocks up.
  - `remoteTerminalOpensAnywhere`: off, it says `portable.no_signal`. After `REMOTE` it opens and shows a stored item, and `qubits()` is 248. With the player in the Nether it opens as well. It works 60 ticks later, and 45 ticks after closing `qubits()` is 256.
  - `remoteTerminalUsesWifiFirst`: beside an access point of that network it opens and `qubits()` stays 256.
  - `remoteTerminalClosesWithoutQubits`: a world that takes all qubits starts while the screen is open. The screen closes, apples on the pointer are back in the inventory, the world is `RUNNING` and the message is `portable.no_qubits`.
  - `remoteTerminalNeedsTheRight`: the player's `VIEW` is taken away after linking. It does not open and `qubits()` is 256 on every tick.
  - `remoteSwitchNeedsTheRight`: `REMOTE` from a player without `MANAGE` changes nothing.
- [ ] **Step 2: Find the way home.** `PortableAccess` looks for an access point first. Without one it finds a `Pockets.Seat` among the devices of `graph().networkOf(link)`, keeps it, and searches again only when that set no longer contains it, because this runs several times a tick. It then checks, in this order: `VIEW`, `remote()`, `started()`, and `lend(owner.getUUID(), name of the player, 8)`. `device()` is the computer's `hub()`.
- [ ] **Step 3: Say what is wrong.** Remote off or base not loaded: `portable.no_signal`. Not started: `portable.computer_off` = `The quantum computer at home is not running`. No room: `portable.no_qubits` = `The quantum computer has too few free qubits`.
- [ ] **Step 4: The switch.** `Cryostat` saves `remote`, false in old saves. `keep(...)` is on while a world runs and `KEEP_LOADED` is set, or while `remote && started` and `portable.remoteKeepLoaded` is set. The button is 44 wide and starts 3 after the last drive slot, at `SLOT_Y + 1`, as in `mockup_10`. That leaves 5 pixels to the temperature. Its text and tip: `quantum.remote` = `Remote`, tip `Portable Terminals of this network work anywhere, for %s qubits each`.
- [ ] **Step 5:** `wifi.md` gets a section "Anywhere", which also says that only the nine chunks round the computer stay loaded. `quantum_computer.md` gets one line. Run `python tools/data/build.py`, then `./gradlew :neoforge:runGameTestServer`. Expected: all pass.

### Stage 4: the sensor

#### Task 7: The survey

**Files:**
- Create: `core/.../core/sensor/Survey.java`
- Test: `core/src/test/java/dev/siliconics/core/sensor/SurveyTest.java`

**Interfaces:**
- Produces:

```java
/** What a sensor has read, in squares of 4 × 4 blocks. */
public final class Survey {
    public static final int CELL = 4, MOST_BYTES = 512 * 1024;
    public static final String OPEN = "open";
    /** How many there are in a square, and the highest of them. */
    public record Spot(int count, int x, int y, int z) {}
    /** A structure: its box from above and its middle. */
    public record Place(String kind, int minX, int minZ, int maxX, int maxZ, int x, int y, int z) {}
    public enum Read { WAITING, DONE, MISSING }

    public Survey(int chunkX, int chunkZ, int range);
    public int range();
    public int side();                                   // squares along one side: (2 * range + 1) * 4
    public List<int[]> order();                          // chunk x and z, nearest first, each once
    public void add(String kind, int x, int y, int z);   // outside the area: ignored
    public void add(Place place);                        // the same place twice counts once
    public void read(int chunkX, int chunkZ, Read how);
    public int count(Read how);
    public List<String> kinds();                         // OPEN first, then by name
    public long total(String kind);                      // blocks, or places
    public @Nullable Spot at(String kind, int column, int row); // for a place: count 1 and its middle
    public byte @Nullable [] save();                     // null if over MOST_BYTES
    public static @Nullable Survey load(byte[] bytes);   // null if it cannot be read
}
```

- [ ] **Step 1: Write the test**

```java
@Test void squareKnowsItsHighest() {
    Survey s = new Survey(0, 0, 1);              // blocks -16 to 31
    s.add("iron", 1, 10, 2); s.add("iron", 3, 40, 0); s.add("iron", 4, 60, 0);
    assertEquals(new Survey.Spot(2, 3, 40, 0), s.at("iron", 4, 4));
    assertEquals(3, s.total("iron"));
}
@Test void worksBelowZero() {
    Survey s = new Survey(-3, -3, 1);            // blocks -64 to -17
    s.add("iron", -64, -50, -17);
    assertEquals(new Survey.Spot(1, -64, -50, -17), s.at("iron", 0, 11));
    s.add("iron", -65, 0, -17); s.add("iron", -16, 0, -17);
    assertEquals(1, s.total("iron"));
}
@Test void ordersFromTheMiddle()     // range 2: 25 chunks, the first is the middle, distance never falls
@Test void placeCoversItsSquares()   // box 0..7 by 0..3 fills 2 squares, total 1, added twice still 1
@Test void savesAndLoads()           // three kinds, a place and a MISSING chunk are equal after load(save())
@Test void badBytesGiveNothing()     // load(new byte[0]) and load of a cut-off save are null
@Test void tooLargeIsNotSaved()      // range 8 with 60 kinds in every square: save() is null
@Test void usualScanFits()           // range 8 with 12 kinds in every square: save() is not null
```

- [ ] **Step 2:** Run `sh tools/coretest.sh sensor`. Expected: does not compile.
- [ ] **Step 3: Implement.** A square is packed as count (up to 65,535), x and z within the square, and y, so about 6 bytes for each entry. Save with a version byte first and pass it through `DeflaterOutputStream`. The limit is on the packed size. Run the tests again. Expected: pass.

#### Task 8: The sensor block

**Files:**
- Create: `common/.../sensor/{Sensing,QuantumSensor,GroundReader}.java`, `tools/data/features/sensor.py`, `common/.../test/SensorTests.java`, `guide/en_gb/quantum_sensor.md`
- Modify: `common/.../Features.java`, `common/.../test/SharedGameTests.java`, `tools/data/features/polish.py`, `tools/models_extra.py`, `guide/en_gb/server_settings.md`

**Interfaces:**
- Consumes: `Lending.lend` from Task 1, `Survey` from Task 7.
- Produces:

```java
// Sensing: SENSOR = MachineBlock.machine("quantum_sensor", QuantumSensor::new, true, null), and the settings
// sensor.mostChunks 8 (0 to 16), sensor.qubitsPerChunk 16, sensor.fePerChunk 40_000, sensor.slicesPerTick 1 (1 to 64), sensor.openSpace true
// tags: block siliconics:not_sensed, worldgen/structure siliconics:sensed
public final class QuantumSensor extends MachineEntity {
    public enum Status { IDLE, WORKING, DONE, SWITCHED_OFF, NO_COMPUTER, NO_QUBITS, NO_POWER, LOST }
    Status status(); int range(); void range(int chunks); boolean scan(); void stop();
    @Nullable Survey survey(); int revision(); // grows whenever the survey does
}
// GroundReader
/** Reads one 16-block slice, from the bottom up. True once the chunk is finished. */
static boolean read(LevelChunk chunk, int slice, boolean[] ground, Survey into);
static String kind(BlockState ore); // the first tag c:ores/<name> by name, or the block id
```

- [ ] **Step 1: Write the game tests.** The land round the test platform belongs to other tests too, so check single squares and never totals.
  - `sensorFindsOre`: three `iron_ore` and one `deepslate_iron_ore` in one 4 × 4 square under the platform. After a scan of range 1 that square has 4 of `c:ores/iron`, with the place of the highest.
  - `sensorFindsOpenSpace`: a closed stone box, 3 wide and 2 high inside and at least 5 below the highest block, gives `OPEN` with its highest air block. With `sensor.openSpace` off there is no such kind.
  - `scanHoldsQubits`: range 4 takes 64 while it works. After `DONE` and 45 ticks all are free.
  - `scanWaitsForQubits`: with too few free, the status is `NO_QUBITS` and no energy goes. It finishes once they are free.
  - `scanLoadsNothing`: with range 8, the loaded chunk count of the level is the same before and after, `count(MISSING)` is above 0, and the status is `DONE`.
  - `scanSurvivesASave`: save and load the block entity in mid-scan. It goes on, and `count(DONE)` does not fall.
  - `sensorSwitchedOff`: with `sensor.mostChunks` 0, `scan()` is false and the status is `SWITCHED_OFF`.
- [ ] **Step 2: Implement `GroundReader`.** Ores are blocks in `#c:ores` but not in `not_sensed`; ask `section.maybeHas` before reading ores. Air counts as open space if it is more than 4 below `Heightmap.Types.OCEAN_FLOOR` of its column and `ground` says something solid lies below it, so the void under an End island does not count. A chunk is finished after the slice that holds its highest `OCEAN_FLOOR`. Structures come from `chunk.getAllStarts()`, valid starts in `sensed` only, kind = the structure's id.
- [ ] **Step 3: Implement `QuantumSensor`** on the pattern of `WorldLoader`: a `PowerFeed` with one data port, and a 2,000,000 FE store filled at 40,000 a tick. It asks for its loan every tick while it works, pays for a chunk before reading it, and gets chunks with `getChunkSource().getChunkNow`, where null means `MISSING`. Range and progress are saved. The survey is saved as one byte array, and never in the update tag. A survey that was too large to save gives `LOST` after loading.
- [ ] **Step 4: Data.** Recipe `shaped("quantum_sensor", ["gsg", "cqc", "nhn"], {"g": "quantum_glass", "s": "minecraft:sculk_sensor", "c": "quantum_casing", "q": "chip_quantum", "n": NETHERITE, "h": "heavy_cable"})`. Tag `sensed`: `office`, `server_room`, `radio_hut`, `buried_data_centre`, and from Minecraft `mineshaft`, `mineshaft_mesa`, `stronghold`, `trial_chambers`, `ancient_city`, `trail_ruins`. Until Task 10 the model is the plain `world_loader` one.
- [ ] **Step 5: The guide.** Page `quantum_sensor.md` in category `quantum`, order 7, with range, cost, what it finds and why parts can be missing. `server_settings.md` gets `sensor.openSpace` and one sentence: open space also shows rooms that players dug, so turn it off where bases are meant to stay hidden.
- [ ] **Step 6:** Run `python tools/data/build.py`, then `./gradlew :neoforge:runGameTestServer`. Expected: all pass, including `everyBlockHasAPage` and `everyItemObtainable`.

#### Task 9: The map screen

**Files:**
- Create: `common/.../sensor/SensorMenu.java`, `common/.../client/sensor/{SensorClient,SensorScreen}.java`
- Modify: `common/.../sensor/{Sensing,QuantumSensor}.java`, `common/.../client/SiliconicsClient.java`, `tools/data/features/sensor.py`, `common/.../test/SensorTests.java`

**Interfaces:**
- Consumes: `QuantumSensor` and `Survey` from Tasks 7 and 8.
- Produces: `SensorMenu extends SyncedMenu` with the actions `SCAN = 0, STOP = 1, RANGE = 2` (varInt) and `SHOW = 3` (utf), and the channel `sensor.map`.

- [ ] **Step 1: Write the game tests**
  - `sensorMenuChecksRights`: `SCAN`, `STOP` and `RANGE` from a player with only `VIEW` change nothing. `SHOW` works.
  - `sensorMenuHoldsRange`: `RANGE` 99 gives 8, and `RANGE` -1 gives 1. During a scan it changes nothing.
  - `sensorMapArrives`: after `SHOW` of a kind that was found, the client menu has the same `Spot` in that square as the survey. `SHOW` of an unknown kind sends nothing.
- [ ] **Step 2: Implement the menu.** `write` sends status, range, most range, energy, chunks done, missing and in all, the qubits needed, and the kinds with their totals. The squares of the shown kind go over `sensor.map`, as `MapMenu` does with its channel: only when the kind or `revision()` changed, and at most once a second. It also carries one bit for each chunk that was not loaded, for the hatching.
- [ ] **Step 3: Implement the screen** to `mockup_09`: 256 × 211, without the player's inventory. The map box is 140 square, because range 8 has 68 squares along a side and needs 2 pixels for each; every range uses whole pixels, as `LoaderScreen.map` does. The colours are the four violets of the window strip, by the share of the highest count. A gold cross marks the sensor, and chunks that were not loaded are hatched. The list is 98 wide with rows of 21 every 23, and scrolls when it has more than six. Energy is in the tip of the status light. Open space shows a torch and structures an empty map. Ores show the item and name of the first block in their tag, structures the text `structure.<namespace>.<path>`, which `sensor.py` supplies for the ten in the tag.
- [ ] **Step 4:** Run `./gradlew :neoforge:runGameTestServer`. Expected: all pass.
- [ ] **Step 5: Look at it.** Run `./gradlew :neoforge:runClient`. Scan at range 1 and 8, and take a screenshot of each. Use `/locate structure` and `/tp` to stand near a mineshaft and check that it shows in the right place; no game test covers structures. Nothing overlaps and the figures agree with the ground.

#### Task 10: The look of the sensor

**Files:**
- Modify: `tools/build_all_blocks.py`, `tools/build_3d_models.py`, `tools/models_extra.py`, `tools/data/features/sensor.py`

- [ ] **Step 1: Draw a mock-up** in a scratch folder: the block off and on, next to the World Loader and the Scanner, at 8×. A squat steel frame with a dish or lens let into the top that looks down through the block, and violet light only while it works. Follow `docs/STYLE_LANGUAGE.md`: hand-placed shading, parts seated in recesses, one light direction.
- [ ] **Step 2: Show it to the owner and wait for a yes.**
- [ ] **Step 3: Put it in** through the two block scripts, which the older generators run last. `git diff --stat textures` lists only files of the sensor.
- [ ] **Step 4:** Run `python tools/data/build.py`, then `./gradlew build`. Expected: succeeds.

### Stage 5: pictures and the last check

#### Task 11: Pictures of the disks, and the last check

**Files:**
- Modify: `tools/items.py` or the picture files that replaced its output, `tools/data/features/pocket.py`

- [ ] **Step 1: Mock-ups** of the Growth, Jump and Mob Disk next to the World, Ore and Fluid Disk, at the size they have in the game and at 8×. Pictures made with a paid service need the owner's yes first.
- [ ] **Step 2: Show them to the owner and wait for a yes.** Then put them in.
- [ ] **Step 3:** Run `python tools/data/build.py`, `./gradlew build` and `./gradlew :neoforge:runGameTestServer` once. Expected: all succeed.
- [ ] **Step 4: Report** what changed, what was tested and anything untested. Leave everything uncommitted.
